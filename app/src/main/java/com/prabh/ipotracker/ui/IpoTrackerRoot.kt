package com.prabh.ipotracker.ui

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.windowsizeclass.WindowSizeClass
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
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
import com.prabh.ipotracker.ui.theme.AppTheme
import com.prabh.ipotracker.ui.theme.MotionTokens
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
                bottomBar = {
                    if (!useRail && showNavigation) {
                        AppBottomBar(navController, currentDestination?.route)
                    }
                },
            ) { padding ->
                Box(Modifier.padding(padding)) {
                    IpoNavHost(navController = navController)
                }
            }
        }
    }
}

@Composable
private fun AppBottomBar(navController: NavHostController, currentRoute: String?) {
    NavigationBar(
        containerColor = MaterialTheme.colorScheme.surface,
        tonalElevation = 0.dp,
    ) {
        TopLevelDestination.entries.forEach { destination ->
            val selected = currentRoute == destination.route
            NavigationBarItem(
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
                alwaysShowLabel = true,
            )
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
