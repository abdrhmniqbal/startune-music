package com.startune.music.data.navidrome

import android.net.Uri
import com.startune.music.data.stream.CloudStreamProxy
import com.startune.music.data.stream.CloudStreamSecurity
import kotlinx.coroutines.CancellationException
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Local HTTP proxy server for streaming Navidrome/Subsonic audio.
 *
 * Resolves `navidrome://<accountId>/<songId>` URIs through the owning account. The proxy
 * route and the stream URL cache are keyed by `<accountId>~<encodedSongId>`, so two
 * accounts holding the same song id never share a cached stream URL, and each stream is
 * only accepted from its own account's server. Legacy URIs without an account resolve to
 * the migrated account.
 */
@Singleton
class NavidromeStreamProxy @Inject constructor(
    private val accounts: NavidromeAccounts,
    okHttpClient: OkHttpClient
) : CloudStreamProxy<String>(okHttpClient) {

    override val allowedHostSuffixes: Set<String>
        get() = accounts.enabledRepositories
            .mapNotNull { it.serverUrl.toHttpUrlOrNull()?.host }
            .toSet()

    override fun allowedHostSuffixesFor(id: String): Set<String> {
        val accountId = parseComposite(id)?.first ?: return emptySet()
        val host = accounts.repository(accountId)?.serverUrl?.toHttpUrlOrNull()?.host
        return host?.let { setOf(it) } ?: emptySet()
    }

    override val cacheExpirationMs = 30L * 60 * 1000

    override val proxyTag = "NavidromeStreamProxy"
    override val routePath = "/navidrome/{songId}"
    override val routeParamName = "songId"
    override val uriScheme = "navidrome"
    override val routePrefix = "/navidrome"

    override fun parseRouteParam(value: String): String? {
        val (accountId, songId) = parseComposite(value) ?: return null
        return composite(accountId, songId)
    }

    override fun validateId(id: String): Boolean {
        val (_, songId) = parseComposite(id) ?: return false
        return CloudStreamSecurity.validateNavidromeSongId(songId)
    }

    override fun formatIdForUrl(id: String): String = id

    override suspend fun resolveStreamUrl(id: String): String? {
        val (accountId, songId) = parseComposite(id) ?: return null
        val repository = accounts.repository(accountId)
            ?.takeIf { it.record.enabled }
            ?: return null
        return try {
            repository.getStreamUrl(songId)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Timber.w(e, "NavidromeStreamProxy: Failed to resolve stream URL for $id")
            null
        }
    }

    override fun extractIdFromUri(uri: Uri): String? {
        val ref = NavidromeSongUri.parse(uri.toString()) ?: return null
        val accountId = ref.resolveAccountId(accounts.legacyAccountId) ?: return null
        return composite(accountId, ref.songId)
    }

    fun resolveNavidromeUri(uriString: String): String? = resolveUri(uriString)

    /** Drops cached stream URLs of one account, after re-login, disable or removal. */
    fun invalidateAccount(accountId: String) {
        invalidateCache { it.startsWith("$accountId~") }
    }

    /**
     * Pre-fetches and caches the real stream URL for a song so the proxy can serve it
     * instantly when ExoPlayer makes its HTTP request.
     */
    suspend fun warmUpStreamUrl(uriString: String) {
        val ref = NavidromeSongUri.parse(uriString) ?: return
        val accountId = ref.resolveAccountId(accounts.legacyAccountId) ?: return
        if (!CloudStreamSecurity.validateNavidromeSongId(ref.songId)) return
        try {
            getOrFetchStreamUrl(composite(accountId, ref.songId))
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Timber.w(e, "warmUpStreamUrl failed for $uriString")
        }
    }

    companion object {
        /** The route and cache key for one song of one account. */
        fun composite(accountId: String, songId: String): String =
            "$accountId~${NavidromeSongUri.encodeId(songId)}"

        /** Splits a composite key into account id and decoded song id. */
        fun parseComposite(value: String): Pair<String, String>? {
            val separator = value.indexOf('~')
            if (separator <= 0) return null
            val accountId = value.substring(0, separator)
            if (!NavidromeAccountKey.isAccountId(accountId)) return null
            val encoded = value.substring(separator + 1).takeIf { it.isNotEmpty() }
                ?: return null
            return accountId to NavidromeSongUri.decodeOrRaw(encoded)
        }
    }
}
