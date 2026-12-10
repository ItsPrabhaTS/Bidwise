package com.prabh.ipotracker.ui.screens.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.prabh.ipotracker.core.AppConfig
import com.prabh.ipotracker.core.network.NetworkMonitor
import com.prabh.ipotracker.core.result.AppError
import com.prabh.ipotracker.domain.model.GmpTrend
import com.prabh.ipotracker.domain.model.Ipo
import com.prabh.ipotracker.domain.model.IpoBoard
import com.prabh.ipotracker.domain.model.IpoFilter
import com.prabh.ipotracker.domain.model.IpoSorting
import com.prabh.ipotracker.domain.model.IpoTab
import com.prabh.ipotracker.domain.model.SortOption
import com.prabh.ipotracker.domain.repository.GmpRepository
import com.prabh.ipotracker.domain.repository.IpoRepository
import com.prabh.ipotracker.domain.repository.SettingsRepository
import com.prabh.ipotracker.domain.repository.WatchlistRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant

data class HomeUiState(
    val isInitialLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val isOffline: Boolean = false,
    val selectedTab: IpoTab = IpoTab.ALL,
    val sortOption: SortOption = SortOption.RELEVANCE,
    val filter: IpoFilter = IpoFilter(),
    val items: List<Ipo> = emptyList(),
    val tabCounts: Map<IpoTab, Int> = emptyMap(),
    val watchedSymbols: Set<String> = emptySet(),
    /** Keyed by symbol; only issues with at least one premium on record appear. */
    val gmpTrends: Map<String, GmpTrend> = emptyMap(),
    val lastSync: Instant? = null,
    val error: AppError? = null,
) {
    val isEmpty: Boolean get() = !isInitialLoading && items.isEmpty()
}

/** Home feed. */
class HomeViewModel(
    private val ipoRepository: IpoRepository,
    private val watchlistRepository: WatchlistRepository,
    private val settingsRepository: SettingsRepository,
    private val networkMonitor: NetworkMonitor,
    private val gmpRepository: GmpRepository,
) : ViewModel() {

    private val selectedTab = MutableStateFlow(IpoTab.ALL)
    private val sortOption = MutableStateFlow(SortOption.RELEVANCE)
    private val filter = MutableStateFlow(IpoFilter())
    private val refreshing = MutableStateFlow(false)
    private val error = MutableStateFlow<AppError?>(null)
    private val initialLoading = MutableStateFlow(true)

    val uiState: StateFlow<HomeUiState> = combine(
        combine(
            combine(ipoRepository.observeAll(), gmpRepository.observeAllTrends()) { ipos, trends ->
                ipos to trends
            },
            settingsRepository.settings,
            watchlistRepository.observeSymbols(),
            ipoRepository.observeLastSync(),
            networkMonitor.isOnline,
        ) { (ipos, trends), settings, watched, lastSync, online ->
            // SME issues carry different lot sizes and liquidity; a user who has hidden them should
            // not see them anywhere in the feed.
            val visible = if (settings.showSmeIssues) ipos
            else ipos.filter { it.board != IpoBoard.SME }
            HomeSourceData(visible, trends, watched, lastSync, online)
        },
        selectedTab,
        sortOption,
        filter,
        combine(refreshing, error, initialLoading) { isRefreshing, err, loading ->
            Triple(isRefreshing, err, loading)
        },
    ) { source, tab, sort, activeFilter, status ->
        val (isRefreshing, currentError, isLoading) = status

        val hasGmp = { ipo: Ipo -> ipo.symbol in source.gmpTrends }

        val filtered = source.ipos
            .filter { tab.matches(it, hasGmp = hasGmp(it)) }
            .filter { activeFilter.matches(it) }

        // On the GMP tab "most relevant" means the biggest premium first, the order a grey market
        // table is read in.
        val sorted = if (tab == IpoTab.GMP && sort == SortOption.RELEVANCE) {
            filtered.sortedByDescending { ipo ->
                source.gmpTrends[ipo.symbol]?.latest
                    ?.expectedListingGainPercent(ipo.priceBand.upper ?: ipo.issuePrice)
                    ?: Double.NEGATIVE_INFINITY
            }
        } else {
            IpoSorting.sort(filtered, sort)
        }

        HomeUiState(
            isInitialLoading = isLoading && source.ipos.isEmpty(),
            isRefreshing = isRefreshing,
            isOffline = !source.online,
            selectedTab = tab,
            sortOption = sort,
            filter = activeFilter,
            items = sorted,
            tabCounts = IpoTab.entries.associateWith { candidate ->
                source.ipos.count { candidate.matches(it, hasGmp = hasGmp(it)) }
            },
            watchedSymbols = source.watched,
            gmpTrends = source.gmpTrends,
            lastSync = source.lastSync,
            error = currentError,
        )
    }.stateIn(
        scope = viewModelScope,
        // Keeps the derived list warm across a config change without leaking past it.
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = HomeUiState(),
    )

    private data class HomeSourceData(
        val ipos: List<Ipo>,
        val gmpTrends: Map<String, GmpTrend>,
        val watched: Set<String>,
        val lastSync: Instant?,
        val online: Boolean,
    )

    /** The refresh in flight, so automatic checks never stack up behind one another. */
    private var refreshJob: Job? = null

    /** Pull-to-refresh: forced past the cache windows, with the spinner and any error shown. */
    fun refresh(force: Boolean = true) {
        launchRefresh(force = force, userInitiated = true)
    }

    /**
     * Keeps the feed current for as long as the caller runs it - the screen does, while it is
     * visible.
     */
    suspend fun keepFresh() {
        while (true) {
            launchRefresh(force = false, userInitiated = false).join()
            delay(AppConfig.Sync.FOREGROUND_CHECK_INTERVAL)
        }
    }

    private fun launchRefresh(force: Boolean, userInitiated: Boolean): Job {
        refreshJob?.takeIf { it.isActive && !userInitiated }?.let { return it }

        return viewModelScope.launch {
            if (userInitiated) {
                refreshing.value = true
                error.value = null
            }

            val listError = ipoRepository.refreshAll(force = force).errorOrNull
            if (userInitiated || initialLoading.value || listError == null) error.value = listError

            // After the list, so the GMP feed's entries can be matched to the issues just stored -
            // but even when that refresh failed, since the issues already on the device can still
            // be matched.
            gmpRepository.refreshAll(force = force)

            if (userInitiated) refreshing.value = false
            initialLoading.value = false
        }.also { refreshJob = it }
    }

    fun selectTab(tab: IpoTab) {
        selectedTab.value = tab
    }

    fun setSort(option: SortOption) {
        sortOption.value = option
    }

    fun setQuery(query: String) {
        filter.update { it.copy(query = query) }
    }

    fun applyFilter(newFilter: IpoFilter) {
        filter.value = newFilter.copy(query = filter.value.query)
    }

    fun clearFilters() {
        filter.update { IpoFilter(query = it.query) }
    }

    fun toggleWatch(symbol: String) {
        viewModelScope.launch { watchlistRepository.toggle(symbol) }
    }

    fun dismissError() {
        error.value = null
    }

    val tabs: List<IpoTab> get() = IpoTab.entries
}
