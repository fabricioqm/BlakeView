package dev.blakeview.core.database.entity

import androidx.room.Embedded

data class IdGeneration(val id: Long, val generation: Long)

data class FolderRow(
    val bucketId: Long,
    val bucketName: String,
    val relativePath: String,
    val volumeName: String,
    val itemCount: Int,
    val totalSize: Long,
    val latestDate: Long,
    val coverId: Long?,
    val coverUri: String?,
    val coverType: Int?,
    val coverVersion: Long?,
)

data class AlbumRow(
    val id: Long,
    val name: String,
    val createdAt: Long,
    val itemCount: Int,
    val coverId: Long?,
    val coverUri: String?,
    val coverType: Int?,
    val coverVersion: Long?,
)

data class TrashRow(
    @Embedded val media: MediaEntity,
    val trashedAt: Long?,
)

data class HashedMediaRow(
    @Embedded val media: MediaEntity,
    val fullHash: String,
)

data class CategoryStatsRow(
    val category: Int,
    val mediaType: Int,
    val itemCount: Int,
    val totalSize: Long,
)
