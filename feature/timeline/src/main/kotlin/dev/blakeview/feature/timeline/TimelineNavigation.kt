package dev.blakeview.feature.timeline

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import dev.blakeview.core.model.MediaSource
import kotlinx.serialization.Serializable

@Serializable
data object TimelineRoute

fun NavGraphBuilder.timelineScreen(onOpenMedia: (MediaSource, Long) -> Unit, onOpenSearch: () -> Unit) {
    composable<TimelineRoute> { TimelineScreen(onOpenMedia = onOpenMedia, onOpenSearch = onOpenSearch) }
}
