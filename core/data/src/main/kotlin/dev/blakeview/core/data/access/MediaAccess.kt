package dev.blakeview.core.data.access

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.MediaStore
import android.provider.Settings
import androidx.annotation.ChecksSdkIntAtLeast
import androidx.core.content.ContextCompat
import androidx.core.net.toUri

enum class AccessLevel {
    /** All photos and videos. */
    FULL,

    /** Android 14+: the user only allowed some selected photos. */
    PARTIAL,
    NONE,
}

/** Everything related to the permissions the gallery needs. */
object MediaAccess {

    /** Runtime permissions to request so the gallery can read every photo and video. */
    fun readPermissions(): Array<String> = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> arrayOf(
            Manifest.permission.READ_MEDIA_IMAGES,
            Manifest.permission.READ_MEDIA_VIDEO,
            Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED,
            Manifest.permission.ACCESS_MEDIA_LOCATION,
        )
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> arrayOf(
            Manifest.permission.READ_MEDIA_IMAGES,
            Manifest.permission.READ_MEDIA_VIDEO,
            Manifest.permission.ACCESS_MEDIA_LOCATION,
        )
        else -> arrayOf(
            Manifest.permission.READ_EXTERNAL_STORAGE,
            Manifest.permission.ACCESS_MEDIA_LOCATION,
        )
    }

    fun accessLevel(context: Context): AccessLevel = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> {
            val images = granted(context, Manifest.permission.READ_MEDIA_IMAGES)
            val videos = granted(context, Manifest.permission.READ_MEDIA_VIDEO)
            when {
                images && videos -> AccessLevel.FULL
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
                    granted(context, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED) -> AccessLevel.PARTIAL
                images || videos -> AccessLevel.PARTIAL
                else -> AccessLevel.NONE
            }
        }
        granted(context, Manifest.permission.READ_EXTERNAL_STORAGE) -> AccessLevel.FULL
        else -> AccessLevel.NONE
    }

    fun hasMediaLocation(context: Context): Boolean =
        granted(context, Manifest.permission.ACCESS_MEDIA_LOCATION)

    /** "Media management" special access (Android 12+): no confirmation dialog for each change. */
    fun canManageMedia(context: Context): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && MediaStore.canManageMedia(context)

    /** Whether Android deletes what the app asks for without a question of its own (same rules as Android's). */
    fun deletesSilently(context: Context): Boolean =
        canManageMedia(context) && accessLevel(context) == AccessLevel.FULL

    @ChecksSdkIntAtLeast(api = Build.VERSION_CODES.S)
    fun isManageMediaSupported(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    fun manageMediaSettingsIntent(context: Context): Intent? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Intent(Settings.ACTION_REQUEST_MANAGE_MEDIA, "package:${context.packageName}".toUri())
        } else {
            null
        }

    fun appSettingsIntent(context: Context): Intent =
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, "package:${context.packageName}".toUri())

    private fun granted(context: Context, permission: String) =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
}
