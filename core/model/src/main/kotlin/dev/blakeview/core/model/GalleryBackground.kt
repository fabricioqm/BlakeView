package dev.blakeview.core.model

import java.time.Instant
import java.time.ZoneId
import kotlin.random.Random

/** Pictures that can go behind the gallery. Their names are stored in the settings: do not rename them. */
enum class GalleryPicture { PHOTOGRAPHER, EDITOR, FIRE, CYBER, PASTEL, EXPLORER }

enum class BackgroundMode { NONE, FIXED, RANDOM }

/** Unit of the time a random background lasts. */
enum class BackgroundUnit(internal val ms: Long) { SECONDS(1_000), MINUTES(60_000), HOURS(3_600_000), DAYS(86_400_000) }

/**
 * What goes behind the gallery: nothing, always the same picture ([fixed]) or one of [pool] chosen at
 * random. The random one changes [onOpen], or else after [every] units of time; days are calendar days,
 * so it changes at midnight. [shown] is the random one in use since [shownSince] (epoch ms).
 */
data class GalleryBackground(
    val mode: BackgroundMode = BackgroundMode.NONE,
    val fixed: GalleryPicture = GalleryPicture.PHOTOGRAPHER,
    val pool: Set<GalleryPicture> = GalleryPicture.entries.toSet(),
    val onOpen: Boolean = false,
    val every: Int = 5,
    val unit: BackgroundUnit = BackgroundUnit.MINUTES,
    val shown: GalleryPicture? = null,
    val shownSince: Long = 0,
) {
    val picture: GalleryPicture?
        get() = when (mode) {
            BackgroundMode.NONE -> null
            BackgroundMode.FIXED -> fixed
            BackgroundMode.RANDOM -> shown?.takeIf { it in pool } ?: pool.firstOrNull() ?: fixed
        }

    /** Adds [picture] to the random ones or takes it out. The last one stays: there is always one to show. */
    fun toggled(picture: GalleryPicture): GalleryBackground = when {
        picture !in pool -> copy(pool = pool + picture)
        pool.size > 1 -> copy(pool = pool - picture)
        else -> this
    }

    /** Milliseconds left for the random picture in use, 0 if it has to change now, null if time does not change it. */
    fun timeLeft(now: Long, zone: ZoneId = ZoneId.systemDefault()): Long? = when {
        mode != BackgroundMode.RANDOM -> null
        shown == null || shown !in pool -> 0
        onOpen || pool.size == 1 -> null
        // The clock was set back: start again from now.
        now < shownSince -> 0
        else -> (end(zone) - now).coerceAtLeast(0)
    }

    private fun end(zone: ZoneId): Long = when (unit) {
        BackgroundUnit.DAYS -> Instant.ofEpochMilli(shownSince).atZone(zone).toLocalDate()
            .plusDays(every.toLong()).atStartOfDay(zone).toInstant().toEpochMilli()
        else -> shownSince + every * unit.ms
    }

    /**
     * The same settings with another random picture if it is time for it, never the same one twice in a
     * row. [leaving]: the app is going out of sight, so the next opening already finds the new one.
     */
    fun refreshed(
        now: Long,
        leaving: Boolean = false,
        zone: ZoneId = ZoneId.systemDefault(),
        random: Random = Random.Default,
    ): GalleryBackground {
        val opening = leaving && onOpen && mode == BackgroundMode.RANDOM && pool.size > 1
        if (timeLeft(now, zone) != 0L && !opening) return this
        val others = pool - setOfNotNull(shown)
        return copy(shown = others.ifEmpty { pool }.randomOrNull(random) ?: fixed, shownSince = now)
    }

    companion object {
        /** Amounts of time that can be chosen, in any unit. */
        val EVERY = 1..999
    }
}
