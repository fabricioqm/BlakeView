package dev.blakeview.feature.viewer.editor

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import kotlin.math.min

/** Which part of the crop frame a drag holds: an edge (one of hx / hy), a corner (both) or the inside. */
private data class CropHandle(val hx: Int, val hy: Int) {
    val isMove: Boolean get() = hx == 0 && hy == 0
}

/**
 * Crop frame drawn over the whole picture: dimmed outside, rule-of-thirds grid, corner handles.
 * Drag a corner or an edge to resize it, or the inside to move it. With a fixed [ratio] (pixels,
 * width / height) only the corners resize. A tap (no drag) calls [onTap], which plays or pauses the
 * video, so the crop can be judged while it plays.
 *
 * It follows the picture when [zoom] enlarges it, with lines and handles of the usual size; the crop
 * is a part of the picture, so enlarging never changes it. Once enlarged, dragging anywhere but the
 * borders moves the view and leaves the crop alone. [pictureSize] and [minPixels] stop the crop from
 * getting too small in pixels.
 */
@Composable
internal fun CropOverlay(
    crop: CropRect,
    ratio: Float?,
    zoom: PreviewZoom,
    geometry: PreviewGeometry,
    pictureSize: PixelSize,
    minPixels: Int,
    onCropChange: (CropRect) -> Unit,
    onTap: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val accent = MaterialTheme.colorScheme.primary
    val latestCrop by rememberUpdatedState(crop)
    val latestRatio by rememberUpdatedState(ratio)
    val latestGeometry by rememberUpdatedState(geometry)
    val latestPicture by rememberUpdatedState(pictureSize)
    val latestOnChange by rememberUpdatedState(onCropChange)
    val latestOnTap by rememberUpdatedState(onTap)

    Canvas(
        modifier.pointerInput(zoom, minPixels) {
            val touch = 32.dp.toPx()
            val minPx = 56.dp.toPx()
            var handle: CropHandle? = null
            // Updated locally during the drag: the new crop reaches the screen a frame later.
            var working = CropRect.Full
            var before = CropRect.Full
            detectDragGestures(
                onDragStart = { position ->
                    working = latestCrop
                    before = latestCrop
                    // Enlarged, a finger inside looks around: only the borders change the crop.
                    handle = hitTest(position, working, zoom.frame(latestGeometry), touch, locked = latestRatio != null)
                        ?.takeUnless { it.isMove && zoom.isZoomed }
                },
                onDragEnd = { handle = null },
                onDragCancel = {
                    // A second finger arrived to enlarge the picture: the crop stays where it was.
                    if (handle != null) latestOnChange(before)
                    handle = null
                },
                onDrag = { change, drag ->
                    change.consume()
                    val held = handle
                    if (held == null) {
                        zoom.transform(latestGeometry, change.position, drag, 1f)
                        return@detectDragGestures
                    }
                    val base = latestGeometry.picture
                    val dx = drag.x / (base.width * zoom.scale)
                    val dy = drag.y / (base.height * zoom.scale)
                    working = if (held.isMove) {
                        CropMath.move(working, dx, dy)
                    } else {
                        CropMath.resize(
                            working, held.hx, held.hy, dx, dy, latestRatio, latestGeometry.aspect,
                            minWidth = CropMath.minSide(minPx, base.width, zoom.scale, latestPicture.width, minPixels),
                            minHeight = CropMath.minSide(minPx, base.height, zoom.scale, latestPicture.height, minPixels),
                        )
                    }
                    latestOnChange(working)
                },
            )
        }
            // Runs before the drag detector; any drag past the touch slop is consumed by it and
            // cancels the tap, so moving the frame never toggles playback.
            .pointerInput(Unit) { detectTapGestures(onTap = { latestOnTap?.invoke() }) },
    ) {
        val frame = zoom.frame(geometry)
        val (l, t, r, b) = crop.on(frame)

        val shade = Color(0xA6000000)
        drawRect(shade, frame.topLeft, Size(frame.width, t - frame.top))
        drawRect(shade, Offset(frame.left, b), Size(frame.width, frame.bottom - b))
        drawRect(shade, Offset(frame.left, t), Size(l - frame.left, b - t))
        drawRect(shade, Offset(r, t), Size(frame.right - r, b - t))

        val line = 1.dp.toPx()
        drawRect(Color.White.copy(alpha = 0.9f), Offset(l, t), Size(r - l, b - t), style = Stroke(line))
        val grid = Color.White.copy(alpha = 0.4f)
        for (i in 1..2) {
            val x = l + (r - l) * i / 3f
            val y = t + (b - t) * i / 3f
            drawLine(grid, Offset(x, t), Offset(x, b), line)
            drawLine(grid, Offset(l, y), Offset(r, y), line)
        }

        val width = 4.dp.toPx()
        val length = 22.dp.toPx().coerceAtMost(minOf(r - l, b - t) / 2)
        val out = width / 2
        listOf(Triple(l, t, 1 to 1), Triple(r, t, -1 to 1), Triple(l, b, 1 to -1), Triple(r, b, -1 to -1)).forEach { (x, y, dir) ->
            val (sx, sy) = dir
            val cx = x - sx * out
            val cy = y - sy * out
            val path = Path().apply {
                moveTo(cx + sx * length, cy)
                lineTo(cx, cy)
                lineTo(cx, cy + sy * length)
            }
            drawPath(path, accent, style = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

/** The crop on screen when the whole picture occupies [frame]. */
private fun CropRect.on(frame: Rect) = Rect(
    left = frame.left + left * frame.width,
    top = frame.top + top * frame.height,
    right = frame.left + right * frame.width,
    bottom = frame.top + bottom * frame.height,
)

private fun hitTest(p: Offset, crop: CropRect, frame: Rect, touch: Float, locked: Boolean): CropHandle? {
    val (l, t, r, b) = crop.on(frame)
    // Inside a small crop the borders leave room in the middle to move it.
    val hx = edge(p.x, l, r, touch, inside = min(touch, (r - l) / 4))
    val hy = edge(p.y, t, b, touch, inside = min(touch, (b - t) / 4))
    val alongX = p.x in (l - touch)..(r + touch)
    val alongY = p.y in (t - touch)..(b + touch)
    return when {
        hx != 0 && hy != 0 -> CropHandle(hx, hy)
        !locked && hx != 0 && alongY -> CropHandle(hx, 0)
        !locked && hy != 0 && alongX -> CropHandle(0, hy)
        p.x in l..r && p.y in t..b -> CropHandle(0, 0)
        else -> null
    }
}

/** -1 or 1 when [p] holds the [start] or the [end] border, up to [outside] or [inside] away from it. */
private fun edge(p: Float, start: Float, end: Float, outside: Float, inside: Float): Int = when {
    p in (start - outside)..(start + inside) -> -1
    p in (end - inside)..(end + outside) -> 1
    else -> 0
}
