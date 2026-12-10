package com.startune.music.data.service.player

import com.google.common.truth.Truth.assertThat
import com.startune.music.data.model.Curve
import com.startune.music.data.model.TransitionMode
import com.startune.music.data.model.TransitionSettings
import org.junit.jupiter.api.Test

class SmartCrossfadePlannerTest {

    private val baseSettings = TransitionSettings(
        mode = TransitionMode.OVERLAP,
        durationMs = 4_000,
        curveIn = Curve.LINEAR,
        curveOut = Curve.LINEAR,
    )

    @Test
    fun compatibility_foldsHalfAndDoubleTimeOctaves() {
        assertThat(SmartCrossfadePlanner.compatibility(70f, 140f)).isEqualTo(BpmCompatibility.ALIGNED)
        assertThat(SmartCrossfadePlanner.compatibility(120f, 124f)).isEqualTo(BpmCompatibility.ALIGNED)
        assertThat(SmartCrossfadePlanner.compatibility(120f, 130f)).isEqualTo(BpmCompatibility.COMPATIBLE)
        assertThat(SmartCrossfadePlanner.compatibility(120f, 155f)).isEqualTo(BpmCompatibility.INCOMPATIBLE)
        assertThat(SmartCrossfadePlanner.compatibility(null, 120f)).isEqualTo(BpmCompatibility.UNKNOWN)
    }

    @Test
    fun plan_returnsNullForIncompatibleOrShortTracks() {
        assertThat(
            SmartCrossfadePlanner.plan(
                base = baseSettings,
                trackDurationMs = 180_000L,
                outgoingBpm = 90f,
                incomingBpm = 135f,
                minFadeMs = 500L,
                guardWindowMs = 150L,
            )
        ).isNull()

        assertThat(
            SmartCrossfadePlanner.plan(
                base = baseSettings,
                trackDurationMs = 500L,
                outgoingBpm = 120f,
                incomingBpm = 120f,
                minFadeMs = 500L,
                guardWindowMs = 150L,
            )
        ).isNull()
    }

    @Test
    fun plan_quantizesFadeToWholeBarsWithSCurves() {
        // 120 BPM -> 1 bar (4 beats) = 2000 ms; 4000 ms base -> 2 bars = 4000 ms.
        val plan = SmartCrossfadePlanner.plan(
            base = baseSettings,
            trackDurationMs = 180_000L,
            outgoingBpm = 120f,
            incomingBpm = 122f,
            minFadeMs = 500L,
            guardWindowMs = 150L,
        )

        assertThat(plan).isNotNull()
        assertThat(plan!!.settings.durationMs).isEqualTo(4_000)
        assertThat(plan.settings.curveIn).isEqualTo(Curve.S_CURVE)
        assertThat(plan.settings.curveOut).isEqualTo(Curve.S_CURVE)
        assertThat(plan.transitionPointMs).isEqualTo(176_000L)
    }
}
