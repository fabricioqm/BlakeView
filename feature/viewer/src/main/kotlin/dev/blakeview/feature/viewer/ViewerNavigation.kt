package dev.blakeview.feature.viewer

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import dev.blakeview.core.model.MediaSource
import dev.blakeview.feature.viewer.editor.VideoEditorRoute
import dev.blakeview.feature.viewer.editor.VideoEditorScreen
import kotlinx.serialization.Serializable

@Serializable
data class ViewerRoute(val source: String, val mediaId: Long)

fun NavController.navigateToViewer(source: MediaSource, mediaId: Long) {
    navigate(ViewerRoute(source.encode(), mediaId)) { launchSingleTop = true }
}

/** The viewer and the video editor it opens. */
fun NavGraphBuilder.viewerScreen(navController: NavController, onBack: () -> Unit) {
    composable<ViewerRoute>(
        enterTransition = { fadeIn(tween(220)) + scaleIn(tween(260), initialScale = 0.92f) },
        exitTransition = { fadeOut(tween(180)) },
        popEnterTransition = { fadeIn(tween(180)) },
        popExitTransition = { fadeOut(tween(200)) + scaleOut(tween(220), targetScale = 0.92f) },
    ) {
        ViewerScreen(
            onBack = onBack,
            onEditVideo = { item -> navController.navigate(VideoEditorRoute(item.id)) { launchSingleTop = true } },
        )
    }
    composable<VideoEditorRoute>(
        enterTransition = { fadeIn(tween(200)) + slideInVertically(tween(260)) { it / 12 } },
        exitTransition = { fadeOut(tween(160)) },
        popEnterTransition = { fadeIn(tween(160)) },
        popExitTransition = { fadeOut(tween(180)) + slideOutVertically(tween(220)) { it / 12 } },
    ) {
        VideoEditorScreen(
            // Only ever closes the editor itself, even if "close" is tapped twice.
            onClose = { navController.popBackStack<VideoEditorRoute>(inclusive = true) },
            // The copy, among the files of its own folder; going back returns to the original.
            onOpenCopy = { copy ->
                navController.navigate(ViewerRoute(MediaSource.Folder(copy.bucketId).encode(), copy.id)) {
                    popUpTo<VideoEditorRoute> { inclusive = true }
                }
            },
        )
    }
}
