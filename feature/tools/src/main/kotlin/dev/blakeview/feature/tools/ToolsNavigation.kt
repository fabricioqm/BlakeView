package dev.blakeview.feature.tools

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import dev.blakeview.core.model.MediaSource
import kotlinx.serialization.Serializable

@Serializable data object LibraryRoute
@Serializable data object DuplicatesRoute
@Serializable data object LargeFilesRoute
@Serializable data object StorageRoute

fun NavGraphBuilder.libraryScreen(
    onOpenTrash: () -> Unit,
    onOpenFavorites: (String) -> Unit,
    onOpenDuplicates: () -> Unit,
    onOpenLargeFiles: () -> Unit,
    onOpenStorage: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    composable<LibraryRoute> {
        LibraryScreen(onOpenTrash, onOpenFavorites, onOpenDuplicates, onOpenLargeFiles, onOpenStorage, onOpenSettings)
    }
}

fun NavGraphBuilder.toolsScreens(
    onBack: () -> Unit,
    onOpenMedia: (MediaSource, Long) -> Unit,
    onOpenLargeFiles: () -> Unit,
) {
    composable<DuplicatesRoute> { DuplicatesScreen(onBack = onBack, onOpenMedia = onOpenMedia) }
    composable<LargeFilesRoute> { LargeFilesScreen(onBack = onBack, onOpenMedia = onOpenMedia) }
    composable<StorageRoute> { StorageScreen(onBack = onBack, onOpenLargeFiles = onOpenLargeFiles) }
}
