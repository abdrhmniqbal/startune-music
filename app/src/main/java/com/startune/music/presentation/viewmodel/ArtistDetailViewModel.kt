package com.startune.music.presentation.viewmodel

import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import android.content.Context
import android.net.Uri
import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.startune.music.R
import com.startune.music.data.lastfm.LastFmRepository
import com.startune.music.data.lastfm.isDisambiguationBio
import com.startune.music.data.model.Artist
import com.startune.music.data.model.Song
import com.startune.music.data.musicbrainz.MusicBrainzArtist
import com.startune.music.data.musicbrainz.MusicBrainzRepository
import com.startune.music.data.network.deezer.DeezerArtistCandidate
import com.startune.music.data.repository.ArtistImageRepository
import com.startune.music.data.repository.MusicRepository
import com.startune.music.data.stats.PlaybackStatsRepository
import com.startune.music.data.stats.StatsTimeRange
import com.startune.music.data.preferences.UserPreferencesRepository
import com.startune.music.utils.GenreParser
import com.startune.music.utils.LocalArtworkUri
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import timber.log.Timber
import javax.inject.Inject

/**
 * Holds the full UI state for ArtistDetailScreen.
 *
 * [effectiveImageUrl] is the resolved image to display (custom takes priority over Deezer).
 * It is updated after artist data loads and again whenever the user changes the custom image.
 */
data class ArtistDetailUiState(
    val artist: Artist? = null,
    val songs: List<Song> = emptyList(),
    val albumSections: List<ArtistAlbumSection> = emptyList(),
    val featuredOnSections: List<ArtistAlbumSection> = emptyList(),
    val popularTracks: List<Song> = emptyList(),
    val playCounts: Map<String, Int> = emptyMap(),
    val effectiveImageUrl: String? = null,
    val isLoading: Boolean = false,
    val error: String? = null
)

@Immutable
data class ArtistAlbumSection(
    val albumId: Long,
    val title: String,
    val year: Int?,
    val genre: String?,
    val albumArtUriString: String?,
    val songs: List<Song>
)

@HiltViewModel
class ArtistDetailViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val musicRepository: MusicRepository,
    private val lastFmRepository: LastFmRepository,
    private val musicBrainzRepository: MusicBrainzRepository,
    private val artistImageRepository: ArtistImageRepository,
    private val userPreferencesRepository: UserPreferencesRepository,
    private val playbackStatsRepository: PlaybackStatsRepository,
    val themeStateHolder: ThemeStateHolder,
    savedStateHandle: SavedStateHandle
) : ViewModel(), ArtistArtworkController {

    private val _uiState = MutableStateFlow(ArtistDetailUiState())
    val uiState: StateFlow<ArtistDetailUiState> = _uiState.asStateFlow()

    /**
     * Pre-warmed color scheme for the current artist image.
     * This is populated synchronously (from the processor's LRU/DB cache) before [uiState]
     * marks [ArtistDetailUiState.isLoading] = false, so the screen has the correct palette
     * on its very first composition — no flash from system colors.
     *
     * Consumers should read this directly instead of calling [ThemeStateHolder.getAlbumColorSchemeFlow]
     * in order to avoid the initial-null-emission that causes the flash.
     */
    private val _artistColorScheme = MutableStateFlow<ColorSchemePair?>(null)
    val artistColorScheme: StateFlow<ColorSchemePair?> = _artistColorScheme.asStateFlow()

    private var currentLoadJob: Job? = null
    private var loadedArtistId: Long? = null
    private val bioFetchAttempted = mutableSetOf<Long>()
    private val bioParagraphRefetchAttempted = mutableSetOf<Long>()
    private val bioDisambiguationAttempted = mutableSetOf<Long>()

    /** Candidates for the "choose artist" picker, shown when a name is shared. */
    private val _artistCandidates = MutableStateFlow<List<MusicBrainzArtist>>(emptyList())
    val artistCandidates: StateFlow<List<MusicBrainzArtist>> = _artistCandidates.asStateFlow()

    private val _isResolvingArtist = MutableStateFlow(false)
    val isResolvingArtist: StateFlow<Boolean> = _isResolvingArtist.asStateFlow()

    /** True while the "choose artist" picker sheet is open. */
    val externalArtistBiosEnabled: StateFlow<Boolean> =
        userPreferencesRepository.externalArtistBiosEnabledFlow
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    private val _showArtistPicker = MutableStateFlow(false)
    val showArtistPicker: StateFlow<Boolean> = _showArtistPicker.asStateFlow()

    /** Artist waiting on a picker choice; set when the picker opens. */
    private var pendingArtistForPicker: Artist? = null

    init {
        savedStateHandle.getStateFlow<String?>("artistId", null)
            .onEach { idString ->
                if (idString != null) {
                    val artistId = idString.toLongOrNull()
                    if (artistId != null) {
                        loadArtistData(artistId)
                    } else {
                        _uiState.update { it.copy(error = context.getString(R.string.invalid_artist_id), isLoading = false) }
                    }
                } else {
                    _uiState.update { it.copy(error = context.getString(R.string.artist_id_not_found), isLoading = false) }
                }
            }
            .launchIn(viewModelScope)
    }

    private fun loadArtistData(id: Long) {
        loadedArtistId = id
        currentLoadJob?.cancel()
        currentLoadJob = viewModelScope.launch {
            Timber.tag("ArtistDebug").d("loadArtistData: id=$id")
            _uiState.update { it.copy(isLoading = true, error = null) }
            try {
                val artistDetailsFlow = musicRepository.getArtistById(id)
                val artistSongsFlow = musicRepository.getSongsForArtist(id)

                combine(
                    artistDetailsFlow,
                    artistSongsFlow,
                    userPreferencesRepository.groupLocalAlbumsByTitleFlow
                ) { artist, songs, groupLocalAlbumsByTitle ->
                    Timber.tag("ArtistDebug").d("loadArtistData: id=$id found=${artist != null} songs=${songs.size}")
                    Triple(artist, songs, groupLocalAlbumsByTitle)
                }
                    .catch { e ->
                        _uiState.update {
                            it.copy(
                                error = context.getString(R.string.error_loading_artist, e.localizedMessage ?: ""),
                                isLoading = false
                            )
                        }
                    }
                    .collect { (artist, songs, groupLocalAlbumsByTitle) ->
                        if (artist == null) {
                            _uiState.update {
                                it.copy(error = context.getString(R.string.could_not_find_artist), isLoading = false)
                            }
                            return@collect
                        }

                        maybeFetchArtistBio(artist)

                        val albumSections = buildAlbumSections(songs, groupLocalAlbumsByTitle)
                        val orderedSongs = albumSections.flatMap { it.songs }

                        val songsById = songs.associateBy { it.id }
                        val allRankedTracks = try {
                            playbackStatsRepository.loadTopTracks(StatsTimeRange.ALL, songs, Int.MAX_VALUE)
                        } catch (e: Exception) {
                            Timber.tag("ArtistDebug").w("Failed to load artist top tracks: ${e.message}")
                            emptyList()
                        }
                        val rankedTracks = allRankedTracks.mapNotNull { songsById[it.songId] }
                        val playCounts = allRankedTracks.associate { it.songId to it.playCount }
                        val popularTracks = if (rankedTracks.size >= 5) {
                            rankedTracks.take(5)
                        } else {
                            (rankedTracks + songs.sortedByDescending { it.dateAdded }
                                .filter { it !in rankedTracks }).take(5)
                        }

                        val (primarySections, featuredSections) = albumSections.partition { section ->
                            section.songs.any { song ->
                                (song.albumArtist ?: song.artist).trim()
                                    .equals(artist.name, ignoreCase = true)
                            }
                        }

                        val effectiveUrl = try {
                            artistImageRepository.getEffectiveArtistImageUrl(
                                artistId = artist.id,
                                artistName = artist.name
                            )
                        } catch (e: Exception) {
                            Timber.tag("ArtistDebug").w("Failed to resolve effective artist image: ${e.message}")
                            artist.effectiveImageUrl
                        }

                        val newScheme = if (!effectiveUrl.isNullOrBlank()) {
                            try {
                                themeStateHolder.getOrGenerateColorScheme(effectiveUrl)
                            } catch (e: Exception) {
                                Timber.tag("ArtistDebug").w("Color scheme pre-warm failed: ${e.message}")
                                null
                            }
                        } else null

                        _artistColorScheme.value = newScheme
                        _uiState.value = ArtistDetailUiState(
                            artist = artist.copy(
                                imageUrl = if (artist.customImageUri.isNullOrBlank()) effectiveUrl else artist.imageUrl
                            ),
                            songs = orderedSongs,
                            albumSections = primarySections,
                            featuredOnSections = featuredSections,
                            popularTracks = popularTracks,
                            playCounts = playCounts,
                            effectiveImageUrl = effectiveUrl,
                            isLoading = false
                        )
                    }

            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        error = context.getString(R.string.error_loading_artist, e.localizedMessage ?: ""),
                        isLoading = false
                    )
                }
            }
        }
    }

    /**
     * Fetches the artist bio from Last.fm once, when the cached bio is missing.
     * Bios cached before the paragraph fix were flattened to one block, so a
     * bio without paragraph breaks is re-fetched once for the fixed text.
     * A cached disambiguation bio is re-fetched once too: it means the name
     * is shared, and the resolution below pins the right artist.
     * The result is stored in Room, so repeat views cost no proxy usage; the
     * artist flow re-emits with the bio once it is saved.
     */
    private fun maybeFetchArtistBio(artist: Artist) {
        val bio = artist.bio
        val needsFetch = when {
            bio.isNullOrBlank() -> bioFetchAttempted.add(artist.id)
            isDisambiguationBio(bio) -> bioDisambiguationAttempted.add(artist.id)
            !bio.contains("\n\n") -> bioParagraphRefetchAttempted.add(artist.id)
            else -> false
        }
        if (!needsFetch) return
        viewModelScope.launch {
            val enabled = runCatching {
                userPreferencesRepository.externalArtistBiosEnabledFlow.first()
            }.getOrDefault(false)
            if (!enabled) {
                bioFetchAttempted.remove(artist.id)
                bioDisambiguationAttempted.remove(artist.id)
                bioParagraphRefetchAttempted.remove(artist.id)
                return@launch
            }
            resolveArtistBio(artist)
        }
    }

    /**
     * Pins the artist's identity before fetching the bio, best evidence first:
     * the stored MusicBrainz ID override, then a single distinct ID from the
     * songs' MusicBrainz tags, then a name lookup. A disambiguation bio from
     * the name lookup means the name is shared, so the picker is opened and
     * the user chooses; the wrong text is never saved. Nothing is guessed
     * from search score: the top MusicBrainz hit for BIBI is a fictitious
     * character, not the singer.
     */
    private suspend fun resolveArtistBio(artist: Artist) {
        // A cached disambiguation bio means the name fetch also saved the
        // wrong artist's image, so the re-fetch replaces the image too.
        val hadDisambiguationBio = artist.bio?.let(::isDisambiguationBio) == true
        artist.lastFmMbid?.takeIf { it.isNotBlank() }?.let { mbid ->
            fetchAndSaveBio(artist, mbid, replaceImage = hadDisambiguationBio)
            return
        }
        val tagMbids = runCatching { musicRepository.getMbArtistIdsForArtist(artist.id) }
            .getOrDefault(emptyList())
        if (tagMbids.size == 1) {
            val mbid = tagMbids.first()
            runCatching { musicRepository.updateArtistMbid(artist.id, mbid) }
            fetchAndSaveBio(artist, mbid, replaceImage = hadDisambiguationBio)
            return
        }
        val lastFmFetched = lastFmRepository.fetchArtistBio(artist.name)
        if (lastFmFetched != null) {
            if (isDisambiguationBio(lastFmFetched.bio)) {
                openArtistPicker(artist)
                return
            }
            runCatching {
                musicRepository.updateArtistBio(artist.id, lastFmFetched.bio, lastFmFetched.imageUrl)
            }.onFailure {
                Timber.tag("ArtistDebug").w("Failed to save Last.fm bio: ${it.message}")
            }
            return
        }

        // Last.fm artist.getInfo unavailable (e.g. HTTP 403 Pro Required): resolve via MusicBrainz + Wikipedia.
        val candidates = musicBrainzRepository.searchArtists(artist.name)
        val exactMatches = candidates.filter {
            it.name.equals(artist.name.trim(), ignoreCase = true) && it.score >= 90
        }
        val topScoreMatches = exactMatches.filter { it.score >= 95 }
        when {
            exactMatches.size == 1 || topScoreMatches.size == 1 -> {
                val chosen = (if (exactMatches.size == 1) exactMatches else topScoreMatches).first()
                val bio = musicBrainzRepository.fetchArtistBioByMbid(chosen.mbid)
                    ?: musicBrainzRepository.fetchArtistBioByName(artist.name)
                    ?: return
                runCatching {
                    musicRepository.updateArtistMbid(artist.id, chosen.mbid)
                    musicRepository.updateArtistBio(artist.id, bio.bio, bio.imageUrl, replaceImage = hadDisambiguationBio)
                }.onFailure {
                    Timber.tag("ArtistDebug").w("Failed to save resolved artist bio: ${it.message}")
                }
            }
            topScoreMatches.size > 1 -> {
                openArtistPicker(artist)
            }
            else -> {
                val bio = musicBrainzRepository.fetchArtistBioByName(artist.name) ?: return
                runCatching {
                    musicRepository.updateArtistBio(artist.id, bio.bio, bio.imageUrl, replaceImage = hadDisambiguationBio)
                }.onFailure {
                    Timber.tag("ArtistDebug").w("Failed to save Wikipedia artist bio: ${it.message}")
                }
            }
        }
    }

    private suspend fun fetchAndSaveBio(artist: Artist, mbid: String, replaceImage: Boolean) {
        val fetched = lastFmRepository.fetchArtistBio(artist.name, mbid)
            ?: musicBrainzRepository.fetchArtistBioByMbid(mbid)
            ?: return
        runCatching {
            musicRepository.updateArtistBio(artist.id, fetched.bio, fetched.imageUrl, replaceImage)
        }.onFailure {
            Timber.tag("ArtistDebug").w("Failed to save artist bio: ${it.message}")
        }
    }

    /**
     * Opens the "choose artist" picker: searches MusicBrainz for real
     * performers with this name. No candidates means the search failed;
     * the bio stays empty rather than showing the wrong artist.
     */
    fun openArtistPicker(artist: Artist) {
        if (!externalArtistBiosEnabled.value) return
        pendingArtistForPicker = artist
        _showArtistPicker.value = true
        viewModelScope.launch {
            _isResolvingArtist.value = true
            _artistCandidates.value = musicBrainzRepository.searchArtists(artist.name)
            _isResolvingArtist.value = false
        }
    }

    /** Saves the picked identity and re-fetches the bio (and image) for it. */
    fun selectArtistCandidate(candidate: MusicBrainzArtist) {
        val artist = pendingArtistForPicker ?: return
        pendingArtistForPicker = null
        _artistCandidates.value = emptyList()
        _showArtistPicker.value = false
        viewModelScope.launch {
            runCatching { musicRepository.updateArtistMbid(artist.id, candidate.mbid) }
                .onFailure {
                    Timber.tag("ArtistDebug").w("Failed to save artist MBID: ${it.message}")
                }
            fetchAndSaveBio(artist, candidate.mbid, replaceImage = true)
        }
    }

    fun closeArtistPicker() {
        pendingArtistForPicker = null
        _artistCandidates.value = emptyList()
        _showArtistPicker.value = false
    }

    /**
     * Called from the UI when the user selects a custom image from the system photo picker.
     * Copies the image to internal storage, persists the path to DB, and triggers palette regeneration.
     */
    /** Re-attempts loading the artist after a failure (wired to the error-state retry button). */
    fun retry() {
        loadedArtistId?.let { loadArtistData(it) }
    }

    private val _artworkSearchQuery = MutableStateFlow("")
    override val artworkSearchQuery: StateFlow<String> = _artworkSearchQuery.asStateFlow()

    private val _artworkCandidates = MutableStateFlow<List<DeezerArtistCandidate>>(emptyList())
    override val artworkCandidates: StateFlow<List<DeezerArtistCandidate>> = _artworkCandidates.asStateFlow()

    private val _isSearchingArtwork = MutableStateFlow(false)
    override val isSearchingArtwork: StateFlow<Boolean> = _isSearchingArtwork.asStateFlow()

    private var artworkSearchJob: Job? = null

    /**
     * Open the artwork picker: search Deezer right away for the artist name.
     */
    override fun openArtworkSearch(artistName: String) {
        _artworkSearchQuery.value = artistName
        artworkSearchJob?.cancel()
        searchArtworkNow(artistName)
    }

    /**
     * Update the picker search query; the search runs 350 ms after the last
     * keystroke, like old Startune's debounced sheet search.
     */
    override fun setArtworkSearchQuery(query: String) {
        _artworkSearchQuery.value = query
        artworkSearchJob?.cancel()
        if (query.isBlank()) {
            _artworkCandidates.value = emptyList()
            _isSearchingArtwork.value = false
            return
        }
        artworkSearchJob = viewModelScope.launch {
            delay(350)
            searchArtworkNow(query)
        }
    }

    override fun closeArtworkSearch() {
        artworkSearchJob?.cancel()
        artworkSearchJob = null
    }

    private fun searchArtworkNow(query: String) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            _artworkCandidates.value = emptyList()
            _isSearchingArtwork.value = false
            return
        }
        artworkSearchJob = viewModelScope.launch {
            _isSearchingArtwork.value = true
            try {
                _artworkCandidates.value = artistImageRepository.searchDeezerArtists(trimmed)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.tag("ArtistDebug").w("Deezer artwork search failed: ${e.message}")
                _artworkCandidates.value = emptyList()
            } finally {
                _isSearchingArtwork.value = false
            }
        }
    }

    /**
     * Apply a Deezer picture picked in the artwork sheet. The picture is
     * downloaded and stored as the custom image, so it sticks until Reset to
     * default. Returns false when the download or save failed.
     */
    override suspend fun applyDeezerArtwork(pictureUrl: String): Boolean {
        val artistId = _uiState.value.artist?.id ?: return false
        return try {
            val internalPath = artistImageRepository.setCustomArtistImageFromUrl(context, artistId, pictureUrl)
            if (internalPath.isNullOrBlank()) {
                false
            } else {
                applyCustomImageInternalPath(internalPath)
                true
            }
        } catch (e: Exception) {
            Timber.tag("ArtistDebug").e("Failed to apply Deezer artwork: ${e.message}")
            false
        }
    }

    private suspend fun applyCustomImageInternalPath(internalPath: String) {
        val oldEffectiveUrl = _uiState.value.effectiveImageUrl

        if (!oldEffectiveUrl.isNullOrBlank() && oldEffectiveUrl != internalPath) {
            themeStateHolder.forceRegenerateColorScheme(oldEffectiveUrl)
        }
        val newScheme = try {
            themeStateHolder.forceRegenerateColorScheme(internalPath)
            themeStateHolder.getOrGenerateColorScheme(internalPath)
        } catch (e: Exception) {
            Timber.tag("ArtistDebug").w("Failed to regenerate color scheme for custom image: ${e.message}")
            null
        }

        _artistColorScheme.value = newScheme
        _uiState.update { state ->
            val effectiveUrlWithBust = "$internalPath?t=${System.currentTimeMillis()}"
            state.copy(
                effectiveImageUrl = effectiveUrlWithBust,
                artist = state.artist?.copy(customImageUri = internalPath)
            )
        }
    }

    override fun setCustomImage(sourceUri: Uri) {
        val artistId = _uiState.value.artist?.id ?: return
        viewModelScope.launch {
            try {
                val internalPath = artistImageRepository.setCustomArtistImage(context, artistId, sourceUri)
                if (!internalPath.isNullOrBlank()) {
                    applyCustomImageInternalPath(internalPath)
                }
            } catch (e: Exception) {
                Timber.tag("ArtistDebug").e("Failed to set custom image: ${e.message}")
            }
        }
    }

    /**
     * Called when the user wants to revert to the Deezer-sourced image.
     */
    override fun clearCustomImage() {
        val artist = _uiState.value.artist ?: return
        viewModelScope.launch {
            try {
                val oldEffectiveUrl = _uiState.value.effectiveImageUrl
                artistImageRepository.clearCustomArtistImage(context, artist.id)

                val deezerUrl = artistImageRepository.getArtistImageUrl(artist.name, artist.id)
                val newEffectiveUrl = deezerUrl.takeIf { !it.isNullOrBlank() }

                if (!oldEffectiveUrl.isNullOrBlank()) {
                    themeStateHolder.forceRegenerateColorScheme(oldEffectiveUrl)
                }

                val newScheme = if (!newEffectiveUrl.isNullOrBlank()) {
                    try {
                        themeStateHolder.getOrGenerateColorScheme(newEffectiveUrl)
                    } catch (e: Exception) {
                        Timber.tag("ArtistDebug").w("Failed to regenerate palette after clear: ${e.message}")
                        null
                    }
                } else null

                _artistColorScheme.value = newScheme
                _uiState.update { state ->
                    state.copy(
                        effectiveImageUrl = newEffectiveUrl,
                        artist = state.artist?.copy(customImageUri = null, imageUrl = deezerUrl)
                    )
                }

            } catch (e: Exception) {
                Timber.tag("ArtistDebug").e("Failed to clear custom image: ${e.message}")
            }
        }
    }

    fun removeSongFromAlbumSection(songId: String) {
        _uiState.update { currentState ->
            val updatedAlbumSections = currentState.albumSections.map { section ->
                val updatedSongs = section.songs.filterNot { it.id == songId }
                section.copy(songs = updatedSongs)
            }.filter { it.songs.isNotEmpty() }

            currentState.copy(
                albumSections = updatedAlbumSections,
                songs = currentState.songs.filterNot { it.id == songId }
            )
        }
    }
}

private val songDisplayComparator = compareBy<Song> { it.discNumber ?: 1 }
    .thenBy { if (it.trackNumber > 0) it.trackNumber else Int.MAX_VALUE }
    .thenBy { it.title.lowercase() }

internal fun buildAlbumSections(
    songs: List<Song>,
    groupLocalAlbumsByTitle: Boolean = false
): List<ArtistAlbumSection> {
    if (songs.isEmpty()) return emptyList()

    val sections = songs
        .groupBy { song ->
            val title = if (groupLocalAlbumsByTitle && LocalArtworkUri.isLikelyLocalMedia(song.contentUriString)) {
                song.album.trim().lowercase()
            } else {
                song.album
            }
            song.albumId to title
        }
        .map { (key, albumSongs) ->
            val sortedSongs = albumSongs.sortedWith(songDisplayComparator)
            val albumYear = albumSongs.mapNotNull { song -> song.year.takeIf { it > 0 } }.maxOrNull()
            val albumArtUri = albumSongs.firstNotNullOfOrNull { it.albumArtUriString }
            ArtistAlbumSection(
                albumId = key.first,
                title = albumSongs.first().album.ifBlank { "Unknown Album" },
                year = albumYear,
                genre = GenreParser.dominantGenre(sortedSongs.map { it.genre }),
                albumArtUriString = albumArtUri,
                songs = sortedSongs
            )
        }

    val (withYear, withoutYear) = sections.partition { it.year != null }
    val withYearSorted = withYear.sortedWith(
        compareByDescending<ArtistAlbumSection> { it.year ?: Int.MIN_VALUE }
            .thenBy { it.title.lowercase() }
    )
    val withoutYearSorted = withoutYear.sortedBy { it.title.lowercase() }

    return withYearSorted + withoutYearSorted
}
