package dev.blakeview.core.model

/**
 * What is known about a file without opening it: the same for a file of the library and for one sent
 * by another app, which may not say its dates or its folder. [MediaDetails] adds what is inside.
 */
data class MediaInfo(
    val uri: String,
    val name: String,
    val mimeType: String,
    val isVideo: Boolean,
    val size: Long? = null,
    /** As displayed: already rotated. 0 when unknown. */
    val width: Int = 0,
    val height: Int = 0,
    val durationMs: Long = 0,
    val dateMs: Long? = null,
    val modifiedMs: Long? = null,
    val addedMs: Long? = null,
    /** Folder inside its volume, e.g. "DCIM/Camera/"; null for files of other apps. */
    val folder: String? = null,
    val volumeName: String? = null,
) {
    val extension: String get() = name.substringAfterLast('.', "").uppercase()

    /** App the file came from, judging by its folder or name; null if they do not tell. */
    val originApp: String? get() = MediaClassifier.originApp(folder.orEmpty(), name)
    val category: MediaCategory get() = MediaClassifier.categorize(folder.orEmpty(), name)
}

fun MediaItem.info() = MediaInfo(
    uri = uri,
    name = displayName,
    mimeType = mimeType,
    isVideo = isVideo,
    size = size.takeIf { it > 0 },
    width = displayWidth,
    height = displayHeight,
    durationMs = durationMs,
    dateMs = dateTakenMs,
    modifiedMs = dateModifiedMs,
    addedMs = dateAddedMs,
    folder = relativePath,
    volumeName = volumeName,
)

fun ExternalMedia.Standalone.info() = MediaInfo(
    uri = uri,
    name = displayName.orEmpty(),
    mimeType = mimeType,
    isVideo = isVideo,
    size = size,
)
