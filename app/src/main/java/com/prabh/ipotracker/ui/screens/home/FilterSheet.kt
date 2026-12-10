package com.prabh.ipotracker.ui.screens.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import com.prabh.ipotracker.domain.model.IpoBoard
import com.prabh.ipotracker.domain.model.IpoFilter
import com.prabh.ipotracker.domain.model.IpoStatus
import com.prabh.ipotracker.ui.components.SectionHeader
import com.prabh.ipotracker.ui.theme.Spacing

/** Filter sheet. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun FilterSheet(
    current: IpoFilter,
    onDismiss: () -> Unit,
    onApply: (IpoFilter) -> Unit,
    onClear: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var draft by remember { mutableStateOf(current) }
    var minSubscriptionText by remember {
        mutableStateOf(current.minSubscription?.toString().orEmpty())
    }

    // Price filtering runs on a slider in whole rupees; the band tops out well below this for
    // essentially every Indian issue.
    val priceCeiling = 5_000f
    var priceRange by remember {
        mutableStateOf(
            (current.minPrice?.toFloat() ?: 0f)..(current.maxPrice?.toFloat() ?: priceCeiling),
        )
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Spacing.xl)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(Spacing.lg),
        ) {
            Text("Filters", style = MaterialTheme.typography.headlineSmall)

            // --- Board ---
            Column {
                SectionHeader(title = "Segment")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    listOf(IpoBoard.MAINBOARD, IpoBoard.SME).forEach { board ->
                        val selected = board in draft.boards
                        FilterChip(
                            selected = selected,
                            onClick = {
                                draft = draft.copy(
                                    boards = if (selected) draft.boards - board
                                    else draft.boards + board,
                                )
                            },
                            label = { Text(board.label) },
                            colors = FilterChipDefaults.filterChipColors(),
                        )
                    }
                }
            }

            // --- Status ---
            Column {
                SectionHeader(title = "Status")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    listOf(
                        IpoStatus.UPCOMING,
                        IpoStatus.OPEN,
                        IpoStatus.CLOSING_TODAY,
                        IpoStatus.ALLOTMENT,
                        IpoStatus.LISTED,
                    ).forEach { status ->
                        val selected = status in draft.statuses
                        FilterChip(
                            selected = selected,
                            onClick = {
                                draft = draft.copy(
                                    statuses = if (selected) draft.statuses - status
                                    else draft.statuses + status,
                                )
                            },
                            label = { Text(status.label) },
                        )
                    }
                }
            }

            // --- Price band ---
            Column {
                SectionHeader(
                    title = "Price band",
                    subtitle = "₹${priceRange.start.toInt()} – ₹${priceRange.endInclusive.toInt()}",
                )
                RangeSlider(
                    value = priceRange,
                    onValueChange = { priceRange = it },
                    valueRange = 0f..priceCeiling,
                    steps = 49,
                )
            }

            // --- Subscription ---
            Column {
                SectionHeader(title = "Minimum subscription")
                OutlinedTextField(
                    value = minSubscriptionText,
                    onValueChange = { minSubscriptionText = it },
                    label = { Text("Times subscribed") },
                    placeholder = { Text("e.g. 2") },
                    supportingText = { Text("Leave blank for no minimum") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = Spacing.md),
                horizontalArrangement = Arrangement.spacedBy(Spacing.md),
            ) {
                TextButton(onClick = onClear, modifier = Modifier.weight(1f)) {
                    Text("Clear all")
                }
                Button(
                    onClick = {
                        onApply(
                            draft.copy(
                                minPrice = priceRange.start.toDouble()
                                    .takeIf { it > 0.0 },
                                maxPrice = priceRange.endInclusive.toDouble()
                                    .takeIf { it < priceCeiling },
                                minSubscription = minSubscriptionText.trim()
                                    .toDoubleOrNull(),
                            ),
                        )
                    },
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Apply")
                }
            }
        }
    }
}
