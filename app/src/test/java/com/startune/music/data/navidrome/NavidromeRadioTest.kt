package com.startune.music.data.navidrome

import com.google.common.truth.Truth.assertThat
import com.startune.music.data.navidrome.model.NavidromeArtist
import com.startune.music.data.navidrome.model.NavidromeSong
import com.startune.music.data.network.navidrome.NavidromeResponseParser
import org.json.JSONObject
import org.junit.jupiter.api.Test

class NavidromeRadioTest {

    private fun song(id: String) = NavidromeSong(
        id = id,
        title = "Song $id",
        artist = "Artist",
        album = "Album",
        duration = 180_000L
    )

    @Test
    fun `radio keeps only visible songs of this account without seed or duplicates`() {
        val candidates = listOf(song("seed"), song("a"), song("hidden"), song("a"), song("b"))
        val picked = filterRadioServerSongs(
            candidates = candidates,
            seedSongId = "seed",
            visibleServerSongIds = setOf("seed", "a", "b"),
            limit = 10
        )
        assertThat(picked.map { it.id }).containsExactly("a", "b").inOrder()
    }

    @Test
    fun `radio respects the limit and songs picked by earlier steps`() {
        val candidates = listOf(song("a"), song("b"), song("c"))
        val picked = filterRadioServerSongs(
            candidates = candidates,
            seedSongId = "seed",
            visibleServerSongIds = setOf("a", "b", "c"),
            alreadyPicked = setOf("a"),
            limit = 1
        )
        assertThat(picked.map { it.id }).containsExactly("b")
        assertThat(
            filterRadioServerSongs(candidates, "seed", setOf("a"), limit = 0)
        ).isEmpty()
    }

    @Test
    fun `similar artists keep only this account artists without the seed`() {
        val candidates = listOf(
            NavidromeArtist(id = "1", name = "Seed Artist"),
            NavidromeArtist(id = "2", name = "known artist"),
            NavidromeArtist(id = "3", name = "Not In Library"),
            NavidromeArtist(id = "4", name = "Known Artist")
        )
        val picked = filterSimilarArtists(
            candidates = candidates,
            seedArtistName = "Seed Artist",
            accountArtistNames = setOf("Seed Artist", "Known Artist"),
            limit = 10
        )
        assertThat(picked.map { it.id }).containsExactly("2")
    }

    @Test
    fun `parser reads song containers and similar artists`() {
        val similar = JSONObject(
            """
            {"similarSongs2": {"song": [
              {"id": "s1", "title": "One", "artist": "A", "album": "Al", "duration": 200},
              {"id": "", "title": "No id", "artist": "A", "album": "Al", "duration": 200}
            ]}}
            """.trimIndent()
        )
        val songs = NavidromeResponseParser.parseSongContainer(similar, "similarSongs2")
        assertThat(songs.map { it.id }).containsExactly("s1")
        assertThat(songs.single().duration).isEqualTo(200_000L)
        assertThat(NavidromeResponseParser.parseSongContainer(JSONObject("{}"), "topSongs"))
            .isEmpty()

        val info = JSONObject(
            """
            {"artistInfo2": {"similarArtist": [
              {"id": "a1", "name": "Similar One", "coverArt": "ar-a1", "albumCount": 3},
              {"id": "a2", "name": ""}
            ]}}
            """.trimIndent()
        )
        val artists = NavidromeResponseParser.parseSimilarArtists(info)
        assertThat(artists.map { it.name }).containsExactly("Similar One")
        assertThat(artists.single().coverArt).isEqualTo("ar-a1")
        assertThat(NavidromeResponseParser.parseSimilarArtists(JSONObject("{}"))).isEmpty()
    }
}
