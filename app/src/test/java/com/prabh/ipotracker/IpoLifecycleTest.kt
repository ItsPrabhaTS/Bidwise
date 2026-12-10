package com.prabh.ipotracker

import com.prabh.ipotracker.domain.model.Ipo
import com.prabh.ipotracker.domain.model.IpoStatus
import com.prabh.ipotracker.domain.model.IpoTimeline
import com.prabh.ipotracker.domain.model.PriceBand
import com.prabh.ipotracker.domain.model.TimelineStage
import com.prabh.ipotracker.domain.usecase.CalculateIpoReturnsUseCase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** Lifecycle and money maths. */
class IpoLifecycleTest {

    private val today = LocalDate.of(2026, 7, 27)

    private fun ipo(
        open: LocalDate? = null,
        close: LocalDate? = null,
        listing: LocalDate? = null,
        lotSize: Int? = 110,
        band: PriceBand = PriceBand(120.0, 127.0),
    ) = Ipo(
        symbol = "TEST",
        companyName = "Test Limited",
        openDate = open,
        closeDate = close,
        listingDate = listing,
        lotSize = lotSize,
        priceBand = band,
    )

    // --- Status --------------------------------------------------------------

    @Test
    fun `an issue closing today is distinguished from a merely open one`() {
        val closing = ipo(open = today.minusDays(4), close = today)
        assertEquals(IpoStatus.CLOSING_TODAY, closing.deriveStatus(today))

        val open = ipo(open = today.minusDays(1), close = today.plusDays(2))
        assertEquals(IpoStatus.OPEN, open.deriveStatus(today))
    }

    @Test
    fun `a listed issue is never reported as closed`() {
        // Listing must be checked before the close date, or every listed issue regresses.
        val listed = ipo(
            open = today.minusDays(10),
            close = today.minusDays(6),
            listing = today.minusDays(2),
        )
        assertEquals(IpoStatus.LISTED, listed.deriveStatus(today))
    }

    @Test
    fun `an issue between close and listing sits in allotment`() {
        val allotting = ipo(open = today.minusDays(5), close = today.minusDays(1))
        assertEquals(IpoStatus.ALLOTMENT, allotting.deriveStatus(today))
    }

    @Test
    fun `an issue opening later is upcoming`() {
        val upcoming = ipo(open = today.plusDays(3), close = today.plusDays(6))
        assertEquals(IpoStatus.UPCOMING, upcoming.deriveStatus(today))
    }

    @Test
    fun `listing day is called out separately`() {
        val listing = ipo(
            open = today.minusDays(8),
            close = today.minusDays(4),
            listing = today,
        )
        assertEquals(IpoStatus.LISTING_TODAY, listing.deriveStatus(today))
    }

    @Test
    fun `an issue with no dates is unknown rather than guessed`() {
        assertEquals(IpoStatus.UNKNOWN, ipo().deriveStatus(today))
    }

    // --- Timeline ------------------------------------------------------------

    @Test
    fun `derived timeline stages are flagged as estimates`() {
        val events = IpoTimeline.build(
            ipo(open = today.minusDays(4), close = today),
            today,
        )

        val open = events.first { it.stage == TimelineStage.OPEN }
        val allotment = events.first { it.stage == TimelineStage.ALLOTMENT }

        // Open and close are published by the exchange; allotment is inferred from T+3.
        assertFalse(open.isEstimated)
        assertTrue(allotment.isEstimated)
    }

    @Test
    fun `a published listing date is not marked as an estimate`() {
        val events = IpoTimeline.build(
            ipo(
                open = today.minusDays(8),
                close = today.minusDays(4),
                listing = today.minusDays(1),
            ),
            today,
        )
        val listing = events.first { it.stage == TimelineStage.LISTING }
        assertFalse(listing.isEstimated)
        assertEquals(today.minusDays(1), listing.date)
    }

    // --- Calculator ----------------------------------------------------------

    @Test
    fun `sizes an application from lot size and the upper band`() {
        val result = CalculateIpoReturnsUseCase().invoke(ipo(), lots = 2)!!

        assertEquals(220, result.totalShares)
        assertEquals(127.0, result.pricePerShare, 0.001)
        assertEquals(27_940.0, result.investment, 0.001)
    }

    @Test
    fun `omits the projection entirely when no premium is supplied`() {
        val result = CalculateIpoReturnsUseCase().invoke(ipo(), lots = 1)!!

        // Without a GMP provider the app must not invent an expected listing price.
        assertFalse(result.hasProjection)
        assertNull(result.expectedListingPrice)
        assertNull(result.estimatedProfit)
        assertNull(result.roiPercent)
    }

    @Test
    fun `projects profit and ROI once a premium is available`() {
        val result = CalculateIpoReturnsUseCase()
            .invoke(ipo(), lots = 1, gmpPerShare = 25.0)!!

        assertEquals(152.0, result.expectedListingPrice!!, 0.001)
        assertEquals(110 * 25.0, result.estimatedProfit!!, 0.001)
        assertEquals(19.685, result.roiPercent!!, 0.01)
    }

    @Test
    fun `flags an application that crosses the retail ceiling`() {
        val useCase = CalculateIpoReturnsUseCase()
        val maxLots = useCase.maxRetailLots(ipo())!!

        assertFalse(useCase.invoke(ipo(), lots = maxLots)!!.exceedsRetailLimit)
        assertTrue(useCase.invoke(ipo(), lots = maxLots + 1)!!.exceedsRetailLimit)
    }

    @Test
    fun `returns null when the lot size has not been published`() {
        assertNull(CalculateIpoReturnsUseCase().invoke(ipo(lotSize = null), lots = 1))
    }
}
