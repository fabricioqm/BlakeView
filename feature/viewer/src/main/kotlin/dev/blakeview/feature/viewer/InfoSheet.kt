package dev.blakeview.feature.viewer

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.PersistableBundle
import android.widget.Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.SdStorage
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.blakeview.core.model.Folder
import dev.blakeview.core.model.MediaDetails
import dev.blakeview.core.model.MediaItem
import dev.blakeview.core.ui.format.Formats
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun InfoSheet(item: MediaItem, details: MediaDetails?, onDismiss: () -> Unit) {
    val context = LocalContext.current
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState()) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .padding(bottom = 24.dp)
                .navigationBarsPadding(),
        ) {
            Text(item.displayName, style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.size(16.dp))

            InfoRow(
                Icons.Outlined.CalendarToday,
                Formats.dateTime(item.dateTakenMs),
                stringResource(R.string.info_modified, Formats.dateTime(item.dateModifiedMs)),
            )
            InfoRow(
                if (item.isVideo) Icons.Outlined.Movie else Icons.Outlined.Image,
                listOfNotNull(
                    Formats.resolution(item.displayWidth, item.displayHeight),
                    if (!item.isVideo) Formats.megapixels(item.width, item.height) else null,
                    Formats.size(context, item.size),
                ).joinToString("  ·  "),
                listOfNotNull(
                    item.extension.uppercase().ifEmpty { null },
                    item.mimeType,
                    if (item.isVideo) Formats.duration(item.durationMs) else null,
                    details?.frameRate?.let { "%.0f fps".format(it) },
                    details?.bitrate?.let { "%.1f Mbps".format(it / 1_000_000.0) },
                ).joinToString("  ·  "),
            )
            InfoRow(
                if (item.volumeName == Folder.PRIMARY_VOLUME) Icons.Outlined.Folder else Icons.Outlined.SdStorage,
                item.relativePath.trimEnd('/').ifEmpty { "/" },
                stringResource(
                    if (item.volumeName == Folder.PRIMARY_VOLUME) R.string.info_internal_storage else R.string.info_sd_card,
                ),
            )

            if (details != null && !item.isVideo && (details.camera != null || details.aperture != null)) {
                InfoRow(
                    Icons.Outlined.CameraAlt,
                    details.camera ?: stringResource(R.string.info_camera_unknown),
                    listOfNotNull(
                        details.aperture?.let { "ƒ/" + "%.1f".format(Locale.US, it) },
                        details.exposureTimeSeconds?.let(::exposure),
                        details.iso?.let { "ISO $it" },
                        details.focalLengthMm?.let { "${it.roundToInt()} mm" },
                        details.flashFired?.let { stringResource(if (it) R.string.info_flash_on else R.string.info_flash_off) },
                    ).joinToString("  ·  ").ifEmpty { null },
                )
            }

            when {
                details == null -> Unit
                details.hasLocation -> {
                    val coords = "%.6f, %.6f".format(Locale.US, details.latitude, details.longitude)
                    InfoRow(
                        Icons.Outlined.LocationOn,
                        coords,
                        details.altitudeMeters?.let { stringResource(R.string.info_altitude, it.roundToInt()) },
                        trailing = {
                            IconButton(onClick = { copyToClipboard(context, coords) }) {
                                Icon(Icons.Outlined.ContentCopy, contentDescription = stringResource(R.string.info_copy_coordinates))
                            }
                        },
                    )
                }
                !details.locationAccessible -> InfoRow(
                    Icons.Outlined.LocationOn,
                    stringResource(R.string.info_location_permission),
                    null,
                )
            }

            HorizontalDivider(Modifier.padding(vertical = 12.dp))
            Text(
                stringResource(R.string.info_privacy_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun InfoRow(
    icon: ImageVector,
    title: String,
    subtitle: String?,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(20.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (!subtitle.isNullOrEmpty()) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        trailing?.invoke()
    }
}

private fun exposure(seconds: Double): String =
    if (seconds >= 1) "%.1f s".format(Locale.US, seconds) else "1/${(1 / seconds).roundToInt()} s"

private fun copyToClipboard(context: Context, text: String) {
    val clipboard = context.getSystemService(ClipboardManager::class.java)
    val clip = ClipData.newPlainText("coordinates", text)
    // Where a photo was taken is private: Android hides it in the clipboard preview and keyboards
    // that respect the mark do not keep it. (The constant exists since Android 13; older versions ignore it.)
    clip.description.extras = PersistableBundle().apply { putBoolean("android.content.extra.IS_SENSITIVE", true) }
    clipboard.setPrimaryClip(clip)
    Toast.makeText(context, context.getString(R.string.info_copied), Toast.LENGTH_SHORT).show()
}
