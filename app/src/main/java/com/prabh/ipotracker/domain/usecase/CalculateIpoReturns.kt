package com.prabh.ipotracker.domain.usecase

import com.prabh.ipotracker.domain.model.Ipo

/** Result of an application sizing calculation. */
data class IpoCalculation(
    val lots: Int,
    val sharesPerLot: Int,
    val totalShares: Int,
    val pricePerShare: Double,
    val investment: Double,
    val expectedListingPrice: Double?,
    val expectedProceeds: Double?,
    val estimatedProfit: Double?,
    val roiPercent: Double?,
    val exceedsRetailLimit: Boolean,
) {
    val hasProjection: Boolean get() = expectedListingPrice != null
}

/** Sizes an IPO application and, when a premium is known, projects the outcome. */
class CalculateIpoReturnsUseCase {

    operator fun invoke(
        ipo: Ipo,
        lots: Int,
        gmpPerShare: Double? = null,
        priceOverride: Double? = null,
    ): IpoCalculation? {
        val sharesPerLot = ipo.lotSize ?: return null
        val price = priceOverride
            ?: ipo.priceBand.upper
            ?: ipo.issuePrice
            ?: return null

        val safeLots = lots.coerceAtLeast(1)
        val totalShares = sharesPerLot * safeLots
        val investment = totalShares * price

        val listingPrice = gmpPerShare?.let { price + it }
        val proceeds = listingPrice?.let { it * totalShares }
        val profit = proceeds?.let { it - investment }
        val roi = profit?.takeIf { investment > 0.0 }?.let { (it / investment) * 100.0 }

        return IpoCalculation(
            lots = safeLots,
            sharesPerLot = sharesPerLot,
            totalShares = totalShares,
            pricePerShare = price,
            investment = investment,
            expectedListingPrice = listingPrice,
            expectedProceeds = proceeds,
            estimatedProfit = profit,
            roiPercent = roi,
            exceedsRetailLimit = investment > RETAIL_LIMIT,
        )
    }

    /** Largest lot count that still fits inside the retail category. */
    fun maxRetailLots(ipo: Ipo): Int? {
        val sharesPerLot = ipo.lotSize ?: return null
        val price = ipo.priceBand.upper ?: ipo.issuePrice ?: return null
        val perLot = sharesPerLot * price
        if (perLot <= 0.0) return null
        return (RETAIL_LIMIT / perLot).toInt().coerceAtLeast(1)
    }

    companion object {
        /** SEBI's retail individual investor ceiling per application. */
        const val RETAIL_LIMIT = 200_000.0
    }
}
