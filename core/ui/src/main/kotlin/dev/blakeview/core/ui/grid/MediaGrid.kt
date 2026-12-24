package dev.blakeview.core.ui.grid

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.PlayArrow
import dev.blakeview.core.designsystem.component.plate
import dev.blakeview.core.designsystem.theme.Dimens
import dev.blakeview.core.designsystem.theme.PhotoBadgeAccent
import dev.blakeview.core.ui.format.dateHeaderParts
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.Circle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.round
import androidx.compose.ui.unit.sp
import dev.blakeview.core.model.GridEntry
import dev.blakeview.core.model.MediaItem
import dev.blakeview.core.model.UserSettings
import dev.blakeview.core.ui.R
import dev.blakeview.core.ui.format.Formats
import dev.blakeview.core.ui.image.MediaThumbnail
import dev.blakeview.core.ui.image.thumbnailSizeFor
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

private const val TOP_KEY = "top"

/**
 * Photo/video grid with date sections.
 * - Tap opens (or toggles when selecting); long press starts selection; long press + drag selects
 *   a range, auto-scrolling near the edges.
 * - Pinch changes the number of columns (2–7).
 * - A draggable thumb shows the date while scrolling fast.
 * - [overPicture]: there is a picture behind the grid, so the dates carry a translucent plate.
 */
@Composable
fun MediaGrid(
    entries: List<GridEntry>,
    columns: Int,
    selection: Set<Long>,
    onOpen: (MediaItem) -> Unit,
    onSelectionChange: (Set<Long>) -> Unit,
    modifier: Modifier = Modifier,
    state: LazyGridState = rememberLazyGridState(),
    contentPadding: PaddingValues = PaddingValues(),
    onColumnsChange: ((Int) -> Unit)? = null,
    topContent: (@Composable () -> Unit)? = null,
    cellOverlay: (@Composable BoxScope.(MediaItem) -> Unit)? = null,
    overPicture: Boolean = false,
    scrollLabel: ((GridEntry) -> String?)? = { entry ->
        (entry as? GridEntry.Media)?.let { Formats.monthYear(it.item.dateTakenMs) }
    },
) {
    val selectionMode = selection.isNotEmpty()
    val leading = if (topContent != null) 1 else 0
    val keyToIndex = remember(entries) {
        HashMap<Any, Int>(entries.size * 2).also { map -> entries.forEachIndexed { i, e -> map[e.key] = i } }
    }
    val currentEntries by rememberUpdatedState(entries)
    val currentSelection by rememberUpdatedState(selection)
    val currentKeyToIndex by rememberUpdatedState(keyToIndex)
    val currentOnOpen by rememberUpdatedState(onOpen)
    val currentOnSelectionChange by rememberUpdatedState(onSelectionChange)
    val currentColumns by rememberUpdatedState(columns)
    val currentOnColumnsChange by rememberUpdatedState(onColumnsChange)

    val haptics = LocalHapticFeedback.current
    var autoScrollSpeed by remember { mutableFloatStateOf(0f) }
    var dragSelecting by remember { mutableStateOf(false) }
    val autoScrollThreshold = with(LocalDensity.current) { 64.dp.toPx() }
    val thumbSize = thumbnailSizeFor(columns)

    LaunchedEffect(autoScrollSpeed) {
        if (autoScrollSpeed != 0f) {
            while (isActive) {
                state.scrollBy(autoScrollSpeed)
                delay(16)
            }
        }
    }

    /**
     * Maps a touch position (relative to the grid's bounds) to an entry. Item offsets in
     * layoutInfo are measured from the start of the content, i.e. AFTER the top content padding,
     * so the padding must be removed from the touch position (viewportStartOffset is negative).
     */
    fun entryIndexAt(offset: Offset): Int? {
        val layout = state.layoutInfo
        val point = Offset(offset.x, offset.y + layout.viewportStartOffset).round()
        val info = layout.visibleItemsInfo.firstOrNull { item ->
            IntRect(item.offset, IntSize(item.size.width, item.size.height)).contains(point)
        } ?: return null
        return currentKeyToIndex[info.key]
    }

    fun sectionIds(index: Int): List<Long> = (currentEntries.getOrNull(index) as? GridEntry.Header)?.itemIds.orEmpty()

    Box(modifier) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(columns),
            state = state,
            contentPadding = contentPadding,
            userScrollEnabled = !dragSelecting,
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 5.dp)
                // Pinch to change the column count. Runs in the Initial pass so the grid does not
                // scroll while two fingers are down.
                .pointerInput(Unit) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        var zoom = 1f
                        do {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            val change = currentOnColumnsChange
                            if (change != null && event.changes.count { it.pressed } >= 2) {
                                zoom *= event.calculateZoom()
                                event.changes.forEach { it.consume() }
                                if (zoom > 1.3f && currentColumns > UserSettings.MIN_COLUMNS) {
                                    change(currentColumns - 1); zoom = 1f
                                } else if (zoom < 0.77f && currentColumns < UserSettings.MAX_COLUMNS) {
                                    change(currentColumns + 1); zoom = 1f
                                }
                            }
                        } while (event.changes.any { it.pressed })
                    }
                }
                .pointerInput(Unit) {
                    detectTapGestures(
                        onLongPress = { /* handled by the drag-select detector */ },
                        onTap = { offset ->
                            val index = entryIndexAt(offset) ?: return@detectTapGestures
                            when (val entry = currentEntries[index]) {
                                is GridEntry.Media -> if (currentSelection.isNotEmpty()) {
                                    currentOnSelectionChange(currentSelection.toggle(entry.item.id))
                                } else {
                                    currentOnOpen(entry.item)
                                }
                                is GridEntry.Header -> if (currentSelection.isNotEmpty()) {
                                    currentOnSelectionChange(currentSelection.toggleAll(entry.itemIds))
                                }
                            }
                        },
                    )
                }
                .pointerInput(Unit) {
                    var anchor = -1
                    var last = -1
                    var base: Set<Long> = emptySet()
                    var adding = true
                    detectDragGesturesAfterLongPress(
                        onDragStart = { offset ->
                            val index = entryIndexAt(offset) ?: return@detectDragGesturesAfterLongPress
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            base = currentSelection
                            when (val entry = currentEntries[index]) {
                                is GridEntry.Header -> {
                                    currentOnSelectionChange(base.toggleAll(entry.itemIds))
                                }
                                is GridEntry.Media -> {
                                    adding = entry.item.id !in base
                                    anchor = index
                                    last = index
                                    dragSelecting = true
                                    currentOnSelectionChange(base.applyRange(currentEntries, anchor, index, adding))
                                }
                            }
                        },
                        onDragEnd = { anchor = -1; dragSelecting = false; autoScrollSpeed = 0f },
                        onDragCancel = { anchor = -1; dragSelecting = false; autoScrollSpeed = 0f },
                        onDrag = { change, _ ->
                            if (anchor < 0) return@detectDragGesturesAfterLongPress
                            val y = change.position.y
                            val height = size.height
                            autoScrollSpeed = when {
                                y > height - autoScrollThreshold -> (y - (height - autoScrollThreshold)) / autoScrollThreshold * 24f
                                y < autoScrollThreshold -> -(autoScrollThreshold - y) / autoScrollThreshold * 24f
                                else -> 0f
                            }
                            val index = entryIndexAt(change.position) ?: return@detectDragGesturesAfterLongPress
                            if (index != last) {
                                last = index
                                currentOnSelectionChange(base.applyRange(currentEntries, anchor, index, adding))
                            }
                        },
                    )
                },
        ) {
            if (topContent != null) {
                item(key = TOP_KEY, span = { GridItemSpan(maxLineSpan) }, contentType = "top") { topContent() }
            }
            items(
                count = entries.size,
                key = { entries[it].key },
                span = { if (entries[it] is GridEntry.Header) GridItemSpan(maxLineSpan) else GridItemSpan(1) },
                contentType = { if (entries[it] is GridEntry.Header) "header" else "media" },
            ) { index ->
                when (val entry = entries[index]) {
                    is GridEntry.Header -> SectionHeader(
                        entry = entry,
                        selectionMode = selectionMode,
                        allSelected = entry.itemIds.isNotEmpty() && selection.containsAll(entry.itemIds),
                        onToggle = { onSelectionChange(selection.toggleAll(entry.itemIds)) },
                        overPicture = overPicture,
                        modifier = Modifier.animateItem(fadeInSpec = null, fadeOutSpec = null),
                    )
                    is GridEntry.Media -> MediaCell(
                        item = entry.item,
                        selected = entry.item.id in selection,
                        selectionMode = selectionMode,
                        thumbSizePx = thumbSize,
                        overlay = cellOverlay,
                        onOpen = { onOpen(entry.item) },
                        onToggle = { onSelectionChange(selection.toggle(entry.item.id)) },
                        modifier = Modifier.animateItem(fadeInSpec = null, fadeOutSpec = null),
                    )
                }
            }
        }

        if (scrollLabel != null && entries.size > 60) {
            FastScroller(
                state = state,
                labelForIndex = { lazyIndex -> entries.getOrNull(lazyIndex - leading)?.let(scrollLabel) },
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = contentPadding.calculateTopPadding(), bottom = contentPadding.calculateBottomPadding()),
            )
        }
    }
}

/**
 * Editorial date header: the day number large, month and weekday beside it, and the number of
 * items on the right ("13  NOVIEMBRE / jueves ........ 24").
 */
@Composable
private fun SectionHeader(
    entry: GridEntry.Header,
    selectionMode: Boolean,
    allSelected: Boolean,
    onToggle: () -> Unit,
    overPicture: Boolean,
    modifier: Modifier = Modifier,
) {
    val parts = dateHeaderParts(entry.group)
    val selectLabel = stringResource(R.string.select_section)
    val a11y = listOfNotNull(parts.big, parts.top, parts.bottom).joinToString(" ")
    Row(
        modifier
            .fillMaxWidth()
            .padding(start = 10.dp, end = 10.dp, top = 22.dp, bottom = 10.dp)
            .semantics(mergeDescendants = true) {
                contentDescription = a11y
                if (selectionMode) onClick(selectLabel) { onToggle(); true }
            },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(if (overPicture) Modifier.plate() else Modifier, verticalAlignment = Alignment.CenterVertically) {
            Text(
                parts.big,
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (parts.top != null) {
                Spacer(Modifier.width(10.dp))
                Column {
                    Text(
                        parts.top.uppercase(),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    if (parts.bottom != null) {
                        Text(
                            parts.bottom,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
        Spacer(Modifier.weight(1f))
        if (selectionMode) {
            Icon(
                if (allSelected) Icons.Filled.CheckCircle else Icons.Outlined.Circle,
                contentDescription = selectLabel,
                tint = if (allSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                modifier = Modifier.size(24.dp),
            )
        } else {
            Text(
                entry.itemIds.size.toString(),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = if (overPicture) Modifier.plate() else Modifier,
            )
        }
    }
}

/** Rounded tile; when selected it shrinks slightly inside a violet ring with a check badge. */
@Composable
private fun MediaCell(
    item: MediaItem,
    selected: Boolean,
    selectionMode: Boolean,
    thumbSizePx: Int,
    overlay: (@Composable BoxScope.(MediaItem) -> Unit)?,
    onOpen: () -> Unit,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = MaterialTheme.colorScheme.primary
    val badgeShape = RoundedCornerShape(6.dp)
    val inset by animateDpAsState(if (selected) 5.dp else 0.dp, label = "cellInset")
    val openLabel = stringResource(R.string.open)
    val selectLabel = stringResource(R.string.select)
    val description = buildString {
        append(if (item.isVideo) stringResource(R.string.video) else stringResource(R.string.photo))
        append(", ").append(item.displayName)
    }
    val tileShape = RoundedCornerShape(Dimens.TileCorner)
    Box(
        modifier
            .aspectRatio(1f)
            .padding(Dimens.TileGap / 2)
            .then(
                if (selected) Modifier.border(2.5.dp, accent, tileShape) else Modifier,
            )
            .semantics {
                contentDescription = description
                this.selected = selected
                onClick(if (selectionMode) selectLabel else openLabel) {
                    if (selectionMode) onToggle() else onOpen(); true
                }
                onLongClick(selectLabel) { onToggle(); true }
            },
    ) {
        MediaThumbnail(
            thumb = item.thumb,
            sizePx = thumbSizePx,
            modifier = Modifier
                .fillMaxSize()
                .padding(inset)
                .clip(RoundedCornerShape(Dimens.TileCorner - inset / 2)),
        )
        if (item.isVideo) {
            Row(
                Modifier
                    .align(Alignment.BottomEnd)
                    .padding(5.dp)
                    .background(Color(0xB3110F24), badgeShape)
                    .padding(start = 4.dp, end = 7.dp, top = 2.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = PhotoBadgeAccent, modifier = Modifier.size(13.dp))
                Spacer(Modifier.width(2.dp))
                Text(
                    Formats.duration(item.durationMs),
                    color = Color.White,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        } else if (item.isGif) {
            Text(
                "GIF",
                color = Color.White,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(5.dp)
                    .background(Color(0xB3110F24), badgeShape)
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            )
        }
        if (item.isFavorite) {
            Icon(
                Icons.Filled.Favorite,
                contentDescription = null,
                tint = PhotoBadgeAccent,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(5.dp)
                    .background(Color(0xB3110F24), badgeShape)
                    .padding(3.dp)
                    .size(11.dp),
            )
        }
        overlay?.invoke(this, item)
        if (selectionMode) {
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .size(22.dp)
                    .background(if (selected) MaterialTheme.colorScheme.primaryContainer else Color(0x55000000), CircleShape)
                    .border(1.5.dp, Color.White, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                if (selected) {
                    Icon(
                        Icons.Filled.Check,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(15.dp),
                    )
                }
            }
        }
    }
}

internal fun Set<Long>.toggle(id: Long): Set<Long> = if (id in this) this - id else this + id

internal fun Set<Long>.toggleAll(ids: List<Long>): Set<Long> =
    if (ids.isNotEmpty() && containsAll(ids)) this - ids.toSet() else this + ids

/** Adds (or removes) every media item between [from] and [to] (inclusive) to the [base] selection. */
internal fun Set<Long>.applyRange(entries: List<GridEntry>, from: Int, to: Int, adding: Boolean): Set<Long> {
    val range = if (from <= to) from..to else to..from
    val ids = range.mapNotNull { (entries.getOrNull(it) as? GridEntry.Media)?.item?.id }
    return if (adding) this + ids else this - ids.toSet()
}
