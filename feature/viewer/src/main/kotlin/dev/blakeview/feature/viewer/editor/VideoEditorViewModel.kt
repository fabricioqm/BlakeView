package dev.blakeview.feature.viewer.editor

import android.content.ContentUris
import android.content.Context
import android.media.MediaMetadataRetriever
import androidx.annotation.OptIn
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.net.toUri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.util.UnstableApi
import androidx.media3.transformer.ExportException
import androidx.navigation.toRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.blakeview.core.data.repository.MediaRepository
import dev.blakeview.core.data.sync.MediaIndexer
import dev.blakeview.core.model.MediaItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.io.IOException
import javax.inject.Inject
import kotlin.math.abs

/** What the editor knows about the video. Width and height are as shown (already upright). */
data class VideoInfo(
    val durationMs: Long,
    val width: Int,
    val height: Int,
    val hasAudio: Boolean,
    val bitrate: Int?,
    /** Average duration of one frame (33.3 ms at 30 fps), for frame-by-frame adjustments. */
    val frameMs: Double = DEFAULT_FRAME_MS,
) {
    companion object {
        const val DEFAULT_FRAME_MS = 1000.0 / 30
    }
}

sealed interface EditorLoad {
    data object Loading : EditorLoad
    data object Unavailable : EditorLoad
    data class Ready(val item: MediaItem, val info: VideoInfo) : EditorLoad
}

enum class ExportKind { VIDEO, AUDIO }

/** What a reduced copy really measures and weighs, read from the saved file, next to the original. */
data class Reduction(val originalSize: PixelSize, val originalBytes: Long, val size: PixelSize, val bytes: Long)

sealed interface ExportState {
    data object Idle : ExportState
    data class Running(val kind: ExportKind, val progress: Float) : ExportState
    /** [copy] is the saved video as the gallery knows it (null for audio, or if not indexed yet). */
    data class Done(
        val kind: ExportKind,
        val saved: SavedMedia,
        val copy: MediaItem? = null,
        /** Only when the size was reduced. */
        val reduction: Reduction? = null,
    ) : ExportState
    data class Failed(val kind: ExportKind, val failure: ExportFailure, val code: String) : ExportState
}

@OptIn(UnstableApi::class)
@HiltViewModel
class VideoEditorViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    @ApplicationContext private val context: Context,
    private val mediaRepository: MediaRepository,
    private val indexer: MediaIndexer,
) : ViewModel() {

    private val mediaId = savedStateHandle.toRoute<VideoEditorRoute>().mediaId

    private val _load = MutableStateFlow<EditorLoad>(EditorLoad.Loading)
    val load: StateFlow<EditorLoad> = _load.asStateFlow()

    private val _edit = MutableStateFlow<VideoEdit?>(null)
    val edit: StateFlow<VideoEdit?> = _edit.asStateFlow()

    /** [FRAME_COUNT] frames spread over the video for the trim bar; null until decoded. */
    private val _frames = MutableStateFlow<List<ImageBitmap?>>(List(FRAME_COUNT) { null })
    val frames: StateFlow<List<ImageBitmap?>> = _frames.asStateFlow()

    /**
     * Frames of the piece enlarged in the trim bar, by position: number n shows the moment
     * n × [TrimWindow.detailStep]. They stay for the next time the same piece is enlarged.
     */
    private val _detailFrames = MutableStateFlow<Map<Int, ImageBitmap>>(emptyMap())
    val detailFrames: StateFlow<Map<Int, ImageBitmap>> = _detailFrames.asStateFlow()
    private val detailWindow = MutableStateFlow<TrimWindow?>(null)

    private val _export = MutableStateFlow<ExportState>(ExportState.Idle)
    val export: StateFlow<ExportState> = _export.asStateFlow()

    private var exportJob: Job? = null
    private val workDir get() = EditorCache.dir(context)

    init {
        viewModelScope.launch {
            // Leftovers of an export interrupted by a crash or a forced stop.
            withContext(Dispatchers.IO) { EditorCache.clear(context) }
            val item = mediaRepository.getByIds(listOf(mediaId)).firstOrNull()?.takeIf { it.isVideo }
            val info = item?.let { withContext(Dispatchers.IO) { readInfo(it) } }
            if (item == null || info == null || info.durationMs <= 0) {
                _load.value = EditorLoad.Unavailable
                return@launch
            }
            _edit.value = VideoEdit.initial(info.durationMs)
            _load.value = EditorLoad.Ready(item, info)
            launch { loadFrames(item, info.durationMs) }
            detailWindow.map { it != null }.distinctUntilChanged().collectLatest { enlarged ->
                if (enlarged) loadDetail(item, info.durationMs)
            }
        }
    }

    fun update(transform: (VideoEdit) -> VideoEdit) = _edit.update { it?.let(transform) }

    /** Asks for the frames of [window], the piece enlarged in the trim bar (null when it is not). */
    internal fun showDetail(window: TrimWindow?) {
        detailWindow.value = window
    }

    /** Saves the edited video as a new file in Movies/BlakeView (see [EditedMediaStore]). */
    fun saveCopy() = startExport(ExportKind.VIDEO)

    /** Saves the sound of the trimmed piece as an .m4a file in Music/BlakeView. */
    fun exportAudio() = startExport(ExportKind.AUDIO)

    fun cancelExport() {
        exportJob?.cancel()
    }

    fun dismissExportResult() {
        if (_export.value !is ExportState.Running) _export.value = ExportState.Idle
    }

    private fun startExport(kind: ExportKind) {
        val ready = _load.value as? EditorLoad.Ready ?: return
        val edit = _edit.value ?: return
        if (exportJob?.isActive == true) return
        exportJob = viewModelScope.launch {
            _export.value = ExportState.Running(kind, 0f)
            val extension = if (kind == ExportKind.VIDEO) "mp4" else "m4a"
            val file = File(workDir, "export-${System.currentTimeMillis()}.$extension")
            try {
                withContext(Dispatchers.IO) { workDir.mkdirs() }
                val request = VideoExporter.Request(
                    uri = ready.item.uri.toUri(),
                    durationMs = ready.info.durationMs,
                    edit = edit,
                    audioOnly = kind == ExportKind.AUDIO,
                    videoBitrate = ExportEstimate.videoBitrate(ready.info, edit),
                )
                VideoExporter(context).export(request, file) { _export.value = ExportState.Running(kind, it) }
                val reduction = if (kind == ExportKind.VIDEO && edit.isReduced) {
                    withContext(Dispatchers.IO) { measure(file, ready) }
                } else {
                    null
                }
                val saved = withContext(Dispatchers.IO) {
                    when (kind) {
                        ExportKind.VIDEO -> EditedMediaStore.saveVideo(context, file, ready.item)
                        ExportKind.AUDIO -> EditedMediaStore.saveAudio(context, file, ready.item)
                    }
                }
                // Show the new copy in the gallery right away (it would appear anyway shortly after).
                val copy = if (kind == ExportKind.VIDEO) {
                    withTimeoutOrNull(SYNC_WAIT_MS) { indexer.syncAndWait() }
                    runCatching { ContentUris.parseId(saved.uri) }.getOrNull()
                        ?.let { id -> mediaRepository.getByIds(listOf(id)).firstOrNull() }
                } else {
                    null
                }
                _export.value = ExportState.Done(kind, saved, copy, reduction)
            } catch (e: CancellationException) {
                _export.value = ExportState.Idle
                throw e
            } catch (e: ExportException) {
                _export.value = ExportState.Failed(kind, e.failure(), e.errorCodeName)
            } catch (e: IOException) {
                _export.value = ExportState.Failed(kind, ExportFailure.FILE_ERROR, e.javaClass.simpleName)
            } catch (e: Exception) {
                _export.value = ExportState.Failed(kind, ExportFailure.OTHER, e.javaClass.simpleName)
            } finally {
                withContext(NonCancellable + Dispatchers.IO) { file.delete() }
            }
        }
    }

    /** The phone's encoder may round the size to what it supports, so the file itself is asked. */
    private fun measure(file: File, ready: EditorLoad.Ready): Reduction? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            fun int(key: Int) = retriever.extractMetadata(key)?.toIntOrNull() ?: 0
            val width = int(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
            val height = int(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
            val upright = int(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION) % 180 == 0
            Reduction(
                originalSize = PixelSize(ready.info.width, ready.info.height),
                originalBytes = ready.item.size,
                size = if (upright) PixelSize(width, height) else PixelSize(height, width),
                bytes = file.length(),
            ).takeIf { it.size.isKnown }
        } catch (_: Exception) {
            null // Only informative: the copy is saved all the same.
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun readInfo(item: MediaItem): VideoInfo {
        val fallback = VideoInfo(
            durationMs = item.durationMs,
            width = item.displayWidth,
            height = item.displayHeight,
            hasAudio = true,
            bitrate = ExportEstimate.averageBitrate(item.size, item.durationMs),
        )
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, item.uri.toUri())
            fun int(key: Int) = retriever.extractMetadata(key)?.toIntOrNull()
            val rotation = int(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION) ?: item.orientation
            val width = int(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH) ?: item.width
            val height = int(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT) ?: item.height
            val upright = rotation % 180 == 0
            val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
                ?.takeIf { it > 0 } ?: item.durationMs
            val frameCount = int(MediaMetadataRetriever.METADATA_KEY_VIDEO_FRAME_COUNT)
            val frameMs = if (frameCount != null && frameCount > 1 && durationMs > 0) {
                (durationMs.toDouble() / frameCount).coerceIn(MIN_FRAME_MS, MAX_FRAME_MS)
            } else {
                VideoInfo.DEFAULT_FRAME_MS
            }
            VideoInfo(
                durationMs = durationMs,
                width = if (upright) width else height,
                height = if (upright) height else width,
                hasAudio = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO) == "yes",
                bitrate = int(MediaMetadataRetriever.METADATA_KEY_BITRATE)?.takeIf { it > 0 }
                    ?: ExportEstimate.averageBitrate(item.size, durationMs),
                frameMs = frameMs,
            )
        } catch (_: Exception) {
            fallback // Formats Android cannot inspect (some only play through FFmpeg).
        } finally {
            runCatching { retriever.release() }
        }
    }

    private suspend fun loadFrames(item: MediaItem, durationMs: Long) = withContext(Dispatchers.IO) {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, item.uri.toUri())
            val frames = MutableList<ImageBitmap?>(FRAME_COUNT) { null }
            for (i in 0 until FRAME_COUNT) {
                ensureActive()
                val timeUs = durationMs * 1000 * (2 * i + 1) / (2 * FRAME_COUNT)
                frames[i] = runCatching {
                    retriever.getScaledFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, FRAME_SIZE, FRAME_SIZE)
                }.getOrNull()?.asImageBitmap()
                _frames.value = frames.toList()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // No preview frames: the trim bar still works, over a plain background.
        } finally {
            runCatching { retriever.release() }
        }
    }

    /** Decodes the exact frames of the enlarged piece, from its middle outwards, while it is enlarged. */
    private suspend fun loadDetail(item: MediaItem, durationMs: Long) = withContext(Dispatchers.IO) {
        val step = TrimWindow.detailStep(durationMs)
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, item.uri.toUri())
            val tried = _detailFrames.value.keys.toMutableSet()
            while (true) {
                ensureActive()
                val window = detailWindow.value ?: break
                val next = TrimWindow.nextDetail(window, step, tried)
                if (next == null) {
                    detailWindow.first { it != window }
                    continue
                }
                tried += next
                val timeUs = ((next + 0.5) * step * 1000).toLong().coerceIn(0, (durationMs - 1).coerceAtLeast(0) * 1000)
                val frame = runCatching {
                    retriever.getScaledFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST, FRAME_SIZE, FRAME_SIZE)
                }.getOrNull()?.asImageBitmap() ?: continue
                _detailFrames.update { kept ->
                    // Far from here they are the least likely to be seen again.
                    val far = if (kept.size < MAX_DETAIL_FRAMES) null else kept.keys.maxByOrNull { abs(it - next) }
                    if (far != null) tried -= far
                    (if (far == null) kept else kept - far) + (next to frame)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // The enlarged bar repeats the frames it already has.
        } finally {
            runCatching { retriever.release() }
        }
    }

    private companion object {
        const val MAX_DETAIL_FRAMES = 48
        const val FRAME_COUNT = 10
        const val FRAME_SIZE = 160
        const val SYNC_WAIT_MS = 3_000L

        /** 240 fps (slow motion) to 5 fps. */
        const val MIN_FRAME_MS = 1000.0 / 240
        const val MAX_FRAME_MS = 200.0
    }
}
