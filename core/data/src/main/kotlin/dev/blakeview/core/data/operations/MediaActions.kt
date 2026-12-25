package dev.blakeview.core.data.operations

import android.os.SystemClock
import dev.blakeview.core.data.repository.AlbumNameResult
import dev.blakeview.core.data.repository.AlbumRepository
import dev.blakeview.core.model.DeleteBatches
import dev.blakeview.core.model.FolderDestination
import dev.blakeview.core.model.MediaItem
import dev.blakeview.core.model.RemainingTime
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Outcome of a user action, shown by the UI as a snackbar. */
sealed interface ActionEvent {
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

data class OperationProgress(
    val kind: Kind,
    val done: Int,
    val total: Int,
    /** Estimated time left, or null while it is unknown. Only when deleting. */
    val leftMs: Long? = null,
    /** Android is asking the user for permission; null when it does not ask. Only when deleting. */
    val question: Question? = null,
    /** The files are done; the gallery is being brought up to date. */
    val finishing: Boolean = false,
) {
    enum class Kind { MOVE, COPY, DELETE, FAVORITE, RENAME }

    data class Question(val number: Int, val of: Int)
}

/** What really happened when a deletion did not finish. Shown until the user closes it. */
data class DeleteSummary(
    val deleted: Int,
    /** Files that are still on the phone, untouched. */
    val remaining: List<MediaItem>,
    /** Android (or the user, in Android's window) stopped it; otherwise some files could not be deleted. */
    val cancelled: Boolean,
) {
    val total: Int get() = deleted + remaining.size
}

/**
 * All file actions available from grids and the viewer, shared by every screen.
 * Each ViewModel gets its own instance and must call [attach] with its scope.
 */
class MediaActions @Inject constructor(
    private val writer: MediaWriter,
    private val albums: AlbumRepository,
) {
    val requests = MediaRequestHost()

    private val _events = MutableSharedFlow<ActionEvent>(extraBufferCapacity = 16)
    val events: SharedFlow<ActionEvent> = _events.asSharedFlow()

    private val _progress = MutableStateFlow<OperationProgress?>(null)
    val progress: StateFlow<OperationProgress?> = _progress.asStateFlow()

    private val _deleteSummary = MutableStateFlow<DeleteSummary?>(null)
    val deleteSummary: StateFlow<DeleteSummary?> = _deleteSummary.asStateFlow()
    private var summaryWatch: Job? = null

    private lateinit var scope: CoroutineScope

    fun attach(scope: CoroutineScope) {
        this.scope = scope
    }

    /** Deletes for good: there is no trash. The UI must ask for confirmation first. */
    fun delete(items: List<MediaItem>): Job {
        dismissDeleteSummary()
        return run(OperationProgress.Kind.DELETE, items.size) {
            val result = deleteChecked(items, OperationProgress.Kind.DELETE)
            when {
                result.remaining.isEmpty() -> _events.emit(ActionEvent.Deleted(result.deleted))
                items.size == 1 && result.cancelled -> _events.emit(ActionEvent.Declined)
                else -> {
                    _deleteSummary.value = result
                    summaryWatch = scope.launch { keepSummaryTrue() }
                }
            }
        }
    }

    fun dismissDeleteSummary() {
        summaryWatch?.cancel()
        _deleteSummary.value = null
    }

    /** Android may still be deleting a large request after "cancelled": corrects the summary on screen. */
    private suspend fun keepSummaryTrue() {
        repeat(SUMMARY_CHECKS) {
            delay(SUMMARY_CHECK_MS)
            val shown = _deleteSummary.value ?: return
            val there = writer.stillThere(shown.remaining) ?: return
            val (left, gone) = shown.remaining.partition { it.id in there }
            if (gone.isEmpty()) return@repeat
            val deleted = shown.deleted + gone.size
            _deleteSummary.value = if (left.isEmpty()) null else shown.copy(deleted = deleted, remaining = left)
            forget(gone)
            if (left.isEmpty()) {
                _events.emit(ActionEvent.Deleted(deleted))
                return
            }
        }
    }

    /**
     * Deletes [items] in several requests and reports what is really gone, checked in MediaStore after
     * each one, whatever Android answers (see [MediaWriter.stillThere]).
     */
    private suspend fun deleteChecked(items: List<MediaItem>, kind: OperationProgress.Kind): DeleteSummary {
        val silent = writer.deletesSilently()
        val batches = DeleteBatches(silent)
        val time = RemainingTime()
        val deleted = ArrayList<MediaItem>(items.size)
        val refused = ArrayList<MediaItem>()
        var pending = items
        var question = 1
        var retries = 0
        var cancelled = false

        while (pending.isNotEmpty() && !cancelled) {
            _progress.value = OperationProgress(
                kind = kind,
                done = deleted.size,
                total = items.size,
                leftMs = time.estimate(pending.size),
                question = if (silent) null else OperationProgress.Question(question, DeleteBatches.questions(items.size)),
            )
            val batch = pending.take(batches.size)
            val startedAt = SystemClock.elapsedRealtime()
            val approved = approve(batch)
            val elapsed = SystemClock.elapsedRealtime() - startedAt
            val there = remainingOf(batch, approved)
            val (left, gone) = batch.partition { it.id in there }
            deleted += gone
            pending = pending.drop(batch.size)
            when {
                approved || left.isEmpty() -> {
                    refused += left
                    retries = 0
                    question++
                    batches.finished(elapsed)
                    if (silent) time.record(gone.size, SystemClock.elapsedRealtime() - startedAt)
                }
                // Android asked nothing (it answered at once), so this is not the user changing their mind.
                silent && elapsed < DeleteBatches.TOO_SLOW_MS && retries < MAX_RETRIES -> {
                    retries++
                    pending = left + pending
                    delay(RETRY_DELAY_MS)
                }
                else -> {
                    cancelled = true
                    pending = left + pending
                }
            }
        }

        if (deleted.isNotEmpty()) {
            _progress.value = OperationProgress(kind, deleted.size, items.size, finishing = true)
            forget(deleted)
        }
        return DeleteSummary(deleted.size, refused + pending, cancelled)
    }

    /** The files are already gone: a problem updating the gallery must not be reported as a failed deletion. */
    private suspend fun forget(deleted: List<MediaItem>) = try {
        writer.afterDeleted(deleted)
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        // The next sync, automatic when files change, puts it right.
    }

    /** An error while asking counts as "no": what was deleted before it must still be reported. */
    private suspend fun approve(batch: List<MediaItem>): Boolean = try {
        requests.launch(writer.deleteRequest(batch))
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        false
    }

    /** Ids of [batch] still on the phone. If Android cannot tell, its answer is all there is. */
    private suspend fun remainingOf(batch: List<MediaItem>, approved: Boolean): Set<Long> {
        val fallback = if (approved) emptySet() else batch.mapTo(HashSet()) { it.id }
        var there = writer.stillThere(batch) ?: return fallback
        // After a "cancelled", Android may still be finishing.
        var checks = 0
        while (!approved && there.size == batch.size && checks++ < LATE_CHECKS) {
            delay(LATE_CHECK_MS)
            there = writer.stillThere(batch) ?: return fallback
        }
        return there
    }

    fun setFavorite(items: List<MediaItem>, favorite: Boolean): Job {
        val toChange = items.filter { it.isFavorite != favorite }
        return run(OperationProgress.Kind.FAVORITE, toChange.size) {
            if (toChange.isEmpty()) return@run
            val approved = requests.launchCounting(writer.favoriteRequests(toChange, favorite))
            if (approved > 0) {
                writer.afterChanged()
                val changed = minOf(approved * MediaWriter.REQUEST_CHUNK, toChange.size)
                _events.emit(ActionEvent.FavoriteChanged(changed, favorite))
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
            if (report.toDelete.isNotEmpty()) deleteChecked(report.toDelete, OperationProgress.Kind.MOVE)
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

    private companion object {
        const val MAX_RETRIES = 2
        const val RETRY_DELAY_MS = 500L
        const val LATE_CHECKS = 2
        const val LATE_CHECK_MS = 300L
        const val SUMMARY_CHECKS = 15
        const val SUMMARY_CHECK_MS = 2_000L
    }
}
