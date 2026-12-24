package dev.blakeview.core.database.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import dev.blakeview.core.database.entity.FileHashEntity
import dev.blakeview.core.database.entity.HashedMediaRow
import dev.blakeview.core.database.entity.MediaEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface HashDao {

    /** Only files sharing their exact size with another file can be duplicates. */
    @Query(
        """
        SELECT * FROM media WHERE isTrashed = 0 AND size > 0 AND size IN (
            SELECT size FROM media WHERE isTrashed = 0 AND size > 0 GROUP BY size HAVING COUNT(*) > 1
        ) ORDER BY size DESC
        """,
    )
    suspend fun sameSizeCandidates(): List<MediaEntity>

    @Query("SELECT * FROM file_hashes WHERE mediaId IN (:ids)")
    suspend fun getByIds(ids: List<Long>): List<FileHashEntity>

    @Upsert
    suspend fun upsert(hashes: List<FileHashEntity>)

    @Query(
        """
        SELECT media.*, h.fullHash AS fullHash FROM media
        JOIN file_hashes h ON h.mediaId = media.id
        WHERE media.isTrashed = 0 AND h.fullHash IS NOT NULL AND h.size = media.size
          AND h.dateModified = media.dateModified
          AND h.fullHash IN (
            SELECT h2.fullHash FROM file_hashes h2 JOIN media m2 ON m2.id = h2.mediaId
            WHERE m2.isTrashed = 0 AND h2.fullHash IS NOT NULL AND h2.size = m2.size
              AND h2.dateModified = m2.dateModified
            GROUP BY h2.fullHash HAVING COUNT(*) > 1
          )
        ORDER BY media.size DESC, h.fullHash, media.dateTaken ASC, media.id ASC
        """,
    )
    fun observeDuplicates(): Flow<List<HashedMediaRow>>
}
