package dev.blakeview

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.blakeview.core.data.settings.SettingsRepository
import dev.blakeview.core.data.sync.MediaIndexer
import dev.blakeview.core.model.UserSettings
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

@HiltViewModel
class MainViewModel @Inject constructor(
    settingsRepository: SettingsRepository,
    private val indexer: MediaIndexer,
) : ViewModel() {

    /** null while the stored settings are being read (the splash screen stays visible). */
    val settings: StateFlow<UserSettings?> = settingsRepository.settings
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    fun onAccessChanged() = indexer.requestSync()
}
