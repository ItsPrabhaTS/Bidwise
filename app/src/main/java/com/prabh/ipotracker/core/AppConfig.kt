package com.prabh.ipotracker.core

import com.prabh.ipotracker.BuildConfig
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes

/** Every tunable constant the app relies on, in one place. */
object AppConfig {

    object Nse {
        const val BASE_URL = "https://www.nseindia.com"

        /** Hit once to obtain the cookies the JSON endpoints require. */
        const val BOOTSTRAP_PATH = "/market-data/all-upcoming-issues-ipo"

        const val CURRENT_ISSUES = "/api/ipo-current-issue"
        const val UPCOMING_ISSUES = "/api/all-upcoming-issues"
        const val PAST_ISSUES = "/api/public-past-issues"
        const val IPO_DETAIL = "/api/ipo-detail"
        const val ACTIVE_CATEGORY = "/api/ipo-active-category"

        /** NSE serves these endpoints to browsers. */
        const val USER_AGENT =
            "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 (KHTML, like Gecko) " +
                "Chrome/120.0.0.0 Mobile Safari/537.36"

        /** Session cookies are re-seeded after this long, or immediately after a 401/403. */
        val SESSION_TTL: Duration = 12.minutes
    }

    /** FinAPI - a public, keyless aggregator of Indian IPO data. */
    object FinApi {
        const val BASE_URL = "https://finapi.upvaly.com"
        const val IPO_LIST = "/api/ipo"

        /** GMP is republished through the day; the rest of the payload changes rarely. */
        val CACHE_TTL: Duration = 20.minutes
    }

    /** gmptoday.in - the median grey market premium across the public GMP trackers. */
    object GmpToday {
        const val FEED_URL = "https://gmptoday.in/api/gmp.json"
        const val SITE_URL = "https://gmptoday.in"
        const val SOURCE = "gmptoday.in"

        /** Collapses the burst of calls when several screens ask at once. */
        val MEMO_TTL: Duration = 15.minutes
    }

    /** IPO Guru - GMP for every open and upcoming issue, mainboard and SME, in one call. */
    object IpoGuru {
        const val GMP_URL = "https://www.ipoguru.in/api/v2/gmp"
        const val SITE_URL = "https://www.ipoguru.in/"
        const val SOURCE = "IPO Guru"

        /** Free key sign-up. */
        const val KEY_URL = "https://www.ipoguru.in/ipo-gmp-details-developer-api"

        /**
         * From local.properties, for the developer's own debug builds. Release builds blank it, so
         * a published APK carries no key; users paste their own in Settings.
         */
        val bundledApiKey: String get() = BuildConfig.IPOGURU_API_KEY

        /** At most 8 requests a day, inside the free plan's 10. */
        val MIN_FETCH_INTERVAL: Duration = 3.hours
    }

    object News {
        /** Google News RSS is public and needs no key. */
        const val RSS_ENDPOINT = "https://news.google.com/rss/search"
        const val LOCALE_QUERY = "hl=en-IN&gl=IN&ceid=IN:en"
        const val MAX_ARTICLES = 25
    }

    /** Grey Market Premium has no official or public API anywhere. */
    object GmpProvider {
        val baseUrl: String get() = BuildConfig.GMP_PROVIDER_BASE_URL
        val apiKey: String get() = BuildConfig.GMP_PROVIDER_API_KEY
        val isConfigured: Boolean get() = baseUrl.isNotBlank()
    }

    /** Company fundamentals likewise have no free public API. */
    object FinancialsProvider {
        val baseUrl: String get() = BuildConfig.FINANCIALS_PROVIDER_BASE_URL
        val apiKey: String get() = BuildConfig.FINANCIALS_PROVIDER_API_KEY
        val isConfigured: Boolean get() = baseUrl.isNotBlank()
    }

    object Network {
        const val CONNECT_TIMEOUT_MS = 15_000L
        const val REQUEST_TIMEOUT_MS = 30_000L
        const val SOCKET_TIMEOUT_MS = 30_000L

        const val MAX_RETRIES = 3
        const val INITIAL_BACKOFF_MS = 800L
        const val MAX_BACKOFF_MS = 15_000L
        const val BACKOFF_MULTIPLIER = 2.0

        /** Politeness floor between two calls to the same host. */
        const val MIN_REQUEST_INTERVAL_MS = 350L
    }

    /** How long cached data stays fresh. */
    object Cache {
        val LIVE_IPO_LIST: Duration = 15.minutes
        val SUBSCRIPTION: Duration = 10.minutes
        val IPO_DETAIL: Duration = 6.hours
        val PAST_ISSUES: Duration = 24.hours
        val NEWS: Duration = 3.hours
        val GMP: Duration = 30.minutes
        val FINANCIALS: Duration = 24.hours

        /** Listed IPOs older than this are dropped from the local database. */
        const val RETENTION_DAYS = 400L
    }

    object Sync {
        const val PERIODIC_WORK_NAME = "ipo-periodic-sync"
        const val NOTIFICATION_WORK_NAME = "ipo-notification-check"
        val PERIODIC_INTERVAL: Duration = 3.hours

        /** How often the feed checks for stale data while it is on screen. */
        val FOREGROUND_CHECK_INTERVAL: Duration = 5.minutes
    }

    object DeepLink {
        const val SCHEME = "ipotracker"
        const val HOST = "ipo"
        fun forSymbol(symbol: String): String = "$SCHEME://$HOST/$symbol"
    }

    /** Registrar allotment-status endpoints. */
    object Registrar {

        object Kfin {
            /** Its issue list is compiled into the page's JS bundle. */
            const val PORTAL_URL = "https://ipostatus.kfintech.com/"
            const val QUERY_URL = "https://0uz601ms56.execute-api.ap-south-1.amazonaws.com/prod/api/query"
        }

        object Bigshare {
            /** Its issue list is the `ddlCompany` dropdown in this page's HTML. */
            const val PORTAL_URL = "https://ipo.bigshareonline.com/IPO_Status.html"
            const val QUERY_URL = "https://ipo.bigshareonline.com/Data.aspx/FetchIpodetails"
        }

        object Maashitla {
            /** A React app; it reads its issue list from this JSON endpoint. */
            const val ISSUES_URL = "https://api.maashitla.com/api/company-directory"

            /** `GET {CHECK_URL}/{company_slug}?pan=…` - the PAN travels in the query string. */
            const val CHECK_URL = "https://z1dpqsxxrj.execute-api.ap-south-1.amazonaws.com/prod/check"
        }

        /** Spacing between two lookups to one registrar. */
        const val MIN_REQUEST_INTERVAL_MS = 1_500L

        /** Registrars add and drop issues as allotments finalise; the list is cheap to re-read. */
        val ISSUE_LIST_TTL: Duration = 30.minutes

        /** Issues that closed longer ago than this are no longer offered for checking. */
        const val LOOKBACK_DAYS = 30L

        /** Longest the app will wait on a registrar's Retry-After before giving up. */
        const val MAX_RETRY_WAIT_MS = 45_000L
    }
}
