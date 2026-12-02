package com.startune.music.data.playlist

import com.startune.music.data.DailyMixManager
import com.startune.music.data.model.MixRule
import com.startune.music.data.model.Playlist
import com.startune.music.data.model.fromPlaylistSource
import com.startune.music.data.preferences.PlaylistPreferencesRepository
import com.startune.music.data.repository.MusicRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Keeps user-created rule-based mixes up to date in storage without requiring
 * the user to open each mix's detail screen first.
 */
@Singleton
class UserMixRefresher @Inject constructor(
    private val playlistPreferencesRepository: PlaylistPreferencesRepository,
    private val musicRepository: MusicRepository,
    private val dailyMixManager: DailyMixManager
) {
    private val refreshScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val refreshMutex = Mutex()
    private val pendingLock = Any()

    private var refreshRequested = false
    private var pendingAllRules = false
    private val pendingRules = mutableSetOf<MixRule>()
    private var refreshJob: Job? = null

    /**
     * Schedules a coalesced background refresh for rule-based mixes.
     *
     * @param rules subset of [MixRule]s to refresh, or `null` to refresh all rules.
     */
    fun requestRefresh(rules: Set<MixRule>? = null) {
        val shouldLaunch = synchronized(pendingLock) {
            refreshRequested = true
            if (rules == null) {
                pendingAllRules = true
                pendingRules.clear()
            } else if (!pendingAllRules) {
                pendingRules.addAll(rules)
            }
            refreshJob?.isActive != true
        }
        if (!shouldLaunch) return

        refreshJob = refreshScope.launch {
            while (true) {
                val filter: Set<MixRule>?
                val hasWork = synchronized(pendingLock) {
                    if (!refreshRequested) {
                        filter = null
                        false
                    } else {
                        refreshRequested = false
                        filter = if (pendingAllRules) null else pendingRules.toSet()
                        pendingAllRules = false
                        pendingRules.clear()
                        true
                    }
                }
                if (!hasWork) break
                runCatching {
                    refreshAllMixes(rulesFilter = filter)
                }.onFailure { throwable ->
                    Timber.tag(TAG).e(throwable, "Failed to refresh user mixes")
                }
            }
        }
    }

    /**
     * Refreshes all stored rule-based mixes matching [rulesFilter] (or all rule-based
     * mixes when `null`). Library, engagement, and favorite inputs are fetched at most
     * once per pass, and playlists whose song list did not change are left untouched.
     *
     * @return number of mixes updated in storage.
     */
    suspend fun refreshAllMixes(
        rulesFilter: Set<MixRule>? = null,
        now: Long = System.currentTimeMillis()
    ): Int = refreshMutex.withLock {
        val targetMixes = playlistPreferencesRepository.getPlaylistsOnce().filter { playlist ->
            val rule = MixRule.fromPlaylistSource(playlist.source)
            rule != null && (rulesFilter == null || rule in rulesFilter)
        }
        if (targetMixes.isEmpty()) return@withLock 0

        val allSongs = musicRepository.getAllSongsOnce()
        if (allSongs.isEmpty()) return@withLock 0

        val engagements = dailyMixManager.getAllEngagementStats()
        val needsFavorites = targetMixes.any {
            MixRule.fromPlaylistSource(it.source) == MixRule.FORGOTTEN_FAVORITES
        }
        val favoriteIds = if (needsFavorites) {
            musicRepository.getFavoriteSongIdsOnce()
        } else {
            emptySet()
        }

        var updatedCount = 0
        for (playlist in targetMixes) {
            val rule = MixRule.fromPlaylistSource(playlist.source) ?: continue
            val updated = computeAndPersistIfChanged(
                playlist = playlist,
                rule = rule,
                allSongs = allSongs,
                engagements = engagements,
                favoriteIds = favoriteIds,
                now = now
            )
            if (updated !== playlist) {
                updatedCount++
            }
        }
        updatedCount
    }

    /**
     * Refreshes a single rule-based mix if its computed song list changed.
     */
    suspend fun refreshMixIfNeeded(
        playlist: Playlist,
        now: Long = System.currentTimeMillis()
    ): Playlist = refreshMutex.withLock {
        val rule = MixRule.fromPlaylistSource(playlist.source) ?: return@withLock playlist
        val allSongs = musicRepository.getAllSongsOnce()
        if (allSongs.isEmpty()) return@withLock playlist

        val engagements = dailyMixManager.getAllEngagementStats()
        val favoriteIds = if (rule == MixRule.FORGOTTEN_FAVORITES) {
            musicRepository.getFavoriteSongIdsOnce()
        } else {
            emptySet()
        }
        computeAndPersistIfChanged(
            playlist = playlist,
            rule = rule,
            allSongs = allSongs,
            engagements = engagements,
            favoriteIds = favoriteIds,
            now = now
        )
    }

    private suspend fun computeAndPersistIfChanged(
        playlist: Playlist,
        rule: MixRule,
        allSongs: List<com.startune.music.data.model.Song>,
        engagements: Map<String, DailyMixManager.SongEngagementStats>,
        favoriteIds: Set<String>,
        now: Long
    ): Playlist {
        val excludedIds = playlistPreferencesRepository.getMixRemovedSongIds(playlist.id)
        val targetCount = playlist.mixSongCount ?: DEFAULT_MIX_SONG_COUNT
        val refreshedSongIds = MixBuilder.buildSongIds(
            rule = rule,
            allSongs = allSongs,
            engagements = engagements,
            favoriteIds = favoriteIds,
            now = now,
            limit = targetCount + excludedIds.size,
            artistIds = playlist.mixArtistIds ?: emptyList(),
            genreNames = playlist.mixGenres ?: emptyList()
        ).filterNot { it in excludedIds }.take(targetCount)

        if (refreshedSongIds == playlist.songIds) return playlist

        val refreshedPlaylist = playlist.copy(
            songIds = refreshedSongIds,
            lastModified = now
        )
        playlistPreferencesRepository.updatePlaylist(refreshedPlaylist)
        return refreshedPlaylist
    }

    companion object {
        private const val TAG = "UserMixRefresher"
        const val DEFAULT_MIX_SONG_COUNT = 60
    }
}
