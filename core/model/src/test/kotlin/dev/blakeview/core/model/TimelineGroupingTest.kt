package dev.blakeview.core.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class TimelineGroupingTest {

    private val items = listOf(
        media(1, at(2025, 11, 13, 20)),
        media(2, at(2025, 11, 13, 9)),
        media(3, at(2025, 11, 12)),
        media(4, at(2025, 10, 1)),
        media(5, at(2024, 12, 31, 23)),
    )

    @Test
    fun `groups by day with one header per distinct day`() {
        val entries = TimelineGrouping.buildEntries(items, GroupBy.DAY, SortField.DATE, TEST_ZONE)
        val headers = entries.filterIsInstance<GridEntry.Header>()
        assertEquals(4, headers.size)
        assertEquals(listOf(1L, 2L), headers[0].itemIds)
        assertEquals(DateGroupKey(GroupBy.DAY, 2025, 11, 13), headers[0].group)
        assertEquals(listOf(5L), headers.last().itemIds)
        // Header first, then its items, in order.
        assertIs<GridEntry.Header>(entries[0])
        assertEquals(1L, (entries[1] as GridEntry.Media).item.id)
    }

    @Test
    fun `groups by month and year`() {
        val months = TimelineGrouping.buildEntries(items, GroupBy.MONTH, SortField.DATE, TEST_ZONE)
            .filterIsInstance<GridEntry.Header>()
        assertEquals(listOf(listOf(1L, 2L, 3L), listOf(4L), listOf(5L)), months.map { it.itemIds })

        val years = TimelineGrouping.buildEntries(items, GroupBy.YEAR, SortField.DATE, TEST_ZONE)
            .filterIsInstance<GridEntry.Header>()
        assertEquals(listOf(2025, 2024), years.map { it.group.year })
        assertEquals(4, years[0].itemIds.size)
    }

    @Test
    fun `no headers when not sorted by date or grouping disabled`() {
        assertTrue(TimelineGrouping.buildEntries(items, GroupBy.DAY, SortField.SIZE, TEST_ZONE).all { it is GridEntry.Media })
        assertTrue(TimelineGrouping.buildEntries(items, GroupBy.NONE, SortField.DATE, TEST_ZONE).all { it is GridEntry.Media })
    }

    @Test
    fun `media entries keep their index in the flat list and keys are unique`() {
        val entries = TimelineGrouping.buildEntries(items, GroupBy.DAY, SortField.DATE, TEST_ZONE)
        val mediaEntries = entries.filterIsInstance<GridEntry.Media>()
        assertEquals(items.indices.toList(), mediaEntries.map { it.index })
        assertEquals(entries.size, entries.map { it.key }.toSet().size)
    }

    @Test
    fun `day boundary follows the local time zone`() {
        // 23:30 in Madrid on Dec 31 is already Jan 1 in UTC: must stay on Dec 31 locally.
        val late = media(9, at(2024, 12, 31, 23))
        val key = TimelineGrouping.groupKey(late.dateTakenMs, GroupBy.DAY, TEST_ZONE)
        assertEquals(DateGroupKey(GroupBy.DAY, 2024, 12, 31), key)
    }

    @Test
    fun `empty list produces no entries`() {
        assertTrue(TimelineGrouping.buildEntries(emptyList(), GroupBy.DAY, SortField.DATE, TEST_ZONE).isEmpty())
    }
}
