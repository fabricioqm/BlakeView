package dev.blakeview.feature.albums

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DriveFileRenameOutline
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.RemoveCircleOutline
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import dev.blakeview.core.designsystem.component.HeaderButton
import dev.blakeview.core.designsystem.component.ScreenHeader
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.blakeview.core.data.repository.AlbumNameResult
import dev.blakeview.core.designsystem.component.EmptyState
import dev.blakeview.core.model.MediaSource
import dev.blakeview.core.ui.actions.ExtraAction
import dev.blakeview.core.ui.actions.NameDialog
import dev.blakeview.core.ui.actions.nameErrorMessage
import dev.blakeview.core.ui.grid.MediaGrid
import dev.blakeview.core.ui.grid.ViewOptionsSheet
import dev.blakeview.core.ui.scaffold.MediaBrowserScaffold
import dev.blakeview.core.ui.R as UiR

private enum class CollectionDialog { RENAME_ALBUM, DELETE_ALBUM, RENAME_FOLDER, DELETE_FOLDER }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CollectionScreen(
    onBack: () -> Unit,
    onOpenMedia: (MediaSource, Long) -> Unit,
    viewModel: CollectionViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val selection by viewModel.selection.collectAsStateWithLifecycle()
    val trashEnabled by viewModel.trashEnabled.collectAsStateWithLifecycle()
    val resources = LocalResources.current
    val snackbar = remember { SnackbarHostState() }
    var showOptions by rememberSaveable { mutableStateOf(false) }
    var dialog by rememberSaveable { mutableStateOf<CollectionDialog?>(null) }
    var menu by remember { mutableStateOf(false) }

    LaunchedEffect(viewModel) {
        viewModel.albumMessages.collect { result ->
            val message = when (result) {
                AlbumNameResult.AlreadyExists -> resources.getString(UiR.string.error_album_exists)
                is AlbumNameResult.Invalid -> nameErrorMessage(resources, result.error)
                is AlbumNameResult.Ok -> null
            }
            if (message != null) snackbar.showSnackbar(message)
        }
    }

    val extraActions = if (viewModel.albumId != null) {
        listOfNotNull(
            ExtraAction(stringResource(R.string.remove_from_album), Icons.Outlined.RemoveCircleOutline) {
                viewModel.removeSelectedFromAlbum()
            },
            if (selection.size == 1) {
                ExtraAction(stringResource(R.string.use_as_cover), Icons.Outlined.Image) { viewModel.useSelectedAsCover() }
            } else null,
        )
    } else emptyList()

    MediaBrowserScaffold(
        viewModel = viewModel,
        snackbarHostState = snackbar,
        extraSelectionActions = extraActions,
        topBar = { scrollBehavior ->
            ScreenHeader(
                title = state.title,
                subtitle = if (state.loaded) {
                    pluralStringResource(UiR.plurals.item_count, state.itemCount, state.itemCount)
                } else null,
                navigationIcon = {
                    HeaderButton(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.back), onBack)
                },
                actions = {
                    HeaderButton(Icons.Outlined.Tune, stringResource(UiR.string.view_options_action)) { showOptions = true }
                    if (viewModel.albumId != null || viewModel.isFolder) {
                        Box {
                            IconButton(onClick = { menu = true }) {
                                Icon(Icons.Outlined.MoreVert, contentDescription = stringResource(UiR.string.action_more))
                            }
                            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                if (viewModel.albumId != null) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.rename_album)) },
                                        leadingIcon = { Icon(Icons.Outlined.DriveFileRenameOutline, null) },
                                        onClick = { menu = false; dialog = CollectionDialog.RENAME_ALBUM },
                                    )
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.delete_album)) },
                                        leadingIcon = { Icon(Icons.Outlined.DeleteOutline, null) },
                                        onClick = { menu = false; dialog = CollectionDialog.DELETE_ALBUM },
                                    )
                                } else {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.rename_folder)) },
                                        leadingIcon = { Icon(Icons.Outlined.DriveFileRenameOutline, null) },
                                        onClick = { menu = false; dialog = CollectionDialog.RENAME_FOLDER },
                                    )
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.delete_folder)) },
                                        leadingIcon = { Icon(Icons.Outlined.DeleteOutline, null) },
                                        onClick = { menu = false; dialog = CollectionDialog.DELETE_FOLDER },
                                    )
                                }
                            }
                        }
                    }
                },
                scrollBehavior = scrollBehavior,
            )
        },
    ) { padding ->
        Box(Modifier.fillMaxSize()) {
            MediaGrid(
                entries = state.entries,
                columns = state.settings.gridColumns,
                selection = selection,
                onOpen = { onOpenMedia(viewModel.source, it.id) },
                onSelectionChange = viewModel::setSelection,
                onColumnsChange = viewModel::setColumns,
                contentPadding = PaddingValues(top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding() + 8.dp),
            )
            when {
                !state.loaded -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                state.entries.isEmpty() -> EmptyState(
                    icon = Icons.Outlined.PhotoLibrary,
                    title = stringResource(R.string.collection_empty),
                    message = if (viewModel.albumId != null) stringResource(R.string.album_empty_hint) else null,
                    modifier = Modifier.padding(top = padding.calculateTopPadding()),
                )
            }
        }
    }

    if (showOptions) {
        ViewOptionsSheet(
            sort = state.settings.sort,
            groupBy = state.settings.groupBy,
            columns = state.settings.gridColumns,
            onSortChange = viewModel::setSort,
            onGroupByChange = viewModel::setGroupBy,
            onColumnsChange = viewModel::setColumns,
            onDismiss = { showOptions = false },
        )
    }

    when (dialog) {
        CollectionDialog.RENAME_ALBUM -> NameDialog(
            title = stringResource(R.string.rename_album),
            initial = state.title,
            confirmLabel = stringResource(UiR.string.action_save),
            onConfirm = { dialog = null; viewModel.renameAlbum(it) },
            onDismiss = { dialog = null },
        )
        CollectionDialog.DELETE_ALBUM -> AlertDialog(
            onDismissRequest = { dialog = null },
            title = { Text(stringResource(R.string.delete_album_title, state.title)) },
            text = { Text(stringResource(R.string.delete_album_text)) },
            confirmButton = {
                TextButton(onClick = { dialog = null; viewModel.deleteAlbum(); onBack() }) {
                    Text(stringResource(R.string.delete_album))
                }
            },
            dismissButton = { TextButton(onClick = { dialog = null }) { Text(stringResource(UiR.string.action_cancel)) } },
        )
        CollectionDialog.RENAME_FOLDER -> NameDialog(
            title = stringResource(R.string.rename_folder),
            initial = state.title,
            confirmLabel = stringResource(UiR.string.action_save),
            extraContent = {
                Text(
                    stringResource(R.string.rename_folder_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            onConfirm = { name ->
                dialog = null
                // Stay on screen while files are moved (Android may ask for confirmation),
                // then leave the now-empty folder.
                viewModel.renameFolder(name) { emptied -> if (emptied) onBack() }
            },
            onDismiss = { dialog = null },
        )
        CollectionDialog.DELETE_FOLDER -> AlertDialog(
            onDismissRequest = { dialog = null },
            title = { Text(stringResource(R.string.delete_folder_title, state.title)) },
            text = {
                Text(
                    pluralStringResource(
                        if (trashEnabled) R.plurals.delete_folder_text_trash else R.plurals.delete_folder_text_permanent,
                        state.itemCount,
                        state.itemCount,
                    ),
                )
            },
            confirmButton = {
                TextButton(onClick = { dialog = null; viewModel.deleteFolderContents() }) {
                    Text(stringResource(if (trashEnabled) UiR.string.action_trash else UiR.string.action_delete_permanently))
                }
            },
            dismissButton = { TextButton(onClick = { dialog = null }) { Text(stringResource(UiR.string.action_cancel)) } },
        )
        null -> Unit
    }
}
