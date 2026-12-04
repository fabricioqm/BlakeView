package dev.blakeview.feature.viewer

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import dev.blakeview.core.model.MediaSource
import kotlinx.serialization.Serializable

@Serializable
data class ViewerRoute(val source: String, val mediaId: Long)

fun NavController.navigateToViewer(source: MediaSource, mediaId: Long) {
    navigate(ViewerRoute(source.encode(), mediaId)) { launchSingleTop = true }
}

fun NavGraphBuilder.viewerScreen(onBack: () -> Unit) {
    composable<ViewerRoute>(
        enterTransition = { fadeIn(tween(220)) + scaleIn(tween(260), initialScale = 0.92f) },
        exitTransition = { fadeOut(tween(180)) },
        popEnterTransition = { fadeIn(tween(180)) },
        popExitTransition = { fadeOut(tween(200)) + scaleOut(tween(220), targetScale = 0.92f) },
    ) {
        ViewerScreen(onBack = onBack)
    }
}
