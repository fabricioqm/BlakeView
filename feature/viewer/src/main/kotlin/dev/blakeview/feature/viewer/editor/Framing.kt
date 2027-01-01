package dev.blakeview.feature.viewer.editor

import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Which part of a picture is kept and how it is turned, for videos and photos alike: turn
 * [quarterTurns] × 90° counterclockwise, then flip horizontally if [mirrored], then keep [crop].
 */
data class Framing(val quarterTurns: Int = 0, val mirrored: Boolean = false, val crop: CropRect = CropRect.Full) {

    val isOriginal: Boolean get() = quarterTurns == 0 && !mirrored && crop.isFull

    /**
     * Turns the picture on screen 90° counterclockwise. When it is flipped, the stored rotation goes
     * the other way so that the button always turns what the user sees in the same direction.
     */
    fun rotatedLeft(): Framing = copy(
        quarterTurns = (quarterTurns + if (mirrored) 3 else 1) % 4,
        crop = crop.rotatedLeft(),
    )

    fun toggledMirror(): Framing = copy(mirrored = !mirrored, crop = crop.mirrored())

    /** Size of the whole picture once turned. */
    fun turnedSize(width: Int, height: Int): PixelSize =
        if (quarterTurns % 2 == 0) PixelSize(width, height) else PixelSize(height, width)

    /** Width / height of the whole picture once turned. */
    fun displayAspect(width: Int, height: Int): Float {
        val turned = turnedSize(max(width, 1), max(height, 1))
        return turned.width.toFloat() / turned.height
    }

    /** Size of the part that is kept. */
    fun croppedSize(width: Int, height: Int): PixelSize {
        val turned = turnedSize(width, height)
        if (crop.isFull) return turned
        return PixelSize((turned.width * crop.width).roundToInt(), (turned.height * crop.height).roundToInt())
    }
}
