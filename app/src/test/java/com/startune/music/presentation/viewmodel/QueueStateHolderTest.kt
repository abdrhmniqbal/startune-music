package com.startune.music.presentation.viewmodel

import com.google.common.truth.Truth.assertThat
import com.startune.music.data.model.Song
import org.junit.jupiter.api.Test

class QueueStateHolderTest {

    private fun song(id: String) = Song(
        id = id,
        title = id,
        artist = "artist",
        artistId = 1L,
        album = "album",
        albumId = 1L,
        path = "/music/$id.mp3",
        contentUriString = "content://music/$id",
        albumArtUriString = null,
        duration = 180_000L,
        mimeType = null,
        bitrate = null,
        sampleRate = null
    )

    @Test
    fun restoredQueueOrder_keepsSongsAddedSinceShuffleStarted() {
        val original = listOf(song("a"), song("b"), song("c"))
        val queued = listOf("c" to null, "a" to null, "b" to null, "added" to null)
        val added = song("added")

        val restored = restoredQueueOrder(original, null, queued) { index ->
            if (queued[index].first == "added") added else null
        }

        assertThat(restored.songs.map { it.id }).containsExactly("a", "b", "c", "added").inOrder()
    }

    @Test
    fun restoredQueueOrder_keepsSongsRemovedSinceShuffleStartedRemoved() {
        val original = listOf(song("a"), song("b"), song("c"))
        val queued = listOf("c" to null, "a" to null)

        val restored = restoredQueueOrder(original, null, queued) { null }

        assertThat(restored.songs.map { it.id }).containsExactly("a", "c").inOrder()
    }

    @Test
    fun restoredQueueOrder_unchangedQueueReturnsOriginal() {
        val original = listOf(song("a"), song("b"))
        val queued = listOf("b" to "playlist", "a" to null)
        val tags = listOf<String?>(null, "playlist")

        val restored = restoredQueueOrder(original, tags, queued) { null }

        assertThat(restored.songs).containsExactlyElementsIn(original).inOrder()
        assertThat(restored.playlistIds).containsExactlyElementsIn(tags).inOrder()
    }

    @Test
    fun restoredQueueOrder_matchesDuplicateCopiesByPlaylist() {
        val original = listOf(song("a"), song("b"), song("a"))
        val tags = listOf<String?>("playlist", null, null)
        // The hand-added copy of "a" was removed; only the playlist copy is still queued.
        val queued = listOf("b" to null, "a" to "playlist")

        val restored = restoredQueueOrder(original, tags, queued) { null }

        assertThat(restored.songs.map { it.id }).containsExactly("a", "b").inOrder()
        assertThat(restored.playlistIds).containsExactly("playlist", null).inOrder()
    }
}
