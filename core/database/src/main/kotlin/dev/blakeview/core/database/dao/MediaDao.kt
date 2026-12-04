package dev.blakeview.core.database.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.RawQuery
import androidx.room.Transaction
import androidx.room.Upsert
import androidx.sqlite.db.SupportSQLiteQuery
import dev.blakeview.core.database.entity.AlbumItemEntity
import dev.blakeview.core.database.entity.CategoryStatsRow
import dev.blakeview.core.database.entity.FileHashEntity
import dev.blakeview.core.database.entity.FolderRow
import dev.blakeview.core.database.entity.IdGeneration
import dev.blakeview.core.database.entity.MediaEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface MediaDao {

    /** For queries that only read the media table (timeline, folders, search…). */
    @RawQuery(observedEntities = [MediaEntity::class])
    fun observe(query: SupportSQLiteQuery): Flow<List<MediaEntity>>

    /** For album contents: also re-runs when items are added to / removed from albums. */
    @RawQuery(observedEntities = [MediaEntity::class, AlbumItemEntity::class])
    fun observeWithAlbums(query: SupportSQLiteQuery): Flow<List<MediaEntity>>

    /** For duplicate groups: also re-runs when hashes change. */
    @RawQuery(observedEntities = [MediaEntity::class, FileHashEntity::class])
    fun observeWithHashes(query: SupportSQLiteQuery): Flow<List<MediaEntity>>

    @RawQuery
    suspend fun query(query: SupportSQLiteQuery): List<MediaEntity>

    @Query("SELECT * FROM media WHERE id = :id")
    fun observeById(id: Long): Flow<MediaEntity?>

    @Query("SELECT * FROM media WHERE id IN (:ids)")
    suspend fun getByIds(ids: List<Long>): List<MediaEntity>

    @Query("SELECT id, generation FROM media")
    suspend fun idGenerations(): List<IdGeneration>

    @Query("SELECT COUNT(*) FROM media")
    suspend fun count(): Int

    @Upsert
    suspend fun upsert(items: List<MediaEntity>)

    @Query("DELETE FROM media WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<Long>)

    @Query("DELETE FROM album_items WHERE mediaId IN (:ids)")
    suspend fun deleteAlbumLinks(ids: List<Long>)

    @Query("DELETE FROM file_hashes WHERE mediaId IN (:ids)")
    suspend fun deleteHashes(ids: List<Long>)

    @Query("DELETE FROM trash_entries WHERE mediaId IN (:ids)")
    suspend fun deleteTrashEntries(ids: List<Long>)

    /**
     * Removes rows of files that are no longer visible. Album links are intentionally kept: a file
     * can disappear temporarily (SD card removed, permission revoked) and MediaStore never reuses
     * ids, so stale links are harmless and albums are not emptied by accident.
     */
    @Transaction
    suspend fun deleteVanished(ids: List<Long>) {
        ids.chunked(CHUNK).forEach { chunk ->
            deleteByIds(chunk)
            deleteHashes(chunk)
        }
    }

    @Query("DELETE FROM media")
    suspend fun clear()

    /** Real folders with item count, size and the most recent item as cover. */
    @Query(
        """
        SELECT g.bucketId, g.bucketName, g.relativePath, g.volumeName, g.itemCount, g.totalSize,
               g.latestDate, c.id AS coverId, c.uri AS coverUri, c.mediaType AS coverType,
               (c.dateModified + c.size) AS coverVersion
        FROM (
            SELECT m.bucketId, m.bucketName, m.relativePath, m.volumeName, COUNT(*) AS itemCount,
                   SUM(m.size) AS totalSize, MAX(m.dateTaken) AS latestDate,
                   (SELECT m2.id FROM media m2 WHERE m2.bucketId = m.bucketId AND m2.isTrashed = 0
                    ORDER BY m2.dateTaken DESC, m2.id DESC LIMIT 1) AS coverId
            FROM media m WHERE m.isTrashed = 0 GROUP BY m.bucketId
        ) g
        LEFT JOIN media c ON c.id = g.coverId
        ORDER BY g.latestDate DESC
        """,
    )
    fun observeFolders(): Flow<List<FolderRow>>

    @Query(
        """
        SELECT category, mediaType, COUNT(*) AS itemCount, SUM(size) AS totalSize
        FROM media WHERE isTrashed = 0 GROUP BY category, mediaType
        """,
    )
    fun observeCategoryStats(): Flow<List<CategoryStatsRow>>

    @Query("SELECT COUNT(*) FROM media WHERE isTrashed = 0 AND isFavorite = 1")
    fun observeFavoriteCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM media WHERE isTrashed = 0 AND mimeType = 'image/gif'")
    fun observeGifCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM media WHERE isTrashed = 1")
    fun observeTrashCount(): Flow<Int>

    @Query(
        """
        SELECT COUNT(*) FROM media WHERE isTrashed = 0 AND relativePath = :relativePath
        AND volumeName = :volumeName AND displayName = :displayName COLLATE NOCASE
        """,
    )
    suspend fun countWithName(volumeName: String, relativePath: String, displayName: String): Int

    companion object {
        const val CHUNK = 500
    }
}
