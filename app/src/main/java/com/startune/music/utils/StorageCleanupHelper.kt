package com.startune.music.utils

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import com.startune.music.data.backup.AutoBackupManager
import com.startune.music.data.image.RemoteArtworkCache
import java.io.File

/**
 * Inspects and safely cleans temporary files, downloaded update APKs, and
 * older automatic backups (always preserving the most recent backup).
 */
object StorageCleanupHelper {

    data class ItemStats(
        val count: Int = 0,
        val bytes: Long = 0L
    )

    private const val RECENT_FILE_GRACE_MS = 2 * 60 * 1000L

    private val tempDirNames = setOf(
        "share_cards",
        "external_audio",
        "external_artwork",
        "backup_dec"
    )

    private val excludedCacheDirs = setOf(
        "stream_playback_cache",
        "image_cache",
        "updates"
    )

    fun isTemporaryRootCacheFile(file: File): Boolean {
        if (!file.isFile) return false
        if (RemoteArtworkCache.isCachedImage(file)) return false
        val name = file.name
        return name.startsWith("cast_transcode_") ||
            name.startsWith("startune_audio_") ||
            name.startsWith("lyrics_") ||
            (name.startsWith("dict-") && name.endsWith(".zip")) ||
            name.endsWith(".tmp") ||
            name.endsWith(".part") ||
            name.endsWith(".m3u") ||
            name.endsWith(".zip")
    }

    fun tempFilesStats(cacheDir: File): ItemStats {
        if (!cacheDir.isDirectory) return ItemStats()
        var count = 0
        var bytes = 0L
        cacheDir.listFiles()?.forEach { entry ->
            if (entry.isDirectory) {
                if (entry.name in excludedCacheDirs) return@forEach
                if (entry.name in tempDirNames) {
                    entry.walkTopDown().onFail { _, _ -> }.filter { it.isFile }.forEach { f ->
                        count++
                        bytes += f.length()
                    }
                }
            } else if (isTemporaryRootCacheFile(entry)) {
                count++
                bytes += entry.length()
            }
        }
        return ItemStats(count = count, bytes = bytes)
    }

    fun clearTempFiles(
        cacheDir: File,
        nowMs: Long = System.currentTimeMillis(),
        graceMs: Long = RECENT_FILE_GRACE_MS
    ): Long {
        if (!cacheDir.isDirectory) return 0L
        val cutoff = nowMs - graceMs
        var freed = 0L
        cacheDir.listFiles()?.forEach { entry ->
            if (entry.isDirectory) {
                if (entry.name in excludedCacheDirs) return@forEach
                if (entry.name in tempDirNames) {
                    entry.walkBottomUp().onFail { _, _ -> }.forEach { f ->
                        if (f == entry) return@forEach
                        if (f.isFile && f.lastModified() <= cutoff) {
                            val len = f.length()
                            if (f.delete()) freed += len
                        } else if (f.isDirectory && f.listFiles().isNullOrEmpty()) {
                            runCatching { f.delete() }
                        }
                    }
                }
            } else if (isTemporaryRootCacheFile(entry) && entry.lastModified() <= cutoff) {
                val len = entry.length()
                if (entry.delete()) freed += len
            }
        }
        return freed
    }

    fun updateApkStats(
        context: Context,
        dataRoot: String,
        treeUriString: String = ""
    ): ItemStats {
        var count = 0
        var bytes = 0L
        val seenPaths = mutableSetOf<String>()

        apkDirectories(context, dataRoot).forEach { dir ->
            dir.listFiles()?.forEach { file ->
                if (isUpdateApkFile(file)) {
                    val key = runCatching { file.canonicalPath }.getOrDefault(file.absolutePath)
                    if (seenPaths.add(key)) {
                        count++
                        bytes += file.length()
                    }
                }
            }
        }

        findSafApksDir(context, treeUriString)?.listFiles()?.forEach { doc ->
            val name = doc.name.orEmpty()
            if (doc.isFile && isUpdateApkName(name)) {
                val key = doc.uri.toString()
                if (seenPaths.add(key)) {
                    count++
                    bytes += doc.length().coerceAtLeast(0L)
                }
            }
        }

        return ItemStats(count = count, bytes = bytes)
    }

    fun clearUpdateApks(
        context: Context,
        dataRoot: String,
        treeUriString: String = "",
        nowMs: Long = System.currentTimeMillis(),
        graceMs: Long = RECENT_FILE_GRACE_MS
    ): Long {
        var freed = 0L
        val cutoff = nowMs - graceMs

        apkDirectories(context, dataRoot).forEach { dir ->
            dir.listFiles()?.forEach { file ->
                if (!isUpdateApkFile(file)) return@forEach
                if (file.name.endsWith(".part") && file.lastModified() > cutoff) return@forEach
                val len = file.length()
                if (file.delete()) freed += len
            }
        }

        findSafApksDir(context, treeUriString)?.listFiles()?.forEach { doc ->
            val name = doc.name.orEmpty()
            if (!doc.isFile || !isUpdateApkName(name)) return@forEach
            if (name.endsWith(".part") && doc.lastModified() > cutoff) return@forEach
            val len = doc.length().coerceAtLeast(0L)
            if (runCatching { doc.delete() }.getOrDefault(false)) freed += len
        }

        return freed
    }

    /**
     * Counts automatic backups older than the single most recent backup across
     * the configured SAF or filesystem backup directories.
     */
    fun oldAutoBackupsStats(
        context: Context,
        dataRoot: String,
        treeUriString: String = ""
    ): ItemStats {
        val candidates = collectAutoBackups(context, dataRoot, treeUriString)
        val older = candidates.sortedByDescending { it.lastModified }.drop(1)
        return ItemStats(
            count = older.size,
            bytes = older.sumOf { it.sizeBytes }
        )
    }

    /**
     * Deletes older automatic backups while always keeping the latest 1 backup.
     */
    fun clearOldAutoBackups(
        context: Context,
        dataRoot: String,
        treeUriString: String = ""
    ): Long {
        val candidates = collectAutoBackups(context, dataRoot, treeUriString)
        val older = candidates.sortedByDescending { it.lastModified }.drop(1)
        var freed = 0L
        older.forEach { candidate ->
            if (candidate.delete()) {
                freed += candidate.sizeBytes
            }
        }
        return freed
    }

    private fun apkDirectories(context: Context, dataRoot: String): List<File> =
        listOf(
            AppFolders.apkDownloadsDir(AppFolders.resolveRoot(dataRoot)),
            File(context.cacheDir, "updates")
        )
            .filter { it.isDirectory }
            .distinctBy { runCatching { it.canonicalPath }.getOrDefault(it.absolutePath) }

    private fun findSafApksDir(context: Context, treeUriString: String): DocumentFile? {
        if (treeUriString.isBlank()) return null
        val treeUri = runCatching { Uri.parse(treeUriString) }.getOrNull() ?: return null
        val rootDoc = runCatching { DocumentFile.fromTreeUri(context, treeUri) }.getOrNull()
            ?: return null
        val downloadsDoc = rootDoc.findFile(AppFolders.DOWNLOADS_DIR_NAME)
            ?.takeIf { it.isDirectory } ?: return null
        return downloadsDoc.findFile(AppFolders.APKS_DIR_NAME)?.takeIf { it.isDirectory }
    }

    private fun isUpdateApkFile(file: File): Boolean =
        file.isFile && isUpdateApkName(file.name)

    private fun isUpdateApkName(name: String): Boolean =
        name.endsWith(".apk", ignoreCase = true) ||
            name.endsWith(".apk.part", ignoreCase = true)

    private data class BackupCandidate(
        val id: String,
        val lastModified: Long,
        val sizeBytes: Long,
        val delete: () -> Boolean
    )

    private fun collectAutoBackups(
        context: Context,
        dataRoot: String,
        treeUriString: String
    ): List<BackupCandidate> {
        val result = mutableListOf<BackupCandidate>()
        val seen = mutableSetOf<String>()

        if (treeUriString.isNotBlank()) {
            val treeUri = runCatching { Uri.parse(treeUriString) }.getOrNull()
            val rootDoc = treeUri?.let { runCatching { DocumentFile.fromTreeUri(context, it) }.getOrNull() }
            val backupDoc = rootDoc?.findFile(AppFolders.AUTOBACKUP_DIR_NAME)?.takeIf { it.isDirectory }
            backupDoc?.listFiles()?.forEach { doc ->
                val name = doc.name.orEmpty()
                if (doc.isFile && isAutoBackupName(name)) {
                    val key = doc.uri.toString()
                    if (seen.add(key)) {
                        result += BackupCandidate(
                            id = key,
                            lastModified = doc.lastModified(),
                            sizeBytes = doc.length().coerceAtLeast(0L),
                            delete = { runCatching { doc.delete() }.getOrDefault(false) }
                        )
                    }
                }
            }
        }

        val fsDirs = listOfNotNull(
            AppFolders.autoBackupDir(AppFolders.resolveRoot(dataRoot)),
            context.getExternalFilesDir(AppFolders.AUTOBACKUP_DIR_NAME),
            File(context.filesDir, AppFolders.AUTOBACKUP_DIR_NAME)
        )
            .filter { it.isDirectory }
            .distinctBy { runCatching { it.canonicalPath }.getOrDefault(it.absolutePath) }

        fsDirs.forEach { dir ->
            dir.listFiles()?.forEach { file ->
                if (file.isFile && isAutoBackupName(file.name)) {
                    val key = runCatching { file.canonicalPath }.getOrDefault(file.absolutePath)
                    if (seen.add(key)) {
                        result += BackupCandidate(
                            id = key,
                            lastModified = file.lastModified(),
                            sizeBytes = file.length().coerceAtLeast(0L),
                            delete = { runCatching { file.delete() }.getOrDefault(false) }
                        )
                    }
                }
            }
        }

        return result
    }

    private fun isAutoBackupName(name: String): Boolean =
        name.startsWith(AutoBackupManager.AUTO_BACKUP_FILE_PREFIX) &&
            name.endsWith(AutoBackupManager.AUTO_BACKUP_FILE_SUFFIX)
}
