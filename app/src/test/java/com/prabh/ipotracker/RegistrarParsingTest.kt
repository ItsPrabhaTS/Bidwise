package com.prabh.ipotracker

import com.prabh.ipotracker.data.mapper.bestMatchFor
import com.prabh.ipotracker.data.mapper.extractKfinBundlePath
import com.prabh.ipotracker.data.mapper.extractKfinIssues
import com.prabh.ipotracker.data.mapper.parseBigshareIssues
import com.prabh.ipotracker.data.mapper.parseShareCount
import com.prabh.ipotracker.data.mapper.readJsSingleQuotedString
import com.prabh.ipotracker.data.mapper.toApplication
import com.prabh.ipotracker.data.mapper.toApplications
import com.prabh.ipotracker.data.mapper.toIssues
import com.prabh.ipotracker.data.remote.HttpClientFactory
import com.prabh.ipotracker.data.remote.registrar.BigshareQueryRequest
import com.prabh.ipotracker.data.remote.registrar.BigshareRecordDto
import com.prabh.ipotracker.data.remote.registrar.BigshareResultDto
import com.prabh.ipotracker.data.remote.registrar.KfinQueryResponse
import com.prabh.ipotracker.data.remote.registrar.MaashitlaCheckResponse
import com.prabh.ipotracker.data.remote.registrar.MaashitlaDirectoryResponse
import com.prabh.ipotracker.domain.model.AllotmentApplication
import com.prabh.ipotracker.domain.model.AllotmentResult
import com.prabh.ipotracker.domain.model.PanNumber
import com.prabh.ipotracker.domain.model.Registrar
import com.prabh.ipotracker.domain.model.RegistrarIssue
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Covers reading the registrars' status pages. */
class RegistrarParsingTest {

    // --- KFin -------------------------------------------------------------------

    @Test
    fun `finds the hashed bundle in KFin's index page`() {
        val index = """<script defer="defer" src="./static/js/main.bd1f330c.js"></script>""" +
            """<link href="./static/css/main.aba1885a.css" rel="stylesheet">"""
        assertEquals("static/js/main.bd1f330c.js", extractKfinBundlePath(index))
    }

    @Test
    fun `extracts KFin's issue list from inside the minified bundle`() {
        val bundle = """t: "+e);return t}const rf=JSON.parse('[{"clientId":"78061126051",""" +
            """"name":"JIO PLATFORMS LIMITED"},{"clientId":"47651989560",""" +
            """"name":"SOLLFEGE SMART ELECTRONICS LIMITED"}]'),of={PaperProps:{}}"""

        assertEquals(
            listOf(
                RegistrarIssue(Registrar.KFIN, "78061126051", "JIO PLATFORMS LIMITED"),
                RegistrarIssue(Registrar.KFIN, "47651989560", "SOLLFEGE SMART ELECTRONICS LIMITED"),
            ),
            extractKfinIssues(bundle),
        )
    }

    @Test
    fun `an apostrophe in a company name does not end the literal early`() {
        // Inside a single-quoted JS string the apostrophe arrives escaped.
        val bundle = """x=JSON.parse('[{"clientId":"1","name":"DR. REDDY\'S LABS LIMITED"}]'),y=1"""
        assertEquals("DR. REDDY'S LABS LIMITED", extractKfinIssues(bundle).single().name)
    }

    @Test
    fun `resolves JavaScript escapes and stops at the closing quote`() {
        val source = """a&b\'c\\d' trailing"""
        assertEquals("a&b'c\\d", readJsSingleQuotedString(source, 0))
        assertNull(readJsSingleQuotedString("never closed", 0))
    }

    @Test
    fun `a bundle without the list yields nothing rather than a guess`() {
        assertTrue(extractKfinIssues("const a=1;").isEmpty())
        // "clientId" far from any JSON.parse is some other use of the word.
        val unrelated = "JSON.parse('[]')" + " ".repeat(200) + "\"clientId\""
        assertTrue(extractKfinIssues(unrelated).isEmpty())
    }

    @Test
    fun `reads share counts that arrive as numbers or strings`() {
        val body = """{"data":[{"Name":"RAVI KUMAR","Pan_No":"XXXXXX","App_Shares":28,""" +
            """"All_Shares":"14","category":"RII"}]}"""
        val application = HttpClientFactory.json
            .decodeFromString(KfinQueryResponse.serializer(), body)
            .data.single().toApplication()

        assertEquals("RAVI KUMAR", application.applicantName)
        assertEquals(28L, application.sharesApplied)
        assertEquals(14L, application.sharesAllotted)
        assertEquals("RII", application.category)
    }

    // --- Bigshare ---------------------------------------------------------------

    @Test
    fun `reads Bigshare's dropdown and skips the placeholder and retired issues`() {
        val html = """
            <select id="ddlCompany">
                <option>--Select Company--</option>
                <option value="607">SHELLZ INDIA LIMITED</option>
                <!--<option value="606">ACME INDIA INDUSTRIES LIMITED</option>
                <option value="605">PARAMOUNT SYNTEX LIMITED</option>-->
                <option value="9053">NITYAS GEMS &amp; JEWELLERY LIMITED</option>
            </select>
            <select id="SelectionType"><option value="PN">PAN Number</option></select>
        """.trimIndent()

        assertEquals(
            listOf(
                RegistrarIssue(Registrar.BIGSHARE, "607", "SHELLZ INDIA LIMITED"),
                RegistrarIssue(Registrar.BIGSHARE, "9053", "NITYAS GEMS & JEWELLERY LIMITED"),
            ),
            parseBigshareIssues(html),
        )
    }

    @Test
    fun `sends every field Bigshare expects, empty or not`() {
        // The shared Json config skips default values, so a defaulted field would vanish from the
        // request body and the page method would reject it.
        val body = HttpClientFactory.json.encodeToJsonElement(
            BigshareQueryRequest.serializer(),
            BigshareQueryRequest.forPan(companyId = "607", pan = "ABCPE1234F"),
        ).jsonObject

        assertEquals(
            setOf(
                "Applicationno", "Company", "SelectionType", "PanNo", "txtcsdl",
                "txtDPID", "txtClId", "ddlType", "lang",
            ),
            body.keys,
        )
    }

    @Test
    fun `uses Records only when a PAN has several applications`() {
        val single = BigshareResultDto(status = "OK", name = "A", sharesApplied = "150", sharesAllotted = "0")
        assertEquals(1, single.toApplications().size)

        val several = BigshareResultDto(
            status = "OK",
            name = "A",
            sharesApplied = "150",
            sharesAllotted = "0",
            matchCount = "2",
            records = listOf(
                BigshareRecordDto(name = "A", sharesApplied = "150", sharesAllotted = "0"),
                BigshareRecordDto(name = "A", sharesApplied = "150", sharesAllotted = "150"),
            ),
        )
        val applications = several.toApplications()
        assertEquals(2, applications.size)
        assertTrue(AllotmentResult.Applied(applications).isAllotted)
    }

    // --- Maashitla -----------------------------------------------------------------

    @Test
    fun `reads Maashitla's directory and keys issues by slug`() {
        val body = """{"companies":[{"company_name":"WATRANA RENTALS LIMITED",""" +
            """"company_slug":"watrana-rentals-limited","created_at":null,"updated_at":null},""" +
            """{"company_name":"NO SLUG LIMITED","company_slug":""}]}"""
        val issues = HttpClientFactory.json
            .decodeFromString(MaashitlaDirectoryResponse.serializer(), body)
            .toIssues()

        assertEquals(
            listOf(RegistrarIssue(Registrar.MAASHITLA, "watrana-rentals-limited", "WATRANA RENTALS LIMITED")),
            issues,
        )
    }

    @Test
    fun `an empty Maashitla directory is real but a missing one is a shape change`() {
        val json = HttpClientFactory.json
        assertEquals(
            emptyList<RegistrarIssue>(),
            json.decodeFromString(MaashitlaDirectoryResponse.serializer(), """{"companies":[]}""").toIssues(),
        )
        assertNull(json.decodeFromString(MaashitlaDirectoryResponse.serializer(), """{"items":[]}""").toIssues())
    }

    @Test
    fun `reads a Maashitla result whose counts arrive as numbers or strings`() {
        val json = HttpClientFactory.json
        val application = json.decodeFromString(
            MaashitlaCheckResponse.serializer(),
            """{"name":"RAVI KUMAR","shares_applied":1200,"shares_allotted":"1200"}""",
        ).toApplication()
        assertEquals("RAVI KUMAR", application.applicantName)
        assertEquals(1200L, application.sharesApplied)
        assertEquals(1200L, application.sharesAllotted)

        // The endpoint answers an unknown PAN with an empty object.
        assertNull(json.decodeFromString(MaashitlaCheckResponse.serializer(), "{}").name)
    }

    // --- Shared ------------------------------------------------------------------

    @Test
    fun `parses share counts and treats non-allotment wording as zero`() {
        assertEquals(150L, parseShareCount("150"))
        assertEquals(1500L, parseShareCount("1,500"))
        assertEquals(14L, parseShareCount("14.0"))
        assertEquals(0L, parseShareCount("NON-ALLOTTE"))
        assertEquals(0L, parseShareCount("Not Allotted"))
        assertNull(parseShareCount(""))
        assertNull(parseShareCount("Rejected"))
    }

    @Test
    fun `an unreadable allotment is unclear rather than not allotted`() {
        val result = AllotmentResult.Applied(
            listOf(AllotmentApplication(null, null, 150L, sharesAllotted = null, remark = "Rejected")),
        )
        assertFalse(result.isAllotted)
        assertTrue(result.isUnclear)
    }

    @Test
    fun `matches the exchange's spelling of an issue to the registrar's`() {
        val listed = listOf(
            RegistrarIssue(Registrar.BIGSHARE, "1", "JINDAL SUPREME (INDIA) LIMITED"),
            RegistrarIssue(Registrar.BIGSHARE, "2", "NITYAS GEMS AND JEWELLERY LIMITED"),
            RegistrarIssue(Registrar.BIGSHARE, "3", "VAIBHAV VYAPAAR INDIA LIMITED"),
        )

        assertEquals("1", listed.bestMatchFor("Jindal Supreme (India) Ltd")?.id)
        assertEquals("2", listed.bestMatchFor("Nityas Gems & Jewellery Limited")?.id)
        // One extra word on one side - usually "India" - still matches.
        assertEquals("3", listed.bestMatchFor("Vaibhav Vyapaar Limited")?.id)
    }

    @Test
    fun `does not match a different company that shares a word`() {
        val listed = listOf(RegistrarIssue(Registrar.KFIN, "1", "JIO PLATFORMS LIMITED"))
        assertNull(listed.bestMatchFor("Jio Financial Services Limited"))
        assertNull(listed.bestMatchFor("Limited"))
    }

    @Test
    fun `identifies registrars however the exchange spells them`() {
        assertEquals(Registrar.KFIN, Registrar.identify("KFin Technologies Limited"))
        assertEquals(Registrar.MUFG_INTIME, Registrar.identify("Link Intime India Private Ltd"))
        assertEquals(
            Registrar.MUFG_INTIME,
            Registrar.identify("MUFG Intime India Private Limited (Formerly Link Intime)"),
        )
        assertEquals(Registrar.BIGSHARE, Registrar.identify("Bigshare Services Pvt Ltd"))
        assertEquals(Registrar.BIGSHARE, Registrar.identify("BIG SHARE SERVICES PRIVATE LIMITED"))
        // As NSE spells it for Shree Siddhivinayak Greentech.
        assertEquals(Registrar.MAS_SERVICES, Registrar.identify("Mas Services Limited"))
        // "Mas" must not be found inside Maashitla's name.
        assertEquals(Registrar.MAASHITLA, Registrar.identify("Maashitla Securities Private Limited"))
        assertNull(Registrar.identify(null))
        assertNull(Registrar.identify("Some New Registrar Ltd"))
    }

    @Test
    fun `validates and masks PANs`() {
        assertTrue(PanNumber.isValid("ABCPE1234F"))
        assertEquals("ABCPE1234F", PanNumber.normalize(" abcpe 1234f "))
        // Fourth letter is the holder type; "X" is not one.
        assertFalse(PanNumber.isValid("ABCXE1234F"))
        assertFalse(PanNumber.isValid("ABCPE12345"))
        assertEquals("AB•••••34F", PanNumber.mask("ABCPE1234F"))
    }
}
