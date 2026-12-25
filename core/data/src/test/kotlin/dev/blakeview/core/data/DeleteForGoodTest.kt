package dev.blakeview.core.data

import android.Manifest
import android.app.AppOpsManager
import android.app.Application
import android.app.PendingIntent
import android.content.ClipData
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.Bundle
import android.os.CancellationSignal
import android.os.Process
import android.provider.MediaStore
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import dev.blakeview.core.data.mediastore.MediaStoreSource
import dev.blakeview.core.data.operations.ActionEvent
import dev.blakeview.core.data.operations.DeleteSummary
import dev.blakeview.core.data.operations.MediaActions
import dev.blakeview.core.data.operations.MediaWriter
import dev.blakeview.core.data.repository.AlbumRepository
import dev.blakeview.core.data.settings.SettingsRepository
import dev.blakeview.core.data.sync.MediaIndexer
import dev.blakeview.core.database.BlakeViewDatabase
import dev.blakeview.core.database.entity.AlbumEntity
import dev.blakeview.core.database.entity.AlbumItemEntity
import dev.blakeview.core.database.entity.MediaEntity
import dev.blakeview.core.database.toModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/** Stand-in for Android's media provider: it holds [files] and notes which requests and queries it receives. */
class RecordingMediaProvider : ContentProvider() {
    val calls = mutableListOf<String>()
    val trashedMatches = mutableListOf<Int>()
    val files: MutableSet<Long> = java.util.concurrent.ConcurrentHashMap.newKeySet()

    /** Ids of each delete request. */
    val requested = java.util.concurrent.CopyOnWriteArrayList<List<Long>>()

    override fun onCreate() = true

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle {
        calls += method
        if (method == "create_delete_request") {
            @Suppress("DEPRECATION")
            val uris = extras!!.getParcelable<ClipData>("clip_data")!!
            requested += List(uris.itemCount) { uris.getItemAt(it).uri.lastPathSegment!!.toLong() }
        }
        val intent = PendingIntent.getActivity(context, 0, Intent(), PendingIntent.FLAG_IMMUTABLE)
        return Bundle().apply {
            putParcelable("result", intent)
            putString("android.intent.extra.TEXT", "v1") // answer to MediaStore.getVersion()
        }
    }

    override fun query(uri: Uri, projection: Array<String>?, args: Bundle?, signal: CancellationSignal?): Cursor {
        trashedMatches += args!!.getInt(MediaStore.QUERY_ARG_MATCH_TRASHED, -1)
        val wanted = Regex("_id IN \\(([^)]*)\\)").find(args.getString("android:query-arg-sql-selection").orEmpty())
            ?.groupValues?.get(1)?.split(",")?.mapTo(HashSet()) { it.trim().toLong() }
        return MatrixCursor(projection!!).apply {
            files.filter { wanted == null || it in wanted }.forEach { id ->
                addRow(projection.map { if (it == "_id") id else 1L }.toTypedArray())
            }
        }
    }

    override fun query(uri: Uri, p: Array<String>?, s: String?, a: Array<String>?, o: String?): Cursor = query(uri, p, null, null)
    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, args: Array<String>?) = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<String>?) = 0
}

/** The app has no trash: deleting asks Android to delete, never to trash, and trashed files are not listed. */
@RunWith(RobolectricTestRunner::class)
class DeleteForGoodTest {

    private lateinit var context: Context
    private lateinit var db: BlakeViewDatabase
    private lateinit var provider: RecordingMediaProvider
    private lateinit var actions: MediaActions
    private lateinit var indexer: MediaIndexer
    private val scope = CoroutineScope(Dispatchers.IO)

    private val photo = MediaEntity(
        id = 1, uri = "content://media/external/images/media/1", displayName = "IMG_1.jpg", relativePath = "DCIM/Camera/",
        volumeName = "external_primary", bucketId = 1, bucketName = "Camera", mimeType = "image/jpeg",
        mediaType = MediaEntity.TYPE_IMAGE, category = 0, size = 100, width = 1, height = 1, orientation = 0,
        durationMs = 0, dateTaken = 1, dateAdded = 1, dateModified = 1, isFavorite = false, isTrashed = false,
        dateExpires = null, generation = 1,
    )

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        shadowOf(context as Application).grantPermissions(
            Manifest.permission.READ_MEDIA_IMAGES,
            Manifest.permission.READ_MEDIA_VIDEO,
        )
        silent(false)
        provider = Robolectric.buildContentProvider(RecordingMediaProvider::class.java).create(MediaStore.AUTHORITY).get()
        db = Room.inMemoryDatabaseBuilder(context, BlakeViewDatabase::class.java).allowMainThreadQueries().build()
        val settings = SettingsRepository(context)
        indexer = MediaIndexer(context, MediaStoreSource(context), db.mediaDao(), settings, Dispatchers.IO, scope)
        actions = MediaActions(MediaWriter(context, db.mediaDao(), indexer, Dispatchers.IO), AlbumRepository(db.albumDao()))
        actions.attach(scope)
    }

    @After
    fun tearDown() {
        scope.cancel()
        db.close()
    }

    /** "Media management" granted or not: with it, Android deletes without asking. */
    private fun silent(on: Boolean) = shadowOf(context.getSystemService(AppOpsManager::class.java)).setMode(
        "android:manage_media", Process.myUid(), context.packageName,
        if (on) AppOpsManager.MODE_ALLOWED else AppOpsManager.MODE_ERRORED,
    )

    private suspend fun addPhotos(count: Int) {
        db.mediaDao().upsert((1L..count).map { photo.copy(id = it, uri = "content://media/external/images/media/$it") })
        provider.files += 1L..count
    }

    /**
     * Deletes the first [count] photos and returns what the user is told: an [ActionEvent] or a
     * [DeleteSummary]. [android] plays Android's part for each request (number from 0, ids): it
     * deletes what it wants from the provider and returns whether it says "approved".
     */
    private suspend fun delete(count: Int, android: (Int, List<Long>) -> Boolean): Any = withTimeout(60_000) {
        val told = async(start = CoroutineStart.UNDISPATCHED) { merge(actions.events, actions.deleteSummary).first { it != null }!! }
        val phone = launch {
            var number = 0
            actions.requests.pending.collect { request ->
                if (request != null) actions.requests.onResult(request.id, android(number++, provider.requested.last()))
            }
        }
        actions.delete((1L..count).map { photo.copy(id = it, uri = "content://media/external/images/media/$it").toModel() })
        told.await().also { phone.cancel() }
    }

    private suspend fun delete(approved: Boolean) = delete(1) { _, ids ->
        if (approved) provider.files -= ids.toSet()
        approved
    }

    @Test
    fun deletingIsPermanentAndForgetsTheFile() = runBlocking {
        addPhotos(1)
        val album = db.albumDao().insert(AlbumEntity(name = "A", createdAt = 0, updatedAt = 0))
        db.albumDao().addItems(listOf(AlbumItemEntity(album, 1, 0)))

        assertEquals(ActionEvent.Deleted(1), delete(approved = true))

        assertEquals(listOf("create_delete_request"), provider.calls.filter { it.startsWith("create_") })
        assertEquals(0, db.mediaDao().count())
        assertEquals(0, db.albumDao().observeAlbums().first().single().itemCount)
        assertTrue(provider.trashedMatches.isNotEmpty())
        assertTrue(provider.trashedMatches.all { it == MediaStore.MATCH_EXCLUDE })
    }

    @Test
    fun decliningAndroidsRequestChangesNothing() = runBlocking {
        addPhotos(1)
        assertIs<ActionEvent.Declined>(delete(approved = false))
        assertEquals(1, db.mediaDao().count())
    }

    @Test
    fun cancellingHalfwayTellsExactlyWhatWasDeleted() = runBlocking {
        addPhotos(1_000)
        val summary = assertIs<DeleteSummary>(
            delete(1_000) { number, ids ->
                if (number == 0) provider.files -= ids.toSet()
                number == 0
            },
        )
        assertEquals(listOf(400, 400), provider.requested.map { it.size })
        assertEquals(400 to 1_000, summary.deleted to summary.total)
        assertEquals((401L..1_000).toList(), summary.remaining.map { it.id })
        assertTrue(summary.cancelled)
        assertEquals(600, db.mediaDao().count())
    }

    @Test
    fun cancelledIsNotBelievedWhenTheFilesAreGone() = runBlocking {
        addPhotos(500)
        val told = delete(500) { _, ids ->
            provider.files -= ids.toSet()
            false
        }
        assertEquals(ActionEvent.Deleted(500), told)
        assertEquals(0, db.mediaDao().count())
    }

    @Test
    fun approvedIsNotBelievedWhenSomeFilesAreStillThere() = runBlocking {
        addPhotos(10)
        val summary = assertIs<DeleteSummary>(
            delete(10) { _, ids ->
                provider.files -= ids.toSet() - setOf(3L, 7L)
                true
            },
        )
        assertEquals(listOf(3L, 7L), summary.remaining.map { it.id })
        assertEquals(8 to false, summary.deleted to summary.cancelled)
        assertEquals(2, db.mediaDao().count())
    }

    @Test
    fun theSummaryIsCorrectedIfAndroidFinishesLater() = runBlocking {
        addPhotos(20)
        assertEquals(0, assertIs<DeleteSummary>(delete(20) { _, _ -> false }).deleted)
        val event = async(start = CoroutineStart.UNDISPATCHED) { actions.events.first() }
        provider.files.clear()
        assertEquals(ActionEvent.Deleted(20), withTimeout(20_000) { event.await() })
        assertEquals(null, actions.deleteSummary.value)
    }

    @Test
    fun withoutQuestionsItGoesInSmallStepsAndRetriesOnItsOwn() = runBlocking {
        silent(true)
        addPhotos(300)
        val seen = mutableListOf<Int>()
        val told = delete(300) { number, ids ->
            seen += actions.progress.value!!.done
            if (number != 1) provider.files -= ids.toSet()
            number != 1 // the second one fails for no reason
        }
        assertEquals(ActionEvent.Deleted(300), told)
        assertTrue(provider.requested.all { it.size <= 100 })
        assertEquals(provider.requested[1], provider.requested[2])
        assertEquals(seen.sorted(), seen)
        assertTrue(seen.toSet().size >= 4, "the counter must move: $seen")
        assertEquals(0, db.mediaDao().count())
    }

    @Test
    fun withoutQuestionsItGivesUpAfterAFewFailures() = runBlocking {
        silent(true)
        addPhotos(50)
        val summary = assertIs<DeleteSummary>(delete(50) { _, _ -> false })
        assertEquals(0 to 50, summary.deleted to summary.remaining.size)
        assertEquals(3, provider.requested.size)
    }

    /** The UI saves the last id it launched; after Android restores the app the new ids must differ. */
    @Test
    fun requestIdsAreNotRepeatedInANewSession() = runBlocking {
        addPhotos(1)
        val ids = List(2) {
            val session = MediaActions(MediaWriter(context, db.mediaDao(), indexer, Dispatchers.IO), AlbumRepository(db.albumDao()))
            session.attach(scope)
            session.delete(listOf(photo.toModel()))
            withTimeout(20_000) { session.requests.pending.first { it != null }!!.id }
        }
        assertNotEquals(ids[0], ids[1])
    }
}
