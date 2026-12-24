package dev.blakeview.core.model

import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.random.Random
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class GalleryBackgroundTest {

    private val zone = ZoneId.of("America/Lima")
    private fun at(day: Int, hour: Int, minute: Int = 0, second: Int = 0) =
        LocalDateTime.of(2026, 12, day, hour, minute, second).atZone(zone).toInstant().toEpochMilli()

    private fun GalleryBackground.at(now: Long, leaving: Boolean = false) = refreshed(now, leaving, zone, Random(7))
    private fun shown(every: Int, unit: BackgroundUnit, since: Long, onOpen: Boolean = false) = GalleryBackground(
        mode = BackgroundMode.RANDOM, onOpen = onOpen, every = every, unit = unit, shown = GalleryPicture.FIRE, shownSince = since,
    )

    /** Same picture one second before [end] and another one at [end]. */
    private fun assertChangesAt(end: Long, background: GalleryBackground) {
        assertEquals(1_000, background.timeLeft(end - 1_000, zone))
        assertEquals(background, background.at(end - 1_000))
        assertEquals(0, background.timeLeft(end, zone))
        assertNotEquals(GalleryPicture.FIRE, background.at(end).picture)
        assertNotEquals(GalleryPicture.FIRE, background.at(end + 90_000_000).picture)
    }

    @Test
    fun thereIsNoPictureUnlessItIsAskedFor() {
        val background = GalleryBackground()
        assertNull(background.picture)
        assertNull(background.timeLeft(at(1, 9), zone))
        assertEquals(background, background.at(at(1, 9), leaving = true))
    }

    @Test
    fun firstTimePicksOneOfTheMarkedPictures() {
        val pool = setOf(GalleryPicture.CYBER, GalleryPicture.PASTEL)
        val first = GalleryBackground(BackgroundMode.RANDOM, pool = pool).at(at(1, 10))
        assertTrue(first.picture in pool)
        assertEquals(at(1, 10), first.shownSince)
    }

    @Test
    fun changesAfterTheChosenTime() {
        assertChangesAt(at(1, 9, 0, 30), shown(30, BackgroundUnit.SECONDS, at(1, 9)))
        assertChangesAt(at(1, 9, 1), shown(1, BackgroundUnit.MINUTES, at(1, 9)))
        assertChangesAt(at(1, 9, 5), shown(5, BackgroundUnit.MINUTES, at(1, 9)))
        assertChangesAt(at(1, 21), shown(12, BackgroundUnit.HOURS, at(1, 9)))
    }

    @Test
    fun daysChangeAtMidnight() {
        assertChangesAt(at(2, 0), shown(1, BackgroundUnit.DAYS, at(1, 22)))
        assertChangesAt(at(8, 0), shown(7, BackgroundUnit.DAYS, at(1, 22)))
    }

    @Test
    fun theLongestTimeFits() {
        BackgroundUnit.entries.forEach {
            val left = shown(GalleryBackground.EVERY.last, it, at(1, 0)).timeLeft(at(1, 0), zone)
            assertEquals(999 * it.ms, left)
        }
    }

    @Test
    fun onOpenChangesOnlyWhenTheAppGoesOutOfSight() {
        val background = shown(1, BackgroundUnit.SECONDS, at(1, 9), onOpen = true)
        assertNull(background.timeLeft(at(20, 9), zone))
        assertEquals(background, background.at(at(20, 9)))
        assertNotEquals(GalleryPicture.FIRE, background.at(at(1, 9, 1), leaving = true).picture)
    }

    @Test
    fun withATimeChosenGoingOutOfSightChangesNothing() {
        val background = shown(5, BackgroundUnit.MINUTES, at(1, 9))
        assertEquals(background, background.at(at(1, 9, 1), leaving = true))
    }

    @Test
    fun theSamePictureNeverComesTwiceInARow() {
        var background = GalleryBackground(BackgroundMode.RANDOM, onOpen = true)
        val seen = mutableSetOf<GalleryPicture?>()
        val random = Random(3)
        repeat(200) {
            val next = background.refreshed(it.toLong(), leaving = true, zone, random)
            assertNotEquals(background.shown, next.shown)
            background = next
            seen += next.picture
        }
        assertEquals(GalleryPicture.entries.toSet<GalleryPicture?>(), seen)
    }

    @Test
    fun aPictureTakenOutIsReplacedAtOnceAndTheLastOneStays() {
        val background = shown(5, BackgroundUnit.MINUTES, at(1, 9)).copy(pool = setOf(GalleryPicture.FIRE, GalleryPicture.CYBER))
        val without = background.toggled(GalleryPicture.FIRE).at(at(1, 9, 1))
        assertEquals(GalleryPicture.CYBER, without.picture)
        assertEquals(setOf(GalleryPicture.CYBER), without.toggled(GalleryPicture.CYBER).pool)
        assertNull(without.timeLeft(at(9, 9), zone))
        assertEquals(without, without.at(at(9, 9)))
    }

    @Test
    fun fixedNeverChanges() {
        val background = shown(1, BackgroundUnit.SECONDS, at(1, 9)).copy(mode = BackgroundMode.FIXED, fixed = GalleryPicture.PASTEL)
        assertEquals(background, background.at(at(30, 9), leaving = true))
        assertEquals(GalleryPicture.PASTEL, background.picture)
    }

    @Test
    fun aClockSetBackDoesNotFreezeThePicture() {
        val background = shown(1, BackgroundUnit.HOURS, at(20, 9)).at(at(1, 9))
        assertEquals(at(1, 9), background.shownSince)
        assertNotEquals(background.picture, background.at(at(1, 10)).picture)
    }
}
