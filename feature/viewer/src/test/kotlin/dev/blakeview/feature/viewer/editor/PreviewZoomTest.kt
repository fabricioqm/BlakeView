package dev.blakeview.feature.viewer.editor

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Real touches on the crop frame: two fingers only look closer, they never change the crop. */
@RunWith(RobolectricTestRunner::class)
class PreviewZoomTest {
    @get:Rule val rule = createComposeRule()

    private val start = CropRect(0.25f, 0.25f, 0.75f, 0.75f)
    private var crop by mutableStateOf(start)
    private var taps by mutableIntStateOf(0)
    private val zoom = PreviewZoom()
    private lateinit var geometry: PreviewGeometry

    private fun show() = rule.setContent {
        val px = with(LocalDensity.current) { 1.dp.toPx() }
        geometry = PreviewGeometry(Size(300 * px, 300 * px), aspect = 1f, margin = 20 * px)
        Box(Modifier.size(300.dp).testTag("preview").zoomGestures(zoom, geometry, panWithOneFinger = false)) {
            CropOverlay(
                crop = crop, ratio = null, zoom = zoom, geometry = geometry, pictureSize = PixelSize(2000, 2000), minPixels = 16,
                onCropChange = { crop = it }, onTap = { taps++ }, modifier = Modifier.fillMaxSize(),
            )
        }
    }

    private fun touch(block: TouchInjectionScope.() -> Unit) {
        rule.onNodeWithTag("preview").performTouchInput(block)
        rule.waitForIdle()
    }

    private fun TouchInjectionScope.spread(from: Float, to: Float) {
        for (i in 1..10) {
            val d = from + (to - from) * i / 10
            updatePointerTo(0, center - Offset(d, 0f))
            updatePointerTo(1, center + Offset(d, 0f))
            move()
        }
    }

    private fun pinch() = touch {
        down(0, center - Offset(40f, 0f))
        down(1, center + Offset(40f, 0f))
        spread(40f, 120f)
        up(0)
        // The finger that stays must not drag the crop.
        repeat(5) { moveBy(1, Offset(0f, 15f)) }
        up(1)
    }

    @Test
    fun twoFingersEnlargeWithoutMovingTheCrop() {
        show()
        pinch()
        assertEquals(3f, zoom.scale, 0.3f)
        assertEquals(start, crop)
        assertEquals(0, taps)
    }

    @Test
    fun aSecondFingerUndoesWhatTheFirstHadMoved() {
        show()
        touch {
            down(0, center)
            repeat(6) { moveBy(0, Offset(10f, 0f)) }
        }
        assertTrue("the first finger was moving the crop", crop.left > start.left)
        touch {
            down(1, center + Offset(100f, 0f))
            spread(60f, 120f)
            up(0)
            up(1)
        }
        assertTrue(zoom.isZoomed)
        assertEquals(start, crop)
    }

    @Test
    fun enlargedAFingerInsideLooksAroundAndTheCropStays() {
        show()
        pinch()
        val view = zoom.offset
        touch {
            down(center)
            repeat(10) { moveBy(Offset(0f, 12f)) }
            up()
        }
        assertEquals(start, crop)
        assertTrue("the view moved", zoom.offset.y > view.y + 80f)
    }

    @Test
    fun enlargedTheBordersAreAdjustedWithMorePrecision() {
        show()
        pinch()
        touch {
            // Brings the top border of the crop into view.
            down(center)
            repeat(20) { moveBy(Offset(0f, 12f)) }
            up()
        }
        val frame = zoom.frame(geometry)
        val border = Offset(geometry.viewport.width / 2, frame.top + crop.top * frame.height)
        assertTrue("$border is in view", border.y in 0f..geometry.viewport.height)
        touch {
            down(border)
            repeat(10) { moveBy(Offset(0f, 6f)) }
            up()
        }
        val moved = (crop.top - start.top) * frame.height
        assertTrue("moved $moved px on screen", moved in 30f..61f)
        assertEquals(start, crop.copy(top = start.top))
        assertEquals("the view stays", frame, zoom.frame(geometry))
    }

    @Test
    fun withoutEnlargingTheCropIsMovedFromTheMiddle() {
        show()
        touch {
            down(center)
            repeat(5) { moveBy(Offset(0f, 12f)) }
            up()
        }
        assertTrue(crop.top > start.top)
        assertEquals(start.height, crop.height, 1e-4f)
    }

    @Test
    fun tapsStillReachTheVideo() {
        show()
        touch { down(center); up() }
        assertEquals(1, taps)
    }

    @Test
    fun whatIsUnderTheFingersStaysThere() {
        val g = PreviewGeometry(Size(400f, 800f), aspect = 1f, margin = 20f)
        assertEquals(Rect(20f, 220f, 380f, 580f), zoom.frame(g))
        val finger = Offset(250f, 450f)
        fun under(frame: Rect) = Offset((finger.x - frame.left) / frame.width, (finger.y - frame.top) / frame.height)
        val before = under(zoom.frame(g))
        zoom.transform(g, finger, Offset.Zero, 4f)
        val after = under(zoom.frame(g))
        assertEquals(before.x, after.x, 1e-4f)
        assertEquals(before.y, after.y, 1e-4f)
    }

    @Test
    fun thePictureCannotBeLostAndComesBack() {
        val g = PreviewGeometry(Size(400f, 800f), aspect = 1f, margin = 20f)
        zoom.transform(g, g.viewport.centre(), Offset.Zero, 100f)
        assertEquals(PreviewZoom.MAX_SCALE, zoom.scale)
        zoom.transform(g, g.viewport.centre(), Offset(99_999f, -99_999f), 1f)
        val frame = zoom.frame(g)
        assertEquals("its left edge, with room for the handle", 20f, frame.left, 0.01f)
        assertEquals(780f, frame.bottom, 0.01f)
        zoom.transform(g, g.viewport.centre(), Offset.Zero, 0.001f)
        assertEquals(0f, zoom.offset.getDistance(), 0f)
        assertFalse(zoom.isZoomed)
    }

    private fun Size.centre() = Offset(width / 2, height / 2)

    @Test
    fun aCropMadeEnlargedCanBeChangedLater() {
        val tiny = CropRect(0.01f, 0.01f, 0.03f, 0.03f)
        for (hx in -1..1) for (hy in -1..1) for (ratio in listOf(null, 1f)) for (d in listOf(-0.5f, 0.5f)) {
            val result = CropMath.resize(tiny, hx, hy, d, d, ratio, 1f, minWidth = 0.15f, minHeight = 0.15f)
            assertTrue("$result", result.left >= 0 && result.top >= 0 && result.right <= 1.0001f && result.bottom <= 1.0001f)
            assertTrue("$result", result.width > 0.019f && result.height > 0.019f)
        }
        // 56 px to hold it on a 400 px picture; 8 times larger, down to 96 pixels of the video.
        assertEquals(0.14f, CropMath.minSide(56f, 400f, 1f, 1920, 96), 1e-5f)
        assertEquals(0.05f, CropMath.minSide(56f, 400f, 8f, 1920, 96), 1e-5f)
        assertEquals("small videos are not limited more than before", 0.14f, CropMath.minSide(56f, 400f, 8f, 320, 96), 1e-5f)
    }
}
