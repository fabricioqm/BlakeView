package dev.blakeview.core.model

import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DeletePacingTest {

    @Test
    fun whenAndroidAsksThereAreAsFewQuestionsAsPossible() {
        val batches = DeleteBatches(silent = false)
        repeat(5) { batches.finished(elapsedMs = 100) }
        assertEquals(400, batches.size)
        assertEquals(listOf(1, 1, 2, 3), listOf(1, 400, 401, 1_200).map(DeleteBatches::questions))
    }

    @Test
    fun withoutQuestionsTheSizeFollowsTheSpeedOfThePhone() {
        val batches = DeleteBatches(silent = true)
        val first = batches.size
        batches.finished(elapsedMs = 200)
        assertTrue(batches.size > first)
        repeat(20) { batches.finished(elapsedMs = 200) }
        assertEquals(100, batches.size)
        batches.finished(elapsedMs = 500)
        assertEquals(100, batches.size)
        repeat(20) { batches.finished(elapsedMs = 900) }
        assertEquals(10, batches.size)
    }

    @Test
    fun ifAndroidAsksAfterAllItStopsSendingSmallRequests() {
        val batches = DeleteBatches(silent = true)
        batches.finished(elapsedMs = 3_000)
        assertTrue(batches.size < 100)
        batches.finished(elapsedMs = 3_000)
        assertEquals(400, batches.size)
        batches.finished(elapsedMs = 100)
        assertEquals(400, batches.size)
    }

    @Test
    fun theTimeLeftIsUnknownAtFirstAndIgnoresAnOddPause() {
        val time = RemainingTime()
        time.record(files = 20, elapsedMs = 400)
        time.record(files = 0, elapsedMs = 9_000)
        time.record(files = 20, elapsedMs = 400)
        assertNull(time.estimate(100))
        time.record(files = 20, elapsedMs = 400)
        assertEquals(2_000, time.estimate(100))
        time.record(files = 20, elapsedMs = 60_000)
        assertEquals(2_000, time.estimate(100))
        assertEquals(0, time.estimate(0))
    }

    @Test
    fun theTimeLeftFollowsTheRecentSpeed() {
        val time = RemainingTime()
        repeat(20) { time.record(files = 10, elapsedMs = 100) }
        repeat(6) { time.record(files = 10, elapsedMs = 300) }
        assertEquals(3_000, time.estimate(100))
    }
}
