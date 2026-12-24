package dev.blakeview.feature.viewer.editor

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import java.text.DecimalFormatSymbols
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

/** What a drag on the [TrimBar] moves. */
internal enum class TrimTarget { START, END, PLAYHEAD }

/** Callbacks shared by every panel that shows a [TrimBar]. */
internal class TrimControls(
    val onDragStart: (TrimTarget) -> Unit,
    val onStartChange: (Long) -> Unit,
    val onEndChange: (Long) -> Unit,
    val onSeek: (Long) -> Unit,
    val onDragEnd: (TrimTarget) -> Unit,
    /** The bar was enlarged under the finger: from here on the drag is precise. */
    val onPrecise: () -> Unit,
    /** Piece of the video enlarged now, whose frames are needed, or null when it is not enlarged. */
    val onWindow: (TrimWindow?) -> Unit,
    /** Moves the start or the end by whole frames (negative = earlier). */
    val onNudge: (TrimTarget, Int) -> Unit,
    /** Sets the start or the end to an exact time typed by the user. */
    val onSet: (TrimTarget, Long) -> Unit,
    /** Sets the start or the end where the video is right now, without stopping it. */
    val onMarkHere: (TrimTarget) -> Unit,
)

/** What the finger is doing on a [TrimBar], shared with the [TrimRuler] over it. */
@Stable
internal class TrimBarState {
    /** What is being dragged, or null. */
    var dragging: TrimTarget? by mutableStateOf(null)

    /** The finger rested on a handle and the bar is enlarged around it. */
    var precise: Boolean by mutableStateOf(false)

    /** The piece of the video on the bar; null is the whole video. */
    var window: TrimWindow? by mutableStateOf(null)

    /** Where the finger holds the handle: 0 is the left end of the bar and 1 the right one. */
    var finger: Float = 0f

    val draggingHandle: Boolean get() = dragging == TrimTarget.START || dragging == TrimTarget.END
}

/** Frames for the bar: a few over the [whole] video and, enlarged, one every [detailStepMs]. */
internal class TrimFrames(
    val whole: List<ImageBitmap?>,
    val detail: Map<Int, ImageBitmap> = emptyMap(),
    val detailStepMs: Double = 0.0,
)

private val HandleWidth = 16.dp
private val TouchRadius = 28.dp

/** Resting the finger this long on a handle enlarges the bar; moving less than the slop is resting. */
private const val HOLD_MS = 220L
private val HoldSlop = 6.dp

/**
 * Frames of the video with two handles that choose the piece to keep (outside it is dimmed) and a
 * playhead. Dragging a handle moves that end; touching anywhere else moves the playhead.
 *
 * A handle moves quickly over the whole video. When the finger rests on it, the bar enlarges around
 * that point to about two seconds, so the same movement now picks milliseconds; pushing against an
 * end of the bar goes on along the video. Letting go shows the whole video again.
 */
@Composable
internal fun TrimBar(
    state: TrimBarState,
    durationMs: Long,
    startMs: Long,
    endMs: Long,
    positionMs: Long,
    frames: TrimFrames,
    controls: TrimControls,
    description: String,
    modifier: Modifier = Modifier,
) {
    val accent = MaterialTheme.colorScheme.primary
    val haptics = LocalHapticFeedback.current
    val start by rememberUpdatedState(startMs)
    val end by rememberUpdatedState(endMs)
    val duration by rememberUpdatedState(durationMs.coerceAtLeast(1))
    val latestControls by rememberUpdatedState(controls)

    fun move(target: TrimTarget, ms: Long) = when (target) {
        TrimTarget.START -> latestControls.onStartChange(ms)
        TrimTarget.END -> latestControls.onEndChange(ms)
        TrimTarget.PLAYHEAD -> latestControls.onSeek(ms.coerceIn(start, end))
    }

    TrimZoomEffect(state, duration, handleMs = { if (it == TrimTarget.START) start else end }, ::move, latestControls.onWindow)

    Box(modifier.fillMaxWidth().height(64.dp).systemGestureExclusion().semantics { contentDescription = description }) {
        Canvas(
            Modifier
                .fillMaxSize()
                .padding(horizontal = HandleWidth, vertical = 4.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
        ) {
            drawFrames(frames, state.window, duration)
        }
        Canvas(
            Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        state.window = null
                        val hw = HandleWidth.toPx()
                        val width = size.width - 2 * hw
                        fun window() = state.window ?: TrimWindow.whole(duration)

                        val startX = hw + width * window().fractionOf(start)
                        val endX = hw + width * window().fractionOf(end)
                        val toStart = abs(down.position.x - (startX - hw / 2))
                        val toEnd = abs(down.position.x - (endX + hw / 2))
                        val touch = TouchRadius.toPx()
                        val target = when {
                            toStart <= touch && toStart <= toEnd -> TrimTarget.START
                            toEnd <= touch -> TrimTarget.END
                            else -> TrimTarget.PLAYHEAD
                        }
                        // Keeps the handle under the finger instead of jumping to it.
                        val grab = when (target) {
                            TrimTarget.START -> startX - down.position.x
                            TrimTarget.END -> endX - down.position.x
                            TrimTarget.PLAYHEAD -> 0f
                        }
                        fun follow(x: Float) {
                            state.finger = (x + grab - hw) / width
                        }
                        fun drag(x: Float) {
                            follow(x)
                            move(target, window().timeAt(state.finger.coerceIn(0f, 1f)))
                        }
                        down.consume()
                        follow(down.position.x)
                        state.dragging = target
                        latestControls.onDragStart(target)
                        try {
                            if (target == TrimTarget.PLAYHEAD) drag(down.position.x)
                            val slop = HoldSlop.toPx()
                            var restX = down.position.x
                            var restSince = down.uptimeMillis
                            var now = down.uptimeMillis
                            while (true) {
                                val event = if (target == TrimTarget.PLAYHEAD || state.precise) {
                                    awaitPointerEvent()
                                } else {
                                    withTimeoutOrNull((HOLD_MS - (now - restSince)).coerceAtLeast(1)) { awaitPointerEvent() }
                                }
                                if (event == null) {
                                    state.precise = true
                                    latestControls.onPrecise()
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    continue
                                }
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (!change.pressed) break
                                change.consume()
                                now = change.uptimeMillis
                                if (abs(change.position.x - restX) > slop) {
                                    restX = change.position.x
                                    restSince = now
                                }
                                drag(change.position.x)
                            }
                        } finally {
                            state.dragging = null
                            state.precise = false
                            latestControls.onDragEnd(target)
                        }
                    }
                },
        ) {
            val window = state.window ?: TrimWindow.whole(duration)
            val hw = HandleWidth.toPx()
            val width = size.width - 2 * hw
            fun xOf(ms: Long) = hw + width * window.fractionOf(ms).coerceIn(0f, 1f)
            fun shown(ms: Long) = window.fractionOf(ms) in -0.001f..1.001f
            val startX = xOf(startMs)
            val endX = xOf(endMs)
            val inset = 4.dp.toPx()
            val shade = Color(0xB30B0A1A)
            drawRect(shade, Offset(hw, inset), Size(startX - hw, size.height - 2 * inset))
            drawRect(shade, Offset(endX, inset), Size(size.width - hw - endX, size.height - 2 * inset))

            val stroke = 3.dp.toPx()
            drawRect(accent, Offset(startX, 0f), Size(endX - startX, stroke))
            drawRect(accent, Offset(startX, size.height - stroke), Size(endX - startX, stroke))
            if (shown(startMs)) drawHandle(accent, startX - hw)
            if (shown(endMs)) drawHandle(accent, endX)

            if (!state.draggingHandle && positionMs in startMs..endMs && shown(positionMs)) {
                val x = xOf(positionMs)
                val w = 3.dp.toPx()
                drawRoundRect(Color.White, Offset(x - w / 2, 0f), Size(w, size.height), CornerRadius(w / 2))
            }
        }
    }
}

/**
 * Enlarges the bar around the handle being held, moves it along the video while the finger pushes
 * against one of its ends, and brings the whole video back when the finger is lifted.
 */
@Composable
private fun TrimZoomEffect(
    state: TrimBarState,
    durationMs: Long,
    handleMs: (TrimTarget) -> Long,
    move: (TrimTarget, Long) -> Unit,
    onWindow: (TrimWindow?) -> Unit,
) {
    val latestHandleMs by rememberUpdatedState(handleMs)
    val latestMove by rememberUpdatedState(move)
    val latestOnWindow by rememberUpdatedState(onWindow)
    val held = remember { mutableStateOf(TrimTarget.END) }
    LaunchedEffect(state.precise, state.dragging, durationMs) {
        val whole = TrimWindow.whole(durationMs)
        val target = state.dragging
        when {
            target != null && state.precise -> {
                held.value = target
                val span = TrimWindow.zoomSpan(durationMs)
                val grabbedAt = whole.fractionOf(latestHandleMs(target))
                latestOnWindow(TrimWindow.around(latestHandleMs(target), grabbedAt, span, durationMs))
                animate(0f, 1f, animationSpec = tween(ZOOM_ANIMATION_MS)) { progress, _ ->
                    val ms = latestHandleMs(target)
                    val fraction = (state.window ?: whole).fractionOf(ms)
                    state.window = TrimWindow.around(ms, fraction, TrimWindow.spanBetween(whole.spanMs, span, progress), durationMs)
                }
                var last = withFrameNanos { it }
                while (true) {
                    val now = withFrameNanos { it }
                    val seconds = (now - last) / 1e9
                    last = now
                    val speed = edgeSpeed(state.finger, grabbedAt)
                    val window = state.window ?: continue
                    val moved = window.panned(speed * window.spanMs * seconds, durationMs)
                    if (moved != window) {
                        state.window = moved
                        latestOnWindow(moved)
                        latestMove(target, moved.timeAt(state.finger.coerceIn(0f, 1f)))
                    }
                }
            }
            target != null -> state.window = null
            else -> {
                latestOnWindow(null)
                val from = state.window ?: return@LaunchedEffect
                val ms = latestHandleMs(held.value)
                val fromFraction = from.fractionOf(ms).coerceIn(0f, 1f)
                animate(0f, 1f, animationSpec = tween(ZOOM_ANIMATION_MS)) { progress, _ ->
                    state.window = TrimWindow.around(
                        ms,
                        lerp(fromFraction, whole.fractionOf(ms), progress),
                        TrimWindow.spanBetween(from.spanMs, whole.spanMs, progress),
                        durationMs,
                    )
                }
                state.window = null
            }
        }
    }
}

private const val ZOOM_ANIMATION_MS = 220

/**
 * Times over the bar while a handle is dragged: round marks for what the bar shows (the whole video
 * or the enlarged piece) and the exact time of the handle in a bubble that follows it.
 */
@Composable
internal fun TrimRuler(state: TrimBarState, durationMs: Long, startMs: Long, endMs: Long, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val measurer = rememberTextMeasurer()
    val label = MaterialTheme.typography.labelMedium.copy(color = Color.White.copy(alpha = 0.6f), fontFeatureSettings = "tnum")
    val time = MaterialTheme.typography.labelLarge.copy(color = scheme.onPrimary, fontFeatureSettings = "tnum")
    Canvas(modifier.fillMaxWidth()) {
        val target = state.dragging ?: return@Canvas
        val window = state.window ?: TrimWindow.whole(durationMs)
        val hw = HandleWidth.toPx()
        val width = size.width - 2 * hw
        val middle = size.height - 18.dp.toPx()
        fun xOf(ms: Long) = hw + width * window.fractionOf(ms)

        val ms = if (target == TrimTarget.START) startMs else endMs
        val text = measurer.measure(preciseTime(ms), time)
        val padH = 10.dp.toPx()
        val padV = 5.dp.toPx()
        val bubble = Size(text.size.width + 2 * padH, text.size.height + 2 * padV)
        val left = (xOf(ms) - bubble.width / 2).coerceIn(0f, (size.width - bubble.width).coerceAtLeast(0f))
        val gap = 6.dp.toPx()
        val taken = mutableListOf((left - gap)..(left + bubble.width + gap))

        val marks = rulerMarks(window, durationMs, maxLabels = (width / 78.dp.toPx()).toInt().coerceAtLeast(2))
        marks.filter { it.labelled }.forEach { mark ->
            val layout = measurer.measure(rulerLabel(mark.ms), label)
            val at = (xOf(mark.ms) - layout.size.width / 2f).coerceIn(0f, size.width - layout.size.width)
            val right = at + layout.size.width
            if (taken.none { at <= it.endInclusive && right >= it.start }) {
                drawText(layout, topLeft = Offset(at, middle - layout.size.height / 2f))
                taken += (at - gap)..(right + gap)
            }
        }
        marks.filter { !it.labelled }.map { xOf(it.ms) }.forEach { x ->
            if (taken.none { x in it }) drawCircle(Color.White.copy(alpha = 0.35f), 1.5.dp.toPx(), Offset(x, middle))
        }
        val top = middle - bubble.height / 2
        drawRoundRect(scheme.primary, Offset(left, top), bubble, CornerRadius(9.dp.toPx()))
        drawText(text, topLeft = Offset(left + padH, top + padV))
    }
}

/** The frames that fall inside [window] (null = the whole video), the detailed ones on top. */
private fun DrawScope.drawFrames(frames: TrimFrames, window: TrimWindow?, durationMs: Long) {
    val shown = window ?: TrimWindow.whole(durationMs)
    fun xOf(ms: Double) = ((ms - shown.startMs) / shown.spanMs * size.width).toFloat()

    val count = frames.whole.size
    val tile = size.width / count.coerceAtLeast(1)
    frames.whole.forEachIndexed { i, frame ->
        if (frame == null) return@forEachIndexed
        val from = xOf(durationMs.toDouble() * i / count)
        val to = xOf(durationMs.toDouble() * (i + 1) / count)
        // Enlarged, one frame fills a long stretch: it is repeated instead of being blown up.
        var x = from + floor((-from / tile).coerceAtLeast(0f)) * tile
        while (x < minOf(to, size.width) - 0.5f) {
            drawFrame(frame, x, minOf(tile, to - x))
            x += tile
        }
    }
    if (window == null || frames.detailStepMs <= 0) return
    val first = floor(shown.startMs / frames.detailStepMs).toInt()
    val last = floor(shown.endMs / frames.detailStepMs).toInt()
    // While the bar is opening or closing the window holds many more steps than there are frames.
    if (last - first > 3 * TrimWindow.DETAIL_FRAMES) return
    for (i in first..last) {
        val frame = frames.detail[i] ?: continue
        val x = xOf(i * frames.detailStepMs)
        drawFrame(frame, x, xOf((i + 1) * frames.detailStepMs) - x)
    }
}

/** Draws [frame] filling [width] and the whole height, cropped around its center. */
private fun DrawScope.drawFrame(frame: ImageBitmap, left: Float, width: Float) {
    if (width <= 0f) return
    val scale = maxOf(width / frame.width, size.height / frame.height)
    val source = IntSize(
        (width / scale).roundToInt().coerceIn(1, frame.width),
        (size.height / scale).roundToInt().coerceIn(1, frame.height),
    )
    drawImage(
        image = frame,
        srcOffset = IntOffset((frame.width - source.width) / 2, (frame.height - source.height) / 2),
        srcSize = source,
        dstOffset = IntOffset(left.roundToInt(), 0),
        dstSize = IntSize(ceil(width).toInt(), size.height.roundToInt()),
    )
}

private fun DrawScope.drawHandle(color: Color, left: Float) {
    val width = HandleWidth.toPx()
    drawRoundRect(color, Offset(left, 0f), Size(width, size.height), CornerRadius(8.dp.toPx()))
    val grip = Size(3.dp.toPx(), 18.dp.toPx())
    drawRoundRect(
        Color(0xE6110F24),
        Offset(left + (width - grip.width) / 2, (size.height - grip.height) / 2),
        grip,
        CornerRadius(grip.width / 2),
    )
}

/** "1:07,425": minutes, seconds and milliseconds, with the phone's decimal separator. */
internal fun preciseTime(ms: Long): String {
    val total = ms.coerceAtLeast(0)
    val seconds = total / 1000
    val separator = DecimalFormatSymbols.getInstance().decimalSeparator
    return String.format(Locale.ROOT, "%d:%02d%c%03d", seconds / 60, seconds % 60, separator, total % 1000)
}

/** "5,325 s". */
internal fun secondsLabel(ms: Long): String = String.format(Locale.getDefault(), "%.3f s", ms / 1000.0)

/**
 * Milliseconds from what is typed in the minutes, seconds and milliseconds fields (an empty field
 * counts as 0), or null when it is not a time: seconds must be under 60 and milliseconds under 1000.
 */
internal fun parseTime(minutes: String, seconds: String, millis: String): Long? {
    fun part(text: String, limit: Long): Long? =
        if (text.isEmpty()) 0L else text.takeIf { t -> t.all { it in '0'..'9' } }?.toLongOrNull()?.takeIf { it < limit }
    val m = part(minutes, Long.MAX_VALUE / 120_000) ?: return null
    val s = part(seconds, 60) ?: return null
    val ms = part(millis, 1000) ?: return null
    return m * 60_000 + s * 1000 + ms
}
