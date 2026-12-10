package com.prabh.ipotracker

import com.prabh.ipotracker.core.util.DateUtils
import com.prabh.ipotracker.core.util.Formatters
import com.prabh.ipotracker.data.mapper.NseIssueInfoParser
import com.prabh.ipotracker.data.remote.nse.NseIssueInfoDto
import com.prabh.ipotracker.data.remote.nse.NseTitleValueDto
import com.prabh.ipotracker.domain.model.InvestorCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** Covers the parsing that turns NSE's human-readable strings into typed data. */
class NseParsingTest {

    // --- Dates ---------------------------------------------------------------

    @Test
    fun `parses mixed-case month abbreviations from different endpoints`() {
        // The issue endpoints use "Jul"; public-past-issues uses "JUL".
        assertEquals(LocalDate.of(2026, 7, 23), DateUtils.parseNseDate("23-Jul-2026"))
        assertEquals(LocalDate.of(2026, 7, 24), DateUtils.parseNseDate("24-JUL-2026"))
    }

    @Test
    fun `treats placeholder values as absent rather than as a date`() {
        assertNull(DateUtils.parseNseDate("-"))
        assertNull(DateUtils.parseNseDate(""))
        assertNull(DateUtils.parseNseDate(null))
        assertNull(DateUtils.parseNseDate("NA"))
    }

    @Test
    fun `splits an issue period into open and close dates`() {
        val (open, close) = DateUtils.parseDateRange("23-Jul-2026 to 27-Jul-2026")
        assertEquals(LocalDate.of(2026, 7, 23), open)
        assertEquals(LocalDate.of(2026, 7, 27), close)
    }

    @Test
    fun `adding working days skips weekends`() {
        // Friday + 1 working day is Monday, not Saturday.
        val friday = LocalDate.of(2026, 7, 24)
        assertEquals(LocalDate.of(2026, 7, 27), DateUtils.addWorkingDays(friday, 1))
        assertEquals(LocalDate.of(2026, 7, 29), DateUtils.addWorkingDays(friday, 3))
    }

    // --- Numbers -------------------------------------------------------------

    @Test
    fun `extracts both ends of a price band from prose`() {
        val numbers = Formatters.extractNumbers("Rs. 120 to Rs. 127 per Equity Share")
        assertEquals(listOf(120.0, 127.0), numbers)
    }

    @Test
    fun `extracts a grouped number without splitting on the separators`() {
        val numbers = Formatters.extractNumbers("\"Rs. 2,00,000\"")
        assertEquals(listOf(200000.0), numbers)
    }

    @Test
    fun `builds a two-letter monogram ignoring corporate suffixes`() {
        assertEquals("XT", Formatters.monogram("Xtranet Technologies Limited"))
        assertEquals("LC", Formatters.monogram("Lohia Corp Limited"))
    }

    // --- Investor categories -------------------------------------------------

    @Test
    fun `maps exchange category labels onto investor categories`() {
        assertEquals(
            InvestorCategory.QIB,
            InvestorCategory.fromLabel("Qualified Institutional Buyers(QIBs)"),
        )
        assertEquals(
            InvestorCategory.RETAIL,
            InvestorCategory.fromLabel("Retail Individual Investors(RIIs)"),
        )
        assertEquals(InvestorCategory.TOTAL, InvestorCategory.fromLabel("Total"))
    }

    @Test
    fun `distinguishes the two NII sub-categories despite overlapping wording`() {
        // Both labels contain "more than", so ordering inside fromLabel matters.
        assertEquals(
            InvestorCategory.NII_SMALL,
            InvestorCategory.fromLabel(
                "Non Institutional Investors(Bid amount of more than Rs.2 lakhs and up to Rs.10 lakhs)",
            ),
        )
        assertEquals(
            InvestorCategory.NII_BIG,
            InvestorCategory.fromLabel(
                "Non Institutional Investors(Bid amount of more than Rs.10 lakhs)",
            ),
        )
    }

    // --- Issue information table --------------------------------------------

    @Test
    fun `reads terms registrar and filings out of the issue information table`() {
        val dto = NseIssueInfoDto(
            symbol = "XTRANET",
            dataList = listOf(
                NseTitleValueDto("Issue Period", "23-Jul-2026 to 27-Jul-2026"),
                NseTitleValueDto("Price Range", "Rs. 120 to Rs. 127 per Equity Share"),
                NseTitleValueDto("Face Value", "Rs.10 per Equity Share"),
                NseTitleValueDto(
                    "Bid Lot",
                    "Minimum 110 Equity shares and in multiples thereof",
                ),
                NseTitleValueDto("Issue Type", "100% Book Building"),
                NseTitleValueDto("Name of the Registrar", "Kfin Technologies Limited"),
                NseTitleValueDto(
                    "Book Running Lead Managers",
                    "Share India Capital Services Private Limited",
                ),
                NseTitleValueDto(
                    "Red Herring Prospectus",
                    "https://nsearchives.nseindia.com/content/ipo/RHP_XTRANET.zip",
                ),
            ),
        )

        val parsed = NseIssueInfoParser().parse("XTRANET", dto)

        assertEquals(LocalDate.of(2026, 7, 23), parsed.openDate)
        assertEquals(LocalDate.of(2026, 7, 27), parsed.closeDate)
        assertEquals(120.0, parsed.priceBand.min!!, 0.001)
        assertEquals(127.0, parsed.priceBand.max!!, 0.001)
        assertEquals(10.0, parsed.faceValue!!, 0.001)
        assertEquals(110, parsed.lotSize)
        assertEquals("Kfin Technologies Limited", parsed.registrarName)
        assertEquals(1, parsed.leadManagers.size)
        assertEquals(1, parsed.documents.size)
        assertTrue(parsed.documents.first().isArchive)
    }

    @Test
    fun `does not split a lead manager name on its internal commas`() {
        val dto = NseIssueInfoDto(
            dataList = listOf(
                NseTitleValueDto(
                    "Book Running Lead Managers",
                    "Kotak Mahindra Capital Company Limited, Mumbai",
                ),
            ),
        )
        val parsed = NseIssueInfoParser().parse("TEST", dto)
        // Splitting on commas would shred firm names that legitimately contain them.
        assertEquals(1, parsed.leadManagers.size)
    }

    @Test
    fun `pulls a link out of an anchor tag`() {
        val dto = NseIssueInfoDto(
            dataList = listOf(
                NseTitleValueDto(
                    "Prospectus",
                    "<a href=https://archives.nseindia.com/content/ipo/P.pdf target=new>Prospectus</a>",
                ),
            ),
        )
        val parsed = NseIssueInfoParser().parse("TEST", dto)
        assertNotNull(parsed.documents.firstOrNull())
        assertEquals(
            "https://archives.nseindia.com/content/ipo/P.pdf",
            parsed.documents.first().url,
        )
    }

    @Test
    fun `returns empty results for an absent table instead of throwing`() {
        val parsed = NseIssueInfoParser().parse("TEST", null)
        assertNull(parsed.openDate)
        assertTrue(parsed.documents.isEmpty())
        assertTrue(parsed.leadManagers.isEmpty())
    }
}
