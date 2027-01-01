package dev.blakeview.feature.viewer.editor.photo

import dev.blakeview.feature.viewer.editor.CropRect
import dev.blakeview.feature.viewer.editor.Framing
import dev.blakeview.feature.viewer.editor.PixelSize
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PhotoEditTest {

    private fun PhotoLight.on(r: Float, g: Float, b: Float): List<Float> = matrix().let { m ->
        (0..2).map { row -> m[row * 5] * r + m[row * 5 + 1] * g + m[row * 5 + 2] * b + m[row * 5 + 4] }
    }

    @Test
    fun `at zero the photo does not change`() {
        val identity = floatArrayOf(1f, 0f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 0f, 1f, 0f)
        PhotoLight().matrix().forEachIndexed { i, v -> assertEquals(identity[i], v, 1e-5f) }
        assertFalse(PhotoEdit().hasChanges)
        assertTrue(PhotoEdit(light = PhotoLight(contrast = 1)).hasChanges)
        assertTrue(PhotoEdit(framing = Framing(mirrored = true)).hasChanges)
    }

    @Test
    fun `each control does what it says`() {
        assertTrue(PhotoLight(brightness = 50).on(100f, 100f, 100f).all { it > 120 })
        assertTrue(PhotoLight(brightness = -50).on(100f, 100f, 100f).all { it < 80 })
        // More contrast: what is dark gets darker and what is light gets lighter.
        assertTrue(PhotoLight(contrast = 50).on(60f, 60f, 60f).all { it < 50 })
        assertTrue(PhotoLight(contrast = 50).on(200f, 200f, 200f).all { it > 210 })
        assertTrue(PhotoLight(contrast = -50).on(60f, 60f, 60f).all { it > 70 })
        val grey = PhotoLight(saturation = -100).on(200f, 50f, 20f)
        assertEquals(grey[0], grey[1], 0.01f)
        assertEquals(grey[1], grey[2], 0.01f)
        val warm = PhotoLight(warmth = 100).on(100f, 100f, 100f)
        assertTrue(warm[0] > 110 && warm[2] < 90)
    }

    @Test
    fun `the crop keeps whole pixels and never nothing`() {
        val size = PixelSize(1001, 333)
        assertEquals(size, cropPixels(CropRect.Full, size).size)
        assertEquals(PixelSize(501, 333), cropPixels(CropRect(0f, 0f, 0.5f, 1f), size).size)
        assertEquals(PixelSize(1, 1), cropPixels(CropRect(0.9999f, 0.9999f, 1f, 1f), size).size)
        assertEquals(PixelSize(1, 1), cropPixels(CropRect.Full, PixelSize(1, 1)).size)
    }
}
