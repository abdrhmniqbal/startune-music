package com.startune.music.data.navidrome

import com.google.common.truth.Truth.assertThat
import com.startune.music.data.network.navidrome.NavidromeResponseParser
import com.startune.music.data.network.navidrome.SubsonicApiException
import org.json.JSONObject
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.io.IOException

class NavidromePlaylistWriteBackTest {

    @TempDir
    lateinit var tempDir: File

    @Test
    fun `edit ops cover rename add remove and reorder`() {
        val ops = navidromePlaylistEditOps(
            playlistId = "p1",
            beforeName = "Old",
            before = listOf("a", "b", "c"),
            afterName = "New",
            after = listOf("c", "a", "d")
        )

        assertThat(ops).containsExactly(
            NavidromePlaylistOp.Rename("p1", "New"),
            NavidromePlaylistOp.RemoveSongs("p1", listOf("b")),
            NavidromePlaylistOp.AddSongs("p1", listOf("d")),
            NavidromePlaylistOp.Reorder("p1", listOf("c", "a", "d"))
        ).inOrder()
    }

    @Test
    fun `appending songs needs no reorder op`() {
        val ops = navidromePlaylistEditOps(
            playlistId = "p1",
            beforeName = "Mix",
            before = listOf("a", "b"),
            afterName = "Mix",
            after = listOf("a", "b", "c")
        )

        assertThat(ops).containsExactly(NavidromePlaylistOp.AddSongs("p1", listOf("c")))
    }

    @Test
    fun `delete coalesces away earlier ops for the playlist`() {
        val queue = listOf<NavidromePlaylistOp>(
            NavidromePlaylistOp.Rename("p1", "New"),
            NavidromePlaylistOp.AddSongs("p2", listOf("a"))
        ).plusCoalesced(NavidromePlaylistOp.Delete("p1"))

        assertThat(queue).containsExactly(
            NavidromePlaylistOp.AddSongs("p2", listOf("a")),
            NavidromePlaylistOp.Delete("p1")
        ).inOrder()
    }

    @Test
    fun `newest rename and reorder win`() {
        val queue = listOf<NavidromePlaylistOp>(
            NavidromePlaylistOp.Rename("p1", "First"),
            NavidromePlaylistOp.Reorder("p1", listOf("a"))
        ).plusCoalesced(NavidromePlaylistOp.Rename("p1", "Second"))
            .plusCoalesced(NavidromePlaylistOp.Reorder("p1", listOf("b")))

        assertThat(queue).containsExactly(
            NavidromePlaylistOp.Rename("p1", "Second"),
            NavidromePlaylistOp.Reorder("p1", listOf("b"))
        ).inOrder()
    }

    @Test
    fun `removal indexes resolve against the server order at send time`() {
        assertThat(
            navidromeRemovalIndexes(listOf("a", "b", "a", "c"), listOf("a", "c"))
        ).containsExactly(0, 2, 3).inOrder()
    }

    @Test
    fun `merge order keeps duplicates and unknown server songs at the end`() {
        val merged = mergeServerPlaylistOrder(
            serverSongIds = listOf("a", "x", "b", "a"),
            desiredOrder = listOf("b", "a")
        )

        assertThat(merged).containsExactly("b", "a", "a", "x").inOrder()
    }

    @Test
    fun `store round trips ops and read-only ids per account`() {
        val store = NavidromePlaylistWriteBackStore(tempDir)
        val ops = listOf<NavidromePlaylistOp>(
            NavidromePlaylistOp.Create("navidrome_playlist:pending-0123456789abcdef-uuid"),
            NavidromePlaylistOp.Rename("p1", "New name"),
            NavidromePlaylistOp.AddSongs("p1", listOf("a", "b")),
            NavidromePlaylistOp.RemoveSongs("p1", listOf("c")),
            NavidromePlaylistOp.Reorder("p1", listOf("b", "a")),
            NavidromePlaylistOp.Delete("p2")
        )
        store.save(
            "0123456789abcdef",
            NavidromePlaylistWriteBackStore.State(ops, setOf("smart1"))
        )
        store.save(
            "fedcba9876543210",
            NavidromePlaylistWriteBackStore.State(
                listOf(NavidromePlaylistOp.Delete("other")),
                emptySet()
            )
        )

        val loaded = store.load("0123456789abcdef")
        assertThat(loaded.ops).containsExactlyElementsIn(ops).inOrder()
        assertThat(loaded.readOnlyPlaylistIds).containsExactly("smart1")

        store.clear("0123456789abcdef")
        assertThat(store.load("0123456789abcdef").ops).isEmpty()
        assertThat(store.load("fedcba9876543210").ops).hasSize(1)
    }

    @Test
    fun `pending playlist ids name their account and legacy ids do not`() {
        val pending = NavidromeAppPlaylistIds.newPending("0123456789abcdef", legacyIds = false)
        val ref = NavidromeAppPlaylistIds.parse(pending)
        assertThat(ref).isInstanceOf(NavidromeAppPlaylistRef.Pending::class.java)
        assertThat(ref?.accountId).isEqualTo("0123456789abcdef")

        val legacyPending = NavidromeAppPlaylistIds.newPending("0123456789abcdef", legacyIds = true)
        assertThat(NavidromeAppPlaylistIds.parse(legacyPending)?.accountId).isNull()
    }

    @Test
    fun `server playlist ids still parse as server playlists`() {
        val ref = NavidromeAppPlaylistIds.parse("navidrome_playlist:0123456789abcdef:p1")
        assertThat(ref).isEqualTo(NavidromeAppPlaylistRef.Server("0123456789abcdef", "p1"))
        val legacy = NavidromeAppPlaylistIds.parse("navidrome_playlist:p1")
        assertThat(legacy).isEqualTo(NavidromeAppPlaylistRef.Server(null, "p1"))
    }

    @Test
    fun `read-only and smart playlists parse as read-only`() {
        val readOnly = NavidromeResponseParser.parsePlaylist(
            JSONObject("""{"id":"p1","name":"Smart","readonly":true}""")
        )
        val smart = NavidromeResponseParser.parsePlaylist(
            JSONObject("""{"id":"p2","name":"Smart","validUntil":"2027-01-01T00:00:00Z"}""")
        )
        val normal = NavidromeResponseParser.parsePlaylist(
            JSONObject("""{"id":"p3","name":"Mine","owner":"iqbal"}""")
        )

        assertThat(readOnly.readOnly).isTrue()
        assertThat(smart.readOnly).isTrue()
        assertThat(normal.readOnly).isFalse()
    }

    @Test
    fun `retryable failures keep the op queued and refusals drop it`() {
        assertThat(isRetryableWriteBackFailure(IOException("offline"))).isTrue()
        assertThat(isRetryableWriteBackFailure(Exception("HTTP 503: unavailable"))).isTrue()
        assertThat(isRetryableWriteBackFailure(Exception("HTTP 429: slow down"))).isTrue()
        assertThat(isRetryableWriteBackFailure(Exception("HTTP 404: not found"))).isFalse()
        assertThat(isRetryableWriteBackFailure(SubsonicApiException(40, "wrong credentials")))
            .isTrue()
        assertThat(isRetryableWriteBackFailure(SubsonicApiException(70, "not found"))).isFalse()
    }
}
