package dev.blakeview.feature.viewer.editor

import java.text.DecimalFormatSymbols
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.roundToLong

/** The piece of the video that the trim bar shows from its left end to its right end. */
internal data class TrimWindow(val startMs: Double, val spanMs: Double) {
    val endMs: Double get() = startMs + spanMs

    /** Where [ms] falls in the bar: 0 is its left end and 1 its right end (it can be outside). */
    fun fractionOf(ms: Long): Float = ((ms - startMs) / spanMs).toFloat()

    fun timeAt(fraction: Float): Long = (startMs + spanMs * fraction).roundToLong()

    /** Moves the window along the video, never past its ends. */
    fun panned(byMs: Double, durationMs: Long): TrimWindow =
        copy(startMs = (startMs + byMs).coerceIn(0.0, (durationMs - spanMs).coerceAtLeast(0.0)))

    companion object {
        /** How much of the video the enlarged bar shows: about 6 ms for every dp of the finger. */
        private const val ZOOM_SPAN_MS = 2_000.0

        /** Frames that fill the enlarged bar. */
        const val DETAIL_FRAMES = 8

        fun whole(durationMs: Long) = TrimWindow(0.0, durationMs.coerceAtLeast(1).toDouble())

        fun zoomSpan(durationMs: Long): Double = minOf(ZOOM_SPAN_MS, durationMs.coerceAtLeast(1) / 2.0)

        /** Every how much of the video the enlarged bar has a frame. */
        fun detailStep(durationMs: Long): Double = zoomSpan(durationMs) / DETAIL_FRAMES

        /** The frame of [window] nearest to its middle that is not in [known] yet, or null. */
        fun nextDetail(window: TrimWindow, step: Double, known: Set<Int>): Int? {
            val middle = (window.startMs + window.spanMs / 2) / step - 0.5
            // The end of the window is outside: a frame that starts there is not seen.
            val last = ceil(window.endMs / step).toInt() - 1
            return (floor(window.startMs / step).toInt()..last).filter { it !in known }.minByOrNull { abs(it - middle) }
        }

        /** Window of [spanMs] that keeps [ms] at [fraction] of the bar, inside the video. */
        fun around(ms: Long, fraction: Float, spanMs: Double, durationMs: Long): TrimWindow =
            TrimWindow(ms - spanMs * fraction, spanMs).panned(0.0, durationMs)

        /** Length between [from] and [to]; each step enlarges in proportion, so that it looks even. */
        fun spanBetween(from: Double, to: Double, progress: Float): Double = from * (to / from).pow(progress.toDouble())
    }
}

/**
 * How fast the enlarged bar moves along the video when the finger pushes against one of its ends:
 * windows per second, negative towards the start. [grabbedAt] is where the handle was when the bar
 * was enlarged: a handle grabbed right at an end does not move by itself.
 */
internal fun edgeSpeed(fraction: Float, grabbedAt: Float): Float {
    val low = minOf(EDGE, grabbedAt - EDGE_SLACK)
    val high = maxOf(1 - EDGE, grabbedAt + EDGE_SLACK)
    return when {
        fraction < low -> -((low - fraction) / EDGE).coerceAtMost(1.5f)
        fraction > high -> ((fraction - high) / EDGE).coerceAtMost(1.5f)
        else -> 0f
    }
}

private const val EDGE = 0.08f
private const val EDGE_SLACK = 0.03f

/** A mark of the ruler: [labelled] ones carry their time, the rest are dots. */
internal data class RulerMark(val ms: Long, val labelled: Boolean)

/** Marks for [window], with at most [maxLabels] round times and three dots between each two. */
internal fun rulerMarks(window: TrimWindow, durationMs: Long, maxLabels: Int): List<RulerMark> {
    val step = RULER_STEPS.firstOrNull { window.spanMs / it <= maxLabels } ?: RULER_STEPS.last()
    val dot = step / 4.0
    val first = floor(window.startMs / dot).toLong()
    return generateSequence(first) { it + 1 }
        .map { it to (it * dot).roundToLong() }
        .takeWhile { (_, ms) -> ms <= window.endMs }
        .filter { (_, ms) -> ms >= window.startMs && ms <= durationMs }
        .map { (i, ms) -> RulerMark(ms, labelled = i % 4 == 0L) }
        .toList()
}

private val RULER_STEPS = longArrayOf(
    100, 200, 500, 1_000, 2_000, 5_000, 10_000, 15_000, 30_000,
    60_000, 120_000, 300_000, 600_000, 1_200_000, 3_600_000,
).toList()

/** "1:32" on whole seconds, "1:32,5" between them, with the phone's decimal separator. */
internal fun rulerLabel(ms: Long): String {
    val seconds = ms / 1000
    val whole = String.format(Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60)
    val rest = ms % 1000
    if (rest == 0L) return whole
    return whole + DecimalFormatSymbols.getInstance().decimalSeparator + String.format(Locale.ROOT, "%03d", rest).trimEnd('0')
}
