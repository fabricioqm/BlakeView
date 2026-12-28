package dev.blakeview.feature.viewer

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.blakeview.core.data.operations.MediaActions
import dev.blakeview.core.data.repository.AlbumRepository
import dev.blakeview.core.data.repository.MediaRepository
import dev.blakeview.core.data.settings.SettingsRepository
import dev.blakeview.core.model.MediaItem
import dev.blakeview.core.model.MediaSource
import dev.blakeview.core.ui.actions.MediaBrowserViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class ViewerViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    actions: MediaActions,
    mediaRepository: MediaRepository,
    albumRepository: AlbumRepository,
    settingsRepository: SettingsRepository,
) : MediaBrowserViewModel(actions, mediaRepository, albumRepository) {

    private val route = savedStateHandle.toRoute<ViewerRoute>()
    val source: MediaSource = MediaSource.decode(route.source)
    val initialMediaId: Long = route.mediaId

    /** null until the first list arrives. */
    val loadedItems: StateFlow<List<MediaItem>?> = settingsRepository.settings
        .map { it.sort }
        .distinctUntilChanged()
        .flatMapLatest { sort -> mediaRepository.observe(source, sort) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    override val items: StateFlow<List<MediaItem>> = loadedItems.map { it.orEmpty() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
}
