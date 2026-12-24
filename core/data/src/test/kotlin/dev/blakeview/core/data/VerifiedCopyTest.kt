package dev.blakeview.core.data.operations

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import androidx.core.net.toUri
import androidx.test.core.app.ApplicationProvider
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.io.IOException
import kotlin.random.Random
import kotlin.test.assertContentEquals
import kotlin.test.assertFailsWith

/** Stand-in for Android's media provider: each file is a real one, and it can misbehave. */
class FakeMediaProvider : ContentProvider() {
    /** Without the media location permission Android refuses to hand over the untouched file. */
    var hidesLocation = false

    /** What is really stored when the copy is read again (a full or failing memory card). */
    var damage: ((ByteArray) -> ByteArray)? = null

    fun file(uri: Uri) = File(context!!.cacheDir, "media-${uri.lastPathSegment}")

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        if (hidesLocation && MediaStore.getRequireOriginal(uri)) {
            throw UnsupportedOperationException("Caller must hold ACCESS_MEDIA_LOCATION permission to access original")
        }
        val file = file(uri)
        if (mode == "r") {
            if (uri.lastPathSegment == "target") damage?.let { file.writeBytes(it(file.readBytes())) }
            return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
        }
        return ParcelFileDescriptor.open(file, ParcelFileDescriptor.parseMode("rwt"))
    }

    override fun onCreate() = true
    override fun query(uri: Uri, p: Array<String>?, s: String?, a: Array<String>?, o: String?) = null
    override fun getType(uri: Uri) = null
    override fun insert(uri: Uri, values: ContentValues?) = null
    override fun delete(uri: Uri, s: String?, a: Array<String>?) = 0
    override fun update(uri: Uri, v: ContentValues?, s: String?, a: Array<String>?) = 0
}

/** After a move to the memory card the original is deleted for good, so the copy must be perfect. */
@RunWith(RobolectricTestRunner::class)
class VerifiedCopyTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val source = "content://media/external/images/media/source".toUri()
    private val target = "content://media/external/images/media/target".toUri()
    private val content = Random(1).nextBytes(700_000) // more than one buffer
    private lateinit var media: FakeMediaProvider

    @Before
    fun setUp() {
        media = Robolectric.buildContentProvider(FakeMediaProvider::class.java).create("media").get()
        media.file(source).writeBytes(content)
    }

    private fun copy(exact: Boolean) = VerifiedCopy(context.contentResolver).copy(source, target, exact)

    @Test
    fun `an exact copy passes`() {
        copy(exact = true)
        assertContentEquals(content, media.file(target).readBytes())
    }

    @Test
    fun `an empty file passes`() {
        media.file(source).writeBytes(ByteArray(0))
        copy(exact = true)
    }

    @Test
    fun `a copy cut short is refused`() {
        media.damage = { it.copyOf(it.size - 1) }
        assertFailsWith<IOException> { copy(exact = true) }
    }

    @Test
    fun `a copy with a single different byte is refused`() {
        media.damage = { bytes -> bytes.copyOf().also { it[500_000] = (it[500_000] + 1).toByte() } }
        assertFailsWith<IOException> { copy(exact = false) }
    }

    @Test
    fun `a move that would lose the location of the photo is refused, a copy is not`() {
        media.hidesLocation = true
        assertFailsWith<LocationHiddenException> { copy(exact = true) }
        copy(exact = false)
        assertContentEquals(content, media.file(target).readBytes())
    }
}
