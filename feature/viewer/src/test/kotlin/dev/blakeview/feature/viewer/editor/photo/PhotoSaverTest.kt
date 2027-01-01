package dev.blakeview.feature.viewer.editor.photo

import android.content.ContentProvider
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.MatrixCursor
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import androidx.exifinterface.media.ExifInterface
import androidx.test.core.app.ApplicationProvider
import dev.blakeview.core.model.MediaCategory
import dev.blakeview.core.model.MediaItem
import dev.blakeview.core.model.MediaType
import dev.blakeview.feature.viewer.editor.CropRect
import dev.blakeview.feature.viewer.editor.EditorCache
import dev.blakeview.feature.viewer.editor.Framing
import dev.blakeview.feature.viewer.editor.PixelSize
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileNotFoundException
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** A small MediaStore that keeps its files in a folder. */
class FakePhotos : ContentProvider() {
    val files = HashMap<Long, File>()
    val rows = HashMap<Long, ContentValues>()
    var full = false

    override fun onCreate() = true
    override fun insert(uri: Uri, values: ContentValues?): Uri {
        val id = 100L + rows.size
        rows[id] = ContentValues(values)
        files[id] = File.createTempFile("saved", null)
        return ContentUris.withAppendedId(uri, id)
    }
    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        if (full && mode.startsWith("w")) throw FileNotFoundException("No space left")
        return ParcelFileDescriptor.open(files.getValue(ContentUris.parseId(uri)), ParcelFileDescriptor.parseMode(mode))
    }
    override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<String>?): Int {
        rows.getValue(ContentUris.parseId(uri)).putAll(values)
        return 1
    }
    override fun delete(uri: Uri, selection: String?, args: Array<String>?): Int {
        rows.remove(ContentUris.parseId(uri))
        return 1
    }
    override fun query(uri: Uri, projection: Array<String>?, s: String?, a: Array<String>?, o: String?): Cursor =
        MatrixCursor(projection).apply { rows.values.forEach { row -> addRow(projection!!.map { row.get(it) }) } }
    override fun getType(uri: Uri): String? = null
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PhotoSaverTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private lateinit var photos: FakePhotos
    private val edit = PhotoEdit(
        framing = Framing(crop = CropRect(0f, 0f, 0.5f, 1f)),
        strokes = listOf(InkStroke(Pen.PENCIL, Color.RED, 0.2f, listOf(InkPoint(0.1f, 0.5f), InkPoint(0.4f, 0.5f)))),
    )

    @Before
    fun setUp() {
        photos = Robolectric.buildContentProvider(FakePhotos::class.java).create(MediaStore.AUTHORITY).get()
    }

    private fun original(name: String, mime: String, orientation: Int? = null): MediaItem {
        val file = File.createTempFile("original", null)
        val bitmap = Bitmap.createBitmap(200, 100, Bitmap.Config.ARGB_8888).apply {
            setHasAlpha(false)
            eraseColor(Color.BLUE)
        }
        val format = if (mime == "image/png") Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG
        file.outputStream().use { bitmap.compress(format, 100, it) }
        if (mime == "image/jpeg") {
            ExifInterface(file).apply {
                setAttribute(ExifInterface.TAG_DATETIME_ORIGINAL, "2024:10:05 12:34:56")
                setAttribute(ExifInterface.TAG_MODEL, "Camara de prueba")
                setLatLong(-12.05, -77.04)
                orientation?.let { setAttribute(ExifInterface.TAG_ORIENTATION, "$it") }
                saveAttributes()
            }
        }
        photos.files[1] = file
        return MediaItem(
            id = 1, uri = "content://media/external/images/media/1", displayName = name, relativePath = "DCIM/Camera/",
            volumeName = "external_primary", bucketId = 1, bucketName = "Camera", mimeType = mime, type = MediaType.IMAGE,
            category = MediaCategory.CAMERA, size = file.length(), width = 200, height = 100, orientation = 0, durationMs = 0,
            dateTakenMs = 1_728_131_696_000, dateAddedMs = 0, dateModifiedMs = 0, isFavorite = false,
        )
    }

    private fun saved(photo: SavedPhoto): File = photos.files.getValue(ContentUris.parseId(photo.media.uri))

    @Test
    fun `the copy has the changes, the date and the camera, and not the place`() {
        val item = original("IMG_1.jpg", "image/jpeg")
        val before = photos.files.getValue(1).readBytes()
        val result = PhotoSaver.save(context, item, edit)

        assertEquals("IMG_1_editado.jpg", result.media.displayName)
        assertEquals("Pictures/BlakeView/", result.media.folder)
        assertEquals("image/jpeg", result.media.mimeType)
        assertEquals(PixelSize(100, 100), result.size)
        assertNull(result.reducedFrom)
        val row = photos.rows.getValue(ContentUris.parseId(result.media.uri))
        assertEquals(0, row.getAsInteger("is_pending"))

        val picture = assertNotNull(BitmapFactory.decodeFile(saved(result).path))
        assertEquals(100 to 100, picture.width to picture.height)
        val drawn = picture.getPixel(50, 50)
        assertTrue(Color.red(drawn) > 200 && Color.blue(drawn) < 60, "the stroke is there")
        assertTrue(Color.blue(picture.getPixel(50, 10)) > 200)

        val exif = ExifInterface(saved(result))
        assertEquals("2024:10:05 12:34:56", exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL))
        assertEquals("Camara de prueba", exif.getAttribute(ExifInterface.TAG_MODEL))
        assertNull(exif.latLong)

        assertContentEquals(before, photos.files.getValue(1).readBytes(), "the original is not touched")
        assertEquals(0, EditorCache.dir(context).listFiles()?.size, "nothing is left behind")
    }

    @Test
    fun `a photo taken with the phone upright stays upright`() {
        // The file lies on its side and says so; the copy is already turned.
        val result = PhotoSaver.save(context, original("IMG_2.jpg", "image/jpeg", ExifInterface.ORIENTATION_ROTATE_90), PhotoEdit(light = PhotoLight(contrast = 20)))
        assertEquals(PixelSize(100, 200), result.size)
        val turn = ExifInterface(saved(result)).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_UNDEFINED)
        assertTrue(turn == ExifInterface.ORIENTATION_UNDEFINED || turn == ExifInterface.ORIENTATION_NORMAL)
    }

    @Test
    fun `screenshots stay PNG, exact and with their date`() {
        val result = PhotoSaver.save(context, original("Screenshot_1.png", "image/png"), edit)
        assertEquals("Screenshot_1_editado.png", result.media.displayName)
        assertEquals("image/png", result.media.mimeType)
        assertEquals(Color.BLUE, BitmapFactory.decodeFile(saved(result).path).getPixel(50, 10))
        assertNotNull(ExifInterface(saved(result)).getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL))
    }

    @Test
    fun `if it cannot be written nothing is left half done`() {
        val item = original("IMG_3.jpg", "image/jpeg")
        photos.full = true
        assertFailsWith<Exception> { PhotoSaver.save(context, item, edit) }
        assertTrue(photos.rows.isEmpty())
        assertEquals(0, EditorCache.dir(context).listFiles()?.size)
    }
}
