package dev.blakeview.feature.albums

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.blakeview.core.data.di.DefaultDispatcher
import dev.blakeview.core.data.operations.MediaActions
import dev.blakeview.core.data.repository.AlbumNameResult
import dev.blakeview.core.data.repository.AlbumRepository
import dev.blakeview.core.data.repository.MediaRepository
import dev.blakeview.core.data.settings.SettingsRepository
import dev.blakeview.core.model.FileNames
import dev.blakeview.core.model.FolderDestination
import dev.blakeview.core.model.GridEntry
import dev.blakeview.core.model.GroupBy
import dev.blakeview.core.model.MediaItem
import dev.blakeview.core.model.MediaSource
import dev.blakeview.core.model.SortOrder
import dev.blakeview.core.model.TimelineGrouping
import dev.blakeview.core.model.UserSettings
import dev.blakeview.core.ui.actions.MediaBrowserViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class CollectionUiState(
    val loaded: Boolean = false,
    val title: String = "",
    val entries: List<GridEntry> = emptyList(),
    val itemCount: Int = 0,
    val settings: UserSettings = UserSettings(),
)

/** Grid for a folder, a virtual album, favorites or an automatic category. */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class CollectionViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    actions: MediaActions,
    mediaRepository: MediaRepository,
    private val albumRepository: AlbumRepository,
    private val settingsRepository: SettingsRepository,
    @DefaultDispatcher defaultDispatcher: CoroutineDispatcher,
) : MediaBrowserViewModel(actions, mediaRepository, albumRepository) {

    private val route = savedStateHandle.toRoute<CollectionRoute>()
    val source: MediaSource = MediaSource.decode(route.source)
    val albumId: Long? = (source as? MediaSource.Album)?.albumId
    val isFolder: Boolean = source is MediaSource.Folder

    private val settings = settingsRepository.settings.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val loadedItems: StateFlow<List<MediaItem>?> = settings.filterNotNull()
        .map { it.sort }
        .distinctUntilChanged()
        .flatMapLatest { mediaRepository.observe(source, it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    override val items: StateFlow<List<MediaItem>> = loadedItems.map { it.orEmpty() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val title: Flow<String> = albumId?.let { id ->
        albumRepository.observeAlbumName(id).map { it ?: route.title }
    } ?: flowOf(route.title)

    val uiState: StateFlow<CollectionUiState> = combine(loadedItems, settings.filterNotNull(), title) { list, s, t ->
        CollectionUiState(
            loaded = list != null,
            title = t,
            entries = TimelineGrouping.buildEntries(list.orEmpty(), s.groupBy, s.sort.field),
            itemCount = list?.size ?: 0,
            settings = s,
        )
    }
        .flowOn(defaultDispatcher)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CollectionUiState(title = route.title))

    private val _albumMessages = MutableSharedFlow<AlbumNameResult>(extraBufferCapacity = 4)
    val albumMessages: SharedFlow<AlbumNameResult> = _albumMessages

    fun setColumns(columns: Int) = viewModelScope.launch { settingsRepository.setGridColumns(columns) }
    fun setGroupBy(groupBy: GroupBy) = viewModelScope.launch { settingsRepository.setGroupBy(groupBy) }
    fun setSort(order: SortOrder) = viewModelScope.launch { settingsRepository.setSort(order) }

    // Album management

    fun removeSelectedFromAlbum() {
        val id = albumId ?: return
        actions.removeFromAlbum(id, selectedItems())
        clearSelection()
    }

    fun useSelectedAsCover() {
        val id = albumId ?: return
        val item = selectedItems().singleOrNull() ?: return
        viewModelScope.launch { albumRepository.setCover(id, item.id) }
        clearSelection()
    }

    fun renameAlbum(name: String) {
        val id = albumId ?: return
        viewModelScope.launch { _albumMessages.emit(albumRepository.rename(id, name)) }
    }

    /** Runs to completion even if the screen is closed right away. */
    fun deleteAlbum() {
        val id = albumId ?: return
        viewModelScope.launch(NonCancellable) { albumRepository.delete(id) }
    }

    // Folder management (real folders: every file is moved)

    /**
     * Renaming a folder moves all its files to a sibling folder with the new name.
     * [onDone] receives true when the folder ended up empty (everything was moved).
     */
    fun renameFolder(newName: String, onDone: (Boolean) -> Unit) {
        val all = items.value
        val first = all.firstOrNull() ?: return
        val parent = first.relativePath.trimEnd('/').substringBeforeLast('/', missingDelimiterValue = "")
        val base = if (parent.isEmpty()) "Pictures" else parent
        val job = actions.move(all, FolderDestination(first.volumeName, FileNames.folderPath(base, newName)))
        viewModelScope.launch {
            job.join()
            onDone(items.value.isEmpty())
        }
    }

    /** Sends every file of the folder to the trash (or deletes them if the trash is disabled). */
    fun deleteFolderContents() {
        delete(items.value)
    }
}
