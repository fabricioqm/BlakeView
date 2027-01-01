package dev.blakeview.feature.viewer.editor.photo

import android.app.ActivityManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.util.Log
import androidx.core.net.toUri
import androidx.exifinterface.media.ExifInterface
import dev.blakeview.core.model.MediaItem
import dev.blakeview.feature.viewer.editor.EditedMediaStore
import dev.blakeview.feature.viewer.editor.EditorCache
import dev.blakeview.feature.viewer.editor.PixelSize
import dev.blakeview.feature.viewer.editor.SavedMedia
import java.io.File
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** A saved copy. [reducedFrom] is the size it should have had, when the phone's memory was not enough. */
internal data class SavedPhoto(val media: SavedMedia, val size: PixelSize, val reducedFrom: PixelSize?)

/** Writes the edited photo, at its full size, as a new file in Pictures/BlakeView. */
internal object PhotoSaver {

    private const val TAG = "PhotoSaver"
    private const val JPEG_QUALITY = 95
    private const val PNG = "image/png"

    /** The opened photo and the finished one are in memory at the same time, with 4 bytes per pixel. */
    private const val BYTES_PER_PIXEL = 8L
    private const val MIN_PIXELS = 2_000_000L

    fun save(context: Context, item: MediaItem, edit: PhotoEdit): SavedPhoto {
        var limit = affordablePixels(context)
        while (true) {
            try {
                return save(context, item, edit, limit)
            } catch (e: OutOfMemoryError) {
                limit = smaller(limit, item, e)
            } catch (e: ImageDecoder.DecodeException) {
                // The editor did open this photo: what fails is opening it at its full size.
                limit = smaller(limit, item, e)
            }
        }
    }

    private fun smaller(limit: Long, item: MediaItem, cause: Throwable): Long {
        if (limit <= MIN_PIXELS) throw IOException("The photo cannot be opened to save it", cause)
        val pixels = (item.width.toLong() * item.height).takeIf { it > 0 } ?: limit
        return (minOf(limit, pixels) / 2).coerceAtLeast(MIN_PIXELS).also { Log.w(TAG, "Trying again with $it pixels", cause) }
    }

    private fun save(context: Context, item: MediaItem, edit: PhotoEdit, maxPixels: Long): SavedPhoto {
        val dir = EditorCache.dir(context).apply { mkdirs() }
        val file = File(dir, "photo-${System.currentTimeMillis()}")
        try {
            val photo = PhotoRenderer.open(context, item.uri.toUri(), maxPixels)
            val opened = PixelSize(photo.bitmap.width, photo.bitmap.height)
            val result = PhotoRenderer.render(photo.bitmap, edit)
            photo.bitmap.recycle()
            // Screenshots and pictures with transparency stay exact; the rest are photos.
            val png = item.mimeType.equals(PNG, ignoreCase = true) || result.hasAlpha()
            val size = PixelSize(result.width, result.height)
            file.outputStream().use { stream ->
                val format = if (png) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG
                if (!result.compress(format, JPEG_QUALITY, stream)) throw IOException("The photo could not be written")
            }
            result.recycle()
            runCatching { copyDetails(context, item, file) }.onFailure { Log.w(TAG, "Without camera details", it) }
            return SavedPhoto(
                media = EditedMediaStore.savePhoto(context, file, item, png),
                size = size,
                reducedFrom = if (opened == photo.fullSize) null else PhotoRenderer.framedSize(photo.fullSize, edit.framing),
            )
        } finally {
            file.delete()
        }
    }

    /** How many pixels fit in the memory that is free now, leaving some for the rest of the phone. */
    private fun affordablePixels(context: Context): Long {
        val memory = ActivityManager.MemoryInfo()
        context.getSystemService(ActivityManager::class.java).getMemoryInfo(memory)
        return ((memory.availMem - memory.threshold) / 2 / BYTES_PER_PIXEL).coerceAtLeast(MIN_PIXELS)
    }

    /**
     * Keeps the date and the camera data. Not the place where the photo was taken: an edited copy is
     * usually made to be sent to someone, and the original still has it.
     */
    private fun copyDetails(context: Context, item: MediaItem, file: File) {
        val original = runCatching {
            context.contentResolver.openInputStream(item.uri.toUri())?.use { ExifInterface(it) }
        }.getOrNull()
        val copy = ExifInterface(file)
        KEPT_TAGS.forEach { tag -> original?.getAttribute(tag)?.let { copy.setAttribute(tag, it) } }
        if (copy.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL) == null && item.dateTakenMs > 0) {
            val date = SimpleDateFormat("yyyy:MM:dd HH:mm:ss", Locale.ROOT).format(Date(item.dateTakenMs))
            copy.setAttribute(ExifInterface.TAG_DATETIME_ORIGINAL, date)
        }
        copy.saveAttributes()
    }

    private val KEPT_TAGS = listOf(
        ExifInterface.TAG_DATETIME,
        ExifInterface.TAG_DATETIME_ORIGINAL,
        ExifInterface.TAG_DATETIME_DIGITIZED,
        ExifInterface.TAG_OFFSET_TIME,
        ExifInterface.TAG_OFFSET_TIME_ORIGINAL,
        ExifInterface.TAG_OFFSET_TIME_DIGITIZED,
        ExifInterface.TAG_SUBSEC_TIME_ORIGINAL,
        ExifInterface.TAG_MAKE,
        ExifInterface.TAG_MODEL,
        ExifInterface.TAG_LENS_MODEL,
        ExifInterface.TAG_F_NUMBER,
        ExifInterface.TAG_EXPOSURE_TIME,
        ExifInterface.TAG_EXPOSURE_BIAS_VALUE,
        ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY,
        ExifInterface.TAG_FOCAL_LENGTH,
        ExifInterface.TAG_FOCAL_LENGTH_IN_35MM_FILM,
        ExifInterface.TAG_FLASH,
        ExifInterface.TAG_WHITE_BALANCE,
    )
}
