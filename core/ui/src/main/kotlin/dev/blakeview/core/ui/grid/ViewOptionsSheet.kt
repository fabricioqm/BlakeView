package dev.blakeview.core.ui.grid

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Sort
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.blakeview.core.designsystem.component.ChoiceChip
import dev.blakeview.core.designsystem.component.accentSegmentShape
import dev.blakeview.core.designsystem.component.accentSegmentedColors
import dev.blakeview.core.designsystem.component.accentSliderColors
import dev.blakeview.core.model.GroupBy
import dev.blakeview.core.model.SortField
import dev.blakeview.core.model.SortOrder
import dev.blakeview.core.model.UserSettings
import dev.blakeview.core.ui.R

/** Sort order, date grouping and thumbnail size. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ViewOptionsSheet(
    sort: SortOrder,
    groupBy: GroupBy,
    columns: Int,
    onSortChange: (SortOrder) -> Unit,
    onGroupByChange: ((GroupBy) -> Unit)?,
    onColumnsChange: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(bottom = 24.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(stringResource(R.string.view_options), style = MaterialTheme.typography.titleLarge)

            Label(stringResource(R.string.sort_by))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SortField.entries.forEach { field ->
                    ChoiceChip(
                        selected = sort.field == field,
                        onClick = { onSortChange(sort.copy(field = field)) },
                        label = stringResource(field.labelRes()),
                    )
                }
            }
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                SegmentedButton(
                    selected = sort.descending,
                    onClick = { onSortChange(sort.copy(descending = true)) },
                    shape = accentSegmentShape(0, 2),
                    colors = accentSegmentedColors(),
                    icon = { Icon(Icons.Outlined.ArrowDownward, null) },
                ) { Text(stringResource(sort.field.descendingLabel())) }
                SegmentedButton(
                    selected = !sort.descending,
                    onClick = { onSortChange(sort.copy(descending = false)) },
                    shape = accentSegmentShape(1, 2),
                    colors = accentSegmentedColors(),
                    icon = { Icon(Icons.Outlined.ArrowUpward, null) },
                ) { Text(stringResource(sort.field.ascendingLabel())) }
            }

            if (onGroupByChange != null) {
                Label(stringResource(R.string.group_by))
                if (sort.field != SortField.DATE) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.AutoMirrored.Outlined.Sort, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            stringResource(R.string.group_only_by_date),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 8.dp),
                        )
                    }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GroupBy.entries.forEach { option ->
                        ChoiceChip(
                            selected = groupBy == option,
                            enabled = sort.field == SortField.DATE,
                            onClick = { onGroupByChange(option) },
                            label = stringResource(option.labelRes()),
                        )
                    }
                }
            }

            Label(stringResource(R.string.thumbnail_size, columns))
            Slider(
                value = columns.toFloat(),
                onValueChange = { onColumnsChange(it.toInt()) },
                valueRange = UserSettings.MIN_COLUMNS.toFloat()..UserSettings.MAX_COLUMNS.toFloat(),
                steps = UserSettings.MAX_COLUMNS - UserSettings.MIN_COLUMNS - 1,
                colors = accentSliderColors(),
            )
            Text(
                stringResource(R.string.pinch_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun Label(text: String) {
    Text(text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
}

private fun SortField.labelRes() = when (this) {
    SortField.DATE -> R.string.sort_date
    SortField.NAME -> R.string.sort_name
    SortField.SIZE -> R.string.sort_size
    SortField.TYPE -> R.string.sort_type
}

private fun SortField.descendingLabel() = when (this) {
    SortField.DATE -> R.string.sort_newest
    SortField.NAME -> R.string.sort_z_a
    SortField.SIZE -> R.string.sort_largest
    SortField.TYPE -> R.string.sort_videos_first
}

private fun SortField.ascendingLabel() = when (this) {
    SortField.DATE -> R.string.sort_oldest
    SortField.NAME -> R.string.sort_a_z
    SortField.SIZE -> R.string.sort_smallest
    SortField.TYPE -> R.string.sort_photos_first
}

private fun GroupBy.labelRes() = when (this) {
    GroupBy.DAY -> R.string.group_day
    GroupBy.MONTH -> R.string.group_month
    GroupBy.YEAR -> R.string.group_year
    GroupBy.NONE -> R.string.group_none
}
