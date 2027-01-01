package dev.blakeview.feature.viewer.editor

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.GlMatrixTransformation
import androidx.media3.effect.MatrixTransformation
import androidx.media3.exoplayer.source.ClippingMediaSource
import androidx.test.core.app.ApplicationProvider
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * Guards the bug where "Guardar copia" saved the whole video: the cut must reach the source that
 * reads the file, which only happens when that source is wrapped in a [ClippingMediaSource].
 */
@OptIn(UnstableApi::class)
@RunWith(RobolectricTestRunner::class)
class ExportSourceTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val uri = Uri.parse("content://media/external/video/media/42")

    private fun request(edit: VideoEdit) = VideoExporter.Request(
        uri = uri,
        durationMs = 10_000,
        edit = edit,
        audioOnly = false,
        videoBitrate = 8_000_000,
    )

    private fun exportedSource(edit: VideoEdit) = VideoExporter(context).composition(request(edit))
        .sequences.single().editedMediaItems.single().mediaItem
        .let { VideoExporter.localMediaSourceFactory(context).createMediaSource(it) }

    @Test
    fun `the cut is passed to the export to the millisecond`() {
        val edit = VideoEdit.initial(10_000).withTrimStart(1_234, 10_000).withTrimEnd(5_678, 10_000)
        val item = VideoExporter(context).composition(request(edit))
            .sequences.single().editedMediaItems.single().mediaItem
        assertEquals(uri, item.localConfiguration?.uri)
        assertEquals(1_234L, item.clippingConfiguration.startPositionMs)
        assertEquals(5_678L, item.clippingConfiguration.endPositionMs)
    }

    @Test
    fun `a piece cut at both ends is read through a clipping source`() {
        val edit = VideoEdit.initial(10_000).withTrimStart(1_234, 10_000).withTrimEnd(5_678, 10_000)
        assertIs<ClippingMediaSource>(exportedSource(edit))
    }

    @Test
    fun `a piece cut only at the start or only at the end is clipped too`() {
        val fromStart = VideoEdit.initial(10_000).withTrimStart(2_000, 10_000)
        assertIs<ClippingMediaSource>(exportedSource(fromStart))
        val item = VideoExporter(context).composition(request(fromStart))
            .sequences.single().editedMediaItems.single().mediaItem
        assertEquals(C.TIME_END_OF_SOURCE, item.clippingConfiguration.endPositionMs)

        val toEnd = VideoEdit.initial(10_000).withTrimEnd(7_500, 10_000)
        assertIs<ClippingMediaSource>(exportedSource(toEnd))
    }

    /** Size of the frames that come out of the export's effects for a [width] × [height] video. */
    private fun exportedSize(edit: VideoEdit, width: Int, height: Int): PixelSize {
        val effects = VideoExporter(context).composition(request(edit))
            .sequences.single().editedMediaItems.single().effects.videoEffects
        return effects.fold(PixelSize(width, height)) { size, effect ->
            assertIs<GlMatrixTransformation>(effect).configure(size.width, size.height).let { PixelSize(it.width, it.height) }
        }
    }

    @Test
    fun `the saved video has the size shown in the editor`() {
        val plain = VideoEdit.initial(10_000)
        assertEquals(PixelSize(1920, 1080), exportedSize(plain, 1920, 1080))
        assertEquals(PixelSize(500, 500), exportedSize(plain.copy(scale = Downscale.scaleForSide(500, 512)), 512, 512))
        assertEquals(PixelSize(1280, 720), exportedSize(plain.copy(scale = Downscale.scaleForSide(1280, 1920)), 1920, 1080))

        val crops = listOf(CropRect.Full, CropMath.fit(1f, 16f / 9), CropRect(0.1f, 0.2f, 0.83f, 0.9f))
        for (crop in crops) for (turns in 0..3) for (mirrored in listOf(false, true)) for (scale in listOf(0.9, 0.5, 0.3)) {
            val edit = plain.copy(crop = crop, quarterTurns = turns, mirrored = mirrored, scale = scale)
            val shown = Downscale.size(edit.croppedSize(1920, 1080), scale)
            assertEquals(shown, exportedSize(edit, 1920, 1080), "$edit")
        }
    }

    @Test
    fun `reducing does not hide or deform any part of the picture`() {
        val effect = VideoExporter.videoEffects(VideoEdit.initial(10_000).copy(scale = 0.3)).single()
        val shrink = assertIs<MatrixTransformation>(effect)
        shrink.configure(1920, 1080)
        assertTrue(shrink.getMatrix(0).isIdentity)
    }
}
