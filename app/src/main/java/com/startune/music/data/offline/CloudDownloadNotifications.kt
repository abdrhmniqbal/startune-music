package com.startune.music.data.offline

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.annotation.StringRes
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.work.WorkManager
import com.startune.music.R
import java.util.UUID

internal object CloudDownloadNotifications {
    const val PROGRESS_CHANNEL_ID = "cloud_download_progress"
    private const val RESULTS_CHANNEL_ID = "cloud_download_results"
    const val PROGRESS_ID = 0x555F
    private const val SUCCESS_ID = 0x5560
    private const val FAILURE_ID = 0x5561

    fun buildProgress(
        context: Context,
        workId: UUID,
        trackTitle: String,
        progressPercent: Int?
    ): Notification {
        ensureChannels(context)
        val displayTitle = trackTitle.ifBlank { context.getString(R.string.unknown_song_title) }
        val determinate = progressPercent != null && progressPercent in 0..100
        val contentText = if (determinate) {
            context.getString(R.string.cloud_download_notification_progress, displayTitle, progressPercent)
        } else {
            displayTitle
        }
        val cancelIntent = WorkManager.getInstance(context).createCancelPendingIntent(workId)
        return NotificationCompat.Builder(context, PROGRESS_CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher_monochrome)
            .setContentTitle(context.getString(R.string.cloud_download_notification_title))
            .setContentText(contentText)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setProgress(
                if (determinate) 100 else 0,
                progressPercent ?: 0,
                !determinate
            )
            .addAction(0, context.getString(R.string.cancel), cancelIntent)
            .build()
    }

    fun showProgress(
        context: Context,
        workId: UUID,
        trackTitle: String,
        progressPercent: Int?
    ) {
        if (!canPost(context)) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val notification = buildProgress(context, workId, trackTitle, progressPercent)
        runCatching { manager.notify(PROGRESS_ID, notification) }
    }

    fun cancelProgress(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        runCatching { manager.cancel(PROGRESS_ID) }
    }

    fun show(context: Context, trackTitle: String, @StringRes result: Int, failed: Boolean = false) {
        if (!canPost(context)) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        ensureChannels(context)
        val notification = NotificationCompat.Builder(context, RESULTS_CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher_monochrome)
            .setContentTitle(context.getString(result))
            .setContentText(trackTitle.ifBlank { context.getString(R.string.unknown_song_title) })
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setOnlyAlertOnce(true)
            .setAutoCancel(true)
            .build()
        runCatching { manager.notify(if (failed) FAILURE_ID else SUCCESS_ID, notification) }
    }

    private fun canPost(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) return false
        val manager = context.getSystemService(NotificationManager::class.java) ?: return false
        return manager.areNotificationsEnabled()
    }

    private fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(PROGRESS_CHANNEL_ID) == null) {
            manager.createNotificationChannel(
                NotificationChannel(
                    PROGRESS_CHANNEL_ID,
                    context.getString(R.string.cloud_download_progress_channel),
                    NotificationManager.IMPORTANCE_LOW
                )
            )
        }
        if (manager.getNotificationChannel(RESULTS_CHANNEL_ID) == null) {
            manager.createNotificationChannel(
                NotificationChannel(
                    RESULTS_CHANNEL_ID,
                    context.getString(R.string.cloud_download_results_channel),
                    NotificationManager.IMPORTANCE_LOW
                )
            )
        }
    }
}
