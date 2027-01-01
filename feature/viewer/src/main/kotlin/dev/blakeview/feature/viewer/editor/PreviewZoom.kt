package dev.blakeview.feature.viewer.editor

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ZoomOutMap
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.center
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.blakeview.feature.viewer.R

/** Where a picture of [aspect] (width / height) goes in the editor's preview when it is not enlarged. */
internal data class PreviewGeometry(val viewport: Size, val aspect: Float, val margin: Float) {
    /** Size of the whole picture: as large as it fits, leaving [margin] free on every side. */
    val picture: Size = run {
        val w = (viewport.width - 2 * margin).coerceAtLeast(1f)
        val h = (viewport.height - 2 * margin).coerceAtLeast(1f)
        if (w / h > aspect) Size(h * aspect, h) else Size(w, w / aspect)
    }
}

/**
 * How much the picture being edited is enlarged on screen, and which part is in view. It is only a
 * way of looking: what has been chosen (crop, cuts, drawing) does not change.
 */
@Stable
internal class PreviewZoom {
    var scale by mutableFloatStateOf(1f)
        private set

    /** From the middle of the preview to the middle of the picture, in pixels. */
    var offset by mutableStateOf(Offset.Zero)
        private set

    val isZoomed: Boolean get() = scale > 1.01f

    /** The whole picture on screen; enlarged, it reaches beyond the preview. */
    fun frame(geometry: PreviewGeometry): Rect {
        val size = geometry.picture * scale
        val topLeft = geometry.viewport.center + offset - size.center
        return Rect(topLeft, size)
    }

    /** Enlarges by [factor] around [centroid] and moves by [pan], without losing sight of the picture. */
    fun transform(geometry: PreviewGeometry, centroid: Offset, pan: Offset, factor: Float) {
        val newScale = (scale * factor).coerceIn(1f, MAX_SCALE)
        val anchor = centroid - geometry.viewport.center
        val moved = anchor + pan - (anchor - offset) * (newScale / scale)
        scale = newScale
        // The margin stays reachable, so the crop handles on the border can always be held.
        val maxX = ((geometry.picture.width * newScale - geometry.viewport.width) / 2 + geometry.margin).coerceAtLeast(0f)
        val maxY = ((geometry.picture.height * newScale - geometry.viewport.height) / 2 + geometry.margin).coerceAtLeast(0f)
        offset = Offset(moved.x.coerceIn(-maxX, maxX), moved.y.coerceIn(-maxY, maxY))
    }

    fun reset() {
        scale = 1f
        offset = Offset.Zero
    }

    companion object {
        const val MAX_SCALE = 8f
    }
}

/**
 * Two fingers enlarge and move the picture. They are taken before anything inside sees them, so a
 * pinch never moves the crop, draws or plays the video; whatever a first finger had begun is
 * cancelled. With [panWithOneFinger] an enlarged picture also moves with a single finger.
 */
internal fun Modifier.zoomGestures(zoom: PreviewZoom, geometry: PreviewGeometry, panWithOneFinger: Boolean): Modifier =
    pointerInput(zoom, geometry, panWithOneFinger) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            var pinching = false
            var panning = false
            var travelled = Offset.Zero
            do {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val fingers = event.changes.count { it.pressed }
                if (fingers >= 2) pinching = true
                if (pinching) {
                    if (fingers >= 2) {
                        val centroid = event.calculateCentroid(useCurrent = false)
                        if (centroid != Offset.Unspecified) {
                            zoom.transform(geometry, centroid, event.calculatePan(), event.calculateZoom())
                        }
                    }
                    // Until every finger is up: the one that stays must not start anything.
                    event.changes.forEach { it.consume() }
                } else if (panWithOneFinger && zoom.isZoomed) {
                    val change = event.changes.first()
                    travelled += change.positionChange()
                    if (travelled.getDistance() > viewConfiguration.touchSlop) panning = true
                    if (panning) {
                        zoom.transform(geometry, change.position, change.positionChange(), 1f)
                        change.consume()
                    }
                }
            } while (event.changes.any { it.pressed })
        }
    }

/** "2,4×", only while enlarged; touching it shows the whole picture again. */
@Composable
internal fun ZoomBadge(zoom: PreviewZoom, modifier: Modifier = Modifier) {
    if (!zoom.isZoomed) return
    Surface(
        onClick = zoom::reset,
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.92f),
        contentColor = Color.White,
        modifier = modifier,
    ) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.ZoomOutMap, contentDescription = stringResource(R.string.editor_zoom_reset), modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(8.dp))
            Text("%.1f×".format(zoom.scale), style = MaterialTheme.typography.labelLarge)
        }
    }
}
