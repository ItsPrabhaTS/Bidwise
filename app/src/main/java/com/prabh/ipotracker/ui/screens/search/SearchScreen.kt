package com.prabh.ipotracker.ui.screens.search

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.prabh.ipotracker.ui.components.EmptyState
import com.prabh.ipotracker.ui.components.IpoCard
import com.prabh.ipotracker.ui.components.IpoListSkeleton
import com.prabh.ipotracker.ui.components.SectionHeader
import com.prabh.ipotracker.ui.components.SurfaceCard
import com.prabh.ipotracker.ui.theme.Sizes
import com.prabh.ipotracker.ui.theme.Spacing
import org.koin.androidx.compose.koinViewModel

/** Instant search over the local database. */
@Composable
fun SearchScreen(
    onIpoClick: (String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SearchViewModel = koinViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current

    // Opening a search screen should put the cursor in the field, not make the user tap.
    LaunchedEffect(Unit) { runCatching { focusRequester.requestFocus() } }

    Column(
        modifier
            .fillMaxSize()
            .windowInsetsPadding(androidx.compose.foundation.layout.WindowInsets.statusBars),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.sm, vertical = Spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
            }

            OutlinedTextField(
                value = state.query,
                onValueChange = viewModel::setQuery,
                modifier = Modifier
                    .weight(1f)
                    .focusRequester(focusRequester),
                placeholder = { Text("Company or symbol") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = {
                    if (state.query.isNotEmpty()) {
                        IconButton(onClick = { viewModel.setQuery("") }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                        }
                    }
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(
                    onSearch = {
                        viewModel.commitSearch()
                        keyboard?.hide()
                    },
                ),
            )
        }

        when {
            state.query.isBlank() -> RecentSearches(
                recent = state.recentSearches,
                onSelect = viewModel::setQuery,
                onRemove = viewModel::removeRecent,
                onClearAll = viewModel::clearRecent,
            )

            // Between a keystroke and the debounced filter catching up there are no results yet -
            // showing "No matches" for that instant reads as a wrong answer.
            state.results.isEmpty() && state.isSearching -> IpoListSkeleton(
                count = 3,
                modifier = Modifier.padding(
                    horizontal = Spacing.screenHorizontal,
                    vertical = Spacing.sm,
                ),
            )

            state.results.isEmpty() -> EmptyState(
                title = "No matches",
                message = "Nothing cached matches \"${state.query.trim()}\". Try a shorter " +
                    "query, or pull to refresh the IPO list first.",
            )

            else -> LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = Spacing.screenHorizontal,
                    end = Spacing.screenHorizontal,
                    top = Spacing.sm,
                    bottom = Spacing.bottomBarClearance,
                ),
                verticalArrangement = Arrangement.spacedBy(Spacing.md),
            ) {
                items(state.results, key = { it.symbol }) { ipo ->
                    IpoCard(
                        ipo = ipo,
                        isWatched = ipo.symbol in state.watchedSymbols,
                        onClick = {
                            viewModel.commitSearch()
                            onIpoClick(ipo.symbol)
                        },
                        onToggleWatch = { viewModel.toggleWatch(ipo.symbol) },
                        // Keeps result cards from stretching across a tablet.
                        modifier = Modifier.widthIn(max = Sizes.maxContentWidth),
                    )
                }
            }
        }
    }
}

@Composable
private fun RecentSearches(
    recent: List<String>,
    onSelect: (String) -> Unit,
    onRemove: (String) -> Unit,
    onClearAll: () -> Unit,
) {
    if (recent.isEmpty()) {
        EmptyState(
            icon = Icons.Rounded.Search,
            title = "Search IPOs",
            message = "Start typing a company name or exchange symbol. Search runs against " +
                "your local cache, so it works offline too.",
        )
        return
    }

    Column(Modifier.padding(horizontal = Spacing.screenHorizontal)) {
        SectionHeader(
            title = "Recent searches",
            trailing = {
                TextButton(onClick = onClearAll) {
                    Text("Clear all", style = MaterialTheme.typography.labelMedium)
                }
            },
        )

        recent.forEach { query ->
            SurfaceCard(
                onClick = { onSelect(query) },
                modifier = Modifier.padding(bottom = Spacing.sm),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = Spacing.lg, vertical = Spacing.sm),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Spacing.md),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.History,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(Sizes.iconMd),
                    )
                    Text(
                        text = query,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    IconButton(onClick = { onRemove(query) }) {
                        Icon(
                            Icons.Rounded.Close,
                            contentDescription = "Remove \"$query\" from recent searches",
                            modifier = Modifier.size(Sizes.iconMd),
                        )
                    }
                }
            }
        }
    }
}
