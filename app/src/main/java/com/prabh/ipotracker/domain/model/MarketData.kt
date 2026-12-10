package com.prabh.ipotracker.domain.model

import java.time.Instant
import java.time.LocalDate

/** A Grey Market Premium reading. */
data class GmpQuote(
    val symbol: String,
    val gmp: Double?,
    val kostak: Double?,
    val subjectToSauda: Double?,
    val source: String,
    val observedAt: Instant,
    val observedOn: LocalDate,
) {
    /** Band price plus premium - an expectation, not a forecast. */
    fun expectedListingPrice(issuePrice: Double?): Double? {
        val premium = gmp ?: return null
        val base = issuePrice ?: return null
        return base + premium
    }

    fun expectedListingGainPercent(issuePrice: Double?): Double? {
        val premium = gmp ?: return null
        val base = issuePrice?.takeIf { it > 0.0 } ?: return null
        return (premium / base) * 100.0
    }
}

/** One day of a premium series, with how far it moved from the reading before it. */
data class GmpDay(val quote: GmpQuote, val change: Double?)

/**
 * One issue's grey market series and the figures read off it: today's premium, its move since the
 * previous reading, and the range it has traded in.
 */
data class GmpTrend(val readings: List<GmpQuote>) {

    val latest: GmpQuote? get() = readings.lastOrNull()

    val previous: GmpQuote? get() = readings.getOrNull(readings.size - 2)

    /** Change since the previous reading; null when there is only one. */
    val change: Double?
        get() {
            val now = latest?.gmp ?: return null
            val before = previous?.gmp ?: return null
            return now - before
        }

    val low: Double? get() = readings.mapNotNull { it.gmp }.minOrNull()

    val high: Double? get() = readings.mapNotNull { it.gmp }.maxOrNull()

    /** Newest first - the order a day-wise table is read in. */
    val days: List<GmpDay>
        get() = readings.mapIndexed { index, quote ->
            val before = readings.getOrNull(index - 1)?.gmp
            GmpDay(quote, change = before?.let { quote.gmp?.minus(it) })
        }.asReversed()

    companion object {
        fun of(history: List<GmpQuote>): GmpTrend =
            GmpTrend(history.filter { it.gmp != null }.sortedBy { it.observedOn })
    }
}

/** A single financial reporting period. */
data class FinancialPeriod(
    val label: String,
    val periodEnd: LocalDate?,
    val revenue: Double?,
    val profitAfterTax: Double?,
    val totalAssets: Double?,
    val totalLiabilities: Double?,
    val netWorth: Double?,
    val earningsPerShare: Double?,
    val returnOnEquityPercent: Double?,
    val priceToEarnings: Double?,
)

data class Financials(
    val symbol: String,
    val periods: List<FinancialPeriod>,
    val source: String,
    val fetchedAt: Instant,
)

/** Company background. */
data class CompanyProfile(
    val symbol: String,
    val description: String?,
    val industry: String?,
    val businessModel: String?,
    val promoters: List<String>,
    val website: String?,
    val registeredOffice: String?,
    val foundedYear: Int?,
    val logoUrl: String?,
    val strengths: List<String>,
    val risks: List<String>,
    val source: String,
    val fetchedAt: Instant,
)

enum class DocumentType {
    DRHP,
    RHP,
    PROSPECTUS,
    ANCHOR_ALLOCATION,
    PRICE_BASIS,
    APPLICATION_FORM,
    BIDDING_CENTRES,
    OTHER;

    val label: String
        get() = when (this) {
            DRHP -> "Draft Red Herring Prospectus"
            RHP -> "Red Herring Prospectus"
            PROSPECTUS -> "Prospectus"
            ANCHOR_ALLOCATION -> "Anchor allocation report"
            PRICE_BASIS -> "Basis of issue price"
            APPLICATION_FORM -> "Sample application form"
            BIDDING_CENTRES -> "Bidding centres"
            OTHER -> "Document"
        }
}

/** A downloadable filing. */
data class IpoDocument(
    val symbol: String,
    val type: DocumentType,
    val title: String,
    val url: String,
) {
    val isPdf: Boolean get() = url.substringBefore('?').endsWith(".pdf", ignoreCase = true)
    val isArchive: Boolean get() = url.substringBefore('?').endsWith(".zip", ignoreCase = true)
}

data class NewsArticle(
    val id: String,
    val symbol: String,
    val title: String,
    val sourceName: String?,
    val url: String,
    val publishedAt: Instant?,
    val snippet: String?,
)

/** A saved IPO plus the reminders the user asked for. */
data class WatchlistEntry(
    val symbol: String,
    val addedAt: Instant,
    val notifyOnOpen: Boolean = true,
    val notifyOnClose: Boolean = true,
    val notifyOnAllotment: Boolean = true,
    val notifyOnListing: Boolean = true,
)
