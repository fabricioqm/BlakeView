package dev.blakeview.core.ui.grid

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.UnfoldMore
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Draggable scroll thumb that appears while scrolling and shows a label (the month) of the
 * position being reached. Only the thumb itself captures touches, so normal scrolling near the
 * edge keeps working.
 */
@Composable
fun FastScroller(
    state: LazyGridState,
    labelForIndex: (Int) -> String?,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    var dragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }
    var visible by remember { mutableStateOf(false) }
    val scrolling = state.isScrollInProgress

    LaunchedEffect(scrolling, dragging) {
        if (scrolling || dragging) visible = true
        else {
            delay(1500)
            visible = false
        }
    }

    val scrollFraction by remember {
        derivedStateOf {
            val info = state.layoutInfo
            val total = info.totalItemsCount
            val visibleCount = info.visibleItemsInfo.size
            if (total <= visibleCount || total == 0) 0f
            else (state.firstVisibleItemIndex.toFloat() / (total - visibleCount)).coerceIn(0f, 1f)
        }
    }

    val totalItems by remember { derivedStateOf { state.layoutInfo.totalItemsCount } }

    BoxWithConstraints(modifier.fillMaxHeight().width(160.dp)) {
        val density = LocalDensity.current
        val thumbHeight = 52.dp
        val thumbHeightPx = with(density) { thumbHeight.toPx() }
        val trackPx = constraints.maxHeight.toFloat()
        val usable = (trackPx - thumbHeightPx).coerceAtLeast(1f)
        val fraction = if (dragging) dragFraction else scrollFraction
        val thumbY = (fraction * usable).roundToInt()

        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.offset { IntOffset(0, thumbY) }.align(Alignment.TopEnd),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (dragging) {
                    val index = (dragFraction * (totalItems - 1)).roundToInt()
                    val label = labelForIndex(index)
                    if (label != null) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            shape = MaterialTheme.shapes.medium,
                            shadowElevation = 4.dp,
                        ) {
                            Text(
                                label,
                                style = MaterialTheme.typography.labelLarge,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                    }
                }
                Box(
                    Modifier
                        .size(width = 36.dp, height = thumbHeight)
                        .padding(end = 4.dp)
                        .background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(topStart = 14.dp, bottomStart = 14.dp))
                        .pointerInput(Unit) {
                            awaitEachGesture {
                                val down = awaitFirstDown()
                                down.consume()
                                dragging = true
                                dragFraction = scrollFraction
                                var y = dragFraction * usable
                                do {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                    y += change.positionChange().y
                                    change.consume()
                                    dragFraction = (y / usable).coerceIn(0f, 1f)
                                    val total = state.layoutInfo.totalItemsCount
                                    if (total > 0) {
                                        val target = (dragFraction * (total - 1)).roundToInt()
                                        scope.launch { state.scrollToItem(target) }
                                    }
                                } while (change.pressed)
                                dragging = false
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Filled.UnfoldMore,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}
