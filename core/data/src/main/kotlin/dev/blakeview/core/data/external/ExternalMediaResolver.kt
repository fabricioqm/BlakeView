package dev.blakeview.core.data.external

import android.annotation.SuppressLint
import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.blakeview.core.data.access.AccessLevel
import dev.blakeview.core.data.access.MediaAccess
import dev.blakeview.core.data.di.IoDispatcher
import dev.blakeview.core.data.repository.MediaRepository
import dev.blakeview.core.data.sync.MediaIndexer
import dev.blakeview.core.model.ExternalMedia
import dev.blakeview.core.model.MediaItem
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Works out how to show a file that another app sent to BlakeView ("Open with", camera preview…).
 *
 * When the file is in the library it opens in the full viewer, so the user can swipe through its
 * folder and delete, favorite or share it exactly as inside the app. Anything else (WhatsApp,
 * Downloads, files outside the library, no media permission…) is shown on its own.
 * It only reads: nothing is copied, cached or modified.
 */
@Singleton
class ExternalMediaResolver @Inject constructor(
    @ApplicationContext private val context: Context,
    private val mediaRepository: MediaRepository,
    private val indexer: MediaIndexer,
    @IoDispatcher private val io: CoroutineDispatcher,
) {
    private val resolver: ContentResolver get() = context.contentResolver

    suspend fun resolve(uri: Uri, declaredType: String?): ExternalMedia = withContext(io) {
        if (isPrivateFile(uri)) return@withContext ExternalMedia.Unsupported
        val (name, size) = nameAndSize(uri)
        val mimeType = mimeTypeOf(uri, declaredType, name) ?: return@withContext ExternalMedia.Unsupported
        findInLibrary(uri, name)?.let { return@withContext ExternalMedia.InLibrary(it) }
        ExternalMedia.Standalone(uri.toString(), mimeType, name ?: uri.lastPathSegment, size)
    }

    /** Most precise photo/video type available: declared by the sender, the provider, or the extension. */
    private fun mimeTypeOf(uri: Uri, declared: String?, name: String?): String? {
        val extension = (name ?: uri.lastPathSegment)?.substringAfterLast('.', "")?.lowercase().orEmpty()
        val candidates = listOfNotNull(
            declared,
            runCatching { resolver.getType(uri) }.getOrNull(),
            MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension),
        ).map { it.lowercase() }.filter { it.startsWith("image/") || it.startsWith("video/") }
        return candidates.firstOrNull { !it.endsWith("/*") } ?: candidates.firstOrNull()
    }

    /**
     * The viewer is exported, so any app can send it any URI: never read BlakeView's own private
     * files (database, settings) on another app's behalf.
     */
    private fun isPrivateFile(uri: Uri): Boolean {
        if (uri.scheme != ContentResolver.SCHEME_FILE) return false
        val path = uri.path ?: return true
        val canonical = runCatching { File(path).canonicalPath }.getOrNull() ?: return true
        val ownDir = runCatching { context.dataDir.canonicalPath }.getOrNull() ?: return true
        return canonical == ownDir || canonical.startsWith("$ownDir/")
    }

    private suspend fun findInLibrary(uri: Uri, name: String?): MediaItem? {
        val access = MediaAccess.accessLevel(context)
        if (access == AccessLevel.NONE) return null
        val id = runCatching { mediaStoreId(uri) }.getOrNull() ?: return null
        val item = lookup(id) ?: run {
            // With "selected photos only" access, a missing file is simply not shared with the app.
            if (access != AccessLevel.FULL) return null
            // Probably just taken (camera preview) or created after the last sync: index it, but
            // never keep the user waiting; the file is shown on its own if it takes too long.
            withTimeoutOrNull(SYNC_WAIT_MS) { indexer.syncAndWait() }
            lookup(id)
        } ?: return null
        // Safety net: never show a different photo than the one the other app asked for.
        if (name != null && !name.equals(item.displayName, ignoreCase = true)) return null
        return item
    }

    private suspend fun lookup(id: Long): MediaItem? =
        mediaRepository.getByIds(listOf(id)).firstOrNull()?.takeUnless { it.isTrashed }

    /** MediaStore id of the file behind [uri], when it can be known. */
    private fun mediaStoreId(uri: Uri): Long? {
        if (uri.scheme == ContentResolver.SCHEME_CONTENT) {
            when (uri.authority) {
                // content://media/external/images/media/123, …/video/media/123, …/file/123
                MediaStore.AUTHORITY -> return uri.takeUnless { it.pathSegments.firstOrNull()?.startsWith("picker") == true }
                    ?.lastPathSegment?.toLongOrNull()
                // Android's own "Images" / "Videos" roots in the file picker: document id "image:123".
                MEDIA_DOCUMENTS_AUTHORITY -> return DocumentsContract.getDocumentId(uri).substringAfter(':').toLongOrNull()
            }
        }
        return filePathOf(uri)?.let(::idForPath)
    }

    /** Real path of the file, for file:// URIs and for providers that reveal it. */
    private fun filePathOf(uri: Uri): String? {
        when (uri.scheme) {
            ContentResolver.SCHEME_FILE -> return uri.path
            ContentResolver.SCHEME_CONTENT -> Unit
            else -> return null
        }
        if (uri.authority == EXTERNAL_STORAGE_AUTHORITY) {
            // Android's file manager: document id "primary:DCIM/Camera/IMG.jpg" or "1A2B-3C4D:…".
            val documentId = DocumentsContract.getDocumentId(uri)
            val volume = documentId.substringBefore(':')
            val relative = documentId.substringAfter(':', "")
            val root = if (volume.equals("primary", ignoreCase = true)) primaryRoot() else "/storage/$volume"
            return "$root/$relative"
        }
        // Many file managers (e.g. Files by Google) embed the real path in their own URIs.
        uri.path?.let { path ->
            val start = path.indexOf("/storage/")
            if (start >= 0) return path.substring(start)
        }
        // Some providers still expose the deprecated _data column.
        @Suppress("DEPRECATION")
        val column = MediaStore.MediaColumns.DATA
        return runCatching {
            resolver.query(uri, arrayOf(column), null, null, null)?.use { c ->
                val index = c.getColumnIndex(column)
                if (index >= 0 && c.moveToFirst()) c.getString(index) else null
            }
        }.getOrNull()?.takeIf { it.startsWith("/") }
    }

    /** Other apps may still send old-style paths (/sdcard/…): they are normalized here on purpose. */
    @SuppressLint("SdCardPath")
    private fun idForPath(rawPath: String): Long? {
        val primary = primaryRoot()
        val path = when {
            rawPath.startsWith("/sdcard/") -> primary + rawPath.removePrefix("/sdcard")
            rawPath.startsWith("/storage/self/primary/") -> primary + rawPath.removePrefix("/storage/self/primary")
            else -> rawPath
        }
        @Suppress("DEPRECATION")
        val dataColumn = MediaStore.MediaColumns.DATA
        return runCatching {
            resolver.query(
                MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL),
                arrayOf(MediaStore.MediaColumns._ID),
                "$dataColumn = ?",
                arrayOf(path),
                null,
            )?.use { c -> if (c.moveToFirst()) c.getLong(0) else null }
        }.getOrNull()
    }

    private fun nameAndSize(uri: Uri): Pair<String?, Long?> {
        if (uri.scheme == ContentResolver.SCHEME_FILE) {
            val file = uri.path?.let(::File) ?: return null to null
            return file.name to file.length().takeIf { it > 0 }
        }
        return runCatching {
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
                if (!c.moveToFirst()) return@use null
                val nameIndex = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val sizeIndex = c.getColumnIndex(OpenableColumns.SIZE)
                val name = if (nameIndex >= 0 && !c.isNull(nameIndex)) c.getString(nameIndex) else null
                val size = if (sizeIndex >= 0 && !c.isNull(sizeIndex)) c.getLong(sizeIndex) else null
                name to size?.takeIf { it > 0 }
            }
        }.getOrNull() ?: (null to null)
    }

    private fun primaryRoot(): String = Environment.getExternalStorageDirectory().path

    private companion object {
        const val SYNC_WAIT_MS = 3_000L
        const val MEDIA_DOCUMENTS_AUTHORITY = "com.android.providers.media.documents"
        const val EXTERNAL_STORAGE_AUTHORITY = "com.android.externalstorage.documents"
    }
}
