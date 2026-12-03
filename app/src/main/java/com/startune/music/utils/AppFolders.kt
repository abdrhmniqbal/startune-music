package com.startune.music.utils

import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.DocumentsContract
import androidx.documentfile.provider.DocumentFile
import com.startune.music.R
import java.io.File

/**
 * The app's own folder structure so every file the app writes outside its
 * private dirs lives in one place the user can find.
 *
 * When the user picks a Data Storage folder via SAF (`OpenDocumentTree`), we
 * persist its tree URI so backups and subfolders can be created reliably on
 * Android 11+ (Scoped Storage) without requiring `MANAGE_EXTERNAL_STORAGE`.
 * Callers fall back to app-accessible external/private storage whenever shared
 * storage is not directly writable.
 */
object AppFolders {
    const val AUTOBACKUP_DIR_NAME = "Autobackup"
    const val DOWNLOADS_DIR_NAME = "Downloads"
    const val APKS_DIR_NAME = "APKs"

    val defaultRoot: File
        get() = File(Environment.getExternalStorageDirectory(), "Startune/Music")

    fun resolveRoot(customPath: String): File =
        if (customPath.isBlank()) defaultRoot else File(customPath)

    fun autoBackupDir(root: File): File = File(root, AUTOBACKUP_DIR_NAME)

    fun downloadsDir(root: File): File = File(root, DOWNLOADS_DIR_NAME)

    fun apkDownloadsDir(root: File): File = File(downloadsDir(root), APKS_DIR_NAME)

    fun isWritableDir(dir: File): Boolean =
        runCatching { (dir.exists() || dir.mkdirs()) && dir.isDirectory && dir.canWrite() }
            .getOrDefault(false)

    fun autoBackupFallbackDir(context: Context): File {
        val external = context.getExternalFilesDir(AUTOBACKUP_DIR_NAME)
        if (external != null && isWritableDir(external)) {
            return external
        }
        return File(context.filesDir, AUTOBACKUP_DIR_NAME).apply { mkdirs() }
    }

    fun ensureAutoBackupDir(context: Context, dataRoot: String): File {
        val preferred = autoBackupDir(resolveRoot(dataRoot))
        if (isWritableDir(preferred)) {
            return preferred
        }
        return autoBackupFallbackDir(context)
    }

    fun apkDownloadDir(context: Context, dataRoot: String): File {
        val preferred = apkDownloadsDir(resolveRoot(dataRoot))
        if (isWritableDir(preferred)) {
            return preferred
        }
        return File(context.cacheDir, "updates").apply { mkdirs() }
    }

    fun songDownloadsDir(context: Context, dataRoot: String): File {
        val preferred = downloadsDir(resolveRoot(dataRoot))
        if (isWritableDir(preferred)) {
            return preferred
        }
        return File(context.filesDir, "cloud_downloads").apply { mkdirs() }
    }

    fun findOrCreateSubdir(parent: DocumentFile, name: String): DocumentFile? {
        val existing = parent.findFile(name)
        if (existing != null && existing.isDirectory) return existing
        return parent.createDirectory(name)
    }

    /**
     * Ensures `Autobackup`, `Downloads`, and `Downloads/APKs` exist inside the
     * configured SAF tree URI (preferred on Android 11+) or direct filesystem
     * root, and also ensures the app-managed fallback directories exist.
     */
    fun ensureSubfolders(
        context: Context,
        dataRoot: String,
        treeUriString: String = ""
    ): Boolean {
        var createdInPreferred = false
        if (treeUriString.isNotBlank()) {
            val treeUri = runCatching { Uri.parse(treeUriString) }.getOrNull()
            val rootDoc = treeUri?.let { runCatching { DocumentFile.fromTreeUri(context, it) }.getOrNull() }
            if (rootDoc != null && rootDoc.isDirectory && rootDoc.canWrite()) {
                val backupDoc = findOrCreateSubdir(rootDoc, AUTOBACKUP_DIR_NAME)
                val downloadsDoc = findOrCreateSubdir(rootDoc, DOWNLOADS_DIR_NAME)
                val apksDoc = downloadsDoc?.let { findOrCreateSubdir(it, APKS_DIR_NAME) }
                createdInPreferred = backupDoc != null && downloadsDoc != null && apksDoc != null
            }
        }
        if (!createdInPreferred) {
            val root = resolveRoot(dataRoot)
            if (isWritableDir(root)) {
                val b = isWritableDir(autoBackupDir(root))
                val d = isWritableDir(downloadsDir(root))
                val a = isWritableDir(apkDownloadsDir(root))
                createdInPreferred = b && d && a
            }
        }
        // Always ensure app-managed fallback directory exists so backups never fail.
        autoBackupFallbackDir(context)
        return createdInPreferred
    }

    fun displayLocation(
        context: Context,
        dataRoot: String,
        treeUriString: String
    ): String {
        if (treeUriString.isNotBlank()) {
            val treeUri = runCatching { Uri.parse(treeUriString) }.getOrNull()
            val rootDoc = treeUri?.let { runCatching { DocumentFile.fromTreeUri(context, it) }.getOrNull() }
            if (rootDoc != null && rootDoc.canWrite()) {
                if (dataRoot.isNotBlank()) return dataRoot
                return rootDoc.name ?: treeUriString
            }
        }
        val preferred = resolveRoot(dataRoot)
        if (isWritableDir(preferred)) {
            return preferred.absolutePath
        }
        val fallback = autoBackupFallbackDir(context).parentFile ?: context.filesDir
        return context.getString(R.string.data_storage_app_managed_hint, fallback.absolutePath)
    }

    fun pathFromTreeUri(uri: Uri): String? {
        return try {
            val treeId = DocumentsContract.getTreeDocumentId(uri)
            val separator = treeId.indexOf(':')
            if (separator < 0) return null
            if (treeId.substring(0, separator) != "primary") return null
            File(
                Environment.getExternalStorageDirectory(),
                treeId.substring(separator + 1)
            ).absolutePath
        } catch (_: Exception) {
            null
        }
    }
}
