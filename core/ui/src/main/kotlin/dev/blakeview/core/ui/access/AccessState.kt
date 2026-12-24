package dev.blakeview.core.ui.access

import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import dev.blakeview.core.data.access.AccessLevel
import dev.blakeview.core.data.access.MediaAccess
import dev.blakeview.core.designsystem.component.InfoCard
import dev.blakeview.core.ui.R

/** Current media access level, re-checked every time the screen resumes. */
@Composable
fun rememberAccessLevel(): AccessLevel {
    val context = LocalContext.current
    var level by remember { mutableStateOf(MediaAccess.accessLevel(context)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { level = MediaAccess.accessLevel(context) }
    return level
}

/** Shown when Android 14+ only grants access to some selected photos. */
@Composable
fun LimitedAccessBanner(modifier: Modifier = Modifier, onChanged: () -> Unit = {}) {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { onChanged() }
    InfoCard(
        icon = Icons.Outlined.PhotoLibrary,
        title = stringResource(R.string.limited_access_title),
        text = stringResource(R.string.limited_access_text),
        modifier = modifier,
        action = {
            TextButton(onClick = { launcher.launch(MediaAccess.readPermissions()) }) {
                Text(stringResource(R.string.limited_access_action))
            }
            TextButton(onClick = { (context as? Activity)?.startActivity(MediaAccess.appSettingsIntent(context)) }) {
                Text(stringResource(R.string.open_settings))
            }
        },
    )
}
