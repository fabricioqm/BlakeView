package dev.blakeview.feature.viewer

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.Renderer
import androidx.media3.exoplayer.RendererCapabilities
import androidx.media3.exoplayer.audio.AudioRendererEventListener
import androidx.media3.exoplayer.video.VideoRendererEventListener
import androidx.test.core.app.ApplicationProvider
import io.github.anilbeesetti.nextlib.media3ext.ffdecoder.DecoderManager
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Guards the mitigation of CVE-2026-145314: FFmpeg must never decode MPEG-1/2 with several threads,
 * and the subtitle libraries must stay out of reach.
 */
@OptIn(UnstableApi::class)
@RunWith(RobolectricTestRunner::class)
class SafeRenderersFactoryTest {

    private val context: Context = ApplicationProvider.getApplicationContext()

    private val renderers: Array<Renderer> = SafeRenderersFactory(context).setDecoderManager(DecoderManager()).createRenderers(
        Handler(Looper.getMainLooper()),
        object : VideoRendererEventListener {},
        object : AudioRendererEventListener {},
        { },
        { },
    )

    private val ffmpegVideo = renderers.filter { it.name == SafeRenderersFactory.FFMPEG_VIDEO }

    private fun RendererCapabilities.support(mimeType: String) =
        RendererCapabilities.getFormatSupport(supportsFormat(Format.Builder().setSampleMimeType(mimeType).build()))

    @Test
    fun `the renderer with several threads refuses MPEG`() {
        val multiThreaded = ffmpegVideo.first().capabilities
        listOf(MimeTypes.VIDEO_MPEG, MimeTypes.VIDEO_MPEG2, "video/some-future-format").forEach {
            assertEquals(C.FORMAT_UNSUPPORTED_SUBTYPE, multiThreaded.support(it), it)
        }
    }

    /** In the tests FFmpeg is not loaded, so its own answer is "unsupported type". */
    @Test
    fun `modern formats keep the renderer with several threads`() {
        val multiThreaded = ffmpegVideo.first().capabilities
        listOf("video/avc", "video/hevc", "video/av01", "video/x-vnd.on2.vp8", "video/x-vnd.on2.vp9").forEach {
            assertEquals(C.FORMAT_UNSUPPORTED_TYPE, multiThreaded.support(it), it)
        }
    }

    @Test
    fun `MPEG is only left to the last renderer, which has one thread`() {
        assertEquals(2, ffmpegVideo.size)
        val last = renderers.last { it.trackType == C.TRACK_TYPE_VIDEO }
        assertTrue(last === ffmpegVideo.last())
        assertEquals(1, threadsOf(last))
        assertTrue(threadsOf(ffmpegVideo.first()) >= 1)
    }

    @Test
    fun `no renderer reads subtitles`() =
        assertFalse(renderers.any { it.trackType == C.TRACK_TYPE_TEXT })

    /** The player checks on creation that NextLib still accepts the renderers it is given. */
    @Test
    fun `the viewer's player is created and released`() = ViewerPlayer(context).release()

    /** Unwraps forwarding renderers down to FfmpegVideoRenderer and reads its private thread count. */
    private fun threadsOf(renderer: Renderer): Int {
        var current: Any = renderer
        while (true) {
            val type = current.javaClass
            type.declaredFields.firstOrNull { it.name == "threads" }?.let {
                it.isAccessible = true
                return it.getInt(current)
            }
            val inner = generateSequence<Class<*>>(type) { it.superclass }
                .flatMap { it.declaredFields.asSequence() }
                .first { it.type == Renderer::class.java }
            inner.isAccessible = true
            current = inner.get(current)!!
        }
    }
}
