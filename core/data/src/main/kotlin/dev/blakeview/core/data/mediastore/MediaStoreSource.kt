package dev.blakeview.core.data.mediastore

import android.content.ContentResolver
import android.content.ContentUris
import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import android.provider.MediaStore.MediaColumns
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.blakeview.core.database.entity.MediaEntity
import dev.blakeview.core.model.MediaClassifier
import javax.inject.Inject
import javax.inject.Singleton

/** What the indexer needs from MediaStore (an interface so sync logic can be tested). */
interface MediaStoreGateway {
    fun version(): String
    fun queryIdGenerations(): Map<Long, Long>
    suspend fun queryByIds(ids: Collection<Long>, onChunk: suspend (List<MediaEntity>) -> Unit)
}

/**
 * Read-only access to Android's MediaStore. Covers every external volume (internal storage and
 * SD card). Files in Android's trash are left out: the app deletes for good and has no trash.
 */
@Singleton
class MediaStoreSource @Inject constructor(
    @ApplicationContext private val context: Context,
) : MediaStoreGateway {
    private val resolver: ContentResolver get() = context.contentResolver

    val filesUri: Uri = MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL)

    /** Changes when Android rebuilds its media database (ids are then no longer comparable). */
    override fun version(): String = MediaStore.getVersion(context)

    /** Lightweight snapshot used to detect what changed since the last sync. */
    override fun queryIdGenerations(): Map<Long, Long> {
        val result = HashMap<Long, Long>(4096)
        query(arrayOf(MediaColumns._ID, MediaColumns.GENERATION_MODIFIED), BASE_SELECTION) { c ->
            val idCol = c.getColumnIndexOrThrow(MediaColumns._ID)
            val genCol = c.getColumnIndexOrThrow(MediaColumns.GENERATION_MODIFIED)
            while (c.moveToNext()) result[c.getLong(idCol)] = c.getLong(genCol)
        }
        return result
    }

    /** Full rows for the given ids, fetched in chunks to keep SQL arguments small. */
    override suspend fun queryByIds(ids: Collection<Long>, onChunk: suspend (List<MediaEntity>) -> Unit) {
        ids.chunked(CHUNK).forEach { chunk ->
            val selection = "$BASE_SELECTION AND ${MediaColumns._ID} IN (${chunk.joinToString(",")})"
            val rows = ArrayList<MediaEntity>(chunk.size)
            query(PROJECTION, selection) { c ->
                val cols = Columns(c)
                while (c.moveToNext()) rows += cols.read(c)
            }
            onChunk(rows)
        }
    }

    private inline fun query(projection: Array<String>, selection: String, block: (Cursor) -> Unit) {
        val args = Bundle().apply {
            putString(ContentResolver.QUERY_ARG_SQL_SELECTION, selection)
            putInt(MediaStore.QUERY_ARG_MATCH_TRASHED, MediaStore.MATCH_EXCLUDE)
            putInt(MediaStore.QUERY_ARG_MATCH_PENDING, MediaStore.MATCH_EXCLUDE)
        }
        resolver.query(filesUri, projection, args, null)?.use(block)
    }

    private class Columns(c: Cursor) {
        val id = c.getColumnIndexOrThrow(MediaColumns._ID)
        val name = c.getColumnIndexOrThrow(MediaColumns.DISPLAY_NAME)
        val relativePath = c.getColumnIndexOrThrow(MediaColumns.RELATIVE_PATH)
        val volume = c.getColumnIndexOrThrow(MediaColumns.VOLUME_NAME)
        val bucketId = c.getColumnIndexOrThrow(MediaColumns.BUCKET_ID)
        val bucketName = c.getColumnIndexOrThrow(MediaColumns.BUCKET_DISPLAY_NAME)
        val mime = c.getColumnIndexOrThrow(MediaColumns.MIME_TYPE)
        val mediaType = c.getColumnIndexOrThrow(MediaStore.Files.FileColumns.MEDIA_TYPE)
        val size = c.getColumnIndexOrThrow(MediaColumns.SIZE)
        val width = c.getColumnIndexOrThrow(MediaColumns.WIDTH)
        val height = c.getColumnIndexOrThrow(MediaColumns.HEIGHT)
        val orientation = c.getColumnIndexOrThrow(MediaColumns.ORIENTATION)
        val duration = c.getColumnIndexOrThrow(MediaColumns.DURATION)
        val dateTaken = c.getColumnIndexOrThrow(MediaColumns.DATE_TAKEN)
        val dateAdded = c.getColumnIndexOrThrow(MediaColumns.DATE_ADDED)
        val dateModified = c.getColumnIndexOrThrow(MediaColumns.DATE_MODIFIED)
        val favorite = c.getColumnIndexOrThrow(MediaColumns.IS_FAVORITE)
        val trashed = c.getColumnIndexOrThrow(MediaColumns.IS_TRASHED)
        val expires = c.getColumnIndexOrThrow(MediaColumns.DATE_EXPIRES)
        val generation = c.getColumnIndexOrThrow(MediaColumns.GENERATION_MODIFIED)

        fun read(c: Cursor): MediaEntity {
            val rowId = c.getLong(id)
            val type = c.getInt(mediaType)
            val volumeName = c.getString(volume) ?: MediaStore.VOLUME_EXTERNAL_PRIMARY
            val displayName = c.getString(name).orEmpty()
            val path = c.getString(relativePath).orEmpty()
            val addedMs = c.getLong(dateAdded) * 1000
            val modifiedMs = c.getLong(dateModified) * 1000
            val takenMs = if (c.isNull(dateTaken)) 0L else c.getLong(dateTaken)
            val collection = if (type == MediaEntity.TYPE_VIDEO) {
                MediaStore.Video.Media.getContentUri(volumeName)
            } else {
                MediaStore.Images.Media.getContentUri(volumeName)
            }
            return MediaEntity(
                id = rowId,
                uri = ContentUris.withAppendedId(collection, rowId).toString(),
                displayName = displayName,
                relativePath = path,
                volumeName = volumeName,
                bucketId = c.getLong(bucketId),
                bucketName = c.getString(bucketName).orEmpty(),
                mimeType = c.getString(mime).orEmpty(),
                mediaType = type,
                category = MediaClassifier.categorize(path, displayName).ordinal,
                size = c.getLong(size),
                width = c.getInt(width),
                height = c.getInt(height),
                orientation = c.getInt(orientation),
                durationMs = c.getLong(duration),
                dateTaken = when {
                    takenMs > 0 -> takenMs
                    modifiedMs > 0 -> modifiedMs
                    else -> addedMs
                },
                dateAdded = addedMs,
                dateModified = modifiedMs,
                isFavorite = c.getInt(favorite) == 1,
                isTrashed = c.getInt(trashed) == 1,
                dateExpires = if (c.isNull(expires)) null else c.getLong(expires) * 1000,
                generation = c.getLong(generation),
            )
        }
    }

    companion object {
        private const val CHUNK = 500
        private val BASE_SELECTION =
            "${MediaStore.Files.FileColumns.MEDIA_TYPE} IN (${MediaEntity.TYPE_IMAGE}, ${MediaEntity.TYPE_VIDEO})"

        private val PROJECTION = arrayOf(
            MediaColumns._ID,
            MediaColumns.DISPLAY_NAME,
            MediaColumns.RELATIVE_PATH,
            MediaColumns.VOLUME_NAME,
            MediaColumns.BUCKET_ID,
            MediaColumns.BUCKET_DISPLAY_NAME,
            MediaColumns.MIME_TYPE,
            MediaStore.Files.FileColumns.MEDIA_TYPE,
            MediaColumns.SIZE,
            MediaColumns.WIDTH,
            MediaColumns.HEIGHT,
            MediaColumns.ORIENTATION,
            MediaColumns.DURATION,
            MediaColumns.DATE_TAKEN,
            MediaColumns.DATE_ADDED,
            MediaColumns.DATE_MODIFIED,
            MediaColumns.IS_FAVORITE,
            MediaColumns.IS_TRASHED,
            MediaColumns.DATE_EXPIRES,
            MediaColumns.GENERATION_MODIFIED,
        )

        fun collectionFor(isVideo: Boolean, volumeName: String): Uri =
            if (isVideo) MediaStore.Video.Media.getContentUri(volumeName)
            else MediaStore.Images.Media.getContentUri(volumeName)
    }
}
