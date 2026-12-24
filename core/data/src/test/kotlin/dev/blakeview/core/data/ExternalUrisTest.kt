package dev.blakeview.core.data.external

import android.content.Context
import android.net.Uri
import android.os.Environment
import androidx.core.net.toUri
import androidx.test.core.app.ApplicationProvider
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Any app can ask the viewer to open anything: only other apps' content and shared files pass. */
@RunWith(RobolectricTestRunner::class)
class ExternalUrisTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val shared = Environment.getExternalStorageDirectory().canonicalFile

    private fun accept(uri: Uri) = ExternalUris.accept(context, uri)

    @Test
    fun `content from other apps is accepted as it is`() {
        listOf(
            "content://media/external/images/media/42",
            "content://com.whatsapp.provider.media/item/7",
            "content://10@media/external/video/media/3",
        ).forEach { assertEquals(it, accept(it.toUri())?.toString()) }
    }

    @Test
    fun `files in shared storage are accepted`() {
        val photo = File(shared, "DCIM/Camera/con espacio.jpg")
        assertEquals(Uri.fromFile(photo), accept(Uri.fromFile(photo)))
        assertEquals(Uri.fromFile(photo), accept(Uri.fromFile(File(shared, "DCIM/../DCIM/Camera/con espacio.jpg"))))
    }

    @Test
    fun `the app's private files are refused under any path`() {
        val database = File(context.dataDir, "databases/blakeview.db")
        listOf(
            Uri.fromFile(database),
            Uri.fromFile(File(shared, "../".repeat(30) + database.canonicalPath.substringAfter(":"))),
            "file:///data/data/dev.blakeview/databases/blakeview.db".toUri(),
            "file:///data/user/0/dev.blakeview/files/datastore/settings.preferences_pb".toUri(),
            "file:///data/user_de/0/dev.blakeview/x.jpg".toUri(),
            "file:///proc/self/maps".toUri(),
        ).forEach { assertNull(accept(it), "$it") }
    }

    @Test
    fun `a folder that only starts like the shared one is refused`() =
        assertNull(accept(Uri.fromFile(File(shared.path + "-other/photo.jpg"))))

    @Test
    fun `the app's own providers are refused`() {
        val own = context.packageName
        listOf("content://$own/x", "content://$own.androidx-startup/x", "content://0@$own.files/x").forEach {
            assertNull(accept(it.toUri()), it)
        }
    }

    @Test
    fun `other kinds of address are refused`() {
        listOf(
            "http://example.com/a.jpg", "https://example.com/a.mp4", "rtsp://example.com/a", "data:image/png;base64,AAAA",
            "android.resource://dev.blakeview/drawable/x", "asset:///x.jpg", "/storage/emulated/0/x.jpg", "content:", "file:", "",
        ).forEach { assertNull(accept(it.toUri()), it) }
    }
}
