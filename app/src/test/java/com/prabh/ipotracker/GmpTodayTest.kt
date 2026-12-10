package com.prabh.ipotracker

import com.prabh.ipotracker.core.result.AppError
import com.prabh.ipotracker.core.result.Outcome
import com.prabh.ipotracker.data.mapper.toGmpQuotes
import com.prabh.ipotracker.data.remote.HttpClientFactory
import com.prabh.ipotracker.data.remote.gmptoday.GmpTodayResponse
import com.prabh.ipotracker.data.remote.provider.GmpTodayProvider
import com.prabh.ipotracker.domain.model.Ipo
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

/** gmptoday.in's feed → daily readings for the app's issues. */
class GmpTodayTest {

    private val feed = """
        {
          "updated_at": "2026-12-07T15:16:13+05:30",
          "sample": true,
          "ipos": [
            {"name": "Encube Ethicals", "type": "Mainboard", "open_date": "2026-12-03",
             "close_date": "2026-12-07", "gmp_median": 225.0, "gmp_sources": 10},
            {"name": "Mehta Hitech", "type": "Mainboard", "open_date": "2026-12-08",
             "close_date": "2026-12-10", "gmp_median": 28.5, "gmp_sources": 8},
            {"name": "Yogiraj Powertech", "type": "SME", "open_date": "2026-12-07",
             "close_date": "2026-12-09", "gmp_median": -4, "gmp_sources": 9},
            {"name": "Unquoted Industries", "open_date": "2026-12-07",
             "close_date": "2026-12-09", "gmp_median": null},
            {"name": "Not In The App", "open_date": "2026-12-01",
             "close_date": "2026-12-03", "gmp_median": 12.0}
          ]
        }
    """.trimIndent()

    private fun issue(symbol: String, name: String, open: String, close: String) = Ipo(
        symbol = symbol,
        companyName = name,
        openDate = LocalDate.parse(open),
        closeDate = LocalDate.parse(close),
    )

    // As NSE names them - the feed drops "Limited", and "Industries" in Mehta Hitech's case.
    private val known = listOf(
        issue("ENCUBE", "Encube Ethicals Limited", "2026-12-03", "2026-12-07"),
        issue("MEHTAHITEC", "Mehta Hitech Industries Limited", "2026-12-08", "2026-12-10"),
        issue("YOGIRAJ", "Yogiraj Powertech Limited", "2026-12-07", "2026-12-09"),
        issue("UNQUOTED", "Unquoted Industries Limited", "2026-12-07", "2026-12-09"),
    )

    private fun parse() = HttpClientFactory.json.decodeFromString(GmpTodayResponse.serializer(), feed)

    @Test
    fun `matches feed entries to the app's issues by name and dates`() {
        val quotes = parse().toGmpQuotes(known, now = Instant.parse("2026-12-07T12:00:00Z"))

        assertEquals(
            mapOf("ENCUBE" to 225.0, "MEHTAHITEC" to 28.5, "YOGIRAJ" to -4.0),
            quotes.associate { it.symbol to it.gmp },
        )
        assertTrue(quotes.all { it.source == "gmptoday.in" })
    }

    @Test
    fun `dates every reading by the feed's own update day in IST`() {
        // 22:00 UTC on the 6th is already the 7th in India.
        val late = parse().copy(updatedAt = "2026-12-06T22:00:00Z")
        val quotes = late.toGmpQuotes(known, now = Instant.parse("2026-12-08T12:00:00Z"))
        assertTrue(quotes.all { it.observedOn == LocalDate.of(2026, 12, 7) })
    }

    @Test
    fun `serves one issue's reading, and explains an issue the feed does not carry`() = runTest {
        val engine = MockEngine {
            respond(feed, HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
        }
        val provider = GmpTodayProvider(client = HttpClient(engine), issues = flowOf(known))

        val encube = provider.fetch("ENCUBE", "Encube Ethicals Limited")
        assertEquals(225.0, (encube as Outcome.Success).data.single().gmp)

        val missing = provider.fetch("UNQUOTED", "Unquoted Industries Limited")
        assertTrue((missing as Outcome.Failure).error is AppError.ProviderUnavailable)
    }
}
