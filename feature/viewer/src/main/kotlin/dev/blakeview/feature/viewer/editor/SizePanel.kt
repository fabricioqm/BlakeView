package dev.blakeview.feature.viewer.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.blakeview.core.designsystem.component.ChoiceChip
import dev.blakeview.core.designsystem.component.accentSliderColors
import dev.blakeview.core.ui.format.Formats
import dev.blakeview.feature.viewer.R
import kotlin.math.abs
import kotlin.math.roundToInt

/** The three ways of saying how small the video will be; each one decides the other two. */
internal enum class SizeField { WIDTH, HEIGHT, PERCENT }

private val PERCENT_PRESETS = listOf(100, 75, 50, 25)

/**
 * Reduces the resolution of a picture of [full] size, by percentage or by typing the pixels of one
 * side. There is no way to enlarge it or to change its proportion.
 */
@Composable
internal fun SizePanel(
    full: PixelSize,
    scale: Double,
    originalBytes: Long,
    estimatedBytes: Long?,
    onScale: (Double) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (!Downscale.canReduce(full)) {
        Text(
            if (full.isKnown) stringResource(R.string.editor_size_too_small, full.label()) else stringResource(R.string.editor_size_unknown),
            color = Color.White.copy(alpha = 0.8f),
            modifier = modifier.padding(vertical = 12.dp),
        )
        return
    }
    val context = LocalContext.current
    val allowed = Downscale.allowed(full, scale)
    val size = Downscale.size(full, scale)
    val percent = Downscale.percent(full, scale)
    val minPercent = Downscale.minPercent(full)
    var typing by rememberSaveable { mutableStateOf<SizeField?>(null) }

    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            listOfNotNull(
                stringResource(R.string.editor_size_before, full.label()),
                originalBytes.takeIf { it > 0 }?.let { stringResource(R.string.editor_size_original_weight, Formats.size(context, it)) },
            ).joinToString(" · "),
            style = MaterialTheme.typography.bodySmall,
            color = Color.White.copy(alpha = 0.7f),
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            SizeBox(stringResource(R.string.editor_size_width), "${size.width}", Modifier.weight(1f)) { typing = SizeField.WIDTH }
            Text("×", color = Color.White.copy(alpha = 0.6f))
            SizeBox(stringResource(R.string.editor_size_height), "${size.height}", Modifier.weight(1f)) { typing = SizeField.HEIGHT }
            SizeBox(stringResource(R.string.editor_size_percent), "$percent %", Modifier.weight(1f)) { typing = SizeField.PERCENT }
        }
        Text(
            if (allowed < 1.0 && estimatedBytes != null) {
                stringResource(R.string.editor_size_estimate, Formats.size(context, estimatedBytes))
            } else {
                stringResource(R.string.editor_size_unchanged)
            },
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
        )
        val sliderName = stringResource(R.string.editor_size_percent)
        Slider(
            value = percent.toFloat().coerceIn(minPercent.toFloat(), 100f),
            onValueChange = { onScale(Downscale.scaleForPercent(it.roundToInt())) },
            valueRange = minPercent.toFloat()..100f,
            colors = accentSliderColors(),
            modifier = Modifier.semantics {
                contentDescription = sliderName
                stateDescription = "$percent %"
            },
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(PERCENT_PRESETS.filter { it >= minPercent }) { preset ->
                ChoiceChip(
                    selected = abs(allowed - Downscale.scaleForPercent(preset)) < 1e-6,
                    onClick = { onScale(Downscale.scaleForPercent(preset)) },
                    label = if (preset == 100) stringResource(R.string.editor_aspect_original) else "$preset %",
                )
            }
        }
        if (Downscale.isRisky(full, scale)) {
            SizeWarning()
        } else {
            Text(
                stringResource(R.string.editor_size_hint),
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.6f),
            )
        }
    }

    typing?.let { field ->
        SizeEntryDialog(
            full = full,
            scale = scale,
            field = field,
            onDismiss = { typing = null },
            onConfirm = {
                typing = null
                onScale(it)
            },
        )
    }
}

/** What may happen with a size below [Downscale.SAFE_SHORT_SIDE]. It warns; it does not forbid. */
@Composable
private fun SizeWarning() {
    Text(
        stringResource(R.string.editor_size_warning, "${Downscale.SAFE_SHORT_SIDE}"),
        style = MaterialTheme.typography.bodySmall,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.error,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
    )
}

@Composable
private fun SizeBox(label: String, value: String, modifier: Modifier, onType: () -> Unit) {
    val labelStyle = MaterialTheme.typography.labelSmall
    Column(
        modifier
            .clip(MaterialTheme.shapes.small)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .clickable(onClickLabel = stringResource(R.string.editor_size_type), onClick = onType)
            .padding(horizontal = 4.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            label,
            style = labelStyle,
            color = Color.White.copy(alpha = 0.6f),
            maxLines = 1,
            autoSize = TextAutoSize.StepBased(minFontSize = 6.sp, maxFontSize = labelStyle.fontSize),
        )
        Text(
            value,
            style = MaterialTheme.typography.titleMedium,
            color = Color.White,
            maxLines = 1,
            softWrap = false,
        )
    }
}

/** Typing one of the three numbers shows the other two; only smaller sizes are accepted. */
@Composable
internal fun SizeEntryDialog(
    full: PixelSize,
    scale: Double,
    field: SizeField,
    onDismiss: () -> Unit,
    onConfirm: (Double) -> Unit,
) {
    var typed by rememberSaveable { mutableStateOf(field) }
    var text by rememberSaveable(stateSaver = TextFieldValue.Saver) {
        mutableStateOf(selectedText(SizeEntry.value(full, scale, field)))
    }
    val entry = SizeEntry.parse(full, typed, text.text)
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.editor_size_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SizeField.entries.forEach { each ->
                        val shown = entry?.let { SizeEntry.value(full, it, each) }.orEmpty()
                        OutlinedTextField(
                            value = if (each == typed) text else TextFieldValue(shown),
                            onValueChange = { new ->
                                // Other fields also report when the cursor moves, without any change.
                                if (each == typed || new.text != shown) {
                                    typed = each
                                    text = new.copy(text = new.text.filter { it in '0'..'9' }.take(MAX_DIGITS))
                                }
                            },
                            label = { Text(stringResource(each.shortLabel()), maxLines = 1) },
                            isError = each == typed && entry == null,
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                            textStyle = MaterialTheme.typography.titleMedium.copy(textAlign = TextAlign.Center, fontFeatureSettings = "tnum"),
                            modifier = Modifier
                                .weight(1f)
                                .then(if (each == field) Modifier.focusRequester(focus) else Modifier)
                                .onFocusChanged {
                                    if (it.isFocused && each != typed) {
                                        typed = each
                                        text = selectedText(shown)
                                    }
                                },
                        )
                    }
                }
                Text(
                    if (entry != null) {
                        stringResource(R.string.editor_size_result, Downscale.size(full, entry).label())
                    } else {
                        val range = SizeEntry.range(full, typed)
                        stringResource(typed.rangeText(), range.first, range.last)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (entry != null) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.error,
                )
                if (entry != null && Downscale.isRisky(full, entry)) {
                    SizeWarning()
                } else {
                    Text(
                        stringResource(R.string.editor_size_rule),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { entry?.let(onConfirm) }, enabled = entry != null) { Text(stringResource(R.string.editor_set)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.editor_cancel)) } },
    )
}

/** What the size dialog understands from a typed number. */
internal object SizeEntry {

    fun range(full: PixelSize, field: SizeField): IntRange {
        val smallest = Downscale.size(full, 0.0)
        return when (field) {
            SizeField.WIDTH -> smallest.width..full.width
            SizeField.HEIGHT -> smallest.height..full.height
            SizeField.PERCENT -> Downscale.minPercent(full)..100
        }
    }

    /** The scale for a typed number, or null when it is missing, larger than the original or too small. */
    fun parse(full: PixelSize, field: SizeField, text: String): Double? {
        val value = text.toIntOrNull()?.takeIf { it in range(full, field) } ?: return null
        return when (field) {
            SizeField.WIDTH -> Downscale.scaleForSide(value, full.width)
            SizeField.HEIGHT -> Downscale.scaleForSide(value, full.height)
            SizeField.PERCENT -> Downscale.scaleForPercent(value)
        }
    }

    fun value(full: PixelSize, scale: Double, field: SizeField): String = when (field) {
        SizeField.WIDTH -> Downscale.size(full, scale).width
        SizeField.HEIGHT -> Downscale.size(full, scale).height
        SizeField.PERCENT -> Downscale.percent(full, scale)
    }.toString()
}

private const val MAX_DIGITS = 5

private fun selectedText(text: String) = TextFieldValue(text, TextRange(0, text.length))

internal fun PixelSize.label(): String = "$width × $height"

private fun SizeField.shortLabel() = when (this) {
    SizeField.WIDTH -> R.string.editor_size_width
    SizeField.HEIGHT -> R.string.editor_size_height
    SizeField.PERCENT -> R.string.editor_size_percent_short
}

private fun SizeField.rangeText() = when (this) {
    SizeField.WIDTH -> R.string.editor_size_width_range
    SizeField.HEIGHT -> R.string.editor_size_height_range
    SizeField.PERCENT -> R.string.editor_size_percent_range
}
