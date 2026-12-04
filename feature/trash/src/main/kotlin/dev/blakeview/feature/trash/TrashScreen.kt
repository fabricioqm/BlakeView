package dev.blakeview.feature.trash

import dev.blakeview.core.designsystem.component.HeaderButton
import dev.blakeview.core.designsystem.component.ScreenHeader
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.HourglassBottom
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.RestoreFromTrash
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Surface
import androidx.compose.foundation.layout.navigationBarsPadding
import dev.blakeview.core.ui.actions.CapsuleAction
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.blakeview.core.designsystem.component.EmptyState
import dev.blakeview.core.designsystem.component.InfoCard
import dev.blakeview.core.model.MediaSource
import dev.blakeview.core.model.TrashPolicy
import dev.blakeview.core.ui.actions.DeleteConfirmDialog
import dev.blakeview.core.ui.actions.MediaActionsLayer
import dev.blakeview.core.ui.actions.SelectionTopBar
import dev.blakeview.core.ui.actions.rememberMediaActionsUiState
import dev.blakeview.core.ui.format.rememberSizeFormatter
import dev.blakeview.core.ui.grid.MediaGrid
import dev.blakeview.core.ui.scaffold.HideNavigationWhile
import dev.blakeview.core.ui.R as UiR

private enum class TrashDialog { DELETE_SELECTED, EMPTY, RESTORE_ALL }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrashScreen(
    onBack: () -> Unit,
    onOpenMedia: (MediaSource, Long) -> Unit,
    viewModel: TrashViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val selection by viewModel.selection.collectAsStateWithLifecycle()
    val selecting = selection.isNotEmpty()
    val snackbar = remember { SnackbarHostState() }
    val actionsUi = rememberMediaActionsUiState()
    var dialog by rememberSaveable { mutableStateOf<TrashDialog?>(null) }
    var menu by remember { mutableStateOf(false) }
    val formatSize = rememberSizeFormatter()
    val now = remember(state) { System.currentTimeMillis() }

    BackHandler(enabled = selecting) { viewModel.clearSelection() }
    HideNavigationWhile(selecting)
    MediaActionsLayer(viewModel, actionsUi, snackbar)

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            if (selecting) {
                SelectionTopBar(selection.size, viewModel::clearSelection, viewModel::selectAll)
            } else {
                ScreenHeader(
                    title = stringResource(R.string.trash_title),
                    subtitle = if (state.entries.isNotEmpty()) {
                        pluralStringResource(UiR.plurals.item_count, state.entries.size, state.entries.size) +
                            " · " + formatSize(state.totalSize)
                    } else null,
                    navigationIcon = {
                        HeaderButton(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.trash_back), onBack)
                    },
                    actions = {
                        if (state.entries.isNotEmpty()) {
                            Box {
                                HeaderButton(Icons.Outlined.MoreVert, stringResource(UiR.string.action_more)) { menu = true }
                                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.trash_restore_all)) },
                                        leadingIcon = { Icon(Icons.Outlined.RestoreFromTrash, null) },
                                        onClick = { menu = false; dialog = TrashDialog.RESTORE_ALL },
                                    )
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.trash_empty)) },
                                        leadingIcon = { Icon(Icons.Outlined.DeleteSweep, null) },
                                        onClick = { menu = false; dialog = TrashDialog.EMPTY },
                                    )
                                }
                            }
                        }
                    },
                )
            }
        },
        bottomBar = {
            if (selecting) {
                Box(
                    Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 12.dp, vertical = 10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Surface(
                        shape = MaterialTheme.shapes.extraLarge,
                        color = MaterialTheme.colorScheme.surfaceContainerHighest,
                        shadowElevation = 12.dp,
                    ) {
                        Row(Modifier.padding(6.dp)) {
                            CapsuleAction(Icons.Outlined.RestoreFromTrash, stringResource(R.string.trash_restore), onClick = viewModel::restoreSelected)
                            CapsuleAction(
                                Icons.Outlined.DeleteForever,
                                stringResource(R.string.trash_delete),
                                tint = MaterialTheme.colorScheme.error,
                            ) { dialog = TrashDialog.DELETE_SELECTED }
                        }
                    }
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Box(Modifier.fillMaxSize()) {
            MediaGrid(
                entries = state.entries,
                columns = 3,
                selection = selection,
                onOpen = { onOpenMedia(MediaSource.Trash, it.id) },
                onSelectionChange = viewModel::setSelection,
                scrollLabel = null,
                contentPadding = PaddingValues(top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding() + 8.dp),
                topContent = {
                    Column(Modifier.padding(12.dp)) {
                        TrashExplanation(state.settings.trashEnabled, state.settings.trashAutoDeleteDays)
                        if (state.expired.isNotEmpty() && !viewModel.canManageMedia()) {
                            Spacer(Modifier.padding(4.dp))
                            InfoCard(
                                icon = Icons.Outlined.HourglassBottom,
                                text = pluralStringResource(R.plurals.trash_expired, state.expired.size, state.expired.size),
                                containerColor = MaterialTheme.colorScheme.errorContainer,
                                contentColor = MaterialTheme.colorScheme.onErrorContainer,
                                action = {
                                    TextButton(onClick = viewModel::purgeExpired) { Text(stringResource(R.string.trash_purge_now)) }
                                },
                            )
                        }
                    }
                },
                cellOverlay = { item ->
                    val trashed = state.byId[item.id] ?: return@MediaGrid
                    val daysLeft = TrashPolicy.daysLeft(trashed.expiresAtMs, now)
                    val daysIn = TrashPolicy.daysInTrash(trashed.trashedAtMs, now)
                    Column(
                        Modifier
                            .align(Alignment.BottomStart)
                            .fillMaxWidth()
                            .background(Color(0x99000000))
                            .padding(horizontal = 6.dp, vertical = 3.dp),
                    ) {
                        Text(
                            pluralStringResource(R.plurals.trash_days_left, daysLeft, daysLeft),
                            color = if (daysLeft <= 3) Color(0xFFFFB4AB) else Color.White,
                            fontSize = 11.sp,
                        )
                        Text(
                            if (daysIn == 0) stringResource(R.string.trash_today)
                            else pluralStringResource(R.plurals.trash_days_in, daysIn, daysIn),
                            color = Color.White.copy(alpha = 0.8f),
                            fontSize = 10.sp,
                        )
                    }
                },
            )
            when {
                !state.loaded -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                state.entries.isEmpty() -> EmptyState(
                    icon = Icons.Outlined.DeleteOutline,
                    title = stringResource(R.string.trash_empty_title),
                    message = stringResource(R.string.trash_empty_text),
                    modifier = Modifier.padding(top = padding.calculateTopPadding() + 160.dp),
                )
            }
        }
    }

    when (dialog) {
        TrashDialog.DELETE_SELECTED -> DeleteConfirmDialog(
            count = selection.size,
            permanent = true,
            onConfirm = { dialog = null; viewModel.deleteSelectedPermanently() },
            onDismiss = { dialog = null },
        )
        TrashDialog.EMPTY -> DeleteConfirmDialog(
            count = state.entries.size,
            permanent = true,
            onConfirm = { dialog = null; viewModel.emptyTrash() },
            onDismiss = { dialog = null },
        )
        TrashDialog.RESTORE_ALL -> AlertDialog(
            onDismissRequest = { dialog = null },
            title = { Text(stringResource(R.string.trash_restore_all)) },
            text = { Text(pluralStringResource(R.plurals.trash_restore_all_text, state.entries.size, state.entries.size)) },
            confirmButton = {
                TextButton(onClick = { dialog = null; viewModel.restoreAll() }) { Text(stringResource(R.string.trash_restore)) }
            },
            dismissButton = { TextButton(onClick = { dialog = null }) { Text(stringResource(UiR.string.action_cancel)) } },
        )
        null -> Unit
    }
}

@Composable
private fun TrashExplanation(trashEnabled: Boolean, autoDeleteDays: Int) {
    val period = when {
        autoDeleteDays == TrashPolicy.DISABLED -> stringResource(R.string.trash_period_system)
        else -> pluralStringResource(R.plurals.trash_period_days, autoDeleteDays, autoDeleteDays)
    }
    Column {
        InfoCard(
            icon = Icons.Outlined.Info,
            title = stringResource(R.string.trash_how_title),
            text = stringResource(R.string.trash_how_text, period),
        )
        if (!trashEnabled) {
            Spacer(Modifier.padding(4.dp))
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.errorContainer, RoundedCornerShape(12.dp))
                    .padding(12.dp),
            ) {
                Text(
                    stringResource(R.string.trash_disabled_warning),
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}
