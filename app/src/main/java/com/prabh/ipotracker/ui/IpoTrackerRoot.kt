package com.prabh.ipotracker.ui

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ShortNavigationBarItem
import androidx.compose.material3.ShortNavigationBarItemDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.windowsizeclass.WindowSizeClass
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.prabh.ipotracker.domain.repository.AppSettings
import com.prabh.ipotracker.ui.navigation.IpoNavHost
import com.prabh.ipotracker.ui.navigation.Routes
import com.prabh.ipotracker.ui.navigation.TopLevelDestination
import com.prabh.ipotracker.ui.components.pressScale
import com.prabh.ipotracker.ui.theme.AppTheme
import com.prabh.ipotracker.ui.theme.Elevations
import com.prabh.ipotracker.ui.theme.MotionTokens
import com.prabh.ipotracker.ui.theme.Radii
import com.prabh.ipotracker.ui.theme.Sizes
import com.prabh.ipotracker.ui.theme.Spacing
import kotlinx.coroutines.flow.MutableStateFlow

/** App shell: theme, adaptive navigation container, and the nav host. */
@Composable
fun IpoTrackerRoot(
    settings: AppSettings,
    darkTheme: Boolean,
    windowSizeClass: WindowSizeClass,
    deepLinkSymbol: MutableStateFlow<String?>,
) {
    AppTheme(darkTheme = darkTheme, dynamicColor = settings.useDynamicColor) {
        val navController = rememberNavController()
        val useRail = windowSizeClass.widthSizeClass != WindowWidthSizeClass.Compact

        // A notification tap arrives here as a symbol.
        val pendingSymbol by deepLinkSymbol.collectAsState()
        LaunchedEffect(pendingSymbol) {
            pendingSymbol?.let { symbol ->
                navController.navigate(Routes.detail(symbol))
                deepLinkSymbol.value = null
            }
        }

        val backStackEntry by navController.currentBackStackEntryAsState()
        val currentDestination = backStackEntry?.destination

        // Navigation is hidden on detail-style screens so they get the full height.
        val showNavigation = TopLevelDestination.entries.any { destination ->
            currentDestination?.hierarchy?.any { it.route == destination.route } == true
        }

        Row(Modifier.fillMaxSize()) {
            if (useRail && showNavigation) {
                AppNavigationRail(navController, currentDestination?.route)
            }

            Scaffold(
                modifier = Modifier.fillMaxSize(),
                containerColor = MaterialTheme.colorScheme.background,
                // Screens draw edge to edge and pad for the system bars themselves; insets here
                // would be applied twice.
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
            ) { padding ->
                Box(
                    Modifier
                        .fillMaxSize()
                        .padding(padding),
                ) {
                    IpoNavHost(navController = navController)

                    // The dock floats over content; lists reserve Spacing.bottomBarClearance for it.
                    // Qualified so the enclosing Row's RowScope overload isn't picked.
                    androidx.compose.animation.AnimatedVisibility(
                        visible = !useRail && showNavigation,
                        modifier = Modifier.align(Alignment.BottomCenter),
                        enter = slideInVertically(tween(MotionTokens.MEDIUM_MS)) { it } +
                            fadeIn(tween(MotionTokens.MEDIUM_MS)),
                        exit = slideOutVertically(tween(MotionTokens.EXIT_MS)) { it } +
                            fadeOut(tween(MotionTokens.EXIT_MS)),
                    ) {
                        FloatingDock(navController, currentDestination?.route)
                    }
                }
            }
        }
    }
}

/** Bottom navigation as a floating, translucent pill rather than a full-width bar. */
@Composable
private fun FloatingDock(navController: NavHostController, currentRoute: String?) {
    val scheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(Radii.pill)

    Surface(
        modifier = Modifier
            .navigationBarsPadding()
            .padding(horizontal = Spacing.lg, vertical = Spacing.md)
            .widthIn(max = 520.dp)
            .fillMaxWidth()
            .shadow(
                elevation = Elevations.dock,
                shape = shape,
                ambientColor = scheme.onSurface.copy(alpha = 0.10f),
                spotColor = scheme.onSurface.copy(alpha = 0.20f),
            ),
        shape = shape,
        color = scheme.surface.copy(alpha = 0.92f),
        border = BorderStroke(Sizes.hairline, scheme.onSurface.copy(alpha = 0.08f)),
    ) {
        Row(
            modifier = Modifier
                .height(64.dp)
                .padding(horizontal = Spacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TopLevelDestination.entries.forEach { destination ->
                val selected = currentRoute == destination.route
                val source = remember { MutableInteractionSource() }
                ShortNavigationBarItem(
                    selected = selected,
                    onClick = { navController.navigateToTopLevel(destination) },
                    icon = {
                        Icon(
                            imageVector = if (selected) destination.selectedIcon
                            else destination.unselectedIcon,
                            contentDescription = null,
                        )
                    },
                    label = {
                        Text(
                            text = destination.label,
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                        )
                    },
                    modifier = Modifier
                        .weight(1f)
                        .pressScale(source),
                    colors = ShortNavigationBarItemDefaults.colors(
                        selectedIconColor = scheme.primary,
                        selectedTextColor = scheme.primary,
                        selectedIndicatorColor = scheme.primary.copy(alpha = 0.16f),
                        unselectedIconColor = scheme.onSurfaceVariant,
                        unselectedTextColor = scheme.onSurfaceVariant,
                    ),
                    interactionSource = source,
                )
            }
        }
    }
}

@Composable
private fun AppNavigationRail(navController: NavHostController, currentRoute: String?) {
    NavigationRail(containerColor = MaterialTheme.colorScheme.surface) {
        TopLevelDestination.entries.forEach { destination ->
            val selected = currentRoute == destination.route
            NavigationRailItem(
                selected = selected,
                onClick = { navController.navigateToTopLevel(destination) },
                icon = {
                    Icon(
                        imageVector = if (selected) destination.selectedIcon
                        else destination.unselectedIcon,
                        contentDescription = null,
                    )
                },
                label = { Text(destination.label, style = MaterialTheme.typography.labelSmall) },
            )
        }
    }
}

/**
 * Standard top-level switch: one instance per tab, and each tab keeps its own scroll position and
 * filter state when the user returns to it.
 */
private fun NavHostController.navigateToTopLevel(destination: TopLevelDestination) {
    navigate(destination.route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

/**
 * Forward navigation slides in from the trailing edge and back reverses it, so the motion always
 * encodes direction.
 */
object NavTransitions {

    val enter: AnimatedContentTransitionScope<*>.() -> EnterTransition = {
        slideIntoContainer(
            AnimatedContentTransitionScope.SlideDirection.Start,
            animationSpec = tween(MotionTokens.MEDIUM_MS),
        ) + fadeIn(tween(MotionTokens.MEDIUM_MS))
    }

    val exit: AnimatedContentTransitionScope<*>.() -> ExitTransition = {
        slideOutOfContainer(
            AnimatedContentTransitionScope.SlideDirection.Start,
            animationSpec = tween(MotionTokens.EXIT_MS),
        ) + fadeOut(tween(MotionTokens.EXIT_MS))
    }

    val popEnter: AnimatedContentTransitionScope<*>.() -> EnterTransition = {
        slideIntoContainer(
            AnimatedContentTransitionScope.SlideDirection.End,
            animationSpec = tween(MotionTokens.MEDIUM_MS),
        ) + fadeIn(tween(MotionTokens.MEDIUM_MS))
    }

    val popExit: AnimatedContentTransitionScope<*>.() -> ExitTransition = {
        slideOutOfContainer(
            AnimatedContentTransitionScope.SlideDirection.End,
            animationSpec = tween(MotionTokens.EXIT_MS),
        ) + fadeOut(tween(MotionTokens.EXIT_MS))
    }
}
