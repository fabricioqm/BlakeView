package dev.blakeview.core.data.sync

import android.content.Context
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.blakeview.core.data.access.AccessLevel
import dev.blakeview.core.data.access.MediaAccess
import dev.blakeview.core.data.di.ApplicationScope
import dev.blakeview.core.data.di.IoDispatcher
import dev.blakeview.core.data.mediastore.MediaStoreGateway
import dev.blakeview.core.data.settings.SettingsRepository
import dev.blakeview.core.database.dao.MediaDao
import dev.blakeview.core.database.dao.TrashDao
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Keeps the local Room index in sync with MediaStore.
 *
 * Each sync compares (id, generation) pairs: only new or modified rows are fetched and only
 * vanished rows are deleted, so after the first scan a sync costs a few milliseconds. The first
 * scan inserts rows in chunks, and the UI (which observes Room) fills progressively.
 * Requests are coalesced: many change notifications trigger at most one extra sync.
 */
@Singleton
class MediaIndexer @Inject constructor(
    @ApplicationContext private val context: Context,
    private val source: MediaStoreGateway,
    private val mediaDao: MediaDao,
    private val trashDao: TrashDao,
    private val settings: SettingsRepository,
    @IoDispatcher private val io: CoroutineDispatcher,
    @ApplicationScope private val scope: CoroutineScope,
) {
    data class State(
        val running: Boolean = false,
        val processed: Int = 0,
        val total: Int = 0,
        val completedSyncs: Int = 0,
        val lastError: String? = null,
    )

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    private val requests = Channel<Unit>(Channel.CONFLATED)

    init {
        scope.launch {
            for (request in requests) runSync()
        }
    }

    /** Schedules a sync (coalesced with any pending one). */
    fun requestSync() {
        requests.trySend(Unit)
    }

    /** Schedules a sync and suspends until a sync started after this call has finished. */
    suspend fun syncAndWait() {
        val now = _state.value
        val target = now.completedSyncs + if (now.running) 2 else 1
        requestSync()
        _state.first { it.completedSyncs >= target }
    }

    private suspend fun runSync() = withContext(io) {
        if (MediaAccess.accessLevel(context) == AccessLevel.NONE) {
            _state.update { it.copy(completedSyncs = it.completedSyncs + 1) }
            return@withContext
        }
        _state.update { it.copy(running = true, processed = 0, total = 0, lastError = null) }
        try {
            val version = source.version()
            if (settings.lastMediaStoreVersion() != version) {
                // Android rebuilt its media database: ids changed, start from scratch.
                mediaDao.clear()
                settings.setLastMediaStoreVersion(version)
            }
            val remote = source.queryIdGenerations()
            val local = mediaDao.idGenerations().associate { it.id to it.generation }

            val vanished = local.keys.filterNot { it in remote }
            if (vanished.isNotEmpty()) mediaDao.deleteVanished(vanished)

            // Newest ids first so recent photos appear first during the initial scan.
            val changed = remote.filter { (id, gen) -> local[id] != gen }.keys.sortedDescending()
            _state.update { it.copy(total = changed.size) }
            var processed = 0
            source.queryByIds(changed) { rows ->
                if (rows.isNotEmpty()) mediaDao.upsert(rows)
                processed += rows.size
                _state.update { it.copy(processed = processed) }
            }
            trashDao.pruneStale()
        } catch (e: Exception) {
            Log.w(TAG, "Media sync failed", e)
            _state.update { it.copy(lastError = e.message ?: e.javaClass.simpleName) }
        } finally {
            _state.update { it.copy(running = false, completedSyncs = it.completedSyncs + 1) }
        }
    }

    private companion object {
        const val TAG = "MediaIndexer"
    }
}
