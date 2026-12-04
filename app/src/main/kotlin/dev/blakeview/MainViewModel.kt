package dev.blakeview

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.blakeview.core.data.access.AccessLevel
import dev.blakeview.core.data.access.MediaAccess
import dev.blakeview.core.data.operations.MediaRequestHost
import dev.blakeview.core.data.operations.MediaWriter
import dev.blakeview.core.data.repository.TrashRepository
import dev.blakeview.core.data.settings.SettingsRepository
import dev.blakeview.core.data.sync.MediaIndexer
import dev.blakeview.core.model.UserSettings
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class MainViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    settingsRepository: SettingsRepository,
    private val indexer: MediaIndexer,
    private val trashRepository: TrashRepository,
    private val writer: MediaWriter,
) : ViewModel() {

    /** null while the stored settings are being read (the splash screen stays visible). */
    val settings: StateFlow<UserSettings?> = settingsRepository.settings
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** Used for the silent trash clean-up (approved automatically with "media management"). */
    val requests = MediaRequestHost()

    private var maintenanceDone = false

    fun onAccessChanged() = indexer.requestSync()

    /**
     * Purges trash items older than the user's auto-delete period. It only runs automatically when
     * the app has "media management" access, because otherwise Android would show a confirmation
     * dialog at startup; in that case the trash screen offers the clean-up instead.
     */
    fun runTrashMaintenance() {
        if (maintenanceDone) return
        maintenanceDone = true
        viewModelScope.launch {
            if (MediaAccess.accessLevel(context) == AccessLevel.NONE || !MediaAccess.canManageMedia(context)) return@launch
            indexer.state.first { it.completedSyncs >= 1 && !it.running }
            val expired = trashRepository.itemsExpiredByApp().map { it.item }
            if (expired.isEmpty()) return@launch
            runCatching {
                if (requests.launchAll(writer.deleteRequests(expired))) writer.afterDeleted(expired)
            }.onFailure { Log.w("MainViewModel", "Trash maintenance failed", it) }
        }
    }
}
