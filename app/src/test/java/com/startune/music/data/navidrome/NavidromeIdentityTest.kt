package com.startune.music.data.navidrome

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

class NavidromeIdentityTest {

    private val accountA = NavidromeAccountKey.of("https://music.example.com", "iqbal").accountId
    private val accountB = NavidromeAccountKey.of("https://other.example.com", "iqbal").accountId

    @Test
    fun `account id is 16 lowercase hex and stable for the same server and user`() {
        assertThat(accountA).hasLength(16)
        assertThat(NavidromeAccountKey.isAccountId(accountA)).isTrue()
        assertThat(
            NavidromeAccountKey.of("https://music.example.com/", " iqbal ").accountId
        ).isEqualTo(accountA)
        assertThat(accountB).isNotEqualTo(accountA)
        assertThat(
            NavidromeAccountKey.of("https://music.example.com", "someone-else").accountId
        ).isNotEqualTo(accountA)
    }

    @Test
    fun `song uri round trips plain and encoded ids per account`() {
        for (songId in listOf("42", "song:a b", "a/b", "x%20y", "ünïcode")) {
            val uri = NavidromeSongUri.build(accountA, songId)
            val ref = NavidromeSongUri.parse(uri)
            assertThat(ref?.accountId).isEqualTo(accountA)
            assertThat(ref?.songId).isEqualTo(songId)
        }
    }

    @Test
    fun `legacy song uri parses with no account and claims to the migrated account`() {
        val legacy = "navidrome://song%3Aa%20b"
        val ref = NavidromeSongUri.parse(legacy)
        assertThat(ref?.accountId).isNull()
        assertThat(ref?.songId).isEqualTo("song:a b")
        assertThat(ref?.resolveAccountId(accountA)).isEqualTo(accountA)

        val claimed = NavidromeSongUri.claimLegacy(legacy, accountA)
        assertThat(claimed).isEqualTo("navidrome://$accountA/song%3Aa%20b")
        assertThat(NavidromeSongUri.claimLegacy(claimed, accountB)).isEqualTo(claimed)
        assertThat(NavidromeSongUri.claimLegacy("jellyfin://42", accountA))
            .isEqualTo("jellyfin://42")
    }

    @Test
    fun `raw legacy ids that look like an account segment stay legacy`() {
        // A 16 hex first segment followed by more id is the account form by design; a raw id
        // without a slash is always legacy.
        assertThat(NavidromeSongUri.parse("navidrome://0123456789abcdef")?.accountId).isNull()
        assertThat(NavidromeSongUri.parse("navidrome://not-an-account/42")?.accountId).isNull()
        assertThat(NavidromeSongUri.parse("navidrome://not-an-account/42")?.songId)
            .isEqualTo("not-an-account/42")
    }

    @Test
    fun `cover uri round trips and legacy covers claim with query kept`() {
        val uri = NavidromeCoverUri.build(accountA, "cover:1 2")
        val ref = NavidromeCoverUri.parse("$uri?size=500")
        assertThat(ref?.accountId).isEqualTo(accountA)
        assertThat(ref?.coverArtId).isEqualTo("cover:1 2")

        val legacy = NavidromeCoverUri.parse("navidrome_cover://mf-123?size=500")
        assertThat(legacy?.accountId).isNull()
        assertThat(legacy?.coverArtId).isEqualTo("mf-123")
        assertThat(NavidromeCoverUri.claimLegacy("navidrome_cover://mf-123?size=500", accountA))
            .isEqualTo("navidrome_cover://$accountA/mf-123?size=500")
    }

    @Test
    fun `two accounts with the same server ids get different unified ids`() {
        assertThat(NavidromeUnifiedIds.songId(accountA, false, "42"))
            .isNotEqualTo(NavidromeUnifiedIds.songId(accountB, false, "42"))
        assertThat(NavidromeUnifiedIds.albumId(accountA, false, "7", "Album"))
            .isNotEqualTo(NavidromeUnifiedIds.albumId(accountB, false, "7", "Album"))
        assertThat(NavidromeUnifiedIds.isDerivedSongId(
            NavidromeUnifiedIds.songId(accountA, false, "42")
        )).isTrue()
    }

    @Test
    fun `legacy account keeps the old unified song and album ids`() {
        // The formulas the single-server version wrote into the unified library. Likes,
        // lyrics, bookmarks, playlist entries and offline rows point at these values.
        val expectedSong = -(9_000_000_000_000L +
            kotlin.math.abs("42".hashCode().toLong()))
        val expectedAlbum = -(10_000_000_000_000L +
            kotlin.math.abs("7".hashCode().toLong()))
        assertThat(NavidromeUnifiedIds.songId(accountA, true, "42")).isEqualTo(expectedSong)
        assertThat(NavidromeUnifiedIds.albumId(accountA, true, "7", "Album"))
            .isEqualTo(expectedAlbum)
        assertThat(NavidromeUnifiedIds.isDerivedSongId(expectedSong)).isFalse()
    }

    @Test
    fun `app playlist ids are account scoped except for the legacy account`() {
        assertThat(NavidromeAppPlaylistIds.forServerPlaylist(accountA, false, "pl-1"))
            .isEqualTo("navidrome_playlist:$accountA:pl-1")
        assertThat(NavidromeAppPlaylistIds.forServerPlaylist(accountA, true, "pl-1"))
            .isEqualTo("navidrome_playlist:pl-1")
        assertThat(NavidromeAppPlaylistIds.parse("navidrome_playlist:$accountA:pl-1"))
            .isEqualTo(NavidromeAppPlaylistRef.Server(accountA, "pl-1"))
        assertThat(NavidromeAppPlaylistIds.parse("navidrome_playlist:pl-1"))
            .isEqualTo(NavidromeAppPlaylistRef.Server(null, "pl-1"))
    }
}
