package com.prabh.ipotracker.data.mapper

import com.prabh.ipotracker.core.AppConfig
import com.prabh.ipotracker.core.util.DateUtils
import com.prabh.ipotracker.data.remote.gmptoday.GmpTodayResponse
import com.prabh.ipotracker.domain.model.GmpQuote
import com.prabh.ipotracker.domain.model.Ipo
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime

/** The feed's premiums as readings for the issues the app holds. */
fun GmpTodayResponse.toGmpQuotes(known: List<Ipo>, now: Instant): List<GmpQuote> {
    val updated = updatedAt
        ?.let { runCatching { OffsetDateTime.parse(it).toInstant() }.getOrNull() }
        ?: now
    val day = updated.atZone(DateUtils.IST).toLocalDate()

    // Placeholder symbols keep the entries apart until they are matched.
    val entries = ipos.mapIndexedNotNull { index, dto ->
        val name = dto.name?.trim()?.takeIf { it.isNotEmpty() } ?: return@mapIndexedNotNull null
        val premium = dto.gmpMedian ?: return@mapIndexedNotNull null
        val entry = Ipo(
            symbol = "$FEED_ENTRY$index",
            companyName = name,
            openDate = parseFeedDate(dto.openDate),
            closeDate = parseFeedDate(dto.closeDate),
        )
        entry to premium
    }
    val symbols = uniqueMatches(entries.map { it.first }, known)

    return entries.mapNotNull { (entry, premium) ->
        val symbol = symbols[entry.symbol] ?: return@mapNotNull null
        GmpQuote(
            symbol = symbol,
            gmp = premium,
            kostak = null,
            subjectToSauda = null,
            source = AppConfig.GmpToday.SOURCE,
            observedAt = updated,
            observedOn = day,
        )
    }
}

private const val FEED_ENTRY = "gmptoday:"

private fun parseFeedDate(raw: String?): LocalDate? =
    raw?.trim()?.takeIf { it.isNotEmpty() }?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
