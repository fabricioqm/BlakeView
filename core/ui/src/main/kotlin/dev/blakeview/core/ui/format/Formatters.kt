package dev.blakeview.core.ui.format

import android.content.Context
import android.text.format.Formatter
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import dev.blakeview.core.model.DateGroupKey
import dev.blakeview.core.model.GroupBy
import dev.blakeview.core.ui.R
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

object Formats {
    fun size(context: Context, bytes: Long): String = Formatter.formatShortFileSize(context, bytes.coerceAtLeast(0))

    fun duration(ms: Long): String {
        val totalSeconds = (ms / 1000).coerceAtLeast(0)
        val h = totalSeconds / 3600
        val m = (totalSeconds % 3600) / 60
        val s = totalSeconds % 60
        return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
    }

    fun dateTime(ms: Long, locale: Locale = Locale.getDefault()): String =
        DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
            .withLocale(locale)
            .format(Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()))

    fun date(ms: Long, locale: Locale = Locale.getDefault()): String =
        DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
            .withLocale(locale)
            .format(Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()))

    fun time(ms: Long, locale: Locale = Locale.getDefault()): String =
        DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)
            .withLocale(locale)
            .format(Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()))

    fun monthYear(ms: Long, locale: Locale = Locale.getDefault()): String =
        DateTimeFormatter.ofPattern("LLL yyyy", locale)
            .format(Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()))
            .replaceFirstChar { it.titlecase(locale) }

    fun resolution(width: Int, height: Int): String? =
        if (width > 0 && height > 0) "$width × $height" else null

    fun megapixels(width: Int, height: Int): String? =
        if (width > 0 && height > 0) "%.1f MP".format(width.toLong() * height / 1_000_000.0) else null
}

/** "Hoy", "Ayer", "mié, 12 nov", "12 nov 2024", "Noviembre de 2025", "2025"… */
@Composable
fun dateHeaderLabel(key: DateGroupKey): String {
    val today = stringResource(R.string.date_today)
    val yesterday = stringResource(R.string.date_yesterday)
    return remember(key, today) {
        val locale = Locale.getDefault()
        val now = LocalDate.now()
        when (key.level) {
            GroupBy.YEAR -> key.year.toString()
            GroupBy.MONTH -> {
                val date = LocalDate.of(key.year, key.month, 1)
                val pattern = if (key.year == now.year) "LLLL" else "LLLL yyyy"
                DateTimeFormatter.ofPattern(pattern, locale).format(date).replaceFirstChar { it.titlecase(locale) }
            }
            GroupBy.DAY, GroupBy.NONE -> {
                val date = LocalDate.of(key.year, key.month, key.day)
                when (date) {
                    now -> today
                    now.minusDays(1) -> yesterday
                    else -> {
                        val pattern = if (date.year == now.year) "EEE, d MMM" else "d MMM yyyy"
                        DateTimeFormatter.ofPattern(pattern, locale).format(date).replaceFirstChar { it.titlecase(locale) }
                    }
                }
            }
        }
    }
}

/** Pieces of an editorial date header: [big] text plus up to two small lines. */
data class DateHeaderParts(val big: String, val top: String?, val bottom: String?)

@Composable
fun dateHeaderParts(key: DateGroupKey): DateHeaderParts {
    val today = stringResource(R.string.date_today)
    val yesterday = stringResource(R.string.date_yesterday)
    return remember(key, today) {
        val locale = Locale.getDefault()
        val now = LocalDate.now()
        fun cap(s: String) = s.replaceFirstChar { it.titlecase(locale) }
        when (key.level) {
            GroupBy.YEAR -> DateHeaderParts(key.year.toString(), null, null)
            GroupBy.MONTH -> {
                val date = LocalDate.of(key.year, key.month, 1)
                DateHeaderParts(cap(DateTimeFormatter.ofPattern("LLLL", locale).format(date)), key.year.toString(), null)
            }
            GroupBy.DAY, GroupBy.NONE -> {
                val date = LocalDate.of(key.year, key.month, key.day)
                val month = DateTimeFormatter.ofPattern("LLLL", locale).format(date) +
                    if (date.year != now.year) " ${date.year}" else ""
                val weekday = cap(DateTimeFormatter.ofPattern("EEEE", locale).format(date))
                val bottom = when (date) {
                    now -> "$today · $weekday"
                    now.minusDays(1) -> "$yesterday · $weekday"
                    else -> weekday
                }
                DateHeaderParts(date.dayOfMonth.toString(), month, bottom)
            }
        }
    }
}

@Composable
fun rememberSizeFormatter(): (Long) -> String {
    val context = LocalContext.current
    return remember(context) { { bytes: Long -> Formats.size(context, bytes) } }
}
