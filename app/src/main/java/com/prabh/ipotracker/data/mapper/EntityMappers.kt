package com.prabh.ipotracker.data.mapper

import com.prabh.ipotracker.core.util.DateUtils
import com.prabh.ipotracker.data.local.database.CompanyProfileEntity
import com.prabh.ipotracker.data.local.database.DemandPointEntity
import com.prabh.ipotracker.data.local.database.DocumentEntity
import com.prabh.ipotracker.data.local.database.FinancialsEntity
import com.prabh.ipotracker.data.local.database.GmpQuoteEntity
import com.prabh.ipotracker.data.local.database.IpoEntity
import com.prabh.ipotracker.data.local.database.NewsEntity
import com.prabh.ipotracker.data.local.database.SubscriptionSnapshotEntity
import com.prabh.ipotracker.data.local.database.WatchlistEntity
import com.prabh.ipotracker.domain.model.CompanyProfile
import com.prabh.ipotracker.domain.model.DemandPoint
import com.prabh.ipotracker.domain.model.DocumentType
import com.prabh.ipotracker.domain.model.FinancialPeriod
import com.prabh.ipotracker.domain.model.Financials
import com.prabh.ipotracker.domain.model.GmpQuote
import com.prabh.ipotracker.domain.model.InvestorCategory
import com.prabh.ipotracker.domain.model.Ipo
import com.prabh.ipotracker.domain.model.IpoBoard
import com.prabh.ipotracker.domain.model.IpoDocument
import com.prabh.ipotracker.domain.model.NewsArticle
import com.prabh.ipotracker.domain.model.PriceBand
import com.prabh.ipotracker.domain.model.SubscriptionCategory
import com.prabh.ipotracker.domain.model.SubscriptionSnapshot
import com.prabh.ipotracker.domain.model.WatchlistEntry
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.time.Instant
import java.time.LocalDate

/** Entity <-> domain conversion. */

private val json = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
}

// --- JSON column shapes -------------------------------------------------------

@Serializable
private data class CategoryJson(
    val category: String,
    val label: String,
    val sharesOffered: Long? = null,
    val sharesBid: Long? = null,
    val times: Double? = null,
)

@Serializable
private data class PeriodJson(
    val label: String,
    val periodEnd: Long? = null,
    val revenue: Double? = null,
    val profitAfterTax: Double? = null,
    val totalAssets: Double? = null,
    val totalLiabilities: Double? = null,
    val netWorth: Double? = null,
    val earningsPerShare: Double? = null,
    val returnOnEquityPercent: Double? = null,
    val priceToEarnings: Double? = null,
)

private fun encodeStrings(values: List<String>): String =
    runCatching { json.encodeToString(values) }.getOrDefault("[]")

private fun decodeStrings(raw: String?): List<String> =
    if (raw.isNullOrBlank()) emptyList()
    else runCatching { json.decodeFromString<List<String>>(raw) }.getOrDefault(emptyList())

// --- Primitive conversions ----------------------------------------------------

private fun LocalDate?.toEpochDayOrNull(): Long? = this?.toEpochDay()
private fun Long?.toLocalDateOrNull(): LocalDate? = this?.let(LocalDate::ofEpochDay)
private fun Instant.toMillis(): Long = toEpochMilli()
private fun Long.toInstant(): Instant = Instant.ofEpochMilli(this)

// --- Ipo ----------------------------------------------------------------------

fun IpoEntity.toDomain(): Ipo = Ipo(
    symbol = symbol,
    companyName = companyName,
    board = runCatching { IpoBoard.valueOf(board) }.getOrDefault(IpoBoard.UNKNOWN),
    series = series,
    priceBand = PriceBand(priceMin, priceMax),
    issuePrice = issuePrice,
    faceValue = faceValue,
    lotSize = lotSize,
    issueSizeShares = issueSizeShares,
    issueSizeText = issueSizeText,
    issueType = issueType,
    openDate = openDate.toLocalDateOrNull(),
    closeDate = closeDate.toLocalDateOrNull(),
    listingDate = listingDate.toLocalDateOrNull(),
    allotmentDate = allotmentDate.toLocalDateOrNull(),
    refundDate = refundDate.toLocalDateOrNull(),
    dematCreditDate = dematCreditDate.toLocalDateOrNull(),
    totalIssueSizeCrore = totalIssueSizeCrore,
    freshIssueCrore = freshIssueCrore,
    offerForSaleCrore = offerForSaleCrore,
    logoUrl = logoUrl,
    detailsUrl = detailsUrl,
    registrarName = registrarName,
    registrarAddress = registrarAddress,
    registrarContact = registrarContact,
    leadManagers = decodeStrings(leadManagers),
    exchange = exchange,
    overallSubscription = overallSubscription,
    subscriptionUpdatedAt = subscriptionUpdatedAt,
    lastUpdated = lastUpdated.toInstant(),
)

fun Ipo.toEntity(detailFetchedAt: Long? = null): IpoEntity = IpoEntity(
    symbol = symbol,
    companyName = companyName,
    board = board.name,
    series = series,
    priceMin = priceBand.min,
    priceMax = priceBand.max,
    issuePrice = issuePrice,
    faceValue = faceValue,
    lotSize = lotSize,
    issueSizeShares = issueSizeShares,
    issueSizeText = issueSizeText,
    issueType = issueType,
    openDate = openDate.toEpochDayOrNull(),
    closeDate = closeDate.toEpochDayOrNull(),
    listingDate = listingDate.toEpochDayOrNull(),
    allotmentDate = allotmentDate.toEpochDayOrNull(),
    refundDate = refundDate.toEpochDayOrNull(),
    dematCreditDate = dematCreditDate.toEpochDayOrNull(),
    totalIssueSizeCrore = totalIssueSizeCrore,
    freshIssueCrore = freshIssueCrore,
    offerForSaleCrore = offerForSaleCrore,
    logoUrl = logoUrl,
    detailsUrl = detailsUrl,
    registrarName = registrarName,
    registrarAddress = registrarAddress,
    registrarContact = registrarContact,
    leadManagers = encodeStrings(leadManagers),
    exchange = exchange,
    overallSubscription = overallSubscription,
    subscriptionUpdatedAt = subscriptionUpdatedAt,
    lastUpdated = lastUpdated.toMillis(),
    detailFetchedAt = detailFetchedAt,
)

// --- Subscription -------------------------------------------------------------

fun SubscriptionSnapshotEntity.toDomain(): SubscriptionSnapshot {
    val rows = runCatching { json.decodeFromString<List<CategoryJson>>(categoriesJson) }
        .getOrDefault(emptyList())
    return SubscriptionSnapshot(
        symbol = symbol,
        categories = rows.map {
            SubscriptionCategory(
                category = runCatching { InvestorCategory.valueOf(it.category) }
                    .getOrDefault(InvestorCategory.OTHER),
                label = it.label,
                sharesOffered = it.sharesOffered,
                sharesBid = it.sharesBid,
                times = it.times,
            )
        },
        overallTimes = overallTimes,
        exchangeUpdatedAt = exchangeUpdatedAt,
        capturedAt = capturedAt.toInstant(),
    )
}

fun SubscriptionSnapshot.toEntity(): SubscriptionSnapshotEntity = SubscriptionSnapshotEntity(
    symbol = symbol,
    categoriesJson = runCatching {
        json.encodeToString(
            categories.map {
                CategoryJson(
                    category = it.category.name,
                    label = it.label,
                    sharesOffered = it.sharesOffered,
                    sharesBid = it.sharesBid,
                    times = it.times,
                )
            },
        )
    }.getOrDefault("[]"),
    overallTimes = overallTimes,
    exchangeUpdatedAt = exchangeUpdatedAt,
    capturedAt = capturedAt.toMillis(),
)

// --- Demand curve -------------------------------------------------------------

fun DemandPointEntity.toDomain(): DemandPoint = DemandPoint(price, cumulativeQuantity)

fun DemandPoint.toEntity(symbol: String, capturedAt: Instant): DemandPointEntity =
    DemandPointEntity(
        symbol = symbol,
        price = price,
        cumulativeQuantity = cumulativeQuantity,
        capturedAt = capturedAt.toMillis(),
    )

// --- Documents ----------------------------------------------------------------

fun DocumentEntity.toDomain(): IpoDocument = IpoDocument(
    symbol = symbol,
    type = runCatching { DocumentType.valueOf(type) }.getOrDefault(DocumentType.OTHER),
    title = title,
    url = url,
)

fun IpoDocument.toEntity(): DocumentEntity = DocumentEntity(
    symbol = symbol,
    url = url,
    type = type.name,
    title = title,
)

// --- GMP ----------------------------------------------------------------------

fun GmpQuoteEntity.toDomain(): GmpQuote = GmpQuote(
    symbol = symbol,
    gmp = gmp,
    kostak = kostak,
    subjectToSauda = subjectToSauda,
    source = source,
    observedAt = observedAt.toInstant(),
    observedOn = LocalDate.ofEpochDay(observedOn),
)

fun GmpQuote.toEntity(): GmpQuoteEntity = GmpQuoteEntity(
    symbol = symbol,
    observedOn = observedOn.toEpochDay(),
    gmp = gmp,
    kostak = kostak,
    subjectToSauda = subjectToSauda,
    source = source,
    observedAt = observedAt.toMillis(),
)

// --- Financials ---------------------------------------------------------------

fun FinancialsEntity.toDomain(): Financials {
    val periods = runCatching { json.decodeFromString<List<PeriodJson>>(periodsJson) }
        .getOrDefault(emptyList())
    return Financials(
        symbol = symbol,
        source = source,
        fetchedAt = fetchedAt.toInstant(),
        periods = periods.map {
            FinancialPeriod(
                label = it.label,
                periodEnd = it.periodEnd.toLocalDateOrNull(),
                revenue = it.revenue,
                profitAfterTax = it.profitAfterTax,
                totalAssets = it.totalAssets,
                totalLiabilities = it.totalLiabilities,
                netWorth = it.netWorth,
                earningsPerShare = it.earningsPerShare,
                returnOnEquityPercent = it.returnOnEquityPercent,
                priceToEarnings = it.priceToEarnings,
            )
        },
    )
}

fun Financials.toEntity(): FinancialsEntity = FinancialsEntity(
    symbol = symbol,
    source = source,
    fetchedAt = fetchedAt.toMillis(),
    periodsJson = runCatching {
        json.encodeToString(
            periods.map {
                PeriodJson(
                    label = it.label,
                    periodEnd = it.periodEnd.toEpochDayOrNull(),
                    revenue = it.revenue,
                    profitAfterTax = it.profitAfterTax,
                    totalAssets = it.totalAssets,
                    totalLiabilities = it.totalLiabilities,
                    netWorth = it.netWorth,
                    earningsPerShare = it.earningsPerShare,
                    returnOnEquityPercent = it.returnOnEquityPercent,
                    priceToEarnings = it.priceToEarnings,
                )
            },
        )
    }.getOrDefault("[]"),
)

// --- Company profile ----------------------------------------------------------

fun CompanyProfileEntity.toDomain(): CompanyProfile = CompanyProfile(
    symbol = symbol,
    description = description,
    industry = industry,
    businessModel = businessModel,
    promoters = decodeStrings(promotersJson),
    website = website,
    registeredOffice = registeredOffice,
    foundedYear = foundedYear,
    logoUrl = logoUrl,
    strengths = decodeStrings(strengthsJson),
    risks = decodeStrings(risksJson),
    source = source,
    fetchedAt = fetchedAt.toInstant(),
)

fun CompanyProfile.toEntity(): CompanyProfileEntity = CompanyProfileEntity(
    symbol = symbol,
    description = description,
    industry = industry,
    businessModel = businessModel,
    promotersJson = encodeStrings(promoters),
    website = website,
    registeredOffice = registeredOffice,
    foundedYear = foundedYear,
    logoUrl = logoUrl,
    strengthsJson = encodeStrings(strengths),
    risksJson = encodeStrings(risks),
    source = source,
    fetchedAt = fetchedAt.toMillis(),
)

// --- News ---------------------------------------------------------------------

fun NewsEntity.toDomain(): NewsArticle = NewsArticle(
    id = id,
    symbol = symbol,
    title = title,
    sourceName = sourceName,
    url = url,
    publishedAt = publishedAt?.toInstant(),
    snippet = snippet,
)

fun NewsArticle.toEntity(fetchedAt: Instant): NewsEntity = NewsEntity(
    id = id,
    symbol = symbol,
    title = title,
    sourceName = sourceName,
    url = url,
    publishedAt = publishedAt?.toMillis(),
    snippet = snippet,
    fetchedAt = fetchedAt.toMillis(),
)

// --- Watchlist ----------------------------------------------------------------

fun WatchlistEntity.toDomain(): WatchlistEntry = WatchlistEntry(
    symbol = symbol,
    addedAt = addedAt.toInstant(),
    notifyOnOpen = notifyOnOpen,
    notifyOnClose = notifyOnClose,
    notifyOnAllotment = notifyOnAllotment,
    notifyOnListing = notifyOnListing,
)

fun WatchlistEntry.toEntity(): WatchlistEntity = WatchlistEntity(
    symbol = symbol,
    addedAt = addedAt.toMillis(),
    notifyOnOpen = notifyOnOpen,
    notifyOnClose = notifyOnClose,
    notifyOnAllotment = notifyOnAllotment,
    notifyOnListing = notifyOnListing,
)

/** Convenience for GMP rows written today. */
fun todayInIst(): LocalDate = DateUtils.today()
