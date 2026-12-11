package com.startune.music.data.media

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

class ReplayGainManagerTest {

    private val manager = ReplayGainManager()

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
}
