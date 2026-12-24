package dev.blakeview.core.data

import android.content.Context
import android.os.Looper
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.test.core.app.ApplicationProvider
import dev.blakeview.core.data.settings.BackgroundRotation
import dev.blakeview.core.data.settings.SettingsRepository
import dev.blakeview.core.model.BackgroundUnit
import dev.blakeview.core.model.BackgroundMode
import dev.blakeview.core.model.GalleryPicture
import dev.blakeview.core.model.UserSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
class BackgroundSettingsTest {

    private val settings = SettingsRepository(ApplicationProvider.getApplicationContext<Context>())

    @Test
    fun theChosenPictureIsStored() = runTest {
        settings.setBackgroundMode(BackgroundMode.FIXED)
        settings.setFixedBackground(GalleryPicture.FIRE)
        settings.refreshBackground(leaving = true)
        assertEquals(GalleryPicture.FIRE, settings.background.first().picture)
    }

    @Test
    fun noBackgroundIsStoredToo() = runTest {
        settings.setBackgroundMode(BackgroundMode.RANDOM)
        settings.setBackgroundMode(BackgroundMode.NONE)
        settings.refreshBackground(leaving = true)
        assertNull(settings.background.first().picture)
    }

    @Test
    fun theTimeIsStoredWithinItsLimits() = runTest {
        settings.setBackgroundInterval(90, BackgroundUnit.SECONDS)
        assertEquals(90 to BackgroundUnit.SECONDS, settings.background.first().run { every to unit })
        settings.setBackgroundInterval(0, BackgroundUnit.HOURS)
        assertEquals(1 to BackgroundUnit.HOURS, settings.background.first().run { every to unit })
        settings.setBackgroundInterval(5_000, BackgroundUnit.DAYS)
        assertEquals(999 to BackgroundUnit.DAYS, settings.background.first().run { every to unit })
    }

    @Test
    fun changesByItselfOnlyWhileTheGalleryIsSeenAndTheOtherSettingsDoNotNotice() = runBlocking {
        settings.setBackgroundMode(BackgroundMode.RANDOM)
        settings.setBackgroundOnOpen(false)
        settings.setBackgroundInterval(1, BackgroundUnit.SECONDS)
        GalleryPicture.entries.filter { it !in settings.background.first().pool }.forEach { settings.toggleRandomBackground(it) }
        val others = mutableListOf<UserSettings>()
        val watcher = launch(Dispatchers.Default) { settings.settings.collect { others += it } }

        val rotation = BackgroundRotation(settings, this)
        val seen = withTimeout(10_000) { rotation.background.map { it.picture }.distinctUntilChanged().take(3).toList() }
        assertEquals(3, seen.size)

        val last = settings.background.first().picture
        delay(1_500)
        assertEquals(last, settings.background.first().picture)
        assertEquals(1, others.size)
        watcher.cancel()
    }

    @Test
    fun goingOutOfSightLeavesAnotherPictureReadyForTheNextOpening() {
        val app = object : LifecycleOwner {
            override val lifecycle = LifecycleRegistry(this)
        }
        fun shown() = runBlocking { settings.background.first().picture }
        runBlocking {
            settings.setBackgroundMode(BackgroundMode.RANDOM)
            settings.setBackgroundOnOpen(true)
        }
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        BackgroundRotation(settings, scope).start(app.lifecycle)
        var last = shown()
        repeat(3) {
            app.lifecycle.currentState = Lifecycle.State.STARTED
            settle()
            assertEquals(last, shown())
            app.lifecycle.currentState = Lifecycle.State.CREATED
            settle { shown() != last }
            assertNotEquals(last, shown())
            last = shown()
        }
        scope.cancel()
    }

    /** Lets the main thread and the storage work until [done], or for a moment when nothing should happen. */
    private fun settle(done: () -> Boolean = { false }) {
        repeat(if (done()) 1 else 40) {
            shadowOf(Looper.getMainLooper()).idle()
            if (done()) return
            Thread.sleep(10)
        }
    }

    @Test
    fun randomUsesOnlyTheMarkedPicturesAndChangesOnEveryOpening() = runTest {
        val marked = setOf(GalleryPicture.CYBER, GalleryPicture.PASTEL)
        settings.setBackgroundMode(BackgroundMode.RANDOM)
        settings.setBackgroundOnOpen(true)
        marked.filter { it !in settings.background.first().pool }.forEach { settings.toggleRandomBackground(it) }
        (settings.background.first().pool - marked).forEach { settings.toggleRandomBackground(it) }

        val before = settings.background.first()
        assertEquals(marked, before.pool)
        assertTrue(before.picture in marked)
        settings.refreshBackground()
        assertEquals(before, settings.background.first())
        settings.refreshBackground(leaving = true)
        assertNotEquals(before.picture, settings.background.first().picture)
        assertTrue(settings.background.first().picture in marked)
    }
}
