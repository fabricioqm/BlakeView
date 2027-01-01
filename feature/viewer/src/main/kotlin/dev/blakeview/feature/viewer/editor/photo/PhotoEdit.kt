package dev.blakeview.feature.viewer.editor.photo

import dev.blakeview.feature.viewer.editor.CropRect
import dev.blakeview.feature.viewer.editor.Framing
import dev.blakeview.feature.viewer.editor.PixelSize
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Every change made to a photo. Nothing touches the original file: saving writes a new copy.
 * The colours are adjusted first, then the strokes are drawn, then the result is framed.
 */
data class PhotoEdit(
    val framing: Framing = Framing(),
    val light: PhotoLight = PhotoLight(),
    val strokes: List<InkStroke> = emptyList(),
) {
    val hasChanges: Boolean get() = !framing.isOriginal || !light.isNeutral || strokes.isNotEmpty()
}

/** Light and colour, each from -100 to 100; 0 leaves the photo as it is. */
data class PhotoLight(
    val brightness: Int = 0,
    val contrast: Int = 0,
    val saturation: Int = 0,
    val warmth: Int = 0,
) {
    val isNeutral: Boolean get() = brightness == 0 && contrast == 0 && saturation == 0 && warmth == 0

    /** As a colour matrix (4 rows of 5; the last column is added, 0..255). */
    fun matrix(): FloatArray {
        // Black stays black: the photo gets lighter or darker like with more or less exposure.
        val gain = 2f.pow(0.8f * brightness / 100)
        val c = if (contrast >= 0) 1 + 0.8f * contrast / 100 else 1 + 0.6f * contrast / 100
        // Contrast spreads the tones around the middle grey.
        val shift = 127.5f * (1 - c)
        val s = 1 + saturation / 100f
        val red = 1 + 0.2f * warmth / 100
        val blue = 1 - 0.2f * warmth / 100

        fun row(own: Int, tint: Float) = FloatArray(5) { column ->
            when (column) {
                3 -> 0f
                4 -> shift
                else -> ((1 - s) * LUMA[column] + if (column == own) s else 0f) * tint * gain * c
            }
        }
        return row(0, red) + row(1, 1f) + row(2, blue) + floatArrayOf(0f, 0f, 0f, 1f, 0f)
    }

    private companion object {
        /** How bright the eye sees red, green and blue. */
        val LUMA = floatArrayOf(0.2126f, 0.7152f, 0.0722f)
    }
}

enum class Pen { PENCIL, LINE, HIGHLIGHTER }

/** A point of the photo, as fractions of its width and height, before turning or cropping it. */
data class InkPoint(val x: Float, val y: Float)

/**
 * A stroke, attached to the photo: it stays on what it marks when the photo is turned or cropped.
 * [width] is a fraction of the photo's short side.
 */
data class InkStroke(val pen: Pen, val color: Int, val width: Float, val points: List<InkPoint>)

/** The pixels of a turned picture of [turned] size that [crop] keeps: whole ones, at least one. */
internal fun cropPixels(crop: CropRect, turned: PixelSize): PixelRect {
    val left = (crop.left * turned.width).roundToInt().coerceIn(0, (turned.width - 1).coerceAtLeast(0))
    val top = (crop.top * turned.height).roundToInt().coerceIn(0, (turned.height - 1).coerceAtLeast(0))
    val right = (crop.right * turned.width).roundToInt().coerceIn(left + 1, turned.width.coerceAtLeast(left + 1))
    val bottom = (crop.bottom * turned.height).roundToInt().coerceIn(top + 1, turned.height.coerceAtLeast(top + 1))
    return PixelRect(left, top, right, bottom)
}

internal data class PixelRect(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val size: PixelSize get() = PixelSize(right - left, bottom - top)
}
