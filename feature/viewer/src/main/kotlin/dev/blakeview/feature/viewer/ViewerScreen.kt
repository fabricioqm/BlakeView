package dev.blakeview.feature.viewer

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material3.Surface
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import dev.blakeview.core.ui.actions.CapsuleAction
import dev.blakeview.core.ui.image.MediaThumbnail
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.DriveFileMove
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DriveFileRenameOutline
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.LibraryAdd
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.RestoreFromTrash
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Wallpaper
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.blakeview.core.designsystem.theme.BlakeViewTheme
import dev.blakeview.core.model.MediaItem
import dev.blakeview.core.ui.actions.ActionDialog
import dev.blakeview.core.ui.actions.DeleteConfirmDialog
import dev.blakeview.core.ui.actions.MediaActionsLayer
import dev.blakeview.core.ui.actions.openWith
import dev.blakeview.core.ui.actions.rememberMediaActionsUiState
import dev.blakeview.core.ui.actions.setAs
import dev.blakeview.core.ui.actions.shareMedia
import dev.blakeview.core.ui.format.Formats
import kotlinx.coroutines.launch
import kotlin.math.abs
import dev.blakeview.core.ui.R as UiR

@Composable
fun ViewerScreen(
    onBack: () -> Unit,
    viewModel: ViewerViewModel = hiltViewModel(),
) {
    // The viewer is always dark: photos look best on black.
    BlakeViewTheme(darkTheme = true, dynamicColor = false, pureBlack = true) {
        ViewerContent(viewModel, onBack)
    }
}

@Composable
private fun ViewerContent(viewModel: ViewerViewModel, onBack: () -> Unit) {
    val loaded by viewModel.loadedItems.collectAsStateWithLifecycle()
    val items = loaded
    if (items == null) {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            CircularProgressIndicator(Modifier.align(Alignment.Center))
        }
        return
    }
    if (items.isEmpty()) {
        LaunchedEffect(Unit) { onBack() }
        Box(Modifier.fillMaxSize().background(Color.Black))
        return
    }

    val context = LocalContext.current
    val initialPage = remember { items.indexOfFirst { it.id == viewModel.initialMediaId }.coerceAtLeast(0) }
    val pagerState = rememberPagerState(initialPage = initialPage) { items.size }
    val current = items.getOrNull(pagerState.currentPage.coerceIn(0, items.lastIndex)) ?: return

    var chromeVisible by rememberSaveable { mutableStateOf(true) }
    var showInfo by rememberSaveable { mutableStateOf(false) }
    var confirmPermanentDelete by remember { mutableStateOf<MediaItem?>(null) }
    var dismissProgress by remember { mutableFloatStateOf(0f) }
    val snackbarHostState = remember { SnackbarHostState() }
    val actionsUi = rememberMediaActionsUiState()

    ImmersiveMode(chromeVisible)
    MediaActionsLayer(viewModel, actionsUi, snackbarHostState)
    BackHandler(enabled = showInfo) { showInfo = false }

    val scope = rememberCoroutineScope()
    val player = rememberViewerPlayer()
    val settledItem = items.getOrNull(pagerState.settledPage)
    LaunchedEffect(settledItem?.id, settledItem?.uri) { player.play(settledItem?.takeIf { it.isVideo }?.uri) }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 1f - dismissProgress.coerceIn(0f, 0.6f))),
    ) {
        HorizontalPager(
            state = pagerState,
            key = { items[it].id },
            beyondViewportPageCount = 1,
            modifier = Modifier.fillMaxSize(),
        ) { page ->
            val item = items[page]
            var zoomed by remember { mutableStateOf(false) }
            DismissibleBox(
                enabled = !zoomed,
                onProgress = { dismissProgress = it },
                onDismiss = onBack,
            ) {
                if (item.isVideo) {
                    VideoPage(
                        thumb = item.thumb,
                        player = player,
                        isCurrent = page == pagerState.settledPage,
                        controlsVisible = chromeVisible,
                        onTap = { chromeVisible = !chromeVisible },
                        onOpenWith = { openWith(context, item) },
                    )
                } else {
                    ImagePage(
                        item = item,
                        onTap = { chromeVisible = !chromeVisible },
                        onZoomChanged = { zoomed = it },
                        onOpenWith = { openWith(context, item) },
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = chromeVisible && dismissProgress == 0f,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter),
        ) {
            ViewerTopBar(
                item = current,
                isTrash = viewModel.isTrash,
                onBack = onBack,
                onOpenWith = { openWith(context, current) },
                onSetAs = { setAs(context, current) },
                onRename = { actionsUi.dialog = ActionDialog.Rename(current) },
                onMove = { actionsUi.dialog = ActionDialog.Move(listOf(current)) },
                onCopy = { actionsUi.dialog = ActionDialog.Copy(listOf(current)) },
                onAddToAlbum = { actionsUi.dialog = ActionDialog.AddToAlbum(listOf(current)) },
            )
        }

        AnimatedVisibility(
            visible = chromeVisible && dismissProgress == 0f,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            ViewerBottomBar(
                items = items,
                currentIndex = pagerState.currentPage,
                onSelectIndex = { index -> scope.launch { pagerState.animateScrollToPage(index) } },
                item = current,
                isTrash = viewModel.isTrash,
                onShare = { shareMedia(context, listOf(current)) },
                onFavorite = { viewModel.toggleFavorite(listOf(current)) },
                onInfo = { showInfo = true },
                onDelete = { actionsUi.dialog = ActionDialog.Delete(listOf(current)) },
                onRestore = { viewModel.restore(current) },
                onDeleteForever = { confirmPermanentDelete = current },
            )
        }

        SnackbarHost(
            snackbarHostState,
            Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 150.dp),
        )
    }

    if (showInfo) {
        val details by viewModel.details.collectAsStateWithLifecycle()
        LaunchedEffect(current.id) { viewModel.loadDetails(current) }
        InfoSheet(
            item = current,
            details = details?.takeIf { it.first == current.id }?.second,
            onDismiss = { showInfo = false },
        )
    }

    confirmPermanentDelete?.let { item ->
        DeleteConfirmDialog(
            count = 1,
            permanent = true,
            onConfirm = { viewModel.deletePermanently(item); confirmPermanentDelete = null },
            onDismiss = { confirmPermanentDelete = null },
        )
    }
}

/** Swipe up/down (when not zoomed) to close the viewer. */
@Composable
private fun DismissibleBox(
    enabled: Boolean,
    onProgress: (Float) -> Unit,
    onDismiss: () -> Unit,
    content: @Composable () -> Unit,
) {
    val offset = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    Box(
        Modifier
            .fillMaxSize()
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                val threshold = size.height * 0.18f
                detectVerticalDragGestures(
                    onDragEnd = {
                        if (abs(offset.value) > threshold) {
                            onDismiss()
                        } else {
                            scope.launch {
                                offset.animateTo(0f)
                                onProgress(0f)
                            }
                        }
                    },
                    onDragCancel = { scope.launch { offset.animateTo(0f); onProgress(0f) } },
                    onVerticalDrag = { change, dy ->
                        change.consume()
                        scope.launch {
                            offset.snapTo(offset.value + dy)
                            onProgress(abs(offset.value) / size.height)
                        }
                    },
                )
            }
            .graphicsLayer {
                translationY = offset.value
                val scale = 1f - (abs(offset.value) / size.height).coerceIn(0f, 0.25f)
                scaleX = scale
                scaleY = scale
            },
    ) { content() }
}

@Composable
private fun ViewerTopBar(
    item: MediaItem,
    isTrash: Boolean,
    onBack: () -> Unit,
    onOpenWith: () -> Unit,
    onSetAs: () -> Unit,
    onRename: () -> Unit,
    onMove: () -> Unit,
    onCopy: () -> Unit,
    onAddToAlbum: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    Row(
        Modifier
            .fillMaxWidth()
            .background(Brush.verticalGradient(listOf(Color(0xCC000000), Color.Transparent)))
            .statusBarsPadding()
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        GlassButton(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.viewer_back), onBack)
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            Text(
                Formats.date(item.dateTakenMs),
                style = MaterialTheme.typography.titleLarge,
                color = Color.White,
                maxLines = 1,
            )
            Text(
                Formats.time(item.dateTakenMs) + "  ·  " + item.displayName,
                style = MaterialTheme.typography.labelMedium,
                color = Color.White.copy(alpha = 0.7f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (!isTrash) {
            Box {
                GlassButton(Icons.Outlined.MoreHoriz, stringResource(UiR.string.action_more)) { menu = true }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    MenuItem(stringResource(UiR.string.action_add_to_album), Icons.Outlined.LibraryAdd) { menu = false; onAddToAlbum() }
                    MenuItem(stringResource(UiR.string.action_move), Icons.AutoMirrored.Outlined.DriveFileMove) { menu = false; onMove() }
                    MenuItem(stringResource(UiR.string.action_copy), Icons.Outlined.ContentCopy) { menu = false; onCopy() }
                    MenuItem(stringResource(UiR.string.action_rename), Icons.Outlined.DriveFileRenameOutline) { menu = false; onRename() }
                    MenuItem(stringResource(UiR.string.action_open_with), Icons.AutoMirrored.Outlined.OpenInNew) { menu = false; onOpenWith() }
                    if (!item.isVideo) {
                        MenuItem(stringResource(UiR.string.action_set_as), Icons.Outlined.Wallpaper) { menu = false; onSetAs() }
                    }
                }
            }
        }
    }
}

@Composable
internal fun GlassButton(icon: ImageVector, contentDescription: String, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = Color(0x66000000),
        contentColor = Color.White,
        border = BorderStroke(1.dp, Color(0x33FFFFFF)),
        modifier = Modifier.size(44.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = contentDescription, modifier = Modifier.size(22.dp))
        }
    }
}

@Composable
private fun MenuItem(text: String, icon: ImageVector, onClick: () -> Unit) {
    DropdownMenuItem(text = { Text(text) }, leadingIcon = { Icon(icon, null) }, onClick = onClick)
}

/** Filmstrip of neighbouring photos plus a floating capsule with the main actions. */
@Composable
private fun ViewerBottomBar(
    items: List<MediaItem>,
    currentIndex: Int,
    onSelectIndex: (Int) -> Unit,
    item: MediaItem,
    isTrash: Boolean,
    onShare: () -> Unit,
    onFavorite: () -> Unit,
    onInfo: () -> Unit,
    onDelete: () -> Unit,
    onRestore: () -> Unit,
    onDeleteForever: () -> Unit,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xCC000000))))
            .navigationBarsPadding()
            .padding(bottom = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (items.size > 1) Filmstrip(items, currentIndex, onSelectIndex)
        Spacer(Modifier.height(10.dp))
        Surface(
            shape = RoundedCornerShape(50),
            color = Color(0xE61A1B1F),
            contentColor = Color.White,
            border = BorderStroke(1.dp, Color(0x26FFFFFF)),
        ) {
            Row(Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) {
                if (isTrash) {
                    CapsuleAction(Icons.Outlined.RestoreFromTrash, stringResource(R.string.viewer_restore), tint = Color.White, onClick = onRestore)
                    CapsuleAction(Icons.Outlined.Info, stringResource(UiR.string.action_info), tint = Color.White, onClick = onInfo)
                    CapsuleAction(
                        Icons.Outlined.DeleteForever,
                        stringResource(R.string.viewer_delete_forever_short),
                        tint = MaterialTheme.colorScheme.error,
                        onClick = onDeleteForever,
                    )
                } else {
                    CapsuleAction(Icons.Outlined.Share, stringResource(UiR.string.action_share), tint = Color.White, onClick = onShare)
                    CapsuleAction(
                        if (item.isFavorite) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                        stringResource(UiR.string.action_favorite_short),
                        tint = if (item.isFavorite) MaterialTheme.colorScheme.primary else Color.White,
                        onClick = onFavorite,
                    )
                    CapsuleAction(Icons.Outlined.Info, stringResource(UiR.string.action_info), tint = Color.White, onClick = onInfo)
                    CapsuleAction(
                        Icons.Outlined.DeleteOutline,
                        stringResource(UiR.string.action_delete),
                        tint = Color.White,
                        onClick = onDelete,
                    )
                }
            }
        }
    }
}

/** Horizontal strip of small thumbnails; the current one is framed in amber and kept centred. */
@Composable
private fun Filmstrip(items: List<MediaItem>, currentIndex: Int, onSelect: (Int) -> Unit) {
    val listState = rememberLazyListState()
    val accent = MaterialTheme.colorScheme.primary
    val density = LocalDensity.current
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val tilePx = with(density) { 48.dp.roundToPx() }
        val centerOffset = with(density) { (maxWidth / 2).roundToPx() } - tilePx / 2
        LaunchedEffect(currentIndex) {
            listState.animateScrollToItem(currentIndex.coerceIn(0, items.lastIndex), -centerOffset)
        }
        LazyRow(
            state = listState,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            contentPadding = PaddingValues(horizontal = 12.dp),
            modifier = Modifier.fillMaxWidth().height(56.dp),
        ) {
            items(items.size, key = { items[it].id }) { index ->
                val selected = index == currentIndex
                val size by animateDpAsState(if (selected) 56.dp else 44.dp, label = "strip")
                Box(
                    Modifier
                        .padding(top = (56.dp - size) / 2)
                        .size(width = if (selected) 48.dp else 34.dp, height = size)
                        .clip(RoundedCornerShape(8.dp))
                        .then(if (selected) Modifier.border(2.dp, accent, RoundedCornerShape(8.dp)) else Modifier)
                        .clickable { onSelect(index) },
                ) {
                    MediaThumbnail(items[index].thumb, Modifier.fillMaxSize(), sizePx = 128)
                    if (!selected) Box(Modifier.fillMaxSize().background(Color(0x55000000)))
                }
            }
        }
    }
}

/** Hides status and navigation bars while the viewer chrome is hidden. */
@Composable
internal fun ImmersiveMode(chromeVisible: Boolean) {
    val view = LocalView.current
    val window = (view.context as? Activity)?.window ?: return
    DisposableEffect(Unit) {
        val controller = WindowCompat.getInsetsController(window, view)
        val lightStatus = controller.isAppearanceLightStatusBars
        val lightNav = controller.isAppearanceLightNavigationBars
        controller.isAppearanceLightStatusBars = false
        controller.isAppearanceLightNavigationBars = false
        onDispose {
            controller.show(WindowInsetsCompat.Type.systemBars())
            controller.isAppearanceLightStatusBars = lightStatus
            controller.isAppearanceLightNavigationBars = lightNav
        }
    }
    DisposableEffect(chromeVisible) {
        val controller = WindowCompat.getInsetsController(window, view)
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (chromeVisible) controller.show(WindowInsetsCompat.Type.systemBars())
        else controller.hide(WindowInsetsCompat.Type.systemBars())
        onDispose { }
    }
}
