package com.startune.music.data.media

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class AudioMetadataReaderTest {

    @Test
    fun `normalizeArtistMetadataValues preserves repeated fields in source order`() {
        val values = normalizeArtistMetadataValues(
            listOf("Primary Artist", " Guest Artist ", "primary artist", ""),
            listOf("Another Guest")
        )

        assertEquals(
            listOf("Primary Artist", "Guest Artist", "Another Guest"),
            values
        )
    }

    @Test
    fun `parseReplayGainDb converts R128 Q7_8 fixed point to dB`() {
        // -1800 in Q7.8 (1/256 dB) = -7.03125 dB, the value playback applies.
        assertEquals(
            -7.03125f,
            AudioMetadataReader.parseReplayGainDb("-1800", isR128Q78Key = true)
        )
        // Explicit "dB" suffix is kept as dB even on R128 keys.
        assertEquals(
            -6.5f,
            AudioMetadataReader.parseReplayGainDb("-6.5 dB", isR128Q78Key = true)
        )
        // Plain ReplayGain values are untouched, including comma decimals.
        assertEquals(-6.54f, AudioMetadataReader.parseReplayGainDb("-6,54 dB"))
        assertNull(AudioMetadataReader.parseReplayGainDb("not a gain"))
        assertNull(AudioMetadataReader.parseReplayGainDb(null))
    }
}
