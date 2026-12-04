package dev.blakeview.feature.albums

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.DriveFileRenameOutline
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Gif
import androidx.compose.material.icons.outlined.PhotoAlbum
import androidx.compose.material.icons.outlined.Screenshot
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.blakeview.core.data.repository.AlbumNameResult
import dev.blakeview.core.designsystem.component.FeatureTile
import dev.blakeview.core.designsystem.component.HeaderButton
import dev.blakeview.core.designsystem.component.ScreenHeader
import dev.blakeview.core.designsystem.component.SectionLabel
import dev.blakeview.core.model.Album
import dev.blakeview.core.model.MediaFilter
import dev.blakeview.core.model.MediaSource
import dev.blakeview.core.model.MediaThumb
import dev.blakeview.core.ui.actions.NameDialog
import dev.blakeview.core.ui.actions.nameErrorMessage
import dev.blakeview.core.ui.image.MediaThumbnail
import dev.blakeview.core.ui.scaffold.LocalDockClearance
import dev.blakeview.core.ui.R as UiR

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlbumsScreen(
    onOpenCollection: (MediaSource, String) -> Unit,
    onOpenTrash: () -> Unit,
    onOpenSearch: () -> Unit,
    viewModel: AlbumsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val resources = LocalResources.current
    val snackbar = remember { SnackbarHostState() }
    var creating by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<Album?>(null) }
    var deleting by remember { mutableStateOf<Album?>(null) }
    val scrollBehavior = TopAppBarDefaults.enterAlwaysScrollBehavior()
    val dock = LocalDockClearance.current

    LaunchedEffect(viewModel) {
        viewModel.messages.collect { result ->
            val message = when (result) {
                AlbumNameResult.AlreadyExists -> resources.getString(UiR.string.error_album_exists)
                is AlbumNameResult.Invalid -> nameErrorMessage(resources, result.error)
                is AlbumNameResult.Ok -> null
            }
            if (message != null) snackbar.showSnackbar(message)
        }
    }

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            ScreenHeader(
                title = stringResource(R.string.albums_title),
                subtitle = if (state.loaded) {
                    pluralStringResource(R.plurals.albums_stats, state.albums.size, state.albums.size)
                } else null,
                actions = {
                    HeaderButton(Icons.Outlined.Add, stringResource(UiR.string.picker_new_album)) { creating = true }
                    HeaderButton(Icons.Outlined.Search, stringResource(R.string.search), onOpenSearch)
                },
                scrollBehavior = scrollBehavior,
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        LazyVerticalGrid(
            columns = GridCells.Adaptive(156.dp),
            contentPadding = PaddingValues(
                start = 12.dp,
                end = 12.dp,
                top = padding.calculateTopPadding(),
                bottom = maxOf(padding.calculateBottomPadding(), dock) + 8.dp,
            ),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            fullWidth("collections-label") { SectionLabel(stringResource(R.string.collections), Modifier.padding(start = 0.dp)) }
            val c = state.counts
            collection("fav", Icons.Outlined.Favorite, R.string.collection_favorites, c.favorites, MediaSource.Favorites, onOpenCollection)
            collection("video", Icons.Outlined.Videocam, R.string.collection_videos, c.videos, MediaSource.Category(MediaFilter.VIDEOS), onOpenCollection)
            collection("camera", Icons.Outlined.CameraAlt, R.string.collection_camera, c.camera, MediaSource.Category(MediaFilter.CAMERA), onOpenCollection)
            collection("shots", Icons.Outlined.Screenshot, R.string.collection_screenshots, c.screenshots, MediaSource.Category(MediaFilter.SCREENSHOTS), onOpenCollection)
            collection("down", Icons.Outlined.Download, R.string.collection_downloads, c.downloads, MediaSource.Category(MediaFilter.DOWNLOADS), onOpenCollection)
            collection("msg", Icons.Outlined.Forum, R.string.collection_messaging, c.messaging, MediaSource.Category(MediaFilter.MESSAGING), onOpenCollection)
            collection("gif", Icons.Outlined.Gif, R.string.collection_gifs, c.gifs, MediaSource.Category(MediaFilter.GIFS), onOpenCollection)
            item(key = "trash") {
                FeatureTile(
                    icon = Icons.Outlined.DeleteOutline,
                    title = stringResource(R.string.collection_trash),
                    value = c.trash.toString(),
                    onClick = onOpenTrash,
                    accent = MaterialTheme.colorScheme.error,
                )
            }

            fullWidth("albums-label") {
                SectionLabel(
                    stringResource(R.string.my_albums),
                    Modifier.padding(start = 0.dp),
                    trailing = { TextButton(onClick = { creating = true }) { Text(stringResource(R.string.new_album)) } },
                )
            }
            if (state.loaded && state.albums.isEmpty()) {
                fullWidth("albums-empty") {
                    Surface(
                        onClick = { creating = true },
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.surfaceContainer,
                    ) {
                        Column(Modifier.fillMaxWidth().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Outlined.PhotoAlbum, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(32.dp))
                            Text(
                                stringResource(R.string.albums_empty),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 8.dp),
                            )
                        }
                    }
                }
            }
            items(state.albums, key = { "album-${it.id}" }) { album ->
                var menu by remember { mutableStateOf(false) }
                Box {
                    AlbumCard(
                        cover = album.cover,
                        title = album.name,
                        subtitle = pluralStringResource(UiR.plurals.item_count, album.itemCount, album.itemCount),
                        onClick = { onOpenCollection(MediaSource.Album(album.id), album.name) },
                        onLongClick = { menu = true },
                    )
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(
                            text = { Text(stringResource(UiR.string.action_rename)) },
                            leadingIcon = { Icon(Icons.Outlined.DriveFileRenameOutline, null) },
                            onClick = { menu = false; renaming = album },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.delete_album)) },
                            leadingIcon = { Icon(Icons.Outlined.DeleteOutline, null) },
                            onClick = { menu = false; deleting = album },
                        )
                    }
                }
            }
        }
    }

    if (creating) {
        NameDialog(
            title = stringResource(UiR.string.picker_new_album),
            onConfirm = { creating = false; viewModel.createAlbum(it) },
            onDismiss = { creating = false },
        )
    }
    renaming?.let { album ->
        NameDialog(
            title = stringResource(R.string.rename_album),
            initial = album.name,
            confirmLabel = stringResource(UiR.string.action_save),
            onConfirm = { renaming = null; viewModel.renameAlbum(album, it) },
            onDismiss = { renaming = null },
        )
    }
    deleting?.let { album ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text(stringResource(R.string.delete_album_title, album.name)) },
            text = { Text(stringResource(R.string.delete_album_text)) },
            confirmButton = {
                TextButton(onClick = { deleting = null; viewModel.deleteAlbum(album) }) {
                    Text(stringResource(R.string.delete_album))
                }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text(stringResource(UiR.string.action_cancel)) } },
        )
    }
}

private fun LazyGridScope.fullWidth(key: String, content: @Composable () -> Unit) =
    item(key = key, span = { GridItemSpan(maxLineSpan) }) { content() }

private fun LazyGridScope.collection(
    key: String,
    icon: ImageVector,
    label: Int,
    count: Int,
    source: MediaSource,
    onOpen: (MediaSource, String) -> Unit,
) = item(key = key) {
    val title = stringResource(label)
    FeatureTile(icon = icon, title = title, value = count.toString(), onClick = { onOpen(source, title) })
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AlbumCard(
    cover: MediaThumb?,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(bottom = 6.dp),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(MaterialTheme.shapes.large)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
            contentAlignment = Alignment.Center,
        ) {
            if (cover != null) {
                MediaThumbnail(cover, Modifier.fillMaxSize(), sizePx = 384)
            } else {
                Icon(Icons.Outlined.PhotoAlbum, contentDescription = null, modifier = Modifier.size(40.dp), tint = MaterialTheme.colorScheme.outline)
            }
        }
        Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 8.dp, start = 2.dp))
        Text(
            subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            modifier = Modifier.padding(start = 2.dp),
        )
    }
}
