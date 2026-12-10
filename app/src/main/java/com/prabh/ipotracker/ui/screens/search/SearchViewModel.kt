package com.prabh.ipotracker.ui.screens.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.prabh.ipotracker.domain.model.Ipo
import com.prabh.ipotracker.domain.model.IpoSorting
import com.prabh.ipotracker.domain.model.SortOption
import com.prabh.ipotracker.domain.repository.IpoRepository
import com.prabh.ipotracker.domain.repository.SearchHistoryRepository
import com.prabh.ipotracker.domain.repository.WatchlistRepository
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SearchUiState(
    val query: String = "",
    val results: List<Ipo> = emptyList(),
    val recentSearches: List<String> = emptyList(),
    val watchedSymbols: Set<String> = emptySet(),
    /** True between a keystroke and the debounced filter catching up. */
    val isSearching: Boolean = false,
)

@OptIn(FlowPreview::class)
class SearchViewModel(
    private val ipoRepository: IpoRepository,
    private val searchHistoryRepository: SearchHistoryRepository,
    private val watchlistRepository: WatchlistRepository,
) : ViewModel() {

    private val query = MutableStateFlow("")

    /** Search state. */
    val uiState: StateFlow<SearchUiState> = combine(
        ipoRepository.observeAll(),
        query,
        query.debounce(SEARCH_DEBOUNCE_MS),
        searchHistoryRepository.observeRecent(),
        watchlistRepository.observeSymbols(),
    ) { ipos, rawQuery, debouncedQuery, recent, watched ->
        val typed = rawQuery.trim()
        val settled = debouncedQuery.trim()

        SearchUiState(
            query = rawQuery,
            results = if (settled.isBlank()) emptyList() else rank(ipos, settled),
            recentSearches = recent,
            watchedSymbols = watched,
            // Lets the UI hold its nerve instead of flashing "No matches" during the gap between
            // typing and filtering.
            isSearching = typed.isNotBlank() && typed != settled,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = SearchUiState(),
    )

    /** Ranks matches by how directly they answer the query. */
    private fun rank(ipos: List<Ipo>, rawQuery: String): List<Ipo> {
        val needle = rawQuery.lowercase()

        // Position of each issue in the app's default ordering, used as the tie-breaker.
        val relevanceOrder = IpoSorting.sort(ipos, SortOption.RELEVANCE)
            .withIndex()
            .associate { (index, ipo) -> ipo.symbol to index }

        return ipos
            .mapNotNull { ipo ->
                val symbol = ipo.symbol.lowercase()
                val name = ipo.companyName.lowercase()

                val score = when {
                    symbol == needle -> 0
                    symbol.startsWith(needle) -> 1
                    name.startsWith(needle) -> 2
                    name.split(WHITESPACE).any { it.startsWith(needle) } -> 3
                    name.contains(needle) -> 4
                    symbol.contains(needle) -> 5
                    else -> return@mapNotNull null
                }
                score to ipo
            }
            .sortedWith(
                compareBy(
                    { (score, _) -> score },
                    { (_, ipo) -> relevanceOrder[ipo.symbol] ?: Int.MAX_VALUE },
                ),
            )
            .map { (_, ipo) -> ipo }
    }

    fun setQuery(value: String) {
        query.value = value
    }

    /** Records the term once the user acts on it, not while they are still typing. */
    fun commitSearch() {
        val current = query.value.trim()
        if (current.isEmpty()) return
        viewModelScope.launch { searchHistoryRepository.record(current) }
    }

    fun removeRecent(value: String) {
        viewModelScope.launch { searchHistoryRepository.remove(value) }
    }

    fun clearRecent() {
        viewModelScope.launch { searchHistoryRepository.clear() }
    }

    fun toggleWatch(symbol: String) {
        viewModelScope.launch { watchlistRepository.toggle(symbol) }
    }

    private companion object {
        const val SEARCH_DEBOUNCE_MS = 120L
        val WHITESPACE = Regex("\\s+")
    }
}
