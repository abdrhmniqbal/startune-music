package com.startune.music.presentation.viewmodel

import androidx.lifecycle.SavedStateHandle
import com.google.common.truth.Truth.assertThat
import com.startune.music.MainCoroutineExtension
import com.startune.music.data.lastfm.LastFmRepository
import com.startune.music.data.model.Artist
import com.startune.music.data.model.Song
import com.startune.music.data.musicbrainz.MusicBrainzRepository
import com.startune.music.data.preferences.UserPreferencesRepository
import com.startune.music.data.repository.ArtistImageRepository
import com.startune.music.data.repository.MusicRepository
import com.startune.music.data.stats.PlaybackStatsRepository
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.RegisterExtension

/**
 * Tests what ArtistDetailViewModel actually does in main: buildAlbumSections
 * grouping and ordering, the primary/featured-on partition, and removing a
 * song from a section. The collapsible album sections from upstream were
 * deliberately not wired (no albumsCollapsedByDefault state, no expansion
 * overrides), so this file does not test them.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ArtistDetailViewModelTest {

    @JvmField
    @RegisterExtension
    val mainCoroutineExtension = MainCoroutineExtension(UnconfinedTestDispatcher())

    private val groupLocalAlbumsByTitle = MutableStateFlow(false)

    private val artistSongs = MutableStateFlow(
        album(10L, "Morning Static", 2019) + album(20L, "Low Tide", 2021) + album(30L, "Neon Ritual", 2023)
    )

    private val musicRepository = mockk<MusicRepository> {
        every { getArtistById(ArtistId) } returns flowOf(Artist(id = ArtistId, name = "Aurora Fields", songCount = 9))
        every { getSongsForArtist(ArtistId) } returns artistSongs
    }

    private val artistImageRepository = mockk<ArtistImageRepository> {
        coEvery { getEffectiveArtistImageUrl(any(), any()) } returns null
    }

    private val externalArtistBiosEnabled = MutableStateFlow(false)

    private val userPreferencesRepository = mockk<UserPreferencesRepository> {
        every { groupLocalAlbumsByTitleFlow } returns groupLocalAlbumsByTitle
        every { externalArtistBiosEnabledFlow } returns externalArtistBiosEnabled
    }

    private val lastFmRepository = mockk<LastFmRepository>(relaxed = true)
    private val musicBrainzRepository = mockk<MusicBrainzRepository>(relaxed = true)
    private val playbackStatsRepository = mockk<PlaybackStatsRepository>(relaxed = true)

    @Test
    fun `loaded state builds album sections newest first`() {
        val viewModel = createViewModel()

        val state = viewModel.uiState.value
        assertThat(state.isLoading).isFalse()
        assertThat(state.artist?.name).isEqualTo("Aurora Fields")
        assertThat(state.albumSections.map { it.title })
            .containsExactly("Neon Ritual", "Low Tide", "Morning Static")
            .inOrder()
        assertThat(state.songs).hasSize(9)
        assertThat(state.popularTracks).hasSize(5)
    }

    @Test
    fun `grouping local albums by title merges same-id albums with different title casing`() {
        groupLocalAlbumsByTitle.value = true
        artistSongs.value = album(20L, "Low Tide", 2021) + album(20L, "low tide", 2021)

        val viewModel = createViewModel()

        val sections = viewModel.uiState.value.albumSections
        assertThat(sections).hasSize(1)
        assertThat(sections.single().songs).hasSize(6)
    }

    @Test
    fun `grouping by title off keeps same-id albums with different title casing separate`() {
        artistSongs.value = album(20L, "Low Tide", 2021) + album(20L, "low tide", 2021)

        val viewModel = createViewModel()

        val sections = viewModel.uiState.value.albumSections
        assertThat(sections).hasSize(2)
        assertThat(sections.map { it.title }).containsExactly("Low Tide", "low tide")
    }

    @Test
    fun `albums the artist only features on land in featured-on sections`() {
        artistSongs.value = artistSongs.value + album(40L, "Guest Spot", 2022, albumArtist = "Somebody Else")

        val viewModel = createViewModel()

        assertThat(viewModel.uiState.value.albumSections.map { it.title }).doesNotContain("Guest Spot")
        assertThat(viewModel.uiState.value.featuredOnSections.map { it.title }).containsExactly("Guest Spot")
    }

    @Test
    fun `removing the last song of an album drops the section`() {
        val viewModel = createViewModel()

        artistSongs.value.filter { it.albumId == 10L }.forEach { viewModel.removeSongFromAlbumSection(it.id) }

        val state = viewModel.uiState.value
        assertThat(state.albumSections.map { it.title }).containsExactly("Neon Ritual", "Low Tide")
        assertThat(state.songs).hasSize(6)
    }

    @Test
    fun `removing one song keeps the section with the rest`() {
        val viewModel = createViewModel()
        val removed = artistSongs.value.first { it.albumId == 20L }

        viewModel.removeSongFromAlbumSection(removed.id)

        val lowTide = viewModel.uiState.value.albumSections.first { it.title == "Low Tide" }
        assertThat(lowTide.songs).hasSize(2)
        assertThat(viewModel.uiState.value.songs).hasSize(8)
    }

    private fun createViewModel() = ArtistDetailViewModel(
        context = mockk(relaxed = true),
        musicRepository = musicRepository,
        lastFmRepository = lastFmRepository,
        musicBrainzRepository = musicBrainzRepository,
        artistImageRepository = artistImageRepository,
        userPreferencesRepository = userPreferencesRepository,
        playbackStatsRepository = playbackStatsRepository,
        themeStateHolder = mockk(relaxed = true),
        savedStateHandle = SavedStateHandle(mapOf("artistId" to ArtistId.toString()))
    )

    private fun album(albumId: Long, title: String, year: Int, albumArtist: String? = null): List<Song> =
        (1..3).map { track ->
            Song(
                id = "$albumId-$track",
                title = "$title $track",
                artist = "Aurora Fields",
                artistId = ArtistId,
                album = title,
                albumId = albumId,
                albumArtist = albumArtist,
                path = "/music/$albumId-$track.mp3",
                contentUriString = "content://media/external/audio/media/$albumId$track",
                albumArtUriString = null,
                duration = 180_000L,
                trackNumber = track,
                year = year,
                mimeType = "audio/mpeg",
                bitrate = 320_000,
                sampleRate = 44_100
            )
        }

    private companion object {
        const val ArtistId = 1L
    }
}
