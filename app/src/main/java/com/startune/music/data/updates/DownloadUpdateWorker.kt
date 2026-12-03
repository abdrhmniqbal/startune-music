package com.startune.music.data.updates

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import kotlinx.coroutines.CancellationException
import com.startune.music.R
import com.startune.music.data.preferences.UserPreferencesRepository
import com.startune.music.utils.AppFolders
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import timber.log.Timber
import java.io.File
import java.io.IOException

/**
 * Downloads an update APK in the background with a live progress bar notification.
 * Streams into a temporary `.part` file first and renames on completion so partial
 * downloads never overwrite a valid APK.
 */
@HiltWorker
class DownloadUpdateWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted workerParams: WorkerParameters,
    private val okHttpClient: OkHttpClient,
    private val userPreferencesRepository: UserPreferencesRepository
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val url = inputData.getString(KEY_URL).orEmpty()
        val version = inputData.getString(KEY_VERSION).orEmpty()
        val fileName = inputData.getString(KEY_FILE_NAME).orEmpty()
        if (url.isBlank() || version.isBlank() || fileName.isBlank()) {
            return Result.failure()
        }

        // Start foreground service when permitted; fall back to standard progress
        // notifications if the OS restricts foreground promotion.
        runCatching {
            setForeground(createForegroundInfo(version = version, progress = null))
        }.onFailure { throwable ->
            Timber.w(throwable, "Foreground promotion skipped for update download; using standard notification")
            postProgressNotification(version = version, progress = null)
        }

        return withContext(Dispatchers.IO) {
            var tempFile: File? = null
            try {
                val dataRoot = userPreferencesRepository.dataStorageRootFlow.first()
                val updatesDir = AppFolders.apkDownloadDir(applicationContext, dataRoot)
                val targetFile = File(updatesDir, fileName)
                tempFile = File(updatesDir, "$fileName.part")
                if (tempFile.exists()) tempFile.delete()

                val request = Request.Builder()
                    .url(url)
                    .header("Accept", "application/octet-stream")
                    .header("User-Agent", "Startune-Music")
                    .build()

                okHttpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        throw IOException("Update download failed: ${response.code}")
                    }
                    val body = response.body
                    val totalBytes = body.contentLength()
                    var downloadedBytes = 0L
                    var lastNotifiedAt = 0L
                    var lastPercent = -1

                    setProgress(
                        workDataOf(
                            PROGRESS_BYTES to 0L,
                            PROGRESS_TOTAL to totalBytes
                        )
                    )
                    postProgressNotification(
                        version = version,
                        progress = if (totalBytes > 0L) 0f else null
                    )

                    body.byteStream().use { input ->
                        tempFile.outputStream().use { output ->
                            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                            var read: Int
                            while (input.read(buffer).also { read = it } != -1) {
                                if (isStopped) throw CancellationException("Update download cancelled")
                                output.write(buffer, 0, read)
                                downloadedBytes += read
                                val now = System.currentTimeMillis()
                                val currentPercent = if (totalBytes > 0L) {
                                    ((downloadedBytes * 100L) / totalBytes).toInt().coerceIn(0, 100)
                                } else {
                                    -1
                                }
                                val shouldNotify = now - lastNotifiedAt >= NOTIFY_THROTTLE_MS ||
                                    (currentPercent in 0..100 && currentPercent != lastPercent && currentPercent == 100)
                                if (shouldNotify) {
                                    lastNotifiedAt = now
                                    lastPercent = currentPercent
                                    val progressFraction = if (totalBytes > 0L) {
                                        (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
                                    } else {
                                        null
                                    }
                                    setProgress(
                                        workDataOf(
                                            PROGRESS_BYTES to downloadedBytes,
                                            PROGRESS_TOTAL to totalBytes
                                        )
                                    )
                                    postProgressNotification(
                                        version = version,
                                        progress = progressFraction
                                    )
                                }
                            }
                            output.flush()
                        }
                    }
                }

                if (targetFile.exists()) targetFile.delete()
                if (!tempFile.renameTo(targetFile)) {
                    tempFile.copyTo(targetFile, overwrite = true)
                    tempFile.delete()
                }

                val finalLength = targetFile.length()
                setProgress(
                    workDataOf(
                        PROGRESS_BYTES to finalLength,
                        PROGRESS_TOTAL to finalLength
                    )
                )
                Result.success(workDataOf(KEY_FILE_PATH to targetFile.absolutePath))
            } catch (e: CancellationException) {
                tempFile?.delete()
                cancelDownloadNotification()
                throw e
            } catch (e: Exception) {
                Timber.e(e, "Update download failed")
                tempFile?.delete()
                postFailureNotification()
                Result.failure()
            }
        }
    }

    private fun buildProgressNotification(version: String, progress: Float?): android.app.Notification {
        val cancelIntent = WorkManager.getInstance(applicationContext).createCancelPendingIntent(id)
        return NotificationCompat.Builder(
            applicationContext,
            AppUpdateManager.UPDATES_CHANNEL_ID
        )
            .setSmallIcon(R.mipmap.ic_launcher_monochrome)
            .setContentTitle(applicationContext.getString(R.string.update_download_title))
            .setContentText(
                if (progress != null) {
                    applicationContext.getString(
                        R.string.updates_status_downloading_progress,
                        version,
                        (progress * 100).toInt().coerceIn(0, 100)
                    )
                } else {
                    applicationContext.getString(R.string.update_downloading_indeterminate)
                }
            )
            .setProgress(
                100,
                if (progress != null) (progress * 100).toInt().coerceIn(0, 100) else 0,
                progress == null
            )
            .addAction(0, applicationContext.getString(R.string.cancel), cancelIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .build()
    }

    private fun cancelDownloadNotification() {
        runCatching {
            NotificationManagerCompat.from(applicationContext).cancel(DOWNLOAD_NOTIFICATION_ID)
        }
    }

    private fun createForegroundInfo(version: String, progress: Float?): ForegroundInfo {
        return ForegroundInfo(
            DOWNLOAD_NOTIFICATION_ID,
            buildProgressNotification(version, progress),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
        )
    }

    private fun hasNotificationPermission(): Boolean {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(
                applicationContext,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
    }

    private fun postProgressNotification(version: String, progress: Float?) {
        if (!hasNotificationPermission()) return
        try {
            val manager = NotificationManagerCompat.from(applicationContext)
            if (!manager.areNotificationsEnabled()) return
            manager.notify(DOWNLOAD_NOTIFICATION_ID, buildProgressNotification(version, progress))
        } catch (e: SecurityException) {
            Timber.w(e, "Notification permission missing while updating download progress")
        } catch (e: Exception) {
            Timber.e(e, "Failed to update download notification")
        }
    }

    private fun postFailureNotification() {
        if (!hasNotificationPermission()) return
        try {
            val manager = NotificationManagerCompat.from(applicationContext)
            if (!manager.areNotificationsEnabled()) return
            val notification = NotificationCompat.Builder(
                applicationContext,
                AppUpdateManager.UPDATES_CHANNEL_ID
            )
                .setSmallIcon(R.mipmap.ic_launcher_monochrome)
                .setContentTitle(applicationContext.getString(R.string.update_download_title))
                .setContentText(applicationContext.getString(R.string.update_download_failed))
                .setOngoing(false)
                .setAutoCancel(true)
                .build()
            manager.notify(DOWNLOAD_NOTIFICATION_ID, notification)
        } catch (e: SecurityException) {
            Timber.w(e, "Notification permission missing while posting download failure")
        } catch (e: Exception) {
            Timber.w(e, "Failed to post download failure notification")
        }
    }

    companion object {
        const val KEY_URL = "update_download_url"
        const val KEY_VERSION = "update_download_version"
        const val KEY_FILE_NAME = "update_download_file_name"
        const val KEY_FILE_PATH = "update_download_file_path"
        const val PROGRESS_BYTES = "update_download_bytes"
        const val PROGRESS_TOTAL = "update_download_total"
        const val DOWNLOAD_NOTIFICATION_ID = 2003
        const val NOTIFY_THROTTLE_MS = 350L
    }
}
