package com.startune.music.data.service.player

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.util.UnstableApi
import com.startune.music.data.media.TrackBpmRepository
import com.startune.music.data.model.TransitionMode
import com.startune.music.data.model.TransitionResolution
import com.startune.music.data.model.TransitionSource
import com.startune.music.data.preferences.UserPreferencesRepository
import com.startune.music.data.repository.TransitionRepository
import com.startune.music.utils.MediaItemBuilder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.roundToLong

private data class TransitionSettingsSnapshot(
    val resolution: TransitionResolution,
    val isCrossfadeEnabled: Boolean,
    val isSmartEnabled: Boolean,
)

/**
 * Computes the adaptive poll delay (wall-clock ms) until the next transition check,
 * accounting for the current [playbackSpeed] so fast playback does not oversleep past
 * [remainingMediaMs].
 */
internal fun computeTransitionPollDelayMs(
    remainingMediaMs: Long,
    playbackSpeed: Float,
): Long {
    if (remainingMediaMs <= 0L) return 1L
    val safeSpeed = playbackSpeed.takeIf { it.isFinite() && it > 0.1f } ?: 1f
    val wallRemainingMs = (remainingMediaMs / safeSpeed).roundToLong().coerceAtLeast(1L)
    val step = when {
        wallRemainingMs > 5_000L -> 1_000L
        wallRemainingMs > 1_000L -> 250L
        else -> 50L
    }
    return step.coerceAtMost(wallRemainingMs).coerceAtLeast(1L)
}

/**
 * Whether a crossfade dropped by a queue edit can still be prepared again before the song ends:
 * scheduling waits a moment and the next song then loads from scratch. An unknown duration
 * leaves the time.
 */
internal fun hasTimeToRescheduleTransition(durationMs: Long, positionMs: Long, speed: Float): Boolean {
    if (durationMs == C.TIME_UNSET || durationMs <= 0L) return true
    return (durationMs - positionMs) / speed.coerceAtLeast(0.1f) >= MIN_RESCHEDULE_TIME_MS
}

private const val MIN_RESCHEDULE_TIME_MS = 2_000L

/**
 * Orchestrates song transitions by observing the player state and
 * commanding the DualPlayerEngine.
 */
@OptIn(UnstableApi::class)
@Singleton
class TransitionController @Inject constructor(
    private val engine: DualPlayerEngine,
    private val transitionRepository: TransitionRepository,
    private val userPreferencesRepository: UserPreferencesRepository,
    private val trackBpmRepository: TrackBpmRepository,
) {
    private var scope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private var transitionListener: Player.Listener? = null
    private var transitionSchedulerJob: Job? = null
    private var postSwapScheduleJob: Job? = null
    private var currentObservedPlayer: Player? = null
    private var needsDurationReschedule = false

    /** Player and song [transitionSchedulerJob] was started for. */
    private var scheduledPlayer: Player? = null
    private var scheduledMediaId: String? = null

    /** Counts schedules, so a cancelled one cannot release the pause its successor relies on. */
    private var scheduleGeneration = 0L

    private val swapListener: (Player) -> Unit = { newPlayer ->
        Timber.tag("TransitionDebug").d("Controller detected player swap. Moving listener.")
        transitionListener?.let { listener ->
            currentObservedPlayer?.removeListener(listener)
            currentObservedPlayer = newPlayer
            newPlayer.addListener(listener)

            if (newPlayer.isPlaying) {
                val item = newPlayer.currentMediaItem
                if (item != null) {
                    postSwapScheduleJob?.cancel()
                    postSwapScheduleJob = scope.launch {
                        delay(1_000L)
                        if (currentObservedPlayer === newPlayer &&
                            newPlayer.currentMediaItem?.mediaId == item.mediaId
                        ) {
                            scheduleTransitionFor(item)
                        }
                    }
                }
            }
        }
    }

    /**
     * Attaches the controller to the player engine to start listening for state changes.
     */
    fun initialize() {
        if (transitionListener != null) return

        Timber.tag("TransitionDebug").d("Initializing TransitionController...")

        if (scope.coroutineContext[Job]?.isActive != true) {
            scope = CoroutineScope(Dispatchers.Main + SupervisorJob())
        }

        transitionListener = object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                Timber.tag("TransitionDebug").d("onMediaItemTransition: %s (reason=%d)", mediaItem?.mediaId, reason)
                postSwapScheduleJob?.cancel()
                engine.setPauseAtEndOfMediaItems(shouldPause = false)

                mediaItem?.let { scheduleTransitionFor(it) }
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (!isPlaying) {
                    if (!engine.isTransitionRunning()) {
                        transitionSchedulerJob?.cancel()
                        // Also ends the hold of a song that reached its end before the crossfade
                        // could start; the job may not have got far enough to release it.
                        engine.setPauseAtEndOfMediaItems(shouldPause = false)
                    }
                    return
                }
                val job = transitionSchedulerJob
                if (job == null || job.isCompleted || needsDurationReschedule ||
                    scheduledPlayer !== engine.masterPlayer
                ) {
                    needsDurationReschedule = false
                    Timber.tag("TransitionDebug").d("Playback resumed. Checking if transition needs scheduling.")
                    engine.masterPlayer.currentMediaItem?.let { scheduleTransitionFor(it) }
                }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY && needsDurationReschedule) {
                    val player = engine.masterPlayer
                    val duration = player.duration
                    if (duration != C.TIME_UNSET && duration > 0) {
                        needsDurationReschedule = false
                        Timber.tag("TransitionDebug").d("Player became ready with valid duration (%d). Rescheduling transition.", duration)
                        player.currentMediaItem?.let { scheduleTransitionFor(it) }
                    }
                }
            }

            override fun onTimelineChanged(timeline: Timeline, reason: Int) {
                if (reason == Player.TIMELINE_CHANGE_REASON_PLAYLIST_CHANGED) {
                    Timber.tag("TransitionDebug").d("Timeline changed (reason=%d). Cancelling pending transition.", reason)
                    postSwapScheduleJob?.cancel()
                    transitionSchedulerJob?.cancel()

                    val player = engine.masterPlayer
                    val currentItem = player.currentMediaItem
                    val sameSong = currentItem != null &&
                        scheduledPlayer === player &&
                        scheduledMediaId == currentItem.mediaId
                    val hasTime = hasTimeToRescheduleTransition(
                        durationMs = player.duration,
                        positionMs = player.currentPosition,
                        speed = player.playbackParameters.speed
                    )
                    engine.cancelNext(keepPauseAtEnd = sameSong && hasTime)
                    if (sameSong && !hasTime) {
                        Timber.tag("TransitionDebug").d("Too close to the end to crossfade after the queue edit.")
                        return
                    }
                    currentItem?.let { scheduleTransitionFor(it, keepPauseAtEnd = sameSong) }
                } else if (needsDurationReschedule) {
                    val duration = engine.masterPlayer.duration
                    if (duration != C.TIME_UNSET && duration > 0) {
                        needsDurationReschedule = false
                        Timber.tag("TransitionDebug").d("Timeline updated with valid duration (%d). Rescheduling transition.", duration)
                        engine.masterPlayer.currentMediaItem?.let { scheduleTransitionFor(it) }
                    }
                }
            }

            override fun onRepeatModeChanged(repeatMode: Int) {
                Timber.tag("TransitionDebug").d("Repeat mode changed to %d. Rescheduling transition.", repeatMode)
                postSwapScheduleJob?.cancel()
                transitionSchedulerJob?.cancel()
                engine.cancelNext()
                engine.masterPlayer.currentMediaItem?.let { scheduleTransitionFor(it) }
            }
        }

        currentObservedPlayer = engine.masterPlayer
        currentObservedPlayer?.addListener(transitionListener!!)
        engine.addPlayerSwapListener(swapListener)

        // A sleep timer that stops at the end of the track must not crossfade into the next
        // one; once it clears, the current track gets its transition back. A crossfade that
        // is already running is left alone: the swap reschedules for the incoming track.
        scope.launch {
            engine.sleepTimerHold
                .map { it.suppressCrossfade }
                .distinctUntilChanged()
                .drop(1)
                .collect {
                    if (engine.isTransitionRunning()) return@collect
                    engine.masterPlayer.currentMediaItem?.let { scheduleTransitionFor(it) }
                }
        }
    }

    /** [keepPauseAtEnd]: see [DualPlayerEngine.cancelNext]. */
    private fun scheduleTransitionFor(currentMediaItem: MediaItem, keepPauseAtEnd: Boolean = false) {
        postSwapScheduleJob?.cancel()
        transitionSchedulerJob?.cancel()
        needsDurationReschedule = false
        scheduledPlayer = engine.masterPlayer
        scheduledMediaId = currentMediaItem.mediaId
        scheduleGeneration += 1
        val generation = scheduleGeneration
        if (!keepPauseAtEnd) engine.setPauseAtEndOfMediaItems(shouldPause = false)

        if (engine.sleepTimerHold.value.suppressCrossfade) {
            Timber.tag("TransitionDebug").d("Sleep timer holds playback at track end. No transition.")
            if (!engine.isTransitionRunning()) engine.cancelNext()
            return
        }

        transitionSchedulerJob = scope.launch {
            if (engine.isTransitionRunning()) {
                Timber.tag("TransitionDebug").d("Cancelling active transition to schedule next...")
                engine.cancelNext()
            }

            delay(1500)

            val player = engine.masterPlayer
            val repeatMode = player.repeatMode
            val transitionTarget = engine.getNextTransitionTarget(currentMediaItem, repeatMode)

            if (transitionTarget == null) {
                Timber.tag("TransitionDebug").d(
                    "No next track (currentIndex=%d, count=%d, repeatMode=%d). No transition.",
                    player.currentMediaItemIndex,
                    player.mediaItemCount,
                    repeatMode,
                )
                engine.cancelNext()
                return@launch
            }

            val nextMediaItem = transitionTarget.mediaItem

            val playlistId = MediaItemBuilder.playlistIdOf(currentMediaItem)
            val fromTrackId = currentMediaItem.mediaId
            val toTrackId = nextMediaItem.mediaId

            Timber.tag("TransitionDebug").d("Resolving settings for playlistId=%s, %s -> %s", playlistId, fromTrackId, toTrackId)

            val isCrossfadeEnabledFlow = userPreferencesRepository.isCrossfadeEnabledFlow

            val settingsFlow = if (playlistId != null) {
                transitionRepository.resolveTransitionSettings(playlistId, fromTrackId, toTrackId)
            } else {
                Timber.tag("TransitionDebug").d("Missing playlistId. Using global settings.")
                transitionRepository.getGlobalSettings().map {
                    TransitionResolution(
                        settings = it,
                        source = TransitionSource.GLOBAL_DEFAULT
                    )
                }
            }

            combine(
                settingsFlow,
                isCrossfadeEnabledFlow,
                userPreferencesRepository.smartCrossfadeEnabledFlow,
            ) { resolution, isEnabled, isSmartEnabled ->
                TransitionSettingsSnapshot(
                    resolution = resolution,
                    isCrossfadeEnabled = isEnabled,
                    isSmartEnabled = isSmartEnabled,
                )
            }.distinctUntilChanged()
            .collectLatest { snapshot ->
                needsDurationReschedule = false
                val resolution = snapshot.resolution
                val isEnabled = snapshot.isCrossfadeEnabled

                val settings = resolution.settings
                Timber.tag("TransitionDebug").d(
                    "Settings resolved: Mode=%s, Duration=%dms, GlobalEnabled=%s, Source=%s",
                    settings.mode, settings.durationMs, isEnabled, resolution.source
                )

                // The global toggle is a master kill-switch, deliberately checked before the
                // resolution source: a playlist or per-track rule picks which settings win, not
                // whether crossfade runs at all.
                if (!isEnabled) {
                    Timber.tag("TransitionDebug").d(
                        "Crossfade globally disabled (source=%s). Using default gap.",
                        resolution.source
                    )
                    engine.cancelNext()
                    engine.setPauseAtEndOfMediaItems(shouldPause = false)
                    return@collectLatest
                }

                if (settings.mode == TransitionMode.NONE || settings.durationMs <= 0) {
                    Timber.tag("TransitionDebug").d("Transition disabled or zero duration.")
                    engine.cancelNext()
                    engine.setPauseAtEndOfMediaItems(shouldPause = false)
                    return@collectLatest
                }

                // Smart crossfade: tag-embedded tempo for both sides of the transition
                // (cached in-memory after the first read — never decodes audio).
                // A user-authored per-pair rule (PLAYLIST_SPECIFIC) is explicit intent and
                // is never overridden by the automatic tempo logic.
                val smartApplies = snapshot.isSmartEnabled &&
                    resolution.source != TransitionSource.PLAYLIST_SPECIFIC
                val outgoingBpm = if (smartApplies) trackBpmRepository.bpmFor(currentMediaItem) else null
                val incomingBpm = if (smartApplies) trackBpmRepository.bpmFor(nextMediaItem) else null

                Timber.tag("TransitionDebug").d("Preparing next track for overlap: %s", nextMediaItem.mediaId)
                engine.prepareNext(transitionTarget)

                var duration = player.duration
                var durationWaitAttempts = 0
                while ((duration == C.TIME_UNSET || duration <= 0) && isActive) {
                    if (++durationWaitAttempts > 10) {
                        Timber.tag("TransitionDebug").w("Timed out waiting for duration (%d). Pausing transition scheduling until duration becomes available.", duration)
                        engine.cancelNext()
                        needsDurationReschedule = true
                        return@collectLatest
                    }
                    delay(500)
                    duration = player.duration
                    Timber.tag("TransitionDebug").v("Waiting for duration... (%d)", duration)
                }

                needsDurationReschedule = false
                if (!isActive) return@collectLatest

                val minFade = 500L
                val guardWindow = 150L

                if (duration < minFade + guardWindow) {
                    Timber.tag("TransitionDebug").w("Track too short for crossfade (duration=%d).", duration)
                    engine.cancelNext()
                    engine.setPauseAtEndOfMediaItems(false)
                    return@collectLatest
                }

                val smartPlan = if (smartApplies) {
                    SmartCrossfadePlanner.plan(
                        base = settings,
                        trackDurationMs = duration,
                        outgoingBpm = outgoingBpm,
                        incomingBpm = incomingBpm,
                        minFadeMs = minFade,
                        guardWindowMs = guardWindow,
                    )
                } else {
                    null
                }

                val speed = player.playbackParameters.speed.takeIf { it.isFinite() && it > 0.1f } ?: 1f
                val maxFadeDuration = (duration - guardWindow).coerceAtLeast(minFade)
                val effectiveSettings = smartPlan?.settings ?: settings
                val baseMediaDuration = (effectiveSettings.durationMs * speed).roundToLong()
                val effectiveMediaDuration = baseMediaDuration
                    .coerceAtLeast(minFade)
                    .coerceAtMost(maxFadeDuration)

                val transitionPoint = smartPlan?.transitionPointMs ?: (duration - effectiveMediaDuration)

                Timber.tag("TransitionDebug").d(
                    "Scheduled %s at %d ms (SongDur: %d). Media fade: %d ms (speed=%.2fx, smart=%s)",
                    effectiveSettings.mode, transitionPoint, duration, effectiveMediaDuration,
                    speed, smartPlan?.compatibility
                )

                engine.setPauseAtEndOfMediaItems(shouldPause = true)
                Timber.tag("TransitionDebug").d("Enabled pauseAtEndOfMediaItems to prevent auto-skip.")

                if (!player.isPlaying) {
                    // Stop polling while paused; onIsPlayingChanged(true) reschedules on resume.
                    return@collectLatest
                }

                if (transitionPoint <= player.currentPosition) {
                    val remaining = (duration - player.currentPosition).coerceAtLeast(0L)
                    if (remaining > 0L) {
                        val adjustedWallDuration = ((remaining / speed).roundToLong())
                            .coerceAtMost(effectiveSettings.durationMs.toLong())
                            .coerceAtLeast(1L)
                        Timber.tag("TransitionDebug").w("Already past transition point! Triggering immediately.")
                        engine.performTransition(effectiveSettings.copy(durationMs = adjustedWallDuration.toInt()))
                    } else {
                        Timber.tag("TransitionDebug").w("Too close to end (%d ms left). Skipping to avoid glitch.", remaining)
                        engine.cancelNext()
                        engine.setPauseAtEndOfMediaItems(shouldPause = false)
                    }
                    return@collectLatest
                }

                while (player.currentPosition < transitionPoint && isActive) {
                    if (!player.isPlaying) {
                        return@collectLatest
                    }
                    val remaining = transitionPoint - player.currentPosition
                    val currentSpeed = player.playbackParameters.speed
                    val sleep = computeTransitionPollDelayMs(remaining, currentSpeed)
                    if (remaining < 2000 && remaining % 500 < 50) {
                        Timber.tag("TransitionDebug").v("Countdown: %d ms to transition", remaining)
                    }
                    delay(sleep)
                }

                if (isActive) {
                    val remaining = (duration - player.currentPosition).coerceAtLeast(0L)
                    if (remaining > 0L) {
                        val currentSpeed = player.playbackParameters.speed.takeIf { it.isFinite() && it > 0.1f } ?: 1f
                        val adjustedWallDuration = ((remaining / currentSpeed).roundToLong())
                            .coerceAtMost(effectiveSettings.durationMs.toLong())
                            .coerceAtLeast(1L)
                        Timber.tag("TransitionDebug").d("FIRING TRANSITION NOW!")
                        engine.performTransition(effectiveSettings.copy(durationMs = adjustedWallDuration.toInt()))
                    } else {
                        Timber.tag("TransitionDebug").w("Too close to end (%d ms left). Skipping to avoid glitch.", remaining)
                        engine.cancelNext()
                        engine.setPauseAtEndOfMediaItems(shouldPause = false)
                    }
                } else {
                    Timber.tag("TransitionDebug").d("Job cancelled before firing.")
                    if (generation == scheduleGeneration) {
                        engine.setPauseAtEndOfMediaItems(shouldPause = false)
                    }
                }
            }
        }
    }

    /**
     * Cleans up resources and listeners.
     */
    fun release() {
        Timber.tag("TransitionDebug").d("Releasing controller.")
        postSwapScheduleJob?.cancel()
        transitionSchedulerJob?.cancel()
        engine.removePlayerSwapListener(swapListener)
        transitionListener?.let { currentObservedPlayer?.removeListener(it) }
        transitionListener = null
        currentObservedPlayer = null
        scheduledPlayer = null
        scope.cancel()
    }
}
