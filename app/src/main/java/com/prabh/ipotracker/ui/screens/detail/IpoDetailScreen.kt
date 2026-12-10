package com.prabh.ipotracker.ui.screens.detail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.FactCheck
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.prabh.ipotracker.ui.components.BoardBadge
import com.prabh.ipotracker.ui.components.CompanyLogo
import com.prabh.ipotracker.ui.components.EmptyState
import com.prabh.ipotracker.ui.components.InlineStatusBanner
import com.prabh.ipotracker.ui.components.IpoListSkeleton
import com.prabh.ipotracker.ui.components.StatusBadge
import com.prabh.ipotracker.ui.components.SurfaceCard
import com.prabh.ipotracker.ui.components.SectionHeader
import com.prabh.ipotracker.ui.components.IpoTimelineView
import com.prabh.ipotracker.ui.components.displayMessage
import com.prabh.ipotracker.ui.theme.Sizes
import com.prabh.ipotracker.ui.theme.Spacing
import org.koin.androidx.compose.koinViewModel
import org.koin.core.parameter.parametersOf

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IpoDetailScreen(
    symbol: String,
    onBack: () -> Unit,
    onOpenCalculator: (String) -> Unit,
    onOpenAllotment: (String) -> Unit,
    onOpenPdf: (String, String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: IpoDetailViewModel = koinViewModel { parametersOf(symbol) },
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val uriHandler = LocalUriHandler.current

    Column(modifier.fillMaxSize()) {

        TopAppBar(
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                }
            },
            title = {
                Column {
                    Text(
                        text = state.ipo?.companyName ?: symbol,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = symbol,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            actions = {
                IconButton(onClick = { onOpenCalculator(symbol) }) {
                    Icon(Icons.Rounded.Calculate, contentDescription = "Open calculator")
                }
                IconButton(onClick = viewModel::toggleWatch) {
                    Icon(
                        imageVector = if (state.isWatched) Icons.Rounded.Bookmark
                        else Icons.Rounded.BookmarkBorder,
                        contentDescription = if (state.isWatched) "Remove from watchlist"
                        else "Add to watchlist",
                        tint = if (state.isWatched) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
        )

        InlineStatusBanner(
            visible = state.error != null,
            message = state.error?.displayMessage().orEmpty(),
            isError = true,
            onRetry = viewModel::refresh,
        )

        ScrollableTabRow(
            selectedTabIndex = DetailTab.entries.indexOf(state.selectedTab),
            edgePadding = Spacing.screenHorizontal,
            containerColor = MaterialTheme.colorScheme.background,
        ) {
            DetailTab.entries.forEach { tab ->
                Tab(
                    selected = tab == state.selectedTab,
                    onClick = { viewModel.selectTab(tab) },
                    text = { Text(tab.title, style = MaterialTheme.typography.labelLarge) },
                )
            }
        }

        PullToRefreshBox(
            isRefreshing = state.isRefreshing,
            onRefresh = viewModel::refresh,
            modifier = Modifier.fillMaxSize(),
        ) {
            val ipo = state.ipo

            when {
                state.isLoading -> IpoListSkeleton(
                    count = 3,
                    modifier = Modifier.padding(
                        horizontal = Spacing.screenHorizontal,
                        vertical = Spacing.md,
                    ),
                )

                ipo == null -> EmptyState(
                    title = "IPO not found",
                    message = "This issue isn't in the local cache yet. Refresh the IPO " +
                        "list and try again.",
                    actionLabel = "Retry",
                    onAction = viewModel::refresh,
                )

                else -> LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = Spacing.screenHorizontal,
                        end = Spacing.screenHorizontal,
                        top = Spacing.md,
                        bottom = Spacing.bottomBarClearance,
                    ),
                    verticalArrangement = Arrangement.spacedBy(Spacing.md),
                ) {
                    item(key = "header") {
                        DetailHeader(state = state, modifier = Modifier.widthIn(max = Sizes.maxContentWidth))
                    }

                    when (state.selectedTab) {
                        DetailTab.OVERVIEW -> {
                            item(key = "profile") {
                                CompanyOverviewSection(
                                    profile = state.profile,
                                    ipo = ipo,
                                    onOpenProspectus = firstProspectus(state)?.let { doc ->
                                        { uriHandler.openUri(doc.url) }
                                    },
                                )
                            }
                            item(key = "terms") { IpoTermsSection(ipo = ipo) }
                            item(key = "timeline") {
                                SurfaceCard {
                                    Column(Modifier.padding(Spacing.lg)) {
                                        SectionHeader(title = "Timeline")
                                        IpoTimelineView(events = state.timeline)
                                    }
                                }
                            }
                            item(key = "allotment") {
                                AllotmentCard(
                                    registrar = ipo.registrarName,
                                    url = viewModel.allotmentUrl,
                                    onCheckPans = { onOpenAllotment(symbol) },
                                    onOpen = { uriHandler.openUri(it) },
                                )
                            }
                            item(key = "strengths") {
                                StrengthsAndRisksSection(profile = state.profile)
                            }
                            item(key = "documents") {
                                DocumentsSection(documents = state.documents) { document ->
                                    // PDFs render in-app; archives go to the system, which knows
                                    // how to unpack them.
                                    if (document.isPdf) onOpenPdf(document.url, document.title)
                                    else uriHandler.openUri(document.url)
                                }
                            }
                        }

                        DetailTab.SUBSCRIPTION -> item(key = "subscription") {
                            SubscriptionSection(
                                snapshot = state.subscription,
                                history = state.subscriptionHistory,
                                demandCurve = state.demandCurve,
                            )
                        }

                        DetailTab.GMP -> item(key = "gmp") {
                            GmpSection(
                                trend = state.gmpTrend,
                                isConfigured = state.isGmpConfigured,
                                issuePrice = ipo.priceBand.upper ?: ipo.issuePrice,
                                lotSize = ipo.lotSize,
                                isLoading = state.isGmpLoading,
                                providerName = state.gmpProviderName,
                                providerUrl = state.gmpProviderUrl,
                                coverageNote = state.gmpCoverageNote,
                                onOpenProvider = { uriHandler.openUri(it) },
                            )
                        }

                        DetailTab.FINANCIALS -> item(key = "financials") {
                            FinancialsSection(
                                financials = state.financials,
                                onOpenProspectus = firstProspectus(state)?.let { doc ->
                                    { uriHandler.openUri(doc.url) }
                                },
                            )
                        }

                        DetailTab.NEWS -> item(key = "news") {
                            NewsSection(
                                articles = state.news,
                                providerName = state.newsProviderName,
                                onOpen = { uriHandler.openUri(it.url) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailHeader(state: IpoDetailUiState, modifier: Modifier = Modifier) {
    val ipo = state.ipo ?: return

    SurfaceCard(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(Spacing.lg),
            horizontalArrangement = Arrangement.spacedBy(Spacing.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CompanyLogo(
                companyName = ipo.companyName,
                logoUrl = ipo.logoUrl ?: state.profile?.logoUrl,
                size = Sizes.logoLarge,
            )
            Column(Modifier.weight(1f)) {
                Text(
                    text = ipo.companyName,
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    modifier = Modifier.padding(top = Spacing.xs),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                ) {
                    StatusBadge(status = ipo.status)
                    BoardBadge(board = ipo.board)
                }
            }
        }
    }
}

/** Allotment status. */
@Composable
private fun AllotmentCard(
    registrar: String?,
    url: String?,
    onCheckPans: () -> Unit,
    onOpen: (String) -> Unit,
) {
    SurfaceCard(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(Spacing.lg)) {
            SectionHeader(
                title = "Allotment status",
                subtitle = registrar ?: "Registrar not published yet",
            )
            Text(
                text = "Check every PAN you applied with in one go. KFin, Bigshare and Maashitla " +
                    "are checked directly. For MUFG Intime, Cameo, Skyline, Purva and MAS the app " +
                    "fills in the registrar's own page for you; MUFG and Cameo ask you to type a CAPTCHA.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
                modifier = Modifier.padding(top = Spacing.md),
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedButton(onClick = onCheckPans) {
                    Icon(
                        Icons.Rounded.FactCheck,
                        contentDescription = null,
                        modifier = Modifier.padding(end = Spacing.sm),
                    )
                    Text("Check my PANs")
                }
                if (url != null) {
                    TextButton(onClick = { onOpen(url) }) {
                        Text("Registrar's site")
                    }
                }
            }
        }
    }
}

/** The filing most useful as a fallback when a provider is missing. */
private fun firstProspectus(state: IpoDetailUiState) =
    state.documents.firstOrNull {
        it.type == com.prabh.ipotracker.domain.model.DocumentType.RHP ||
            it.type == com.prabh.ipotracker.domain.model.DocumentType.DRHP ||
            it.type == com.prabh.ipotracker.domain.model.DocumentType.PROSPECTUS
    }
