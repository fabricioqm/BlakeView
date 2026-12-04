package dev.blakeview

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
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
import dev.blakeview.feature.trash.TrashRoute
import dev.blakeview.feature.trash.trashScreen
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
                FloatingDock(
                    current = current,
                    onSelect = { navController.navigateTopLevel(it.route) },
                    modifier = Modifier.navigationBarsPadding().padding(bottom = 14.dp),
                )
            }
        }
    }
}

/** Floating capsule navigation: the active section expands into an amber pill with its name. */
@Composable
private fun FloatingDock(current: Section?, onSelect: (Section) -> Unit, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shadowElevation = 14.dp,
        modifier = modifier.height(Dimens.DockHeight),
    ) {
        Row(
            Modifier.padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Section.entries.forEach { section ->
                DockItem(section, selected = section == current, onClick = { onSelect(section) })
            }
        }
    }
}

@Composable
private fun DockItem(section: Section, selected: Boolean, onClick: () -> Unit) {
    val label = stringResource(section.label)
    val container by animateColorAsState(
        if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
        label = "dockBg",
    )
    val content by animateColorAsState(
        if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
        label = "dockFg",
    )
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(50),
        color = container,
        contentColor = content,
        modifier = Modifier
            .height(48.dp)
            .semantics {
                this.selected = selected
                role = Role.Tab
            },
    ) {
        Row(
            Modifier.padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                if (selected) section.selectedIcon else section.icon,
                contentDescription = if (selected) null else label,
                modifier = Modifier.size(22.dp),
            )
            AnimatedVisibility(
                visible = selected,
                enter = expandHorizontally() + fadeIn(),
                exit = shrinkHorizontally() + fadeOut(),
            ) {
                Row {
                    Spacer(Modifier.width(8.dp))
                    Text(label, style = MaterialTheme.typography.labelLarge, maxLines = 1)
                }
            }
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
            onOpenTrash = { navController.navigate(TrashRoute) },
            onOpenSearch = openSearch,
        )
        libraryScreen(
            onOpenTrash = { navController.navigate(TrashRoute) },
            onOpenFavorites = { title -> openCollection(MediaSource.Favorites, title) },
            onOpenDuplicates = { navController.navigate(DuplicatesRoute) },
            onOpenLargeFiles = { navController.navigate(LargeFilesRoute) },
            onOpenStorage = { navController.navigate(StorageRoute) },
            onOpenSettings = { navController.navigate(SettingsRoute) },
        )
        searchScreen(onBack = back, onOpenMedia = openMedia, onOpenCollection = openCollection)
        collectionScreen(onBack = back, onOpenMedia = openMedia)
        viewerScreen(onBack = back)
        trashScreen(onBack = back, onOpenMedia = openMedia)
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
