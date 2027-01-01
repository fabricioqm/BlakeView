package dev.blakeview.feature.viewer.editor.photo

import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import dev.blakeview.feature.viewer.editor.CropRect
import dev.blakeview.feature.viewer.editor.Framing
import dev.blakeview.feature.viewer.editor.PixelSize
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Drawing with real touches on a 300 × 300 dp preview of a square photo. */
@RunWith(RobolectricTestRunner::class)
class PhotoPreviewTest {
    @get:Rule val rule = createComposeRule()

    private val photo = Bitmap.createBitmap(800, 800, Bitmap.Config.ARGB_8888)
    private var edit by mutableStateOf(PhotoEdit())
    private var ink by mutableStateOf(Ink(Pen.PENCIL, Color.RED, 6.dp))

    @Before
    fun show() = rule.setContent {
        PhotoPreview(
            photo = photo, fullSize = PixelSize(800, 800), edit = edit, cropping = false, cropRatio = null, ink = ink,
            onCropChange = {}, onStroke = { edit = edit.copy(strokes = edit.strokes + it) }, modifier = Modifier.size(300.dp),
        )
    }

    private fun touch(block: TouchInjectionScope.() -> Unit) {
        rule.onNodeWithTag(PHOTO_TAG).performTouchInput(block)
        rule.waitForIdle()
    }

    private fun TouchInjectionScope.at(x: Float, y: Float) = Offset(width * x, height * y)

    private fun drag(vararg stops: Pair<Float, Float>) = touch {
        down(at(stops.first().first, stops.first().second))
        stops.drop(1).forEach { moveTo(at(it.first, it.second)) }
        up()
    }

    private fun assertPoint(x: Float, y: Float, point: InkPoint) {
        assertEquals(x, point.x, 0.01f)
        assertEquals(y, point.y, 0.01f)
    }

    @Test
    fun oneFingerDrawsWhereItPasses() {
        drag(0.2f to 0.3f, 0.4f to 0.5f, 0.6f to 0.3f)
        val stroke = edit.strokes.single()
        assertPoint(0.2f, 0.3f, stroke.points.first())
        assertPoint(0.6f, 0.3f, stroke.points.last())
        assertEquals("6 dp of the 300 dp shown", 0.02f, stroke.width, 0.001f)
        drag(0.1f to 0.1f)
        assertEquals("a touch leaves a dot", 2, edit.strokes.size)
    }

    @Test
    fun theStraightLineOnlyHasTwoEnds() {
        ink = ink.copy(pen = Pen.LINE)
        rule.waitForIdle()
        drag(0.1f to 0.1f, 0.5f to 0.9f, 0.9f to 0.2f)
        val stroke = edit.strokes.single()
        assertEquals(2, stroke.points.size)
        assertPoint(0.1f, 0.1f, stroke.points[0])
        assertPoint(0.9f, 0.2f, stroke.points[1])
        drag(0.5f to 0.5f)
        assertEquals("a touch is not a line", 1, edit.strokes.size)
    }

    @Test
    fun twoFingersEnlargeAndDoNotDraw() {
        touch {
            down(0, at(0.4f, 0.5f))
            moveTo(0, at(0.38f, 0.5f))
            down(1, at(0.6f, 0.5f))
            for (i in 1..10) {
                updatePointerTo(0, at(0.38f - 0.02f * i, 0.5f))
                updatePointerTo(1, at(0.6f + 0.02f * i, 0.5f))
                move()
            }
            up(0)
            moveTo(1, at(0.9f, 0.9f))
            up(1)
        }
        assertTrue(edit.strokes.isEmpty())
        rule.onNodeWithContentDescription("Quitar la ampliación", useUnmergedTree = true).assertIsDisplayed()

        // Enlarged, strokes are finer and go where the finger is on the photo.
        drag(0.5f to 0.5f, 0.6f to 0.5f)
        val stroke = edit.strokes.single()
        assertTrue("${stroke.width}", stroke.width < 0.011f)
        assertTrue("${stroke.points}", stroke.points.last().x - stroke.points.first().x < 0.06f)

        rule.onNodeWithContentDescription("Quitar la ampliación", useUnmergedTree = true).performClick()
        rule.waitForIdle()
        drag(0.5f to 0.5f, 0.6f to 0.5f)
        assertPoint(0.5f, 0.5f, edit.strokes.last().points.first())
    }

    @Test
    fun onATurnedAndCroppedPhotoTheStrokeGoesToTheRightPlace() {
        // Turned to the left, the top left corner shown is the top right one of the photo.
        edit = PhotoEdit(Framing(quarterTurns = 1, crop = CropRect(0f, 0f, 0.5f, 0.5f)))
        rule.waitForIdle()
        drag(0f to 0f, 1f to 1f)
        val stroke = edit.strokes.single()
        assertPoint(1f, 0f, stroke.points.first())
        assertPoint(0.5f, 0.5f, stroke.points.last())
    }
}
