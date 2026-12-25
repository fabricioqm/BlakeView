package dev.blakeview.core.model

/**
 * How many files go in each delete request. Android deletes a whole request before it answers and
 * says nothing meanwhile, so the size of the requests is what makes the counter move.
 *
 * - [silent] (Android does not ask, "media management" granted): small requests, resized so each one
 *   takes well under a second. Longer ones also make Android flash its own "deleting" window.
 * - Otherwise every request is a question to the user, so they are as large as possible.
 */
class DeleteBatches(silent: Boolean) {

    var size: Int = if (silent) FIRST else LARGE
        private set

    private var slowInARow = 0

    /** Resizes the next request after one that took [elapsedMs]. */
    fun finished(elapsedMs: Long) {
        if (size == LARGE) return
        slowInARow = if (elapsedMs > TOO_SLOW_MS) slowInARow + 1 else 0
        size = when {
            // Android seems to be asking after all: never make the user answer dozens of questions.
            slowInARow >= 2 -> LARGE
            elapsedMs > SLOW_MS -> (size * 2 / 3).coerceAtLeast(MIN)
            elapsedMs < FAST_MS -> (size * 3 / 2).coerceAtMost(MAX)
            else -> size
        }
    }

    companion object {
        /** Keeps the binder transaction of each request small. */
        const val LARGE = 400
        private const val FIRST = 20
        private const val MIN = 10
        private const val MAX = 100
        private const val FAST_MS = 350L
        private const val SLOW_MS = 600L

        /** No request answered by Android on its own takes this long: the user was asked. */
        const val TOO_SLOW_MS = 1_500L

        /** Requests, and so questions from Android, needed to delete [count] files when it asks. */
        fun questions(count: Int): Int = (count + LARGE - 1) / LARGE
    }
}

/** Estimates the time left from the recent speed. One odd pause (the app in the background…) is ignored. */
class RemainingTime {
    private val msPerFile = ArrayDeque<Double>()

    fun record(files: Int, elapsedMs: Long) {
        if (files <= 0) return
        msPerFile.addLast(elapsedMs.toDouble() / files)
        if (msPerFile.size > KEPT) msPerFile.removeFirst()
    }

    /** Milliseconds left for [files] more, or null while there is too little to go by. */
    fun estimate(files: Int): Long? {
        if (msPerFile.size < NEEDED) return null
        return (msPerFile.sorted()[msPerFile.size / 2] * files).toLong()
    }

    private companion object {
        const val KEPT = 9
        const val NEEDED = 3
    }
}
