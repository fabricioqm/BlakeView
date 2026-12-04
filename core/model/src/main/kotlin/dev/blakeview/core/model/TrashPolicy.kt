package dev.blakeview.core.model

import java.util.concurrent.TimeUnit
import kotlin.math.ceil

/**
 * Rules of the trash. Files are trashed with Android's native MediaStore trash: the file stays
 * where it is (hidden, renamed ".trashed-…") and Android purges it automatically after
 * [SYSTEM_RETENTION_DAYS]. The app can purge earlier, never later.
 */
object TrashPolicy {
    const val SYSTEM_RETENTION_DAYS = 30
    const val DISABLED = 0
    val DAY_MS: Long = TimeUnit.DAYS.toMillis(1)
    private val SYSTEM_RETENTION_MS: Long = SYSTEM_RETENTION_DAYS * DAY_MS

    /** When the item entered the trash: recorded by the app, or deduced from Android's expiry date. */
    fun trashedAt(recordedAtMs: Long?, systemExpiresAtMs: Long?, fallbackMs: Long): Long = when {
        recordedAtMs != null && recordedAtMs > 0 -> recordedAtMs
        systemExpiresAtMs != null && systemExpiresAtMs > 0 -> systemExpiresAtMs - SYSTEM_RETENTION_MS
        else -> fallbackMs
    }

    /** Moment the item will be removed: the earliest of the app's period and Android's limit. */
    fun expiresAt(trashedAtMs: Long, systemExpiresAtMs: Long?, autoDeleteDays: Int): Long {
        val system = systemExpiresAtMs?.takeIf { it > 0 } ?: (trashedAtMs + SYSTEM_RETENTION_MS)
        return if (autoDeleteDays in 1 until SYSTEM_RETENTION_DAYS) {
            minOf(system, trashedAtMs + autoDeleteDays * DAY_MS)
        } else {
            system
        }
    }

    fun daysInTrash(trashedAtMs: Long, nowMs: Long): Int =
        ((nowMs - trashedAtMs).coerceAtLeast(0) / DAY_MS).toInt()

    fun daysLeft(expiresAtMs: Long, nowMs: Long): Int =
        ceil((expiresAtMs - nowMs).coerceAtLeast(0).toDouble() / DAY_MS).toInt()

    /** Items the app itself must purge now (Android handles the 30-day limit by itself). */
    fun isExpiredByApp(trashedAtMs: Long, autoDeleteDays: Int, nowMs: Long): Boolean =
        autoDeleteDays in 1 until SYSTEM_RETENTION_DAYS && nowMs >= trashedAtMs + autoDeleteDays * DAY_MS

    fun clampDays(days: Int): Int = days.coerceIn(DISABLED, SYSTEM_RETENTION_DAYS)
}
