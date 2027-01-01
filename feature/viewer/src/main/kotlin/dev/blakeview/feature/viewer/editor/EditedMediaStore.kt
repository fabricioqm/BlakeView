package dev.blakeview.feature.viewer.editor

import android.content.ContentResolver
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import android.provider.MediaStore.MediaColumns
import dev.blakeview.core.model.MediaItem
import java.io.File

/** A file the editor added to the phone's storage. */
data class SavedMedia(val uri: Uri, val displayName: String, val folder: String, val mimeType: String)

/**
 * Adds exported files to MediaStore as new files; originals are never modified. Each entry stays
 * "pending" (invisible to other apps) until it is complete and is removed if anything fails.
 * An app may always add files of its own, so no extra permission is needed.
 *
 * Everything the editor makes goes to a "BlakeView" folder in the phone's internal storage. Android
 * only accepts videos under DCIM/, Movies/ or Pictures/, photos under DCIM/ or Pictures/ and sounds
 * under Music/ (and a few others), so there is one per kind: [VIDEO_FOLDER], [PHOTO_FOLDER] and
 * [AUDIO_FOLDER].
 */
internal object EditedMediaStore {

    const val VIDEO_FOLDER = "Movies/BlakeView/"
    const val AUDIO_FOLDER = "Music/BlakeView/"
    const val PHOTO_FOLDER = "Pictures/BlakeView/"
    private const val COPY_BUFFER = 256 * 1024

    /** Dated like the original, so that in the timeline it appears beside it. */
    fun saveVideo(context: Context, file: File, original: MediaItem): SavedMedia = publish(
        context = context,
        collection = MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY),
        file = file,
        base = EditedNames.base(original.nameWithoutExtension),
        kind = EditedNames.VIDEO,
        mimeType = "video/mp4",
        folder = VIDEO_FOLDER,
        dateTakenMs = original.dateTakenMs,
    )

    fun savePhoto(context: Context, file: File, original: MediaItem, png: Boolean): SavedMedia = publish(
        context = context,
        collection = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY),
        file = file,
        base = EditedNames.base(original.nameWithoutExtension, fallback = "foto"),
        kind = if (png) EditedNames.PHOTO_PNG else EditedNames.PHOTO_JPEG,
        mimeType = if (png) "image/png" else "image/jpeg",
        folder = PHOTO_FOLDER,
        dateTakenMs = original.dateTakenMs,
    )

    fun saveAudio(context: Context, file: File, original: MediaItem): SavedMedia = publish(
        context = context,
        collection = MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY),
        file = file,
        base = EditedNames.base(original.nameWithoutExtension),
        kind = EditedNames.AUDIO,
        mimeType = "audio/mp4",
        folder = AUDIO_FOLDER,
        dateTakenMs = 0,
    )

    private fun publish(
        context: Context,
        collection: Uri,
        file: File,
        base: String,
        kind: EditedNames.Kind,
        mimeType: String,
        folder: String,
        dateTakenMs: Long,
    ): SavedMedia {
        val resolver = context.contentResolver
        val name = EditedNames.unique(base, kind, namesIn(resolver, collection, folder))
        val values = ContentValues().apply {
            put(MediaColumns.DISPLAY_NAME, name)
            put(MediaColumns.MIME_TYPE, mimeType)
            put(MediaColumns.RELATIVE_PATH, folder)
            put(MediaColumns.IS_PENDING, 1)
            if (dateTakenMs > 0) put(MediaColumns.DATE_TAKEN, dateTakenMs)
        }
        val target = resolver.insert(collection, values) ?: error("No se pudo crear el archivo")
        try {
            file.inputStream().use { input ->
                resolver.openOutputStream(target, "w").use { output ->
                    requireNotNull(output) { "No se pudo escribir el archivo" }
                    input.copyTo(output, COPY_BUFFER)
                }
            }
            // A file left "pending" would be deleted by Android a week later.
            val published = resolver.update(target, ContentValues().apply { put(MediaColumns.IS_PENDING, 0) }, null, null)
            check(published > 0) { "No se pudo terminar de guardar el archivo" }
        } catch (e: Exception) {
            runCatching { resolver.delete(target, null, null) }
            throw e
        }
        // If a file the app cannot see already had the name, Android adds " (1)": report the real one.
        val finalName = runCatching {
            resolver.query(target, arrayOf(MediaColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull() ?: name
        return SavedMedia(target, finalName, folder, mimeType)
    }

    /** Names already used in [folder] (at least the files this app made there). */
    private fun namesIn(resolver: ContentResolver, collection: Uri, folder: String): Set<String> = runCatching {
        resolver.query(collection, arrayOf(MediaColumns.DISPLAY_NAME), "${MediaColumns.RELATIVE_PATH} = ?", arrayOf(folder), null)
            ?.use { c -> buildSet { while (c.moveToNext()) c.getString(0)?.let(::add) } }
    }.getOrNull().orEmpty()
}

/**
 * Names of what the editor saves: the original's name and what it is, numbered from the second
 * one on. "VID_20241005_123456" gives "VID_20241005_123456_editado.mp4", then "…_editado_2.mp4",
 * and "VID_20241005_123456_audio.m4a", "…_audio_2.m4a". Editing an edited copy again continues the
 * same numbering instead of piling up suffixes ("…_editado_editado").
 */
internal object EditedNames {

    class Kind(val suffix: String, val extension: String)

    val VIDEO = Kind("editado", "mp4")
    val AUDIO = Kind("audio", "m4a")
    val PHOTO_JPEG = Kind("editado", "jpg")
    val PHOTO_PNG = Kind("editado", "png")

    private val EDITED = Regex("_(editado|audio)(_\\d+)?$", RegexOption.IGNORE_CASE)

    /** Stays well under Android's 255-byte limit for a file name. */
    private const val MAX_BASE_LENGTH = 120

    fun base(originalName: String, fallback: String = "video"): String =
        originalName.trim().replace(EDITED, "").take(MAX_BASE_LENGTH).trim().ifEmpty { fallback }

    fun unique(base: String, kind: Kind, taken: Set<String>): String {
        val used = taken.mapTo(HashSet()) { it.lowercase() }
        return generateSequence(1) { it + 1 }
            .map { n -> if (n == 1) "${base}_${kind.suffix}.${kind.extension}" else "${base}_${kind.suffix}_$n.${kind.extension}" }
            .first { it.lowercase() !in used }
    }
}
