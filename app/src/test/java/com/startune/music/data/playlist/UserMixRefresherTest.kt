package com.startune.music.data.playlist

import com.google.common.truth.Truth.assertThat
import com.startune.music.data.DailyMixManager
import com.startune.music.data.model.MixRule
import com.startune.music.data.model.Playlist
import com.startune.music.data.model.Song
import com.startune.music.data.model.toMixSource
import com.startune.music.data.preferences.PlaylistPreferencesRepository
import com.startune.music.data.repository.MusicRepository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test

class UserMixRefresherTest {

    private val playlistPreferencesRepository: PlaylistPreferencesRepository = mockk(relaxed = true)
    private val musicRepository: MusicRepository = mockk(relaxed = true)
    private val dailyMixManager: DailyMixManager = mockk(relaxed = true)

    private val refresher = UserMixRefresher(
        playlistPreferencesRepository = playlistPreferencesRepository,
        musicRepository = musicRepository,
        dailyMixManager = dailyMixManager
    )

    @Test
    fun `refreshAllMixes updates stale rule-based mixes and ignores regular playlists`() = runTest {
        val regularPlaylist = Playlist(
            id = "regular-1",
            name = "My Playlist",
            songIds = listOf("1"),
            source = "LOCAL"
        )
        val recentMix = Playlist(
            id = "mix-recent",
            name = "Recently Played",
            songIds = listOf("1"),
            source = MixRule.RECENTLY_PLAYED.toMixSource(),
            mixSongCount = 2
        )
        val songs = listOf(song("1"), song("2"), song("3"))

        coEvery { playlistPreferencesRepository.getPlaylistsOnce() } returns listOf(regularPlaylist, recentMix)
        coEvery { playlistPreferencesRepository.getMixRemovedSongIds("mix-recent") } returns emptySet()
        coEvery { musicRepository.getAllSongsOnce() } returns songs
        coEvery { dailyMixManager.getAllEngagementStats() } returns mapOf(
            "1" to DailyMixManager.SongEngagementStats(playCount = 1, lastPlayedTimestamp = 100L),
            "2" to DailyMixManager.SongEngagementStats(playCount = 1, lastPlayedTimestamp = 300L),
            "3" to DailyMixManager.SongEngagementStats(playCount = 1, lastPlayedTimestamp = 200L)
        )

        val updatedSlot = slot<Playlist>()
        coEvery { playlistPreferencesRepository.updatePlaylist(capture(updatedSlot)) } returns Unit

        val updatedCount = refresher.refreshAllMixes(now = 1_000L)

        assertThat(updatedCount).isEqualTo(1)
        assertThat(updatedSlot.captured.id).isEqualTo("mix-recent")
        assertThat(updatedSlot.captured.songIds).containsExactly("2", "3").inOrder()
        coVerify(exactly = 1) { playlistPreferencesRepository.updatePlaylist(any()) }
    }

    @Test
    fun `refreshAllMixes skips library queries when no rule-based mixes exist`() = runTest {
        val regularPlaylist = Playlist(
            id = "regular-1",
            name = "My Playlist",
            songIds = listOf("1"),
            source = "LOCAL"
        )
        coEvery { playlistPreferencesRepository.getPlaylistsOnce() } returns listOf(regularPlaylist)

        val updatedCount = refresher.refreshAllMixes(now = 1_000L)

        assertThat(updatedCount).isEqualTo(0)
        coVerify(exactly = 0) { musicRepository.getAllSongsOnce() }
        coVerify(exactly = 0) { dailyMixManager.getAllEngagementStats() }
        coVerify(exactly = 0) { playlistPreferencesRepository.updatePlaylist(any()) }
    }

    @Test
    fun `refreshAllMixes skips persisting when song list is unchanged`() = runTest {
        val recentMix = Playlist(
            id = "mix-recent",
            name = "Recently Played",
            songIds = listOf("2", "1"),
            source = MixRule.RECENTLY_PLAYED.toMixSource(),
            mixSongCount = 2
        )
        coEvery { playlistPreferencesRepository.getPlaylistsOnce() } returns listOf(recentMix)
        coEvery { playlistPreferencesRepository.getMixRemovedSongIds("mix-recent") } returns emptySet()
        coEvery { musicRepository.getAllSongsOnce() } returns listOf(song("1"), song("2"))
        coEvery { dailyMixManager.getAllEngagementStats() } returns mapOf(
            "1" to DailyMixManager.SongEngagementStats(playCount = 1, lastPlayedTimestamp = 100L),
            "2" to DailyMixManager.SongEngagementStats(playCount = 1, lastPlayedTimestamp = 200L)
        )

        val updatedCount = refresher.refreshAllMixes(now = 1_000L)

        assertThat(updatedCount).isEqualTo(0)
        coVerify(exactly = 0) { playlistPreferencesRepository.updatePlaylist(any()) }
    }

    @Test
    fun `refreshAllMixes respects excluded song ids and rules filter`() = runTest {
        val recentMix = Playlist(
            id = "mix-recent",
            name = "Recently Played",
            songIds = listOf("1"),
            source = MixRule.RECENTLY_PLAYED.toMixSource(),
            mixSongCount = 2
        )
        val forgottenMix = Playlist(
            id = "mix-forgotten",
            name = "Forgotten Favorites",
            songIds = emptyList(),
            source = MixRule.FORGOTTEN_FAVORITES.toMixSource(),
            mixSongCount = 2
        )
        val now = 100L * 24 * 60 * 60 * 1000L
        coEvery { playlistPreferencesRepository.getPlaylistsOnce() } returns listOf(recentMix, forgottenMix)
        coEvery { playlistPreferencesRepository.getMixRemovedSongIds("mix-forgotten") } returns setOf("1")
        coEvery { musicRepository.getAllSongsOnce() } returns listOf(song("1"), song("2"), song("3"))
        coEvery { musicRepository.getFavoriteSongIdsOnce() } returns setOf("1", "2", "3")
        coEvery { dailyMixManager.getAllEngagementStats() } returns emptyMap()

        val updatedSlot = slot<Playlist>()
        coEvery { playlistPreferencesRepository.updatePlaylist(capture(updatedSlot)) } returns Unit

        val updatedCount = refresher.refreshAllMixes(
            rulesFilter = setOf(MixRule.FORGOTTEN_FAVORITES),
            now = now
        )

        assertThat(updatedCount).isEqualTo(1)
        assertThat(updatedSlot.captured.id).isEqualTo("mix-forgotten")
        assertThat(updatedSlot.captured.songIds).containsExactly("2", "3").inOrder()
    }

    private fun song(id: String) = Song(
        id = id,
        title = "Song $id",
        artist = "Artist",
        artistId = 1L,
        album = "Album",
        albumId = 1L,
        path = "/music/$id.mp3",
        contentUriString = "content://media/$id",
        albumArtUriString = null,
        duration = 180_000L,
        mimeType = "audio/mpeg",
        bitrate = 320_000,
        sampleRate = 44_100
    )
}
