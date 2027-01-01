package dev.blakeview.feature.viewer.editor.photo

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.ColorSpace
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.net.Uri
import androidx.core.graphics.createBitmap
import androidx.core.graphics.withMatrix
import dev.blakeview.feature.viewer.editor.Framing
import dev.blakeview.feature.viewer.editor.PixelSize
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** An opened photo, upright. [bitmap] may be smaller than the file, which measures [fullSize]. */
internal class OpenPhoto(val bitmap: Bitmap, val fullSize: PixelSize)

/**
 * Draws an edited photo. The editor's preview and the saved copy go through the same [draw], so what
 * is saved is what was on screen. Everything happens on the device, with Android's own decoders.
 */
internal object PhotoRenderer {

    /** Opens a photo already turned upright, reduced if it has more than [maxPixels] or a longer side. */
    fun open(context: Context, uri: Uri, maxPixels: Long, maxSide: Int = Int.MAX_VALUE): OpenPhoto {
        var full = PixelSize(0, 0)
        val bitmap = ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
            full = PixelSize(info.size.width, info.size.height)
            val target = fitting(full, maxPixels, maxSide)
            if (target != full) decoder.setTargetSize(target.width, target.height)
            // Drawn on a software canvas when saving, which cannot read hardware bitmaps.
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val p3 = ColorSpace.get(ColorSpace.Named.DISPLAY_P3)
            decoder.setTargetColorSpace(if (info.colorSpace == p3) p3 else ColorSpace.get(ColorSpace.Named.SRGB))
        }
        return OpenPhoto(bitmap, full)
    }

    /** [full], or the largest size of the same proportion within the limits. */
    fun fitting(full: PixelSize, maxPixels: Long, maxSide: Int): PixelSize {
        val pixels = full.width.toLong() * full.height
        val byArea = if (pixels > maxPixels) sqrt(maxPixels.toDouble() / pixels) else 1.0
        val factor = min(byArea, maxSide.toDouble() / maxOf(full.width, full.height, 1))
        if (factor >= 1.0) return full
        return PixelSize((full.width * factor).toInt().coerceAtLeast(1), (full.height * factor).toInt().coerceAtLeast(1))
    }

    /** The finished photo, at the full size of [source]. */
    fun render(source: Bitmap, edit: PhotoEdit): Bitmap {
        val size = framedSize(PixelSize(source.width, source.height), edit.framing)
        val out = createBitmap(
            size.width, size.height, Bitmap.Config.ARGB_8888, source.hasAlpha(),
            source.colorSpace ?: ColorSpace.get(ColorSpace.Named.SRGB),
        )
        val whole = RectF(0f, 0f, size.width.toFloat(), size.height.toFloat())
        draw(Canvas(out), source, edit, photoToTarget(PixelSize(source.width, source.height), edit.framing, whole), smooth = false)
        return out
    }

    fun framedSize(photo: PixelSize, framing: Framing): PixelSize =
        cropPixels(framing.crop, framing.turnedSize(photo.width, photo.height)).size

    /**
     * From the pixels of a photo of [photo] size to [target], the place of the part that is kept:
     * turns it counterclockwise, flips it and leaves the crop filling [target].
     */
    fun photoToTarget(photo: PixelSize, framing: Framing, target: RectF): Matrix {
        val turned = framing.turnedSize(photo.width, photo.height)
        val crop = cropPixels(framing.crop, turned)
        return Matrix().apply {
            postRotate(-90f * framing.quarterTurns)
            when (framing.quarterTurns) {
                1 -> postTranslate(0f, photo.width.toFloat())
                2 -> postTranslate(photo.width.toFloat(), photo.height.toFloat())
                3 -> postTranslate(photo.height.toFloat(), 0f)
            }
            if (framing.mirrored) {
                postScale(-1f, 1f)
                postTranslate(turned.width.toFloat(), 0f)
            }
            postTranslate(-crop.left.toFloat(), -crop.top.toFloat())
            postScale(target.width() / crop.size.width, target.height() / crop.size.height)
            postTranslate(target.left, target.top)
        }
    }

    /**
     * Draws [photo] and the strokes with [matrix] (see [photoToTarget]). [smooth] is for the preview,
     * where the photo is scaled; when saving, every pixel goes to one pixel and stays as sharp.
     */
    fun draw(canvas: Canvas, photo: Bitmap, edit: PhotoEdit, matrix: Matrix, smooth: Boolean, unfinished: InkStroke? = null) {
        val paint = Paint().apply {
            isFilterBitmap = smooth
            if (!edit.light.isNeutral) colorFilter = ColorMatrixColorFilter(ColorMatrix(edit.light.matrix()))
        }
        val size = PixelSize(photo.width, photo.height)
        canvas.withMatrix(matrix) {
            drawBitmap(photo, 0f, 0f, paint)
            edit.strokes.forEach { drawStroke(this, it, size) }
            unfinished?.let { drawStroke(this, it, size) }
        }
    }

    private fun drawStroke(canvas: Canvas, stroke: InkStroke, photo: PixelSize) {
        val points = stroke.points
        if (points.isEmpty()) return
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            strokeWidth = stroke.width * photo.shortSide
            color = stroke.color
            // One path per stroke: going over the same place does not make it darker.
            if (stroke.pen == Pen.HIGHLIGHTER) alpha = HIGHLIGHTER_ALPHA
        }
        fun x(i: Int) = points[i].x * photo.width
        fun y(i: Int) = points[i].y * photo.height
        val path = Path().apply {
            moveTo(x(0), y(0))
            if (points.size == 1) {
                lineTo(x(0) + 0.01f, y(0)) // a dot
            } else {
                // Curves through the middle of each piece: a finger drawing gives few points.
                for (i in 1 until points.lastIndex) quadTo(x(i), y(i), (x(i) + x(i + 1)) / 2, (y(i) + y(i + 1)) / 2)
                lineTo(x(points.lastIndex), y(points.lastIndex))
            }
        }
        canvas.drawPath(path, paint)
    }

    private val HIGHLIGHTER_ALPHA = (255 * 0.4f).roundToInt()
}
