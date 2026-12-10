package com.prabh.ipotracker

import com.prabh.ipotracker.core.result.Outcome
import com.prabh.ipotracker.data.remote.HttpClientFactory
import com.prabh.ipotracker.data.remote.registrar.BigshareClient
import com.prabh.ipotracker.domain.model.Registrar
import com.prabh.ipotracker.domain.model.RegistrarIssue
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

/** The requests themselves, as the registrars' servers see them. */
class RegistrarRequestTest {

    @Test
    fun `asks for Bigshare's page as a browser would, which it requires`() = runTest {
        // Bigshare's server answers 406 when the only Accept type is application/json - which is
        // all ContentNegotiation sends unless the request says otherwise.
        val engine = MockEngine { request ->
            val accept = request.headers.getAll(HttpHeaders.Accept).orEmpty().joinToString(",")
            if ("text/html" !in accept && "*/*" !in accept) {
                respond("", HttpStatusCode.NotAcceptable)
            } else {
                respond(
                    """<select id="ddlCompany"><option value="0">--Select Company--</option>""" +
                        """<option value="9055">MATANGI RUBBER LIMITED</option></select>""",
                    HttpStatusCode.OK,
                    headersOf(HttpHeaders.ContentType, "text/html"),
                )
            }
        }
        // The same plugin the app installs, so its Accept header is part of the request.
        val client = HttpClient(engine) {
            expectSuccess = false
            install(ContentNegotiation) { json(HttpClientFactory.json) }
        }

        assertEquals(
            Outcome.success(listOf(RegistrarIssue(Registrar.BIGSHARE, "9055", "MATANGI RUBBER LIMITED"))),
            BigshareClient(client).issues(),
        )
    }
}
