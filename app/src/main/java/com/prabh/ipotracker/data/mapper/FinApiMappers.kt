package com.prabh.ipotracker.data.mapper

import com.prabh.ipotracker.core.util.DateUtils
import com.prabh.ipotracker.core.util.Formatters
import com.prabh.ipotracker.data.remote.finapi.FinApiIpoDto
import com.prabh.ipotracker.data.remote.finapi.FinApiSubscriptionDto
import com.prabh.ipotracker.data.remote.finapi.FinApiSubscriptionRowDto
import com.prabh.ipotracker.domain.model.DocumentType
import com.prabh.ipotracker.domain.model.InvestorCategory
import com.prabh.ipotracker.domain.model.Ipo
import com.prabh.ipotracker.domain.model.IpoBoard
import com.prabh.ipotracker.domain.model.IpoDocument
import com.prabh.ipotracker.domain.model.PriceBand
import com.prabh.ipotracker.domain.model.SubscriptionCategory
import com.prabh.ipotracker.domain.model.SubscriptionSnapshot
import java.time.Instant
import java.time.LocalDate

/** Converts the FinAPI payload into domain models. */

private const val LAKH = 100_000.0

/** Shares "reserved"/"applied" are quoted in lakh. */
private fun String?.lakhToShares(): Long? = parseDecimal(this)?.times(LAKH)?.toLong()

/** Reads a number out of a currency or unit-suffixed string. */
private fun parseDecimal(raw: String?): Double? {
    val value = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    val digits = value.filter { it.isDigit() || it == '.' }
    if (digits.isEmpty() || digits == ".") return null
    val magnitude = digits.toDoubleOrNull() ?: return null
    // A leading minus can sit before or after the currency symbol.
    val isNegative = value.trimStart().startsWith('-') || value.contains("-₹") || value.contains("₹-")
    return if (isNegative) -magnitude else magnitude
}

private fun parseIsoDate(raw: String?): LocalDate? {
    val value = raw?.trim()?.takeIf { it.isNotEmpty() && it != "-" } ?: return null
    return runCatching { LocalDate.parse(value) }.getOrNull()
        ?: DateUtils.parseNseDate(value)
}

private fun boardOfType(type: String?): IpoBoard = when {
    type == null -> IpoBoard.UNKNOWN
    type.equals("Mainboard", ignoreCase = true) -> IpoBoard.MAINBOARD
    type.equals("SME", ignoreCase = true) -> IpoBoard.SME
    // "SSE" is the Social Stock Exchange - neither a mainboard nor an SME equity IPO.
    else -> IpoBoard.UNKNOWN
}

/** A link is only usable if it is a real URL; the feed uses `"#"` as a placeholder. */
private fun usableLink(raw: String?): String? =
    raw?.trim()?.takeIf { it.length > 4 && it.startsWith("http", ignoreCase = true) }

// --- IPO ----------------------------------------------------------------------

fun FinApiIpoDto.toIpo(now: Instant): Ipo? {
    val code = symbol?.trim()?.takeIf { it.isNotEmpty() } ?: return null

    val priceNumbers = Formatters.extractNumbers(priceRange)
    val band = when (priceNumbers.size) {
        0 -> PriceBand(null, null)
        1 -> PriceBand(priceNumbers[0], priceNumbers[0])
        else -> PriceBand(priceNumbers.min(), priceNumbers.max())
    }

    return Ipo(
        symbol = code,
        companyName = name?.trim()?.takeIf { it.isNotEmpty() } ?: code,
        board = boardOfType(type),
        priceBand = band,
        lotSize = parseDecimal(lotSize)?.toInt()?.takeIf { it > 0 },
        openDate = parseIsoDate(schedule?.startDate),
        closeDate = parseIsoDate(schedule?.endDate),
        listingDate = parseIsoDate(schedule?.listingDate),
        allotmentDate = parseIsoDate(schedule?.allotmentFinalization),
        refundDate = parseIsoDate(schedule?.refundInitiation),
        dematCreditDate = parseIsoDate(schedule?.shareCredit),
        totalIssueSizeCrore = parseDecimal(issueSize?.totalIssueSize),
        freshIssueCrore = parseDecimal(issueSize?.freshIssue),
        offerForSaleCrore = parseDecimal(issueSize?.offerForSale),
        logoUrl = usableLink(logoUrl),
        detailsUrl = usableLink(detailsUrl),
        exchange = exchanges?.trim()?.takeIf { it.isNotEmpty() },
        overallSubscription = parseDecimal(subscriptionNumbers?.total?.subscription),
        lastUpdated = now,
    )
}

/** DRHP and RHP links, skipping the `"#"` placeholders. */
fun FinApiIpoDto.toDocuments(): List<IpoDocument> {
    val code = symbol?.trim()?.takeIf { it.isNotEmpty() } ?: return emptyList()
    return buildList {
        usableLink(drhpLink)?.let {
            add(
                IpoDocument(
                    symbol = code,
                    type = DocumentType.DRHP,
                    title = "Draft Red Herring Prospectus",
                    url = it,
                ),
            )
        }
        usableLink(rhpLink)?.let {
            add(
                IpoDocument(
                    symbol = code,
                    type = DocumentType.RHP,
                    title = "Red Herring Prospectus",
                    url = it,
                ),
            )
        }
    }
}

// --- Subscription -------------------------------------------------------------

private fun FinApiSubscriptionRowDto?.toCategory(
    category: InvestorCategory,
    label: String,
): SubscriptionCategory? {
    val row = this ?: return null
    val times = parseDecimal(row.subscription)
    val applied = row.applied.lakhToShares()
    if (times == null && applied == null) return null

    return SubscriptionCategory(
        category = category,
        label = label,
        sharesOffered = row.reserved.lakhToShares(),
        sharesBid = applied,
        times = times,
    )
}

fun FinApiSubscriptionDto.toSnapshot(symbol: String, now: Instant): SubscriptionSnapshot? {
    val rows = listOfNotNull(
        institutional.toCategory(InvestorCategory.QIB, "Qualified Institutional Buyers"),
        nii.toCategory(InvestorCategory.NII, "Non Institutional Investors"),
        retail.toCategory(InvestorCategory.RETAIL, "Retail Individual Investors"),
        employee.toCategory(InvestorCategory.EMPLOYEE, "Employees"),
        shareholder.toCategory(InvestorCategory.SHAREHOLDER, "Shareholders"),
        total.toCategory(InvestorCategory.TOTAL, "Total"),
    )
    if (rows.isEmpty()) return null

    return SubscriptionSnapshot(
        symbol = symbol,
        categories = rows,
        overallTimes = parseDecimal(total?.subscription),
        exchangeUpdatedAt = null,
        capturedAt = now,
    )
}
