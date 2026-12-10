package com.prabh.ipotracker

import com.prabh.ipotracker.data.mapper.aggregatorAliases
import com.prabh.ipotracker.data.mapper.isSameIssueAs
import com.prabh.ipotracker.data.mapper.storedDuplicates
import com.prabh.ipotracker.domain.model.Ipo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** One issue under two symbols. */
class IssueIdentityTest {

    private fun ipo(symbol: String, name: String, open: String? = null, close: String? = null) = Ipo(
        symbol = symbol,
        companyName = name,
        openDate = open?.let(LocalDate::parse),
        closeDate = close?.let(LocalDate::parse),
    )

    private val nse = ipo("MKJEWELS", "M. K. Sons Fine Jewels Limited", "2026-10-28", "2026-10-30")
    private val finApi = ipo("MKSONS", "M.K.Sons Fine Jewels", "2026-10-28", "2026-10-30")

    @Test
    fun `the same issue under two symbols is recognised`() {
        assertTrue(finApi.isSameIssueAs(nse))
        // One extra word, as the two sources spell TMC Transformers.
        assertTrue(
            ipo("A", "Tmc Transformers", "2026-12-03", "2026-12-05")
                .isSameIssueAs(ipo("B", "TMC Transformers (India) Limited", "2026-12-03", "2026-12-05")),
        )
    }

    @Test
    fun `a later issue by the same company is a different issue`() {
        // Omfurn India's IPO and FPO share a name; only the dates tell them apart.
        val ipo = ipo("OMFURN", "Omfurn India Limited", "2017-01-10", "2017-01-13")
        val fpo = ipo("OMFURNFPO", "Omfurn India Limited", "2024-03-01", "2024-03-05")
        assertFalse(ipo.isSameIssueAs(fpo))
    }

    @Test
    fun `without dates only an exact name counts`() {
        assertTrue(ipo("ZEPTO", "Zepto").isSameIssueAs(ipo("ZEPTOLTD", "Zepto Limited")))
        assertFalse(ipo("TMC", "Tmc Transformers").isSameIssueAs(ipo("TMCI", "TMC Transformers India")))
    }

    @Test
    fun `the aggregator's row is folded onto the exchange symbol`() {
        assertEquals(
            mapOf("MKSONS" to "MKJEWELS"),
            aggregatorAliases(aggregator = listOf(finApi), exchange = listOf(nse), stored = emptyList()),
        )
    }

    @Test
    fun `a symbol both sources use is left alone`() {
        val same = ipo("MATANGI", "Matangi Rubber", "2026-12-01", "2026-12-03")
        assertEquals(
            emptyMap<String, String>(),
            aggregatorAliases(aggregator = listOf(same), exchange = listOf(same), stored = emptyList()),
        )
    }

    @Test
    fun `falls back to stored exchange rows when the exchange lists did not load`() {
        assertEquals(
            mapOf("MKSONS" to "MKJEWELS"),
            aggregatorAliases(aggregator = listOf(finApi), exchange = emptyList(), stored = listOf(nse, finApi)),
        )
    }

    @Test
    fun `a row matching two issues is not folded into either`() {
        val tranche1 = ipo("ABC1", "Abc Finance Limited")
        val tranche2 = ipo("ABC2", "Abc Finance Limited")
        assertEquals(
            emptyMap<String, String>(),
            aggregatorAliases(
                aggregator = listOf(ipo("ABC", "Abc Finance")),
                exchange = listOf(tranche1, tranche2),
                stored = emptyList(),
            ),
        )
    }

    @Test
    fun `an already stored duplicate is found, and the exchange row is kept`() {
        assertEquals(
            mapOf("MKSONS" to "MKJEWELS"),
            storedDuplicates(stored = listOf(nse, finApi), exchange = listOf(nse)),
        )
        // Without the exchange lists nothing proves a duplicate, so nothing is removed.
        assertEquals(emptyMap<String, String>(), storedDuplicates(stored = listOf(nse, finApi), exchange = emptyList()))
    }
}
