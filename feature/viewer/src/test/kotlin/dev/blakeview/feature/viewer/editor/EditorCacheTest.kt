package dev.blakeview.feature.viewer.editor

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import kotlin.test.assertEquals

@RunWith(RobolectricTestRunner::class)
class EditorCacheTest {

    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun `starting the app deletes old leftovers but not an export that has just begun`() {
        EditorCache.clear(context) // the folder may not exist yet
        val dir = EditorCache.dir(context).apply { mkdirs() }
        val launchedAt = 1_700_000_000_000
        File(dir, "export-1.mp4").apply { writeText("old") }.setLastModified(launchedAt - 60_000)
        File(dir, "export-2.mp4").apply { writeText("new") }.setLastModified(launchedAt + 1_000)

        EditorCache.clear(context, before = launchedAt)
        assertEquals(listOf("export-2.mp4"), dir.list()?.toList())

        EditorCache.clear(context)
        assertEquals(0, dir.list()?.size)
    }
}
