package dev.blakeview.core.model

import java.time.LocalDateTime

/** Extra metadata read on demand from the file itself (EXIF for photos, container for videos). */
data class MediaDetails(
    /** False when the inside of the file could not be read at all. */
    val readable: Boolean = true,
    /** App that saved the file, or that sent it, as told by Android: its name, or its package. */
    val sourceApp: String? = null,
    val size: Long? = null,
    /** As stored, before applying [rotationDegrees]. */
    val width: Int? = null,
    val height: Int? = null,
    val rotationDegrees: Int = 0,
    val durationMs: Long? = null,
    /** When the camera says it was taken, in the local time of that place. */
    val capturedAt: LocalDateTime? = null,
    /** Real type of the content, which may not match the file extension. */
    val contentType: String? = null,
    val colorSpace: String? = null,
    val lens: String? = null,
    val focalLength35mm: Int? = null,
    val exposureBias: Double? = null,
    val whiteBalanceAuto: Boolean? = null,
    val videoCodec: String? = null,
    val hdr: String? = null,
    val audio: AudioTrack? = null,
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
    /** [codec] is a MIME type. */
    data class AudioTrack(val codec: String, val channels: Int?, val sampleRate: Int?, val bitrate: Long?)

    val hasCameraData: Boolean
        get() = camera != null || lens != null || aperture != null || exposureTimeSeconds != null || iso != null || focalLengthMm != null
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
