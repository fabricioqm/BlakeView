package dev.blakeview.core.ui.scaffold

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.unit.dp
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.blakeview.core.ui.actions.ExtraAction
import dev.blakeview.core.ui.actions.MediaActionsLayer
import dev.blakeview.core.ui.actions.MediaActionsUiState
import dev.blakeview.core.ui.actions.MediaBrowserViewModel
import dev.blakeview.core.ui.actions.SelectionActionsBar
import dev.blakeview.core.ui.actions.SelectionTopBar
import dev.blakeview.core.ui.actions.rememberMediaActionsUiState
import dev.blakeview.core.ui.actions.shareMedia

/** Lets a screen hide the app's navigation bar (e.g. while selecting items). */
@Stable
class ChromeController {
    var navigationHidden: Boolean by mutableStateOf(false)
}

val LocalChromeController = staticCompositionLocalOf { ChromeController() }

/**
 * Bottom space that scrolling content must leave free for the app's floating dock
 * (0 on screens where the dock is not shown).
 */
val LocalDockClearance = compositionLocalOf { 0.dp }

/**
 * Snackbars for a Scaffold on a screen with the floating dock ([dockShown]). The dock is drawn over the
 * screens and Scaffold knows nothing about it, so a plain SnackbarHost would show its messages behind it.
 */
@Composable
fun DockSnackbarHost(state: SnackbarHostState, dockShown: Boolean = true) {
    // Scaffold already leaves room for Android's navigation bar, which the clearance includes.
    val navigationBar = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val dock = if (dockShown) (LocalDockClearance.current - navigationBar).coerceAtLeast(0.dp) else 0.dp
    SnackbarHost(state, Modifier.padding(bottom = dock))
}

@Composable
fun HideNavigationWhile(hidden: Boolean) {
    val controller = LocalChromeController.current
    DisposableEffect(hidden) {
        controller.navigationHidden = hidden
        onDispose { controller.navigationHidden = false }
    }
}

/**
 * Standard screen for browsing media: normal top bar that collapses on scroll, selection mode with
 * its own top/bottom bars, back handling, snackbars and every action dialog. [background] is drawn
 * behind everything; without it the screen is plain.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MediaBrowserScaffold(
    viewModel: MediaBrowserViewModel,
    topBar: @Composable (TopAppBarScrollBehavior) -> Unit,
    modifier: Modifier = Modifier,
    extraSelectionActions: List<ExtraAction> = emptyList(),
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    uiState: MediaActionsUiState = rememberMediaActionsUiState(),
    background: (@Composable () -> Unit)? = null,
    content: @Composable (PaddingValues) -> Unit,
) {
    val context = LocalContext.current
    val selection by viewModel.selection.collectAsStateWithLifecycle()
    val selecting = selection.isNotEmpty()
    val scrollBehavior = TopAppBarDefaults.enterAlwaysScrollBehavior()

    BackHandler(enabled = selecting) { viewModel.clearSelection() }
    HideNavigationWhile(selecting)
    MediaActionsLayer(viewModel, uiState, snackbarHostState)

    Box {
        background?.invoke()
        Scaffold(
            modifier = modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
            topBar = {
                AnimatedContent(
                    targetState = selecting,
                    transitionSpec = { fadeIn() togetherWith fadeOut() },
                    label = "topBar",
                ) { isSelecting ->
                    if (isSelecting) {
                        SelectionTopBar(
                            count = selection.size,
                            onClose = viewModel::clearSelection,
                            onSelectAll = viewModel::selectAll,
                        )
                    } else {
                        topBar(scrollBehavior)
                    }
                }
            },
            bottomBar = {
                if (selecting) {
                    SelectionActionsBar(
                        viewModel = viewModel,
                        uiState = uiState,
                        onShare = { shareMedia(context, viewModel.selectedItems()) },
                        extraActions = extraSelectionActions,
                    )
                }
            },
            snackbarHost = { DockSnackbarHost(snackbarHostState, dockShown = !selecting) },
            containerColor = if (background == null) MaterialTheme.colorScheme.background else Color.Transparent,
            contentColor = MaterialTheme.colorScheme.onBackground,
        ) { padding ->
            val dock = if (selecting) 0.dp else LocalDockClearance.current
            content(
                PaddingValues(
                    top = padding.calculateTopPadding(),
                    bottom = maxOf(padding.calculateBottomPadding(), dock),
                ),
            )
        }
    }
}
