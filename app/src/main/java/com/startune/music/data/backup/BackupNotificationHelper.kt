package com.startune.music.data.backup

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.startune.music.R
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Posts progress, completion, and failure notifications for both automatic
 * and manual backup/restore operations. Uses a determinate progress bar when
 * step counts are known and falls back to an indeterminate progress bar when
 * they are not.
 */
@Singleton
class BackupNotificationHelper @Inject constructor(
    @ApplicationContext private val context: Context
) {
    fun buildProgressNotification(
        title: String,
        detail: String,
        step: Int = 0,
        totalSteps: Int = 0
    ): Notification {
        ensureChannel()
        val determinate = totalSteps > 0 && step in 1..totalSteps
        val contentText = if (determinate) {
            context.getString(R.string.backup_notification_step_format, step, totalSteps, detail)
        } else {
            detail
        }
        return NotificationCompat.Builder(context, AutoBackupManager.AUTO_BACKUP_CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher_monochrome)
            .setContentTitle(title)
            .setContentText(contentText)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setProgress(
                if (determinate) totalSteps else 0,
                if (determinate) step else 0,
                !determinate
            )
            .build()
    }

    fun showProgress(
        notificationId: Int,
        title: String,
        detail: String,
        step: Int = 0,
        totalSteps: Int = 0
    ) {
        if (!canPostNotifications()) return
        val notification = buildProgressNotification(title, detail, step, totalSteps)
        try {
            NotificationManagerCompat.from(context).notify(notificationId, notification)
        } catch (_: SecurityException) {
            // Permission revoked between check and notify.
        }
    }

    fun showResult(
        notificationId: Int,
        title: String,
        detail: String
    ) {
        if (!canPostNotifications()) return
        ensureChannel()
        val notification = NotificationCompat.Builder(context, AutoBackupManager.AUTO_BACKUP_CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher_monochrome)
            .setContentTitle(title)
            .setContentText(detail)
            .setOngoing(false)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(notificationId, notification)
        } catch (_: SecurityException) {
            // Permission revoked between check and notify.
        }
    }

    fun cancel(notificationId: Int) {
        runCatching {
            NotificationManagerCompat.from(context).cancel(notificationId)
        }
    }

    private fun canPostNotifications(): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return false
        }
        return NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(AutoBackupManager.AUTO_BACKUP_CHANNEL_ID) == null) {
            manager.createNotificationChannel(
                NotificationChannel(
                    AutoBackupManager.AUTO_BACKUP_CHANNEL_ID,
                    context.getString(R.string.auto_backup_section),
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = context.getString(R.string.auto_backup_notifications_subtitle)
                }
            )
        }
    }

    companion object {
        const val AUTO_BACKUP_NOTIFICATION_ID = 4201
        const val MANUAL_BACKUP_NOTIFICATION_ID = 4202
    }
}
