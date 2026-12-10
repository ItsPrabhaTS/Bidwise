package com.prabh.ipotracker.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.prabh.ipotracker.core.util.DateUtils
import com.prabh.ipotracker.core.util.Formatters
import com.prabh.ipotracker.domain.model.GmpTrend
import com.prabh.ipotracker.domain.model.Ipo
import com.prabh.ipotracker.domain.model.IpoStatus
import com.prabh.ipotracker.ui.theme.AppTheme
import com.prabh.ipotracker.ui.theme.MotionTokens
import com.prabh.ipotracker.ui.theme.NumericTextStyles
import com.prabh.ipotracker.ui.theme.Radii
import com.prabh.ipotracker.ui.theme.Sizes
import com.prabh.ipotracker.ui.theme.Spacing

/** The home-screen IPO card. */
@Composable
fun IpoCard(
    ipo: Ipo,
    modifier: Modifier = Modifier,
    gmp: GmpTrend? = null,
    isWatched: Boolean = false,
    onClick: () -> Unit,
    onToggleWatch: (() -> Unit)? = null,
) {
    val semantic = AppTheme.semantic
    val status = ipo.status

    SurfaceCard(modifier = modifier.fillMaxWidth(), onClick = onClick) {
        Column(
            modifier = Modifier.padding(Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            // --- Identity -------------------------------------------------
            Row(
                horizontalArrangement = Arrangement.spacedBy(Spacing.md),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CompanyLogo(companyName = ipo.companyName, logoUrl = ipo.logoUrl)

                Column(Modifier.weight(1f)) {
                    Text(
                        text = ipo.companyName,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = ipo.symbol,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = "·",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        BoardBadge(board = ipo.board)
                    }
                }

                StatusBadge(status = status)

                if (onToggleWatch != null) {
                    WatchToggle(isWatched = isWatched, onToggle = onToggleWatch)
                }
            }

            // --- Terms ----------------------------------------------------
            RecessedWell {
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
                    MetricTile(
                        label = "Price band",
                        value = Formatters.priceBand(ipo.priceBand.min, ipo.priceBand.max),
                        modifier = Modifier.weight(1.2f),
                    )
                    MetricTile(
                        label = "Lot size",
                        value = ipo.lotSize?.toString() ?: "—",
                        modifier = Modifier.weight(0.8f),
                    )
                    MetricTile(
                        label = "Min. amount",
                        value = ipo.minimumInvestment?.let { Formatters.rupees(it) } ?: "—",
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            // --- Grey market, only when a provider actually supplied it ----
            if (gmp?.latest?.gmp != null) {
                GmpRow(trend = gmp, issuePrice = ipo.priceBand.upper ?: ipo.issuePrice)
            }

            // --- Subscription ---------------------------------------------
            if (ipo.overallSubscription != null) {
                SubscriptionStrip(times = ipo.overallSubscription)
            }

            // --- Timing ---------------------------------------------------
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Event,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(Sizes.iconSm),
                )
                Text(
                    text = scheduleLabel(ipo),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                urgencyLabel(ipo)?.let { (text, isUrgent) ->
                    StatusPill(
                        text = text,
                        containerColor = if (isUrgent) semantic.warningContainer
                        else MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                        contentColor = if (isUrgent) semantic.warning else MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
    }
}

/** Bookmark toggle with an animated tint and a state-aware label for screen readers. */
@Composable
private fun WatchToggle(isWatched: Boolean, onToggle: () -> Unit) {
    val tint by animateColorAsState(
        targetValue = if (isWatched) MaterialTheme.colorScheme.primary
        else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = tween(MotionTokens.FAST_MS),
        label = "watch-tint",
    )

    IconButton(
        onClick = onToggle,
        modifier = Modifier.size(Sizes.minTouchTarget),
    ) {
        Icon(
            imageVector = if (isWatched) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
            contentDescription = if (isWatched) "Remove from watchlist" else "Add to watchlist",
            tint = tint,
            modifier = Modifier.size(Sizes.iconLg),
        )
    }
}

/**
 * Premium, expected gain and listing price, the trend as a sparkline, and the move since the
 * previous reading - a grey market table row, folded into the card.
 */
@Composable
private fun GmpRow(trend: GmpTrend, issuePrice: Double?) {
    val semantic = AppTheme.semantic
    val latest = trend.latest ?: return
    val premium = latest.gmp ?: return
    val gain = latest.expectedListingGainPercent(issuePrice)
    val color = semantic.forDelta(premium)
    val change = trend.change

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(color.copy(alpha = 0.08f), RoundedCornerShape(Radii.md))
            .padding(horizontal = Spacing.md, vertical = Spacing.sm)
            // Read as one statement rather than six fragments.
            .semantics(mergeDescendants = true) {},
        verticalArrangement = Arrangement.spacedBy(Spacing.xxs),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = "GMP",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                    verticalAlignment = Alignment.Bottom,
                ) {
                    Text(
                        text = Formatters.rupeesSigned(premium),
                        style = NumericTextStyles.medium,
                        color = color,
                    )
                    if (gain != null) {
                        Text(
                            text = Formatters.percentSigned(gain),
                            style = NumericTextStyles.caption,
                            color = color,
                            modifier = Modifier.padding(bottom = Spacing.xxs),
                        )
                    }
                }
            }

            // Decorative: every figure it encodes is printed beside it.
            val values = trend.readings.mapNotNull { it.gmp }
            if (values.size >= 2) {
                Sparkline(
                    values = values,
                    color = color,
                    modifier = Modifier
                        .padding(horizontal = Spacing.md)
                        .width(56.dp)
                        .clearAndSetSemantics {},
                )
            }

            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = "Est. listing",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = latest.expectedListingPrice(issuePrice)
                        ?.let { Formatters.rupeesPrecise(it) } ?: "—",
                    style = NumericTextStyles.medium,
                )
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            if (change != null) {
                Text(
                    text = Formatters.rupeesChange(change),
                    style = NumericTextStyles.caption,
                    color = semantic.forDelta(change),
                )
            }
            // Attribution is mandatory: GMP is unofficial and the user must know whose number this
            // is, and from when.
            Text(
                text = "${latest.source} · ${DateUtils.format(latest.observedOn)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** Compact subscription readout: exact multiple plus a proportional track. */
@Composable
private fun SubscriptionStrip(times: Double) {
    val semantic = AppTheme.semantic
    val color = semantic.forSubscription(times)

    // The bar saturates at 10x - beyond that the differences stop being meaningful and a linear
    // scale would render every hot issue as a full bar anyway.
    val fraction by animateFloatAsState(
        targetValue = (times / 10.0).toFloat().coerceIn(0.02f, 1f),
        animationSpec = tween(MotionTokens.SLOW_MS),
        label = "subscription-fill",
    )

    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Subscribed",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = Formatters.times(times),
                style = NumericTextStyles.small,
                color = color,
            )
        }
        Box(
            Modifier
                .fillMaxWidth()
                .height(6.dp)
                .background(
                    MaterialTheme.colorScheme.surfaceContainerHighest,
                    RoundedCornerShape(Radii.pill),
                ),
        ) {
            Box(
                Modifier
                    .fillMaxWidth(fraction)
                    .height(6.dp)
                    .background(color, RoundedCornerShape(Radii.pill)),
            )
        }
    }
}

/** "23 Jul - 27 Jul · Lists 1 Aug". */
private fun scheduleLabel(ipo: Ipo): String = buildString {
    val open = ipo.openDate
    val close = ipo.closeDate
    when {
        open != null && close != null ->
            append("${DateUtils.format(open)} – ${DateUtils.format(close)}")
        open != null -> append("Opens ${DateUtils.format(open)}")
        close != null -> append("Closes ${DateUtils.format(close)}")
        else -> append("Dates not published")
    }
    ipo.listingDate?.let { append(" · Lists ${DateUtils.format(it)}") }
}

/** The one time-sensitive line on the card. */
private fun urgencyLabel(ipo: Ipo): Pair<String, Boolean>? {
    val today = DateUtils.today()
    return when (ipo.deriveStatus(today)) {
        IpoStatus.CLOSING_TODAY -> "Last day" to true
        IpoStatus.OPEN -> DateUtils.daysUntil(ipo.closeDate, today)?.let { days ->
            when {
                days <= 0 -> "Last day" to true
                days == 1L -> "1 day left" to true
                else -> "$days days left" to false
            }
        }
        IpoStatus.UPCOMING -> DateUtils.daysUntil(ipo.openDate, today)?.let { days ->
            when {
                days <= 0 -> "Opens today" to false
                days == 1L -> "Opens tomorrow" to false
                else -> "In $days days" to false
            }
        }
        IpoStatus.LISTING_TODAY -> "Lists today" to false
        else -> null
    }
}
