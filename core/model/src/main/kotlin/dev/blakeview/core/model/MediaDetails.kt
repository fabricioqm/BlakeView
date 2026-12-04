package dev.blakeview.core.model

/** Extra metadata read on demand from the file itself (EXIF for photos, container for videos). */
data class MediaDetails(
    val cameraMake: String? = null,
    val cameraModel: String? = null,
    val aperture: Double? = null,
    val exposureTimeSeconds: Double? = null,
    val iso: Int? = null,
    val focalLengthMm: Double? = null,
    val flashFired: Boolean? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val altitudeMeters: Double? = null,
    val software: String? = null,
    val bitrate: Long? = null,
    val frameRate: Float? = null,
    /** False when GPS data could not be read because the "media location" permission is missing. */
    val locationAccessible: Boolean = true,
) {
    val hasLocation: Boolean get() = latitude != null && longitude != null
    val camera: String?
        get() = when {
            cameraModel.isNullOrBlank() -> cameraMake?.takeIf { it.isNotBlank() }
            cameraMake.isNullOrBlank() || cameraModel.startsWith(cameraMake, ignoreCase = true) -> cameraModel
            else -> "$cameraMake $cameraModel"
        }
}

data class VolumeStats(
    val volumeName: String,
    val label: String,
    val isPrimary: Boolean,
    val isRemovable: Boolean,
    val totalBytes: Long,
    val freeBytes: Long,
) {
    val usedBytes: Long get() = (totalBytes - freeBytes).coerceAtLeast(0)
}
