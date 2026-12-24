package dev.blakeview.feature.viewer.editor

import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Real touches on the trim bar: quick over the whole video, precise when the finger rests. */
@RunWith(RobolectricTestRunner::class)
class TrimBarTest {
    @get:Rule val rule = createComposeRule()

    private val duration = 60_000L
    private var start by mutableLongStateOf(0L)
    private var end by mutableLongStateOf(30_000L)
    private val bar = TrimBarState()
    private val calls = mutableListOf<String>()
    private var asked: TrimWindow? = null

    @Before
    fun show() {
        rule.mainClock.autoAdvance = false
        rule.setContent {
            TrimBar(
                state = bar,
                durationMs = duration,
                startMs = start,
                endMs = end,
                positionMs = 0,
                frames = TrimFrames(List(10) { null }),
                controls = TrimControls(
                    onDragStart = { calls += "start $it" },
                    onStartChange = { start = it },
                    onEndChange = { end = it },
                    onSeek = { calls += "seek" },
                    onDragEnd = { calls += "end $it" },
                    onPrecise = { calls += "precise" },
                    onWindow = { asked = it },
                    onNudge = { _, _ -> },
                    onSet = { _, _ -> },
                    onMarkHere = {},
                ),
                description = "tira",
                modifier = Modifier.width(312.dp), // 280 dp of video between the handles.
            )
        }
        rule.mainClock.advanceTimeBy(100)
    }

    private fun touch(block: TouchInjectionScope.() -> Unit) {
        rule.onNodeWithContentDescription("tira").performTouchInput(block)
        rule.mainClock.advanceTimeBy(32)
    }

    /** The end handle is in the middle of the bar. */
    private fun TouchInjectionScope.endHandle() = Offset(width / 2f + 8.dp.toPx(), height / 2f)
    private fun rest() = rule.mainClock.advanceTimeBy(700)

    @Test
    fun aQuickDragMovesOverTheWholeVideo() {
        touch { down(endHandle()) }
        touch { moveBy(Offset(28.dp.toPx(), 0f)) }
        assertEquals(36_000.0, end.toDouble(), 150.0)
        assertNull(bar.window)
        touch { up() }
        assertEquals(listOf("start END", "end END"), calls)
    }

    @Test
    fun restingOnAHandleEnlargesTheBarAndPicksMilliseconds() {
        touch { down(endHandle()) }
        rest()
        assertTrue(bar.precise)
        assertEquals(30_000L, end) // Enlarging does not move the cut.
        assertEquals(2_000.0, bar.window!!.spanMs, 0.01)
        assertNotNull(asked)
        touch { moveBy(Offset(28.dp.toPx(), 0f)) }
        assertEquals(30_200.0, end.toDouble(), 10.0) // The same 28 dp were 6 seconds before.
        touch { up() }
        rest()
        assertNull(bar.window)
        assertNull(asked)
        assertEquals(listOf("start END", "precise", "end END"), calls)
    }

    @Test
    fun stoppingAfterAQuickDragAlsoEnlarges() {
        touch { down(endHandle()) }
        touch { moveBy(Offset(28.dp.toPx(), 0f)) }
        val stopped = end
        rest()
        assertTrue(bar.precise)
        assertEquals(stopped, end)
        touch { up() }
    }

    @Test
    fun pushingAgainstTheEndGoesOnAlongTheVideo() {
        touch { down(endHandle()) }
        rest()
        touch { moveBy(Offset(139.dp.toPx(), 0f)) }
        val before = end
        rest()
        assertTrue(end > before + 200)
        assertTrue(bar.window!!.endMs <= duration)
        touch { up() }
    }

    @Test
    fun thePlayheadIsNotEnlarged() {
        touch { down(Offset(60.dp.toPx(), height / 2f)) }
        rest()
        assertTrue(!bar.precise && bar.window == null)
        touch { up() }
        assertEquals(30_000L, end)
    }
}
