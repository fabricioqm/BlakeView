package dev.blakeview.core.ui.actions

import android.content.Context
import android.content.res.Resources
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.blakeview.core.data.access.MediaAccess
import dev.blakeview.core.data.operations.DeleteSummary
import dev.blakeview.core.data.operations.OperationProgress
import dev.blakeview.core.model.DeleteBatches
import dev.blakeview.core.ui.R
import kotlinx.coroutines.delay

/** Progress of deleting several files. Quick deletions end before it appears. */
@Composable
internal fun DeleteProgressLayer(progress: OperationProgress?) {
    val current = progress?.takeIf { it.kind == OperationProgress.Kind.DELETE && it.total > 1 }
    val deleting = current != null
    var visible by remember(deleting) { mutableStateOf(false) }
    LaunchedEffect(deleting) {
        if (deleting) {
            delay(SHOW_AFTER_MS)
            visible = true
        }
    }
    if (visible && current != null) DeleteProgressDialog(current)
}

@Composable
internal fun DeleteProgressDialog(progress: OperationProgress) {
    AlertDialog(
        onDismissRequest = {},
        confirmButton = {},
        icon = { Icon(Icons.Outlined.DeleteForever, contentDescription = null) },
        iconContentColor = MaterialTheme.colorScheme.error,
        title = { Text(stringResource(R.string.progress_deleting)) },
        text = {
            KeepScreenOn()
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (progress.done == 0 || progress.finishing) {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                } else {
                    LinearProgressIndicator(
                        progress = { progress.done.toFloat() / progress.total },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Text(
                    stringResource(
                        R.string.progress_count_percent,
                        progress.done,
                        progress.total,
                        progress.done * 100 / progress.total,
                    ),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(progress.detail(LocalResources.current), style = MaterialTheme.typography.bodyMedium)
                if (!progress.finishing) {
                    Text(stringResource(R.string.progress_keep_open), style = MaterialTheme.typography.bodySmall)
                }
            }
        },
    )
}

/** Exact result of a deletion that did not finish: how many files are gone and how many are still there. */
@Composable
internal fun DeleteSummaryDialog(summary: DeleteSummary, onRetry: () -> Unit, onClose: () -> Unit) {
    val left = summary.remaining.size
    AlertDialog(
        onDismissRequest = onClose,
        icon = { Icon(Icons.Outlined.Info, contentDescription = null) },
        title = {
            Text(
                if (summary.deleted == 0) {
                    stringResource(R.string.delete_summary_none)
                } else {
                    stringResource(R.string.delete_summary_some, summary.deleted, summary.total)
                },
                textAlign = TextAlign.Center,
            )
        },
        text = {
            Text(
                stringResource(if (summary.cancelled) R.string.delete_summary_stopped else R.string.delete_summary_refused) +
                    " " + pluralStringResource(R.plurals.delete_summary_left, left, left),
            )
        },
        confirmButton = {
            TextButton(
                onClick = onRetry,
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
            ) {
                Text(stringResource(if (summary.deleted == 0) R.string.delete_summary_retry else R.string.delete_summary_continue))
            }
        },
        dismissButton = { TextButton(onClick = onClose) { Text(stringResource(R.string.action_close)) } },
    )
}

/** How many times Android will ask for permission to delete [count] files; 0 when it will not ask. */
internal fun androidQuestions(context: Context, count: Int): Int =
    if (MediaAccess.deletesSilently(context)) 0 else DeleteBatches.questions(count)

private fun OperationProgress.detail(res: Resources): String {
    val asking = question
    val left = leftMs
    return when {
        finishing -> res.getString(R.string.progress_finishing)
        asking != null && asking.of > 1 -> res.getString(R.string.progress_asking_part, asking.number, asking.of)
        asking != null -> res.getString(R.string.progress_asking)
        left == null -> res.getString(R.string.progress_estimating)
        else -> timeLeft(res, left)
    }
}

/** Rounded up, in steps of 5 seconds, so that it does not jump with every request. */
internal fun timeLeft(res: Resources, ms: Long): String {
    val seconds = ((ms + 4_999) / 5_000 * 5).toInt()
    if (seconds <= 5) return res.getString(R.string.progress_left_moment)
    if (seconds < 60) return res.getQuantityString(R.plurals.progress_left_seconds, seconds, seconds)
    val minutes = (seconds + 59) / 60
    return res.getQuantityString(R.plurals.progress_left_minutes, minutes, minutes)
}

/** Android pauses the app when the screen turns off, and the deletion with it. */
@Composable
private fun KeepScreenOn() {
    val view = LocalView.current
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
}

private const val SHOW_AFTER_MS = 300L
