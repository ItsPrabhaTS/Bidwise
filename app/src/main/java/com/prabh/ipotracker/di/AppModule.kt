package com.prabh.ipotracker.di

import com.prabh.ipotracker.core.AppConfig
import com.prabh.ipotracker.core.network.AndroidNetworkMonitor
import com.prabh.ipotracker.core.network.NetworkMonitor
import com.prabh.ipotracker.core.network.RateLimiter
import com.prabh.ipotracker.data.local.database.IpoDatabase
import com.prabh.ipotracker.data.local.preferences.PanRepositoryImpl
import com.prabh.ipotracker.data.local.preferences.SettingsRepositoryImpl
import com.prabh.ipotracker.data.mapper.NseIssueInfoParser
import com.prabh.ipotracker.data.remote.HttpClientFactory
import com.prabh.ipotracker.data.remote.finapi.FinApiClient
import com.prabh.ipotracker.data.remote.news.GoogleNewsRssProvider
import com.prabh.ipotracker.data.remote.nse.NseApi
import com.prabh.ipotracker.data.remote.provider.CompanyProfileProvider
import com.prabh.ipotracker.data.remote.provider.FinancialsProvider
import com.prabh.ipotracker.data.remote.provider.FixedGmpSource
import com.prabh.ipotracker.data.remote.provider.GmpSource
import com.prabh.ipotracker.data.remote.provider.GmpTodayProvider
import com.prabh.ipotracker.data.remote.provider.KeyedGmpSource
import com.prabh.ipotracker.data.remote.provider.HttpCompanyProfileProvider
import com.prabh.ipotracker.data.remote.provider.HttpFinancialsProvider
import com.prabh.ipotracker.data.remote.provider.HttpGmpProvider
import com.prabh.ipotracker.data.remote.provider.IpoGuruGmpProvider
import com.prabh.ipotracker.data.remote.provider.NewsProvider
import com.prabh.ipotracker.data.remote.provider.UnavailableCompanyProfileProvider
import com.prabh.ipotracker.data.remote.provider.UnavailableFinancialsProvider
import com.prabh.ipotracker.data.remote.registrar.BigshareClient
import com.prabh.ipotracker.data.remote.registrar.KfinClient
import com.prabh.ipotracker.data.remote.registrar.MaashitlaClient
import com.prabh.ipotracker.data.repository.AllotmentRepositoryImpl
import com.prabh.ipotracker.data.repository.CompanyRepositoryImpl
import com.prabh.ipotracker.data.repository.FinancialsRepositoryImpl
import com.prabh.ipotracker.data.repository.GmpRepositoryImpl
import com.prabh.ipotracker.data.repository.IpoRepositoryImpl
import com.prabh.ipotracker.data.repository.NewsRepositoryImpl
import com.prabh.ipotracker.data.repository.SearchHistoryRepositoryImpl
import com.prabh.ipotracker.data.repository.WatchlistRepositoryImpl
import com.prabh.ipotracker.domain.repository.AllotmentRepository
import com.prabh.ipotracker.domain.repository.CompanyRepository
import com.prabh.ipotracker.domain.repository.FinancialsRepository
import com.prabh.ipotracker.domain.repository.GmpRepository
import com.prabh.ipotracker.domain.repository.IpoRepository
import com.prabh.ipotracker.domain.repository.NewsRepository
import com.prabh.ipotracker.domain.repository.PanRepository
import com.prabh.ipotracker.domain.repository.SearchHistoryRepository
import com.prabh.ipotracker.domain.repository.SettingsRepository
import com.prabh.ipotracker.domain.repository.WatchlistRepository
import com.prabh.ipotracker.domain.usecase.BuildIpoCalendarUseCase
import com.prabh.ipotracker.domain.usecase.CalculateIpoReturnsUseCase
import com.prabh.ipotracker.notification.IpoNotifier
import com.prabh.ipotracker.sync.SyncScheduler
import com.prabh.ipotracker.ui.screens.allotment.AllotmentViewModel
import com.prabh.ipotracker.ui.screens.calculator.CalculatorViewModel
import com.prabh.ipotracker.ui.screens.calendar.CalendarViewModel
import com.prabh.ipotracker.ui.screens.compare.CompareViewModel
import com.prabh.ipotracker.ui.screens.detail.IpoDetailViewModel
import com.prabh.ipotracker.ui.screens.home.HomeViewModel
import com.prabh.ipotracker.ui.screens.search.SearchViewModel
import com.prabh.ipotracker.ui.screens.settings.SettingsViewModel
import com.prabh.ipotracker.ui.screens.watchlist.WatchlistViewModel
import io.ktor.client.HttpClient
import kotlinx.coroutines.flow.map
import org.koin.android.ext.koin.androidContext
import org.koin.androidx.viewmodel.dsl.viewModel
import org.koin.core.qualifier.named
import org.koin.dsl.module

/** Infrastructure: one HTTP client, one database, one network monitor for the process. */
val coreModule = module {

    single { HttpClientFactory.create() }

    single<NetworkMonitor> { AndroidNetworkMonitor(androidContext()) }

    single { RateLimiter(AppConfig.Network.MIN_REQUEST_INTERVAL_MS) }

    single { NseApi(client = get(), rateLimiter = get()) }

    // Shared so the list refresh, GMP provider and profile provider all reuse one memoised copy of
    // the aggregator's whole-dataset response.
    single { FinApiClient(client = get()) }

    single { NseIssueInfoParser() }

    // A separate, uncached client for allotment lookups: they carry the user's PAN, and KFin sends
    // it in a header on a URL that is otherwise identical for every PAN.
    single(named(REGISTRAR_HTTP_CLIENT)) { HttpClientFactory.create(cacheResponses = false) }
    single { KfinClient(client = get(named(REGISTRAR_HTTP_CLIENT))) }
    single { BigshareClient(client = get(named(REGISTRAR_HTTP_CLIENT))) }
    single { MaashitlaClient(client = get(named(REGISTRAR_HTTP_CLIENT))) }

    single { IpoDatabase.build(androidContext()) }

    single { get<IpoDatabase>().ipoDao() }
    single { get<IpoDatabase>().subscriptionDao() }
    single { get<IpoDatabase>().demandDao() }
    single { get<IpoDatabase>().documentDao() }
    single { get<IpoDatabase>().gmpDao() }
    single { get<IpoDatabase>().financialsDao() }
    single { get<IpoDatabase>().companyProfileDao() }
    single { get<IpoDatabase>().newsDao() }
    single { get<IpoDatabase>().watchlistDao() }
    single { get<IpoDatabase>().searchHistoryDao() }
    single { get<IpoDatabase>().syncMetadataDao() }
    single { get<IpoDatabase>().notificationLogDao() }

    single { IpoNotifier(androidContext()) }
    single { SyncScheduler(androidContext()) }
}

/** Data-source selection. */
val providerModule = module {

    // A developer-supplied licensed feed always wins. Otherwise IPO Guru with the user's key,
    // falling back to gmptoday.in's free sample.
    single<GmpSource> {
        if (AppConfig.GmpProvider.isConfigured) {
            FixedGmpSource(HttpGmpProvider(get()))
        } else {
            val client = get<HttpClient>()
            val issues = get<IpoRepository>().observeAll()
            KeyedGmpSource(
                savedKey = get<SettingsRepository>().settings.map { it.ipoGuruApiKey },
                bundledKey = AppConfig.IpoGuru.bundledApiKey,
                fallback = GmpTodayProvider(client = client, issues = issues),
                ipoGuru = { key -> IpoGuruGmpProvider(client = client, apiKey = key, issues = issues) },
            )
        }
    }

    // FinAPI's free tier no longer carries company descriptions, so without a configured provider
    // this is the honest "unavailable" implementation.
    single<CompanyProfileProvider> {
        if (AppConfig.FinancialsProvider.isConfigured) HttpCompanyProfileProvider(get())
        else UnavailableCompanyProfileProvider()
    }

    // Audited statements remain genuinely unavailable without a licensed source, so this one also
    // defaults to the honest "unavailable" implementation.
    single<FinancialsProvider> {
        if (AppConfig.FinancialsProvider.isConfigured) HttpFinancialsProvider(get())
        else UnavailableFinancialsProvider()
    }

    // News has a keyless public feed, so it is always available.
    single<NewsProvider> { GoogleNewsRssProvider(get()) }
}

val repositoryModule = module {

    single<IpoRepository> {
        IpoRepositoryImpl(
            api = get(),
            finApiClient = get(),
            ipoDao = get(),
            subscriptionDao = get(),
            demandDao = get(),
            documentDao = get(),
            syncMetadataDao = get(),
            notificationLogDao = get(),
            watchlistDao = get(),
            networkMonitor = get(),
            issueInfoParser = get(),
        )
    }

    single<GmpRepository> { GmpRepositoryImpl(get(), get(), get(), get()) }
    single<FinancialsRepository> { FinancialsRepositoryImpl(get(), get(), get()) }
    single<CompanyRepository> { CompanyRepositoryImpl(get(), get(), get()) }
    single<NewsRepository> { NewsRepositoryImpl(get(), get(), get()) }
    single<WatchlistRepository> { WatchlistRepositoryImpl(get()) }
    single<SearchHistoryRepository> { SearchHistoryRepositoryImpl(get()) }
    single<SettingsRepository> { SettingsRepositoryImpl(androidContext()) }
    single<PanRepository> { PanRepositoryImpl(androidContext()) }

    // Registrars that can be queried directly.
    single<AllotmentRepository> {
        AllotmentRepositoryImpl(
            clients = listOf(get<KfinClient>(), get<BigshareClient>(), get<MaashitlaClient>()),
        )
    }
}

val useCaseModule = module {
    factory { CalculateIpoReturnsUseCase() }
    factory { BuildIpoCalendarUseCase() }
}

val viewModelModule = module {

    viewModel { HomeViewModel(get(), get(), get(), get(), get()) }

    // Parameterised: the symbol comes from the navigation route.
    viewModel { (symbol: String) ->
        IpoDetailViewModel(
            symbol = symbol,
            ipoRepository = get(),
            gmpRepository = get(),
            financialsRepository = get(),
            companyRepository = get(),
            newsRepository = get(),
            watchlistRepository = get(),
            calculateReturns = get(),
        )
    }

    viewModel { CalendarViewModel(get(), get()) }
    viewModel { WatchlistViewModel(get(), get(), get()) }
    viewModel { CalculatorViewModel(get(), get(), get()) }
    viewModel { CompareViewModel(get(), get()) }
    viewModel { SearchViewModel(get(), get(), get()) }
    viewModel { SettingsViewModel(get(), get(), get(), get(), get()) }
    viewModel { AllotmentViewModel(get(), get(), get()) }
}

private const val REGISTRAR_HTTP_CLIENT = "registrar"

val appModules = listOf(
    coreModule,
    providerModule,
    repositoryModule,
    useCaseModule,
    viewModelModule,
)
