package dev.blakeview.feature.viewer.editor

import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.layout.layout
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material.icons.outlined.ContentCut
import androidx.compose.material.icons.outlined.Crop
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.PhotoSizeSelectLarge
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.SeekParameters
import androidx.media3.ui.compose.PlayerSurface
import androidx.media3.ui.compose.SURFACE_TYPE_TEXTURE_VIEW
import androidx.media3.ui.compose.state.rememberPlayPauseButtonState
import androidx.media3.ui.compose.state.rememberPresentationState
import dev.blakeview.core.designsystem.component.AccentSwitch
import dev.blakeview.core.designsystem.component.PrimaryButton
import dev.blakeview.core.designsystem.theme.BlakeViewTheme
import dev.blakeview.core.model.MediaItem
import dev.blakeview.core.ui.actions.openUriWith
import dev.blakeview.core.ui.actions.openWith
import dev.blakeview.core.ui.actions.shareUri
import dev.blakeview.core.ui.format.Formats
import dev.blakeview.feature.viewer.ImmersiveMode
import dev.blakeview.feature.viewer.MediaErrorPanel
import dev.blakeview.feature.viewer.PlaybackIssue
import dev.blakeview.feature.viewer.R
import dev.blakeview.feature.viewer.ViewerPlayer
import dev.blakeview.feature.viewer.rememberViewerPlayer
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import java.util.Locale
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.roundToLong

@Serializable
data class VideoEditorRoute(val mediaId: Long)

/** The editor's tools; each one is independent and they can be combined before saving. */
internal enum class EditorTool { TRIM, CROP, SIZE, AUDIO }

private val VIDEO_TABS = listOf(
    EditorTab(EditorTool.TRIM, R.string.editor_tool_trim, Icons.Outlined.ContentCut),
    EditorTab(EditorTool.CROP, R.string.editor_tool_crop, Icons.Outlined.Crop),
    EditorTab(EditorTool.SIZE, R.string.editor_tool_size, Icons.Outlined.PhotoSizeSelectLarge),
    EditorTab(EditorTool.AUDIO, R.string.editor_tool_audio, Icons.Outlined.GraphicEq),
)

/** Smaller crops are possible in theory, but many phones cannot create videos that small. */
private const val MIN_CROP_PIXELS = 96

/**
 * Video editor, like Google Photos': cut the length, crop / rotate / flip the picture, reduce its
 * size, remove the sound or export it as audio. It saves a new copy; the original is never modified.
 */
@Composable
fun VideoEditorScreen(
    onClose: () -> Unit,
    onOpenCopy: (MediaItem) -> Unit,
    viewModel: VideoEditorViewModel = hiltViewModel(),
) {
    BlakeViewTheme(darkTheme = true, dynamicColor = false, pureBlack = true) {
        val load by viewModel.load.collectAsStateWithLifecycle()
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            when (val state = load) {
                EditorLoad.Loading -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                EditorLoad.Unavailable ->
                    UnavailablePanel(stringResource(R.string.editor_unavailable), onClose, Modifier.align(Alignment.Center))
                is EditorLoad.Ready -> EditorContent(viewModel, state, onClose, onOpenCopy)
            }
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun EditorContent(
    viewModel: VideoEditorViewModel,
    ready: EditorLoad.Ready,
    onClose: () -> Unit,
    onOpenCopy: (MediaItem) -> Unit,
) {
    val context = LocalContext.current
    val edit = viewModel.edit.collectAsStateWithLifecycle().value ?: return
    val wholeFrames by viewModel.frames.collectAsStateWithLifecycle()
    val detailFrames by viewModel.detailFrames.collectAsStateWithLifecycle()
    val export by viewModel.export.collectAsStateWithLifecycle()
    val info = ready.info
    val item = ready.item
    val frames = remember(wholeFrames, detailFrames, info) {
        TrimFrames(wholeFrames, detailFrames, TrimWindow.detailStep(info.durationMs))
    }

    var tool by rememberSaveable { mutableStateOf(EditorTool.TRIM) }
    var aspect by rememberSaveable { mutableStateOf(CropAspect.FREE) }
    var confirmDiscard by rememberSaveable { mutableStateOf(false) }
    val changed = edit.hasChanges(info.durationMs)
    val exporting = export is ExportState.Running
    val close = { if (changed) confirmDiscard = true else onClose() }

    ImmersiveMode(chromeVisible = true)
    BackHandler(onBack = close)

    val player = rememberViewerPlayer()
    val exo = player.exo
    LaunchedEffect(item.uri) { player.play(item.uri, autoPlay = false) }
    LaunchedEffect(edit.removeAudio) { exo.volume = if (edit.removeAudio) 0f else 1f }
    PauseDuringExport(exo, exporting, resumeAtMs = edit.trimStartMs)
    val positionMs = rememberLoopingPosition(exo, edit.trimStartMs, edit.trimEndMs)
    val showPlay = rememberPlayPauseButtonState(exo).showPlay

    val latestEdit by rememberUpdatedState(edit)
    val togglePlay: () -> Unit = {
        if (exo.isPlaying) {
            exo.pause()
        } else {
            val e = latestEdit
            val position = exo.currentPosition
            if (exo.playbackState == Player.STATE_ENDED || position < e.trimStartMs || position >= e.trimEndMs - 100) {
                exo.setSeekParameters(SeekParameters.EXACT)
                exo.seekTo(e.trimStartMs)
            }
            exo.play()
        }
    }
    val trimControls = rememberTrimControls(exo, viewModel, info)

    Column(Modifier.fillMaxSize().systemBarsPadding()) {
        EditorTopBar(stringResource(R.string.editor_title), canSave = changed && !exporting, onClose = close, onSave = viewModel::saveCopy)
        Box(
            Modifier.weight(1f).fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            val issue = player.issue
            if (issue is PlaybackIssue.Unplayable) {
                MediaErrorPanel(
                    title = stringResource(R.string.editor_unavailable),
                    message = stringResource(R.string.editor_preview_unavailable),
                    code = issue.code,
                    onOpenWith = { openWith(context, item) },
                )
            } else {
                val frameAspect = edit.displayAspect(info.width, info.height)
                EditorPreview(
                    player = player,
                    info = info,
                    edit = edit,
                    showFullFrame = tool == EditorTool.CROP,
                    cropRatio = aspect.lockedRatio(frameAspect),
                    onCropChange = { crop -> viewModel.update { it.copy(crop = crop) } },
                    onTap = togglePlay,
                )
            }
        }
        Column(
            Modifier.fillMaxWidth().heightIn(min = 200.dp).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.Center,
        ) {
            when (tool) {
                EditorTool.TRIM -> TrimPanel(edit, info, frames, positionMs, showPlay, togglePlay, trimControls)
                EditorTool.CROP -> CropPanel(
                    edit = edit,
                    aspect = aspect,
                    info = info,
                    positionMs = positionMs,
                    showPlay = showPlay,
                    onTogglePlay = togglePlay,
                    onAspect = { selected ->
                        aspect = selected
                        if (selected != CropAspect.FREE) {
                            val frameAspect = edit.displayAspect(info.width, info.height)
                            viewModel.update { it.copy(crop = CropMath.fit(selected.lockedRatio(frameAspect), frameAspect)) }
                        }
                    },
                    onRotate = {
                        viewModel.update { it.rotatedLeft() }
                        aspect = aspect.turned()
                    },
                    onMirror = { viewModel.update { it.toggledMirror() } },
                    onReset = {
                        aspect = CropAspect.FREE
                        viewModel.update { it.copy(quarterTurns = 0, mirrored = false, crop = CropRect.Full) }
                    },
                )
                EditorTool.SIZE -> Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    PlaybackRow(showPlay, positionMs, info.durationMs, edit.trimmedDurationMs, togglePlay)
                    SizePanel(
                        full = edit.croppedSize(info.width, info.height),
                        scale = edit.scale,
                        originalBytes = item.size,
                        estimatedBytes = ExportEstimate.bytes(info, edit, item.size),
                        onScale = { scale -> viewModel.update { it.copy(scale = scale) } },
                    )
                }
                EditorTool.AUDIO -> AudioPanel(
                    edit = edit,
                    info = info,
                    frames = frames,
                    positionMs = positionMs,
                    showPlay = showPlay,
                    onTogglePlay = togglePlay,
                    controls = trimControls,
                    exporting = exporting,
                    onRemoveAudioChange = { remove -> viewModel.update { it.copy(removeAudio = remove) } },
                    onExportAudio = {
                        exo.pause()
                        viewModel.exportAudio()
                    },
                )
            }
        }
        ToolTabs(VIDEO_TABS, tool, onSelect = { tool = it })
    }

    if (confirmDiscard) {
        DiscardDialog(
            text = stringResource(R.string.editor_discard_text),
            onDiscard = { confirmDiscard = false; onClose() },
            onKeep = { confirmDiscard = false },
        )
    }

    when (val state = export) {
        ExportState.Idle -> Unit
        is ExportState.Running -> ExportProgressDialog(state, onCancel = viewModel::cancelExport)
        is ExportState.Done -> ExportDoneDialog(
            state = state,
            onShare = { shareUri(context, state.saved.uri, state.saved.mimeType) },
            onOpen = { openUriWith(context, state.saved.uri, state.saved.mimeType) },
            onViewCopy = state.copy?.let { copy ->
                {
                    viewModel.dismissExportResult()
                    onOpenCopy(copy)
                }
            },
            onDone = {
                viewModel.dismissExportResult()
                if (state.kind == ExportKind.VIDEO) onClose()
            },
        )
        is ExportState.Failed -> ExportFailedDialog(state, onDismiss = viewModel::dismissExportResult)
    }
}

/** The phone's video decoder is needed for the export: release it meanwhile, then show the video again. */
@OptIn(UnstableApi::class)
@Composable
private fun PauseDuringExport(exo: ExoPlayer, exporting: Boolean, resumeAtMs: Long) {
    var stopped by remember { mutableStateOf(false) }
    LaunchedEffect(exporting) {
        if (exporting) {
            exo.pause()
            exo.stop()
            stopped = true
        } else if (stopped) {
            stopped = false
            exo.prepare()
            exo.seekTo(resumeAtMs)
        }
    }
}

/** Current position, read every frame; playback loops inside the trimmed piece. */
@OptIn(UnstableApi::class)
@Composable
private fun rememberLoopingPosition(exo: ExoPlayer, startMs: Long, endMs: Long): Long {
    var position by remember { mutableLongStateOf(0L) }
    val start by rememberUpdatedState(startMs)
    val end by rememberUpdatedState(endMs)
    LaunchedEffect(exo) {
        while (isActive) {
            withFrameMillis { }
            val current = exo.currentPosition
            val ended = exo.playbackState == Player.STATE_ENDED
            if ((exo.isPlaying && current >= end) || (ended && exo.playWhenReady)) {
                exo.setSeekParameters(SeekParameters.EXACT)
                exo.seekTo(start)
            }
            position = current
        }
    }
    return position
}

/**
 * How the trim controls move the video:
 * - While a handle or the playhead is dragged the video pauses and follows the finger (key frames,
 *   which is fast); on release it shows the exact frame. If it was playing, it goes on playing, so
 *   the piece can be chosen while watching it: from the new start, or a moment before the new end.
 * - When the bar is enlarged under the finger the drag is precise: the video then shows the exact
 *   frame of the cut, one after another (scrubbing mode never drops the one being decoded).
 * - − / + move a cut one frame, and a typed time sets it to the millisecond; the video then shows
 *   the first frame kept (start) or the last one (end), and keeps playing if it was.
 * - "Start / end here" use the moment being played: the start leaves the video playing, the end
 *   stops it on the last frame kept, ready to be checked frame by frame.
 */
@OptIn(UnstableApi::class)
@Composable
private fun rememberTrimControls(exo: ExoPlayer, viewModel: VideoEditorViewModel, info: VideoInfo): TrimControls =
    remember(exo, viewModel, info) {
        val durationMs = info.durationMs
        val frameMs = info.frameMs.roundToLong().coerceAtLeast(1)
        var wasPlaying = false
        var targetMs = 0L
        var lastSeekMs = -1L
        var precise = false
        var dragged = TrimTarget.PLAYHEAD

        fun set(target: TrimTarget, ms: Long) = viewModel.update {
            if (target == TrimTarget.START) it.withTrimStart(ms, durationMs) else it.withTrimEnd(ms, durationMs)
        }

        fun preview(ms: Long) {
            targetMs = ms
            val changed = if (precise) ms != lastSeekMs else abs(ms - lastSeekMs) > PREVIEW_STEP_MS
            if (changed) {
                lastSeekMs = ms
                exo.seekTo(ms)
            }
        }

        /** Follows the cut being dragged; precisely, the end shows the last frame that is kept. */
        fun previewCut(target: TrimTarget) {
            val e = viewModel.edit.value ?: return
            when (target) {
                TrimTarget.START -> preview(e.trimStartMs)
                TrimTarget.END -> preview(if (precise) (e.trimEndMs - frameMs).coerceAtLeast(0) else e.trimEndMs)
                TrimTarget.PLAYHEAD -> Unit
            }
        }

        fun showCut(target: TrimTarget, resume: Boolean) {
            val e = viewModel.edit.value ?: return
            val ms = when (target) {
                TrimTarget.START -> e.trimStartMs
                TrimTarget.END -> e.trimEndMs - if (resume) END_REPLAY_MS else frameMs
                TrimTarget.PLAYHEAD -> targetMs
            }
            exo.setSeekParameters(SeekParameters.EXACT)
            exo.seekTo(ms.coerceIn(e.trimStartMs, (e.trimEndMs - 1).coerceAtLeast(e.trimStartMs)))
            if (resume) exo.play() else exo.pause()
        }

        fun dragStart(target: TrimTarget) {
            dragged = target
            wasPlaying = exo.playWhenReady
            exo.pause()
            exo.setSeekParameters(SeekParameters.CLOSEST_SYNC)
            targetMs = exo.currentPosition
            lastSeekMs = -1
        }

        fun dragPrecisely() {
            precise = true
            exo.setScrubbingModeEnabled(true)
            exo.setSeekParameters(SeekParameters.EXACT)
            // The finger is still: without this the video would stay on the nearest key frame.
            lastSeekMs = -1
            previewCut(dragged)
        }

        fun dragEnd(target: TrimTarget) {
            if (precise) {
                precise = false
                exo.setScrubbingModeEnabled(false)
            }
            showCut(target, resume = wasPlaying)
            lastSeekMs = -1
        }

        fun nudge(target: TrimTarget, frames: Int) {
            val e = viewModel.edit.value ?: return
            val current = if (target == TrimTarget.START) e.trimStartMs else e.trimEndMs
            set(target, stepFrames(current, frames, info.frameMs))
            showCut(target, resume = exo.playWhenReady)
        }

        fun setExactly(target: TrimTarget, ms: Long) {
            set(target, ms)
            showCut(target, resume = exo.playWhenReady)
        }

        fun markHere(target: TrimTarget) {
            set(target, exo.currentPosition)
            if (target == TrimTarget.END) showCut(target, resume = false)
        }

        TrimControls(
            onDragStart = ::dragStart,
            onStartChange = { ms ->
                set(TrimTarget.START, ms)
                previewCut(TrimTarget.START)
            },
            onEndChange = { ms ->
                set(TrimTarget.END, ms)
                previewCut(TrimTarget.END)
            },
            onSeek = ::preview,
            onDragEnd = ::dragEnd,
            onPrecise = ::dragPrecisely,
            onWindow = viewModel::showDetail,
            onNudge = ::nudge,
            onSet = ::setExactly,
            onMarkHere = ::markHere,
        )
    }

/** While dragging, seek only every this many milliseconds of video. */
private const val PREVIEW_STEP_MS = 80L

/** After the end moves during playback, this much of the piece before it is played again. */
private const val END_REPLAY_MS = 1_500L

/**
 * The video as it will be saved. Outside the crop tool only the kept region is shown, enlarged;
 * in the crop tool the whole (turned / flipped) picture is shown with the crop frame over it.
 * Two fingers enlarge it to look closely, without changing anything that was chosen.
 */
@OptIn(UnstableApi::class)
@Composable
private fun EditorPreview(
    player: ViewerPlayer,
    info: VideoInfo,
    edit: VideoEdit,
    showFullFrame: Boolean,
    cropRatio: Float?,
    onCropChange: (CropRect) -> Unit,
    onTap: () -> Unit,
) {
    val density = LocalDensity.current
    val margin = if (showFullFrame) 20.dp else 0.dp
    // What is shown changes with the tool and with each turn: the enlarged part would be another one.
    val zoom = remember(showFullFrame, edit.quarterTurns, edit.mirrored) { PreviewZoom() }
    BoxWithConstraints(Modifier.fillMaxSize().clipToBounds()) {
        val crop = if (showFullFrame) CropRect.Full else edit.crop
        val visibleAspect = edit.displayAspect(info.width, info.height) * crop.width / crop.height
        val geometry = PreviewGeometry(
            viewport = Size(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat()),
            aspect = visibleAspect,
            margin = with(density) { margin.toPx() },
        )
        val box = geometry.picture
        val frameW = box.width / crop.width
        val frameH = box.height / crop.height
        // In the crop tool the frame on top receives the taps instead (see CropOverlay).
        val tap = Modifier.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onTap)
        Box(
            Modifier.fillMaxSize().zoomGestures(zoom, geometry, panWithOneFinger = !showFullFrame),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier
                    // Enlarged as a layer: the player's surface keeps its size, so it never flickers.
                    .graphicsLayer {
                        scaleX = zoom.scale
                        scaleY = zoom.scale
                        translationX = zoom.offset.x
                        translationY = zoom.offset.y
                    }
                    .size(with(density) { box.width.toDp() }, with(density) { box.height.toDp() })
                    .clipToBounds()
                    .then(tap)
                    .layout { measurable, _ ->
                        val placeable = measurable.measure(
                            Constraints.fixed(frameW.roundToInt().coerceAtLeast(1), frameH.roundToInt().coerceAtLeast(1)),
                        )
                        layout(box.width.roundToInt(), box.height.roundToInt()) {
                            placeable.place((-crop.left * frameW).roundToInt(), (-crop.top * frameH).roundToInt())
                        }
                    },
            ) {
                TransformedVideo(player, edit.quarterTurns, edit.mirrored)
            }
            if (showFullFrame) {
                CropOverlay(
                    crop = edit.crop,
                    ratio = cropRatio,
                    zoom = zoom,
                    geometry = geometry,
                    pictureSize = edit.copy(crop = CropRect.Full).croppedSize(info.width, info.height),
                    minPixels = MIN_CROP_PIXELS,
                    onCropChange = onCropChange,
                    onTap = onTap,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        ZoomBadge(zoom, Modifier.align(Alignment.TopEnd).padding(8.dp))
    }
}

/**
 * The video turned and flipped as [VideoEdit.previewLayer] says, which matches
 * [VideoExporter.videoEffects] (checked by VideoEditTest). After an odd number of turns the
 * picture is laid out with swapped sides, so that once turned it fills the frame exactly.
 */
@OptIn(UnstableApi::class)
@Composable
private fun TransformedVideo(player: ViewerPlayer, quarterTurns: Int, mirrored: Boolean) {
    val odd = quarterTurns % 2 == 1
    val transform = VideoEdit(0, 0, quarterTurns = quarterTurns, mirrored = mirrored).previewLayer()
    val presentation = rememberPresentationState(player.exo)
    Box(
        Modifier
            .fillMaxSize()
            .layout { measurable, constraints ->
                val w = constraints.maxWidth
                val h = constraints.maxHeight
                val contentW = if (odd) h else w
                val contentH = if (odd) w else h
                val placeable = measurable.measure(Constraints.fixed(contentW, contentH))
                layout(w, h) {
                    placeable.placeWithLayer((w - contentW) / 2, (h - contentH) / 2) {
                        rotationZ = transform.rotationZ
                        scaleX = transform.scaleX
                        scaleY = transform.scaleY
                    }
                }
            },
    ) {
        PlayerSurface(player = player.exo, surfaceType = SURFACE_TYPE_TEXTURE_VIEW, modifier = Modifier.fillMaxSize())
        if (presentation.coverSurface) Box(Modifier.fillMaxSize().background(Color.Black))
    }
}

/** Play / pause, the position to the millisecond and the length of the piece that is kept. */
@Composable
private fun PlaybackRow(
    showPlay: Boolean,
    positionMs: Long,
    durationMs: Long,
    keptMs: Long,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onToggle) {
            Icon(
                if (showPlay) Icons.Filled.PlayArrow else Icons.Filled.Pause,
                contentDescription = stringResource(if (showPlay) R.string.video_play else R.string.video_pause),
                tint = Color.White,
            )
        }
        Text(
            preciseTime(positionMs) + " / " + preciseTime(durationMs),
            style = TimeStyle(),
            color = Color.White,
            maxLines = 1,
            modifier = Modifier.weight(1f),
        )
        Text(
            stringResource(R.string.editor_trim_length, secondsLabel(keptMs)),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            maxLines = 1,
        )
    }
}

/** Digits of the same width, so that times do not jitter while they change. */
@Composable
private fun TimeStyle() = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum")

/**
 * Everything that chooses the piece of the video, shared by the trim and the audio tools: playback,
 * the trim bar, the exact start and end (one frame back / forward, or typed to the millisecond)
 * and "start / end here" to mark them while the video plays.
 */
@Composable
private fun TrimSection(
    edit: VideoEdit,
    info: VideoInfo,
    frames: TrimFrames,
    positionMs: Long,
    showPlay: Boolean,
    onTogglePlay: () -> Unit,
    controls: TrimControls,
    description: String,
) {
    var typing by rememberSaveable { mutableStateOf<TrimTarget?>(null) }
    val bar = remember { TrimBarState() }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Box {
            PlaybackRow(
                showPlay, positionMs, info.durationMs, edit.trimmedDurationMs, onTogglePlay,
                Modifier.graphicsLayer { alpha = if (bar.draggingHandle) 0f else 1f },
            )
            if (bar.draggingHandle) {
                TrimRuler(bar, info.durationMs, edit.trimStartMs, edit.trimEndMs, Modifier.matchParentSize())
            }
        }
        TrimBar(
            state = bar,
            durationMs = info.durationMs,
            startMs = edit.trimStartMs,
            endMs = edit.trimEndMs,
            positionMs = positionMs,
            frames = frames,
            controls = controls,
            description = description,
        )
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            CutStepper(TrimTarget.START, edit.trimStartMs, controls, onType = { typing = TrimTarget.START }, Modifier.weight(1f))
            Spacer(Modifier.width(12.dp))
            CutStepper(TrimTarget.END, edit.trimEndMs, controls, onType = { typing = TrimTarget.END }, Modifier.weight(1f))
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            TextButton(onClick = { controls.onMarkHere(TrimTarget.START) }) { Text(stringResource(R.string.editor_mark_start)) }
            TextButton(onClick = { controls.onMarkHere(TrimTarget.END) }) { Text(stringResource(R.string.editor_mark_end)) }
        }
    }
    typing?.let { target ->
        val gap = min(VideoEdit.MIN_TRIM_MS, info.durationMs)
        val start = target == TrimTarget.START
        TimeEntryDialog(
            title = stringResource(if (start) R.string.editor_exact_start else R.string.editor_exact_end),
            initialMs = if (start) edit.trimStartMs else edit.trimEndMs,
            range = if (start) {
                0L..(edit.trimEndMs - gap).coerceAtLeast(0)
            } else {
                (edit.trimStartMs + gap).coerceAtMost(info.durationMs)..info.durationMs
            },
            onDismiss = { typing = null },
            onConfirm = { ms ->
                typing = null
                controls.onSet(target, ms)
            },
        )
    }
}

/** "[−] Inicio 0:01,233 [+]": one frame back / forward (held down, it keeps going); tap the time to type it. */
@Composable
private fun CutStepper(target: TrimTarget, ms: Long, controls: TrimControls, onType: () -> Unit, modifier: Modifier) {
    val label = stringResource(if (target == TrimTarget.START) R.string.editor_start else R.string.editor_end)
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        StepButton(Icons.Outlined.Remove, stringResource(R.string.editor_frame_back, label)) { controls.onNudge(target, -1) }
        Column(
            Modifier
                .weight(1f)
                .padding(horizontal = 4.dp)
                .clip(MaterialTheme.shapes.small)
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .clickable(onClickLabel = stringResource(R.string.editor_type_time), onClick = onType)
                .padding(vertical = 3.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.6f), maxLines = 1)
            Text(preciseTime(ms), style = TimeStyle(), color = Color.White, maxLines = 1, softWrap = false)
        }
        StepButton(Icons.Outlined.Add, stringResource(R.string.editor_frame_forward, label)) { controls.onNudge(target, 1) }
    }
}

/** Steps once when touched and, held down, repeats after a moment. */
@Composable
private fun StepButton(icon: ImageVector, description: String, onStep: () -> Unit) {
    val step by rememberUpdatedState(onStep)
    val scope = rememberCoroutineScope()
    val scheme = MaterialTheme.colorScheme
    var pressed by remember { mutableStateOf(false) }
    Box(
        Modifier
            .size(44.dp)
            .clip(MaterialTheme.shapes.small)
            .background(if (pressed) scheme.primaryContainer else scheme.surfaceContainerHigh)
            .semantics(mergeDescendants = true) {
                contentDescription = description
                role = Role.Button
                onClick {
                    step()
                    true
                }
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown().consume()
                    pressed = true
                    step()
                    val repeat = scope.launch {
                        delay(REPEAT_DELAY_MS)
                        while (isActive) {
                            step()
                            delay(REPEAT_INTERVAL_MS)
                        }
                    }
                    waitForUpOrCancellation()
                    repeat.cancel()
                    pressed = false
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = Color.White)
    }
}

private const val REPEAT_DELAY_MS = 400L
private const val REPEAT_INTERVAL_MS = 90L

/** Minutes, seconds and milliseconds of a cut, accepted only inside [range]. */
@Composable
private fun TimeEntryDialog(title: String, initialMs: Long, range: LongRange, onDismiss: () -> Unit, onConfirm: (Long) -> Unit) {
    var minutes by rememberSaveable { mutableStateOf((initialMs / 60_000).toString()) }
    var seconds by rememberSaveable { mutableStateOf("%02d".format(Locale.ROOT, initialMs / 1000 % 60)) }
    var millis by rememberSaveable { mutableStateOf("%03d".format(Locale.ROOT, initialMs % 1000)) }
    val value = parseTime(minutes, seconds, millis)
    val valid = value != null && value in range
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TimeField(minutes, { minutes = it }, stringResource(R.string.editor_minutes), maxLength = 4, Modifier.weight(1f))
                    TimeField(seconds, { seconds = it }, stringResource(R.string.editor_seconds), maxLength = 2, Modifier.weight(1f))
                    TimeField(millis, { millis = it }, stringResource(R.string.editor_millis), maxLength = 3, Modifier.weight(1.2f))
                }
                Text(
                    stringResource(R.string.editor_time_range, preciseTime(range.first), preciseTime(range.last)),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (valid) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { value?.let(onConfirm) }, enabled = valid) { Text(stringResource(R.string.editor_set)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.editor_cancel)) } },
    )
}

@Composable
private fun TimeField(value: String, onValueChange: (String) -> Unit, label: String, maxLength: Int, modifier: Modifier) {
    OutlinedTextField(
        value = value,
        onValueChange = { text -> onValueChange(text.filter { it in '0'..'9' }.take(maxLength)) },
        label = { Text(label, maxLines = 1) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
        textStyle = MaterialTheme.typography.titleMedium.copy(textAlign = TextAlign.Center, fontFeatureSettings = "tnum"),
        modifier = modifier,
    )
}

@Composable
private fun TrimPanel(
    edit: VideoEdit,
    info: VideoInfo,
    frames: TrimFrames,
    positionMs: Long,
    showPlay: Boolean,
    onTogglePlay: () -> Unit,
    controls: TrimControls,
) {
    Column {
        TrimSection(edit, info, frames, positionMs, showPlay, onTogglePlay, controls, stringResource(R.string.editor_tool_trim))
        Hint(stringResource(R.string.editor_trim_hint))
    }
}

/** The video keeps playing (inside the chosen piece) while the frame is moved, to see the result. */
@Composable
private fun CropPanel(
    edit: VideoEdit,
    aspect: CropAspect,
    info: VideoInfo,
    positionMs: Long,
    showPlay: Boolean,
    onTogglePlay: () -> Unit,
    onAspect: (CropAspect) -> Unit,
    onRotate: () -> Unit,
    onMirror: () -> Unit,
    onReset: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        PlaybackRow(showPlay, positionMs, info.durationMs, edit.trimmedDurationMs, onTogglePlay)
        CropControls(
            aspect = aspect,
            canReset = edit.hasPictureChanges,
            hint = stringResource(R.string.editor_crop_hint),
            onAspect = onAspect,
            onRotate = onRotate,
            onMirror = onMirror,
            onReset = onReset,
        )
    }
}

@Composable
private fun AudioPanel(
    edit: VideoEdit,
    info: VideoInfo,
    frames: TrimFrames,
    positionMs: Long,
    showPlay: Boolean,
    onTogglePlay: () -> Unit,
    controls: TrimControls,
    exporting: Boolean,
    onRemoveAudioChange: (Boolean) -> Unit,
    onExportAudio: () -> Unit,
) {
    if (!info.hasAudio) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.AutoMirrored.Filled.VolumeOff, contentDescription = null, tint = Color.White.copy(alpha = 0.7f))
            Spacer(Modifier.width(10.dp))
            Text(stringResource(R.string.editor_no_audio), color = Color.White.copy(alpha = 0.8f))
        }
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        TrimSection(edit, info, frames, positionMs, showPlay, onTogglePlay, controls, stringResource(R.string.editor_tool_audio))
        Hint(stringResource(R.string.editor_audio_hint))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.editor_remove_audio), style = MaterialTheme.typography.bodyMedium, color = Color.White)
                Text(
                    stringResource(R.string.editor_remove_audio_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.6f),
                )
            }
            AccentSwitch(checked = edit.removeAudio, onCheckedChange = onRemoveAudioChange)
        }
        PrimaryButton(
            onClick = onExportAudio,
            enabled = !exporting,
            icon = Icons.Outlined.AudioFile,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(stringResource(R.string.editor_export_audio))
        }
    }
}

@Composable
private fun ExportProgressDialog(state: ExportState.Running, onCancel: () -> Unit) {
    AlertDialog(
        onDismissRequest = {},
        properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false),
        title = {
            Text(stringResource(if (state.kind == ExportKind.VIDEO) R.string.editor_saving_video else R.string.editor_exporting_audio))
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                LinearProgressIndicator(progress = { state.progress.coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth())
                Text("${(state.progress * 100).roundToInt().coerceIn(0, 100)} %", style = MaterialTheme.typography.labelLarge)
                Text(stringResource(R.string.editor_export_local_hint), style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = { TextButton(onClick = onCancel) { Text(stringResource(R.string.editor_cancel)) } },
    )
}

@Composable
private fun ExportDoneDialog(
    state: ExportState.Done,
    onShare: () -> Unit,
    onOpen: () -> Unit,
    onViewCopy: (() -> Unit)?,
    onDone: () -> Unit,
) {
    val video = state.kind == ExportKind.VIDEO
    AlertDialog(
        onDismissRequest = onDone,
        title = { Text(stringResource(if (video) R.string.editor_saved_video_title else R.string.editor_saved_audio_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.editor_saved_text, state.saved.displayName, state.saved.folder.trimEnd('/')))
                state.reduction?.let { ReductionSummary(it) }
                if (video) Text(stringResource(R.string.editor_saved_video_note), style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = { TextButton(onClick = onDone) { Text(stringResource(R.string.editor_done)) } },
        dismissButton = {
            Row {
                TextButton(onClick = onShare) { Text(stringResource(R.string.editor_share)) }
                if (video && onViewCopy != null) TextButton(onClick = onViewCopy) { Text(stringResource(R.string.editor_view_copy)) }
                if (!video) TextButton(onClick = onOpen) { Text(stringResource(R.string.editor_open)) }
            }
        },
    )
}

/** "Antes: 1920 × 1080 · 85 MB / Ahora: 1280 × 720 · 24 MB", measured on the saved file. */
@Composable
private fun ReductionSummary(reduction: Reduction) {
    val context = LocalContext.current
    fun text(size: PixelSize, bytes: Long) =
        listOfNotNull(size.label(), bytes.takeIf { it > 0 }?.let { Formats.size(context, it) }).joinToString(" · ")
    Column {
        Text(stringResource(R.string.editor_saved_before, text(reduction.originalSize, reduction.originalBytes)))
        Text(stringResource(R.string.editor_saved_after, text(reduction.size, reduction.bytes)), color = MaterialTheme.colorScheme.primary)
    }
}

@Composable
private fun ExportFailedDialog(state: ExportState.Failed, onDismiss: () -> Unit) {
    val message = when (state.failure) {
        ExportFailure.CANNOT_READ_FORMAT -> R.string.editor_error_read_format
        ExportFailure.CANNOT_ENCODE -> R.string.editor_error_encode
        ExportFailure.FILE_ERROR -> R.string.editor_error_file
        ExportFailure.OTHER -> R.string.editor_error_other
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Outlined.ErrorOutline, contentDescription = null) },
        title = {
            Text(stringResource(if (state.kind == ExportKind.VIDEO) R.string.editor_error_title_video else R.string.editor_error_title_audio))
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(message))
                Text(state.code, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.editor_ok)) } },
    )
}
