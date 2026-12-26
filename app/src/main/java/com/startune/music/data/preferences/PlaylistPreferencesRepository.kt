package com.startune.music.data.preferences

import com.startune.music.data.database.LocalPlaylistDao
import com.startune.music.data.database.TransitionDao
import com.startune.music.data.model.Playlist
import com.startune.music.data.database.toEntity
import com.startune.music.data.database.toPlaylist
import com.startune.music.data.model.isMix
import com.startune.music.data.model.SortOption
import com.startune.music.data.playlist.mergeVisiblePlaylistOrder
import com.startune.music.data.navidrome.NavidromeAppPlaylistIds
import com.startune.music.data.navidrome.NavidromeAppPlaylistRef
import com.startune.music.data.navidrome.NavidromePlaylistWriteBack
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import javax.inject.Provider
import kotlin.coroutines.AbstractCoroutineContextElement
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PlaylistPreferencesRepository @Inject constructor(
    private val localPlaylistDao: LocalPlaylistDao,
    private val userPreferencesRepository: UserPreferencesRepository,
    private val transitionDao: TransitionDao,
    // Lazy: write-back reads playlists through this repository, so it is only
    // resolved when a mirrored Navidrome playlist actually changes.
    private val navidromeWriteBackProvider: Provider<NavidromePlaylistWriteBack>? = null
) {
    /** Marks writes that mirror a server or restore a backup, never local edits. */
    private class WriteBackSuppressed : AbstractCoroutineContextElement(Key) {
        companion object Key : CoroutineContext.Key<WriteBackSuppressed>
    }

    /** Runs [block] without queueing Navidrome playlist write-back for its writes. */
    suspend fun <T> withoutWriteBack(block: suspend () -> T): T =
        withContext(WriteBackSuppressed()) { block() }

    private suspend fun writeBack(): NavidromePlaylistWriteBack? =
        if (currentCoroutineContext()[WriteBackSuppressed] != null) {
            null
        } else {
            navidromeWriteBackProvider?.get()
        }

    /** Write-back only for mirrored Navidrome playlists; local playlists stay local. */
    private suspend fun writeBackFor(playlistId: String): NavidromePlaylistWriteBack? =
        if (NavidromeAppPlaylistIds.isServerPlaylist(playlistId)) writeBack() else null

    private val migrationMutex = Mutex()
    @Volatile
    private var migrationChecked = false

    val userPlaylistsFlow: Flow<List<Playlist>> = localPlaylistDao.observePlaylistsWithSongs()
        .onStart { ensureMigratedIfNeeded() }
        .map { rows ->
            rows.map { row ->
                row.playlist.toPlaylist(
                    songIds = row.songs.sortedBy { it.sortOrder }.map { it.songId }
                )
            }
        }

    val playlistSongOrderModesFlow: Flow<Map<String, String>> =
        userPreferencesRepository.playlistSongOrderModesFlow
    val playlistsSortOptionFlow: Flow<String> = userPreferencesRepository.playlistsSortOptionFlow

    suspend fun createPlaylist(
        name: String,
        songIds: List<String> = emptyList(),
        isQueueGenerated: Boolean = false,
        coverImageUri: String? = null,
        coverColorArgb: Int? = null,
        coverIconName: String? = null,
        coverShapeType: String? = null,
        coverShapeDetail1: Float? = null,
        coverShapeDetail2: Float? = null,
        coverShapeDetail3: Float? = null,
        coverShapeDetail4: Float? = null,
        customId: String? = null,
        source: String = "LOCAL",
        mixSongCount: Int? = null,
        mixArtistIds: List<Long>? = null,
        mixGenres: List<String>? = null
    ): Playlist {
        ensureMigratedIfNeeded()
        val now = System.currentTimeMillis()
        val newPlaylist = Playlist(
            id = customId ?: UUID.randomUUID().toString(),
            name = name,
            songIds = songIds,
            createdAt = now,
            lastModified = now,
            isQueueGenerated = isQueueGenerated,
            coverImageUri = coverImageUri,
            coverColorArgb = coverColorArgb,
            coverIconName = coverIconName,
            coverShapeType = coverShapeType,
            coverShapeDetail1 = coverShapeDetail1,
            coverShapeDetail2 = coverShapeDetail2,
            coverShapeDetail3 = coverShapeDetail3,
            coverShapeDetail4 = coverShapeDetail4,
            source = source,
            mixSongCount = mixSongCount,
            mixArtistIds = mixArtistIds,
            mixGenres = mixGenres,
        )
        localPlaylistDao.upsertPlaylist(newPlaylist.toEntity())
        localPlaylistDao.replacePlaylistSongs(newPlaylist.id, newPlaylist.songIds)
        if (NavidromeAppPlaylistIds.parse(newPlaylist.id) is NavidromeAppPlaylistRef.Pending) {
            writeBack()?.enqueueCreate(newPlaylist.id)
        }
        return newPlaylist
    }

    suspend fun deletePlaylist(playlistId: String) {
        ensureMigratedIfNeeded()
        // A read-only server playlist stays; other mirrored playlists queue their
        // server deletion before the local copy goes.
        val writeBack = writeBackFor(playlistId)
        if (writeBack != null && !writeBack.onAppPlaylistDeleted(playlistId)) return
        localPlaylistDao.deletePlaylist(playlistId)
        transitionDao.deleteRulesForPlaylist(playlistId)
        clearPlaylistSongOrderMode(playlistId)
    }

    suspend fun renamePlaylist(playlistId: String, newName: String) {
        ensureMigratedIfNeeded()
        val writeBack = writeBackFor(playlistId)
        if (writeBack != null && !writeBack.canEdit(playlistId)) return
        val rename: suspend () -> Unit = {
            val existing = userPlaylistsFlow.first().find { it.id == playlistId }
            if (existing != null) {
                val updated = existing.copy(
                    name = newName,
                    lastModified = System.currentTimeMillis()
                )
                localPlaylistDao.upsertPlaylist(updated.toEntity())
            }
        }
        if (writeBack != null) writeBack.trackEdits(listOf(playlistId), rename) else rename()
    }

    suspend fun updatePlaylist(playlist: Playlist) {
        ensureMigratedIfNeeded()
        val writeBack = writeBackFor(playlist.id)
        val update: suspend () -> Unit = {
            val previousIds = localPlaylistDao.observePlaylistSongs(playlist.id).first()
                .mapTo(HashSet()) { it.songId }
            var effective = playlist
            if (writeBack != null && !writeBack.canEdit(playlist.id)) {
                // Read-only on its server: name and songs stay as the server has them,
                // local-only fields like the cover can still change.
                val existing = userPlaylistsFlow.first().find { it.id == playlist.id }
                if (existing != null) {
                    effective = playlist.copy(name = existing.name, songIds = existing.songIds)
                }
            }
            val updated = effective.copy(lastModified = System.currentTimeMillis())
            localPlaylistDao.upsertPlaylist(updated.toEntity())
            localPlaylistDao.replacePlaylistSongs(updated.id, updated.songIds)
            // Rules only go away once no copy of the track is left in the playlist.
            (previousIds - updated.songIds.toHashSet()).forEach { removedId ->
                transitionDao.deleteRulesForTrack(updated.id, removedId)
            }
        }
        if (writeBack != null) {
            writeBack.trackEdits(listOf(playlist.id), update)
        } else {
            update()
        }
    }

    suspend fun addSongsToPlaylist(playlistId: String, songIdsToAdd: List<String>) {
        ensureMigratedIfNeeded()
        val existing = userPlaylistsFlow.first().find { it.id == playlistId } ?: return
        if (existing.isMix) return
        val merged = (existing.songIds + songIdsToAdd).distinct()
        updatePlaylist(existing.copy(songIds = merged))
    }

    suspend fun addOrRemoveSongFromPlaylists(songId: String, playlistIds: List<String>): MutableList<String> {
        ensureMigratedIfNeeded()
        val currentPlaylists = userPlaylistsFlow.first()
        val removedPlaylistIds = mutableListOf<String>()

        currentPlaylists.forEach { playlist ->
            if (playlist.isMix) return@forEach
            val shouldContain = playlist.id in playlistIds
            val hasSong = songId in playlist.songIds
            when {
                shouldContain && !hasSong -> {
                    addSongsToPlaylist(playlist.id, listOf(songId))
                }
                !shouldContain && hasSong -> {
                    removeSongFromPlaylist(playlist.id, songId)
                    removedPlaylistIds.add(playlist.id)
                }
            }
        }
        return removedPlaylistIds
    }

    suspend fun removeSongFromPlaylist(playlistId: String, songIdToRemove: String) {
        ensureMigratedIfNeeded()
        val existing = userPlaylistsFlow.first().find { it.id == playlistId } ?: return
        if (existing.isMix) return
        updatePlaylist(existing.copy(songIds = existing.songIds.filterNot { it == songIdToRemove }))
    }

    suspend fun getMixRemovedSongIds(playlistId: String): Set<String> =
        userPreferencesRepository.getMixRemovedSongIds(playlistId)

    suspend fun addMixRemovedSongIds(playlistId: String, songIds: Collection<String>) =
        userPreferencesRepository.addMixRemovedSongIds(playlistId, songIds)

    suspend fun clearMixRemovedSongIds(playlistId: String) =
        userPreferencesRepository.clearMixRemovedSongIds(playlistId)

    /**
     * Saves a new order for the songs the playlist currently shows. Songs that are missing
     * from [newSongOrderIds] because they are unavailable right now keep their positions.
     *
     * @return the full saved order, or null when the playlist can't be reordered or
     * [newSongOrderIds] doesn't match the playlist's stored songs.
     */
    suspend fun reorderSongsInPlaylist(playlistId: String, newSongOrderIds: List<String>): List<String>? {
        ensureMigratedIfNeeded()
        val existing = userPlaylistsFlow.first().find { it.id == playlistId } ?: return null
        if (existing.isMix) return null
        val merged = mergeVisiblePlaylistOrder(existing.songIds, newSongOrderIds) ?: return null
        if (merged != existing.songIds) {
            updatePlaylist(existing.copy(songIds = merged))
        }
        return merged
    }

    suspend fun setPlaylistSongOrderMode(playlistId: String, modeValue: String) =
        userPreferencesRepository.setPlaylistSongOrderMode(playlistId, modeValue)

    suspend fun clearPlaylistSongOrderMode(playlistId: String) =
        userPreferencesRepository.clearPlaylistSongOrderMode(playlistId)

    suspend fun setPlaylistSongOrderModes(modes: Map<String, String>) =
        userPreferencesRepository.setPlaylistSongOrderModes(modes)

    suspend fun setPlaylistsSortOption(optionKey: String) =
        userPreferencesRepository.setPlaylistsSortOption(optionKey)

    suspend fun getPlaylistsOnce(): List<Playlist> {
        ensureMigratedIfNeeded()
        return userPlaylistsFlow.first()
    }

    suspend fun replaceAllPlaylists(playlists: List<Playlist>) {
        // Restoring a backup is not a playlist edit; the server state wins on sync.
        withoutWriteBack { replaceAllPlaylistsInternal(playlists) }
    }

    private suspend fun replaceAllPlaylistsInternal(playlists: List<Playlist>) {
        ensureMigratedIfNeeded()
        localPlaylistDao.replaceAllPlaylistsTransactional(
            playlists.map { playlist -> playlist.toEntity() to playlist.songIds }
        )
        userPreferencesRepository.clearLegacyUserPlaylists()
    }

    suspend fun replacePlaylistSongs(playlistId: String, songIds: List<String>): Boolean {
        ensureMigratedIfNeeded()
        val writeBack = writeBackFor(playlistId)
        if (writeBack != null && !writeBack.canEdit(playlistId)) return false
        var replaced = false
        val replace: suspend () -> Unit = {
            replaced = localPlaylistDao.replaceSongsOfExistingPlaylist(playlistId, songIds)
        }
        if (writeBack != null) writeBack.trackEdits(listOf(playlistId), replace) else replace()
        return replaced
    }

    suspend fun removeSongFromAllPlaylists(songId: String) {
        ensureMigratedIfNeeded()
        val playlists = userPlaylistsFlow.first()
        playlists.forEach { playlist ->
            if (songId in playlist.songIds) {
                updatePlaylist(
                    playlist.copy(
                        songIds = playlist.songIds.filterNot { it == songId }
                    )
                )
            }
        }
    }

    suspend fun resetPlaylistPreferencesToDefaults() {
        setPlaylistSongOrderModes(emptyMap())
        setPlaylistsSortOption(SortOption.PlaylistNameAZ.storageKey)
    }

    private suspend fun ensureMigratedIfNeeded() {
        if (migrationChecked) return
        migrationMutex.withLock {
            if (migrationChecked) return
            val roomCount = localPlaylistDao.getPlaylistCount()
            if (roomCount == 0) {
                val legacy = userPreferencesRepository.getLegacyUserPlaylistsOnce()
                legacy.forEach { playlist ->
                    localPlaylistDao.upsertPlaylist(playlist.toEntity())
                    localPlaylistDao.replacePlaylistSongs(playlist.id, playlist.songIds)
                }
                if (legacy.isNotEmpty()) {
                    userPreferencesRepository.clearLegacyUserPlaylists()
                }
            }
            migrationChecked = true
        }
    }
}
