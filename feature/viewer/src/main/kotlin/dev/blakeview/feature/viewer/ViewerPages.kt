package dev.blakeview.feature.viewer

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.net.toUri
import coil3.request.ImageRequest
import dev.blakeview.core.model.MediaItem
import dev.blakeview.core.model.MediaThumb
import dev.blakeview.core.ui.image.MediaThumbnail
import me.saket.telephoto.zoomable.ZoomLimit
import me.saket.telephoto.zoomable.ZoomSpec
import me.saket.telephoto.zoomable.coil3.ZoomableAsyncImage
import me.saket.telephoto.zoomable.rememberZoomableImageState
import me.saket.telephoto.zoomable.rememberZoomableState

/**
 * Full-resolution photo with pinch / double-tap zoom. Large photos are decoded in tiles
 * (sub-sampling), so a 50 MP photo never needs to fit in memory at full size.
 */
@Composable
internal fun ImagePage(
    item: MediaItem,
    onTap: () -> Unit,
    onZoomChanged: (Boolean) -> Unit,
    onOpenWith: () -> Unit,
) {
    ZoomableImage(
        uri = item.uri,
        thumb = item.thumb,
        contentDescription = item.displayName,
        onTap = onTap,
        onZoomChanged = onZoomChanged,
        onOpenWith = onOpenWith,
    )
}

/**
 * Any image URI (library file or a file sent by another app). [thumb] is shown while the full
 * image loads; files from other apps have none. If the image cannot be decoded, a panel offers
 * to open it in another app.
 */
@Composable
internal fun ZoomableImage(
    uri: String,
    thumb: MediaThumb?,
    contentDescription: String?,
    onTap: () -> Unit,
    onZoomChanged: (Boolean) -> Unit,
    onOpenWith: () -> Unit,
) {
    val context = LocalContext.current
    val zoomState = rememberZoomableState(zoomSpec = ZoomSpec(ZoomLimit(8f)))
    val imageState = rememberZoomableImageState(zoomState)
    var failed by remember(uri) { mutableStateOf(false) }
    val request = remember(uri, thumb?.version) {
        ImageRequest.Builder(context)
            .data(uri.toUri())
            .listener(onError = { _, _ -> failed = true })
            .build()
    }
    LaunchedEffect(zoomState) {
        snapshotFlow { (zoomState.zoomFraction ?: 0f) > 0.01f }.collect(onZoomChanged)
    }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        if (!imageState.isImageDisplayed && thumb != null) {
            MediaThumbnail(
                thumb = thumb,
                sizePx = 512,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
                placeholder = Color.Black,
            )
        }
        ZoomableAsyncImage(
            model = request,
            contentDescription = contentDescription,
            state = imageState,
            contentScale = ContentScale.Fit,
            onClick = { onTap() },
            modifier = Modifier.fillMaxSize(),
        )
        if (failed) {
            MediaErrorPanel(
                title = stringResource(R.string.image_error_title),
                message = stringResource(R.string.image_error_text),
                code = null,
                onOpenWith = onOpenWith,
            )
        }
    }
}
