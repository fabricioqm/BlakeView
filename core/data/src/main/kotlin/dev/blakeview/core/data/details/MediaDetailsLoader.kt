package dev.blakeview.core.data.details

import android.content.ContentResolver
import android.content.Context
import android.graphics.BitmapFactory
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.MediaStore
import androidx.core.net.toUri
import androidx.exifinterface.media.ExifInterface
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.blakeview.core.data.access.MediaAccess
import dev.blakeview.core.data.di.IoDispatcher
import dev.blakeview.core.model.MediaClassifier
import dev.blakeview.core.model.MediaDetails
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import java.io.InputStream
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Reads EXIF (photos) or container metadata (videos) on demand, from files of the library or sent by
 * another app. Everything stays on the device. A damaged file gives whatever can still be read.
 */
@Singleton
class MediaDetailsLoader @Inject constructor(
    @ApplicationContext private val context: Context,
    @IoDispatcher private val io: CoroutineDispatcher,
) {
    private val resolver: ContentResolver get() = context.contentResolver

    suspend fun load(uri: String, isVideo: Boolean): MediaDetails = withContext(io) {
        val source = uri.toUri()
        val inside = if (isVideo) video(source) else image(source)
        inside.copy(sourceApp = attempt { sourceApp(source) }, size = attempt { sizeOf(source) })
    }

    // region Photos

    private fun image(uri: Uri): MediaDetails {
        val canLocate = !isMediaStore(uri) || MediaAccess.hasMediaLocation(context)
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        attempt { resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) } }
        val exif = attempt { openOriginal(uri)?.use { ExifInterface(it) } }
        val details = MediaDetails(
            readable = exif != null || bounds.outWidth > 0,
            width = bounds.outWidth.takeIf { it > 0 },
            height = bounds.outHeight.takeIf { it > 0 },
            contentType = bounds.outMimeType,
            colorSpace = bounds.outColorSpace?.name,
            locationAccessible = canLocate,
        )
        return if (exif == null) details else details.with(exif)
    }

    private fun MediaDetails.with(exif: ExifInterface): MediaDetails {
        val latLong = exif.latLong
        return copy(
            rotationDegrees = exif.rotationDegrees,
            capturedAt = exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL)?.let(::exifDate),
            cameraMake = exif.text(ExifInterface.TAG_MAKE),
            cameraModel = exif.text(ExifInterface.TAG_MODEL),
            lens = exif.text(ExifInterface.TAG_LENS_MODEL),
            aperture = exif.positive(ExifInterface.TAG_F_NUMBER),
            exposureTimeSeconds = exif.positive(ExifInterface.TAG_EXPOSURE_TIME),
            exposureBias = exif.getAttributeDouble(ExifInterface.TAG_EXPOSURE_BIAS_VALUE, 0.0).takeIf { it != 0.0 },
            iso = exif.getAttributeInt(ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY, 0).takeIf { it > 0 },
            focalLengthMm = exif.positive(ExifInterface.TAG_FOCAL_LENGTH),
            focalLength35mm = exif.getAttributeInt(ExifInterface.TAG_FOCAL_LENGTH_IN_35MM_FILM, 0).takeIf { it > 0 },
            flashFired = exif.getAttribute(ExifInterface.TAG_FLASH)?.toIntOrNull()?.let { it and 1 == 1 },
            whiteBalanceAuto = exif.getAttribute(ExifInterface.TAG_WHITE_BALANCE)?.toIntOrNull()?.let { it == 0 },
            software = exif.text(ExifInterface.TAG_SOFTWARE),
            latitude = latLong?.getOrNull(0),
            longitude = latLong?.getOrNull(1),
            altitudeMeters = exif.getAltitude(Double.NaN).takeIf { !it.isNaN() && latLong != null },
        )
    }

    /** Without ACCESS_MEDIA_LOCATION Android strips GPS tags from the stream it returns. */
    private fun openOriginal(uri: Uri): InputStream? {
        val original = if (isMediaStore(uri) && MediaAccess.hasMediaLocation(context)) {
            attempt { resolver.openInputStream(MediaStore.setRequireOriginal(uri)) }
        } else {
            null
        }
        return original ?: resolver.openInputStream(uri)
    }

    /** Some cameras pad their texts with null characters. */
    private fun ExifInterface.text(tag: String): String? = getAttribute(tag)?.trim(' ', '\u0000')?.ifEmpty { null }
    private fun ExifInterface.positive(tag: String): Double? = getAttributeDouble(tag, 0.0).takeIf { it > 0 }

    // endregion
    // region Videos

    /** The two readers are independent: some files are understood by only one of them. */
    private fun video(uri: Uri): MediaDetails {
        val container = attempt { container(uri) } ?: MediaDetails()
        val details = attempt { container.withTracks(uri) } ?: container
        return details.copy(readable = details.videoCodec != null || details.width != null || details.durationMs != null)
    }

    private fun container(uri: Uri): MediaDetails {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            fun value(key: Int): String? = retriever.extractMetadata(key)
            val (lat, lon) = parseIso6709(value(MediaMetadataRetriever.METADATA_KEY_LOCATION))
            val frames = value(MediaMetadataRetriever.METADATA_KEY_VIDEO_FRAME_COUNT)?.toLongOrNull()
            val duration = value(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()?.takeIf { it > 0 }
            return MediaDetails(
                width = value(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull(),
                height = value(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull(),
                rotationDegrees = value(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0,
                durationMs = duration,
                capturedAt = value(MediaMetadataRetriever.METADATA_KEY_DATE)?.let(::containerDate),
                contentType = value(MediaMetadataRetriever.METADATA_KEY_MIMETYPE),
                bitrate = value(MediaMetadataRetriever.METADATA_KEY_BITRATE)?.toLongOrNull()?.takeIf { it > 0 },
                frameRate = if (frames != null && frames > 0 && duration != null) frames * 1000f / duration else null,
                latitude = lat,
                longitude = lon,
                locationAccessible = !isMediaStore(uri) || MediaAccess.hasMediaLocation(context),
            )
        } finally {
            retriever.release()
        }
    }

    private fun MediaDetails.withTracks(uri: Uri): MediaDetails {
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(context, uri, null)
            val tracks = List(extractor.trackCount) { extractor.getTrackFormat(it) }
            val video = tracks.firstOrNull { it.mime.startsWith("video/") }
            val audio = tracks.firstOrNull { it.mime.startsWith("audio/") }
            return copy(
                width = width ?: video?.int(MediaFormat.KEY_WIDTH),
                height = height ?: video?.int(MediaFormat.KEY_HEIGHT),
                videoCodec = video?.mime,
                frameRate = frameRate ?: video?.int(MediaFormat.KEY_FRAME_RATE)?.toFloat(),
                hdr = video?.let(::hdrOf),
                audio = audio?.let {
                    MediaDetails.AudioTrack(
                        codec = it.mime,
                        channels = it.int(MediaFormat.KEY_CHANNEL_COUNT),
                        sampleRate = it.int(MediaFormat.KEY_SAMPLE_RATE),
                        bitrate = it.int(MediaFormat.KEY_BIT_RATE)?.toLong(),
                    )
                },
            )
        } finally {
            extractor.release()
        }
    }

    private fun hdrOf(video: MediaFormat): String? = when {
        video.mime == MediaFormat.MIMETYPE_VIDEO_DOLBY_VISION -> "Dolby Vision"
        video.int(MediaFormat.KEY_COLOR_TRANSFER) == MediaFormat.COLOR_TRANSFER_HLG -> "HDR (HLG)"
        video.int(MediaFormat.KEY_COLOR_TRANSFER) == MediaFormat.COLOR_TRANSFER_ST2084 -> "HDR10 (PQ)"
        else -> null
    }

    private val MediaFormat.mime: String get() = getString(MediaFormat.KEY_MIME).orEmpty()

    /** Some extractors store numbers with another type, which makes the getter throw. */
    private fun MediaFormat.int(key: String): Int? =
        if (containsKey(key)) attempt { getNumber(key)?.toInt() }?.takeIf { it > 0 } else null

    /** Parses "+40.4168-003.7038/" style ISO 6709 strings used by MP4 files. */
    private fun parseIso6709(value: String?): Pair<Double?, Double?> {
        if (value.isNullOrBlank()) return null to null
        val match = Regex("([+-]\\d+(?:\\.\\d+)?)([+-]\\d+(?:\\.\\d+)?)").find(value) ?: return null to null
        return match.groupValues[1].toDoubleOrNull() to match.groupValues[2].toDoubleOrNull()
    }

    // endregion
    // region The file

    /** For the library, who saved it; for a file sent by another app, that app. Android may not tell. */
    private fun sourceApp(uri: Uri): String? {
        if (uri.scheme != ContentResolver.SCHEME_CONTENT) return null
        val packageName = if (isMediaStore(uri)) {
            val column = MediaStore.MediaColumns.OWNER_PACKAGE_NAME
            resolver.query(uri, arrayOf(column), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null }
        } else {
            context.packageManager.resolveContentProvider(uri.authority.orEmpty(), 0)?.packageName ?: uri.authority
        } ?: return null
        val pm = context.packageManager
        // Android hides most apps from this one, on purpose: then the known ones are named by their package.
        return attempt { pm.getApplicationInfo(packageName, 0).loadLabel(pm).toString() }
            ?: MediaClassifier.originApp(packageName, "")
            ?: packageName
    }

    private fun sizeOf(uri: Uri): Long? =
        resolver.openFileDescriptor(uri, "r")?.use { it.statSize }?.takeIf { it > 0 }

    private fun isMediaStore(uri: Uri) = uri.authority == MediaStore.AUTHORITY

    // endregion

    private fun exifDate(text: String): LocalDateTime? =
        attempt { LocalDateTime.parse(text.trim(), EXIF_DATE) }

    /** Containers use UTC. Cameras that do not set it leave the start of their calendar (1904 or 1970). */
    private fun containerDate(text: String): LocalDateTime? = attempt {
        LocalDateTime.parse(text.take(CONTAINER_DATE_LENGTH), CONTAINER_DATE)
            .atOffset(ZoneOffset.UTC).atZoneSameInstant(ZoneId.systemDefault()).toLocalDateTime()
    }?.takeIf { it.year > 1970 }

    /** Damaged files make Android's readers throw almost anything: each piece fails on its own. */
    private inline fun <T> attempt(block: () -> T): T? = runCatching(block).getOrNull()

    private companion object {
        val EXIF_DATE: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy:MM:dd HH:mm:ss")
        val CONTAINER_DATE: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss")
        const val CONTAINER_DATE_LENGTH = 15
    }
}
