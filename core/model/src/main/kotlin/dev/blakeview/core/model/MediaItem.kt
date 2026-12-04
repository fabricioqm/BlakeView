package dev.blakeview.core.model

enum class MediaType { IMAGE, VIDEO }

/** Where a file comes from, deduced from its folder. */
enum class MediaCategory { CAMERA, SCREENSHOT, SCREEN_RECORDING, DOWNLOAD, MESSAGING, OTHER }

/**
 * A photo or video indexed from Android's MediaStore.
 *
 * All dates are epoch milliseconds. [dateTakenMs] is the "effective" date used for the timeline:
 * the capture date when known, otherwise the file's modification date.
 */
data class MediaItem(
    val id: Long,
    val uri: String,
    val displayName: String,
    val relativePath: String,
    val volumeName: String,
    val bucketId: Long,
    val bucketName: String,
    val mimeType: String,
    val type: MediaType,
    val category: MediaCategory,
    val size: Long,
    val width: Int,
    val height: Int,
    val orientation: Int,
    val durationMs: Long,
    val dateTakenMs: Long,
    val dateAddedMs: Long,
    val dateModifiedMs: Long,
    val isFavorite: Boolean,
    val isTrashed: Boolean,
    val dateExpiresMs: Long?,
) {
    val isVideo: Boolean get() = type == MediaType.VIDEO
    val isGif: Boolean get() = mimeType.equals("image/gif", ignoreCase = true)
    val extension: String get() = displayName.substringAfterLast('.', "").lowercase()
    val nameWithoutExtension: String
        get() = if ('.' in displayName) displayName.substringBeforeLast('.') else displayName

    /** Human readable location, e.g. "DCIM/Camera/IMG_0001.jpg". */
    val path: String get() = relativePath + displayName

    /** Width/height as displayed (90°/270° rotated images swap them). */
    val displayWidth: Int get() = if (orientation == 90 || orientation == 270) height else width
    val displayHeight: Int get() = if (orientation == 90 || orientation == 270) width else height

    val thumb: MediaThumb get() = MediaThumb(id, uri, isVideo, dateModifiedMs + size)
}

/** Minimal data needed to load a thumbnail; [version] invalidates caches when the file changes. */
data class MediaThumb(
    val id: Long,
    val uri: String,
    val isVideo: Boolean,
    val version: Long,
)
