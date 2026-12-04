package dev.blakeview.core.ui.actions

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.blakeview.core.data.operations.MediaActions
import dev.blakeview.core.data.repository.AlbumRepository
import dev.blakeview.core.data.repository.MediaRepository
import dev.blakeview.core.model.Album
import dev.blakeview.core.model.Folder
import dev.blakeview.core.model.FolderDestination
import dev.blakeview.core.model.MediaItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn

/**
 * Base for every screen that shows media and lets the user act on it: selection state plus
 * all file actions (delegated to [MediaActions]) and the data needed by the pickers.
 */
abstract class MediaBrowserViewModel(
    val actions: MediaActions,
    mediaRepository: MediaRepository,
    albumRepository: AlbumRepository,
) : ViewModel() {

    init {
        actions.attach(viewModelScope)
    }

    /**
     * Media currently shown, in display order.
     *
     * MUST be hot (`SharingStarted.Eagerly`): [selectedItems] and [selectAll] read `items.value`
     * synchronously, and screens do not necessarily collect this flow. With `WhileSubscribed` nobody
     * subscribes, the value stays empty forever and every action on the selection (delete, share,
     * move, select all…) silently does nothing.
     */
    abstract val items: StateFlow<List<MediaItem>>

    private val _selection = MutableStateFlow<Set<Long>>(emptySet())
    val selection: StateFlow<Set<Long>> = _selection.asStateFlow()

    val pickerFolders: StateFlow<List<Folder>> = mediaRepository.observeFolders()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val pickerAlbums: StateFlow<List<Album>> = albumRepository.observeAlbums()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val trashEnabled: StateFlow<Boolean> = actions.trashEnabled
        .stateIn(viewModelScope, SharingStarted.Eagerly, true)

    fun setSelection(ids: Set<Long>) {
        _selection.value = ids
    }

    fun clearSelection() {
        _selection.value = emptySet()
    }

    fun selectAll() {
        _selection.value = items.value.mapTo(HashSet()) { it.id }
    }

    /** Selected items still present in the list (files may vanish while selected). */
    fun selectedItems(): List<MediaItem> {
        val ids = _selection.value
        if (ids.isEmpty()) return emptyList()
        return items.value.filter { it.id in ids }
    }

    // Actions on explicit items: used by the selection bar and by the viewer (current item).

    fun delete(items: List<MediaItem>) = done(items) { actions.delete(it) }
    fun toggleFavorite(items: List<MediaItem>) = done(items) { actions.toggleFavorite(it) }
    fun move(items: List<MediaItem>, destination: FolderDestination) = done(items) { actions.move(it, destination) }
    fun copy(items: List<MediaItem>, destination: FolderDestination) = done(items) { actions.copy(it, destination) }
    fun rename(item: MediaItem, newName: String) = done(listOf(item)) { actions.rename(item, newName) }
    fun addToAlbum(items: List<MediaItem>, album: Album) = done(items) { actions.addToAlbum(it, album.id, album.name) }
    fun createAlbumWith(name: String, items: List<MediaItem>) = done(items) { actions.createAlbumWith(name, it) }
    fun undoTrash(items: List<MediaItem>) {
        actions.restore(items)
    }

    private inline fun done(items: List<MediaItem>, block: (List<MediaItem>) -> Unit) {
        if (items.isEmpty()) return
        block(items)
        clearSelection()
    }
}
