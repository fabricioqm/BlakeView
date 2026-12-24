package dev.blakeview.feature.tools

import dev.blakeview.core.designsystem.component.HeaderButton
import dev.blakeview.core.designsystem.component.ScreenHeader
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.SdCard
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.blakeview.core.designsystem.component.SectionCard
import dev.blakeview.core.designsystem.component.SectionTitle
import dev.blakeview.core.designsystem.component.cardRowColors
import dev.blakeview.core.model.MediaCategory
import dev.blakeview.core.ui.format.rememberSizeFormatter
import dev.blakeview.core.ui.R as UiR

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StorageScreen(
    onBack: () -> Unit,
    onOpenLargeFiles: () -> Unit,
    viewModel: StorageViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val formatSize = rememberSizeFormatter()
    val mediaTotal = state.photosSize + state.videosSize

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            ScreenHeader(
                title = stringResource(R.string.storage_title),
                navigationIcon = {
                    HeaderButton(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.back), onBack)
                },
            )
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(bottom = 24.dp),
        ) {
            state.volumes.forEach { volume ->
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(if (volume.isRemovable) Icons.Outlined.SdCard else Icons.Outlined.PhoneAndroid, null)
                            Text(
                                volume.label,
                                style = MaterialTheme.typography.titleMedium,
                                modifier = Modifier.padding(start = 12.dp).weight(1f),
                            )
                        }
                        LinearProgressIndicator(
                            progress = { if (volume.totalBytes == 0L) 0f else volume.usedBytes.toFloat() / volume.totalBytes },
                            modifier = Modifier.fillMaxWidth().height(8.dp),
                            drawStopIndicator = {},
                        )
                        Text(
                            stringResource(R.string.storage_used_of, formatSize(volume.usedBytes), formatSize(volume.totalBytes), formatSize(volume.freeBytes)),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            SectionTitle(stringResource(R.string.storage_media_title, formatSize(mediaTotal)))
            SectionCard {
                ListItem(
                    headlineContent = { Text(stringResource(R.string.filter_photos)) },
                    supportingContent = { Text(pluralStringResource(UiR.plurals.item_count, state.photosCount, state.photosCount)) },
                    leadingContent = { Icon(Icons.Outlined.Image, null, tint = MaterialTheme.colorScheme.primary) },
                    trailingContent = { Text(formatSize(state.photosSize), style = MaterialTheme.typography.titleSmall) },
                    colors = cardRowColors(),
                )
                ListItem(
                    headlineContent = { Text(stringResource(R.string.filter_videos)) },
                    supportingContent = { Text(pluralStringResource(UiR.plurals.item_count, state.videosCount, state.videosCount)) },
                    leadingContent = { Icon(Icons.Outlined.Videocam, null, tint = MaterialTheme.colorScheme.tertiary) },
                    trailingContent = { Text(formatSize(state.videosSize), style = MaterialTheme.typography.titleSmall) },
                    colors = cardRowColors(),
                )
            }

            SectionTitle(stringResource(R.string.storage_by_origin))
            if (state.byCategory.isNotEmpty()) SectionCard {
                state.byCategory.forEach { stat ->
                    Column(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                        Row {
                            Text(stringResource(stat.category.labelRes()), modifier = Modifier.weight(1f))
                            Text(formatSize(stat.totalSize), style = MaterialTheme.typography.labelLarge)
                        }
                        LinearProgressIndicator(
                            progress = { if (mediaTotal == 0L) 0f else stat.totalSize.toFloat() / mediaTotal },
                            modifier = Modifier.fillMaxWidth().padding(top = 4.dp).height(6.dp),
                            drawStopIndicator = {},
                        )
                    }
                }
            }
            TextButton(onClick = onOpenLargeFiles, modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp)) {
                Text(stringResource(R.string.storage_see_largest))
            }
        }
    }
}

private fun MediaCategory.labelRes() = when (this) {
    MediaCategory.CAMERA -> R.string.category_camera
    MediaCategory.SCREENSHOT -> R.string.category_screenshots
    MediaCategory.SCREEN_RECORDING -> R.string.category_screen_recordings
    MediaCategory.DOWNLOAD -> R.string.category_downloads
    MediaCategory.MESSAGING -> R.string.category_messaging
    MediaCategory.OTHER -> R.string.category_other
}
