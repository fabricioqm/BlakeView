package dev.blakeview.core.data.duplicates

import android.content.Context
import android.util.Log
import androidx.core.net.toUri
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.blakeview.core.data.di.ApplicationScope
import dev.blakeview.core.data.di.IoDispatcher
import dev.blakeview.core.database.dao.HashDao
import dev.blakeview.core.database.entity.FileHashEntity
import dev.blakeview.core.database.entity.MediaEntity
import dev.blakeview.core.database.toModel
import dev.blakeview.core.model.DuplicateGroup
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.coroutineContext

/**
 * Finds files with identical content. The scan runs in the app process (no background service),
 * keeps going if the user leaves the screen and stores hashes so later scans only process new
 * or modified files.
 */
@Singleton
class DuplicateRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val hashDao: HashDao,
    @IoDispatcher private val io: CoroutineDispatcher,
    @ApplicationScope private val scope: CoroutineScope,
) {
    data class ScanState(
        val running: Boolean = false,
        val phase: Phase = Phase.IDLE,
        val processed: Int = 0,
        val total: Int = 0,
        val completedAt: Long? = null,
        val error: String? = null,
    ) {
        enum class Phase { IDLE, QUICK, FULL }
    }

    private val hasher by lazy { FileHasher(context.contentResolver) }
    private val _state = MutableStateFlow(ScanState())
    val state: StateFlow<ScanState> = _state.asStateFlow()
    private var job: Job? = null

    fun observeGroups(): Flow<List<DuplicateGroup>> = hashDao.observeDuplicates().map { rows ->
        rows.groupBy { it.fullHash }
            .map { (hash, group) ->
                DuplicateGroup(hash = hash, size = group.first().media.size, items = group.map { it.media.toModel() })
            }
            .filter { it.items.size > 1 }
            .sortedByDescending { it.reclaimableBytes }
    }

    fun startScan() {
        if (job?.isActive == true) return
        job = scope.launch { scan() }
    }

    fun cancelScan() {
        job?.cancel()
        _state.update { it.copy(running = false, phase = ScanState.Phase.IDLE) }
    }

    private suspend fun scan() = withContext(io) {
        _state.value = ScanState(running = true, phase = ScanState.Phase.QUICK)
        try {
            val candidates = hashDao.sameSizeCandidates()
            val cached = candidates.map { it.id }.chunked(500)
                .flatMap { hashDao.getByIds(it) }
                .associateBy { it.mediaId }

            // Phase 1: quick hash (first and last 64 KiB) for files sharing their size.
            _state.update { it.copy(total = candidates.size, processed = 0) }
            val hashes = HashMap<Long, FileHashEntity>(candidates.size)
            val pending = ArrayList<FileHashEntity>()
            candidates.forEachIndexed { index, media ->
                coroutineContext.ensureActive()
                val existing = cached[media.id]?.takeIf { it.size == media.size && it.dateModified == media.dateModified }
                val entity = existing ?: runCatching {
                    FileHashEntity(media.id, media.size, media.dateModified, hasher.partialHash(media.uri.toUri(), media.size))
                }.getOrNull()
                if (entity != null) {
                    hashes[media.id] = entity
                    if (existing == null) pending += entity
                }
                if (pending.size >= 200) { hashDao.upsert(pending); pending.clear() }
                _state.update { it.copy(processed = index + 1) }
            }
            if (pending.isNotEmpty()) { hashDao.upsert(pending); pending.clear() }

            // Phase 2: full SHA-256 only where size and quick hash collide.
            val byId = candidates.associateBy(MediaEntity::id)
            val needFull = hashes.values
                .groupBy { it.size to it.partialHash }
                .values.filter { it.size > 1 }
                .flatten()
                .filter { it.fullHash == null }
            _state.update { it.copy(phase = ScanState.Phase.FULL, total = needFull.size, processed = 0) }
            needFull.forEachIndexed { index, entity ->
                coroutineContext.ensureActive()
                val media = byId[entity.mediaId] ?: return@forEachIndexed
                val full = runCatching { hasher.fullHash(media.uri.toUri()) { !isActive } }.getOrNull()
                if (full != null) pending += entity.copy(fullHash = full)
                if (pending.size >= 50) { hashDao.upsert(pending); pending.clear() }
                _state.update { it.copy(processed = index + 1) }
            }
            if (pending.isNotEmpty()) hashDao.upsert(pending)
            _state.update { it.copy(running = false, phase = ScanState.Phase.IDLE, completedAt = System.currentTimeMillis()) }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("DuplicateRepository", "Scan failed: ${e.javaClass.simpleName}")
            _state.update { it.copy(running = false, phase = ScanState.Phase.IDLE, error = e.message) }
        }
    }
}
