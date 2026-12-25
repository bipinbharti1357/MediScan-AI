package com.example.mediscanai.domain.model

enum class WordKind { NEGATIVE, POSITIVE, /** An amount or an in-between answer, such as "Trace" or "2+". */ GRADED, NORMAL }

/** A result printed as a word, such as "Non-reactive", in one spelling. */
data class WordResult(val text: String, val kind: WordKind) {

    /**
     * Compares with the result the laboratory printed as expected. Only says NORMAL or ABNORMAL when
     * that is certain: "Trace" and "Few" can't be ranked against each other.
     */
    fun statusAgainst(expected: WordResult): ParameterStatus = when {
        text == expected.text -> ParameterStatus.NORMAL
        kind == WordKind.NORMAL || expected.kind == WordKind.NORMAL -> ParameterStatus.UNKNOWN
        kind == expected.kind && kind != WordKind.GRADED -> ParameterStatus.NORMAL
        kind == WordKind.NEGATIVE || expected.kind == WordKind.NEGATIVE -> ParameterStatus.ABNORMAL
        else -> ParameterStatus.UNKNOWN
    }
}

object WordResults {
    data class Match(val result: WordResult, val range: IntRange)

    /** Offered when a result is typed in by hand. */
    val COMMON = listOf("Negative", "Positive", "Non-reactive", "Reactive", "Not detected", "Detected", "Nil", "Trace")

    /** The negative forms come first, so "Non Reactive" can never be read as "Reactive". */
    private val patterns: List<Pair<Regex, (MatchResult) -> WordResult>> = listOf(
        fixed("Non-reactive", WordKind.NEGATIVE, """\bno[nt][\s-]*reactive\b"""),
        fixed("Not detected", WordKind.NEGATIVE, """\b(?:not?|none)\s*detected\b|\bundetected\b"""),
        fixed("Not seen", WordKind.NEGATIVE, """\b(?:not?|none)\s*seen\b"""),
        fixed("Not found", WordKind.NEGATIVE, """\b(?:not?|none)\s*found\b"""),
        fixed("Not present", WordKind.NEGATIVE, """\bnot\s*present\b"""),
        fixed("Weakly positive", WordKind.GRADED, """\bweak(?:ly)?[\s-]*(?:positive|reactive)\b"""),
        fixed("Negative", WordKind.NEGATIVE, """\bnegative\b|\bneg\b|(?<![\w+–-])[-–]\s?ve\b"""),
        fixed("Absent", WordKind.NEGATIVE, """\babsent\b"""),
        fixed("Nil", WordKind.NEGATIVE, """\bnil\b"""),
        fixed("Trace", WordKind.GRADED, """\btraces?\b"""),
        fixed("Positive", WordKind.POSITIVE, """\bpositive\b|\bpos\b|(?<![\w+])\+\s?ve\b"""),
        fixed("Reactive", WordKind.POSITIVE, """\breactive\b"""),
        fixed("Detected", WordKind.POSITIVE, """\bdetected\b"""),
        fixed("Present", WordKind.POSITIVE, """\bpresent\b"""),
        fixed("Seen", WordKind.POSITIVE, """\bseen\b"""),
        fixed("Normal", WordKind.NORMAL, """\bnormal\b"""),
        rx("""\b(equivocal|indeterminate|borderline|few|occasional|moderate|many|plenty|numerous)\b""") to { m ->
            WordResult(m.value.lowercase().replaceFirstChar(Char::uppercase), WordKind.GRADED)
        },
        rx("""(?<![\w+.,])(?:([1-4])\s?\+|\+\s?([1-4]))(?![\w+.,])""") to { m ->
            WordResult("${m.groupValues[1]}${m.groupValues[2]}+", WordKind.GRADED)
        },
        rx("""(?<![\w+])\+{1,4}(?![\w+])""") to { m -> WordResult(m.value, WordKind.GRADED) },
    )

    private fun rx(p: String) = Regex(p, RegexOption.IGNORE_CASE)
    private fun fixed(text: String, kind: WordKind, p: String): Pair<Regex, (MatchResult) -> WordResult> =
        rx(p) to { _ -> WordResult(text, kind) }

    /** Every worded result, without overlaps, in reading order. */
    fun findAll(text: String): List<Match> {
        val found = mutableListOf<Match>()
        for ((regex, result) in patterns) {
            regex.findAll(text).forEach { m ->
                if (found.none { it.range.first <= m.range.last && m.range.first <= it.range.last }) found += Match(result(m), m.range)
            }
        }
        return found.sortedBy { it.range.first }
    }

    /** Null unless the complete text is one worded result. */
    fun parse(text: String): WordResult? {
        val t = text.trim()
        return findAll(t).singleOrNull()?.takeIf { it.range == t.indices }?.result
    }
}

/** "2-3" cells per field: microscopy results are counted as a span, not as one number. */
data class CountSpan(val low: Double, val high: Double) {
    val text: String get() = "${low.formatValue()}-${high.formatValue()}"

    companion object {
        private val SPAN = Regex("""(\d{1,3})\s*[-–—]\s*(\d{1,3})""")

        fun parse(text: String): CountSpan? = SPAN.matchEntire(text.trim())?.let { m ->
            CountSpan(m.groupValues[1].toDouble(), m.groupValues[2].toDouble()).takeIf { it.low < it.high }
        }
    }
}
