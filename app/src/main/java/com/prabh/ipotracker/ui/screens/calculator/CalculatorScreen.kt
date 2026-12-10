package com.prabh.ipotracker.ui.screens.calculator

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.prabh.ipotracker.core.util.Formatters
import com.prabh.ipotracker.ui.components.EmptyState
import com.prabh.ipotracker.ui.components.HairlineDivider
import com.prabh.ipotracker.ui.components.InfoRow
import com.prabh.ipotracker.ui.components.MetricTile
import com.prabh.ipotracker.ui.components.ProviderUnavailableCard
import com.prabh.ipotracker.ui.components.SectionHeader
import com.prabh.ipotracker.ui.components.SurfaceCard
import com.prabh.ipotracker.ui.theme.AppTheme
import com.prabh.ipotracker.ui.theme.NumericTextStyles
import com.prabh.ipotracker.ui.theme.Spacing
import org.koin.androidx.compose.koinViewModel

/** Application sizing calculator. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CalculatorScreen(
    preselectedSymbol: String?,
    modifier: Modifier = Modifier,
    viewModel: CalculatorViewModel = koinViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var pickerOpen by remember { mutableStateOf(false) }

    androidx.compose.runtime.LaunchedEffect(preselectedSymbol) {
        preselectedSymbol?.let(viewModel::selectIpo)
    }

    Column(
        modifier
            .fillMaxSize()
            .windowInsetsPadding(androidx.compose.foundation.layout.WindowInsets.statusBars)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = Spacing.screenHorizontal),
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        Text(
            text = "IPO calculator",
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(vertical = Spacing.md),
        )

        if (state.availableIpos.isEmpty()) {
            EmptyState(
                icon = Icons.Rounded.Calculate,
                title = "No IPOs cached",
                message = "Refresh the IPO list first, then come back to size an application.",
            )
            return@Column
        }

        // --- Issue picker ---
        ExposedDropdownMenuBox(
            expanded = pickerOpen,
            onExpandedChange = { pickerOpen = it },
        ) {
            OutlinedTextField(
                value = state.selected?.companyName ?: "Select an IPO",
                onValueChange = {},
                readOnly = true,
                label = { Text("IPO") },
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = pickerOpen) },
                modifier = Modifier
                    .fillMaxWidth()
                    .menuAnchor(androidx.compose.material3.MenuAnchorType.PrimaryNotEditable),
            )
            ExposedDropdownMenu(
                expanded = pickerOpen,
                onDismissRequest = { pickerOpen = false },
            ) {
                state.availableIpos.forEach { ipo ->
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = ipo.companyName,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                        onClick = {
                            viewModel.selectIpo(ipo.symbol)
                            pickerOpen = false
                        },
                    )
                }
            }
        }

        val selected = state.selected
        if (selected == null) {
            EmptyState(
                title = "Pick an IPO",
                message = "Choose an issue above to work out lots, capital and returns.",
            )
            return@Column
        }

        if (selected.lotSize == null) {
            ProviderUnavailableCard(
                title = "Lot size not published yet",
                reason = "The exchange has not published the bid lot for this issue, so " +
                    "an application cannot be sized. Open the issue and pull to refresh " +
                    "once bidding details are out.",
            )
            return@Column
        }

        // --- Lots stepper ---
        SurfaceCard {
            Column(Modifier.padding(Spacing.lg)) {
                SectionHeader(
                    title = "Lots",
                    subtitle = "${selected.lotSize} shares per lot",
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FilledTonalIconButton(
                        onClick = { viewModel.setLots(state.lots - 1) },
                        enabled = state.lots > 1,
                    ) {
                        Icon(Icons.Rounded.Remove, contentDescription = "One lot fewer")
                    }
                    Text(
                        text = state.lots.toString(),
                        style = NumericTextStyles.hero,
                    )
                    FilledTonalIconButton(onClick = { viewModel.setLots(state.lots + 1) }) {
                        Icon(Icons.Rounded.Add, contentDescription = "One lot more")
                    }
                }

                state.maxRetailLots?.let { max ->
                    TextButton(
                        onClick = { viewModel.setLots(max) },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Fill retail limit ($max lots)")
                    }
                }
            }
        }

        val calculation = state.calculation
        if (calculation != null) {
            SurfaceCard {
                Column(Modifier.padding(Spacing.lg)) {
                    SectionHeader(title = "Application")

                    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.lg)) {
                        MetricTile(
                            label = "Shares",
                            value = calculation.totalShares.toString(),
                            modifier = Modifier.weight(1f),
                        )
                        MetricTile(
                            label = "At price",
                            value = Formatters.rupeesPrecise(calculation.pricePerShare),
                            modifier = Modifier.weight(1f),
                        )
                        MetricTile(
                            label = "Amount",
                            value = Formatters.rupees(calculation.investment),
                            modifier = Modifier.weight(1f),
                        )
                    }

                    if (calculation.exceedsRetailLimit) {
                        HairlineDivider(Modifier.padding(vertical = Spacing.md))
                        Text(
                            text = "Above the ₹2,00,000 retail ceiling — this bid must be " +
                                "placed in the non-institutional (NII) category.",
                            style = MaterialTheme.typography.bodySmall,
                            color = AppTheme.semantic.warning,
                        )
                    }
                }
            }

            // --- Projection, only with a real premium ---
            if (calculation.hasProjection) {
                SurfaceCard {
                    Column(Modifier.padding(Spacing.lg)) {
                        SectionHeader(
                            title = "Projected outcome",
                            subtitle = "Based on ${state.gmpSource.orEmpty()} grey market premium",
                        )
                        InfoRow(
                            label = "Expected listing price",
                            value = Formatters.rupeesPrecise(calculation.expectedListingPrice),
                        )
                        InfoRow(
                            label = "Expected proceeds",
                            value = Formatters.rupees(calculation.expectedProceeds),
                        )
                        InfoRow(
                            label = "Estimated profit",
                            value = Formatters.rupees(calculation.estimatedProfit),
                            valueColor = AppTheme.semantic.forDelta(calculation.estimatedProfit),
                        )
                        InfoRow(
                            label = "Return on investment",
                            value = Formatters.percentSigned(calculation.roiPercent),
                            valueColor = AppTheme.semantic.forDelta(calculation.roiPercent),
                        )

                        Text(
                            text = "Grey market prices are unofficial and frequently wrong. " +
                                "This is arithmetic, not a forecast.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = Spacing.sm),
                        )
                    }
                }
            } else {
                ProviderUnavailableCard(
                    title = "No premium available",
                    reason = "Profit and ROI need an expected listing price, which comes " +
                        "from grey market premium. No GMP provider is configured, and the " +
                        "app will not invent one. Capital and allotment figures above are " +
                        "still exact.",
                )
            }

            Column(Modifier.padding(bottom = Spacing.bottomBarClearance)) {
                Text(
                    text = "Allotment is not guaranteed. In an oversubscribed retail " +
                        "category, allotment is by lottery of single lots.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

