package com.startune.music.data.navidrome

import android.content.Context
import com.startune.music.R
import com.startune.music.data.database.AlbumEntity
import com.startune.music.data.database.FavoritesDao
import com.startune.music.data.database.ArtistEntity
import com.startune.music.data.database.MusicDao
import com.startune.music.data.database.NavidromeDao
import com.startune.music.data.database.NavidromePlaylistEntity
import com.startune.music.data.database.NavidromeSongEntity
import com.startune.music.data.database.SongArtistCrossRef
import com.startune.music.data.database.SongEntity
import com.startune.music.data.database.SourceType
import com.startune.music.data.database.toEntity
import com.startune.music.data.database.toSong
import com.startune.music.data.model.Lyrics
import com.startune.music.data.model.Song
import com.startune.music.data.navidrome.model.NavidromeMusicFolder
import com.startune.music.data.navidrome.model.NavidromeSong
import com.startune.music.data.network.navidrome.NavidromeApiService
import com.startune.music.data.network.navidrome.NavidromeResponseParser
import com.startune.music.data.network.navidrome.SubsonicLyricsSource
import com.startune.music.data.network.navidrome.preferredLyrics
import com.startune.music.data.repository.toAppLyrics
import com.startune.music.data.preferences.PlaylistPreferencesRepository
import com.startune.music.data.stream.BulkSyncResult
import com.startune.music.data.stream.CloudMusicUtils
import com.startune.music.utils.GenreParser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONObject
import timber.log.Timber
import java.io.File
import javax.inject.Provider
import java.util.concurrent.atomic.AtomicInteger

/**
 * One Navidrome/Subsonic account: its own API client, its own cached rows, its own sync.
 * Built by [NavidromeAccounts], never a singleton. The account record is the source of
 * truth for credentials, folder selection and sync markers; [record] is refreshed by the
 * manager whenever the store changes.
 */
class NavidromeRepository(
    initialRecord: NavidromeAccountRecord,
    private val api: NavidromeApiService,
    private val dao: NavidromeDao,
    private val musicDao: MusicDao,
    private val playlistPreferencesRepository: PlaylistPreferencesRepository,
    private val favoritesDao: FavoritesDao,
    /** No-backup directory for this account's sync state files. */
    private val syncStateDir: File,
    /** False while the Navidrome folder is excluded, so hidden songs are left alone. */
    private val isLibraryVisible: suspend () -> Boolean,
    private val context: Context,
    private val onRecordChanged: (NavidromeAccountRecord) -> Unit,
    private val isCurrentAccount: () -> Boolean,
    /** Lazy, so constructing repositories never constructs write-back. */
    private val playlistWriteBackProvider: Provider<NavidromePlaylistWriteBack>? = null
) {
    /** This account's API client, for playlist write-back. */
    internal val apiService: NavidromeApiService get() = api

    private val playlistWriteBack: NavidromePlaylistWriteBack?
        get() = playlistWriteBackProvider?.get()

    companion object {
        const val SYNC_THRESHOLD_MS = 24 * 60 * 60 * 1000L
        private const val TAG = "NavidromeRepo"
        private const val NAVIDROME_PARENT_DIRECTORY = "/Cloud/Navidrome"
        private const val NAVIDROME_GENRE = GenreParser.NAVIDROME_PLACEHOLDER
        const val LIBRARY_PLAYLIST_ID = "__library__"

        /** Songs asked of each radio step: more than needed, as hidden songs drop out. */
        private const val RADIO_FETCH_COUNT = 50
    }

    @Volatile
    var record: NavidromeAccountRecord = initialRecord
        private set

    val accountId: String get() = record.id
    val legacyIds: Boolean get() = record.legacyIds
    val username: String get() = record.credentials.username
    val serverUrl: String get() = record.credentials.normalizedServerUrl
    val summary: NavidromeAccountSummary get() = record.toSummary()

    /** Saved and switched on. There is no logout; there is disable and remove. */
    val isLoggedIn: Boolean get() = record.enabled

    private val _isLoggedInFlow = MutableStateFlow(initialRecord.enabled)
    val isLoggedInFlow: StateFlow<Boolean> = _isLoggedInFlow.asStateFlow()

    private val syncMutex = Mutex()

    /**
     * Liked songs of this account sync with its server stars. The mappings cover only
     * this account's unified songs, and none while the Navidrome folder is excluded,
     * so a star can never land on the wrong server or surface a hidden song.
     */
    internal val favoriteSync = NavidromeFavoriteSync(
        accountId = initialRecord.id,
        remote = SubsonicFavoriteRemote(api),
        store = NavidromeFavoriteSyncStore(syncStateDir),
        favoritesDao = favoritesDao,
        loadMappings = { favoriteMappings() },
        isCurrentAccount = { record.enabled && isCurrentAccount() }
    )

    private suspend fun favoriteMappings(): Map<String, Long> {
        if (!isLibraryVisible()) return emptyMap()
        val mappings = musicDao.getNavidromeSongUriMappingsWithUriPrefix(
            NavidromeSongUri.accountPrefix(accountId)
        )
        val result = HashMap<String, Long>(mappings.size)
        mappings.forEach { mapping ->
            NavidromeSongUri.parseId(mapping.contentUriString)?.let { result[it] = mapping.id }
        }
        if (legacyIds) {
            // Songs stored before the account-scoped URI rewrite belong to this account.
            musicDao.getAllNavidromeSongUriMappings().forEach { mapping ->
                val ref = NavidromeSongUri.parse(mapping.contentUriString) ?: return@forEach
                if (ref.accountId == null) result.putIfAbsent(ref.songId, mapping.id)
            }
        }
        return result
    }

    /** Serializes a local favourite write with favourite sync; see [NavidromeFavoriteSync]. */
    suspend fun <T> withLocalFavoriteLock(block: suspend () -> T): T =
        favoriteSync.withLocalLock(block)

    internal fun recordLocalFavoriteMutation(
        serverSongId: String,
        isFavorite: Boolean
    ): NavidromeFavoriteMutationToken? =
        favoriteSync.recordLocalMutation(serverSongId, isFavorite)

    internal fun clearLocalFavoriteMutation(
        serverSongId: String,
        isFavorite: Boolean,
        token: NavidromeFavoriteMutationToken
    ) = favoriteSync.clearLocalMutation(serverSongId, isFavorite, token)

    /** Stars or unstars [serverSongId] on this account's server, queueing on failure. */
    internal suspend fun pushFavoriteChange(
        serverSongId: String,
        isFavorite: Boolean,
        recordedToken: NavidromeFavoriteMutationToken? = null
    ) = favoriteSync.pushChange(serverSongId, isFavorite, recordedToken)

    /** Two-way favourite sync for this account; see [NavidromeFavoriteSync.sync]. */
    suspend fun syncFavorites(): Result<Unit> = favoriteSync.sync()

    /** Drops this account's stored favourite sync state, on account removal. */
    fun clearFavoriteSyncState() {
        favoriteSync.beginNewSession()
        NavidromeFavoriteSyncStore(syncStateDir).clear(accountId)
    }

    init {
        api.setCredentials(record.credentials, record.authMethod, record.capabilities)
        api.onAuthMethodChanged = { method ->
            if (record.authMethod != method) {
                updateRecord { it.copy(authMethod = method) }
            }
        }
        api.onCapabilitiesChanged = { capabilities ->
            if (record.capabilities != capabilities) {
                updateRecord { it.copy(capabilities = capabilities) }
            }
        }
    }

    /**
     * Probes this account's server for its OpenSubsonic extensions and caches
     * the answer in the record. Failing safe: an unreachable server or a plain
     * Subsonic one leaves the cached answer, or none, and every capability
     * check keeps the plain Subsonic behavior.
     */
    suspend fun refreshCapabilities() {
        if (!record.enabled) return
        api.serverCapabilities().onFailure { error ->
            if (error is CancellationException) throw error
            Timber.w(error, "$TAG: Capability probe failed for account $accountId")
        }
    }

    /** The streaming transcoding chosen for this account. */
    val transcodeProfile: NavidromeTranscodeProfile
        get() = record.transcodeProfile

    /** Sets this account's streaming transcoding; other accounts are untouched. */
    fun setTranscodeProfile(profile: NavidromeTranscodeProfile) {
        updateRecord { it.copy(transcodeProfile = profile) }
    }

    /** Refreshes the record after a store change, for example a rename or re-login. */
    fun onRecordUpdated(updated: NavidromeAccountRecord) {
        require(updated.id == accountId) { "Record update for a different account" }
        val credentialsChanged = updated.credentials != record.credentials ||
            updated.authMethod != record.authMethod
        val capabilitiesChanged = updated.capabilities != record.capabilities
        val wasEnabled = record.enabled
        record = updated
        _isLoggedInFlow.value = updated.enabled
        if (wasEnabled && !updated.enabled) {
            favoriteSync.beginNewSession()
        }
        if (credentialsChanged) {
            api.setCredentials(updated.credentials, updated.authMethod, updated.capabilities)
        } else if (capabilitiesChanged) {
            api.updateCachedCapabilities(updated.capabilities)
        }
    }

    private fun updateRecord(transform: (NavidromeAccountRecord) -> NavidromeAccountRecord) {
        val updated = transform(record)
        if (updated == record) return
        record = updated
        _isLoggedInFlow.value = updated.enabled
        onRecordChanged(updated)
    }

    var lastFullSyncTime: Long
        get() = record.lastFullSyncTime
        private set(value) = updateRecord { it.copy(lastFullSyncTime = value) }

    val selectedMusicFolderIds: Set<String> get() = record.musicFolderIds

    suspend fun setSelectedMusicFolderIds(folderIds: Set<String>) {
        updateRecord {
            it.copy(musicFolderIds = folderIds.filter { id -> id.isNotBlank() }.toSet())
        }
    }

    suspend fun getMusicFolders(): Result<List<NavidromeMusicFolder>> {
        if (!isLoggedIn) return Result.failure(Exception("Account is switched off"))
        return withContext(Dispatchers.IO) {
            api.getMusicFolders().map { folders ->
                NavidromeResponseParser.parseMusicFolders(folders)
                    .filter { it.id.isNotBlank() }
            }
        }
    }

    /** Syncs this account's playlists from the server. */
    suspend fun syncPlaylists(): Result<List<NavidromePlaylistEntity>> {
        if (!isLoggedIn) return Result.failure(Exception("Account is switched off"))
        return withContext(Dispatchers.IO) {
            try {
                val result = api.getPlaylists()
                if (result.isFailure) {
                    return@withContext Result.failure(
                        result.exceptionOrNull() ?: Exception("Failed to get playlists")
                    )
                }
                val jsonObjects = result.getOrThrow()
                val parsedPlaylists = NavidromeResponseParser.parsePlaylists(jsonObjects)
                playlistWriteBack?.onServerPlaylistsSynced(accountId, parsedPlaylists)
                // A deletion that could not be sent yet must not bring the playlist back.
                val pendingDeletes = playlistWriteBack?.pendingDeletes(accountId).orEmpty()
                val playlists = if (pendingDeletes.isEmpty()) {
                    parsedPlaylists
                } else {
                    parsedPlaylists.filter { it.id !in pendingDeletes }
                }

                if (playlists.isEmpty() && jsonObjects.isNotEmpty()) {
                    Timber.w("$TAG: Parser returned empty playlists but JSON had items. Aborting.")
                    return@withContext Result.failure(Exception("Playlist parsing error"))
                }
                if (playlists.isEmpty() && dao.getPlaylistCount(accountId) > 0) {
                    // An empty answer while playlists are cached is treated as a server
                    // hiccup, not as "delete everything".
                    Timber.w("$TAG: Server returned empty playlists but some are cached. Keeping them.")
                    return@withContext Result.success(emptyList())
                }

                val entities = playlists.map { playlist ->
                    NavidromePlaylistEntity(
                        accountId = accountId,
                        id = playlist.id,
                        name = playlist.name,
                        comment = playlist.comment,
                        owner = playlist.owner,
                        coverArtId = playlist.coverArt,
                        songCount = playlist.songCount,
                        duration = playlist.duration,
                        public = playlist.public,
                        lastSyncTime = System.currentTimeMillis()
                    )
                }

                val localPlaylists = dao.getAllPlaylistsList(accountId)
                val remoteIds = entities.map { it.id }.toSet()
                val stalePlaylists = localPlaylists.filter { it.id !in remoteIds }
                if (stalePlaylists.isNotEmpty() && isCurrentAccount()) {
                    stalePlaylists.forEach { stale ->
                        dao.deleteSongsByPlaylist(accountId, stale.id)
                        dao.deletePlaylist(accountId, stale.id)
                        deleteAppPlaylistForNavidromePlaylist(stale.id)
                    }
                }
                if (isCurrentAccount()) {
                    entities.forEach { dao.insertPlaylist(it) }
                }
                if (stalePlaylists.isNotEmpty()) {
                    syncUnifiedLibrarySongsFromNavidrome()
                }
                Result.success(entities)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                Timber.e(e, "$TAG: Failed to sync playlists for account $accountId")
                Result.failure(e)
            }
        }
    }

    /** Syncs the songs of one playlist of this account. */
    suspend fun syncPlaylistSongs(playlistId: String): Result<Int> {
        if (playlistId == LIBRARY_PLAYLIST_ID) return syncLibrarySongs()
        if (!isLoggedIn) return Result.failure(Exception("Account is switched off"))
        // Server state wins on sync unless a pending local change exists: overwriting
        // the app copy now would lose the edit before it reaches the server.
        if (playlistWriteBack?.hasPendingChanges(accountId, playlistId) == true) {
            Timber.d("$TAG: Keeping local playlist $playlistId with pending changes")
            return Result.success(0)
        }
        return withContext(Dispatchers.IO) {
            try {
                val result = api.getPlaylist(playlistId)
                if (result.isFailure) {
                    return@withContext Result.failure(
                        result.exceptionOrNull() ?: Exception("Failed to get playlist")
                    )
                }
                val songJsons = result.getOrThrow().second
                val songs = NavidromeResponseParser.parseSongs(songJsons)
                if (songs.isEmpty() && songJsons.isNotEmpty()) {
                    Timber.w("$TAG: Failed to parse songs for playlist $playlistId. Aborting.")
                    return@withContext Result.failure(Exception("Parsing error"))
                }
                val entities = songs.map { song -> song.toEntity(accountId, playlistId) }
                if (isCurrentAccount()) {
                    dao.replacePlaylistSongs(accountId, playlistId, entities)
                    val playlistName = dao.getPlaylistById(accountId, playlistId)?.name
                        ?: "Playlist"
                    updateAppPlaylistForNavidromePlaylist(playlistId, playlistName, entities)
                }
                Result.success(entities.size)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                Timber.e(e, "$TAG: Failed to sync playlist songs for account $accountId")
                Result.failure(e)
            }
        }
    }

    /**
     * Syncs all songs of this account's library by walking its albums, as Startune always
     * has. A failed album page or album song fetch fails the whole pass and keeps the
     * cached library, marking the catalog not known-complete so the unified rebuild does
     * not delete songs on partial data.
     */
    suspend fun syncLibrarySongs(
        onProgress: ((Float, String) -> Unit)? = null
    ): Result<Int> {
        if (!isLoggedIn) return Result.failure(Exception("Account is switched off"))
        return withContext(Dispatchers.IO) {
            try {
                val pageSize = 500
                onProgress?.invoke(0.1f, context.getString(R.string.dash_status_fetching_albums))
                val musicFolders = getMusicFolders().getOrElse { error ->
                    Timber.w(error, "$TAG: Failed to load music folders; syncing all folders")
                    emptyList()
                }
                val selectedFolderIds = selectedNavidromeMusicFolderIds(
                    availableFolders = musicFolders,
                    savedFolderIds = record.musicFolderIds
                )
                val folderFilterIds = if (
                    musicFolders.isNotEmpty() &&
                    selectedFolderIds.isNotEmpty() &&
                    selectedFolderIds.size < musicFolders.size
                ) {
                    selectedFolderIds
                } else {
                    emptySet()
                }

                val fetchedAlbums = if (folderFilterIds.isEmpty()) {
                    fetchAllAlbums(pageSize).getOrElse { error ->
                        markCatalogIncomplete()
                        return@withContext Result.failure(error)
                    }
                } else {
                    val albums = mutableListOf<JSONObject>()
                    for (folderId in folderFilterIds) {
                        albums += fetchAllAlbums(pageSize, musicFolderId = folderId)
                            .getOrElse { error ->
                                markCatalogIncomplete()
                                return@withContext Result.failure(error)
                            }
                    }
                    albums
                }

                val totalAlbums = fetchedAlbums.size
                val semaphore = Semaphore(5)
                val processedCount = AtomicInteger(0)
                val failedAlbums = AtomicInteger(0)

                val albumSongLists = coroutineScope {
                    fetchedAlbums.map { albumJson ->
                        async {
                            semaphore.withPermit {
                                val albumId = albumJson.optString("id", "")
                                val albumTitle = albumJson.optString("title", "Unknown Album")
                                if (albumId.isBlank()) return@withPermit emptyList()
                                val songsResult = api.getAlbum(albumId)
                                val currentProcessed = processedCount.incrementAndGet()
                                val progress = 0.1f +
                                    (currentProcessed.toFloat() / totalAlbums.coerceAtLeast(1) * 0.8f)
                                onProgress?.invoke(
                                    progress,
                                    context.getString(
                                        R.string.dash_status_fetching_songs_from_format,
                                        albumTitle
                                    )
                                )
                                songsResult.fold(
                                    onSuccess = { songJsons ->
                                        NavidromeResponseParser.parseSongs(songJsons)
                                    },
                                    onFailure = {
                                        failedAlbums.incrementAndGet()
                                        Timber.w(it, "$TAG: Failed to fetch album $albumId")
                                        emptyList()
                                    }
                                )
                            }
                        }
                    }.awaitAll()
                }

                if (failedAlbums.get() > 0) {
                    markCatalogIncomplete()
                    return@withContext Result.failure(
                        Exception("Failed to fetch ${failedAlbums.get()} albums; library kept")
                    )
                }

                val allSongs = albumSongLists.flatten()
                if (allSongs.isEmpty()) {
                    // An empty catalog while songs are cached is not trusted as a mass
                    // deletion; keep the library and leave deletions gated off.
                    if (dao.getLibrarySongCountOnce(accountId) > 0) {
                        markCatalogIncomplete()
                        Timber.w("$TAG: Server returned no library songs but some are cached. Keeping them.")
                        onProgress?.invoke(1f, context.getString(R.string.dash_status_no_songs_found))
                        return@withContext Result.success(0)
                    }
                    if (isCurrentAccount()) {
                        dao.replaceLibrarySongs(accountId, emptyList())
                        updateRecord { it.copy(catalogComplete = true) }
                    }
                    onProgress?.invoke(1f, context.getString(R.string.dash_status_no_songs_found))
                    return@withContext Result.success(0)
                }

                onProgress?.invoke(
                    0.95f,
                    context.getString(R.string.dash_status_saving_songs_format, allSongs.size)
                )
                val entities = allSongs.distinctBy { it.id }
                    .map { song -> song.toEntity(accountId, LIBRARY_PLAYLIST_ID) }
                if (isCurrentAccount()) {
                    dao.replaceLibrarySongs(accountId, entities)
                    updateRecord { it.copy(catalogComplete = true) }
                }
                onProgress?.invoke(1f, context.getString(R.string.dash_status_library_sync_complete))
                Result.success(entities.size)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                markCatalogIncomplete()
                Timber.e(e, "$TAG: Failed to sync library songs for account $accountId")
                Result.failure(e)
            }
        }
    }

    private fun markCatalogIncomplete() {
        if (record.catalogComplete) {
            updateRecord { it.copy(catalogComplete = false) }
        }
    }

    /** Fetches all albums with pagination. A failed page fails the whole fetch. */
    private suspend fun fetchAllAlbums(
        pageSize: Int,
        musicFolderId: String? = null
    ): Result<List<JSONObject>> {
        val allAlbums = mutableListOf<JSONObject>()
        var offset = 0
        while (true) {
            val albumJsons = api.getAlbumList(
                type = "alphabeticalByName",
                size = pageSize,
                offset = offset,
                musicFolderId = musicFolderId
            ).getOrElse { return Result.failure(it) }
            if (albumJsons.isEmpty()) break
            allAlbums.addAll(albumJsons)
            offset += albumJsons.size
            if (albumJsons.size < pageSize) break
        }
        return Result.success(allAlbums)
    }

    /**
     * Syncs this account's library and playlists, then rebuilds its slice of the unified
     * library. Serialized per account; other accounts sync independently.
     */
    suspend fun syncAllPlaylistsAndSongs(
        onProgress: ((Float, String) -> Unit)? = null
    ): Result<BulkSyncResult> = syncMutex.withLock {
        withContext(Dispatchers.IO) {
            var syncedSongCount = 0
            var failedPlaylistCount = 0
            var libraryFailed = false

            // Local playlist edits go first, so the sync below already sees them.
            playlistWriteBack?.flush(accountId, reloadSyncedPlaylists = false)

            // Keep the cached server capabilities fresh; failures keep the old answer.
            refreshCapabilities()

            onProgress?.invoke(0.05f, context.getString(R.string.syncing_library))
            syncLibrarySongs { progress, message ->
                onProgress?.invoke(0.05f + (progress * 0.35f), message)
            }.fold(
                onSuccess = { count -> syncedSongCount += count },
                onFailure = {
                    libraryFailed = true
                    Timber.w(it, "$TAG: Failed syncing library songs for account $accountId")
                }
            )

            onProgress?.invoke(0.4f, context.getString(R.string.dash_status_fetching_playlists))
            val playlistResult = syncPlaylists().getOrElse { error ->
                try {
                    syncUnifiedLibrarySongsFromNavidrome()
                } catch (e: Exception) {
                    if (e is CancellationException) throw e
                    Timber.e(e, "$TAG: Failed unified rebuild after playlist failure")
                }
                return@withContext Result.failure(error)
            }

            val totalPlaylists = playlistResult.size
            playlistResult.forEachIndexed { index, playlist ->
                val progressStep = 0.5f / totalPlaylists.coerceAtLeast(1)
                onProgress?.invoke(
                    0.4f + (index * progressStep),
                    context.getString(R.string.dash_status_syncing_playlist_format, playlist.name)
                )
                syncPlaylistSongs(playlist.id).fold(
                    onSuccess = { count -> syncedSongCount += count },
                    onFailure = {
                        failedPlaylistCount += 1
                        Timber.w(it, "$TAG: Failed syncing playlist ${playlist.id}")
                    }
                )
            }

            onProgress?.invoke(0.95f, context.getString(R.string.dash_status_updating_local))
            try {
                syncUnifiedLibrarySongsFromNavidrome()
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                Timber.e(e, "$TAG: Failed to sync unified library for account $accountId")
            }
            // Stars sync after the unified rebuild, so pulled likes land on songs that
            // exist. A favourite failure keeps the local likes and the queued toggles,
            // and holds the full-sync marker so the worker retries the account.
            var favoritesFailed = false
            syncFavorites().onFailure { error ->
                favoritesFailed = true
                Timber.w(error, "$TAG: Failed to sync favourites for account $accountId")
            }
            onProgress?.invoke(1f, context.getString(R.string.sync_complete))

            if (!libraryFailed && failedPlaylistCount == 0 && !favoritesFailed) {
                lastFullSyncTime = System.currentTimeMillis()
            }
            Result.success(
                BulkSyncResult(
                    playlistCount = playlistResult.size,
                    syncedSongCount = syncedSongCount,
                    failedPlaylistCount = failedPlaylistCount
                )
            )
        }
    }

    fun getPlaylists(): Flow<List<NavidromePlaylistEntity>> =
        dao.getAllPlaylists(accountId)
            .combine(dao.getLibrarySongCount(accountId)) { playlists, librarySongCount ->
                navidromePlaylistsWithLibraryFallback(
                    playlists = playlists,
                    librarySongCount = librarySongCount,
                    libraryName = context.getString(R.string.tab_library),
                    accountId = accountId
                )
            }

    fun getPlaylistSongs(playlistId: String): Flow<List<Song>> =
        dao.getSongsByPlaylist(accountId, playlistId).map { entities ->
            entities.map { it.toSong() }
        }

    fun getAllSongs(): Flow<List<Song>> =
        dao.getAllNavidromeSongs(accountId).map { entities -> entities.map { it.toSong() } }

    fun searchLocalSongs(query: String): Flow<List<Song>> =
        dao.searchSongs(accountId, query).map { entities -> entities.map { it.toSong() } }

    /**
     * Streaming URL for one song of this account, with this account's
     * transcoding profile applied when the user opted in. The profile is
     * resolved against the server's known formats, so a format the server
     * cannot transcode to becomes the closest one it can, and a server that
     * never transcodes streams the original file.
     */
    fun getStreamUrl(songId: String): String {
        val profile = record.transcodeProfile
            .resolveFor(record.capabilities ?: api.cachedCapabilities)
        return if (profile.isOriginal) {
            api.getStreamUrl(songId)
        } else {
            api.getStreamUrl(
                songId = songId,
                maxBitRate = profile.bitRateKbps,
                format = profile.format.subsonicFormat,
                estimateContentLength = true
            )
        }
    }

    /**
     * Offline download URL for one song of this account. Downloads always
     * use the original file and never the transcoding profile, so an
     * offline copy is the same file the server stores.
     */
    fun getDownloadUrl(songId: String): String = api.getDownloadUrl(songId)

    fun getCoverArtUrl(coverArtId: String?, size: Int = 500): String? {
        if (coverArtId.isNullOrBlank()) return null
        return api.getCoverArtUrl(coverArtId, size)
    }

    /**
     * Structured server lyrics for one song of this account, mapped into the
     * app's lyrics model with synced lines and word timing where the server
     * provides them. Capability-gated: the structured endpoint is only used
     * when this account's server advertises OpenSubsonic `songLyrics`, with
     * legacy `getLyrics` behind it on other servers. On Navidrome the legacy
     * fallback is skipped when structured lyrics are available, because the
     * structured endpoint already returns everything it could find and its
     * title matching is stricter. Success with null means the server has no
     * lyrics for the song; callers fall back to embedded and local lyrics.
     */
    suspend fun getServerLyrics(
        songId: String,
        artist: String?,
        title: String?
    ): Result<Lyrics?> = withContext(Dispatchers.IO) {
        if (!record.enabled) return@withContext Result.success(null)
        val capabilities = api.serverCapabilities().getOrNull()
        val structuredCoversLegacy = capabilities?.isNavidrome == true &&
            capabilities.lyricsSource != SubsonicLyricsSource.LEGACY
        val songEntity = if (structuredCoversLegacy) {
            null
        } else {
            dao.getSongByNavidromeId(accountId, songId)
        }
        api.getSongLyrics(
            songId = songId,
            artist = if (structuredCoversLegacy) null else songEntity?.artist ?: artist,
            title = if (structuredCoversLegacy) null else songEntity?.title ?: title
        ).map { entries -> entries.preferredLyrics()?.toAppLyrics() }
    }

    /**
     * Radio songs after one song of this account, from whatever the server
     * offers, in this order: similar songs for the artist, similar songs
     * for the song, the artist's top songs, then random songs of the same
     * genre. Adapted from upstream PixelPlayer's Subsonic radio chain; each
     * step runs only while the songs so far are not enough, and a failed
     * step never fails the radio.
     *
     * Only songs already in this account's unified library are returned,
     * as unified [Song]s ready to queue. While the Navidrome folder is
     * excluded the radio is empty, so hidden songs never list or queue,
     * and another account's songs can never appear because the visible set
     * is built from this account's URI prefix only.
     */
    suspend fun radioSongs(seedSongId: String, count: Int = 50): Result<List<Song>> =
        withContext(Dispatchers.IO) {
            if (!record.enabled || !isLibraryVisible()) {
                return@withContext Result.success(emptyList())
            }
            val seed = dao.getSongByNavidromeId(accountId, seedSongId)
            val mappings = musicDao.getNavidromeSongUriMappingsWithUriPrefix(
                NavidromeSongUri.accountPrefix(accountId)
            )
            val unifiedIdByServerId = HashMap<String, Long>(mappings.size)
            mappings.forEach { mapping ->
                NavidromeSongUri.parseId(mapping.contentUriString)?.let { serverId ->
                    unifiedIdByServerId[serverId] = mapping.id
                }
            }
            if (legacyIds) {
                musicDao.getAllNavidromeSongUriMappings().forEach { mapping ->
                    val ref = NavidromeSongUri.parse(mapping.contentUriString)
                        ?: return@forEach
                    if (ref.accountId == null) {
                        unifiedIdByServerId.putIfAbsent(ref.songId, mapping.id)
                    }
                }
            }
            val visibleIds = unifiedIdByServerId.keys
            val picked = ArrayList<NavidromeSong>()
            val steps: List<suspend () -> Result<List<NavidromeSong>>> =
                buildList {
                    seed?.artistId?.takeIf { it.isNotBlank() }?.let { artistId ->
                        add { api.getSimilarSongs2(artistId, RADIO_FETCH_COUNT) }
                    }
                    add { api.getSimilarSongs(seedSongId, RADIO_FETCH_COUNT) }
                    if (seed != null) {
                        add {
                            api.getTopSongs(seed.artistId, seed.artist, RADIO_FETCH_COUNT)
                        }
                    }
                    seed?.genre?.takeIf { it.isNotBlank() }?.let { genre ->
                        add { api.getRandomSongs(RADIO_FETCH_COUNT, genre) }
                    }
                }
            for (step in steps) {
                if (picked.size >= count) break
                val candidates = step().getOrNull() ?: continue
                picked += filterRadioServerSongs(
                    candidates = candidates,
                    seedSongId = seedSongId,
                    visibleServerSongIds = visibleIds,
                    alreadyPicked = picked.mapTo(HashSet()) { it.id },
                    limit = count - picked.size
                )
            }
            val unifiedIds = picked.mapNotNull { unifiedIdByServerId[it.id] }
            if (unifiedIds.isEmpty()) return@withContext Result.success(emptyList())
            val entitiesById = musicDao.getSongsByIdsListSimple(unifiedIds)
                .associateBy { it.id }
            Result.success(
                unifiedIds.mapNotNull { entitiesById[it]?.toSong() }
            )
        }

    /**
     * Artists similar to the artist of one song of this account, from
     * `getArtistInfo2`, limited to artists with songs from this account so
     * excluded folders and other accounts never surface. Empty while the
     * Navidrome folder is excluded or the server knows no similar artists,
     * which is common without an external agent such as Last.fm.
     */
    suspend fun similarArtists(
        seedSongId: String,
        count: Int = 20
    ): Result<List<NavidromeSimilarArtist>> = withContext(Dispatchers.IO) {
        if (!record.enabled || !isLibraryVisible()) {
            return@withContext Result.success(emptyList())
        }
        val seed = dao.getSongByNavidromeId(accountId, seedSongId)
            ?: return@withContext Result.success(emptyList())
        val serverArtistId = seed.artistId?.takeIf { it.isNotBlank() }
            ?: return@withContext Result.success(emptyList())
        api.getSimilarArtists(serverArtistId, count).map { candidates ->
            filterSimilarArtists(
                candidates = candidates,
                seedArtistName = seed.artist,
                accountArtistNames = dao.getArtistNames(accountId).toSet(),
                limit = count
            ).map { artist ->
                NavidromeSimilarArtist(
                    name = artist.name,
                    artistId = NavidromeUnifiedIds.artistId(artist.name),
                    coverUri = artist.coverArt?.takeIf { it.isNotBlank() }
                        ?.let { NavidromeCoverUri.build(accountId, it) }
                )
            }
        }
    }

    /**
     * Projects this account's cached songs into the unified library. Existing rows are
     * looked up by this account's URI prefix only, and songs missing from the cache are
     * deleted only when the catalog is known complete, so a partial sync can never delete
     * another account's songs or this account's likes and lyrics.
     */
    suspend fun syncUnifiedLibrarySongsFromNavidrome() {
        if (!record.enabled) return
        val cached = dao.getNavidromeSongsLibraryFirst(accountId)
            .distinctBy { it.navidromeId }
        val existingUnifiedIds = musicDao.getNavidromeSongIdsWithUriPrefix(
            NavidromeSongUri.accountPrefix(accountId)
        )

        if (cached.isEmpty()) {
            if (existingUnifiedIds.isNotEmpty() && record.catalogComplete) {
                musicDao.deleteSongsAndRelatedData(existingUnifiedIds)
            }
            return
        }

        val songs = ArrayList<SongEntity>(cached.size)
        val artists = LinkedHashMap<Long, ArtistEntity>()
        val albums = LinkedHashMap<Long, AlbumEntity>()
        val crossRefs = mutableListOf<SongArtistCrossRef>()

        cached.forEach { navidromeSong ->
            val songId = NavidromeUnifiedIds.songId(accountId, legacyIds, navidromeSong.navidromeId)
            val artistNames = CloudMusicUtils.parseArtistNames(navidromeSong.artist)
            val primaryArtistName = artistNames.firstOrNull() ?: "Unknown Artist"
            val primaryArtistId = NavidromeUnifiedIds.artistId(primaryArtistName)

            val effectiveAlbumArtistName = navidromeSong.albumArtist
                ?.trim()
                ?.takeIf { it.isNotBlank() }
                ?: primaryArtistName
            val albumArtistId = NavidromeUnifiedIds.artistId(effectiveAlbumArtistName)
            artists.putIfAbsent(
                albumArtistId,
                ArtistEntity(
                    id = albumArtistId,
                    name = effectiveAlbumArtistName,
                    trackCount = 0,
                    imageUrl = null
                )
            )

            artistNames.forEachIndexed { index, artistName ->
                val artistId = NavidromeUnifiedIds.artistId(artistName)
                artists.putIfAbsent(
                    artistId,
                    ArtistEntity(id = artistId, name = artistName, trackCount = 0, imageUrl = null)
                )
                crossRefs.add(
                    SongArtistCrossRef(
                        songId = songId,
                        artistId = artistId,
                        isPrimary = index == 0
                    )
                )
            }

            val albumId = NavidromeUnifiedIds.albumId(
                accountId, legacyIds, navidromeSong.albumId, navidromeSong.album
            )
            val albumName = navidromeSong.album.ifBlank { "Unknown Album" }
            val coverUri = navidromeSong.coverArtId?.takeIf { it.isNotBlank() }
                ?.let { NavidromeCoverUri.build(accountId, it) }
            albums.putIfAbsent(
                albumId,
                AlbumEntity(
                    id = albumId,
                    title = albumName,
                    artistName = primaryArtistName,
                    artistId = primaryArtistId,
                    songCount = 0,
                    dateAdded = navidromeSong.dateAdded,
                    year = navidromeSong.year,
                    albumArtUriString = coverUri,
                    albumArtist = navidromeSong.albumArtist?.takeIf { it.isNotBlank() }
                )
            )

            songs.add(
                SongEntity(
                    id = songId,
                    title = navidromeSong.title,
                    artistName = navidromeSong.artist.ifBlank { primaryArtistName },
                    artistId = primaryArtistId,
                    albumArtist = navidromeSong.albumArtist?.takeIf { it.isNotBlank() },
                    albumArtistId = albumArtistId,
                    albumName = albumName,
                    albumId = albumId,
                    contentUriString = NavidromeSongUri.build(accountId, navidromeSong.navidromeId),
                    albumArtUriString = coverUri,
                    duration = navidromeSong.duration,
                    genre = navidromeSong.genre ?: NAVIDROME_GENRE,
                    filePath = navidromeSong.path,
                    parentDirectoryPath = NAVIDROME_PARENT_DIRECTORY,
                    isFavorite = false,
                    lyrics = null,
                    trackNumber = navidromeSong.trackNumber,
                    discNumber = CloudMusicUtils.normalizeDiscNumber(navidromeSong.discNumber),
                    year = navidromeSong.year,
                    dateAdded = navidromeSong.dateAdded.takeIf { it > 0 }
                        ?: System.currentTimeMillis(),
                    mimeType = navidromeSong.mimeType,
                    bitrate = navidromeSong.bitRate?.let { it * 1000 },
                    sampleRate = null,
                    sourceType = SourceType.NAVIDROME
                )
            )
        }

        val albumCounts = songs.groupingBy { it.albumId }.eachCount()
        val finalAlbums = albums.values.map { album ->
            album.copy(songCount = albumCounts[album.id] ?: 0)
        }

        val currentUnifiedIds = songs.map { it.id }.toSet()
        val deletedUnifiedIds = if (record.catalogComplete) {
            existingUnifiedIds.filter { it !in currentUnifiedIds }
        } else {
            emptyList()
        }

        musicDao.incrementalSyncMusicData(
            songs = songs,
            albums = finalAlbums,
            artists = artists.values.toList(),
            crossRefs = crossRefs,
            deletedSongIds = deletedUnifiedIds
        )
        // The rebuild rewrites song rows, so reapply stored favourites afterwards. This
        // also restores likes when a disabled account is switched back on.
        musicDao.restoreFavoriteFlags(currentUnifiedIds.toList())
    }

    /** Hides this account's songs from the unified library, keeping likes and lyrics. */
    suspend fun hideFromLibrary() {
        val ids = musicDao.getNavidromeSongIdsWithUriPrefix(
            NavidromeSongUri.accountPrefix(accountId)
        )
        musicDao.hideSongsKeepingUserData(ids)
    }

    /**
     * Deletes this account's data: unified songs with their favourites and lyrics, cached
     * rows, and mirrored app playlists. Other accounts are untouched. Offline downloads
     * stay on disk and keep playing from their local files.
     */
    suspend fun removeAccountData() {
        val playlists = dao.getAllPlaylistsList(accountId)
        playlists.forEach { playlist ->
            deleteAppPlaylistForNavidromePlaylist(playlist.id)
        }
        val ids = musicDao.getNavidromeSongIdsWithUriPrefix(
            NavidromeSongUri.accountPrefix(accountId)
        )
        musicDao.deleteSongsAndRelatedData(ids)
        dao.clearAccount(accountId)
    }

    private fun appPlaylistIdFor(navidromePlaylistId: String): String =
        NavidromeAppPlaylistIds.forServerPlaylist(accountId, legacyIds, navidromePlaylistId)

    private suspend fun updateAppPlaylistForNavidromePlaylist(
        navidromePlaylistId: String,
        playlistName: String,
        navidromeEntities: List<NavidromeSongEntity>
    ) {
        try {
            val unifiedSongIds = navidromeEntities.map { entity ->
                NavidromeUnifiedIds.songId(accountId, legacyIds, entity.navidromeId).toString()
            }
            val appPlaylistId = appPlaylistIdFor(navidromePlaylistId)
            val existingPlaylist = playlistPreferencesRepository.userPlaylistsFlow
                .map { playlists -> playlists.find { it.id == appPlaylistId } }
                .first()
            // Mirroring the server is not a local edit, so it must not write back.
            playlistPreferencesRepository.withoutWriteBack {
                if (existingPlaylist != null) {
                    playlistPreferencesRepository.updatePlaylist(
                        existingPlaylist.copy(
                            name = playlistName,
                            songIds = unifiedSongIds,
                            lastModified = System.currentTimeMillis(),
                            source = "NAVIDROME"
                        )
                    )
                } else {
                    playlistPreferencesRepository.createPlaylist(
                        name = playlistName,
                        songIds = unifiedSongIds,
                        customId = appPlaylistId,
                        source = "NAVIDROME"
                    )
                }
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Timber.e(e, "$TAG: Failed to update app playlist for $navidromePlaylistId")
        }
    }

    private suspend fun deleteAppPlaylistForNavidromePlaylist(navidromePlaylistId: String) {
        try {
            playlistPreferencesRepository.withoutWriteBack {
                playlistPreferencesRepository.deletePlaylist(appPlaylistIdFor(navidromePlaylistId))
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Timber.w(e, "$TAG: Failed to delete app playlist for $navidromePlaylistId")
        }
    }

    /**
     * Deletes one mirrored playlist of this account here and on its server. The server
     * deletion is queued, so it still happens after an offline delete. A read-only
     * playlist stays, and false is returned.
     */
    suspend fun deletePlaylist(playlistId: String): Boolean {
        if (playlistId == LIBRARY_PLAYLIST_ID) return false
        val appPlaylistId = appPlaylistIdFor(playlistId)
        val writeBack = playlistWriteBack
        if (writeBack != null && !writeBack.onAppPlaylistDeleted(appPlaylistId)) {
            return false
        }
        dao.deleteSongsByPlaylist(accountId, playlistId)
        dao.deletePlaylist(accountId, playlistId)
        deleteAppPlaylistForNavidromePlaylist(playlistId)
        syncUnifiedLibrarySongsFromNavidrome()
        return true
    }
}

internal fun navidromePlaylistsWithLibraryFallback(
    playlists: List<NavidromePlaylistEntity>,
    librarySongCount: Int,
    libraryName: String,
    accountId: String = "",
    nowMs: Long = System.currentTimeMillis()
): List<NavidromePlaylistEntity> {
    if (playlists.isNotEmpty() || librarySongCount <= 0) return playlists
    return listOf(
        NavidromePlaylistEntity(
            accountId = accountId,
            id = NavidromeRepository.LIBRARY_PLAYLIST_ID,
            name = libraryName,
            comment = null,
            owner = null,
            coverArtId = null,
            songCount = librarySongCount,
            duration = 0L,
            public = false,
            lastSyncTime = nowMs
        )
    )
}

internal fun selectedNavidromeMusicFolderIds(
    availableFolders: List<NavidromeMusicFolder>,
    savedFolderIds: Set<String>
): Set<String> {
    val availableIds = availableFolders.map { it.id }.filter { it.isNotBlank() }.toSet()
    if (availableIds.isEmpty()) return emptySet()
    val validSavedIds = savedFolderIds.intersect(availableIds)
    return validSavedIds.ifEmpty { availableIds }
}

/** Converts a server song of [accountId] to the app's [Song] model. */
fun NavidromeSong.toSong(accountId: String): Song {
    return Song(
        id = "navidrome_$accountId:$id",
        title = title,
        artist = artist,
        artistId = -1L,
        album = album,
        albumId = -1L,
        path = path,
        contentUriString = NavidromeSongUri.build(accountId, id),
        albumArtUriString = coverArt?.takeIf { it.isNotBlank() }
            ?.let { NavidromeCoverUri.build(accountId, it) },
        duration = duration,
        genre = genre,
        mimeType = resolvedMimeType,
        bitrate = bitRate?.let { it * 1000 },
        sampleRate = null,
        year = year,
        trackNumber = trackNumber,
        discNumber = CloudMusicUtils.normalizeDiscNumber(discNumber),
        dateAdded = dateAddedOr(System.currentTimeMillis()),
        isFavorite = false,
        navidromeId = id
    )
}
