package dev.blakeview.feature.albums

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import dev.blakeview.core.model.MediaSource
import kotlinx.serialization.Serializable

@Serializable
data object FoldersRoute

@Serializable
data object AlbumsRoute

@Serializable
data class CollectionRoute(val source: String, val title: String)

fun NavController.navigateToCollection(source: MediaSource, title: String) {
    navigate(CollectionRoute(source.encode(), title))
}

fun NavGraphBuilder.foldersScreen(
    onOpenCollection: (MediaSource, String) -> Unit,
    onOpenSearch: () -> Unit,
) {
    composable<FoldersRoute> { FoldersScreen(onOpenCollection = onOpenCollection, onOpenSearch = onOpenSearch) }
}

fun NavGraphBuilder.albumsScreen(
    onOpenCollection: (MediaSource, String) -> Unit,
    onOpenTrash: () -> Unit,
    onOpenSearch: () -> Unit,
) {
    composable<AlbumsRoute> {
        AlbumsScreen(onOpenCollection = onOpenCollection, onOpenTrash = onOpenTrash, onOpenSearch = onOpenSearch)
    }
}

fun NavGraphBuilder.collectionScreen(
    onBack: () -> Unit,
    onOpenMedia: (MediaSource, Long) -> Unit,
) {
    composable<CollectionRoute> { CollectionScreen(onBack = onBack, onOpenMedia = onOpenMedia) }
}
