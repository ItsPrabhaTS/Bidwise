package com.prabh.ipotracker

import com.prabh.ipotracker.core.util.Formatters
import com.prabh.ipotracker.domain.model.GmpQuote
import com.prabh.ipotracker.domain.model.GmpTrend
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

/**
 * Covers the figures read off a GMP series - the move since the last reading, the range, and the
 * day-wise table.
 */
class GmpTrendTest {

    private val today: LocalDate = LocalDate.of(2026, 10, 29)

    private fun reading(daysAgo: Long, gmp: Double?): GmpQuote {
        val day = today.minusDays(daysAgo)
        return GmpQuote(
            symbol = "XYZ",
            gmp = gmp,
            kostak = null,
            subjectToSauda = null,
            source = "example.com",
            observedAt = day.atStartOfDay().toInstant(ZoneOffset.UTC),
            observedOn = day,
        )
    }

    // --- Trend ------------------------------------------------------------------

    @Test
    fun `change compares the latest reading with the one before it`() {
        val trend = GmpTrend.of(listOf(reading(2, 25.0), reading(1, 40.0), reading(0, 60.0)))
        assertEquals(60.0, trend.latest?.gmp)
        assertEquals(20.0, trend.change)
    }

    @Test
    fun `sorts by day and skips readings without a premium`() {
        // Out of order, with a gap that must not be read as a fall to zero.
        val trend = GmpTrend.of(listOf(reading(0, 60.0), reading(1, null), reading(2, 40.0)))
        assertEquals(listOf(40.0, 60.0), trend.readings.map { it.gmp })
        assertEquals(20.0, trend.change)
    }

    @Test
    fun `a single reading has no change and no range to speak of`() {
        val trend = GmpTrend.of(listOf(reading(0, 30.0)))
        assertNull(trend.change)
        assertEquals(30.0, trend.low)
        assertEquals(30.0, trend.high)
    }

    @Test
    fun `reports the range across the whole series`() {
        val trend = GmpTrend.of(listOf(reading(3, 19.0), reading(2, 25.0), reading(1, 24.0), reading(0, 60.0)))
        assertEquals(19.0, trend.low)
        assertEquals(60.0, trend.high)
    }

    @Test
    fun `day-wise rows run newest first, each with its move from the day before`() {
        val trend = GmpTrend.of(listOf(reading(2, 25.0), reading(1, 24.0), reading(0, 24.0)))
        val days = trend.days

        assertEquals(listOf(today, today.minusDays(1), today.minusDays(2)), days.map { it.quote.observedOn })
        assertEquals(0.0, days[0].change)
        assertEquals(-1.0, days[1].change)
        // The oldest reading has nothing before it.
        assertNull(days[2].change)
    }

    @Test
    fun `an empty series has nothing latest`() {
        val trend = GmpTrend.of(emptyList())
        assertNull(trend.latest)
        assertNull(trend.change)
        assertTrue(trend.days.isEmpty())
    }

    // --- Formatting ---------------------------------------------------------------

    @Test
    fun `formats a move with a direction arrow, not colour alone`() {
        assertEquals("▲ ₹20", Formatters.rupeesChange(20.0))
        assertEquals("▼ ₹5", Formatters.rupeesChange(-5.0))
        assertEquals("₹0", Formatters.rupeesChange(0.0))
        assertEquals("—", Formatters.rupeesChange(null))
    }

    @Test
    fun `keeps paise, so a half-rupee move is not shown as zero`() {
        // gmptoday.in publishes medians such as 28.5.
        assertEquals("▼ ₹0.5", Formatters.rupeesChange(-0.5))
        assertEquals("+₹28.5", Formatters.rupeesSigned(28.5))
        assertEquals("-₹5", Formatters.rupeesSigned(-5.0))
        assertEquals("₹0.5", Formatters.rupees(0.5))
        assertEquals("₹1,23,456", Formatters.rupees(123456))
    }
}
