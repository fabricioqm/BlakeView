package dev.blakeview.feature.albums

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.blakeview.core.data.repository.AlbumNameResult
import dev.blakeview.core.data.repository.AlbumRepository
import dev.blakeview.core.data.repository.MediaRepository
import dev.blakeview.core.model.Album
import dev.blakeview.core.model.CategoryStats
import dev.blakeview.core.model.MediaCategory
import dev.blakeview.core.model.MediaType
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class FolderSort { RECENT, NAME, SIZE, COUNT }

data class CollectionCounts(
    val favorites: Int = 0,
    val videos: Int = 0,
    val camera: Int = 0,
    val screenshots: Int = 0,
    val downloads: Int = 0,
    val messaging: Int = 0,
    val gifs: Int = 0,
    val trash: Int = 0,
)

data class AlbumsUiState(
    val loaded: Boolean = false,
    val counts: CollectionCounts = CollectionCounts(),
    val albums: List<Album> = emptyList(),
)

@HiltViewModel
class AlbumsViewModel @Inject constructor(
    mediaRepository: MediaRepository,
    private val albumRepository: AlbumRepository,
) : ViewModel() {

    private val counts = combine(
        mediaRepository.observeCategoryStats(),
        mediaRepository.observeFavoriteCount(),
        mediaRepository.observeGifCount(),
        mediaRepository.observeTrashCount(),
    ) { stats, favorites, gifs, trash -> stats.toCounts(favorites, gifs, trash) }

    val uiState: StateFlow<AlbumsUiState> = combine(counts, albumRepository.observeAlbums()) { c, albums ->
        AlbumsUiState(loaded = true, counts = c, albums = albums)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AlbumsUiState())

    private val _messages = MutableSharedFlow<AlbumNameResult>(extraBufferCapacity = 4)
    val messages: SharedFlow<AlbumNameResult> = _messages

    fun createAlbum(name: String) = viewModelScope.launch { _messages.emit(albumRepository.create(name)) }
    fun renameAlbum(album: Album, name: String) = viewModelScope.launch { _messages.emit(albumRepository.rename(album.id, name)) }
    fun deleteAlbum(album: Album) = viewModelScope.launch { albumRepository.delete(album.id) }

    private fun List<CategoryStats>.toCounts(favorites: Int, gifs: Int, trash: Int) = CollectionCounts(
        favorites = favorites,
        videos = filter { it.type == MediaType.VIDEO }.sumOf { it.count },
        camera = filter { it.category == MediaCategory.CAMERA }.sumOf { it.count },
        screenshots = filter {
            it.category == MediaCategory.SCREENSHOT || it.category == MediaCategory.SCREEN_RECORDING
        }.sumOf { it.count },
        downloads = filter { it.category == MediaCategory.DOWNLOAD }.sumOf { it.count },
        messaging = filter { it.category == MediaCategory.MESSAGING }.sumOf { it.count },
        gifs = gifs,
        trash = trash,
    )
}
