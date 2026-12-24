package dev.blakeview.feature.viewer

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ForwardingRenderer
import androidx.media3.exoplayer.Renderer
import androidx.media3.exoplayer.RendererCapabilities
import androidx.media3.exoplayer.audio.AudioRendererEventListener
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.exoplayer.metadata.MetadataOutput
import androidx.media3.exoplayer.text.TextOutput
import androidx.media3.exoplayer.video.VideoRendererEventListener
import io.github.anilbeesetti.nextlib.media3ext.ffdecoder.FfmpegVideoRenderer
import io.github.anilbeesetti.nextlib.media3ext.ffdecoder.NextRenderersFactory

/**
 * NextLib's renderers with a smaller attack surface. A video can come from anyone (WhatsApp,
 * Downloads…) and FFmpeg is native code, so only what the gallery really uses is reachable:
 *
 * - **MPEG-1/2 is decoded by FFmpeg on a single thread.** The bundled FFmpeg (9.0.1) has a heap
 *   overflow in its MPEG-2 decoder (CVE-2026-145314) that needs slice threading, which FFmpeg only
 *   uses with more than one thread. Those old formats are light enough for one thread. Only the
 *   formats in [MULTI_THREADED] use every core; anything else, now or in a future NextLib, gets one.
 * - **No subtitle renderers.** The app shows no subtitles, but libass, FreeType and HarfBuzz would
 *   still parse the subtitles and fonts embedded in every video.
 */
@OptIn(UnstableApi::class)
internal class SafeRenderersFactory(context: Context) : NextRenderersFactory(context) {

    override fun buildVideoRenderers(
        context: Context,
        extensionRendererMode: Int,
        mediaCodecSelector: MediaCodecSelector,
        enableDecoderFallback: Boolean,
        eventHandler: Handler,
        eventListener: VideoRendererEventListener,
        allowedVideoJoiningTimeMs: Long,
        out: ArrayList<Renderer>,
    ) {
        super.buildVideoRenderers(
            context,
            extensionRendererMode,
            mediaCodecSelector,
            enableDecoderFallback,
            eventHandler,
            eventListener,
            allowedVideoJoiningTimeMs,
            out,
        )
        // Last, so it only gets the videos that no other renderer accepts.
        out += FfmpegVideoRenderer(
            allowedVideoJoiningTimeMs,
            eventHandler,
            eventListener,
            MAX_DROPPED_VIDEO_FRAME_COUNT_TO_NOTIFY,
            /* threads = */ 1,
            BUFFERS,
            BUFFERS,
        )
    }

    override fun buildTextRenderers(
        context: Context,
        output: TextOutput,
        outputLooper: Looper,
        extensionRendererMode: Int,
        out: ArrayList<Renderer>,
    ) = Unit

    override fun createRenderers(
        eventHandler: Handler,
        videoRendererEventListener: VideoRendererEventListener,
        audioRendererEventListener: AudioRendererEventListener,
        textRendererOutput: TextOutput,
        metadataRendererOutput: MetadataOutput,
    ): Array<Renderer> {
        val renderers = super.createRenderers(
            eventHandler,
            videoRendererEventListener,
            audioRendererEventListener,
            textRendererOutput,
            metadataRendererOutput,
        )
        val ffmpegVideo = renderers.indices.filter {
            renderers[it].trackType == C.TRACK_TYPE_VIDEO && renderers[it].name == FFMPEG_VIDEO
        }
        // NextLib's own (one thread per core) and the single-threaded one added above.
        check(ffmpegVideo.size == 2) { "Unexpected FFmpeg video renderers: ${ffmpegVideo.size}" }
        // Replaced in place: DecoderManager only accepts a player that uses this very array.
        val multiThreaded = ffmpegVideo.first()
        renderers[multiThreaded] = OnlyFormats(renderers[multiThreaded], MULTI_THREADED)
        return renderers
    }

    /** Hides from track selection every format of [renderer] that is not in [mimeTypes]. */
    private class OnlyFormats(renderer: Renderer, private val mimeTypes: Set<String>) : ForwardingRenderer(renderer) {
        private val all = renderer.capabilities

        private val allowed = object : RendererCapabilities {
            override fun getName(): String = all.name
            override fun getTrackType(): Int = all.trackType
            override fun supportsMixedMimeTypeAdaptation(): Int = all.supportsMixedMimeTypeAdaptation()
            override fun setListener(listener: RendererCapabilities.Listener) = all.setListener(listener)
            override fun clearListener() = all.clearListener()
            override fun supportsFormat(format: Format): Int =
                if (format.sampleMimeType in mimeTypes) {
                    all.supportsFormat(format)
                } else {
                    RendererCapabilities.create(C.FORMAT_UNSUPPORTED_SUBTYPE)
                }
        }

        override fun getCapabilities(): RendererCapabilities = allowed
    }

    internal companion object {
        const val FFMPEG_VIDEO = "FfmpegVideoRenderer"

        /** NextLib's own default for input and output buffers. */
        private const val BUFFERS = 4

        val MULTI_THREADED = setOf(
            MimeTypes.VIDEO_H264,
            MimeTypes.VIDEO_H265,
            MimeTypes.VIDEO_AV1,
            MimeTypes.VIDEO_VP8,
            MimeTypes.VIDEO_VP9,
        )
    }
}
