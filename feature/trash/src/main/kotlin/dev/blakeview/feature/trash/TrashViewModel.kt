package dev.blakeview.feature.trash

import android.content.Context
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.blakeview.core.data.access.MediaAccess
import dev.blakeview.core.data.operations.MediaActions
import dev.blakeview.core.data.repository.AlbumRepository
import dev.blakeview.core.data.repository.MediaRepository
import dev.blakeview.core.data.repository.TrashRepository
import dev.blakeview.core.data.settings.SettingsRepository
import dev.blakeview.core.model.GridEntry
import dev.blakeview.core.model.MediaItem
import dev.blakeview.core.model.TrashPolicy
import dev.blakeview.core.model.TrashedMedia
import dev.blakeview.core.model.UserSettings
import dev.blakeview.core.ui.actions.MediaBrowserViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

data class TrashUiState(
    val loaded: Boolean = false,
    val entries: List<GridEntry> = emptyList(),
    val byId: Map<Long, TrashedMedia> = emptyMap(),
    val totalSize: Long = 0,
    val settings: UserSettings = UserSettings(),
    /** Items past the app's auto-delete period, still waiting to be purged. */
    val expired: List<MediaItem> = emptyList(),
)

@HiltViewModel
class TrashViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    actions: MediaActions,
    mediaRepository: MediaRepository,
    albumRepository: AlbumRepository,
    trashRepository: TrashRepository,
    settingsRepository: SettingsRepository,
) : MediaBrowserViewModel(actions, mediaRepository, albumRepository) {

    private val trashed = trashRepository.observeTrash()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    override val items: StateFlow<List<MediaItem>> = trashed.map { list -> list.orEmpty().map { it.item } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val uiState: StateFlow<TrashUiState> = combine(trashed, settingsRepository.settings) { list, s ->
        val now = System.currentTimeMillis()
        val all = list.orEmpty()
        TrashUiState(
            loaded = list != null,
            entries = all.mapIndexed { index, t -> GridEntry.Media(t.item, index) },
            byId = all.associateBy { it.item.id },
            totalSize = all.sumOf { it.item.size },
            settings = s,
            expired = all.filter { TrashPolicy.isExpiredByApp(it.trashedAtMs, s.trashAutoDeleteDays, now) }.map { it.item },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TrashUiState())

    fun canManageMedia(): Boolean = MediaAccess.canManageMedia(context)

    fun restoreSelected() {
        val selected = selectedItems()
        if (selected.isNotEmpty()) actions.restore(selected)
        clearSelection()
    }

    fun deleteSelectedPermanently() {
        val selected = selectedItems()
        if (selected.isNotEmpty()) actions.deletePermanently(selected)
        clearSelection()
    }

    fun restoreAll() {
        actions.restore(items.value)
        clearSelection()
    }

    fun emptyTrash() {
        actions.deletePermanently(items.value)
        clearSelection()
    }

    fun purgeExpired() {
        val expired = uiState.value.expired
        if (expired.isNotEmpty()) actions.deletePermanently(expired)
    }
}
