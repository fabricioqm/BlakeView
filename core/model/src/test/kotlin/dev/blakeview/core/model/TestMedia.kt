package dev.blakeview.core.model

import java.time.LocalDateTime
import java.time.ZoneId

val TEST_ZONE: ZoneId = ZoneId.of("Europe/Madrid")

fun at(year: Int, month: Int, day: Int, hour: Int = 12): Long =
    LocalDateTime.of(year, month, day, hour, 0).atZone(TEST_ZONE).toInstant().toEpochMilli()

fun media(
    id: Long,
    date: Long = at(2025, 1, 1),
    type: MediaType = MediaType.IMAGE,
    path: String = "DCIM/Camera/",
    name: String = "IMG_$id.jpg",
    mime: String = if (type == MediaType.VIDEO) "video/mp4" else "image/jpeg",
    size: Long = 1000L * id,
    favorite: Boolean = false,
) = MediaItem(
    id = id,
    uri = "content://media/external_primary/images/media/$id",
    displayName = name,
    relativePath = path,
    volumeName = Folder.PRIMARY_VOLUME,
    bucketId = path.hashCode().toLong(),
    bucketName = path.trimEnd('/').substringAfterLast('/'),
    mimeType = mime,
    type = type,
    category = MediaClassifier.categorize(path, name),
    size = size,
    width = 4000,
    height = 3000,
    orientation = 0,
    durationMs = if (type == MediaType.VIDEO) 61_000 else 0,
    dateTakenMs = date,
    dateAddedMs = date,
    dateModifiedMs = date,
    isFavorite = favorite,
    isTrashed = false,
    dateExpiresMs = null,
)
