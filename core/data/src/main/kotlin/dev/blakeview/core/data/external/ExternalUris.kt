package dev.blakeview.core.data.external

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.os.Environment
import java.io.File

/**
 * Which addresses BlakeView opens for other apps. The viewer is exported, so any app can send it
 * anything, and BlakeView reads it with its own permissions. Only these are accepted:
 * - `content://` from other apps, never from BlakeView's own providers;
 * - `file://` in the phone's shared storage or a memory card, once links and ".." are resolved.
 *   Never the app's private files (database, settings), under any of their paths.
 */
internal object ExternalUris {

    /** The address to open, or null when it is not accepted. */
    fun accept(context: Context, uri: Uri): Uri? = when (uri.scheme) {
        ContentResolver.SCHEME_CONTENT -> uri.takeIf { isOtherApp(context.packageName, it.authority) }
        // The resolved path is the one opened: a link changed after this check has no effect.
        ContentResolver.SCHEME_FILE -> sharedFile(uri.path)?.let(Uri::fromFile)
        else -> null
    }

    private fun isOtherApp(packageName: String, authority: String?): Boolean {
        // "10@authority" addresses the same provider for another user of the phone.
        val name = authority?.substringAfterLast('@').orEmpty()
        return name.isNotEmpty() && name != packageName && !name.startsWith("$packageName.")
    }

    private fun sharedFile(path: String?): File? {
        val file = path?.let { canonical(File(it)) } ?: return null
        return file.takeIf {
            listOfNotNull(canonical(Environment.getExternalStorageDirectory()), STORAGE_ROOT).any { root ->
                it.path.startsWith(root.path + File.separator)
            }
        }
    }

    private fun canonical(file: File): File? = runCatching { file.canonicalFile }.getOrNull()

    /** Every volume Android mounts for apps: internal storage, memory cards and USB drives. */
    private val STORAGE_ROOT = File("/storage")
}
