package dev.blakeview.core.data.operations

import dev.blakeview.core.data.repository.AlbumNameResult
import dev.blakeview.core.data.repository.AlbumRepository
import dev.blakeview.core.data.settings.SettingsRepository
import dev.blakeview.core.model.FolderDestination
import dev.blakeview.core.model.MediaItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Outcome of a user action, shown by the UI as a snackbar. */
sealed interface ActionEvent {
    data class Trashed(val items: List<MediaItem>) : ActionEvent
    data class Restored(val count: Int) : ActionEvent
    data class Deleted(val count: Int) : ActionEvent
    data class FavoriteChanged(val count: Int, val favorite: Boolean) : ActionEvent
    data class Moved(val report: OperationReport, val destination: FolderDestination) : ActionEvent
    data class Copied(val report: OperationReport, val destination: FolderDestination) : ActionEvent
    data object Renamed : ActionEvent
    data class RenameFailed(val result: RenameResult) : ActionEvent
    data class AddedToAlbum(val count: Int, val albumName: String) : ActionEvent
    data class RemovedFromAlbum(val count: Int) : ActionEvent
    data class AlbumRejected(val result: AlbumNameResult) : ActionEvent
    /** The user declined Android's confirmation dialog: nothing was changed. */
    data object Declined : ActionEvent
    data class Failed(val message: String?) : ActionEvent
}

data class OperationProgress(val kind: Kind, val done: Int, val total: Int) {
    enum class Kind { MOVE, COPY, TRASH, RESTORE, DELETE, FAVORITE, RENAME }
}

/**
 * All file actions available from grids and the viewer, shared by every screen.
 * Each ViewModel gets its own instance and must call [attach] with its scope.
 */
class MediaActions @Inject constructor(
    private val writer: MediaWriter,
    private val albums: AlbumRepository,
    private val settings: SettingsRepository,
) {
    val requests = MediaRequestHost()

    private val _events = MutableSharedFlow<ActionEvent>(extraBufferCapacity = 16)
    val events: SharedFlow<ActionEvent> = _events.asSharedFlow()

    private val _progress = MutableStateFlow<OperationProgress?>(null)
    val progress: StateFlow<OperationProgress?> = _progress.asStateFlow()

    val trashEnabled: Flow<Boolean> = settings.settings.map { it.trashEnabled }

    private lateinit var scope: CoroutineScope

    fun attach(scope: CoroutineScope) {
        this.scope = scope
    }

    /** Sends to the trash, or deletes permanently when the trash is disabled in settings. */
    fun delete(items: List<MediaItem>): Job = run(OperationProgress.Kind.TRASH, items.size) {
        if (settings.current().trashEnabled) trashNow(items) else deleteNow(items)
    }

    fun moveToTrash(items: List<MediaItem>): Job = run(OperationProgress.Kind.TRASH, items.size) { trashNow(items) }

    fun restore(items: List<MediaItem>): Job = run(OperationProgress.Kind.RESTORE, items.size) {
        if (requests.launchAll(writer.trashRequests(items, trash = false))) {
            writer.afterRestored(items)
            _events.emit(ActionEvent.Restored(items.size))
        } else {
            _events.emit(ActionEvent.Declined)
        }
    }

    fun deletePermanently(items: List<MediaItem>): Job =
        run(OperationProgress.Kind.DELETE, items.size) { deleteNow(items) }

    fun setFavorite(items: List<MediaItem>, favorite: Boolean): Job {
        val toChange = items.filter { it.isFavorite != favorite }
        return run(OperationProgress.Kind.FAVORITE, toChange.size) {
            if (toChange.isEmpty()) return@run
            if (requests.launchAll(writer.favoriteRequests(toChange, favorite))) {
                writer.afterChanged()
                _events.emit(ActionEvent.FavoriteChanged(toChange.size, favorite))
            } else {
                _events.emit(ActionEvent.Declined)
            }
        }
    }

    /** Favorite all if any item is not favorite yet; otherwise remove from favorites. */
    fun toggleFavorite(items: List<MediaItem>): Job = setFavorite(items, favorite = items.any { !it.isFavorite })

    fun move(items: List<MediaItem>, destination: FolderDestination): Job =
        run(OperationProgress.Kind.MOVE, items.size) {
            if (!requests.launchAll(writer.writeRequests(items))) {
                _events.emit(ActionEvent.Declined)
                return@run
            }
            val report = writer.move(items, destination) { done ->
                _progress.value = OperationProgress(OperationProgress.Kind.MOVE, done, items.size)
            }
            if (report.toDelete.isNotEmpty() && requests.launchAll(writer.deleteRequests(report.toDelete))) {
                writer.afterDeleted(report.toDelete)
            }
            _events.emit(ActionEvent.Moved(report, destination))
        }

    fun copy(items: List<MediaItem>, destination: FolderDestination): Job =
        run(OperationProgress.Kind.COPY, items.size) {
            val report = writer.copy(items, destination) { done ->
                _progress.value = OperationProgress(OperationProgress.Kind.COPY, done, items.size)
            }
            _events.emit(ActionEvent.Copied(report, destination))
        }

    fun rename(item: MediaItem, newBaseName: String): Job = run(OperationProgress.Kind.RENAME, 1) {
        if (!requests.launchAll(writer.writeRequests(listOf(item)))) {
            _events.emit(ActionEvent.Declined)
            return@run
        }
        when (val result = writer.rename(item, newBaseName)) {
            RenameResult.Ok -> _events.emit(ActionEvent.Renamed)
            else -> _events.emit(ActionEvent.RenameFailed(result))
        }
    }

    fun addToAlbum(items: List<MediaItem>, albumId: Long, albumName: String): Job = scope.launch {
        val added = albums.addItems(albumId, items.map { it.id })
        _events.emit(ActionEvent.AddedToAlbum(added, albumName))
    }

    fun createAlbumWith(name: String, items: List<MediaItem>): Job = scope.launch {
        when (val result = albums.create(name, items.map { it.id })) {
            is AlbumNameResult.Ok -> _events.emit(ActionEvent.AddedToAlbum(items.size, name.trim()))
            else -> _events.emit(ActionEvent.AlbumRejected(result))
        }
    }

    fun removeFromAlbum(albumId: Long, items: List<MediaItem>): Job = scope.launch {
        albums.removeItems(albumId, items.map { it.id })
        _events.emit(ActionEvent.RemovedFromAlbum(items.size))
    }

    private suspend fun trashNow(items: List<MediaItem>) {
        if (requests.launchAll(writer.trashRequests(items, trash = true))) {
            writer.afterTrashed(items)
            _events.emit(ActionEvent.Trashed(items))
        } else {
            _events.emit(ActionEvent.Declined)
        }
    }

    private suspend fun deleteNow(items: List<MediaItem>) {
        if (requests.launchAll(writer.deleteRequests(items))) {
            writer.afterDeleted(items)
            _events.emit(ActionEvent.Deleted(items.size))
        } else {
            _events.emit(ActionEvent.Declined)
        }
    }

    private fun run(kind: OperationProgress.Kind, total: Int, block: suspend () -> Unit): Job = scope.launch {
        _progress.value = OperationProgress(kind, 0, total)
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _events.emit(ActionEvent.Failed(e.message))
        } finally {
            _progress.value = null
        }
    }
}
