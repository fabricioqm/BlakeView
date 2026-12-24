package dev.blakeview

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesomeMosaic
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Handyman
import androidx.compose.material.icons.filled.PhotoAlbum
import androidx.compose.material.icons.outlined.AutoAwesomeMosaic
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Handyman
import androidx.compose.material.icons.outlined.PhotoAlbum
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import dev.blakeview.core.designsystem.theme.Dimens
import dev.blakeview.core.model.MediaSource
import dev.blakeview.core.ui.scaffold.ChromeController
import dev.blakeview.core.ui.scaffold.LocalChromeController
import dev.blakeview.core.ui.scaffold.LocalDockClearance
import dev.blakeview.feature.albums.AlbumsRoute
import dev.blakeview.feature.albums.FoldersRoute
import dev.blakeview.feature.albums.albumsScreen
import dev.blakeview.feature.albums.collectionScreen
import dev.blakeview.feature.albums.foldersScreen
import dev.blakeview.feature.albums.navigateToCollection
import dev.blakeview.feature.search.SearchRoute
import dev.blakeview.feature.search.searchScreen
import dev.blakeview.feature.settings.SettingsRoute
import dev.blakeview.feature.settings.settingsScreen
import dev.blakeview.feature.timeline.TimelineRoute
import dev.blakeview.feature.timeline.timelineScreen
import dev.blakeview.feature.tools.DuplicatesRoute
import dev.blakeview.feature.tools.LargeFilesRoute
import dev.blakeview.feature.tools.LibraryRoute
import dev.blakeview.feature.tools.StorageRoute
import dev.blakeview.feature.tools.libraryScreen
import dev.blakeview.feature.tools.toolsScreens
import dev.blakeview.feature.viewer.navigateToViewer
import dev.blakeview.feature.viewer.viewerScreen
import kotlin.reflect.KClass

private enum class Section(
    val route: Any,
    val routeClass: KClass<*>,
    val label: Int,
    val icon: ImageVector,
    val selectedIcon: ImageVector,
) {
    GALLERY(TimelineRoute, TimelineRoute::class, R.string.nav_gallery, Icons.Outlined.AutoAwesomeMosaic, Icons.Filled.AutoAwesomeMosaic),
    FOLDERS(FoldersRoute, FoldersRoute::class, R.string.nav_folders, Icons.Outlined.Folder, Icons.Filled.Folder),
    ALBUMS(AlbumsRoute, AlbumsRoute::class, R.string.nav_albums, Icons.Outlined.PhotoAlbum, Icons.Filled.PhotoAlbum),
    TOOLS(LibraryRoute, LibraryRoute::class, R.string.nav_tools, Icons.Outlined.Handyman, Icons.Filled.Handyman),
}

@Composable
fun BlakeViewApp() {
    val navController = rememberNavController()
    val chrome = remember { ChromeController() }
    val backStack by navController.currentBackStackEntryAsState()
    val destination = backStack?.destination
    val current = Section.entries.firstOrNull { section ->
        destination?.hierarchy?.any { it.hasRoute(section.routeClass) } == true
    }
    val dockVisible = current != null && !chrome.navigationHidden
    val navBarInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    CompositionLocalProvider(
        LocalChromeController provides chrome,
        LocalDockClearance provides if (current != null) Dimens.DockClearance + navBarInset else 0.dp,
    ) {
        Box(Modifier.fillMaxSize()) {
            BlakeViewNavHost(navController)
            AnimatedVisibility(
                visible = dockVisible,
                enter = slideInVertically { it } + fadeIn(),
                exit = slideOutVertically { it } + fadeOut(),
                modifier = Modifier.align(Alignment.BottomCenter),
            ) {
                NavigationDock(
                    current = current,
                    onSelect = { navController.navigateTopLevel(it.route) },
                    modifier = Modifier.navigationBarsPadding().padding(start = 16.dp, end = 16.dp, bottom = 14.dp),
                )
            }
        }
    }
}

/** Navigation bar: a rounded indigo bar with an icon above each name; the active one turns lilac. */
@Composable
private fun NavigationDock(current: Section?, onSelect: (Section) -> Unit, modifier: Modifier = Modifier) {
    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shadowElevation = 14.dp,
        modifier = modifier.widthIn(max = 480.dp).fillMaxWidth().height(Dimens.DockHeight),
    ) {
        Row(Modifier.padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Section.entries.forEach { section ->
                DockItem(
                    section,
                    selected = section == current,
                    onClick = { onSelect(section) },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun DockItem(section: Section, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val content by animateColorAsState(
        if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        label = "dockFg",
    )
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.medium,
        color = Color.Transparent,
        contentColor = content,
        modifier = modifier.semantics {
            this.selected = selected
            role = Role.Tab
        },
    ) {
        Column(
            Modifier.padding(vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                if (selected) section.selectedIcon else section.icon,
                contentDescription = null,
                modifier = Modifier.size(24.dp),
            )
            Spacer(Modifier.height(3.dp))
            Text(
                stringResource(section.label),
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun BlakeViewNavHost(navController: NavHostController) {
    val openMedia: (MediaSource, Long) -> Unit = { source, id -> navController.navigateToViewer(source, id) }
    val openCollection: (MediaSource, String) -> Unit = { source, title -> navController.navigateToCollection(source, title) }
    val openSearch: () -> Unit = { navController.navigate(SearchRoute) { launchSingleTop = true } }
    val back: () -> Unit = { navController.popBackStack() }

    NavHost(
        navController = navController,
        startDestination = TimelineRoute,
        enterTransition = { fadeIn(tween(200)) + slideInHorizontally(tween(260)) { it / 10 } },
        exitTransition = { fadeOut(tween(160)) },
        popEnterTransition = { fadeIn(tween(200)) },
        popExitTransition = { fadeOut(tween(160)) + slideOutHorizontally(tween(220)) { it / 10 } },
    ) {
        timelineScreen(onOpenMedia = openMedia, onOpenSearch = openSearch)
        foldersScreen(onOpenCollection = openCollection, onOpenSearch = openSearch)
        albumsScreen(
            onOpenCollection = openCollection,
            onOpenSearch = openSearch,
        )
        libraryScreen(
            onOpenFavorites = { title -> openCollection(MediaSource.Favorites, title) },
            onOpenDuplicates = { navController.navigate(DuplicatesRoute) },
            onOpenLargeFiles = { navController.navigate(LargeFilesRoute) },
            onOpenStorage = { navController.navigate(StorageRoute) },
            onOpenSettings = { navController.navigate(SettingsRoute) },
        )
        searchScreen(onBack = back, onOpenMedia = openMedia, onOpenCollection = openCollection)
        collectionScreen(onBack = back, onOpenMedia = openMedia)
        viewerScreen(navController, onBack = back)
        toolsScreens(
            onBack = back,
            onOpenMedia = openMedia,
            onOpenLargeFiles = { navController.navigate(LargeFilesRoute) },
        )
        settingsScreen(onBack = back)
    }
}

private fun NavHostController.navigateTopLevel(route: Any) {
    navigate(route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}
