package dev.blakeview.feature.settings

import dev.blakeview.core.designsystem.component.HeaderButton
import dev.blakeview.core.designsystem.component.ScreenHeader
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.blakeview.core.data.access.AccessLevel
import dev.blakeview.core.data.access.MediaAccess
import dev.blakeview.core.designsystem.component.SectionCard
import dev.blakeview.core.designsystem.component.SectionTitle
import dev.blakeview.core.designsystem.component.cardRowColors
import dev.blakeview.core.designsystem.component.AccentSwitch
import dev.blakeview.core.designsystem.component.accentSegmentShape
import dev.blakeview.core.designsystem.component.accentSegmentedColors
import dev.blakeview.core.model.ThemeMode

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val background by viewModel.background.collectAsStateWithLifecycle()
    val context = LocalContext.current

    var access by remember { mutableStateOf(MediaAccess.accessLevel(context)) }
    var location by remember { mutableStateOf(MediaAccess.hasMediaLocation(context)) }
    var manageMedia by remember { mutableStateOf(MediaAccess.canManageMedia(context)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        val before = access
        access = MediaAccess.accessLevel(context)
        location = MediaAccess.hasMediaLocation(context)
        manageMedia = MediaAccess.canManageMedia(context)
        if (before != access) viewModel.resync()
    }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        access = MediaAccess.accessLevel(context)
        location = MediaAccess.hasMediaLocation(context)
        viewModel.resync()
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            ScreenHeader(
                title = stringResource(R.string.settings_title),
                navigationIcon = {
                    HeaderButton(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.settings_back), onBack)
                },
            )
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .consumeWindowInsets(padding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 32.dp),
        ) {
            // Appearance
            SectionTitle(stringResource(R.string.settings_appearance))
            SectionCard {
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                    ThemeMode.entries.forEachIndexed { index, mode ->
                        SegmentedButton(
                            selected = settings.themeMode == mode,
                            onClick = { viewModel.setThemeMode(mode) },
                            shape = accentSegmentShape(index, ThemeMode.entries.size),
                            colors = accentSegmentedColors(),
                        ) {
                            Text(
                                stringResource(
                                    when (mode) {
                                        ThemeMode.SYSTEM -> R.string.theme_system
                                        ThemeMode.LIGHT -> R.string.theme_light
                                        ThemeMode.DARK -> R.string.theme_dark
                                    },
                                ),
                            )
                        }
                    }
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    SwitchRow(
                        title = stringResource(R.string.settings_dynamic_color),
                        subtitle = stringResource(R.string.settings_dynamic_color_sub),
                        checked = settings.dynamicColor,
                        onCheckedChange = viewModel::setDynamicColor,
                    )
                }
                SwitchRow(
                    title = stringResource(R.string.settings_pure_black),
                    subtitle = stringResource(R.string.settings_pure_black_sub),
                    checked = settings.pureBlack,
                    onCheckedChange = viewModel::setPureBlack,
                )
            }

            // Gallery background
            SectionTitle(stringResource(R.string.settings_background))
            background?.let {
                BackgroundSection(
                    background = it,
                    onModeChange = viewModel::setBackgroundMode,
                    onChoose = viewModel::setFixedBackground,
                    onToggle = viewModel::toggleRandomBackground,
                    onOpenChange = viewModel::setBackgroundOnOpen,
                    onIntervalChange = viewModel::setBackgroundInterval,
                )
            }

            // Permissions
            SectionTitle(stringResource(R.string.settings_permissions))
            SectionCard {
                PermissionRow(
                    title = stringResource(R.string.perm_media),
                    granted = access == AccessLevel.FULL,
                    status = stringResource(
                        when (access) {
                            AccessLevel.FULL -> R.string.perm_media_full
                            AccessLevel.PARTIAL -> R.string.perm_media_partial
                            AccessLevel.NONE -> R.string.perm_media_none
                        },
                    ),
                    action = if (access != AccessLevel.FULL) {
                        { permissionLauncher.launch(MediaAccess.readPermissions()) }
                    } else null,
                )
                PermissionRow(
                    title = stringResource(R.string.perm_location),
                    granted = location,
                    status = stringResource(if (location) R.string.perm_location_on else R.string.perm_location_off),
                    action = if (!location) {
                        { context.startActivity(MediaAccess.appSettingsIntent(context)) }
                    } else null,
                )
                if (MediaAccess.isManageMediaSupported()) {
                    PermissionRow(
                        title = stringResource(R.string.perm_manage),
                        granted = manageMedia,
                        status = stringResource(if (manageMedia) R.string.perm_manage_on else R.string.perm_manage_off),
                        action = {
                            MediaAccess.manageMediaSettingsIntent(context)?.let { context.startActivity(it) }
                        },
                    )
                }
            }

            // Privacy
            SectionTitle(stringResource(R.string.settings_privacy))
            SectionCard {
                PrivacyRow(
                    stringResource(
                        if (viewModel.requestsNetworkPermission) R.string.privacy_network_bad else R.string.privacy_network_ok,
                    ),
                    ok = !viewModel.requestsNetworkPermission,
                )
                PrivacyRow(stringResource(R.string.privacy_no_account), ok = true)
                PrivacyRow(stringResource(R.string.privacy_no_tracking), ok = true)
                PrivacyRow(stringResource(R.string.privacy_no_backup), ok = true)
                PrivacyRow(stringResource(R.string.privacy_share), ok = true)
                PrivacyRow(stringResource(R.string.privacy_no_copies), ok = true)
            }

            SectionTitle(stringResource(R.string.settings_about))
            SectionCard {
                ListItem(
                    headlineContent = { Text(stringResource(R.string.about_app, viewModel.versionName)) },
                    supportingContent = { Text(stringResource(R.string.about_text)) },
                    colors = cardRowColors(),
                )
            }
        }
    }
}

@Composable
private fun SwitchRow(title: String, subtitle: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = { Text(subtitle) },
        trailingContent = { AccentSwitch(checked = checked, onCheckedChange = onCheckedChange) },
        colors = cardRowColors(),
    )
}

@Composable
private fun PermissionRow(title: String, granted: Boolean, status: String, action: (() -> Unit)?) {
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = { Text(status) },
        leadingContent = {
            Icon(
                if (granted) Icons.Outlined.CheckCircle else Icons.Outlined.ErrorOutline,
                contentDescription = null,
                tint = if (granted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
            )
        },
        trailingContent = action?.let { { TextButton(onClick = it) { Text(stringResource(R.string.perm_manage_action)) } } },
        colors = cardRowColors(),
    )
}

@Composable
private fun PrivacyRow(text: String, ok: Boolean) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            if (ok) Icons.Outlined.CheckCircle else Icons.Outlined.ErrorOutline,
            contentDescription = null,
            tint = if (ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
        )
        Text(text, style = MaterialTheme.typography.bodyMedium)
    }
}
