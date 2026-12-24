package dev.blakeview.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CheckboxColors
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButtonColors
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SliderColors
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/*
 * Material controls in the app's own colours: whatever is filled or switched on is vivid violet
 * with white content, on rounded rectangles instead of capsules.
 */

/** The violet of the main buttons, a little lighter at the start. */
@Composable
fun accentBrush(): Brush {
    val base = MaterialTheme.colorScheme.primaryContainer
    return Brush.horizontalGradient(listOf(lerp(base, Color.White, 0.10f), lerp(base, Color.Black, 0.06f)))
}

/** Main action of a screen. */
@Composable
fun PrimaryButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null,
    content: @Composable RowScope.() -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    FilledButton(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        brush = accentBrush(),
        contentColor = scheme.onPrimaryContainer,
        icon = icon,
        content = content,
    )
}

/** Secondary action: same shape on a quiet indigo. */
@Composable
fun SecondaryButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null,
    content: @Composable RowScope.() -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    FilledButton(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        brush = SolidColor(scheme.secondaryContainer),
        contentColor = scheme.onSecondaryContainer,
        icon = icon,
        content = content,
    )
}

@Composable
private fun FilledButton(
    onClick: () -> Unit,
    modifier: Modifier,
    enabled: Boolean,
    brush: Brush,
    contentColor: Color,
    icon: ImageVector?,
    content: @Composable RowScope.() -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = MaterialTheme.shapes.medium,
        color = Color.Transparent,
        contentColor = if (enabled) contentColor else scheme.onSurface.copy(alpha = 0.38f),
        modifier = modifier.semantics { role = Role.Button },
    ) {
        Row(
            Modifier
                .background(if (enabled) brush else SolidColor(scheme.onSurface.copy(alpha = 0.12f)))
                .defaultMinSize(minHeight = 48.dp)
                .padding(horizontal = 20.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icon != null) {
                Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(10.dp))
            }
            androidx.compose.material3.ProvideTextStyle(MaterialTheme.typography.labelLarge) { content() }
        }
    }
}

/** One option of a group: vivid violet when chosen, dark indigo otherwise. */
@Composable
fun ChoiceChip(
    selected: Boolean,
    onClick: () -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val scheme = MaterialTheme.colorScheme
    FilterChip(
        selected = selected,
        onClick = onClick,
        enabled = enabled,
        label = { Text(label) },
        shape = MaterialTheme.shapes.small,
        border = null,
        colors = FilterChipDefaults.filterChipColors(
            containerColor = scheme.surfaceContainerHighest,
            labelColor = scheme.onSurface,
            disabledContainerColor = scheme.surfaceContainerHighest.copy(alpha = 0.5f),
            selectedContainerColor = scheme.primaryContainer,
            selectedLabelColor = scheme.onPrimaryContainer,
            disabledSelectedContainerColor = scheme.primaryContainer.copy(alpha = 0.35f),
        ),
        modifier = modifier,
    )
}

@Composable
fun AccentSwitch(checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        colors = SwitchDefaults.colors(
            checkedThumbColor = scheme.onPrimaryContainer,
            checkedTrackColor = scheme.primaryContainer,
            uncheckedThumbColor = scheme.onSurfaceVariant,
            uncheckedTrackColor = scheme.surfaceContainerHighest,
            uncheckedBorderColor = scheme.outline,
        ),
    )
}

@Composable
fun accentSliderColors(): SliderColors = SliderDefaults.colors(
    thumbColor = MaterialTheme.colorScheme.primary,
    activeTrackColor = MaterialTheme.colorScheme.primaryContainer,
    inactiveTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
    inactiveTickColor = MaterialTheme.colorScheme.outline,
)

@Composable
fun accentCheckboxColors(): CheckboxColors = CheckboxDefaults.colors(
    checkedColor = MaterialTheme.colorScheme.primaryContainer,
    checkmarkColor = MaterialTheme.colorScheme.onPrimaryContainer,
)

@Composable
fun accentSegmentedColors(): SegmentedButtonColors {
    val scheme = MaterialTheme.colorScheme
    return SegmentedButtonDefaults.colors(
        activeContainerColor = scheme.primaryContainer,
        activeContentColor = scheme.onPrimaryContainer,
        activeBorderColor = scheme.primaryContainer,
        inactiveContainerColor = scheme.surfaceContainerHigh,
        inactiveContentColor = scheme.onSurface,
        inactiveBorderColor = scheme.outlineVariant,
    )
}

/** Shape of the option [index] of [count] in a segmented row. */
@Composable
fun accentSegmentShape(index: Int, count: Int): Shape =
    SegmentedButtonDefaults.itemShape(index, count, RoundedCornerShape(14.dp))
