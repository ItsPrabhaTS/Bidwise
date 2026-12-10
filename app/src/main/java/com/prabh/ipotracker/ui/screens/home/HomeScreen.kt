package com.prabh.ipotracker.ui.screens.home

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.FactCheck
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.prabh.ipotracker.core.util.DateUtils
import com.prabh.ipotracker.domain.model.IpoTab
import com.prabh.ipotracker.domain.model.SortOption
import com.prabh.ipotracker.ui.components.EmptyState
import com.prabh.ipotracker.ui.components.FilterPill
import com.prabh.ipotracker.ui.components.InlineStatusBanner
import com.prabh.ipotracker.ui.components.IpoCard
import com.prabh.ipotracker.ui.components.IpoListSkeleton
import com.prabh.ipotracker.ui.components.displayMessage
import com.prabh.ipotracker.ui.components.pressScale
import com.prabh.ipotracker.ui.theme.AppTheme
import com.prabh.ipotracker.ui.theme.Elevations
import com.prabh.ipotracker.ui.theme.Radii
import com.prabh.ipotracker.ui.theme.Sizes
import com.prabh.ipotracker.ui.theme.Spacing
import org.koin.androidx.compose.koinViewModel

/** Height of the search pill that straddles the hero's bottom edge. */
private val SearchPillHeight = 52.dp

/** The list's entrance: a short fade with a slight rise. */
private const val ENTRANCE_MS = 450

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    onIpoClick: (String) -> Unit,
    onSearchClick: () -> Unit,
    onAllotmentClick: () -> Unit,
    onSettingsClick: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: HomeViewModel = koinViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()
    var filterSheetOpen by remember { mutableStateOf(false) }

    // Automatic refresh while the feed is visible: on opening, on every return to the app, and
    // periodically in between.
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(viewModel, lifecycleOwner) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            viewModel.keepFresh()
        }
    }

    // The hero sits under the status bar, so its icons follow the hero's colour, not the theme's.
    StatusBarIconsOver(heroIsDark = AppTheme.semantic.onHero.luminance() > 0.5f)

    Column(modifier.fillMaxSize()) {

        val openCount = state.tabCounts[IpoTab.OPEN] ?: 0
        HomeHeader(
            subtitle = listOfNotNull(
                openCount.takeIf { it > 0 }?.let { "$it open now" },
                state.lastSync?.let { "Updated ${DateUtils.relativeTime(it)}" } ?: "Not synced yet",
            ).joinToString(" · "),
            sortOption = state.sortOption,
            activeFilters = state.filter.activeCount,
            onSearchClick = onSearchClick,
            onSortSelected = { viewModel.setSort(it) },
            onFilterClick = { filterSheetOpen = true },
            onAllotmentClick = onAllotmentClick,
            onSettingsClick = onSettingsClick,
        )

        TabPills(
            tabs = viewModel.tabs,
            selected = state.selectedTab,
            counts = state.tabCounts,
            onSelect = { viewModel.selectTab(it) },
        )

        InlineStatusBanner(
            visible = state.isOffline || state.error != null,
            message = state.error?.displayMessage()
                ?: "You're offline. Showing the last saved data.",
            isError = state.error != null && !state.isOffline,
            onRetry = if (state.error?.isRetryable == true) {
                { viewModel.refresh() }
            } else {
                null
            },
        )

        // --- List -----------------------------------------------------------
        PullToRefreshBox(
            isRefreshing = state.isRefreshing,
            onRefresh = { viewModel.refresh() },
            modifier = Modifier.fillMaxSize(),
        ) {
            when {
                state.isInitialLoading -> {
                    IpoListSkeleton(
                        modifier = Modifier.padding(
                            horizontal = Spacing.screenHorizontal,
                            vertical = Spacing.md,
                        ),
                    )
                }

                state.isEmpty -> {
                    EmptyState(
                        modifier = Modifier.fillMaxSize(),
                        title = emptyTitleFor(state.selectedTab),
                        message = emptyMessageFor(state.selectedTab, state.filter.isActive),
                        actionLabel = if (state.filter.isActive) "Clear filters" else "Refresh",
                        onAction = {
                            if (state.filter.isActive) viewModel.clearFilters()
                            else viewModel.refresh()
                        },
                    )
                }

                else -> {
                    // Runs once each time the list replaces the skeleton or an empty state.
                    val entrance = remember { MutableTransitionState(false) }.apply { targetState = true }
                    // Qualified so the enclosing Column's ColumnScope overload isn't picked.
                    androidx.compose.animation.AnimatedVisibility(
                        visibleState = entrance,
                        enter = fadeIn(tween(ENTRANCE_MS)) +
                            slideInVertically(tween(ENTRANCE_MS)) { it / 6 },
                    ) {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(
                                start = Spacing.screenHorizontal,
                                end = Spacing.screenHorizontal,
                                top = Spacing.sm,
                                bottom = Spacing.bottomBarClearance,
                            ),
                            verticalArrangement = Arrangement.spacedBy(Spacing.md),
                        ) {
                            items(
                                items = state.items,
                                // A stable key keeps scroll position and item animations correct
                                // when the list re-sorts after a refresh.
                                key = { it.symbol },
                            ) { ipo ->
                                IpoCard(
                                    ipo = ipo,
                                    gmp = state.gmpTrends[ipo.symbol],
                                    isWatched = ipo.symbol in state.watchedSymbols,
                                    onClick = { onIpoClick(ipo.symbol) },
                                    onToggleWatch = { viewModel.toggleWatch(ipo.symbol) },
                                    modifier = Modifier
                                        .widthIn(max = Sizes.maxContentWidth)
                                        .animateItem(),
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (filterSheetOpen) {
        FilterSheet(
            current = state.filter,
            onDismiss = { filterSheetOpen = false },
            onApply = {
                viewModel.applyFilter(it)
                filterSheetOpen = false
            },
            onClear = {
                viewModel.clearFilters()
                filterSheetOpen = false
            },
        )
    }
}

/** Gradient hero with the search pill straddling its curved bottom edge. */
@Composable
private fun HomeHeader(
    subtitle: String,
    sortOption: SortOption,
    activeFilters: Int,
    onSearchClick: () -> Unit,
    onSortSelected: (SortOption) -> Unit,
    onFilterClick: () -> Unit,
    onAllotmentClick: () -> Unit,
    onSettingsClick: () -> Unit,
) {
    Box(Modifier.fillMaxWidth()) {
        HeroBanner(
            title = "IPOs",
            subtitle = subtitle,
            onAllotmentClick = onAllotmentClick,
            onSettingsClick = onSettingsClick,
            overlap = SearchPillHeight / 2,
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = SearchPillHeight / 2),
        )
        SearchPill(
            sortOption = sortOption,
            activeFilters = activeFilters,
            onSearchClick = onSearchClick,
            onSortSelected = onSortSelected,
            onFilterClick = onFilterClick,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = Spacing.xl)
                .widthIn(max = Sizes.maxContentWidth)
                .fillMaxWidth()
                .height(SearchPillHeight),
        )
    }
}

@Composable
private fun HeroBanner(
    title: String,
    subtitle: String,
    onAllotmentClick: () -> Unit,
    onSettingsClick: () -> Unit,
    overlap: Dp,
    modifier: Modifier = Modifier,
) {
    val semantic = AppTheme.semantic
    val onHero = semantic.onHero
    val shape = RoundedCornerShape(bottomStart = Radii.hero, bottomEnd = Radii.hero)
    val brush = Brush.linearGradient(listOf(semantic.heroStart, semantic.heroMid, semantic.heroEnd))

    Box(
        modifier = modifier
            .clip(shape)
            .background(brush)
            .drawBehind {
                // Two soft discs give the banner depth without competing with its text.
                drawCircle(
                    color = onHero.copy(alpha = 0.08f),
                    radius = size.height * 0.75f,
                    center = Offset(size.width * 0.95f, size.height * 0.05f),
                )
                drawCircle(
                    color = onHero.copy(alpha = 0.06f),
                    radius = size.height * 0.45f,
                    center = Offset(size.width * 0.10f, size.height * 1.05f),
                )
            }
            .statusBarsPadding()
            .padding(
                start = Spacing.xl,
                end = Spacing.lg,
                top = Spacing.md,
                bottom = Spacing.lg + overlap,
            ),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                    color = onHero,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = onHero.copy(alpha = 0.82f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            HeroIconButton(Icons.Rounded.FactCheck, "Check allotment status", onAllotmentClick)
            Spacer(Modifier.width(Spacing.sm))
            HeroIconButton(Icons.Rounded.Settings, "Settings", onSettingsClick)
        }
    }
}

/** A round, translucent button that sits on the hero gradient. */
@Composable
private fun HeroIconButton(icon: ImageVector, description: String, onClick: () -> Unit) {
    val onHero = AppTheme.semantic.onHero
    val source = remember { MutableInteractionSource() }
    IconButton(
        onClick = onClick,
        modifier = Modifier.pressScale(source),
        colors = IconButtonDefaults.iconButtonColors(
            containerColor = onHero.copy(alpha = 0.16f),
            contentColor = onHero,
        ),
        interactionSource = source,
    ) {
        Icon(icon, contentDescription = description)
    }
}

/** Opens search; also carries the sort menu and the filter sheet trigger. */
@Composable
private fun SearchPill(
    sortOption: SortOption,
    activeFilters: Int,
    onSearchClick: () -> Unit,
    onSortSelected: (SortOption) -> Unit,
    onFilterClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(Radii.pill)
    val searchSource = remember { MutableInteractionSource() }
    var sortMenuOpen by remember { mutableStateOf(false) }

    Row(
        modifier = modifier
            .pressScale(searchSource)
            .shadow(
                elevation = Elevations.pill,
                shape = shape,
                ambientColor = scheme.primary.copy(alpha = 0.14f),
                spotColor = scheme.primary.copy(alpha = 0.24f),
            )
            .background(scheme.surface),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .clickable(
                    interactionSource = searchSource,
                    indication = ripple(),
                    role = Role.Button,
                    onClick = onSearchClick,
                )
                .padding(start = Spacing.lg, end = Spacing.sm),
            horizontalArrangement = Arrangement.spacedBy(Spacing.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Rounded.Search,
                contentDescription = null,
                tint = scheme.primary,
                modifier = Modifier.size(Sizes.iconLg),
            )
            Text(
                text = "Search company or symbol",
                style = MaterialTheme.typography.bodyLarge,
                color = scheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Box(
            Modifier
                .width(Sizes.hairline)
                .height(24.dp)
                .background(scheme.outlineVariant),
        )

        Box {
            IconButton(onClick = { sortMenuOpen = true }) {
                Icon(
                    Icons.Rounded.SwapVert,
                    contentDescription = "Sort",
                    tint = scheme.onSurfaceVariant,
                )
            }
            DropdownMenu(
                expanded = sortMenuOpen,
                onDismissRequest = { sortMenuOpen = false },
            ) {
                SortOption.entries.forEach { option ->
                    DropdownMenuItem(
                        text = { Text(option.label) },
                        onClick = {
                            onSortSelected(option)
                            sortMenuOpen = false
                        },
                        trailingIcon = {
                            if (option == sortOption) {
                                Icon(
                                    Icons.Rounded.Check,
                                    contentDescription = "Selected",
                                    modifier = Modifier.size(Sizes.iconSm),
                                )
                            }
                        },
                    )
                }
            }
        }

        // The badge makes an active filter impossible to forget about - a hidden filter that
        // silently shortens the list is a classic source of confusion.
        BadgedBox(
            modifier = Modifier.padding(end = Spacing.xs),
            badge = {
                if (activeFilters > 0) {
                    Badge { Text(activeFilters.toString()) }
                }
            },
        ) {
            IconButton(onClick = onFilterClick) {
                Icon(
                    Icons.Rounded.Tune,
                    contentDescription = "Filters",
                    tint = scheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun TabPills(
    tabs: List<IpoTab>,
    selected: IpoTab,
    counts: Map<IpoTab, Int>,
    onSelect: (IpoTab) -> Unit,
) {
    LazyRow(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = Spacing.lg, bottom = Spacing.sm),
        contentPadding = PaddingValues(horizontal = Spacing.screenHorizontal),
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        items(tabs, key = { it.name }) { tab ->
            FilterPill(
                label = tab.title,
                selected = tab == selected,
                onClick = { onSelect(tab) },
                count = counts[tab]?.takeIf { it > 0 },
            )
        }
    }
}

/**
 * Status-bar icons that read against the hero while it is on screen, back to the theme's on the
 * way out.
 */
@Composable
private fun StatusBarIconsOver(heroIsDark: Boolean) {
    val view = LocalView.current
    if (view.isInEditMode) return
    val window = remember(view) { view.context.findActivity()?.window } ?: return
    val controller = remember(window, view) { WindowCompat.getInsetsController(window, view) }
    val themeIsLight = MaterialTheme.colorScheme.background.luminance() > 0.5f

    // A SideEffect, not a one-off: the activity re-applies its theme-wide style in its own
    // SideEffect, and a child's runs after the parent's.
    SideEffect { controller.isAppearanceLightStatusBars = !heroIsDark }
    DisposableEffect(controller, themeIsLight) {
        onDispose { controller.isAppearanceLightStatusBars = themeIsLight }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

private fun emptyTitleFor(tab: IpoTab): String = when (tab) {
    IpoTab.OPEN -> "No IPOs open right now"
    IpoTab.UPCOMING -> "Nothing upcoming yet"
    IpoTab.CLOSING_TODAY -> "Nothing closes today"
    IpoTab.LISTING_TODAY -> "Nothing lists today"
    IpoTab.ALLOTMENT -> "No allotments in progress"
    IpoTab.SME -> "No SME issues"
    IpoTab.MAINBOARD -> "No mainboard issues"
    IpoTab.LISTED -> "No listed issues cached"
    IpoTab.ALL -> "No IPOs yet"
    IpoTab.GMP -> "No grey market premiums"
}

private fun emptyMessageFor(tab: IpoTab, filtersActive: Boolean): String = when {
    filtersActive -> "No issues match your filters. Try widening or clearing them."
    tab == IpoTab.ALL -> "Pull down to fetch the latest issues from the exchange."
    tab == IpoTab.GMP -> "Premiums are quoted for only a handful of issues, usually " +
        "mainboard ones that are open or about to open. Pull down to refresh."
    else -> "Check back later, or switch to the All tab to see everything cached."
}
