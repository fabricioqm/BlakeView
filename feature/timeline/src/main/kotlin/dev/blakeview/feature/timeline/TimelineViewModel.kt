package dev.blakeview.feature.timeline

import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.blakeview.core.data.di.DefaultDispatcher
import dev.blakeview.core.data.operations.MediaActions
import dev.blakeview.core.data.repository.AlbumRepository
import dev.blakeview.core.data.repository.MediaRepository
import dev.blakeview.core.data.settings.BackgroundRotation
import dev.blakeview.core.data.settings.SettingsRepository
import dev.blakeview.core.data.sync.MediaIndexer
import dev.blakeview.core.model.BackgroundMode
import dev.blakeview.core.model.GalleryPicture
import dev.blakeview.core.model.GridEntry
import dev.blakeview.core.model.GroupBy
import dev.blakeview.core.model.MediaFilter
import dev.blakeview.core.model.MediaItem
import dev.blakeview.core.model.MediaSource
import dev.blakeview.core.model.SortOrder
import dev.blakeview.core.model.TimelineGrouping
import dev.blakeview.core.model.UserSettings
import dev.blakeview.core.ui.actions.MediaBrowserViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class TimelineUiState(
    val loaded: Boolean = false,
    val entries: List<GridEntry> = emptyList(),
    val itemCount: Int = 0,
    val totalSize: Long = 0,
    val filter: MediaFilter = MediaFilter.ALL,
    val settings: UserSettings = UserSettings(),
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class TimelineViewModel @Inject constructor(
    actions: MediaActions,
    mediaRepository: MediaRepository,
    albumRepository: AlbumRepository,
    private val settingsRepository: SettingsRepository,
    backgroundRotation: BackgroundRotation,
    indexer: MediaIndexer,
    @DefaultDispatcher defaultDispatcher: CoroutineDispatcher,
) : MediaBrowserViewModel(actions, mediaRepository, albumRepository) {

    private val filter = MutableStateFlow(MediaFilter.ALL)
    private val settings = settingsRepository.settings
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val sort = settings.filterNotNull().map { it.sort }.distinctUntilChanged()

    private val loadedItems: StateFlow<List<MediaItem>?> = combine(filter, sort) { f, s -> f to s }
        .flatMapLatest { (f, s) -> mediaRepository.observe(MediaSource.Timeline(f), s) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    override val items: StateFlow<List<MediaItem>> = loadedItems.map { it.orEmpty() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val uiState: StateFlow<TimelineUiState> = combine(
        loadedItems,
        settings.filterNotNull(),
        filter,
    ) { list, s, f ->
        TimelineUiState(
            loaded = list != null,
            entries = TimelineGrouping.buildEntries(list.orEmpty(), s.groupBy, s.sort.field),
            itemCount = list?.size ?: 0,
            totalSize = list?.sumOf { it.size } ?: 0,
            filter = f,
            settings = s,
        )
    }
        .flowOn(defaultDispatcher)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TimelineUiState())

    /** Whether a picture goes behind the gallery: the screen then leaves room to see it. */
    val hasBackground: StateFlow<Boolean> = settingsRepository.background.map { it.mode != BackgroundMode.NONE }
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    /** Picture behind the gallery, if any; it changes on its own only while the gallery is on screen. */
    val background: StateFlow<GalleryPicture?> = backgroundRotation.background.map { it.picture }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val indexState = indexer.state

    /** Source the viewer pages through when an item is opened from this screen. */
    val source: MediaSource get() = MediaSource.Timeline(filter.value)

    val currentFilter = filter.asStateFlow()

    fun setFilter(value: MediaFilter) {
        filter.value = value
        clearSelection()
    }

    fun setColumns(columns: Int) = viewModelScope.launch { settingsRepository.setGridColumns(columns) }
    fun setGroupBy(groupBy: GroupBy) = viewModelScope.launch { settingsRepository.setGroupBy(groupBy) }
    fun setSort(order: SortOrder) = viewModelScope.launch { settingsRepository.setSort(order) }
}
