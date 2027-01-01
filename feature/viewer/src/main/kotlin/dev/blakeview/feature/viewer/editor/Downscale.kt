package dev.blakeview.feature.viewer.editor

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.roundToInt

/** Width and height of a picture in pixels, as it is shown on screen. */
data class PixelSize(val width: Int, val height: Int) {
    val shortSide: Int get() = min(width, height)
    val isKnown: Boolean get() = width > 0 && height > 0
}

/**
 * Makes the saved picture smaller: never larger, and always with the proportion it already has. The
 * edit keeps a single number, [VideoEdit.scale], so the two sides cannot be changed separately, and
 * it still makes sense if the picture is turned or cropped afterwards.
 */
internal object Downscale {

    /** One block of the video formats: there is no picture to encode below this. */
    const val MIN_SHORT_SIDE = 16

    /**
     * Phones are sure to create videos down to this size. Smaller ones are allowed, with a warning:
     * depending on the phone, saving fails or the copy comes out larger than asked.
     */
    const val SAFE_SHORT_SIDE = 144

    /** Smallest scale allowed for a picture of [full] size; 1 when it cannot be reduced. */
    fun minScale(full: PixelSize): Double =
        if (full.isKnown) (MIN_SHORT_SIDE.toDouble() / full.shortSide).coerceAtMost(1.0) else 1.0

    /** The same limit in whole percent, for the slider and for typed percentages. */
    fun minPercent(full: PixelSize): Int = ceil(minScale(full) * 100 - ROUNDING).toInt()

    fun canReduce(full: PixelSize): Boolean = minPercent(full) < 100

    /** Whether reducing [full] to [scale] goes below [SAFE_SHORT_SIDE], so the user must be warned. */
    fun isRisky(full: PixelSize, scale: Double): Boolean =
        full.isKnown && allowed(full, scale) < 1.0 && size(full, scale).shortSide < SAFE_SHORT_SIDE

    /** [scale] in whole percent, as it is shown. */
    fun percent(full: PixelSize, scale: Double): Int = (allowed(full, scale) * 100).roundToInt().coerceAtLeast(minPercent(full))

    /** [scale] within what is allowed for [full] (it can fall outside when the crop changes). */
    fun allowed(full: PixelSize, scale: Double): Double = scale.coerceIn(minScale(full), 1.0)

    /**
     * Size of a picture of [full] size reduced to [scale]. Video sizes must be even, so out of the
     * even sizes around the exact one this is the one closest to the original proportion.
     */
    fun size(full: PixelSize, scale: Double): PixelSize {
        val s = allowed(full, scale)
        if (s >= 1.0) return full
        val width = full.width * s
        val height = full.height * s
        val aspect = full.width.toDouble() / full.height
        val candidates = evenAround(width, full.width).flatMap { w -> evenAround(height, full.height).map { h -> PixelSize(w, h) } }
        return candidates.minWith(
            compareBy({ abs(it.width / (it.height * aspect) - 1) }, { abs(it.width - width) + abs(it.height - height) }),
        )
    }

    fun scaleForPercent(percent: Int): Double = if (percent >= 100) 1.0 else percent / 100.0

    /** Scale that leaves a side of [full] pixels in [pixels] (one less if odd); 1 if it is not smaller. */
    fun scaleForSide(pixels: Int, full: Int): Double = if (pixels >= full) 1.0 else (pixels - pixels % 2) / full.toDouble()

    private fun evenAround(value: Double, limit: Int): List<Int> {
        val nearest = (value / 2).roundToInt() * 2
        if (abs(value - nearest) < ROUNDING) return listOf(nearest)
        val below = floor(value / 2).toInt() * 2
        return listOf(below, below + 2).filter { it in 2..limit }.ifEmpty { listOf(2) }
    }

    private const val ROUNDING = 1e-6
}
