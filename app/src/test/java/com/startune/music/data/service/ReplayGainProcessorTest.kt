package com.startune.music.data.service

import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import com.google.common.truth.Truth.assertThat
import com.startune.music.MainCoroutineExtension
import com.startune.music.data.loudness.FakeLoudnessDao
import com.startune.music.data.loudness.LoudnessStore
import com.startune.music.data.media.ReplayGainManager
import com.startune.music.data.service.player.DualPlayerEngine
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.RegisterExtension

@OptIn(ExperimentalCoroutinesApi::class)
class ReplayGainProcessorTest {

    private val testDispatcher = StandardTestDispatcher()

    @JvmField
    @RegisterExtension
    val mainCoroutineExtension = MainCoroutineExtension(testDispatcher)

    @Test
    fun onPlayerVolumeChanged_ignoresDuckingAndFadeChanges() = runTest(testDispatcher) {
        var playerVolume = 1.0f
        val sessionPlayer = mockk<Player>(relaxed = true) {
            every { volume } answers { playerVolume }
            every { volume = any() } answers { playerVolume = firstArg() }
        }
        val engine = mockk<DualPlayerEngine>(relaxed = true) {
            every { isTransitionRunning() } returns false
            every { masterPlayer } returns sessionPlayer
        }
        var internalChange = false
        val processor = ReplayGainProcessor(
            engine = engine,
            replayGainManager = ReplayGainManager(LoudnessStore(FakeLoudnessDao())),
            scope = CoroutineScope(testDispatcher + SupervisorJob()),
            currentSessionMediaItem = { null },
            currentSessionPlayer = { sessionPlayer },
            isInternalVolumeChange = { internalChange },
        )
        processor.captureUserVolume(1.0f)

        // Simulate AudioFocus ducking / FadingPlayer ramp down to 0.2f.
        internalChange = true
        processor.onPlayerVolumeChanged(0.2f)
        internalChange = false

        // Applying RG when disabled (or on a track with no file path) must restore 1.0f, not 0.2f.
        processor.apply(MediaItem.Builder().setMediaId("track-1").build())
        assertThat(playerVolume).isWithin(0.001f).of(1.0f)

        // Genuine user volume change is still respected.
        processor.onPlayerVolumeChanged(0.75f)
        processor.apply(MediaItem.Builder().setMediaId("track-2").build())
        assertThat(playerVolume).isWithin(0.001f).of(0.75f)
    }

    @Test
    fun processingBypass_restoresUserVolumeAndSkipsReplayGain() = runTest(testDispatcher) {
        var playerVolume = 0.3f
        val sessionPlayer = mockk<Player>(relaxed = true) {
            every { volume } answers { playerVolume }
            every { volume = any() } answers { playerVolume = firstArg() }
        }
        val engine = mockk<DualPlayerEngine>(relaxed = true) {
            every { isTransitionRunning() } returns false
            every { masterPlayer } returns sessionPlayer
        }
        var bypassed = true
        val processor = ReplayGainProcessor(
            engine = engine,
            replayGainManager = ReplayGainManager(LoudnessStore(FakeLoudnessDao())),
            scope = CoroutineScope(testDispatcher + SupervisorJob()),
            currentSessionMediaItem = { null },
            currentSessionPlayer = { sessionPlayer },
            isProcessingBypassed = { bypassed },
        )
        processor.captureUserVolume(0.8f)
        processor.setEnabled(true)

        // Bypassed (bit-perfect USB or DAC effects off): even with ReplayGain on, the
        // volume goes back to the user level instead of a computed gain.
        processor.apply(MediaItem.Builder().setMediaId("track-1").build())
        assertThat(playerVolume).isWithin(0.001f).of(0.8f)

        // The same holds at the end of a crossfade and on a resume reapply.
        playerVolume = 0.3f
        processor.onTransitionFinished()
        assertThat(playerVolume).isWithin(0.001f).of(0.8f)
        playerVolume = 0.3f
        processor.reapplyLastAppliedVolume(sessionPlayer)
        assertThat(playerVolume).isWithin(0.001f).of(0.8f)
    }
}
