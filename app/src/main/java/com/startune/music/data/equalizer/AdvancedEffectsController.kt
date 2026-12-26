package com.startune.music.data.equalizer

import com.startune.music.data.preferences.EqualizerPreferencesRepository
import com.startune.music.di.AppScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Applies the parametric EQ, headphone correction and crossfeed to playback at once and stores
 * them. Writes run in the app scope, so leaving a screen mid-edit loses nothing, and each write
 * stores the latest state, so out-of-order writes still end on what the user chose.
 */
@Singleton
class AdvancedEffectsController @Inject constructor(
    private val manager: EqualizerManager,
    private val preferences: EqualizerPreferencesRepository,
    @param:AppScope private val scope: CoroutineScope,
) {
    private val persistLock = Mutex()

    val settings: StateFlow<AudioEffectsSettings> get() = manager.settings

    suspend fun restore() = manager.restoreFromPreferences()

    /** Plays [eq] at once; stores it unless [persist] is false (live slider drags). */
    fun setParametricEq(eq: ParametricEq, persist: Boolean = true) {
        manager.setParametricEq(eq)
        if (persist) persistParametricEq()
    }

    /** Stores the parametric EQ that is playing, e.g. once a drag ends. */
    fun persistParametricEq() = persist { preferences.setParametricEq(it.parametricEq) }

    fun setHeadphoneCorrection(correction: HeadphoneCorrection) {
        manager.setHeadphoneCorrection(correction)
        persist { preferences.setHeadphoneCorrection(it.headphoneCorrection) }
    }

    fun setCrossfeed(enabled: Boolean, level: CrossfeedLevel) {
        manager.setCrossfeed(enabled, level)
        persist { preferences.setCrossfeed(it.crossfeedEnabled, it.crossfeedLevel) }
    }

    private fun persist(write: suspend (AudioEffectsSettings) -> Unit) {
        scope.launch { persistLock.withLock { write(manager.settings.value) } }
    }
}
