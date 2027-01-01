package dev.blakeview.feature.viewer.editor.photo

import android.graphics.Bitmap
import android.graphics.Matrix
import android.graphics.RectF
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.withClip
import dev.blakeview.feature.viewer.editor.CropOverlay
import dev.blakeview.feature.viewer.editor.CropRect
import dev.blakeview.feature.viewer.editor.Framing
import dev.blakeview.feature.viewer.editor.PixelSize
import dev.blakeview.feature.viewer.editor.PreviewGeometry
import dev.blakeview.feature.viewer.editor.PreviewZoom
import dev.blakeview.feature.viewer.editor.ZoomBadge
import dev.blakeview.feature.viewer.editor.zoomGestures

/** What the next stroke will be like; [width] is its thickness on screen. */
internal data class Ink(val pen: Pen, val color: Int, val width: Dp)

private const val MIN_CROP_PIXELS = 16

/**
 * The photo as it will be saved. In the crop tool the whole (turned / flipped) photo is shown with
 * the crop frame over it; in the others, only the part that is kept. Two fingers enlarge it in every
 * tool; one finger crops, draws or moves it, depending on the tool.
 */
@Composable
internal fun PhotoPreview(
    photo: Bitmap,
    fullSize: PixelSize,
    edit: PhotoEdit,
    cropping: Boolean,
    cropRatio: Float?,
    /** Null when the current tool does not draw. */
    ink: Ink?,
    onCropChange: (CropRect) -> Unit,
    onStroke: (InkStroke) -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val framing = if (cropping) edit.framing.copy(crop = CropRect.Full) else edit.framing
    val size = PixelSize(photo.width, photo.height)
    val shown = PhotoRenderer.framedSize(size, framing)
    val zoom = remember(cropping, framing.quarterTurns, framing.mirrored) { PreviewZoom() }
    var unfinished by remember { mutableStateOf<InkStroke?>(null) }

    BoxWithConstraints(modifier.fillMaxSize().clipToBounds()) {
        val geometry = PreviewGeometry(
            viewport = Size(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat()),
            aspect = shown.width.toFloat() / shown.height,
            margin = with(density) { (if (cropping) 20.dp else 0.dp).toPx() },
        )
        Box(Modifier.fillMaxSize().zoomGestures(zoom, geometry, panWithOneFinger = !cropping && ink == null)) {
            val drawing = if (ink == null) {
                Modifier
            } else {
                Modifier.inkGestures(ink, size, framing, zoom, geometry, onProgress = { unfinished = it }, onStroke = onStroke)
            }
            Canvas(Modifier.fillMaxSize().testTag(PHOTO_TAG).then(drawing)) {
                val frame = zoom.frame(geometry)
                drawIntoCanvas { canvas ->
                    canvas.nativeCanvas.withClip(frame.left, frame.top, frame.right, frame.bottom) {
                        PhotoRenderer.draw(this, photo, edit, PhotoRenderer.photoToTarget(size, framing, frame.toRectF()), smooth = true, unfinished)
                    }
                }
            }
            if (cropping) {
                CropOverlay(
                    crop = edit.framing.crop,
                    ratio = cropRatio,
                    zoom = zoom,
                    geometry = geometry,
                    pictureSize = framing.turnedSize(fullSize.width, fullSize.height),
                    minPixels = MIN_CROP_PIXELS,
                    onCropChange = onCropChange,
                    onTap = null,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        ZoomBadge(zoom, Modifier.align(Alignment.TopEnd).padding(8.dp))
    }
}

internal const val PHOTO_TAG = "photo"

private fun Rect.toRectF() = RectF(left, top, right, bottom)

/** One finger draws. A second one (to enlarge the photo) discards the stroke it had begun. */
@Composable
private fun Modifier.inkGestures(
    ink: Ink,
    photo: PixelSize,
    framing: Framing,
    zoom: PreviewZoom,
    geometry: PreviewGeometry,
    onProgress: (InkStroke?) -> Unit,
    onStroke: (InkStroke) -> Unit,
): Modifier {
    val latestInk by rememberUpdatedState(ink)
    val latestOnProgress by rememberUpdatedState(onProgress)
    val latestOnStroke by rememberUpdatedState(onStroke)
    return pointerInput(photo, framing, zoom, geometry) {
        awaitEachGesture {
            val down = awaitFirstDown()
            down.consume()
            val frame = zoom.frame(geometry)
            val toPhoto = Matrix()
            PhotoRenderer.photoToTarget(photo, framing, frame.toRectF()).invert(toPhoto)
            fun point(position: Offset): InkPoint {
                val p = floatArrayOf(position.x, position.y)
                toPhoto.mapPoints(p)
                return InkPoint(p[0] / photo.width, p[1] / photo.height)
            }
            // The thickness chosen is the one seen: with the photo enlarged, strokes are finer.
            val screenPerPixel = frame.width / PhotoRenderer.framedSize(photo, framing).width
            val style = latestInk
            val width = style.width.toPx() / screenPerPixel / photo.shortSide
            var stroke = InkStroke(style.pen, style.color, width, listOf(point(down.position)))
            latestOnProgress(stroke)
            try {
                while (true) {
                    val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                    if (change.isConsumed) break
                    if (!change.pressed) {
                        change.consume()
                        // A straight line needs two ends; the others can be a dot.
                        if (stroke.pen != Pen.LINE || stroke.points.size > 1) latestOnStroke(stroke)
                        break
                    }
                    if (change.position != change.previousPosition) {
                        val path = change.historical.map { point(it.position) } + point(change.position)
                        val points = if (stroke.pen == Pen.LINE) listOf(stroke.points.first(), path.last()) else stroke.points + path
                        stroke = stroke.copy(points = points)
                        latestOnProgress(stroke)
                    }
                    change.consume()
                }
            } finally {
                latestOnProgress(null)
            }
        }
    }
}
