package com.prabh.ipotracker.data.remote.finapi

import kotlinx.serialization.Serializable

/* DTOs for the FinAPI IPO feed. */

@Serializable
data class FinApiResponse(
    val status: String? = null,
    val statusCode: Int? = null,
    val message: String? = null,
    val data: List<FinApiIpoDto> = emptyList(),
)

@Serializable
data class FinApiIpoDto(
    val symbol: String? = null,
    val name: String? = null,
    /** "Mainboard", "SME" or "SSE" (Social Stock Exchange). */
    val type: String? = null,
    /** "LIVE", "UPCOMING" or "CLOSED". */
    val status: String? = null,
    val detailsUrl: String? = null,
    val logoUrl: String? = null,
    /** e.g. `"₹461 - ₹485"`, or a single value such as `"₹95"` for a fixed-price issue. */
    val priceRange: String? = null,
    val lotSize: String? = null,
    val exchanges: String? = null,
    /** Often literally `"#"` when the filing has not been published. */
    val drhpLink: String? = null,
    val rhpLink: String? = null,
    val schedule: FinApiScheduleDto? = null,
    val issueSize: FinApiIssueSizeDto? = null,
    val subscriptionNumbers: FinApiSubscriptionDto? = null,
    val utilizationOfProceeds: FinApiProceedsDto? = null,
)

/** Published schedule, in ISO `yyyy-MM-dd`. */
@Serializable
data class FinApiScheduleDto(
    val startDate: String? = null,
    val endDate: String? = null,
    val listingDate: String? = null,
    val upiMandateDeadline: String? = null,
    val allotmentFinalization: String? = null,
    val refundInitiation: String? = null,
    val shareCredit: String? = null,
    val mandateEndDate: String? = null,
    val lockInEndDateAnchor50: String? = null,
    val lockInEndDateAnchorRemaining: String? = null,
)

/** Amounts in ₹ crore, as decimal strings. */
@Serializable
data class FinApiIssueSizeDto(
    val totalIssueSize: String? = null,
    val freshIssue: String? = null,
    val offerForSale: String? = null,
)

@Serializable
data class FinApiSubscriptionDto(
    val institutional: FinApiSubscriptionRowDto? = null,
    val nii: FinApiSubscriptionRowDto? = null,
    val retail: FinApiSubscriptionRowDto? = null,
    val employee: FinApiSubscriptionRowDto? = null,
    val shareholder: FinApiSubscriptionRowDto? = null,
    val total: FinApiSubscriptionRowDto? = null,
)

@Serializable
data class FinApiSubscriptionRowDto(
    /** Shares reserved, in lakh. */
    val reserved: String? = null,
    /** Shares applied for, in lakh. */
    val applied: String? = null,
    /** e.g. `"3.07x"`. */
    val subscription: String? = null,
)

@Serializable
data class FinApiProceedsDto(
    val capitalExpenditure: String? = null,
    val repaymentOfBorrowings: String? = null,
    val workingCapital: String? = null,
    val generalCorporatePurpose: String? = null,
)
