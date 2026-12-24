package dev.blakeview.feature.viewer.editor

import java.util.Locale
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** A point of the picture, as fractions of the frame (y grows downwards). */
private data class P(val x: Double, val y: Double)

private const val W = 1920.0
private const val H = 1080.0
private val SAMPLES = listOf(P(0.1, 0.2), P(0.9, 0.3), P(0.5, 0.8), P(0.0, 0.0), P(1.0, 1.0), P(0.25, 0.75))
private val ALL_STATES = (0..3).flatMap { q -> listOf(false, true).map { VideoEdit(0, 1000, quarterTurns = q, mirrored = it) } }

/** Where Media3 puts [p] in the saved video: turn counterclockwise (y up), then flip horizontally. */
private fun exported(p: P, edit: VideoEdit): P {
    val x = (p.x - 0.5) * W
    val y = (0.5 - p.y) * H
    val a = Math.toRadians(edit.rotationDegrees.toDouble())
    val rx = x * cos(a) - y * sin(a)
    val ry = x * sin(a) + y * cos(a)
    val fx = if (edit.mirrored) -rx else rx
    val (ow, oh) = if (edit.quarterTurns % 2 == 0) W to H else H to W
    return P(fx / ow + 0.5, 0.5 - ry / oh)
}

/** Where the editor's preview draws [p]: a graphics layer scales, then turns clockwise (y down). */
private fun previewed(p: P, edit: VideoEdit): P {
    val layer = edit.previewLayer()
    val x = (p.x - 0.5) * W * layer.scaleX
    val y = (p.y - 0.5) * H * layer.scaleY
    val a = Math.toRadians(layer.rotationZ.toDouble())
    val rx = x * cos(a) - y * sin(a)
    val ry = x * sin(a) + y * cos(a)
    val (ow, oh) = if (edit.quarterTurns % 2 == 0) W to H else H to W
    return P(rx / ow + 0.5, ry / oh + 0.5)
}

/** A point of the picture on screen after the picture turns 90° counterclockwise. */
private fun turnedLeft(p: P) = P(p.y, 1 - p.x)

private fun assertClose(expected: P, actual: P, message: String) {
    assertTrue(abs(expected.x - actual.x) < 1e-6 && abs(expected.y - actual.y) < 1e-6, "$message: expected $expected, got $actual")
}

private fun assertClose(expected: CropRect, actual: CropRect) {
    listOf(expected.left to actual.left, expected.top to actual.top, expected.right to actual.right, expected.bottom to actual.bottom)
        .forEach { (e, a) -> assertTrue(abs(e - a) < 1e-4f, "expected $expected, got $actual") }
}

class VideoEditTest {

    @Test
    fun `the preview shows exactly what is saved, for every rotation and flip`() {
        ALL_STATES.forEach { edit ->
            SAMPLES.forEach { p -> assertClose(exported(p, edit), previewed(p, edit), "$edit at $p") }
        }
    }

    @Test
    fun `rotate always turns what is seen counterclockwise, also when flipped`() {
        ALL_STATES.forEach { edit ->
            val turned = edit.rotatedLeft()
            SAMPLES.forEach { p -> assertClose(turnedLeft(exported(p, edit)), exported(p, turned), "$edit at $p") }
        }
    }

    @Test
    fun `flip mirrors what is seen horizontally, whatever the rotation`() {
        ALL_STATES.forEach { edit ->
            val flipped = edit.toggledMirror()
            SAMPLES.forEach { p ->
                val seen = exported(p, edit)
                assertClose(P(1 - seen.x, seen.y), exported(p, flipped), "$edit at $p")
            }
        }
    }

    @Test
    fun `the crop region follows the picture when it turns or flips`() {
        val crop = CropRect(0.1f, 0.2f, 0.5f, 0.6f)
        assertClose(CropRect(0.2f, 0.5f, 0.6f, 0.9f), crop.rotatedLeft())
        assertClose(CropRect(0.5f, 0.2f, 0.9f, 0.6f), crop.mirrored())
        var turned = crop
        repeat(4) { turned = turned.rotatedLeft() }
        assertClose(crop, turned)
        assertClose(crop, crop.mirrored().mirrored())

        val edit = VideoEdit(0, 1000, crop = crop).rotatedLeft()
        assertEquals(1, edit.quarterTurns)
        assertClose(crop.rotatedLeft(), edit.crop)
    }

    @Test
    fun `crop is converted to Media3 coordinates with y upwards`() {
        assertEquals(CropRect.Ndc(-1f, 1f, -1f, 1f), CropRect.Full.toNdc())
        val ndc = CropRect(0.25f, 0.1f, 0.75f, 0.5f).toNdc()
        assertEquals(-0.5f, ndc.left, 1e-6f)
        assertEquals(0.5f, ndc.right, 1e-6f)
        assertEquals(0f, ndc.bottom, 1e-6f)
        assertEquals(0.8f, ndc.top, 1e-6f)
    }

    @Test
    fun `a fixed proportion gives the largest centred region`() {
        val landscape = 16f / 9f
        assertClose(CropRect((1f - 0.5625f) / 2f, 0f, (1f + 0.5625f) / 2f, 1f), CropMath.fit(1f, landscape))
        assertClose(CropRect.Full, CropMath.fit(landscape, landscape))
        assertClose(CropRect.Full, CropMath.fit(null, landscape))
        // 16:9 inside a portrait (9:16) frame: full width, and 16:9 in pixels.
        val wide = CropMath.fit(16f / 9f, 9f / 16f)
        assertEquals(1f, wide.width, 1e-4f)
        assertEquals(16f / 9f, wide.width * (9f / 16f) / wide.height, 1e-3f)
    }

    @Test
    fun `resizing with a fixed proportion keeps it in pixels and stays inside the frame`() {
        val aspect = 16f / 9f
        val square = CropMath.fit(1f, aspect)
        val smaller = CropMath.resize(square, 1, 1, -0.1f, -0.05f, 1f, aspect, 0.05f, 0.05f)
        assertEquals(1f, (smaller.width * aspect) / smaller.height, 1e-3f)
        assertEquals(square.left, smaller.left, 1e-6f)
        assertEquals(square.top, smaller.top, 1e-6f)

        val huge = CropMath.resize(smaller, -1, -1, -5f, -5f, 1f, aspect, 0.05f, 0.05f)
        assertTrue(huge.left >= -1e-6f && huge.top >= -1e-6f && huge.right <= 1f + 1e-6f && huge.bottom <= 1f + 1e-6f, "$huge")
        assertEquals(1f, (huge.width * aspect) / huge.height, 1e-3f)

        // Edges only move freely: with a fixed proportion they do nothing.
        assertEquals(smaller, CropMath.resize(smaller, 1, 0, 0.1f, 0f, 1f, aspect, 0.05f, 0.05f))
    }

    @Test
    fun `free resizing respects the minimum size and the frame`() {
        val shrunk = CropMath.resize(CropRect.Full, -1, 0, 2f, 0f, null, 1f, 0.1f, 0.1f)
        assertEquals(0.9f, shrunk.left, 1e-6f)
        val grown = CropMath.resize(CropRect(0.2f, 0.2f, 0.8f, 0.8f), 1, 1, 1f, 1f, null, 1f, 0.1f, 0.1f)
        assertEquals(CropRect(0.2f, 0.2f, 1f, 1f), grown)
        val moved = CropMath.move(CropRect(0.2f, 0.2f, 0.6f, 0.6f), 1f, -1f)
        assertClose(CropRect(0.6f, 0f, 1f, 0.4f), moved)
    }

    @Test
    fun `trimming keeps a minimum length inside the video`() {
        val duration = 8_000L
        val edit = VideoEdit.initial(duration)
        assertFalse(edit.hasChanges(duration))
        assertEquals(7_900L, edit.withTrimStart(9_000, duration).trimStartMs)
        assertEquals(0L, edit.withTrimStart(-5, duration).trimStartMs)
        val trimmed = edit.withTrimStart(2_000, duration).withTrimEnd(2_050, duration)
        assertEquals(2_100L, trimmed.trimEndMs)
        assertEquals(100L, trimmed.trimmedDurationMs)
        assertTrue(trimmed.hasChanges(duration))
        // Any millisecond can be chosen as long as the minimum length is kept.
        assertEquals(1_234L, edit.withTrimStart(1_234, duration).trimStartMs)
        assertEquals(5_678L, edit.withTrimEnd(5_678, duration).trimEndMs)
        // A video shorter than the minimum can still be "trimmed" to its full length.
        val tiny = VideoEdit.initial(80)
        assertEquals(0L, tiny.withTrimStart(50, 80).trimStartMs)
        assertEquals(80L, tiny.withTrimEnd(20, 80).trimEndMs)
    }

    @Test
    fun `cuts move by whole frames and land on frame boundaries`() {
        val frame = 1000.0 / 30 // 33.3 ms
        assertEquals(1_033L, stepFrames(1_000, 1, frame))
        assertEquals(966L, stepFrames(1_000, -1, frame))
        // From a point between two frames it goes to the next boundary in that direction.
        assertEquals(1_066L, stepFrames(1_020, 1, frame))
        // Stepping forward and back returns to the same boundary.
        assertEquals(1_000L, stepFrames(stepFrames(1_000, 1, frame), -1, frame))
        assertEquals(10_000L, (1..300).fold(0L) { ms, _ -> stepFrames(ms, 1, frame) })
        assertEquals(0L, stepFrames(10, -3, frame))
        // 60 fps
        assertEquals(516L, stepFrames(500, 1, 1000.0 / 60))
    }

    @Test
    fun `typed times are read to the millisecond`() {
        assertEquals(67_400L, parseTime("1", "07", "400"))
        assertEquals(5L, parseTime("", "", "5"))
        assertEquals(0L, parseTime("", "", ""))
        assertEquals(75 * 60_000L + 1_001L, parseTime("75", "1", "001"))
        assertEquals(null, parseTime("0", "60", "0"))
        assertEquals(null, parseTime("0", "0", "1000"))
        assertEquals(null, parseTime("0", "-1", "0"))
        assertEquals(null, parseTime("a", "0", "0"))
    }

    @Test
    fun `any edit counts as a change`() {
        val duration = 1_000L
        val base = VideoEdit.initial(duration)
        assertTrue(base.rotatedLeft().hasChanges(duration))
        assertTrue(base.toggledMirror().hasChanges(duration))
        assertTrue(base.copy(removeAudio = true).hasChanges(duration))
        assertTrue(base.copy(crop = CropRect(0f, 0f, 0.5f, 1f)).hasChanges(duration))
        assertFalse(base.rotatedLeft().rotatedLeft().rotatedLeft().rotatedLeft().hasChanges(duration))
    }

    @Test
    fun `fixed proportions swap when the picture turns`() {
        assertEquals(CropAspect.R9_16, CropAspect.R16_9.turned())
        assertEquals(CropAspect.R4_3, CropAspect.R3_4.turned())
        assertEquals(CropAspect.SQUARE, CropAspect.SQUARE.turned())
        assertEquals(16f / 9f, CropAspect.ORIGINAL.lockedRatio(16f / 9f))
        assertEquals(null, CropAspect.FREE.lockedRatio(16f / 9f))
    }

    @Test
    fun `times are shown to the millisecond with the Spanish decimal separator`() {
        val previous = Locale.getDefault()
        Locale.setDefault(Locale.forLanguageTag("es-ES"))
        try {
            assertEquals("1:07,400", preciseTime(67_400))
            assertEquals("0:00,000", preciseTime(0))
            assertEquals("0:05,033", preciseTime(5_033))
            assertEquals("75:01,001", preciseTime(75 * 60_000L + 1_001))
            assertEquals("5,300 s", secondsLabel(5_300))
            assertEquals("0,033 s", secondsLabel(33))
        } finally {
            Locale.setDefault(previous)
        }
    }
}
