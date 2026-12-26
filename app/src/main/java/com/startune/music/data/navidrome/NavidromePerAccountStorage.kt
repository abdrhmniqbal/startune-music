package com.startune.music.data.navidrome

import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

/**
 * Encryption for one account entry. Each account has its own key, so a corrupted entry or
 * an invalidated key can only ever lose that one account. Implementations throw on decrypt
 * failure; the storage layer turns that into a corrupt account, never into data loss for
 * the others.
 */
internal interface NavidromeAccountCipher {
    fun encrypt(accountId: String, plaintext: ByteArray): ByteArray
    fun decrypt(accountId: String, ciphertext: ByteArray): ByteArray
    fun deleteKey(accountId: String)
}

/**
 * Per-account credential storage: one encrypted file per account plus a small plain index
 * of non-secret hints (server URL, username, display name and identity flags) in the same
 * app-private, no-backup directory.
 *
 * Isolation is the point. The old format kept every account in one encrypted preferences
 * file, so one unreadable file lost every account at once. Here each account entry is
 * written atomically (temp file, fsync, rename), read back and verified before it counts
 * as saved, and loaded independently: an entry that fails to decrypt or decode surfaces as
 * a [NavidromeCorruptAccount] while the other accounts load normally.
 *
 * The index is a hint, never the source of truth. If it is missing or corrupt, account
 * entries are rediscovered by scanning the directory, which also recovers an account whose
 * entry was written just before a crash but whose index update never landed. The index is
 * then rewritten from what was found.
 */
internal class NavidromePerAccountStorage(
    private val directory: File,
    private val cipher: NavidromeAccountCipher,
    private val log: (String, Throwable?) -> Unit = { _, _ -> }
) {
    data class LoadResult(
        val accounts: List<NavidromeAccountRecord>,
        val corruptAccounts: List<NavidromeCorruptAccount>
    )

    private var indexCache: List<NavidromeCorruptAccount>? = null

    fun load(): LoadResult {
        directory.mkdirs()
        cleanTempFiles()
        val (indexEntries, indexValid) = readIndex()
        val hintsById = indexEntries.associateBy { it.id }
        val scannedIds = scanAccountIds()
        val orderedIds = indexEntries.map { it.id } +
            scannedIds.filterNot { it in hintsById }
        val accounts = mutableListOf<NavidromeAccountRecord>()
        val corrupt = mutableListOf<NavidromeCorruptAccount>()
        orderedIds.forEach { id ->
            val record = readAccount(id)
            if (record != null) {
                accounts += record
            } else {
                log("Navidrome account $id could not be read; keeping it as corrupt", null)
                corrupt += hintsById[id] ?: NavidromeCorruptAccount(id = id)
            }
        }
        val healedEntries = orderedIds.map { id ->
            accounts.firstOrNull { it.id == id }?.let { hintOf(it) }
                ?: corrupt.first { it.id == id }
        }
        indexCache = healedEntries
        if (!indexValid || healedEntries != indexEntries) {
            writeIndex(healedEntries)
        }
        return LoadResult(accounts, corrupt)
    }

    /**
     * Writes one account entry atomically and verifies it by reading it back and decoding
     * it. Throws when the entry could not be written or verified, so callers never treat
     * an unsaved account as saved. The index update is best effort: if it fails, the entry
     * is rediscovered by directory scan on the next load.
     */
    fun writeAccount(record: NavidromeAccountRecord) {
        directory.mkdirs()
        val plaintext = NavidromeAccountCodec.encodeOne(record).toByteArray(Charsets.UTF_8)
        val ciphertext = cipher.encrypt(record.id, plaintext)
        atomicWrite(accountFile(record.id), ciphertext)
        val verified = readAccount(record.id)
        if (verified != record) {
            throw IOException("Saved Navidrome account ${record.id} did not verify")
        }
        val hint = hintOf(record)
        val current = currentIndex()
        val updated = if (current.any { it.id == record.id }) {
            current.map { if (it.id == record.id) hint else it }
        } else {
            current + hint
        }
        indexCache = updated
        writeIndex(updated)
    }

    /**
     * Removes one account entry, its key and its index hint. The entry file goes first: a
     * crash before the index update leaves a hint with no entry, which loads as a corrupt
     * account the user can remove again, instead of resurrecting a removed account.
     */
    fun removeAccount(accountId: String) {
        if (!NavidromeAccountKey.isAccountId(accountId)) return
        val file = accountFile(accountId)
        if (file.exists() && !file.delete()) {
            log("Could not delete Navidrome account entry $accountId", null)
        }
        runCatching { cipher.deleteKey(accountId) }
            .onFailure { log("Could not delete Navidrome account key $accountId", it) }
        val updated = currentIndex().filterNot { it.id == accountId }
        indexCache = updated
        writeIndex(updated)
    }

    /**
     * Moves accounts from the old single-file format into per-account entries. Idempotent
     * and crash-safe:
     *
     * - An account that already has a readable entry is kept as is, so re-running after a
     *   crash, or after the account was updated since, never overwrites newer data with
     *   the stale legacy copy.
     * - A missing or corrupt entry is written from the legacy copy and verified by
     *   reading it back.
     * - Returns true only when every migrated account loads back as a healthy account.
     *   The caller removes the legacy data only on true, so a crash or failure anywhere
     *   before that leaves the legacy copy intact for the next launch to retry.
     */
    fun migrate(legacyAccounts: List<NavidromeAccountRecord>): Boolean {
        if (legacyAccounts.isEmpty()) return true
        directory.mkdirs()
        legacyAccounts.forEach { record ->
            if (readAccount(record.id) != null) return@forEach
            val written = runCatching { writeAccount(record) }
                .onFailure { log("Navidrome account migration failed for ${record.id}", it) }
                .isSuccess
            if (!written) return false
        }
        val loadedIds = load().accounts.mapTo(HashSet()) { it.id }
        return legacyAccounts.all { it.id in loadedIds }
    }

    private fun readAccount(accountId: String): NavidromeAccountRecord? {
        if (!NavidromeAccountKey.isAccountId(accountId)) return null
        val file = accountFile(accountId)
        if (!file.isFile) return null
        return runCatching {
            val plaintext = cipher.decrypt(accountId, file.readBytes())
            NavidromeAccountCodec.decodeOne(String(plaintext, Charsets.UTF_8))
        }.getOrNull()?.takeIf { it.id == accountId }
    }

    private fun accountFile(accountId: String): File =
        File(directory, "$ACCOUNT_FILE_PREFIX$accountId$ACCOUNT_FILE_SUFFIX")

    private fun scanAccountIds(): List<String> {
        val files = directory.listFiles() ?: return emptyList()
        return files
            .filter { it.isFile }
            .mapNotNull { file ->
                val name = file.name
                if (!name.startsWith(ACCOUNT_FILE_PREFIX) ||
                    !name.endsWith(ACCOUNT_FILE_SUFFIX)
                ) {
                    return@mapNotNull null
                }
                name.removePrefix(ACCOUNT_FILE_PREFIX)
                    .removeSuffix(ACCOUNT_FILE_SUFFIX)
                    .takeIf { NavidromeAccountKey.isAccountId(it) }
                    ?.let { it to file.lastModified() }
            }
            .sortedWith(compareBy({ it.second }, { it.first }))
            .map { it.first }
    }

    private fun cleanTempFiles() {
        directory.listFiles()
            ?.filter { it.isFile && it.name.endsWith(TEMP_SUFFIX) }
            ?.forEach { it.delete() }
    }

    private fun hintOf(record: NavidromeAccountRecord): NavidromeCorruptAccount =
        NavidromeCorruptAccount(
            id = record.id,
            serverUrl = record.credentials.normalizedServerUrl,
            username = record.credentials.username,
            customName = record.customName,
            enabled = record.enabled,
            legacyIds = record.legacyIds
        )

    private fun currentIndex(): List<NavidromeCorruptAccount> =
        indexCache ?: readIndex().first.also { indexCache = it }

    /** The index entries and whether the index file itself was readable. */
    private fun readIndex(): Pair<List<NavidromeCorruptAccount>, Boolean> {
        val file = File(directory, INDEX_FILE)
        if (!file.isFile) return emptyList<NavidromeCorruptAccount>() to false
        val parsed = runCatching {
            val root = JSONObject(file.readText(Charsets.UTF_8))
            val array = root.optJSONArray(KEY_INDEX_ACCOUNTS) ?: JSONArray()
            val seen = HashSet<String>()
            (0 until array.length()).mapNotNull { index ->
                val obj = array.optJSONObject(index) ?: return@mapNotNull null
                val id = obj.optString(KEY_INDEX_ID)
                if (!NavidromeAccountKey.isAccountId(id) || !seen.add(id)) {
                    return@mapNotNull null
                }
                NavidromeCorruptAccount(
                    id = id,
                    serverUrl = obj.optString(KEY_INDEX_SERVER_URL).ifBlank { null },
                    username = obj.optString(KEY_INDEX_USERNAME).ifBlank { null },
                    customName = obj.optString(KEY_INDEX_NAME).ifBlank { null },
                    enabled = obj.optBoolean(KEY_INDEX_ENABLED, true),
                    legacyIds = obj.optBoolean(KEY_INDEX_LEGACY_IDS, false)
                )
            }
        }
        return parsed.getOrNull()?.let { it to true }
            ?: (emptyList<NavidromeCorruptAccount>() to false)
    }

    private fun writeIndex(entries: List<NavidromeCorruptAccount>) {
        val root = JSONObject().apply {
            put(KEY_INDEX_VERSION, INDEX_VERSION)
            put(
                KEY_INDEX_ACCOUNTS,
                JSONArray().apply {
                    entries.forEach { entry ->
                        put(
                            JSONObject().apply {
                                put(KEY_INDEX_ID, entry.id)
                                entry.serverUrl?.let { put(KEY_INDEX_SERVER_URL, it) }
                                entry.username?.let { put(KEY_INDEX_USERNAME, it) }
                                entry.customName?.let { put(KEY_INDEX_NAME, it) }
                                put(KEY_INDEX_ENABLED, entry.enabled)
                                put(KEY_INDEX_LEGACY_IDS, entry.legacyIds)
                            }
                        )
                    }
                }
            )
        }
        runCatching {
            directory.mkdirs()
            atomicWrite(
                File(directory, INDEX_FILE),
                root.toString().toByteArray(Charsets.UTF_8)
            )
        }.onFailure { log("Could not write Navidrome account index", it) }
    }

    private fun atomicWrite(file: File, bytes: ByteArray) {
        val temp = File(directory, file.name + TEMP_SUFFIX)
        FileOutputStream(temp).use { output ->
            output.write(bytes)
            output.flush()
            output.fd.sync()
        }
        if (temp.renameTo(file)) return
        if (file.exists()) file.delete()
        if (!temp.renameTo(file)) {
            temp.delete()
            throw IOException("Could not move ${temp.name} into place")
        }
    }

    private companion object {
        const val INDEX_FILE = "index_v1.json"
        const val INDEX_VERSION = 1
        const val ACCOUNT_FILE_PREFIX = "account_"
        const val ACCOUNT_FILE_SUFFIX = ".bin"
        const val TEMP_SUFFIX = ".tmp"
        const val KEY_INDEX_VERSION = "version"
        const val KEY_INDEX_ACCOUNTS = "accounts"
        const val KEY_INDEX_ID = "id"
        const val KEY_INDEX_SERVER_URL = "serverUrl"
        const val KEY_INDEX_USERNAME = "username"
        const val KEY_INDEX_NAME = "name"
        const val KEY_INDEX_ENABLED = "enabled"
        const val KEY_INDEX_LEGACY_IDS = "legacyIds"
    }
}
