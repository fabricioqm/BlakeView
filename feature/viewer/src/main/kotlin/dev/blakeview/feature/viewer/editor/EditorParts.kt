package dev.blakeview.feature.viewer.editor

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Flip
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Rotate90DegreesCcw
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.blakeview.core.designsystem.component.ChoiceChip
import dev.blakeview.core.designsystem.component.PrimaryButton
import dev.blakeview.feature.viewer.R

/* What the video editor and the photo editor have in common. */

@Composable
internal fun EditorTopBar(title: String, canSave: Boolean, onClose: () -> Unit, onSave: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onClose) {
            Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.editor_close), tint = Color.White)
        }
        Text(
            title,
            style = MaterialTheme.typography.titleMedium,
            color = Color.White,
            modifier = Modifier.weight(1f).padding(start = 4.dp),
        )
        PrimaryButton(onClick = onSave, enabled = canSave) { Text(stringResource(R.string.editor_save_copy)) }
    }
}

@Composable
internal fun Hint(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.6f))
}

@Composable
internal fun EditorAction(icon: ImageVector, label: String, enabled: Boolean = true, onClick: () -> Unit) {
    val alpha = if (enabled) 1f else 0.4f
    Column(
        Modifier.clickable(enabled = enabled, onClick = onClick).padding(horizontal = 12.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(52.dp).background(MaterialTheme.colorScheme.surfaceContainerHigh, MaterialTheme.shapes.medium),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = Color.White.copy(alpha = alpha))
        }
        Spacer(Modifier.height(6.dp))
        Text(label, style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = alpha))
    }
}

/** Proportions, mirror, reset and rotate. The frame itself is on the picture (see [CropOverlay]). */
@Composable
internal fun CropControls(
    aspect: CropAspect,
    canReset: Boolean,
    hint: String,
    onAspect: (CropAspect) -> Unit,
    onRotate: () -> Unit,
    onMirror: () -> Unit,
    onReset: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(CropAspect.entries) { option ->
                ChoiceChip(selected = option == aspect, onClick = { onAspect(option) }, label = aspectLabel(option))
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            EditorAction(Icons.Outlined.Flip, stringResource(R.string.editor_mirror), onClick = onMirror)
            EditorAction(Icons.Outlined.RestartAlt, stringResource(R.string.editor_reset), enabled = canReset, onClick = onReset)
            EditorAction(Icons.Outlined.Rotate90DegreesCcw, stringResource(R.string.editor_rotate), onClick = onRotate)
        }
        Hint(hint)
    }
}

@Composable
private fun aspectLabel(aspect: CropAspect): String = when (aspect) {
    CropAspect.FREE -> stringResource(R.string.editor_aspect_free)
    CropAspect.ORIGINAL -> stringResource(R.string.editor_aspect_original)
    CropAspect.SQUARE -> "1:1"
    CropAspect.R4_3 -> "4:3"
    CropAspect.R3_4 -> "3:4"
    CropAspect.R16_9 -> "16:9"
    CropAspect.R9_16 -> "9:16"
}

internal class EditorTab<T>(val tool: T, @StringRes val label: Int, val icon: ImageVector)

@Composable
internal fun <T> ToolTabs(tabs: List<EditorTab<T>>, selected: T, onSelect: (T) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        tabs.forEach { tab ->
            val isSelected = tab.tool == selected
            Surface(
                onClick = { onSelect(tab.tool) },
                shape = MaterialTheme.shapes.medium,
                color = if (isSelected) scheme.primaryContainer else scheme.surfaceContainerHigh,
                contentColor = if (isSelected) scheme.onPrimaryContainer else scheme.onSurface.copy(alpha = 0.85f),
                modifier = Modifier.weight(1f),
            ) {
                Column(Modifier.padding(horizontal = 4.dp, vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(tab.icon, contentDescription = null)
                    Spacer(Modifier.height(4.dp))
                    val style = MaterialTheme.typography.labelMedium
                    Text(
                        stringResource(tab.label),
                        style = style,
                        maxLines = 1,
                        autoSize = TextAutoSize.StepBased(minFontSize = 6.sp, maxFontSize = style.fontSize),
                    )
                }
            }
        }
    }
}

@Composable
internal fun DiscardDialog(text: String, onDiscard: () -> Unit, onKeep: () -> Unit) {
    AlertDialog(
        onDismissRequest = onKeep,
        title = { Text(stringResource(R.string.editor_discard_title)) },
        text = { Text(text) },
        confirmButton = { TextButton(onClick = onDiscard) { Text(stringResource(R.string.editor_discard)) } },
        dismissButton = { TextButton(onClick = onKeep) { Text(stringResource(R.string.editor_keep_editing)) } },
    )
}

@Composable
internal fun UnavailablePanel(message: String, onClose: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier.padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(Icons.Outlined.ErrorOutline, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(40.dp))
        Text(message, color = Color.White, textAlign = TextAlign.Center)
        PrimaryButton(onClick = onClose) { Text(stringResource(R.string.editor_close)) }
    }
}
