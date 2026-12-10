package com.prabh.ipotracker.ui.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Calculate
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.CompareArrows
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CompareArrows
import androidx.compose.material.icons.rounded.Home
import androidx.compose.ui.graphics.vector.ImageVector

/** Every route in the app. */
object Routes {
    const val HOME = "home"
    const val CALENDAR = "calendar"
    const val WATCHLIST = "watchlist"
    const val COMPARE = "compare"
    const val CALCULATOR = "calculator"
    const val SEARCH = "search"
    const val SETTINGS = "settings"

    const val DETAIL_ARG_SYMBOL = "symbol"
    const val DETAIL = "detail/{$DETAIL_ARG_SYMBOL}"
    fun detail(symbol: String) = "detail/$symbol"

    const val CALCULATOR_ARG_SYMBOL = "symbol"
    const val CALCULATOR_WITH_SYMBOL = "calculator?symbol={$CALCULATOR_ARG_SYMBOL}"
    fun calculator(symbol: String? = null) =
        if (symbol.isNullOrBlank()) CALCULATOR else "calculator?symbol=$symbol"

    // Not a top-level tab, so one optional-argument route covers both entry points.
    const val ALLOTMENT_ARG_SYMBOL = "symbol"
    const val ALLOTMENT = "allotment?symbol={$ALLOTMENT_ARG_SYMBOL}"
    fun allotment(symbol: String? = null) =
        if (symbol.isNullOrBlank()) "allotment" else "allotment?symbol=$symbol"
}

/** Top-level destinations. */
enum class TopLevelDestination(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
) {
    HOME(
        route = Routes.HOME,
        label = "IPOs",
        selectedIcon = Icons.Rounded.Home,
        unselectedIcon = Icons.Outlined.Home,
    ),
    CALENDAR(
        route = Routes.CALENDAR,
        label = "Calendar",
        selectedIcon = Icons.Rounded.CalendarMonth,
        unselectedIcon = Icons.Outlined.CalendarMonth,
    ),
    WATCHLIST(
        route = Routes.WATCHLIST,
        label = "Watchlist",
        selectedIcon = Icons.Rounded.Bookmark,
        unselectedIcon = Icons.Outlined.BookmarkBorder,
    ),
    COMPARE(
        route = Routes.COMPARE,
        label = "Compare",
        selectedIcon = Icons.Rounded.CompareArrows,
        unselectedIcon = Icons.Outlined.CompareArrows,
    ),
    CALCULATOR(
        route = Routes.CALCULATOR,
        label = "Calculator",
        selectedIcon = Icons.Rounded.Calculate,
        unselectedIcon = Icons.Outlined.Calculate,
    ),
}
