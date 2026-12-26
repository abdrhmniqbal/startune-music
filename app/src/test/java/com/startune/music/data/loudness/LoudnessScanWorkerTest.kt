package com.startune.music.data.loudness

import com.google.common.truth.Truth.assertThat
import com.startune.music.data.model.Song
import org.junit.jupiter.api.Test

class LoudnessScanWorkerTest {

    private fun entry(id: Long, albumId: Long, lufs: Double) = LoudnessEntry(
        songId = id,
        path = "/music/$id.flac",
        sizeBytes = 1_000L,
        lastModified = 42L,
        albumId = albumId,
        integratedLufs = lufs,
        gatedBlocks = 100,
    )

    private fun song(id: Long, albumId: Long) = Song(
        id = id.toString(),
        title = id.toString(),
        artist = "Artist",
        artistId = 1,
        album = "Album",
        albumId = albumId,
        path = "/music/$id.flac",
        contentUriString = "content://media/$id",
        albumArtUriString = null,
        duration = 1_000,
        mimeType = "audio/flac",
        bitrate = null,
        sampleRate = null,
    )

    @Test
    fun `loudness scan runs only while ReplayGain and analysis are both on`() {
        assertThat(shouldRunLoudnessScan(replayGainEnabled = true, loudnessAnalysisEnabled = true)).isTrue()
        assertThat(shouldRunLoudnessScan(replayGainEnabled = false, loudnessAnalysisEnabled = true)).isFalse()
        assertThat(shouldRunLoudnessScan(replayGainEnabled = true, loudnessAnalysisEnabled = false)).isFalse()
        assertThat(shouldRunLoudnessScan(replayGainEnabled = false, loudnessAnalysisEnabled = false)).isFalse()
    }

    @Test
    fun `album loudness needs every song of the album measured`() {
        val complete = listOf(song(1, 1), song(2, 1))
        val incomplete = listOf(song(3, 2), song(4, 2))
        val entries = mapOf(
            1L to entry(1, 1, -10.0),
            2L to entry(2, 1, -10.0),
            3L to entry(3, 2, -10.0),
        )
        val albums = computeAlbumLoudness(complete + incomplete) { entries[it] }
        assertThat(albums.keys).containsExactly(1L)
        assertThat(albums[1L]!!).isWithin(1e-9).of(-10.0)
    }

    @Test
    fun `album loudness ignores songs whose file moved`() {
        val songs = listOf(song(1, 1), song(2, 1))
        val entries = mapOf(
            1L to entry(1, 1, -10.0),
            2L to entry(2, 1, -10.0).copy(path = "/elsewhere/2.flac"),
        )
        val albums = computeAlbumLoudness(songs) { entries[it] }
        assertThat(albums).isEmpty()
    }
}
