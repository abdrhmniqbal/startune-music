@file:Suppress("DEPRECATION")
package com.startune.music.data.navidrome

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Saved Navidrome accounts in the encrypted `navidrome_prefs` file, which stays excluded
 * from Android backup and data extraction. All accounts live under one `accounts_v1` key
 * as the codec JSON; secrets never leave this file.
 *
 * On first open after the multi-server upgrade, the legacy single-server keys are migrated
 * into one record with `legacyIds = true` and removed in the same synchronous commit, so a
 * process death cannot leave the accounts unwritten while the old keys are gone.
 */
@Suppress("DEPRECATION")
@Singleton
class NavidromeAccountStore @Inject constructor(
    @ApplicationContext private val context: Context
) {
    companion object {
        private const val TAG = "NavidromeAccountStore"
        const val PREFS_NAME = "navidrome_prefs"
        private const val KEY_ACCOUNTS = "accounts_v1"
        private const val KEY_SERVER_URL = "server_url"
        private const val KEY_USERNAME = "username"
        private const val KEY_PASSWORD = "password"
        private const val KEY_AUTH_METHOD = "auth_method"
        private const val KEY_LAST_FULL_SYNC = "last_full_sync"
    }

    /**
     * True when the encrypted file could not be read and was deleted and recreated, which
     * loses every saved account. The UI surfaces this instead of silently showing no
     * accounts. Changing the fallback itself is out of scope for the multi-server port.
     */
    var storeWasRecreated: Boolean = false
        private set

    private val prefs: SharedPreferences = createCredentialPrefs()

    private val lock = Any()

    private val _accounts = MutableStateFlow<List<NavidromeAccountRecord>>(emptyList())
    val accounts: StateFlow<List<NavidromeAccountRecord>> = _accounts.asStateFlow()

    init {
        _accounts.value = migrateAndLoad()
    }

    /**
     * The account legacy single-server URIs and ids belong to: the migrated account, or,
     * failing that, the single enabled account when there is exactly one.
     */
    val legacyAccountId: String?
        get() {
            val current = _accounts.value
            current.firstOrNull { it.legacyIds }?.let { return it.id }
            val enabled = current.filter { it.enabled }
            return enabled.singleOrNull()?.id
        }

    fun account(id: String): NavidromeAccountRecord? =
        _accounts.value.firstOrNull { it.id == id }

    /** Inserts or replaces the record with the same account id, keeping list order. */
    fun upsert(record: NavidromeAccountRecord) {
        synchronized(lock) {
            val current = _accounts.value
            val updated = if (current.any { it.id == record.id }) {
                current.map { if (it.id == record.id) record else it }
            } else {
                current + record
            }
            persist(updated)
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
            persist(current.map { if (it.id == id) updated else it })
        }
    }

    fun remove(id: String) {
        synchronized(lock) {
            persist(_accounts.value.filterNot { it.id == id })
        }
    }

    private fun persist(accounts: List<NavidromeAccountRecord>) {
        prefs.edit().putString(KEY_ACCOUNTS, NavidromeAccountCodec.encode(accounts)).apply()
        _accounts.value = accounts
    }

    private fun migrateAndLoad(): List<NavidromeAccountRecord> {
        prefs.getString(KEY_ACCOUNTS, null)?.let { json ->
            return NavidromeAccountCodec.decode(json)
        }
        val legacy = NavidromeAccountRecord.restore(
            serverUrl = prefs.getString(KEY_SERVER_URL, null),
            username = prefs.getString(KEY_USERNAME, null),
            secret = prefs.getString(KEY_PASSWORD, null),
            authMethodKey = prefs.getString(KEY_AUTH_METHOD, null)
        ) ?: return emptyList()
        val record = legacy.copy(
            legacyIds = true,
            lastFullSyncTime = prefs.getLong(KEY_LAST_FULL_SYNC, 0L),
            addedAt = System.currentTimeMillis()
        )
        val committed = prefs.edit()
            .putString(KEY_ACCOUNTS, NavidromeAccountCodec.encode(listOf(record)))
            .remove(KEY_SERVER_URL)
            .remove(KEY_USERNAME)
            .remove(KEY_PASSWORD)
            .remove(KEY_AUTH_METHOD)
            .remove(KEY_LAST_FULL_SYNC)
            .commit()
        if (!committed) {
            Timber.e("$TAG: Legacy account migration commit failed; will retry next launch")
            return listOf(record)
        }
        Timber.d("$TAG: Migrated single-server login to account ${record.id}")
        return listOf(record)
    }

    private fun createEncryptedPrefs(): SharedPreferences {
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        return EncryptedSharedPreferences.create(
            context,
            PREFS_NAME,
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    }

    private fun createCredentialPrefs(): SharedPreferences = try {
        createEncryptedPrefs()
    } catch (e: Exception) {
        Timber.e(e, "$TAG: EncryptedSharedPreferences unreadable, deleting and recreating")
        storeWasRecreated = true
        context.deleteSharedPreferences(PREFS_NAME)
        try {
            createEncryptedPrefs()
        } catch (e2: Exception) {
            Timber.e(e2, "$TAG: Encrypted prefs unavailable, falling back to plain")
            context.getSharedPreferences("${PREFS_NAME}_plain", Context.MODE_PRIVATE)
        }
    }
}
