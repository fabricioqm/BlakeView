package dev.blakeview.core.data.details

import android.content.Context
import android.media.MediaMetadataRetriever
import android.provider.MediaStore
import androidx.core.net.toUri
import androidx.exifinterface.media.ExifInterface
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.blakeview.core.data.access.MediaAccess
import dev.blakeview.core.data.di.IoDispatcher
import dev.blakeview.core.model.MediaDetails
import dev.blakeview.core.model.MediaItem
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/** Reads EXIF (photos) or container metadata (videos) on demand. Everything stays on the device. */
@Singleton
class MediaDetailsLoader @Inject constructor(
    @ApplicationContext private val context: Context,
    @IoDispatcher private val io: CoroutineDispatcher,
) {
    suspend fun load(item: MediaItem): MediaDetails = withContext(io) {
        runCatching { if (item.isVideo) video(item) else image(item) }.getOrDefault(MediaDetails())
    }

    private fun image(item: MediaItem): MediaDetails {
        val uri = item.uri.toUri()
        val hasLocation = MediaAccess.hasMediaLocation(context)
        // Without ACCESS_MEDIA_LOCATION Android strips GPS tags from the stream it returns.
        val stream = if (hasLocation) {
            runCatching { context.contentResolver.openInputStream(MediaStore.setRequireOriginal(uri)) }.getOrNull()
        } else {
            null
        } ?: context.contentResolver.openInputStream(uri)
        val exif = stream?.use { ExifInterface(it) } ?: return MediaDetails(locationAccessible = hasLocation)
        val latLong = exif.latLong
        return MediaDetails(
            cameraMake = exif.getAttribute(ExifInterface.TAG_MAKE)?.trim(),
            cameraModel = exif.getAttribute(ExifInterface.TAG_MODEL)?.trim(),
            aperture = exif.getAttributeDouble(ExifInterface.TAG_F_NUMBER, 0.0).takeIf { it > 0 },
            exposureTimeSeconds = exif.getAttributeDouble(ExifInterface.TAG_EXPOSURE_TIME, 0.0).takeIf { it > 0 },
            iso = exif.getAttributeInt(ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY, 0).takeIf { it > 0 },
            focalLengthMm = exif.getAttributeDouble(ExifInterface.TAG_FOCAL_LENGTH, 0.0).takeIf { it > 0 },
            flashFired = exif.getAttribute(ExifInterface.TAG_FLASH)?.toIntOrNull()?.let { it and 1 == 1 },
            latitude = latLong?.getOrNull(0),
            longitude = latLong?.getOrNull(1),
            altitudeMeters = exif.getAltitude(Double.NaN).takeIf { !it.isNaN() && latLong != null },
            software = exif.getAttribute(ExifInterface.TAG_SOFTWARE)?.trim(),
            locationAccessible = hasLocation,
        )
    }

    private fun video(item: MediaItem): MediaDetails {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, item.uri.toUri())
            val location = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_LOCATION)
            val (lat, lon) = parseIso6709(location)
            val frames = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_FRAME_COUNT)?.toLongOrNull()
            val captureFps = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_CAPTURE_FRAMERATE)?.toFloatOrNull()
            val fps = captureFps ?: if (frames != null && item.durationMs > 0) frames * 1000f / item.durationMs else null
            MediaDetails(
                bitrate = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)?.toLongOrNull(),
                frameRate = fps,
                latitude = lat,
                longitude = lon,
                locationAccessible = MediaAccess.hasMediaLocation(context),
            )
        } finally {
            retriever.release()
        }
    }

    /** Parses "+40.4168-003.7038/" style ISO 6709 strings used by MP4 files. */
    private fun parseIso6709(value: String?): Pair<Double?, Double?> {
        if (value.isNullOrBlank()) return null to null
        val match = Regex("([+-]\\d+(?:\\.\\d+)?)([+-]\\d+(?:\\.\\d+)?)").find(value) ?: return null to null
        return match.groupValues[1].toDoubleOrNull() to match.groupValues[2].toDoubleOrNull()
    }
}
