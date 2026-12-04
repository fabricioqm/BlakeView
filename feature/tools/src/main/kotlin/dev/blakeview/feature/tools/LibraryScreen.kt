package dev.blakeview.feature.tools

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.Straighten
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.blakeview.core.designsystem.component.FeatureTile
import dev.blakeview.core.designsystem.component.InfoCard
import dev.blakeview.core.designsystem.component.ScreenHeader
import dev.blakeview.core.designsystem.component.SectionLabel
import dev.blakeview.core.ui.format.rememberSizeFormatter
import dev.blakeview.core.ui.scaffold.LocalDockClearance

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    onOpenTrash: () -> Unit,
    onOpenFavorites: (String) -> Unit,
    onOpenDuplicates: () -> Unit,
    onOpenLargeFiles: () -> Unit,
    onOpenStorage: () -> Unit,
    onOpenSettings: () -> Unit,
    viewModel: LibraryViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val formatSize = rememberSizeFormatter()
    val favoritesLabel = stringResource(R.string.library_favorites)
    val dock = LocalDockClearance.current

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            ScreenHeader(
                title = stringResource(R.string.library_title),
                subtitle = stringResource(R.string.library_subtitle, formatSize(state.mediaSize)),
            )
        },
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
            fullWidth {
                InfoCard(
                    icon = Icons.Outlined.Shield,
                    title = stringResource(R.string.library_privacy_title),
                    text = stringResource(R.string.library_privacy_text),
                    modifier = Modifier.padding(top = 4.dp),
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
            fullWidth { SectionLabel(stringResource(R.string.library_manage), Modifier.padding(start = 0.dp)) }
            item {
                FeatureTile(
                    icon = Icons.Outlined.DeleteOutline,
                    title = stringResource(R.string.library_trash),
                    value = state.trashCount.toString(),
                    caption = stringResource(R.string.library_trash_sub),
                    onClick = onOpenTrash,
                    accent = MaterialTheme.colorScheme.error,
                )
            }
            item {
                FeatureTile(
                    icon = Icons.Outlined.FavoriteBorder,
                    title = favoritesLabel,
                    value = state.favoriteCount.toString(),
                    caption = stringResource(R.string.library_favorites_sub),
                    onClick = { onOpenFavorites(favoritesLabel) },
                )
            }
            fullWidth { SectionLabel(stringResource(R.string.library_tools), Modifier.padding(start = 0.dp)) }
            item {
                FeatureTile(
                    icon = Icons.Outlined.ContentCopy,
                    title = stringResource(R.string.duplicates_title),
                    value = if (state.duplicateGroups > 0) formatSize(state.reclaimable) else "—",
                    caption = stringResource(R.string.library_duplicates_sub),
                    onClick = onOpenDuplicates,
                    accent = MaterialTheme.colorScheme.tertiary,
                )
            }
            item {
                FeatureTile(
                    icon = Icons.Outlined.Straighten,
                    title = stringResource(R.string.large_files_title),
                    value = formatSize(state.mediaSize),
                    caption = stringResource(R.string.library_large_sub),
                    onClick = onOpenLargeFiles,
                    accent = MaterialTheme.colorScheme.tertiary,
                )
            }
            item {
                FeatureTile(
                    icon = Icons.Outlined.Storage,
                    title = stringResource(R.string.storage_title),
                    value = state.freeBytes?.let { formatSize(it) } ?: "—",
                    caption = stringResource(R.string.library_storage_sub),
                    onClick = onOpenStorage,
                    accent = MaterialTheme.colorScheme.tertiary,
                )
            }
            item {
                FeatureTile(
                    icon = Icons.Outlined.Settings,
                    title = stringResource(R.string.library_settings),
                    value = "",
                    caption = stringResource(R.string.library_settings_sub),
                    onClick = onOpenSettings,
                    accent = MaterialTheme.colorScheme.secondary,
                )
            }
        }
    }
}

private fun LazyGridScope.fullWidth(content: @Composable () -> Unit) =
    item(span = { GridItemSpan(maxLineSpan) }) { content() }
