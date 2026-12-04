package dev.blakeview.core.database

import dev.blakeview.core.database.entity.AlbumRow
import dev.blakeview.core.database.entity.FolderRow
import dev.blakeview.core.database.entity.MediaEntity
import dev.blakeview.core.model.Album
import dev.blakeview.core.model.Folder
import dev.blakeview.core.model.MediaCategory
import dev.blakeview.core.model.MediaClassifier
import dev.blakeview.core.model.MediaItem
import dev.blakeview.core.model.MediaThumb
import dev.blakeview.core.model.MediaType

fun MediaEntity.toModel(): MediaItem = MediaItem(
    id = id,
    uri = uri,
    displayName = if (isTrashed) MediaClassifier.cleanTrashedName(displayName) else displayName,
    relativePath = relativePath,
    volumeName = volumeName,
    bucketId = bucketId,
    bucketName = bucketName,
    mimeType = mimeType,
    type = if (mediaType == MediaEntity.TYPE_VIDEO) MediaType.VIDEO else MediaType.IMAGE,
    category = MediaCategory.entries.getOrElse(category) { MediaCategory.OTHER },
    size = size,
    width = width,
    height = height,
    orientation = orientation,
    durationMs = durationMs,
    dateTakenMs = dateTaken,
    dateAddedMs = dateAdded,
    dateModifiedMs = dateModified,
    isFavorite = isFavorite,
    isTrashed = isTrashed,
    dateExpiresMs = dateExpires,
)

private fun thumbOf(id: Long?, uri: String?, type: Int?, version: Long?): MediaThumb? =
    if (id == null || uri == null) null
    else MediaThumb(id, uri, isVideo = type == MediaEntity.TYPE_VIDEO, version = version ?: 0L)

fun FolderRow.toModel(): Folder = Folder(
    bucketId = bucketId,
    name = bucketName.ifBlank { relativePath.trimEnd('/').substringAfterLast('/').ifBlank { "/" } },
    relativePath = relativePath,
    volumeName = volumeName,
    itemCount = itemCount,
    totalSize = totalSize,
    latestDateMs = latestDate,
    cover = thumbOf(coverId, coverUri, coverType, coverVersion),
)

fun AlbumRow.toModel(): Album = Album(
    id = id,
    name = name,
    itemCount = itemCount,
    createdAtMs = createdAt,
    cover = thumbOf(coverId, coverUri, coverType, coverVersion),
)
