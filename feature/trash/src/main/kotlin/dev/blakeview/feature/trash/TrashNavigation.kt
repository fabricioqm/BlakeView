package dev.blakeview.feature.trash

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import dev.blakeview.core.model.MediaSource
import kotlinx.serialization.Serializable

@Serializable
data object TrashRoute

fun NavGraphBuilder.trashScreen(onBack: () -> Unit, onOpenMedia: (MediaSource, Long) -> Unit) {
    composable<TrashRoute> { TrashScreen(onBack = onBack, onOpenMedia = onOpenMedia) }
}
