package dev.blakeview.feature.viewer.editor

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.source.ClippingMediaSource
import androidx.test.core.app.ApplicationProvider
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.test.assertEquals
import kotlin.test.assertIs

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
}
