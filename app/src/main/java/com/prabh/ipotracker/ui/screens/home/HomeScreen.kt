package com.prabh.ipotracker.ui.screens.home

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FactCheck
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.prabh.ipotracker.core.util.DateUtils
import com.prabh.ipotracker.domain.model.IpoTab
import com.prabh.ipotracker.domain.model.SortOption
import com.prabh.ipotracker.ui.components.EmptyState
import com.prabh.ipotracker.ui.components.InlineStatusBanner
import com.prabh.ipotracker.ui.components.IpoCard
import com.prabh.ipotracker.ui.components.IpoListSkeleton
import com.prabh.ipotracker.ui.components.displayMessage
import com.prabh.ipotracker.ui.theme.Sizes
import com.prabh.ipotracker.ui.theme.Spacing
import org.koin.androidx.compose.koinViewModel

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
    var sortMenuOpen by remember { mutableStateOf(false) }
    var filterSheetOpen by remember { mutableStateOf(false) }

    // Automatic refresh while the feed is visible: on opening, on every return to the app, and
    // periodically in between.
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(viewModel, lifecycleOwner) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            viewModel.keepFresh()
        }
    }

    val scrollBehavior = TopAppBarDefaults.enterAlwaysScrollBehavior()

    Column(modifier.fillMaxSize()) {

        TopAppBar(
            title = {
                Column {
                    Text("IPOs", style = MaterialTheme.typography.titleLarge)
                    Text(
                        text = state.lastSync
                            ?.let { "Updated ${DateUtils.relativeTime(it)}" }
                            ?: "Not synced yet",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            actions = {
                IconButton(onClick = onSearchClick) {
                    Icon(Icons.Rounded.Search, contentDescription = "Search IPOs")
                }

                Box {
                    IconButton(onClick = { sortMenuOpen = true }) {
                        Icon(Icons.Rounded.SwapVert, contentDescription = "Sort")
                    }
                    DropdownMenu(
                        expanded = sortMenuOpen,
                        onDismissRequest = { sortMenuOpen = false },
                    ) {
                        SortOption.entries.forEach { option ->
                            DropdownMenuItem(
                                text = { Text(option.label) },
                                onClick = {
                                    viewModel.setSort(option)
                                    sortMenuOpen = false
                                },
                                trailingIcon = {
                                    if (option == state.sortOption) {
                                        Icon(
                                            Icons.Rounded.FilterList,
                                            contentDescription = "Selected",
                                            modifier = Modifier.size(Sizes.iconSm),
                                        )
                                    }
                                },
                            )
                        }
                    }
                }

                // The badge makes an active filter impossible to forget about - a hidden filter
                // that silently shortens the list is a classic source of confusion.
                BadgedBox(
                    badge = {
                        if (state.filter.activeCount > 0) {
                            Badge { Text(state.filter.activeCount.toString()) }
                        }
                    },
                ) {
                    IconButton(onClick = { filterSheetOpen = true }) {
                        Icon(Icons.Rounded.FilterList, contentDescription = "Filters")
                    }
                }

                IconButton(onClick = onAllotmentClick) {
                    Icon(Icons.Rounded.FactCheck, contentDescription = "Check allotment status")
                }

                IconButton(onClick = onSettingsClick) {
                    Icon(Icons.Rounded.Settings, contentDescription = "Settings")
                }
            },
            scrollBehavior = scrollBehavior,
            windowInsets = WindowInsets.statusBars,
        )

        // --- Tabs -----------------------------------------------------------
        val selectedIndex = viewModel.tabs.indexOf(state.selectedTab).coerceAtLeast(0)
        PrimaryScrollableTabRow(
            selectedTabIndex = selectedIndex,
            edgePadding = Spacing.screenHorizontal,
            containerColor = MaterialTheme.colorScheme.background,
        ) {
            viewModel.tabs.forEach { tab ->
                val count = state.tabCounts[tab] ?: 0
                Tab(
                    selected = tab == state.selectedTab,
                    onClick = { viewModel.selectTab(tab) },
                    text = {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = tab.title,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.labelLarge,
                            )
                            if (count > 0) {
                                Text(
                                    text = count.toString(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    },
                )
            }
        }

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
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            start = Spacing.screenHorizontal,
                            end = Spacing.screenHorizontal,
                            top = Spacing.md,
                            bottom = Spacing.bottomBarClearance,
                        ),
                        verticalArrangement = Arrangement.spacedBy(Spacing.md),
                    ) {
                        items(
                            items = state.items,
                            // A stable key keeps scroll position and item animations correct when
                            // the list re-sorts after a refresh.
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
                                    .animateContentSize(),
                            )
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
