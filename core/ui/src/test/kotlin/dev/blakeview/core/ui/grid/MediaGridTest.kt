package dev.blakeview.core.ui.grid

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import dev.blakeview.core.model.Folder
import dev.blakeview.core.model.GroupBy
import dev.blakeview.core.model.MediaCategory
import dev.blakeview.core.model.MediaItem
import dev.blakeview.core.model.MediaType
import dev.blakeview.core.model.SortField
import dev.blakeview.core.model.TimelineGrouping
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals

/**
 * Real touch input on the grid: the tapped cell must be the one that opens / gets selected,
 * even with a large top padding (top bar) and date headers in between.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w412dp-h915dp-xxhdpi") // Moto G53 screen
class MediaGridTest {

    @get:Rule
    val rule = createComposeRule()

    private val day = 24L * 3600 * 1000

    private fun item(id: Long) = MediaItem(
        id = id, uri = "content://media/external/images/media/$id", displayName = "IMG_$id.jpg",
        relativePath = "DCIM/Camera/", volumeName = Folder.PRIMARY_VOLUME, bucketId = 1, bucketName = "Camera",
        mimeType = "image/jpeg", type = MediaType.IMAGE, category = MediaCategory.CAMERA, size = 1, width = 1,
        height = 1, orientation = 0, durationMs = 0,
        // 3 items per day, newest first -> several date headers.
        dateTakenMs = 1_700_000_000_000L - (id / 3) * day,
        dateAddedMs = 0, dateModifiedMs = 0, isFavorite = false, isTrashed = false, dateExpiresMs = null,
    )

    private val items = (1L..30L).map(::item)
    private val entries = TimelineGrouping.buildEntries(items, GroupBy.DAY, SortField.DATE)

    private fun setGrid(onOpen: (MediaItem) -> Unit = {}, onSelection: (Set<Long>) -> Unit = {}) {
        rule.setContent {
            MediaGrid(
                entries = entries,
                columns = 4,
                selection = emptySet(),
                onOpen = onOpen,
                onSelectionChange = onSelection,
                contentPadding = PaddingValues(top = 140.dp),
                modifier = Modifier.size(412.dp, 860.dp),
            )
        }
    }

    @Test
    fun tapOpensExactlyTheTappedItem() {
        val opened = mutableListOf<Long>()
        setGrid(onOpen = { opened += it.id })
        for (id in listOf(1L, 4L, 7L, 10L)) {
            rule.onNodeWithContentDescription("Foto, IMG_$id.jpg").performClick()
            rule.waitForIdle()
        }
        assertEquals(listOf(1L, 4L, 7L, 10L), opened)
    }

    @Test
    fun longPressSelectsExactlyThePressedItem() {
        var selection = emptySet<Long>()
        setGrid(onSelection = { selection = it })
        rule.onNodeWithContentDescription("Foto, IMG_7.jpg").performTouchInput { longClick() }
        rule.waitForIdle()
        assertEquals(setOf(7L), selection)
    }
}
