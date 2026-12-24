package dev.blakeview.feature.viewer

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.annotation.OptIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.ContentDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.exoplayer.ExoPlaybackException
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.extractor.text.SubtitleParser
import androidx.media3.extractor.ts.DefaultTsPayloadReaderFactory
import io.github.anilbeesetti.nextlib.media3ext.ffdecoder.DecoderManager
import io.github.anilbeesetti.nextlib.media3ext.ffdecoder.DecoderMode
import io.github.anilbeesetti.nextlib.media3ext.ffdecoder.FfmpegLibrary
import io.github.anilbeesetti.nextlib.media3ext.ffdecoder.FfmpegMediaSourceFactory

/** Something that keeps the current video from playing normally; shown over the video. */
internal sealed interface PlaybackIssue {
    /** The picture plays, but neither the phone nor FFmpeg can decode the sound. */
    data object NoAudio : PlaybackIssue

    /** Nothing can be shown. Another app may still manage it; [code] is the technical reason. */
    data class Unplayable(val reason: Reason, val code: String) : PlaybackIssue

    enum class Reason { UNSUPPORTED_FORMAT, DAMAGED_FILE, UNREADABLE_FILE, OTHER }
}

/**
 * The viewer's only video player, built to play almost anything (like VLC does), in this order:
 * 1. The phone's hardware decoders, then Android's software decoders.
 * 2. The bundled FFmpeg decoders (nextlib) for codecs the phone lacks (AC-3, E-AC-3, DTS, TrueHD,
 *    MPEG-2…). They also take over when a phone decoder accepts a video and then fails,
 *    which is what usually makes a valid file look "corrupt".
 * 3. FFmpeg's demuxer when ExoPlayer cannot read the container itself (WMV/ASF, odd AVI, M2TS…).
 * 4. If the sound still cannot be decoded, the video plays muted with a notice ([PlaybackIssue.NoAudio]).
 *
 * PRIVACY: files are only read through [ContentDataSource] (local `content://` and `file://` URIs).
 * ExoPlayer's HTTP data source is never referenced, so R8 removes it. FFmpeg receives the bytes
 * from that same data source and never opens anything by itself; besides, the app has no INTERNET
 * permission, so Android refuses to create any socket.
 *
 * SECURITY: [SafeRenderersFactory] limits what an untrusted video can reach in the native decoders.
 */
@Stable
@OptIn(UnstableApi::class)
internal class ViewerPlayer(context: Context) {

    private val localOnly = DataSource.Factory { ContentDataSource(context) }
    private val decoders = DecoderManager()

    /** Loading FFmpeg's native libraries is only worth it once a fallback is actually needed. */
    private val ffmpegAvailable by lazy { runCatching { FfmpegLibrary.isAvailable() }.getOrDefault(false) }

    val exo: ExoPlayer = ExoPlayer.Builder(
        context,
        // Also enables decoder fallback and appends the FFmpeg renderers after the phone's own.
        SafeRenderersFactory(context).setDecoderManager(decoders),
        ProgressiveMediaSource.Factory(localOnly, withoutSubtitles(tolerantExtractors())),
    )
        .setTrackSelector(DefaultTrackSelector(context))
        .build()
        .apply { repeatMode = Player.REPEAT_MODE_OFF }

    /** Problem with the current video, or null when it plays normally. Compose state. */
    var issue: PlaybackIssue? by mutableStateOf(null)
        private set

    private var uri: Uri? = null
    private var recoveries = 0
    private var triedFfmpegDemuxer = false

    private val listener = object : Player.Listener {
        override fun onPlayerError(error: PlaybackException) {
            if (recover(error)) return
            // Only the code: the error itself carries the path and name of the video.
            Log.w(TAG, "Cannot play this video: ${error.errorCodeName}")
            issue = PlaybackIssue.Unplayable(error.reason(), error.errorCodeName)
        }

        override fun onTracksChanged(tracks: Tracks) {
            if (tracks.isEmpty || issue is PlaybackIssue.Unplayable) return
            val noVideo = tracks.containsType(C.TRACK_TYPE_VIDEO) && !tracks.isTypeSelected(C.TRACK_TYPE_VIDEO)
            val noAudio = tracks.containsType(C.TRACK_TYPE_AUDIO) && !tracks.isTypeSelected(C.TRACK_TYPE_AUDIO)
            issue = when {
                // No decoder at all for the picture: FFmpeg's demuxer may still describe it better.
                noVideo && recoveries < MAX_RECOVERIES && switchToFfmpegDemuxer() -> {
                    recoveries++
                    null
                }
                noVideo -> {
                    // Otherwise only the sound would play behind a still thumbnail.
                    exo.stop()
                    PlaybackIssue.Unplayable(PlaybackIssue.Reason.UNSUPPORTED_FORMAT, "VIDEO_CODEC_UNSUPPORTED")
                }
                noAudio -> PlaybackIssue.NoAudio
                else -> null
            }
        }
    }

    init {
        decoders.attach(exo)
        exo.addListener(listener)
    }

    /**
     * Plays [uri] (a video) from the start, or stops when null. Speed and volume are kept.
     * With [autoPlay] false it only shows the first frame (the editor starts paused).
     */
    fun play(uri: String?, autoPlay: Boolean = true) {
        resetRecovery()
        val target = uri?.toUri()
        this.uri = target
        if (target == null) {
            exo.stop()
            exo.clearMediaItems()
            return
        }
        exo.setMediaItem(MediaItem.fromUri(target))
        exo.prepare()
        exo.playWhenReady = autoPlay
    }

    fun pause() = exo.pause()

    fun release() {
        exo.removeListener(listener)
        decoders.detach()
        exo.release()
    }

    /** Each video starts again with the normal (fastest) decoders and its sound enabled. */
    private fun resetRecovery() {
        issue = null
        recoveries = 0
        triedFfmpegDemuxer = false
        decoders.selectVideoDecoder(DecoderMode.AUTO)
        decoders.selectAudioDecoder(DecoderMode.AUTO)
        if (C.TRACK_TYPE_AUDIO in exo.trackSelectionParameters.disabledTrackTypes) {
            exo.trackSelectionParameters = exo.trackSelectionParameters.buildUpon()
                .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, false)
                .build()
        }
    }

    /** Tries the next, more tolerant way of playing the current video. False when none is left. */
    private fun recover(error: PlaybackException): Boolean {
        if (uri == null || recoveries >= MAX_RECOVERIES) return false
        val e = error as? ExoPlaybackException ?: return false
        val recovered = when (e.type) {
            ExoPlaybackException.TYPE_RENDERER -> recoverDecoder(e)
            ExoPlaybackException.TYPE_SOURCE -> e.errorCode in CONTAINER_ERRORS && switchToFfmpegDemuxer()
            else -> false
        }
        if (recovered) {
            recoveries++
            Log.i(TAG, "Recovering from ${e.errorCodeName} (attempt $recoveries)")
        }
        return recovered
    }

    /** A decoder failed. The position is kept: playback resumes where it stopped. */
    private fun recoverDecoder(e: ExoPlaybackException): Boolean {
        if (e.rendererIndex == C.INDEX_UNSET) return false
        val failedFfmpeg = e.rendererName?.contains("ffmpeg", ignoreCase = true) == true
        when (exo.getRendererType(e.rendererIndex)) {
            C.TRACK_TYPE_VIDEO -> {
                if (failedFfmpeg || decoders.videoMode == DecoderMode.FFMPEG || !ffmpegAvailable) return false
                decoders.selectVideoDecoder(DecoderMode.FFMPEG)
            }
            C.TRACK_TYPE_AUDIO -> {
                if (!failedFfmpeg && decoders.audioMode != DecoderMode.FFMPEG && ffmpegAvailable) {
                    decoders.selectAudioDecoder(DecoderMode.FFMPEG)
                } else {
                    // Last resort: the picture without sound (onTracksChanged then reports NoAudio).
                    exo.trackSelectionParameters = exo.trackSelectionParameters.buildUpon()
                        .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, true)
                        .build()
                }
            }
            else -> return false
        }
        exo.prepare()
        return true
    }

    private fun switchToFfmpegDemuxer(): Boolean {
        val target = uri ?: return false
        if (triedFfmpegDemuxer || !ffmpegAvailable) return false
        triedFfmpegDemuxer = true
        exo.setMediaSource(FfmpegMediaSourceFactory(localOnly).createMediaSource(MediaItem.fromUri(target)))
        exo.prepare()
        return true
    }

    private companion object {
        const val TAG = "ViewerPlayer"
        const val MAX_RECOVERIES = 4

        val CONTAINER_ERRORS = setOf(
            PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED,
            PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
        )
    }
}

/** Tolerant extractors: seeking in files without an index, odd MPEG-TS / camcorder (.MTS) files. */
@OptIn(UnstableApi::class)
internal fun tolerantExtractors(): DefaultExtractorsFactory = DefaultExtractorsFactory()
    .setConstantBitrateSeekingEnabled(true)
    .setTsExtractorFlags(
        DefaultTsPayloadReaderFactory.FLAG_ALLOW_NON_IDR_KEYFRAMES or
            DefaultTsPayloadReaderFactory.FLAG_ENABLE_HDMV_DTS_AUDIO_STREAMS,
    )

/** The player has no subtitles, so the text tracks of a video are not even parsed. */
@OptIn(UnstableApi::class)
private fun withoutSubtitles(extractors: DefaultExtractorsFactory): DefaultExtractorsFactory =
    extractors.setSubtitleParserFactory(SubtitleParser.Factory.UNSUPPORTED)

private fun PlaybackException.reason(): PlaybackIssue.Reason = when (errorCode) {
    PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
    PlaybackException.ERROR_CODE_DECODER_QUERY_FAILED,
    PlaybackException.ERROR_CODE_DECODING_FAILED,
    PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES,
    PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED,
    -> PlaybackIssue.Reason.UNSUPPORTED_FORMAT

    PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED,
    PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
    -> PlaybackIssue.Reason.DAMAGED_FILE

    PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND,
    PlaybackException.ERROR_CODE_IO_NO_PERMISSION,
    PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE,
    PlaybackException.ERROR_CODE_IO_UNSPECIFIED,
    -> PlaybackIssue.Reason.UNREADABLE_FILE

    else -> PlaybackIssue.Reason.OTHER
}

/** One player per viewer; it pauses when the app goes to the background and is released on exit. */
@Composable
internal fun rememberViewerPlayer(): ViewerPlayer {
    val context = LocalContext.current
    val player = remember { ViewerPlayer(context) }
    DisposableEffect(player) { onDispose { player.release() } }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { player.pause() }
    return player
}
