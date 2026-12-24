package dev.blakeview.feature.timeline

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.blakeview.core.model.GalleryPicture
import dev.blakeview.core.ui.art.GALLERY_ART_RATIO
import dev.blakeview.core.ui.art.GalleryArt
import dev.blakeview.core.ui.art.hasRoom

/** Free space above the filters where the illustration is seen whole before the photos start. */
internal val GalleryHeroHeight = 128.dp

/** Below this window height (a phone on its side) that space is left out: the photos need it. */
internal val GalleryHeroMinWindowHeight = 560.dp

/** Status bar height the illustrations are composed for; with another one they move up or down. */
private val DesignStatusBar = 45.dp

private val MaxArtWidth = 480.dp
private const val DIMMED = 0.45f

/**
 * Illustration behind the gallery, prepared for this screen by the programs in art/: the character is
 * seen between the title, the header buttons and the filters, and fades out towards the edges, so it
 * blends with the theme's own background. [picture] is the one chosen in the settings, null for none.
 * [vivid] at the top of the list, dimmed while browsing so that the dates stay easy to read.
 */
@Composable
internal fun GalleryBackground(picture: GalleryPicture?, vivid: Boolean) {
    val strength by animateFloatAsState(if (vivid) 1f else DIMMED, tween(350), label = "galleryBackground")
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() - DesignStatusBar
    val background = MaterialTheme.colorScheme.background
    val glow = MaterialTheme.colorScheme.primaryContainer.copy(alpha = if (background.luminance() < 0.5f) 0.27f else 0.18f)
    Crossfade(
        targetState = picture,
        animationSpec = tween(600),
        label = "galleryPicture",
        modifier = Modifier
            .fillMaxSize()
            .background(background)
            .graphicsLayer {
                alpha = strength
                compositingStrategy = CompositingStrategy.ModulateAlpha
            },
    ) { shown ->
        if (shown != null) {
            Box(Modifier.fillMaxSize().then(if (shown.hasRoom) Modifier else Modifier.artGlow(glow, top))) {
                GalleryArt(
                    shown,
                    Modifier
                        .align(Alignment.TopEnd)
                        .offset(y = top)
                        .widthIn(max = MaxArtWidth)
                        .fillMaxWidth()
                        .aspectRatio(GALLERY_ART_RATIO),
                )
            }
        }
    }
}

/** Soft light behind a character without a room of its own, so that it does not look pasted on. */
private fun Modifier.artGlow(color: Color, top: Dp): Modifier = drawBehind {
    val width = minOf(size.width, MaxArtWidth.toPx())
    val center = Offset(size.width - width * 0.45f, top.toPx() + width * 0.49f)
    drawRect(Brush.radialGradient(listOf(color, color.copy(alpha = 0f)), center, radius = width * 0.75f))
}
