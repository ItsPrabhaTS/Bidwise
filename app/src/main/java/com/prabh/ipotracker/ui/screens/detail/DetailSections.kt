package com.prabh.ipotracker.ui.screens.detail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.FactCheck
import androidx.compose.material.icons.rounded.ReportProblem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.prabh.ipotracker.core.util.DateUtils
import com.prabh.ipotracker.core.util.Formatters
import com.prabh.ipotracker.domain.model.CompanyProfile
import com.prabh.ipotracker.domain.model.DemandPoint
import com.prabh.ipotracker.domain.model.Financials
import com.prabh.ipotracker.domain.model.GmpTrend
import com.prabh.ipotracker.domain.model.Ipo
import com.prabh.ipotracker.domain.model.IpoDocument
import com.prabh.ipotracker.domain.model.NewsArticle
import com.prabh.ipotracker.domain.model.SubscriptionSnapshot
import com.prabh.ipotracker.ui.components.ChartPoint
import com.prabh.ipotracker.ui.components.DemandBarChart
import com.prabh.ipotracker.ui.components.HairlineDivider
import com.prabh.ipotracker.ui.components.HorizontalBarChart
import com.prabh.ipotracker.ui.components.InfoRow
import com.prabh.ipotracker.ui.components.LineChart
import com.prabh.ipotracker.ui.components.MetricTile
import com.prabh.ipotracker.ui.components.ProviderUnavailableCard
import com.prabh.ipotracker.ui.components.SectionHeader
import com.prabh.ipotracker.ui.components.SkeletonBox
import com.prabh.ipotracker.ui.components.SurfaceCard
import com.prabh.ipotracker.ui.theme.AppTheme
import com.prabh.ipotracker.ui.theme.NumericTextStyles
import com.prabh.ipotracker.ui.theme.Sizes
import com.prabh.ipotracker.ui.theme.Spacing

/** Headline terms an investor checks first. */
@Composable
fun IpoTermsSection(ipo: Ipo, modifier: Modifier = Modifier) {
    SurfaceCard(modifier = modifier.fillMaxWidth()) {
        Column(Modifier.padding(Spacing.lg)) {
            SectionHeader(title = "Issue details")

            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.lg)) {
                MetricTile(
                    label = "Price band",
                    value = Formatters.priceBand(ipo.priceBand.min, ipo.priceBand.max),
                    modifier = Modifier.weight(1f),
                )
                MetricTile(
                    label = "Face value",
                    value = ipo.faceValue?.let { Formatters.rupeesPrecise(it) } ?: "—",
                    modifier = Modifier.weight(1f),
                )
                MetricTile(
                    label = "Lot size",
                    value = ipo.lotSize?.toString() ?: "—",
                    modifier = Modifier.weight(1f),
                )
            }

            HairlineDivider(Modifier.padding(vertical = Spacing.md))

            InfoRow(
                label = "Minimum investment",
                value = ipo.minimumInvestment?.let { Formatters.rupees(it) },
            )
            InfoRow(
                label = "Total issue size",
                value = ipo.totalIssueSizeCrore?.let { Formatters.crore(it) }
                    ?: ipo.issueSizeShares?.let { "${Formatters.shares(it)} shares" },
            )
            // The fresh-issue / offer-for-sale split matters: money raised through an OFS goes to
            // selling shareholders, not into the company.
            InfoRow(
                label = "Fresh issue",
                value = ipo.freshIssueCrore?.let { Formatters.crore(it) },
            )
            InfoRow(
                label = "Offer for sale",
                value = ipo.offerForSaleCrore?.let { Formatters.crore(it) },
            )
            InfoRow(label = "Issue type", value = ipo.issueType, isNumeric = false)
            InfoRow(label = "Listing exchange", value = ipo.exchange, isNumeric = false)
            InfoRow(label = "Registrar", value = ipo.registrarName, isNumeric = false)
            InfoRow(
                label = "Lead managers",
                value = ipo.leadManagers.takeIf { it.isNotEmpty() }?.joinToString(", "),
                isNumeric = false,
            )

            // The exchange publishes the full issue-size wording as prose; it carries the
            // fresh-issue / offer-for-sale split, which nothing else in the feed does.
            ipo.issueSizeText?.let { text ->
                HairlineDivider(Modifier.padding(vertical = Spacing.md))
                Text(
                    text = text,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** Category-wise subscription with an accumulated trend. */
@Composable
fun SubscriptionSection(
    snapshot: SubscriptionSnapshot?,
    history: List<SubscriptionSnapshot>,
    demandCurve: List<DemandPoint>,
    modifier: Modifier = Modifier,
) {
    val semantic = AppTheme.semantic

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        if (snapshot == null) {
            ProviderUnavailableCard(
                title = "No subscription data yet",
                reason = "The exchange publishes bid figures only while an issue is open. " +
                    "Pull to refresh once bidding starts.",
            )
            return@Column
        }

        SurfaceCard {
            Column(Modifier.padding(Spacing.lg)) {
                SectionHeader(
                    title = "Subscription",
                    subtitle = snapshot.exchangeUpdatedAt
                        ?: "As of ${DateUtils.formatInstant(snapshot.capturedAt)}",
                )

                snapshot.overallTimes?.let { overall ->
                    Text(
                        text = Formatters.times(overall),
                        style = NumericTextStyles.hero,
                        color = semantic.forSubscription(overall),
                    )
                    Text(
                        text = "overall",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                HairlineDivider(Modifier.padding(vertical = Spacing.md))

                HorizontalBarChart(
                    points = snapshot.displayCategories.map {
                        ChartPoint(label = it.category.shortLabel, value = it.times ?: 0.0)
                    },
                    barColor = { semantic.forSubscription(it) },
                    valueFormatter = { Formatters.times(it) },
                )
            }
        }

        // Two readings are the minimum that can describe a direction.
        if (history.size >= 2) {
            SurfaceCard {
                Column(Modifier.padding(Spacing.lg)) {
                    SectionHeader(
                        title = "Subscription trend",
                        subtitle = "Recorded on this device while the issue was open",
                    )
                    LineChart(
                        points = history.mapNotNull { entry ->
                            entry.overallTimes?.let {
                                ChartPoint(
                                    label = DateUtils.formatInstant(entry.capturedAt),
                                    value = it,
                                )
                            }
                        },
                        lineColor = MaterialTheme.colorScheme.primary,
                        valueFormatter = { Formatters.times(it) },
                    )
                }
            }
        }

        if (demandCurve.isNotEmpty()) {
            SurfaceCard {
                Column(Modifier.padding(Spacing.lg)) {
                    SectionHeader(
                        title = "Demand by price",
                        subtitle = "Cumulative shares bid at each price in the band",
                    )
                    DemandBarChart(
                        points = demandCurve.map {
                            ChartPoint(
                                label = Formatters.rupeesPrecise(it.price),
                                value = it.cumulativeQuantity,
                            )
                        },
                        valueFormatter = { "${Formatters.shares(it)} shares" },
                    )
                }
            }
        }
    }
}

/** Grey market premium - present only when a provider supplied it. */
@Composable
fun GmpSection(
    trend: GmpTrend,
    isConfigured: Boolean,
    issuePrice: Double?,
    lotSize: Int?,
    modifier: Modifier = Modifier,
    isLoading: Boolean = false,
    providerName: String = "",
    providerUrl: String? = null,
    coverageNote: String? = null,
    onOpenProvider: (String) -> Unit = {},
) {
    val semantic = AppTheme.semantic
    val quote = trend.latest

    // The feed usually has this cached from the list refresh, but an issue the list has not reached
    // yet still loads here on first visit.
    if (isLoading && quote == null) {
        SurfaceCard(modifier = modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(Spacing.lg),
                verticalArrangement = Arrangement.spacedBy(Spacing.md),
            ) {
                SkeletonBox(height = 14.dp, widthFraction = 0.45f)
                SkeletonBox(height = 34.dp, widthFraction = 0.35f)
                SkeletonBox(height = 12.dp, widthFraction = 0.70f)
            }
        }
        return
    }

    if (!isConfigured) {
        ProviderUnavailableCard(
            modifier = modifier,
            title = "Grey market premium unavailable",
            reason = "GMP is an unofficial over-the-counter price with no official API. " +
                "No provider is configured in this build, and the app will never estimate " +
                "a premium on its own.",
        )
        return
    }

    if (quote == null) {
        // A provider is wired up, it simply has nothing for this issue - which is normal for issues
        // that have already listed, or that the grey market never quoted.
        ProviderUnavailableCard(
            modifier = modifier,
            title = "No premium published",
            reason = buildString {
                append("No grey market reading is available for this issue")
                if (providerName.isNotBlank()) append(" from $providerName")
                append(". Premiums are typically quoted only while an issue is open.")
                coverageNote?.let { append(" ").append(it) }
            },
            actionLabel = providerUrl?.let { "Open $providerName" },
            onAction = providerUrl?.let { url -> { onOpenProvider(url) } },
        )
        return
    }

    val premium = quote.gmp
    val color = semantic.forDelta(premium)
    val change = trend.change
    val previous = trend.previous

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        SurfaceCard {
            Column(Modifier.padding(Spacing.lg)) {
                SectionHeader(
                    title = "GMP today",
                    // Attribution is not optional for an unofficial price.
                    subtitle = "${quote.source} · ${DateUtils.format(quote.observedOn)}",
                )

                Row(
                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                    verticalAlignment = Alignment.Bottom,
                ) {
                    Text(
                        text = Formatters.rupeesSigned(premium),
                        style = NumericTextStyles.hero,
                        color = color,
                    )
                    Text(
                        text = Formatters.percentSigned(quote.expectedListingGainPercent(issuePrice)),
                        style = NumericTextStyles.medium,
                        color = color,
                        modifier = Modifier.padding(bottom = Spacing.xs),
                    )
                }

                if (change != null && previous != null) {
                    Text(
                        text = when {
                            change > 0 -> "Up ${Formatters.rupees(change)} since " +
                                DateUtils.format(previous.observedOn)
                            change < 0 -> "Down ${Formatters.rupees(-change)} since " +
                                DateUtils.format(previous.observedOn)
                            else -> "Unchanged since ${DateUtils.format(previous.observedOn)}"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (change == 0.0) MaterialTheme.colorScheme.onSurfaceVariant
                        else semantic.forDelta(change),
                    )
                }

                HairlineDivider(Modifier.padding(vertical = Spacing.md))

                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.lg)) {
                    MetricTile(
                        label = "Est. listing",
                        value = quote.expectedListingPrice(issuePrice)
                            ?.let { Formatters.rupeesPrecise(it) } ?: "—",
                        modifier = Modifier.weight(1f),
                    )
                    MetricTile(
                        label = "Per lot",
                        value = lotSize?.let { Formatters.rupeesSigned(premium?.times(it)) } ?: "—",
                        valueColor = color,
                        modifier = Modifier.weight(1f),
                    )
                    MetricTile(
                        label = "Range",
                        value = rangeLabel(trend),
                        modifier = Modifier.weight(1f),
                    )
                }

                // Only a licensed feed carries these; showing two dashes on every issue would just
                // advertise the gap.
                if (quote.kostak != null || quote.subjectToSauda != null) {
                    Row(
                        Modifier.padding(top = Spacing.md),
                        horizontalArrangement = Arrangement.spacedBy(Spacing.lg),
                    ) {
                        MetricTile(
                            label = "Kostak",
                            value = quote.kostak?.let { Formatters.rupees(it) } ?: "—",
                            modifier = Modifier.weight(1f),
                        )
                        MetricTile(
                            label = "Subject to sauda",
                            value = quote.subjectToSauda?.let { Formatters.rupees(it) } ?: "—",
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                Text(
                    text = "Grey market prices are unofficial, unregulated and not a " +
                        "reliable predictor of listing performance. Estimated listing is " +
                        "the upper band plus premium — arithmetic, not a forecast.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = Spacing.md),
                )

                // The source's licence (CC-BY) asks for a link wherever its figures appear.
                if (providerUrl != null) {
                    TextButton(
                        onClick = { onOpenProvider(providerUrl) },
                        modifier = Modifier.padding(top = Spacing.xs),
                    ) {
                        Text(
                            text = "Data from $providerName",
                            style = MaterialTheme.typography.labelMedium,
                        )
                        Icon(
                            Icons.AutoMirrored.Rounded.OpenInNew,
                            contentDescription = null,
                            modifier = Modifier
                                .padding(start = Spacing.xs)
                                .size(Sizes.iconSm),
                        )
                    }
                }
            }
        }

        if (trend.readings.size >= 2) {
            SurfaceCard {
                Column(Modifier.padding(Spacing.lg)) {
                    SectionHeader(
                        title = "GMP trend",
                        subtitle = "${trend.readings.size} daily readings · tap the chart for a day",
                    )
                    LineChart(
                        points = trend.readings.mapNotNull { entry ->
                            entry.gmp?.let {
                                ChartPoint(
                                    label = DateUtils.format(entry.observedOn),
                                    value = it,
                                )
                            }
                        },
                        lineColor = color,
                        valueFormatter = { Formatters.rupeesSigned(it) },
                    )

                    HairlineDivider(Modifier.padding(vertical = Spacing.md))

                    GmpDayTable(trend = trend, issuePrice = issuePrice)
                }
            }
        }
    }
}

/** `₹19 - ₹60` across every reading on record; a dash until there are two. */
private fun rangeLabel(trend: GmpTrend): String {
    val low = trend.low
    val high = trend.high
    return when {
        low == null || high == null || trend.readings.size < 2 -> "—"
        low == high -> Formatters.rupees(low)
        else -> "${Formatters.rupees(low)} – ${Formatters.rupees(high)}"
    }
}

/**
 * Day-wise readings, newest first, each with its move from the day before - the exact numbers
 * behind the chart, which a screen reader can also walk row by row.
 */
@Composable
private fun GmpDayTable(trend: GmpTrend, issuePrice: Double?) {
    val semantic = AppTheme.semantic
    val muted = MaterialTheme.colorScheme.onSurfaceVariant

    Column {
        GmpTableRow(
            cells = listOf("Date", "GMP", "Change", "Gain", "Est. listing"),
            colors = List(5) { muted },
            style = MaterialTheme.typography.labelSmall,
        )
        trend.days.forEachIndexed { index, day ->
            if (index > 0) HairlineDivider()
            val quote = day.quote
            GmpTableRow(
                cells = listOf(
                    DateUtils.format(quote.observedOn),
                    Formatters.rupeesSigned(quote.gmp),
                    // The oldest reading has nothing to be compared with.
                    day.change?.let { Formatters.rupeesChange(it) } ?: "—",
                    Formatters.percentSigned(quote.expectedListingGainPercent(issuePrice), 0),
                    quote.expectedListingPrice(issuePrice)?.let { Formatters.rupees(it) } ?: "—",
                ),
                colors = listOf(
                    MaterialTheme.colorScheme.onSurface,
                    semantic.forDelta(quote.gmp),
                    day.change?.takeIf { it != 0.0 }?.let { semantic.forDelta(it) } ?: muted,
                    MaterialTheme.colorScheme.onSurface,
                    MaterialTheme.colorScheme.onSurface,
                ),
                style = NumericTextStyles.small,
            )
        }
    }
}

/** Date is left-aligned; every figure is right-aligned so the digits line up down a column. */
@Composable
private fun GmpTableRow(
    cells: List<String>,
    colors: List<androidx.compose.ui.graphics.Color>,
    style: androidx.compose.ui.text.TextStyle,
) {
    val weights = listOf(1.1f, 1f, 1f, 0.8f, 1.1f)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = Spacing.sm),
        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        cells.forEachIndexed { index, text ->
            Text(
                text = text,
                style = style,
                color = colors[index],
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = if (index == 0) TextAlign.Start else TextAlign.End,
                modifier = Modifier.weight(weights[index]),
            )
        }
    }
}

/** Fundamentals, charted per reporting period. */
@Composable
fun FinancialsSection(
    financials: Financials?,
    modifier: Modifier = Modifier,
    onOpenProspectus: (() -> Unit)? = null,
) {
    if (financials == null || financials.periods.isEmpty()) {
        ProviderUnavailableCard(
            modifier = modifier,
            title = "Financial statements unavailable",
            reason = "Audited figures are published in the prospectus, not in a public " +
                "API. Configure a provider under financials.provider.* in " +
                "local.properties, or read them directly in the filing.",
            actionLabel = onOpenProspectus?.let { "Open prospectus" },
            onAction = onOpenProspectus,
        )
        return
    }

    val periods = financials.periods
    val primary = MaterialTheme.colorScheme.primary
    val semantic = AppTheme.semantic

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        FinancialChartCard(
            title = "Revenue",
            subtitle = "₹ crore",
            points = periods.mapNotNull { p -> p.revenue?.let { ChartPoint(p.label, it) } },
            color = primary,
        )
        FinancialChartCard(
            title = "Profit after tax",
            subtitle = "₹ crore",
            points = periods.mapNotNull { p -> p.profitAfterTax?.let { ChartPoint(p.label, it) } },
            // A loss-making line should not be drawn in the same colour as a profitable one.
            color = semantic.forDelta(periods.lastOrNull()?.profitAfterTax),
        )
        FinancialChartCard(
            title = "Net worth",
            subtitle = "₹ crore",
            points = periods.mapNotNull { p -> p.netWorth?.let { ChartPoint(p.label, it) } },
            color = primary,
        )

        SurfaceCard {
            Column(Modifier.padding(Spacing.lg)) {
                SectionHeader(title = "Key ratios", subtitle = financials.source)
                periods.lastOrNull()?.let { latest ->
                    InfoRow(label = "Earnings per share", value = latest.earningsPerShare?.toString())
                    InfoRow(label = "Return on equity", value = Formatters.percent(latest.returnOnEquityPercent))
                    InfoRow(label = "Price to earnings", value = latest.priceToEarnings?.toString())
                    InfoRow(label = "Total assets", value = latest.totalAssets?.let { Formatters.rupeesCompact(it) })
                    InfoRow(label = "Total liabilities", value = latest.totalLiabilities?.let { Formatters.rupeesCompact(it) })
                }
            }
        }
    }
}

@Composable
private fun FinancialChartCard(
    title: String,
    subtitle: String,
    points: List<ChartPoint>,
    color: androidx.compose.ui.graphics.Color,
) {
    if (points.isEmpty()) return
    SurfaceCard {
        Column(Modifier.padding(Spacing.lg)) {
            SectionHeader(title = title, subtitle = subtitle)
            LineChart(
                points = points,
                lineColor = color,
                valueFormatter = { Formatters.rupeesCompact(it) },
            )
        }
    }
}

/** Company background. */
@Composable
fun CompanyOverviewSection(
    profile: CompanyProfile?,
    ipo: Ipo,
    modifier: Modifier = Modifier,
    onOpenProspectus: (() -> Unit)? = null,
) {
    if (profile == null) {
        ProviderUnavailableCard(
            modifier = modifier,
            title = "Company profile unavailable",
            reason = "Business description, promoters, strengths and risks come from the " +
                "prospectus rather than the exchange feed. Open the filing below, or " +
                "configure a profile provider.",
            actionLabel = onOpenProspectus?.let { "Open prospectus" },
            onAction = onOpenProspectus,
        )
        return
    }

    SurfaceCard(modifier = modifier.fillMaxWidth()) {
        Column(Modifier.padding(Spacing.lg)) {
            SectionHeader(title = "About ${ipo.companyName}", subtitle = profile.industry)

            profile.description?.let {
                Text(text = it, style = MaterialTheme.typography.bodyMedium)
            }

            HairlineDivider(Modifier.padding(vertical = Spacing.md))

            InfoRow(label = "Industry", value = profile.industry, isNumeric = false)
            InfoRow(label = "Business model", value = profile.businessModel, isNumeric = false)
            InfoRow(
                label = "Promoters",
                value = profile.promoters.takeIf { it.isNotEmpty() }?.joinToString(", "),
                isNumeric = false,
            )
            InfoRow(label = "Founded", value = profile.foundedYear?.toString())
            InfoRow(label = "Registered office", value = profile.registeredOffice, isNumeric = false)
            InfoRow(label = "Website", value = profile.website, isNumeric = false)
        }
    }
}

/** Strengths and risks, when a provider supplies them. */
@Composable
fun StrengthsAndRisksSection(profile: CompanyProfile?, modifier: Modifier = Modifier) {
    if (profile == null) return
    if (profile.strengths.isEmpty() && profile.risks.isEmpty()) return

    val semantic = AppTheme.semantic

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        if (profile.strengths.isNotEmpty()) {
            BulletCard(
                title = "Strengths",
                bullets = profile.strengths,
                accent = semantic.gain,
                icon = Icons.Rounded.FactCheck,
            )
        }
        if (profile.risks.isNotEmpty()) {
            BulletCard(
                title = "Risks",
                bullets = profile.risks,
                accent = semantic.warning,
                icon = Icons.Rounded.ReportProblem,
            )
        }
    }
}

@Composable
private fun BulletCard(
    title: String,
    bullets: List<String>,
    accent: androidx.compose.ui.graphics.Color,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
) {
    SurfaceCard {
        Column(Modifier.padding(Spacing.lg)) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(bottom = Spacing.sm),
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(Sizes.iconMd),
                )
                Text(text = title, style = MaterialTheme.typography.titleMedium)
            }
            bullets.forEach { bullet ->
                Row(
                    modifier = Modifier.padding(vertical = Spacing.xs),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                ) {
                    Text(text = "•", color = accent)
                    Text(text = bullet, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

/** Filings. */
@Composable
fun DocumentsSection(
    documents: List<IpoDocument>,
    modifier: Modifier = Modifier,
    onOpen: (IpoDocument) -> Unit,
) {
    if (documents.isEmpty()) {
        ProviderUnavailableCard(
            modifier = modifier,
            title = "No filings cached",
            reason = "Prospectus links appear once the exchange publishes the issue's " +
                "detail page. Pull to refresh.",
        )
        return
    }

    SurfaceCard(modifier = modifier.fillMaxWidth()) {
        Column(Modifier.padding(Spacing.lg)) {
            SectionHeader(title = "Documents")
            documents.forEach { document ->
                TextButton(
                    onClick = { onOpen(document) },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Description,
                        contentDescription = null,
                        modifier = Modifier.size(Sizes.iconMd),
                    )
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(start = Spacing.md),
                    ) {
                        Text(
                            text = document.title,
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            // The exchange serves most filings as .zip; saying so up front avoids a
                            // confusing "can't open this" moment.
                            text = if (document.isArchive) "ZIP archive" else "PDF",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                        contentDescription = null,
                        modifier = Modifier.size(Sizes.iconMd),
                    )
                }
            }
        }
    }
}

/** Company news headlines from the configured news provider. */
@Composable
fun NewsSection(
    articles: List<NewsArticle>,
    providerName: String,
    modifier: Modifier = Modifier,
    onOpen: (NewsArticle) -> Unit,
) {
    if (articles.isEmpty()) {
        ProviderUnavailableCard(
            modifier = modifier,
            title = "No news yet",
            reason = "Nothing has been published about this issue yet, or the feed could " +
                "not be reached. Pull to refresh.",
        )
        return
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        SectionHeader(title = "News", subtitle = "via $providerName")

        articles.forEach { article ->
            SurfaceCard(onClick = { onOpen(article) }) {
                Column(Modifier.padding(Spacing.lg)) {
                    Text(
                        text = article.title,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Row(
                        modifier = Modifier.padding(top = Spacing.xs),
                        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                    ) {
                        article.sourceName?.let {
                            Text(
                                text = it,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        Text(
                            text = DateUtils.relativeTime(article.publishedAt),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}
