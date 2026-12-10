package com.prabh.ipotracker

import com.prabh.ipotracker.data.mapper.toDocuments
import com.prabh.ipotracker.data.mapper.toIpo
import com.prabh.ipotracker.data.mapper.toSnapshot
import com.prabh.ipotracker.data.remote.finapi.FinApiIpoDto
import com.prabh.ipotracker.data.remote.finapi.FinApiIssueSizeDto
import com.prabh.ipotracker.data.remote.finapi.FinApiScheduleDto
import com.prabh.ipotracker.data.remote.finapi.FinApiSubscriptionDto
import com.prabh.ipotracker.data.remote.finapi.FinApiSubscriptionRowDto
import com.prabh.ipotracker.domain.model.DocumentType
import com.prabh.ipotracker.domain.model.InvestorCategory
import com.prabh.ipotracker.domain.model.IpoBoard
import com.prabh.ipotracker.domain.model.IpoTimeline
import com.prabh.ipotracker.domain.model.TimelineStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

/** Covers the aggregator feed's parsing. */
class FinApiParsingTest {

    private val now: Instant = Instant.parse("2026-07-27T10:00:00Z")

    // --- IPO mapping ---------------------------------------------------------

    private val indoMim = FinApiIpoDto(
        symbol = "INDOMIM",
        name = "Indo-MIM",
        type = "Mainboard",
        status = "LIVE",
        priceRange = "₹461 – ₹485",
        lotSize = "30",
        logoUrl = "https://zerodha.com/logo.png",
        exchanges = "BSE, NSE",
        drhpLink = "https://nsearchives.nseindia.com/INDOMIM_DRHP.pdf",
        rhpLink = "#",
        schedule = FinApiScheduleDto(
            startDate = "2026-07-23",
            endDate = "2026-07-27",
            listingDate = "2026-07-30",
            allotmentFinalization = "2026-07-28",
            refundInitiation = "2026-07-29",
            shareCredit = "2026-07-29",
        ),
        issueSize = FinApiIssueSizeDto(
            totalIssueSize = "3811.21",
            freshIssue = "499.10",
            offerForSale = "3311.21",
        ),
    )

    @Test
    fun `maps price band lot size and published schedule`() {
        val ipo = indoMim.toIpo(now)!!

        assertEquals("INDOMIM", ipo.symbol)
        assertEquals(IpoBoard.MAINBOARD, ipo.board)
        // The band uses an en dash, not a hyphen.
        assertEquals(461.0, ipo.priceBand.min!!, 0.001)
        assertEquals(485.0, ipo.priceBand.max!!, 0.001)
        assertEquals(30, ipo.lotSize)
        assertEquals(LocalDate.of(2026, 7, 28), ipo.allotmentDate)
        assertEquals(LocalDate.of(2026, 7, 29), ipo.refundDate)
        assertEquals(3811.21, ipo.totalIssueSizeCrore!!, 0.001)
        assertEquals(499.10, ipo.freshIssueCrore!!, 0.001)
    }

    @Test
    fun `treats a fixed-price issue as a band with equal ends`() {
        val ipo = indoMim.copy(priceRange = "₹95").toIpo(now)!!
        assertEquals(95.0, ipo.priceBand.min!!, 0.001)
        assertEquals(95.0, ipo.priceBand.max!!, 0.001)
    }

    @Test
    fun `classifies a social stock exchange listing as neither mainboard nor SME`() {
        assertEquals(IpoBoard.SME, indoMim.copy(type = "SME").toIpo(now)!!.board)
        assertEquals(IpoBoard.UNKNOWN, indoMim.copy(type = "SSE").toIpo(now)!!.board)
    }

    @Test
    fun `published schedule dates stop the timeline from estimating`() {
        val ipo = indoMim.toIpo(now)!!
        val events = IpoTimeline.build(ipo, LocalDate.of(2026, 7, 27))

        val allotment = events.first { it.stage == TimelineStage.ALLOTMENT }
        assertFalse(allotment.isEstimated)
        assertEquals(LocalDate.of(2026, 7, 28), allotment.date)
    }

    @Test
    fun `timeline still estimates when no schedule was published`() {
        val ipo = indoMim.copy(
            schedule = FinApiScheduleDto(startDate = "2026-07-23", endDate = "2026-07-27"),
        ).toIpo(now)!!

        val allotment = IpoTimeline.build(ipo, LocalDate.of(2026, 7, 27))
            .first { it.stage == TimelineStage.ALLOTMENT }
        assertTrue(allotment.isEstimated)
    }

    // --- Documents -----------------------------------------------------------

    @Test
    fun `skips placeholder filing links`() {
        val documents = indoMim.toDocuments()
        // rhpLink is "#", so only the DRHP should survive.
        assertEquals(1, documents.size)
        assertEquals(DocumentType.DRHP, documents.single().type)
        assertTrue(documents.single().isPdf)
    }

    @Test
    fun `emits nothing when both filing links are placeholders`() {
        assertTrue(indoMim.copy(drhpLink = "#", rhpLink = null).toDocuments().isEmpty())
    }

    // --- Subscription --------------------------------------------------------

    @Test
    fun `converts subscription rows and scales lakh figures to shares`() {
        val dto = FinApiSubscriptionDto(
            institutional = FinApiSubscriptionRowDto("156.83", "174.07", "1.11x"),
            nii = FinApiSubscriptionRowDto("117.63", "993.08", "8.44x"),
            retail = FinApiSubscriptionRowDto("274.46", "519.74", "1.89x"),
            total = FinApiSubscriptionRowDto("550.93", "1692.94", "3.07x"),
        )

        val snapshot = dto.toSnapshot("INDOMIM", now)!!

        assertEquals(3.07, snapshot.overallTimes!!, 0.001)
        val retail = snapshot.category(InvestorCategory.RETAIL)!!
        assertEquals(1.89, retail.times!!, 0.001)
        // "274.46" lakh shares reserved.
        assertEquals(27_446_000L, retail.sharesOffered)
    }

    @Test
    fun `returns no snapshot when every category is absent`() {
        assertNull(FinApiSubscriptionDto().toSnapshot("X", now))
    }
}
