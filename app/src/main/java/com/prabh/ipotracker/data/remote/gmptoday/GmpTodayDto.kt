package com.prabh.ipotracker.data.remote.gmptoday

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/* `https://gmptoday.in/api/gmp.json`, field names as its API page documents them. */

@Serializable
data class GmpTodayResponse(
    /** ISO-8601 with offset, e.g. `2026-12-07T15:16:13+05:30`. */
    @SerialName("updated_at") val updatedAt: String? = null,
    /** True for the public feed, which carries a few issues rather than the whole board. */
    val sample: Boolean? = null,
    val ipos: List<GmpTodayIpoDto> = emptyList(),
)

@Serializable
data class GmpTodayIpoDto(
    val name: String? = null,
    val slug: String? = null,
    /** "Mainboard" or "SME". */
    val type: String? = null,
    /** ISO dates of the bidding window - with the name, how an entry is matched to an issue. */
    @SerialName("open_date") val openDate: String? = null,
    @SerialName("close_date") val closeDate: String? = null,
    /** Median premium in ₹ across the trackers quoting the issue; negative for a discount. */
    @SerialName("gmp_median") val gmpMedian: Double? = null,
    /** How many trackers quoted it. */
    @SerialName("gmp_sources") val gmpSources: Int? = null,
)
