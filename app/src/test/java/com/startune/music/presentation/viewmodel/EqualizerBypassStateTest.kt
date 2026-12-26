package com.startune.music.presentation.viewmodel

import android.content.Context
import android.media.AudioManager
import app.cash.turbine.test
import com.google.common.truth.Truth.assertThat
import com.startune.music.MainCoroutineExtension
import com.startune.music.data.equalizer.AdvancedEffectsController
import com.startune.music.data.equalizer.AudioEffectsSettings
import com.startune.music.data.equalizer.EqualizerManager
import com.startune.music.data.preferences.EqualizerPreferencesRepository
import com.startune.music.data.preferences.UserPreferencesRepository
import com.startune.music.data.service.player.DualPlayerEngine
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.RegisterExtension

/**
 * The equalizer and advanced audio screens show a bypass note while bit-perfect USB
 * output or the DAC effects bypass silences every effect layer. Both ViewModels read
 * that state from the engine flow, so the note appears and clears live with the mode.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class EqualizerBypassStateTest {

    @JvmField
    @RegisterExtension
    val mainCoroutineExtension = MainCoroutineExtension(UnconfinedTestDispatcher())

    private val processingBypassed = MutableStateFlow(false)

    private val engine = mockk<DualPlayerEngine> {
        every { processingBypassed } returns this@EqualizerBypassStateTest.processingBypassed
    }

    @Test
    fun `equalizer state follows the engine bypass flow both ways`() {
        val viewModel = createEqualizerViewModel()
        assertThat(viewModel.uiState.value.processingBypassed).isFalse()

        processingBypassed.value = true
        assertThat(viewModel.uiState.value.processingBypassed).isTrue()

        processingBypassed.value = false
        assertThat(viewModel.uiState.value.processingBypassed).isFalse()
    }

    @Test
    fun `advanced audio state follows the engine bypass flow both ways`() = runTest {
        val controller = mockk<AdvancedEffectsController> {
            every { settings } returns MutableStateFlow(AudioEffectsSettings())
            coEvery { restore() } returns Unit
        }
        val viewModel = AdvancedAudioViewModel(controller = controller, engine = engine)

        viewModel.uiState.test {
            assertThat(awaitItem().processingBypassed).isFalse()

            processingBypassed.value = true
            assertThat(awaitItem().processingBypassed).isTrue()

            processingBypassed.value = false
            assertThat(awaitItem().processingBypassed).isFalse()

            cancelAndIgnoreRemainingEvents()
        }
    }

    private fun createEqualizerViewModel(): EqualizerViewModel {
        val equalizerManager = mockk<EqualizerManager> {
            every { settings } returns MutableStateFlow(AudioEffectsSettings())
            coEvery { restoreFromPreferences() } returns Unit
        }
        val preferences = mockk<EqualizerPreferencesRepository> {
            every { equalizerEnabledFlow } returns flowOf(true)
            every { equalizerPresetFlow } returns flowOf("custom")
            every { equalizerCustomBandsFlow } returns flowOf(List(10) { 0 })
            every { bassBoostEnabledFlow } returns flowOf(false)
            every { bassBoostStrengthFlow } returns flowOf(0)
            every { virtualizerEnabledFlow } returns flowOf(false)
            every { virtualizerStrengthFlow } returns flowOf(0)
            every { loudnessEnhancerEnabledFlow } returns flowOf(false)
            every { loudnessEnhancerStrengthFlow } returns flowOf(0)
            every { bassBoostDismissedFlow } returns flowOf(false)
            every { virtualizerDismissedFlow } returns flowOf(false)
            every { loudnessDismissedFlow } returns flowOf(false)
            every { equalizerViewModeFlow } returns
                flowOf(UserPreferencesRepository.EqualizerViewMode.SLIDERS)
            every { customPresetsFlow } returns flowOf(emptyList())
            every { pinnedPresetsFlow } returns flowOf(emptyList())
        }
        val audioManager = mockk<AudioManager> {
            every { getStreamVolume(any()) } returns 5
            every { getStreamMaxVolume(any()) } returns 10
        }
        val context = mockk<Context> {
            every { getSystemService(Context.AUDIO_SERVICE) } returns audioManager
        }
        return EqualizerViewModel(
            equalizerManager = equalizerManager,
            equalizerPreferencesRepository = preferences,
            engine = engine,
            appScope = CoroutineScope(Dispatchers.Unconfined),
            context = context,
        )
    }
}
