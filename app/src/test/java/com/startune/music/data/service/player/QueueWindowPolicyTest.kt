package com.startune.music.data.service.player

import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import com.google.common.truth.Truth.assertThat
import io.mockk.every
import io.mockk.mockk
import org.junit.jupiter.api.Test

class QueueWindowPolicyTest {

    @Test
    fun windowBounds_returnsWholeQueueWhenUnderLimit() {
        val bounds = QueueWindowPolicy.windowBounds(targetIndex = 10, count = 50, maxItems = 200)
        assertThat(bounds).isEqualTo(0 to 50)
    }

    @Test
    fun windowBounds_centersAroundTargetIndexForLargeQueue() {
        val bounds = QueueWindowPolicy.windowBounds(targetIndex = 250, count = 600, maxItems = 200)
        assertThat(bounds).isEqualTo(150 to 350)
    }

    @Test
    fun windowBounds_clampsAtEndOfLargeQueue() {
        val bounds = QueueWindowPolicy.windowBounds(targetIndex = 580, count = 600, maxItems = 200)
        assertThat(bounds).isEqualTo(400 to 600)
    }

    @Test
    fun restorePlan_returnsTailAndHeadForMiddleWindow() {
        val plan = QueueWindowPolicy.restorePlan(windowStart = 150, windowLength = 200, queueSize = 600)
        assertThat(plan).isEqualTo(
            QueueWindowPolicy.RestorePlan(
                tail = 350 until 600,
                head = 0 until 150,
            )
        )
    }

    @Test
    fun restorePlan_returnsNullWhenWindowExceedsQueueSize() {
        val plan = QueueWindowPolicy.restorePlan(windowStart = 150, windowLength = 200, queueSize = 300)
        assertThat(plan).isNull()
    }

    private fun item(id: String) = MediaItem.Builder().setMediaId(id).build()

    private fun player(queue: MutableList<MediaItem>): Player = mockk<Player>(relaxed = true) {
        every { mediaItemCount } answers { queue.size }
        every { getMediaItemAt(any()) } answers { queue[firstArg()] }
        every { addMediaItems(any<Int>(), any<List<MediaItem>>()) } answers {
            queue.addAll(firstArg(), secondArg<List<MediaItem>>())
        }
    }

    @Test
    fun spliceFullQueue_completesWindowToWholeQueue() {
        val fullQueue = (0 until 600).map { item("song-$it") }
        val window = fullQueue.subList(150, 350).toMutableList()

        val spliced = QueueWindowPolicy.spliceFullQueue(player(window), 150, fullQueue)

        assertThat(spliced).isTrue()
        assertThat(window.map { it.mediaId })
            .containsExactlyElementsIn(fullQueue.map { it.mediaId }).inOrder()
    }

    @Test
    fun spliceFullQueue_refusesWhenWindowIsNotSliceOfQueue() {
        val fullQueue = (0 until 600).map { item("song-$it") }
        val edited = fullQueue.subList(150, 350).toMutableList()
        edited[0] = item("edited")

        val spliced = QueueWindowPolicy.spliceFullQueue(player(edited), 150, fullQueue)

        assertThat(spliced).isFalse()
        assertThat(edited.size).isEqualTo(200)
    }

    @Test
    fun spliceFullQueue_wholeQueueAlreadyIsNoOp() {
        val fullQueue = (0 until 50).map { item("song-$it") }
        val window = fullQueue.toMutableList()

        val spliced = QueueWindowPolicy.spliceFullQueue(player(window), 0, fullQueue)

        assertThat(spliced).isTrue()
        assertThat(window.size).isEqualTo(50)
    }
}
