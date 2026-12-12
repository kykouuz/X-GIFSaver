package io.github.xgifsaver.encode

import org.junit.Assert.assertEquals
import org.junit.Test

class FramePlanTest {
    private fun fps(rate: Double, frames: Int) = (0 until frames).map { (it * 1_000_000 / rate).toLong() }
    private fun endOf(rate: Double, frames: Int) = (frames * 1_000_000 / rate).toLong()

    @Test fun `30 fps keeps every frame with 3-4-3 delays and exact total`() {
        val plan = FramePlan.plan(fps(30.0, 30), endOf(30.0, 30))
        assertEquals(30, plan.size)
        assertEquals(100, plan.sumOf { it.delayCs })
        assertEquals(listOf(3, 4, 3), plan.take(3).map { it.delayCs })
    }

    @Test fun `25 fps is exactly 4 cs per frame`() {
        val plan = FramePlan.plan(fps(25.0, 50), endOf(25.0, 50))
        assertEquals(50, plan.size)
        plan.forEach { assertEquals(4, it.delayCs) }
    }

    @Test fun `60 fps merges down to at most 50 fps without changing duration`() {
        val plan = FramePlan.plan(fps(60.0, 120), endOf(60.0, 120))
        assertEquals(200, plan.sumOf { it.delayCs })
        plan.forEach { assert(it.delayCs >= 2) }
        assertEquals(100, plan.size)
        plan.forEach { assertEquals(2, it.delayCs) }
    }

    @Test fun `variable frame timing is preserved`() {
        val plan = FramePlan.plan(listOf(0, 100_000, 150_000, 700_000), 1_000_000)
        assertEquals(listOf(10, 5, 55, 30), plan.map { it.delayCs })
        assertEquals(listOf(0, 1, 2, 3), plan.map { it.sourceIndex })
    }

    @Test fun `non-zero first timestamp is treated as the origin`() {
        val plan = FramePlan.plan(listOf(500_000, 600_000), 700_000)
        assertEquals(listOf(0L, 10L), plan.map { it.startCs })
        assertEquals(listOf(10, 10), plan.map { it.delayCs })
    }

    @Test fun `too short last frame merges into the previous one`() {
        val plan = FramePlan.plan(listOf(0, 100_000, 195_000), 200_000)
        assertEquals(listOf(10, 10), plan.map { it.delayCs })
    }

    @Test fun `single frame gets at least the minimum delay`() {
        val plan = FramePlan.plan(listOf(0), 0)
        assertEquals(listOf(PlannedFrame(0, 0, 2)), plan)
    }

    @Test fun `encoder timestamps carry the last delay as leading gap`() {
        val plan = FramePlan.plan(listOf(0, 100_000), 300_000)
        assertEquals(listOf(0.2, 0.3), plan.map { FramePlan.encoderPtsSeconds(plan, it) })
    }

    @Test fun `60 fps sampling shows the frame on screen at each 2 cs slot`() {
        val plan = FramePlan.plan(fps(60.0, 6), endOf(60.0, 6))
        assertEquals(listOf(0, 1, 2, 3, 4), plan.map { it.sourceIndex })
        assertEquals(10, plan.sumOf { it.delayCs })
    }
}
