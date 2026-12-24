package dev.blakeview.feature.search

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.blakeview.core.designsystem.component.EmptyState
import dev.blakeview.core.designsystem.component.HeaderButton
import dev.blakeview.core.designsystem.component.Pill
import dev.blakeview.core.designsystem.component.SectionLabel
import dev.blakeview.core.model.Folder
import dev.blakeview.core.model.MediaFilter
import dev.blakeview.core.model.MediaSource
import dev.blakeview.core.ui.grid.MediaGrid
import dev.blakeview.core.ui.image.MediaThumbnail
import dev.blakeview.core.ui.scaffold.MediaBrowserScaffold
import dev.blakeview.core.ui.R as UiR

private val SEARCH_FILTERS = listOf(MediaFilter.ALL, MediaFilter.PHOTOS, MediaFilter.VIDEOS, MediaFilter.SCREENSHOTS, MediaFilter.DOWNLOADS)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchScreen(
    onBack: () -> Unit,
    onOpenMedia: (MediaSource, Long) -> Unit,
    onOpenCollection: (MediaSource, String) -> Unit,
    viewModel: SearchViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val selection by viewModel.selection.collectAsStateWithLifecycle()
    val focus = LocalFocusManager.current
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { if (state.query.isEmpty()) focusRequester.requestFocus() }

    MediaBrowserScaffold(
        viewModel = viewModel,
        topBar = { scrollBehavior ->
            TopAppBar(
                navigationIcon = {
                    HeaderButton(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.search_back), onBack)
                },
                expandedHeight = 76.dp,
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                title = {
                    TextField(
                        value = state.query,
                        onValueChange = viewModel::setQuery,
                        placeholder = { Text(stringResource(R.string.search_hint)) },
                        leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                        trailingIcon = {
                            if (state.query.isNotEmpty()) {
                                IconButton(onClick = { viewModel.setQuery("") }) {
                                    Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.search_clear))
                                }
                            }
                        },
                        singleLine = true,
                        shape = MaterialTheme.shapes.medium,
                        colors = TextFieldDefaults.colors(
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent,
                            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        ),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
                        modifier = Modifier.fillMaxWidth().padding(end = 12.dp).focusRequester(focusRequester),
                    )
                },
                scrollBehavior = scrollBehavior,
            )
        },
    ) { padding ->
        val topPadding = padding.calculateTopPadding()
        if (state.query.isBlank()) {
            Suggestions(
                recentFolders = state.recentFolders,
                onCategory = { filter, label -> onOpenCollection(MediaSource.Category(filter), label) },
                onFolder = { onOpenCollection(MediaSource.Folder(it.bucketId), it.name) },
                modifier = Modifier.padding(top = topPadding),
            )
            return@MediaBrowserScaffold
        }
        Box(Modifier.fillMaxSize()) {
            MediaGrid(
                entries = state.entries,
                columns = 4,
                selection = selection,
                onOpen = { onOpenMedia(viewModel.source, it.id) },
                onSelectionChange = viewModel::setSelection,
                contentPadding = PaddingValues(top = topPadding, bottom = padding.calculateBottomPadding() + 8.dp),
                topContent = {
                    Column {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            items(SEARCH_FILTERS) { filter ->
                                Pill(
                                    label = stringResource(filter.labelRes()),
                                    selected = state.filter == filter,
                                    onClick = { viewModel.setFilter(filter) },
                                )
                            }
                        }
                        if (state.matchingFolders.isNotEmpty()) {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                items(state.matchingFolders, key = { it.bucketId }) { folder ->
                                    AssistChip(
                                        onClick = { onOpenCollection(MediaSource.Folder(folder.bucketId), folder.name) },
                                        label = { Text(folder.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                        leadingIcon = { Icon(Icons.Filled.Folder, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.tertiary) },
                                        shape = MaterialTheme.shapes.small,
                                        colors = suggestionColors(),
                                        border = null,
                                    )
                                }
                            }
                        }
                        if (state.searching) LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = 16.dp))
                        if (!state.searching && state.resultCount > 0) {
                            Text(
                                pluralStringResource(R.plurals.search_results, state.resultCount, state.resultCount),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                            )
                        }
                    }
                },
            )
            if (!state.searching && state.resultCount == 0 && state.matchingFolders.isEmpty()) {
                EmptyState(
                    icon = Icons.Outlined.SearchOff,
                    title = stringResource(R.string.search_no_results, state.query.trim()),
                    message = stringResource(R.string.search_no_results_hint),
                    modifier = Modifier.padding(top = topPadding + 48.dp),
                )
            }
        }
    }
}

@Composable
private fun Suggestions(
    recentFolders: List<Folder>,
    onCategory: (MediaFilter, String) -> Unit,
    onFolder: (Folder) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        SectionLabel(stringResource(R.string.search_types))
        FlowRow(
            Modifier.padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            listOf(MediaFilter.VIDEOS, MediaFilter.CAMERA, MediaFilter.SCREENSHOTS, MediaFilter.DOWNLOADS, MediaFilter.MESSAGING, MediaFilter.GIFS)
                .forEach { filter ->
                    val label = stringResource(filter.labelRes())
                    AssistChip(
                        onClick = { onCategory(filter, label) },
                        label = { Text(label) },
                        shape = MaterialTheme.shapes.small,
                        colors = suggestionColors(),
                        border = null,
                    )
                }
        }
        if (recentFolders.isNotEmpty()) {
            SectionLabel(stringResource(R.string.search_recent_folders))
            recentFolders.forEach { folder ->
                ListItem(
                    headlineContent = { Text(folder.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    supportingContent = {
                        Text(
                            pluralStringResource(UiR.plurals.item_count, folder.itemCount, folder.itemCount) +
                                " · " + folder.relativePath.trimEnd('/'),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    leadingContent = {
                        val cover = folder.cover
                        if (cover != null) {
                            MediaThumbnail(cover, Modifier.size(48.dp).clip(MaterialTheme.shapes.small), sizePx = 128)
                        } else {
                            Icon(Icons.Filled.Folder, null, tint = MaterialTheme.colorScheme.tertiary)
                        }
                    },
                    modifier = Modifier.clickable { onFolder(folder) },
                )
            }
        }
        Text(
            stringResource(R.string.search_tip),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(16.dp),
        )
    }
}

@Composable
private fun suggestionColors() = AssistChipDefaults.assistChipColors(
    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    labelColor = MaterialTheme.colorScheme.onSurface,
)

private fun MediaFilter.labelRes(): Int = when (this) {
    MediaFilter.ALL -> R.string.search_filter_all
    MediaFilter.PHOTOS -> R.string.search_filter_photos
    MediaFilter.VIDEOS -> R.string.search_filter_videos
    MediaFilter.CAMERA -> R.string.search_filter_camera
    MediaFilter.SCREENSHOTS -> R.string.search_filter_screenshots
    MediaFilter.DOWNLOADS -> R.string.search_filter_downloads
    MediaFilter.MESSAGING -> R.string.search_filter_messaging
    MediaFilter.GIFS -> R.string.search_filter_gifs
}
