package dev.blakeview.core.model

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Identifies a date section; the UI formats it ("Hoy", "12 de noviembre", "2025"…). */
data class DateGroupKey(
    val level: GroupBy,
    val year: Int,
    val month: Int = 1,
    val day: Int = 1,
) {
    val id: String get() = "${level.name}-$year-$month-$day"
}

/** One cell of a media grid: either a section header or a media item. */
sealed interface GridEntry {
    val key: String

    data class Header(
        val group: DateGroupKey,
        /** Ids of the items in this section, used for "select whole section". */
        val itemIds: List<Long>,
    ) : GridEntry {
        override val key: String get() = "h-${group.id}"
    }

    data class Media(
        val item: MediaItem,
        /** Position of the item inside the flat media list (used to open the viewer). */
        val index: Int,
    ) : GridEntry {
        override val key: String get() = "m-${item.id}"
    }
}

object TimelineGrouping {

    fun groupKey(epochMs: Long, level: GroupBy, zone: ZoneId): DateGroupKey {
        val date = Instant.ofEpochMilli(epochMs).atZone(zone).toLocalDate()
        return when (level) {
            GroupBy.DAY, GroupBy.NONE -> DateGroupKey(level, date.year, date.monthValue, date.dayOfMonth)
            GroupBy.MONTH -> DateGroupKey(level, date.year, date.monthValue)
            GroupBy.YEAR -> DateGroupKey(level, date.year)
        }
    }

    /**
     * Interleaves date headers with items. Headers are only meaningful when the list is sorted
     * by date; for other sort orders (or [GroupBy.NONE]) the list is returned without headers.
     */
    fun buildEntries(
        items: List<MediaItem>,
        groupBy: GroupBy,
        sortField: SortField,
        zone: ZoneId = ZoneId.systemDefault(),
    ): List<GridEntry> {
        if (groupBy == GroupBy.NONE || sortField != SortField.DATE) {
            return items.mapIndexed { index, item -> GridEntry.Media(item, index) }
        }
        val result = ArrayList<GridEntry>(items.size + items.size / 4)
        var currentKey: DateGroupKey? = null
        var headerPosition = -1
        val currentIds = ArrayList<Long>()

        fun closeSection() {
            val key = currentKey ?: return
            result[headerPosition] = GridEntry.Header(key, currentIds.toList())
            currentIds.clear()
        }

        items.forEachIndexed { index, item ->
            val key = groupKey(item.dateTakenMs, groupBy, zone)
            if (key != currentKey) {
                closeSection()
                currentKey = key
                headerPosition = result.size
                result.add(GridEntry.Header(key, emptyList())) // placeholder, filled by closeSection
            }
            currentIds.add(item.id)
            result.add(GridEntry.Media(item, index))
        }
        closeSection()
        return result
    }

    fun toLocalDate(key: DateGroupKey): LocalDate = LocalDate.of(key.year, key.month, key.day)
}
