package com.startune.music.presentation.viewmodel

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.startune.music.data.equalizer.AdvancedEffectsController
import com.startune.music.data.equalizer.AudioEffectsSettings
import com.startune.music.data.equalizer.CrossfeedLevel
import com.startune.music.data.equalizer.HeadphoneCorrection
import com.startune.music.data.equalizer.ParametricEq
import com.startune.music.data.equalizer.ParametricFilter
import com.startune.music.data.service.player.DualPlayerEngine
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@Immutable
data class AdvancedAudioUiState(
    val parametricEq: ParametricEq = ParametricEq(),
    val headphoneCorrection: HeadphoneCorrection = HeadphoneCorrection(),
    val crossfeedEnabled: Boolean = false,
    val crossfeedLevel: CrossfeedLevel = CrossfeedLevel.DEFAULT,
    val processingBypassed: Boolean = false,
)

private fun AudioEffectsSettings.toUiState(processingBypassed: Boolean) = AdvancedAudioUiState(
    parametricEq = parametricEq,
    headphoneCorrection = headphoneCorrection,
    crossfeedEnabled = crossfeedEnabled,
    crossfeedLevel = crossfeedLevel,
    processingBypassed = processingBypassed,
)

@HiltViewModel
class AdvancedAudioViewModel @Inject constructor(
    private val controller: AdvancedEffectsController,
    private val engine: DualPlayerEngine,
) : ViewModel() {

    // Bit-perfect USB output and the DAC effects bypass silence every layer on this
    // screen too, so the bypass state rides along and the banner follows it live.
    val uiState: StateFlow<AdvancedAudioUiState> = combine(
        controller.settings,
        engine.processingBypassed,
    ) { settings, bypassed -> settings.toUiState(bypassed) }
        .distinctUntilChanged()
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5_000),
            controller.settings.value.toUiState(engine.processingBypassed.value),
        )

    init {
        // The service normally restored already; this covers opening the screen before playback.
        viewModelScope.launch { controller.restore() }
    }

    private val parametric: ParametricEq get() = controller.settings.value.parametricEq

    fun setParametricEnabled(enabled: Boolean) = controller.setParametricEq(parametric.copy(enabled = enabled))

    /** Live while dragging; [commitParametric] stores it. */
    fun setPreamp(db: Double) = controller.setParametricEq(parametric.copy(preampDb = db), persist = false)

    fun commitParametric() = controller.persistParametricEq()

    /** Adds a neutral peaking filter, switches the parametric EQ on and returns its index. */
    fun addFilter(): Int? {
        val eq = parametric
        if (eq.filters.size >= ParametricEq.MAX_FILTERS) return null
        controller.setParametricEq(eq.copy(enabled = true, filters = eq.filters + ParametricFilter(q = 1.0)))
        return eq.filters.size
    }

    /** Live while editing; [commitParametric] stores it. */
    fun updateFilter(index: Int, filter: ParametricFilter) {
        val eq = parametric
        if (index !in eq.filters.indices) return
        controller.setParametricEq(
            eq.copy(filters = eq.filters.toMutableList().also { it[index] = filter }),
            persist = false,
        )
    }

    fun removeFilter(index: Int) {
        val eq = parametric
        if (index !in eq.filters.indices) return
        controller.setParametricEq(eq.copy(filters = eq.filters.filterIndexed { i, _ -> i != index }))
    }

    fun resetParametric() = controller.setParametricEq(parametric.copy(preampDb = 0.0, filters = emptyList()))

    fun setHeadphoneCorrectionEnabled(enabled: Boolean) {
        val correction = controller.settings.value.headphoneCorrection
        if (correction.profile == null) return
        controller.setHeadphoneCorrection(correction.copy(enabled = enabled))
    }

    fun setCrossfeedEnabled(enabled: Boolean) =
        controller.setCrossfeed(enabled, controller.settings.value.crossfeedLevel)

    /** Picking a level also switches crossfeed on. */
    fun setCrossfeedLevel(level: CrossfeedLevel) = controller.setCrossfeed(true, level)

}
