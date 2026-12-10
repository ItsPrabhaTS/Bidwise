package com.prabh.ipotracker.ui.screens.watchlist

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.prabh.ipotracker.domain.model.GmpTrend
import com.prabh.ipotracker.domain.model.Ipo
import com.prabh.ipotracker.domain.repository.GmpRepository
import com.prabh.ipotracker.domain.repository.IpoRepository
import com.prabh.ipotracker.domain.repository.WatchlistRepository
import com.prabh.ipotracker.ui.components.EmptyState
import com.prabh.ipotracker.ui.components.IpoCard
import com.prabh.ipotracker.ui.theme.Spacing
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.koin.androidx.compose.koinViewModel

data class WatchlistUiState(
    val items: List<Ipo> = emptyList(),
    val gmpTrends: Map<String, GmpTrend> = emptyMap(),
    val isLoading: Boolean = true,
)

class WatchlistViewModel(
    private val ipoRepository: IpoRepository,
    private val watchlistRepository: WatchlistRepository,
    private val gmpRepository: GmpRepository,
) : ViewModel() {

    val uiState: StateFlow<WatchlistUiState> = combine(
        ipoRepository.observeAll(),
        watchlistRepository.observeAll(),
        gmpRepository.observeAllTrends(),
    ) { ipos, watched, trends ->
        val order = watched.withIndex().associate { (index, entry) -> entry.symbol to index }
        WatchlistUiState(
            // Most recently saved first - the order the user added them in is the only ordering
            // they have any expectation about.
            items = ipos
                .filter { it.symbol in order }
                .sortedBy { order[it.symbol] },
            gmpTrends = trends,
            isLoading = false,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = WatchlistUiState(),
    )

    fun remove(symbol: String) {
        viewModelScope.launch { watchlistRepository.remove(symbol) }
    }
}

@Composable
fun WatchlistScreen(
    onIpoClick: (String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: WatchlistViewModel = koinViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    Column(
        modifier
            .fillMaxSize()
            .windowInsetsPadding(androidx.compose.foundation.layout.WindowInsets.statusBars),
    ) {
        Text(
            text = "Watchlist",
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(
                horizontal = Spacing.screenHorizontal,
                vertical = Spacing.md,
            ),
        )

        if (state.items.isEmpty() && !state.isLoading) {
            EmptyState(
                modifier = Modifier.fillMaxSize(),
                icon = Icons.Rounded.BookmarkBorder,
                title = "Nothing saved yet",
                message = "Tap the bookmark on any IPO to follow it. Saved issues get " +
                    "local reminders when they open, close, allot and list — no account " +
                    "needed.",
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = Spacing.screenHorizontal,
                    end = Spacing.screenHorizontal,
                    bottom = Spacing.bottomBarClearance,
                ),
                verticalArrangement = Arrangement.spacedBy(Spacing.md),
            ) {
                items(state.items, key = { it.symbol }) { ipo ->
                    IpoCard(
                        ipo = ipo,
                        gmp = state.gmpTrends[ipo.symbol],
                        isWatched = true,
                        onClick = { onIpoClick(ipo.symbol) },
                        onToggleWatch = { viewModel.remove(ipo.symbol) },
                    )
                }
            }
        }
    }
}
