package dev.blakeview.core.data.repository

import dev.blakeview.core.data.di.DefaultDispatcher
import dev.blakeview.core.database.MediaQueries
import dev.blakeview.core.database.dao.MediaDao
import dev.blakeview.core.database.entity.CategoryStatsRow
import dev.blakeview.core.database.entity.MediaEntity
import dev.blakeview.core.database.toModel
import dev.blakeview.core.model.CategoryStats
import dev.blakeview.core.model.Folder
import dev.blakeview.core.model.MediaCategory
import dev.blakeview.core.model.MediaItem
import dev.blakeview.core.model.MediaSource
import dev.blakeview.core.model.MediaType
import dev.blakeview.core.model.SortOrder
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/** Read access to the indexed photos and videos. */
@Singleton
class MediaRepository @Inject constructor(
    private val mediaDao: MediaDao,
    @DefaultDispatcher private val defaultDispatcher: CoroutineDispatcher,
) {
    fun observe(source: MediaSource, sort: SortOrder = SortOrder.Default): Flow<List<MediaItem>> {
        val query = MediaQueries.forSource(source, sort)
        val rows = when (source) {
            is MediaSource.Album -> mediaDao.observeWithAlbums(query)
            is MediaSource.Duplicates -> mediaDao.observeWithHashes(query)
            else -> mediaDao.observe(query)
        }
        return rows
            .distinctUntilChanged()
            .map { list -> list.map(MediaEntity::toModel) }
            .flowOn(defaultDispatcher)
    }

    fun observeItem(id: Long): Flow<MediaItem?> =
        mediaDao.observeById(id).map { it?.toModel() }.distinctUntilChanged()

    suspend fun getByIds(ids: Collection<Long>): List<MediaItem> =
        ids.chunked(MediaDao.CHUNK).flatMap { mediaDao.getByIds(it) }.map(MediaEntity::toModel)

    fun observeFolders(): Flow<List<Folder>> =
        mediaDao.observeFolders().map { rows -> rows.map { it.toModel() } }.flowOn(defaultDispatcher)

    fun observeCategoryStats(): Flow<List<CategoryStats>> =
        mediaDao.observeCategoryStats().map { rows -> rows.map { it.toModel() } }

    fun observeFavoriteCount(): Flow<Int> = mediaDao.observeFavoriteCount()
    fun observeGifCount(): Flow<Int> = mediaDao.observeGifCount()
    fun observeTrashCount(): Flow<Int> = mediaDao.observeTrashCount()

    private fun CategoryStatsRow.toModel() = CategoryStats(
        category = MediaCategory.entries.getOrElse(category) { MediaCategory.OTHER },
        type = if (mediaType == MediaEntity.TYPE_VIDEO) MediaType.VIDEO else MediaType.IMAGE,
        count = itemCount,
        totalSize = totalSize,
    )
}
