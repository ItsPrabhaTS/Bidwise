package com.prabh.ipotracker.core.util

import java.text.NumberFormat
import java.util.Locale
import kotlin.math.abs

/** Number formatting for Indian market data. */
object Formatters {

    private val inrGrouping: NumberFormat = NumberFormat.getNumberInstance(Locale("en", "IN"))

    /**
     * Separate instance because [NumberFormat] is mutable - changing the fraction digits on the
     * shared one would silently alter every other figure in the app.
     */
    private val croreGrouping: NumberFormat =
        NumberFormat.getNumberInstance(Locale("en", "IN")).apply {
            minimumFractionDigits = 0
            maximumFractionDigits = 2
        }

    private const val LAKH = 100_000.0
    private const val CRORE = 10_000_000.0

    /** `₹1,23,456`, or `₹28.5` when there are paise; `-₹5` for a negative amount. */
    fun rupees(value: Number?, withSymbol: Boolean = true): String {
        if (value == null) return "—"
        val d = value.toDouble()
        val sign = if (isZero(d) || d > 0) "" else "-"
        return if (withSymbol) "$sign₹${amount(d)}" else "$sign${amount(d)}"
    }

    /** A magnitude: whole rupees, with paise only when there are any (GMP is often `28.5`). */
    private fun amount(value: Double): String = croreGrouping.format(abs(value))

    private fun isZero(value: Double): Boolean = Math.round(value * 100) == 0L

    /** `₹127.50` - keeps paise, for price bands and per-share figures. */
    fun rupeesPrecise(value: Number?, decimals: Int = 2): String {
        if (value == null) return "—"
        val d = value.toDouble()
        return if (d % 1.0 == 0.0) "₹${inrGrouping.format(d.toLong())}"
        else "₹${String.format(Locale.ENGLISH, "%,.${decimals}f", d)}"
    }

    /** `₹1.70 Cr` / `₹45.2 L` - for issue sizes, which run large. */
    fun rupeesCompact(value: Number?): String {
        val d = value?.toDouble() ?: return "—"
        val magnitude = abs(d)
        return when {
            magnitude >= CRORE -> "₹${trim(d / CRORE)} Cr"
            magnitude >= LAKH -> "₹${trim(d / LAKH)} L"
            else -> rupees(d)
        }
    }

    /** `₹3,811.21 Cr` - for a value that is *already* denominated in crore. */
    fun crore(value: Number?): String {
        val d = value?.toDouble() ?: return "—"
        return "₹${croreGrouping.format(d)} Cr"
    }

    /** Share counts: `91,93,800` or `1.44 Cr`. */
    fun shares(value: Number?): String {
        val d = value?.toDouble() ?: return "—"
        return when {
            abs(d) >= CRORE -> "${trim(d / CRORE)} Cr"
            abs(d) >= LAKH -> "${trim(d / LAKH)} L"
            else -> inrGrouping.format(d.toLong())
        }
    }

    /** `2.97x` - subscription multiples. */
    fun times(value: Double?): String =
        if (value == null) "—" else "${trim(value)}x"

    /** `+18.4%` - signed, for listing gain. */
    fun percentSigned(value: Double?, decimals: Int = 1): String {
        if (value == null) return "—"
        val sign = if (value > 0) "+" else ""
        return "$sign${String.format(Locale.ENGLISH, "%.${decimals}f", value)}%"
    }

    fun percent(value: Double?, decimals: Int = 1): String =
        if (value == null) "—" else "${String.format(Locale.ENGLISH, "%.${decimals}f", value)}%"

    /** `₹120 - ₹127`, collapsing to a single value for fixed-price issues. */
    fun priceBand(min: Double?, max: Double?): String = when {
        min == null && max == null -> "—"
        min == null -> rupeesPrecise(max)
        max == null || min == max -> rupeesPrecise(min)
        else -> "${rupeesPrecise(min)} – ${rupeesPrecise(max)}"
    }

    /** Signed rupee delta, used for GMP. */
    fun rupeesSigned(value: Number?): String {
        val d = value?.toDouble() ?: return "—"
        return when {
            isZero(d) -> "₹0"
            d > 0 -> "+₹${amount(d)}"
            else -> "-₹${amount(d)}"
        }
    }

    /** `▲ ₹20` / `▼ ₹0.5` / `₹0` - a move between two readings. */
    fun rupeesChange(value: Number?): String {
        val d = value?.toDouble() ?: return "—"
        return when {
            isZero(d) -> "₹0"
            d > 0 -> "▲ ₹${amount(d)}"
            else -> "▼ ₹${amount(d)}"
        }
    }

    /** Drops a trailing `.0` so `2.0x` reads as `2x`. */
    private fun trim(value: Double): String {
        val rounded = String.format(Locale.ENGLISH, "%.2f", value)
        return rounded.trimEnd('0').trimEnd('.')
    }

    /**
     * Pulls the numeric value out of the free-text NSE returns, e.g. `"Rs. 120 to Rs. 127 per
     * Equity Share"` or `"Rs.10 per Equity Share"`.
     */
    fun extractNumbers(raw: String?): List<Double> {
        if (raw.isNullOrBlank()) return emptyList()
        return Regex("""\d[\d,]*\.?\d*""")
            .findAll(raw)
            .mapNotNull { it.value.replace(",", "").toDoubleOrNull() }
            .toList()
    }

    /** Two-letter monogram used when a company has no logo. */
    fun monogram(companyName: String): String {
        val words = companyName
            .replace(Regex("(?i)\\b(limited|ltd|private|pvt|india|the)\\b"), "")
            .trim()
            .split(Regex("\\s+"))
            .filter { it.isNotBlank() }
        return when {
            words.isEmpty() -> companyName.take(2).uppercase()
            words.size == 1 -> words[0].take(2).uppercase()
            else -> "${words[0].first()}${words[1].first()}".uppercase()
        }
    }
}
