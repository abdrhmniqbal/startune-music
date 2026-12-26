package com.startune.music.data.repository



import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore

import androidx.sqlite.db.SimpleSQLiteQuery
import com.startune.music.data.model.Song
import com.startune.music.utils.splitArtistsByDelimiters
import com.startune.music.data.repository.ArtistImageRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton
import androidx.core.net.toUri
import com.startune.music.data.database.FavoritesDao
import com.startune.music.data.database.MusicDao
import com.startune.music.data.database.SearchHistoryDao
import com.startune.music.data.database.SearchHistoryEntity
import com.startune.music.data.database.StartuneDatabase
import com.startune.music.data.database.toAlbum
import com.startune.music.data.database.toArtist
import com.startune.music.data.database.toSearchHistoryItem
import com.startune.music.data.database.toSong
import com.startune.music.data.model.Album
import com.startune.music.data.model.Artist
import com.startune.music.data.model.Genre
import com.startune.music.data.model.Lyrics
import com.startune.music.data.model.LyricsSourcePreference
import com.startune.music.data.model.MusicFolder
import com.startune.music.data.model.Playlist
import com.startune.music.data.model.SearchFilterType
import com.startune.music.data.model.SearchHistoryItem
import com.startune.music.data.model.SearchResultItem
import com.startune.music.data.model.SortOption
import com.startune.music.data.model.FolderSource
import com.startune.music.data.model.StorageFilter
import com.startune.music.data.preferences.PlaylistPreferencesRepository
import com.startune.music.data.preferences.UserPreferencesRepository
import com.startune.music.ui.theme.GenreThemeUtils
import com.startune.music.utils.DirectoryFilterUtils
import com.startune.music.utils.LogUtils
import com.startune.music.utils.StorageType
import com.startune.music.utils.StorageUtils
import com.startune.music.utils.audioVolumeNames
import com.startune.music.utils.lyricsContainPhrase
import com.startune.music.utils.normalizeLyricSearchQuery
import com.startune.music.utils.toHexString
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.map
import androidx.paging.filter
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.CoroutineScope
import com.startune.music.data.jellyfin.JellyfinRepository
import com.startune.music.data.navidrome.NavidromeAccounts
import com.startune.music.data.navidrome.NavidromeSongUri
import javax.inject.Provider
import timber.log.Timber

@OptIn(ExperimentalCoroutinesApi::class)
@Singleton
class MusicRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context,
    private val userPreferencesRepository: UserPreferencesRepository,
    private val playlistPreferencesRepository: PlaylistPreferencesRepository,
    private val searchHistoryDao: SearchHistoryDao,
    private val musicDao: MusicDao,
    private val database: StartuneDatabase,
    private val lyricsRepository: LyricsRepository,
    private val songRepository: SongRepository,
    private val favoritesDao: FavoritesDao,
    private val artistImageRepository: ArtistImageRepository,
    private val folderTreeBuilder: FolderTreeBuilder,
    private val jellyfinRepository: JellyfinRepository? = null,
    // Lazy: only a Navidrome favourite toggle needs the accounts manager.
    private val navidromeAccountsProvider: Provider<NavidromeAccounts>? = null
) : MusicRepository {

    companion object {
        /** Maximum number of search results to load at once to avoid memory issues with large libraries. */
        private const val SEARCH_RESULTS_LIMIT = 100
        private const val LYRIC_SEARCH_BATCH_SIZE = 32
        /** Songs per by-id query, under SQLite's 999 bound-variable limit. */
        private const val SONGS_BY_ID_BATCH_SIZE = 900
        private const val DIR_FILTER_READY_TIMEOUT_MS = 5_000L
        private const val UNKNOWN_GENRE_NAME = "Unknown"
        private const val UNKNOWN_GENRE_ID = "unknown"
    }

    private val directoryScanMutex = Mutex()
    private val repositoryScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val defaultLibraryPagingConfig = PagingConfig(
        pageSize = 50,
        enablePlaceholders = true,
        maxSize = 250
    )
    @Volatile private var prefetchJob: Job? = null
    @Volatile private var currentSongArtistPrefetchJob: Job? = null
    @Volatile private var currentSongArtistPrefetchSongId: Long? = null

    private fun normalizePath(path: String): String =
        runCatching { File(path).canonicalPath }.getOrElse { File(path).absolutePath }

    /** Cached directory filter — recomputed when allowed/blocked dirs preferences change or when the set of song folders changes. */
    data class CachedDirFilter(val allowedParentDirs: List<String> = emptyList(), val applyFilter: Boolean = false)

    /** Completed by the first real [cachedDirFilter] value, so cold one-shot reads can wait for it. */
    private val dirFilterReady = CompletableDeferred<Unit>()

    @OptIn(ExperimentalCoroutinesApi::class)
    private val cachedDirFilter: StateFlow<CachedDirFilter> = combine(
        userPreferencesRepository.allowedDirectoriesFlow,
        userPreferencesRepository.blockedDirectoriesFlow
    ) { allowed, blocked -> allowed to blocked }
        .flatMapLatest { (allowed, blocked) ->
            if (allowed.isEmpty() && blocked.isEmpty()) {
                // No allowed or blocked dirs => no directory filter is applied. Avoid observing
                // the songs table at all in this (common) case.
                flowOf(CachedDirFilter(emptyList(), false))
            } else {
                // Recompute whenever the set of song folders changes (e.g. after a sync),
                // so the filter never freezes at a stale/empty snapshot. Previously this
                // was computed once, eagerly at construction — before the first sync — which
                // on some devices left allowedParentDirs empty while applyFilter stayed true,
                // making queue-building queries (getSongIdsSorted) return nothing and collapse
                // the playback queue to just the tapped song.
                musicDao.getDistinctParentDirectoriesFlow()
                    .distinctUntilChanged()
                    .map { parentDirs ->
                        val (dirs, apply) = DirectoryFilterUtils.computeAllowedParentDirs(
                            allowedDirs = allowed,
                            blockedDirs = blocked,
                            getAllParentDirs = { parentDirs },
                            normalizePath = ::normalizePath
                        )
                        CachedDirFilter(dirs, apply)
                    }
            }
        }
        .onEach { dirFilterReady.complete(Unit) }
        .stateIn(repositoryScope, SharingStarted.Eagerly, CachedDirFilter())

    /**
     * The directory filter for a one-shot read. The cached value starts as "no filter" and only
     * becomes real once the allowed/blocked preferences (and, when a filter is configured, the
     * parent directories query) have emitted, so a cold read, such as Android Auto binding a
     * dead process, would list excluded folder items. Waiting for the first real value costs
     * nothing once warm. The timeout only guards against a preferences flow that never emits.
     */
    private suspend fun warmDirFilter(): CachedDirFilter {
        withTimeoutOrNull(DIR_FILTER_READY_TIMEOUT_MS) { dirFilterReady.await() }
        return cachedDirFilter.value
    }

    private suspend fun Artist.withFolderArtwork(): Artist {
        if (!customImageUri.isNullOrBlank()) return this
        val folderImage = artistImageRepository.getFolderArtistImageUrl(id, name) ?: return this
        return copy(imageUrl = folderImage)
    }

    private fun Flow<List<Artist>>.withFolderArtwork(): Flow<List<Artist>> =
        combine(this, artistImageRepository.folderArtworkRevision) { artists, _ ->
            artists.map { it.withFolderArtwork() }
        }

    private fun List<Artist>.missingImageCandidates(): List<Pair<Long, String>> =
        asSequence()
            .filter { it.effectiveImageUrl.isNullOrBlank() && it.name.isNotBlank() }
            .map { it.id to it.name }
            .distinctBy { (_, name) -> name.trim().lowercase() }
            .toList()

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun getAudioFiles(): Flow<List<Song>> {
        return combine(
            userPreferencesRepository.allowedDirectoriesFlow,
            userPreferencesRepository.blockedDirectoriesFlow
        ) { allowedDirs, blockedDirs ->
            allowedDirs to blockedDirs
        }.distinctUntilChanged().flatMapLatest { (allowedDirs, blockedDirs) ->
            reactiveAllowedDirsFlow(allowedDirs, blockedDirs).flatMapLatest { (allowedParentDirs, applyDirectoryFilter) ->
                musicDao.getAllSongs(
                    allowedParentDirs = allowedParentDirs,
                    applyDirectoryFilter = applyDirectoryFilter
                )
            }
        }.map { entities ->
            entities.map { it.toSong() }
        }.distinctUntilChanged().conflate().flowOn(Dispatchers.IO)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun getPaginatedSongs(sortOption: SortOption, storageFilter: com.startune.music.data.model.StorageFilter): Flow<PagingData<Song>> {
        return songRepository.getPaginatedSongs(sortOption, storageFilter)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun getPaginatedAlbums(
        sortOption: SortOption,
        storageFilter: StorageFilter,
        minTracks: Int
    ): Flow<PagingData<Album>> {
        return combine(
            userPreferencesRepository.allowedDirectoriesFlow,
            userPreferencesRepository.blockedDirectoriesFlow
        ) { allowedDirs, blockedDirs ->
            allowedDirs to blockedDirs
        }.distinctUntilChanged().flatMapLatest { (allowedDirs, blockedDirs) ->
            reactiveAllowedDirsFlow(allowedDirs, blockedDirs).flatMapLatest { (allowedParentDirs, applyDirectoryFilter) ->
                Pager(
                    config = defaultLibraryPagingConfig,
                    pagingSourceFactory = {
                        musicDao.getAlbumsPaginated(
                            allowedParentDirs = allowedParentDirs,
                            applyDirectoryFilter = applyDirectoryFilter,
                            filterMode = storageFilter.toFilterMode(),
                            sortOrder = sortOption.storageKey,
                            minTracks = minTracks
                        )
                    }
                ).flow
            }
        }.map { pagingData ->
            pagingData.map { entity -> entity.toAlbum() }
        }.flowOn(Dispatchers.IO)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun getPaginatedArtists(
        sortOption: SortOption,
        storageFilter: StorageFilter
    ): Flow<PagingData<Artist>> {
        return combine(
            userPreferencesRepository.allowedDirectoriesFlow,
            userPreferencesRepository.blockedDirectoriesFlow,
            userPreferencesRepository.minTracksPerArtistFlow
        ) { allowedDirs, blockedDirs, minTracks ->
            Triple(allowedDirs, blockedDirs, minTracks)
        }.distinctUntilChanged().flatMapLatest { (allowedDirs, blockedDirs, minTracks) ->
            reactiveAllowedDirsFlow(allowedDirs, blockedDirs).flatMapLatest { (allowedParentDirs, applyDirectoryFilter) ->
                Pager(
                    config = defaultLibraryPagingConfig,
                    pagingSourceFactory = {
                        musicDao.getArtistsPaginated(
                            allowedParentDirs = allowedParentDirs,
                            applyDirectoryFilter = applyDirectoryFilter,
                            filterMode = storageFilter.toFilterMode(),
                            sortOrder = sortOption.storageKey,
                            minTracks = minTracks
                        )
                    }
                ).flow
            }
        }.map { pagingData ->
            pagingData.map { entity -> entity.toArtist().withFolderArtwork() }
        }.flowOn(Dispatchers.IO)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun getPaginatedAlbumArtists(
        sortOption: SortOption,
        storageFilter: StorageFilter
    ): Flow<PagingData<Artist>> {
        return combine(
            userPreferencesRepository.allowedDirectoriesFlow,
            userPreferencesRepository.blockedDirectoriesFlow,
            userPreferencesRepository.minTracksPerArtistFlow
        ) { allowedDirs, blockedDirs, minTracks ->
            Triple(allowedDirs, blockedDirs, minTracks)
        }.distinctUntilChanged().flatMapLatest { (allowedDirs, blockedDirs, minTracks) ->
            reactiveAllowedDirsFlow(allowedDirs, blockedDirs).flatMapLatest { (allowedParentDirs, applyDirectoryFilter) ->
                Pager(
                    config = defaultLibraryPagingConfig,
                    pagingSourceFactory = {
                        musicDao.getArtistsPaginatedByAlbumArtist(
                            allowedParentDirs = allowedParentDirs,
                            applyDirectoryFilter = applyDirectoryFilter,
                            filterMode = storageFilter.toFilterMode(),
                            sortOrder = sortOption.storageKey,
                            minTracks = minTracks
                        )
                    }
                ).flow
            }
        }.map { pagingData ->
            pagingData.map { entity -> entity.toArtist().withFolderArtwork() }
        }.flowOn(Dispatchers.IO)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun getPaginatedFavoriteSongs(sortOption: SortOption, storageFilter: StorageFilter): Flow<PagingData<Song>> {
        return songRepository.getPaginatedFavoriteSongs(sortOption, storageFilter)
    }

    override suspend fun getFavoriteSongsOnce(storageFilter: StorageFilter): List<Song> {
        return songRepository.getFavoriteSongsOnce(storageFilter)
    }

    override suspend fun getFavoriteSongsPage(
        limit: Int,
        offset: Int,
        sortOption: SortOption,
        storageFilter: StorageFilter
    ): List<Song> = withContext(Dispatchers.IO) {
        val filter = warmDirFilter()
        musicDao.getFavoriteSongsPage(
            allowedParentDirs = filter.allowedParentDirs,
            applyDirectoryFilter = filter.applyFilter,
            sortOrder = sortOption.storageKey,
            filterMode = storageFilter.toFilterMode(),
            limit = limit,
            offset = offset
        ).map { it.toSong() }
    }

    override fun getFavoriteSongCountFlow(storageFilter: StorageFilter): Flow<Int> {
        return songRepository.getFavoriteSongCountFlow(storageFilter)
    }

    override fun getSongCountFlow(): Flow<Int> {
        return musicDao.getSongCount().distinctUntilChanged()
    }

    override fun getCloudSongCountFlow(): Flow<Int> {
        return musicDao.getCloudSongCount().distinctUntilChanged()
    }

    override suspend fun getRandomSongs(limit: Int): List<Song> = withContext(Dispatchers.IO) {
        val filter = warmDirFilter()
        musicDao.getRandomSongs(limit, filter.allowedParentDirs, filter.applyFilter).map { it.toSong() }
    }

    override suspend fun getSongsPage(
        limit: Int,
        offset: Int,
        sortOption: SortOption,
        storageFilter: StorageFilter
    ): List<Song> = withContext(Dispatchers.IO) {
        val filter = warmDirFilter()
        musicDao.getSongsPage(
            allowedParentDirs = filter.allowedParentDirs,
            applyDirectoryFilter = filter.applyFilter,
            sortOrder = sortOption.storageKey,
            filterMode = storageFilter.toFilterMode(),
            limit = limit,
            offset = offset,
            secondarySortOrder = sortOption.resolveSecondarySongSort(
                userPreferencesRepository.songsSecondarySortOptionFlow.first()
            )?.storageKey
        ).map { it.toSong() }
    }

    override suspend fun getAlbumsPage(
        limit: Int,
        offset: Int,
        sortOption: SortOption,
        storageFilter: StorageFilter,
        minTracks: Int
    ): List<Album> = withContext(Dispatchers.IO) {
        val filter = warmDirFilter()
        musicDao.getAlbumsPage(
            allowedParentDirs = filter.allowedParentDirs,
            applyDirectoryFilter = filter.applyFilter,
            sortOrder = sortOption.storageKey,
            filterMode = storageFilter.toFilterMode(),
            minTracks = minTracks,
            limit = limit,
            offset = offset
        ).map { it.toAlbum() }
    }

    override suspend fun getArtistsPage(
        limit: Int,
        offset: Int,
        sortOption: SortOption,
        storageFilter: StorageFilter
    ): List<Artist> = withContext(Dispatchers.IO) {
        val filter = warmDirFilter()
        val minTracks = userPreferencesRepository.minTracksPerArtistFlow.first()
        musicDao.getArtistsPage(
            allowedParentDirs = filter.allowedParentDirs,
            applyDirectoryFilter = filter.applyFilter,
            sortOrder = sortOption.storageKey,
            filterMode = storageFilter.toFilterMode(),
            limit = limit,
            offset = offset,
            minTracks = minTracks
        ).map { it.toArtist().withFolderArtwork() }
    }

    override suspend fun getAlbumArtistsPage(
        limit: Int,
        offset: Int,
        sortOption: SortOption,
        storageFilter: StorageFilter
    ): List<Artist> = withContext(Dispatchers.IO) {
        val filter = warmDirFilter()
        val minTracks = userPreferencesRepository.minTracksPerArtistFlow.first()
        musicDao.getArtistsPageByAlbumArtist(
            allowedParentDirs = filter.allowedParentDirs,
            applyDirectoryFilter = filter.applyFilter,
            sortOrder = sortOption.storageKey,
            filterMode = storageFilter.toFilterMode(),
            limit = limit,
            offset = offset,
            minTracks = minTracks
        ).map { it.toArtist().withFolderArtwork() }
    }

    override suspend fun getFirstPlayableSong(): Song? = withContext(Dispatchers.IO) {
        val allowedDirs = userPreferencesRepository.allowedDirectoriesFlow.first()
        val blockedDirs = userPreferencesRepository.blockedDirectoriesFlow.first()
        val (allowedParentDirs, applyDirectoryFilter) =
            computeAllowedDirs(allowedDirs, blockedDirs)
        musicDao.getFirstPlayableSong(
            allowedParentDirs = allowedParentDirs,
            applyDirectoryFilter = applyDirectoryFilter
        )?.toSong()
    }

    /**
     * Compute allowed parent directories by subtracting blocked dirs from all known dirs.
     * Returns Pair(allowedDirs, applyFilter) for use with Room DAO filtered queries.
     */
    private suspend fun computeAllowedDirs(
        allowedDirs: Set<String>,
        blockedDirs: Set<String>
    ): Pair<List<String>, Boolean> {
        return DirectoryFilterUtils.computeAllowedParentDirs(
            allowedDirs = allowedDirs,
            blockedDirs = blockedDirs,
            getAllParentDirs = { musicDao.getDistinctParentDirectories() },
            normalizePath = ::normalizePath
        )
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun reactiveAllowedDirsFlow(
        allowedDirs: Set<String>,
        blockedDirs: Set<String>
    ): Flow<Pair<List<String>, Boolean>> {
        if (allowedDirs.isEmpty() && blockedDirs.isEmpty()) {
            return flowOf(emptyList<String>() to false)
        }
        return musicDao.getDistinctParentDirectoriesFlow()
            .distinctUntilChanged()
            .map { parentDirs ->
                DirectoryFilterUtils.computeAllowedParentDirs(
                    allowedDirs = allowedDirs,
                    blockedDirs = blockedDirs,
                    getAllParentDirs = { parentDirs },
                    normalizePath = ::normalizePath
                )
            }
            .distinctUntilChanged()
    }

    private fun StorageFilter.toFilterMode(): Int = when (this) {
        StorageFilter.ALL -> 0
        StorageFilter.OFFLINE -> 1
        StorageFilter.ONLINE -> 2
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun getAlbums(storageFilter: StorageFilter, minTracks: Int): Flow<List<Album>> {
        return combine(
            userPreferencesRepository.allowedDirectoriesFlow,
            userPreferencesRepository.blockedDirectoriesFlow
        ) { allowedDirs, blockedDirs ->
            allowedDirs to blockedDirs
        }.distinctUntilChanged().flatMapLatest { (allowedDirs, blockedDirs) ->
            reactiveAllowedDirsFlow(allowedDirs, blockedDirs).flatMapLatest { (allowedParentDirs, applyFilter) ->
                musicDao.getAlbums(allowedParentDirs, applyFilter, storageFilter.toFilterMode(), minTracks)
                    .map { entities -> entities.map { it.toAlbum() } }
                    .distinctUntilChanged()
            }
        }.conflate().flowOn(Dispatchers.IO)
    }

    override fun getAlbumById(id: Long): Flow<Album?> {
        return musicDao.getAlbumById(id).map { it?.toAlbum() }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun getArtists(storageFilter: StorageFilter): Flow<List<Artist>> {
        return combine(
            userPreferencesRepository.allowedDirectoriesFlow,
            userPreferencesRepository.blockedDirectoriesFlow
        ) { allowedDirs, blockedDirs ->
            allowedDirs to blockedDirs
        }.distinctUntilChanged().flatMapLatest { (allowedDirs, blockedDirs) ->
            reactiveAllowedDirsFlow(allowedDirs, blockedDirs).flatMapLatest { (allowedParentDirs, applyFilter) ->
                musicDao.getArtistsWithSongCountsFiltered(
                    allowedParentDirs = allowedParentDirs,
                    applyDirectoryFilter = applyFilter,
                    filterMode = storageFilter.toFilterMode()
                )
                    .distinctUntilChanged()
                    .map { entities ->
                        val artists = entities.map { it.toArtist() }
                        val missingImages = artists.missingImageCandidates()
                        if (missingImages.isNotEmpty()) {
                            prefetchJob?.cancel()
                            prefetchJob = repositoryScope.launch {
                                artistImageRepository.prefetchArtistImages(missingImages)
                            }
                        }
                        artists
                    }
            }
        }.withFolderArtwork().conflate().flowOn(Dispatchers.IO)
    }

    override fun getSongsForAlbum(albumId: Long): Flow<List<Song>> {
        return musicDao.getSongsByAlbumId(albumId).map { entities ->
            // MusicDao.getSongsByAlbumId already orders by disc, then track; re-sorting by track
            // alone would interleave the discs of a multi-disc album.
            entities.map { it.toSong() }
        }.flowOn(Dispatchers.IO)
    }

    override fun getArtistById(artistId: Long): Flow<Artist?> {
        return combine(
            musicDao.getArtistById(artistId),
            artistImageRepository.folderArtworkRevision
        ) { entity, _ -> entity?.toArtist()?.withFolderArtwork() }.flowOn(Dispatchers.IO)
    }

    override suspend fun updateArtistBio(
        artistId: Long,
        bio: String?,
        imageUrl: String?,
        replaceImage: Boolean
    ) {
        withContext(Dispatchers.IO) {
            val entity = musicDao.getArtistsByIds(listOf(artistId)).firstOrNull()
                ?: return@withContext
            val updated = entity.copy(
                bio = bio ?: entity.bio,
                bioUpdatedAtMs = if (bio != null) System.currentTimeMillis() else entity.bioUpdatedAtMs,
                imageUrl = if (!imageUrl.isNullOrBlank() && (replaceImage || entity.imageUrl.isNullOrBlank())) {
                    imageUrl
                } else {
                    entity.imageUrl
                }
            )
            musicDao.updateArtists(listOf(updated))
        }
    }

    override suspend fun getMbArtistIdsForArtist(artistId: Long): List<String> =
        withContext(Dispatchers.IO) { musicDao.getMbArtistIdsForArtist(artistId) }

    override suspend fun updateArtistMbid(artistId: Long, mbid: String) {
        withContext(Dispatchers.IO) {
            val entity = musicDao.getArtistsByIds(listOf(artistId)).firstOrNull()
                ?: return@withContext
            musicDao.updateArtists(listOf(entity.copy(lastFmMbid = mbid)))
        }
    }

    override suspend fun getArtistIdByName(name: String): Long? = withContext(Dispatchers.IO) {
        musicDao.getArtistIdByName(name)
    }

    override suspend fun getEffectiveArtistImageUrlByName(name: String): String? = withContext(Dispatchers.IO) {
        val artistId = musicDao.getArtistIdByNormalizedName(name) ?: return@withContext null
        musicDao.getArtistCustomImage(artistId)?.takeIf { it.isNotBlank() }
            ?: musicDao.getArtistImageUrl(artistId)?.takeIf { it.isNotBlank() }
    }

    override fun getArtistsForSong(songId: Long): Flow<List<Artist>> {
        return musicDao.getArtistsForSong(songId)
            .map { entities -> entities.map { it.toArtist() } }
            .withFolderArtwork()
            .distinctUntilChanged()
            .onEach { artists ->
                val missingImages = artists.missingImageCandidates()
                if (missingImages.isNotEmpty()) {
                    val isNewSong = currentSongArtistPrefetchSongId != songId
                    if (isNewSong) {
                        currentSongArtistPrefetchJob?.cancel()
                        currentSongArtistPrefetchSongId = songId
                    } else if (currentSongArtistPrefetchJob?.isActive == true) {
                        return@onEach
                    }

                    currentSongArtistPrefetchJob = repositoryScope.launch {
                        artistImageRepository.prefetchArtistImages(missingImages)
                    }
                }
            }
            .flowOn(Dispatchers.IO)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun getSongsForArtist(artistId: Long): Flow<List<Song>> {
        return musicDao.getSongsForArtist(artistId).map { entities ->
            entities.map { it.toSong() }
        }.flowOn(Dispatchers.IO)
    }

    override suspend fun getAllUniqueAudioDirectories(): Set<String> = withContext(Dispatchers.IO) {
        LogUtils.d(this, "getAllUniqueAudioDirectories")
        directoryScanMutex.withLock {
            val directories = mutableSetOf<String>()
            val projection = arrayOf(MediaStore.Audio.Media.DATA)
            val selection = "(${MediaStore.Audio.Media.IS_MUSIC} != 0 OR ${MediaStore.Audio.Media.DATA} LIKE '%.m4a' OR ${MediaStore.Audio.Media.DATA} LIKE '%.flac')"
            for (volumeName in audioVolumeNames(context)) {
                context.contentResolver.query(
                    MediaStore.Audio.Media.getContentUri(volumeName),
                    projection, selection, null, null
                )?.use { c ->
                    val dataColumn = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DATA)
                    while (c.moveToNext()) {
                        File(c.getString(dataColumn)).parent?.let { directories.add(it) }
                    }
                }
            }
            LogUtils.i(this, "Found ${directories.size} unique audio directories")
            return@withLock directories
        }
    }

    override fun getAllUniqueAlbumArtUris(): Flow<List<Uri>> {
        return musicDao.getAllUniqueAlbumArtUrisFromSongs().map { uriStrings ->
            uriStrings.mapNotNull { it.toUri() }
        }.flowOn(Dispatchers.IO)
    }

    override fun searchSongs(query: String): Flow<List<Song>> {
        if (query.isBlank()) return flowOf(emptyList())
        return combine(
            userPreferencesRepository.allowedDirectoriesFlow,
            userPreferencesRepository.blockedDirectoriesFlow
        ) { allowedDirs, blockedDirs ->
            allowedDirs to blockedDirs
        }.distinctUntilChanged().flatMapLatest { (allowedDirs, blockedDirs) ->
            reactiveAllowedDirsFlow(allowedDirs, blockedDirs).flatMapLatest { (allowedParentDirs, applyDirectoryFilter) ->
                musicDao.searchSongsLimited(
                    query = query,
                    allowedParentDirs = allowedParentDirs,
                    applyDirectoryFilter = applyDirectoryFilter,
                    limit = SEARCH_RESULTS_LIMIT
                )
            }
        }.map { entities ->
            entities.map { it.toSong() }
        }.flowOn(Dispatchers.IO)
    }

    private fun searchSongsByLyrics(query: String): Flow<List<SearchResultItem>> {
        val phrase = normalizeLyricSearchQuery(query)
        if (phrase.isEmpty()) return flowOf(emptyList())

        return combine(
            userPreferencesRepository.allowedDirectoriesFlow,
            userPreferencesRepository.blockedDirectoriesFlow,
            database.invalidationTracker.createFlow("songs", "lyrics", emitInitialState = true)
        ) { allowedDirs, blockedDirs, _ ->
            allowedDirs to blockedDirs
        }.mapLatest { (allowedDirs, blockedDirs) ->
            val (allowedParents, applyFilter) = computeAllowedDirs(allowedDirs, blockedDirs)
            val matchingIds = ArrayList<Long>(SEARCH_RESULTS_LIMIT)
            var afterId = Long.MIN_VALUE
            while (matchingIds.size < SEARCH_RESULTS_LIMIT) {
                val rows = musicDao.getSongLyricSearchBatch(
                    afterId, allowedParents, applyFilter, LYRIC_SEARCH_BATCH_SIZE
                )
                if (rows.isEmpty()) break
                for (row in rows) {
                    currentCoroutineContext().ensureActive()
                    if (lyricsContainPhrase(row.content, phrase)) {
                        matchingIds.add(row.id)
                        if (matchingIds.size == SEARCH_RESULTS_LIMIT) break
                    }
                }
                if (rows.size < LYRIC_SEARCH_BATCH_SIZE) break
                afterId = rows.last().id
            }
            if (matchingIds.isEmpty()) {
                emptyList()
            } else {
                musicDao.getSongsByIdsListSimple(matchingIds)
                    .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.title })
                    .map { SearchResultItem.SongItem(it.toSong()) }
            }
        }.flowOn(Dispatchers.IO)
    }

    override fun searchAlbums(query: String, minTracks: Int): Flow<List<Album>> {
        if (query.isBlank()) return flowOf(emptyList())
        // Same directory filter as searchSongs, so an album that only exists in an
        // excluded folder does not surface in search, on the phone or in the car.
        return combine(
            userPreferencesRepository.allowedDirectoriesFlow,
            userPreferencesRepository.blockedDirectoriesFlow
        ) { allowedDirs, blockedDirs ->
            allowedDirs to blockedDirs
        }.distinctUntilChanged().flatMapLatest { (allowedDirs, blockedDirs) ->
            reactiveAllowedDirsFlow(allowedDirs, blockedDirs).flatMapLatest { (allowedParentDirs, applyDirectoryFilter) ->
                musicDao.searchAlbums(query, allowedParentDirs, applyDirectoryFilter, minTracks)
            }
        }.map { entities ->
            entities.map { it.toAlbum() }
        }.flowOn(Dispatchers.IO)
    }

    override fun searchArtists(query: String): Flow<List<Artist>> {
        if (query.isBlank()) return flowOf(emptyList())
        return combine(
            userPreferencesRepository.allowedDirectoriesFlow,
            userPreferencesRepository.blockedDirectoriesFlow
        ) { allowedDirs, blockedDirs ->
            allowedDirs to blockedDirs
        }.distinctUntilChanged().flatMapLatest { (allowedDirs, blockedDirs) ->
            reactiveAllowedDirsFlow(allowedDirs, blockedDirs).flatMapLatest { (allowedParentDirs, applyDirectoryFilter) ->
                musicDao.searchArtists(query, allowedParentDirs, applyDirectoryFilter)
            }
        }.map { entities ->
            entities.map { it.toArtist() }
        }.withFolderArtwork().flowOn(Dispatchers.IO)
    }

    override suspend fun searchPlaylists(query: String): List<Playlist> {
        if (query.isBlank()) return emptyList()
        return playlistPreferencesRepository.userPlaylistsFlow.first()
            .filter { playlist ->
                playlist.name.contains(query, ignoreCase = true)
            }
    }

    override fun searchAll(query: String, filterType: SearchFilterType): Flow<List<SearchResultItem>> {
        if (query.isBlank()) return flowOf(emptyList())

        fun songs() = searchSongs(query).map { results -> results.map { SearchResultItem.SongItem(it) } }
        fun albums() =
            userPreferencesRepository.minTracksPerAlbumFlow.flatMapLatest { minTracks ->
                searchAlbums(query, minTracks).map { results -> results.map { SearchResultItem.AlbumItem(it) } }
            }
        fun artists() = searchArtists(query).map { results -> results.map { SearchResultItem.ArtistItem(it) } }
        fun playlists() = flow {
            emit(searchPlaylists(query).map { SearchResultItem.PlaylistItem(it) })
        }

        return when (filterType) {
            SearchFilterType.ALL -> combine(songs(), albums(), artists(), playlists()) { songs, albums, artists, playlists ->
                buildList {
                    addAll(songs)
                    addAll(albums)
                    addAll(artists)
                    addAll(playlists)
                }
            }
            SearchFilterType.SONGS -> songs()
            SearchFilterType.ALBUMS -> albums()
            SearchFilterType.ARTISTS -> artists()
            SearchFilterType.PLAYLISTS -> playlists()
            SearchFilterType.LYRICS -> searchSongsByLyrics(query)
        }.flowOn(Dispatchers.Default)
    }

    override suspend fun addSearchHistoryItem(query: String) {
        withContext(Dispatchers.IO) {
            searchHistoryDao.deleteByQuery(query)
            searchHistoryDao.insert(SearchHistoryEntity(query = query, timestamp = System.currentTimeMillis()))
        }
    }

    override suspend fun getRecentSearchHistory(limit: Int): List<SearchHistoryItem> {
        return withContext(Dispatchers.IO) {
            searchHistoryDao.getRecentSearches(limit).map { it.toSearchHistoryItem() }
        }
    }

    override suspend fun deleteSearchHistoryItemByQuery(query: String) {
        withContext(Dispatchers.IO) {
            searchHistoryDao.deleteByQuery(query)
        }
    }

    override suspend fun clearSearchHistory() {
        withContext(Dispatchers.IO) {
            searchHistoryDao.clearAll()
        }
    }

    override fun getMusicByGenre(genreId: String): Flow<List<Song>> {
        return combine(
            userPreferencesRepository.mockGenresEnabledFlow,
            userPreferencesRepository.allowedDirectoriesFlow,
            userPreferencesRepository.blockedDirectoriesFlow,
            userPreferencesRepository.genreDelimitersFlow,
            userPreferencesRepository.unsplitGenresFlow
        ) { mockEnabled, allowedDirs, blockedDirs, genreDelimiters, unsplitGenres ->
            GenreBrowseParams(mockEnabled, allowedDirs, blockedDirs, genreDelimiters, unsplitGenres)
        }.distinctUntilChanged().flatMapLatest { params ->
            val genreName = if (params.mockEnabled) "Mock" else genreId
            reactiveAllowedDirsFlow(params.allowedDirs, params.blockedDirs).flatMapLatest { (allowedParentDirs, applyDirectoryFilter) ->
                if (genreName.equals("unknown", ignoreCase = true)) {
                    musicDao.getSongsWithNullGenre(
                        allowedParentDirs = allowedParentDirs,
                        applyDirectoryFilter = applyDirectoryFilter
                    )
                } else {
                    // LIKE patterns are built from the configured genre
                    // delimiters, so a song stored as "Rock; Pop" is
                    // returned when browsing either "Rock" or "Pop".
                    musicDao.getSongsByGenreContainingRaw(
                        buildGenreSongsQuery(
                            genreName = genreName,
                            delimiters = params.genreDelimiters,
                            allowedParentDirs = allowedParentDirs,
                            applyDirectoryFilter = applyDirectoryFilter
                        )
                    )
                }
            }.map { entities ->
                // The LIKE patterns are a candidate pre-filter only: they can
                // over-match when a raw genre is an unsplit whole (e.g. "Pop"
                // matching "Pop/Rock"), so the exact membership check runs
                // here against the masked split.
                entities.filter { entity ->
                    genreName.equals("unknown", ignoreCase = true) ||
                        (entity.genre ?: "").splitArtistsByDelimiters(
                            params.genreDelimiters, emptyList(), params.unsplitGenres
                        ).any { it.equals(genreName, ignoreCase = true) }
                }.map { it.toSong() }
            }
        }.flowOn(Dispatchers.IO)
    }

    override fun getSongsByIds(songIds: List<String>): Flow<List<Song>> {
        if (songIds.isEmpty()) return flowOf(emptyList())
        val longIds = songIds.mapNotNull { it.toLongOrNull() }
        if (longIds.isEmpty()) return flowOf(emptyList())
        return musicDao.getSongsByIds(longIds, emptyList(), false).map { entities ->
            val songMap = entities.associate { it.id.toString() to it.toSong() }
            songIds.mapNotNull { songMap[it] }
        }.flowOn(Dispatchers.IO)
    }

    override suspend fun getSongByPath(path: String): Song? {
        return withContext(Dispatchers.IO) {
            musicDao.getSongByPath(path)?.toSong()
        }
    }

    override suspend fun invalidateCachesDependentOnAllowedDirectories() {
        Timber.tag("MusicRepo").i("invalidateCachesDependentOnAllowedDirectories called. Reactive flows will update automatically.")
    }

    override suspend fun getAllSongsOnce(): List<Song> = withContext(Dispatchers.IO) {
        val allowedDirs = userPreferencesRepository.allowedDirectoriesFlow.first()
        val blockedDirs = userPreferencesRepository.blockedDirectoriesFlow.first()
        val (allowedParentDirs, applyDirectoryFilter) =
            computeAllowedDirs(allowedDirs, blockedDirs)
        musicDao.getAllSongs(
            allowedParentDirs = allowedParentDirs,
            applyDirectoryFilter = applyDirectoryFilter
        ).first().map { it.toSong() }
    }

    override suspend fun getSongsByIdsOnce(songIds: Collection<String>): List<Song> = withContext(Dispatchers.IO) {
        val longIds = songIds.mapNotNull { it.toLongOrNull() }
        if (longIds.isEmpty()) return@withContext emptyList()
        val allowedDirs = userPreferencesRepository.allowedDirectoriesFlow.first()
        val blockedDirs = userPreferencesRepository.blockedDirectoriesFlow.first()
        val (allowedParentDirs, applyDirectoryFilter) =
            computeAllowedDirs(allowedDirs, blockedDirs)
        // The directory filter runs here rather than in SQL: binding every allowed folder next
        // to each batch of ids can pass SQLite's bound-variable limit on large libraries.
        val allowedParentDirSet = allowedParentDirs.toHashSet()
        longIds.chunked(SONGS_BY_ID_BATCH_SIZE).flatMap { batch ->
            musicDao.getSongsByIds(
                songIds = batch,
                allowedParentDirs = emptyList(),
                applyDirectoryFilter = false
            ).first()
        }.filter { entity ->
            // Same rule as the DAO's filter: cloud songs (negative ids) always pass.
            !applyDirectoryFilter || entity.id < 0 || entity.parentDirectoryPath in allowedParentDirSet
        }.map { it.toSong() }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun getDistinctAlbumArtSongs(): Flow<List<Song>> {
        return combine(
            userPreferencesRepository.allowedDirectoriesFlow,
            userPreferencesRepository.blockedDirectoriesFlow
        ) { allowedDirs, blockedDirs ->
            allowedDirs to blockedDirs
        }.distinctUntilChanged().flatMapLatest { (allowedDirs, blockedDirs) ->
            reactiveAllowedDirsFlow(allowedDirs, blockedDirs).flatMapLatest { (allowedParentDirs, applyDirectoryFilter) ->
                musicDao.getDistinctAlbumArtSongs(
                    allowedParentDirs = allowedParentDirs,
                    applyDirectoryFilter = applyDirectoryFilter
                )
            }
        }.map { entities ->
            entities.map { it.toSong() }
        }.distinctUntilChanged().flowOn(Dispatchers.IO)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun getHomeMixPreviewSongs(limit: Int): Flow<List<Song>> {
        return combine(
            userPreferencesRepository.allowedDirectoriesFlow,
            userPreferencesRepository.blockedDirectoriesFlow
        ) { allowedDirs, blockedDirs ->
            allowedDirs to blockedDirs
        }.distinctUntilChanged().flatMapLatest { (allowedDirs, blockedDirs) ->
            reactiveAllowedDirsFlow(allowedDirs, blockedDirs).flatMapLatest { (allowedParentDirs, applyDirectoryFilter) ->
                musicDao.getHomeMixPreviewSongs(
                    limit = limit,
                    allowedParentDirs = allowedParentDirs,
                    applyDirectoryFilter = applyDirectoryFilter
                )
            }
        }.map { entities ->
            entities.map { it.toSong() }
        }.distinctUntilChanged().flowOn(Dispatchers.IO)
    }

    override suspend fun getAllAlbumsOnce(storageFilter: StorageFilter, minTracks: Int): List<Album> = withContext(Dispatchers.IO) {
        val filter = warmDirFilter()
        musicDao.getAlbumsPage(
            allowedParentDirs = filter.allowedParentDirs,
            applyDirectoryFilter = filter.applyFilter,
            sortOrder = SortOption.AlbumTitleAZ.storageKey,
            filterMode = storageFilter.toFilterMode(),
            minTracks = minTracks,
            limit = Int.MAX_VALUE,
            offset = 0
        ).map { it.toAlbum() }
    }

    override suspend fun getAllArtistsOnce(): List<Artist> = withContext(Dispatchers.IO) {
        val filter = warmDirFilter()
        musicDao.getArtistsWithSongCountsFiltered(
            allowedParentDirs = filter.allowedParentDirs,
            applyDirectoryFilter = filter.applyFilter,
            filterMode = StorageFilter.ALL.toFilterMode()
        ).first().map { it.toArtist().withFolderArtwork() }
    }

    override suspend fun setFavoriteStatus(songId: String, isFavorite: Boolean) = withContext(Dispatchers.IO) {
        val id = songId.toLongOrNull() ?: return@withContext
        val repo = jellyfinRepository
        val jellyfinId = if (id < 0L && repo != null) {
            val contentUri = musicDao.getJellyfinContentUriBySongId(id)
            contentUri?.removePrefix("jellyfin://")
                ?.takeIf { it.isNotBlank() && it != contentUri }
        } else {
            null
        }
        // A Navidrome song belongs to exactly one account, named by its URI; the star
        // goes to that account only. Legacy URIs resolve to the migrated account.
        val navidromeTarget = if (id < 0L && jellyfinId == null) {
            val ref = NavidromeSongUri.parse(musicDao.getNavidromeContentUriBySongId(id))
            val accounts = navidromeAccountsProvider?.get()
            if (ref != null && accounts != null) {
                accounts.forSong(ref)?.takeIf { it.record.enabled }?.let { it to ref.songId }
            } else {
                null
            }
        } else {
            null
        }

        val writeLocalFavorite: suspend () -> Unit = {
            if (isFavorite) {
                favoritesDao.setFavorite(
                    com.startune.music.data.database.FavoritesEntity(
                        songId = id,
                        isFavorite = true
                    )
                )
            } else {
                favoritesDao.removeFavorite(id)
            }
        }

        if (jellyfinId != null && repo != null) {
            // Record the account-bound mutation, update Room, and launch the push atomically under
            // localFavoritesMutex; if the Room write fails or is cancelled, clean up immediately so
            // later sync passes are never blocked for this song.
            repo.withLocalFavoriteLock {
                val token = repo.recordLocalFavoriteMutation(jellyfinId, isFavorite)
                var pushLaunched = false
                try {
                    writeLocalFavorite()
                    if (token != null) {
                        repositoryScope.launch {
                            repo.pushFavoriteChange(jellyfinId, isFavorite, token)
                        }
                        pushLaunched = true
                    }
                } finally {
                    if (token != null && !pushLaunched) {
                        repo.clearLocalFavoriteMutation(jellyfinId, isFavorite, token)
                    }
                }
            }
        } else if (navidromeTarget != null) {
            // Same shape as the Jellyfin path: record the account-bound mutation, update
            // Room, and launch the push atomically under the account's local lock. A
            // failed push queues for the next sync and never loses the local favourite.
            val (navidromeRepo, serverSongId) = navidromeTarget
            navidromeRepo.withLocalFavoriteLock {
                val token = navidromeRepo.recordLocalFavoriteMutation(serverSongId, isFavorite)
                var pushLaunched = false
                try {
                    writeLocalFavorite()
                    if (token != null) {
                        repositoryScope.launch {
                            navidromeRepo.pushFavoriteChange(serverSongId, isFavorite, token)
                        }
                        pushLaunched = true
                    }
                } finally {
                    if (token != null && !pushLaunched) {
                        navidromeRepo.clearLocalFavoriteMutation(serverSongId, isFavorite, token)
                    }
                }
            }
        } else {
            writeLocalFavorite()
        }
    }

    override suspend fun getFavoriteSongIdsOnce(): Set<String> = withContext(Dispatchers.IO) {
        favoritesDao.getFavoriteSongIdsOnce()
            .map { it.toString() }
            .toSet()
    }

    override fun getFavoriteSongIdsFlow(): Flow<Set<String>> {
        return favoritesDao.getFavoriteSongIds()
            .map { ids -> ids.asSequence().map(Long::toString).toSet() }
            .distinctUntilChanged()
    }

    override suspend fun toggleFavoriteStatus(songId: String): Boolean = withContext(Dispatchers.IO) {
        val id = songId.toLongOrNull() ?: return@withContext false
        val isFav = favoritesDao.isFavorite(id) ?: false
        val newFav = !isFav
        setFavoriteStatus(songId, newFav)
        return@withContext newFav
    }

    override fun getSong(songId: String): Flow<Song?> {
        val longId = songId.toLongOrNull()
        return if (longId != null) {
            musicDao.getSongById(longId).map { it?.toSong() }.flowOn(Dispatchers.IO)
        } else {
            flowOf(null)
        }
    }

    private data class GenreBrowseParams(
        val mockEnabled: Boolean,
        val allowedDirs: Set<String>,
        val blockedDirs: Set<String>,
        val genreDelimiters: List<String>,
        val unsplitGenres: List<String>
    )

    private data class GenreListParams(
        val allowedDirs: Set<String>,
        val blockedDirs: Set<String>,
        val genreDelimiters: List<String>,
        val unsplitGenres: List<String>
    )

    private fun buildGenreSongsQuery(
        genreName: String,
        delimiters: List<String>,
        allowedParentDirs: List<String>,
        applyDirectoryFilter: Boolean
    ): SimpleSQLiteQuery {
        val args = mutableListOf<Any?>()
        val sql = StringBuilder("SELECT * FROM songs WHERE ")
        if (applyDirectoryFilter && allowedParentDirs.isNotEmpty()) {
            sql.append("(id < 0 OR parent_directory_path IN (")
            sql.append(allowedParentDirs.joinToString(", ") { "?" })
            sql.append(")) AND ")
            args.addAll(allowedParentDirs)
        }
        val patterns = buildGenreLikePatterns(genreName, delimiters)
        sql.append("(")
        sql.append(patterns.joinToString(" OR ") { "genre LIKE ?" })
        sql.append(") ORDER BY title ASC")
        args.addAll(patterns)
        return SimpleSQLiteQuery(sql.toString(), args.toTypedArray())
    }

    private fun buildGenreLikePatterns(genreName: String, delimiters: List<String>): List<String> {
        val patterns = mutableListOf(genreName)
        for (delimiter in delimiters) {
            patterns += "$genreName$delimiter%"
            patterns += "%$delimiter $genreName"
            patterns += "%$delimiter$genreName"
            patterns += "%$delimiter $genreName$delimiter%"
            patterns += "%$delimiter$genreName$delimiter%"
        }
        return patterns
    }

    override fun getGenres(): Flow<List<Genre>> {
        return combine(
            userPreferencesRepository.allowedDirectoriesFlow,
            userPreferencesRepository.blockedDirectoriesFlow,
            userPreferencesRepository.genreDelimitersFlow,
            userPreferencesRepository.unsplitGenresFlow
        ) { allowedDirs, blockedDirs, genreDelimiters, unsplitGenres ->
            GenreListParams(allowedDirs, blockedDirs, genreDelimiters, unsplitGenres)
        }.distinctUntilChanged().flatMapLatest { (allowedDirs, blockedDirs, genreDelimiters, unsplitGenres) ->
            reactiveAllowedDirsFlow(allowedDirs, blockedDirs).flatMapLatest { (allowedParentDirs, applyDirectoryFilter) ->
                combine(
                    musicDao.getUniqueGenres(
                        allowedParentDirs = allowedParentDirs,
                        applyDirectoryFilter = applyDirectoryFilter
                    ),
                    musicDao.hasUnknownGenre(
                        allowedParentDirs = allowedParentDirs,
                        applyDirectoryFilter = applyDirectoryFilter
                    )
                ) { genreNames, hasUnknown ->
                        val knownGenres = genreNames
                            .asSequence()
                            .flatMap { raw -> raw.splitArtistsByDelimiters(genreDelimiters, emptyList(), unsplitGenres) }
                            .map { buildGenre(it) }
                            .distinctBy { it.id }
                            .sortedBy { it.name.lowercase() }
                            .toList()
                        val unknownAlreadyPresent = knownGenres.any { it.id == UNKNOWN_GENRE_ID }
                        if (hasUnknown && !unknownAlreadyPresent) {
                            knownGenres + buildGenre(UNKNOWN_GENRE_NAME)
                        } else {
                            knownGenres
                        }
                    }
            }
        }.conflate().flowOn(Dispatchers.IO)
    }

    private fun buildGenre(genreName: String): Genre {
        val id = if (genreName.equals(UNKNOWN_GENRE_NAME, ignoreCase = true)) {
            UNKNOWN_GENRE_ID
        } else {
            genreName
                .lowercase()
                .replace(" ", "_")
                .replace("/", "_")
        }
        val lightThemeColor = GenreThemeUtils.getGenreThemeColor(id, isDark = false)
        val darkThemeColor = GenreThemeUtils.getGenreThemeColor(id, isDark = true)
        return Genre(
            id = id,
            name = genreName,
            lightColorHex = lightThemeColor.container.toHexString(),
            onLightColorHex = lightThemeColor.onContainer.toHexString(),
            darkColorHex = darkThemeColor.container.toHexString(),
            onDarkColorHex = darkThemeColor.onContainer.toHexString()
        )
    }

    override suspend fun getLyrics(
        song: Song,
        sourcePreference: LyricsSourcePreference,
        forceRefresh: Boolean
    ): Lyrics? {
        return lyricsRepository.getLyrics(song, sourcePreference, forceRefresh)
    }

    override suspend fun getStoredLyrics(song: Song): Pair<Lyrics, String>? {
        return lyricsRepository.getStoredLyrics(song)
    }

    /**
     * Fetches a song's lyrics from the LRCLIB API, persists them in the database
     * and returns them as a parsed Lyrics object.
     *
     * @param song The song to look up lyrics for.
     * @return A Result object containing the Lyrics object if found, or an error.
     */
    override suspend fun getLyricsFromRemote(song: Song): Result<Pair<Lyrics, String>> {
        return lyricsRepository.fetchFromRemote(song)
    }

    override suspend fun searchRemoteLyrics(song: Song): Result<Pair<String, List<LyricsSearchResult>>> {
        return lyricsRepository.searchRemote(song)
    }

    override suspend fun searchRemoteLyricsByQuery(title: String, artist: String?): Result<Pair<String, List<LyricsSearchResult>>> {
        return lyricsRepository.searchRemoteByQuery(title, artist)
    }

    override suspend fun updateLyrics(songId: Long, lyrics: String) {
        lyricsRepository.updateLyrics(songId, lyrics)
    }

    override suspend fun resetLyrics(songId: Long) {
        lyricsRepository.resetLyrics(songId)
    }

    override suspend fun resetAllLyrics() {
        lyricsRepository.resetAllLyrics()
    }

    override fun getMusicFolders(storageFilter: StorageFilter): Flow<List<MusicFolder>> {
        return combine(
            userPreferencesRepository.allowedDirectoriesFlow,
            userPreferencesRepository.blockedDirectoriesFlow,
            userPreferencesRepository.isFolderFilterActiveFlow,
            userPreferencesRepository.foldersSourceFlow
        ) { allowedDirs, blockedDirs, isFolderFilterActive, folderSource ->
            FolderFlowConfig(
                allowedDirs = allowedDirs,
                blockedDirs = blockedDirs,
                isFolderFilterActive = isFolderFilterActive,
                folderSource = folderSource
            )
        }.distinctUntilChanged().flatMapLatest { config ->
            reactiveAllowedDirsFlow(
                allowedDirs = config.allowedDirs,
                blockedDirs = config.blockedDirs
            ).flatMapLatest { (allowedParentDirs, applyDirectoryFilter) ->
                musicDao.getFolderSongs(
                    allowedParentDirs = allowedParentDirs,
                    applyDirectoryFilter = applyDirectoryFilter,
                    filterMode = storageFilter.toFilterMode()
                ).map { folderSongs ->
                    folderTreeBuilder.buildFolderTree(
                        folderSongs = folderSongs,
                        allowedDirs = config.allowedDirs,
                        blockedDirs = config.blockedDirs,
                        isFolderFilterActive = config.isFolderFilterActive,
                        folderSource = config.folderSource,
                        context = context
                    )
                }
            }
        }.conflate().flowOn(Dispatchers.IO)
    }

    private data class FolderFlowConfig(
        val allowedDirs: Set<String>,
        val blockedDirs: Set<String>,
        val isFolderFilterActive: Boolean,
        val folderSource: FolderSource
    )

    override suspend fun deleteById(id: Long) {
        musicDao.deleteById(id)
    }

    override suspend fun getSongIdsSorted(
        sortOption: SortOption,
        storageFilter: com.startune.music.data.model.StorageFilter
    ): List<Long> = withContext(Dispatchers.IO) {
        val filter = warmDirFilter()
        musicDao.getSongIdsSorted(
            allowedParentDirs = filter.allowedParentDirs,
            applyDirectoryFilter = filter.applyFilter,
            sortOrder = sortOption.storageKey,
            filterMode = storageFilter.toFilterMode(),
            secondarySortOrder = sortOption.resolveSecondarySongSort(
                userPreferencesRepository.songsSecondarySortOptionFlow.first()
            )?.storageKey
        )
    }

    override suspend fun getFavoriteSongIdsSorted(
        sortOption: SortOption,
        storageFilter: com.startune.music.data.model.StorageFilter
    ): List<Long> = withContext(Dispatchers.IO) {
        val filter = warmDirFilter()
        musicDao.getFavoriteSongIdsSorted(
            allowedParentDirs = filter.allowedParentDirs,
            applyDirectoryFilter = filter.applyFilter,
            sortOrder = sortOption.storageKey,
            filterMode = storageFilter.toFilterMode()
        )
    }

    override suspend fun getSongIdByContentUri(contentUri: String): Long? =
        withContext(Dispatchers.IO) {
            musicDao.getSongIdByContentUri(contentUri)
        }

}
