package com.startune.music.data.navidrome

import com.google.common.truth.Truth.assertThat
import com.startune.music.data.network.navidrome.ServerCapabilities
import org.junit.jupiter.api.Test

class NavidromeTranscodingTest {

    private fun capabilities(type: String?, openSubsonic: Boolean = true) =
        ServerCapabilities(openSubsonic = openSubsonic, type = type)

    @Test
    fun `original is the default and stays original on every server`() {
        assertThat(NavidromeTranscodeProfile.of(null, null))
            .isEqualTo(NavidromeTranscodeProfile.ORIGINAL)
        assertThat(
            NavidromeTranscodeProfile.ORIGINAL
                .resolveFor(capabilities("nextcloud music"))
        ).isEqualTo(NavidromeTranscodeProfile.ORIGINAL)
    }

    @Test
    fun `unknown capabilities keep the picked profile`() {
        val profile = NavidromeTranscodeProfile(NavidromeStreamFormat.OPUS, 96)
        assertThat(profile.resolveFor(null)).isEqualTo(profile)
    }

    @Test
    fun `navidrome serves every format as picked`() {
        val caps = capabilities("navidrome")
        NavidromeStreamFormat.entries.forEach { format ->
            val profile = NavidromeTranscodeProfile(format, 192)
            assertThat(profile.resolveFor(caps)).isEqualTo(profile)
        }
    }

    @Test
    fun `a format the server cannot transcode becomes the closest it can`() {
        // Gonic has opus and mp3, so AAC becomes opus at the same bitrate.
        val aac = NavidromeTranscodeProfile(NavidromeStreamFormat.AAC, 128)
        assertThat(aac.resolveFor(capabilities("gonic")))
            .isEqualTo(NavidromeTranscodeProfile(NavidromeStreamFormat.OPUS, 128))
        // Plain Subsonic and Airsonic only transcode to mp3 by default.
        val opus = NavidromeTranscodeProfile(NavidromeStreamFormat.OPUS, 64)
        assertThat(opus.resolveFor(capabilities(null, openSubsonic = false)))
            .isEqualTo(NavidromeTranscodeProfile(NavidromeStreamFormat.MP3, 64))
        assertThat(opus.resolveFor(capabilities("airsonic-advanced")))
            .isEqualTo(NavidromeTranscodeProfile(NavidromeStreamFormat.MP3, 64))
    }

    @Test
    fun `a server that never transcodes streams the original file`() {
        val profile = NavidromeTranscodeProfile(NavidromeStreamFormat.MP3, 320)
        assertThat(profile.resolveFor(capabilities("nextcloud music")))
            .isEqualTo(NavidromeTranscodeProfile.ORIGINAL)
    }

    @Test
    fun `stored values outside the options fall back to original quality`() {
        assertThat(NavidromeTranscodeProfile.of("flac", 999))
            .isEqualTo(NavidromeTranscodeProfile.ORIGINAL)
        assertThat(NavidromeTranscodeProfile.of("opus", 96))
            .isEqualTo(NavidromeTranscodeProfile(NavidromeStreamFormat.OPUS, 96))
    }
}
