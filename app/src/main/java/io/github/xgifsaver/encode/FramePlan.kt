package io.github.xgifsaver.encode

import kotlin.math.roundToLong

/** A Source Frame that goes into the Saved GIF, shown for [delayCs] hundredths of a second. */
data class PlannedFrame(val sourceIndex: Int, val startCs: Long, val delayCs: Int)

/**
 * Turns Source Frame timestamps into GIF frame delays under Full Fidelity.
 *
 * GIF delays are whole hundredths of a second (cs), and players stretch delays under 2 cs to about
 * 10 cs. Up to 50 fps, each frame's start is rounded on the source's own clock, so rounding never
 * builds up and the total duration stays the same. Above 50 fps, the source is sampled every 2 cs:
 * each slot shows the Source Frame on screen at that moment, and neighbouring frames merge.
 */
object FramePlan {
    const val MIN_DELAY_CS = 2

    /** @param ptsUs presentation timestamps in microseconds, in display order; @param endUs when the last frame stops showing. */
    fun plan(ptsUs: List<Long>, endUs: Long): List<PlannedFrame> {
        require(ptsUs.isNotEmpty()) { "no frames" }
        val origin = ptsUs.first()
        val end = maxOf(((endUs - origin) / 10_000.0).roundToLong(), MIN_DELAY_CS.toLong())
        val fasterThan50Fps = ptsUs.size > end / MIN_DELAY_CS
        val starts = if (fasterThan50Fps) sampleEvery2Cs(ptsUs, origin, end) else roundStarts(ptsUs, origin, end)
        return starts.mapIndexed { k, (src, start) ->
            val next = if (k + 1 < starts.size) starts[k + 1].second else end
            PlannedFrame(src, start, maxOf(MIN_DELAY_CS.toLong(), next - start).toInt())
        }
    }

    private fun roundStarts(ptsUs: List<Long>, origin: Long, end: Long): List<Pair<Int, Long>> {
        val starts = mutableListOf<Pair<Int, Long>>()
        ptsUs.forEachIndexed { i, pts ->
            val start = ((pts - origin) / 10_000.0).roundToLong()
            if (starts.isEmpty() || start - starts.last().second >= MIN_DELAY_CS) starts += i to start
        }
        while (starts.size > 1 && end - starts.last().second < MIN_DELAY_CS) starts.removeAt(starts.lastIndex)
        return starts
    }

    private fun sampleEvery2Cs(ptsUs: List<Long>, origin: Long, end: Long): List<Pair<Int, Long>> {
        val starts = mutableListOf<Pair<Int, Long>>()
        var src = 0
        var slot = 0L
        while (slot + MIN_DELAY_CS <= end || starts.isEmpty()) {
            val slotUs = origin + slot * 10_000
            while (src + 1 < ptsUs.size && ptsUs[src + 1] <= slotUs) src++
            if (starts.lastOrNull()?.first != src) starts += src to slot
            slot += MIN_DELAY_CS
        }
        return starts
    }

    /**
     * When the encoder needs to be told a frame starts, in seconds. gifski uses the gap before the
     * first frame as the last frame's delay, so every frame is shifted by that delay.
     */
    fun encoderPtsSeconds(plan: List<PlannedFrame>, frame: PlannedFrame): Double =
        (frame.startCs + plan.last().delayCs) / 100.0
}
