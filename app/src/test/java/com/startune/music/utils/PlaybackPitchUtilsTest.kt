package com.startune.music.utils

import com.google.common.truth.Truth.assertThat
import java.util.Locale
import org.junit.jupiter.api.Test

class PlaybackPitchUtilsTest {

    @Test
    fun `normalize clamps to the supported range and rounds to hundredths`() {
        assertThat(PlaybackPitchUtils.normalize(0.1f)).isEqualTo(0.5f)
        assertThat(PlaybackPitchUtils.normalize(3f)).isEqualTo(2f)
        assertThat(PlaybackPitchUtils.normalize(1.1899999f)).isEqualTo(1.19f)
        assertThat(PlaybackPitchUtils.normalize(Float.NaN)).isEqualTo(1f)
        assertThat(PlaybackPitchUtils.normalize(Float.POSITIVE_INFINITY)).isEqualTo(1f)
    }

    @Test
    fun `stepBy moves on the 0_05 grid`() {
        assertThat(PlaybackPitchUtils.stepBy(1f, 1)).isEqualTo(1.05f)
        assertThat(PlaybackPitchUtils.stepBy(1f, -1)).isEqualTo(0.95f)
        assertThat(PlaybackPitchUtils.stepBy(1.19f, 1)).isEqualTo(1.2f)
        assertThat(PlaybackPitchUtils.stepBy(1.19f, -1)).isEqualTo(1.15f)
        assertThat(PlaybackPitchUtils.stepBy(2f, 1)).isEqualTo(2f)
        assertThat(PlaybackPitchUtils.stepBy(0.5f, -1)).isEqualTo(0.5f)
        assertThat(PlaybackPitchUtils.canStep(2f, 1)).isFalse()
        assertThat(PlaybackPitchUtils.canStep(0.5f, -1)).isFalse()
    }

    @Test
    fun `presets are semitone steps and format as semitones`() {
        val expected = listOf("-12", "-6", "-3", "0", "+3", "+6", "+12")
        assertThat(PlaybackPitchUtils.PRESETS.map {
            PlaybackPitchUtils.formatSemitones(it, Locale.US)
        }).containsExactlyElementsIn(expected).inOrder()
        assertThat(PlaybackPitchUtils.formatSemitones(1.09f, Locale.US)).isEqualTo("+1.5")
        assertThat(PlaybackPitchUtils.semitones(2f)).isWithin(0.001f).of(12f)
        assertThat(PlaybackPitchUtils.semitones(0.5f)).isWithin(0.001f).of(-12f)
    }

    @Test
    fun `parse accepts typed pitches inside the range only`() {
        assertThat(PlaybackPitchUtils.parse("1.19")).isEqualTo(1.19f)
        assertThat(PlaybackPitchUtils.parse("1,19")).isEqualTo(1.19f)
        assertThat(PlaybackPitchUtils.parse(" 2× ")).isEqualTo(2f)
        assertThat(PlaybackPitchUtils.parse(".75")).isEqualTo(0.75f)
        assertThat(PlaybackPitchUtils.parse("0.25")).isNull()
        assertThat(PlaybackPitchUtils.parse("2.5")).isNull()
        assertThat(PlaybackPitchUtils.parse("1.234")).isNull()
        assertThat(PlaybackPitchUtils.parse("")).isNull()
        assertThat(PlaybackPitchUtils.parse("NaN")).isNull()
    }

    @Test
    fun `format uses hundredths without drift`() {
        assertThat(PlaybackPitchUtils.formatFixed(1.19f, Locale.US)).isEqualTo("1.19")
        assertThat(PlaybackPitchUtils.formatFixed(1f, Locale.US)).isEqualTo("1.00")
        assertThat(PlaybackPitchUtils.formatCompact(1.5f, Locale.US)).isEqualTo("1.5")
        assertThat(PlaybackPitchUtils.formatCompact(2f, Locale.US)).isEqualTo("2")
        assertThat(PlaybackPitchUtils.isNormal(1f)).isTrue()
        assertThat(PlaybackPitchUtils.isNormal(1.01f)).isFalse()
        assertThat(PlaybackPitchUtils.matches(1.1899999f, 1.19f)).isTrue()
    }
}
