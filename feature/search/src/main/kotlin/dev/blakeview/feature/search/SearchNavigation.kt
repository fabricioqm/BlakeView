package dev.blakeview.feature.search

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import dev.blakeview.core.model.MediaSource
import kotlinx.serialization.Serializable

@Serializable
data object SearchRoute

fun NavGraphBuilder.searchScreen(
    onBack: () -> Unit,
    onOpenMedia: (MediaSource, Long) -> Unit,
    onOpenCollection: (MediaSource, String) -> Unit,
) {
    composable<SearchRoute> { SearchScreen(onBack = onBack, onOpenMedia = onOpenMedia, onOpenCollection = onOpenCollection) }
}
