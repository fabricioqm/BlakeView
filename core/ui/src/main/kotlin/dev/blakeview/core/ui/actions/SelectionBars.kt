package dev.blakeview.core.ui.actions

import androidx.compose.foundation.BorderStroke

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.DriveFileMove
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DriveFileRenameOutline
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.LibraryAdd
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.SelectAll
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.blakeview.core.designsystem.component.HeaderButton
import dev.blakeview.core.ui.R

data class ExtraAction(val label: String, val icon: ImageVector, val onClick: () -> Unit)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SelectionTopBar(
    count: Int,
    onClose: () -> Unit,
    onSelectAll: () -> Unit,
) {
    TopAppBar(
        title = {
            Text(
                selectedCountTitle(count),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.primary,
            )
        },
        navigationIcon = {
            HeaderButton(Icons.Outlined.Close, stringResource(R.string.action_close_selection), onClose)
        },
        actions = {
            HeaderButton(Icons.Outlined.SelectAll, stringResource(R.string.action_select_all), onSelectAll)
        },
        expandedHeight = 76.dp,
        colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
    )
}

/**
 * Floating bar with the actions for the current selection, wired to a
 * [MediaBrowserViewModel] and the shared [MediaActionsUiState] dialogs.
 */
@Composable
fun SelectionActionsBar(
    viewModel: MediaBrowserViewModel,
    uiState: MediaActionsUiState,
    onShare: () -> Unit,
    extraActions: List<ExtraAction> = emptyList(),
) {
    val selected = { viewModel.selectedItems() }
    var menuOpen by remember { mutableStateOf(false) }
    Box(
        Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 12.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            shadowElevation = 12.dp,
            modifier = Modifier.widthIn(max = 520.dp),
        ) {
            CapsuleRow(Modifier.padding(horizontal = 6.dp, vertical = 6.dp)) {
                CapsuleAction(Icons.Outlined.Share, stringResource(R.string.action_share), onClick = onShare)
                CapsuleAction(Icons.Outlined.FavoriteBorder, stringResource(R.string.action_favorite_short)) {
                    viewModel.toggleFavorite(selected())
                }
                CapsuleAction(Icons.Outlined.LibraryAdd, stringResource(R.string.action_album_short)) {
                    uiState.dialog = ActionDialog.AddToAlbum(selected())
                }
                CapsuleAction(
                    Icons.Outlined.DeleteOutline,
                    stringResource(R.string.action_delete),
                    tint = MaterialTheme.colorScheme.error,
                ) {
                    uiState.dialog = ActionDialog.Delete(selected())
                }
                Box(propagateMinConstraints = true) {
                    CapsuleAction(Icons.Outlined.MoreHoriz, stringResource(R.string.action_more_short)) { menuOpen = true }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.action_move)) },
                            leadingIcon = { Icon(Icons.AutoMirrored.Outlined.DriveFileMove, null) },
                            onClick = { menuOpen = false; uiState.dialog = ActionDialog.Move(selected()) },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.action_copy)) },
                            leadingIcon = { Icon(Icons.Outlined.ContentCopy, null) },
                            onClick = { menuOpen = false; uiState.dialog = ActionDialog.Copy(selected()) },
                        )
                        val single = selected().singleOrNull()
                        if (single != null) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.action_info)) },
                                leadingIcon = { Icon(Icons.Outlined.Info, null) },
                                onClick = { menuOpen = false; uiState.dialog = ActionDialog.Info(single) },
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.action_rename)) },
                                leadingIcon = { Icon(Icons.Outlined.DriveFileRenameOutline, null) },
                                onClick = { menuOpen = false; uiState.dialog = ActionDialog.Rename(single) },
                            )
                        }
                        extraActions.forEach { action ->
                            DropdownMenuItem(
                                text = { Text(action.label) },
                                leadingIcon = { Icon(action.icon, null) },
                                onClick = { menuOpen = false; action.onClick() },
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Actions side by side. If they do not all fit (narrow screen, large text) every one gives up some
 * width and its label shrinks; a plain Row would leave the last ones without space to be seen or touched.
 */
@Composable
fun CapsuleRow(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Layout(content, modifier) { actions, constraints ->
        val natural = actions.map { it.maxIntrinsicWidth(constraints.maxHeight) }
        val scale = (constraints.maxWidth / natural.sum().coerceAtLeast(1).toFloat()).coerceAtMost(1f)
        val placed = actions.mapIndexed { index, action ->
            action.measure(Constraints(maxHeight = constraints.maxHeight).copyFixedWidth((natural[index] * scale).toInt()))
        }
        layout(placed.sumOf { it.width }, placed.maxOfOrNull { it.height } ?: 0) {
            var x = 0
            placed.forEach { it.placeRelative(x, 0); x += it.width }
        }
    }
}

private fun Constraints.copyFixedWidth(width: Int) = copy(minWidth = width, maxWidth = width)

@Composable
fun CapsuleAction(
    icon: ImageVector,
    label: String,
    tint: Color = MaterialTheme.colorScheme.onSurface,
    onClick: () -> Unit,
) {
    Surface(onClick = onClick, shape = MaterialTheme.shapes.medium, color = Color.Transparent) {
        Column(
            Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
            val style = MaterialTheme.typography.labelSmall
            Text(
                label,
                style = style,
                color = tint,
                textAlign = TextAlign.Center,
                maxLines = 1,
                autoSize = TextAutoSize.StepBased(minFontSize = 6.sp, maxFontSize = style.fontSize),
            )
        }
    }
}
