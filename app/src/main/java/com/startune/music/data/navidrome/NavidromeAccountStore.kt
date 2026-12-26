@file:Suppress("DEPRECATION")
package com.startune.music.data.navidrome

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import timber.log.Timber
import java.io.File
import java.io.IOException
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Saved Navidrome accounts, one encrypted entry per account in the no-backup directory
 * (see [NavidromePerAccountStorage]). Corruption of one account's entry or key surfaces
 * that account as corrupt and leaves the others working; nothing here deletes and
 * recreates a shared store anymore.
 *
 * Accounts saved by older versions live in the encrypted `navidrome_prefs` file (or its
 * plain fallback). On first open they are migrated into per-account entries, and the old
 * file is removed only after every migrated account has been read back and verified from
 * its new entry. A crash or failure before that leaves the old file intact and the next
 * launch retries; re-running the migration never overwrites a readable per-account entry.
 * If the old file cannot be read at all it is kept, not deleted, and
 * [legacyStoreUnreadable] tells the UI to ask the user to sign in again.
 */
@Suppress("DEPRECATION")
@Singleton
class NavidromeAccountStore @Inject constructor(
    @ApplicationContext private val context: Context
) {
    companion object {
        private const val TAG = "NavidromeAccountStore"
        const val PREFS_NAME = "navidrome_prefs"
        private const val PLAIN_PREFS_NAME = "navidrome_prefs_plain"
        private const val STORAGE_DIR = "navidrome_accounts"
        private const val KEY_ACCOUNTS = "accounts_v1"
        private const val KEY_SERVER_URL = "server_url"
        private const val KEY_USERNAME = "username"
        private const val KEY_PASSWORD = "password"
        private const val KEY_AUTH_METHOD = "auth_method"
        private const val KEY_LAST_FULL_SYNC = "last_full_sync"
        private val LEGACY_KEYS = setOf(
            KEY_ACCOUNTS,
            KEY_SERVER_URL,
            KEY_USERNAME,
            KEY_PASSWORD,
            KEY_AUTH_METHOD,
            KEY_LAST_FULL_SYNC
        )
    }

    /**
     * True when accounts saved by an older version could not be read or migrated, so the
     * user may need to sign in again. Per-account corruption after migration is reported
     * through [corruptAccounts] instead.
     */
    var legacyStoreUnreadable: Boolean = false
        private set

    private val storage = NavidromePerAccountStorage(
        directory = File(context.noBackupFilesDir, STORAGE_DIR),
        cipher = KeystoreAccountCipher(),
        log = { message, error ->
            if (error != null) {
                Timber.e(error, "$TAG: $message")
            } else {
                Timber.w("$TAG: $message")
            }
        }
    )

    private val lock = Any()

    private val _accounts = MutableStateFlow<List<NavidromeAccountRecord>>(emptyList())
    val accounts: StateFlow<List<NavidromeAccountRecord>> = _accounts.asStateFlow()

    private val _corruptAccounts =
        MutableStateFlow<List<NavidromeCorruptAccount>>(emptyList())
    val corruptAccounts: StateFlow<List<NavidromeCorruptAccount>> =
        _corruptAccounts.asStateFlow()

    init {
        val legacy = readLegacySources()
        var migrationVerified = true
        if (legacy.records.isNotEmpty()) {
            migrationVerified = storage.migrate(legacy.records)
            if (!migrationVerified) {
                Timber.e(
                    "$TAG: Account migration did not verify; keeping the old store " +
                        "and retrying next launch"
                )
            }
        }
        legacyStoreUnreadable = legacy.unreadable ||
            (legacy.hasStoredAccounts && legacy.records.isEmpty())
        if (migrationVerified && !legacy.unreadable && !legacy.hasUnknownKeys &&
            !(legacy.hasStoredAccounts && legacy.records.isEmpty())
        ) {
            legacy.prefsNames.forEach { name ->
                if (context.deleteSharedPreferences(name)) {
                    Timber.d("$TAG: Removed migrated legacy account store $name")
                }
            }
        } else if (legacy.prefsNames.isNotEmpty()) {
            Timber.w("$TAG: Keeping legacy account store for a later retry")
        }
        val loaded = storage.load()
        if (migrationVerified) {
            _accounts.value = loaded.accounts
            _corruptAccounts.value = loaded.corruptAccounts
        } else {
            // The accounts still work this session from the legacy copy. Writing one
            // heals its per-account entry; the next launch retries the migration.
            val healthyIds = loaded.accounts.mapTo(HashSet()) { it.id }
            val merged = loaded.accounts +
                legacy.records.filterNot { it.id in healthyIds }
            _accounts.value = merged
            val mergedIds = merged.mapTo(HashSet()) { it.id }
            _corruptAccounts.value =
                loaded.corruptAccounts.filterNot { it.id in mergedIds }
        }
    }

    /**
     * The account legacy single-server URIs and ids belong to: the migrated account, even
     * while its entry is corrupt, or, failing that, the single enabled account when there
     * is exactly one.
     */
    val legacyAccountId: String?
        get() {
            val current = _accounts.value
            current.firstOrNull { it.legacyIds }?.let { return it.id }
            _corruptAccounts.value.firstOrNull { it.legacyIds }?.let { return it.id }
            val enabled = current.filter { it.enabled }
            return enabled.singleOrNull()?.id
        }

    fun account(id: String): NavidromeAccountRecord? =
        _accounts.value.firstOrNull { it.id == id }

    fun corruptAccount(id: String): NavidromeCorruptAccount? =
        _corruptAccounts.value.firstOrNull { it.id == id }

    /**
     * Inserts or replaces the record with the same account id, keeping list order.
     * Signing in again to a corrupt account heals it. Throws when the entry could not be
     * written and verified, so a login never reports success for an unsaved account.
     */
    fun upsert(record: NavidromeAccountRecord) {
        synchronized(lock) {
            storage.writeAccount(record)
            val current = _accounts.value
            _accounts.value = if (current.any { it.id == record.id }) {
                current.map { if (it.id == record.id) record else it }
            } else {
                current + record
            }
            _corruptAccounts.value =
                _corruptAccounts.value.filterNot { it.id == record.id }
        }
    }

    /** Applies [transform] to one account. The transform must not change the account id. */
    fun update(id: String, transform: (NavidromeAccountRecord) -> NavidromeAccountRecord) {
        synchronized(lock) {
            val current = _accounts.value
            val existing = current.firstOrNull { it.id == id } ?: return
            val updated = transform(existing)
            require(updated.id == id) { "Account update must not change the account id" }
            if (updated == existing) return
            // A failed write must not crash sync or playback bookkeeping. The in-memory
            // record still moves; the next successful write persists the latest state.
            runCatching { storage.writeAccount(updated) }
                .onFailure {
                    Timber.e(it, "$TAG: Could not persist account $id update")
                }
            _accounts.value = current.map { if (it.id == id) updated else it }
        }
    }

    /** Removes a healthy or corrupt account entry. Other accounts are untouched. */
    fun remove(id: String) {
        synchronized(lock) {
            runCatching { storage.removeAccount(id) }
                .onFailure { Timber.e(it, "$TAG: Could not remove account $id entry") }
            _accounts.value = _accounts.value.filterNot { it.id == id }
            _corruptAccounts.value = _corruptAccounts.value.filterNot { it.id == id }
        }
    }

    private data class LegacySources(
        val prefsNames: List<String>,
        val records: List<NavidromeAccountRecord>,
        val hasStoredAccounts: Boolean,
        val unreadable: Boolean,
        val hasUnknownKeys: Boolean
    )

    private fun readLegacySources(): LegacySources {
        val sources = listOf(
            PREFS_NAME to false,
            PLAIN_PREFS_NAME to true
        ).filter { (name, _) -> legacyPrefsFile(name).isFile }
        if (sources.isEmpty()) {
            return LegacySources(emptyList(), emptyList(), false, false, false)
        }
        val records = mutableListOf<NavidromeAccountRecord>()
        var hasStoredAccounts = false
        var unreadable = false
        var hasUnknownKeys = false
        sources.forEach { (name, plain) ->
            val prefs = runCatching {
                if (plain) {
                    context.getSharedPreferences(name, Context.MODE_PRIVATE)
                } else {
                    createEncryptedPrefs(name)
                }
            }.getOrElse { error ->
                // Never delete an unreadable legacy store. Its accounts may still be
                // recoverable on a later launch, and per-account entries already
                // migrated are unaffected either way.
                Timber.e(error, "$TAG: Legacy account store $name unreadable; keeping it")
                unreadable = true
                return@forEach
            }
            runCatching { readLegacyRecords(prefs) }
                .onSuccess { (sourceRecords, sourceHasStored) ->
                    hasStoredAccounts = hasStoredAccounts || sourceHasStored
                    sourceRecords.forEach { record ->
                        if (records.none { it.id == record.id }) records += record
                    }
                }
                .onFailure { error ->
                    Timber.e(error, "$TAG: Legacy accounts in $name unreadable; keeping it")
                    unreadable = true
                }
            val unknownKeys = runCatching {
                prefs.all.keys.filterNot { key ->
                    key in LEGACY_KEYS ||
                        key.startsWith("__androidx_security_crypto_")
                }.toSet()
            }.getOrElse { setOf("unreadable") }
            if (unknownKeys.isNotEmpty()) {
                // Something else lives in the old file. Keep it rather than deleting
                // data this migration does not understand.
                Timber.w("$TAG: Legacy store $name has unknown keys $unknownKeys; keeping it")
                hasUnknownKeys = true
            }
        }
        return LegacySources(
            prefsNames = sources.map { it.first },
            records = records,
            hasStoredAccounts = hasStoredAccounts,
            unreadable = unreadable,
            hasUnknownKeys = hasUnknownKeys
        )
    }

    /** The records in one legacy file, and whether it stored any account at all. */
    private fun readLegacyRecords(
        prefs: SharedPreferences
    ): Pair<List<NavidromeAccountRecord>, Boolean> {
        prefs.getString(KEY_ACCOUNTS, null)?.let { json ->
            return NavidromeAccountCodec.decode(json) to json.isNotBlank()
        }
        val hasStored = listOf(
            KEY_SERVER_URL, KEY_USERNAME, KEY_PASSWORD, KEY_AUTH_METHOD
        ).any { prefs.contains(it) }
        val legacy = NavidromeAccountRecord.restore(
            serverUrl = prefs.getString(KEY_SERVER_URL, null),
            username = prefs.getString(KEY_USERNAME, null),
            secret = prefs.getString(KEY_PASSWORD, null),
            authMethodKey = prefs.getString(KEY_AUTH_METHOD, null)
        ) ?: return emptyList<NavidromeAccountRecord>() to hasStored
        val record = legacy.copy(
            legacyIds = true,
            lastFullSyncTime = prefs.getLong(KEY_LAST_FULL_SYNC, 0L),
            addedAt = System.currentTimeMillis()
        )
        return listOf(record) to true
    }

    private fun legacyPrefsFile(name: String): File =
        File(File(context.applicationInfo.dataDir, "shared_prefs"), "$name.xml")

    private fun createEncryptedPrefs(name: String): SharedPreferences {
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        return EncryptedSharedPreferences.create(
            context,
            name,
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    }
}

/**
 * AES-256-GCM with one Android Keystore key per account, the account id as additional
 * authenticated data so entries cannot be swapped between accounts. Entry format is a
 * small header (magic, IV length, IV) followed by the ciphertext and its GCM tag.
 */
private class KeystoreAccountCipher : NavidromeAccountCipher {

    override fun encrypt(accountId: String, plaintext: ByteArray): ByteArray {
        val alias = aliasFor(accountId)
        return runCatching { encryptWith(loadKey(alias) ?: createKey(alias), accountId, plaintext) }
            .getOrElse { error ->
                // The saved key can no longer encrypt, for example after invalidation.
                // This path only runs when writing a record the app already holds, so
                // replacing the key and retrying cannot lose a readable entry.
                Timber.w(error, "Navidrome account key unusable; recreating it")
                deleteKey(accountId)
                encryptWith(createKey(alias), accountId, plaintext)
            }
    }

    override fun decrypt(accountId: String, ciphertext: ByteArray): ByteArray {
        val key = loadKey(aliasFor(accountId))
            ?: throw IOException("Navidrome account key is missing")
        if (ciphertext.size <= HEADER_SIZE ||
            !ciphertext.copyOfRange(0, MAGIC.size).contentEquals(MAGIC)
        ) {
            throw IOException("Navidrome account entry has an unknown format")
        }
        val ivLength = ciphertext[MAGIC.size].toInt() and 0xFF
        val ivStart = MAGIC.size + 1
        val cipherStart = ivStart + ivLength
        if (ivLength == 0 || ciphertext.size <= cipherStart) {
            throw IOException("Navidrome account entry is truncated")
        }
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(
            Cipher.DECRYPT_MODE,
            key,
            GCMParameterSpec(GCM_TAG_BITS, ciphertext.copyOfRange(ivStart, cipherStart))
        )
        cipher.updateAAD(aadFor(accountId))
        return cipher.doFinal(ciphertext.copyOfRange(cipherStart, ciphertext.size))
    }

    override fun deleteKey(accountId: String) {
        val keyStore = keyStore()
        val alias = aliasFor(accountId)
        if (keyStore.containsAlias(alias)) {
            keyStore.deleteEntry(alias)
        }
    }

    private fun encryptWith(
        key: SecretKey,
        accountId: String,
        plaintext: ByteArray
    ): ByteArray {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key)
        cipher.updateAAD(aadFor(accountId))
        val iv = cipher.iv
        val encrypted = cipher.doFinal(plaintext)
        return MAGIC + byteArrayOf(iv.size.toByte()) + iv + encrypted
    }

    private fun loadKey(alias: String): SecretKey? =
        keyStore().getKey(alias, null) as? SecretKey

    private fun createKey(alias: String): SecretKey {
        val generator = KeyGenerator.getInstance(
            KeyProperties.KEY_ALGORITHM_AES,
            ANDROID_KEYSTORE
        )
        generator.init(
            KeyGenParameterSpec.Builder(
                alias,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return generator.generateKey()
    }

    private fun keyStore(): KeyStore =
        KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }

    private fun aliasFor(accountId: String): String = "startune_navidrome_account_$accountId"

    private fun aadFor(accountId: String): ByteArray =
        "navidrome-account:$accountId".toByteArray(Charsets.UTF_8)

    private companion object {
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val GCM_TAG_BITS = 128
        val MAGIC = byteArrayOf(
            'S'.code.toByte(), 'T'.code.toByte(), 'N'.code.toByte(), 'A'.code.toByte(), 1
        )
        const val HEADER_SIZE = 6
    }
}
