package dev.blakeview.feature.tools

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.blakeview.core.data.duplicates.DuplicateRepository
import dev.blakeview.core.data.operations.MediaActions
import dev.blakeview.core.data.repository.AlbumRepository
import dev.blakeview.core.data.repository.MediaRepository
import dev.blakeview.core.data.repository.StorageRepository
import dev.blakeview.core.model.CategoryStats
import dev.blakeview.core.model.DuplicateGroup
import dev.blakeview.core.model.MediaFilter
import dev.blakeview.core.model.MediaItem
import dev.blakeview.core.model.MediaSource
import dev.blakeview.core.model.MediaType
import dev.blakeview.core.model.VolumeStats
import dev.blakeview.core.model.matches
import dev.blakeview.core.ui.actions.MediaBrowserViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class LibraryUiState(
    val trashCount: Int = 0,
    val favoriteCount: Int = 0,
    val mediaSize: Long = 0,
    val duplicateGroups: Int = 0,
    val reclaimable: Long = 0,
    val freeBytes: Long? = null,
)

@HiltViewModel
class LibraryViewModel @Inject constructor(
    mediaRepository: MediaRepository,
    duplicates: DuplicateRepository,
    storageRepository: StorageRepository,
) : ViewModel() {
    private val free = MutableStateFlow<Long?>(null)

    init {
        viewModelScope.launch { free.value = storageRepository.volumes().firstOrNull { it.isPrimary }?.freeBytes }
    }

    val uiState: StateFlow<LibraryUiState> = combine(
        mediaRepository.observeTrashCount(),
        mediaRepository.observeFavoriteCount(),
        mediaRepository.observeCategoryStats(),
        duplicates.observeGroups(),
        free,
    ) { trash, favorites, stats, groups, freeBytes ->
        LibraryUiState(
            trashCount = trash,
            favoriteCount = favorites,
            mediaSize = stats.sumOf { it.totalSize },
            duplicateGroups = groups.size,
            reclaimable = groups.sumOf { it.reclaimableBytes },
            freeBytes = freeBytes,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LibraryUiState())
}

/** Every photo and video sorted from largest to smallest. */
@HiltViewModel
class LargeFilesViewModel @Inject constructor(
    actions: MediaActions,
    mediaRepository: MediaRepository,
    albumRepository: AlbumRepository,
) : MediaBrowserViewModel(actions, mediaRepository, albumRepository) {

    private val filter = MutableStateFlow(MediaFilter.ALL)
    val currentFilter: StateFlow<MediaFilter> = filter.asStateFlow()

    private val all = mediaRepository.observe(MediaSource.LargestFirst)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val loaded: StateFlow<Boolean> = all.map { it != null }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    override val items: StateFlow<List<MediaItem>> = combine(all, filter) { list, f -> list.orEmpty().filter(f::matches) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    fun setFilter(value: MediaFilter) {
        filter.value = value
        clearSelection()
    }
}

@HiltViewModel
class DuplicatesViewModel @Inject constructor(
    actions: MediaActions,
    mediaRepository: MediaRepository,
    albumRepository: AlbumRepository,
    private val duplicates: DuplicateRepository,
) : MediaBrowserViewModel(actions, mediaRepository, albumRepository) {

    val scanState = duplicates.state

    val groups: StateFlow<List<DuplicateGroup>> = duplicates.observeGroups()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    override val items: StateFlow<List<MediaItem>> = groups.map { g -> g.flatMap { it.items } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    fun scan() = duplicates.startScan()
    fun cancel() = duplicates.cancelScan()

    /**
     * Selects every copy except one per group. The copy kept is the one in the camera folder if
     * any, otherwise the oldest one.
     */
    fun selectExtraCopies() {
        val ids = groups.value.flatMap { group ->
            val keep = group.items.firstOrNull { it.relativePath.startsWith("DCIM/", ignoreCase = true) }
                ?: group.items.minBy { it.dateAddedMs }
            group.items.filter { it.id != keep.id }.map { it.id }
        }
        setSelection(ids.toSet())
    }
}

data class StorageUiState(
    val volumes: List<VolumeStats> = emptyList(),
    val photosSize: Long = 0,
    val photosCount: Int = 0,
    val videosSize: Long = 0,
    val videosCount: Int = 0,
    val byCategory: List<CategoryStats> = emptyList(),
)

@HiltViewModel
class StorageViewModel @Inject constructor(
    mediaRepository: MediaRepository,
    private val storageRepository: StorageRepository,
) : ViewModel() {
    private val volumes = MutableStateFlow<List<VolumeStats>>(emptyList())

    init {
        viewModelScope.launch { volumes.value = storageRepository.volumes() }
    }

    val uiState: StateFlow<StorageUiState> = combine(volumes, mediaRepository.observeCategoryStats()) { v, stats ->
        val photos = stats.filter { it.type == MediaType.IMAGE }
        val videos = stats.filter { it.type == MediaType.VIDEO }
        StorageUiState(
            volumes = v,
            photosSize = photos.sumOf { it.totalSize },
            photosCount = photos.sumOf { it.count },
            videosSize = videos.sumOf { it.totalSize },
            videosCount = videos.sumOf { it.count },
            byCategory = stats.groupBy { it.category }
                .map { (category, list) ->
                    CategoryStats(category, MediaType.IMAGE, list.sumOf { it.count }, list.sumOf { it.totalSize })
                }
                .sortedByDescending { it.totalSize },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), StorageUiState())
}
