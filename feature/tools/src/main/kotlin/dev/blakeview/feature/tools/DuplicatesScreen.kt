package dev.blakeview.feature.tools

import dev.blakeview.core.designsystem.component.HeaderButton
import dev.blakeview.core.designsystem.component.ScreenHeader
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.Circle
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DoneAll
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.blakeview.core.data.duplicates.DuplicateRepository
import dev.blakeview.core.designsystem.component.EmptyState
import dev.blakeview.core.designsystem.component.InfoCard
import dev.blakeview.core.model.DuplicateGroup
import dev.blakeview.core.model.MediaItem
import dev.blakeview.core.model.MediaSource
import dev.blakeview.core.ui.format.Formats
import dev.blakeview.core.ui.format.rememberSizeFormatter
import dev.blakeview.core.ui.image.MediaThumbnail
import dev.blakeview.core.ui.scaffold.MediaBrowserScaffold

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DuplicatesScreen(
    onBack: () -> Unit,
    onOpenMedia: (MediaSource, Long) -> Unit,
    viewModel: DuplicatesViewModel = hiltViewModel(),
) {
    val scan by viewModel.scanState.collectAsStateWithLifecycle()
    val groups by viewModel.groups.collectAsStateWithLifecycle()
    val selection by viewModel.selection.collectAsStateWithLifecycle()
    val formatSize = rememberSizeFormatter()
    val reclaimable = remember(groups) { groups.sumOf { it.reclaimableBytes } }

    MediaBrowserScaffold(
        viewModel = viewModel,
        topBar = { scrollBehavior ->
            ScreenHeader(
                title = stringResource(R.string.duplicates_title),
                subtitle = if (groups.isNotEmpty()) {
                    pluralStringResource(R.plurals.duplicates_summary, groups.size, groups.size, formatSize(reclaimable))
                } else null,
                navigationIcon = {
                    HeaderButton(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.back), onBack)
                },
                actions = {
                    if (groups.isNotEmpty() && selection.isEmpty()) {
                        HeaderButton(Icons.Outlined.DoneAll, stringResource(R.string.duplicates_select_extra), viewModel::selectExtraCopies)
                    }
                },
                scrollBehavior = scrollBehavior,
            )
        },
    ) { padding ->
        LazyColumn(
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = padding.calculateTopPadding() + 8.dp,
                bottom = padding.calculateBottomPadding() + 16.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            item(key = "header") {
                ScanCard(
                    scan = scan,
                    groupCount = groups.size,
                    reclaimable = formatSize(reclaimable),
                    onScan = viewModel::scan,
                    onCancel = viewModel::cancel,
                    onSelectExtra = viewModel::selectExtraCopies,
                )
            }
            if (groups.isEmpty() && scan.completedAt != null && !scan.running) {
                item(key = "empty") {
                    EmptyState(
                        icon = Icons.Outlined.ContentCopy,
                        title = stringResource(R.string.duplicates_none_title),
                        message = stringResource(R.string.duplicates_none_text),
                        modifier = Modifier.height(320.dp),
                    )
                }
            }
            items(groups, key = { it.hash }) { group ->
                GroupCard(
                    group = group,
                    sizeLabel = formatSize(group.size),
                    selection = selection,
                    onOpen = { onOpenMedia(MediaSource.Duplicates(group.hash), it.id) },
                    onToggle = { id ->
                        viewModel.setSelection(if (id in selection) selection - id else selection + id)
                    },
                )
            }
        }
    }
}

@Composable
private fun ScanCard(
    scan: DuplicateRepository.ScanState,
    groupCount: Int,
    reclaimable: String,
    onScan: () -> Unit,
    onCancel: () -> Unit,
    onSelectExtra: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        InfoCard(
            icon = Icons.Outlined.Info,
            text = stringResource(R.string.duplicates_explanation),
        )
        Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (scan.running) {
                    Text(
                        stringResource(
                            if (scan.phase == DuplicateRepository.ScanState.Phase.FULL) R.string.duplicates_phase_full
                            else R.string.duplicates_phase_quick,
                        ),
                        style = MaterialTheme.typography.titleSmall,
                    )
                    LinearProgressIndicator(
                        progress = { if (scan.total == 0) 0f else scan.processed.toFloat() / scan.total },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(
                        stringResource(R.string.duplicates_progress, scan.processed, scan.total),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedButton(onClick = onCancel) { Text(stringResource(R.string.duplicates_cancel)) }
                } else {
                    if (groupCount > 0) {
                        Text(
                            pluralStringResource(R.plurals.duplicates_summary, groupCount, groupCount, reclaimable),
                            style = MaterialTheme.typography.titleSmall,
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = onScan) {
                            Text(stringResource(if (scan.completedAt == null) R.string.duplicates_scan else R.string.duplicates_rescan))
                        }
                        if (groupCount > 0) {
                            FilledTonalButton(onClick = onSelectExtra) { Text(stringResource(R.string.duplicates_select_extra)) }
                        }
                    }
                    if (scan.error != null) {
                        Text(scan.error.orEmpty(), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun GroupCard(
    group: DuplicateGroup,
    sizeLabel: String,
    selection: Set<Long>,
    onOpen: (MediaItem) -> Unit,
    onToggle: (Long) -> Unit,
) {
    Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(Modifier.padding(vertical = 12.dp)) {
            Text(
                pluralStringResource(R.plurals.duplicates_group_title, group.items.size, group.items.size, sizeLabel),
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.padding(horizontal = 12.dp),
            )
            Spacer(Modifier.height(8.dp))
            LazyRow(
                contentPadding = PaddingValues(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(group.items, key = { it.id }) { item ->
                    val selected = item.id in selection
                    Column(Modifier.width(120.dp)) {
                        Box(
                            Modifier
                                .size(120.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .then(
                                    if (selected) Modifier.border(3.dp, MaterialTheme.colorScheme.error, RoundedCornerShape(12.dp))
                                    else Modifier,
                                )
                                .combinedClickable(
                                    onClick = { if (selection.isEmpty()) onOpen(item) else onToggle(item.id) },
                                    onLongClick = { onToggle(item.id) },
                                ),
                        ) {
                            MediaThumbnail(item.thumb, Modifier.size(120.dp), sizePx = 256)
                            Box(
                                Modifier.align(Alignment.TopEnd).padding(6.dp).size(24.dp)
                                    .background(Color(0x55000000), RoundedCornerShape(12.dp))
                                    .combinedClickable(onClick = { onToggle(item.id) }),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    if (selected) Icons.Filled.CheckCircle else Icons.Outlined.Circle,
                                    contentDescription = stringResource(R.string.duplicates_select),
                                    tint = if (selected) MaterialTheme.colorScheme.error else Color.White,
                                )
                            }
                        }
                        Text(
                            item.relativePath.trimEnd('/').substringAfterLast('/').ifEmpty { "/" },
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                        Text(
                            Formats.date(item.dateAddedMs),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}
