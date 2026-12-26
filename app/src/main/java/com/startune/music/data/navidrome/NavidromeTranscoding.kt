package com.startune.music.data.navidrome

import com.startune.music.data.network.navidrome.ServerCapabilities
import com.startune.music.data.network.navidrome.SubsonicServerType

/**
 * Target format of a Subsonic `stream` request for one account. [ORIGINAL]
 * sends no transcoding parameters, which is the default, so playback is
 * unchanged until the user opts in for that account.
 *
 * Adapted from upstream PixelPlayer's transcoding profile, narrowed to one
 * profile per account. Upstream also splits unmetered, metered and download
 * profiles; Startune keeps one streaming profile per account, and offline
 * downloads always use the original file (see
 * [NavidromeRepository.getDownloadUrl]), because an offline copy should be
 * the file the server stores, not a lossy transcode of it.
 */
enum class NavidromeStreamFormat(val storageKey: String, val subsonicFormat: String?) {
    ORIGINAL("original", null),
    OPUS("opus", "opus"),
    MP3("mp3", "mp3"),
    AAC("aac", "aac");

    companion object {
        fun fromStorageKey(key: String?): NavidromeStreamFormat =
            entries.firstOrNull { it.storageKey == key } ?: ORIGINAL
    }
}

/**
 * What to ask one account's server for when streaming: the original file, or
 * [format] at [bitRateKbps]. Original leaves the choice to the server, so a
 * transcoding configured for Startune's player entry on the server
 * (Navidrome's per-player settings) still applies.
 */
data class NavidromeTranscodeProfile(
    val format: NavidromeStreamFormat,
    val bitRateKbps: Int
) {
    val isOriginal: Boolean
        get() = format == NavidromeStreamFormat.ORIGINAL

    /**
     * This profile as [capabilities]' server can serve it: a format the
     * server has no transcoder for becomes the closest one it has, and a
     * server that never transcodes gets [ORIGINAL]. Unknown capabilities
     * keep the profile, so a server that was never probed still gets what
     * the user picked and answers with its best effort.
     */
    fun resolveFor(capabilities: ServerCapabilities?): NavidromeTranscodeProfile {
        if (isOriginal || capabilities == null) return this
        val supported = capabilities.serverType.supportedTranscodeFormats()
        if (format in supported) return this
        val fallback = FALLBACK_ORDER.firstOrNull { it in supported } ?: return ORIGINAL
        return copy(format = fallback)
    }

    companion object {
        const val DEFAULT_BITRATE_KBPS = 128
        val BITRATE_OPTIONS_KBPS = listOf(64, 96, 128, 192, 256, 320)
        val ORIGINAL = NavidromeTranscodeProfile(
            NavidromeStreamFormat.ORIGINAL,
            DEFAULT_BITRATE_KBPS
        )

        /** Opus first: the smallest stream at a given bitrate. */
        private val FALLBACK_ORDER = listOf(
            NavidromeStreamFormat.OPUS,
            NavidromeStreamFormat.AAC,
            NavidromeStreamFormat.MP3
        )

        fun of(formatKey: String?, bitRateKbps: Int?): NavidromeTranscodeProfile =
            NavidromeTranscodeProfile(
                format = NavidromeStreamFormat.fromStorageKey(formatKey),
                bitRateKbps = bitRateKbps?.takeIf { it in BITRATE_OPTIONS_KBPS }
                    ?: DEFAULT_BITRATE_KBPS
            )
    }
}

/**
 * Formats this server type transcodes to out of the box. Navidrome ships
 * mp3, opus and aac transcodings; gonic and LMS have opus and mp3 profiles;
 * Subsonic and Airsonic(-Advanced) have only the mp3 transcoder by default;
 * Nextcloud Music never transcodes. Other OpenSubsonic servers are given
 * the benefit of the doubt.
 */
fun SubsonicServerType.supportedTranscodeFormats(): Set<NavidromeStreamFormat> = when (this) {
    SubsonicServerType.NAVIDROME, SubsonicServerType.OTHER_OPEN_SUBSONIC ->
        setOf(NavidromeStreamFormat.OPUS, NavidromeStreamFormat.MP3, NavidromeStreamFormat.AAC)
    SubsonicServerType.GONIC, SubsonicServerType.LMS ->
        setOf(NavidromeStreamFormat.OPUS, NavidromeStreamFormat.MP3)
    SubsonicServerType.AIRSONIC, SubsonicServerType.LEGACY ->
        setOf(NavidromeStreamFormat.MP3)
    SubsonicServerType.NEXTCLOUD_MUSIC -> emptySet()
}
