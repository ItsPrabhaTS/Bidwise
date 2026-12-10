package com.prabh.ipotracker.domain.model

import java.time.Instant

/** Investor categories as the exchange reports them. */
enum class InvestorCategory {
    QIB,
    NII,
    NII_SMALL,
    NII_BIG,
    RETAIL,
    EMPLOYEE,
    SHAREHOLDER,
    ANCHOR,
    OTHER,
    TOTAL;

    val shortLabel: String
        get() = when (this) {
            QIB -> "QIB"
            NII -> "NII"
            NII_SMALL -> "NII (< ₹10L)"
            NII_BIG -> "NII (> ₹10L)"
            RETAIL -> "Retail"
            EMPLOYEE -> "Employee"
            SHAREHOLDER -> "Shareholder"
            ANCHOR -> "Anchor"
            OTHER -> "Other"
            TOTAL -> "Total"
        }

    companion object {
        /** Maps an exchange label onto a category. */
        fun fromLabel(raw: String): InvestorCategory {
            val value = raw.lowercase()
            return when {
                value.contains("total") -> TOTAL
                value.contains("anchor") -> ANCHOR
                value.contains("employee") -> EMPLOYEE
                value.contains("shareholder") || value.contains("policyholder") -> SHAREHOLDER
                value.contains("qualified institutional") || value.startsWith("qib") -> QIB
                value.contains("non institutional") || value.contains("non-institutional") -> when {
                    // Test the upper bound first: the small-NII label also contains "more than".
                    value.contains("up to") || value.contains("upto") ||
                        value.contains("less than") -> NII_SMALL
                    value.contains("more than") || value.contains("above") -> NII_BIG
                    else -> NII
                }
                value.contains("retail") ||
                    (value.contains("individual investors") && !value.contains("non")) -> RETAIL
                else -> OTHER
            }
        }
    }
}

/** One row of the subscription table. */
data class SubscriptionCategory(
    val category: InvestorCategory,
    val label: String,
    val sharesOffered: Long?,
    val sharesBid: Long?,
    val times: Double?,
)

/** A subscription reading at one moment. */
data class SubscriptionSnapshot(
    val symbol: String,
    val categories: List<SubscriptionCategory>,
    val overallTimes: Double?,
    val exchangeUpdatedAt: String?,
    val capturedAt: Instant,
) {
    fun category(target: InvestorCategory): SubscriptionCategory? =
        categories.firstOrNull { it.category == target }

    /** Categories worth charting, in the order investors read them. */
    val displayCategories: List<SubscriptionCategory>
        get() {
            val order = listOf(
                InvestorCategory.QIB,
                InvestorCategory.NII,
                InvestorCategory.NII_BIG,
                InvestorCategory.NII_SMALL,
                InvestorCategory.RETAIL,
                InvestorCategory.EMPLOYEE,
                InvestorCategory.SHAREHOLDER,
            )
            return categories
                .filter { it.category != InvestorCategory.TOTAL && it.times != null }
                .sortedBy { order.indexOf(it.category).takeIf { i -> i >= 0 } ?: Int.MAX_VALUE }
        }
}

/**
 * A point on the price-wise demand curve NSE publishes for live issues - how many shares were bid
 * at each price in the band.
 */
data class DemandPoint(val price: Double, val cumulativeQuantity: Double)
