package dev.blakeview.feature.viewer.editor

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ExportEstimateTest {

    private val info = VideoInfo(durationMs = 60_000, width = 1920, height = 1080, hasAudio = true, bitrate = 16_000_000)
    private val originalBytes = 120_000_000L
    private val whole = VideoEdit.initial(60_000)

    @Test
    fun `without picture changes nothing is re-encoded`() {
        assertNull(ExportEstimate.videoBitrate(info, whole))
        assertNull(ExportEstimate.videoBitrate(info, whole.copy(removeAudio = true)))
        assertNull(ExportEstimate.bytes(info, whole, originalBytes))
    }

    @Test
    fun `cutting and cropping keep the quality they had`() {
        assertEquals(16_000_000, ExportEstimate.videoBitrate(info, whole.withTrimEnd(30_000, 60_000)))
        val half = whole.copy(crop = CropRect(0f, 0f, 0.5f, 1f))
        assertEquals(8_000_000, ExportEstimate.videoBitrate(info, half))
    }

    @Test
    fun `the smaller the picture, the less it weighs`() {
        val weights = listOf(1.0, 0.9, 0.75, 0.5, 0.25, 0.14).map { scale ->
            if (scale == 1.0) originalBytes else assertNotNull(ExportEstimate.bytes(info, whole.copy(scale = scale), originalBytes))
        }
        assertEquals(weights.sortedDescending().distinct(), weights)
        val half = weights[3].toDouble() / originalBytes
        assertTrue(half in 0.3..0.4, "half the size weighs $half of the original")
    }

    @Test
    fun `light videos also lose weight`() {
        // Like the ones messaging apps send: below the minimum used for full-size copies.
        val light = info.copy(width = 848, height = 480, bitrate = 1_200_000)
        val bitrate = assertNotNull(ExportEstimate.videoBitrate(light, whole.copy(scale = 0.5)))
        assertTrue(bitrate in 300_000..600_000, "$bitrate")
        assertTrue(ExportEstimate.bytes(light, whole.copy(scale = 0.5), 9_000_000)!! < 5_000_000)
    }

    @Test
    fun `tiny videos keep losing weight`() {
        val light = info.copy(width = 848, height = 480, bitrate = 1_200_000)
        val bitrates = listOf(0.3, 0.2, 0.15, 0.1).map { assertNotNull(ExportEstimate.videoBitrate(light, whole.copy(scale = it))) }
        assertEquals(bitrates.sortedDescending().distinct(), bitrates)
    }

    @Test
    fun `a file that does not say its bitrate also loses weight`() {
        assertEquals(16_000_000, ExportEstimate.averageBitrate(originalBytes, 60_000))
        assertNull(ExportEstimate.averageBitrate(0, 60_000))
        assertNull(ExportEstimate.averageBitrate(originalBytes, 0))
        val heavyPicture = info.copy(width = 4000, height = 3000, bitrate = ExportEstimate.averageBitrate(originalBytes, 60_000))
        val half = ExportEstimate.bytes(heavyPicture, whole.copy(scale = 0.5), originalBytes)!!
        assertTrue(half < originalBytes * 0.4, "$half")
    }

    @Test
    fun `the estimate counts only the chosen piece and its sound`() {
        val edit = whole.copy(scale = 0.5)
        val full = ExportEstimate.bytes(info, edit, originalBytes)!!
        val piece = ExportEstimate.bytes(info, edit.withTrimEnd(30_000, 60_000), originalBytes)!!
        assertEquals(full / 2.0, piece.toDouble(), 2.0)
        assertTrue(ExportEstimate.bytes(info, edit.copy(removeAudio = true), originalBytes)!! < full)
    }
}
