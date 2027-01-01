package dev.blakeview.feature.viewer.editor.photo

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Crop
import androidx.compose.material.icons.outlined.Draw
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.blakeview.core.designsystem.component.ChoiceChip
import dev.blakeview.core.designsystem.component.accentSliderColors
import dev.blakeview.core.designsystem.theme.BlakeViewTheme
import dev.blakeview.core.model.MediaItem
import dev.blakeview.core.ui.actions.shareUri
import dev.blakeview.feature.viewer.ImmersiveMode
import dev.blakeview.feature.viewer.R
import dev.blakeview.feature.viewer.editor.CropAspect
import dev.blakeview.feature.viewer.editor.CropControls
import dev.blakeview.feature.viewer.editor.CropMath
import dev.blakeview.feature.viewer.editor.DiscardDialog
import dev.blakeview.feature.viewer.editor.EditorTab
import dev.blakeview.feature.viewer.editor.EditorTopBar
import dev.blakeview.feature.viewer.editor.Framing
import dev.blakeview.feature.viewer.editor.Hint
import dev.blakeview.feature.viewer.editor.ToolTabs
import dev.blakeview.feature.viewer.editor.UnavailablePanel
import dev.blakeview.feature.viewer.editor.label
import kotlinx.serialization.Serializable
import kotlin.math.roundToInt

@Serializable
data class PhotoEditorRoute(val mediaId: Long)

internal enum class PhotoTool { CROP, LIGHT, DRAW }

private val PHOTO_TABS = listOf(
    EditorTab(PhotoTool.CROP, R.string.editor_tool_crop, Icons.Outlined.Crop),
    EditorTab(PhotoTool.LIGHT, R.string.photo_tool_light, Icons.Outlined.Tune),
    EditorTab(PhotoTool.DRAW, R.string.photo_tool_draw, Icons.Outlined.Draw),
)

/**
 * Photo editor: crop / rotate / flip, light and colour, and drawing on the photo. It saves a new
 * copy; the original is never modified.
 */
@Composable
fun PhotoEditorScreen(
    onClose: () -> Unit,
    onOpenCopy: (MediaItem) -> Unit,
    viewModel: PhotoEditorViewModel = hiltViewModel(),
) {
    BlakeViewTheme(darkTheme = true, dynamicColor = false, pureBlack = true) {
        val load by viewModel.load.collectAsStateWithLifecycle()
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            when (val state = load) {
                PhotoLoad.Loading -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                PhotoLoad.Unavailable ->
                    UnavailablePanel(stringResource(R.string.photo_unavailable), onClose, Modifier.align(Alignment.Center))
                is PhotoLoad.Ready -> PhotoEditorContent(viewModel, state.photo, onClose, onOpenCopy)
            }
        }
    }
}

@Composable
private fun PhotoEditorContent(
    viewModel: PhotoEditorViewModel,
    photo: OpenPhoto,
    onClose: () -> Unit,
    onOpenCopy: (MediaItem) -> Unit,
) {
    val context = LocalContext.current
    val edit by viewModel.edit.collectAsStateWithLifecycle()
    val save by viewModel.save.collectAsStateWithLifecycle()
    var tool by rememberSaveable { mutableStateOf(PhotoTool.CROP) }
    var aspect by rememberSaveable { mutableStateOf(CropAspect.FREE) }
    var pen by rememberSaveable { mutableStateOf(Pen.PENCIL) }
    var color by rememberSaveable { mutableIntStateOf(INK_COLORS.first().first.toArgb()) }
    var thickness by rememberSaveable { mutableFloatStateOf(DEFAULT_THICKNESS) }
    var confirmDiscard by rememberSaveable { mutableStateOf(false) }
    val close = { if (edit.hasChanges) confirmDiscard = true else onClose() }
    val frameAspect = edit.framing.displayAspect(photo.fullSize.width, photo.fullSize.height)
    fun frame(transform: (Framing) -> Framing) = viewModel.update { it.copy(framing = transform(it.framing)) }

    ImmersiveMode(chromeVisible = true)
    BackHandler(onBack = close)

    Column(Modifier.fillMaxSize().systemBarsPadding()) {
        EditorTopBar(
            title = stringResource(R.string.photo_editor_title),
            canSave = edit.hasChanges && save !is PhotoSave.Running,
            onClose = close,
            onSave = viewModel::saveCopy,
        )
        PhotoPreview(
            photo = photo.bitmap,
            fullSize = photo.fullSize,
            edit = edit,
            cropping = tool == PhotoTool.CROP,
            cropRatio = aspect.lockedRatio(frameAspect),
            ink = if (tool == PhotoTool.DRAW) Ink(pen, color, (if (pen == Pen.HIGHLIGHTER) thickness * 3 else thickness).dp) else null,
            onCropChange = { crop -> frame { it.copy(crop = crop) } },
            onStroke = { stroke -> viewModel.update { it.copy(strokes = it.strokes + stroke) } },
            modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
        )
        Column(
            Modifier.fillMaxWidth().heightIn(min = 200.dp).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.Center,
        ) {
            when (tool) {
                PhotoTool.CROP -> CropControls(
                    aspect = aspect,
                    canReset = !edit.framing.isOriginal,
                    hint = stringResource(R.string.photo_crop_hint),
                    onAspect = { selected ->
                        aspect = selected
                        if (selected != CropAspect.FREE) {
                            frame { it.copy(crop = CropMath.fit(selected.lockedRatio(frameAspect), frameAspect)) }
                        }
                    },
                    onRotate = {
                        frame { it.rotatedLeft() }
                        aspect = aspect.turned()
                    },
                    onMirror = { frame { it.toggledMirror() } },
                    onReset = {
                        aspect = CropAspect.FREE
                        frame { Framing() }
                    },
                )
                PhotoTool.LIGHT -> LightPanel(edit.light, onChange = { light -> viewModel.update { it.copy(light = light) } })
                PhotoTool.DRAW -> DrawPanel(
                    pen = pen,
                    color = color,
                    thickness = thickness,
                    hasStrokes = edit.strokes.isNotEmpty(),
                    onPen = { pen = it },
                    onColor = { color = it },
                    onThickness = { thickness = it },
                    onUndo = { viewModel.update { it.copy(strokes = it.strokes.dropLast(1)) } },
                    onClear = { viewModel.update { it.copy(strokes = emptyList()) } },
                )
            }
        }
        ToolTabs(PHOTO_TABS, tool, onSelect = { tool = it })
    }

    if (confirmDiscard) {
        DiscardDialog(
            text = stringResource(R.string.photo_discard_text),
            onDiscard = { confirmDiscard = false; onClose() },
            onKeep = { confirmDiscard = false },
        )
    }

    when (val state = save) {
        PhotoSave.Idle -> Unit
        PhotoSave.Running -> SavingDialog()
        is PhotoSave.Done -> SavedDialog(
            saved = state.saved,
            onShare = { shareUri(context, state.saved.media.uri, state.saved.media.mimeType) },
            onViewCopy = state.copy?.let { copy ->
                {
                    viewModel.dismissSaveResult()
                    onOpenCopy(copy)
                }
            },
            onDone = {
                viewModel.dismissSaveResult()
                onClose()
            },
        )
        is PhotoSave.Failed -> SaveFailedDialog(state, onDismiss = viewModel::dismissSaveResult)
    }
}

@Composable
internal fun LightPanel(light: PhotoLight, onChange: (PhotoLight) -> Unit) {
    Column {
        LightSlider(R.string.photo_brightness, light.brightness) { onChange(light.copy(brightness = it)) }
        LightSlider(R.string.photo_contrast, light.contrast) { onChange(light.copy(contrast = it)) }
        LightSlider(R.string.photo_saturation, light.saturation) { onChange(light.copy(saturation = it)) }
        LightSlider(R.string.photo_warmth, light.warmth) { onChange(light.copy(warmth = it)) }
        TextButton(
            onClick = { onChange(PhotoLight()) },
            enabled = !light.isNeutral,
            modifier = Modifier.align(Alignment.CenterHorizontally),
        ) { Text(stringResource(R.string.editor_reset)) }
    }
}

/** From -100 to 100; it stops at 0 a little before and after, so it is easy to leave it as it was. */
@Composable
private fun LightSlider(@StringRes label: Int, value: Int, onChange: (Int) -> Unit) {
    val name = stringResource(label)
    val shown = if (value > 0) "+$value" else "$value"
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        val style = MaterialTheme.typography.labelLarge
        Text(
            name,
            style = style,
            color = Color.White,
            maxLines = 1,
            autoSize = TextAutoSize.StepBased(minFontSize = 6.sp, maxFontSize = style.fontSize),
            modifier = Modifier.weight(0.3f).padding(end = 4.dp),
        )
        Slider(
            value = value.toFloat(),
            onValueChange = { onChange(it.roundToInt().let { v -> if (v in -SNAP..SNAP) 0 else v }) },
            valueRange = -100f..100f,
            colors = accentSliderColors(),
            modifier = Modifier.weight(0.57f).semantics {
                contentDescription = name
                stateDescription = shown
            },
        )
        Text(
            shown,
            style = MaterialTheme.typography.labelLarge,
            color = if (value == 0) Color.White.copy(alpha = 0.6f) else MaterialTheme.colorScheme.primary,
            textAlign = TextAlign.End,
            maxLines = 1,
            modifier = Modifier.weight(0.13f),
        )
    }
}

private const val SNAP = 3

private val INK_COLORS = listOf(
    Color(0xFFE53935) to R.string.photo_color_red,
    Color(0xFFFFD600) to R.string.photo_color_yellow,
    Color(0xFF43A047) to R.string.photo_color_green,
    Color(0xFF1E88E5) to R.string.photo_color_blue,
    Color(0xFF8E24AA) to R.string.photo_color_violet,
    Color.White to R.string.photo_color_white,
    Color.Black to R.string.photo_color_black,
)

private const val DEFAULT_THICKNESS = 5f
private const val MIN_THICKNESS = 1f
private const val MAX_THICKNESS = 24f

@Composable
internal fun DrawPanel(
    pen: Pen,
    color: Int,
    thickness: Float,
    hasStrokes: Boolean,
    onPen: (Pen) -> Unit,
    onColor: (Int) -> Unit,
    onThickness: (Float) -> Unit,
    onUndo: () -> Unit,
    onClear: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(Pen.entries) { option ->
                ChoiceChip(selected = option == pen, onClick = { onPen(option) }, label = stringResource(option.label()))
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            INK_COLORS.forEach { (option, name) ->
                ColorDot(option, stringResource(name), selected = option.toArgb() == color, onClick = { onColor(option.toArgb()) })
            }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            val name = stringResource(R.string.photo_thickness)
            Text(name, style = MaterialTheme.typography.labelLarge, color = Color.White, maxLines = 1, modifier = Modifier.weight(0.25f))
            Slider(
                value = thickness,
                onValueChange = onThickness,
                valueRange = MIN_THICKNESS..MAX_THICKNESS,
                colors = accentSliderColors(),
                modifier = Modifier.weight(0.75f).semantics { contentDescription = name },
            )
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            TextButton(onClick = onUndo, enabled = hasStrokes) { Text(stringResource(R.string.photo_undo)) }
            TextButton(onClick = onClear, enabled = hasStrokes) { Text(stringResource(R.string.photo_clear)) }
        }
        Hint(stringResource(R.string.photo_draw_hint))
    }
}

@Composable
private fun ColorDot(color: Color, name: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .size(44.dp)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .semantics { contentDescription = name },
        contentAlignment = Alignment.Center,
    ) {
        if (selected) Box(Modifier.size(40.dp).border(2.dp, MaterialTheme.colorScheme.primary, CircleShape))
        Box(Modifier.size(30.dp).background(color, CircleShape).border(1.dp, Color.White.copy(alpha = 0.5f), CircleShape))
    }
}

private fun Pen.label() = when (this) {
    Pen.PENCIL -> R.string.photo_pencil
    Pen.LINE -> R.string.photo_line
    Pen.HIGHLIGHTER -> R.string.photo_highlighter
}

@Composable
private fun SavingDialog() {
    AlertDialog(
        onDismissRequest = {},
        properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false),
        text = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                CircularProgressIndicator()
                Text(stringResource(R.string.editor_saving_video))
            }
        },
        confirmButton = {},
    )
}

@Composable
private fun SavedDialog(saved: SavedPhoto, onShare: () -> Unit, onViewCopy: (() -> Unit)?, onDone: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDone,
        title = { Text(stringResource(R.string.editor_saved_video_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.editor_saved_text, saved.media.displayName, saved.media.folder.trimEnd('/')))
                saved.reducedFrom?.let { Text(stringResource(R.string.photo_saved_reduced, saved.size.label(), it.label())) }
                Text(stringResource(R.string.photo_saved_note), style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = { TextButton(onClick = onDone) { Text(stringResource(R.string.editor_done)) } },
        dismissButton = {
            Row {
                TextButton(onClick = onShare) { Text(stringResource(R.string.editor_share)) }
                if (onViewCopy != null) TextButton(onClick = onViewCopy) { Text(stringResource(R.string.editor_view_copy)) }
            }
        },
    )
}

@Composable
private fun SaveFailedDialog(state: PhotoSave.Failed, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Outlined.ErrorOutline, contentDescription = null) },
        title = { Text(stringResource(R.string.editor_error_title_video)) },
        text = { Text(stringResource(if (state.storage) R.string.photo_error_file else R.string.photo_error_other)) },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.editor_ok)) } },
    )
}
