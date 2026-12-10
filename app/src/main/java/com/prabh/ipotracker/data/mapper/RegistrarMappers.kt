package com.prabh.ipotracker.data.mapper

import com.prabh.ipotracker.data.remote.HttpClientFactory
import com.prabh.ipotracker.data.remote.registrar.BigshareResultDto
import com.prabh.ipotracker.data.remote.registrar.KfinApplicationDto
import com.prabh.ipotracker.data.remote.registrar.KfinIssueDto
import com.prabh.ipotracker.data.remote.registrar.MaashitlaCheckResponse
import com.prabh.ipotracker.data.remote.registrar.MaashitlaDirectoryResponse
import com.prabh.ipotracker.domain.model.AllotmentApplication
import com.prabh.ipotracker.domain.model.Registrar
import com.prabh.ipotracker.domain.model.RegistrarIssue
import kotlinx.serialization.builtins.ListSerializer

/* Registrar status pages → domain. */

// --- KFin: issue list inside the JS bundle ---------------------------------------

private val KFIN_BUNDLE_PATH = Regex("""static/js/main\.[0-9a-f]+\.js""")

/** The hashed bundle path referenced by KFin's index page, e.g. `static/js/main.bd1f330c.js`. */
fun extractKfinBundlePath(indexHtml: String): String? = KFIN_BUNDLE_PATH.find(indexHtml)?.value

/** Pulls the issue list out of KFin's minified bundle. */
fun extractKfinIssues(bundle: String): List<RegistrarIssue> {
    val key = bundle.indexOf("\"clientId\"")
    if (key < 0) return emptyList()
    val call = bundle.lastIndexOf(JSON_PARSE_OPEN, key)
    // The key must sit inside that JSON.parse call, not hundreds of characters later.
    if (call < 0 || key - call > 64) return emptyList()

    val literal = readJsSingleQuotedString(bundle, call + JSON_PARSE_OPEN.length) ?: return emptyList()
    val rows = runCatching {
        HttpClientFactory.json.decodeFromString(ListSerializer(KfinIssueDto.serializer()), literal)
    }.getOrDefault(emptyList())

    return rows.mapNotNull { row ->
        val id = row.clientId?.trim().takeUnless { it.isNullOrEmpty() } ?: return@mapNotNull null
        val name = row.name?.trim().takeUnless { it.isNullOrEmpty() } ?: return@mapNotNull null
        RegistrarIssue(Registrar.KFIN, id, name)
    }
}

private const val JSON_PARSE_OPEN = "JSON.parse('"

/**
 * Reads a single-quoted JavaScript string literal starting just after its opening quote, resolving
 * escapes.
 */
internal fun readJsSingleQuotedString(source: String, start: Int): String? {
    val out = StringBuilder()
    var i = start
    while (i < source.length) {
        val c = source[i]
        when {
            c == '\'' -> return out.toString()
            c == '\\' && i + 1 < source.length -> {
                val next = source[i + 1]
                i += 2
                when (next) {
                    'n' -> out.append('\n')
                    't' -> out.append('\t')
                    'r' -> out.append('\r')
                    'u' -> {
                        val hex = source.substring(i, minOf(i + 4, source.length))
                        hex.toIntOrNull(16)?.let { out.append(it.toChar()) } ?: out.append(hex)
                        i += hex.length
                    }
                    'x' -> {
                        val hex = source.substring(i, minOf(i + 2, source.length))
                        hex.toIntOrNull(16)?.let { out.append(it.toChar()) } ?: out.append(hex)
                        i += hex.length
                    }
                    // \' \" \\ and any other escaped character stand for themselves.
                    else -> out.append(next)
                }
                continue
            }
            else -> out.append(c)
        }
        i++
    }
    return null
}

// --- Bigshare: issue list in the page HTML ---------------------------------------

private val BIGSHARE_COMPANY_SELECT =
    Regex("""(?is)<select[^>]*\bid\s*=\s*["']ddlCompany["'][^>]*>(.*?)</select>""")

private val HTML_OPTION =
    Regex("""(?is)<option[^>]*\bvalue\s*=\s*["']([^"']*)["'][^>]*>(.*?)</option>""")

private val HTML_COMMENT = Regex("(?s)<!--.*?-->")

/** Reads the `ddlCompany` dropdown, skipping its "--Select Company--" placeholder. */
fun parseBigshareIssues(pageHtml: String): List<RegistrarIssue> {
    val live = pageHtml.replace(HTML_COMMENT, "")
    val select = BIGSHARE_COMPANY_SELECT.find(live)?.groupValues?.get(1) ?: return emptyList()
    return HTML_OPTION.findAll(select).mapNotNull { match ->
        val id = match.groupValues[1].trim()
        val name = decodeHtmlEntities(match.groupValues[2]).trim()
        // The placeholder's value is either "0" or its own label; real ids are numeric.
        if (id.isEmpty() || id == "0" || !id.all(Char::isDigit) || name.isEmpty()) null
        else RegistrarIssue(Registrar.BIGSHARE, id, name)
    }.toList()
}

// --- Maashitla: issue list as JSON ---------------------------------------------------

/** Null when the response has no `companies` key at all; empty when it lists none. */
fun MaashitlaDirectoryResponse.toIssues(): List<RegistrarIssue>? = companies?.mapNotNull { row ->
    val id = row.slug?.trim().takeUnless { it.isNullOrEmpty() } ?: return@mapNotNull null
    val name = row.name?.trim().takeUnless { it.isNullOrEmpty() } ?: return@mapNotNull null
    RegistrarIssue(Registrar.MAASHITLA, id, name)
}

internal fun decodeHtmlEntities(raw: String): String = raw
    .replace(Regex("<[^>]+>"), "")
    .replace("&nbsp;", " ")
    .replace("&quot;", "\"")
    .replace("&#39;", "'")
    .replace("&apos;", "'")
    .replace("&lt;", "<")
    .replace("&gt;", ">")
    // Last, so "&amp;lt;" decodes to the text "&lt;" rather than to "<".
    .replace("&amp;", "&")

// --- Matching an exchange issue to a registrar's listing --------------------------

/** Words that vary between how the exchange and a registrar spell the same issue. */
private val NAME_NOISE = setOf("LIMITED", "LTD", "IPO", "SME", "FPO", "THE", "PVT", "PRIVATE")

/**
 * Upper-cased, punctuation-free, without suffixes like "Limited" or "- IPO", so that "Jindal
 * Supreme (India) Ltd" and "JINDAL SUPREME (INDIA) LIMITED" compare equal.
 */
internal fun normalizeIssueName(raw: String): List<String> = raw
    .uppercase()
    .replace("&", " AND ")
    .replace(Regex("[^A-Z0-9]+"), " ")
    .split(' ')
    .filter { it.isNotEmpty() && it !in NAME_NOISE }

/** The registrar's listing for [companyName], or null when it does not list the issue. */
fun List<RegistrarIssue>.bestMatchFor(companyName: String): RegistrarIssue? {
    val target = normalizeIssueName(companyName).toSet()
    if (target.isEmpty()) return null
    return map { it to nameSimilarity(target, normalizeIssueName(it.name).toSet()) }
        .filter { (_, score) -> score >= MIN_NAME_SIMILARITY }
        .maxByOrNull { (_, score) -> score }
        ?.first
}

internal const val MIN_NAME_SIMILARITY = 0.8

/** 1.0 for the same words in any order. */
internal fun nameSimilarity(a: Set<String>, b: Set<String>): Double {
    if (a.isEmpty() || b.isEmpty()) return 0.0
    val (smaller, larger) = if (a.size <= b.size) a to b else b to a
    if (smaller.size >= 2 && larger.size - smaller.size == 1 && larger.containsAll(smaller)) {
        return MIN_NAME_SIMILARITY
    }
    return (a intersect b).size.toDouble() / (a union b).size
}

// --- Results -----------------------------------------------------------------------

private val NOT_ALLOTTED_WORDING = Regex("(?i)\\b(non|not)\\b")

/** A share count as the registrar wrote it: `"150"`, `"1,500"`, `"0"`. */
fun parseShareCount(raw: String?): Long? {
    val value = raw?.trim().takeUnless { it.isNullOrEmpty() } ?: return null
    val digits = value.replace(",", "").replace(" ", "")
    digits.toLongOrNull()?.let { return it }
    digits.toDoubleOrNull()?.let { return it.toLong() }
    return if (NOT_ALLOTTED_WORDING.containsMatchIn(value)) 0L else null
}

fun KfinApplicationDto.toApplication(): AllotmentApplication = AllotmentApplication(
    applicantName = name?.trim()?.takeIf { it.isNotEmpty() },
    category = category?.trim()?.takeIf { it.isNotEmpty() },
    sharesApplied = parseShareCount(sharesApplied),
    sharesAllotted = parseShareCount(sharesAllotted),
    remark = sharesAllotted.takeIf { parseShareCount(it) == null },
)

/** Maashitla's page shows a missing share count as 0. */
fun MaashitlaCheckResponse.toApplication(): AllotmentApplication = AllotmentApplication(
    applicantName = name?.trim()?.takeIf(String::isNotEmpty),
    category = null,
    sharesApplied = parseShareCount(sharesApplied),
    sharesAllotted = parseShareCount(sharesAllotted),
    remark = sharesAllotted.takeIf { parseShareCount(it) == null },
)

/**
 * Bigshare flattens the first application into the top level and lists every match in `Records`
 * only when there is more than one, so both shapes are handled.
 */
fun BigshareResultDto.toApplications(): List<AllotmentApplication> {
    val multiple = records.orEmpty()
    if (multiple.size > 1) {
        return multiple.map {
            AllotmentApplication(
                applicantName = it.name?.trim()?.takeIf(String::isNotEmpty),
                category = null,
                sharesApplied = parseShareCount(it.sharesApplied),
                sharesAllotted = parseShareCount(it.sharesAllotted),
                remark = it.sharesAllotted.takeIf { raw -> parseShareCount(raw) == null },
            )
        }
    }
    return listOf(
        AllotmentApplication(
            applicantName = name?.trim()?.takeIf(String::isNotEmpty),
            category = null,
            sharesApplied = parseShareCount(sharesApplied),
            sharesAllotted = parseShareCount(sharesAllotted),
            remark = sharesAllotted.takeIf { parseShareCount(it) == null },
        ),
    )
}
