package com.prabh.ipotracker.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import androidx.navigation.navDeepLink
import com.prabh.ipotracker.core.AppConfig
import com.prabh.ipotracker.ui.NavTransitions
import com.prabh.ipotracker.ui.screens.allotment.AllotmentScreen
import com.prabh.ipotracker.ui.screens.calculator.CalculatorScreen
import com.prabh.ipotracker.ui.screens.calendar.CalendarScreen
import com.prabh.ipotracker.ui.screens.compare.CompareScreen
import com.prabh.ipotracker.ui.screens.detail.IpoDetailScreen
import com.prabh.ipotracker.ui.screens.home.HomeScreen
import com.prabh.ipotracker.ui.screens.pdf.PdfViewerScreen
import com.prabh.ipotracker.ui.screens.search.SearchScreen
import com.prabh.ipotracker.ui.screens.settings.SettingsScreen
import com.prabh.ipotracker.ui.screens.watchlist.WatchlistScreen
import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

/** The navigation graph. */
@Composable
fun IpoNavHost(
    navController: NavHostController,
    modifier: Modifier = Modifier,
) {
    NavHost(
        navController = navController,
        startDestination = Routes.HOME,
        modifier = modifier,
        enterTransition = NavTransitions.enter,
        exitTransition = NavTransitions.exit,
        popEnterTransition = NavTransitions.popEnter,
        popExitTransition = NavTransitions.popExit,
    ) {

        composable(Routes.HOME) {
            HomeScreen(
                onIpoClick = { navController.navigate(Routes.detail(it)) },
                onSearchClick = { navController.navigate(Routes.SEARCH) },
                onAllotmentClick = { navController.navigate(Routes.allotment()) },
                onSettingsClick = { navController.navigate(Routes.SETTINGS) },
            )
        }

        composable(Routes.CALENDAR) {
            CalendarScreen(onIpoClick = { navController.navigate(Routes.detail(it)) })
        }

        composable(Routes.WATCHLIST) {
            WatchlistScreen(onIpoClick = { navController.navigate(Routes.detail(it)) })
        }

        composable(Routes.COMPARE) {
            CompareScreen()
        }

        composable(Routes.CALCULATOR) {
            CalculatorScreen(preselectedSymbol = null)
        }

        // Same screen, entered from an IPO with that issue pre-selected.
        composable(
            route = Routes.CALCULATOR_WITH_SYMBOL,
            arguments = listOf(
                navArgument(Routes.CALCULATOR_ARG_SYMBOL) {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
            ),
        ) { entry ->
            CalculatorScreen(
                preselectedSymbol = entry.arguments?.getString(Routes.CALCULATOR_ARG_SYMBOL),
            )
        }

        composable(Routes.SEARCH) {
            SearchScreen(
                onIpoClick = { navController.navigate(Routes.detail(it)) },
                onBack = { navController.popBackStack() },
            )
        }

        composable(Routes.SETTINGS) {
            SettingsScreen(onBack = { navController.popBackStack() })
        }

        composable(
            route = Routes.ALLOTMENT,
            arguments = listOf(
                navArgument(Routes.ALLOTMENT_ARG_SYMBOL) {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
            ),
        ) { entry ->
            AllotmentScreen(
                preselectedSymbol = entry.arguments?.getString(Routes.ALLOTMENT_ARG_SYMBOL),
                onBack = { navController.popBackStack() },
            )
        }

        composable(
            route = Routes.DETAIL,
            arguments = listOf(
                navArgument(Routes.DETAIL_ARG_SYMBOL) { type = NavType.StringType },
            ),
            // Lets a notification tap land directly here.
            deepLinks = listOf(
                navDeepLink {
                    uriPattern =
                        "${AppConfig.DeepLink.SCHEME}://${AppConfig.DeepLink.HOST}/{${Routes.DETAIL_ARG_SYMBOL}}"
                },
            ),
        ) { entry ->
            val symbol = entry.arguments?.getString(Routes.DETAIL_ARG_SYMBOL).orEmpty()
            IpoDetailScreen(
                symbol = symbol,
                onBack = { navController.popBackStack() },
                onOpenCalculator = { navController.navigate(Routes.calculator(it)) },
                onOpenAllotment = { navController.navigate(Routes.allotment(it)) },
                onOpenPdf = { url, title ->
                    navController.navigate(PdfRoute.build(url, title))
                },
            )
        }

        composable(
            route = PdfRoute.PATTERN,
            arguments = listOf(
                navArgument(PdfRoute.ARG_URL) { type = NavType.StringType },
                navArgument(PdfRoute.ARG_TITLE) { type = NavType.StringType },
            ),
        ) { entry ->
            PdfViewerScreen(
                url = PdfRoute.decode(entry.arguments?.getString(PdfRoute.ARG_URL)),
                title = PdfRoute.decode(entry.arguments?.getString(PdfRoute.ARG_TITLE)),
                onBack = { navController.popBackStack() },
            )
        }
    }
}

/** The PDF route carries a full URL as a path argument, so both values are URL-encoded. */
private object PdfRoute {
    const val ARG_URL = "url"
    const val ARG_TITLE = "title"
    const val PATTERN = "pdf/{$ARG_URL}/{$ARG_TITLE}"

    fun build(url: String, title: String): String =
        "pdf/${encode(url)}/${encode(title)}"

    private fun encode(value: String): String =
        URLEncoder.encode(value, StandardCharsets.UTF_8.name())

    fun decode(value: String?): String =
        value?.let {
            runCatching { URLDecoder.decode(it, StandardCharsets.UTF_8.name()) }.getOrDefault(it)
        }.orEmpty()
}
