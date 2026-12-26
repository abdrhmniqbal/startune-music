package com.startune.music.data.navidrome

import android.content.Context
import androidx.work.ExistingWorkPolicy
import androidx.work.WorkManager
import com.startune.music.data.database.MusicDao
import com.startune.music.data.database.NavidromeDao
import com.startune.music.data.database.NavidromePlaylistEntity
import com.startune.music.data.model.Playlist
import com.startune.music.data.navidrome.model.NavidromePlaylist
import com.startune.music.data.network.navidrome.NavidromeResponseParser
import com.startune.music.data.network.navidrome.SubsonicApiException
import com.startune.music.data.preferences.PlaylistPreferencesRepository
import com.startune.music.data.worker.NavidromePlaylistWriteBackWorker
import com.startune.music.di.AppScope
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import timber.log.Timber
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Sends playlist edits on mirrored Navidrome and Subsonic playlists to the server
 * account they belong to. Adapted from upstream, kept Navidrome-only so Jellyfin
 * playlist mirroring is untouched.
 *
 * Every edit is first applied to the app playlist, then queued per account as a
 * [NavidromePlaylistOp] and sent in order. A failure the server may get over (no
 * network, HTTP 5xx or 429, rejected credentials) keeps the op queued and schedules
 * a retry; a refusal (read-only playlist, unknown id) drops it, and the playlist is
 * reloaded from the server so the app shows what the server has. Server state wins
 * on sync unless a pending local change exists for that playlist.
 *
 * Playlists the account does not own or that the server reports read-only cannot be
 * edited. A server playlist only takes songs of its own server; local-only playlists
 * are never queued.
 */
@Singleton
class NavidromePlaylistWriteBack @Inject constructor(
    private val accounts: NavidromeAccounts,
    private val navidromeDao: NavidromeDao,
    private val musicDao: MusicDao,
    private val playlistPreferencesRepository: PlaylistPreferencesRepository,
    private val workManager: WorkManager,
    @ApplicationContext context: Context,
    @AppScope private val appScope: CoroutineScope
) {
    enum class FlushResult { DONE, RETRY }

    private sealed interface Outcome {
        data class Applied(val playlistId: String?) : Outcome
        data class Deleted(val playlistId: String) : Outcome
        data class Dropped(val playlistId: String?, val error: Throwable?) : Outcome
        data object Retry : Outcome
    }

    private class Account(val repository: NavidromeRepository) {
        val id: String = repository.accountId
        val username: String = repository.username.trim()

        /** Whether [owner] is this account's user. Unknown owners count as ours. */
        fun owns(owner: String?): Boolean =
            owner.isNullOrBlank() || username.isBlank() ||
                owner.equals(username, ignoreCase = true)

        fun appPlaylistId(serverPlaylistId: String): String =
            NavidromeAppPlaylistIds.forServerPlaylist(id, repository.legacyIds, serverPlaylistId)
    }

    private val store = NavidromePlaylistWriteBackStore(
        File(context.noBackupFilesDir, SYNC_STATE_DIR)
    )
    private val queueMutex = Mutex()
    private val flushMutex = Mutex()

    /** App playlist ids of read-only server playlists, for the dashboard. */
    private val _readOnlyPlaylistIds = MutableStateFlow<Set<String>>(emptySet())
    val readOnlyPlaylistIds: StateFlow<Set<String>> = _readOnlyPlaylistIds.asStateFlow()

    init {
        appScope.launch {
            accounts.repositories.collect { repositories ->
                repositories.forEach { repository ->
                    refreshReadOnly(repository.accountId)
                    if (store.load(repository.accountId).ops.isNotEmpty() &&
                        repository.record.enabled
                    ) {
                        scheduleRetry()
                    }
                }
            }
        }
    }

    private fun account(accountId: String?): Account? =
        accountId?.let { accounts.repository(it) }?.let(::Account)

    private fun accountIdOf(ref: NavidromeAppPlaylistRef): String? =
        ref.accountId ?: accounts.legacyAccountId

    private fun refreshReadOnly(accountId: String) {
        val acct = account(accountId) ?: return
        val readOnly = store.load(accountId).readOnlyPlaylistIds
            .mapTo(HashSet(), acct::appPlaylistId)
        _readOnlyPlaylistIds.value =
            _readOnlyPlaylistIds.value.filterNot {
                NavidromeAppPlaylistIds.belongsToAccount(
                    it, accountId, acct.repository.legacyIds, accounts.legacyAccountId
                )
            }.toSet() + readOnly
    }

    fun isServerPlaylist(appPlaylistId: String): Boolean =
        NavidromeAppPlaylistIds.isServerPlaylist(appPlaylistId)

    /** False for server playlists their account cannot change; true for all others. */
    fun canEdit(appPlaylistId: String): Boolean {
        val ref = NavidromeAppPlaylistIds.parse(appPlaylistId) ?: return true
        if (ref is NavidromeAppPlaylistRef.Pending) return true
        val serverId = (ref as NavidromeAppPlaylistRef.Server).serverPlaylistId
        val accountId = accountIdOf(ref) ?: return true
        return serverId !in store.load(accountId).readOnlyPlaylistIds
    }

    /** Creates a new playlist on [accountId]'s server, queued until it can be sent. */
    suspend fun createServerPlaylist(accountId: String, name: String): Playlist? {
        val acct = account(accountId) ?: return null
        val pendingId = NavidromeAppPlaylistIds.newPending(accountId, acct.repository.legacyIds)
        // The playlist repository hook queues the create op for a pending id.
        return playlistPreferencesRepository.createPlaylist(
            name = name,
            customId = pendingId,
            source = PLAYLIST_SOURCE
        )
    }

    /** Queues the server creation of the pending app playlist [pendingAppPlaylistId]. */
    suspend fun enqueueCreate(pendingAppPlaylistId: String) {
        val ref = NavidromeAppPlaylistIds.parse(pendingAppPlaylistId)
        if (ref !is NavidromeAppPlaylistRef.Pending) return
        val acct = account(accountIdOf(ref)) ?: return
        enqueue(acct, listOf(NavidromePlaylistOp.Create(pendingAppPlaylistId)))
    }

    /**
     * Runs [edit], a change to app playlists, and queues the matching server ops for
     * the server playlists among [appPlaylistIds] (every server playlist when null).
     * Songs that are not on a playlist's server cannot be in it: the ones [edit] added
     * are taken back out locally.
     *
     * @return how many songs were taken back out.
     */
    suspend fun trackEdits(appPlaylistIds: Collection<String>?, edit: suspend () -> Unit): Int {
        val before = playlistPreferencesRepository.getPlaylistsOnce().filter {
            isServerPlaylist(it.id) && canEdit(it.id) &&
                (appPlaylistIds == null || it.id in appPlaylistIds)
        }
        edit()
        if (before.isEmpty()) return 0

        val afterById = playlistPreferencesRepository.getPlaylistsOnce().associateBy { it.id }
        val changed = before.mapNotNull { old ->
            afterById[old.id]
                ?.takeIf { it.name != old.name || it.songIds != old.songIds }
                ?.let { old to it }
        }
        if (changed.isEmpty()) return 0

        var takenOut = 0
        changed.groupBy { (_, new) ->
            NavidromeAppPlaylistIds.parse(new.id)?.let(::accountIdOf)
        }.forEach { (accountId, playlists) ->
            val acct = account(accountId) ?: return@forEach
            val serverIds = resolveServerSongIds(
                acct,
                playlists.flatMap { (old, new) -> old.songIds + new.songIds }
            )
            val ops = mutableListOf<NavidromePlaylistOp>()
            playlists.forEach { (old, new) ->
                val oldSongs = old.songIds.toHashSet()
                val notOnServer = new.songIds.filter { it !in serverIds && it !in oldSongs }
                if (notOnServer.isNotEmpty()) {
                    playlistPreferencesRepository.withoutWriteBack {
                        playlistPreferencesRepository.replacePlaylistSongs(
                            new.id,
                            new.songIds - notOnServer.toHashSet()
                        )
                    }
                    takenOut += notOnServer.size
                }
                // A playlist still waiting to be created sends its latest state when it is.
                val serverPlaylistId = serverPlaylistId(new.id) ?: return@forEach
                ops += navidromePlaylistEditOps(
                    playlistId = serverPlaylistId,
                    beforeName = old.name,
                    before = old.songIds.mapNotNull(serverIds::get),
                    afterName = new.name,
                    after = new.songIds.mapNotNull(serverIds::get)
                )
            }
            enqueue(acct, ops)
        }
        return takenOut
    }

    /**
     * Queues the server side of deleting [appPlaylistId] before the local copy goes.
     * A pending playlist simply loses its queued create.
     *
     * @return false when the playlist is read-only for its account and must stay.
     */
    suspend fun onAppPlaylistDeleted(appPlaylistId: String): Boolean {
        val ref = NavidromeAppPlaylistIds.parse(appPlaylistId) ?: return true
        val acct = account(accountIdOf(ref)) ?: return true
        return when (ref) {
            is NavidromeAppPlaylistRef.Pending -> {
                queueMutex.withLock {
                    val state = store.load(acct.id)
                    store.save(
                        acct.id,
                        state.copy(
                            ops = state.ops.filterNot {
                                it is NavidromePlaylistOp.Create &&
                                    it.pendingAppPlaylistId == appPlaylistId
                            }
                        )
                    )
                }
                true
            }
            is NavidromeAppPlaylistRef.Server -> {
                if (!canEdit(appPlaylistId)) return false
                enqueue(acct, listOf(NavidromePlaylistOp.Delete(ref.serverPlaylistId)))
                true
            }
        }
    }

    /** Records which of [accountId]'s server [playlists] the account cannot edit. */
    fun onServerPlaylistsSynced(accountId: String, playlists: List<NavidromePlaylist>) {
        val acct = account(accountId) ?: return
        val readOnly = playlists
            .filter { it.readOnly || !acct.owns(it.owner) }
            .mapTo(HashSet()) { it.id }
        val state = store.load(accountId)
        store.save(accountId, state.copy(readOnlyPlaylistIds = readOnly))
        refreshReadOnly(accountId)
    }

    /** Server ids of [accountId]'s read-only playlists. */
    fun readOnlyServerPlaylistIds(accountId: String): Set<String> =
        store.load(accountId).readOnlyPlaylistIds

    /** Whether unsent changes to [serverPlaylistId] exist; sync must not overwrite them. */
    fun hasPendingChanges(accountId: String, serverPlaylistId: String): Boolean =
        store.load(accountId).ops.any { it.playlistId == serverPlaylistId }

    /** Playlists deleted here whose deletion has not reached the server yet. */
    fun pendingDeletes(accountId: String): Set<String> =
        store.load(accountId).ops
            .filterIsInstance<NavidromePlaylistOp.Delete>()
            .mapTo(HashSet()) { it.playlistId }

    /** Forgets [accountId]'s queued changes and its never-created app playlists. */
    suspend fun onAccountRemoved(accountId: String) {
        flushMutex.withLock {
            queueMutex.withLock { store.clear(accountId) }
            val legacyAccountId = accounts.legacyAccountId
            playlistPreferencesRepository.withoutWriteBack {
                playlistPreferencesRepository.getPlaylistsOnce()
                    .filter { playlist ->
                        val ref = NavidromeAppPlaylistIds.parse(playlist.id)
                        ref is NavidromeAppPlaylistRef.Pending &&
                            (ref.accountId ?: legacyAccountId) == accountId
                    }
                    .forEach { playlistPreferencesRepository.deletePlaylist(it.id) }
            }
        }
        refreshReadOnly(accountId)
    }

    /** Sends every enabled account's queued ops. */
    suspend fun flushAll(): FlushResult {
        var result = FlushResult.DONE
        accounts.enabledRepositories.forEach { repository ->
            if (flush(repository.accountId) == FlushResult.RETRY) result = FlushResult.RETRY
        }
        return result
    }

    /**
     * Sends [accountId]'s queued ops in order, stopping at the first one to retry.
     *
     * @param reloadSyncedPlaylists False from inside a full sync, which is about to
     *   fetch every playlist itself.
     */
    suspend fun flush(accountId: String, reloadSyncedPlaylists: Boolean = true): FlushResult {
        var acctForReload: Account? = null
        var toReload: List<String> = emptyList()
        val flushResult = flushMutex.withLock {
            val acct = account(accountId)?.takeIf { it.repository.record.enabled }
                ?: return@withLock FlushResult.DONE
            acctForReload = acct
            val reload = LinkedHashSet<String>()
            val deleted = HashSet<String>()
            while (acct.repository.record.enabled) {
                val op = queueMutex.withLock { store.load(acct.id).ops.firstOrNull() } ?: break
                val outcome = try {
                    execute(acct, op)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    if (isRetryableWriteBackFailure(e)) {
                        Outcome.Retry
                    } else {
                        Outcome.Dropped(op.playlistId, e)
                    }
                }
                when (outcome) {
                    Outcome.Retry -> {
                        Timber.w("$TAG: ${op::class.simpleName} failed, retrying later")
                        return@withLock FlushResult.RETRY
                    }
                    is Outcome.Applied -> outcome.playlistId?.let(reload::add)
                    is Outcome.Deleted -> deleted += outcome.playlistId
                    is Outcome.Dropped -> {
                        Timber.w(outcome.error, "$TAG: Server refused ${op::class.simpleName}")
                        outcome.playlistId?.let(reload::add)
                    }
                }
                queueMutex.withLock {
                    val state = store.load(acct.id)
                    val index = state.ops.indexOf(op)
                    if (index >= 0) {
                        store.save(
                            acct.id,
                            state.copy(ops = state.ops.toMutableList().apply { removeAt(index) })
                        )
                    }
                }
            }
            toReload = reload.filterNot {
                it in deleted || hasPendingChanges(accountId, it)
            }
            FlushResult.DONE
        }
        if (flushResult == FlushResult.DONE && reloadSyncedPlaylists) {
            val acct = acctForReload
            if (acct != null && acct.repository.record.enabled) {
                toReload.forEach { playlistId ->
                    acct.repository.syncPlaylistSongs(playlistId)
                }
            }
        }
        return flushResult
    }

    private fun requestFlush(acct: Account) {
        if (!acct.repository.record.enabled) return
        appScope.launch {
            if (flush(acct.id) == FlushResult.RETRY) scheduleRetry()
        }
    }

    private fun scheduleRetry() {
        workManager.enqueueUniqueWork(
            NavidromePlaylistWriteBackWorker.WORK_NAME,
            ExistingWorkPolicy.KEEP,
            NavidromePlaylistWriteBackWorker.request()
        )
    }

    private suspend fun enqueue(acct: Account, ops: List<NavidromePlaylistOp>) {
        if (appendOps(acct, ops)) requestFlush(acct)
    }

    private suspend fun appendOps(acct: Account, ops: List<NavidromePlaylistOp>): Boolean {
        val readOnly = store.load(acct.id).readOnlyPlaylistIds
        val accepted = ops.filter { it.playlistId == null || it.playlistId !in readOnly }
        if (accepted.isEmpty()) return false
        queueMutex.withLock {
            val state = store.load(acct.id)
            store.save(
                acct.id,
                state.copy(
                    ops = accepted.fold(state.ops) { queue, op -> queue.plusCoalesced(op) }
                )
            )
        }
        return true
    }

    private suspend fun execute(acct: Account, op: NavidromePlaylistOp): Outcome = when (op) {
        is NavidromePlaylistOp.Create -> create(acct, op)
        is NavidromePlaylistOp.Rename -> {
            acct.repository.apiService.updatePlaylist(op.playlistId, name = op.name).getOrThrow()
            navidromeDao.getPlaylistById(acct.id, op.playlistId)?.let {
                navidromeDao.insertPlaylist(it.copy(name = op.name))
            }
            Outcome.Applied(op.playlistId)
        }
        is NavidromePlaylistOp.AddSongs -> {
            acct.repository.apiService
                .updatePlaylist(op.playlistId, songIdsToAdd = op.songIds)
                .getOrThrow()
            Outcome.Applied(op.playlistId)
        }
        is NavidromePlaylistOp.RemoveSongs -> {
            val indexes = navidromeRemovalIndexes(serverSongIds(acct, op.playlistId), op.songIds)
            if (indexes.isNotEmpty()) {
                acct.repository.apiService
                    .updatePlaylist(op.playlistId, songIndexesToRemove = indexes)
                    .getOrThrow()
            }
            Outcome.Applied(op.playlistId)
        }
        is NavidromePlaylistOp.Reorder -> {
            val current = serverSongIds(acct, op.playlistId)
            val reordered = mergeServerPlaylistOrder(current, op.songIds)
            if (reordered != current) {
                acct.repository.apiService.replacePlaylistSongs(op.playlistId, reordered)
                    .getOrThrow()
            }
            Outcome.Applied(op.playlistId)
        }
        is NavidromePlaylistOp.Delete -> {
            acct.repository.apiService.deletePlaylist(op.playlistId).onFailure { error ->
                if (!(error is SubsonicApiException && error.code == ERROR_NOT_FOUND)) throw error
            }
            Outcome.Deleted(op.playlistId)
        }
    }

    private suspend fun create(
        acct: Account,
        op: NavidromePlaylistOp.Create
    ): Outcome {
        val pendingId = op.pendingAppPlaylistId
        val local = findAppPlaylist(pendingId) ?: return Outcome.Dropped(null, null)
        val localServerIds = resolveServerSongIds(acct, local.songIds)
        val sentSongs = local.songIds.mapNotNull(localServerIds::get)
        val created = acct.repository.apiService.createPlaylist(local.name, sentSongs)
            .getOrThrow()
            ?: findCreatedPlaylist(acct, local.name)
        if (!acct.repository.record.enabled) return Outcome.Dropped(null, null)
        if (created == null) {
            // Created, but the server did not say under which id: the next sync brings it in.
            Timber.w("$TAG: Server did not return the created playlist")
            playlistPreferencesRepository.withoutWriteBack {
                playlistPreferencesRepository.deletePlaylist(pendingId)
            }
            return Outcome.Dropped(null, null)
        }

        navidromeDao.insertPlaylist(
            NavidromePlaylistEntity(
                accountId = acct.id,
                id = created.id,
                name = created.name.ifBlank { local.name },
                comment = created.comment,
                owner = created.owner,
                coverArtId = created.coverArt,
                songCount = sentSongs.size,
                duration = created.duration,
                public = created.public,
                lastSyncTime = System.currentTimeMillis()
            )
        )
        // Re-key the app playlist to the server id, keeping edits made while it ran.
        val current = findAppPlaylist(pendingId) ?: local
        playlistPreferencesRepository.withoutWriteBack {
            playlistPreferencesRepository.updatePlaylist(
                current.copy(id = acct.appPlaylistId(created.id), source = PLAYLIST_SOURCE)
            )
            playlistPreferencesRepository.deletePlaylist(pendingId)
        }
        val currentServerIds = resolveServerSongIds(acct, current.songIds)
        appendOps(
            acct,
            navidromePlaylistEditOps(
                playlistId = created.id,
                beforeName = local.name,
                before = sentSongs,
                afterName = current.name,
                after = current.songIds.mapNotNull(currentServerIds::get)
            )
        )
        return Outcome.Applied(created.id)
    }

    /** For servers that do not return the new playlist: the newest one with [name]. */
    private suspend fun findCreatedPlaylist(
        acct: Account,
        name: String
    ): NavidromePlaylist? =
        acct.repository.apiService.getPlaylists().getOrNull()
            ?.let(NavidromeResponseParser::parsePlaylists)
            ?.filter { it.name == name && acct.owns(it.owner) }
            ?.maxByOrNull { it.created }

    private suspend fun serverSongIds(acct: Account, playlistId: String): List<String> =
        acct.repository.apiService.getPlaylist(playlistId).getOrThrow().second
            .map { it.optString("id") }
            .filter { it.isNotBlank() }

    private suspend fun findAppPlaylist(appPlaylistId: String): Playlist? =
        playlistPreferencesRepository.getPlaylistsOnce().find { it.id == appPlaylistId }

    /** App song id to server song id, for the [appSongIds] that are songs of [acct]. */
    private suspend fun resolveServerSongIds(
        acct: Account,
        appSongIds: Collection<String>
    ): Map<String, String> {
        val result = HashMap<String, String>()
        val unifiedIds = LinkedHashSet<Long>()
        appSongIds.forEach { appId ->
            if (appId.startsWith(DIRECT_SONG_ID_PREFIX)) {
                val tail = appId.removePrefix(DIRECT_SONG_ID_PREFIX)
                val colon = tail.indexOf(':')
                if (colon > 0 && NavidromeAccountKey.isAccountId(tail.substring(0, colon))) {
                    val songId = tail.substring(colon + 1)
                    if (tail.substring(0, colon) == acct.id && songId.isNotEmpty()) {
                        result[appId] = songId
                    }
                } else if (acct.repository.legacyIds && tail.isNotEmpty()) {
                    result[appId] = tail
                }
            } else {
                appId.toLongOrNull()?.takeIf { it < 0 }?.let(unifiedIds::add)
            }
        }
        val legacyAccountId = accounts.legacyAccountId
        unifiedIds.chunked(ID_LOOKUP_CHUNK).forEach { chunk ->
            musicDao.getSongsByIdsListSimple(chunk).forEach { song ->
                val ref = NavidromeSongUri.parse(song.contentUriString) ?: return@forEach
                if (ref.resolveAccountId(legacyAccountId) == acct.id) {
                    result[song.id.toString()] = ref.songId
                }
            }
        }
        return result
    }

    private fun serverPlaylistId(appPlaylistId: String): String? =
        (NavidromeAppPlaylistIds.parse(appPlaylistId) as? NavidromeAppPlaylistRef.Server)
            ?.serverPlaylistId

    companion object {
        const val PLAYLIST_SOURCE = "NAVIDROME"
        private const val TAG = "NavidromePlaylists"
        private const val SYNC_STATE_DIR = "navidrome-sync"
        private const val DIRECT_SONG_ID_PREFIX = "navidrome_"
        private const val ID_LOOKUP_CHUNK = 500
        private const val ERROR_NOT_FOUND = 70
    }
}

/**
 * Whether a failed playlist change may work later (keep it queued) rather than being
 * a refusal (drop it). Rejected credentials are kept: the user can fix the sign-in.
 */
internal fun isRetryableWriteBackFailure(error: Throwable): Boolean = when (error) {
    is SubsonicApiException -> error.code in setOf(40, 41, 42, 43, 44)
    else -> {
        val httpCode = Regex("^HTTP (\\d+)").find(error.message.orEmpty())
            ?.groupValues?.get(1)?.toIntOrNull()
        httpCode == null || httpCode == 408 || httpCode == 429 || httpCode >= 500
    }
}
