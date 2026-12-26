package com.startune.music.data.network.navidrome

import com.google.common.truth.Truth.assertThat
import org.json.JSONArray
import org.junit.jupiter.api.Test

class ServerCapabilitiesTest {

    @Test
    fun `extension list parses names and versions`() {
        val array = JSONArray(
            """[
                {"name": "songLyrics", "versions": [1, 2]},
                {"name": "apiKeyAuthentication", "versions": [1]},
                {"name": "", "versions": [1]},
                {"versions": [1]}
            ]"""
        )
        val extensions = parseOpenSubsonicExtensions(array)
        assertThat(extensions).containsExactly(
            "songLyrics", listOf(1, 2),
            "apiKeyAuthentication", listOf(1)
        )
        assertThat(parseOpenSubsonicExtensions(null)).isEmpty()
    }

    @Test
    fun `supports checks the minimum version`() {
        val caps = ServerCapabilities(
            openSubsonic = true,
            type = "navidrome",
            extensions = mapOf("songLyrics" to listOf(1))
        )
        assertThat(caps.supports(OpenSubsonicExtension.SONG_LYRICS)).isTrue()
        assertThat(caps.supports(OpenSubsonicExtension.SONG_LYRICS, minVersion = 2)).isFalse()
        assertThat(caps.lyricsSource).isEqualTo(SubsonicLyricsSource.STRUCTURED)
        assertThat(caps.isNavidrome).isTrue()
    }

    @Test
    fun `plain subsonic fails safe to legacy behavior`() {
        val caps = ServerCapabilities(openSubsonic = false)
        assertThat(caps.serverType).isEqualTo(SubsonicServerType.LEGACY)
        assertThat(caps.lyricsSource).isEqualTo(SubsonicLyricsSource.LEGACY)
        assertThat(caps.supports(OpenSubsonicExtension.API_KEY_AUTHENTICATION)).isFalse()
    }

    @Test
    fun `json round trips and corrupt input reads as unknown`() {
        val caps = ServerCapabilities(
            openSubsonic = true,
            type = "gonic",
            serverVersion = "0.16.0",
            apiVersion = "1.16.1",
            extensions = mapOf("songLyrics" to listOf(1, 2))
        )
        assertThat(ServerCapabilities.fromJson(caps.toJson())).isEqualTo(caps)
        assertThat(ServerCapabilities.fromJson(null)).isNull()
        assertThat(ServerCapabilities.fromJson("not json")).isNull()
        assertThat(ServerCapabilities.fromJson("")).isNull()
    }

    @Test
    fun `server type comes from the reported type`() {
        assertThat(SubsonicServerType.from("Navidrome", true))
            .isEqualTo(SubsonicServerType.NAVIDROME)
        assertThat(SubsonicServerType.from("lms", true)).isEqualTo(SubsonicServerType.LMS)
        assertThat(SubsonicServerType.from("nextcloud music", true))
            .isEqualTo(SubsonicServerType.NEXTCLOUD_MUSIC)
        assertThat(SubsonicServerType.from("something else", true))
            .isEqualTo(SubsonicServerType.OTHER_OPEN_SUBSONIC)
        assertThat(SubsonicServerType.from(null, false)).isEqualTo(SubsonicServerType.LEGACY)
    }
}
