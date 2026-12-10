package com.prabh.ipotracker

import com.prabh.ipotracker.core.result.AppError
import com.prabh.ipotracker.core.result.Outcome
import com.prabh.ipotracker.data.remote.registrar.RegistrarClient
import com.prabh.ipotracker.data.repository.AllotmentRepositoryImpl
import com.prabh.ipotracker.domain.model.AllotmentLookup
import com.prabh.ipotracker.domain.model.AllotmentResult
import com.prabh.ipotracker.domain.model.Ipo
import com.prabh.ipotracker.domain.model.Registrar
import com.prabh.ipotracker.domain.model.RegistrarIssue
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * How an issue is matched to a registrar when the exchange has not named one - the case that arises
 * whenever NSE's issue page could not be read.
 */
class AllotmentResolveTest {

    private val matangi = RegistrarIssue(Registrar.BIGSHARE, "9055", "MATANGI RUBBER LIMITED")

    private class FakeClient(
        override val registrar: Registrar,
        private val listed: Outcome<List<RegistrarIssue>>,
    ) : RegistrarClient {
        override suspend fun issues() = listed
        override suspend fun check(issueId: String, pan: String): Outcome<AllotmentResult> =
            Outcome.success(AllotmentResult.NoApplication)
    }

    private fun unnamed(name: String) = Ipo(symbol = "X", companyName = name, registrarName = null)

    @Test
    fun `finds the issue by name when the registrar is unknown`() = runTest {
        val repository = AllotmentRepositoryImpl(
            listOf(
                FakeClient(Registrar.KFIN, Outcome.success(emptyList())),
                FakeClient(Registrar.BIGSHARE, Outcome.success(listOf(matangi))),
            ),
        )
        assertEquals(
            Outcome.success(AllotmentLookup.Automatic(matangi)),
            repository.resolve(unnamed("Matangi Rubber")),
        )
    }

    @Test
    fun `a list that could not be read is reported, not taken as not listed`() = runTest {
        val repository = AllotmentRepositoryImpl(
            listOf(
                FakeClient(Registrar.KFIN, Outcome.success(emptyList())),
                FakeClient(Registrar.BIGSHARE, Outcome.failure(AppError.Http(403))),
            ),
        )
        assertEquals(
            Outcome.failure(AppError.Http(403)),
            repository.resolve(unnamed("Matangi Rubber")),
        )
    }

    @Test
    fun `says no registrar lists it only after reading every list`() = runTest {
        val repository = AllotmentRepositoryImpl(
            listOf(
                FakeClient(Registrar.KFIN, Outcome.success(emptyList())),
                FakeClient(Registrar.BIGSHARE, Outcome.success(listOf(matangi))),
            ),
        )
        assertEquals(
            Outcome.success(AllotmentLookup.PortalOnly(null)),
            repository.resolve(unnamed("Shree Siddhivinayak Greentech Industries")),
        )
    }
}
