package com.prabh.ipotracker.data.remote.registrar

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/* Wire shapes for the registrars' allotment endpoints. */

// --- KFin Technologies -----------------------------------------------------------

/** One entry of the issue list compiled into KFin's status-page bundle. */
@Serializable
data class KfinIssueDto(
    val clientId: String? = null,
    val name: String? = null,
)

/** `GET …/query?type=pan` with the PAN in a `reqparam` header. */
@Serializable
data class KfinQueryResponse(
    val data: List<KfinApplicationDto> = emptyList(),
)

@Serializable
data class KfinApplicationDto(
    @SerialName("Name") val name: String? = null,
    @SerialName("Pan_No") val pan: String? = null,
    @SerialName("Appln_No") val applicationNumber: String? = null,
    @SerialName("App_Shares") val sharesApplied: String? = null,
    @SerialName("All_Shares") val sharesAllotted: String? = null,
    val category: String? = null,
)

// --- Bigshare Services -----------------------------------------------------------

/** Body of `Data.aspx/FetchIpodetails` for a PAN search. */
@Serializable
data class BigshareQueryRequest(
    @SerialName("Applicationno") val applicationNumber: String,
    @SerialName("Company") val companyId: String,
    @SerialName("SelectionType") val selectionType: String,
    @SerialName("PanNo") val pan: String,
    @SerialName("txtcsdl") val cdslId: String,
    @SerialName("txtDPID") val dpId: String,
    @SerialName("txtClId") val clientId: String,
    @SerialName("ddlType") val depositoryType: String,
    @SerialName("lang") val language: String,
) {
    companion object {
        fun forPan(companyId: String, pan: String) = BigshareQueryRequest(
            applicationNumber = "",
            companyId = companyId,
            selectionType = "PN",
            pan = pan,
            cdslId = "",
            dpId = "",
            clientId = "",
            depositoryType = "0",
            language = "en",
        )
    }
}

/** ASP.NET page methods wrap their return value in `d`. */
@Serializable
data class BigshareQueryResponse(
    val d: BigshareResultDto? = null,
)

/** The first matching application, flattened, plus [records] when the PAN has several. */
@Serializable
data class BigshareResultDto(
    @SerialName("Status") val status: String? = null,
    @SerialName("Message") val message: String? = null,
    @SerialName("Name") val name: String? = null,
    @SerialName("APPLIED") val sharesApplied: String? = null,
    @SerialName("ALLOTED") val sharesAllotted: String? = null,
    @SerialName("MatchCount") val matchCount: String? = null,
    @SerialName("Records") val records: List<BigshareRecordDto>? = null,
)

@Serializable
data class BigshareRecordDto(
    @SerialName("Name") val name: String? = null,
    @SerialName("APPLIED") val sharesApplied: String? = null,
    @SerialName("ALLOTED") val sharesAllotted: String? = null,
)

// --- Maashitla Securities --------------------------------------------------------

/** `GET company-directory`. */
@Serializable
data class MaashitlaDirectoryResponse(
    val companies: List<MaashitlaCompanyDto>? = null,
)

@Serializable
data class MaashitlaCompanyDto(
    @SerialName("company_name") val name: String? = null,
    /** The issue's id in the lookup URL. */
    @SerialName("company_slug") val slug: String? = null,
)

/** `GET check/{slug}?pan=…`. */
@Serializable
data class MaashitlaCheckResponse(
    val name: String? = null,
    @SerialName("shares_applied") val sharesApplied: String? = null,
    @SerialName("shares_allotted") val sharesAllotted: String? = null,
)
