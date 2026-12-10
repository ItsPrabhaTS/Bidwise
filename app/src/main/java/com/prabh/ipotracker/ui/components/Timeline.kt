package com.prabh.ipotracker.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.prabh.ipotracker.core.util.DateStyle
import com.prabh.ipotracker.core.util.DateUtils
import com.prabh.ipotracker.domain.model.TimelineEvent
import com.prabh.ipotracker.ui.theme.AppTheme
import com.prabh.ipotracker.ui.theme.NumericTextStyles
import com.prabh.ipotracker.ui.theme.Spacing

/** Vertical IPO timeline. */
@Composable
fun IpoTimelineView(
    events: List<TimelineEvent>,
    modifier: Modifier = Modifier,
) {
    val semantic = AppTheme.semantic
    val scheme = MaterialTheme.colorScheme

    Column(modifier.fillMaxWidth()) {
        events.forEachIndexed { index, event ->
            val isLast = index == events.lastIndex
            val nodeColor = when {
                event.isComplete -> semantic.gain
                event.date == null -> scheme.onSurfaceVariant.copy(alpha = 0.4f)
                else -> scheme.primary
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics {
                        contentDescription = buildString {
                            append(event.stage.label)
                            append(", ")
                            append(DateUtils.format(event.date, DateStyle.FULL))
                            if (event.isEstimated && event.date != null) append(", expected")
                            if (event.isComplete) append(", completed")
                        }
                    },
                horizontalArrangement = Arrangement.spacedBy(Spacing.md),
            ) {
                // --- Rail -------------------------------------------------
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.width(20.dp),
                ) {
                    Canvas(Modifier.size(14.dp)) {
                        val radius = size.minDimension / 2f
                        if (event.isComplete) {
                            drawCircle(nodeColor, radius = radius)
                        } else {
                            drawCircle(
                                color = nodeColor,
                                radius = radius - 1.dp.toPx(),
                                style = Stroke(width = 2.dp.toPx()),
                            )
                        }
                    }

                    if (!isLast) {
                        Canvas(
                            Modifier
                                .width(2.dp)
                                .height(44.dp),
                        ) {
                            drawLine(
                                color = if (event.isComplete) semantic.gain
                                else semantic.hairline,
                                start = Offset(size.width / 2f, 0f),
                                end = Offset(size.width / 2f, size.height),
                                strokeWidth = size.width,
                                // Dashed ahead of the present: the schedule is not fact yet.
                                pathEffect = if (event.isComplete) null
                                else PathEffect.dashPathEffect(floatArrayOf(6f, 8f)),
                            )
                        }
                    }
                }

                // --- Content ----------------------------------------------
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(bottom = if (isLast) 0.dp else Spacing.lg),
                    verticalArrangement = Arrangement.spacedBy(Spacing.xxs),
                ) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top,
                    ) {
                        Text(
                            text = event.stage.label,
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (event.isComplete) scheme.onSurface
                            else scheme.onSurfaceVariant,
                        )
                        Text(
                            text = DateUtils.format(event.date, DateStyle.SHORT),
                            style = NumericTextStyles.small,
                            color = if (event.date == null) scheme.onSurfaceVariant
                            else scheme.onSurface,
                        )
                    }

                    if (event.isEstimated && event.date != null) {
                        Text(
                            text = "Expected · not published by the exchange",
                            style = MaterialTheme.typography.labelSmall,
                            color = scheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        Box(Modifier.height(Spacing.sm))

        Text(
            text = "Expected dates follow SEBI's T+3 listing schedule and skip weekends. " +
                "Exchange holidays are not accounted for.",
            style = MaterialTheme.typography.labelSmall,
            color = scheme.onSurfaceVariant,
        )
    }
}
