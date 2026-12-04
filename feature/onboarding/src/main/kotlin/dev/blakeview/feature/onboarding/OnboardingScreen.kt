package dev.blakeview.feature.onboarding

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.NoAccounts
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.ViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.blakeview.core.data.access.AccessLevel
import dev.blakeview.core.data.access.MediaAccess
import dev.blakeview.core.data.settings.SettingsRepository
import dev.blakeview.core.data.sync.MediaIndexer
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class OnboardingViewModel @Inject constructor(
    private val settings: SettingsRepository,
    private val indexer: MediaIndexer,
) : ViewModel() {
    fun finish() {
        viewModelScope.launch { settings.setOnboardingCompleted() }
        indexer.requestSync()
    }
}

private enum class Step { WELCOME, ACCESS, MANAGE }

/**
 * First-run flow: privacy promise, media access and (optionally) "media management".
 * Also shown again if the user later revokes the photo permission ([permissionsOnly]).
 */
@Composable
fun OnboardingScreen(
    permissionsOnly: Boolean,
    onFinished: () -> Unit,
    viewModel: OnboardingViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    var step by rememberSaveable { mutableStateOf(if (permissionsOnly) Step.ACCESS else Step.WELCOME) }
    var denied by rememberSaveable { mutableStateOf(false) }

    fun finish() {
        viewModel.finish()
        onFinished()
    }

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (MediaAccess.accessLevel(context) == AccessLevel.NONE) {
            denied = true
        } else if (MediaAccess.isManageMediaSupported() && !MediaAccess.canManageMedia(context) && !permissionsOnly) {
            step = Step.MANAGE
        } else {
            finish()
        }
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        if (step == Step.ACCESS && denied && MediaAccess.accessLevel(context) != AccessLevel.NONE) finish()
        if (step == Step.MANAGE && MediaAccess.canManageMedia(context)) finish()
    }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        AnimatedContent(
            targetState = step,
            transitionSpec = { (slideInHorizontally { it / 4 } + fadeIn()) togetherWith fadeOut() },
            label = "onboarding",
            modifier = Modifier.safeDrawingPadding(),
        ) { current ->
            when (current) {
                Step.WELCOME -> StepLayout(
                    icon = Icons.Outlined.PhotoLibrary,
                    title = stringResource(R.string.onb_welcome_title),
                    text = stringResource(R.string.onb_welcome_text),
                    primary = stringResource(R.string.onb_start),
                    onPrimary = { step = Step.ACCESS },
                ) {
                    Promise(Icons.Outlined.WifiOff, stringResource(R.string.onb_promise_offline))
                    Promise(Icons.Outlined.CloudOff, stringResource(R.string.onb_promise_no_cloud))
                    Promise(Icons.Outlined.NoAccounts, stringResource(R.string.onb_promise_no_account))
                    Promise(Icons.Outlined.DeleteOutline, stringResource(R.string.onb_promise_trash))
                }
                Step.ACCESS -> StepLayout(
                    icon = Icons.Outlined.PhotoLibrary,
                    title = stringResource(R.string.onb_access_title),
                    text = stringResource(if (denied) R.string.onb_access_denied else R.string.onb_access_text),
                    primary = stringResource(if (denied) R.string.onb_open_settings else R.string.onb_allow),
                    onPrimary = {
                        if (denied) context.startActivity(MediaAccess.appSettingsIntent(context))
                        else launcher.launch(MediaAccess.readPermissions())
                    },
                    secondary = if (denied) stringResource(R.string.onb_retry) else null,
                    onSecondary = { launcher.launch(MediaAccess.readPermissions()) },
                )
                Step.MANAGE -> StepLayout(
                    icon = Icons.Outlined.AdminPanelSettings,
                    title = stringResource(R.string.onb_manage_title),
                    text = stringResource(R.string.onb_manage_text),
                    primary = stringResource(R.string.onb_manage_grant),
                    onPrimary = { MediaAccess.manageMediaSettingsIntent(context)?.let { context.startActivity(it) } },
                    secondary = stringResource(R.string.onb_not_now),
                    onSecondary = { finish() },
                )
            }
        }
    }
}

@Composable
private fun StepLayout(
    icon: ImageVector,
    title: String,
    text: String,
    primary: String,
    onPrimary: () -> Unit,
    secondary: String? = null,
    onSecondary: () -> Unit = {},
    extra: @Composable () -> Unit = {},
) {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 28.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(32.dp))
        Box(
            Modifier
                .size(96.dp)
                .background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(28.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(48.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer)
        }
        Spacer(Modifier.height(28.dp))
        Text(title, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
        Spacer(Modifier.height(12.dp))
        Text(
            text,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(24.dp))
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) { extra() }
        Spacer(Modifier.height(32.dp))
        Button(onClick = onPrimary, modifier = Modifier.fillMaxWidth().height(52.dp)) { Text(primary) }
        if (secondary != null) {
            Spacer(Modifier.height(8.dp))
            if (secondary.length > 14) {
                OutlinedButton(onClick = onSecondary, modifier = Modifier.fillMaxWidth().height(52.dp)) { Text(secondary) }
            } else {
                TextButton(onClick = onSecondary, modifier = Modifier.fillMaxWidth()) { Text(secondary) }
            }
        }
    }
}

@Composable
private fun Promise(icon: ImageVector, text: String) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(16.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium)
    }
}
