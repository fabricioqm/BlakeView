package dev.blakeview.feature.viewer.editor

import android.content.Context
import java.io.File

/**
 * Private folder where an export is written before it is added to the gallery. The file is deleted
 * when the export ends; a crash or a forced stop could leave a copy of the video behind, so it is
 * also emptied when the app starts and when the editor opens.
 */
object EditorCache {
    internal fun dir(context: Context) = File(context.cacheDir, "editor")

    /** Deletes leftovers last written before [before], so an export that has just begun is safe. */
    fun clear(context: Context, before: Long = Long.MAX_VALUE) {
        dir(context).listFiles()?.forEach { if (it.lastModified() < before) it.delete() }
    }
}
