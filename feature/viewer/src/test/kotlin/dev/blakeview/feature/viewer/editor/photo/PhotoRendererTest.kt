package dev.blakeview.feature.viewer.editor.photo

import android.graphics.Bitmap
import android.graphics.Color
import dev.blakeview.feature.viewer.editor.CropRect
import dev.blakeview.feature.viewer.editor.Framing
import dev.blakeview.feature.viewer.editor.PixelSize
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Really draws photos, with Android's own graphics, and looks at the pixels that come out. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PhotoRendererTest {

    private val w = 60
    private val h = 40

    /** Every pixel has its own colour. */
    private fun colorAt(x: Int, y: Int) = Color.rgb(x * 4, y * 6, (x * 7 + y * 13) % 256)
    private val photo: Bitmap = Bitmap.createBitmap(IntArray(w * h) { colorAt(it % w, it / w) }, w, h, Bitmap.Config.ARGB_8888)

    private fun Bitmap.pixels() = IntArray(width * height).also { getPixels(it, 0, width, 0, 0, width, height) }

    @Test
    fun `turning, flipping and cropping moves every pixel to its place, unchanged`() {
        val crops = listOf(CropRect.Full, CropRect(0.1f, 0.2f, 0.6f, 0.9f))
        for (turns in 0..3) for (mirrored in listOf(false, true)) for (crop in crops) {
            val framing = Framing(turns, mirrored, crop)
            val out = PhotoRenderer.render(photo, PhotoEdit(framing))
            val turned = framing.turnedSize(w, h)
            val kept = cropPixels(crop, turned)
            assertEquals(kept.size, PixelSize(out.width, out.height), "$framing")
            val expected = IntArray(out.width * out.height) { i ->
                // From the finished photo back to the original one.
                var x = i % out.width + kept.left
                val y = i / out.width + kept.top
                if (mirrored) x = turned.width - 1 - x
                when (turns) {
                    0 -> colorAt(x, y)
                    1 -> colorAt(w - 1 - y, x)
                    2 -> colorAt(w - 1 - x, h - 1 - y)
                    else -> colorAt(y, h - 1 - x)
                }
            }
            assertContentEquals(expected, out.pixels(), "$framing")
        }
    }

    @Test
    fun `the turn button shows what it did, flipped or not`() {
        // The top right corner goes to the top left when the photo turns to the left.
        for (start in listOf(Framing(), Framing(mirrored = true), Framing(1), Framing(3, true))) {
            val before = PhotoRenderer.render(photo, PhotoEdit(start))
            val after = PhotoRenderer.render(photo, PhotoEdit(start.rotatedLeft()))
            assertEquals(before.getPixel(before.width - 1, 0), after.getPixel(0, 0), "$start")
            assertEquals(before.getPixel(0, 0), after.getPixel(0, after.height - 1), "$start")
        }
    }

    @Test
    fun `colours change as the matrix says and only then`() {
        val light = PhotoLight(brightness = 20, contrast = 30, saturation = -40, warmth = 25)
        val out = PhotoRenderer.render(photo, PhotoEdit(light = light))
        val m = light.matrix()
        for ((x, y) in listOf(10 to 10, 30 to 20, 50 to 35)) {
            val c = colorAt(x, y)
            val rgb = listOf(Color.red(c), Color.green(c), Color.blue(c))
            val got = out.getPixel(x, y).let { listOf(Color.red(it), Color.green(it), Color.blue(it)) }
            for (row in 0..2) {
                val expected = (rgb.indices.sumOf { (m[row * 5 + it] * rgb[it]).toDouble() } + m[row * 5 + 4]).coerceIn(0.0, 255.0)
                assertEquals(expected, got[row].toDouble(), 2.0, "($x, $y) channel $row")
            }
        }
    }

    @Test
    fun `strokes stay on what they mark when the photo is turned or cropped`() {
        val spot = InkPoint(0.75f, 0.25f) // pixel 45, 10
        for (pen in Pen.entries) {
            val stroke = InkStroke(pen, Color.RED, 0.1f, listOf(spot, InkPoint(0.76f, 0.25f)))
            val plain = PhotoRenderer.render(photo, PhotoEdit(strokes = listOf(stroke)))
            assertTrue(plain.getPixel(45, 10) != colorAt(45, 10), "$pen is drawn")
            assertEquals(colorAt(10, 30), plain.getPixel(10, 30), "$pen only where it was drawn")
            val turned = PhotoRenderer.render(photo, PhotoEdit(Framing(quarterTurns = 1), strokes = listOf(stroke)))
            assertEquals(plain.getPixel(45, 10), turned.getPixel(10, w - 1 - 45), "$pen")
            val cropped = PhotoRenderer.render(photo, PhotoEdit(Framing(crop = CropRect(0.5f, 0f, 1f, 1f)), strokes = listOf(stroke)))
            assertEquals(plain.getPixel(45, 10), cropped.getPixel(15, 10), "$pen")
        }
    }

    @Test
    fun `the pencil covers and the highlighter lets the photo show through`() {
        fun drawn(pen: Pen) = PhotoRenderer.render(
            photo, PhotoEdit(strokes = listOf(InkStroke(pen, Color.YELLOW, 0.2f, listOf(InkPoint(0.2f, 0.5f), InkPoint(0.8f, 0.5f))))),
        ).getPixel(30, 20)
        assertEquals(Color.YELLOW, drawn(Pen.PENCIL))
        val marked = drawn(Pen.HIGHLIGHTER)
        assertTrue(marked != Color.YELLOW && marked != colorAt(30, 20))
    }

    @Test
    fun `huge photos are opened smaller, with the same proportion`() {
        assertEquals(PixelSize(4000, 3000), PhotoRenderer.fitting(PixelSize(4000, 3000), 12_000_000, 4096))
        val huge = PhotoRenderer.fitting(PixelSize(16320, 12240), 12_000_000, 4096)
        assertTrue(huge.width.toLong() * huge.height <= 12_000_000)
        assertEquals(4 / 3.0, huge.width.toDouble() / huge.height, 0.001)
        assertEquals(4096, PhotoRenderer.fitting(PixelSize(20000, 400), 12_000_000, 4096).width)
    }
}
