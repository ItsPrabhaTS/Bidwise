package com.prabh.ipotracker.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.prabh.ipotracker.ui.theme.AppTheme
import com.prabh.ipotracker.ui.theme.MotionTokens
import com.prabh.ipotracker.ui.theme.NumericTextStyles
import com.prabh.ipotracker.ui.theme.Radii
import com.prabh.ipotracker.ui.theme.Sizes
import com.prabh.ipotracker.ui.theme.Spacing
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** One point of a series. */
data class ChartPoint(val label: String, val value: Double)

/** Charts are drawn directly on Canvas rather than pulled from a library. */

/** Line chart with a soft gradient fill. */
@Composable
fun LineChart(
    points: List<ChartPoint>,
    modifier: Modifier = Modifier,
    lineColor: Color = MaterialTheme.colorScheme.primary,
    height: Dp = Sizes.chartHeight,
    valueFormatter: (Double) -> String = { it.toString() },
    showArea: Boolean = true,
) {
    if (points.isEmpty()) {
        ChartEmptyState(modifier = modifier, height = height)
        return
    }
    if (points.size == 1) {
        SingleValueChart(
            point = points.first(),
            valueFormatter = valueFormatter,
            color = lineColor,
            modifier = modifier,
            height = height,
        )
        return
    }

    val gridColor = AppTheme.semantic.hairline
    var selectedIndex by remember(points) { mutableStateOf<Int?>(null) }

    val progress by animateFloatAsState(
        targetValue = 1f,
        animationSpec = tween(MotionTokens.SLOW_MS),
        label = "line-reveal",
    )

    val values = points.map { it.value }
    val minValue = values.min()
    val maxValue = values.max()
    // A flat series would divide by zero; pad it so the line renders mid-height.
    val range = (maxValue - minValue).takeIf { abs(it) > 1e-6 } ?: 1.0

    Column(modifier) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(height)
                .semantics {
                    contentDescription = buildString {
                        append("Line chart with ${points.size} points. ")
                        append("Starts at ${valueFormatter(values.first())}, ")
                        append("ends at ${valueFormatter(values.last())}. ")
                        append("Low ${valueFormatter(minValue)}, high ${valueFormatter(maxValue)}.")
                    }
                }
                .pointerInput(points) {
                    detectTapGestures { offset ->
                        val step = size.width / (points.size - 1).coerceAtLeast(1)
                        selectedIndex = (offset.x / step)
                            .toInt()
                            .coerceIn(0, points.lastIndex)
                    }
                },
        ) {
            Canvas(Modifier.fillMaxWidth().height(height)) {
                val chartHeight = size.height - VerticalPadding * 2
                val step = size.width / (points.size - 1)

                fun yFor(value: Double): Float =
                    VerticalPadding + (1f - ((value - minValue) / range).toFloat()) * chartHeight

                drawHorizontalGuides(gridColor, chartHeight)

                val visibleCount = max(2, (points.size * progress).toInt())
                    .coerceAtMost(points.size)
                val path = Path()
                val areaPath = Path()

                points.take(visibleCount).forEachIndexed { index, point ->
                    val x = index * step
                    val y = yFor(point.value)
                    if (index == 0) {
                        path.moveTo(x, y)
                        areaPath.moveTo(x, size.height)
                        areaPath.lineTo(x, y)
                    } else {
                        path.lineTo(x, y)
                        areaPath.lineTo(x, y)
                    }
                }

                if (showArea) {
                    areaPath.lineTo((visibleCount - 1) * step, size.height)
                    areaPath.close()
                    drawPath(
                        path = areaPath,
                        brush = Brush.verticalGradient(
                            listOf(lineColor.copy(alpha = 0.22f), lineColor.copy(alpha = 0f)),
                        ),
                    )
                }

                drawPath(
                    path = path,
                    color = lineColor,
                    style = Stroke(width = 2.5.dp.toPx()),
                )

                // Endpoint marker gives the eye somewhere to land on the latest value.
                val lastIndex = visibleCount - 1
                drawCircle(
                    color = lineColor,
                    radius = 4.dp.toPx(),
                    center = Offset(lastIndex * step, yFor(points[lastIndex].value)),
                )

                selectedIndex?.let { index ->
                    val x = index * step
                    drawLine(
                        color = lineColor.copy(alpha = 0.4f),
                        start = Offset(x, 0f),
                        end = Offset(x, size.height),
                        strokeWidth = 1.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f)),
                    )
                    drawCircle(
                        color = lineColor,
                        radius = 6.dp.toPx(),
                        center = Offset(x, yFor(points[index].value)),
                    )
                }
            }
        }

        // Readout below the plot: either the tapped point or the range summary.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = Spacing.sm),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            val selected = selectedIndex?.let { points[it] }
            Text(
                text = selected?.label ?: points.first().label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = selected?.let { valueFormatter(it.value) }
                    ?: "${valueFormatter(minValue)} – ${valueFormatter(maxValue)}",
                style = NumericTextStyles.caption,
                color = if (selected != null) lineColor else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = selected?.let { "" } ?: points.last().label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** Horizontal bars, one per category. */
@Composable
fun HorizontalBarChart(
    points: List<ChartPoint>,
    modifier: Modifier = Modifier,
    barColor: ((Double) -> Color)? = null,
    valueFormatter: (Double) -> String = { it.toString() },
) {
    if (points.isEmpty()) {
        ChartEmptyState(modifier = modifier, height = Sizes.chartHeightCompact)
        return
    }

    val maxValue = points.maxOf { it.value }.takeIf { it > 0.0 } ?: 1.0
    val track = MaterialTheme.colorScheme.surfaceContainerHighest
    // MaterialTheme is a composable-only accessor, so the fallback is resolved here rather than
    // inside a plain (Double) -> Color default argument.
    val fallbackColor = MaterialTheme.colorScheme.primary
    val resolveColor: (Double) -> Color = barColor ?: { fallbackColor }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        points.forEach { point ->
            val color = resolveColor(point.value)
            val fraction by animateFloatAsState(
                targetValue = (point.value / maxValue).toFloat().coerceIn(0f, 1f),
                animationSpec = tween(MotionTokens.SLOW_MS),
                label = "bar-${point.label}",
            )

            Column(
                verticalArrangement = Arrangement.spacedBy(Spacing.xs),
                modifier = Modifier.semantics {
                    contentDescription = "${point.label}: ${valueFormatter(point.value)}"
                },
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = point.label,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    // The exact number is always printed; the bar is a visual aid, not the only way
                    // to read the value.
                    Text(
                        text = valueFormatter(point.value),
                        style = NumericTextStyles.small,
                        color = color,
                    )
                }

                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .background(track, RoundedCornerShape(Radii.pill)),
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth(fraction)
                            .height(8.dp)
                            .background(color, RoundedCornerShape(Radii.pill)),
                    )
                }
            }
        }
    }
}

/** Vertical bars for the price-wise demand curve. */
@Composable
fun DemandBarChart(
    points: List<ChartPoint>,
    modifier: Modifier = Modifier,
    height: Dp = Sizes.chartHeight,
    highlightColor: Color = MaterialTheme.colorScheme.primary,
    valueFormatter: (Double) -> String = { it.toString() },
) {
    if (points.isEmpty()) {
        ChartEmptyState(modifier = modifier, height = height)
        return
    }

    val maxValue = points.maxOf { it.value }.takeIf { it > 0.0 } ?: 1.0
    val baseColor = highlightColor.copy(alpha = 0.45f)
    var selectedIndex by remember(points) { mutableStateOf<Int?>(null) }
    val gridColor = AppTheme.semantic.hairline

    Column(modifier) {
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(height)
                .semantics {
                    contentDescription =
                        "Demand by price. Peak ${valueFormatter(maxValue)} at " +
                            "${points.maxBy { it.value }.label}."
                }
                .pointerInput(points) {
                    detectTapGestures { offset ->
                        val slot = size.width / points.size
                        selectedIndex = (offset.x / slot).toInt().coerceIn(0, points.lastIndex)
                    }
                },
        ) {
            val chartHeight = size.height - VerticalPadding
            val slot = size.width / points.size
            val barWidth = slot * 0.62f

            drawHorizontalGuides(gridColor, chartHeight)

            points.forEachIndexed { index, point ->
                val barHeight = ((point.value / maxValue) * chartHeight).toFloat()
                val left = index * slot + (slot - barWidth) / 2f
                drawRoundRect(
                    color = if (index == selectedIndex) highlightColor else baseColor,
                    topLeft = Offset(left, size.height - barHeight),
                    size = Size(barWidth, barHeight),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(
                        min(barWidth / 2f, 6.dp.toPx()),
                    ),
                )
            }
        }

        Row(
            Modifier
                .fillMaxWidth()
                .padding(top = Spacing.sm),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            val selected = selectedIndex?.let { points[it] }
            Text(
                text = selected?.let { "At ${it.label}" } ?: "Price",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = selected?.let { valueFormatter(it.value) } ?: "Tap a bar for detail",
                style = if (selected != null) NumericTextStyles.caption
                else MaterialTheme.typography.labelSmall,
                color = if (selected != null) highlightColor
                else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Tiny inline trend line for cards. */
@Composable
fun Sparkline(
    values: List<Double>,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary,
) {
    if (values.size < 2) return

    val minValue = values.min()
    val maxValue = values.max()
    val range = (maxValue - minValue).takeIf { abs(it) > 1e-6 } ?: 1.0

    Canvas(modifier.height(Sizes.sparklineHeight)) {
        val step = size.width / (values.size - 1)
        val path = Path()
        values.forEachIndexed { index, value ->
            val x = index * step
            val y = (1f - ((value - minValue) / range).toFloat()) * size.height
            if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(path, color, style = Stroke(width = 2.dp.toPx()))
    }
}

// --- Shared drawing helpers ---------------------------------------------------

private val VerticalPadding = 12f

/** Four faint guides. */
private fun DrawScope.drawHorizontalGuides(color: Color, chartHeight: Float) {
    val lines = 4
    repeat(lines + 1) { index ->
        val y = VerticalPadding + chartHeight * (index.toFloat() / lines)
        drawLine(
            color = color,
            start = Offset(0f, y),
            end = Offset(size.width, y),
            strokeWidth = 1f,
        )
    }
}

@Composable
private fun ChartEmptyState(modifier: Modifier = Modifier, height: Dp) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .background(
                MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.4f),
                RoundedCornerShape(Radii.md),
            ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "No data recorded yet",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * A single reading cannot form a trend, so it is shown as a value rather than a misleading
 * one-point "line".
 */
@Composable
private fun SingleValueChart(
    point: ChartPoint,
    valueFormatter: (Double) -> String,
    color: Color,
    modifier: Modifier = Modifier,
    height: Dp,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .background(color.copy(alpha = 0.08f), RoundedCornerShape(Radii.md)),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = valueFormatter(point.value),
                style = NumericTextStyles.large,
                color = color,
            )
            Text(
                text = "${point.label} · one reading so far",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
