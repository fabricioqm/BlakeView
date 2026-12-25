package dev.blakeview.core.ui.actions

import android.content.res.Resources
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.DriveFileMove
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.LibraryAdd
import androidx.compose.material.icons.outlined.PhotoAlbum
import androidx.compose.material.icons.outlined.SdCard
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.blakeview.core.data.access.MediaAccess
import dev.blakeview.core.designsystem.component.ChoiceChip
import dev.blakeview.core.designsystem.component.accentCheckboxColors
import dev.blakeview.core.model.Album
import dev.blakeview.core.model.FileNames
import dev.blakeview.core.model.Folder
import dev.blakeview.core.model.FolderDestination
import dev.blakeview.core.model.MediaItem
import dev.blakeview.core.model.NameError
import dev.blakeview.core.ui.R
import dev.blakeview.core.ui.image.MediaThumbnail
import kotlinx.coroutines.flow.StateFlow
import androidx.compose.runtime.LaunchedEffect

fun nameErrorMessage(resources: Resources, error: NameError): String = resources.getString(
    when (error) {
        NameError.EMPTY -> R.string.error_name_empty
        NameError.INVALID_CHARACTERS -> R.string.error_name_invalid_chars
        NameError.TOO_LONG -> R.string.error_name_too_long
        NameError.RESERVED -> R.string.error_name_reserved
    },
)

/**
 * Confirmation before deleting. There is no trash, so this is the only chance to step back: it says
 * the files cannot be recovered and, for more than one, it also requires ticking a box (a whole
 * selection is easier to delete by mistake than the photo on screen). It also warns when Android will
 * ask several times ([questions]), or the second one looks like a mistake and gets cancelled.
 */
@Composable
fun DeleteConfirmDialog(
    count: Int,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    title: String = pluralStringResource(R.plurals.delete_permanent_title, count, count),
    text: String = stringResource(R.string.delete_permanent_text),
    questions: Int = LocalContext.current.let { remember(it, count) { androidQuestions(it, count) } },
) {
    val needsTick = count > 1
    var understood by rememberSaveable { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Outlined.DeleteForever, contentDescription = null) },
        iconContentColor = MaterialTheme.colorScheme.error,
        title = { Text(title, textAlign = TextAlign.Center) },
        text = {
            Column {
                Text(text)
                if (questions > 1) {
                    Spacer(Modifier.height(12.dp))
                    Text(pluralStringResource(R.plurals.delete_permanent_questions, questions, questions))
                    if (MediaAccess.isManageMediaSupported()) {
                        Spacer(Modifier.height(12.dp))
                        Text(stringResource(R.string.delete_permanent_manage))
                    }
                }
                if (needsTick) {
                    Spacer(Modifier.height(12.dp))
                    Row(
                        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small).clickable { understood = !understood },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(checked = understood, onCheckedChange = { understood = it }, colors = accentCheckboxColors())
                        Text(stringResource(R.string.delete_permanent_understood), style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                enabled = !needsTick || understood,
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
            ) {
                Text(stringResource(R.string.action_delete_permanently))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

/** Generic single text field dialog (new album, new folder name…). */
@Composable
fun NameDialog(
    title: String,
    initial: String = "",
    confirmLabel: String = stringResource(R.string.action_create),
    suffix: String? = null,
    extraContent: (@Composable () -> Unit)? = null,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val resources = LocalResources.current
    var value by remember { mutableStateOf(TextFieldValue(initial, TextRange(0, initial.length))) }
    val error = FileNames.validate(value.text)
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = value,
                    onValueChange = { value = it },
                    singleLine = true,
                    shape = MaterialTheme.shapes.medium,
                    suffix = suffix?.let { { Text(it) } },
                    isError = error != null && value.text.isNotEmpty(),
                    supportingText = if (error != null && value.text.isNotEmpty()) {
                        { Text(nameErrorMessage(resources, error)) }
                    } else null,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    modifier = Modifier.fillMaxWidth().focusRequester(focus),
                )
                extraContent?.invoke()
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(value.text.trim()) }, enabled = error == null) { Text(confirmLabel) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

@Composable
fun RenameDialog(item: MediaItem, onConfirm: (String) -> Unit, onDismiss: () -> Unit) {
    NameDialog(
        title = stringResource(R.string.action_rename),
        initial = item.nameWithoutExtension,
        confirmLabel = stringResource(R.string.action_save),
        suffix = item.extension.takeIf { it.isNotEmpty() }?.let { ".$it" },
        onConfirm = onConfirm,
        onDismiss = onDismiss,
    )
}

/** Destination chooser for move / copy, with "New folder". */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FolderPickerSheet(
    title: String,
    folders: StateFlow<List<Folder>>,
    onPick: (FolderDestination) -> Unit,
    onDismiss: () -> Unit,
) {
    val list by folders.collectAsStateWithLifecycle()
    var creating by rememberSaveable { mutableStateOf(false) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val volumes = remember(list) {
        (listOf(Folder.PRIMARY_VOLUME) + list.map { it.volumeName }).distinct()
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Text(
            title,
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
        )
        LazyColumn(Modifier.navigationBarsPadding()) {
            item {
                ListItem(
                    headlineContent = { Text(stringResource(R.string.picker_new_folder)) },
                    leadingContent = { PickerIcon(Icons.Outlined.CreateNewFolder) },
                    modifier = Modifier.clickable { creating = true },
                    colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                )
            }
            items(list, key = { it.bucketId }) { folder ->
                ListItem(
                    headlineContent = { Text(folder.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    supportingContent = {
                        Text(
                            folder.relativePath.trimEnd('/'),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    leadingContent = {
                        val cover = folder.cover
                        if (cover != null) {
                            MediaThumbnail(cover, Modifier.size(48.dp).clip(MaterialTheme.shapes.small), sizePx = 128)
                        } else {
                            PickerIcon(Icons.AutoMirrored.Outlined.DriveFileMove)
                        }
                    },
                    trailingContent = if (folder.isOnSdCard) {
                        { Icon(Icons.Outlined.SdCard, contentDescription = stringResource(R.string.volume_sd)) }
                    } else null,
                    modifier = Modifier.clickable {
                        onPick(FolderDestination(folder.volumeName, folder.relativePath))
                    },
                    colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                )
            }
        }
    }

    if (creating) {
        NewFolderDialog(
            volumes = volumes,
            onConfirm = { destination -> creating = false; onPick(destination) },
            onDismiss = { creating = false },
        )
    }
}

/** Android only allows photos/videos under these top-level folders. */
private val FOLDER_BASES = listOf("Pictures", "DCIM", "Movies")

@Composable
private fun NewFolderDialog(
    volumes: List<String>,
    onConfirm: (FolderDestination) -> Unit,
    onDismiss: () -> Unit,
) {
    var base by rememberSaveable { mutableStateOf(FOLDER_BASES.first()) }
    var volume by rememberSaveable { mutableStateOf(volumes.first()) }
    NameDialog(
        title = stringResource(R.string.picker_new_folder),
        extraContent = {
            Column {
                Text(stringResource(R.string.picker_new_folder_location), style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FOLDER_BASES.forEach { option ->
                        ChoiceChip(selected = base == option, onClick = { base = option }, label = option)
                    }
                }
                if (volumes.size > 1) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        volumes.forEach { option ->
                            ChoiceChip(
                                selected = volume == option,
                                onClick = { volume = option },
                                label = stringResource(
                                    if (option == Folder.PRIMARY_VOLUME) R.string.volume_internal else R.string.volume_sd,
                                ),
                            )
                        }
                    }
                }
                Text(
                    stringResource(R.string.picker_new_folder_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        onConfirm = { name -> onConfirm(FolderDestination(volume, FileNames.folderPath(base, name))) },
        onDismiss = onDismiss,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlbumPickerSheet(
    albums: StateFlow<List<Album>>,
    onPick: (Album) -> Unit,
    onCreate: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val list by albums.collectAsStateWithLifecycle()
    var creating by rememberSaveable { mutableStateOf(false) }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Text(
            stringResource(R.string.action_add_to_album),
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
        )
        LazyColumn(Modifier.navigationBarsPadding()) {
            item {
                ListItem(
                    headlineContent = { Text(stringResource(R.string.picker_new_album)) },
                    leadingContent = { PickerIcon(Icons.Outlined.LibraryAdd) },
                    modifier = Modifier.clickable { creating = true },
                    colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                )
            }
            items(list, key = { it.id }) { album ->
                ListItem(
                    headlineContent = { Text(album.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    supportingContent = { Text(pluralStringResource(R.plurals.item_count, album.itemCount, album.itemCount)) },
                    leadingContent = {
                        val cover = album.cover
                        if (cover != null) {
                            MediaThumbnail(cover, Modifier.size(48.dp).clip(MaterialTheme.shapes.small), sizePx = 128)
                        } else {
                            PickerIcon(Icons.Outlined.PhotoAlbum)
                        }
                    },
                    modifier = Modifier.clickable { onPick(album) },
                    colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                )
            }
        }
    }
    if (creating) {
        NameDialog(
            title = stringResource(R.string.picker_new_album),
            onConfirm = { creating = false; onCreate(it) },
            onDismiss = { creating = false },
        )
    }
}

@Composable
private fun PickerIcon(icon: androidx.compose.ui.graphics.vector.ImageVector) {
    Box(
        Modifier
            .size(48.dp)
            .clip(MaterialTheme.shapes.small)
            .background(MaterialTheme.colorScheme.secondaryContainer),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
    }
}
