package dev.blakeview.core.data.operations

import android.content.ContentResolver
import android.content.ContentValues
import android.content.Context
import android.content.IntentSender
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import android.provider.MediaStore.MediaColumns
import androidx.core.net.toUri
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.blakeview.core.data.access.MediaAccess
import dev.blakeview.core.data.di.IoDispatcher
import dev.blakeview.core.data.mediastore.MediaStoreSource
import dev.blakeview.core.data.sync.MediaIndexer
import dev.blakeview.core.database.dao.MediaDao
import dev.blakeview.core.model.DeleteBatches
import dev.blakeview.core.model.FileNames
import dev.blakeview.core.model.FolderDestination
import dev.blakeview.core.model.MediaItem
import dev.blakeview.core.model.NameError
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.coroutineContext

/** Result of a batch operation on files. */
data class OperationReport(
    val succeeded: Int,
    val failed: Int,
    /** For moves across volumes: originals that were copied and must now be deleted. */
    val toDelete: List<MediaItem> = emptyList(),
    val firstError: String? = null,
    /** Some file was not moved because the copy would have lost where the photo was taken. */
    val locationHidden: Boolean = false,
)

sealed interface RenameResult {
    data object Ok : RenameResult
    data class Invalid(val error: NameError) : RenameResult
    data object AlreadyExists : RenameResult
    data class Failed(val message: String?) : RenameResult
}

/**
 * Modifies files through MediaStore (scoped storage, no "all files access" needed):
 * - delete / favorite use Android's own requests (system dialog unless the app
 *   has "media management" access);
 * - move and rename update RELATIVE_PATH / DISPLAY_NAME: Android moves the file without copying it;
 * - copy writes exactly one new file, without temporary copies, and checks it against the original.
 */
@Singleton
class MediaWriter @Inject constructor(
    @ApplicationContext private val context: Context,
    private val mediaDao: MediaDao,
    private val indexer: MediaIndexer,
    @IoDispatcher private val io: CoroutineDispatcher,
) {
    private val resolver get() = context.contentResolver

    // region System requests (must be launched from the UI through MediaRequestHost)

    /** One single request: [items] must not be more than [REQUEST_CHUNK]. See [stillThere] for its real result. */
    fun deleteRequest(items: List<MediaItem>): IntentSender =
        MediaStore.createDeleteRequest(resolver, items.uris()).intentSender

    fun deletesSilently(): Boolean = MediaAccess.deletesSilently(context)

    fun favoriteRequests(items: List<MediaItem>, favorite: Boolean): List<IntentSender> =
        items.uris().chunked(REQUEST_CHUNK).map {
            MediaStore.createFavoriteRequest(resolver, it, favorite).intentSender
        }

    /** Write access needed before moving or renaming files created by other apps (camera…). */
    fun writeRequests(items: List<MediaItem>): List<IntentSender> =
        items.uris().chunked(REQUEST_CHUNK).map { MediaStore.createWriteRequest(resolver, it).intentSender }

    // endregion

    // region Bookkeeping after an approved request

    /**
     * Which of [items] still exist, or null if Android cannot tell. Its answer to a delete request is
     * not enough: it says "approved" even if some file could not be deleted, and "cancelled" when
     * its window was recreated halfway although the files are gone.
     */
    suspend fun stillThere(items: List<MediaItem>): Set<Long>? = withContext(io) {
        runCatching {
            val found = HashSet<Long>()
            items.chunked(REQUEST_CHUNK).forEach { chunk ->
                val args = Bundle().apply {
                    putString(ContentResolver.QUERY_ARG_SQL_SELECTION, "${MediaColumns._ID} IN (${chunk.joinToString(",") { "${it.id}" }})")
                    putInt(MediaStore.QUERY_ARG_MATCH_TRASHED, MediaStore.MATCH_EXCLUDE)
                }
                val files = MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL)
                val cursor = checkNotNull(resolver.query(files, arrayOf(MediaColumns._ID), args, null))
                cursor.use { while (it.moveToNext()) found += it.getLong(0) }
            }
            found
        }.getOrNull()
    }

    suspend fun afterDeleted(items: List<MediaItem>) {
        val ids = items.map { it.id }
        ids.chunked(500).forEach { mediaDao.deleteAlbumLinks(it) }
        indexer.syncAndWait()
    }

    suspend fun afterChanged() = indexer.syncAndWait()

    // endregion

    /** Moves files. Requires write access (see [writeRequests]) for files the app does not own. */
    suspend fun move(
        items: List<MediaItem>,
        destination: FolderDestination,
        onProgress: (Int) -> Unit = {},
    ): OperationReport = withContext(io) {
        var ok = 0
        var failed = 0
        var firstError: String? = null
        val crossVolume = ArrayList<MediaItem>()
        // Names already taken in the destination by earlier files of this same batch.
        val reserved = HashSet<String>()
        items.forEachIndexed { index, item ->
            coroutineContext.ensureActive()
            when {
                item.relativePath == destination.relativePath && item.volumeName == destination.volumeName -> ok++
                item.volumeName != destination.volumeName -> crossVolume += item
                else -> runCatching {
                    val values = ContentValues().apply {
                        put(MediaColumns.RELATIVE_PATH, destination.relativePath)
                        val unique = uniqueName(destination, item.displayName, reserved)
                        reserved += unique.lowercase()
                        if (unique != item.displayName) put(MediaColumns.DISPLAY_NAME, unique)
                    }
                    check(resolver.update(item.uri.toUri(), values, null, null) > 0) { "No se pudo mover" }
                }.onSuccess { ok++ }.onFailure { failed++; firstError = firstError ?: it.message }
            }
            onProgress(index + 1)
        }
        // Between internal storage and SD card a real move is impossible: copy, then delete originals.
        // Only the originals whose copy was checked, byte by byte, are ever returned for deletion.
        var locationHidden = false
        var copiedOriginals = emptyList<MediaItem>()
        if (crossVolume.isNotEmpty()) {
            val copied = ArrayList<MediaItem>()
            crossVolume.forEach { item ->
                coroutineContext.ensureActive()
                runCatching { copyOne(item, destination, exact = true) }
                    .onSuccess { copied += item }
                    .onFailure {
                        failed++
                        firstError = firstError ?: it.message
                        if (it is LocationHiddenException) locationHidden = true
                    }
            }
            ok += copied.size
            copiedOriginals = copied
        }
        indexer.syncAndWait()
        OperationReport(ok, failed, toDelete = copiedOriginals, firstError = firstError, locationHidden = locationHidden)
    }

    /** Copies files into [destination]; reading needs no extra permission. */
    suspend fun copy(
        items: List<MediaItem>,
        destination: FolderDestination,
        onProgress: (Int) -> Unit = {},
    ): OperationReport = withContext(io) {
        var ok = 0
        var failed = 0
        var firstError: String? = null
        items.forEachIndexed { index, item ->
            coroutineContext.ensureActive()
            runCatching { copyOne(item, destination, exact = false) }
                .onSuccess { ok++ }
                .onFailure { failed++; firstError = firstError ?: it.message }
            onProgress(index + 1)
        }
        indexer.syncAndWait()
        OperationReport(ok, failed, firstError = firstError)
    }

    suspend fun rename(item: MediaItem, newBaseName: String): RenameResult = withContext(io) {
        FileNames.validate(newBaseName)?.let { return@withContext RenameResult.Invalid(it) }
        val newName = FileNames.withExtension(newBaseName, item.extension)
        if (newName == item.displayName) return@withContext RenameResult.Ok
        val sameNameExists = !newName.equals(item.displayName, ignoreCase = true) &&
            mediaDao.countWithName(item.volumeName, item.relativePath, newName) > 0
        if (sameNameExists) return@withContext RenameResult.AlreadyExists
        val result = runCatching {
            val values = ContentValues().apply { put(MediaColumns.DISPLAY_NAME, newName) }
            resolver.update(item.uri.toUri(), values, null, null) > 0
        }
        indexer.syncAndWait()
        result.fold(
            onSuccess = { if (it) RenameResult.Ok else RenameResult.Failed(null) },
            onFailure = { RenameResult.Failed(it.message) },
        )
    }

    /**
     * Streams the file into a new MediaStore entry. The entry stays "pending" (invisible to other
     * apps) until the copy is complete and checked, and is removed if anything fails, so no partial
     * files remain. [exact] refuses a copy that would lose the location of the photo.
     */
    private fun copyOne(item: MediaItem, destination: FolderDestination, exact: Boolean): Uri {
        val collection = MediaStoreSource.collectionFor(item.isVideo, destination.volumeName)
        val values = ContentValues().apply {
            put(MediaColumns.DISPLAY_NAME, item.displayName)
            put(MediaColumns.MIME_TYPE, item.mimeType)
            put(MediaColumns.RELATIVE_PATH, destination.relativePath)
            put(MediaColumns.IS_PENDING, 1)
            if (item.dateTakenMs > 0) put(MediaColumns.DATE_TAKEN, item.dateTakenMs)
        }
        val target = resolver.insert(collection, values) ?: error("No se pudo crear el archivo de destino")
        try {
            VerifiedCopy(resolver).copy(item.uri.toUri(), target, exact)
            // A file left "pending" would be deleted by Android a week later.
            val published = resolver.update(target, ContentValues().apply { put(MediaColumns.IS_PENDING, 0) }, null, null)
            check(published > 0) { "No se pudo terminar la copia" }
            return target
        } catch (e: Exception) {
            runCatching { resolver.delete(target, null, null) }
            throw e
        }
    }

    private suspend fun uniqueName(destination: FolderDestination, name: String, reserved: Set<String>): String {
        suspend fun taken(candidate: String) = candidate.lowercase() in reserved ||
            mediaDao.countWithName(destination.volumeName, destination.relativePath, candidate) > 0
        if (!taken(name)) return name
        val base = name.substringBeforeLast('.')
        val ext = name.substringAfterLast('.', "").let { if (it.isEmpty()) "" else ".$it" }
        var n = 1
        while (true) {
            val candidate = "$base ($n)$ext"
            if (!taken(candidate)) return candidate
            n++
        }
    }

    private fun List<MediaItem>.uris(): List<Uri> = map { it.uri.toUri() }

    internal companion object {
        /** Keeps each request's binder transaction small. */
        const val REQUEST_CHUNK = DeleteBatches.LARGE
    }
}
