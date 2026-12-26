package com.startune.music.data.network.navidrome

import org.json.JSONArray
import org.json.JSONObject

/**
 * What a Subsonic server supports, read from the `ping` envelope and
 * `getOpenSubsonicExtensions`. Cached per account in its account record, so a
 * server that was probed once keeps its answers across launches. A plain
 * Subsonic server reports no extensions and every capability check fails
 * safe to the plain Subsonic behavior.
 *
 * Adapted from upstream PixelPlayer, trimmed to the extensions Startune uses.
 *
 * @property openSubsonic Whether the envelope carried `openSubsonic: true`.
 * @property type Server implementation (`navidrome`, `gonic`, `lms`, ...), when reported.
 * @property serverVersion Server build version; a change means the extension list must be re-read.
 * @property apiVersion Subsonic API version from the envelope's `version`.
 * @property extensions OpenSubsonic extension name to its supported versions.
 */
data class ServerCapabilities(
    val openSubsonic: Boolean,
    val type: String? = null,
    val serverVersion: String? = null,
    val apiVersion: String? = null,
    val extensions: Map<String, List<Int>> = emptyMap()
) {
    /** Whether [extension] is listed with a version of at least [minVersion]. */
    fun supports(extension: String, minVersion: Int = 1): Boolean =
        extensions[extension]?.any { it >= minVersion } == true

    val serverType: SubsonicServerType
        get() = SubsonicServerType.from(type, openSubsonic)

    val isNavidrome: Boolean
        get() = serverType == SubsonicServerType.NAVIDROME

    /** `getLyricsBySongId` when `songLyrics` is listed, else legacy `getLyrics`. */
    val lyricsSource: SubsonicLyricsSource
        get() = when {
            supports(OpenSubsonicExtension.SONG_LYRICS, minVersion = 2) ->
                SubsonicLyricsSource.STRUCTURED_ENHANCED
            supports(OpenSubsonicExtension.SONG_LYRICS) -> SubsonicLyricsSource.STRUCTURED
            else -> SubsonicLyricsSource.LEGACY
        }

    fun toJson(): String = JSONObject().apply {
        put(KEY_OPEN_SUBSONIC, openSubsonic)
        type?.let { put(KEY_TYPE, it) }
        serverVersion?.let { put(KEY_SERVER_VERSION, it) }
        apiVersion?.let { put(KEY_API_VERSION, it) }
        put(KEY_EXTENSIONS, extensionsToJson(extensions))
    }.toString()

    companion object {
        private const val KEY_OPEN_SUBSONIC = "openSubsonic"
        private const val KEY_TYPE = "type"
        private const val KEY_SERVER_VERSION = "serverVersion"
        private const val KEY_API_VERSION = "apiVersion"
        private const val KEY_EXTENSIONS = "extensions"

        /** Reads a value written by [toJson]; null for missing or corrupt input. */
        fun fromJson(json: String?): ServerCapabilities? {
            if (json.isNullOrBlank()) return null
            return try {
                val obj = JSONObject(json)
                ServerCapabilities(
                    openSubsonic = obj.optBoolean(KEY_OPEN_SUBSONIC, false),
                    type = obj.optString(KEY_TYPE).ifEmpty { null },
                    serverVersion = obj.optString(KEY_SERVER_VERSION).ifEmpty { null },
                    apiVersion = obj.optString(KEY_API_VERSION).ifEmpty { null },
                    extensions = parseOpenSubsonicExtensions(obj.optJSONArray(KEY_EXTENSIONS))
                )
            } catch (_: Exception) {
                null
            }
        }

        private fun extensionsToJson(extensions: Map<String, List<Int>>): JSONArray =
            JSONArray().apply {
                extensions.forEach { (name, versions) ->
                    put(JSONObject().put("name", name).put("versions", JSONArray(versions)))
                }
            }
    }
}

/** Server implementation, from the envelope's `type` (only OpenSubsonic servers send one). */
enum class SubsonicServerType {
    NAVIDROME,
    GONIC,
    LMS,
    NEXTCLOUD_MUSIC,
    AIRSONIC,

    /** OpenSubsonic server of another or unreported type. */
    OTHER_OPEN_SUBSONIC,

    /** No OpenSubsonic support: original Subsonic, Airsonic(-Advanced) and similar. */
    LEGACY;

    companion object {
        fun from(type: String?, openSubsonic: Boolean): SubsonicServerType {
            val normalized = type?.trim()?.lowercase().orEmpty()
            return when {
                normalized == "navidrome" -> NAVIDROME
                normalized == "gonic" -> GONIC
                normalized == "lms" -> LMS
                normalized.contains("nextcloud") || normalized.contains("owncloud") ->
                    NEXTCLOUD_MUSIC
                normalized.contains("airsonic") -> AIRSONIC
                openSubsonic -> OTHER_OPEN_SUBSONIC
                else -> LEGACY
            }
        }
    }
}

enum class SubsonicLyricsSource { STRUCTURED_ENHANCED, STRUCTURED, LEGACY }

/** OpenSubsonic extension names as returned by `getOpenSubsonicExtensions`. */
object OpenSubsonicExtension {
    const val API_KEY_AUTHENTICATION = "apiKeyAuthentication"

    /** Version 2 adds `enhanced=true`: `kind`, `line.end`, `cueLine` word timing. */
    const val SONG_LYRICS = "songLyrics"
    const val TRANSCODING = "transcoding"
}

/**
 * Parses the `openSubsonicExtensions` array (`[{"name": "formPost", "versions": [1]}]`).
 */
internal fun parseOpenSubsonicExtensions(array: JSONArray?): Map<String, List<Int>> {
    if (array == null) return emptyMap()
    val result = LinkedHashMap<String, List<Int>>(array.length())
    for (i in 0 until array.length()) {
        val ext = array.optJSONObject(i) ?: continue
        val name = ext.optString("name").takeIf { it.isNotEmpty() } ?: continue
        val versions = ext.optJSONArray("versions")
        result[name] = if (versions == null) {
            emptyList()
        } else {
            (0 until versions.length()).map { versions.optInt(it) }
        }
    }
    return result
}
