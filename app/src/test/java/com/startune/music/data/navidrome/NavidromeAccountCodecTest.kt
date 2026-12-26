package com.startune.music.data.navidrome

import com.google.common.truth.Truth.assertThat
import com.startune.music.data.navidrome.model.NavidromeAuthMethod
import com.startune.music.data.navidrome.model.NavidromeCredentials
import com.startune.music.data.network.navidrome.ServerCapabilities
import org.junit.jupiter.api.Test

class NavidromeAccountCodecTest {

    private fun record(
        serverUrl: String,
        username: String,
        legacyIds: Boolean = false
    ) = NavidromeAccountRecord(
        credentials = NavidromeCredentials(serverUrl, username, "secret-$username"),
        authMethod = NavidromeAuthMethod.PASSWORD,
        customName = "Home",
        enabled = false,
        legacyIds = legacyIds,
        lastFullSyncTime = 1234L,
        musicFolderIds = setOf("flac", "mp3"),
        addedAt = 99L,
        catalogComplete = true,
        capabilities = ServerCapabilities(
            openSubsonic = true,
            type = "navidrome",
            serverVersion = "0.55.0",
            apiVersion = "1.16.1",
            extensions = mapOf("songLyrics" to listOf(1, 2))
        ),
        transcodeProfile = NavidromeTranscodeProfile(NavidromeStreamFormat.OPUS, 96)
    )

    @Test
    fun `codec round trips two accounts with every field`() {
        val accounts = listOf(
            record("https://music.example.com", "iqbal", legacyIds = true),
            record("https://other.example.com", "iqbal")
        )
        val decoded = NavidromeAccountCodec.decode(NavidromeAccountCodec.encode(accounts))
        assertThat(decoded).containsExactlyElementsIn(accounts).inOrder()
        assertThat(decoded[0].id).isNotEqualTo(decoded[1].id)
    }

    @Test
    fun `codec drops entries that no longer restore and de-duplicates by account`() {
        val good = record("https://music.example.com", "iqbal")
        val json = NavidromeAccountCodec.encode(listOf(good, good))
        assertThat(NavidromeAccountCodec.decode(json)).containsExactly(good)
        assertThat(NavidromeAccountCodec.decode("not json")).isEmpty()
        assertThat(NavidromeAccountCodec.decode(null)).isEmpty()
        // Plain HTTP to a remote host is no longer an allowed server URL.
        val insecure = record("http://music.example.com", "iqbal")
        assertThat(
            NavidromeAccountCodec.decode(NavidromeAccountCodec.encode(listOf(insecure)))
        ).isEmpty()
    }

    @Test
    fun `codec round trips an api key account without a username`() {
        val account = NavidromeAccountRecord(
            credentials = NavidromeCredentials(
                "https://music.example.com",
                "",
                "key-123"
            ),
            authMethod = NavidromeAuthMethod.API_KEY
        )
        val decoded = NavidromeAccountCodec.decodeOne(
            NavidromeAccountCodec.encodeOne(account)
        )
        assertThat(decoded).isEqualTo(account)
        assertThat(decoded!!.toSummary().displayName).isEqualTo("music.example.com")
        assertThat(decoded.toSummary().toString()).doesNotContain("key-123")
    }

    @Test
    fun `summary carries no secret`() {
        val summary = record("https://music.example.com", "iqbal").toSummary()
        assertThat(summary.displayName).isEqualTo("Home")
        assertThat(summary.serverHost).isEqualTo("music.example.com")
        assertThat(summary.toString()).doesNotContain("secret")
    }

    @Test
    fun `stream proxy keys separate accounts with the same song id`() {
        val accountA = NavidromeAccountKey.of("https://a.example.com", "iqbal").accountId
        val accountB = NavidromeAccountKey.of("https://b.example.com", "iqbal").accountId
        val keyA = NavidromeStreamProxy.composite(accountA, "song:1 2")
        val keyB = NavidromeStreamProxy.composite(accountB, "song:1 2")
        assertThat(keyA).isNotEqualTo(keyB)
        assertThat(NavidromeStreamProxy.parseComposite(keyA))
            .isEqualTo(accountA to "song:1 2")
        assertThat(NavidromeStreamProxy.parseComposite("not-an-account~42")).isNull()
        assertThat(NavidromeStreamProxy.parseComposite("42")).isNull()
    }
}
