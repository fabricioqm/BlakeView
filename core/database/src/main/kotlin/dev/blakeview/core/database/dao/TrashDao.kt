package dev.blakeview.core.database.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import dev.blakeview.core.database.entity.TrashEntryEntity
import dev.blakeview.core.database.entity.TrashRow
import kotlinx.coroutines.flow.Flow

@Dao
interface TrashDao {

    @Query(
        """
        SELECT media.*, trash_entries.trashedAt AS trashedAt FROM media
        LEFT JOIN trash_entries ON trash_entries.mediaId = media.id
        WHERE media.isTrashed = 1
        ORDER BY media.dateExpires DESC, media.id DESC
        """,
    )
    fun observeTrash(): Flow<List<TrashRow>>

    @Query(
        """
        SELECT media.*, trash_entries.trashedAt AS trashedAt FROM media
        LEFT JOIN trash_entries ON trash_entries.mediaId = media.id
        WHERE media.isTrashed = 1
        """,
    )
    suspend fun getTrash(): List<TrashRow>

    @Upsert
    suspend fun record(entries: List<TrashEntryEntity>)

    @Query("DELETE FROM trash_entries WHERE mediaId IN (:ids)")
    suspend fun remove(ids: List<Long>)

    /** Forget entries for files that are no longer in the trash (restored elsewhere, purged…). */
    @Query("DELETE FROM trash_entries WHERE mediaId NOT IN (SELECT id FROM media WHERE isTrashed = 1)")
    suspend fun pruneStale()
}
