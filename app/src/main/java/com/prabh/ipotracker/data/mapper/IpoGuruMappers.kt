package com.prabh.ipotracker.data.mapper

import com.prabh.ipotracker.core.AppConfig
import com.prabh.ipotracker.core.util.DateUtils
import com.prabh.ipotracker.data.remote.ipoguru.IpoGuruGmpResponse
import com.prabh.ipotracker.domain.model.GmpQuote
import com.prabh.ipotracker.domain.model.Ipo
import com.prabh.ipotracker.domain.model.IpoStatus
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter

/** IPO Guru's premiums as readings for the issues the app holds. */
fun IpoGuruGmpResponse.toGmpQuotes(known: List<Ipo>, now: Instant): List<GmpQuote> {
    val today = now.atZone(DateUtils.IST).toLocalDate()
    val candidates = known.filter { it.isBeforeListing(today) }

    // Placeholder symbols keep the entries apart until they are matched.
    val entries = data.orEmpty().mapIndexedNotNull { index, row ->
        val name = row.name?.trim()?.takeIf { it.isNotEmpty() } ?: return@mapIndexedNotNull null
        val gmp = row.gmp ?: return@mapIndexedNotNull null
        val premium = parseRupees(gmp.price) ?: return@mapIndexedNotNull null
        Triple(Ipo(symbol = "$ENTRY$index", companyName = name), premium, gmp)
    }
    val symbols = uniqueNameMatches(entries.map { it.first }, candidates)

    return entries.mapNotNull { (entry, premium, gmp) ->
        val symbol = symbols[entry.symbol] ?: return@mapNotNull null
        val observedAt = parseUpdatedAt(gmp.updatedAt) ?: now
        GmpQuote(
            symbol = symbol,
            gmp = premium,
            kostak = parseRupees(gmp.kostak),
            subjectToSauda = parseRupees(gmp.subjectToSauda),
            source = AppConfig.IpoGuru.SOURCE,
            observedAt = observedAt,
            observedOn = observedAt.atZone(DateUtils.IST).toLocalDate(),
        )
    }
}

private const val ENTRY = "ipoguru:"

/** Still taking bids, or closed and awaiting listing - when a premium is quoted. */
private fun Ipo.isBeforeListing(today: LocalDate): Boolean {
    if (deriveStatus(today) == IpoStatus.LISTED) return false
    // A record that never learned its listing date would otherwise stay a candidate forever.
    val close = closeDate ?: return true
    return !close.isBefore(today.minusDays(RECENT_CLOSE_DAYS))
}

private const val RECENT_CLOSE_DAYS = 10L

/**
 * `"7.5"`, `"₹7.5"`, `"-12"`, `"1,200"`, `"1,23,456"`. Null for blanks, placeholders such as
 * `"-"`, and anything that isn't one grouped number: IPO Guru sometimes packs several figures
 * into one field (`"300,900,4000"`), which must not be read as ₹3,00,90,04,000.
 */
internal fun parseRupees(raw: String?): Double? {
    val value = raw?.trim()?.replace("₹", "")?.replace(" ", "")?.takeIf { it.isNotEmpty() } ?: return null
    if (!SINGLE_AMOUNT.matches(value)) return null
    return value.replace(",", "").toDoubleOrNull()
}

/** One number, plain or with Western (1,234,567) or Indian (12,34,567) digit grouping. */
private val SINGLE_AMOUNT = Regex("^-?(\\d+|\\d{1,3}(,\\d{3})+|\\d{1,2}(,\\d{2})*,\\d{3})(\\.\\d+)?$")

/** ISO with an offset, or a local date-time read as IST; null when neither. */
private fun parseUpdatedAt(raw: String?): Instant? {
    val value = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    runCatching { return OffsetDateTime.parse(value).toInstant() }
    for (format in LOCAL_FORMATS) {
        runCatching { return LocalDateTime.parse(value, format).atZone(DateUtils.IST).toInstant() }
    }
    return null
}

private val LOCAL_FORMATS = listOf(
    DateTimeFormatter.ISO_LOCAL_DATE_TIME,
    DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"),
    DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"),
)
