package dev.blakeview.core.ui.info

import android.content.Context
import dev.blakeview.core.model.CodecNames
import dev.blakeview.core.model.Folder
import dev.blakeview.core.model.MediaCategory
import dev.blakeview.core.model.MediaDetails
import dev.blakeview.core.model.MediaInfo
import dev.blakeview.core.ui.R
import dev.blakeview.core.ui.format.Formats
import java.text.NumberFormat
import java.time.ZoneId
import java.util.Locale
import kotlin.math.roundToInt

/** A titled group of the information panel. [note] explains why there is nothing (or little) to show. */
internal data class InfoSection(
    val title: String,
    val rows: List<Pair<String, String>>,
    val note: String? = null,
    /** Coordinates, to offer copying them. */
    val copyable: String? = null,
)

/** Everything to show about a file. [details] is null while it is being read: only what is known goes out. */
internal fun infoSections(context: Context, info: MediaInfo, details: MediaDetails?): List<InfoSection> =
    InfoText(context, info, details).sections()

private class InfoText(private val context: Context, private val info: MediaInfo, private val details: MediaDetails?) {

    private fun text(id: Int, vararg args: Any): String = context.getString(id, *args)

    /** Rows with a value; the others are left out. */
    private fun rows(vararg rows: Pair<Int, String?>): List<Pair<String, String>> =
        rows.mapNotNull { (label, value) -> if (value.isNullOrBlank()) null else text(label) to value }

    fun sections(): List<InfoSection> = listOfNotNull(
        file(),
        dates(),
        if (info.isVideo) video() else photo(),
        if (info.isVideo) sound() else camera(),
        location(),
    ).filter { it.rows.isNotEmpty() || it.note != null }

    private fun file(): InfoSection {
        val source = details?.sourceApp
        val origin = origin()
        return InfoSection(
            text(R.string.info_section_file),
            rows(
                R.string.info_size to (info.size ?: details?.size)?.let {
                    text(R.string.info_size_exact, Formats.size(context, it), NumberFormat.getIntegerInstance().format(it))
                },
                R.string.info_origin to (origin ?: source ?: if (details != null) text(R.string.info_origin_unknown) else null),
                (if (info.folder == null) R.string.info_opened_from else R.string.info_saved_by) to
                    source?.takeIf { origin != null && it != origin },
                R.string.info_type to listOf(info.extension, info.mimeType).filter { it.isNotEmpty() }.joinToString("  ·  "),
                R.string.info_real_type to details?.contentType?.takeIf { !info.isVideo && normal(it) != normal(info.mimeType) },
                R.string.info_folder to info.folder?.trimEnd('/')?.ifEmpty { "/" },
                R.string.info_storage to info.volumeName?.let {
                    text(if (it == Folder.PRIMARY_VOLUME) R.string.info_internal_storage else R.string.info_sd_card)
                },
                R.string.info_software to details?.software,
            ),
            note = when {
                details == null -> text(R.string.info_reading)
                !details.readable -> text(R.string.info_unreadable)
                else -> null
            },
        )
    }

    private fun origin(): String? = when (val app = info.originApp) {
        null -> when (info.category) {
            MediaCategory.CAMERA -> R.string.info_origin_camera
            MediaCategory.SCREENSHOT -> R.string.info_origin_screenshot
            MediaCategory.SCREEN_RECORDING -> R.string.info_origin_recording
            MediaCategory.DOWNLOAD -> R.string.info_origin_download
            MediaCategory.MESSAGING, MediaCategory.OTHER -> null
        }?.let { text(it) }
        "BlakeView" -> text(R.string.info_origin_editor)
        else -> app
    }

    /** Two names of the same type are not a mismatch. */
    private fun normal(mimeType: String) = when (val type = mimeType.lowercase()) {
        "image/jpg" -> "image/jpeg"
        "image/heic" -> "image/heif"
        else -> type
    }

    private fun dates(): InfoSection {
        val captured = details?.capturedAt?.atZone(ZoneId.systemDefault())?.toInstant()?.toEpochMilli()
        return InfoSection(
            text(R.string.info_section_dates),
            rows(
                R.string.info_date_captured to captured?.let(Formats::dateTime),
                R.string.info_date to info.dateMs?.takeIf { details != null && captured == null }?.let(Formats::dateTime),
                R.string.info_date_modified to info.modifiedMs?.let(Formats::dateTime),
                R.string.info_date_added to info.addedMs?.let(Formats::dateTime),
            ),
        )
    }

    private fun resolution(): String? {
        val turned = details?.rotationDegrees == 90 || details?.rotationDegrees == 270
        val inside = listOf(details?.width ?: 0, details?.height ?: 0).let { if (turned) it.reversed() else it }
        val (width, height) = if (info.width > 0 && info.height > 0) listOf(info.width, info.height) else inside
        val size = Formats.resolution(width, height) ?: return null
        return if (info.isVideo) size else size + "  ·  " + Formats.megapixels(width, height)
    }

    private fun rotation(): String? = details?.rotationDegrees?.takeIf { it != 0 }?.let { "$it°" }

    private fun photo() = InfoSection(
        text(R.string.info_section_photo),
        rows(
            R.string.info_resolution to resolution(),
            R.string.info_rotation to rotation(),
            R.string.info_color to details?.colorSpace,
        ),
    )

    private fun video() = InfoSection(
        text(R.string.info_section_video),
        rows(
            R.string.info_resolution to resolution(),
            R.string.info_duration to (info.durationMs.takeIf { it > 0 } ?: details?.durationMs)?.let(Formats::duration),
            R.string.info_codec to details?.videoCodec?.let(CodecNames::of),
            R.string.info_frame_rate to details?.frameRate?.let { decimal(it.toDouble(), 2) + " fps" },
            R.string.info_bitrate to details?.bitrate?.let(::bitrate),
            R.string.info_color to details?.hdr,
            R.string.info_rotation to rotation(),
        ),
    )

    private fun sound(): InfoSection? {
        val inside = details ?: return null
        val audio = inside.audio
        return InfoSection(
            text(R.string.info_section_sound),
            rows(
                R.string.info_codec to audio?.codec?.let(CodecNames::of),
                R.string.info_channels to audio?.channels?.let {
                    when (it) {
                        1 -> text(R.string.info_mono)
                        2 -> text(R.string.info_stereo)
                        else -> it.toString()
                    }
                },
                R.string.info_sample_rate to audio?.sampleRate?.let { decimal(it / 1000.0, 1) + " kHz" },
                R.string.info_bitrate to audio?.bitrate?.let(::bitrate),
            ),
            // Only if the video track was read: otherwise the sound is unknown, not missing.
            note = if (audio == null && inside.videoCodec != null) text(R.string.info_no_sound) else null,
        )
    }

    private fun camera(): InfoSection? {
        val inside = details ?: return null
        if (!inside.readable) return null
        return InfoSection(
            text(R.string.info_section_camera),
            if (!inside.hasCameraData) emptyList() else rows(
                R.string.info_camera to inside.camera,
                R.string.info_lens to inside.lens,
                R.string.info_aperture to inside.aperture?.let { "ƒ/" + "%.1f".format(Locale.US, it) },
                R.string.info_exposure to inside.exposureTimeSeconds?.let(::exposure),
                R.string.info_iso to inside.iso?.toString(),
                R.string.info_focal to inside.focalLengthMm?.let { focal ->
                    val real = decimal(focal, 1) + " mm"
                    inside.focalLength35mm?.let { text(R.string.info_focal_35mm, real, it) } ?: real
                },
                R.string.info_exposure_bias to inside.exposureBias?.let { (if (it > 0) "+" else "") + decimal(it, 1) + " EV" },
                R.string.info_white_balance to inside.whiteBalanceAuto?.let {
                    text(if (it) R.string.info_automatic else R.string.info_manual)
                },
                R.string.info_flash to inside.flashFired?.let { text(if (it) R.string.info_flash_on else R.string.info_flash_off) },
            ),
            note = if (inside.hasCameraData) null else text(R.string.info_no_camera),
        )
    }

    private fun location(): InfoSection? {
        val inside = details ?: return null
        if (!inside.readable) return null
        val coordinates = if (inside.hasLocation) "%.6f, %.6f".format(Locale.US, inside.latitude, inside.longitude) else null
        return InfoSection(
            text(R.string.info_section_location),
            rows(
                R.string.info_coordinates to coordinates,
                R.string.info_altitude to inside.altitudeMeters?.let { "${it.roundToInt()} m" },
            ),
            note = when {
                coordinates != null -> null
                !inside.locationAccessible -> text(R.string.info_location_permission)
                else -> text(R.string.info_no_location)
            },
            copyable = coordinates,
        )
    }

    private fun exposure(seconds: Double): String =
        if (seconds >= 1) decimal(seconds, 1) + " s" else "1/${(1 / seconds).roundToInt()} s"

    private fun bitrate(bitsPerSecond: Long): String =
        if (bitsPerSecond >= 1_000_000) decimal(bitsPerSecond / 1_000_000.0, 1) + " Mbps" else "${bitsPerSecond / 1000} kbps"

    /** At most [digits] decimals: "30", "29,97". */
    private fun decimal(value: Double, digits: Int): String =
        NumberFormat.getNumberInstance().apply { maximumFractionDigits = digits }.format(value)
}
