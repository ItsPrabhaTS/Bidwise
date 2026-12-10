package com.prabh.ipotracker.ui.screens.calendar

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.prabh.ipotracker.core.util.DateStyle
import com.prabh.ipotracker.core.util.DateUtils
import com.prabh.ipotracker.domain.model.TimelineStage
import com.prabh.ipotracker.ui.components.EmptyState
import com.prabh.ipotracker.ui.components.LegendDot
import com.prabh.ipotracker.ui.components.SectionHeader
import com.prabh.ipotracker.ui.components.SurfaceCard
import com.prabh.ipotracker.ui.theme.AppTheme
import com.prabh.ipotracker.ui.theme.NumericTextStyles
import com.prabh.ipotracker.ui.theme.Radii
import com.prabh.ipotracker.ui.theme.Sizes
import com.prabh.ipotracker.ui.theme.Spacing
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.TextStyle as JavaTextStyle
import java.util.Locale
import org.koin.androidx.compose.koinViewModel

/** Month grid of IPO milestones. */
@Composable
fun CalendarScreen(
    onIpoClick: (String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: CalendarViewModel = koinViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val today = DateUtils.today()

    Column(
        modifier
            .fillMaxSize()
            .windowInsetsPadding(androidx.compose.foundation.layout.WindowInsets.statusBars),
    ) {
        // --- Month switcher ---
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.screenHorizontal, vertical = Spacing.md),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = viewModel::previousMonth) {
                Icon(
                    Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                    contentDescription = "Previous month",
                )
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "${state.month.month.getDisplayName(JavaTextStyle.FULL, Locale.ENGLISH)} " +
                        "${state.month.year}",
                    style = MaterialTheme.typography.titleLarge,
                )
                TextButton(onClick = viewModel::jumpToToday) {
                    Text("Today", style = MaterialTheme.typography.labelMedium)
                }
            }

            IconButton(onClick = viewModel::nextMonth) {
                Icon(
                    Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = "Next month",
                )
            }
        }

        // --- Weekday header ---
        Row(Modifier.padding(horizontal = Spacing.screenHorizontal)) {
            // Weeks start Monday: an Indian issue calendar is driven by working days.
            DayOfWeek.entries.forEach { day ->
                Text(
                    text = day.getDisplayName(JavaTextStyle.SHORT, Locale.ENGLISH).take(1),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        // --- Grid ---
        val firstOfMonth = state.month.atDay(1)
        // Monday == 1, so this is how many blank cells precede the 1st.
        val leadingBlanks = firstOfMonth.dayOfWeek.value - 1
        val cells: List<LocalDate?> = buildList {
            repeat(leadingBlanks) { add(null) }
            (1..state.month.lengthOfMonth()).forEach { add(state.month.atDay(it)) }
        }

        LazyVerticalGrid(
            columns = GridCells.Fixed(7),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.screenHorizontal),
            userScrollEnabled = false,
        ) {
            items(cells) { date ->
                if (date == null) {
                    Box(Modifier.aspectRatio(1f))
                } else {
                    DayCell(
                        date = date,
                        isToday = date == today,
                        isSelected = date == state.selectedDate,
                        stages = state.eventsByDate[date].orEmpty().map { it.stage }.distinct(),
                        onClick = { viewModel.selectDate(date) },
                    )
                }
            }
        }

        StageLegend(Modifier.padding(Spacing.screenHorizontal))

        // --- Selected day ---
        val selected = state.selectedDate
        if (selected == null) {
            EmptyState(
                title = "Pick a date",
                message = "Tap any highlighted day to see which IPOs open, close, allot or list.",
            )
        } else if (state.selectedDayEvents.isEmpty()) {
            EmptyState(
                title = "Nothing on ${DateUtils.format(selected, DateStyle.FULL)}",
                message = "No IPO milestones fall on this date.",
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = Spacing.screenHorizontal,
                    end = Spacing.screenHorizontal,
                    bottom = Spacing.bottomBarClearance,
                ),
                verticalArrangement = Arrangement.spacedBy(Spacing.sm),
            ) {
                item {
                    SectionHeader(
                        title = DateUtils.format(selected, DateStyle.FULL),
                        subtitle = "${state.selectedDayEvents.size} event(s)",
                    )
                }
                items(state.selectedDayEvents, key = { "${it.symbol}-${it.stage}" }) { event ->
                    SurfaceCard(onClick = { onIpoClick(event.symbol) }) {
                        Row(
                            modifier = Modifier.padding(Spacing.lg),
                            horizontalArrangement = Arrangement.spacedBy(Spacing.md),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            LegendDot(color = stageColor(event.stage), size = 10.dp)
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = event.companyName,
                                    style = MaterialTheme.typography.bodyLarge,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = if (event.isEstimated) {
                                        "${event.stage.label} · expected"
                                    } else {
                                        event.stage.label
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DayCell(
    date: LocalDate,
    isToday: Boolean,
    isSelected: Boolean,
    stages: List<TimelineStage>,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme

    Box(
        modifier = Modifier
            .aspectRatio(1f)
            .padding(Spacing.xxs)
            .clip(CircleShape)
            .background(
                when {
                    isSelected -> scheme.primary
                    isToday -> scheme.primaryContainer
                    else -> Color.Transparent
                },
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = date.dayOfMonth.toString(),
                style = NumericTextStyles.small,
                fontWeight = if (isToday || isSelected) FontWeight.Bold else FontWeight.Normal,
                color = when {
                    isSelected -> scheme.onPrimary
                    isToday -> scheme.onPrimaryContainer
                    DateUtils.isWeekend(date) -> scheme.onSurfaceVariant
                    else -> scheme.onSurface
                },
            )
            if (stages.isNotEmpty()) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(1.dp),
                    modifier = Modifier.padding(top = 1.dp),
                ) {
                    // Three dots is the most a cell this size can show legibly.
                    stages.take(3).forEach { stage ->
                        Box(
                            Modifier
                                .size(4.dp)
                                .background(
                                    if (isSelected) scheme.onPrimary else stageColor(stage),
                                    CircleShape,
                                ),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StageLegend(modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = Spacing.sm),
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        listOf(
            TimelineStage.OPEN to "Opens",
            TimelineStage.CLOSE to "Closes",
            TimelineStage.ALLOTMENT to "Allotment",
            TimelineStage.LISTING to "Lists",
        ).forEach { (stage, label) ->
            Row(
                horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LegendDot(color = stageColor(stage), size = 6.dp)
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun stageColor(stage: TimelineStage): Color {
    val semantic = AppTheme.semantic
    return when (stage) {
        TimelineStage.OPEN -> semantic.gain
        TimelineStage.CLOSE -> semantic.warning
        TimelineStage.ALLOTMENT -> semantic.info
        TimelineStage.LISTING -> MaterialTheme.colorScheme.primary
        else -> semantic.neutral
    }
}
