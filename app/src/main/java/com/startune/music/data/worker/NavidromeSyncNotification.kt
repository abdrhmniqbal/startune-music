package com.startune.music.data.worker

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import androidx.core.app.NotificationCompat
import androidx.work.WorkManager
import com.startune.music.R
import java.util.UUID

/** Foreground notification for a Navidrome account sync. */
internal object NavidromeSyncNotification {
    private const val CHANNEL_ID = "navidrome_sync_progress"
    const val NOTIFICATION_ID = 0x5570

    fun build(
        context: Context,
        workId: UUID,
        accountName: String,
        progressPercent: Int?,
        message: String?
    ): Notification {
        ensureChannel(context)
        val determinate = progressPercent != null && progressPercent in 0..100
        val cancelIntent = WorkManager.getInstance(context).createCancelPendingIntent(workId)
        return NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher_monochrome)
            .setContentTitle(context.getString(R.string.navidrome_sync_notification_title))
            .setContentText(message?.takeIf { it.isNotBlank() } ?: accountName)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setProgress(100, progressPercent ?: 0, !determinate)
            .addAction(0, context.getString(R.string.cancel), cancelIntent)
            .build()
    }

    fun showProgress(
        context: Context,
        workId: UUID,
        accountName: String,
        progressPercent: Int?,
        message: String?
    ) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        runCatching {
            manager.notify(
                NOTIFICATION_ID,
                build(context, workId, accountName, progressPercent, message)
            )
        }
    }

    private fun ensureChannel(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) == null) {
            manager.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    context.getString(R.string.navidrome_sync_notification_channel),
                    NotificationManager.IMPORTANCE_LOW
                )
            )
        }
    }
}
