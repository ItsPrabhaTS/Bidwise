package com.prabh.ipotracker.domain.usecase

import com.prabh.ipotracker.domain.model.Ipo
import com.prabh.ipotracker.domain.model.IpoTimeline
import com.prabh.ipotracker.domain.model.TimelineStage
import java.time.LocalDate
import java.time.YearMonth

/** What is happening to one IPO on one calendar day. */
data class CalendarEvent(
    val date: LocalDate,
    val stage: TimelineStage,
    val symbol: String,
    val companyName: String,
    val isEstimated: Boolean,
)

/** Turns the IPO list into a day-indexed map for the calendar screen. */
class BuildIpoCalendarUseCase {

    private val visibleStages = setOf(
        TimelineStage.OPEN,
        TimelineStage.CLOSE,
        TimelineStage.ALLOTMENT,
        TimelineStage.LISTING,
    )

    operator fun invoke(ipos: List<Ipo>, month: YearMonth): Map<LocalDate, List<CalendarEvent>> {
        val events = mutableListOf<CalendarEvent>()

        ipos.forEach { ipo ->
            IpoTimeline.build(ipo).forEach { event ->
                val date = event.date ?: return@forEach
                if (event.stage !in visibleStages) return@forEach
                if (YearMonth.from(date) != month) return@forEach

                events += CalendarEvent(
                    date = date,
                    stage = event.stage,
                    symbol = ipo.symbol,
                    companyName = ipo.companyName,
                    isEstimated = event.isEstimated,
                )
            }
        }

        return events
            .groupBy { it.date }
            .mapValues { (_, dayEvents) -> dayEvents.sortedBy { it.stage.ordinal } }
            .toSortedMap()
    }

    /** Months that contain at least one event, so the pager knows its useful range. */
    fun activeMonths(ipos: List<Ipo>): List<YearMonth> =
        ipos.flatMap { ipo -> listOfNotNull(ipo.openDate, ipo.closeDate, ipo.listingDate) }
            .map { YearMonth.from(it) }
            .distinct()
            .sorted()
}
