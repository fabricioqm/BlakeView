package dev.blakeview.core.data

import android.Manifest
import android.app.Application
import android.app.PendingIntent
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.Bundle
import android.os.CancellationSignal
import android.provider.MediaStore
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import dev.blakeview.core.data.mediastore.MediaStoreSource
import dev.blakeview.core.data.operations.ActionEvent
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
import kotlin.test.assertTrue

/** Stand-in for Android's media provider: it notes which requests and queries it receives. */
class RecordingMediaProvider : ContentProvider() {
    val calls = mutableListOf<String>()
    val trashedMatches = mutableListOf<Int>()

    override fun onCreate() = true

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle {
        calls += method
        val intent = PendingIntent.getActivity(context, 0, Intent(), PendingIntent.FLAG_IMMUTABLE)
        return Bundle().apply {
            putParcelable("result", intent)
            putString("android.intent.extra.TEXT", "v1") // answer to MediaStore.getVersion()
        }
    }

    override fun query(uri: Uri, projection: Array<String>?, args: Bundle?, signal: CancellationSignal?): Cursor {
        trashedMatches += args!!.getInt(MediaStore.QUERY_ARG_MATCH_TRASHED, -1)
        return MatrixCursor(projection!!)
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
        provider = Robolectric.buildContentProvider(RecordingMediaProvider::class.java).create(MediaStore.AUTHORITY).get()
        db = Room.inMemoryDatabaseBuilder(context, BlakeViewDatabase::class.java).allowMainThreadQueries().build()
        val settings = SettingsRepository(context)
        val indexer = MediaIndexer(context, MediaStoreSource(context), db.mediaDao(), settings, Dispatchers.IO, scope)
        actions = MediaActions(MediaWriter(context, db.mediaDao(), indexer, Dispatchers.IO), AlbumRepository(db.albumDao()))
        actions.attach(scope)
    }

    @After
    fun tearDown() {
        scope.cancel()
        db.close()
    }

    /** Deletes [photo], answering Android's request with [approved], and returns what the user is told. */
    private suspend fun delete(approved: Boolean): ActionEvent = withTimeout(20_000) {
        val event = async(start = CoroutineStart.UNDISPATCHED) { actions.events.first() }
        actions.delete(listOf(photo.toModel()))
        val request = actions.requests.pending.first { it != null }!!
        actions.requests.onResult(request.id, approved)
        event.await()
    }

    @Test
    fun deletingIsPermanentAndForgetsTheFile() = runBlocking {
        db.mediaDao().upsert(listOf(photo))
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
        db.mediaDao().upsert(listOf(photo))
        assertIs<ActionEvent.Declined>(delete(approved = false))
        assertEquals(1, db.mediaDao().count())
    }
}
