package com.prabh.ipotracker.data.mapper

import com.prabh.ipotracker.domain.model.Ipo
import java.time.LocalDate

/* Recognising one issue filed under two symbols. */

/** Whether [other] is the same issue as this one, filed under a different symbol. */
internal fun Ipo.isSameIssueAs(other: Ipo): Boolean =
    sameIssue(Keyed(this), Keyed(other))

/**
 * Aggregator symbol → exchange symbol, for aggregator rows that describe an exchange issue under
 * another code.
 */
internal fun aggregatorAliases(
    aggregator: List<Ipo>,
    exchange: List<Ipo>,
    stored: List<Ipo>,
): Map<String, String> {
    val exchangeSymbols = exchange.mapTo(HashSet()) { it.symbol }
    val aggregatorSymbols = aggregator.mapTo(HashSet()) { it.symbol }
    val fromExchange = IssueMatcher(exchange)
    // A stored row the aggregator still files under its own symbol is one of its issues, not a
    // target to fold another of them into.
    val fromStored = IssueMatcher(
        stored.filter { it.symbol !in aggregatorSymbols && it.symbol !in exchangeSymbols },
    )

    return buildMap {
        aggregator.forEach { row ->
            if (row.symbol in exchangeSymbols) return@forEach
            val onExchange = fromExchange.symbolsMatching(row)
            val target = when {
                onExchange.isNotEmpty() -> onExchange.singleOrNull()
                else -> fromStored.symbolsMatching(row).singleOrNull()
            }
            if (target != null) put(row.symbol, target)
        }
    }
}

/**
 * Stored symbol → exchange symbol, for stored rows that duplicate an issue the exchange lists under
 * another symbol: left by an earlier aggregator code, or by a symbol the exchange has since
 * changed.
 */
internal fun storedDuplicates(stored: List<Ipo>, exchange: List<Ipo>): Map<String, String> {
    if (exchange.isEmpty()) return emptyMap()
    val exchangeSymbols = exchange.mapTo(HashSet()) { it.symbol }
    return uniqueMatches(stored.filter { it.symbol !in exchangeSymbols }, exchange)
}

/** Each row's symbol → the symbol of the one candidate that is the same issue. */
internal fun uniqueMatches(rows: List<Ipo>, candidates: List<Ipo>): Map<String, String> {
    if (rows.isEmpty() || candidates.isEmpty()) return emptyMap()
    val matcher = IssueMatcher(candidates)
    return buildMap {
        rows.forEach { row ->
            matcher.symbolsMatching(row).singleOrNull()?.let { put(row.symbol, it) }
        }
    }
}

/**
 * [uniqueMatches] for a source that names issues but gives no dates: the names must match, allowing
 * one extra word, and the match must be the only one.
 */
internal fun uniqueNameMatches(rows: List<Ipo>, candidates: List<Ipo>): Map<String, String> {
    val keyed = candidates.map(::Keyed).filter { it.words.isNotEmpty() }
    return buildMap {
        rows.forEach { ipo ->
            val row = Keyed(ipo)
            if (row.words.isEmpty()) return@forEach
            keyed.filter { nameSimilarity(row.words, it.words) >= MIN_NAME_SIMILARITY }
                .map { it.ipo.symbol }
                .distinct()
                .singleOrNull()
                ?.let { put(ipo.symbol, it) }
        }
    }
}

// --- Matching ------------------------------------------------------------------------

/** An issue with its name normalised once, since matching compares it many times. */
private class Keyed(val ipo: Ipo) {
    val words: Set<String> = normalizeIssueName(ipo.companyName).toSet()
}

/** Looks candidates up by date and by exact name instead of comparing every pair. */
private class IssueMatcher(candidates: List<Ipo>) {

    private val keyed = candidates.map(::Keyed)
    private val byOpen = keyed.filter { it.ipo.openDate != null }.groupBy { it.ipo.openDate!! }
    private val byClose = keyed.filter { it.ipo.closeDate != null }.groupBy { it.ipo.closeDate!! }
    private val byName = keyed.groupBy { it.words }

    /** Distinct symbols of the candidates that are the same issue as [ipo]. */
    fun symbolsMatching(ipo: Ipo): List<String> {
        val row = Keyed(ipo)
        val pool = LinkedHashSet<Keyed>()
        ipo.openDate?.let { pool += around(byOpen, it) }
        ipo.closeDate?.let { pool += around(byClose, it) }
        byName[row.words]?.let { pool += it }
        return pool.filter { sameIssue(row, it) }.map { it.ipo.symbol }.distinct()
    }

    private fun around(index: Map<LocalDate, List<Keyed>>, date: LocalDate): List<Keyed> =
        (-DATE_TOLERANCE_DAYS..DATE_TOLERANCE_DAYS).flatMap { index[date.plusDays(it)].orEmpty() }
}

private fun sameIssue(a: Keyed, b: Keyed): Boolean {
    if (a.ipo.symbol.equals(b.ipo.symbol, ignoreCase = true)) return false
    if (a.words.isEmpty() || b.words.isEmpty()) return false

    val opens = datesAgree(a.ipo.openDate, b.ipo.openDate)
    val closes = datesAgree(a.ipo.closeDate, b.ipo.closeDate)
    if (opens == false || closes == false) return false

    val dated = opens == true || closes == true
    return if (dated) nameSimilarity(a.words, b.words) >= MIN_NAME_SIMILARITY else a.words == b.words
}

/** Null when either date is unknown, so "no evidence" is not read as agreement. */
private fun datesAgree(a: LocalDate?, b: LocalDate?): Boolean? =
    if (a == null || b == null) null
    else !a.isBefore(b.minusDays(DATE_TOLERANCE_DAYS)) && !a.isAfter(b.plusDays(DATE_TOLERANCE_DAYS))

/** The aggregator and the exchange agree on dates; a day absorbs a time-zone slip. */
private const val DATE_TOLERANCE_DAYS = 1L
