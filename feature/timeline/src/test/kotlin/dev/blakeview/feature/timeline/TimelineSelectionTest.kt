package dev.blakeview.feature.timeline

import android.Manifest
import android.app.Application
import android.content.Context
import android.os.Looper
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import dev.blakeview.core.data.mediastore.MediaStoreGateway
import dev.blakeview.core.data.operations.MediaActions
import dev.blakeview.core.data.operations.MediaWriter
import dev.blakeview.core.data.repository.AlbumRepository
import dev.blakeview.core.data.repository.MediaRepository
import dev.blakeview.core.data.repository.TrashRepository
import dev.blakeview.core.data.settings.SettingsRepository
import dev.blakeview.core.data.sync.MediaIndexer
import dev.blakeview.core.database.BlakeViewDatabase
import dev.blakeview.core.database.entity.MediaEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import kotlin.test.assertEquals
import kotlin.test.fail

private fun row(id: Long) = MediaEntity(
    id = id, uri = "content://media/external/images/media/$id", displayName = "IMG_$id.jpg", relativePath = "DCIM/Camera/",
    volumeName = "external_primary", bucketId = 1, bucketName = "Camera", mimeType = "image/jpeg",
    mediaType = MediaEntity.TYPE_IMAGE, category = 0, size = 100, width = 1, height = 1, orientation = 0,
    durationMs = 0, dateTaken = id, dateAdded = id, dateModified = id, isFavorite = false, isTrashed = false,
    dateExpires = null, generation = 1,
)

private object EmptyMediaStore : MediaStoreGateway {
    override fun version() = "v1"
    override fun queryIdGenerations(): Map<Long, Long> = emptyMap()
    override suspend fun queryByIds(ids: Collection<Long>, onChunk: suspend (List<MediaEntity>) -> Unit) = Unit
}

/**
 * Regression test: deleting, sharing or "select all" did nothing because the list behind the
 * selection was only loaded while some UI collected it, and no screen did.
 */
@RunWith(RobolectricTestRunner::class)
class TimelineSelectionTest {

    private lateinit var context: Context
    private lateinit var db: BlakeViewDatabase
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        shadowOf(context as Application).grantPermissions(
            Manifest.permission.READ_MEDIA_IMAGES,
            Manifest.permission.READ_MEDIA_VIDEO,
        )
        db = Room.inMemoryDatabaseBuilder(context, BlakeViewDatabase::class.java).allowMainThreadQueries().build()
    }

    @After
    fun tearDown() {
        scope.cancel()
        db.close()
    }

    private fun viewModel(): TimelineViewModel {
        val io = Dispatchers.IO
        val settings = SettingsRepository(context)
        val indexer = MediaIndexer(context, EmptyMediaStore, db.mediaDao(), db.trashDao(), settings, io, scope)
        val trash = TrashRepository(db.trashDao(), settings)
        val albums = AlbumRepository(db.albumDao())
        val writer = MediaWriter(context, db.mediaDao(), trash, indexer, io)
        return TimelineViewModel(
            actions = MediaActions(writer, albums, settings),
            mediaRepository = MediaRepository(db.mediaDao(), Dispatchers.Default),
            albumRepository = albums,
            settingsRepository = settings,
            indexer = indexer,
            defaultDispatcher = Dispatchers.Default,
        )
    }

    /** Runs main-thread work (ViewModel coroutines) until [condition] holds, without subscribing to anything. */
    private fun awaitMain(what: String, condition: () -> Boolean) {
        repeat(200) {
            shadowOf(Looper.getMainLooper()).idle()
            if (condition()) return
            Thread.sleep(10)
        }
        fail("Timed out waiting for: $what")
    }

    @Test
    fun selectionActionsSeeTheItemsEvenWhenNoScreenCollectsThem() {
        runBlocking { db.mediaDao().upsert(listOf(row(1), row(2), row(3))) }
        val vm = viewModel()
        try {
            // Nothing collects vm.items or vm.uiState here, exactly like the real screens.
            awaitMain("the timeline items to load") { vm.items.value.size == 3 }

            vm.setSelection(setOf(1L, 3L))
            assertEquals(setOf(1L, 3L), vm.selectedItems().map { it.id }.toSet())

            vm.selectAll()
            assertEquals(setOf(1L, 2L, 3L), vm.selection.value)
        } finally {
            vm.viewModelScope.cancel()
        }
    }
}
