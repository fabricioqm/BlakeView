package dev.blakeview.core.data

import android.Manifest
import android.app.Application
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import dev.blakeview.core.data.mediastore.MediaStoreGateway
import dev.blakeview.core.data.operations.MediaRequestHost
import dev.blakeview.core.data.repository.TrashRepository
import dev.blakeview.core.data.settings.SettingsRepository
import dev.blakeview.core.data.sync.MediaIndexer
import dev.blakeview.core.database.BlakeViewDatabase
import dev.blakeview.core.database.entity.AlbumEntity
import dev.blakeview.core.database.entity.AlbumItemEntity
import dev.blakeview.core.database.entity.MediaEntity
import dev.blakeview.core.database.entity.TrashEntryEntity
import dev.blakeview.core.model.TrashPolicy
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private fun row(id: Long, generation: Long = 1, trashed: Boolean = false, expires: Long? = null) = MediaEntity(
    id = id, uri = "content://media/external/images/media/$id", displayName = "IMG_$id.jpg", relativePath = "DCIM/Camera/",
    volumeName = "external_primary", bucketId = 1, bucketName = "Camera", mimeType = "image/jpeg",
    mediaType = MediaEntity.TYPE_IMAGE, category = 0, size = 100, width = 1, height = 1, orientation = 0,
    durationMs = 0, dateTaken = id, dateAdded = id, dateModified = id, isFavorite = false, isTrashed = trashed,
    dateExpires = expires, generation = generation,
)

/** In-memory stand-in for MediaStore that records which rows were fetched. */
private class FakeMediaStore : MediaStoreGateway {
    var version = "v1"
    val rows = linkedMapOf<Long, MediaEntity>()
    val fetched = mutableListOf<Long>()
    override fun version() = version
    override fun queryIdGenerations(): Map<Long, Long> = rows.mapValues { it.value.generation }
    override suspend fun queryByIds(ids: Collection<Long>, onChunk: suspend (List<MediaEntity>) -> Unit) {
        fetched += ids
        ids.chunked(2).forEach { chunk -> onChunk(chunk.mapNotNull { rows[it] }) }
    }
}

@RunWith(RobolectricTestRunner::class)
class DataLayerTest {

    private lateinit var context: Context
    private lateinit var db: BlakeViewDatabase
    private lateinit var settings: SettingsRepository
    private val store = FakeMediaStore()

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, BlakeViewDatabase::class.java).allowMainThreadQueries().build()
        settings = SettingsRepository(context)
    }

    @After
    fun tearDown() = db.close()

    private fun grantMediaAccess() {
        shadowOf(context as Application).grantPermissions(
            Manifest.permission.READ_MEDIA_IMAGES,
            Manifest.permission.READ_MEDIA_VIDEO,
        )
    }

    private fun indexer(scope: CoroutineScope, dispatcher: kotlinx.coroutines.CoroutineDispatcher) =
        MediaIndexer(context, store, db.mediaDao(), db.trashDao(), settings, dispatcher, scope)

    @Test
    fun incrementalSyncOnlyFetchesChangesAndRemovesVanishedFiles() = runTest {
        grantMediaAccess()
        val io = UnconfinedTestDispatcher(testScheduler)
        val indexer = indexer(backgroundScope, io)
        (1L..5L).forEach { store.rows[it] = row(it) }

        indexer.syncAndWait()
        assertEquals(5, db.mediaDao().count())
        assertEquals(listOf(5L, 4, 3, 2, 1), store.fetched) // newest first

        // One file modified, one deleted, one added.
        store.fetched.clear()
        store.rows[2] = row(2, generation = 2)
        store.rows.remove(3)
        store.rows[6] = row(6)
        indexer.syncAndWait()

        assertEquals(listOf(6L, 2), store.fetched)
        val ids = db.mediaDao().idGenerations().associate { it.id to it.generation }
        assertEquals(setOf(1L, 2, 4, 5, 6), ids.keys)
        assertEquals(2L, ids[2])

        // Nothing changed: nothing is fetched.
        store.fetched.clear()
        indexer.syncAndWait()
        assertTrue(store.fetched.isEmpty())
    }

    @Test
    fun withoutPermissionNothingIsTouched() = runTest {
        val io = UnconfinedTestDispatcher(testScheduler)
        db.mediaDao().upsert(listOf(row(1)))
        val indexer = indexer(backgroundScope, io)
        store.rows.clear() // without permission MediaStore would return nothing
        indexer.syncAndWait()
        // The existing index (and the albums referencing it) is preserved.
        assertEquals(1, db.mediaDao().count())
    }

    @Test
    fun mediaStoreRebuildTriggersFullRescan() = runTest {
        grantMediaAccess()
        val io = UnconfinedTestDispatcher(testScheduler)
        val indexer = indexer(backgroundScope, io)
        store.rows[1] = row(1)
        indexer.syncAndWait()

        store.version = "v2"
        store.fetched.clear()
        indexer.syncAndWait()
        assertEquals(listOf(1L), store.fetched)
        assertEquals(1, db.mediaDao().count())
    }

    @Test
    fun vanishedFileDoesNotEmptyAlbums() = runTest {
        grantMediaAccess()
        val io = UnconfinedTestDispatcher(testScheduler)
        val indexer = indexer(backgroundScope, io)
        store.rows[1] = row(1)
        indexer.syncAndWait()
        val album = db.albumDao().insert(AlbumEntity(name = "A", createdAt = 0, updatedAt = 0))
        db.albumDao().addItems(listOf(AlbumItemEntity(album, 1, 0)))

        val removed = store.rows.remove(1)!!
        indexer.syncAndWait()
        store.rows[1] = removed // e.g. the SD card is inserted again
        indexer.syncAndWait()
        assertEquals(1, db.albumDao().observeAlbums().first().single().itemCount)
    }

    @Test
    fun trashAutoDeleteHonoursConfiguredPeriod() = runTest {
        val now = 100 * TrashPolicy.DAY_MS
        db.mediaDao().upsert(
            listOf(
                row(1, trashed = true, expires = now + 20 * TrashPolicy.DAY_MS), // trashed 10 days ago
                row(2, trashed = true, expires = now + 29 * TrashPolicy.DAY_MS), // trashed 1 day ago
                row(3),
            ),
        )
        db.trashDao().record(listOf(TrashEntryEntity(2, now - TrashPolicy.DAY_MS)))
        val trash = TrashRepository(db.trashDao(), settings)

        settings.setTrashAutoDeleteDays(7)
        assertEquals(listOf(1L), trash.itemsExpiredByApp(now).map { it.item.id })

        settings.setTrashAutoDeleteDays(TrashPolicy.DISABLED)
        assertTrue(trash.itemsExpiredByApp(now).isEmpty())

        settings.setTrashAutoDeleteDays(30) // Android's own limit: the app does nothing
        assertTrue(trash.itemsExpiredByApp(now).isEmpty())

        settings.setTrashAutoDeleteDays(99) // clamped
        assertEquals(30, settings.current().trashAutoDeleteDays)
    }

    @Test
    fun requestHostWaitsForTheUiAndStopsAtFirstDecline() = runTest {
        val host = MediaRequestHost()
        val sender = PendingIntent.getActivity(context, 0, Intent(), PendingIntent.FLAG_IMMUTABLE).intentSender

        val single = async { host.launch(sender) }
        val pending = host.pending.first { it != null }!!
        host.onResult(pending.id + 100, approved = true) // stale result is ignored
        assertFalse(single.isCompleted)
        host.onResult(pending.id, approved = true)
        assertTrue(single.await())

        val all = async { host.launchAll(listOf(sender, sender, sender)) }
        val first = host.pending.first { it != null }!!
        host.onResult(first.id, approved = false)
        assertFalse(all.await())
        assertEquals(null, host.pending.value) // the remaining requests were never shown
    }
}
