package com.startune.music.utils

import android.content.Context
import io.mockk.every
import io.mockk.mockk
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

class StorageCleanupHelperTest {

    @TempDir
    lateinit var tempDir: File

    @Test
    fun `tempFilesStats and clearTempFiles clean temp dirs and scratch files while keeping active caches and recent files`() {
        val cacheDir = File(tempDir, "cache").apply { mkdirs() }
        val shareCards = File(cacheDir, "share_cards").apply { mkdirs() }
        val oldCard = File(shareCards, "startune_share_1.png").apply {
            writeBytes(ByteArray(120))
            setLastModified(1_000L)
        }
        val recentCard = File(shareCards, "startune_share_2.png").apply {
            writeBytes(ByteArray(80))
            setLastModified(10_000_000L)
        }
        val transcode = File(cacheDir, "cast_transcode_42.aac").apply {
            writeBytes(ByteArray(200))
            setLastModified(1_000L)
        }
        // Excluded dirs must never be touched
        val streamDir = File(cacheDir, "stream_playback_cache").apply { mkdirs() }
        val streamFile = File(streamDir, "chunk.exo").apply {
            writeBytes(ByteArray(500))
            setLastModified(1_000L)
        }

        val stats = StorageCleanupHelper.tempFilesStats(cacheDir)
        assertEquals(3, stats.count)
        assertEquals(400L, stats.bytes)

        val freed = StorageCleanupHelper.clearTempFiles(
            cacheDir = cacheDir,
            nowMs = 10_010_000L,
            graceMs = 120_000L
        )
        assertEquals(320L, freed)
        assertFalse(oldCard.exists())
        assertFalse(transcode.exists())
        assertTrue(recentCard.exists())
        assertTrue(streamFile.exists())
    }

    @Test
    fun `updateApkStats and clearUpdateApks clean leftover APKs in both root and cache`() {
        val context = mockk<Context>(relaxed = true)
        val cacheDir = File(tempDir, "cache").apply { mkdirs() }
        val dataRoot = File(tempDir, "root").apply { mkdirs() }
        every { context.cacheDir } returns cacheDir

        val rootApkDir = File(dataRoot, "Downloads/APKs").apply { mkdirs() }
        val apk1 = File(rootApkDir, "startune-v1.apk").apply { writeBytes(ByteArray(300)) }
        val cacheApkDir = File(cacheDir, "updates").apply { mkdirs() }
        val apk2 = File(cacheApkDir, "startune-v2.apk").apply { writeBytes(ByteArray(400)) }

        val stats = StorageCleanupHelper.updateApkStats(context, dataRoot.absolutePath)
        assertEquals(2, stats.count)
        assertEquals(700L, stats.bytes)

        val freed = StorageCleanupHelper.clearUpdateApks(context, dataRoot.absolutePath)
        assertEquals(700L, freed)
        assertFalse(apk1.exists())
        assertFalse(apk2.exists())
    }

    @Test
    fun `clearOldAutoBackups deletes older backups and always preserves the latest backup`() {
        val context = mockk<Context>(relaxed = true)
        val dataRoot = File(tempDir, "root").apply { mkdirs() }
        val filesDir = File(tempDir, "files").apply { mkdirs() }
        every { context.filesDir } returns filesDir
        every { context.getExternalFilesDir(any()) } returns null

        val backupDir = File(dataRoot, "Autobackup").apply { mkdirs() }
        val oldest = File(backupDir, "autobackup-1000.starbk").apply {
            writeBytes(ByteArray(100))
            setLastModified(1_000L)
        }
        val middle = File(backupDir, "autobackup-2000.starbk").apply {
            writeBytes(ByteArray(150))
            setLastModified(2_000L)
        }
        val newest = File(backupDir, "autobackup-3000.starbk").apply {
            writeBytes(ByteArray(200))
            setLastModified(3_000L)
        }

        val stats = StorageCleanupHelper.oldAutoBackupsStats(context, dataRoot.absolutePath)
        assertEquals(2, stats.count)
        assertEquals(250L, stats.bytes)

        val freed = StorageCleanupHelper.clearOldAutoBackups(context, dataRoot.absolutePath)
        assertEquals(250L, freed)
        assertFalse(oldest.exists())
        assertFalse(middle.exists())
        assertTrue(newest.exists())
    }
}
