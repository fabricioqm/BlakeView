package dev.blakeview.feature.viewer

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.blakeview.core.data.details.MediaDetailsLoader
import dev.blakeview.core.data.operations.MediaActions
import dev.blakeview.core.data.repository.AlbumRepository
import dev.blakeview.core.data.repository.MediaRepository
import dev.blakeview.core.data.settings.SettingsRepository
import dev.blakeview.core.model.MediaDetails
import dev.blakeview.core.model.MediaItem
import dev.blakeview.core.model.MediaSource
import dev.blakeview.core.ui.actions.MediaBrowserViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class ViewerViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    actions: MediaActions,
    mediaRepository: MediaRepository,
    albumRepository: AlbumRepository,
    settingsRepository: SettingsRepository,
    private val detailsLoader: MediaDetailsLoader,
) : MediaBrowserViewModel(actions, mediaRepository, albumRepository) {

    private val route = savedStateHandle.toRoute<ViewerRoute>()
    val source: MediaSource = MediaSource.decode(route.source)
    val initialMediaId: Long = route.mediaId
    val isTrash: Boolean = source == MediaSource.Trash

    /** null until the first list arrives. */
    val loadedItems: StateFlow<List<MediaItem>?> = settingsRepository.settings
        .map { it.sort }
        .distinctUntilChanged()
        .flatMapLatest { sort -> mediaRepository.observe(source, sort) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    override val items: StateFlow<List<MediaItem>> = loadedItems.map { it.orEmpty() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _details = MutableStateFlow<Pair<Long, MediaDetails>?>(null)
    val details: StateFlow<Pair<Long, MediaDetails>?> = _details.asStateFlow()

    fun loadDetails(item: MediaItem) {
        if (_details.value?.first == item.id) return
        viewModelScope.launch { _details.value = item.id to detailsLoader.load(item) }
    }

    fun restore(item: MediaItem) {
        actions.restore(listOf(item))
    }

    fun deletePermanently(item: MediaItem) {
        actions.deletePermanently(listOf(item))
    }
}
