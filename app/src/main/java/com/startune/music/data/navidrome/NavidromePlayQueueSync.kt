package com.startune.music.data.navidrome

import com.startune.music.data.database.MusicDao
import com.startune.music.data.database.toSong
import com.startune.music.data.model.PlaybackQueueSnapshot
import com.startune.music.data.model.Song
import com.startune.music.data.navidrome.model.NavidromePlayQueue
import com.startune.music.data.network.navidrome.SubsonicApiException
import com.startune.music.data.preferences.UserPreferencesRepository
import com.startune.music.di.AppScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs

/** The queue to save on [accountId]'s server: its song ids, current entry and position. */
internal data class NavidromePlayQueueSnapshot(
    val songIds: List<String>,
    val currentIndex: Int,
    val positionMs: Long,
    val accountId: String
) {
    /** Same queue and entry, and a position the server already has closely enough. */
    fun isSameAs(other: NavidromePlayQueueSnapshot?): Boolean =
        other != null &&
            accountId == other.accountId &&
            currentIndex == other.currentIndex &&
            abs(positionMs - other.positionMs) < POSITION_TOLERANCE_MS &&
            songIds == other.songIds

    private companion object {
        const val POSITION_TOLERANCE_MS = 2_000L
    }
}

/** A queue loaded from a server, ready to play. */
data class NavidromeServerPlayQueue(
    val songs: List<Song>,
    val startIndex: Int,
    val positionMs: Long
)

/**
 * The server queue for a local [snapshot], or null when it must not be saved.
 *
 * Mixed queues are never saved: every entry must be a song of one Navidrome account.
 * A queue with local songs, Jellyfin songs, or songs of two accounts leaves each
 * server's last saved queue untouched, so continuing on another device never loses
 * songs to a queue the server cannot represent. Legacy song URIs belong to the
 * migrated account.
 */
internal fun navidromePlayQueueSnapshot(
    snapshot: PlaybackQueueSnapshot,
    legacyAccountId: String?,
    maxItems: Int = MAX_SAVED_QUEUE_ITEMS
): NavidromePlayQueueSnapshot? {
    if (snapshot.items.isEmpty()) return null
    val refs = snapshot.items.map { item ->
        NavidromeSongUri.parse(item.uri) ?: return null
    }
    val accountId = refs.first().resolveAccountId(legacyAccountId) ?: return null
    if (refs.any { it.resolveAccountId(legacyAccountId) != accountId }) return null
    val songIds = refs.map { it.songId }
    val current = snapshot.currentIndex.coerceIn(0, songIds.lastIndex)
    val positionMs = snapshot.currentPositionMs.coerceAtLeast(0L)
    if (songIds.size <= maxItems) {
        return NavidromePlayQueueSnapshot(songIds, current, positionMs, accountId)
    }
    // Long queues are cut to a window around the current entry, mostly ahead of it.
    val start = (current - maxItems / 10).coerceIn(0, songIds.size - maxItems)
    return NavidromePlayQueueSnapshot(
        songIds = songIds.subList(start, start + maxItems).toList(),
        currentIndex = current - start,
        positionMs = positionMs,
        accountId = accountId
    )
}

private const val MAX_SAVED_QUEUE_ITEMS = 1_000

/**
 * [queue] as songs to play: the library copy of each entry where [librarySongs] (by
 * server id) has one, else the server's own metadata. The position only applies to a
 * known current entry.
 */
internal fun mapServerPlayQueue(
    queue: NavidromePlayQueue,
    librarySongs: Map<String, Song>,
    accountId: String
): NavidromeServerPlayQueue? {
    if (queue.songs.isEmpty()) return null
    val songs = queue.songs.map { librarySongs[it.id] ?: it.toSong(accountId) }
    val current = queue.resolvedCurrentIndex
    return NavidromeServerPlayQueue(
        songs = songs,
        startIndex = current ?: 0,
        positionMs = if (current != null) queue.positionMs.coerceAtLeast(0L) else 0L
    )
}

/**
 * Keeps the server play queue in step with the player, and loads it back for
 * "Continue from server". Adapted from upstream.
 *
 * Saving is off by default. When on, the queue is saved after a pause or track
 * change (debounced) and every 30 seconds while playing, to the server of its songs,
 * and only while every entry is a song of that one account; see
 * [navidromePlayQueueSnapshot] for the mixed queue rule. Nothing is saved until
 * playback starts, so the queue restored at start-up cannot overwrite a newer one
 * another device saved before the user can continue from it.
 */
@Singleton
class NavidromePlayQueueSync @Inject constructor(
    private val accounts: NavidromeAccounts,
    private val musicDao: MusicDao,
    private val userPreferencesRepository: UserPreferencesRepository,
    @AppScope private val appScope: CoroutineScope
) {
    @Volatile
    private var saveEnabled = false
    private var scheduler: PlayQueueSaveScheduler? = null

    /** Whether a server is connected, so its queue can be loaded. */
    val isAvailable: StateFlow<Boolean> =
        MutableStateFlow(accounts.hasEnabledAccount).also { flow ->
            appScope.launch {
                accounts.hasEnabledAccountFlow.collect { flow.value = it }
            }
        }.asStateFlow()

    val isSaveEnabledFlow: Flow<Boolean> = userPreferencesRepository.navidromeSyncPlayQueueFlow

    init {
        appScope.launch { isSaveEnabledFlow.collect { saveEnabled = it } }
    }

    suspend fun setSaveEnabled(enabled: Boolean) {
        userPreferencesRepository.setNavidromeSyncPlayQueue(enabled)
    }

    /**
     * Starts following the player. [capture] reads the local queue snapshot on the
     * player's thread and returns null when there is no queue.
     */
    fun attach(serviceScope: CoroutineScope, capture: () -> PlaybackQueueSnapshot?) {
        scheduler?.cancel()
        scheduler = PlayQueueSaveScheduler(
            scope = serviceScope,
            saveScope = appScope,
            debounceMs = SAVE_DEBOUNCE_MS,
            periodMs = SAVE_PERIOD_MS,
            capture = { if (saveEnabled) capture() else null },
            resolve = { snapshot ->
                navidromePlayQueueSnapshot(snapshot, accounts.legacyAccountId)
            },
            save = ::save
        )
    }

    /** The queue, the playing song or the position changed. */
    fun onQueueChanged() {
        scheduler?.requestSave()
    }

    fun onIsPlayingChanged(isPlaying: Boolean) {
        scheduler?.onPlayingChanged(isPlaying)
    }

    /** Saves right away and stops following the player. */
    fun detach() {
        scheduler?.let { current ->
            current.saveNow()
            current.cancel()
        }
        scheduler = null
    }

    private suspend fun save(snapshot: NavidromePlayQueueSnapshot): Boolean {
        val repository = accounts.repository(snapshot.accountId)
            ?.takeIf { it.record.enabled }
            ?: return false
        return repository.apiService.savePlayQueue(
            songIds = snapshot.songIds,
            currentId = snapshot.songIds.getOrNull(snapshot.currentIndex),
            positionMs = snapshot.positionMs
        ).onFailure {
            Timber.w(it, "$TAG: Saving the play queue failed")
        }.isSuccess
    }

    /**
     * The newest queue saved on any switched-on server, with library copies of its
     * songs where the library has them. Null when no server has a queue; fails only
     * when every server failed, or while the Navidrome folder is excluded, so hidden
     * songs are not surfaced by restoring them.
     */
    suspend fun loadServerQueue(): Result<NavidromeServerPlayQueue?> {
        val repositories = accounts.enabledRepositories
        if (repositories.isEmpty()) {
            return Result.failure(IllegalStateException("Not logged in"))
        }
        if (!accounts.isNavidromeLibraryVisible()) {
            return Result.failure(IllegalStateException("Navidrome folder is excluded"))
        }
        var firstError: Throwable? = null
        val queues = repositories.mapNotNull { repository ->
            repository.apiService.getPlayQueue()
                .recoverCatching { error ->
                    // Servers without a saved queue may answer not found instead of empty.
                    if (error is SubsonicApiException && error.code == ERROR_NOT_FOUND) {
                        null
                    } else {
                        throw error
                    }
                }
                .onFailure { if (firstError == null) firstError = it }
                .getOrNull()
                ?.takeIf { it.songs.isNotEmpty() }
                ?.let { repository to it }
        }
        if (queues.isEmpty()) {
            return firstError?.let { Result.failure(it) } ?: Result.success(null)
        }
        val (repository, queue) = queues.maxBy { (_, saved) -> saved.changed }

        val unifiedIds = queue.songs.mapTo(LinkedHashSet()) { song ->
            NavidromeUnifiedIds.songId(repository.accountId, repository.legacyIds, song.id)
        }
        val librarySongs = HashMap<String, Song>()
        unifiedIds.chunked(ID_LOOKUP_CHUNK).forEach { chunk ->
            musicDao.getSongsByIdsListSimple(chunk).forEach { entity ->
                val ref = NavidromeSongUri.parse(entity.contentUriString) ?: return@forEach
                if (ref.resolveAccountId(accounts.legacyAccountId) == repository.accountId) {
                    librarySongs[ref.songId] = entity.toSong()
                }
            }
        }
        return Result.success(mapServerPlayQueue(queue, librarySongs, repository.accountId))
    }

    private companion object {
        const val TAG = "NavidromePlayQueue"
        const val SAVE_DEBOUNCE_MS = 3_000L
        const val SAVE_PERIOD_MS = 30_000L
        const val ID_LOOKUP_CHUNK = 500
        const val ERROR_NOT_FOUND = 70
    }
}

/**
 * Debounces queue saves: [requestSave] waits [debounceMs] for more changes, and while
 * playing a save runs every [periodMs]. [capture] runs in [scope] (the player's
 * thread); [resolve] and [save] run one at a time in [saveScope], and a queue the
 * server already has is not sent again.
 */
internal class PlayQueueSaveScheduler(
    private val scope: CoroutineScope,
    private val saveScope: CoroutineScope,
    private val debounceMs: Long,
    private val periodMs: Long,
    private val capture: () -> PlaybackQueueSnapshot?,
    private val resolve: suspend (PlaybackQueueSnapshot) -> NavidromePlayQueueSnapshot?,
    private val save: suspend (NavidromePlayQueueSnapshot) -> Boolean
) {
    private var debounceJob: Job? = null
    private var periodicJob: Job? = null
    private val saveMutex = Mutex()
    private var lastSaved: NavidromePlayQueueSnapshot? = null
    private var hasPlayed = false

    fun requestSave() {
        debounceJob?.cancel()
        debounceJob = scope.launch {
            delay(debounceMs)
            captureAndSave()
        }
    }

    fun onPlayingChanged(isPlaying: Boolean) {
        if (isPlaying) hasPlayed = true
        periodicJob?.cancel()
        periodicJob = if (isPlaying) {
            scope.launch {
                while (true) {
                    delay(periodMs)
                    captureAndSave()
                }
            }
        } else {
            null
        }
        requestSave()
    }

    /** Captures and saves now, skipping the debounce. */
    fun saveNow() {
        debounceJob?.cancel()
        captureAndSave()
    }

    fun cancel() {
        debounceJob?.cancel()
        periodicJob?.cancel()
    }

    private fun captureAndSave() {
        if (!hasPlayed) return
        val captured = capture() ?: return
        saveScope.launch {
            saveMutex.withLock {
                val snapshot = resolve(captured) ?: return@withLock
                if (snapshot.isSameAs(lastSaved)) return@withLock
                if (save(snapshot)) lastSaved = snapshot
            }
        }
    }
}
