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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.math.abs

/** Which part of the crop frame a drag holds: an edge (one of hx / hy), a corner (both) or the inside. */
private data class CropHandle(val hx: Int, val hy: Int) {
    val isMove: Boolean get() = hx == 0 && hy == 0
}

/**
 * Crop frame drawn over the whole picture: dimmed outside, rule-of-thirds grid, corner handles.
 * Drag a corner or an edge to resize it, or the inside to move it. With a fixed [ratio] (pixels,
 * width / height) only the corners resize. The picture occupies this element minus [inset] on each
 * side; the margin gives the handles on the border a full touch area. A tap (no drag) calls [onTap],
 * which plays or pauses the video, so the crop can be judged while it plays.
 */
@Composable
internal fun CropOverlay(
    crop: CropRect,
    ratio: Float?,
    frameAspect: Float,
    inset: Dp,
    onCropChange: (CropRect) -> Unit,
    onTap: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val accent = MaterialTheme.colorScheme.primary
    val latestCrop by rememberUpdatedState(crop)
    val latestRatio by rememberUpdatedState(ratio)
    val latestAspect by rememberUpdatedState(frameAspect)
    val latestOnChange by rememberUpdatedState(onCropChange)
    val latestOnTap by rememberUpdatedState(onTap)

    Canvas(
        modifier.pointerInput(inset) {
            val insetPx = inset.toPx()
            val touch = 32.dp.toPx()
            val minPx = 56.dp.toPx()
            var handle: CropHandle? = null
            // Updated locally during the drag: the new crop reaches the screen a frame later.
            var working = CropRect.Full
            detectDragGestures(
                onDragStart = { position ->
                    working = latestCrop
                    handle = hitTest(position, working, insetPx, size, touch, locked = latestRatio != null)
                },
                onDragEnd = { handle = null },
                onDragCancel = { handle = null },
                onDrag = { change, drag ->
                    val held = handle ?: return@detectDragGestures
                    change.consume()
                    val frameW = size.width - 2 * insetPx
                    val frameH = size.height - 2 * insetPx
                    val dx = drag.x / frameW
                    val dy = drag.y / frameH
                    working = if (held.isMove) {
                        CropMath.move(working, dx, dy)
                    } else {
                        CropMath.resize(
                            working, held.hx, held.hy, dx, dy, latestRatio, latestAspect,
                            minWidth = (minPx / frameW).coerceAtMost(1f),
                            minHeight = (minPx / frameH).coerceAtMost(1f),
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
        val insetPx = inset.toPx()
        val frameW = size.width - 2 * insetPx
        val frameH = size.height - 2 * insetPx
        val l = insetPx + crop.left * frameW
        val t = insetPx + crop.top * frameH
        val r = insetPx + crop.right * frameW
        val b = insetPx + crop.bottom * frameH

        val shade = Color(0xA6000000)
        drawRect(shade, Offset(insetPx, insetPx), Size(frameW, t - insetPx))
        drawRect(shade, Offset(insetPx, b), Size(frameW, insetPx + frameH - b))
        drawRect(shade, Offset(insetPx, t), Size(l - insetPx, b - t))
        drawRect(shade, Offset(r, t), Size(insetPx + frameW - r, b - t))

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

private fun hitTest(p: Offset, crop: CropRect, inset: Float, size: IntSize, touch: Float, locked: Boolean): CropHandle? {
    val frameW = size.width - 2 * inset
    val frameH = size.height - 2 * inset
    val l = inset + crop.left * frameW
    val t = inset + crop.top * frameH
    val r = inset + crop.right * frameW
    val b = inset + crop.bottom * frameH
    val toL = abs(p.x - l)
    val toR = abs(p.x - r)
    val toT = abs(p.y - t)
    val toB = abs(p.y - b)
    val hx = when {
        toL <= touch && toL <= toR -> -1
        toR <= touch -> 1
        else -> 0
    }
    val hy = when {
        toT <= touch && toT <= toB -> -1
        toB <= touch -> 1
        else -> 0
    }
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
