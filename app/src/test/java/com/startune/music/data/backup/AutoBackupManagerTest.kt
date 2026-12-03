package com.startune.music.data.backup

import android.content.Context
import android.net.Uri
import androidx.work.WorkManager
import com.startune.music.data.backup.history.BackupHistoryRepository
import com.startune.music.data.backup.model.BackupOperationType
import com.startune.music.data.backup.model.BackupSection
import com.startune.music.data.backup.model.BackupTransferProgressUpdate
import com.startune.music.data.preferences.UserPreferencesRepository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import io.mockk.verify
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

class AutoBackupManagerTest {

    @TempDir
    lateinit var tempDir: File

    private val context: Context = mockk(relaxed = true)
    private val workManager: WorkManager = mockk(relaxed = true)
    private val backupManager: BackupManager = mockk(relaxed = true)
    private val prefs: UserPreferencesRepository = mockk(relaxed = true)
    private val notificationHelper: BackupNotificationHelper = mockk(relaxed = true)
    private val historyRepository: BackupHistoryRepository = mockk(relaxed = true)

    private lateinit var manager: AutoBackupManager

    @BeforeEach
    fun setUp() {
        mockkStatic(Uri::class)
        every { Uri.fromFile(any()) } answers {
            val file = firstArg<File>()
            mockk<Uri>(relaxed = true).also { uri ->
                every { uri.path } returns file.absolutePath
                every { uri.toString() } returns "file://${file.absolutePath}"
            }
        }
        every { context.filesDir } returns File(tempDir, "files").apply { mkdirs() }
        every { context.getExternalFilesDir(any()) } answers {
            val sub = firstArg<String?>()
            File(tempDir, "ext_files/${sub.orEmpty()}").apply { mkdirs() }
        }
        every { context.getString(any()) } returns "text"
        every { prefs.autoBackupEnabledFlow } returns flowOf(true)
        every { prefs.autoBackupIntervalHoursFlow } returns flowOf(24)
        every { prefs.autoBackupLastRunMsFlow } returns flowOf(0L)
        every { prefs.autoBackupNotificationsEnabledFlow } returns flowOf(true)
        every { prefs.dataStorageTreeUriFlow } returns flowOf("")
        every { prefs.dataStorageRootFlow } returns flowOf(File(tempDir, "custom_root").absolutePath)

        manager = AutoBackupManager(
            context = context,
            workManager = workManager,
            backupManager = backupManager,
            userPreferencesRepository = prefs,
            backupNotificationHelper = notificationHelper,
            backupHistoryRepository = historyRepository
        )
    }

    @AfterEach
    fun tearDown() {
        unmockkStatic(Uri::class)
    }

    @Test
    fun `runCheck creates Autobackup folder, writes backup atomically, reports progress, and records history`() = runTest {
        coEvery {
            backupManager.export(any(), any(), any(), any())
        } answers {
            val uri = firstArg<Uri>()
            val onProgress = arg<(BackupTransferProgressUpdate) -> Unit>(3)
            onProgress(
                BackupTransferProgressUpdate(
                    operation = BackupOperationType.EXPORT,
                    step = 1,
                    totalSteps = 3,
                    title = "Preparing",
                    detail = "Preparing"
                )
            )
            File(uri.path!!).writeText("backup-data")
            Result.success(Unit)
        }

        val ok = manager.runCheck()

        assertTrue(ok)
        val backupDir = File(tempDir, "custom_root/Autobackup")
        assertTrue(backupDir.isDirectory)
        val files = backupDir.listFiles()?.toList().orEmpty()
        assertEquals(1, files.size)
        assertTrue(files.first().name.startsWith("autobackup-"))
        assertTrue(files.first().name.endsWith(".starbk"))
        assertEquals("backup-data", files.first().readText())

        coVerify(exactly = 1) { prefs.setAutoBackupLastRunMs(any()) }
        coVerify(exactly = 1) { historyRepository.addEntry(any()) }
        verify(atLeast = 1) {
            notificationHelper.showProgress(
                notificationId = BackupNotificationHelper.AUTO_BACKUP_NOTIFICATION_ID,
                title = any(),
                detail = any(),
                step = 1,
                totalSteps = 3
            )
        }
        verify(exactly = 1) {
            notificationHelper.showResult(
                notificationId = BackupNotificationHelper.AUTO_BACKUP_NOTIFICATION_ID,
                title = any(),
                detail = any()
            )
        }
    }

    @Test
    fun `runCheck deletes partial file and does not update lastRunMs when export fails`() = runTest {
        coEvery {
            backupManager.export(any(), any(), any(), any())
        } answers {
            val uri = firstArg<Uri>()
            File(uri.path!!).writeText("partial")
            Result.failure(IllegalStateException("Disk error"))
        }

        val ok = manager.runCheck()

        assertFalse(ok)
        val backupDir = File(tempDir, "custom_root/Autobackup")
        assertTrue(backupDir.listFiles().orEmpty().isEmpty())
        coVerify(exactly = 0) { prefs.setAutoBackupLastRunMs(any()) }
        coVerify(exactly = 0) { historyRepository.addEntry(any()) }
        verify(exactly = 1) {
            notificationHelper.showResult(
                notificationId = BackupNotificationHelper.AUTO_BACKUP_NOTIFICATION_ID,
                title = any(),
                detail = any()
            )
        }
    }

    @Test
    fun `runCheck prunes oldest auto backups beyond retention limit`() = runTest {
        val backupDir = File(tempDir, "custom_root/Autobackup").apply { mkdirs() }
        for (i in 1..6) {
            val f = File(backupDir, "autobackup-100$i.starbk")
            f.writeText("old-$i")
            f.setLastModified(1_000L * i)
        }

        coEvery {
            backupManager.export(any(), any(), any(), any())
        } answers {
            val uri = firstArg<Uri>()
            File(uri.path!!).writeText("latest")
            Result.success(Unit)
        }

        assertTrue(manager.runCheck(force = true))
        val remaining = backupDir.listFiles()?.filter { it.name.endsWith(".starbk") }.orEmpty()
        assertEquals(AutoBackupManager.MAX_RETAINED_AUTO_BACKUPS, remaining.size)
        assertFalse(File(backupDir, "autobackup-1001.starbk").exists())
        assertFalse(File(backupDir, "autobackup-1002.starbk").exists())
    }

    @Test
    fun `runCheck skips when disabled unless forced`() = runTest {
        every { prefs.autoBackupEnabledFlow } returns flowOf(false)

        assertFalse(manager.runCheck(force = false))
        coVerify(exactly = 0) { backupManager.export(any(), any(), any(), any()) }
    }
}
