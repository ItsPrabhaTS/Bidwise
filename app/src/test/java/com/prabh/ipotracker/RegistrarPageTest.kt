package com.prabh.ipotracker

import com.prabh.ipotracker.core.result.Outcome
import com.prabh.ipotracker.data.mapper.PageSnapshotDto
import com.prabh.ipotracker.data.mapper.readRegistrarPage
import com.prabh.ipotracker.data.remote.registrar.RegistrarClient
import com.prabh.ipotracker.data.repository.AllotmentRepositoryImpl
import com.prabh.ipotracker.domain.model.AllotmentLookup
import com.prabh.ipotracker.domain.model.AllotmentResult
import com.prabh.ipotracker.domain.model.Ipo
import com.prabh.ipotracker.domain.model.Registrar
import com.prabh.ipotracker.domain.model.RegistrarIssue
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Reading allotment results off registrar pages opened in the app. */
class RegistrarPageTest {

    /** As MUFG Intime draws one application: label/value pairs, two per row. */
    private fun mufgTable(name: String, applied: String, allotted: String) = listOf(
        listOf("Application Details - XYZ LIMITED"),
        listOf("Sole / 1st Applicant", name),
        listOf("Securities applied", applied, "Cut off Price", "525"),
        listOf("Securities Allotted", allotted, "Amount Adjusted", "7350"),
    )

    private fun applied(result: AllotmentResult?) = result as AllotmentResult.Applied

    @Test
    fun `reads MUFG's label and value rows`() {
        val result = applied(readRegistrarPage(PageSnapshotDto(tables = listOf(mufgTable("RAVI KUMAR", "28", "14")))))
        val application = result.applications.single()
        assertEquals("RAVI KUMAR", application.applicantName)
        assertEquals(28L, application.sharesApplied)
        assertEquals(14L, application.sharesAllotted)
        assertTrue(result.isAllotted)
    }

    @Test
    fun `one table per application adds up`() {
        val snapshot = PageSnapshotDto(tables = listOf(mufgTable("A", "28", "0"), mufgTable("A", "14", "14")))
        val result = applied(readRegistrarPage(snapshot))
        assertEquals(2, result.applications.size)
        assertEquals(14L, result.sharesAllotted)
    }

    @Test
    fun `reads a grid with a header row`() {
        val grid = listOf(listOf("Name", "Shares Applied", "Shares Allotted"), listOf("RAVI KUMAR", "150", "0"))
        val result = applied(readRegistrarPage(PageSnapshotDto(tables = listOf(grid))))
        assertFalse(result.isAllotted)
        assertFalse(result.isUnclear)
        assertEquals(150L, result.applications.single().sharesApplied)
    }

    @Test
    fun `a row of label value pairs is not taken for a header`() {
        val table = listOf(listOf("Shares Applied", "150", "Shares Allotted", "150"))
        val result = applied(readRegistrarPage(PageSnapshotDto(tables = listOf(table))))
        assertEquals(150L, result.sharesAllotted)
    }

    @Test
    fun `reads labels and values on separate lines`() {
        val text = "Name\nRAVI KUMAR\nShares Applied\n150\nShares Allotted\n150"
        val result = applied(readRegistrarPage(PageSnapshotDto(text = text)))
        assertEquals(150L, result.sharesAllotted)
        assertEquals("RAVI KUMAR", result.applications.single().applicantName)
    }

    @Test
    fun `no record wording means no application`() {
        assertEquals(AllotmentResult.NoApplication, readRegistrarPage(PageSnapshotDto(message = "No Record Found !")))
        assertEquals(AllotmentResult.NoApplication, readRegistrarPage(PageSnapshotDto(text = "PAN not found")))
    }

    @Test
    fun `not allotted wording is a result without a count`() {
        val result = applied(readRegistrarPage(PageSnapshotDto(text = "Status: Not Allotted")))
        assertFalse(result.isAllotted)
        assertFalse(result.isUnclear)
    }

    @Test
    fun `anything else is left for the user to read`() {
        assertNull(readRegistrarPage(PageSnapshotDto(message = "Invalid Captcha")))
        assertNull(readRegistrarPage("not json"))
    }

    // --- Which registrars are checked on their own page ------------------------------

    private val noClients = AllotmentRepositoryImpl(emptyList<RegistrarClient>())

    private fun named(registrar: String) = Ipo(symbol = "X", companyName = "X Limited", registrarName = registrar)

    @Test
    fun `page-only registrars are checked on their page in the app`() = runTest {
        val mufg = (noClients.resolve(named("MUFG Intime India Private Limited")) as Outcome.Success).data
        assertTrue(mufg is AllotmentLookup.InApp)
        assertEquals(Registrar.MUFG_INTIME, (mufg as AllotmentLookup.InApp).registrar)
        // MUFG's page shows a CAPTCHA box but no longer checks it.
        assertFalse(mufg.page.needsCaptcha)

        val cameo = (noClients.resolve(named("Cameo Corporate Services Limited")) as Outcome.Success).data
        assertTrue((cameo as AllotmentLookup.InApp).page.needsCaptcha)
    }

    @Test
    fun `a registrar with no page the app can use stays a link`() = runTest {
        assertEquals(
            Outcome.success(AllotmentLookup.PortalOnly(Registrar.INTEGRATED)),
            noClients.resolve(named("Integrated Registry Management Services Private Limited")),
        )
    }

    @Test
    fun `a registrar with a direct client is still checked directly`() = runTest {
        val issue = RegistrarIssue(Registrar.KFIN, "1", "X LIMITED")
        val kfin = object : RegistrarClient {
            override val registrar = Registrar.KFIN
            override suspend fun issues() = Outcome.success(listOf(issue))
            override suspend fun check(issueId: String, pan: String): Outcome<AllotmentResult> =
                Outcome.success(AllotmentResult.NoApplication)
        }
        assertEquals(
            Outcome.success(AllotmentLookup.Automatic(issue)),
            AllotmentRepositoryImpl(listOf(kfin)).resolve(named("KFin Technologies Limited")),
        )
    }
}
