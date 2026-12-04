package dev.blakeview.feature.search

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.blakeview.core.data.di.DefaultDispatcher
import dev.blakeview.core.data.operations.MediaActions
import dev.blakeview.core.data.repository.AlbumRepository
import dev.blakeview.core.data.repository.MediaRepository
import dev.blakeview.core.model.Folder
import dev.blakeview.core.model.GridEntry
import dev.blakeview.core.model.GroupBy
import dev.blakeview.core.model.MediaFilter
import dev.blakeview.core.model.MediaItem
import dev.blakeview.core.model.MediaSource
import dev.blakeview.core.model.SortField
import dev.blakeview.core.model.SortOrder
import dev.blakeview.core.model.TimelineGrouping
import dev.blakeview.core.ui.actions.MediaBrowserViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

data class SearchUiState(
    val query: String = "",
    val filter: MediaFilter = MediaFilter.ALL,
    val searching: Boolean = false,
    val entries: List<GridEntry> = emptyList(),
    val resultCount: Int = 0,
    val matchingFolders: List<Folder> = emptyList(),
    val recentFolders: List<Folder> = emptyList(),
)

@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
@HiltViewModel
class SearchViewModel @Inject constructor(
    private val savedStateHandle: SavedStateHandle,
    actions: MediaActions,
    mediaRepository: MediaRepository,
    albumRepository: AlbumRepository,
    @DefaultDispatcher defaultDispatcher: CoroutineDispatcher,
) : MediaBrowserViewModel(actions, mediaRepository, albumRepository) {

    val query: StateFlow<String> = savedStateHandle.getStateFlow(KEY_QUERY, "")
    private val filter = MutableStateFlow(MediaFilter.ALL)

    private val effectiveQuery = query.map { it.trim() }.distinctUntilChanged().debounce(200)

    private val results: StateFlow<List<MediaItem>?> = combine(effectiveQuery, filter) { q, f -> q to f }
        .flatMapLatest { (q, f) ->
            if (q.isEmpty()) flowOf(emptyList()) else mediaRepository.observe(MediaSource.Search(q, f), SortOrder.Default)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    override val items: StateFlow<List<MediaItem>> = results.map { it.orEmpty() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val folders = mediaRepository.observeFolders()

    val uiState: StateFlow<SearchUiState> = combine(query, filter, results, folders) { q, f, list, allFolders ->
        val trimmed = q.trim().lowercase()
        SearchUiState(
            query = q,
            filter = f,
            searching = trimmed.isNotEmpty() && list == null,
            entries = TimelineGrouping.buildEntries(list.orEmpty(), GroupBy.MONTH, SortField.DATE),
            resultCount = list?.size ?: 0,
            matchingFolders = if (trimmed.isEmpty()) emptyList() else allFolders.filter {
                it.name.lowercase().contains(trimmed) || it.relativePath.lowercase().contains(trimmed)
            }.take(12),
            recentFolders = allFolders.sortedByDescending { it.latestDateMs }.take(8),
        )
    }
        .flowOn(defaultDispatcher)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SearchUiState())

    val source: MediaSource get() = MediaSource.Search(query.value.trim(), filter.value)

    fun setQuery(value: String) {
        savedStateHandle[KEY_QUERY] = value
        clearSelection()
    }

    fun setFilter(value: MediaFilter) {
        filter.value = value
    }

    private companion object {
        const val KEY_QUERY = "query"
    }
}
