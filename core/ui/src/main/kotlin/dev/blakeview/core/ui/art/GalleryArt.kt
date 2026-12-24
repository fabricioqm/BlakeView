package dev.blakeview.core.ui.art

import androidx.annotation.DrawableRes
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import coil3.compose.AsyncImage
import dev.blakeview.core.model.GalleryPicture
import dev.blakeview.core.ui.R

/** Width / height of every illustration. */
const val GALLERY_ART_RATIO = 864f / 1060f

/** True when the picture brings its own room; the others are characters cut out over nothing. */
val GalleryPicture.hasRoom: Boolean get() = this == GalleryPicture.PHOTOGRAPHER

@DrawableRes
private fun GalleryPicture.drawable(dark: Boolean): Int = when (this) {
    GalleryPicture.PHOTOGRAPHER -> if (dark) R.drawable.gallery_photographer_dark else R.drawable.gallery_photographer_light
    GalleryPicture.EDITOR -> R.drawable.gallery_editor
    GalleryPicture.FIRE -> R.drawable.gallery_fire
    GalleryPicture.CYBER -> R.drawable.gallery_cyber
    GalleryPicture.PASTEL -> R.drawable.gallery_pastel
    GalleryPicture.EXPLORER -> R.drawable.gallery_explorer
}

/** One illustration, read from the app itself at the size it is shown. Give it [GALLERY_ART_RATIO]. */
@Composable
fun GalleryArt(picture: GalleryPicture, modifier: Modifier = Modifier) {
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    AsyncImage(
        model = picture.drawable(dark),
        contentDescription = null,
        contentScale = ContentScale.Fit,
        modifier = modifier,
    )
}
