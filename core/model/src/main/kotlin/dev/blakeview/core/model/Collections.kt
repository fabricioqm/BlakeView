package dev.blakeview.core.model

/** A real folder on the device (MediaStore "bucket"). */
data class Folder(
    val bucketId: Long,
    val name: String,
    val relativePath: String,
    val volumeName: String,
    val itemCount: Int,
    val totalSize: Long,
    val latestDateMs: Long,
    val cover: MediaThumb?,
) {
    val isOnSdCard: Boolean get() = volumeName != PRIMARY_VOLUME

    companion object {
        const val PRIMARY_VOLUME = "external_primary"
    }
}

/** A virtual album stored only in the app database: it groups files without copying them. */
data class Album(
    val id: Long,
    val name: String,
    val itemCount: Int,
    val createdAtMs: Long,
    val cover: MediaThumb?,
)

/** A trashed file plus the moments it entered the trash and will be purged. */
data class TrashedMedia(
    val item: MediaItem,
    val trashedAtMs: Long,
    val expiresAtMs: Long,
)

data class DuplicateGroup(
    val hash: String,
    val size: Long,
    val items: List<MediaItem>,
) {
    /** Bytes that would be freed by keeping just one copy. */
    val reclaimableBytes: Long get() = size * (items.size - 1).coerceAtLeast(0)
}

data class CategoryStats(
    val category: MediaCategory,
    val type: MediaType,
    val count: Int,
    val totalSize: Long,
)

/** Destination folder for copy / move operations. */
data class FolderDestination(
    val volumeName: String,
    /** MediaStore RELATIVE_PATH, always ending with '/', e.g. "Pictures/Viajes/". */
    val relativePath: String,
) {
    val displayName: String get() = relativePath.trimEnd('/').substringAfterLast('/')
}
