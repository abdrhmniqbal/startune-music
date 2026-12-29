package com.startune.music.presentation.components.player

import com.google.common.truth.Truth.assertThat
import kotlin.math.roundToInt
import org.junit.jupiter.api.Test

class PlayerControlsToolbarLayoutTest {

    @Test
    fun `the visible buttons and the menu fit the row at a touchable width`() {
        for (density in listOf(1f, 2f, 2.625f, 3f, 3.5f)) {
            val gap = (6 * density).roundToInt()
            val min = (48 * density).roundToInt()
            for (dp in 280..900) for (count in 1..7) for (hasMenuItems in listOf(false, true)) {
                val available = (dp * density).toInt()
                val visible = visibleToolbarButtonCount(available, count, hasMenuItems, gap, min)
                val hasMenuButton = hasMenuItems || visible < count
                val slots = visible + if (hasMenuButton) 1 else 0
                val used = slots * min + (slots - 1) * gap

                assertThat(used).isAtMost(available)
                assertThat(visible).isIn(0..count)
                if (!hasMenuItems && visible == count) {
                    // Everything fits, so no menu segment takes a place.
                    assertThat(slots).isEqualTo(count)
                }
            }
        }
    }

    @Test
    fun `the default buttons and the menu share a phone row`() {
        // 400dp row minus its padding, at 2x: three buttons plus the menu, each at the
        // preferred segment width instead of squeezed into a fixed row.
        val visible = visibleToolbarButtonCount(776, 3, hasMenuItems = true, gapPx = 12, minItemWidthPx = 152)

        assertThat(visible).isEqualTo(3)
    }

    @Test
    fun `all seven buttons show without a menu when none is hidden`() {
        val visible = visibleToolbarButtonCount(1025, 7, hasMenuItems = false, gapPx = 4, minItemWidthPx = 96)

        assertThat(visible).isEqualTo(7)
    }

    @Test
    fun `a standard phone row fits more than three buttons by scaling down to 48dp`() {
        // 348dp usable width on a 412dp phone (after 26dp*2 outer + 6dp*2 pill padding) at 2x:
        // 696px fits six 96px slots with 12px gaps, so 5 buttons + menu fit instead of 3 + menu.
        val visible = visibleToolbarButtonCount(696, 5, hasMenuItems = true, gapPx = 12, minItemWidthPx = 96)

        assertThat(visible).isEqualTo(5)
    }

    @Test
    fun `a narrow row moves the last buttons to the menu`() {
        // 280dp at 2x: 560px fits five 96px places, and the menu button takes one of them.
        val visible = visibleToolbarButtonCount(560, 7, hasMenuItems = false, gapPx = 4, minItemWidthPx = 96)

        assertThat(visible).isEqualTo(4)
    }
}
