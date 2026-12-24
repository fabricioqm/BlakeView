package dev.blakeview.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import dev.blakeview.core.database.entity.AlbumEntity
import dev.blakeview.core.database.entity.AlbumItemEntity
import dev.blakeview.core.database.entity.AlbumRow
import kotlinx.coroutines.flow.Flow

@Dao
interface AlbumDao {

    @Query(
        """
        SELECT a.id, a.name, a.createdAt,
               (SELECT COUNT(*) FROM album_items ai JOIN media m ON m.id = ai.mediaId
                WHERE ai.albumId = a.id AND m.isTrashed = 0) AS itemCount,
               c.id AS coverId, c.uri AS coverUri, c.mediaType AS coverType,
               (c.dateModified + c.size) AS coverVersion
        FROM albums a
        LEFT JOIN media c ON c.id = COALESCE(
            (SELECT m.id FROM album_items ai JOIN media m ON m.id = ai.mediaId
             WHERE ai.albumId = a.id AND m.isTrashed = 0 AND m.id = a.coverMediaId),
            (SELECT m.id FROM album_items ai JOIN media m ON m.id = ai.mediaId
             WHERE ai.albumId = a.id AND m.isTrashed = 0 ORDER BY m.dateTaken DESC, m.id DESC LIMIT 1)
        )
        ORDER BY a.updatedAt DESC
        """,
    )
    fun observeAlbums(): Flow<List<AlbumRow>>

    @Query("SELECT * FROM albums WHERE id = :id")
    fun observeAlbum(id: Long): Flow<AlbumEntity?>

    @Query("SELECT COUNT(*) FROM albums WHERE name = :name COLLATE NOCASE AND id != :exceptId")
    suspend fun countWithName(name: String, exceptId: Long = 0): Int

    @Insert
    suspend fun insert(album: AlbumEntity): Long

    @Query("UPDATE albums SET name = :name, updatedAt = :now WHERE id = :id")
    suspend fun rename(id: Long, name: String, now: Long)

    @Query("UPDATE albums SET coverMediaId = :mediaId, updatedAt = :now WHERE id = :id")
    suspend fun setCover(id: Long, mediaId: Long?, now: Long)

    @Query("UPDATE albums SET updatedAt = :now WHERE id = :id")
    suspend fun touch(id: Long, now: Long)

    @Query("DELETE FROM albums WHERE id = :id")
    suspend fun deleteAlbumRow(id: Long)

    @Query("DELETE FROM album_items WHERE albumId = :id")
    suspend fun deleteAllItems(id: Long)

    /** Deleting an album never touches the files, only the grouping. */
    @Transaction
    suspend fun delete(id: Long) {
        deleteAllItems(id)
        deleteAlbumRow(id)
    }

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun addItems(items: List<AlbumItemEntity>): List<Long>

    @Query("DELETE FROM album_items WHERE albumId = :albumId AND mediaId IN (:mediaIds)")
    suspend fun removeItems(albumId: Long, mediaIds: List<Long>)
}
