package com.startune.music.utils

import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import com.google.common.truth.Truth.assertThat
import io.mockk.every
import io.mockk.mockk
import org.junit.jupiter.api.Test
import kotlin.random.Random

class ShuffleQueuePlayerOpsTest {

    private fun item(id: String) = MediaItem.Builder().setMediaId(id).build()

    /** A player over [queue] whose edits mutate it, refusing to touch the playing entry. */
    private fun player(queue: MutableList<MediaItem>, playingItem: MediaItem): Player =
        mockk<Player>(relaxed = true) {
            every { currentMediaItemIndex } answers { queue.indexOfFirst { it === playingItem } }
            every { currentMediaItem } returns playingItem
            every { mediaItemCount } answers { queue.size }
            every { getMediaItemAt(any()) } answers { queue[firstArg()] }
            every { moveMediaItem(any(), any()) } answers {
                check(queue[firstArg<Int>()] !== playingItem) { "Never move the playing entry" }
                queue.add(secondArg(), queue.removeAt(firstArg()))
            }
            every { removeMediaItems(any(), any()) } answers {
                val removed = queue.subList(firstArg(), secondArg())
                check(removed.none { it === playingItem }) { "Never remove the playing entry" }
                removed.clear()
            }
            every { replaceMediaItems(any(), any(), any()) } answers {
                val from = firstArg<Int>()
                val to = secondArg<Int>()
                check(queue.subList(from, to).none { it === playingItem }) {
                    "Never replace the playing entry"
                }
                queue.subList(from, to).clear()
                queue.addAll(from, thirdArg<List<MediaItem>>())
            }
            every { addMediaItems(any<Int>(), any<List<MediaItem>>()) } answers {
                queue.addAll(firstArg(), secondArg<List<MediaItem>>())
            }
        }

    @Test
    fun reorderAroundCurrent_putsPlayingSongFirstWithoutMovingIt() {
        val songs = (0 until 20).map { item("song-$it") }
        val playing = songs[7]
        val queue = songs.toMutableList()
        val desired = listOf(playing) + songs.filter { it !== playing }.shuffled(Random(42))

        ShuffleQueuePlayerOps.reorderAroundCurrent(
            player = player(queue, playing),
            targetIndex = 0,
            desiredIds = desired.map { it.mediaId },
            desiredTags = null,
            tagOf = { null }
        )

        assertThat(queue.map { it.mediaId }).containsExactlyElementsIn(desired.map { it.mediaId }).inOrder()
        assertThat(queue[0]).isSameInstanceAs(playing)
    }

    @Test
    fun reorderAroundCurrent_restoresOriginalOrderAroundPlayingSong() {
        val songs = (0 until 15).map { item("song-$it") }
        val playing = songs[9]
        val queue = (listOf(playing) + songs.filter { it !== playing }.shuffled(Random(7)))
            .toMutableList()

        ShuffleQueuePlayerOps.reorderAroundCurrent(
            player = player(queue, playing),
            targetIndex = 9,
            desiredIds = songs.map { it.mediaId },
            desiredTags = null,
            tagOf = { null }
        )

        assertThat(queue.map { it.mediaId }).containsExactlyElementsIn(songs.map { it.mediaId }).inOrder()
        assertThat(queue[9]).isSameInstanceAs(playing)
    }

    @Test
    fun replaceAroundCurrent_rebuildsBothSidesAndKeepsPlayingEntry() {
        val playing = item("playing")
        val queue = mutableListOf(item("a"), item("b"), playing, item("c"))
        val before = listOf(item("x"), item("y"))
        val after = listOf(item("z"))

        val applied = ShuffleQueuePlayerOps.replaceAroundCurrent(
            player = player(queue, playing),
            expectedCurrentItem = playing,
            targetIndex = 2,
            before = before,
            after = after
        )

        assertThat(applied).isTrue()
        assertThat(queue.map { it.mediaId }).containsExactly("x", "y", "playing", "z").inOrder()
        assertThat(queue[2]).isSameInstanceAs(playing)
    }

    @Test
    fun replaceAroundCurrent_refusesWhenAnotherEntryPlays() {
        val playing = item("playing")
        val other = item("other")
        val queue = mutableListOf(item("a"), playing)

        val applied = ShuffleQueuePlayerOps.replaceAroundCurrent(
            player = player(queue, playing),
            expectedCurrentItem = other,
            targetIndex = 1,
            before = listOf(item("x")),
            after = emptyList()
        )

        assertThat(applied).isFalse()
        assertThat(queue.map { it.mediaId }).containsExactly("a", "playing").inOrder()
    }

    @Test
    fun shouldUseNativeShuffle_onlyWhenAppCannotReorder() {
        assertThat(
            shouldUseNativeShuffle(shuffleEnabled = true, appliedByApp = true, appControllerConnected = true)
        ).isFalse()
        assertThat(
            shouldUseNativeShuffle(shuffleEnabled = true, appliedByApp = false, appControllerConnected = true)
        ).isFalse()
        assertThat(
            shouldUseNativeShuffle(shuffleEnabled = true, appliedByApp = false, appControllerConnected = false)
        ).isTrue()
        assertThat(
            shouldUseNativeShuffle(shuffleEnabled = false, appliedByApp = false, appControllerConnected = false)
        ).isFalse()
    }
}
