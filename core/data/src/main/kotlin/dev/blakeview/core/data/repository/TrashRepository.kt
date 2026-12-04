package dev.blakeview.core.data.repository

import dev.blakeview.core.data.settings.SettingsRepository
import dev.blakeview.core.database.dao.TrashDao
import dev.blakeview.core.database.entity.TrashEntryEntity
import dev.blakeview.core.database.entity.TrashRow
import dev.blakeview.core.database.toModel
import dev.blakeview.core.model.TrashPolicy
import dev.blakeview.core.model.TrashedMedia
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class TrashRepository @Inject constructor(
    private val trashDao: TrashDao,
    private val settings: SettingsRepository,
) {
    fun observeTrash(): Flow<List<TrashedMedia>> =
        combine(trashDao.observeTrash(), settings.settings) { rows, s ->
            val now = System.currentTimeMillis()
            rows.map { it.toTrashed(s.trashAutoDeleteDays, now) }
        }

    /** Items whose app-defined period has passed (Android itself purges at 30 days). */
    suspend fun itemsExpiredByApp(now: Long = System.currentTimeMillis()): List<TrashedMedia> {
        val days = settings.current().trashAutoDeleteDays
        if (days !in 1 until TrashPolicy.SYSTEM_RETENTION_DAYS) return emptyList()
        return trashDao.getTrash()
            .map { it.toTrashed(days, now) }
            .filter { TrashPolicy.isExpiredByApp(it.trashedAtMs, days, now) }
    }

    suspend fun recordTrashed(ids: Collection<Long>, at: Long = System.currentTimeMillis()) =
        trashDao.record(ids.map { TrashEntryEntity(it, at) })

    suspend fun forget(ids: Collection<Long>) = ids.chunked(500).forEach { trashDao.remove(it) }

    private fun TrashRow.toTrashed(autoDeleteDays: Int, now: Long): TrashedMedia {
        val trashedAt = TrashPolicy.trashedAt(trashedAt, media.dateExpires, fallbackMs = now)
        return TrashedMedia(
            item = media.toModel(),
            trashedAtMs = trashedAt,
            expiresAtMs = TrashPolicy.expiresAt(trashedAt, media.dateExpires, autoDeleteDays),
        )
    }
}
