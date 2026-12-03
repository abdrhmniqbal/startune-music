package com.startune.music.data.backup

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.startune.music.R
import com.startune.music.data.backup.history.BackupHistoryRepository
import com.startune.music.data.backup.model.BackupHistoryEntry
import com.startune.music.data.backup.model.BackupManifest
import com.startune.music.data.backup.model.BackupSection
import com.startune.music.data.preferences.UserPreferencesRepository
import com.startune.music.utils.AppFolders
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.io.File
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Automatic backups: at most once per configured interval, writing a `.starbk`
 * export of all backup sections into the `Autobackup` folder inside the user's
 * Data Storage folder (via persisted SAF tree URI on Android 11+, direct shared
 * storage when writable, or app-managed external/private storage as a reliable
 * fallback so backups never fail silently).
 */
@Singleton
class AutoBackupManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val workManager: WorkManager,
    private val backupManager: BackupManager,
    private val userPreferencesRepository: UserPreferencesRepository,
    private val backupNotificationHelper: BackupNotificationHelper,
    private val backupHistoryRepository: BackupHistoryRepository
) {
    private val runMutex = Mutex()
    private val _isRunning = MutableStateFlow(false)
    val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

    /**
     * Makes the periodic worker match the current setting: scheduled at the
     * configured interval while auto-backup is on, cancelled while it is off.
     */
    suspend fun ensureScheduled() {
        val enabled = userPreferencesRepository.autoBackupEnabledFlow.first()
        if (!enabled) {
            workManager.cancelUniqueWork(AUTO_BACKUP_WORK_NAME)
            return
        }
        val intervalHours =
            userPreferencesRepository.autoBackupIntervalHoursFlow.first().coerceAtLeast(1).toLong()
        workManager.enqueueUniquePeriodicWork(
            AUTO_BACKUP_WORK_NAME,
            ExistingPeriodicWorkPolicy.UPDATE,
            PeriodicWorkRequestBuilder<AutoBackupWorker>(intervalHours, TimeUnit.HOURS)
                .setConstraints(
                    Constraints.Builder().setRequiresStorageNotLow(true).build()
                )
                .build(),
        )
    }

    suspend fun runCheck(force: Boolean = false): Boolean = withContext(Dispatchers.IO) {
        if (!runMutex.tryLock()) return@withContext false
        _isRunning.value = true
        try {
            val enabled = userPreferencesRepository.autoBackupEnabledFlow.first()
            if (!enabled && !force) return@withContext false
            val intervalHours = userPreferencesRepository.autoBackupIntervalHoursFlow.first()
            val lastRunMs = userPreferencesRepository.autoBackupLastRunMsFlow.first()
            val now = System.currentTimeMillis()
            if (!force && now - lastRunMs < intervalHours * 3_600_000L) return@withContext false

            val dataRoot = userPreferencesRepository.dataStorageRootFlow.first()
            val treeUriString = userPreferencesRepository.dataStorageTreeUriFlow.first()
            val notificationsEnabled =
                userPreferencesRepository.autoBackupNotificationsEnabledFlow.first()

            val fileName = "$AUTO_BACKUP_FILE_PREFIX$now$AUTO_BACKUP_FILE_SUFFIX"

            if (notificationsEnabled) {
                backupNotificationHelper.showProgress(
                    notificationId = BackupNotificationHelper.AUTO_BACKUP_NOTIFICATION_ID,
                    title = context.getString(R.string.auto_backup_notification_title),
                    detail = context.getString(R.string.auto_backup_notification_text),
                    step = 0,
                    totalSteps = 0
                )
            }

            val exported = runCatching {
                exportToSafIfConfigured(treeUriString, fileName, notificationsEnabled)
                    ?: exportToFilesystem(dataRoot, fileName, notificationsEnabled)
            }

            exported.fold(
                onSuccess = { saved ->
                    userPreferencesRepository.setAutoBackupLastRunMs(now)
                    recordHistory(saved, now)
                    if (notificationsEnabled) {
                        backupNotificationHelper.showResult(
                            notificationId = BackupNotificationHelper.AUTO_BACKUP_NOTIFICATION_ID,
                            title = context.getString(R.string.auto_backup_notification_complete_title),
                            detail = context.getString(R.string.auto_backup_notification_complete_text)
                        )
                    }
                    true
                },
                onFailure = { error ->
                    Timber.e(error, "Auto-backup failed")
                    if (notificationsEnabled) {
                        backupNotificationHelper.showResult(
                            notificationId = BackupNotificationHelper.AUTO_BACKUP_NOTIFICATION_ID,
                            title = context.getString(R.string.auto_backup_notification_failed_title),
                            detail = context.getString(R.string.auto_backup_notification_failed_text)
                        )
                    }
                    false
                }
            )
        } finally {
            _isRunning.value = false
            runMutex.unlock()
        }
    }

    private suspend fun exportToSafIfConfigured(
        treeUriString: String,
        fileName: String,
        notificationsEnabled: Boolean
    ): SavedBackup? {
        if (treeUriString.isBlank()) return null
        val treeUri = runCatching { Uri.parse(treeUriString) }.getOrNull() ?: return null
        val rootDoc = runCatching { DocumentFile.fromTreeUri(context, treeUri) }.getOrNull()
        if (rootDoc == null || !rootDoc.isDirectory || !rootDoc.canWrite()) return null

        val backupDir = AppFolders.findOrCreateSubdir(rootDoc, AppFolders.AUTOBACKUP_DIR_NAME)
            ?: return null
        val created = backupDir.createFile("application/octet-stream", fileName)
            ?: return null

        return try {
            backupManager.export(
                uri = created.uri,
                sections = BackupSection.defaultSelection,
                onProgress = { progress ->
                    if (notificationsEnabled) {
                        backupNotificationHelper.showProgress(
                            notificationId = BackupNotificationHelper.AUTO_BACKUP_NOTIFICATION_ID,
                            title = context.getString(R.string.auto_backup_notification_title),
                            detail = progress.title,
                            step = progress.step,
                            totalSteps = progress.totalSteps
                        )
                    }
                }
            ).getOrThrow()
            pruneSafBackups(backupDir)
            SavedBackup(
                uri = created.uri.toString(),
                displayName = created.name ?: fileName,
                sizeBytes = created.length().coerceAtLeast(0L)
            )
        } catch (e: Exception) {
            runCatching { created.delete() }
            throw e
        }
    }

    private suspend fun exportToFilesystem(
        dataRoot: String,
        fileName: String,
        notificationsEnabled: Boolean
    ): SavedBackup {
        val targetDir = AppFolders.ensureAutoBackupDir(context, dataRoot)
        val partFile = File(targetDir, "$fileName.part")
        val finalFile = File(targetDir, fileName)
        runCatching { partFile.delete() }

        return try {
            backupManager.export(
                uri = Uri.fromFile(partFile),
                sections = BackupSection.defaultSelection,
                onProgress = { progress ->
                    if (notificationsEnabled) {
                        backupNotificationHelper.showProgress(
                            notificationId = BackupNotificationHelper.AUTO_BACKUP_NOTIFICATION_ID,
                            title = context.getString(R.string.auto_backup_notification_title),
                            detail = progress.title,
                            step = progress.step,
                            totalSteps = progress.totalSteps
                        )
                    }
                }
            ).getOrThrow()

            if (!partFile.renameTo(finalFile)) {
                partFile.copyTo(finalFile, overwrite = true)
                partFile.delete()
            }
            pruneFilesystemBackups(targetDir)
            SavedBackup(
                uri = Uri.fromFile(finalFile).toString(),
                displayName = finalFile.name,
                sizeBytes = finalFile.length().coerceAtLeast(0L)
            )
        } catch (e: Exception) {
            runCatching { partFile.delete() }
            throw e
        }
    }

    private fun pruneSafBackups(backupDir: DocumentFile) {
        runCatching {
            val backups = backupDir.listFiles()
                .filter { doc ->
                    val name = doc.name.orEmpty()
                    doc.isFile && name.startsWith(AUTO_BACKUP_FILE_PREFIX) && name.endsWith(AUTO_BACKUP_FILE_SUFFIX)
                }
                .sortedByDescending { it.lastModified() }
            backups.drop(MAX_RETAINED_AUTO_BACKUPS).forEach { stale ->
                runCatching { stale.delete() }
            }
        }
    }

    private fun pruneFilesystemBackups(targetDir: File) {
        runCatching {
            val backups = targetDir.listFiles()
                ?.filter { file ->
                    file.isFile &&
                        file.name.startsWith(AUTO_BACKUP_FILE_PREFIX) &&
                        file.name.endsWith(AUTO_BACKUP_FILE_SUFFIX)
                }
                ?.sortedByDescending { it.lastModified() }
                .orEmpty()
            backups.drop(MAX_RETAINED_AUTO_BACKUPS).forEach { stale ->
                runCatching { stale.delete() }
            }
        }
    }

    private suspend fun recordHistory(saved: SavedBackup, createdAt: Long) {
        runCatching {
            val versionName = runCatching {
                context.packageManager.getPackageInfo(context.packageName, 0)?.versionName
            }.getOrNull() ?: "unknown"
            backupHistoryRepository.addEntry(
                BackupHistoryEntry(
                    uri = saved.uri,
                    displayName = saved.displayName,
                    createdAt = createdAt,
                    schemaVersion = BackupManifest.CURRENT_SCHEMA_VERSION,
                    modules = BackupSection.defaultSelection.mapTo(mutableSetOf()) { it.key },
                    sizeBytes = saved.sizeBytes,
                    appVersion = versionName
                )
            )
        }
    }

    private data class SavedBackup(
        val uri: String,
        val displayName: String,
        val sizeBytes: Long
    )

    companion object {
        const val AUTO_BACKUP_CHANNEL_ID = "auto_backup"
        const val AUTO_BACKUP_WORK_NAME = "auto_backup_periodic"
        internal const val AUTO_BACKUP_FILE_PREFIX = "autobackup-"
        internal const val AUTO_BACKUP_FILE_SUFFIX = ".starbk"
        internal const val MAX_RETAINED_AUTO_BACKUPS = 5
    }
}
