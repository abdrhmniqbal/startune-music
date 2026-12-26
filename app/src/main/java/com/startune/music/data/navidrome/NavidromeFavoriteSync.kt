package com.startune.music.data.navidrome

import com.startune.music.data.database.FavoritesDao
import com.startune.music.data.database.FavoritesEntity
import com.startune.music.data.network.navidrome.NavidromeApiService
import com.startune.music.data.network.navidrome.SubsonicApiException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import timber.log.Timber
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

/**
 * Three-way favourite diff between Startune ([localFavorites]), one server account
 * ([remoteFavorites]) and the state both agreed on after the last sync ([baseline]).
 * Every set holds server song ids of that one account; ids outside [knownIds] (songs
 * not in the unified library, for example because their folder is excluded) are never
 * touched. [protectedPendingIds] (queued or in-flight local toggles) keep their local
 * state, so a merge never resurrects an unlike made offline.
 *
 * Without a baseline the first link merges: local likes are pushed as stars and server
 * stars are pulled as likes, and nothing is removed on either side.
 */
internal data class NavidromeFavoriteSyncDiff(
    val addLocally: Set<String>,
    val removeLocally: Set<String>,
    val addRemotely: Set<String>,
    val removeRemotely: Set<String>,
    val resultingFavorites: Set<String>
)

internal fun computeNavidromeFavoriteSyncDiff(
    knownIds: Set<String>,
    localFavorites: Set<String>,
    remoteFavorites: Set<String>,
    baseline: Set<String>?,
    protectedPendingIds: Set<String> = emptySet()
): NavidromeFavoriteSyncDiff {
    val scopedLocal = localFavorites.intersect(knownIds)
    val scopedRemote = remoteFavorites.intersect(knownIds)

    if (baseline == null) {
        val remoteOnly = (scopedRemote - scopedLocal) - protectedPendingIds
        val localOnly = (scopedLocal - scopedRemote) - protectedPendingIds
        return NavidromeFavoriteSyncDiff(
            addLocally = remoteOnly,
            removeLocally = emptySet(),
            addRemotely = localOnly,
            removeRemotely = emptySet(),
            resultingFavorites = scopedLocal + remoteOnly
        )
    }

    val scopedBaseline = baseline.intersect(knownIds)
    val addedRemotely = (scopedRemote - scopedBaseline) - protectedPendingIds
    val removedRemotely = (scopedBaseline - scopedRemote) - protectedPendingIds
    val addedLocally = (scopedLocal - scopedBaseline) - protectedPendingIds
    val removedLocally = (scopedBaseline - scopedLocal) - protectedPendingIds

    val addLocally = addedRemotely - scopedLocal
    val removeLocally = removedRemotely.intersect(scopedLocal) - addedLocally
    val addRemotely = addedLocally - scopedRemote
    val removeRemotely = removedLocally.intersect(scopedRemote) - addedRemotely

    return NavidromeFavoriteSyncDiff(
        addLocally = addLocally,
        removeLocally = removeLocally,
        addRemotely = addRemotely,
        removeRemotely = removeRemotely,
        resultingFavorites = (scopedLocal + addLocally) - removeLocally
    )
}

/** Binds a local toggle to the account session it was made in. */
internal data class NavidromeFavoriteMutationToken(
    val sessionGen: Long,
    val mutationGen: Long
)

/**
 * Per-id result of a favourite push.
 *
 * @property applied The server took the change.
 * @property refused The server answered and rejected the change; it is dropped, not
 *   retried, and the next sync brings Startune back to the server state.
 * @property retry Not delivered (network, HTTP or auth failure, or the account was
 *   switched off meanwhile); queued for the next sync. The local favourite is kept.
 */
internal data class NavidromeFavoritePushOutcome(
    val applied: Set<String> = emptySet(),
    val refused: Set<String> = emptySet(),
    val retry: Set<String> = emptySet(),
    val lastError: Throwable? = null
)

/** The server side of [NavidromeFavoriteSync], faked in tests. */
internal interface NavidromeFavoriteRemote {
    suspend fun setFavorite(
        ids: List<String>,
        favorite: Boolean,
        isCurrent: () -> Boolean
    ): NavidromeFavoritePushOutcome

    /** Every starred song on the server, mapped to its starred time when reported. */
    suspend fun fetchFavorites(isCurrent: () -> Boolean): Result<Map<String, Long?>>
}

/**
 * Subsonic star and unstar with repeated id parameters, in batches that keep the
 * request URL well under server limits, and getStarred2 for the pull.
 *
 * A Subsonic error is the server refusing the change: it is dropped, not retried.
 * Some servers fail a whole batch for one unknown id, so a refused batch is retried
 * one id at a time to find the culprits. Network, HTTP and authentication failures
 * stop the push and keep the remaining ids queued.
 */
internal class SubsonicFavoriteRemote(
    private val api: NavidromeApiService
) : NavidromeFavoriteRemote {

    override suspend fun setFavorite(
        ids: List<String>,
        favorite: Boolean,
        isCurrent: () -> Boolean
    ): NavidromeFavoritePushOutcome {
        val applied = HashSet<String>()
        val refused = HashSet<String>()
        val retry = HashSet<String>()
        var lastError: Throwable? = null
        val queue = ArrayDeque(ids.chunked(BATCH_SIZE))

        while (queue.isNotEmpty() && isCurrent()) {
            val chunk = queue.removeFirst()
            val error = (if (favorite) api.starSongs(chunk) else api.unstarSongs(chunk))
                .exceptionOrNull()
            when {
                error == null -> applied.addAll(chunk)
                isRetryableFavoriteFailure(error) -> {
                    lastError = error
                    retry.addAll(chunk)
                    break
                }
                chunk.size > 1 -> chunk.asReversed().forEach { queue.addFirst(listOf(it)) }
                else -> {
                    lastError = error
                    refused.addAll(chunk)
                }
            }
        }
        queue.forEach(retry::addAll)
        return NavidromeFavoritePushOutcome(
            applied = applied,
            refused = refused,
            retry = retry,
            lastError = lastError
        )
    }

    override suspend fun fetchFavorites(isCurrent: () -> Boolean): Result<Map<String, Long?>> =
        api.getStarred2()

    private companion object {
        const val BATCH_SIZE = 100
    }
}

/**
 * Whether a failed favourite push should stay queued. Only a Subsonic error about the
 * request itself is final; credential errors say nothing about the song and are
 * retried later, once the sign-in is fixed.
 */
internal fun isRetryableFavoriteFailure(error: Throwable): Boolean =
    error !is SubsonicApiException || error.code in AUTH_ERROR_CODES

private val AUTH_ERROR_CODES = setOf(40, 41, 42, 43, 44)

/** Stored sync state of one account: baseline and queued offline toggles. */
internal data class NavidromeFavoriteSyncState(
    val baseline: Set<String>? = null,
    val pendingAdds: Set<String> = emptySet(),
    val pendingRemoves: Set<String> = emptySet()
)

/**
 * One JSON file per account in the no-backup directory. The file holds server song
 * ids only, no credentials, and the file name carries only the hashed account id, so
 * removing an account deletes exactly its own state and a restored backup never
 * claims a baseline this device did not earn.
 */
internal class NavidromeFavoriteSyncStore(private val directory: File) {

    fun load(accountId: String): NavidromeFavoriteSyncState {
        val file = fileFor(accountId) ?: return NavidromeFavoriteSyncState()
        val raw = runCatching { file.readText() }.getOrNull() ?: return NavidromeFavoriteSyncState()
        val json = runCatching { JSONObject(raw) }.getOrNull() ?: return NavidromeFavoriteSyncState()
        return NavidromeFavoriteSyncState(
            baseline = if (json.optBoolean(KEY_HAS_BASELINE, false)) {
                json.optJSONArray(KEY_BASELINE).toStringSet()
            } else {
                null
            },
            pendingAdds = json.optJSONArray(KEY_PENDING_ADDS).toStringSet(),
            pendingRemoves = json.optJSONArray(KEY_PENDING_REMOVES).toStringSet()
        )
    }

    fun save(accountId: String, state: NavidromeFavoriteSyncState) {
        val file = fileFor(accountId) ?: return
        val json = JSONObject()
            .put(KEY_HAS_BASELINE, state.baseline != null)
            .put(KEY_BASELINE, JSONArray(state.baseline.orEmpty().sorted()))
            .put(KEY_PENDING_ADDS, JSONArray(state.pendingAdds.sorted()))
            .put(KEY_PENDING_REMOVES, JSONArray(state.pendingRemoves.sorted()))
        writeAtomically(file, json.toString())
    }

    fun clear(accountId: String) {
        fileFor(accountId)?.delete()
    }

    private fun fileFor(accountId: String): File? =
        accountId.takeIf { NavidromeAccountKey.isAccountId(it) }
            ?.let { File(directory, "$it-favorites.json") }

    private fun JSONArray?.toStringSet(): Set<String> {
        if (this == null) return emptySet()
        return (0 until length()).mapNotNull { optString(it).takeIf(String::isNotBlank) }.toSet()
    }

    private companion object {
        const val KEY_HAS_BASELINE = "has_baseline"
        const val KEY_BASELINE = "baseline"
        const val KEY_PENDING_ADDS = "pending_adds"
        const val KEY_PENDING_REMOVES = "pending_removes"
    }
}

/** Writes [content] to [file] through a temp file and rename, so a crash keeps the old state. */
internal fun writeAtomically(file: File, content: String) {
    file.parentFile?.mkdirs()
    val temp = File(file.parentFile, file.name + ".tmp")
    temp.writeText(content)
    if (!temp.renameTo(file)) {
        file.writeText(content)
        temp.delete()
    }
}

/**
 * Two-way sync of Liked songs with the stars of one Navidrome or Subsonic account.
 * Adapted from upstream's favourite sync engine, kept Navidrome-only so Jellyfin
 * favourite sync is untouched.
 *
 * Local toggles are recorded under [withLocalLock] together with the Room write and
 * then pushed; failed pushes wait in the pending add and remove sets, newest toggle
 * per song wins, and the local favourite is never lost. [sync] pushes those first,
 * pulls the server stars and applies [computeNavidromeFavoriteSyncDiff] against the
 * baseline stored after the previous sync. A session counter, bumped when the account
 * is switched off or removed, makes in-flight work discard its results.
 */
internal class NavidromeFavoriteSync(
    private val accountId: String,
    private val remote: NavidromeFavoriteRemote,
    private val store: NavidromeFavoriteSyncStore,
    private val favoritesDao: FavoritesDao,
    /** Server song id to unified song id, for this account's songs in the library. */
    private val loadMappings: suspend () -> Map<String, Long>,
    private val isCurrentAccount: () -> Boolean
) {
    private val syncMutex = Mutex()
    private val localMutex = Mutex()
    private val sessionGeneration = AtomicLong(0L)
    private val mutationGeneration = AtomicLong(0L)
    private val inFlight = ConcurrentHashMap<String, Pair<Long, Boolean>>()

    /** Serializes a local favourite write with [sync]'s read, diff and apply step. */
    suspend fun <T> withLocalLock(block: suspend () -> T): T = localMutex.withLock { block() }

    /** Ends the current session: in-flight pushes and syncs discard their results. */
    fun beginNewSession() {
        sessionGeneration.incrementAndGet()
        inFlight.clear()
    }

    /**
     * Records a local toggle synchronously before awaiting the network, binding the
     * pending push to the current session so neither an in-flight [sync] nor switching
     * the account off can misapply it.
     */
    fun recordLocalMutation(serverSongId: String, isFavorite: Boolean): NavidromeFavoriteMutationToken? {
        if (!isCurrentAccount() || serverSongId.isBlank()) return null
        val gen = mutationGeneration.incrementAndGet()
        inFlight[serverSongId] = gen to isFavorite
        return NavidromeFavoriteMutationToken(sessionGeneration.get(), gen)
    }

    fun clearLocalMutation(
        serverSongId: String,
        isFavorite: Boolean,
        token: NavidromeFavoriteMutationToken
    ) {
        inFlight.remove(serverSongId, token.mutationGen to isFavorite)
    }

    suspend fun pushChange(
        serverSongId: String,
        isFavorite: Boolean,
        recordedToken: NavidromeFavoriteMutationToken? = null
    ) {
        val token = recordedToken ?: recordLocalMutation(serverSongId, isFavorite) ?: return
        try {
            if (!isCurrent(token)) return
            syncMutex.withLock {
                withContext(Dispatchers.IO) {
                    if (!isCurrent(token)) return@withContext
                    // Skip superseded pushes when the song was toggled again while waiting.
                    val latest = inFlight[serverSongId]
                    if (latest != null && latest.first != token.mutationGen) return@withContext

                    val outcome = remote.setFavorite(listOf(serverSongId), isFavorite) {
                        isCurrent(token)
                    }
                    if (!isCurrent(token)) return@withContext

                    val state = store.load(accountId)
                    if (serverSongId in outcome.retry) {
                        Timber.w(
                            outcome.lastError,
                            "$TAG: Failed pushing favourite=$isFavorite; queueing retry"
                        )
                        store.save(accountId, state.queue(serverSongId, isFavorite))
                    } else {
                        // Applied, or refused and dropped: the server answer is final, so
                        // the baseline takes the requested state and the next pull settles it.
                        if (serverSongId in outcome.refused) {
                            Timber.w(
                                outcome.lastError,
                                "$TAG: Server refused favourite=$isFavorite; dropped"
                            )
                        }
                        store.save(
                            accountId,
                            state.copy(
                                baseline = state.baseline?.let { baseline ->
                                    if (isFavorite) baseline + serverSongId else baseline - serverSongId
                                },
                                pendingAdds = state.pendingAdds - serverSongId,
                                pendingRemoves = state.pendingRemoves - serverSongId
                            )
                        )
                    }
                }
            }
        } finally {
            inFlight.remove(serverSongId, token.mutationGen to isFavorite)
        }
    }

    suspend fun sync(): Result<Unit> {
        val sessionGen = sessionGeneration.get()
        if (!isCurrentAccount()) return Result.success(Unit)
        val isCurrent = { isSessionCurrent(sessionGen) }

        return syncMutex.withLock {
            withContext(Dispatchers.IO) {
                try {
                    if (!isCurrent()) return@withContext Result.success(Unit)
                    var state = store.load(accountId)
                    val pendingAdds = state.pendingAdds.toMutableSet()
                    val pendingRemoves = state.pendingRemoves.toMutableSet()
                    var baseline = state.baseline?.toMutableSet()

                    // 1. Flush queued offline changes first, for this account only.
                    val stillPending = HashSet<String>()
                    for (favorite in booleanArrayOf(true, false)) {
                        val queue = if (favorite) pendingAdds else pendingRemoves
                        val toSend = queue.filter { id ->
                            val busy = inFlight.containsKey(id)
                            if (busy) stillPending.add(id)
                            !busy
                        }
                        if (toSend.isEmpty()) continue
                        val outcome = remote.setFavorite(toSend, favorite, isCurrent)
                        if (!isCurrent()) return@withContext Result.success(Unit)
                        (outcome.applied + outcome.refused).forEach { id ->
                            queue.remove(id)
                            if (favorite) baseline?.add(id) else baseline?.remove(id)
                        }
                        stillPending.addAll(outcome.retry)
                    }
                    state = NavidromeFavoriteSyncState(baseline, pendingAdds, pendingRemoves)

                    // 2. Pull the server stars.
                    val remoteFavorites = remote.fetchFavorites(isCurrent).getOrElse { error ->
                        if (isCurrent()) store.save(accountId, state)
                        Timber.w(error, "$TAG: Failed fetching server favourites")
                        return@withContext Result.failure(error)
                    }
                    if (!isCurrent()) return@withContext Result.success(Unit)

                    // 3. Map this account's songs in the library. With none yet, for
                    // example while the folder is excluded or the first library sync is
                    // still running, no baseline is set, so the first link still merges
                    // later and hidden songs keep their likes untouched.
                    val mappings = loadMappings()
                    if (mappings.isEmpty()) {
                        store.save(accountId, state)
                        return@withContext Result.success(Unit)
                    }

                    // 4. Snapshot local favourites and in-flight toggles, diff, and apply
                    // Room updates under the local lock.
                    val (diff, agreedFavorites) = localMutex.withLock {
                        if (!isCurrent()) return@withContext Result.success(Unit)

                        val allLocalFavIds = favoritesDao.getFavoriteSongIdsOnce().toHashSet()
                        val localFavorites = mappings.filterValues { it in allLocalFavIds }.keys

                        val computed = computeNavidromeFavoriteSyncDiff(
                            knownIds = mappings.keys,
                            localFavorites = localFavorites,
                            remoteFavorites = remoteFavorites.keys,
                            baseline = baseline,
                            protectedPendingIds = stillPending + inFlight.keys
                        )

                        val agreed = computed.resultingFavorites.toMutableSet()
                        val now = System.currentTimeMillis()
                        val adds = ArrayList<FavoritesEntity>(computed.addLocally.size)
                        computed.addLocally.forEach { id ->
                            if (inFlight.containsKey(id)) {
                                agreed.remove(id)
                                return@forEach
                            }
                            val songId = mappings[id] ?: return@forEach
                            adds += FavoritesEntity(
                                songId = songId,
                                isFavorite = true,
                                timestamp = remoteFavorites[id]?.takeIf { it > 0L } ?: now
                            )
                        }
                        val removes = ArrayList<Long>(computed.removeLocally.size)
                        computed.removeLocally.forEach { id ->
                            if (inFlight.containsKey(id)) {
                                agreed.add(id)
                                return@forEach
                            }
                            removes += mappings[id] ?: return@forEach
                        }
                        if (adds.isNotEmpty() || removes.isNotEmpty()) {
                            favoritesDao.applyFavoriteChanges(adds, removes)
                        }
                        computed to agreed
                    }

                    // 5. Push local changes to the server; queue failures for retry.
                    // Refused ids stay in the baseline, so the next sync takes the
                    // server state back.
                    for (favorite in booleanArrayOf(true, false)) {
                        val ids = if (favorite) diff.addRemotely else diff.removeRemotely
                        val toSend = ids.filterNot { inFlight.containsKey(it) }
                        if (toSend.isEmpty()) continue
                        val outcome = remote.setFavorite(toSend, favorite, isCurrent)
                        if (!isCurrent()) return@withContext Result.success(Unit)
                        outcome.retry.forEach { id ->
                            state = state.queue(id, favorite)
                            if (favorite) agreedFavorites.remove(id) else agreedFavorites.add(id)
                        }
                    }

                    if (!isCurrent()) return@withContext Result.success(Unit)
                    store.save(
                        accountId,
                        NavidromeFavoriteSyncState(
                            baseline = agreedFavorites,
                            pendingAdds = state.pendingAdds,
                            pendingRemoves = state.pendingRemoves
                        )
                    )
                    Timber.d(
                        "$TAG: Favourites synced (+${diff.addLocally.size}/" +
                            "-${diff.removeLocally.size} local, " +
                            "+${diff.addRemotely.size}/-${diff.removeRemotely.size} remote)"
                    )
                    Result.success(Unit)
                } catch (e: Exception) {
                    if (e is CancellationException) throw e
                    Timber.e(e, "$TAG: Failed to sync favourites for account $accountId")
                    Result.failure(e)
                }
            }
        }
    }

    private fun isCurrent(token: NavidromeFavoriteMutationToken): Boolean =
        isSessionCurrent(token.sessionGen)

    private fun isSessionCurrent(sessionGen: Long): Boolean =
        isCurrentAccount() && sessionGeneration.get() == sessionGen

    /** Queues [id] for retry; the newest toggle replaces any older one for the same song. */
    private fun NavidromeFavoriteSyncState.queue(
        id: String,
        favorite: Boolean
    ): NavidromeFavoriteSyncState = if (favorite) {
        copy(pendingAdds = pendingAdds + id, pendingRemoves = pendingRemoves - id)
    } else {
        copy(pendingAdds = pendingAdds - id, pendingRemoves = pendingRemoves + id)
    }

    private companion object {
        const val TAG = "NavidromeFavorites"
    }
}
