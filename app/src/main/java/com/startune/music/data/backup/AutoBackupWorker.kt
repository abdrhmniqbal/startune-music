package com.startune.music.data.backup

import android.content.Context
import android.content.pm.ServiceInfo
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import com.startune.music.R
import com.startune.music.data.preferences.UserPreferencesRepository
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.flow.first

/**
 * Runs the auto-backup check in the background on the configured interval.
 * Promotes to foreground when a backup is due and notifications are enabled
 * so the OS does not interrupt backup creation mid-write.
 */
@HiltWorker
class AutoBackupWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted workerParams: WorkerParameters,
    private val autoBackupManager: AutoBackupManager,
    private val userPreferencesRepository: UserPreferencesRepository,
    private val backupNotificationHelper: BackupNotificationHelper
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val enabled = userPreferencesRepository.autoBackupEnabledFlow.first()
        if (!enabled) return Result.success()

        val intervalHours = userPreferencesRepository.autoBackupIntervalHoursFlow.first()
        val lastRunMs = userPreferencesRepository.autoBackupLastRunMsFlow.first()
        val now = System.currentTimeMillis()
        if (now - lastRunMs < intervalHours * 3_600_000L) return Result.success()

        val notificationsEnabled =
            userPreferencesRepository.autoBackupNotificationsEnabledFlow.first()
        if (notificationsEnabled) {
            runCatching {
                val notification = backupNotificationHelper.buildProgressNotification(
                    title = applicationContext.getString(R.string.auto_backup_notification_title),
                    detail = applicationContext.getString(R.string.auto_backup_notification_text)
                )
                setForeground(
                    ForegroundInfo(
                        BackupNotificationHelper.AUTO_BACKUP_NOTIFICATION_ID,
                        notification,
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
                    )
                )
            }
        }

        autoBackupManager.runCheck()
        return Result.success()
    }
}
