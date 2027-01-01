package dev.blakeview.feature.viewer.editor

import kotlin.math.abs
import kotlin.math.min
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

private val HD = PixelSize(1920, 1080)
private val SIZES = listOf(
    HD, PixelSize(1080, 1920), PixelSize(3840, 2160), PixelSize(512, 512), PixelSize(848, 478),
    PixelSize(1280, 544), PixelSize(1079, 1919), PixelSize(641, 359), PixelSize(1440, 3088),
)

class DownscaleTest {

    @Test
    fun `a square video stays square`() {
        val full = PixelSize(512, 512)
        for (side in listOf(500, 300, 256, 144)) {
            assertEquals(PixelSize(side, side), Downscale.size(full, Downscale.scaleForSide(side, full.width)))
        }
        for (percent in Downscale.minPercent(full)..100) {
            val size = Downscale.size(full, Downscale.scaleForPercent(percent))
            assertEquals(size.width, size.height, "$percent %")
        }
    }

    @Test
    fun `usual sizes come out as expected`() {
        assertEquals(PixelSize(960, 540), Downscale.size(HD, 0.5))
        assertEquals(PixelSize(1440, 810), Downscale.size(HD, 0.75))
        assertEquals(PixelSize(480, 270), Downscale.size(HD, 0.25))
        assertEquals(PixelSize(1280, 720), Downscale.size(HD, Downscale.scaleForSide(1280, HD.width)))
        assertEquals(PixelSize(1280, 720), Downscale.size(HD, Downscale.scaleForSide(720, HD.height)))
        assertEquals(PixelSize(720, 1280), Downscale.size(PixelSize(1080, 1920), Downscale.scaleForSide(720, 1080)))
    }

    @Test
    fun `it never grows, sizes are even and the proportion is kept`() {
        for (full in SIZES) {
            for (percent in 1..99) {
                val size = Downscale.size(full, Downscale.scaleForPercent(percent))
                val message = "$full at $percent % is $size"
                assertTrue(size.width <= full.width && size.height <= full.height, message)
                assertTrue(size.width % 2 == 0 && size.height % 2 == 0, message)
                assertTrue(size.shortSide >= Downscale.MIN_SHORT_SIDE, message)
                // Changing one side by a pixel at most would give the exact proportion.
                val exactWidth = size.height.toDouble() * full.width / full.height
                val exactHeight = size.width.toDouble() * full.height / full.width
                assertTrue(min(abs(size.width - exactWidth), abs(size.height - exactHeight)) <= 1.0, message)
            }
        }
    }

    @Test
    fun `the typed side is the one that is saved`() {
        for (full in SIZES) {
            val smallest = Downscale.size(full, 0.0)
            for (width in smallest.width until full.width) {
                assertEquals(width - width % 2, Downscale.size(full, Downscale.scaleForSide(width, full.width)).width, "$full to $width")
            }
            for (height in smallest.height until full.height) {
                assertEquals(height - height % 2, Downscale.size(full, Downscale.scaleForSide(height, full.height)).height, "$full to $height")
            }
        }
    }

    @Test
    fun `it cannot be enlarged`() {
        assertEquals(1.0, Downscale.scaleForSide(1920, 1920))
        assertEquals(1.0, Downscale.scaleForSide(4000, 1920))
        assertEquals(1.0, Downscale.scaleForPercent(150))
        assertEquals(HD, Downscale.size(HD, 3.0))
        assertEquals(PixelSize(1079, 1919), Downscale.size(PixelSize(1079, 1919), 1.0))
    }

    @Test
    fun `very small or unknown pictures are left as they are`() {
        assertFalse(Downscale.canReduce(PixelSize(20, 16)))
        assertFalse(Downscale.canReduce(PixelSize(0, 0)))
        assertEquals(PixelSize(20, 16), Downscale.size(PixelSize(20, 16), 0.5))
        assertEquals(PixelSize(0, 0), Downscale.size(PixelSize(0, 0), 0.5))
        assertTrue(Downscale.canReduce(PixelSize(160, 120)))
        assertEquals(PixelSize(80, 60), Downscale.size(PixelSize(160, 120), 0.5))
    }

    @Test
    fun `below 144 pixels it is allowed with a warning`() {
        assertEquals(PixelSize(96, 54), Downscale.size(HD, 0.05))
        assertTrue(Downscale.isRisky(HD, 0.05))
        assertTrue(Downscale.isRisky(HD, Downscale.scaleForSide(142, HD.height)))
        assertFalse(Downscale.isRisky(HD, Downscale.scaleForSide(144, HD.height)))
        assertFalse(Downscale.isRisky(HD, 1.0))
        // A picture that is already small is only warned about if it is reduced even more.
        assertFalse(Downscale.isRisky(PixelSize(160, 120), 1.0))
        assertTrue(Downscale.isRisky(PixelSize(160, 120), 0.9))
        assertFalse(Downscale.isRisky(PixelSize(0, 0), 0.5))
    }

    @Test
    fun `the percentage shown can always be typed`() {
        for (full in SIZES) for (height in 16..200 step 2) {
            val shown = SizeEntry.value(full, Downscale.scaleForSide(height, full.height), SizeField.PERCENT)
            assertTrue(SizeEntry.parse(full, SizeField.PERCENT, shown) != null, "$full to $height shows $shown %")
        }
    }

    @Test
    fun `turning or cropping afterwards keeps the reduction`() {
        val half = VideoEdit.initial(1000).copy(scale = 0.5)
        assertEquals(PixelSize(960, 540), Downscale.size(half.croppedSize(1920, 1080), half.scale))
        val turned = half.rotatedLeft()
        assertEquals(PixelSize(540, 960), Downscale.size(turned.croppedSize(1920, 1080), turned.scale))
        val square = half.copy(crop = CropMath.fit(1f, 1920f / 1080))
        assertEquals(PixelSize(1080, 1080), square.croppedSize(1920, 1080))
        assertEquals(PixelSize(540, 540), Downscale.size(square.croppedSize(1920, 1080), square.scale))
    }

    @Test
    fun `reducing is a change to save but not one of the crop tool`() {
        val edit = VideoEdit.initial(1000).copy(scale = 0.5)
        assertTrue(edit.hasChanges(1000))
        assertFalse(edit.hasPictureChanges)
        assertFalse(edit.copy(scale = 1.0).hasChanges(1000))
    }

    @Test
    fun `typed numbers are accepted only inside the limits`() {
        assertEquals(28..1920, SizeEntry.range(HD, SizeField.WIDTH))
        assertEquals(16..1080, SizeEntry.range(HD, SizeField.HEIGHT))
        assertEquals(2..100, SizeEntry.range(HD, SizeField.PERCENT))
        assertEquals(0.5, SizeEntry.parse(HD, SizeField.PERCENT, "50"))
        assertEquals(0.5, SizeEntry.parse(HD, SizeField.HEIGHT, "540"))
        for (wrong in listOf("", "0", "1", "101", "99999")) assertNull(SizeEntry.parse(HD, SizeField.PERCENT, wrong), wrong)
        assertNull(SizeEntry.parse(HD, SizeField.WIDTH, "1921"))
        assertNull(SizeEntry.parse(HD, SizeField.WIDTH, "20"))
        for (full in SIZES) for (field in SizeField.entries) {
            val range = SizeEntry.range(full, field)
            listOf(range.first, range.last).forEach { assertTrue(SizeEntry.parse(full, field, "$it") != null, "$full $field $it") }
        }
    }
}
