package com.prabh.ipotracker.domain.model

import com.prabh.ipotracker.core.util.DateUtils
import java.time.Instant
import java.time.LocalDate

/** Which segment the issue belongs to. */
enum class IpoBoard {
    MAINBOARD,
    SME,
    UNKNOWN;

    val label: String
        get() = when (this) {
            MAINBOARD -> "Mainboard"
            SME -> "SME"
            UNKNOWN -> "—"
        }
}

/** Lifecycle position of an issue. */
enum class IpoStatus {
    UPCOMING,
    OPEN,
    CLOSING_TODAY,
    CLOSED,
    ALLOTMENT,
    LISTING_TODAY,
    LISTED,
    UNKNOWN;

    val label: String
        get() = when (this) {
            UPCOMING -> "Upcoming"
            OPEN -> "Open"
            CLOSING_TODAY -> "Closing today"
            CLOSED -> "Closed"
            ALLOTMENT -> "Allotment"
            LISTING_TODAY -> "Listing today"
            LISTED -> "Listed"
            UNKNOWN -> "Unknown"
        }

    val isLive: Boolean get() = this == OPEN || this == CLOSING_TODAY
}

/** A price band. */
data class PriceBand(val min: Double?, val max: Double?) {
    val upper: Double? get() = max ?: min
    val isEmpty: Boolean get() = min == null && max == null
}

/** One IPO, assembled from the public exchange feed. */
data class Ipo(
    val symbol: String,
    val companyName: String,
    val board: IpoBoard = IpoBoard.UNKNOWN,
    val series: String? = null,

    val priceBand: PriceBand = PriceBand(null, null),
    val issuePrice: Double? = null,
    val faceValue: Double? = null,
    val lotSize: Int? = null,

    val issueSizeShares: Long? = null,
    val issueSizeText: String? = null,
    val issueType: String? = null,

    val openDate: LocalDate? = null,
    val closeDate: LocalDate? = null,
    val listingDate: LocalDate? = null,

    /** Published post-close milestones. */
    val allotmentDate: LocalDate? = null,
    val refundDate: LocalDate? = null,
    val dematCreditDate: LocalDate? = null,

    /** Issue economics in ₹ crore. */
    val totalIssueSizeCrore: Double? = null,
    val freshIssueCrore: Double? = null,
    val offerForSaleCrore: Double? = null,

    val logoUrl: String? = null,
    val detailsUrl: String? = null,

    val registrarName: String? = null,
    val registrarAddress: String? = null,
    val registrarContact: String? = null,
    val leadManagers: List<String> = emptyList(),
    val exchange: String? = null,

    val overallSubscription: Double? = null,
    val subscriptionUpdatedAt: String? = null,

    val lastUpdated: Instant = Instant.EPOCH,
) {

    /** `lotSize x upper band` - the smallest cheque a retail investor can write. */
    val minimumInvestment: Double?
        get() {
            val lots = lotSize ?: return null
            val price = priceBand.upper ?: issuePrice ?: return null
            return lots * price
        }

    val status: IpoStatus get() = deriveStatus(DateUtils.today())

    /** Resolves the lifecycle position for a given day. */
    fun deriveStatus(today: LocalDate): IpoStatus {
        val listing = listingDate
        val close = closeDate
        val open = openDate

        if (listing != null) {
            if (listing.isBefore(today)) return IpoStatus.LISTED
            if (listing == today) return IpoStatus.LISTING_TODAY
        }
        if (close != null) {
            if (close == today) return IpoStatus.CLOSING_TODAY
            if (close.isBefore(today)) {
                // Between close and listing the issue is in allotment/refund territory.
                return if (listing == null && close.plusDays(10).isBefore(today)) {
                    IpoStatus.CLOSED
                } else {
                    IpoStatus.ALLOTMENT
                }
            }
        }
        if (open != null) {
            if (open.isAfter(today)) return IpoStatus.UPCOMING
            if (!open.isAfter(today) && (close == null || !close.isBefore(today))) {
                return IpoStatus.OPEN
            }
        }
        return IpoStatus.UNKNOWN
    }

    /** Convenience for the calculator and comparison screens. */
    fun investmentFor(lots: Int, atPrice: Double? = null): Double? {
        val size = lotSize ?: return null
        val price = atPrice ?: priceBand.upper ?: issuePrice ?: return null
        return lots * size * price
    }
}
