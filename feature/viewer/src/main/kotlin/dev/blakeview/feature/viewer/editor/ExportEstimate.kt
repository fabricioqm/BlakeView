package dev.blakeview.feature.viewer.editor

import kotlin.math.min
import kotlin.math.pow

/** How much data the saved copy uses: the bitrate asked of the encoder and the weight it leads to. */
internal object ExportEstimate {

    private const val MIN_BITRATE = 2_000_000
    private const val MAX_BITRATE = 40_000_000

    /** Floor for reduced videos, which may be much smaller than what phones record. */
    private const val MIN_REDUCED_BITRATE = 150_000

    /** The same below [Downscale.SAFE_SHORT_SIDE], where that floor would stop the weight from going down. */
    private const val MIN_TINY_BITRATE = 32_000

    /** The sound is copied as it is; this is about what phones record. */
    private const val AUDIO_BITRATE = 128_000

    /**
     * Small pictures need more bits per pixel to look as sharp: for the same quality, the bitrate
     * goes down with the area to the power of 0.75 (half the width and height: about a third).
     */
    private const val AREA_POWER = 0.75

    /**
     * Null when only the sound is removed: the picture is then copied untouched, with no loss.
     * Otherwise the picture is re-encoded, which also makes cuts exact to the frame (a copied
     * stream can only start on a key frame, often a second or more away). The bitrate keeps
     * roughly the original quality, in proportion to the part of the picture that is kept, and
     * goes down with the resolution when it is reduced.
     */
    fun videoBitrate(info: VideoInfo, edit: VideoEdit): Int? {
        if (!edit.isTrimmed(info.durationMs) && !edit.hasPictureChanges && !edit.isReduced) return null
        val source = info.bitrate?.takeIf { it > 0 } ?: estimatedBitrate(info)
        val kept = (edit.crop.width * edit.crop.height).coerceIn(0.05f, 1f)
        val fullSize = (source * kept).toInt().coerceIn(MIN_BITRATE.coerceAtMost(source), source)
        if (!edit.isReduced) return fullSize
        val picture = edit.croppedSize(info.width, info.height)
        val scale = Downscale.allowed(picture, edit.scale)
        val floor = if (Downscale.isRisky(picture, edit.scale)) MIN_TINY_BITRATE else MIN_REDUCED_BITRATE
        return (fullSize * (scale * scale).pow(AREA_POWER)).toInt().coerceIn(floor.coerceAtMost(fullSize), fullSize)
    }

    /** Approximate weight of the copy, or null when the picture is not re-encoded. */
    fun bytes(info: VideoInfo, edit: VideoEdit, originalBytes: Long): Long? {
        val video = videoBitrate(info, edit) ?: return null
        val audio = if (info.hasAudio && !edit.removeAudio) AUDIO_BITRATE else 0
        val estimate = (video + audio) / 8.0 * edit.trimmedDurationMs / 1000
        if (originalBytes <= 0 || info.durationMs <= 0) return estimate.toLong()
        return min(estimate, originalBytes.toDouble() * edit.trimmedDurationMs / info.durationMs).toLong()
    }

    /** Bits per second of a whole file, for the ones that do not say it; null if it cannot be known. */
    fun averageBitrate(bytes: Long, durationMs: Long): Int? =
        if (bytes > 0 && durationMs > 0) (bytes * 8000.0 / durationMs).toInt().takeIf { it > 0 } else null

    /** About what phones record at, when nothing else is known: 0.12 bits per pixel and frame. */
    private fun estimatedBitrate(info: VideoInfo): Int {
        val fps = 1000.0 / info.frameMs
        return (info.width.toLong() * info.height * fps * 0.12).toLong().coerceIn(MIN_BITRATE.toLong(), MAX_BITRATE.toLong()).toInt()
    }
}
