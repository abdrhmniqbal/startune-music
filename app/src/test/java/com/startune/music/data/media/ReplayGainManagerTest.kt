package com.startune.music.data.media

import com.google.common.truth.Truth.assertThat
import com.startune.music.data.loudness.FakeLoudnessDao
import com.startune.music.data.loudness.LoudnessEntry
import com.startune.music.data.loudness.LoudnessStore
import org.junit.jupiter.api.Test

class ReplayGainManagerTest {

    private val store = LoudnessStore(FakeLoudnessDao()).apply {
        load()
        // Measured at -12 LUFS in album 7, whose measured album loudness is -13.5 LUFS,
        // so the measured gains are -6 dB track and -4.5 dB album.
        put(
            LoudnessEntry(
                songId = 1,
                path = "/music/song.flac",
                sizeBytes = 1_000,
                lastModified = 42,
                albumId = 7,
                integratedLufs = -12.0,
                gatedBlocks = 100,
            )
        )
        replaceAlbumLoudness(mapOf(7L to -13.5))
    }
    private val manager = ReplayGainManager(store)
    private val path = "/music/song.flac"

    @Test
    fun parseGainString_parsesStandardReplayGainDb() {
        assertThat(manager.parseGainString("-6.54 dB")).isWithin(0.001f).of(-6.54f)
        assertThat(manager.parseGainString("+3.21")).isWithin(0.001f).of(3.21f)
    }

    @Test
    fun parseGainString_convertsR128Q78FixedPointToDb() {
        // -1800 in Q7.8 (1/256 dB) = -7.03125 dB
        val parsed = manager.parseGainString("-1800", isR128Q78Key = true)
        assertThat(parsed).isWithin(0.001f).of(-7.03125f)

        // Explicit "dB" suffix is kept as dB even on R128 keys.
        val explicitDb = manager.parseGainString("-6.5 dB", isR128Q78Key = true)
        assertThat(explicitDb).isWithin(0.001f).of(-6.5f)
    }

    @Test
    fun measuredFallback_offByDefaultLeavesTagsUntouched() {
        assertThat(manager.withMeasuredFallback(path, null)).isNull()
        val albumOnly = ReplayGainManager.ReplayGainValues(albumGainDb = -8f)
        assertThat(manager.withMeasuredFallback(path, albumOnly)).isEqualTo(albumOnly)
    }

    @Test
    fun measuredFallback_trackTagAlwaysWins() {
        manager.useMeasuredLoudness = true
        val tagged = ReplayGainManager.ReplayGainValues(trackGainDb = -3f, albumGainDb = -4f)
        assertThat(manager.withMeasuredFallback(path, tagged)).isEqualTo(tagged)
        // Track tag without an album tag does not pick up the measured album gain either:
        // tagged songs are never decoded, and album mode falls back to the track gain.
        val trackOnly = ReplayGainManager.ReplayGainValues(trackGainDb = -3f)
        assertThat(manager.withMeasuredFallback(path, trackOnly)).isEqualTo(trackOnly)
    }

    @Test
    fun measuredFallback_albumTagWinsOverMeasuredAlbumGain() {
        manager.useMeasuredLoudness = true
        val albumOnly = ReplayGainManager.ReplayGainValues(albumGainDb = -8f)
        val merged = manager.withMeasuredFallback(path, albumOnly)!!
        assertThat(merged.trackGainDb!!).isWithin(1e-6f).of(-6f)
        assertThat(merged.albumGainDb!!).isWithin(1e-6f).of(-8f)
    }

    @Test
    fun measuredFallback_untaggedSongUsesMeasuredTrackAndAlbumGain() {
        manager.useMeasuredLoudness = true
        val merged = manager.withMeasuredFallback(path, null)!!
        assertThat(merged.trackGainDb!!).isWithin(1e-6f).of(-6f)
        assertThat(merged.albumGainDb!!).isWithin(1e-6f).of(-4.5f)
    }

    @Test
    fun measuredFallback_unmeasuredSongStaysUntouched() {
        manager.useMeasuredLoudness = true
        assertThat(manager.withMeasuredFallback("/music/other.flac", null)).isNull()
    }
}
