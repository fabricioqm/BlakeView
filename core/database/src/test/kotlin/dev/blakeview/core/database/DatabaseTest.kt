package dev.blakeview.core.database

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import dev.blakeview.core.database.entity.AlbumEntity
import dev.blakeview.core.database.entity.AlbumItemEntity
import dev.blakeview.core.database.entity.FileHashEntity
import dev.blakeview.core.database.entity.MediaEntity
import dev.blakeview.core.database.entity.TrashEntryEntity
import dev.blakeview.core.model.MediaCategory
import dev.blakeview.core.model.MediaFilter
import dev.blakeview.core.model.MediaSource
import dev.blakeview.core.model.SortField
import dev.blakeview.core.model.SortOrder
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
class DatabaseTest {

    private lateinit var db: BlakeViewDatabase

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, BlakeViewDatabase::class.java).allowMainThreadQueries().build()
    }

    @After
    fun tearDown() = db.close()

    private fun entity(
        id: Long,
        name: String = "IMG_$id.jpg",
        path: String = "DCIM/Camera/",
        bucket: Long = 1,
        type: Int = MediaEntity.TYPE_IMAGE,
        category: MediaCategory = MediaCategory.CAMERA,
        size: Long = id * 100,
        date: Long = id * 1000,
        favorite: Boolean = false,
        trashed: Boolean = false,
        mime: String = if (type == MediaEntity.TYPE_VIDEO) "video/mp4" else "image/jpeg",
        expires: Long? = null,
    ) = MediaEntity(
        id = id, uri = "content://media/external/images/media/$id", displayName = name, relativePath = path,
        volumeName = "external_primary", bucketId = bucket, bucketName = path.trimEnd('/').substringAfterLast('/'),
        mimeType = mime, mediaType = type, category = category.ordinal, size = size, width = 10, height = 10,
        orientation = 0, durationMs = 0, dateTaken = date, dateAdded = date, dateModified = date,
        isFavorite = favorite, isTrashed = trashed, dateExpires = expires, generation = 1,
    )

    private suspend fun ids(source: MediaSource, sort: SortOrder = SortOrder.Default): List<Long> =
        (if (source is MediaSource.Album) db.mediaDao().observeWithAlbums(MediaQueries.forSource(source, sort)) else if (source is MediaSource.Duplicates) db.mediaDao().observeWithHashes(MediaQueries.forSource(source, sort)) else db.mediaDao().observe(MediaQueries.forSource(source, sort))).first().map { it.id }

    private suspend fun seed() {
        db.mediaDao().upsert(
            listOf(
                entity(1, name = "playa_verano.jpg", size = 500),
                entity(2, name = "b.mp4", type = MediaEntity.TYPE_VIDEO, size = 9000),
                entity(3, name = "Screenshot_1.png", path = "Pictures/Screenshots/", bucket = 2, category = MediaCategory.SCREENSHOT, favorite = true),
                entity(4, name = "meme.gif", path = "Download/", bucket = 3, category = MediaCategory.DOWNLOAD, mime = "image/gif"),
                entity(5, name = "borrada.jpg", trashed = true, expires = 50_000),
                entity(6, name = "playa100%.jpg", path = "Pictures/Viajes/", bucket = 4, category = MediaCategory.OTHER),
            ),
        )
    }

    @Test
    fun timelineExcludesTrashAndRespectsFiltersAndSort() = runTest {
        seed()
        assertEquals(listOf(6L, 4, 3, 2, 1), ids(MediaSource.Timeline()))
        assertEquals(listOf(1L, 2, 3, 4, 6), ids(MediaSource.Timeline(), SortOrder(SortField.DATE, descending = false)))
        assertEquals(listOf(2L), ids(MediaSource.Timeline(MediaFilter.VIDEOS)))
        assertEquals(listOf(6L, 4, 3, 1), ids(MediaSource.Timeline(MediaFilter.PHOTOS)))
        assertEquals(listOf(3L), ids(MediaSource.Timeline(MediaFilter.SCREENSHOTS)))
        assertEquals(listOf(4L), ids(MediaSource.Timeline(MediaFilter.GIFS)))
        assertEquals(listOf(2L, 6, 4, 3, 1).take(1), ids(MediaSource.Timeline(), SortOrder(SortField.SIZE)).take(1))
        // Case-insensitive: "playa100%" < "playa_verano" ('1' < '_'), "Screenshot" sorted as "screenshot".
        assertEquals(listOf(2L, 4, 6, 1, 3), ids(MediaSource.Timeline(), SortOrder(SortField.NAME, descending = false)))
    }

    @Test
    fun folderFavoritesAndLargest() = runTest {
        seed()
        assertEquals(listOf(2L, 1), ids(MediaSource.Folder(1)))
        assertEquals(listOf(3L), ids(MediaSource.Favorites))
        assertEquals(2L, ids(MediaSource.LargestFirst).first())
        assertEquals(listOf(5L), ids(MediaSource.Trash))
    }

    @Test
    fun searchMatchesNameFolderAndPathWithLiteralWildcards() = runTest {
        seed()
        assertEquals(listOf(6L, 1), ids(MediaSource.Search("playa")))
        // '%' and '_' are literal characters, not SQL wildcards.
        assertEquals(listOf(6L), ids(MediaSource.Search("100%")))
        assertEquals(listOf(1L), ids(MediaSource.Search("playa_")))
        // Every word must match (name + folder).
        assertEquals(listOf(6L), ids(MediaSource.Search("playa viajes")))
        assertEquals(listOf(3L), ids(MediaSource.Search("screenshots")))
        assertEquals(emptyList(), ids(MediaSource.Search("borrada"))) // trashed items are not searched
    }

    @Test
    fun foldersAggregateCountSizeAndCover() = runTest {
        seed()
        val folders = db.mediaDao().observeFolders().first().associateBy { it.bucketId }
        val camera = folders.getValue(1)
        assertEquals(2, camera.itemCount) // trashed item 5 excluded
        assertEquals(9500, camera.totalSize)
        assertEquals(2L, camera.coverId) // most recent non-trashed
        assertEquals(4, folders.size)
    }

    @Test
    fun albumsCountCoverAndDeletionKeepFiles() = runTest {
        seed()
        val albumId = db.albumDao().insert(AlbumEntity(name = "Viaje", createdAt = 1, updatedAt = 1))
        db.albumDao().addItems(listOf(1L, 5L, 6L).map { AlbumItemEntity(albumId, it, 1) })
        // Adding again is ignored (no duplicates in the album).
        val again = db.albumDao().addItems(listOf(AlbumItemEntity(albumId, 1, 2)))
        assertEquals(listOf(-1L), again)

        var album = db.albumDao().observeAlbums().first().single()
        assertEquals(2, album.itemCount) // trashed item hidden
        assertEquals(6L, album.coverId)
        assertEquals(listOf(6L, 1), ids(MediaSource.Album(albumId)))

        db.albumDao().setCover(albumId, 1, 3)
        album = db.albumDao().observeAlbums().first().single()
        assertEquals(1L, album.coverId)

        db.albumDao().delete(albumId)
        assertTrue(db.albumDao().observeAlbums().first().isEmpty())
        assertEquals(5, ids(MediaSource.Timeline()).size) // files untouched
    }

    @Test
    fun vanishedFilesKeepAlbumLinks() = runTest {
        seed()
        val albumId = db.albumDao().insert(AlbumEntity(name = "A", createdAt = 1, updatedAt = 1))
        db.albumDao().addItems(listOf(AlbumItemEntity(albumId, 1, 1)))
        db.mediaDao().deleteVanished(listOf(1L))
        assertEquals(0, db.albumDao().observeAlbums().first().single().itemCount)
        // The file comes back (e.g. SD card re-inserted): the album shows it again.
        db.mediaDao().upsert(listOf(entity(1)))
        assertEquals(1, db.albumDao().observeAlbums().first().single().itemCount)
    }

    @Test
    fun trashRowsUseRecordedDateAndPruneStaleEntries() = runTest {
        seed()
        db.trashDao().record(listOf(TrashEntryEntity(5, 12345), TrashEntryEntity(1, 999)))
        val rows = db.trashDao().observeTrash().first()
        assertEquals(listOf(5L), rows.map { it.media.id })
        assertEquals(12345L, rows.single().trashedAt)
        db.trashDao().pruneStale() // item 1 is not trashed: its entry is removed
        db.mediaDao().upsert(listOf(entity(5, trashed = false)))
        db.trashDao().pruneStale()
        assertTrue(db.trashDao().getTrash().isEmpty())
    }

    @Test
    fun duplicatesRequireTwoValidMatchingHashes() = runTest {
        db.mediaDao().upsert(
            listOf(
                entity(10, size = 777, date = 5), entity(11, size = 777, date = 6), entity(12, size = 777, date = 7),
                entity(13, size = 777, date = 8, trashed = true), entity(14, size = 5, date = 9),
            ),
        )
        val candidates = db.hashDao().sameSizeCandidates().map { it.id }.sorted()
        assertEquals(listOf(10L, 11, 12), candidates)

        db.hashDao().upsert(
            listOf(
                FileHashEntity(10, 777, 5, "p", "AAA"),
                FileHashEntity(11, 777, 6, "p", "AAA"),
                FileHashEntity(12, 777, 999, "p", "AAA"), // stale hash: file modified since
                FileHashEntity(13, 777, 8, "p", "AAA"), // trashed
            ),
        )
        val dups = db.hashDao().observeDuplicates().first()
        assertEquals(listOf(10L, 11), dups.map { it.media.id })
        assertEquals(listOf(10L, 11), ids(MediaSource.Duplicates("AAA")))
    }

    @Test
    fun nameConflictCheckIsCaseInsensitive() = runTest {
        seed()
        assertEquals(1, db.mediaDao().countWithName("external_primary", "DCIM/Camera/", "PLAYA_VERANO.JPG"))
        assertEquals(0, db.mediaDao().countWithName("external_primary", "Pictures/", "playa_verano.jpg"))
    }

    @Test
    fun categoryStatsSplitByTypeAndExcludeTrash() = runTest {
        seed()
        val stats = db.mediaDao().observeCategoryStats().first()
        val camera = stats.filter { it.category == MediaCategory.CAMERA.ordinal }
        assertEquals(2, camera.size) // image + video rows
        assertEquals(1, camera.single { it.mediaType == MediaEntity.TYPE_IMAGE }.itemCount)
        assertNull(stats.firstOrNull { it.itemCount == 0 })
    }
}
