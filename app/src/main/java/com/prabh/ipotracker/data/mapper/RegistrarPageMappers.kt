package com.prabh.ipotracker.data.mapper

import com.prabh.ipotracker.data.remote.HttpClientFactory
import com.prabh.ipotracker.domain.model.AllotmentApplication
import com.prabh.ipotracker.domain.model.AllotmentResult
import kotlinx.serialization.Serializable

/*
 * Reads an allotment result off a registrar's status page.
 *
 * The page script sends the page's tables (as rows of cell text), its visible text and any
 * message the registrar showed. Registrars lay results out in different ways, so this looks for
 * the common shapes: label/value rows ("Securities Allotted | 150"), a grid with a header row,
 * label and value on consecutive lines, and "no record found" style messages.
 */

@Serializable
data class PageSnapshotDto(
    val tables: List<List<List<String>>> = emptyList(),
    val text: String = "",
    val message: String = "",
)

/** The result shown on the page, or null when it can't be read with confidence. */
fun readRegistrarPage(snapshotJson: String): AllotmentResult? {
    val snapshot = runCatching {
        HttpClientFactory.json.decodeFromString(PageSnapshotDto.serializer(), snapshotJson)
    }.getOrNull() ?: return null
    return readRegistrarPage(snapshot)
}

fun readRegistrarPage(snapshot: PageSnapshotDto): AllotmentResult? {
    val applications = snapshot.tables.flatMap(::applicationsFromTable)
        .ifEmpty { applicationsFromPairs(linePairs(snapshot.text)) }
    if (applications.isNotEmpty()) return AllotmentResult.Applied(applications)

    val wording = snapshot.message + "\n" + snapshot.text
    if (NO_RECORD.containsMatchIn(wording)) return AllotmentResult.NoApplication
    if (NOT_ALLOTTED.containsMatchIn(wording)) {
        return AllotmentResult.Applied(listOf(AllotmentApplication(null, null, null, sharesAllotted = 0)))
    }
    return null
}

private enum class Field { NAME, APPLIED, ALLOTTED }

private fun fieldOf(label: String): Field? {
    val text = label.trim()
    if (text.isEmpty() || text.length > MAX_LABEL) return null
    return when {
        ALLOTTED_LABEL.containsMatchIn(text) && !NOT_A_COUNT.containsMatchIn(text) -> Field.ALLOTTED
        APPLIED_LABEL.containsMatchIn(text) && !NOT_A_COUNT.containsMatchIn(text) -> Field.APPLIED
        NAME_LABEL.containsMatchIn(text) && !NOT_A_PERSON.containsMatchIn(text) -> Field.NAME
        else -> null
    }
}

/** A grid (header row naming the columns) or label/value rows. */
private fun applicationsFromTable(rows: List<List<String>>): List<AllotmentApplication> {
    // A header row names at least two columns, one of them a count, and holds no numbers itself;
    // a label/value row like "Applied | 150 | Allotted | 0" does.
    val headerIndex = rows.indexOfFirst { row ->
        val fields = row.mapNotNull(::fieldOf).toSet()
        fields.size >= 2 && fields.any { it in COUNT_FIELDS } && row.none { parseShareCount(it) != null }
    }
    if (headerIndex >= 0) {
        val header = rows[headerIndex].map(::fieldOf)
        val grid = rows.drop(headerIndex + 1).mapNotNull { row ->
            val values = header.withIndex()
                .mapNotNull { (i, field) -> field?.let { it to row.getOrNull(i) } }
                .toMap()
            application(values[Field.NAME], values[Field.APPLIED], values[Field.ALLOTTED])
        }
        if (grid.isNotEmpty()) return grid
    }
    return applicationsFromPairs(rows.flatMap { row -> (0 until row.size - 1 step 2).map { row[it] to row[it + 1] } })
}

/** Groups label/value pairs into applications; a repeated field starts the next one. */
private fun applicationsFromPairs(pairs: List<Pair<String, String>>): List<AllotmentApplication> {
    val result = mutableListOf<AllotmentApplication>()
    var current = mutableMapOf<Field, String>()
    fun flush() {
        application(current[Field.NAME], current[Field.APPLIED], current[Field.ALLOTTED])?.let(result::add)
        current = mutableMapOf()
    }
    for ((label, value) in pairs) {
        val field = fieldOf(label) ?: continue
        if (field in current) flush()
        current[field] = value
    }
    flush()
    return result
}

/** An application needs a readable count, or at least the registrar's own allotment wording. */
private fun application(name: String?, applied: String?, allotted: String?): AllotmentApplication? {
    val appliedCount = parseShareCount(applied)
    val allottedCount = parseShareCount(allotted)
    if (allottedCount == null && appliedCount == null) return null
    return AllotmentApplication(
        applicantName = name?.trim()?.takeIf { it.isNotEmpty() && it.length <= MAX_NAME },
        category = null,
        sharesApplied = appliedCount,
        sharesAllotted = allottedCount,
        remark = allotted?.trim()?.takeIf { allottedCount == null && it.isNotEmpty() },
    )
}

/** "Label: value" on one line, or a label line followed by its value. */
private fun linePairs(text: String): List<Pair<String, String>> {
    val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
    return lines.flatMapIndexed { i, line ->
        val colon = line.indexOf(':')
        when {
            colon in 1 until line.length - 1 -> listOf(line.substring(0, colon) to line.substring(colon + 1))
            i + 1 < lines.size -> listOf(line to lines[i + 1])
            else -> emptyList()
        }
    }
}

private val COUNT_FIELDS = setOf(Field.APPLIED, Field.ALLOTTED)
private const val MAX_LABEL = 48
private const val MAX_NAME = 80

private val ALLOTTED_LABEL = Regex("(?i)allott?ed|allotment\\s*(qty|quantity)|shares?\\s*allot")
private val APPLIED_LABEL = Regex("(?i)applied|bid\\s*(qty|quantity)|shares?\\s*bid")
private val NAME_LABEL = Regex("(?i)\\b(name|applicant)\\b")
private val NOT_A_COUNT = Regex("(?i)amount|date|price|status|basis|category|refund")
private val NOT_A_PERSON = Regex("(?i)company|issue|bank|broker|father|guardian")

private val NO_RECORD = Regex(
    "(?i)\\bno\\s+(record|records|data|details|application|applications|match)\\b" +
        "|\\b(record|records|data|details|pan|application)\\s+(is\\s+|are\\s+)?not\\s+(found|available|exist)" +
        "|does\\s*not\\s+exist|not\\s+applied",
)
private val NOT_ALLOTTED = Regex("(?i)\\bnot\\s+allott?ed\\b|\\bnon[-\\s]?allott?")
