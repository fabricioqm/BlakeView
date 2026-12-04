package dev.blakeview.feature.settings

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.blakeview.core.data.settings.SettingsRepository
import dev.blakeview.core.data.sync.MediaIndexer
import dev.blakeview.core.model.ThemeMode
import dev.blakeview.core.model.UserSettings
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val repository: SettingsRepository,
    private val indexer: MediaIndexer,
) : ViewModel() {

    val settings: StateFlow<UserSettings> = repository.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UserSettings())

    /** Runtime proof of the privacy guarantee: the installed app does not request INTERNET. */
    val requestsNetworkPermission: Boolean by lazy {
        val info = context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS)
        val requested = info.requestedPermissions.orEmpty()
        Manifest.permission.INTERNET in requested || Manifest.permission.ACCESS_NETWORK_STATE in requested
    }

    val versionName: String by lazy {
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull().orEmpty()
    }

    fun setThemeMode(mode: ThemeMode) = launch { repository.setThemeMode(mode) }
    fun setDynamicColor(enabled: Boolean) = launch { repository.setDynamicColor(enabled) }
    fun setPureBlack(enabled: Boolean) = launch { repository.setPureBlack(enabled) }
    fun setTrashEnabled(enabled: Boolean) = launch { repository.setTrashEnabled(enabled) }
    fun setAutoDeleteDays(days: Int) = launch { repository.setTrashAutoDeleteDays(days) }
    fun resync() = indexer.requestSync()

    private fun launch(block: suspend () -> Unit) {
        viewModelScope.launch { block() }
    }
}
