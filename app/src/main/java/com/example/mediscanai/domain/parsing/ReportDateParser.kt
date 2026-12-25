package com.example.mediscanai.domain.parsing

import java.time.DateTimeException
import java.time.LocalDate
import javax.inject.Inject

/** Finds the sample/report date. Dates of birth are ignored and the user can always correct it. */
class ReportDateParser @Inject constructor() {

    fun parse(rows: List<String>, today: LocalDate): LocalDate? {
        val candidates = rows.flatMap { row ->
            if (IGNORE.containsMatchIn(row)) emptyList()
            else {
                val rank = PRIORITY.indexOfFirst { it.containsMatchIn(row) }.let { if (it < 0) PRIORITY.size else it }
                dates(row).filter { !it.isAfter(today) && it.year >= 1990 }.map { rank to it }
            }
        }
        return candidates.minByOrNull { it.first }?.second
    }

    private fun dates(row: String): List<LocalDate> = buildList {
        ISO.findAll(row).forEach { m -> date(m.groupValues[1], m.groupValues[2], m.groupValues[3])?.let(::add) }
        NAMED.findAll(row).forEach { m ->
            val month = MONTHS.indexOf(m.groupValues[2].take(3).lowercase()) + 1
            date(m.groupValues[3], month.toString(), m.groupValues[1])?.let(::add)
        }
        NUMERIC.findAll(row).forEach { m ->
            // Day-first unless that is impossible (e.g. 04/25/2025).
            val (a, b, y) = m.destructured
            (date(y, b, a) ?: date(y, a, b))?.let(::add)
        }
    }

    private fun date(year: String, month: String, day: String): LocalDate? = try {
        val y = year.toInt().let { if (it < 100) it + 2000 else it }
        LocalDate.of(y, month.toInt(), day.toInt())
    } catch (_: DateTimeException) {
        null
    }

    private companion object {
        val MONTHS = listOf("jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec")
        val IGNORE = Regex("""\b(dob|birth|born)\b""", RegexOption.IGNORE_CASE)
        val PRIORITY = listOf("collect", "sample|received|drawn", "report", "date").map { Regex(it, RegexOption.IGNORE_CASE) }
        val ISO = Regex("""(?<!\d)((?:19|20)\d{2})[-/.](\d{1,2})[-/.](\d{1,2})(?!\d)""")
        val NAMED = Regex(
            """(?<!\d)(\d{1,2})[\s\-/.]*(jan|feb|mar|apr|may|jun|jul|aug|sep|oct|nov|dec)[a-z]*[\s\-/.,]*(\d{4}|\d{2})(?!\d)""",
            RegexOption.IGNORE_CASE,
        )
        val NUMERIC = Regex("""(?<!\d)(\d{1,2})[-/.](\d{1,2})[-/.](\d{4}|\d{2})(?![\d])""")
    }
}
