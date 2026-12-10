package com.prabh.ipotracker.core.util

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeFormatterBuilder
import java.time.temporal.ChronoUnit
import java.util.Locale

/** Date handling for Indian primary-market data. */
object DateUtils {

    val IST: ZoneId = ZoneId.of("Asia/Kolkata")

    /**
     * NSE is inconsistent about month casing across endpoints - `23-Jul-2026` from the issue APIs,
     * `24-JUL-2026` from the past-issues API.
     */
    private val NSE_DATE: DateTimeFormatter = DateTimeFormatterBuilder()
        .parseCaseInsensitive()
        .appendPattern("dd-MMM-yyyy")
        .toFormatter(Locale.ENGLISH)

    private val ALT_FORMATS: List<DateTimeFormatter> = listOf(
        DateTimeFormatterBuilder().parseCaseInsensitive()
            .appendPattern("dd-MMM-yy").toFormatter(Locale.ENGLISH),
        DateTimeFormatter.ofPattern("dd/MM/yyyy", Locale.ENGLISH),
        DateTimeFormatter.ofPattern("yyyy-MM-dd", Locale.ENGLISH),
        DateTimeFormatterBuilder().parseCaseInsensitive()
            .appendPattern("dd MMM yyyy").toFormatter(Locale.ENGLISH),
    )

    private val DISPLAY_SHORT = DateTimeFormatter.ofPattern("dd MMM", Locale.ENGLISH)
    private val DISPLAY_FULL = DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.ENGLISH)
    private val DISPLAY_WEEKDAY = DateTimeFormatter.ofPattern("EEE, dd MMM", Locale.ENGLISH)
    private val DISPLAY_TIME = DateTimeFormatter.ofPattern("dd MMM, h:mm a", Locale.ENGLISH)

    fun today(): LocalDate = LocalDate.now(IST)

    /** Parses any date shape NSE has been observed to return. */
    fun parseNseDate(raw: String?): LocalDate? {
        val value = raw?.trim()?.trim('"')?.takeIf { it.isNotEmpty() && it != "-" && it != "NA" }
            ?: return null
        runCatching { return LocalDate.parse(value, NSE_DATE) }
        ALT_FORMATS.forEach { fmt -> runCatching { return LocalDate.parse(value, fmt) } }
        return null
    }

    /** Extracts both ends of an "Issue Period" string such as `23-Jul-2026 to 27-Jul-2026`. */
    fun parseDateRange(raw: String?): Pair<LocalDate?, LocalDate?> {
        val value = raw?.trim()?.trim('"') ?: return null to null
        val parts = value.split(Regex("(?i)\\s+to\\s+|\\s*-\\s*(?=\\d{2}-)"))
        if (parts.size < 2) return parseNseDate(value) to null
        return parseNseDate(parts[0]) to parseNseDate(parts[1])
    }

    fun format(date: LocalDate?, style: DateStyle = DateStyle.SHORT): String = when {
        date == null -> "—"
        style == DateStyle.SHORT -> date.format(DISPLAY_SHORT)
        style == DateStyle.FULL -> date.format(DISPLAY_FULL)
        else -> date.format(DISPLAY_WEEKDAY)
    }

    fun formatInstant(instant: Instant?): String =
        instant?.atZone(IST)?.format(DISPLAY_TIME) ?: "—"

    /** "just now" / "12 min ago" / "3 h ago" / "5 Jan" - for cache freshness labels. */
    fun relativeTime(instant: Instant?, now: Instant = Instant.now()): String {
        if (instant == null) return "never"
        val minutes = ChronoUnit.MINUTES.between(instant, now)
        return when {
            minutes < 1 -> "just now"
            minutes < 60 -> "$minutes min ago"
            minutes < 24 * 60 -> "${minutes / 60} h ago"
            minutes < 7 * 24 * 60 -> "${minutes / (60 * 24)} d ago"
            else -> instant.atZone(IST).toLocalDate().format(DISPLAY_SHORT)
        }
    }

    fun daysUntil(date: LocalDate?, from: LocalDate = today()): Long? =
        date?.let { ChronoUnit.DAYS.between(from, it) }

    fun isWeekend(date: LocalDate): Boolean =
        date.dayOfWeek == DayOfWeek.SATURDAY || date.dayOfWeek == DayOfWeek.SUNDAY

    /** Adds [days] working days, skipping weekends. */
    fun addWorkingDays(start: LocalDate, days: Long): LocalDate {
        var result = start
        var remaining = days
        while (remaining > 0) {
            result = result.plusDays(1)
            if (!isWeekend(result)) remaining--
        }
        return result
    }
}

enum class DateStyle { SHORT, FULL, WEEKDAY }
