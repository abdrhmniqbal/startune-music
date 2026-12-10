package com.startune.music.data.service.player

import com.google.common.truth.Truth.assertThat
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
}
