package dev.blakeview.feature.viewer.editor

import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToLong

/**
 * Part of the picture to keep, as fractions (0..1, y grows downwards) of the frame exactly as it is
 * shown on screen, that is, after [VideoEdit.quarterTurns] and [VideoEdit.mirrored] are applied.
 */
data class CropRect(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    val width: Float get() = right - left
    val height: Float get() = bottom - top
    val isFull: Boolean get() = left <= EPS && top <= EPS && right >= 1f - EPS && bottom >= 1f - EPS

    /** The same region after the picture turns 90° counterclockwise. */
    fun rotatedLeft() = CropRect(left = top, top = 1f - right, right = bottom, bottom = 1f - left)

    /** The same region after the picture is flipped horizontally. */
    fun mirrored() = CropRect(left = 1f - right, top = top, right = 1f - left, bottom = bottom)

    /** Media3 `Crop` arguments: normalized device coordinates (-1..1, y grows upwards). */
    fun toNdc(): Ndc = Ndc(left = 2f * left - 1f, right = 2f * right - 1f, bottom = 1f - 2f * bottom, top = 1f - 2f * top)

    data class Ndc(val left: Float, val right: Float, val bottom: Float, val top: Float)

    companion object {
        val Full = CropRect(0f, 0f, 1f, 1f)
        private const val EPS = 0.001f
    }
}

/** Crop proportions offered in the editor. [ratio] is width / height in pixels; null = any. */
enum class CropAspect(val ratio: Float?) {
    FREE(null),
    ORIGINAL(null),
    SQUARE(1f),
    R4_3(4f / 3f),
    R3_4(3f / 4f),
    R16_9(16f / 9f),
    R9_16(9f / 16f),
    ;

    /** The proportion that matches this one once the picture is turned 90°. */
    fun turned(): CropAspect = when (this) {
        R4_3 -> R3_4
        R3_4 -> R4_3
        R16_9 -> R9_16
        R9_16 -> R16_9
        else -> this
    }

    /** Fixed width / height in pixels for a frame of [frameAspect] (width / height), or null when free. */
    fun lockedRatio(frameAspect: Float): Float? = if (this == ORIGINAL) frameAspect else ratio
}

/**
 * Every change made in the editor. Nothing touches the original file: saving writes a new copy.
 *
 * The picture is shown, and exported, as: turn [quarterTurns] × 90° counterclockwise, then flip
 * horizontally if [mirrored], then keep [crop], then reduce what is left to [scale].
 */
data class VideoEdit(
    val trimStartMs: Long,
    val trimEndMs: Long,
    val quarterTurns: Int = 0,
    val mirrored: Boolean = false,
    val crop: CropRect = CropRect.Full,
    val removeAudio: Boolean = false,
    /** How much smaller the saved picture is: 1 = not reduced, 0.5 = half the width and the height. */
    val scale: Double = 1.0,
) {
    val trimmedDurationMs: Long get() = trimEndMs - trimStartMs
    val rotationDegrees: Int get() = quarterTurns * 90
    private val framing: Framing get() = Framing(quarterTurns, mirrored, crop)
    val hasPictureChanges: Boolean get() = !framing.isOriginal
    val isReduced: Boolean get() = scale < 1.0

    fun isTrimmed(durationMs: Long): Boolean = trimStartMs > 0 || trimEndMs < durationMs

    fun hasChanges(durationMs: Long): Boolean = isTrimmed(durationMs) || hasPictureChanges || isReduced || removeAudio

    fun rotatedLeft(): VideoEdit = with(framing.rotatedLeft())

    fun toggledMirror(): VideoEdit = with(framing.toggledMirror())

    private fun with(new: Framing) = copy(quarterTurns = new.quarterTurns, mirrored = new.mirrored, crop = new.crop)

    /**
     * Layer values that show the picture as described above. A graphics layer scales before it
     * rotates, so after an odd number of turns the horizontal flip of the result is a vertical
     * flip of the source. Rotation is negative because a layer turns clockwise.
     */
    fun previewLayer(): PreviewLayer {
        val odd = quarterTurns % 2 == 1
        return PreviewLayer(
            rotationZ = -90f * quarterTurns,
            scaleX = if (mirrored && !odd) -1f else 1f,
            scaleY = if (mirrored && odd) -1f else 1f,
        )
    }

    /** Width / height of the picture on screen, before cropping. */
    fun displayAspect(videoWidth: Int, videoHeight: Int): Float = framing.displayAspect(videoWidth, videoHeight)

    /** Size of the picture that is kept, once turned and cropped and before reducing it. */
    fun croppedSize(videoWidth: Int, videoHeight: Int): PixelSize = framing.croppedSize(videoWidth, videoHeight)

    companion object {
        /** Shortest piece that can be kept. */
        const val MIN_TRIM_MS = 100L

        fun initial(durationMs: Long) = VideoEdit(trimStartMs = 0, trimEndMs = durationMs)
    }
}

data class PreviewLayer(val rotationZ: Float, val scaleX: Float, val scaleY: Float)

/** Moves the start of the kept piece, never closer than [VideoEdit.MIN_TRIM_MS] to its end. */
fun VideoEdit.withTrimStart(ms: Long, durationMs: Long): VideoEdit {
    val gap = min(VideoEdit.MIN_TRIM_MS, durationMs)
    return copy(trimStartMs = ms.coerceIn(0, max(0, trimEndMs - gap)))
}

/** Moves the end of the kept piece, never closer than [VideoEdit.MIN_TRIM_MS] to its start. */
fun VideoEdit.withTrimEnd(ms: Long, durationMs: Long): VideoEdit {
    val gap = min(VideoEdit.MIN_TRIM_MS, durationMs)
    return copy(trimEndMs = ms.coerceIn(min(durationMs, trimStartMs + gap), durationMs))
}

/**
 * Moves a cut point [frames] frames (negative = earlier) of [frameMs] each, landing on a frame
 * boundary rounded down to the millisecond. A start there keeps that frame; an end there drops it,
 * so the last kept frame is the one before, exactly as the export cuts.
 */
fun stepFrames(ms: Long, frames: Int, frameMs: Double): Long {
    val index = (ms / frameMs).roundToLong() + frames
    return floor(index * frameMs).toLong().coerceAtLeast(0)
}

/**
 * Crop geometry for the editor's handles. Coordinates are fractions of the frame; [frameAspect]
 * is its width / height in pixels, needed to keep a fixed proportion in pixels.
 */
object CropMath {

    /** Largest centred region with [ratio] (pixels, width / height); the whole frame when null. */
    fun fit(ratio: Float?, frameAspect: Float): CropRect {
        if (ratio == null) return CropRect.Full
        val r = ratio / frameAspect // the same proportion, in fractions of the frame
        val (w, h) = if (r >= 1f) 1f to 1f / r else r to 1f
        return CropRect((1f - w) / 2f, (1f - h) / 2f, (1f + w) / 2f, (1f + h) / 2f)
    }

    /**
     * Smallest side of the region, as a fraction: [handles] pixels on screen, enough to hold it. With
     * the picture enlarged ([zoom]) it can be finer, down to [minPixels] of the [pixels] it has.
     */
    fun minSide(handles: Float, onScreen: Float, zoom: Float, pixels: Int, minPixels: Int): Float {
        val whole = handles / onScreen
        val finest = if (pixels > 0) min(minPixels.toFloat() / pixels, whole) else whole
        return max(whole / zoom, finest).coerceAtMost(1f)
    }

    /** Moves the whole region, keeping it inside the frame. */
    fun move(rect: CropRect, dx: Float, dy: Float): CropRect {
        val x = dx.coerceIn(-rect.left, 1f - rect.right)
        val y = dy.coerceIn(-rect.top, 1f - rect.bottom)
        return CropRect(rect.left + x, rect.top + y, rect.right + x, rect.bottom + y)
    }

    /**
     * Drags a handle. [hx] is -1 (left edge), 0 or 1 (right edge); [hy] is -1 (top), 0 or 1 (bottom).
     * A corner has both. With a fixed [ratio] only corners resize, around the opposite corner.
     * A region chosen with the picture enlarged can be smaller than the minimum: it can stay as it is.
     */
    fun resize(
        rect: CropRect,
        hx: Int,
        hy: Int,
        dx: Float,
        dy: Float,
        ratio: Float?,
        frameAspect: Float,
        minWidth: Float,
        minHeight: Float,
    ): CropRect {
        val minW = min(minWidth, rect.width)
        val minH = min(minHeight, rect.height)
        if (ratio != null && hx != 0 && hy != 0) return resizeLocked(rect, hx, hy, dx, dy, ratio / frameAspect, minW, minH)
        if (ratio != null) return rect
        var (l, t, r, b) = rect
        if (hx < 0) l = (l + dx).coerceIn(0f, max(0f, r - minW))
        if (hx > 0) r = (r + dx).coerceIn(min(1f, l + minW), 1f)
        if (hy < 0) t = (t + dy).coerceIn(0f, max(0f, b - minH))
        if (hy > 0) b = (b + dy).coerceIn(min(1f, t + minH), 1f)
        return CropRect(l, t, r, b)
    }

    /** [r] is the fixed width / height in fractions of the frame. */
    private fun resizeLocked(
        rect: CropRect,
        hx: Int,
        hy: Int,
        dx: Float,
        dy: Float,
        r: Float,
        minWidth: Float,
        minHeight: Float,
    ): CropRect {
        val anchorX = if (hx < 0) rect.right else rect.left
        val anchorY = if (hy < 0) rect.bottom else rect.top
        val w = abs((if (hx < 0) rect.left else rect.right) + dx - anchorX)
        val h = abs((if (hy < 0) rect.top else rect.bottom) + dy - anchorY)
        val maxW = min(if (hx < 0) anchorX else 1f - anchorX, (if (hy < 0) anchorY else 1f - anchorY) * r)
        val minW = min(max(minWidth, minHeight * r), maxW)
        // Average of both directions: a diagonal drag feels natural whichever way it leans.
        val newW = ((w + h * r) / 2f).coerceIn(minW, maxW)
        val newH = newW / r
        val left = if (hx < 0) anchorX - newW else anchorX
        val top = if (hy < 0) anchorY - newH else anchorY
        return CropRect(left, top, left + newW, top + newH)
    }
}
