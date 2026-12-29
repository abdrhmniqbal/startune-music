package com.startune.music.data.service.player

import android.app.ActivityManager
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.util.LruCache
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes as Media3AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.TrackSelectionParameters
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.Renderer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.audio.AudioRendererEventListener
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.audio.TeeAudioProcessor
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.extractor.mp3.Mp3Extractor
import androidx.media3.extractor.flac.FlacExtractor
import com.startune.music.data.media.StreamPlaybackCache
import com.startune.music.data.model.AudioOutputMode
import com.startune.music.data.model.TransitionSettings
import com.startune.music.data.offline.CloudOfflineRepository
import com.startune.music.utils.MediaItemBuilder
import com.startune.music.utils.envelope
import com.startune.music.data.equalizer.EqualizerAudioSink
import com.startune.music.data.equalizer.EqualizerManager
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import com.startune.music.data.preferences.UserPreferencesRepository
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.IOException
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume


data class ActiveDecoderInfo(
    val name: String,
    val isHardware: Boolean
)

internal class TransitionRunTracker {
    private var generation = 0L

    fun start(): Long {
        generation += 1
        return generation
    }

    fun invalidate() {
        generation += 1
    }

    fun isCurrent(runId: Long): Boolean = runId == generation
}

internal fun shouldUsePresentedAuxiliaryForPlayerRebuild(
    transitionRunning: Boolean,
    auxiliaryPlayerPresented: Boolean,
    auxiliaryMediaItemCount: Int
): Boolean {
    return transitionRunning && auxiliaryPlayerPresented && auxiliaryMediaItemCount > 0
}

/**
 * The pause a scheduled crossfade causes at the end of its outgoing song: ExoPlayer stops there
 * (pauseAtEndOfMediaItems) so it cannot skip ahead of the fade. Nobody asked for that pause, so
 * playback has to go on when the crossfade does not happen after all. A pause by the user, or by
 * the sleep timer at the end of the song, is never held here.
 */
internal class CrossfadeEndHold {
    var isHeld: Boolean = false
        private set

    fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int, sleepTimerPausesAtEnd: Boolean) {
        isHeld = !playWhenReady &&
            reason == Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM &&
            !sleepTimerPausesAtEnd
    }

    fun clear() {
        isHeld = false
    }

    /** Ends the hold; true when the player has to resume. */
    fun release(sleepTimerPausesAtEnd: Boolean): Boolean {
        val resume = isHeld && !sleepTimerPausesAtEnd
        isHeld = false
        return resume
    }
}

internal fun shouldResumeAfterTransientAudioFocusLoss(
    masterPlayWhenReady: Boolean,
    masterIsPlaying: Boolean,
    transitionRunning: Boolean,
    auxiliaryPlayWhenReady: Boolean,
    auxiliaryIsPlaying: Boolean
): Boolean {
    return masterPlayWhenReady ||
        masterIsPlaying ||
        (transitionRunning && (auxiliaryPlayWhenReady || auxiliaryIsPlaying))
}

internal fun shouldDisableAudioOffloadByDefaultForDevice(
    manufacturer: String,
    brand: String,
    model: String,
    hardware: String,
    sdkInt: Int
): Boolean {
    val manufacturerName = manufacturer.trim().lowercase()
    val brandName = brand.trim().lowercase()
    val modelName = model.trim().lowercase()
    val hardwareName = hardware.trim().lowercase()

    val isXiaomiFamilyDevice = manufacturerName == "xiaomi" ||
        brandName == "xiaomi" ||
        brandName == "redmi" ||
        brandName == "poco"
    if (isXiaomiFamilyDevice && sdkInt >= 36) return true

    val isGooglePixelDevice = manufacturerName == "google" || brandName == "google"
    if (isGooglePixelDevice && sdkInt >= 37) return true

    val isLavaDevice =
        manufacturerName == "lava" ||
            brandName == "lava"
    val looksLikeMtkHardware =
        hardwareName.startsWith("mt") ||
            hardwareName.contains("mediatek") ||
            hardwareName.contains("mtk")
    val isReportedLxxFamily = modelName.startsWith("lxx") && isLavaDevice
    val isMtkLavaVariant = isLavaDevice && looksLikeMtkHardware

    return sdkInt >= 35 && (isReportedLxxFamily || isMtkLavaVariant)
}

/**
 * Offload is skipped at startup once it has stalled on this exact OS build. Keyed on the
 * build fingerprint so a system update (which may fix the vendor HAL) re-tests offload
 * instead of leaving the battery saving off forever.
 */
internal fun isAudioOffloadMarkedBroken(
    storedBuildFingerprint: String?,
    currentBuildFingerprint: String
): Boolean = !storedBuildFingerprint.isNullOrBlank() && storedBuildFingerprint == currentBuildFingerprint

/**
 * Offloaded audio reaches the DSP still encoded, so any enabled audio effect needs the PCM path.
 * Offload is also disabled while routing to Bluetooth A2DP / BLE Audio because hardware offload
 * reconfiguration across track transitions crashes the Bluetooth audio HAL on several devices.
 */
internal fun shouldEnableAudioOffloadForMode(
    audioOffloadAvailableForSession: Boolean,
    audioOutputMode: AudioOutputMode,
    audioEffectsEnabled: Boolean,
    bluetoothAudioOutputActive: Boolean = false
): Boolean {
    return audioOffloadAvailableForSession &&
        audioOutputMode == AudioOutputMode.SYSTEM_DEFAULT &&
        !audioEffectsEnabled &&
        !bluetoothAudioOutputActive
}

internal fun isBluetoothAudioDeviceType(deviceType: Int): Boolean {
    return deviceType == android.media.AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
        deviceType == android.media.AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
        (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && (
            deviceType == android.media.AudioDeviceInfo.TYPE_BLE_HEADSET ||
                deviceType == android.media.AudioDeviceInfo.TYPE_BLE_SPEAKER
            )) ||
        (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            deviceType == android.media.AudioDeviceInfo.TYPE_BLE_BROADCAST)
}

internal fun shouldTriggerAudioOffloadStallFallback(
    audioOffloadEnabled: Boolean,
    transitionRunning: Boolean,
    isCurrentMasterPlayer: Boolean,
    mediaIdMatches: Boolean,
    playbackState: Int,
    isPlaying: Boolean,
    playWhenReady: Boolean,
    playbackSuppressionReason: Int
): Boolean {
    return audioOffloadEnabled &&
        !transitionRunning &&
        isCurrentMasterPlayer &&
        mediaIdMatches &&
        playWhenReady &&
        !isPlaying &&
        playbackSuppressionReason == Player.PLAYBACK_SUPPRESSION_REASON_NONE &&
        playbackState != Player.STATE_IDLE &&
        playbackState != Player.STATE_ENDED
}

/**
 * Decides whether an early STATE_BUFFERING (within ~500ms of audio playing) should be read
 * as a HAL offload reset and trigger disabling offload for the session.
 *
 * The buffering is NOT treated as a HAL reset when it is explained by a recent user seek
 * ([isPostSeekBuffering]), by a just-finished crossfade ([isPostTransitionBuffering]) or by a
 * queue edit ([isPostQueueEditBuffering]), which flushes the renderer when it already reads the
 * next song. In those cases the buffering is expected, and disabling offload would needlessly
 * drop the battery saving and rebuild the player (an audible glitch).
 */
internal fun shouldDisableAudioOffloadOnEarlyBuffering(
    audioOffloadEnabled: Boolean,
    transitionRunning: Boolean,
    lastPlayingAtMs: Long,
    timeSincePlayingMs: Long,
    isPostSeekBuffering: Boolean,
    isPostTransitionBuffering: Boolean,
    isPostMediaItemTransition: Boolean,
    isPostQueueEditBuffering: Boolean
): Boolean {
    return audioOffloadEnabled &&
        !transitionRunning &&
        lastPlayingAtMs > 0L &&
        timeSincePlayingMs < 500L &&
        !isPostSeekBuffering &&
        !isPostTransitionBuffering &&
        !isPostMediaItemTransition &&
        !isPostQueueEditBuffering
}

internal fun isUsbDacAudioDeviceType(deviceType: Int): Boolean {
    return deviceType == android.media.AudioDeviceInfo.TYPE_USB_DEVICE ||
        deviceType == android.media.AudioDeviceInfo.TYPE_USB_HEADSET ||
        deviceType == android.media.AudioDeviceInfo.TYPE_USB_ACCESSORY
}

internal fun shouldBypassEffectsForDac(
    disableEffectsOnDac: Boolean,
    usbDacConnected: Boolean,
): Boolean = disableEffectsOnDac && usbDacConnected

/**
 * Bit-perfect means no processing: while this is true, the whole software effect chain
 * (graphic and parametric EQ, headphone correction, crossfeed, and the rest) forwards
 * PCM untouched and ReplayGain leaves the volume at the level the user chose. It holds
 * in bit-perfect USB output mode, where processing would defeat the mode, and under
 * "disable effects on DAC" while a USB DAC is the output. The mode alone decides for
 * bit-perfect USB, DAC or not: the user asked for unprocessed output, and an
 * unsupported device never reaches that mode (see setAudioOutputMode).
 */
internal fun shouldBypassProcessing(
    disableEffectsOnDac: Boolean,
    usbDacConnected: Boolean,
    audioOutputMode: AudioOutputMode,
): Boolean = audioOutputMode == AudioOutputMode.BIT_PERFECT_USB ||
    shouldBypassEffectsForDac(disableEffectsOnDac, usbDacConnected)

internal fun resolveNextTransitionIndex(
    currentAbsoluteIndex: Int,
    queueSize: Int,
    repeatMode: Int,
    playerNextIndex: Int,
): Int {
    if (queueSize <= 0 || currentAbsoluteIndex !in 0 until queueSize) return C.INDEX_UNSET
    if (repeatMode == Player.REPEAT_MODE_ONE) return currentAbsoluteIndex
    if (playerNextIndex != C.INDEX_UNSET && playerNextIndex in 0 until queueSize) {
        return playerNextIndex
    }
    val linearNext = currentAbsoluteIndex + 1
    return when {
        linearNext < queueSize -> linearNext
        repeatMode == Player.REPEAT_MODE_ALL -> 0
        else -> C.INDEX_UNSET
    }
}

/**
 * Manages two ExoPlayer instances (A and B) to enable seamless transitions.
 *
 * Player A is the designated "master" player. During a crossfade the MediaSession can
 * expose Player B early for UI continuity, while Player A remains alive to fade out.
 * Player B is the auxiliary player used to pre-buffer and fade in the next track.
 * After a transition, Player A adopts the state of Player B, ensuring continuity.
 */
@OptIn(UnstableApi::class)
@Singleton
class DualPlayerEngine @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val jellyfinStreamProxy: com.startune.music.data.jellyfin.JellyfinStreamProxy,
    private val navidromeStreamProxy: com.startune.music.data.navidrome.NavidromeStreamProxy,
    private val cloudOfflineRepository: CloudOfflineRepository,
    private val userPreferencesRepository: UserPreferencesRepository,
    private val streamPlaybackCache: StreamPlaybackCache,
    private val equalizerManager: EqualizerManager
) {
    private companion object {
        private const val AUDIO_OFFLOAD_STALL_FALLBACK_MS = 1_500L
        private const val OFFLOAD_HEALTH_PREFS = "audio_offload_health"
        private const val KEY_OFFLOAD_STALLED_BUILD = "offload_stalled_build_fingerprint"
        private const val POST_TRANSITION_OFFLOAD_GUARD_MS = 2_000L
        private const val POST_QUEUE_EDIT_OFFLOAD_GUARD_MS = 1_500L
        private const val RESOLVED_URI_CACHE_TTL_MS = 600_000L
        private const val SHORT_FOCUS_LOSS_GRACE_MS = 2_000L
        private const val DUCK_VOLUME = 0.2f
        private val LOCAL_MEDIA_SCHEMES = setOf("content", "file", "android.resource")
        private val REMOTE_MEDIA_SCHEMES = setOf("http", "https", "jellyfin", "navidrome")
        private val CLOUD_PROXY_SCHEMES = setOf("jellyfin", "navidrome")
    }

    data class TransitionTarget(
        val mediaItem: MediaItem,
        val absoluteIndex: Int,
        val queueSize: Int
    )

    private var scope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    @Volatile
    var audioOutputMode: AudioOutputMode = AudioOutputMode.SYSTEM_DEFAULT
        private set
    private val offloadHealthPrefs by lazy {
        context.getSharedPreferences(OFFLOAD_HEALTH_PREFS, Context.MODE_PRIVATE)
    }
    @Volatile
    private var audioOffloadEnabled = !shouldDisableAudioOffloadByDefault()
    private var audioVisualizerEnabled = false
    @Volatile
    private var bluetoothAudioOutputActive = false
    @Volatile
    private var usbDacOutputActive = false
    @Volatile
    private var disableEffectsOnDac = false
    private var bluetoothOffloadDeviceCallback: android.media.AudioDeviceCallback? = null
    private var bluetoothRouteCheckJob: Job? = null
    /**
     * True while no processing may touch the signal (see [shouldBypassProcessing]).
     * Read per buffer by the effect sink on the playback thread, hence the volatile
     * inputs; [processingBypassed] mirrors it for main-thread consumers such as
     * ReplayGain, which has to restore or reapply its volume when the state flips.
     */
    val isProcessingBypassed: Boolean
        get() = shouldBypassProcessing(disableEffectsOnDac, usbDacOutputActive, audioOutputMode)

    private val _processingBypassed = MutableStateFlow(false)
    val processingBypassed: StateFlow<Boolean> = _processingBypassed.asStateFlow()

    private fun refreshProcessingBypassed() {
        _processingBypassed.value = isProcessingBypassed
    }

    private val audioOffloadEnabledForCurrentMode: Boolean
        get() = shouldEnableAudioOffloadForMode(
            audioOffloadEnabled,
            audioOutputMode,
            audioVisualizerEnabled || (equalizerManager.settings.value.anyEnabled && !isProcessingBypassed),
            bluetoothAudioOutputActive
        )
    private var audioEffectsOffloadJob: Job? = null
    private val transitionRunTracker = TransitionRunTracker()
    private var transitionJob: Job? = null
    private var bufferingFallbackJob: Job? = null
    private var transitionRunning = false
    private var auxiliaryPlayerPresented = false
    private var preResolutionJob: Job? = null
    private var queueSnapshot: List<MediaItem> = emptyList()
    /** Queue index of the first item [prepareNext] gave the auxiliary player. */
    private var preparedWindowStartIndex = 0

    /** The presented incoming player's queue was edited, so the crossfade may no longer revert. */
    private var incomingQueueEdited = false
    private val incomingQueueListener = object : Player.Listener {
        override fun onTimelineChanged(timeline: Timeline, reason: Int) {
            if (reason == Player.TIMELINE_CHANGE_REASON_PLAYLIST_CHANGED) {
                incomingQueueEdited = true
                lastQueueEditAtMs = SystemClock.elapsedRealtime()
            }
        }
    }

    private lateinit var playerA: ExoPlayer
    private var playerB: ExoPlayer? = null

    private val onPlayerSwappedListeners = mutableListOf<(Player) -> Unit>()
    private val onTransitionDisplayPlayerListeners = mutableListOf<(Player) -> Unit>()
    private val onTransitionFinishedListeners = mutableListOf<() -> Unit>()

    private var onPlayerAboutToBeReleasedListener: ((Player) -> Unit)? = null
    private var settledVolumeProvider: (() -> Float?)? = null

    fun setSettledVolumeProvider(provider: (() -> Float?)?) {
        settledVolumeProvider = provider
    }

    private data class PlayerRebuildState(
        val mediaItems: List<MediaItem>,
        val currentIndex: Int,
        val positionMs: Long,
        val playWhenReady: Boolean,
        val repeatMode: Int,
        val shuffleModeEnabled: Boolean,
        val volume: Float,
        val pauseAtEndOfMediaItems: Boolean,
        val playbackParameters: PlaybackParameters,
        val promotedPresentedAuxiliary: Boolean
    )

    fun setOnPlayerAboutToBeReleasedListener(listener: (Player) -> Unit) {
        onPlayerAboutToBeReleasedListener = listener
    }
    
    private val _activeAudioSessionId = MutableStateFlow(0)
    val activeAudioSessionId: StateFlow<Int> = _activeAudioSessionId.asStateFlow()

    // The PCM tap for the audio visualizer. One tap serves every player the
    // engine builds; each player's sink gets its own tee feeding this tap.
    private val visualizerTap = PcmVisualizerTap()
    val visualizerBarMagnitudes: StateFlow<FloatArray> = visualizerTap.barMagnitudes

    private val _activeDecoderInfo = MutableStateFlow<ActiveDecoderInfo?>(null)
    val activeDecoderInfo: StateFlow<ActiveDecoderInfo?> = _activeDecoderInfo.asStateFlow()

    /**
     * Sleep-timer hold, owned by SleepTimerController. Survives player swaps because it is
     * re-applied to whichever player is master: crossfades stay off while it is set, and
     * [SleepTimerHold.pauseAtEndOfCurrentItem] pauses the master when the current item ends
     * whatever the repeat or shuffle mode (ExoPlayer pauses before advancing or looping).
     */
    data class SleepTimerHold(
        val suppressCrossfade: Boolean = false,
        val pauseAtEndOfCurrentItem: Boolean = false,
        val keepCpuAwake: Boolean = false,
    )

    private val _sleepTimerHold = MutableStateFlow(SleepTimerHold())
    val sleepTimerHold: StateFlow<SleepTimerHold> = _sleepTimerHold.asStateFlow()

    /** What TransitionController asked for; the effective flag also honours the sleep-timer hold. */
    private var transitionPauseAtEnd = false
    private val endHold = CrossfadeEndHold()
    private var lastSleepingForOffload = false

    private val onPausedAtEndOfItemListeners = mutableListOf<() -> Unit>()

    /**
     * Whether ExoPlayer audio offload is currently enabled for this session. Exposed
     * read-only for the diagnostic performance report.
     */
    val isAudioOffloadEnabled: Boolean
        get() = audioOffloadEnabledForCurrentMode

    /** Lightweight, allocation-cheap snapshot of the live audio format, for diagnostics. */
    data class AudioFormatSnapshot(
        val sampleMimeType: String?,
        val sampleRate: Int,
        val channelCount: Int,
        val pcmEncoding: Int,
        val bitrate: Int
    )

    /** Returns the current master-player audio format, or null when nothing is decoding. */
    fun currentAudioFormatSnapshot(): AudioFormatSnapshot? {
        if (!::playerA.isInitialized) return null
        val format = playerA.audioFormat ?: return null
        fun Int.orZero() = if (this == Format.NO_VALUE) 0 else this
        val bitrate = when {
            format.averageBitrate != Format.NO_VALUE -> format.averageBitrate
            format.peakBitrate != Format.NO_VALUE -> format.peakBitrate
            else -> 0
        }
        return AudioFormatSnapshot(
            sampleMimeType = format.sampleMimeType,
            sampleRate = format.sampleRate.orZero(),
            channelCount = format.channelCount.orZero(),
            pcmEncoding = format.pcmEncoding.orZero(),
            bitrate = bitrate
        )
    }

    private var sharedAudioSessionId: Int = C.AUDIO_SESSION_ID_UNSET

    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private var audioFocusRequest: AudioFocusRequest? = null
    private var isFocusLossPause = false
    private var duckVolumeEnabled: Boolean = true
    private var pauseInCallEnabled: Boolean = true
    private var resumeAfterCallEnabled: Boolean = true
    private var resumeOnFocusGainEnabled: Boolean = true
    private var respectPermanentFocusLossEnabled: Boolean = true
    private var ignoreShortFocusLossEnabled: Boolean = false
    private var isDucked: Boolean = false
    private var duckedFromVolume: Float = 1f
    private var pausedByCall: Boolean = false
    private var delayedTransientPauseJob: Job? = null
    private var audioFocusPrefsJob: Job? = null
    private var focusFadeJob: Job? = null
    private var focusFadeTargetVolume: Float = 1f
    private var lastFocusVolumeWriteAtMs: Long = 0L
    private var focusFadeTargetMediaId: String? = null
    private var duckedMediaId: String? = null
    private var lastPlayWhenReadyAtMs: Long = 0L
    private var lastPlayingAtMs: Long = 0L
    private var lastSeekAtMs: Long = 0L
    private var lastTransitionFinishedAtMs: Long = 0L
    private var lastMediaItemTransitionAtMs: Long = 0L
    private var lastQueueEditAtMs: Long = 0L

    /**
     * Set by MusicService once ReplayGain for the incoming track is known.
     * The crossfade loop reads this at the end instead of hard-coding 1f,
     * so the incoming track reaches its correct RG volume without a jump.
     * Reset to null after each transition.
     */
    var incomingTrackReplayGainVolume: Float? = null

    private val focusChangeListener = AudioManager.OnAudioFocusChangeListener { focusChange ->
        when (focusChange) {
            AudioManager.AUDIOFOCUS_LOSS -> {
                Timber.tag("TransitionDebug").d("AudioFocus LOSS.")
                endHold.clear()
                delayedTransientPauseJob?.cancel()
                delayedTransientPauseJob = null
                if (respectPermanentFocusLossEnabled) {
                    isFocusLossPause = false
                    pausedByCall = false
                    fadeOutAndPause {
                        playerA.playWhenReady = false
                        playerB?.playWhenReady = false
                        abandonAudioFocus()
                    }
                } else {
                    // Treat it like a transient loss: pause, but keep the
                    // request so a later gain can resume playback.
                    pausedByCall = false
                    pauseForTransientLoss()
                }
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                if (isCallActive()) {
                    delayedTransientPauseJob?.cancel()
                    delayedTransientPauseJob = null
                    if (pauseInCallEnabled) {
                        Timber.tag("TransitionDebug").d("AudioFocus LOSS_TRANSIENT (call). Pausing.")
                        pausedByCall = shouldResumeAfterTransientAudioFocusLoss(
                            // Held at its end for a crossfade, the master still counts as playing.
                            masterPlayWhenReady = playerA.playWhenReady || endHold.isHeld,
                            masterIsPlaying = playerA.isPlaying,
                            transitionRunning = transitionRunning,
                            auxiliaryPlayWhenReady = playerB?.playWhenReady == true,
                            auxiliaryIsPlaying = playerB?.isPlaying == true
                        )
                        isFocusLossPause = false
                        fadeOutAndPause {
                            playerA.playWhenReady = false
                            playerB?.playWhenReady = false
                        }
                    }
                } else if (ignoreShortFocusLossEnabled) {
                    // Brief interruptions (notifications): wait out the grace
                    // window and only pause if focus is still gone.
                    Timber.tag("TransitionDebug").d("AudioFocus LOSS_TRANSIENT (short). Delaying pause.")
                    delayedTransientPauseJob?.cancel()
                    delayedTransientPauseJob = scope.launch {
                        delay(SHORT_FOCUS_LOSS_GRACE_MS)
                        if (playerA.playWhenReady || playerA.isPlaying) {
                            pauseForTransientLoss()
                        }
                    }
                } else {
                    Timber.tag("TransitionDebug").d("AudioFocus LOSS_TRANSIENT. Pausing.")
                    pausedByCall = false
                    pauseForTransientLoss()
                }
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                if (duckVolumeEnabled && !isDucked && !transitionRunning) {
                    Timber.tag("TransitionDebug").d("AudioFocus CAN_DUCK. Ducking.")
                    // Flags synchronously: a gain arriving before the fade
                    // coroutine runs must still see the ducked state.
                    val currentVol = playerA.volume.coerceIn(0f, 1f)
                    val settled = settledVolumeProvider?.invoke()?.coerceIn(0f, 1f)
                    duckedFromVolume = if (settled != null && settled > currentVol) settled else currentVol
                    duckedMediaId = playerA.currentMediaItem?.mediaId
                    isDucked = true
                    focusFadeJob?.cancel()
                    focusFadeJob = scope.launch {
                        fadeEngineVolume(duckedFromVolume, DUCK_VOLUME)
                    }
                }
            }
            AudioManager.AUDIOFOCUS_GAIN -> {
                Timber.tag("TransitionDebug").d("AudioFocus GAIN.")
                delayedTransientPauseJob?.cancel()
                delayedTransientPauseJob = null
                clearDuck()
                if (pausedByCall) {
                    pausedByCall = false
                    if (resumeAfterCallEnabled) {
                        fadeInAndResume {
                            playerA.playWhenReady = true
                            if (transitionRunning) playerB?.playWhenReady = true
                        }
                    }
                } else if (isFocusLossPause) {
                    isFocusLossPause = false
                    if (resumeOnFocusGainEnabled) {
                        fadeInAndResume {
                            playerA.playWhenReady = true
                            if (transitionRunning) playerB?.playWhenReady = true
                        }
                    }
                }
            }
        }
    }

    private fun isCallActive(): Boolean {
        val mode = audioManager.mode
        return mode == AudioManager.MODE_IN_CALL || mode == AudioManager.MODE_RINGTONE
    }

    fun isFocusVolumeAdjustmentActive(): Boolean {
        val recentWrite = lastFocusVolumeWriteAtMs > 0L &&
            (SystemClock.elapsedRealtime() - lastFocusVolumeWriteAtMs) < 250L
        return isDucked || focusFadeJob?.isActive == true || recentWrite
    }

    private suspend fun fadeEngineVolume(from: Float, to: Float, durationMs: Long = 200L) {
        val startedAtMs = SystemClock.elapsedRealtime()
        while (true) {
            val elapsed = (SystemClock.elapsedRealtime() - startedAtMs).coerceAtMost(durationMs)
            val progress = (elapsed.toFloat() / durationMs).coerceIn(0f, 1f)
            lastFocusVolumeWriteAtMs = SystemClock.elapsedRealtime()
            playerA.volume = (from + (to - from) * progress).coerceIn(0f, 1f)
            if (elapsed >= durationMs) break
            delay(16L)
        }
        lastFocusVolumeWriteAtMs = SystemClock.elapsedRealtime()
        playerA.volume = to.coerceIn(0f, 1f)
    }

    private fun fadeOutAndPause(pauseAction: () -> Unit) {
        if (transitionRunning) {
            pauseAction()
            return
        }
        if (!playerA.isPlaying && !playerA.playWhenReady) {
            if (isDucked) {
                isDucked = false
                lastFocusVolumeWriteAtMs = SystemClock.elapsedRealtime()
                playerA.volume = duckedFromVolume
            }
            pauseAction()
            return
        }
        focusFadeJob?.cancel()
        focusFadeJob = scope.launch {
            val startVolume = playerA.volume.coerceIn(0f, 1f)
            val settled = settledVolumeProvider?.invoke()?.coerceIn(0f, 1f)
            // If ducked or mid-FadingPlayer ramp, the resume target is the settled volume,
            // not the transient ramp/ducked level the fade starts from.
            focusFadeTargetVolume = when {
                isDucked -> duckedFromVolume
                settled != null && settled > startVolume -> settled
                else -> startVolume
            }
            focusFadeTargetMediaId = playerA.currentMediaItem?.mediaId
            isDucked = false
            fadeEngineVolume(startVolume, 0f)
            pauseAction()
            lastFocusVolumeWriteAtMs = SystemClock.elapsedRealtime()
            playerA.volume = focusFadeTargetVolume
        }
    }

    private fun fadeInAndResume(resumeAction: () -> Unit) {
        if (transitionRunning) {
            resumeAction()
            return
        }
        focusFadeJob?.cancel()
        focusFadeJob = scope.launch {
            // The track may have changed while paused; then the engine has
            // already set the fresh volume for it, so use that instead of
            // the volume captured before the fade-out.
            val target = if (playerA.currentMediaItem?.mediaId != focusFadeTargetMediaId) {
                playerA.volume.coerceIn(0f, 1f).takeIf { it > 0f } ?: focusFadeTargetVolume
            } else {
                focusFadeTargetVolume
            }
            lastFocusVolumeWriteAtMs = SystemClock.elapsedRealtime()
            playerA.volume = 0f
            resumeAction()
            fadeEngineVolume(0f, target)
        }
    }

    private fun pauseForTransientLoss() {
        val auxiliaryPlayer = playerB
        isFocusLossPause = shouldResumeAfterTransientAudioFocusLoss(
            // Held at its end for a crossfade, the master still counts as playing.
            masterPlayWhenReady = playerA.playWhenReady || endHold.isHeld,
            masterIsPlaying = playerA.isPlaying,
            transitionRunning = transitionRunning,
            auxiliaryPlayWhenReady = auxiliaryPlayer?.playWhenReady == true,
            auxiliaryIsPlaying = auxiliaryPlayer?.isPlaying == true
        )
        fadeOutAndPause {
            playerA.playWhenReady = false
            auxiliaryPlayer?.playWhenReady = false
        }
    }

    private fun clearDuck() {
        if (!isDucked) return
        isDucked = false
        // Never fight the crossfade loop over volume while it runs.
        if (transitionRunning) return
        // The track may have changed while ducked; then the engine has
        // already set the fresh volume for it, so nothing to restore.
        if (playerA.currentMediaItem?.mediaId != duckedMediaId) return
        focusFadeJob?.cancel()
        focusFadeJob = scope.launch {
            fadeEngineVolume(playerA.volume.coerceIn(0f, 1f), duckedFromVolume)
        }
    }

    private val masterPlayerListener = object : Player.Listener, AnalyticsListener, ExoPlayer.AudioOffloadListener {
        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            endHold.onPlayWhenReadyChanged(
                playWhenReady,
                reason,
                sleepTimerPausesAtEnd = _sleepTimerHold.value.pauseAtEndOfCurrentItem
            )
            if (playWhenReady) {
                lastPlayWhenReadyAtMs = SystemClock.elapsedRealtime()
                requestAudioFocus()
                scheduleAudioOffloadFallbackIfNeeded(playerA)
            } else {
                cancelAudioOffloadFallback()
                // A crossfade's outgoing player also pauses at its end, but by then the
                // incoming one is the track the sleep timer is waiting on.
                if (reason == Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM &&
                    _sleepTimerHold.value.pauseAtEndOfCurrentItem &&
                    !transitionRunning
                ) {
                    onPausedAtEndOfItemListeners.toList().forEach { it() }
                }
                // The crossfade was called off while this pause was still on its way from the
                // playback thread, so nothing else is going to resume it.
                if (!transitionPauseAtEnd && !transitionRunning) resumeIfHeldAtEnd()
            }
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (isPlaying) {
                lastPlayingAtMs = SystemClock.elapsedRealtime()
                cancelAudioOffloadFallback()
            }
        }

        /**
         * Fires when ExoPlayer believes the audio HAL is producing output via
         * offload and the renderer thread can stop polling — at that point the
         * CPU genuinely doesn't need a wake lock to keep playing audio. When
         * [sleepingForOffload] flips back to false (track change, format
         * mismatch, fallback path), restore [C.WAKE_MODE_LOCAL] so the
         * non-offload PCM path keeps the CPU awake correctly.
         *
         * Battery: this is what actually lets the SoC race-to-sleep during
         * music playback. The static [C.WAKE_MODE_LOCAL] we set at build time
         * is the safe default; this callback is the dynamic optimisation.
         */
        @Suppress("UnsafeOptInUsageError")
        override fun onSleepingForOffloadChanged(sleepingForOffload: Boolean) {
            if (!::playerA.isInitialized) return
            lastSleepingForOffload = sleepingForOffload
            val baseMode = wakeModeFor(playerA.currentMediaItem)
            // Not while a duration sleep timer is pending: its countdown runs on a
            // Handler, whose clock stops while the CPU sleeps.
            val desiredMode = if (sleepingForOffload && baseMode == C.WAKE_MODE_LOCAL &&
                !_sleepTimerHold.value.keepCpuAwake
            ) {
                C.WAKE_MODE_NONE
            } else {
                baseMode
            }
            if (currentWakeMode == desiredMode) return

            try {
                playerA.setWakeMode(desiredMode)
                playerB?.setWakeMode(desiredMode)
                currentWakeMode = desiredMode
                Timber.tag("DualPlayerEngine").d(
                    "Wake mode -> %d (sleepingForOffload=%b)",
                    desiredMode,
                    sleepingForOffload
                )
            } catch (e: Exception) {
                Timber.tag("DualPlayerEngine").w(e, "Failed to apply offload-aware wake mode")
            }
        }

        override fun onAudioDecoderInitialized(
            eventTime: AnalyticsListener.EventTime,
            decoderName: String,
            initializedTimestampMs: Long,
            initializationDurationMs: Long
        ) {
            val isHardware = AudioDecoderPolicy.isLikelyHardwareDecoder(decoderName)
            _activeDecoderInfo.value = ActiveDecoderInfo(decoderName, isHardware)
            Timber.tag("DualPlayerEngine").d("Audio decoder initialized: %s (Hardware: %b)", decoderName, isHardware)
        }

        override fun onAudioSessionIdChanged(audioSessionId: Int) {
            if (audioSessionId != 0 && _activeAudioSessionId.value != audioSessionId) {
                _activeAudioSessionId.value = audioSessionId
                Timber.tag("TransitionDebug").d("Master audio session changed: %d", audioSessionId)
            }
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            lastMediaItemTransitionAtMs = SystemClock.elapsedRealtime()
            cancelAudioOffloadFallback()
            
            if (reason != Player.MEDIA_ITEM_TRANSITION_REASON_AUTO) {
                cancelNext()
            }

            applyWakeModeForCurrentItem()

            preResolutionJob?.cancel()
            preResolutionJob = scope.launch {
                delay(600)
                try {
                    val currentIndex = playerA.currentMediaItemIndex
                    if (currentIndex != C.INDEX_UNSET) {
                        if (currentIndex + 1 < playerA.mediaItemCount) {
                            playerA.getMediaItemAt(currentIndex + 1).localConfiguration?.uri
                                ?.takeIf { it.scheme in CLOUD_PROXY_SCHEMES }
                                ?.let { resolveCloudUri(it) }
                        }
                        if (currentIndex - 1 >= 0) {
                            playerA.getMediaItemAt(currentIndex - 1).localConfiguration?.uri
                                ?.takeIf { it.scheme in CLOUD_PROXY_SCHEMES }
                                ?.let { resolveCloudUri(it) }
                        }
                    }
                } catch (e: Exception) {
                    Timber.tag("DualPlayerEngine").w(e, "Pre-resolution error")
                }
            }
        }

        override fun onTimelineChanged(timeline: Timeline, reason: Int) {
            if (reason == Player.TIMELINE_CHANGE_REASON_PLAYLIST_CHANGED) {
                lastQueueEditAtMs = SystemClock.elapsedRealtime()
                // During a crossfade the edits land on the presented incoming player, whose
                // queue becomes the snapshot when it is promoted.
                if (!transitionRunning) refreshQueueSnapshotFromMaster()
            } else if (queueSnapshot.isEmpty() && !transitionRunning) {
                refreshQueueSnapshotFromMaster()
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            when (playbackState) {
                Player.STATE_BUFFERING -> {
                    val now = SystemClock.elapsedRealtime()
                    val timeSincePlayingMs = now - lastPlayingAtMs
                    val timeSinceSeekMs = now - lastSeekAtMs
                    val timeSinceTransitionMs = now - lastTransitionFinishedAtMs
                    val timeSinceMediaItemTransitionMs = now - lastMediaItemTransitionAtMs
                    val isPostSeekBuffering = lastSeekAtMs > 0L && timeSinceSeekMs < 1_500L
                    val isPostTransitionBuffering = lastTransitionFinishedAtMs > 0L &&
                        timeSinceTransitionMs < POST_TRANSITION_OFFLOAD_GUARD_MS
                    val isPostMediaItemTransition = lastMediaItemTransitionAtMs > 0L &&
                        timeSinceMediaItemTransitionMs < 2_000L
                    val isPostQueueEditBuffering = lastQueueEditAtMs > 0L &&
                        now - lastQueueEditAtMs < POST_QUEUE_EDIT_OFFLOAD_GUARD_MS
                    if (shouldDisableAudioOffloadOnEarlyBuffering(
                            audioOffloadEnabled = audioOffloadEnabledForCurrentMode,
                            transitionRunning = transitionRunning,
                            lastPlayingAtMs = lastPlayingAtMs,
                            timeSincePlayingMs = timeSincePlayingMs,
                            isPostSeekBuffering = isPostSeekBuffering,
                            isPostTransitionBuffering = isPostTransitionBuffering,
                            isPostMediaItemTransition = isPostMediaItemTransition,
                            isPostQueueEditBuffering = isPostQueueEditBuffering
                        )
                    ) {
                        disableAudioOffloadForSession(
                            reason = "HAL offload reset detected: STATE_BUFFERING after ${timeSincePlayingMs}ms of playback"
                        )
                    } else {
                        scheduleAudioOffloadFallbackIfNeeded(playerA)
                    }
                }
                Player.STATE_READY -> scheduleAudioOffloadFallbackIfNeeded(playerA)
                Player.STATE_IDLE, Player.STATE_ENDED -> cancelAudioOffloadFallback()
            }
        }

        override fun onPositionDiscontinuity(
            oldPosition: Player.PositionInfo,
            newPosition: Player.PositionInfo,
            reason: Int
        ) {
            if (reason == Player.DISCONTINUITY_REASON_SEEK ||
                reason == Player.DISCONTINUITY_REASON_SEEK_ADJUSTMENT
            ) {
                lastSeekAtMs = SystemClock.elapsedRealtime()
            }
        }
    }

    private fun addMasterPlayerListeners(player: ExoPlayer) {
        player.addListener(masterPlayerListener)
        player.addAnalyticsListener(masterPlayerListener)
        player.addAudioOffloadListener(masterPlayerListener)
    }

    private fun removeMasterPlayerListeners(player: ExoPlayer) {
        player.removeListener(masterPlayerListener)
        player.removeAnalyticsListener(masterPlayerListener)
        player.removeAudioOffloadListener(masterPlayerListener)
    }

    fun addPlayerSwapListener(listener: (Player) -> Unit) {
        onPlayerSwappedListeners.add(listener)
    }

    fun removePlayerSwapListener(listener: (Player) -> Unit) {
        onPlayerSwappedListeners.remove(listener)
    }

    fun addTransitionDisplayPlayerListener(listener: (Player) -> Unit) {
        onTransitionDisplayPlayerListeners.add(listener)
    }

    fun removeTransitionDisplayPlayerListener(listener: (Player) -> Unit) {
        onTransitionDisplayPlayerListeners.remove(listener)
    }

    fun addTransitionFinishedListener(listener: () -> Unit) {
        onTransitionFinishedListeners.add(listener)
    }

    /**
     * Notifies the engine that an external caller (UI seek, etc.) is about to issue a
     * seek through the MediaController. Used to mark the upcoming STATE_BUFFERING as
     * seek-driven so the HAL-reset heuristic does not trigger a player rebuild that
     * would race with the in-flight seek command.
     *
     * Setting this here (synchronously, before the seek dispatches) is more reliable
     * than waiting for onPositionDiscontinuity, which is delivered on the next event
     * batch and can race with onPlaybackStateChanged on some Media3 versions.
     */
    fun notifyExternalSeekInitiated() {
        lastSeekAtMs = SystemClock.elapsedRealtime()
    }

    fun removeTransitionFinishedListener(listener: () -> Unit) {
        onTransitionFinishedListeners.remove(listener)
    }

    val masterPlayer: Player
        get() {
            initialize()
            return playerA
        }

    fun isTransitionRunning(): Boolean = transitionRunning

    fun triggerAdjacentPreResolution() {
        if (!::playerA.isInitialized) return
        preResolutionJob?.cancel()
        val currentIndex = playerA.currentMediaItemIndex
        if (currentIndex != C.INDEX_UNSET) {
            val adjacentCloudUris = mutableListOf<Uri>()
            if (currentIndex + 1 < playerA.mediaItemCount) {
                playerA.getMediaItemAt(currentIndex + 1).localConfiguration?.uri?.let { uri ->
                    if (uri.scheme in CLOUD_PROXY_SCHEMES) adjacentCloudUris.add(uri)
                }
            }
            if (currentIndex - 1 >= 0) {
                playerA.getMediaItemAt(currentIndex - 1).localConfiguration?.uri?.let { uri ->
                    if (uri.scheme in CLOUD_PROXY_SCHEMES) adjacentCloudUris.add(uri)
                }
            }

            if (adjacentCloudUris.isNotEmpty()) {
                preResolutionJob = scope.launch {
                    delay(600)
                    try {
                        for (uriToResolve in adjacentCloudUris) {
                            resolveCloudUri(uriToResolve)
                        }
                    } catch (e: Exception) {
                        Timber.tag("DualPlayerEngine").w(e, "Error during pre-resolution triggered manually")
                    }
                }
            }
        }
    }

    fun getAudioSessionId(): Int = if (::playerA.isInitialized) playerA.audioSessionId else 0

    private var isReleased = false
    private data class CachedResolvedUri(val uri: Uri, val resolvedAtMs: Long)
    private val resolvedUriCache = LruCache<String, CachedResolvedUri>(100)

    private fun getFreshCachedUri(key: String): Uri? {
        val entry = resolvedUriCache.get(key) ?: return null
        if (SystemClock.elapsedRealtime() - entry.resolvedAtMs > RESOLVED_URI_CACHE_TTL_MS) {
            resolvedUriCache.remove(key)
            return null
        }
        return entry.uri
    }

    private fun putCachedUri(key: String, uri: Uri) {
        resolvedUriCache.put(key, CachedResolvedUri(uri, SystemClock.elapsedRealtime()))
    }

    fun initialize() {
        if (!isReleased && ::playerA.isInitialized && playerA.applicationLooper.thread.isAlive) return
        if (scope.coroutineContext[Job]?.isActive != true) {
            scope = CoroutineScope(Dispatchers.Main + SupervisorJob())
        }

        if (::playerA.isInitialized) {
            removeMasterPlayerListeners(playerA)
            onPlayerAboutToBeReleasedListener?.invoke(playerA)
            try { playerA.release() } catch (e: Exception) { }
        }
        playerB?.let { try { it.release() } catch (e: Exception) { } }
        playerB = null

        playerA = buildPlayer()

        addMasterPlayerListeners(playerA)

        audioEffectsOffloadJob?.cancel()
        audioEffectsOffloadJob = scope.launch {
            // Load persisted offload-broken marker off the main thread so construction never stalls.
            val knownBroken = withContext(Dispatchers.IO) { isAudioOffloadKnownBrokenOnThisBuild() }
            if (knownBroken && audioOffloadEnabled) {
                audioOffloadEnabled = false
                cancelAudioOffloadFallback()
                applyAudioOffloadPreferences(playerA)
                playerB?.let(::applyAudioOffloadPreferences)
            }
            // Switching an effect on moves the live players off offload (a short renderer reset).
            equalizerManager.settings
                .map { it.anyEnabled }
                .distinctUntilChanged()
                .collect {
                    if (!audioOffloadEnabledForCurrentMode) cancelAudioOffloadFallback()
                    applyAudioOffloadPreferences(playerA)
                    playerB?.let(::applyAudioOffloadPreferences)
                }
        }
        registerBluetoothOffloadMonitor()

        _activeAudioSessionId.value = playerA.audioSessionId
        isReleased = false
        queueSnapshot = emptyList()
        preparedWindowStartIndex = 0
        endHold.clear()
        if (audioFocusPrefsJob?.isActive != true) {
            audioFocusPrefsJob = scope.launch {
                combine(
                    userPreferencesRepository.duckVolumeFlow,
                    userPreferencesRepository.pauseInCallFlow,
                    userPreferencesRepository.resumeAfterCallFlow,
                    userPreferencesRepository.resumeOnFocusGainFlow,
                    userPreferencesRepository.respectPermanentFocusLossFlow,
                    userPreferencesRepository.ignoreShortFocusLossFlow
                ) { values ->
                    duckVolumeEnabled = values[0]
                    pauseInCallEnabled = values[1]
                    resumeAfterCallEnabled = values[2]
                    resumeOnFocusGainEnabled = values[3]
                    respectPermanentFocusLossEnabled = values[4]
                    ignoreShortFocusLossEnabled = values[5]
                }.collect { }
            }
        }
    }

    private fun requestAudioFocus() {
        if (audioFocusRequest != null) return

        val attributes = android.media.AudioAttributes.Builder()
            .setUsage(android.media.AudioAttributes.USAGE_MEDIA)
            .setContentType(android.media.AudioAttributes.CONTENT_TYPE_MUSIC)
            .build()

        val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(attributes)
            .setOnAudioFocusChangeListener(focusChangeListener)
            .setAcceptsDelayedFocusGain(true)
            .build()

        val result = audioManager.requestAudioFocus(request)
        when (result) {
            AudioManager.AUDIOFOCUS_REQUEST_GRANTED -> {
                audioFocusRequest = request
            }
            AudioManager.AUDIOFOCUS_REQUEST_DELAYED -> {
                audioFocusRequest = request
                isFocusLossPause = true
                playerA.playWhenReady = false
                if (transitionRunning) playerB?.playWhenReady = false
            }
            else -> {
                Timber.tag("TransitionDebug").w("AudioFocus Request Failed: $result")
                playerA.playWhenReady = false
            }
        }
    }

    private fun abandonAudioFocus() {
        audioFocusRequest?.let {
            audioManager.abandonAudioFocusRequest(it)
            audioFocusRequest = null
        }
    }

    private fun scheduleAudioOffloadFallbackIfNeeded(player: ExoPlayer) {
        cancelAudioOffloadFallback()
        if (!audioOffloadEnabledForCurrentMode || transitionRunning || !player.playWhenReady || player.isPlaying) return
        if (!isLikelyLocalMedia(player.currentMediaItem)) return

        val watchedMediaId = player.currentMediaItem?.mediaId ?: return
        if (player.playbackState == Player.STATE_IDLE || player.playbackState == Player.STATE_ENDED) return
        bufferingFallbackJob = scope.launch {
            delay(AUDIO_OFFLOAD_STALL_FALLBACK_MS)

            val currentMediaId = player.currentMediaItem?.mediaId
            val shouldFallback = shouldTriggerAudioOffloadStallFallback(
                audioOffloadEnabled = audioOffloadEnabledForCurrentMode,
                transitionRunning = transitionRunning,
                isCurrentMasterPlayer = player === playerA,
                mediaIdMatches = currentMediaId == watchedMediaId,
                playbackState = player.playbackState,
                isPlaying = player.isPlaying,
                playWhenReady = player.playWhenReady,
                playbackSuppressionReason = player.playbackSuppressionReason
            )
            if (!shouldFallback) return@launch

            disableAudioOffloadForSession(
                reason = "Local media did not produce audio for " +
                    "${AUDIO_OFFLOAD_STALL_FALLBACK_MS}ms (state=${player.playbackState})"
            )
        }
    }

    private fun cancelAudioOffloadFallback() {
        bufferingFallbackJob?.cancel()
        bufferingFallbackJob = null
    }

    private fun isLikelyLocalMedia(mediaItem: MediaItem?): Boolean {
        val scheme = mediaItem?.localConfiguration?.uri?.scheme?.lowercase()
        return scheme == null || scheme in LOCAL_MEDIA_SCHEMES
    }

    private fun wakeModeFor(mediaItem: MediaItem?): Int {
        val scheme = mediaItem?.localConfiguration?.uri?.scheme?.lowercase()
        return if (scheme != null && scheme in REMOTE_MEDIA_SCHEMES) {
            C.WAKE_MODE_NETWORK
        } else {
            C.WAKE_MODE_LOCAL
        }
    }

    private var currentWakeMode: Int = C.WAKE_MODE_LOCAL

    private fun applyWakeModeForCurrentItem() {
        if (!::playerA.isInitialized) return
        val mode = wakeModeFor(playerA.currentMediaItem)
        if (currentWakeMode == mode) return
        
        try {
            playerA.setWakeMode(mode)
            playerB?.setWakeMode(mode)
            currentWakeMode = mode
            Timber.tag("DualPlayerEngine").d("Wake mode updated to %d", mode)
        } catch (e: Exception) {
            Timber.tag("DualPlayerEngine").w(e, "Failed to update wake mode")
        }
    }

    private fun shouldDisableAudioOffloadByDefault(): Boolean {
        return shouldDisableAudioOffloadByDefaultForDevice(
            manufacturer = Build.MANUFACTURER,
            brand = Build.BRAND,
            model = Build.MODEL,
            hardware = Build.HARDWARE,
            sdkInt = Build.VERSION.SDK_INT
        )
    }

    private fun isAudioOffloadKnownBrokenOnThisBuild(): Boolean =
        isAudioOffloadMarkedBroken(
            storedBuildFingerprint = runCatching {
                offloadHealthPrefs.getString(KEY_OFFLOAD_STALLED_BUILD, null)
            }.getOrNull(),
            currentBuildFingerprint = Build.FINGERPRINT
        )

    private fun rememberAudioOffloadBrokenOnThisBuild() {
        runCatching {
            offloadHealthPrefs.edit().putString(KEY_OFFLOAD_STALLED_BUILD, Build.FINGERPRINT).apply()
        }
    }

    private fun disableAudioOffloadForSession(reason: String) {
        if (!audioOffloadEnabledForCurrentMode) return
        if (transitionRunning) {
            Timber.tag("DualPlayerEngine").w("Skipping offload fallback during active transition. %s", reason)
            return
        }

        audioOffloadEnabled = false
        rememberAudioOffloadBrokenOnThisBuild()
        rebuildPlayersPreservingMasterState(
            logMessage = "Audio offload disabled for current session. $reason"
        )
    }

    private fun rebuildPlayersPreservingMasterState(logMessage: String) {
        val state = capturePlayerRebuildState()
        cancelTransitionForPlayerRebuild()
        cancelAudioOffloadFallback()

        removeMasterPlayerListeners(playerA)
        onPlayerAboutToBeReleasedListener?.invoke(playerA)
        playerA.release()
        playerB?.release()
        playerB = null

        playerA = buildPlayer()

        addMasterPlayerListeners(playerA)
        playerA.volume = state.volume
        playerA.pauseAtEndOfMediaItems =
            state.pauseAtEndOfMediaItems || _sleepTimerHold.value.pauseAtEndOfCurrentItem
        playerA.playbackParameters = state.playbackParameters

        if (state.mediaItems.isNotEmpty()) {
            playerA.setMediaItems(state.mediaItems, state.currentIndex, state.positionMs)
            playerA.repeatMode = state.repeatMode
            playerA.shuffleModeEnabled = state.shuffleModeEnabled
            playerA.prepare()
            playerA.playWhenReady = state.playWhenReady
            applyWakeModeForCurrentItem()
        }
        preparedWindowStartIndex = 0
        endHold.clear()

        _activeAudioSessionId.value = playerA.audioSessionId
        onPlayerSwappedListeners.forEach { it(playerA) }
        if (state.promotedPresentedAuxiliary) {
            notifyTransitionFinished()
        }

        Timber.tag("DualPlayerEngine").d(logMessage)
    }

    private fun capturePlayerRebuildState(): PlayerRebuildState {
        val auxiliaryPlayer = playerB
        val useAuxiliaryPlayer = shouldUsePresentedAuxiliaryForPlayerRebuild(
            transitionRunning = transitionRunning,
            auxiliaryPlayerPresented = auxiliaryPlayerPresented,
            auxiliaryMediaItemCount = auxiliaryPlayer?.mediaItemCount ?: 0
        )
        val sourcePlayer = if (useAuxiliaryPlayer) auxiliaryPlayer!! else playerA
        val heldAtEnd = !useAuxiliaryPlayer && endHold.isHeld
        val mediaItemCount = sourcePlayer.mediaItemCount
        val mediaItems = ArrayList<MediaItem>(mediaItemCount)
        for (i in 0 until mediaItemCount) mediaItems.add(sourcePlayer.getMediaItemAt(i))
        val currentIndex = sourcePlayer.currentMediaItemIndex.coerceIn(
            minimumValue = 0,
            maximumValue = (mediaItemCount - 1).coerceAtLeast(0)
        )
        val positionMs = if (useAuxiliaryPlayer) {
            sourcePlayer.currentPosition.coerceAtLeast(0L)
        } else {
            sourcePlayer.currentPosition.takeIf { it > 5_000L } ?: 0L
        }
        val transitionWasRunning = transitionRunning
        val stableVolume = when {
            useAuxiliaryPlayer -> incomingTrackReplayGainVolume ?: 1f
            transitionWasRunning -> 1f
            else -> sourcePlayer.volume
        }

        return PlayerRebuildState(
            mediaItems = mediaItems,
            currentIndex = currentIndex,
            positionMs = positionMs,
            playWhenReady = sourcePlayer.playWhenReady || heldAtEnd,
            repeatMode = sourcePlayer.repeatMode,
            shuffleModeEnabled = sourcePlayer.shuffleModeEnabled,
            volume = stableVolume,
            pauseAtEndOfMediaItems = if (transitionWasRunning || heldAtEnd) {
                false
            } else {
                sourcePlayer.pauseAtEndOfMediaItems
            },
            playbackParameters = sourcePlayer.playbackParameters,
            promotedPresentedAuxiliary = useAuxiliaryPlayer
        )
    }

    private fun cancelTransitionForPlayerRebuild() {
        if (!transitionRunning && transitionJob == null) return

        invalidateActiveTransition()
        preparedWindowStartIndex = 0
        incomingTrackReplayGainVolume = null
        if (::playerA.isInitialized) {
            playerA.volume = 1f
            playerA.pauseAtEndOfMediaItems = false
        }
        Timber.tag("TransitionDebug").d("Cancelled active transition before rebuilding players.")
    }

    private fun invalidateActiveTransition() {
        transitionRunTracker.invalidate()
        transitionJob?.cancel()
        transitionJob = null
        transitionRunning = false
        auxiliaryPlayerPresented = false
        stopTrackingIncomingQueue()
    }

    private fun trackIncomingQueue(incomingPlayer: ExoPlayer) {
        incomingQueueEdited = false
        incomingPlayer.addListener(incomingQueueListener)
    }

    private fun stopTrackingIncomingQueue() {
        playerB?.removeListener(incomingQueueListener)
        incomingQueueEdited = false
    }

    private fun notifyTransitionFinished() {
        lastTransitionFinishedAtMs = SystemClock.elapsedRealtime()
        onTransitionFinishedListeners.forEach { it() }
    }

    /**
     * Returns a [DefaultLoadControl] tuned to the device's RAM tier.
     *
     * Low-RAM devices ([ActivityManager.isLowRamDevice]) receive halved buffer ceilings
     * to prevent memory pressure when both players co-exist during a crossfade.
     * [bufferForPlaybackMs] is set to ExoPlayer's documented default of 2 500 ms on both
     * tiers — the previous value of 5 000 ms doubled first-audio latency with no benefit.
     */
    private fun buildAdaptiveLoadControl(): DefaultLoadControl {
        val isLowRam = (context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager)
            .isLowRamDevice
        return if (isLowRam) {
            DefaultLoadControl.Builder()
                .setBufferDurationsMs(
                    15_000,
                    30_000,
                    2_500,
                    5_000
                )
                .setPrioritizeTimeOverSizeThresholds(true)
                .build()
        } else {
            DefaultLoadControl.Builder()
                .setBufferDurationsMs(
                    30_000,
                    60_000,
                    2_500,
                    5_000
                )
                .setPrioritizeTimeOverSizeThresholds(true)
                .build()
        }
    }

    /**
     * Returns the process-wide audio session id every player is pinned to, generating it on first
     * use, or `null` when the platform refuses to allocate one (then ExoPlayer keeps its
     * per-instance behaviour).
     */
    private fun sharedAudioSessionIdOrNull(): Int? {
        if (sharedAudioSessionId == C.AUDIO_SESSION_ID_UNSET) {
            sharedAudioSessionId = try {
                audioManager.generateAudioSessionId()
            } catch (e: Exception) {
                Timber.tag("DualPlayerEngine").w(e, "Failed to generate a shared audio session id")
                AudioManager.ERROR
            }
        }
        return sharedAudioSessionId.takeIf {
            it != AudioManager.ERROR && it != C.AUDIO_SESSION_ID_UNSET
        }
    }

    private fun buildPlayer(): ExoPlayer {
        // Decoder selection happens on the playback thread. Keep it tied to this player's sink
        // even while a mode change is rebuilding the players.
        val outputMode = audioOutputMode
        val mediaCodecSelector = MediaCodecSelector { mimeType, requiresSecureDecoder, requiresTunnelingDecoder ->
            val decoderInfos = MediaCodecSelector.DEFAULT.getDecoderInfos(
                mimeType,
                requiresSecureDecoder,
                requiresTunnelingDecoder
            )

            AudioDecoderPolicy.selectPlatformDecoders(mimeType, decoderInfos, outputMode)
        }
        val renderersFactory = object : DefaultRenderersFactory(context) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioOutputPlaybackParams: Boolean
            ): AudioSink {
                if (
                    outputMode == AudioOutputMode.BIT_PERFECT_USB &&
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE
                ) {
                    // Stock processor chain: float hi-res input bypasses it, and nothing in it
                    // changes samples at normal speed. If visualizer is enabled, attach only the
                    // passive TeeAudioProcessor so BitPerfectUsbAudioOutputProvider stays active.
                    val usbBuilder = DefaultAudioSink.Builder(context)
                        .setEnableFloatOutput(true)
                        .setEnableAudioOutputPlaybackParameters(enableAudioOutputPlaybackParams)
                        .setAudioOutputProvider(BitPerfectUsbAudioOutputProvider(context))
                    if (audioVisualizerEnabled) {
                        usbBuilder.setAudioProcessorChain(
                            DefaultAudioSink.DefaultAudioProcessorChain(
                                TeeAudioProcessor(visualizerTap)
                            )
                        )
                    }
                    return EqualizerAudioSink(
                        usbBuilder.build(),
                        equalizerManager.settings,
                        bypassAllEffects = { isProcessingBypassed },
                    )
                }
                if (audioVisualizerEnabled) {
                    // The visualizer reads PCM from the player's own audio
                    // pipeline, so it needs the custom sink with a tee even
                    // in DIRECT mode, which normally uses Media3's stock
                    // sink. The tee only taps the stream; the audio still
                    // reaches the output untouched. The tee sits last so it
                    // sees the final downmixed PCM.
                    val teeSink = DefaultAudioSink.Builder(context)
                        .setEnableFloatOutput(outputMode.usesFloatOutput)
                        .setEnableAudioOutputPlaybackParameters(enableAudioOutputPlaybackParams)
                        .setAudioProcessorChain(
                            DefaultAudioSink.DefaultAudioProcessorChain(
                                HiResSampleRateCapAudioProcessor(),
                                SurroundDownmixProcessor(),
                                TeeAudioProcessor(visualizerTap)
                            )
                        )
                        .build()
                    return EqualizerAudioSink(
                        teeSink,
                        equalizerManager.settings,
                        bypassAllEffects = { isProcessingBypassed },
                    )
                }
                val sink = if (outputMode.usesUnmodifiedMedia3AudioSink) {
                    // Android's audio policy may
                    // grant a DIRECT thread for a compatible device/format, or safely fall back
                    // to the mixed path. This deliberately does not promise exclusive output.
                    requireNotNull(
                        super.buildAudioSink(
                            context,
                            false,
                            enableAudioOutputPlaybackParams
                        )
                    ) { "Media3 did not create its default AudioSink" }
                } else {
                    DefaultAudioSink.Builder(context)
                        .setEnableFloatOutput(outputMode.usesFloatOutput)
                        .setEnableAudioOutputPlaybackParameters(enableAudioOutputPlaybackParams)
                        .setAudioProcessorChain(
                            DefaultAudioSink.DefaultAudioProcessorChain(
                                HiResSampleRateCapAudioProcessor(),
                                SurroundDownmixProcessor()
                            )
                        )
                        .build()
                }
                // Effects pass PCM through untouched while off, so DIRECT stays unmodified then.
                return EqualizerAudioSink(
                    sink,
                    equalizerManager.settings,
                    bypassAllEffects = { isProcessingBypassed },
                )
            }

            override fun buildVideoRenderers(
                context: Context,
                extensionRendererMode: Int,
                mediaCodecSelector: MediaCodecSelector,
                enableDecoderFallback: Boolean,
                eventHandler: android.os.Handler,
                eventListener: androidx.media3.exoplayer.video.VideoRendererEventListener,
                allowedVideoJoiningTimeMs: Long,
                out: ArrayList<Renderer>
            ) {
            }

            override fun buildTextRenderers(
                context: Context,
                eventListener: androidx.media3.exoplayer.text.TextOutput,
                outputLooper: android.os.Looper,
                extensionRendererMode: Int,
                out: ArrayList<Renderer>
            ) {
            }

            override fun buildCameraMotionRenderers(
                context: Context,
                extensionRendererMode: Int,
                out: ArrayList<Renderer>
            ) {
            }
        }.setEnableAudioFloatOutput(audioOutputMode.usesFloatOutput)
         .setMediaCodecSelector(mediaCodecSelector)
         .setEnableDecoderFallback(true)
         .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON)

        val audioAttributes = Media3AudioAttributes.Builder()
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .setUsage(C.USAGE_MEDIA)
            .build()
            
        val resolver = object : ResolvingDataSource.Resolver {
            override fun resolveDataSpec(dataSpec: DataSpec): DataSpec {
                val uri = dataSpec.uri
                val scheme = uri.scheme
                if (scheme in CLOUD_PROXY_SCHEMES) {
                    val originalUri = uri.toString()
                    val offlineUri = try {
                        runBlocking { cloudOfflineRepository.resolveLocalUri(originalUri) }
                    } catch (e: Exception) {
                        Timber.tag("DualPlayerEngine").w(e, "Offline copy lookup failed")
                        null
                    }
                    if (offlineUri != null) {
                        return dataSpec.buildUpon().setUri(offlineUri).build()
                    }
                    val resolved = getFreshCachedUri(originalUri)
                        ?: resolveReadyCloudProxyUri(uri)?.also { proxyUri ->
                            putCachedUri(originalUri, proxyUri)
                        }
                    if (resolved != null) {
                        streamPlaybackCache.registerStreamKey(resolved.toString(), originalUri)
                        return dataSpec.buildUpon().setUri(resolved).build()
                    }
                    // Cache miss: resolve inline. resolveDataSpec runs on ExoPlayer's
                    // loading thread, where blocking I/O is allowed. This makes cloud
                    // playback independent of whether the dispatch path pre-resolved
                    // the URI — seeks into unresolved queue items, add-to-queue,
                    // controller-driven playback and restored queues would otherwise
                    // hand a raw cloud scheme to DefaultDataSource and surface a
                    // "Source error" toast.
                    Timber.tag("DualPlayerEngine").d("resolveDataSpec: cache miss for %s — resolving inline", scheme)
                    val inlineResolved = try {
                        runBlocking { resolveCloudUri(uri) }
                    } catch (e: Exception) {
                        // Keep loader failures on the IOException path: ExoPlayer treats
                        // unexpected RuntimeExceptions from a DataSource as fatal.
                        throw IOException("Failed to resolve $scheme stream", e)
                    }
                    if (inlineResolved != uri) {
                        streamPlaybackCache.registerStreamKey(inlineResolved.toString(), originalUri)
                        return dataSpec.buildUpon().setUri(inlineResolved).build()
                    }
                    // No proxy can serve a raw cloud scheme; fail with a clear cause
                    // instead of letting DefaultDataSource report an opaque scheme error.
                    throw IOException("Could not resolve $scheme stream (offline or provider unavailable)")
                }
                return dataSpec
            }
        }
        
        val dataSourceFactory = DefaultDataSource.Factory(context, streamPlaybackCache.dataSourceFactory())
        val resolvingFactory = ResolvingDataSource.Factory(dataSourceFactory, resolver)
        val extractorsFactory = DefaultExtractorsFactory()
            .setMp3ExtractorFlags(Mp3Extractor.FLAG_ENABLE_CONSTANT_BITRATE_SEEKING)
            .setFlacExtractorFlags(FlacExtractor.FLAG_DISABLE_ID3_METADATA)

        val loadControl = buildAdaptiveLoadControl()

        return ExoPlayer.Builder(context, renderersFactory)
            .setMediaSourceFactory(DefaultMediaSourceFactory(resolvingFactory, extractorsFactory))
            .setLoadControl(loadControl)
            .build().apply {
            if (!audioOutputMode.usesUnmodifiedMedia3AudioSink) {
                sharedAudioSessionIdOrNull()?.let { setAudioSessionId(it) }
            }
            setAudioAttributes(audioAttributes, false)
            applyAudioOffloadPreferences(this)
            setHandleAudioBecomingNoisy(true)
            setWakeMode(C.WAKE_MODE_LOCAL)
            // Rebuilt players (offload fallback, output-mode change, crossfade auxiliary)
            // keep the user's chosen output.
            setPreferredAudioDevice(preferredAudioDevice)
            playWhenReady = false
        }
    }

    private fun applyAudioOffloadPreferences(player: ExoPlayer) {
        // Gapless support is required, not optional: on a HAL that only advertises plain
        // offload, the data written ahead for the next item is dropped at the automatic
        // transition and the track starts seconds in. Devices without gapless offload fall
        // back to the regular PCM path instead.
        val targetMode = if (audioOffloadEnabledForCurrentMode) {
            TrackSelectionParameters.AudioOffloadPreferences.AUDIO_OFFLOAD_MODE_ENABLED
        } else {
            TrackSelectionParameters.AudioOffloadPreferences.AUDIO_OFFLOAD_MODE_DISABLED
        }
        val currentOffload = player.trackSelectionParameters.audioOffloadPreferences
        if (currentOffload.audioOffloadMode == targetMode && currentOffload.isGaplessSupportRequired) {
            return
        }
        val offloadPreferences = TrackSelectionParameters.AudioOffloadPreferences.Builder()
            .setAudioOffloadMode(targetMode)
            .setIsGaplessSupportRequired(true)
            .build()
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setAudioOffloadPreferences(offloadPreferences)
            .build()
    }

    private fun resolveReadyCloudProxyUri(uri: Uri): Uri? {
        val uriString = uri.toString()
        val proxyUrl = when (uri.scheme) {
            "jellyfin" -> jellyfinStreamProxy
                .takeIf { it.isReady() }
                ?.resolveJellyfinUri(uriString)
            "navidrome" -> navidromeStreamProxy
                .takeIf { it.isReady() }
                ?.resolveNavidromeUri(uriString)
            else -> null
        }
        return proxyUrl?.let(Uri::parse)
    }

    private fun getOrCreateAuxiliaryPlayer(): ExoPlayer {
        playerB?.let { return it }
        return buildPlayer().also { player ->
            player.setWakeMode(currentWakeMode)
            playerB = player
        }
    }

    /**
     * Routes this app's playback to [device] (null = follow the system route). Applied to
     * both crossfade players so a transition never jumps back to the default output.
     */
    fun setPreferredAudioDevice(device: android.media.AudioDeviceInfo?) {
        preferredAudioDevice = device
        if (::playerA.isInitialized) playerA.setPreferredAudioDevice(device)
        playerB?.setPreferredAudioDevice(device)
        refreshBluetoothAudioOutputState()
    }

    private fun registerBluetoothOffloadMonitor() {
        unregisterBluetoothOffloadMonitor()
        val callback = object : android.media.AudioDeviceCallback() {
            override fun onAudioDevicesAdded(addedDevices: Array<out android.media.AudioDeviceInfo>?) {
                refreshBluetoothAudioOutputState()
            }

            override fun onAudioDevicesRemoved(removedDevices: Array<out android.media.AudioDeviceInfo>?) {
                refreshBluetoothAudioOutputState()
            }
        }
        bluetoothOffloadDeviceCallback = callback
        runCatching { audioManager.registerAudioDeviceCallback(callback, null) }
        refreshBluetoothAudioOutputState()
    }

    private fun unregisterBluetoothOffloadMonitor() {
        bluetoothRouteCheckJob?.cancel()
        bluetoothRouteCheckJob = null
        bluetoothOffloadDeviceCallback?.let { callback ->
            runCatching { audioManager.unregisterAudioDeviceCallback(callback) }
        }
        bluetoothOffloadDeviceCallback = null
    }

    fun setDisableEffectsOnDac(enabled: Boolean) {
        disableEffectsOnDac = enabled
        refreshProcessingBypassed()
    }

    private fun refreshBluetoothAudioOutputState() {
        val explicitPreferred = preferredAudioDevice
        bluetoothRouteCheckJob?.cancel()
        bluetoothRouteCheckJob = scope.launch {
            val (isBluetoothActive, isUsbDacActive) = withContext(Dispatchers.IO) {
                if (explicitPreferred != null) {
                    isBluetoothAudioDeviceType(explicitPreferred.type) to isUsbDacAudioDeviceType(explicitPreferred.type)
                } else {
                    runCatching {
                        val outputs = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
                        outputs.any { isBluetoothAudioDeviceType(it.type) } to
                            outputs.any { isUsbDacAudioDeviceType(it.type) }
                    }.getOrDefault(false to false)
                }
            }
            usbDacOutputActive = isUsbDacActive
            refreshProcessingBypassed()
            if (bluetoothAudioOutputActive != isBluetoothActive) {
                bluetoothAudioOutputActive = isBluetoothActive
                Timber.tag("DualPlayerEngine").d(
                    "Bluetooth output active=%s; updating offload preferences",
                    isBluetoothActive
                )
                if (!audioOffloadEnabledForCurrentMode) cancelAudioOffloadFallback()
                if (::playerA.isInitialized) applyAudioOffloadPreferences(playerA)
                playerB?.let(::applyAudioOffloadPreferences)
            }
        }
    }

    @Volatile
    private var preferredAudioDevice: android.media.AudioDeviceInfo? = null

    /**
     * Arms or releases the pause at the end of the current song that a crossfade needs. Released
     * while the song is already held there, playback goes on: the crossfade is not coming.
     */
    fun setPauseAtEndOfMediaItems(shouldPause: Boolean) {
        transitionPauseAtEnd = shouldPause
        applyPauseAtEndOfMediaItems()
        if (!shouldPause) resumeIfHeldAtEnd()
    }

    private fun resumeIfHeldAtEnd() {
        if (!::playerA.isInitialized) return
        if (!endHold.release(_sleepTimerHold.value.pauseAtEndOfCurrentItem)) return
        Timber.tag("TransitionDebug").d("No crossfade after all; resuming the song held at its end.")
        playerA.play()
    }

    private fun applyPauseAtEndOfMediaItems() {
        if (::playerA.isInitialized) {
            playerA.pauseAtEndOfMediaItems =
                transitionPauseAtEnd || _sleepTimerHold.value.pauseAtEndOfCurrentItem
        }
    }

    fun setSleepTimerHold(hold: SleepTimerHold) {
        val previous = _sleepTimerHold.value
        if (previous == hold) return
        _sleepTimerHold.value = hold
        applyPauseAtEndOfMediaItems()
        if (previous.keepCpuAwake != hold.keepCpuAwake) applyOffloadAwareWakeMode()
    }

    /** Fires on the main thread when the master paused because a sleep-timer hold asked it to. */
    fun addPausedAtEndOfItemListener(listener: () -> Unit) {
        onPausedAtEndOfItemListeners.add(listener)
    }

    fun removePausedAtEndOfItemListener(listener: () -> Unit) {
        onPausedAtEndOfItemListeners.remove(listener)
    }

    /**
     * While ExoPlayer reports the audio HAL is playing via offload, the CPU doesn't need a
     * wake lock to keep playing, so drop to [C.WAKE_MODE_NONE]. Not while a duration sleep
     * timer is pending, though: its countdown runs on a Handler, whose clock stops while the
     * CPU sleeps. Only local media is overridden; remote schemes keep [C.WAKE_MODE_NETWORK]
     * for the wifi lock.
     */
    private fun applyOffloadAwareWakeMode() {
        if (!::playerA.isInitialized) return
        val baseMode = wakeModeFor(playerA.currentMediaItem)
        val desiredMode = if (
            lastSleepingForOffload &&
            baseMode == C.WAKE_MODE_LOCAL &&
            !_sleepTimerHold.value.keepCpuAwake
        ) {
            C.WAKE_MODE_NONE
        } else {
            baseMode
        }
        if (currentWakeMode == desiredMode) return
        try {
            playerA.setWakeMode(desiredMode)
            playerB?.setWakeMode(desiredMode)
            currentWakeMode = desiredMode
        } catch (e: Exception) {
            Timber.tag("DualPlayerEngine").w(e, "Failed to apply offload-aware wake mode")
        }
    }

    fun getNextTransitionTarget(currentMediaItem: MediaItem, repeatMode: Int): TransitionTarget? {
        val snapshot = ensureQueueSnapshot()
        if (snapshot.isEmpty()) return null

        val currentAbsoluteIndex = resolveCurrentAbsoluteIndex(currentMediaItem, snapshot)
        if (currentAbsoluteIndex == C.INDEX_UNSET) return null

        val playerNextIndex = if (::playerA.isInitialized) playerA.nextMediaItemIndex else C.INDEX_UNSET
        val targetIndex = resolveNextTransitionIndex(
            currentAbsoluteIndex = currentAbsoluteIndex,
            queueSize = snapshot.size,
            repeatMode = repeatMode,
            playerNextIndex = playerNextIndex,
        )
        if (targetIndex == C.INDEX_UNSET) return null

        val targetItem = snapshot.getOrNull(targetIndex) ?: return null
        return TransitionTarget(
            mediaItem = targetItem,
            absoluteIndex = targetIndex,
            queueSize = snapshot.size
        )
    }

    fun setAudioOutputMode(mode: AudioOutputMode) {
        val resolvedMode = when {
            mode == AudioOutputMode.PCM_FLOAT && !HiFiCapabilityChecker.isSupported() -> {
                Timber.tag("DualPlayerEngine")
                    .w("PCM float output requested but device does not support PCM_FLOAT; using system default")
                AudioOutputMode.SYSTEM_DEFAULT
            }
            mode == AudioOutputMode.BIT_PERFECT_USB && !AudioOutputMode.isBitPerfectUsbAvailable(
                pcmFloatSupported = HiFiCapabilityChecker.isSupported()
            ) -> {
                Timber.tag("DualPlayerEngine")
                    .w("Bit-perfect USB output needs Android 14 and PCM_FLOAT; using system default")
                AudioOutputMode.SYSTEM_DEFAULT
            }
            else -> mode
        }
        if (audioOutputMode == resolvedMode) return
        audioOutputMode = resolvedMode
        refreshProcessingBypassed()
        rebuildPlayersPreservingMasterState("Audio output mode set to ${resolvedMode.storageKey}")
    }

    fun setAudioVisualizerEnabled(enabled: Boolean) {
        if (audioVisualizerEnabled == enabled) return
        audioVisualizerEnabled = enabled
        rebuildPlayersPreservingMasterState(
            "Audio visualizer ${if (enabled) "enabled" else "disabled"}; audio offload " +
                if (enabled) "disabled for Visualizer capture" else "restored"
        )
    }

    suspend fun resolveCloudUri(uri: Uri): Uri = withContext(Dispatchers.IO) {
        val uriString = uri.toString()
        resolvePreferredCloudPlaybackValue(
            original = uri,
            resolveOffline = {
                try {
                    cloudOfflineRepository.resolveLocalUri(uriString)
                } catch (error: Exception) {
                    Timber.tag("DualPlayerEngine").w(error, "Offline copy lookup failed")
                    null
                }
            },
            resolveCachedRemote = { getFreshCachedUri(uriString) },
            resolveRemote = {
                when (uri.scheme) {
                    "jellyfin" -> resolveJellyfinUriAsync(uriString)
                    "navidrome" -> resolveNavidromeUriAsync(uriString)
                    else -> null
                }
            },
            onRemoteResolved = { resolved -> putCachedUri(uriString, resolved) }
        )
    }

    private suspend fun resolveJellyfinUriAsync(uriString: String): Uri? = withContext(Dispatchers.IO) {
        if (!jellyfinStreamProxy.ensureReady(5_000L)) return@withContext null
        jellyfinStreamProxy.warmUpStreamUrl(uriString)
        jellyfinStreamProxy.resolveJellyfinUri(uriString)?.let { Uri.parse(it) }
    }

    private suspend fun resolveNavidromeUriAsync(uriString: String): Uri? = withContext(Dispatchers.IO) {
        if (!navidromeStreamProxy.ensureReady(5_000L)) return@withContext null
        navidromeStreamProxy.warmUpStreamUrl(uriString)
        navidromeStreamProxy.resolveNavidromeUri(uriString)?.let { Uri.parse(it) }
    }

    suspend fun resolveMediaItem(mediaItem: MediaItem): MediaItem {
        val playerUri = mediaItem.localConfiguration?.uri ?: return mediaItem
        val originalContentUri = mediaItem.mediaMetadata.extras
            ?.getString(MediaItemBuilder.EXTERNAL_EXTRA_CONTENT_URI)
        val canonicalUriString = selectCanonicalCloudPlaybackUri(
            playerUri = playerUri.toString(),
            originalContentUri = originalContentUri,
        )
        if (!isCanonicalCloudPlaybackUri(canonicalUriString)) return mediaItem

        val canonicalUri = Uri.parse(canonicalUriString)
        // Warm the offline/proxy path, but keep the durable URI in the player's timeline. The
        // ResolvingDataSource selects the current offline copy or proxy again for every load, so
        // removing a download cannot strand a queued item on a stale file:// URI.
        resolveCloudUri(canonicalUri)
        return if (playerUri == canonicalUri) {
            mediaItem
        } else {
            mediaItem.buildUpon().setUri(canonicalUri).build()
        }
    }

    suspend fun prepareNext(target: TransitionTarget, startPositionMs: Long = 0L) {
        prepareNext(target.mediaItem, target.absoluteIndex, startPositionMs)
    }

    suspend fun prepareNext(mediaItem: MediaItem, startPositionMs: Long = 0L) {
        val preferredIndex = findMediaItemIndex(
            items = ensureQueueSnapshot(),
            mediaId = mediaItem.mediaId,
            preferAfterExclusive = resolveCurrentAbsoluteIndex(playerA.currentMediaItem ?: mediaItem, queueSnapshot)
        )
        prepareNext(mediaItem, preferredIndex, startPositionMs)
    }

    private suspend fun prepareNext(mediaItem: MediaItem, preferredAbsoluteIndex: Int, startPositionMs: Long = 0L) {
        try {
            val snapshot = ensureQueueSnapshot()
            val currentAbsoluteIndex = resolveCurrentAbsoluteIndex(playerA.currentMediaItem ?: mediaItem, snapshot)
            val targetIndex = when {
                preferredAbsoluteIndex in snapshot.indices &&
                    snapshot[preferredAbsoluteIndex].mediaId == mediaItem.mediaId -> preferredAbsoluteIndex
                else -> findMediaItemIndex(snapshot, mediaItem.mediaId, currentAbsoluteIndex)
            }
            val resolvedItem = resolveMediaItem(mediaItem)
            val auxiliaryPlayer = getOrCreateAuxiliaryPlayer()

            auxiliaryPlayer.stop()
            auxiliaryPlayer.clearMediaItems()

            if (targetIndex != C.INDEX_UNSET && snapshot.isNotEmpty()) {
                val count = snapshot.size
                val (start, end) = auxiliaryWindowBounds(targetIndex, count)
                val windowItems = ArrayList<MediaItem>(end - start)
                for (i in start until end) {
                    val item = snapshot[i]
                    windowItems.add(if (i == targetIndex) resolvedItem else item)
                }
                preparedWindowStartIndex = start
                auxiliaryPlayer.setMediaItems(windowItems, targetIndex - start, startPositionMs)
            } else {
                preparedWindowStartIndex = 0
                auxiliaryPlayer.setMediaItem(resolvedItem)
                auxiliaryPlayer.seekTo(startPositionMs)
            }

            auxiliaryPlayer.prepare()
            auxiliaryPlayer.volume = 0f
            auxiliaryPlayer.pause()
        } catch (e: Exception) {
            preparedWindowStartIndex = 0
            Timber.tag("TransitionDebug").e(e, "Failed to prepare next player")
        }
    }

    /**
     * Drops the prepared or running crossfade and goes back to the outgoing player, or finishes
     * the crossfade at once when the incoming player's queue was edited since it was presented:
     * only that player holds the edit.
     *
     * [keepPauseAtEnd] leaves the pause at the end of the song armed for a caller that prepares
     * the crossfade again right away. Clearing it for that gap lets ExoPlayer read into the next
     * song, and arming it again then flushes the audio.
     */
    fun cancelNext(keepPauseAtEnd: Boolean = false) {
        if (auxiliaryPlayerPresented && incomingQueueEdited) {
            finishTransitionNow()
            return
        }
        val shouldPublishMasterPlayer = auxiliaryPlayerPresented
        invalidateActiveTransition()
        preparedWindowStartIndex = 0
        playerB?.takeIf { it.mediaItemCount > 0 }?.let { auxiliaryPlayer ->
            try {
                auxiliaryPlayer.stop()
                auxiliaryPlayer.clearMediaItems()
            } catch (e: Exception) { }
        }
        if (::playerA.isInitialized) {
            playerA.volume = 1f
            if (shouldPublishMasterPlayer) {
                onPlayerSwappedListeners.forEach { it(playerA) }
            }
        }
        incomingTrackReplayGainVolume = null
        if (!keepPauseAtEnd) setPauseAtEndOfMediaItems(false)
    }

    /** Ends the running crossfade with the presented incoming player as the master. */
    private fun finishTransitionNow() {
        val incomingPlayer = playerB ?: return
        Timber.tag("TransitionDebug").d("Finishing the crossfade early to keep the edited queue.")
        promoteIncomingPlayer(outgoingPlayer = playerA, incomingPlayer = incomingPlayer)
        invalidateActiveTransition()
        notifyTransitionFinished()
    }

    fun performTransition(settings: TransitionSettings) {
        transitionJob?.cancel()
        val transitionRunId = transitionRunTracker.start()
        transitionRunning = true
        auxiliaryPlayerPresented = false
        transitionJob = scope.launch {
            try {
                performOverlapTransition(settings)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (transitionRunTracker.isCurrent(transitionRunId)) {
                    Timber.tag("TransitionDebug").e(e, "Error performing transition")
                    playerA.volume = 1f
                    setPauseAtEndOfMediaItems(false)
                    playerB?.stop()
                }
            } finally {
                if (transitionRunTracker.isCurrent(transitionRunId)) {
                    transitionJob = null
                    transitionRunning = false
                    auxiliaryPlayerPresented = false
                    stopTrackingIncomingQueue()
                    notifyTransitionFinished()
                }
            }
        }
    }

    private suspend fun performOverlapTransition(settings: TransitionSettings) {
        val auxiliaryPlayer = playerB
        if (auxiliaryPlayer == null || auxiliaryPlayer.mediaItemCount == 0) {
            playerA.volume = 1f
            setPauseAtEndOfMediaItems(false)
            return
        }

        if (auxiliaryPlayer.playbackState == Player.STATE_IDLE) auxiliaryPlayer.prepare()
        // READY can also mean that no audio track can be decoded. Do not fade into silence.
        if (!awaitPlayerReady(auxiliaryPlayer, 3000L)) {
            playerA.volume = 1f
            setPauseAtEndOfMediaItems(false)
            return
        }

        // The MediaSession shows the incoming player from here on, and its timeline *is* the
        // queue every edit acts on. It must hold the whole queue before that, never the window.
        val queue = ensureQueueSnapshot()
        if (!QueueWindowPolicy.spliceFullQueue(auxiliaryPlayer, preparedWindowStartIndex, queue)) {
            Timber.tag("DualPlayerEngine").w(
                "Skipping the crossfade: %d items prepared at %d are not a slice of the queue of %d",
                auxiliaryPlayer.mediaItemCount, preparedWindowStartIndex, queue.size
            )
            playerA.volume = 1f
            setPauseAtEndOfMediaItems(false)
            return
        }
        preparedWindowStartIndex = 0

        val outgoingPlayer = playerA
        val incomingPlayer = auxiliaryPlayer
        val outgoingSpeed = outgoingPlayer.playbackParameters.speed.takeIf { it.isFinite() && it > 0.1f } ?: 1f
        val outgoingRemainingMediaMs = if (outgoingPlayer.duration != C.TIME_UNSET && outgoingPlayer.duration > 0L) {
            (outgoingPlayer.duration - outgoingPlayer.currentPosition).coerceAtLeast(0L)
        } else {
            Long.MAX_VALUE
        }
        val maxWallDurationMs = if (outgoingRemainingMediaMs == Long.MAX_VALUE) {
            Long.MAX_VALUE
        } else {
            (outgoingRemainingMediaMs / outgoingSpeed).toLong().coerceAtLeast(1L)
        }

        val outgoingStartVolume = outgoingPlayer.volume.coerceIn(0f, 1f)
        incomingPlayer.repeatMode = outgoingPlayer.repeatMode
        incomingPlayer.shuffleModeEnabled = outgoingPlayer.shuffleModeEnabled
        incomingPlayer.playbackParameters = outgoingPlayer.playbackParameters
        incomingPlayer.volume = 0f
        // Playing on from the end of its song would start the next one on this player too.
        if (!endHold.isHeld && !outgoingPlayer.isPlaying &&
            outgoingPlayer.playbackState == Player.STATE_READY
        ) {
            outgoingPlayer.play()
        }
        incomingPlayer.playWhenReady = true
        incomingPlayer.play()

        outgoingPlayer.pauseAtEndOfMediaItems = true
        incomingPlayer.pauseAtEndOfMediaItems = false
        trackIncomingQueue(incomingPlayer)
        auxiliaryPlayerPresented = true
        onTransitionDisplayPlayerListeners.forEach { it(incomingPlayer) }

        val duration = settings.durationMs.toLong().coerceAtMost(maxWallDurationMs).coerceAtLeast(1L)
        val stepMs = 32L
        val startedAtMs = SystemClock.elapsedRealtime()

        while (true) {
            val elapsed = (SystemClock.elapsedRealtime() - startedAtMs).coerceAtMost(duration)
            val progress = (elapsed.toFloat() / duration).coerceIn(0f, 1f)
            val volIn = envelope(progress, settings.curveIn)
            val volOut = 1f - envelope(progress, settings.curveOut)
            val incomingTarget = incomingTrackReplayGainVolume ?: 1f
            incomingPlayer.volume = (volIn * incomingTarget).coerceIn(0f, 1f)
            outgoingPlayer.volume = (volOut * outgoingStartVolume).coerceIn(0f, 1f)

            if (elapsed >= duration) break
            delay(stepMs)
        }

        promoteIncomingPlayer(outgoingPlayer, incomingPlayer)
    }

    /** Makes the presented [incomingPlayer] the master and stops [outgoingPlayer]. */
    private fun promoteIncomingPlayer(outgoingPlayer: ExoPlayer, incomingPlayer: ExoPlayer) {
        stopTrackingIncomingQueue()
        endHold.clear()
        outgoingPlayer.volume = 0f
        incomingPlayer.volume = incomingTrackReplayGainVolume ?: 1f
        incomingTrackReplayGainVolume = null

        removeMasterPlayerListeners(outgoingPlayer)

        playerA = incomingPlayer
        playerB = outgoingPlayer
        auxiliaryPlayerPresented = false

        playerA.pauseAtEndOfMediaItems = false
        playerB?.pauseAtEndOfMediaItems = false
        addMasterPlayerListeners(playerA)

        // Edits made during the crossfade reached only this player.
        refreshQueueSnapshotFromMaster()

        if (playerA.playWhenReady) requestAudioFocus()

        onPlayerSwappedListeners.forEach { it(playerA) }
        _activeAudioSessionId.value = playerA.audioSessionId

        playerB?.pause()
        playerB?.stop()
        playerB?.clearMediaItems()

        setPauseAtEndOfMediaItems(false)
    }

    private fun ensureQueueSnapshot(): List<MediaItem> {
        if (queueSnapshot.size != playerA.mediaItemCount) refreshQueueSnapshotFromMaster()
        return queueSnapshot
    }

    private fun refreshQueueSnapshotFromMaster() {
        if (!::playerA.isInitialized) return
        val count = playerA.mediaItemCount
        val items = ArrayList<MediaItem>(count)
        for (i in 0 until count) {
            items.add(playerA.getMediaItemAt(i))
        }
        queueSnapshot = items
    }

    private fun resolveCurrentAbsoluteIndex(mediaItem: MediaItem, snapshot: List<MediaItem>): Int {
        if (snapshot.isEmpty()) return C.INDEX_UNSET

        val playerIndex = playerA.currentMediaItemIndex
        if (playerIndex in snapshot.indices && snapshot[playerIndex].mediaId == mediaItem.mediaId) {
            return playerIndex
        }

        return findMediaItemIndex(snapshot, mediaItem.mediaId, preferAfterExclusive = C.INDEX_UNSET)
    }

    private fun findMediaItemIndex(
        items: List<MediaItem>,
        mediaId: String,
        preferAfterExclusive: Int
    ): Int {
        var fallback = C.INDEX_UNSET
        for (i in items.indices) {
            if (items[i].mediaId == mediaId) {
                if (preferAfterExclusive != C.INDEX_UNSET && i > preferAfterExclusive) return i
                if (fallback == C.INDEX_UNSET) fallback = i
            }
        }
        return fallback
    }

    private fun auxiliaryWindowBounds(targetIndex: Int, count: Int): Pair<Int, Int> =
        QueueWindowPolicy.windowBounds(targetIndex, count)

    private suspend fun awaitPlayerReady(player: ExoPlayer, timeoutMs: Long): Boolean {
        if (player.playbackState == Player.STATE_READY) {
            return !AudioDecoderPolicy.hasUnsupportedAudio(player.currentTracks)
        }
        return kotlinx.coroutines.withTimeoutOrNull(timeoutMs) {
            suspendCancellableCoroutine { cont ->
                val listener = object : Player.Listener {
                    override fun onPlaybackStateChanged(playbackState: Int) {
                        if (playbackState != Player.STATE_BUFFERING) {
                            player.removeListener(this)
                            if (cont.isActive) cont.resume(
                                playbackState == Player.STATE_READY &&
                                    !AudioDecoderPolicy.hasUnsupportedAudio(player.currentTracks)
                            )
                        }
                    }
                }
                player.addListener(listener)
                cont.invokeOnCancellation { player.removeListener(listener) }
            }
        } ?: false
    }

    fun release() {
        invalidateActiveTransition()
        unregisterBluetoothOffloadMonitor()
        preResolutionJob?.cancel()
        delayedTransientPauseJob?.cancel()
        focusFadeJob?.cancel()
        focusFadeJob = null
        isDucked = false
        duckedFromVolume = 1f
        duckedMediaId = null
        focusFadeTargetVolume = 1f
        focusFadeTargetMediaId = null
        isFocusLossPause = false
        pausedByCall = false
        lastFocusVolumeWriteAtMs = 0L
        incomingTrackReplayGainVolume = null
        cancelAudioOffloadFallback()
        visualizerTap.release()
        scope.coroutineContext[Job]?.cancel()
        abandonAudioFocus()
        if (::playerA.isInitialized) {
            removeMasterPlayerListeners(playerA)
            onPlayerAboutToBeReleasedListener?.invoke(playerA)
            playerA.release()
        }
        playerB?.release()
        playerB = null
        isReleased = true
    }
}
