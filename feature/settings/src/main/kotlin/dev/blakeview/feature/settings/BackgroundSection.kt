package dev.blakeview.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusTarget
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import dev.blakeview.core.designsystem.component.ChoiceChip
import dev.blakeview.core.designsystem.component.HeaderButton
import dev.blakeview.core.designsystem.component.SectionCard
import dev.blakeview.core.designsystem.component.accentSegmentShape
import dev.blakeview.core.designsystem.component.accentSegmentedColors
import dev.blakeview.core.model.BackgroundMode
import dev.blakeview.core.model.BackgroundUnit
import dev.blakeview.core.model.GalleryBackground
import dev.blakeview.core.model.GalleryPicture
import dev.blakeview.core.ui.art.GALLERY_ART_RATIO
import dev.blakeview.core.ui.art.GalleryArt
import kotlin.math.roundToInt

/** Picture behind the gallery: none, one chosen for good, or a random one among those marked. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BackgroundSection(
    background: GalleryBackground,
    onModeChange: (BackgroundMode) -> Unit,
    onChoose: (GalleryPicture) -> Unit,
    onToggle: (GalleryPicture) -> Unit,
    onOpenChange: (Boolean) -> Unit,
    onIntervalChange: (Int, BackgroundUnit) -> Unit,
) {
    val random = background.mode == BackgroundMode.RANDOM
    // Room for text: what matters is the width of the screen compared with the size of the letters.
    val room = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.width.toDp() / fontScale }
    SectionCard {
        if (room >= 300.dp) {
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                BackgroundMode.entries.forEachIndexed { index, mode ->
                    SegmentedButton(
                        selected = background.mode == mode,
                        onClick = { onModeChange(mode) },
                        shape = accentSegmentShape(index, BackgroundMode.entries.size),
                        colors = accentSegmentedColors(),
                        icon = { if (room >= 370.dp) SegmentedButtonDefaults.Icon(background.mode == mode) },
                    ) {
                        Text(stringResource(mode.labelRes()), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        } else {
            FlowRow(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BackgroundMode.entries.forEach { mode ->
                    ChoiceChip(background.mode == mode, { onModeChange(mode) }, stringResource(mode.labelRes()))
                }
            }
        }
        Text(
            when {
                background.mode == BackgroundMode.NONE -> stringResource(R.string.background_none_hint)
                !random -> stringResource(R.string.background_fixed_hint)
                background.pool.size == 1 -> stringResource(R.string.background_last_hint)
                else -> stringResource(R.string.background_random_hint, background.pool.size, GalleryPicture.entries.size)
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
        )
        if (background.mode == BackgroundMode.NONE) return@SectionCard
        val columns = if (room >= 300.dp) 3 else 2
        Column(
            Modifier
                .widthIn(max = 480.dp)
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .then(if (random) Modifier else Modifier.selectableGroup()),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            GalleryPicture.entries.chunked(columns).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    row.forEach { picture ->
                        val chosen = if (random) picture in background.pool else picture == background.fixed
                        PictureTile(
                            picture = picture,
                            chosen = chosen,
                            dimmed = random && !chosen,
                            modifier = Modifier
                                .weight(1f)
                                .clip(MaterialTheme.shapes.medium)
                                .then(
                                    if (random) {
                                        Modifier.toggleable(chosen, role = Role.Checkbox) { onToggle(picture) }
                                    } else {
                                        Modifier.selectable(chosen, role = Role.RadioButton) { onChoose(picture) }
                                    },
                                ),
                        )
                    }
                    repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
        if (random) IntervalPicker(background, onOpenChange, onIntervalChange)
    }
}

/** When the random picture changes: at every opening, or after a time that is typed or adjusted one by one. */
@Composable
private fun IntervalPicker(
    background: GalleryBackground,
    onOpenChange: (Boolean) -> Unit,
    onIntervalChange: (Int, BackgroundUnit) -> Unit,
) {
    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        Text(stringResource(R.string.background_interval), style = MaterialTheme.typography.titleSmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ChoiceChip(background.onOpen, { onOpenChange(true) }, stringResource(R.string.background_on_open))
            ChoiceChip(!background.onOpen, { onOpenChange(false) }, stringResource(R.string.background_timed))
        }
        if (background.onOpen) return@Column
        var typed by remember { mutableStateOf(TextFieldValue(background.every.toString())) }
        var focused by remember { mutableStateOf(false) }
        LaunchedEffect(background.every, focused) {
            if (!focused) typed = TextFieldValue(background.every.toString())
        }
        LaunchedEffect(focused) {
            if (focused) {
                // Once the tap has placed the cursor: what is typed replaces the old number.
                withFrameNanos { }
                typed = typed.copy(selection = TextRange(0, typed.text.length))
            }
        }
        fun step(by: Int) {
            val every = ((typed.text.toIntOrNull() ?: background.every) + by).coerceIn(GalleryBackground.EVERY)
            typed = TextFieldValue(every.toString(), TextRange(every.toString().length))
            onIntervalChange(every, background.unit)
        }
        val focusManager = LocalFocusManager.current
        // Takes the focus that Android may give to the screen: otherwise it would go to the number and open the keyboard.
        Spacer(Modifier.size(1.dp).focusTarget())
        Row(Modifier.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.background_every), Modifier.padding(end = 8.dp), style = MaterialTheme.typography.bodyLarge)
            HeaderButton(Icons.Outlined.Remove, stringResource(R.string.background_less)) { step(-1) }
            val amount = stringResource(R.string.background_amount)
            OutlinedTextField(
                value = typed,
                onValueChange = { new ->
                    val digits = new.text.filter { it in '0'..'9' }.take(3)
                    typed = if (digits == new.text) new else TextFieldValue(digits, TextRange(digits.length))
                    digits.toIntOrNull()?.takeIf { it in GalleryBackground.EVERY && it != background.every }
                        ?.let { onIntervalChange(it, background.unit) }
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
                textStyle = MaterialTheme.typography.titleMedium.copy(textAlign = TextAlign.Center, fontFeatureSettings = "tnum"),
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier
                    .padding(horizontal = 4.dp)
                    .width(96.dp)
                    .onFocusChanged { focused = it.isFocused }
                    .semantics { contentDescription = amount },
            )
            HeaderButton(Icons.Outlined.Add, stringResource(R.string.background_more)) { step(1) }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BackgroundUnit.entries.forEach { unit ->
                ChoiceChip(
                    selected = background.unit == unit,
                    onClick = { onIntervalChange(background.every, unit) },
                    label = pluralStringResource(unit.labelRes(), background.every),
                )
            }
        }
    }
}

@Composable
private fun PictureTile(picture: GalleryPicture, chosen: Boolean, dimmed: Boolean, modifier: Modifier) {
    val scheme = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.medium
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier
                .clip(shape)
                .background(
                    Brush.radialGradient(
                        listOf(lerp(scheme.background, scheme.primaryContainer, 0.45f), lerp(scheme.background, scheme.primaryContainer, 0.12f)),
                    ),
                )
                .then(if (chosen) Modifier.border(3.dp, scheme.primary, shape) else Modifier),
        ) {
            GalleryArt(picture, Modifier.alpha(if (dimmed) 0.4f else 1f).portrait())
            if (chosen) {
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
                        .size(24.dp)
                        .background(scheme.primaryContainer, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Outlined.Check, contentDescription = null, tint = scheme.onPrimaryContainer, modifier = Modifier.size(16.dp))
                }
            }
        }
        Text(
            stringResource(picture.labelRes()),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (chosen) FontWeight.Bold else FontWeight.Medium,
            color = if (chosen) scheme.onSurface else scheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(vertical = 6.dp),
        )
    }
}

/** Square crop around the face, which every illustration has at about the same place. */
private fun Modifier.portrait(): Modifier = layout { measurable, constraints ->
    val side = constraints.maxWidth
    val width = side * PORTRAIT_ZOOM
    val art = measurable.measure(Constraints.fixed(width.roundToInt(), (width / GALLERY_ART_RATIO).roundToInt()))
    layout(side, side) {
        art.place((side / 2f - width * FACE_X).roundToInt(), (side / 2f - width * FACE_Y).roundToInt())
    }
}

/** Width of the illustration compared with the tile, and place of the face in it (in widths). */
private const val PORTRAIT_ZOOM = 1.6f
private const val FACE_X = 0.55f
private const val FACE_Y = 0.40f

private fun BackgroundMode.labelRes(): Int = when (this) {
    BackgroundMode.NONE -> R.string.background_none
    BackgroundMode.FIXED -> R.string.background_fixed
    BackgroundMode.RANDOM -> R.string.background_random
}

private fun GalleryPicture.labelRes(): Int = when (this) {
    GalleryPicture.PHOTOGRAPHER -> R.string.picture_photographer
    GalleryPicture.EDITOR -> R.string.picture_editor
    GalleryPicture.FIRE -> R.string.picture_fire
    GalleryPicture.CYBER -> R.string.picture_cyber
    GalleryPicture.PASTEL -> R.string.picture_pastel
    GalleryPicture.EXPLORER -> R.string.picture_explorer
}

private fun BackgroundUnit.labelRes(): Int = when (this) {
    BackgroundUnit.SECONDS -> R.plurals.unit_seconds
    BackgroundUnit.MINUTES -> R.plurals.unit_minutes
    BackgroundUnit.HOURS -> R.plurals.unit_hours
    BackgroundUnit.DAYS -> R.plurals.unit_days
}
