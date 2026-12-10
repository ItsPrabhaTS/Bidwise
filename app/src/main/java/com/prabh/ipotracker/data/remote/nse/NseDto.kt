package com.prabh.ipotracker.data.remote.nse

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/* DTOs mirroring NSE's public JSON exactly as it arrives. */

/** `/api/ipo-current-issue` - issues open for bidding, with the total subscription. */
@Serializable
data class NseCurrentIssueDto(
    val symbol: String? = null,
    val companyName: String? = null,
    val series: String? = null,
    val issueStartDate: String? = null,
    val issueEndDate: String? = null,
    val issuePrice: String? = null,
    val issueSize: String? = null,
    val status: String? = null,
    val category: String? = null,
    val noOfSharesOffered: String? = null,
    val noOfsharesBid: String? = null,
    val noOfTime: String? = null,
    val srNo: String? = null,
)

/** `/api/all-upcoming-issues?category=ipo|sme` */
@Serializable
data class NseUpcomingIssueDto(
    val symbol: String? = null,
    val companyName: String? = null,
    val series: String? = null,
    val issueStartDate: String? = null,
    val issueEndDate: String? = null,
    val issuePrice: String? = null,
    val issueSize: String? = null,
    val status: String? = null,
)

/** `/api/public-past-issues` - closed and listed issues. */
@Serializable
data class NsePastIssueDto(
    val symbol: String? = null,
    val company: String? = null,
    val companyName: String? = null,
    val htmSym: String? = null,
    val ipoStartDate: String? = null,
    val ipoEndDate: String? = null,
    val listingDate: String? = null,
    val issuePrice: String? = null,
    val priceRange: String? = null,
    /** "EQ" for mainboard, "SME" for the Emerge platform, "IV" for InvITs. */
    val securityType: String? = null,
)

/** One row of the "Issue Information" table: a human label and its value. */
@Serializable
data class NseTitleValueDto(
    val title: String? = null,
    val value: String? = null,
)

@Serializable
data class NseIssueInfoDto(
    val symbol: String? = null,
    val dataList: List<NseTitleValueDto> = emptyList(),
)

/** A row of `bidDetails` in `/api/ipo-detail`. */
@Serializable
data class NseBidDetailDto(
    val category: String? = null,
    val noOfSharesOffered: String? = null,
    val noOfsharesBid: String? = null,
    val noOfTime: String? = null,
    val srNo: String? = null,
)

/** A row of `/api/ipo-active-category`. */
@Serializable
data class NseActiveCategoryRowDto(
    val category: String? = null,
    val noOfShareOffered: String? = null,
    val noOfSharesBid: String? = null,
    val noOfTotalMeant: String? = null,
    val srNo: String? = null,
)

@Serializable
data class NseActiveCategoryDto(
    val symbol: String? = null,
    val heading: String? = null,
    val updateTime: String? = null,
    val dataList: List<NseActiveCategoryRowDto> = emptyList(),
)

/** A point on the price-wise demand curve. */
@Serializable
data class NseGraphPointDto(
    val type: String? = null,
    val value: String? = null,
)

@Serializable
data class NseDemandGraphDto(
    val totalIssueSize: String? = null,
    @SerialName("TOTAL_BIDS") val totalBids: String? = null,
    val totalBidRecieved: String? = null,
    val totalBidAtCutOff: String? = null,
    val noOfTimesIssueSubscribed: String? = null,
    val timestamp: String? = null,
    val graphData: List<NseGraphPointDto> = emptyList(),
)

/** `/api/ipo-detail?symbol=&series=` */
@Serializable
data class NseIpoDetailDto(
    val companyName: String? = null,
    val issueInfo: NseIssueInfoDto? = null,
    val activeCat: NseActiveCategoryDto? = null,
    val bidDetails: List<NseBidDetailDto> = emptyList(),
    val demandGraph: NseDemandGraphDto? = null,
    val demandGraphALL: NseDemandGraphDto? = null,
)
