package com.startune.music.data.service

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionToken
import timber.log.Timber

/**
 * What asked [MusicService] to start playing on its own. Only the automation trigger is
 * ported so far; upstream also has Bluetooth auto play and a Quick Settings tile trigger,
 * which Startune does not have yet, so they are not carried as dead code.
 */
enum class AutoPlayTrigger(val action: String) {
    /**
     * A command from an automation app; the extras carry an
     * [com.startune.music.data.automation.AutomationCommand].
     */
    AUTOMATION("com.startune.music.ACTION_AUTOMATION_COMMAND");

    companion object {
        fun fromAction(action: String?): AutoPlayTrigger? = entries.firstOrNull { it.action == action }
    }
}

internal object AutoPlayPolicy {

    /**
     * Whether [AutoPlayStarter]'s bound-only [MediaController] should stay connected. Keeps the
     * binding alive while playback is requested or still audibly active, and drops it once ended
     * or idle.
     */
    fun shouldKeepAutoPlayControllerBound(
        playWhenReady: Boolean,
        isPlaying: Boolean,
        playbackState: Int,
    ): Boolean = (playWhenReady || isPlaying) &&
        playbackState != Player.STATE_ENDED &&
        playbackState != Player.STATE_IDLE
}

/**
 * Starts an auto play in [MusicService] from the background (automation apps).
 *
 * Android 12 and later let a background app start a foreground service only under an exemption,
 * and Android 15 and later refuse audio focus to a background app that runs none, so the service
 * has to be foreground before it plays. When the start is refused anyway (an OEM policy, a
 * lapsed allowlist), a [MediaController] binds to the session instead, which is always allowed,
 * and asks it to auto play through a custom command. That path cannot hold a foreground service,
 * so on Android 15 and later the playback may be denied audio focus; the controller stays
 * connected while music plays, since a bound-only service lives only as long as its binding.
 */
internal object AutoPlayStarter {
    private const val TAG = "AutoPlay"

    /**
     * Grace period before releasing a bound-only controller once playback reports stopped, so a
     * pause fade completes and any in-flight PlayerInfo snapshot after `sendCustomCommand`
     * arrives before unbinding. Upstream derives this from its pause fade limit; Startune has
     * no such constant, so a fixed grace covers its short fade.
     */
    private const val CONTROLLER_RELEASE_GRACE_MS = 1_250L

    /** [args] reach the service as the start intent's extras or the custom command's arguments. */
    fun start(context: Context, trigger: AutoPlayTrigger, args: Bundle = Bundle.EMPTY) {
        val appContext = context.applicationContext
        val intent = Intent(appContext, MusicService::class.java)
            .setAction(trigger.action)
            .putExtras(args)
            .putExtra(MusicService.EXTRA_FORCE_FOREGROUND_ON_START, true)
        // Promoted in onCreate on a cold start, before Hilt and the session can eat the deadline.
        MusicService.markPendingTemporaryForegroundStart()
        try {
            ContextCompat.startForegroundService(appContext, intent)
        } catch (refused: IllegalStateException) {
            // ForegroundServiceStartNotAllowedException is an IllegalStateException.
            MusicService.unmarkPendingTemporaryForegroundStart()
            Timber.tag(TAG).w(refused, "Foreground start refused for %s; asking the session", trigger)
            startThroughSession(appContext, trigger, args)
        }
    }

    private fun startThroughSession(context: Context, trigger: AutoPlayTrigger, args: Bundle) {
        val token = SessionToken(context, ComponentName(context, MusicService::class.java))
        val controllerFuture = MediaController.Builder(context, token)
            .setApplicationLooper(Looper.getMainLooper())
            .buildAsync()
        val mainExecutor = ContextCompat.getMainExecutor(context)
        controllerFuture.addListener({
            val controller = runCatching { controllerFuture.get() }.getOrElse { error ->
                Timber.tag(TAG).w(error, "Could not connect to the session for %s", trigger)
                return@addListener
            }
            val result = controller.sendCustomCommand(SessionCommand(trigger.action, Bundle.EMPTY), args)
            result.addListener({ holdWhilePlaying(controller) }, mainExecutor)
        }, mainExecutor)
    }

    /** Keeps [controller], and so the bound service, alive until the music stops. */
    private fun holdWhilePlaying(controller: MediaController) {
        val mainHandler = Handler(Looper.getMainLooper())
        var releaseRunnable: Runnable? = null

        fun cancelPendingRelease() {
            releaseRunnable?.let(mainHandler::removeCallbacks)
            releaseRunnable = null
        }

        fun scheduleReleaseIfStopped(player: Player) {
            if (AutoPlayPolicy.shouldKeepAutoPlayControllerBound(
                    playWhenReady = player.playWhenReady,
                    isPlaying = player.isPlaying,
                    playbackState = player.playbackState
                )
            ) {
                cancelPendingRelease()
                return
            }
            if (releaseRunnable != null) return
            val runnable = Runnable {
                releaseRunnable = null
                if (!AutoPlayPolicy.shouldKeepAutoPlayControllerBound(
                        playWhenReady = controller.playWhenReady,
                        isPlaying = controller.isPlaying,
                        playbackState = controller.playbackState
                    )
                ) {
                    controller.release()
                }
            }
            releaseRunnable = runnable
            mainHandler.postDelayed(runnable, CONTROLLER_RELEASE_GRACE_MS)
        }

        controller.addListener(object : Player.Listener {
            override fun onEvents(player: Player, events: Player.Events) {
                scheduleReleaseIfStopped(player)
            }
        })
        scheduleReleaseIfStopped(controller)
    }
}
