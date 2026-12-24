package dev.blakeview.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Local mirror of MediaStore. [id] is MediaStore's _ID (unique across all external volumes).
 * [mediaType] uses MediaStore's constants (1 = image, 3 = video). [category] is a
 * [dev.blakeview.core.model.MediaCategory] ordinal. Dates are epoch milliseconds.
 */
@Entity(
    tableName = "media",
    indices = [
        Index(value = ["isTrashed", "dateTaken"]),
        Index(value = ["bucketId"]),
        Index(value = ["size"]),
    ],
)
data class MediaEntity(
    @PrimaryKey val id: Long,
    val uri: String,
    val displayName: String,
    val relativePath: String,
    val volumeName: String,
    val bucketId: Long,
    val bucketName: String,
    val mimeType: String,
    val mediaType: Int,
    val category: Int,
    val size: Long,
    val width: Int,
    val height: Int,
    val orientation: Int,
    val durationMs: Long,
    val dateTaken: Long,
    val dateAdded: Long,
    val dateModified: Long,
    val isFavorite: Boolean,
    /** Always false since 0.5.0: files in Android's trash are not indexed (see [TrashEntryEntity]). */
    val isTrashed: Boolean,
    val dateExpires: Long?,
    /** MediaStore GENERATION_MODIFIED: changes whenever the row changes; drives incremental sync. */
    val generation: Long,
) {
    companion object {
        const val TYPE_IMAGE = 1
        const val TYPE_VIDEO = 3
    }
}

/** Virtual album: lives only in the app database, files are never copied. */
@Entity(tableName = "albums")
data class AlbumEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val createdAt: Long,
    val updatedAt: Long,
    val coverMediaId: Long? = null,
)

@Entity(
    tableName = "album_items",
    primaryKeys = ["albumId", "mediaId"],
    foreignKeys = [
        ForeignKey(
            entity = AlbumEntity::class,
            parentColumns = ["id"],
            childColumns = ["albumId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("mediaId")],
)
data class AlbumItemEntity(
    val albumId: Long,
    val mediaId: Long,
    val addedAt: Long,
)

/**
 * No longer used: the app has no trash since 0.5.0. The table stays so that the database keeps its
 * version and the albums, which only exist here, do not go through a migration.
 */
@Entity(tableName = "trash_entries")
data class TrashEntryEntity(
    @PrimaryKey val mediaId: Long,
    val trashedAt: Long,
)

/** Cached hashes for duplicate detection, invalidated when size or modification date change. */
@Entity(tableName = "file_hashes", indices = [Index("fullHash")])
data class FileHashEntity(
    @PrimaryKey val mediaId: Long,
    val size: Long,
    val dateModified: Long,
    val partialHash: String,
    @ColumnInfo(defaultValue = "NULL") val fullHash: String? = null,
)
