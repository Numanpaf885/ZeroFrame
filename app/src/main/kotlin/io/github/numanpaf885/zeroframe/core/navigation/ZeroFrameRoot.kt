package io.github.numanpaf885.zeroframe.core.navigation

import android.net.Uri
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import io.github.numanpaf885.zeroframe.R
import io.github.numanpaf885.zeroframe.core.ui.IosEasing
import io.github.numanpaf885.zeroframe.core.ui.LocalNavAnimatedVisibilityScope
import io.github.numanpaf885.zeroframe.core.ui.LocalSharedTransitionScope
import io.github.numanpaf885.zeroframe.deepdelete.DeepDeleteScreen
import io.github.numanpaf885.zeroframe.gallery.GalleryScreen
import io.github.numanpaf885.zeroframe.gallery.viewer.ViewerScreen
import io.github.numanpaf885.zeroframe.scanner.ScannerScreen
import io.github.numanpaf885.zeroframe.settings.GuaranteesScreen
import io.github.numanpaf885.zeroframe.settings.LicensesScreen
import io.github.numanpaf885.zeroframe.settings.SettingsScreen
import io.github.numanpaf885.zeroframe.vault.VaultCameraScreen
import io.github.numanpaf885.zeroframe.vault.VaultScreen
import io.github.numanpaf885.zeroframe.vault.VaultViewerScreen
import io.github.numanpaf885.zeroframe.wipe.WipeScreen

enum class TopLevel(val route: String, @StringRes val label: Int, val icon: ImageVector) {
    Gallery("gallery", R.string.nav_gallery, Icons.Filled.Home),
    Scanner("scanner", R.string.nav_scanner, Icons.Filled.Search),
    Vault("vault", R.string.nav_vault, Icons.Filled.Lock),
    Wipe("wipe", R.string.nav_wipe, Icons.Filled.Build),
    Settings("settings", R.string.nav_settings, Icons.Filled.Settings),
}

private const val ALBUM = "album/{bucket}?name={name}"
private const val VIEWER = "viewer?bucket={bucket}&index={index}&newest={newest}"
private const val DEEP_DELETE = "deepdelete"
private const val VAULT_VIEW = "vaultview/{index}"
private const val VAULT_CAMERA = "vaultcamera"
private const val VAULT_PICK = "vaultpick"
private const val GUARANTEES = "settings/guarantees"
private const val LICENSES = "settings/licenses"
private val FULL_SCREEN = setOf(VIEWER, DEEP_DELETE, VAULT_VIEW, VAULT_CAMERA, VAULT_PICK)

/** App shell: bottom bar on compact widths, navigation rail on medium/expanded (tablets, foldables). */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun ZeroFrameRoot(widthSizeClass: WindowWidthSizeClass) {
    val navController = rememberNavController()
    val current = navController.currentBackStackEntryAsState().value?.destination?.route
    val showNav = current !in FULL_SCREEN
    val compact = widthSizeClass == WindowWidthSizeClass.Compact
    fun selected(dest: TopLevel) = current == dest.route || (dest == TopLevel.Gallery && current == ALBUM) ||
        (dest == TopLevel.Settings && (current == GUARANTEES || current == LICENSES))
    val navigate = { dest: TopLevel -> navController.navigateTopLevel(dest.route) }

    Scaffold(
        contentWindowInsets = WindowInsets(0),
        bottomBar = {
            if (showNav && compact) {
                // iOS-style tab bar: hairline on top, no indicator pill, accent-coloured selection.
                Column {
                    HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outline)
                    NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer, tonalElevation = 0.dp) {
                        TopLevel.entries.forEach { dest ->
                            NavigationBarItem(
                                selected = selected(dest),
                                onClick = { navigate(dest) },
                                icon = { Icon(dest.icon, contentDescription = null) },
                                label = { Text(stringResource(dest.label), style = MaterialTheme.typography.labelSmall) },
                                colors = tabColors(),
                            )
                        }
                    }
                }
            }
        },
    ) { padding ->
        Row(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding)) {
            if (showNav && !compact) {
                NavigationRail(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
                    TopLevel.entries.forEach { dest ->
                        NavigationRailItem(
                            selected = selected(dest),
                            onClick = { navigate(dest) },
                            icon = { Icon(dest.icon, contentDescription = null) },
                            label = { Text(stringResource(dest.label), style = MaterialTheme.typography.labelSmall) },
                            colors = NavigationRailItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.primary,
                                selectedTextColor = MaterialTheme.colorScheme.primary,
                                indicatorColor = Color.Transparent,
                                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            ),
                        )
                    }
                }
            }
            SharedTransitionLayout(Modifier.weight(1f)) {
                CompositionLocalProvider(LocalSharedTransitionScope provides this) {
                    AppNavHost(navController, Modifier.fillMaxSize())
                }
            }
        }
    }
}

@Composable
private fun tabColors() = NavigationBarItemDefaults.colors(
    selectedIconColor = MaterialTheme.colorScheme.primary,
    selectedTextColor = MaterialTheme.colorScheme.primary,
    indicatorColor = Color.Transparent,
    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
)

private val TOP_LEVEL_ROUTES = TopLevel.entries.map { it.route }.toSet()
private const val PUSH_MS = 380

private fun isTabSwitch(from: NavBackStackEntry, to: NavBackStackEntry) =
    from.destination.route in TOP_LEVEL_ROUTES && to.destination.route in TOP_LEVEL_ROUTES

private fun isViewer(entry: NavBackStackEntry) = entry.destination.route == VIEWER || entry.destination.route == VAULT_VIEW

// iOS-like transitions: tabs cross-fade; pushed screens slide in from the right while the screen
// underneath drifts a third to the left; the photo viewer fades and scales in.
private val enter: AnimatedContentTransitionScope<NavBackStackEntry>.() -> EnterTransition = {
    when {
        isTabSwitch(initialState, targetState) -> fadeIn(tween(220))
        isViewer(targetState) -> fadeIn(tween(250)) + scaleIn(tween(300, easing = IosEasing), initialScale = 0.92f)
        else -> slideInHorizontally(tween(PUSH_MS, easing = IosEasing)) { it }
    }
}
private val exit: AnimatedContentTransitionScope<NavBackStackEntry>.() -> ExitTransition = {
    when {
        isTabSwitch(initialState, targetState) -> fadeOut(tween(180))
        isViewer(targetState) -> fadeOut(tween(250))
        else -> slideOutHorizontally(tween(PUSH_MS, easing = IosEasing)) { -it / 3 } + fadeOut(tween(PUSH_MS), targetAlpha = 0.6f)
    }
}
private val popEnter: AnimatedContentTransitionScope<NavBackStackEntry>.() -> EnterTransition = {
    when {
        isViewer(initialState) -> fadeIn(tween(250))
        else -> slideInHorizontally(tween(PUSH_MS, easing = IosEasing)) { -it / 3 } + fadeIn(tween(PUSH_MS), initialAlpha = 0.6f)
    }
}
private val popExit: AnimatedContentTransitionScope<NavBackStackEntry>.() -> ExitTransition = {
    when {
        isViewer(initialState) -> fadeOut(tween(220)) + scaleOut(tween(250, easing = IosEasing), targetScale = 0.92f)
        else -> slideOutHorizontally(tween(PUSH_MS, easing = IosEasing)) { it }
    }
}

private fun NavHostController.navigateTopLevel(route: String) = navigate(route) {
    popUpTo(graph.findStartDestination().id) { saveState = true }
    launchSingleTop = true
    restoreState = true
}

@Composable
private fun AppNavHost(navController: NavHostController, modifier: Modifier) {
    val openViewer = { bucket: Long?, index: Int, newest: Boolean ->
        navController.navigate("viewer?bucket=${bucket ?: ""}&index=$index&newest=$newest")
    }
    val openAlbum = { bucket: Long, name: String -> navController.navigate("album/$bucket?name=${Uri.encode(name)}") }
    val openDeepDelete = { navController.navigate(DEEP_DELETE) }
    NavHost(
        navController,
        startDestination = TopLevel.Gallery.route,
        modifier = modifier,
        enterTransition = enter,
        exitTransition = exit,
        popEnterTransition = popEnter,
        popExitTransition = popExit,
    ) {
        composable(TopLevel.Gallery.route) {
            CompositionLocalProvider(LocalNavAnimatedVisibilityScope provides this) {
                GalleryScreen(onOpenViewer = openViewer, onOpenAlbum = openAlbum, onDeepDelete = openDeepDelete)
            }
        }
        composable(
            ALBUM,
            arguments = listOf(
                navArgument("bucket") { type = NavType.StringType },
                navArgument("name") { type = NavType.StringType; nullable = true; defaultValue = null },
            ),
        ) { entry ->
            CompositionLocalProvider(LocalNavAnimatedVisibilityScope provides this) {
                GalleryScreen(
                    onOpenViewer = openViewer,
                    onOpenAlbum = openAlbum,
                    onDeepDelete = openDeepDelete,
                    albumName = entry.arguments?.getString("name"),
                    onBack = { navController.popBackStack() },
                )
            }
        }
        composable(
            VIEWER,
            arguments = listOf(
                navArgument("bucket") { type = NavType.StringType; nullable = true; defaultValue = null },
                navArgument("index") { type = NavType.StringType; defaultValue = "0" },
                navArgument("newest") { type = NavType.StringType; defaultValue = "true" },
            ),
        ) {
            CompositionLocalProvider(LocalNavAnimatedVisibilityScope provides this) {
                ViewerScreen(onBack = { navController.popBackStack() }, onDeepDelete = openDeepDelete)
            }
        }
        composable(DEEP_DELETE) { DeepDeleteScreen(onClose = { navController.popBackStack() }) }
        composable(TopLevel.Scanner.route) { ScannerScreen() }
        composable(TopLevel.Vault.route) {
            VaultScreen(
                onOpen = { navController.navigate("vaultview/$it") },
                onCamera = { navController.navigate(VAULT_CAMERA) },
                onImport = { navController.navigate(VAULT_PICK) },
            )
        }
        composable(VAULT_VIEW, arguments = listOf(navArgument("index") { type = NavType.IntType })) { entry ->
            VaultViewerScreen(startIndex = entry.arguments?.getInt("index") ?: 0, onBack = { navController.popBackStack() })
        }
        composable(VAULT_CAMERA) { VaultCameraScreen(onBack = { navController.popBackStack() }) }
        composable(VAULT_PICK) {
            GalleryScreen(
                onOpenViewer = openViewer,
                onOpenAlbum = openAlbum,
                onDeepDelete = openDeepDelete,
                onBack = { navController.popBackStack() },
                pickForVault = true,
                onImported = { navController.navigate(DEEP_DELETE) { popUpTo(VAULT_PICK) { inclusive = true } } },
            )
        }
        composable(TopLevel.Wipe.route) { WipeScreen() }
        composable(TopLevel.Settings.route) {
            SettingsScreen(onGuarantees = { navController.navigate(GUARANTEES) }, onLicenses = { navController.navigate(LICENSES) })
        }
        composable(GUARANTEES) { GuaranteesScreen(onBack = { navController.popBackStack() }) }
        composable(LICENSES) { LicensesScreen(onBack = { navController.popBackStack() }) }
    }
}
