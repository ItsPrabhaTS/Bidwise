package com.prabh.ipotracker.data.mapper

import com.prabh.ipotracker.core.util.DateUtils
import com.prabh.ipotracker.core.util.Formatters
import com.prabh.ipotracker.data.remote.nse.NseActiveCategoryDto
import com.prabh.ipotracker.data.remote.nse.NseCurrentIssueDto
import com.prabh.ipotracker.data.remote.nse.NseDemandGraphDto
import com.prabh.ipotracker.data.remote.nse.NseIpoDetailDto
import com.prabh.ipotracker.data.remote.nse.NsePastIssueDto
import com.prabh.ipotracker.data.remote.nse.NseUpcomingIssueDto
import com.prabh.ipotracker.domain.model.DemandPoint
import com.prabh.ipotracker.domain.model.InvestorCategory
import com.prabh.ipotracker.domain.model.Ipo
import com.prabh.ipotracker.domain.model.IpoBoard
import com.prabh.ipotracker.domain.model.PriceBand
import com.prabh.ipotracker.domain.model.SubscriptionCategory
import com.prabh.ipotracker.domain.model.SubscriptionSnapshot
import java.time.Instant

/** Converts NSE's wire format into domain models. */

private const val LAKH = 100_000.0

private fun String?.toDoubleOrNullSafe(): Double? =
    this?.trim()?.trim('"')?.replace(",", "")
        ?.takeIf { it.isNotEmpty() && it != "-" && it != "NA" }
        ?.toDoubleOrNull()

private fun String?.toLongOrNullSafe(): Long? = toDoubleOrNullSafe()?.toLong()

private fun String?.cleaned(): String? =
    this?.trim()?.trim('"')?.replace(Regex("\\s+"), " ")
        ?.takeIf { it.isNotEmpty() && it != "-" && it != "NA" }

/** Maps a series/security-type code onto a board. */
private fun boardOf(code: String?): IpoBoard = when {
    code == null -> IpoBoard.UNKNOWN
    code.equals("SME", ignoreCase = true) -> IpoBoard.SME
    code.equals("EQ", ignoreCase = true) -> IpoBoard.MAINBOARD
    // "IV" is an InvIT and "IT" a REIT - neither is a mainboard equity IPO.
    else -> IpoBoard.UNKNOWN
}

private fun priceBandOf(raw: String?): PriceBand {
    val numbers = Formatters.extractNumbers(raw)
    return when (numbers.size) {
        0 -> PriceBand(null, null)
        1 -> PriceBand(numbers[0], numbers[0])
        else -> PriceBand(numbers.min(), numbers.max())
    }
}

fun NseCurrentIssueDto.toIpo(now: Instant): Ipo? {
    val code = symbol.cleaned() ?: return null
    return Ipo(
        symbol = code,
        companyName = companyName.cleaned() ?: code,
        board = boardOf(series),
        series = series.cleaned(),
        priceBand = priceBandOf(issuePrice),
        issueSizeShares = issueSize.toLongOrNullSafe(),
        openDate = DateUtils.parseNseDate(issueStartDate),
        closeDate = DateUtils.parseNseDate(issueEndDate),
        // This endpoint tags each row with a category and normally sends the "Total" row for a live
        // issue.
        overallSubscription = when {
            category == null -> noOfTime.toDoubleOrNullSafe()
            category.equals("Total", ignoreCase = true) -> noOfTime.toDoubleOrNullSafe()
            else -> null
        },
        exchange = "NSE",
        lastUpdated = now,
    )
}

fun NseUpcomingIssueDto.toIpo(now: Instant): Ipo? {
    val code = symbol.cleaned() ?: return null
    return Ipo(
        symbol = code,
        companyName = companyName.cleaned() ?: code,
        board = boardOf(series),
        series = series.cleaned(),
        priceBand = priceBandOf(issuePrice),
        issueSizeShares = issueSize.toLongOrNullSafe(),
        openDate = DateUtils.parseNseDate(issueStartDate),
        closeDate = DateUtils.parseNseDate(issueEndDate),
        exchange = "NSE",
        lastUpdated = now,
    )
}

fun NsePastIssueDto.toIpo(now: Instant): Ipo? {
    val code = symbol.cleaned() ?: return null
    return Ipo(
        symbol = code,
        companyName = (company ?: companyName).cleaned() ?: code,
        board = boardOf(securityType),
        priceBand = priceBandOf(priceRange),
        // Once an issue is priced, the final figure supersedes the band.
        issuePrice = issuePrice.toDoubleOrNullSafe(),
        openDate = DateUtils.parseNseDate(ipoStartDate),
        closeDate = DateUtils.parseNseDate(ipoEndDate),
        listingDate = DateUtils.parseNseDate(listingDate),
        exchange = "NSE",
        lastUpdated = now,
    )
}

/** Fills gaps in this record from [incoming] without discarding known values. */
fun Ipo.mergedWith(incoming: Ipo): Ipo = copy(
    companyName = incoming.companyName.takeIf { it.isNotBlank() && it != incoming.symbol }
        ?: companyName,
    board = if (incoming.board != IpoBoard.UNKNOWN) incoming.board else board,
    series = incoming.series ?: series,
    priceBand = if (!incoming.priceBand.isEmpty) incoming.priceBand else priceBand,
    issuePrice = incoming.issuePrice ?: issuePrice,
    faceValue = incoming.faceValue ?: faceValue,
    lotSize = incoming.lotSize ?: lotSize,
    issueSizeShares = incoming.issueSizeShares ?: issueSizeShares,
    issueSizeText = incoming.issueSizeText ?: issueSizeText,
    issueType = incoming.issueType ?: issueType,
    openDate = incoming.openDate ?: openDate,
    closeDate = incoming.closeDate ?: closeDate,
    listingDate = incoming.listingDate ?: listingDate,
    allotmentDate = incoming.allotmentDate ?: allotmentDate,
    refundDate = incoming.refundDate ?: refundDate,
    dematCreditDate = incoming.dematCreditDate ?: dematCreditDate,
    totalIssueSizeCrore = incoming.totalIssueSizeCrore ?: totalIssueSizeCrore,
    freshIssueCrore = incoming.freshIssueCrore ?: freshIssueCrore,
    offerForSaleCrore = incoming.offerForSaleCrore ?: offerForSaleCrore,
    logoUrl = incoming.logoUrl ?: logoUrl,
    detailsUrl = incoming.detailsUrl ?: detailsUrl,
    registrarName = incoming.registrarName ?: registrarName,
    registrarAddress = incoming.registrarAddress ?: registrarAddress,
    registrarContact = incoming.registrarContact ?: registrarContact,
    leadManagers = incoming.leadManagers.ifEmpty { leadManagers },
    exchange = incoming.exchange ?: exchange,
    overallSubscription = incoming.overallSubscription ?: overallSubscription,
    subscriptionUpdatedAt = incoming.subscriptionUpdatedAt ?: subscriptionUpdatedAt,
    lastUpdated = maxOf(lastUpdated, incoming.lastUpdated),
)

/** Applies the parsed "Issue Information" table on top of an issue. */
fun Ipo.withIssueInfo(parsed: NseIssueInfoParser.ParsedIssueInfo): Ipo = copy(
    openDate = parsed.openDate ?: openDate,
    closeDate = parsed.closeDate ?: closeDate,
    priceBand = if (!parsed.priceBand.isEmpty) parsed.priceBand else priceBand,
    faceValue = parsed.faceValue ?: faceValue,
    lotSize = parsed.lotSize ?: lotSize,
    issueSizeText = parsed.issueSizeText ?: issueSizeText,
    issueType = parsed.issueType ?: issueType,
    registrarName = parsed.registrarName ?: registrarName,
    registrarAddress = parsed.registrarAddress ?: registrarAddress,
    registrarContact = parsed.registrarContact ?: registrarContact,
    leadManagers = parsed.leadManagers.ifEmpty { leadManagers },
)

/** Builds a subscription snapshot from the detail endpoint's `bidDetails`. */
fun NseIpoDetailDto.toSubscriptionSnapshot(symbol: String, now: Instant): SubscriptionSnapshot? {
    val rows = bidDetails.mapNotNull { row ->
        val label = row.category.cleaned() ?: return@mapNotNull null
        if (label.equals("Category", ignoreCase = true)) return@mapNotNull null
        SubscriptionCategory(
            category = InvestorCategory.fromLabel(label),
            label = label,
            sharesOffered = row.noOfSharesOffered.toLongOrNullSafe(),
            sharesBid = row.noOfsharesBid.toLongOrNullSafe(),
            times = row.noOfTime.toDoubleOrNullSafe(),
        )
    }
    if (rows.isEmpty()) return null

    return SubscriptionSnapshot(
        symbol = symbol,
        categories = rows,
        overallTimes = rows.firstOrNull { it.category == InvestorCategory.TOTAL }?.times
            ?: demandGraph?.noOfTimesIssueSubscribed.toDoubleOrNullSafe(),
        exchangeUpdatedAt = activeCat?.updateTime.cleaned()
            ?: demandGraph?.timestamp.cleaned(),
        capturedAt = now,
    )
}

/** Builds a snapshot from `/api/ipo-active-category`. */
fun NseActiveCategoryDto.toSubscriptionSnapshot(symbol: String, now: Instant): SubscriptionSnapshot? {
    val rows = dataList.mapNotNull { row ->
        val label = row.category.cleaned() ?: return@mapNotNull null
        if (row.srNo?.trim().equals("Sr.No.", ignoreCase = true)) return@mapNotNull null
        if (label.equals("Category", ignoreCase = true)) return@mapNotNull null

        val times = row.noOfTotalMeant.toDoubleOrNullSafe()
        val bid = row.noOfSharesBid.toLongOrNullSafe()
        if (times == null && bid == null) return@mapNotNull null

        SubscriptionCategory(
            category = InvestorCategory.fromLabel(label),
            label = label,
            sharesOffered = row.noOfShareOffered.toLongOrNullSafe(),
            sharesBid = bid,
            times = times,
        )
    }
    if (rows.isEmpty()) return null

    return SubscriptionSnapshot(
        symbol = symbol,
        categories = rows,
        overallTimes = rows.firstOrNull { it.category == InvestorCategory.TOTAL }?.times,
        exchangeUpdatedAt = updateTime.cleaned(),
        capturedAt = now,
    )
}

/** Converts the price-wise demand curve. */
fun NseDemandGraphDto.toDemandPoints(): List<DemandPoint> =
    graphData.mapNotNull { point ->
        val price = point.type.toDoubleOrNullSafe() ?: return@mapNotNull null
        val quantity = point.value.toDoubleOrNullSafe() ?: return@mapNotNull null
        DemandPoint(price = price, cumulativeQuantity = quantity * LAKH)
    }.sortedBy { it.price }
