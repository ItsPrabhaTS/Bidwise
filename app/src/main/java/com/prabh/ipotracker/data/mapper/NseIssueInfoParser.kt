package com.prabh.ipotracker.data.mapper

import com.prabh.ipotracker.core.util.DateUtils
import com.prabh.ipotracker.core.util.Formatters
import com.prabh.ipotracker.data.remote.nse.NseIssueInfoDto
import com.prabh.ipotracker.domain.model.DocumentType
import com.prabh.ipotracker.domain.model.IpoDocument
import com.prabh.ipotracker.domain.model.PriceBand
import java.time.LocalDate

/** Reads the "Issue Information" table NSE returns as a flat list of label/value pairs. */
class NseIssueInfoParser {

    data class ParsedIssueInfo(
        val openDate: LocalDate? = null,
        val closeDate: LocalDate? = null,
        val priceBand: PriceBand = PriceBand(null, null),
        val faceValue: Double? = null,
        val lotSize: Int? = null,
        val issueSizeText: String? = null,
        val issueType: String? = null,
        val registrarName: String? = null,
        val registrarAddress: String? = null,
        val registrarContact: String? = null,
        val leadManagers: List<String> = emptyList(),
        val documents: List<IpoDocument> = emptyList(),
    )

    fun parse(symbol: String, info: NseIssueInfoDto?): ParsedIssueInfo {
        val rows = info?.dataList.orEmpty()
        if (rows.isEmpty()) return ParsedIssueInfo()

        // Normalise once: NSE wraps many values in literal escaped quotes.
        val values: Map<String, String> = rows.mapNotNull { row ->
            val title = row.title?.trim()?.lowercase()?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            val value = row.value?.let(::clean)?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            title to value
        }.toMap()

        fun find(vararg fragments: String): String? =
            values.entries.firstOrNull { (label, _) ->
                fragments.any { label.contains(it) }
            }?.value

        val (open, close) = DateUtils.parseDateRange(find("issue period"))

        val priceNumbers = Formatters.extractNumbers(find("price range", "price band"))
        val priceBand = when (priceNumbers.size) {
            0 -> PriceBand(null, null)
            1 -> PriceBand(priceNumbers[0], priceNumbers[0])
            else -> PriceBand(priceNumbers.min(), priceNumbers.max())
        }

        val lot = Formatters.extractNumbers(find("bid lot", "market lot")).firstOrNull()
            ?: Formatters.extractNumbers(find("minimum order quantity")).firstOrNull()

        return ParsedIssueInfo(
            openDate = open,
            closeDate = close,
            priceBand = priceBand,
            faceValue = Formatters.extractNumbers(find("face value")).firstOrNull(),
            lotSize = lot?.toInt()?.takeIf { it > 0 },
            issueSizeText = find("issue size"),
            issueType = find("issue type"),
            registrarName = find("name of the registrar", "registrar to the issue"),
            registrarAddress = find("address of the registrar"),
            registrarContact = find("contact person"),
            leadManagers = parseLeadManagers(find("lead manager", "book running")),
            documents = parseDocuments(symbol, values),
        )
    }

    /** Strips NSE's escaped quoting and collapses whitespace. */
    private fun clean(raw: String): String =
        raw.trim()
            .removeSurrounding("\"")
            .replace(Regex("\\s+"), " ")
            .trim()

    /** Splits a lead-manager cell into individual firms. */
    private fun parseLeadManagers(raw: String?): List<String> {
        if (raw.isNullOrBlank()) return emptyList()
        return raw.split('\n', '|', ';')
            .map { it.trim().trim(',').trim() }
            .filter { it.length > 2 }
    }

    /** Pulls filing links out of the table, including ones wrapped in an `<a href=...>`. */
    private fun parseDocuments(symbol: String, values: Map<String, String>): List<IpoDocument> {
        val mappings = listOf(
            Triple("red herring prospectus", DocumentType.RHP, "Red Herring Prospectus"),
            Triple("draft red herring", DocumentType.DRHP, "Draft Red Herring Prospectus"),
            Triple("prospectus", DocumentType.PROSPECTUS, "Prospectus"),
            Triple("anchor allocation", DocumentType.ANCHOR_ALLOCATION, "Anchor allocation report"),
            Triple("ratios", DocumentType.PRICE_BASIS, "Basis of issue price"),
            Triple("sample application", DocumentType.APPLICATION_FORM, "Sample application form"),
            Triple("bidding centers", DocumentType.BIDDING_CENTRES, "Bidding centres"),
        )

        val seen = mutableSetOf<String>()
        val documents = mutableListOf<IpoDocument>()

        mappings.forEach { (fragment, type, title) ->
            val entry = values.entries.firstOrNull { it.key.contains(fragment) } ?: return@forEach
            val url = extractUrl(entry.value) ?: return@forEach
            if (!seen.add(url)) return@forEach
            documents += IpoDocument(symbol = symbol, type = type, title = title, url = url)
        }
        return documents
    }

    private fun extractUrl(raw: String): String? {
        val href = Regex("""href\s*=\s*["']?([^"'\s>]+)""", RegexOption.IGNORE_CASE)
            .find(raw)?.groupValues?.getOrNull(1)
        val bare = Regex("""https?://\S+""").find(raw)?.value?.trimEnd('"', '\'', '>', ')')
        val url = href ?: bare ?: return null
        return url.takeIf { it.startsWith("http", ignoreCase = true) }
    }
}
