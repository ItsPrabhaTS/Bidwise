package com.prabh.ipotracker.ui.screens.detail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.prabh.ipotracker.core.result.AppError
import com.prabh.ipotracker.core.result.Outcome
import com.prabh.ipotracker.domain.model.CompanyProfile
import com.prabh.ipotracker.domain.model.DemandPoint
import com.prabh.ipotracker.domain.model.Financials
import com.prabh.ipotracker.domain.model.GmpQuote
import com.prabh.ipotracker.domain.model.GmpTrend
import com.prabh.ipotracker.domain.model.Ipo
import com.prabh.ipotracker.domain.model.IpoDocument
import com.prabh.ipotracker.domain.model.IpoTimeline
import com.prabh.ipotracker.domain.model.NewsArticle
import com.prabh.ipotracker.domain.model.Registrar
import com.prabh.ipotracker.domain.model.SubscriptionSnapshot
import com.prabh.ipotracker.domain.model.TimelineEvent
import com.prabh.ipotracker.domain.repository.CompanyRepository
import com.prabh.ipotracker.domain.repository.FinancialsRepository
import com.prabh.ipotracker.domain.repository.GmpRepository
import com.prabh.ipotracker.domain.repository.IpoRepository
import com.prabh.ipotracker.domain.repository.NewsRepository
import com.prabh.ipotracker.domain.repository.WatchlistRepository
import com.prabh.ipotracker.domain.usecase.CalculateIpoReturnsUseCase
import com.prabh.ipotracker.domain.usecase.IpoCalculation
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Sections of the detail screen. */
enum class DetailTab(val title: String) {
    OVERVIEW("Overview"),
    SUBSCRIPTION("Subscription"),
    GMP("GMP"),
    FINANCIALS("Financials"),
    NEWS("News"),
}

data class IpoDetailUiState(
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val selectedTab: DetailTab = DetailTab.OVERVIEW,
    val ipo: Ipo? = null,
    val timeline: List<TimelineEvent> = emptyList(),
    val subscription: SubscriptionSnapshot? = null,
    val subscriptionHistory: List<SubscriptionSnapshot> = emptyList(),
    val demandCurve: List<DemandPoint> = emptyList(),
    val documents: List<IpoDocument> = emptyList(),
    val gmp: GmpQuote? = null,
    val gmpHistory: List<GmpQuote> = emptyList(),
    val gmpError: AppError? = null,
    /** True while the on-demand GMP fetch is in flight. */
    val isGmpLoading: Boolean = false,
    val isGmpConfigured: Boolean = false,
    val gmpProviderName: String = "",
    val gmpProviderUrl: String? = null,
    val gmpCoverageNote: String? = null,
    val financials: Financials? = null,
    val financialsError: AppError? = null,
    val profile: CompanyProfile? = null,
    val profileError: AppError? = null,
    val news: List<NewsArticle> = emptyList(),
    val newsProviderName: String = "",
    val isWatched: Boolean = false,
    val error: AppError? = null,
    /** Lot count driving the inline "what would this cost me" panel. */
    val calculatorLots: Int = 1,
    val calculation: IpoCalculation? = null,
) {
    val gmpTrend: GmpTrend get() = GmpTrend.of(gmpHistory)
}

/** Detail screen state. */
class IpoDetailViewModel(
    private val symbol: String,
    private val ipoRepository: IpoRepository,
    private val gmpRepository: GmpRepository,
    private val financialsRepository: FinancialsRepository,
    private val companyRepository: CompanyRepository,
    private val newsRepository: NewsRepository,
    private val watchlistRepository: WatchlistRepository,
    private val calculateReturns: CalculateIpoReturnsUseCase,
) : ViewModel() {

    private val selectedTab = MutableStateFlow(DetailTab.OVERVIEW)
    private val refreshing = MutableStateFlow(false)
    private val loading = MutableStateFlow(true)
    private val lots = MutableStateFlow(1)

    /** GMP is fetched on demand, not on screen entry. */
    private val gmpLoading = MutableStateFlow(false)

    /** Whether the user has opened the GMP tab in this screen's lifetime. */
    private var gmpRequested = false

    private val errors = MutableStateFlow(DetailErrors())

    private data class DetailErrors(
        val general: AppError? = null,
        val gmp: AppError? = null,
        val financials: AppError? = null,
        val profile: AppError? = null,
    )

    private val coreData = combine(
        ipoRepository.observe(symbol),
        ipoRepository.observeSubscription(symbol),
        ipoRepository.observeSubscriptionHistory(symbol),
        ipoRepository.observeDemandCurve(symbol),
        ipoRepository.observeDocuments(symbol),
    ) { ipo, subscription, history, demand, documents ->
        CoreData(ipo, subscription, history, demand, documents)
    }

    private data class CoreData(
        val ipo: Ipo?,
        val subscription: SubscriptionSnapshot?,
        val history: List<SubscriptionSnapshot>,
        val demand: List<DemandPoint>,
        val documents: List<IpoDocument>,
    )

    private val marketData = combine(
        gmpRepository.observeLatest(symbol),
        gmpRepository.observeHistory(symbol),
        financialsRepository.observe(symbol),
        companyRepository.observeProfile(symbol),
        newsRepository.observe(symbol),
    ) { gmp, gmpHistory, financials, profile, news ->
        MarketData(gmp, gmpHistory, financials, profile, news)
    }

    private data class MarketData(
        val gmp: GmpQuote?,
        val gmpHistory: List<GmpQuote>,
        val financials: Financials?,
        val profile: CompanyProfile?,
        val news: List<NewsArticle>,
    )

    val uiState: StateFlow<IpoDetailUiState> = combine(
        coreData,
        marketData,
        watchlistRepository.isWatched(symbol),
        combine(
            selectedTab,
            refreshing,
            loading,
            lots,
            gmpLoading,
        ) { tab, isRefreshing, isLoading, lotCount, isGmpLoading ->
            ScreenState(tab, isRefreshing, isLoading, lotCount, isGmpLoading)
        },
        errors,
    ) { core, market, watched, screen, currentErrors ->

        val calculation = core.ipo?.let { ipo ->
            calculateReturns(
                ipo = ipo,
                lots = screen.lots,
                // Only projects an outcome when a provider actually supplied a premium.
                gmpPerShare = market.gmp?.gmp,
            )
        }

        IpoDetailUiState(
            isLoading = screen.isLoading && core.ipo == null,
            isRefreshing = screen.isRefreshing,
            selectedTab = screen.tab,
            ipo = core.ipo,
            timeline = core.ipo?.let { IpoTimeline.build(it) }.orEmpty(),
            subscription = core.subscription,
            subscriptionHistory = core.history,
            demandCurve = core.demand,
            documents = core.documents,
            gmp = market.gmp,
            gmpHistory = market.gmpHistory,
            gmpError = currentErrors.gmp,
            isGmpLoading = screen.isGmpLoading,
            isGmpConfigured = gmpRepository.isProviderConfigured,
            gmpProviderName = gmpRepository.providerName,
            gmpProviderUrl = gmpRepository.providerUrl,
            gmpCoverageNote = gmpRepository.coverageNote,
            financials = market.financials,
            financialsError = currentErrors.financials,
            profile = market.profile,
            profileError = currentErrors.profile,
            news = market.news,
            newsProviderName = newsRepository.providerName,
            isWatched = watched,
            error = currentErrors.general,
            calculatorLots = screen.lots,
            calculation = calculation,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = IpoDetailUiState(),
    )

    private data class ScreenState(
        val tab: DetailTab,
        val isRefreshing: Boolean,
        val isLoading: Boolean,
        val lots: Int,
        val isGmpLoading: Boolean,
    )

    init {
        load(force = false)
    }

    fun refresh() {
        load(force = true)
        // Only re-pull GMP if the user has actually looked at it.
        if (gmpRequested) loadGmp(force = true)
    }

    /** Fans out to the sources the screen needs immediately. */
    private fun load(force: Boolean) {
        viewModelScope.launch {
            refreshing.value = true

            when (val result = ipoRepository.refreshDetail(symbol, force = force)) {
                is Outcome.Success -> errors.value = errors.value.copy(general = null)
                is Outcome.Failure -> errors.value = errors.value.copy(general = result.error)
            }

            val companyName = ipoRepository.observe(symbol).first()?.companyName ?: symbol

            launch {
                val outcome = financialsRepository.refresh(symbol, force = force)
                errors.value = errors.value.copy(financials = outcome.errorOrNull)
            }
            launch {
                val outcome = companyRepository.refreshProfile(symbol, force = force)
                errors.value = errors.value.copy(profile = outcome.errorOrNull)
            }
            launch {
                newsRepository.refresh(symbol, companyName, force = force)
            }

            refreshing.value = false
            loading.value = false
        }
    }

    /** Fetches the premium on demand. */
    private fun loadGmp(force: Boolean) {
        if (gmpLoading.value) return
        if (gmpRequested && !force) return

        gmpRequested = true
        viewModelScope.launch {
            gmpLoading.value = true
            val outcome = gmpRepository.refresh(symbol, force = force)
            errors.value = errors.value.copy(gmp = outcome.errorOrNull)
            gmpLoading.value = false
        }
    }

    fun selectTab(tab: DetailTab) {
        selectedTab.value = tab
        // The one tab whose data is not fetched up front.
        if (tab == DetailTab.GMP) loadGmp(force = false)
    }

    fun setLots(value: Int) {
        lots.value = value.coerceAtLeast(1)
    }

    fun toggleWatch() {
        viewModelScope.launch { watchlistRepository.toggle(symbol) }
    }

    /** Largest application that still counts as retail, for the calculator's shortcut. */
    fun maxRetailLots(): Int? = uiState.value.ipo?.let { calculateReturns.maxRetailLots(it) }

    /** The registrar's own allotment-status page, when we can identify the registrar. */
    val allotmentUrl: String?
        get() = Registrar.identify(uiState.value.ipo?.registrarName)?.portalUrl
}
