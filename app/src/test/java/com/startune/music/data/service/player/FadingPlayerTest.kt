package com.startune.music.data.service.player

import androidx.media3.common.Player
import com.google.common.truth.Truth.assertThat
import com.startune.music.MainCoroutineExtension
import com.startune.music.data.preferences.PreviousButtonBehavior
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.RegisterExtension

@OptIn(ExperimentalCoroutinesApi::class)
class FadingPlayerTest {

    private val testDispatcher = StandardTestDispatcher()

    @JvmField
    @RegisterExtension
    val mainCoroutineExtension = MainCoroutineExtension(testDispatcher)

    @Test
    fun setPlayWhenReady_routesThroughPlayFadeAndUpdatesLogicalVolume() = runTest(testDispatcher) {
        var currentVolume = 0.8f
        var playing = false
        var playWhenReadyState = false
        val innerPlayer = mockk<Player>(relaxed = true) {
            every { volume } answers { currentVolume }
            every { volume = any() } answers { currentVolume = firstArg() }
            every { isPlaying } answers { playing }
            every { playWhenReady } answers { playWhenReadyState }
            every { play() } answers {
                playWhenReadyState = true
                playing = true
            }
        }
        val scope = CoroutineScope(testDispatcher + SupervisorJob())
        val fadingPlayer = FadingPlayer(innerPlayer, scope)

        fadingPlayer.playWhenReady = true
        runCurrent()

        assertThat(fadingPlayer.isFading).isTrue()
        assertThat(fadingPlayer.currentSettledVolume()).isWithin(0.001f).of(0.8f)

        // ReplayGain updating volume mid-fade updates logicalVolume without spiking innerPlayer mid-ramp.
        fadingPlayer.volume = 0.6f
        assertThat(fadingPlayer.currentSettledVolume()).isWithin(0.001f).of(0.6f)

        advanceTimeBy(600L)
        runCurrent()

        assertThat(fadingPlayer.isFading).isFalse()
        assertThat(currentVolume).isWithin(0.001f).of(0.6f)
    }

    @Test
    fun releaseWrapper_cancelsActiveFadeAndPreventsPostDetachPause() = runTest(testDispatcher) {
        var currentVolume = 1.0f
        var pauseCalled = false
        val innerPlayer = mockk<Player>(relaxed = true) {
            every { volume } answers { currentVolume }
            every { volume = any() } answers { currentVolume = firstArg() }
            every { isPlaying } returns true
            every { playWhenReady } returns true
            every { pause() } answers { pauseCalled = true }
        }
        val scope = CoroutineScope(testDispatcher + SupervisorJob())
        val fadingPlayer = FadingPlayer(innerPlayer, scope)

        fadingPlayer.pause()
        runCurrent()
        assertThat(fadingPlayer.isFading).isTrue()

        fadingPlayer.releaseWrapper()
        advanceTimeBy(600L)
        runCurrent()

        assertThat(fadingPlayer.isFading).isFalse()
        assertThat(pauseCalled).isFalse()
        assertThat(currentVolume).isWithin(0.001f).of(1.0f)
    }

    @Test
    fun play_marksIsFadingTrueDuringInitialZeroVolumeWrite() = runTest(testDispatcher) {
        var currentVolume = 0.9f
        var isFadingDuringZeroWrite: Boolean? = null
        lateinit var fadingPlayer: FadingPlayer
        val innerPlayer = mockk<Player>(relaxed = true) {
            every { volume } answers { currentVolume }
            every { volume = any() } answers {
                val vol = firstArg<Float>()
                currentVolume = vol
                if (vol == 0f) {
                    isFadingDuringZeroWrite = fadingPlayer.isFading
                }
            }
            every { isPlaying } returns false
            every { playWhenReady } returns false
        }
        val scope = CoroutineScope(testDispatcher + SupervisorJob())
        fadingPlayer = FadingPlayer(innerPlayer, scope)

        fadingPlayer.play()

        assertThat(isFadingDuringZeroWrite).isTrue()
        assertThat(fadingPlayer.isFading).isTrue()
        assertThat(fadingPlayer.currentSettledVolume()).isWithin(0.001f).of(0.9f)

        advanceTimeBy(600L)
        runCurrent()

        assertThat(currentVolume).isWithin(0.001f).of(0.9f)
    }

    @Test
    fun previousButtonPlayer_respectsPreviousTrackPreference() {
        val innerPlayer = mockk<Player>(relaxed = true) {
            every { hasPreviousMediaItem() } returns true
        }
        var behavior = PreviousButtonBehavior.PREVIOUS_TRACK
        val wrapper = PreviousButtonPlayer(innerPlayer) { behavior }

        wrapper.seekToPrevious()
        verify(exactly = 1) { innerPlayer.seekToPreviousMediaItem() }

        behavior = PreviousButtonBehavior.RESTART_TRACK
        wrapper.seekToPrevious()
        verify(exactly = 1) { innerPlayer.seekToPrevious() }
    }
}
