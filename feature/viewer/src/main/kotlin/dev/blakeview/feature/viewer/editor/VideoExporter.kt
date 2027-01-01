package dev.blakeview.feature.viewer.editor

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import android.net.Uri
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.BitmapLoader
import androidx.media3.common.util.Clock
import androidx.media3.common.util.Size
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.ContentDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.effect.Crop
import androidx.media3.effect.MatrixTransformation
import androidx.media3.effect.ScaleAndRotateTransformation
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.transformer.Composition
import androidx.media3.transformer.DefaultAssetLoaderFactory
import androidx.media3.transformer.DefaultDecoderFactory
import androidx.media3.transformer.DefaultEncoderFactory
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import androidx.media3.transformer.VideoEncoderSettings
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import dev.blakeview.feature.viewer.tolerantExtractors
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File

/**
 * Writes the edited video, or just its sound, with Media3 Transformer: the phone's own decoders and
 * encoders, entirely on the device.
 *
 * PRIVACY: the file is read only through [ContentDataSource] (local `content://` / `file://`), the
 * same as the player; nothing is uploaded or downloaded and the app has no INTERNET permission.
 */
@OptIn(UnstableApi::class)
internal class VideoExporter(private val context: Context) {

    data class Request(
        val uri: Uri,
        val durationMs: Long,
        val edit: VideoEdit,
        /** Only the sound of the trimmed piece, as AAC in an .m4a file. */
        val audioOnly: Boolean,
        /** Bitrate for the re-encoded picture; null copies the picture as it is (no re-encoding). */
        val videoBitrate: Int?,
    )

    /**
     * Exports to [output]; [onProgress] receives 0..1 on the main thread. Throws [ExportException]
     * when the phone cannot do it. Cancelling the coroutine stops the export.
     */
    suspend fun export(request: Request, output: File, onProgress: (Float) -> Unit): ExportResult =
        withContext(Dispatchers.Main.immediate) {
            try {
                run(request, output, onProgress, toneMapHdr = false)
            } catch (e: ExportException) {
                // HDR videos (some phones record them) can only be edited as HDR on some devices:
                // convert them to normal colours instead of failing.
                if (request.audioOnly || e.errorCode !in RETRY_AS_SDR) throw e
                Log.i(TAG, "Retrying as SDR after ${e.errorCodeName}")
                output.delete()
                run(request, output, onProgress, toneMapHdr = true)
            }
        }

    private suspend fun run(request: Request, output: File, onProgress: (Float) -> Unit, toneMapHdr: Boolean): ExportResult {
        val outcome = CompletableDeferred<Result<ExportResult>>()
        val transformer = transformer(request, object : Transformer.Listener {
            override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                outcome.complete(Result.success(exportResult))
            }

            override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) {
                outcome.complete(Result.failure(exportException))
            }
        })
        transformer.start(composition(request, toneMapHdr), output.absolutePath)
        val progress = ProgressHolder()
        try {
            while (true) {
                withTimeoutOrNull(PROGRESS_INTERVAL_MS) { outcome.await() }?.let { return it.getOrThrow() }
                if (transformer.getProgress(progress) == Transformer.PROGRESS_STATE_AVAILABLE) {
                    onProgress(progress.progress / 100f)
                }
            }
        } catch (e: CancellationException) {
            transformer.cancel()
            throw e
        }
    }

    /** What is exported: the cut piece of the video with its effects. Internal for ExportSourceTest. */
    internal fun composition(request: Request, toneMapHdr: Boolean = false): Composition {
        val edit = request.edit
        val clipping = MediaItem.ClippingConfiguration.Builder()
            .setStartPositionMs(edit.trimStartMs)
            .setEndPositionMs(if (edit.trimEndMs >= request.durationMs) C.TIME_END_OF_SOURCE else edit.trimEndMs)
            .build()
        val item = MediaItem.Builder().setUri(request.uri).setClippingConfiguration(clipping).build()
        val edited = EditedMediaItem.Builder(item)
            .setRemoveVideo(request.audioOnly)
            .setRemoveAudio(!request.audioOnly && edit.removeAudio)
            .setEffects(if (request.audioOnly) Effects.EMPTY else Effects(emptyList(), videoEffects(edit)))
            .build()
        return Composition.Builder(EditedMediaItemSequence.Builder(edited).build())
            .apply { if (toneMapHdr) setHdrMode(Composition.HDR_MODE_TONE_MAP_HDR_TO_SDR_USING_OPEN_GL) }
            .build()
    }

    private fun transformer(request: Request, listener: Transformer.Listener): Transformer {
        val assetLoaders = DefaultAssetLoaderFactory(
            context,
            DefaultDecoderFactory.Builder(context).setEnableDecoderFallback(true).build(),
            Clock.DEFAULT,
            localMediaSourceFactory(context),
            NoImages,
        )
        val encoders = DefaultEncoderFactory.Builder(context)
            // If the phone cannot encode the requested size or bitrate, use the closest it can.
            .setEnableFallback(true)
            .apply {
                // Requesting settings also makes Transformer re-encode instead of copying the
                // stream, which is what makes a cut land on the exact frame instead of a key frame.
                request.videoBitrate?.let { setRequestedVideoEncoderSettings(VideoEncoderSettings.Builder().setBitrate(it).build()) }
            }
            .build()
        return Transformer.Builder(context)
            .setAssetLoaderFactory(assetLoaders)
            .setEncoderFactory(encoders)
            .apply { if (request.audioOnly) setAudioMimeType(MimeTypes.AUDIO_AAC) }
            .addListener(listener)
            .build()
    }

    /** Only videos are edited: images are never loaded (and no network-capable loader is created). */
    private object NoImages : BitmapLoader {
        override fun supportsMimeType(mimeType: String) = false
        override fun decodeBitmap(data: ByteArray): ListenableFuture<Bitmap> = unsupported()
        override fun loadBitmap(uri: Uri): ListenableFuture<Bitmap> = unsupported()
        private fun unsupported(): ListenableFuture<Bitmap> = Futures.immediateFailedFuture(UnsupportedOperationException())
    }

    /**
     * Shrinks the picture to [scale]. The size is worked out from the frame that really arrives, not
     * from what the file says, so the picture can never be stretched or get black edges.
     */
    private class Shrink(private val scale: Double) : MatrixTransformation {
        private val wholePicture = Matrix()

        override fun configure(inputWidth: Int, inputHeight: Int): Size =
            Downscale.size(PixelSize(inputWidth, inputHeight), scale).let { Size(it.width, it.height) }

        override fun getMatrix(presentationTimeUs: Long): Matrix = wholePicture

        /** Below half the size, skipping pixels would make fine details flicker: average them first. */
        override fun getGlTextureMinFilter(): Int =
            if (scale < 0.5) C.TEXTURE_MIN_FILTER_LINEAR_MIPMAP_LINEAR else C.TEXTURE_MIN_FILTER_LINEAR
    }

    companion object {
        private const val TAG = "VideoExporter"
        private const val PROGRESS_INTERVAL_MS = 200L

        /**
         * Reads only local files. It must be a [DefaultMediaSourceFactory]: that is what applies
         * [MediaItem.ClippingConfiguration] (the cut). A bare `ProgressiveMediaSource.Factory`
         * silently ignores it and the whole video would be exported (checked by ExportSourceTest).
         */
        fun localMediaSourceFactory(context: Context): MediaSource.Factory =
            DefaultMediaSourceFactory(DataSource.Factory { ContentDataSource(context) }, tolerantExtractors())

        private val RETRY_AS_SDR = setOf(
            ExportException.ERROR_CODE_ENCODER_INIT_FAILED,
            ExportException.ERROR_CODE_ENCODING_FORMAT_UNSUPPORTED,
            ExportException.ERROR_CODE_VIDEO_FRAME_PROCESSING_FAILED,
        )

        /**
         * Picture effects, applied in this order to frames already turned upright: rotation
         * (counterclockwise), horizontal flip, crop. The editor's preview applies the same ones.
         * Reducing the size comes last, so that it applies to the part of the picture that is kept.
         */
        fun videoEffects(edit: VideoEdit): List<Effect> = buildList {
            if (edit.quarterTurns != 0) {
                add(ScaleAndRotateTransformation.Builder().setRotationDegrees(edit.rotationDegrees.toFloat()).build())
            }
            if (edit.mirrored) add(ScaleAndRotateTransformation.Builder().setScale(-1f, 1f).build())
            if (!edit.crop.isFull) {
                val ndc = edit.crop.toNdc()
                add(Crop(ndc.left, ndc.right, ndc.bottom, ndc.top))
            }
            if (edit.isReduced) add(Shrink(edit.scale))
        }
    }
}

/** Why an export failed, in terms the user can act on. */
enum class ExportFailure { CANNOT_READ_FORMAT, CANNOT_ENCODE, FILE_ERROR, OTHER }

@OptIn(UnstableApi::class)
internal fun ExportException.failure(): ExportFailure = when (errorCode) {
    ExportException.ERROR_CODE_DECODER_INIT_FAILED,
    ExportException.ERROR_CODE_DECODING_FAILED,
    ExportException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED,
    -> ExportFailure.CANNOT_READ_FORMAT

    ExportException.ERROR_CODE_ENCODER_INIT_FAILED,
    ExportException.ERROR_CODE_ENCODING_FAILED,
    ExportException.ERROR_CODE_ENCODING_FORMAT_UNSUPPORTED,
    -> ExportFailure.CANNOT_ENCODE

    ExportException.ERROR_CODE_IO_UNSPECIFIED,
    ExportException.ERROR_CODE_IO_FILE_NOT_FOUND,
    ExportException.ERROR_CODE_IO_NO_PERMISSION,
    ExportException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE,
    ExportException.ERROR_CODE_MUXING_FAILED,
    -> ExportFailure.FILE_ERROR

    else -> ExportFailure.OTHER
}
