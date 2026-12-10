package com.prabh.ipotracker.domain.model

import com.prabh.ipotracker.core.util.DateUtils
import java.time.LocalDate

enum class TimelineStage {
    OPEN,
    CLOSE,
    ALLOTMENT,
    REFUND,
    DEMAT_CREDIT,
    LISTING;

    val label: String
        get() = when (this) {
            OPEN -> "Issue opens"
            CLOSE -> "Issue closes"
            ALLOTMENT -> "Basis of allotment"
            REFUND -> "Refund initiation"
            DEMAT_CREDIT -> "Shares in demat"
            LISTING -> "Listing"
        }
}

/** One row of the IPO timeline. */
data class TimelineEvent(
    val stage: TimelineStage,
    val date: LocalDate?,
    val isEstimated: Boolean,
    val isComplete: Boolean,
)

object IpoTimeline {

    /** Builds the six-stage timeline for an issue. */
    fun build(ipo: Ipo, today: LocalDate = DateUtils.today()): List<TimelineEvent> {
        val close = ipo.closeDate

        // A published date always wins.
        val allotment = ipo.allotmentDate ?: close?.let { DateUtils.addWorkingDays(it, 1) }
        val allotmentIsEstimated = ipo.allotmentDate == null

        val refund = ipo.refundDate ?: close?.let { DateUtils.addWorkingDays(it, 2) }
        val refundIsEstimated = ipo.refundDate == null

        val demat = ipo.dematCreditDate ?: close?.let { DateUtils.addWorkingDays(it, 2) }
        val dematIsEstimated = ipo.dematCreditDate == null

        val publishedListing = ipo.listingDate
        val estimatedListing = close?.let { DateUtils.addWorkingDays(it, 3) }

        return listOf(
            TimelineEvent(
                stage = TimelineStage.OPEN,
                date = ipo.openDate,
                isEstimated = false,
                isComplete = ipo.openDate?.let { !it.isAfter(today) } == true,
            ),
            TimelineEvent(
                stage = TimelineStage.CLOSE,
                date = close,
                isEstimated = false,
                isComplete = close?.let { it.isBefore(today) } == true,
            ),
            TimelineEvent(
                stage = TimelineStage.ALLOTMENT,
                date = allotment,
                isEstimated = allotmentIsEstimated,
                isComplete = allotment?.let { !it.isAfter(today) } == true,
            ),
            TimelineEvent(
                stage = TimelineStage.REFUND,
                date = refund,
                isEstimated = refundIsEstimated,
                isComplete = refund?.let { !it.isAfter(today) } == true,
            ),
            TimelineEvent(
                stage = TimelineStage.DEMAT_CREDIT,
                date = demat,
                isEstimated = dematIsEstimated,
                isComplete = demat?.let { !it.isAfter(today) } == true,
            ),
            TimelineEvent(
                stage = TimelineStage.LISTING,
                date = publishedListing ?: estimatedListing,
                isEstimated = publishedListing == null,
                isComplete = (publishedListing ?: estimatedListing)
                    ?.let { !it.isAfter(today) } == true,
            ),
        )
    }
}
