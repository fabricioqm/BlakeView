package dev.blakeview.core.ui.actions

import android.annotation.SuppressLint
import android.app.Activity
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Resources
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.blakeview.core.data.operations.ActionEvent
import dev.blakeview.core.data.operations.MediaRequestHost
import dev.blakeview.core.data.operations.OperationProgress
import dev.blakeview.core.data.operations.OperationReport
import dev.blakeview.core.data.operations.RenameResult
import dev.blakeview.core.data.repository.AlbumNameResult
import dev.blakeview.core.model.MediaItem
import dev.blakeview.core.model.info
import dev.blakeview.core.ui.R
import dev.blakeview.core.ui.info.MediaInfoSheet

/** Dialog currently open for a media action. */
sealed interface ActionDialog {
    data class Delete(val items: List<MediaItem>) : ActionDialog
    data class Move(val items: List<MediaItem>) : ActionDialog
    data class Copy(val items: List<MediaItem>) : ActionDialog
    data class AddToAlbum(val items: List<MediaItem>) : ActionDialog
    data class Rename(val item: MediaItem) : ActionDialog
    data class Info(val item: MediaItem) : ActionDialog
}

@Stable
class MediaActionsUiState {
    var dialog: ActionDialog? by mutableStateOf(null)
}

@Composable
fun rememberMediaActionsUiState(): MediaActionsUiState = remember { MediaActionsUiState() }

/**
 * Wires a [MediaBrowserViewModel] to the UI: launches Android's confirmation requests, shows the
 * result of each action as a snackbar, the progress of long copies, moves and deletions, the result of
 * a deletion that did not finish and the dialogs of [MediaActionsUiState].
 */
@Composable
fun MediaActionsLayer(
    viewModel: MediaBrowserViewModel,
    uiState: MediaActionsUiState,
    snackbarHostState: SnackbarHostState,
) {
    val resources = LocalResources.current
    MediaRequestEffect(viewModel.actions.requests)

    LaunchedEffect(viewModel) {
        viewModel.actions.events.collect { event ->
            val message = event.message(resources) ?: return@collect
            val long = event is ActionEvent.Deleted && event.count > 1
            snackbarHostState.showSnackbar(message, duration = if (long) SnackbarDuration.Long else SnackbarDuration.Short)
        }
    }

    val progress by viewModel.actions.progress.collectAsStateWithLifecycle()
    progress?.takeIf { it.kind == OperationProgress.Kind.COPY || it.kind == OperationProgress.Kind.MOVE }?.let {
        ProgressDialog(it)
    }
    DeleteProgressLayer(progress)

    val deleteSummary by viewModel.actions.deleteSummary.collectAsStateWithLifecycle()
    deleteSummary?.let { summary ->
        DeleteSummaryDialog(
            summary = summary,
            onRetry = { viewModel.delete(summary.remaining) },
            onClose = viewModel.actions::dismissDeleteSummary,
        )
    }

    when (val dialog = uiState.dialog) {
        null -> Unit
        is ActionDialog.Delete -> DeleteConfirmDialog(
            count = dialog.items.size,
            onConfirm = { viewModel.delete(dialog.items); uiState.dialog = null },
            onDismiss = { uiState.dialog = null },
        )
        is ActionDialog.Move -> FolderPickerSheet(
            title = stringResource(R.string.picker_move_title),
            folders = viewModel.pickerFolders,
            onPick = { viewModel.move(dialog.items, it); uiState.dialog = null },
            onDismiss = { uiState.dialog = null },
        )
        is ActionDialog.Copy -> FolderPickerSheet(
            title = stringResource(R.string.picker_copy_title),
            folders = viewModel.pickerFolders,
            onPick = { viewModel.copy(dialog.items, it); uiState.dialog = null },
            onDismiss = { uiState.dialog = null },
        )
        is ActionDialog.AddToAlbum -> AlbumPickerSheet(
            albums = viewModel.pickerAlbums,
            onPick = { viewModel.addToAlbum(dialog.items, it); uiState.dialog = null },
            onCreate = { name -> viewModel.createAlbumWith(name, dialog.items); uiState.dialog = null },
            onDismiss = { uiState.dialog = null },
        )
        is ActionDialog.Rename -> RenameDialog(
            item = dialog.item,
            onConfirm = { viewModel.rename(dialog.item, it); uiState.dialog = null },
            onDismiss = { uiState.dialog = null },
        )
        is ActionDialog.Info -> MediaInfoSheet(
            info = remember(dialog.item) { dialog.item.info() },
            onDismiss = { uiState.dialog = null },
        )
    }
}

/** Launches pending MediaStore requests (delete, favorite, write) and reports the result. */
@Composable
fun MediaRequestEffect(host: MediaRequestHost) {
    val pending by host.pending.collectAsStateWithLifecycle()
    var launchedId by rememberSaveable { mutableLongStateOf(-1L) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        host.pending.value?.let { host.onResult(it.id, result.resultCode == Activity.RESULT_OK) }
    }
    LaunchedEffect(pending) {
        val request = pending ?: return@LaunchedEffect
        if (request.id != launchedId) {
            launchedId = request.id
            runCatching { launcher.launch(IntentSenderRequest.Builder(request.sender).build()) }
                .onFailure { host.onResult(request.id, false) }
        }
    }
}

@Composable
private fun ProgressDialog(progress: OperationProgress) {
    AlertDialog(
        onDismissRequest = {},
        confirmButton = {},
        title = {
            Text(
                stringResource(
                    if (progress.kind == OperationProgress.Kind.COPY) R.string.progress_copying else R.string.progress_moving,
                ),
            )
        },
        text = {
            Column {
                LinearProgressIndicator(
                    progress = { if (progress.total == 0) 0f else progress.done.toFloat() / progress.total },
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    stringResource(R.string.progress_count, progress.done, progress.total),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        },
    )
}

private fun ActionEvent.message(res: Resources): String? {
    return when (this) {
        is ActionEvent.Deleted -> res.getQuantityString(R.plurals.event_deleted, count, count)
        is ActionEvent.FavoriteChanged -> if (favorite) {
            res.getQuantityString(R.plurals.event_favorited, count, count)
        } else {
            res.getQuantityString(R.plurals.event_unfavorited, count, count)
        }
        is ActionEvent.Moved -> withFailures(
            res,
            res.getQuantityString(R.plurals.event_moved, report.succeeded, report.succeeded, destination.displayName),
            report,
        )
        is ActionEvent.Copied -> withFailures(
            res,
            res.getQuantityString(R.plurals.event_copied, report.succeeded, report.succeeded, destination.displayName),
            report,
        )
        ActionEvent.Renamed -> res.getString(R.string.event_renamed)
        is ActionEvent.RenameFailed -> when (val r = result) {
            RenameResult.AlreadyExists -> res.getString(R.string.error_name_exists)
            is RenameResult.Invalid -> nameErrorMessage(res, r.error)
            is RenameResult.Failed -> res.getString(R.string.error_rename_failed)
            RenameResult.Ok -> null
        }
        is ActionEvent.AddedToAlbum -> res.getQuantityString(R.plurals.event_added_to_album, count, count, albumName)
        is ActionEvent.RemovedFromAlbum -> res.getQuantityString(R.plurals.event_removed_from_album, count, count)
        is ActionEvent.AlbumRejected -> when (val r = result) {
            AlbumNameResult.AlreadyExists -> res.getString(R.string.error_album_exists)
            is AlbumNameResult.Invalid -> nameErrorMessage(res, r.error)
            is AlbumNameResult.Ok -> null
        }
        ActionEvent.Declined -> res.getString(R.string.event_declined)
        is ActionEvent.Failed -> res.getString(R.string.event_failed, message ?: "")
    }
}

private fun withFailures(res: Resources, base: String, report: OperationReport): String {
    if (report.failed == 0) return base
    val reason = when {
        report.locationHidden -> R.string.error_location_hidden
        report.firstError?.contains("not allowed", ignoreCase = true) == true -> R.string.error_destination_not_allowed
        else -> null
    }
    return base + " · " + res.getQuantityString(R.plurals.event_failed_count, report.failed, report.failed) +
        reason?.let { " (" + res.getString(it) + ")" }.orEmpty()
}

/** Opens Android's share sheet. Only ever called after an explicit tap on "Share". */
fun shareMedia(context: Context, items: List<MediaItem>) {
    if (items.isEmpty()) return
    val uris = items.map { it.uri.toUri() }
    val mime = when {
        items.all { it.isVideo } -> if (items.size == 1) items[0].mimeType else "video/*"
        items.none { it.isVideo } -> if (items.size == 1) items[0].mimeType else "image/*"
        else -> "*/*"
    }
    val intent = if (uris.size == 1) {
        Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris[0])
    } else {
        Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
    }
    intent.type = mime
    intent.clipData = android.content.ClipData.newRawUri(null, uris[0]).apply {
        uris.drop(1).forEach { addItem(android.content.ClipData.Item(it)) }
    }
    intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    context.startActivity(Intent.createChooser(intent, context.getString(R.string.action_share)))
}

/** Opens a file in another app chosen by the user ("Open with…"). */
fun openWith(context: Context, item: MediaItem) = openUriWith(context, item.uri.toUri(), item.mimeType)

/** "Open with…" for any URI, e.g. a file received from another app. */
fun openUriWith(context: Context, uri: Uri, mimeType: String?) {
    val intent = Intent(Intent.ACTION_VIEW)
        .setDataAndType(uri, mimeType)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    val chooser = Intent.createChooser(intent, context.getString(R.string.action_open_with))
        .putExtra(Intent.EXTRA_EXCLUDE_COMPONENTS, ownViewers(context, intent))
    runCatching { context.startActivity(chooser) }
}

/** Shares any URI, e.g. a file received from another app. */
fun shareUri(context: Context, uri: Uri, mimeType: String?) {
    val intent = Intent(Intent.ACTION_SEND)
        .setType(mimeType ?: "*/*")
        .putExtra(Intent.EXTRA_STREAM, uri)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    intent.clipData = android.content.ClipData.newRawUri(null, uri)
    runCatching { context.startActivity(Intent.createChooser(intent, context.getString(R.string.action_share))) }
}

/**
 * BlakeView's own activities able to open [intent]. They are left out of "Open with…": choosing
 * BlakeView there would just reopen the same file instead of handing it to another app.
 */
// Only BlakeView's own package is queried, which is always visible: no <queries> needed.
@SuppressLint("QueryPermissionsNeeded")
private fun ownViewers(context: Context, intent: Intent): Array<ComponentName> {
    val own = Intent(intent).setPackage(context.packageName)
    val pm = context.packageManager
    val matches = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(own, PackageManager.ResolveInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(own, 0)
        }
    }.getOrDefault(emptyList())
    return matches.map { ComponentName(it.activityInfo.packageName, it.activityInfo.name) }.toTypedArray()
}

/** "Set as" wallpaper / contact photo, handled by the system. */
fun setAs(context: Context, item: MediaItem) {
    val intent = Intent(Intent.ACTION_ATTACH_DATA)
        .setDataAndType(item.uri.toUri(), item.mimeType)
        .putExtra("mimeType", item.mimeType)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    runCatching { context.startActivity(Intent.createChooser(intent, context.getString(R.string.action_set_as))) }
}

@Composable
fun selectedCountTitle(count: Int): String = pluralStringResource(R.plurals.selected_count, count, count)
