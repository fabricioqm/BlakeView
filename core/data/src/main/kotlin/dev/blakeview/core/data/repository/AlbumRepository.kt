package dev.blakeview.core.data.repository

import dev.blakeview.core.database.dao.AlbumDao
import dev.blakeview.core.database.entity.AlbumEntity
import dev.blakeview.core.database.entity.AlbumItemEntity
import dev.blakeview.core.database.toModel
import dev.blakeview.core.model.Album
import dev.blakeview.core.model.FileNames
import dev.blakeview.core.model.NameError
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

sealed interface AlbumNameResult {
    data class Ok(val albumId: Long) : AlbumNameResult
    data class Invalid(val error: NameError) : AlbumNameResult
    data object AlreadyExists : AlbumNameResult
}

/** Virtual albums: they only reference files, never copy or move them. */
@Singleton
class AlbumRepository @Inject constructor(
    private val albumDao: AlbumDao,
) {
    fun observeAlbums(): Flow<List<Album>> = albumDao.observeAlbums().map { rows -> rows.map { it.toModel() } }

    fun observeAlbumName(id: Long): Flow<String?> = albumDao.observeAlbum(id).map { it?.name }

    suspend fun create(name: String, initialMediaIds: Collection<Long> = emptyList()): AlbumNameResult {
        val clean = name.trim()
        FileNames.validate(clean)?.let { return AlbumNameResult.Invalid(it) }
        if (albumDao.countWithName(clean) > 0) return AlbumNameResult.AlreadyExists
        val now = System.currentTimeMillis()
        val id = albumDao.insert(AlbumEntity(name = clean, createdAt = now, updatedAt = now))
        if (initialMediaIds.isNotEmpty()) addItems(id, initialMediaIds)
        return AlbumNameResult.Ok(id)
    }

    suspend fun rename(id: Long, name: String): AlbumNameResult {
        val clean = name.trim()
        FileNames.validate(clean)?.let { return AlbumNameResult.Invalid(it) }
        if (albumDao.countWithName(clean, exceptId = id) > 0) return AlbumNameResult.AlreadyExists
        albumDao.rename(id, clean, System.currentTimeMillis())
        return AlbumNameResult.Ok(id)
    }

    suspend fun delete(id: Long) = albumDao.delete(id)

    /** Returns how many items were actually added (already present ones are ignored). */
    suspend fun addItems(albumId: Long, mediaIds: Collection<Long>): Int {
        val now = System.currentTimeMillis()
        val inserted = albumDao.addItems(mediaIds.map { AlbumItemEntity(albumId, it, now) })
        albumDao.touch(albumId, now)
        return inserted.count { it != -1L }
    }

    suspend fun removeItems(albumId: Long, mediaIds: Collection<Long>) {
        mediaIds.chunked(500).forEach { albumDao.removeItems(albumId, it) }
        albumDao.touch(albumId, System.currentTimeMillis())
    }

    suspend fun setCover(albumId: Long, mediaId: Long) =
        albumDao.setCover(albumId, mediaId, System.currentTimeMillis())
}
