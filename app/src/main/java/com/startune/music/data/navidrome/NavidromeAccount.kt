package com.startune.music.data.navidrome

import com.startune.music.data.navidrome.model.NavidromeAuthMethod
import com.startune.music.data.navidrome.model.NavidromeCredentials
import com.startune.music.data.network.navidrome.ServerCapabilities
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest

/**
 * Identifies one account on one Subsonic-compatible server. Per-account state (credentials,
 * sync markers, cached rows) is stored behind this key.
 *
 * Derived from the normalized server URL and the username. An API key account whose
 * server does not report the key owner has a blank username, so two different keys on
 * the same server without a reported owner would name the same account; the key itself
 * is never part of the identity, because it is a secret.
 */
@JvmInline
value class NavidromeAccountKey(val value: String) {

    /**
     * The account's short id: 16 lowercase hex characters of the key's SHA-256. It goes into song
     * and cover URIs, unified ids and cache names, and is the same on every device for the same
     * server and user, so backups and covers carry over. It is a hash of a URL and a username,
     * not a secret, and must never be treated as a credential.
     */
    val accountId: String
        get() = MessageDigest.getInstance("SHA-256")
            .digest(value.toByteArray(Charsets.UTF_8))
            .take(ACCOUNT_ID_BYTES)
            .joinToString("") { "%02x".format(it) }

    companion object {
        private const val ACCOUNT_ID_BYTES = 8

        fun of(serverUrl: String, username: String): NavidromeAccountKey {
            val url = NavidromeCredentials(serverUrl, username, "").normalizedServerUrl
            return NavidromeAccountKey("$url|${username.trim()}")
        }

        /** Whether [value] has the shape of an [accountId]. */
        fun isAccountId(value: String): Boolean =
            value.length == ACCOUNT_ID_BYTES * 2 && value.all { it in '0'..'9' || it in 'a'..'f' }
    }
}

/**
 * What the user entered on the login screen. [secret] is the password, or the
 * API key when [authMethod] is [NavidromeAuthMethod.API_KEY], in which case
 * [username] may be blank and the server reports the key's owner instead.
 */
data class NavidromeLoginRequest(
    val serverUrl: String,
    val username: String,
    val secret: String,
    val authMethod: NavidromeAuthMethod = NavidromeAuthMethod.TOKEN
) {
    val credentials: NavidromeCredentials
        get() = NavidromeCredentials(serverUrl.trim(), username.trim(), secret)

    val isComplete: Boolean
        get() = credentials.isValidFor(authMethod)
}

/** A signed-in account as shown on the accounts and dashboard screens. Carries no secret. */
data class NavidromeAccountSummary(
    val id: String,
    val serverUrl: String,
    val username: String,
    val authMethod: NavidromeAuthMethod,
    /** The name the user gave the account; null shows [defaultName]. */
    val customName: String? = null,
    val enabled: Boolean = true,
    val legacyIds: Boolean = false,
    val lastFullSyncTime: Long = 0L,
    /** What this account's server supports, when it has been probed. No secret. */
    val capabilities: ServerCapabilities? = null,
    /** Streaming transcoding for this account; original until the user opts in. */
    val transcodeProfile: NavidromeTranscodeProfile = NavidromeTranscodeProfile.ORIGINAL
) {
    val key: NavidromeAccountKey
        get() = NavidromeAccountKey.of(serverUrl, username)

    val defaultName: String
        get() = username.ifBlank { serverHost }

    val displayName: String
        get() = customName?.takeIf { it.isNotBlank() } ?: defaultName

    val serverHost: String
        get() = NavidromeCredentials(serverUrl, "", "").normalizedHttpUrlOrNull?.host ?: serverUrl
}

/**
 * One saved account: credentials and everything the app remembers about it that is not cache
 * rows.
 *
 * @property legacyIds The account migrated from the single-server version. It keeps the unified
 *   song and album ids, app playlist ids and covers it had, so likes, lyrics, playlists, play
 *   history and downloads that point at them stay valid; every other account derives
 *   account-scoped ids.
 * @property musicFolderIds The music folders to sync; empty for all of them.
 * @property catalogComplete Whether the last library catalog pass for this account finished
 *   with a known-complete catalog. The unified rebuild only deletes songs while this holds.
 * @property capabilities What this account's server supports, probed with
 *   `getOpenSubsonicExtensions` and cached here; null until first probed.
 * @property transcodeProfile Streaming transcoding for this account only. Original by
 *   default, so existing playback is unchanged until the user opts in. Offline downloads
 *   never use it; they keep the original file.
 */
data class NavidromeAccountRecord(
    val credentials: NavidromeCredentials,
    val authMethod: NavidromeAuthMethod,
    val customName: String? = null,
    val enabled: Boolean = true,
    val legacyIds: Boolean = false,
    val lastFullSyncTime: Long = 0L,
    val musicFolderIds: Set<String> = emptySet(),
    val addedAt: Long = 0L,
    val catalogComplete: Boolean = false,
    val capabilities: ServerCapabilities? = null,
    val transcodeProfile: NavidromeTranscodeProfile = NavidromeTranscodeProfile.ORIGINAL
) {
    val key: NavidromeAccountKey
        get() = NavidromeAccountKey.of(credentials.normalizedServerUrl, credentials.username)

    val id: String
        get() = key.accountId

    fun toSummary(): NavidromeAccountSummary = NavidromeAccountSummary(
        id = id,
        serverUrl = credentials.normalizedServerUrl,
        username = credentials.username,
        authMethod = authMethod,
        customName = customName,
        enabled = enabled,
        legacyIds = legacyIds,
        lastFullSyncTime = lastFullSyncTime,
        capabilities = capabilities,
        transcodeProfile = transcodeProfile
    )

    companion object {
        /**
         * Rebuilds a saved account from stored fields. Returns null when a required field is
         * missing or the URL is no longer allowed, for example plain HTTP to a remote host.
         */
        fun restore(
            serverUrl: String?,
            username: String?,
            secret: String?,
            authMethodKey: String?
        ): NavidromeAccountRecord? {
            val credentials = NavidromeCredentials(
                serverUrl.orEmpty(),
                username.orEmpty(),
                secret.orEmpty()
            )
            val authMethod = NavidromeAuthMethod.fromStorageKey(authMethodKey)
            if (!credentials.isValidFor(authMethod)) return null
            if (credentials.connectionValidationError() != null) return null
            return NavidromeAccountRecord(
                credentials = credentials.copy(serverUrl = credentials.normalizedServerUrl),
                authMethod = authMethod
            )
        }
    }
}

/**
 * A saved account whose stored credentials could not be read, for example because its
 * encrypted entry was corrupted or its key was invalidated. Only the non-secret hints from
 * the account index survive, which is enough to name the account in the UI and to preserve
 * its identity flags if the user signs in again. Other accounts are unaffected.
 */
data class NavidromeCorruptAccount(
    val id: String,
    val serverUrl: String? = null,
    val username: String? = null,
    val customName: String? = null,
    val enabled: Boolean = true,
    val legacyIds: Boolean = false
) {
    val serverHost: String?
        get() = serverUrl?.let {
            NavidromeCredentials(it, "", "").normalizedHttpUrlOrNull?.host
        }

    /** Best available label; null when even the index hints are gone. */
    val displayName: String?
        get() = customName?.takeIf { it.isNotBlank() }
            ?: username?.takeIf { it.isNotBlank() }
            ?: serverHost
}

/** JSON form of the saved accounts. Entries that no longer restore are dropped. */
internal object NavidromeAccountCodec {
    private const val KEY_SERVER_URL = "serverUrl"
    private const val KEY_USERNAME = "username"
    private const val KEY_SECRET = "secret"
    private const val KEY_AUTH_METHOD = "authMethod"
    private const val KEY_NAME = "name"
    private const val KEY_ENABLED = "enabled"
    private const val KEY_LEGACY_IDS = "legacyIds"
    private const val KEY_LAST_FULL_SYNC = "lastFullSync"
    private const val KEY_MUSIC_FOLDERS = "musicFolders"
    private const val KEY_ADDED_AT = "addedAt"
    private const val KEY_CATALOG_COMPLETE = "catalogComplete"
    private const val KEY_CAPABILITIES = "capabilities"
    private const val KEY_TRANSCODE_FORMAT = "transcodeFormat"
    private const val KEY_TRANSCODE_BITRATE = "transcodeBitRate"

    fun encode(accounts: List<NavidromeAccountRecord>): String = JSONArray().apply {
        accounts.forEach { account -> put(encodeObject(account)) }
    }.toString()

    /** JSON form of one account, the unit stored in its own encrypted entry. */
    fun encodeOne(account: NavidromeAccountRecord): String =
        encodeObject(account).toString()

    private fun encodeObject(account: NavidromeAccountRecord): JSONObject =
        JSONObject().apply {
            put(KEY_SERVER_URL, account.credentials.normalizedServerUrl)
            put(KEY_USERNAME, account.credentials.username)
            put(KEY_SECRET, account.credentials.password)
            put(KEY_AUTH_METHOD, account.authMethod.name)
            account.customName?.let { put(KEY_NAME, it) }
            put(KEY_ENABLED, account.enabled)
            put(KEY_LEGACY_IDS, account.legacyIds)
            put(KEY_LAST_FULL_SYNC, account.lastFullSyncTime)
            put(KEY_MUSIC_FOLDERS, JSONArray(account.musicFolderIds.sorted()))
            put(KEY_ADDED_AT, account.addedAt)
            put(KEY_CATALOG_COMPLETE, account.catalogComplete)
            account.capabilities?.let { put(KEY_CAPABILITIES, it.toJson()) }
            put(KEY_TRANSCODE_FORMAT, account.transcodeProfile.format.storageKey)
            put(KEY_TRANSCODE_BITRATE, account.transcodeProfile.bitRateKbps)
        }

    fun decode(json: String?): List<NavidromeAccountRecord> {
        if (json.isNullOrBlank()) return emptyList()
        val array = runCatching { JSONArray(json) }.getOrNull() ?: return emptyList()
        val seen = HashSet<String>()
        return (0 until array.length()).mapNotNull { index ->
            val obj = array.optJSONObject(index) ?: return@mapNotNull null
            decodeObject(obj)?.takeIf { seen.add(it.id) }
        }
    }

    /** One account from its own entry; null when the entry no longer restores. */
    fun decodeOne(json: String?): NavidromeAccountRecord? {
        if (json.isNullOrBlank()) return null
        val obj = runCatching { JSONObject(json) }.getOrNull() ?: return null
        return decodeObject(obj)
    }

    private fun decodeObject(obj: JSONObject): NavidromeAccountRecord? {
        val restored = NavidromeAccountRecord.restore(
            serverUrl = obj.optString(KEY_SERVER_URL),
            username = obj.optString(KEY_USERNAME),
            secret = obj.optString(KEY_SECRET),
            authMethodKey = obj.optString(KEY_AUTH_METHOD)
        ) ?: return null
        val folders = obj.optJSONArray(KEY_MUSIC_FOLDERS)
        return restored.copy(
            customName = obj.optString(KEY_NAME).ifBlank { null },
            enabled = obj.optBoolean(KEY_ENABLED, true),
            legacyIds = obj.optBoolean(KEY_LEGACY_IDS, false),
            lastFullSyncTime = obj.optLong(KEY_LAST_FULL_SYNC, 0L),
            musicFolderIds = folders?.let { list ->
                (0 until list.length()).mapNotNullTo(LinkedHashSet()) {
                    list.optString(it).ifBlank { null }
                }
            }.orEmpty(),
            addedAt = obj.optLong(KEY_ADDED_AT, 0L),
            catalogComplete = obj.optBoolean(KEY_CATALOG_COMPLETE, false),
            capabilities = ServerCapabilities.fromJson(obj.optString(KEY_CAPABILITIES)),
            transcodeProfile = NavidromeTranscodeProfile.of(
                obj.optString(KEY_TRANSCODE_FORMAT),
                if (obj.has(KEY_TRANSCODE_BITRATE)) obj.optInt(KEY_TRANSCODE_BITRATE) else null
            )
        )
    }
}
