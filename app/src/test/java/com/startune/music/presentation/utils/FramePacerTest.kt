package com.startune.music.presentation.utils

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import kotlin.math.roundToLong

class FramePacerTest {

    @Test
    fun pacer_ticksOnEveryFrameAt60Hz() {
        val pacer = FramePacer()
        val ticks = (0 until 60).count { frame -> pacer.isTick(frameNanos(frame, hz = 60)) }

        assertEquals(60, ticks)
    }

    @Test
    fun pacer_ticksOnEverySecondFrameAt120Hz() {
        val pacer = FramePacer()
        val ticks = (0 until 12).map { frame -> pacer.isTick(frameNanos(frame, hz = 120)) }

        assertEquals(listOf(true, false, true, false, true, false, true, false, true, false, true, false), ticks)
    }

    @Test
    fun pacer_averages60TicksASecondAt90And144Hz() {
        for (hz in listOf(90, 144)) {
            val pacer = FramePacer()
            val ticks = (0 until hz).count { frame -> pacer.isTick(frameNanos(frame, hz)) }

            assertTrue(ticks in 55..62) { "$hz Hz gave $ticks ticks in a second" }
        }
    }

    @Test
    fun pacer_answersTheSameForEveryCallerOnOneFrame() {
        val pacer = FramePacer()

        assertEquals(pacer.isTick(0L), pacer.isTick(0L))
        assertEquals(pacer.isTick(frameNanos(1, hz = 120)), pacer.isTick(frameNanos(1, hz = 120)))
    }

    private fun frameNanos(frame: Int, hz: Int): Long = (frame * 1_000_000_000.0 / hz).roundToLong()
}
