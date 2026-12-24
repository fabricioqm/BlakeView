package dev.blakeview.feature.albums

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SdCard
import androidx.compose.material.icons.outlined.ViewList
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.blakeview.core.data.repository.MediaRepository
import dev.blakeview.core.designsystem.component.EmptyState
import dev.blakeview.core.designsystem.component.HeaderButton
import dev.blakeview.core.designsystem.component.Pill
import dev.blakeview.core.designsystem.component.ScreenHeader
import dev.blakeview.core.designsystem.component.SectionLabel
import dev.blakeview.core.model.Folder
import dev.blakeview.core.model.MediaSource
import dev.blakeview.core.ui.format.rememberSizeFormatter
import dev.blakeview.core.ui.image.MediaThumbnail
import dev.blakeview.core.ui.scaffold.LocalDockClearance
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject
import dev.blakeview.core.ui.R as UiR

/** Folders grouped by storage and top-level directory ("Memoria interna · DCIM"). */
data class FolderSection(val volumeName: String, val root: String, val folders: List<Folder>) {
    val key: String get() = "$volumeName/$root"
}

data class FoldersUiState(
    val loaded: Boolean = false,
    val sections: List<FolderSection> = emptyList(),
    val folderCount: Int = 0,
    val totalSize: Long = 0,
    val sort: FolderSort = FolderSort.RECENT,
)

@HiltViewModel
class FoldersViewModel @Inject constructor(mediaRepository: MediaRepository) : ViewModel() {
    private val sort = MutableStateFlow(FolderSort.RECENT)

    val uiState: StateFlow<FoldersUiState> = combine(mediaRepository.observeFolders(), sort) { folders, s ->
        val sorted = when (s) {
            FolderSort.RECENT -> folders.sortedByDescending { it.latestDateMs }
            FolderSort.NAME -> folders.sortedBy { it.name.lowercase() }
            FolderSort.SIZE -> folders.sortedByDescending { it.totalSize }
            FolderSort.COUNT -> folders.sortedByDescending { it.itemCount }
        }
        val sections = sorted
            .groupBy { it.volumeName to rootOf(it.relativePath) }
            .map { (key, list) -> FolderSection(key.first, key.second, list) }
            // Internal storage first, then by how much the section holds.
            .sortedWith(compareBy<FolderSection> { it.volumeName != Folder.PRIMARY_VOLUME }.thenByDescending { s -> s.folders.sumOf { it.itemCount } })
        FoldersUiState(
            loaded = true,
            sections = sections,
            folderCount = folders.size,
            totalSize = folders.sumOf { it.totalSize },
            sort = s,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), FoldersUiState())

    fun setSort(value: FolderSort) {
        sort.value = value
    }

    companion object {
        /** "DCIM/Camera/" -> "DCIM", "Android/media/com.whatsapp/…" -> "Android". */
        fun rootOf(relativePath: String): String = relativePath.trim('/').substringBefore('/').ifEmpty { "/" }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FoldersScreen(
    onOpenCollection: (MediaSource, String) -> Unit,
    onOpenSearch: () -> Unit,
    viewModel: FoldersViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var gridMode by rememberSaveable { mutableStateOf(false) }
    val formatSize = rememberSizeFormatter()
    val scrollBehavior = TopAppBarDefaults.enterAlwaysScrollBehavior()
    val dock = LocalDockClearance.current

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            ScreenHeader(
                title = stringResource(R.string.folders_title),
                subtitle = if (state.loaded) {
                    pluralStringResource(R.plurals.folders_stats, state.folderCount, state.folderCount, formatSize(state.totalSize))
                } else null,
                actions = {
                    HeaderButton(
                        if (gridMode) Icons.Outlined.ViewList else Icons.Outlined.GridView,
                        stringResource(if (gridMode) R.string.folders_view_list else R.string.folders_view_grid),
                    ) { gridMode = !gridMode }
                    HeaderButton(Icons.Outlined.Search, stringResource(R.string.search), onOpenSearch)
                },
                scrollBehavior = scrollBehavior,
            )
        },
    ) { padding ->
        if (!state.loaded) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            return@Scaffold
        }
        if (state.sections.isEmpty()) {
            EmptyState(
                icon = Icons.Outlined.Folder,
                title = stringResource(R.string.folders_empty),
                modifier = Modifier.padding(padding),
            )
            return@Scaffold
        }
        LazyVerticalGrid(
            columns = if (gridMode) GridCells.Adaptive(150.dp) else GridCells.Fixed(1),
            contentPadding = PaddingValues(
                start = 12.dp,
                end = 12.dp,
                top = padding.calculateTopPadding(),
                bottom = maxOf(padding.calculateBottomPadding(), dock) + 8.dp,
            ),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(if (gridMode) 12.dp else 8.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            fullWidth("sort") {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(vertical = 4.dp)) {
                    items(FolderSort.entries) { option ->
                        Pill(
                            label = stringResource(option.labelRes()),
                            selected = state.sort == option,
                            onClick = { viewModel.setSort(option) },
                        )
                    }
                }
            }
            state.sections.forEach { section ->
                fullWidth("label-${section.key}") {
                    SectionLabel(
                        text = (if (section.volumeName == Folder.PRIMARY_VOLUME) "" else stringResource(UiR.string.volume_sd) + " · ") + section.root,
                        modifier = Modifier.padding(start = 0.dp),
                        trailing = {
                            Text(
                                formatSize(section.folders.sumOf { it.totalSize }),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(end = 4.dp),
                            )
                        },
                    )
                }
                items(section.folders, key = { "folder-${it.bucketId}" }) { folder ->
                    val open = { onOpenCollection(MediaSource.Folder(folder.bucketId), folder.name) }
                    if (gridMode) FolderCard(folder, formatSize(folder.totalSize), open)
                    else FolderRow(folder, formatSize(folder.totalSize), open)
                }
            }
        }
    }
}

private fun LazyGridScope.fullWidth(key: String, content: @Composable () -> Unit) =
    item(key = key, span = { GridItemSpan(maxLineSpan) }) { content() }

@Composable
private fun FolderRow(folder: Folder, size: String, onClick: () -> Unit) {
    Surface(onClick = onClick, shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainer) {
        Row(Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Cover(folder, Modifier.size(60.dp))
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(folder.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                    if (folder.isOnSdCard) {
                        Spacer(Modifier.width(6.dp))
                        Icon(Icons.Outlined.SdCard, contentDescription = null, modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.primary)
                    }
                }
                Text(
                    folder.relativePath.trimEnd('/'),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(8.dp))
            Column(horizontalAlignment = Alignment.End) {
                Text(folder.itemCount.toString(), style = MaterialTheme.typography.titleMedium)
                Text(size, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(
                Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.outline,
            )
        }
    }
}

@Composable
private fun FolderCard(folder: Folder, size: String, onClick: () -> Unit) {
    Surface(onClick = onClick, shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainer) {
        Column {
            Box {
                Cover(folder, Modifier.fillMaxWidth().aspectRatio(1f))
                Text(
                    folder.itemCount.toString(),
                    style = MaterialTheme.typography.labelLarge,
                    color = Color.White,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(8.dp)
                        .background(Color(0xB3110F24), RoundedCornerShape(8.dp))
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                )
            }
            Text(folder.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 10.dp, start = 12.dp, end = 12.dp))
            Text(size, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 10.dp))
        }
    }
}

@Composable
private fun Cover(folder: Folder, modifier: Modifier) {
    Box(
        modifier
            .clip(MaterialTheme.shapes.medium)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
        contentAlignment = Alignment.Center,
    ) {
        val cover = folder.cover
        if (cover != null) {
            MediaThumbnail(cover, Modifier.fillMaxSize(), sizePx = 384)
        } else {
            Icon(Icons.Filled.Folder, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary, modifier = Modifier.size(32.dp))
        }
    }
}

internal fun FolderSort.labelRes() = when (this) {
    FolderSort.RECENT -> R.string.folder_sort_recent
    FolderSort.NAME -> R.string.folder_sort_name
    FolderSort.SIZE -> R.string.folder_sort_size
    FolderSort.COUNT -> R.string.folder_sort_count
}
