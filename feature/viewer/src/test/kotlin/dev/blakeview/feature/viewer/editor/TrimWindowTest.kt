package dev.blakeview.feature.viewer.editor

import java.util.Locale
import kotlin.math.abs
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** The part of the video that the trim bar shows, whole and enlarged. */
class TrimWindowTest {
    private val locale = Locale.getDefault()

    @Before fun spanish() = Locale.setDefault(Locale.forLanguageTag("es-ES"))
    @After fun restore() = Locale.setDefault(locale)

    @Test
    fun enlargingKeepsTheHandleUnderTheFinger() {
        val duration = 12_335L
        val whole = TrimWindow.whole(duration)
        val span = TrimWindow.zoomSpan(duration)
        for (ms in listOf(0L, 40L, 3_000L, 8_554L, 12_300L, duration)) {
            val fraction = whole.fractionOf(ms)
            for (step in 0..10) {
                val window = TrimWindow.around(ms, fraction, TrimWindow.spanBetween(whole.spanMs, span, step / 10f), duration)
                assertEquals(fraction, window.fractionOf(ms), 0.0005f)
                assertTrue(window.startMs >= 0 && window.endMs <= duration + 0.001)
            }
        }
    }

    @Test
    fun theSameMovementIsFinerWhenEnlarged() {
        val duration = 130_000L
        val whole = TrimWindow.whole(duration)
        val zoomed = TrimWindow.around(92_000, whole.fractionOf(92_000), TrimWindow.zoomSpan(duration), duration)
        val move = 0.01f
        val at = zoomed.fractionOf(92_000)
        assertEquals(1_300L, whole.timeAt(at + move) - 92_000)
        assertEquals(20L, zoomed.timeAt(at + move) - 92_000)
    }

    @Test
    fun aShortVideoIsStillEnlarged() {
        assertEquals(500.0, TrimWindow.zoomSpan(1_000), 0.0)
        assertEquals(2_000.0, TrimWindow.zoomSpan(60_000), 0.0)
    }

    @Test
    fun movesAlongTheVideoButNotPastItsEnds() {
        val window = TrimWindow(5_000.0, 2_000.0)
        assertEquals(5_500.0, window.panned(500.0, 12_000).startMs, 0.0)
        assertEquals(0.0, window.panned(-9_000.0, 12_000).startMs, 0.0)
        assertEquals(10_000.0, window.panned(90_000.0, 12_000).startMs, 0.0)
    }

    @Test
    fun onlyPushingAgainstAnEndMovesTheVideo() {
        assertEquals(0f, edgeSpeed(0.5f, grabbedAt = 0.5f))
        assertTrue(edgeSpeed(0.01f, grabbedAt = 0.5f) < 0)
        assertTrue(edgeSpeed(0.99f, grabbedAt = 0.5f) > 0)
        // Resting where it was grabbed never moves it, not even at the very ends.
        for (at in listOf(0f, 0.02f, 0.95f, 1f)) assertEquals(0f, edgeSpeed(at, grabbedAt = at))
        assertTrue(edgeSpeed(1.06f, grabbedAt = 0.97f) > 0)
    }

    @Test
    fun rulerMarksAreRoundTimesInsideTheWindow() {
        val whole = rulerMarks(TrimWindow.whole(130_000), 130_000, maxLabels = 5)
        assertEquals(listOf(0L, 30_000L, 60_000L, 90_000L, 120_000L), whole.filter { it.labelled }.map { it.ms })
        val zoomed = rulerMarks(TrimWindow(7_600.0, 2_000.0), 12_335, maxLabels = 5)
        assertEquals(listOf(8_000L, 8_500L, 9_000L, 9_500L), zoomed.filter { it.labelled }.map { it.ms })
        assertTrue(zoomed.all { it.ms in 7_600..9_600 })
        // Several hours still fit.
        assertTrue(rulerMarks(TrimWindow.whole(20_000_000), 20_000_000, maxLabels = 5).size < 40)
    }

    @Test
    fun rulerLabelsAreShort() {
        assertEquals("1:32", rulerLabel(92_000))
        assertEquals("0:08,5", rulerLabel(8_500))
        assertEquals("0:08,05", rulerLabel(8_050))
    }

    @Test
    fun framesAreAskedFromTheMiddleOutwards() {
        val window = TrimWindow(1_000.0, 2_000.0)
        val known = mutableSetOf<Int>()
        val order = generateSequence { TrimWindow.nextDetail(window, 250.0, known)?.also { known += it } }.toList()
        assertEquals((4..11).toList(), order.sorted())
        assertEquals(order, order.sortedBy { abs(it - 7.5) })
        assertNull(TrimWindow.nextDetail(window, 250.0, known))
    }
}
