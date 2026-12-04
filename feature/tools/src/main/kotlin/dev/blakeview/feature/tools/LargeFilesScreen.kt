package dev.blakeview.feature.tools

import dev.blakeview.core.designsystem.component.HeaderButton
import dev.blakeview.core.designsystem.component.ScreenHeader
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.outlined.Circle
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.blakeview.core.model.MediaFilter
import dev.blakeview.core.model.MediaItem
import dev.blakeview.core.model.MediaSource
import dev.blakeview.core.ui.format.Formats
import dev.blakeview.core.ui.format.rememberSizeFormatter
import dev.blakeview.core.ui.image.MediaThumbnail
import dev.blakeview.core.ui.scaffold.MediaBrowserScaffold

private val LARGE_FILTERS = listOf(MediaFilter.ALL, MediaFilter.VIDEOS, MediaFilter.PHOTOS)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LargeFilesScreen(
    onBack: () -> Unit,
    onOpenMedia: (MediaSource, Long) -> Unit,
    viewModel: LargeFilesViewModel = hiltViewModel(),
) {
    val items by viewModel.items.collectAsStateWithLifecycle()
    val loaded by viewModel.loaded.collectAsStateWithLifecycle()
    val selection by viewModel.selection.collectAsStateWithLifecycle()
    val filter by viewModel.currentFilter.collectAsStateWithLifecycle()
    val formatSize = rememberSizeFormatter()
    val total = remember(items) { items.sumOf { it.size } }
    val largest = items.firstOrNull()?.size ?: 1L
    val selectedSize = remember(items, selection) { items.filter { it.id in selection }.sumOf { it.size } }

    MediaBrowserScaffold(
        viewModel = viewModel,
        topBar = { scrollBehavior ->
            ScreenHeader(
                title = stringResource(R.string.large_files_title),
                subtitle = stringResource(R.string.large_files_total, formatSize(total)),
                navigationIcon = {
                    HeaderButton(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.back), onBack)
                },
                scrollBehavior = scrollBehavior,
            )
        },
    ) { padding ->
        if (!loaded) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            return@MediaBrowserScaffold
        }
        LazyColumn(
            contentPadding = PaddingValues(top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding() + 16.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            item(key = "filters") {
                Column {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(LARGE_FILTERS) { f ->
                            FilterChip(
                                selected = f == filter,
                                onClick = { viewModel.setFilter(f) },
                                label = {
                                    Text(
                                        stringResource(
                                            when (f) {
                                                MediaFilter.VIDEOS -> R.string.filter_videos
                                                MediaFilter.PHOTOS -> R.string.filter_photos
                                                else -> R.string.filter_all
                                            },
                                        ),
                                    )
                                },
                            )
                        }
                    }
                    if (selection.isNotEmpty()) {
                        Text(
                            stringResource(R.string.large_files_selected, formatSize(selectedSize)),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                        )
                    }
                }
            }
            itemsIndexed(items, key = { _, item -> item.id }) { index, item ->
                SizeRow(
                    rank = index + 1,
                    item = item,
                    sizeLabel = formatSize(item.size),
                    fraction = item.size.toFloat() / largest,
                    selectionMode = selection.isNotEmpty(),
                    selected = item.id in selection,
                    onClick = {
                        if (selection.isNotEmpty()) viewModel.setSelection(selection.toggle(item.id))
                        else onOpenMedia(MediaSource.LargestFirst, item.id)
                    },
                    onLongClick = { viewModel.setSelection(selection.toggle(item.id)) },
                )
            }
        }
    }
}

private fun Set<Long>.toggle(id: Long) = if (id in this) this - id else this + id

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SizeRow(
    rank: Int,
    item: MediaItem,
    sizeLabel: String,
    fraction: Float,
    selectionMode: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .background(if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box {
            MediaThumbnail(item.thumb, Modifier.size(64.dp).clip(RoundedCornerShape(10.dp)), sizePx = 192)
            if (item.isVideo) {
                Icon(
                    Icons.Filled.PlayCircle,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.align(Alignment.BottomEnd).padding(3.dp).size(16.dp),
                )
            }
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    sizeLabel,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                Text("#$rank", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
            }
            Text(item.displayName, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                listOfNotNull(
                    item.relativePath.trimEnd('/'),
                    if (item.isVideo) Formats.duration(item.durationMs) else Formats.resolution(item.width, item.height),
                ).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(4.dp))
            LinearProgressIndicator(
                progress = { fraction.coerceIn(0.02f, 1f) },
                modifier = Modifier.fillMaxWidth().height(4.dp),
                drawStopIndicator = {},
            )
        }
        if (selectionMode) {
            Spacer(Modifier.width(12.dp))
            Icon(
                if (selected) Icons.Filled.CheckCircle else Icons.Outlined.Circle,
                contentDescription = null,
                tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
            )
        }
    }
}
