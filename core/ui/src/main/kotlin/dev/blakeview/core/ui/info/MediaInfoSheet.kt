package dev.blakeview.core.ui.info

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.PersistableBundle
import android.widget.Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.blakeview.core.designsystem.component.SectionLabel
import dev.blakeview.core.model.MediaDetails
import dev.blakeview.core.model.MediaInfo
import dev.blakeview.core.ui.R

/** Technical details of a photo or video, from the library or sent by another app. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MediaInfoSheet(info: MediaInfo, onDismiss: () -> Unit) {
    val viewModel: InfoViewModel = hiltViewModel()
    val details by viewModel.details.collectAsStateWithLifecycle()
    LaunchedEffect(info.uri) { viewModel.load(info) }
    // Fully open from the start: half open, most of the details would look missing.
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        MediaInfoContent(info, details?.takeIf { it.first == info.uri }?.second)
    }
}

@Composable
internal fun MediaInfoContent(info: MediaInfo, details: MediaDetails?) {
    val context = LocalContext.current
    val sections = remember(context, info, details) { infoSections(context, info, details) }
    Column(
        Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 24.dp)
            .navigationBarsPadding(),
    ) {
        Text(info.name, style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = 16.dp))
        sections.forEach { section ->
            SectionLabel(section.title) {
                section.copyable?.let { coordinates ->
                    IconButton(onClick = { copyCoordinates(context, coordinates) }) {
                        Icon(Icons.Outlined.ContentCopy, contentDescription = stringResource(R.string.info_copy_coordinates))
                    }
                }
            }
            section.rows.forEach { (label, value) -> InfoRow(label, value) }
            section.note?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 5.dp),
                )
            }
        }
        HorizontalDivider(Modifier.padding(horizontal = 16.dp, vertical = 16.dp))
        Text(
            stringResource(R.string.info_privacy_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    // Read together by TalkBack: "Peso, 4,2 MB".
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 5.dp).semantics(mergeDescendants = true) {}) {
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(0.38f).padding(end = 12.dp),
        )
        Text(value, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(0.62f))
    }
}

private fun copyCoordinates(context: Context, text: String) {
    val clipboard = context.getSystemService(ClipboardManager::class.java)
    val clip = ClipData.newPlainText("coordinates", text)
    // Where a photo was taken is private: Android hides it in the clipboard preview and keyboards
    // that respect the mark do not keep it. (The constant exists since Android 13; older versions ignore it.)
    clip.description.extras = PersistableBundle().apply { putBoolean("android.content.extra.IS_SENSITIVE", true) }
    clipboard.setPrimaryClip(clip)
    Toast.makeText(context, context.getString(R.string.info_copied), Toast.LENGTH_SHORT).show()
}
