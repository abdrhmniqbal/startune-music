package com.startune.music.data.network.navidrome

import com.startune.music.data.navidrome.model.NavidromeAuthMethod
import com.startune.music.data.navidrome.model.NavidromeCredentials
import com.startune.music.data.navidrome.model.NavidromePlayQueue
import com.startune.music.data.navidrome.model.NavidromeArtist
import com.startune.music.data.navidrome.model.NavidromePlaylist
import com.startune.music.data.navidrome.model.NavidromeSong
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import timber.log.Timber
import java.security.MessageDigest
import java.util.UUID
import java.util.concurrent.TimeUnit

/**
 * Navidrome/Subsonic API client.
 *
 * Implements the Subsonic API protocol with token-based authentication, falling back
 * to password authentication for servers that reject tokens (see [NavidromeAuthMethod]).
 * Compatible with Navidrome, Gonic, Airsonic, Nextcloud Music, and other
 * Subsonic-compatible servers.
 *
 * API Reference: http://www.subsonic.org/pages/api.jsp
 */
/**
 * One instance per Navidrome account, created by the accounts manager. Credentials and the
 * active auth method are instance state, so accounts never share a client.
 */
class NavidromeApiService(
    baseOkHttpClient: OkHttpClient
) {

    companion object {
        private const val TAG = "NavidromeApi"
        private const val API_VERSION = "1.16.1"
        private const val DEFAULT_CLIENT_ID = "Startune"
        private const val DEFAULT_FORMAT = "json"
    }

    @Volatile
    private var credentials: NavidromeCredentials? = null

    @Volatile
    private var authMethod: NavidromeAuthMethod = NavidromeAuthMethod.TOKEN

    /**
     * Notified when the client switches auth method after a server rejection, so the
     * choice can be persisted and reused on the next launch instead of re-discovered.
     */
    @Volatile
    var onAuthMethodChanged: ((NavidromeAuthMethod) -> Unit)? = null

    @Volatile
    private var capabilities: ServerCapabilities? = null

    private val capabilitiesMutex = Mutex()

    /** Notified when newly fetched [ServerCapabilities] differ from the cached ones. */
    @Volatile
    var onCapabilitiesChanged: ((ServerCapabilities) -> Unit)? = null

    private val okHttpClient: OkHttpClient = baseOkHttpClient.newBuilder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .build()

    /**
     * Set the server credentials for API calls.
     *
     * @param authMethod The auth method to start with. Pass the previously discovered
     *   method for a known server; [NavidromeAuthMethod.TOKEN] servers that reject
     *   tokens are detected on the first request.
     */
    fun setCredentials(
        credentials: NavidromeCredentials,
        authMethod: NavidromeAuthMethod = NavidromeAuthMethod.TOKEN,
        capabilities: ServerCapabilities? = null
    ) {
        this.credentials = credentials
        this.authMethod = authMethod
        this.capabilities = capabilities
        Timber.d("$TAG: Credentials set for server: ${credentials.normalizedServerUrl}, user: ${credentials.username}, auth: $authMethod")
    }

    /**
     * Clear the stored credentials.
     */
    fun clearCredentials() {
        this.credentials = null
        this.authMethod = NavidromeAuthMethod.TOKEN
        this.capabilities = null
        Timber.d("$TAG: Credentials cleared")
    }

    /**
     * The auth method currently in use, after any server-driven fallback.
     */
    val activeAuthMethod: NavidromeAuthMethod
        get() = authMethod

    /**
     * Check if credentials are configured.
     */
    fun hasCredentials(): Boolean = credentials?.isValidFor(authMethod) == true

    /**
     * Get the current server URL.
     */
    fun getServerUrl(): String? = credentials?.normalizedServerUrl

    /** The cached capabilities, without any network call. */
    val cachedCapabilities: ServerCapabilities?
        get() = capabilities

    /** Replaces the cached capabilities, for example after a record refresh. */
    fun updateCachedCapabilities(capabilities: ServerCapabilities?) {
        this.capabilities = capabilities
    }

    /** Whether the cached capabilities list [extension] at [minVersion] or newer. */
    fun supports(extension: String, minVersion: Int = 1): Boolean =
        capabilities?.supports(extension, minVersion) == true

    /**
     * The server's capabilities: cached, or fetched with `ping` plus
     * `getOpenSubsonicExtensions` when unknown or when [forceRefresh]. A
     * plain Subsonic server answers the ping envelope without OpenSubsonic
     * fields and has no extension list, which reads as no extensions, so
     * every capability check fails safe to plain Subsonic behavior.
     */
    suspend fun serverCapabilities(
        forceRefresh: Boolean = false
    ): Result<ServerCapabilities> {
        capabilities?.takeIf { !forceRefresh }?.let { return Result.success(it) }
        return capabilitiesMutex.withLock {
            capabilities?.takeIf { !forceRefresh }?.let { return@withLock Result.success(it) }
            val forCredentials = credentials
            fetchCapabilities().onSuccess { fetched ->
                if (credentials !== forCredentials) return@onSuccess
                val previous = capabilities
                capabilities = fetched
                if (fetched != previous) onCapabilitiesChanged?.invoke(fetched)
            }
        }
    }

    private suspend fun fetchCapabilities(): Result<ServerCapabilities> {
        val envelope = requestAndParse("ping").getOrElse { return Result.failure(it) }
        val openSubsonic = envelope.optBoolean("openSubsonic", false)
        val extensions = if (openSubsonic) {
            getOpenSubsonicExtensions().getOrElse { error ->
                // A server that flags OpenSubsonic but lacks the endpoint
                // supports no extensions; anything else is a real failure.
                if (error is SubsonicApiException) emptyMap() else return Result.failure(error)
            }
        } else {
            emptyMap()
        }
        return Result.success(capabilitiesFromEnvelope(envelope, extensions))
    }

    /**
     * Reads a server's capabilities without credentials, for the login
     * screen, for example to offer API key auth only where the server
     * advertises it. The `ping` envelope carries `openSubsonic`, `type` and
     * `serverVersion` even when it reports the missing credentials, and
     * `getOpenSubsonicExtensions` needs no auth. Does not change this
     * client's state.
     */
    suspend fun probeServer(serverUrl: String): Result<ServerCapabilities> =
        withContext(Dispatchers.IO) {
            try {
                val baseUrl = NavidromeCredentials(serverUrl, "", "").normalizedServerUrl
                val envelope = readEnvelope(executeUnauthenticated(baseUrl, "ping"))
                val openSubsonic = envelope.optBoolean("openSubsonic", false)
                val extensions = if (openSubsonic) {
                    try {
                        val response = readEnvelope(
                            executeUnauthenticated(baseUrl, "getOpenSubsonicExtensions")
                        )
                        parseOpenSubsonicExtensions(
                            response.optJSONArray("openSubsonicExtensions")
                        )
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        if (e is SubsonicApiException) emptyMap() else throw e
                    }
                } else {
                    emptyMap()
                }
                Result.success(capabilitiesFromEnvelope(envelope, extensions))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    private fun executeUnauthenticated(baseUrl: String, endpoint: String): String {
        val url = "$baseUrl/rest/$endpoint.view".toHttpUrl().newBuilder()
            .addQueryParameter("v", API_VERSION)
            .addQueryParameter("c", DEFAULT_CLIENT_ID)
            .addQueryParameter("f", DEFAULT_FORMAT)
            .build()
        val request = Request.Builder()
            .url(url)
            .header("Accept", "application/json")
            .header("User-Agent", "Startune/${API_VERSION}")
            .get()
            .build()
        return okHttpClient.newCall(request).execute().use { response ->
            val body = response.body.string()
            if (!response.isSuccessful) {
                throw Exception("HTTP ${response.code}: ${response.message}")
            }
            body
        }
    }

    /**
     * The envelope of an unauthenticated response. Unlike [parseResponse]
     * this keeps a `status="failed"` envelope, because the unauthenticated
     * ping fails with missing credentials while still naming the server.
     */
    private fun readEnvelope(raw: String): JSONObject {
        val root = JSONObject(raw)
        return root.optJSONObject("subsonic-response")
            ?: throw Exception("Invalid response: missing subsonic-response")
    }

    private fun capabilitiesFromEnvelope(
        envelope: JSONObject,
        extensions: Map<String, List<Int>>
    ) = ServerCapabilities(
        openSubsonic = envelope.optBoolean("openSubsonic", false),
        type = envelope.optString("type").ifEmpty { null },
        serverVersion = envelope.optString("serverVersion").ifEmpty { null },
        apiVersion = envelope.optString("version").ifEmpty { null },
        extensions = extensions
    )

    /** `getOpenSubsonicExtensions`: extension name to supported versions. */
    suspend fun getOpenSubsonicExtensions(): Result<Map<String, List<Int>>> =
        requestAndParse("getOpenSubsonicExtensions").map { response ->
            parseOpenSubsonicExtensions(response.optJSONArray("openSubsonicExtensions"))
        }

    /**
     * Adds the credential parameters for [method]: `u` plus token or
     * password parameters, or the `apiKey` parameter alone. Sending `u`
     * together with an API key is Subsonic error 43, so the username is
     * left out entirely for API key accounts. The secret itself is never
     * logged; URLs built here stay out of the logs.
     */
    private fun okhttp3.HttpUrl.Builder.addAuthParams(
        cred: NavidromeCredentials,
        method: NavidromeAuthMethod
    ) {
        if (method != NavidromeAuthMethod.API_KEY) {
            addQueryParameter("u", cred.username)
        }
        subsonicAuthParams(cred.password, method).forEach { (key, value) ->
            addQueryParameter(key, value)
        }
    }

    /**
     * Build a URL with authentication parameters for a Subsonic API endpoint.
     */
    private fun buildApiUrl(
        endpoint: String,
        extraParams: List<Pair<String, String>> = emptyList(),
        method: NavidromeAuthMethod = authMethod
    ): String {
        val cred = credentials ?: throw IllegalStateException("No credentials configured")

        val baseUrl = "${cred.normalizedServerUrl}/rest/$endpoint.view"

        val urlBuilder = baseUrl.toHttpUrl().newBuilder()
        urlBuilder.addAuthParams(cred, method)

        urlBuilder
            .addQueryParameter("v", API_VERSION)
            .addQueryParameter("c", cred.clientId.ifBlank { DEFAULT_CLIENT_ID })
            .addQueryParameter("f", DEFAULT_FORMAT)

        // Ordered pairs, not a map: several endpoints repeat a parameter, for
        // example star with many id values or savePlayQueue with many id values.
        extraParams.forEach { (key, value) ->
            urlBuilder.addQueryParameter(key, value)
        }

        return urlBuilder.build().toString()
    }

    /**
     * Make a GET request to a Subsonic API endpoint.
     *
     * @param endpoint The API endpoint name (without .view suffix)
     * @param params Additional query parameters
     * @return The raw JSON response as a string
     */
    private suspend fun request(
        endpoint: String,
        params: List<Pair<String, String>> = emptyList(),
        method: NavidromeAuthMethod = authMethod
    ): Result<String> {
        return withContext(Dispatchers.IO) {
            try {
                val url = buildApiUrl(endpoint, params, method)
                Timber.d("$TAG: >>> GET $endpoint")

                val request = Request.Builder()
                    .url(url)
                    .header("Accept", "application/json")
                    .header("User-Agent", "Startune/${API_VERSION}")
                    .get()
                    .build()

                okHttpClient.newCall(request).execute().use { response ->
                    val code = response.code
                    val body = response.body.string()

                    if (!response.isSuccessful) {
                        Timber.w("$TAG: <<< HTTP $code for $endpoint")
                        return@withContext Result.failure(Exception("HTTP $code: ${response.message}"))
                    }

                    Timber.d("$TAG: <<< HTTP $code for $endpoint, body length: ${body.length}")
                    Result.success(body)
                }
            } catch (e: Exception) {
                Timber.e(e, "$TAG: !!! FAILED GET $endpoint")
                Result.failure(e)
            }
        }
    }

    /**
     * Parse and validate a Subsonic API JSON response.
     * Subsonic responses are wrapped in a "subsonic-response" object.
     *
     * @return The "subsonic-response" JSON object, or an error
     */
    private fun parseResponse(raw: String): Result<JSONObject> {
        return try {
            val root = JSONObject(raw)
            val subsonicResponse = root.optJSONObject("subsonic-response")
                ?: return Result.failure(Exception("Invalid response: missing subsonic-response"))

            val status = subsonicResponse.optString("status", "failed")
            if (status != "ok") {
                val error = subsonicResponse.optJSONObject("error")
                val code = error?.optInt("code", -1) ?: -1
                val message = error?.optString("message", "Unknown error") ?: "Unknown error"
                return Result.failure(SubsonicApiException(code, message))
            }

            Result.success(subsonicResponse)
        } catch (e: Exception) {
            Timber.e(e, "$TAG: Failed to parse response")
            Result.failure(e)
        }
    }

    /**
     * Make a request and parse the response.
     *
     * Servers that store only password hashes (Nextcloud/ownCloud Music) reject the
     * token/salt parameters instead of checking them, so a single rejection switches
     * this client to password auth for the rest of the session and retries once.
     */
    private suspend fun requestAndParse(
        endpoint: String,
        params: Map<String, String> = emptyMap()
    ): Result<JSONObject> = requestAndParse(endpoint, params.toList())

    private suspend fun requestAndParse(
        endpoint: String,
        params: List<Pair<String, String>>
    ): Result<JSONObject> {
        val method = authMethod
        val result = requestParsed(endpoint, params, method)

        val error = result.exceptionOrNull()
        if (error is SubsonicApiException && shouldFallBackToPasswordAuth(error, method)) {
            Timber.w("$TAG: Server rejected token auth (${error.message}), retrying with password auth")
            authMethod = NavidromeAuthMethod.PASSWORD
            onAuthMethodChanged?.invoke(NavidromeAuthMethod.PASSWORD)
            return requestParsed(endpoint, params, NavidromeAuthMethod.PASSWORD)
        }

        return result
    }

    private suspend fun requestParsed(
        endpoint: String,
        params: List<Pair<String, String>>,
        method: NavidromeAuthMethod
    ): Result<JSONObject> {
        return request(endpoint, params, method).fold(
            onSuccess = { parseResponse(it) },
            onFailure = { Result.failure(it) }
        )
    }

    /**
     * Ping the server to test connectivity and authentication.
     */
    suspend fun ping(): Result<Boolean> {
        return requestAndParse("ping").map { true }
    }

    /**
     * OpenSubsonic `tokenInfo`, part of `apiKeyAuthentication`: the user an
     * API key belongs to, or null when the server did not say.
     */
    suspend fun getTokenInfoUsername(): Result<String?> =
        requestAndParse("tokenInfo").map { response ->
            response.optJSONObject("tokenInfo")
                ?.optString("username")
                ?.ifEmpty { null }
        }

    /**
     * Get server license information.
     */
    suspend fun getLicense(): Result<JSONObject> {
        return requestAndParse("getLicense")
    }

    /**
     * Get all music folders (libraries) configured on the server.
     */
    suspend fun getMusicFolders(): Result<List<JSONObject>> {
        return requestAndParse("getMusicFolders").map { response ->
            val folders = response.optJSONObject("musicFolders")?.optJSONArray("musicFolder")
            (0 until (folders?.length() ?: 0)).mapNotNull { folders?.optJSONObject(it) }
        }
    }

    /**
     * Get all artists.
     * Uses getArtists (ID3 tags) for better metadata.
     */
    suspend fun getArtists(musicFolderId: String? = null): Result<List<JSONObject>> {
        val params = musicFolderId?.let { mapOf("musicFolderId" to it) } ?: emptyMap()
        return requestAndParse("getArtists", params).map { response ->
            val artists = response.optJSONObject("artists")?.optJSONArray("index")
            val result = mutableListOf<JSONObject>()
            (0 until (artists?.length() ?: 0)).forEach { i ->
                val index = artists?.optJSONObject(i)
                val artistArray = index?.optJSONArray("artist")
                (0 until (artistArray?.length() ?: 0)).forEach { j ->
                    artistArray?.optJSONObject(j)?.let { result.add(it) }
                }
            }
            result
        }
    }

    /**
     * Get albums by an artist.
     */
    suspend fun getArtist(id: String): Result<JSONObject> {
        return requestAndParse("getArtist", mapOf("id" to id))
    }

    /**
     * Get albums list.
     * Uses getAlbumList2 (ID3 tags) for better metadata.
     *
     * @param type One of: random, newest, highest, frequent, recent, alphabeticalByName,
     *             alphabeticalByArtist, starred, byGenre, byYear
     * @param size Number of albums to return (default 10, max 500)
     * @param offset Offset for pagination
     * @param musicFolderId Filter by music folder
     */
    suspend fun getAlbumList(
        type: String = "newest",
        size: Int = 50,
        offset: Int = 0,
        musicFolderId: String? = null
    ): Result<List<JSONObject>> {
        val params = mutableMapOf(
            "type" to type,
            "size" to size.toString(),
            "offset" to offset.toString()
        )
        musicFolderId?.let { params["musicFolderId"] = it }

        return requestAndParse("getAlbumList2", params).map { response ->
            val albums = response.optJSONObject("albumList2")?.optJSONArray("album")
            (0 until (albums?.length() ?: 0)).mapNotNull { albums?.optJSONObject(it) }
        }
    }

    /**
     * Get songs in an album.
     */
    suspend fun getAlbum(id: String): Result<List<JSONObject>> {
        return requestAndParse("getAlbum", mapOf("id" to id)).map { response ->
            val songs = response.optJSONObject("album")?.optJSONArray("song")
            (0 until (songs?.length() ?: 0)).mapNotNull { songs?.optJSONObject(it) }
        }
    }

    /**
     * Get song details.
     */
    suspend fun getSong(id: String): Result<JSONObject> {
        return requestAndParse("getSong", mapOf("id" to id))
    }

    /**
     * Get all playlists.
     */
    suspend fun getPlaylists(): Result<List<JSONObject>> {
        return requestAndParse("getPlaylists").map { response ->
            val playlistsContainer = response.optJSONObject("playlists")
            val playlists = playlistsContainer?.optJSONArray("playlist")
            
            if (playlists == null) {
                val topLevelPlaylists = response.optJSONArray("playlist")
                if (topLevelPlaylists != null) {
                    return@map (0 until topLevelPlaylists.length()).mapNotNull { topLevelPlaylists.optJSONObject(it) }
                }
                return@map emptyList<JSONObject>()
            }
            
            (0 until (playlists.length())).mapNotNull { playlists.optJSONObject(it) }
        }
    }

    /**
     * Get playlist details with songs.
     */
    suspend fun getPlaylist(id: String): Result<Pair<JSONObject, List<JSONObject>>> {
        return requestAndParse("getPlaylist", mapOf("id" to id)).map { response ->
            val playlist = response.optJSONObject("playlist") ?: JSONObject()
            val songs = playlist.optJSONArray("entry")
            
            if (songs == null) {
                val altSongs = playlist.optJSONArray("song")
                if (altSongs != null) {
                    val songList = (0 until altSongs.length()).mapNotNull { altSongs.optJSONObject(it) }
                    return@map Pair(playlist, songList)
                }
                return@map Pair(playlist, emptyList<JSONObject>())
            }
            
            val songList = (0 until songs.length()).mapNotNull { songs.optJSONObject(it) }
            Pair(playlist, songList)
        }
    }

    /** Creates a playlist; returns it when the server reports it (API 1.14 and later). */
    suspend fun createPlaylist(
        name: String,
        songIds: List<String> = emptyList()
    ): Result<NavidromePlaylist?> =
        requestAndParse("createPlaylist", listOf("name" to name) + songIds.map { "songId" to it })
            .map { response ->
                response.optJSONObject("playlist")?.let(NavidromeResponseParser::parsePlaylist)
            }

    /** Replaces every song of [playlistId] through createPlaylist with a playlist id. */
    suspend fun replacePlaylistSongs(
        playlistId: String,
        songIds: List<String>
    ): Result<NavidromePlaylist?> =
        requestAndParse(
            "createPlaylist",
            listOf("playlistId" to playlistId) + songIds.map { "songId" to it }
        ).map { response ->
            response.optJSONObject("playlist")?.let(NavidromeResponseParser::parsePlaylist)
        }

    /**
     * Updates a playlist: rename, add songs, or remove songs by their 0-based
     * positions in the playlist as it was before this call.
     */
    suspend fun updatePlaylist(
        playlistId: String,
        name: String? = null,
        songIdsToAdd: List<String> = emptyList(),
        songIndexesToRemove: List<Int> = emptyList()
    ): Result<Unit> {
        val params = buildList {
            add("playlistId" to playlistId)
            name?.let { add("name" to it) }
            songIdsToAdd.forEach { add("songIdToAdd" to it) }
            songIndexesToRemove.forEach { add("songIndexToRemove" to it.toString()) }
        }
        return requestAndParse("updatePlaylist", params).map { Unit }
    }

    /** Deletes a playlist on the server. */
    suspend fun deletePlaylist(playlistId: String): Result<Unit> =
        requestAndParse("deletePlaylist", mapOf("id" to playlistId)).map { Unit }

    /**
     * Search for songs, albums, and artists.
     * Uses search3 (ID3 tags) for better metadata.
     *
     * @param query Search query
     * @param artistCount Max artists to return
     * @param albumCount Max albums to return
     * @param songCount Max songs to return
     */
    suspend fun search3(
        query: String,
        artistCount: Int = 10,
        albumCount: Int = 20,
        songCount: Int = 30
    ): Result<JSONObject> {
        val params = mapOf(
            "query" to query,
            "artistCount" to artistCount.toString(),
            "albumCount" to albumCount.toString(),
            "songCount" to songCount.toString()
        )
        return requestAndParse("search3", params)
    }

    /**
     * Search for songs only.
     */
    suspend fun searchSongs(query: String, count: Int = 30): Result<List<JSONObject>> {
        return search3(query, artistCount = 0, albumCount = 0, songCount = count).map { response ->
            val searchResult = response.optJSONObject("searchResult3")
            val songs = searchResult?.optJSONArray("song")
            (0 until (songs?.length() ?: 0)).mapNotNull { songs?.optJSONObject(it) }
        }
    }

    /**
     * Search for albums only.
     */
    suspend fun searchAlbums(query: String, count: Int = 20): Result<List<JSONObject>> {
        return search3(query, artistCount = 0, albumCount = count, songCount = 0).map { response ->
            val searchResult = response.optJSONObject("searchResult3")
            val albums = searchResult?.optJSONArray("album")
            (0 until (albums?.length() ?: 0)).mapNotNull { albums?.optJSONObject(it) }
        }
    }

    /**
     * Search for artists only.
     */
    suspend fun searchArtists(query: String, count: Int = 10): Result<List<JSONObject>> {
        return search3(query, artistCount = count, albumCount = 0, songCount = 0).map { response ->
            val searchResult = response.optJSONObject("searchResult3")
            val artists = searchResult?.optJSONArray("artist")
            (0 until (artists?.length() ?: 0)).mapNotNull { artists?.optJSONObject(it) }
        }
    }

    /**
     * Saves the play queue on the server with repeated id parameters. The current
     * song is named by id, the standard Subsonic form every server accepts.
     */
    suspend fun savePlayQueue(
        songIds: List<String>,
        currentId: String? = null,
        positionMs: Long? = null
    ): Result<Unit> {
        val params = buildList {
            songIds.forEach { add("id" to it) }
            currentId?.let { add("current" to it) }
            positionMs?.let { add("position" to it.coerceAtLeast(0L).toString()) }
        }
        return requestAndParse("savePlayQueue", params).map { Unit }
    }

    /** The play queue saved on the server, or null when the server has none. */
    suspend fun getPlayQueue(): Result<NavidromePlayQueue?> =
        requestAndParse("getPlayQueue").map { response -> parsePlayQueue(response) }

    /**
     * Build a streaming URL for a song.
     * This returns a URL that can be passed directly to ExoPlayer.
     *
     * @param songId The song ID
     * @param maxBitRate Maximum bitrate in kbps (0 = no limit)
     * @param format Target format (e.g., "mp3", "raw")
     */
    fun getStreamUrl(
        songId: String,
        maxBitRate: Int = 0,
        format: String? = null,
        estimateContentLength: Boolean = false
    ): String {
        val cred = credentials ?: throw IllegalStateException("No credentials configured")

        val urlBuilder = "${cred.normalizedServerUrl}/rest/stream.view".toHttpUrl().newBuilder()
        urlBuilder.addAuthParams(cred, authMethod)

        urlBuilder
            .addQueryParameter("v", API_VERSION)
            .addQueryParameter("c", cred.clientId.ifBlank { DEFAULT_CLIENT_ID })
            .addQueryParameter("id", songId)

        if (maxBitRate > 0) {
            urlBuilder.addQueryParameter("maxBitRate", maxBitRate.toString())
        }
        if (format != null) {
            urlBuilder.addQueryParameter("format", format)
        }
        if (estimateContentLength) {
            urlBuilder.addQueryParameter("estimateContentLength", "true")
        }

        return urlBuilder.build().toString()
    }

    /**
     * Build a download URL for a song.
     * This returns the original file via the Subsonic download endpoint, with no
     * transcoding, so an offline copy is the same file the server stores.
     *
     * @param songId The song ID
     */
    fun getDownloadUrl(songId: String): String {
        val cred = credentials ?: throw IllegalStateException("No credentials configured")

        val urlBuilder = "${cred.normalizedServerUrl}/rest/download.view".toHttpUrl().newBuilder()
        urlBuilder.addAuthParams(cred, authMethod)

        return urlBuilder
            .addQueryParameter("v", API_VERSION)
            .addQueryParameter("c", cred.clientId.ifBlank { DEFAULT_CLIENT_ID })
            .addQueryParameter("id", songId)
            .build()
            .toString()
    }

    /**
     * Build a cover art URL.
     *
     * @param coverArtId The cover art ID (usually same as song/album ID)
     * @param size Desired size in pixels
     */
    fun getCoverArtUrl(coverArtId: String, size: Int = 500): String {
        val cred = credentials ?: throw IllegalStateException("No credentials configured")

        val urlBuilder = "${cred.normalizedServerUrl}/rest/getCoverArt.view"
            .toHttpUrl().newBuilder()
        urlBuilder.addAuthParams(cred, authMethod)

        return urlBuilder
            .addQueryParameter("v", API_VERSION)
            .addQueryParameter("c", cred.clientId.ifBlank { DEFAULT_CLIENT_ID })
            .addQueryParameter("id", coverArtId)
            .apply {
                if (size > 0) addQueryParameter("size", size.toString())
            }
            .build()
            .toString()
    }

    /**
     * Get lyrics for a song.
     * Note: Not all servers support this endpoint.
     */
    suspend fun getLyrics(artist: String? = null, title: String? = null): Result<String> {
        val params = mutableMapOf<String, String>()
        artist?.let { params["artist"] = it }
        title?.let { params["title"] = it }

        return requestAndParse("getLyrics", params).map { response ->
            response.optJSONObject("lyrics")?.optString("value", "") ?: ""
        }
    }

    /**
     * Every structured lyrics entry for a song (OpenSubsonic `songLyrics`).
     * Pass [enhanced] only when the server lists `songLyrics` version 2; it
     * adds `kind`, `line.end` and cue timing.
     */
    suspend fun getLyricsBySongId(
        songId: String,
        enhanced: Boolean = false
    ): Result<List<SubsonicStructuredLyrics>> {
        val params = buildList {
            add("id" to songId)
            if (enhanced) add("enhanced" to "true")
        }
        return requestAndParse("getLyricsBySongId", params)
            .map(NavidromeResponseParser::parseLyricsList)
    }

    /**
     * Lyrics for a song from whatever this account's server offers: the
     * structured entries when `songLyrics` is listed (enhanced for v2),
     * otherwise, or when that yields nothing, legacy `getLyrics` by artist
     * and title as one unsynced entry. Pass a null [artist] or [title] to
     * skip the legacy fallback, for example on Navidrome, whose structured
     * endpoint already returns everything the legacy one could find.
     * Capability probing is cached per account and fails safe to legacy.
     */
    suspend fun getSongLyrics(
        songId: String,
        artist: String?,
        title: String?
    ): Result<List<SubsonicStructuredLyrics>> {
        val source = serverCapabilities().getOrNull()?.lyricsSource
            ?: SubsonicLyricsSource.LEGACY
        if (source != SubsonicLyricsSource.LEGACY) {
            val structured = getLyricsBySongId(
                songId,
                enhanced = source == SubsonicLyricsSource.STRUCTURED_ENHANCED
            )
            val entries = structured.getOrNull()
            if (!entries.isNullOrEmpty()) return structured
            if (artist.isNullOrBlank() || title.isNullOrBlank()) return structured
        }
        if (artist.isNullOrBlank() || title.isNullOrBlank()) {
            return Result.success(emptyList())
        }
        return getLyrics(artist, title).map { text ->
            listOfNotNull(legacyLyricsEntry(text))
        }
    }

    /**
     * Reports playback timeline state for a song.
     * OpenSubsonic extension: playbackReport
     */
    suspend fun reportPlayback(
        mediaId: String,
        mediaType: String = "song",
        positionMs: Long,
        state: String,
        playbackRate: Float = 1.0f,
        ignoreScrobble: Boolean = false
    ): Result<Unit> {
        val params = mutableMapOf<String, String>()
        params["mediaId"] = mediaId
        params["mediaType"] = mediaType
        params["positionMs"] = positionMs.toString()
        params["state"] = state
        params["playbackRate"] = playbackRate.toString()
        params["ignoreScrobble"] = ignoreScrobble.toString()
        return requestAndParse("reportPlayback", params).map { Unit }
    }

    /**
     * Standard Subsonic scrobble API.
     * Used as fallback for now playing and marking as played.
     */
    suspend fun scrobble(id: String, submission: Boolean = true): Result<Unit> {
        val params = mutableMapOf<String, String>()
        params["id"] = id
        params["submission"] = submission.toString()
        
        Timber.d("$TAG: Calling scrobble API: id=$id, submission=$submission")
        return requestAndParse("scrobble", params).fold(
            onSuccess = {
                Timber.d("$TAG: scrobble API success")
                Result.success(Unit)
            },
            onFailure = {
                Timber.e(it, "$TAG: scrobble API failed")
                Result.failure(it)
            }
        )
    }

    /**
     * Star a song, album, or artist.
     */
    suspend fun star(id: String? = null, albumId: String? = null, artistId: String? = null): Result<Boolean> {
        val params = mutableMapOf<String, String>()
        id?.let { params["id"] = it }
        albumId?.let { params["albumId"] = it }
        artistId?.let { params["artistId"] = it }

        return requestAndParse("star", params).map { true }
    }

    /**
     * Unstar a song, album, or artist.
     */
    suspend fun unstar(id: String? = null, albumId: String? = null, artistId: String? = null): Result<Boolean> {
        val params = mutableMapOf<String, String>()
        id?.let { params["id"] = it }
        albumId?.let { params["albumId"] = it }
        artistId?.let { params["artistId"] = it }

        return requestAndParse("unstar", params).map { true }
    }

    /** Stars many songs in one call, with a repeated id parameter per song. */
    suspend fun starSongs(ids: List<String>): Result<Unit> =
        requestAndParse("star", ids.map { "id" to it }).map { Unit }

    /** Unstars many songs in one call, with a repeated id parameter per song. */
    suspend fun unstarSongs(ids: List<String>): Result<Unit> =
        requestAndParse("unstar", ids.map { "id" to it }).map { Unit }

    /**
     * Every starred song on the server, mapped to when it was starred in epoch
     * milliseconds when the server reports a starred time.
     */
    suspend fun getStarred2(): Result<Map<String, Long?>> =
        requestAndParse("getStarred2").map { response -> parseStarredSongs(response) }

    /** `getSimilarSongs2` (ID3). Navidrome accepts artist, album, song and playlist ids. */
    suspend fun getSimilarSongs2(id: String, count: Int = 50): Result<List<NavidromeSong>> =
        requestAndParse(
            "getSimilarSongs2",
            listOf("id" to id, "count" to count.toString())
        ).map { NavidromeResponseParser.parseSongContainer(it, "similarSongs2") }

    /** `getSimilarSongs` (folder based). */
    suspend fun getSimilarSongs(id: String, count: Int = 50): Result<List<NavidromeSong>> =
        requestAndParse(
            "getSimilarSongs",
            listOf("id" to id, "count" to count.toString())
        ).map { NavidromeResponseParser.parseSongContainer(it, "similarSongs") }

    /** `getTopSongs` for an artist, by server artist id when known, else by name. */
    suspend fun getTopSongs(
        artistId: String?,
        artistName: String?,
        count: Int = 50
    ): Result<List<NavidromeSong>> {
        val params = buildList {
            if (!artistId.isNullOrBlank()) {
                add("id" to artistId)
            } else if (!artistName.isNullOrBlank()) {
                add("artist" to artistName)
            }
            add("count" to count.toString())
        }
        return requestAndParse("getTopSongs", params)
            .map { NavidromeResponseParser.parseSongContainer(it, "topSongs") }
    }

    /** `getRandomSongs`, optionally within one genre. */
    suspend fun getRandomSongs(
        size: Int = 50,
        genre: String? = null
    ): Result<List<NavidromeSong>> {
        val params = buildList {
            add("size" to size.toString())
            genre?.takeIf { it.isNotBlank() }?.let { add("genre" to it) }
        }
        return requestAndParse("getRandomSongs", params)
            .map { NavidromeResponseParser.parseSongContainer(it, "randomSongs") }
    }

    /** Similar artists of one server artist, from `getArtistInfo2`. */
    suspend fun getSimilarArtists(
        artistId: String,
        count: Int = 20
    ): Result<List<NavidromeArtist>> =
        requestAndParse(
            "getArtistInfo2",
            listOf("id" to artistId, "count" to count.toString())
        ).map(NavidromeResponseParser::parseSimilarArtists)
}

/**
 * Starred songs of a getStarred2 response: server song id to starred time in epoch
 * milliseconds, or null when the server does not report one. Albums and artists in
 * the same response are not songs and are ignored.
 */
internal fun parseStarredSongs(response: JSONObject): Map<String, Long?> {
    val songs = response.optJSONObject("starred2")?.optJSONArray("song") ?: return emptyMap()
    val result = LinkedHashMap<String, Long?>()
    for (index in 0 until songs.length()) {
        val song = songs.optJSONObject(index) ?: continue
        val id = song.optString("id").takeIf { it.isNotBlank() } ?: continue
        result[id] = parseSubsonicTimestampMs(song.optString("starred"))
    }
    return result
}

/** An ISO 8601 server timestamp in epoch milliseconds, or null when absent or unreadable. */
internal fun parseSubsonicTimestampMs(value: String?): Long? {
    if (value.isNullOrBlank()) return null
    return runCatching { java.time.OffsetDateTime.parse(value).toInstant().toEpochMilli() }
        .getOrNull()
        ?.takeIf { it > 0L }
}

/**
 * The play queue of a getPlayQueue response, or null when the server saved none.
 * Entries without an id are skipped.
 */
internal fun parsePlayQueue(response: JSONObject): NavidromePlayQueue? {
    val queue = response.optJSONObject("playQueue") ?: return null
    val entries = queue.optJSONArray("entry") ?: return null
    val songs = (0 until entries.length())
        .mapNotNull { entries.optJSONObject(it) }
        .map { NavidromeResponseParser.parseSong(it) }
        .filter { it.id.isNotBlank() }
    if (songs.isEmpty()) return null
    return NavidromePlayQueue(
        songs = songs,
        currentId = queue.optString("current").takeIf { it.isNotBlank() },
        currentIndex = if (queue.has("currentIndex")) queue.optInt("currentIndex") else null,
        positionMs = queue.optLong("position", 0L).coerceAtLeast(0L),
        changed = parseSubsonicTimestampMs(queue.optString("changed")) ?: 0L
    )
}

/**
 * A Subsonic API call that reached the server but came back with `status="failed"`.
 *
 * Error codes are defined by the Subsonic API (10 = missing parameter, 40 = wrong
 * credentials, 41 = token auth unsupported, 70 = not found, ...).
 */
class SubsonicApiException(
    val code: Int,
    val serverMessage: String
) : Exception("API Error $code: $serverMessage")

/** Subsonic error 41: the server cannot verify salted tokens and wants `p` instead. */
private const val SUBSONIC_ERROR_TOKEN_AUTH_UNSUPPORTED = 41

/**
 * Whether a failed call should be retried with password auth.
 *
 * Only error 41 qualifies: wrong credentials (40) would fail the same way again, and
 * a server that already answered a token request has nothing to gain from the switch.
 */
internal fun shouldFallBackToPasswordAuth(
    error: SubsonicApiException,
    currentMethod: NavidromeAuthMethod
): Boolean = currentMethod == NavidromeAuthMethod.TOKEN &&
    error.code == SUBSONIC_ERROR_TOKEN_AUTH_UNSUPPORTED

/**
 * Build the credential query parameters for [method].
 *
 * TOKEN sends `t=md5(password + salt)` with the salt; PASSWORD sends the hex-encoded
 * `p=enc:...` form, which every Subsonic server accepts and is the only form servers
 * like Nextcloud Music can verify. API_KEY sends the key itself as `apiKey`, with no
 * username parameter beside it.
 */
internal fun subsonicAuthParams(
    password: String,
    method: NavidromeAuthMethod,
    salt: String = randomSubsonicSalt()
): Map<String, String> = when (method) {
    NavidromeAuthMethod.TOKEN -> mapOf(
        "t" to md5Hex(password + salt),
        "s" to salt
    )
    NavidromeAuthMethod.PASSWORD -> mapOf(
        "p" to "enc:" + password.toByteArray(Charsets.UTF_8).toHexString()
    )
    NavidromeAuthMethod.API_KEY -> mapOf("apiKey" to password)
}

private fun randomSubsonicSalt(): String = UUID.randomUUID().toString().take(6)

private fun md5Hex(input: String): String =
    MessageDigest.getInstance("MD5").digest(input.toByteArray(Charsets.UTF_8)).toHexString()

private fun ByteArray.toHexString(): String = joinToString("") { "%02x".format(it) }

/** Legacy `getLyrics` text as one unsynced entry, or null when blank. */
internal fun legacyLyricsEntry(text: String): SubsonicStructuredLyrics? {
    if (text.isBlank()) return null
    return SubsonicStructuredLyrics(
        lang = null,
        synced = false,
        lines = text.lines().map { SubsonicLyricLine(value = it) }
    )
}
