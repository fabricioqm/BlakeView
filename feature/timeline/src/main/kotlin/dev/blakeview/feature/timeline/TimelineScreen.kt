package dev.blakeview.feature.timeline

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.blakeview.core.data.access.AccessLevel
import dev.blakeview.core.designsystem.component.EmptyState
import dev.blakeview.core.designsystem.component.HeaderButton
import dev.blakeview.core.designsystem.component.Pill
import dev.blakeview.core.designsystem.component.ScreenHeader
import dev.blakeview.core.ui.format.rememberSizeFormatter
import dev.blakeview.core.model.MediaFilter
import dev.blakeview.core.model.MediaSource
import dev.blakeview.core.ui.access.LimitedAccessBanner
import dev.blakeview.core.ui.access.rememberAccessLevel
import dev.blakeview.core.ui.grid.MediaGrid
import dev.blakeview.core.ui.grid.ViewOptionsSheet
import dev.blakeview.core.ui.scaffold.MediaBrowserScaffold
import dev.blakeview.core.ui.R as UiR

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimelineScreen(
    onOpenMedia: (MediaSource, Long) -> Unit,
    onOpenSearch: () -> Unit,
    viewModel: TimelineViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val selection by viewModel.selection.collectAsStateWithLifecycle()
    val index by viewModel.indexState.collectAsStateWithLifecycle()
    val hasPicture by viewModel.hasBackground.collectAsStateWithLifecycle()
    val picture by viewModel.background.collectAsStateWithLifecycle()
    val access = rememberAccessLevel()
    var showOptions by rememberSaveable { mutableStateOf(false) }
    val gridState = rememberLazyGridState()
    val formatSize = rememberSizeFormatter()

    // While the free space over the photos is on screen the header lets the illustration through;
    // further down it needs its own background, because photos pass under it.
    val density = LocalDensity.current
    val windowHeight = with(density) { LocalWindowInfo.current.containerSize.height.toDp() }
    val hero = if (hasPicture && windowHeight >= GalleryHeroMinWindowHeight) GalleryHeroHeight else 0.dp
    val heroPx = with(density) { hero.toPx() }
    val atTop by remember(gridState, heroPx) {
        derivedStateOf { gridState.firstVisibleItemIndex == 0 && gridState.firstVisibleItemScrollOffset <= heroPx }
    }
    val background = MaterialTheme.colorScheme.background
    val headerColor by animateColorAsState(if (atTop) background.copy(alpha = 0f) else background, label = "galleryHeader")

    MediaBrowserScaffold(
        viewModel = viewModel,
        background = {
            GalleryBackground(picture.takeIf { hasPicture }, vivid = atTop && state.entries.isNotEmpty())
        },
        topBar = { scrollBehavior ->
            ScreenHeader(
                title = stringResource(R.string.timeline_title),
                subtitle = if (state.loaded && state.itemCount > 0) {
                    pluralStringResource(UiR.plurals.item_count, state.itemCount, state.itemCount) +
                        " · " + formatSize(state.totalSize)
                } else null,
                actions = {
                    HeaderButton(Icons.Outlined.Search, stringResource(R.string.timeline_search), onOpenSearch)
                    HeaderButton(Icons.Outlined.Tune, stringResource(UiR.string.view_options_action)) { showOptions = true }
                },
                scrollBehavior = scrollBehavior,
                containerColor = headerColor,
                overPicture = hasPicture && atTop,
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
                state = gridState,
                overPicture = hasPicture,
                contentPadding = PaddingValues(top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding() + 8.dp),
                topContent = {
                    Column(Modifier.fillMaxWidth()) {
                        Spacer(Modifier.height(hero))
                        FilterRow(state.filter, viewModel::setFilter)
                        if (access == AccessLevel.PARTIAL) {
                            LimitedAccessBanner(Modifier.padding(horizontal = 12.dp, vertical = 4.dp))
                        }
                        AnimatedVisibility(index.running && index.total > 200) {
                            Column(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                                Text(
                                    stringResource(UiR.string.indexing_progress, index.processed, index.total),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                LinearProgressIndicator(
                                    progress = { index.processed.toFloat() / index.total.coerceAtLeast(1) },
                                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                                )
                            }
                        }
                    }
                },
            )
            when {
                !state.loaded -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                state.entries.isEmpty() && !index.running -> EmptyState(
                    icon = Icons.Outlined.PhotoLibrary,
                    title = stringResource(
                        if (state.filter == MediaFilter.ALL) R.string.timeline_empty_title else R.string.timeline_empty_filter,
                    ),
                    message = if (state.filter == MediaFilter.ALL) stringResource(R.string.timeline_empty_text) else null,
                    modifier = Modifier.padding(top = padding.calculateTopPadding() + hero + 56.dp),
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
}

@Composable
private fun FilterRow(selected: MediaFilter, onSelect: (MediaFilter) -> Unit) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(MediaFilter.entries) { filter ->
            Pill(
                label = stringResource(filter.labelRes()),
                selected = selected == filter,
                onClick = { onSelect(filter) },
            )
        }
    }
}

internal fun MediaFilter.labelRes(): Int = when (this) {
    MediaFilter.ALL -> R.string.filter_all
    MediaFilter.PHOTOS -> R.string.filter_photos
    MediaFilter.VIDEOS -> R.string.filter_videos
    MediaFilter.CAMERA -> R.string.filter_camera
    MediaFilter.SCREENSHOTS -> R.string.filter_screenshots
    MediaFilter.DOWNLOADS -> R.string.filter_downloads
    MediaFilter.MESSAGING -> R.string.filter_messaging
    MediaFilter.GIFS -> R.string.filter_gifs
}
