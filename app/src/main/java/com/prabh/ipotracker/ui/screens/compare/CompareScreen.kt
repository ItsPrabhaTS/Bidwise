package com.prabh.ipotracker.ui.screens.compare

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CompareArrows
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.prabh.ipotracker.core.util.DateUtils
import com.prabh.ipotracker.core.util.Formatters
import com.prabh.ipotracker.domain.model.Ipo
import com.prabh.ipotracker.domain.repository.GmpRepository
import com.prabh.ipotracker.domain.repository.IpoRepository
import com.prabh.ipotracker.ui.components.EmptyState
import com.prabh.ipotracker.ui.components.HairlineDivider
import com.prabh.ipotracker.ui.components.SectionHeader
import com.prabh.ipotracker.ui.components.SurfaceCard
import com.prabh.ipotracker.ui.theme.AppTheme
import com.prabh.ipotracker.ui.theme.NumericTextStyles
import com.prabh.ipotracker.ui.theme.Spacing
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import org.koin.androidx.compose.koinViewModel

data class CompareUiState(
    val candidates: List<Ipo> = emptyList(),
    val selected: List<Ipo> = emptyList(),
    val gmpBySymbol: Map<String, Double?> = emptyMap(),
    val isGmpConfigured: Boolean = false,
)

class CompareViewModel(
    private val ipoRepository: IpoRepository,
    private val gmpRepository: GmpRepository,
) : ViewModel() {

    private val selectedSymbols = MutableStateFlow<Set<String>>(emptySet())

    val uiState: StateFlow<CompareUiState> = combine(
        ipoRepository.observeAll(),
        selectedSymbols,
    ) { ipos, selected ->
        CompareUiState(
            candidates = ipos.sortedBy { it.companyName },
            selected = ipos.filter { it.symbol in selected },
            isGmpConfigured = gmpRepository.isProviderConfigured,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = CompareUiState(),
    )

    /** Three columns is what fits legibly on a phone before horizontal scroll gets silly. */
    fun toggle(symbol: String) {
        selectedSymbols.value = selectedSymbols.value.let { current ->
            when {
                symbol in current -> current - symbol
                current.size >= MAX_COMPARISON -> current
                else -> current + symbol
            }
        }
    }

    fun clear() {
        selectedSymbols.value = emptySet()
    }

    companion object {
        const val MAX_COMPARISON = 3
    }
}

/** One attribute row of the comparison matrix. */
private data class CompareRow(val label: String, val value: (Ipo) -> String)

/** Side-by-side comparison. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CompareScreen(
    modifier: Modifier = Modifier,
    viewModel: CompareViewModel = koinViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    Column(
        modifier
            .fillMaxSize()
            .windowInsetsPadding(androidx.compose.foundation.layout.WindowInsets.statusBars)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = Spacing.screenHorizontal),
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        Text(
            text = "Compare IPOs",
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(vertical = Spacing.md),
        )

        if (state.candidates.isEmpty()) {
            EmptyState(
                icon = Icons.Rounded.CompareArrows,
                title = "No IPOs cached",
                message = "Refresh the IPO list first, then pick up to " +
                    "${CompareViewModel.MAX_COMPARISON} issues to compare.",
            )
            return@Column
        }

        SurfaceCard {
            Column(Modifier.padding(Spacing.lg)) {
                SectionHeader(
                    title = "Pick issues",
                    subtitle = "${state.selected.size} of ${CompareViewModel.MAX_COMPARISON} selected",
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                    verticalArrangement = Arrangement.spacedBy(Spacing.xs),
                ) {
                    state.candidates.take(40).forEach { ipo ->
                        val selected = state.selected.any { it.symbol == ipo.symbol }
                        FilterChip(
                            selected = selected,
                            // Disabling unselected chips once full explains the cap far better than
                            // silently ignoring the tap.
                            enabled = selected ||
                                state.selected.size < CompareViewModel.MAX_COMPARISON,
                            onClick = { viewModel.toggle(ipo.symbol) },
                            label = {
                                Text(
                                    text = ipo.symbol,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                        )
                    }
                }
            }
        }

        if (state.selected.isEmpty()) {
            EmptyState(
                title = "Nothing selected",
                message = "Choose two or three issues above to line them up side by side.",
            )
            return@Column
        }

        ComparisonMatrix(
            ipos = state.selected,
            isGmpConfigured = state.isGmpConfigured,
            modifier = Modifier.padding(bottom = Spacing.bottomBarClearance),
        )
    }
}

@Composable
private fun ComparisonMatrix(
    ipos: List<Ipo>,
    isGmpConfigured: Boolean,
    modifier: Modifier = Modifier,
) {
    val semantic = AppTheme.semantic
    val labelWidth = 132.dp
    val columnWidth = 150.dp

    val rows = listOf(
        CompareRow("Segment") { it.board.label },
        CompareRow("Status") { it.status.label },
        CompareRow("Price band") { Formatters.priceBand(it.priceBand.min, it.priceBand.max) },
        CompareRow("Face value") { ipo -> Formatters.rupeesPrecise(ipo.faceValue) },
        CompareRow("Lot size") { it.lotSize?.toString() ?: "—" },
        CompareRow("Min. amount") { ipo -> Formatters.rupees(ipo.minimumInvestment) },
        CompareRow("Issue size") { ipo -> Formatters.shares(ipo.issueSizeShares) },
        CompareRow("Subscription") { Formatters.times(it.overallSubscription) },
        CompareRow("Opens") { DateUtils.format(it.openDate) },
        CompareRow("Closes") { DateUtils.format(it.closeDate) },
        CompareRow("Lists") { DateUtils.format(it.listingDate) },
        CompareRow("Registrar") { it.registrarName ?: "—" },
    )

    SurfaceCard(modifier = modifier.fillMaxWidth()) {
        Row(Modifier.padding(Spacing.lg)) {

            // Fixed label column.
            Column(Modifier.width(labelWidth)) {
                Text(
                    text = "",
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.padding(bottom = Spacing.md),
                )
                rows.forEach { row ->
                    Text(
                        text = row.label,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = Spacing.sm),
                        maxLines = 1,
                    )
                }
                if (!isGmpConfigured) {
                    HairlineDivider(Modifier.padding(vertical = Spacing.sm))
                    Text(
                        text = "GMP",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = Spacing.sm),
                    )
                }
            }

            // Scrolling value columns.
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(Spacing.lg),
            ) {
                ipos.forEach { ipo ->
                    Column(Modifier.width(columnWidth)) {
                        Text(
                            text = ipo.companyName,
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(bottom = Spacing.md),
                        )
                        rows.forEach { row ->
                            Text(
                                text = row.value(ipo),
                                style = NumericTextStyles.small,
                                color = if (row.label == "Subscription") {
                                    semantic.forSubscription(ipo.overallSubscription)
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(vertical = Spacing.sm),
                            )
                        }
                        if (!isGmpConfigured) {
                            HairlineDivider(Modifier.padding(vertical = Spacing.sm))
                            Text(
                                text = "Not configured",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = Spacing.sm),
                            )
                        }
                    }
                }
            }
        }
    }
}
