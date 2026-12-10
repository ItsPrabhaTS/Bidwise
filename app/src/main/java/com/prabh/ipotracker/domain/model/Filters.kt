package com.prabh.ipotracker.domain.model

import com.prabh.ipotracker.core.util.DateUtils
import java.time.LocalDate

/** The home-screen tabs, in display order. */
enum class IpoTab {
    ALL,
    GMP,
    UPCOMING,
    OPEN,
    CLOSING_TODAY,
    ALLOTMENT,
    LISTING_TODAY,
    LISTED,
    SME,
    MAINBOARD;

    val title: String
        get() = when (this) {
            ALL -> "All"
            GMP -> "GMP"
            UPCOMING -> "Upcoming"
            OPEN -> "Open"
            CLOSING_TODAY -> "Closing today"
            ALLOTMENT -> "Allotment"
            LISTING_TODAY -> "Listing today"
            LISTED -> "Listed"
            SME -> "SME"
            MAINBOARD -> "Mainboard"
        }

    fun matches(ipo: Ipo, today: LocalDate = DateUtils.today(), hasGmp: Boolean = false): Boolean {
        val status = ipo.deriveStatus(today)
        return when (this) {
            ALL -> true
            GMP -> hasGmp
            UPCOMING -> status == IpoStatus.UPCOMING
            OPEN -> status == IpoStatus.OPEN || status == IpoStatus.CLOSING_TODAY
            CLOSING_TODAY -> status == IpoStatus.CLOSING_TODAY
            ALLOTMENT -> status == IpoStatus.ALLOTMENT
            LISTING_TODAY -> status == IpoStatus.LISTING_TODAY
            LISTED -> status == IpoStatus.LISTED
            SME -> ipo.board == IpoBoard.SME
            MAINBOARD -> ipo.board == IpoBoard.MAINBOARD
        }
    }
}

enum class SortOption {
    RELEVANCE,
    OPEN_DATE,
    CLOSE_DATE,
    LISTING_DATE,
    SUBSCRIPTION,
    ISSUE_SIZE,
    NAME;

    val label: String
        get() = when (this) {
            RELEVANCE -> "Most relevant"
            OPEN_DATE -> "Opening date"
            CLOSE_DATE -> "Closing date"
            LISTING_DATE -> "Listing date"
            SUBSCRIPTION -> "Subscription"
            ISSUE_SIZE -> "Issue size"
            NAME -> "Company name"
        }
}

/** User-chosen filters. */
data class IpoFilter(
    val boards: Set<IpoBoard> = emptySet(),
    val statuses: Set<IpoStatus> = emptySet(),
    val minPrice: Double? = null,
    val maxPrice: Double? = null,
    val minSubscription: Double? = null,
    val query: String = "",
) {
    val isActive: Boolean
        get() = boards.isNotEmpty() || statuses.isNotEmpty() || minPrice != null ||
            maxPrice != null || minSubscription != null

    val activeCount: Int
        get() = listOfNotNull(
            boards.takeIf { it.isNotEmpty() },
            statuses.takeIf { it.isNotEmpty() },
            minPrice,
            maxPrice,
            minSubscription,
        ).size

    fun matches(ipo: Ipo, today: LocalDate = DateUtils.today()): Boolean {
        if (boards.isNotEmpty() && ipo.board !in boards) return false
        if (statuses.isNotEmpty() && ipo.deriveStatus(today) !in statuses) return false

        val price = ipo.priceBand.upper ?: ipo.issuePrice
        if (minPrice != null && (price == null || price < minPrice)) return false
        if (maxPrice != null && (price == null || price > maxPrice)) return false

        if (minSubscription != null) {
            val subscription = ipo.overallSubscription ?: return false
            if (subscription < minSubscription) return false
        }

        if (query.isNotBlank()) {
            val needle = query.trim().lowercase()
            val haystack = "${ipo.companyName} ${ipo.symbol}".lowercase()
            if (!haystack.contains(needle)) return false
        }
        return true
    }
}

/** Default ordering for [SortOption.RELEVANCE]: what an investor needs to act on first. */
object IpoSorting {

    private fun relevanceRank(ipo: Ipo, today: LocalDate): Int = when (ipo.deriveStatus(today)) {
        IpoStatus.CLOSING_TODAY -> 0
        IpoStatus.OPEN -> 1
        IpoStatus.UPCOMING -> 2
        IpoStatus.LISTING_TODAY -> 3
        IpoStatus.ALLOTMENT -> 4
        IpoStatus.CLOSED -> 5
        IpoStatus.LISTED -> 6
        IpoStatus.UNKNOWN -> 7
    }

    fun sort(
        items: List<Ipo>,
        option: SortOption,
        today: LocalDate = DateUtils.today(),
    ): List<Ipo> = when (option) {
        SortOption.RELEVANCE -> items.sortedWith(
            compareBy<Ipo> { relevanceRank(it, today) }
                .thenBy { it.closeDate ?: LocalDate.MAX }
                .thenBy { it.companyName },
        )
        // Nulls sort last in every date ordering: an issue with no published date should never
        // displace one that has a real date.
        SortOption.OPEN_DATE -> items.sortedWith(
            compareBy<Ipo> { it.openDate ?: LocalDate.MAX }.thenBy { it.companyName },
        )
        SortOption.CLOSE_DATE -> items.sortedWith(
            compareBy<Ipo> { it.closeDate ?: LocalDate.MAX }.thenBy { it.companyName },
        )
        SortOption.LISTING_DATE -> items.sortedWith(
            compareByDescending<Ipo> { it.listingDate ?: LocalDate.MIN }.thenBy { it.companyName },
        )
        SortOption.SUBSCRIPTION -> items.sortedWith(
            compareByDescending<Ipo> { it.overallSubscription ?: -1.0 }.thenBy { it.companyName },
        )
        SortOption.ISSUE_SIZE -> items.sortedWith(
            compareByDescending<Ipo> { it.issueSizeShares ?: -1L }.thenBy { it.companyName },
        )
        SortOption.NAME -> items.sortedBy { it.companyName.lowercase() }
    }
}
