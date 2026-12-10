package com.prabh.ipotracker.data.remote.ipoguru

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/*
 * `GET https://www.ipoguru.in/api/v2/gmp`, field names as IPO Guru's API documentation gives them.
 */

@Serializable
data class IpoGuruGmpResponse(
    val success: Boolean? = null,
    /** "free", "basic", …. */
    val plan: String? = null,
    /** Null rather than empty when absent, so a changed response shape is told apart. */
    val data: List<IpoGuruGmpRowDto>? = null,
)

@Serializable
data class IpoGuruGmpRowDto(
    val slug: String? = null,
    val name: String? = null,
    /** "Mainboard" or "SME". */
    val type: String? = null,
    /** "Open" or "Upcoming". */
    val status: String? = null,
    val gmp: IpoGuruGmpDto? = null,
)

@Serializable
data class IpoGuruGmpDto(
    /** The premium in ₹; negative for a discount. */
    val price: String? = null,
    val kostak: String? = null,
    @SerialName("subject_to_sauda") val subjectToSauda: String? = null,
    @SerialName("updated_at") val updatedAt: String? = null,
)
