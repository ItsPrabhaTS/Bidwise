package com.prabh.ipotracker

import com.prabh.ipotracker.core.result.AppError
import com.prabh.ipotracker.core.result.Outcome
import com.prabh.ipotracker.data.mapper.parseRupees
import com.prabh.ipotracker.data.mapper.toGmpQuotes
import com.prabh.ipotracker.data.remote.HttpClientFactory
import com.prabh.ipotracker.data.remote.ipoguru.IpoGuruGmpResponse
import com.prabh.ipotracker.data.remote.provider.IpoGuruGmpProvider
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

/** IPO Guru's GMP list → daily readings. */
class IpoGuruTest {

    private val body = """
        {"success": true, "plan": "free", "count": 4, "data": [
          {"slug": "encube-ethicals-ipo", "name": "Encube Ethicals", "type": "Mainboard",
           "status": "Open", "gmp": {"price": "230", "kostak": "500", "updated_at": "2026-12-07T14:10:00+05:30"}},
          {"slug": "mehta-hitech-ipo", "name": "Mehta Hitech", "type": "Mainboard",
           "status": "Upcoming", "gmp": {"price": 28.5}},
          {"slug": "vishwas-refoils-ipo", "name": "Vishwas Refoils & Consumer", "type": "SME",
           "status": "Open", "gmp": {"price": "-"}},
          {"slug": "old-co-ipo", "name": "Old Co", "type": "Mainboard",
           "status": "Open", "gmp": {"price": "12"}}
        ]}
    """.trimIndent()

    /** 15:30 IST on 7 Dec 2026. */
    private val now = Instant.parse("2026-12-07T10:00:00Z")

    private fun issue(symbol: String, name: String, open: String, close: String, listing: String? = null) = Ipo(
        symbol = symbol,
        companyName = name,
        openDate = LocalDate.parse(open),
        closeDate = LocalDate.parse(close),
        listingDate = listing?.let(LocalDate::parse),
    )

    private val known = listOf(
        issue("ENCUBE", "Encube Ethicals Limited", "2026-12-03", "2026-12-07"),
        // NSE's name has a word IPO Guru drops.
        issue("MEHTAHITEC", "Mehta Hitech Industries Limited", "2026-12-08", "2026-12-10"),
        issue("VRCL", "Vishwas Refoils & Consumer Limited", "2026-12-03", "2026-12-07"),
        // Listed months ago: a same-named entry must not attach to it.
        issue("OLDCO", "Old Co Limited", "2026-06-01", "2026-06-03", listing = "2026-06-08"),
    )

    private fun parse() = HttpClientFactory.json.decodeFromString(IpoGuruGmpResponse.serializer(), body)

    @Test
    fun `matches entries by name to issues not yet listed`() {
        val quotes = parse().toGmpQuotes(known, now)

        // Vishwas has no premium ("-"), and Old Co has listed, so neither gets a reading.
        assertEquals(mapOf("ENCUBE" to 230.0, "MEHTAHITEC" to 28.5), quotes.associate { it.symbol to it.gmp })
        assertTrue(quotes.all { it.source == "IPO Guru" })
        assertEquals(500.0, quotes.single { it.symbol == "ENCUBE" }.kostak)
    }

    @Test
    fun `dates a reading by IPO Guru's update time, else the time it was read`() {
        val quotes = parse().toGmpQuotes(known, now).associateBy { it.symbol }
        assertEquals(Instant.parse("2026-12-07T08:40:00Z"), quotes.getValue("ENCUBE").observedAt)
        assertEquals(now, quotes.getValue("MEHTAHITEC").observedAt)
        assertEquals(LocalDate.of(2026, 12, 7), quotes.getValue("MEHTAHITEC").observedOn)
    }

    @Test
    fun `reads premiums however they are written`() {
        assertEquals(7.5, parseRupees("7.5"))
        assertEquals(7.5, parseRupees("₹7.5"))
        assertEquals(-12.0, parseRupees("-12"))
        assertEquals(-5.0, parseRupees("-₹5"))
        assertEquals(1200.0, parseRupees("1,200"))
        assertEquals(123456.0, parseRupees("1,23,456"))
        assertEquals(1234567.0, parseRupees("1,234,567"))
        assertNull(parseRupees("-"))
        assertNull(parseRupees(""))
        // Seen live in IPO Guru's kostak field: three figures in one string.
        assertNull(parseRupees("300,900,4000"))
    }

    @Test
    fun `sends the key in IPO Guru's header`() = runTest {
        var sentKey: String? = null
        val engine = MockEngine { request ->
            sentKey = request.headers["X-API-KEY"]
            respond(body, HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
        }
        val provider = IpoGuruGmpProvider(HttpClient(engine), apiKey = "test-key", issues = flowOf(known))

        val outcome = provider.fetchAll()

        assertEquals("test-key", sentKey)
        assertEquals(2, (outcome as Outcome.Success).data.size)
    }

    @Test
    fun `a rejected key explains itself rather than looking like an outage`() = runTest {
        val engine = MockEngine { respond("", HttpStatusCode.Unauthorized) }
        val provider = IpoGuruGmpProvider(HttpClient(engine), apiKey = "bad", issues = flowOf(known))

        val error = (provider.fetchAll() as Outcome.Failure).error
        assertTrue(error is AppError.ProviderUnavailable)
    }
}
