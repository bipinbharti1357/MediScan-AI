package com.example.mediscanai.domain.parsing

import com.example.mediscanai.domain.analysis.StatusEvaluator
import com.example.mediscanai.domain.catalog.ParameterCatalog
import com.example.mediscanai.domain.catalog.absoluteCounts
import com.example.mediscanai.domain.catalog.allowsWords
import com.example.mediscanai.domain.catalog.countedInFields
import com.example.mediscanai.domain.catalog.urineNames
import com.example.mediscanai.domain.catalog.ParameterCategory
import com.example.mediscanai.domain.catalog.ParameterDefinition
import com.example.mediscanai.domain.model.CountSpan
import com.example.mediscanai.domain.model.ExtractedParameter
import com.example.mediscanai.domain.model.ParameterStatus
import com.example.mediscanai.domain.model.ReferenceRange
import com.example.mediscanai.domain.model.ReviewReason
import com.example.mediscanai.domain.model.ValueQualifier
import com.example.mediscanai.domain.model.WordResults
import com.example.mediscanai.domain.model.parseLabNumber
import javax.inject.Inject

/**
 * Turns table rows into structured parameters.
 *
 * Guiding rule: a missing value is better than a wrong one. Whenever the text can be read in more
 * than one way the parameter carries a [ReviewReason] (and, for ranges, no range at all) so the
 * user is asked to check it.
 */
class LabRowParser @Inject constructor(private val evaluator: StatusEvaluator) {

    private data class NameMatch(val definition: ParameterDefinition, val end: Int, val exact: Boolean)

    /** @property withoutResult names of tests that are printed with a unit and range but no result */
    data class Parsed(val parameters: List<ExtractedParameter>, val withoutResult: List<String>)

    fun parse(printedRows: List<String>): List<ExtractedParameter> = parseReport(printedRows).parameters

    fun parseReport(printedRows: List<String>): Parsed {
        val rows = printedRows.map { it.replace('|', ' ') } // table borders
        val urine = urineRows(rows)
        val names = rows.mapIndexed { i, row -> nameOf(row, urine[i]) }
        val unlisted = rows.mapIndexed { i, row -> if (names[i] == null) parseUnlisted(row) ?: parseUnlistedWord(row) else null }
        val found = mutableListOf<ExtractedParameter>()
        val empty = mutableListOf<ParameterDefinition>()

        rows.forEachIndexed { i, row ->
            unlisted[i]?.let { found += it }
            val name = names[i] ?: return@forEachIndexed
            var details = row.substring(name.end)
            var joined = false
            if (name.definition.allowsWords) {
                parseText(name, details, row)?.let { found += it; return@forEachIndexed }
                val next = rows.getOrNull(i + 1)?.takeIf { names[i + 1] == null && unlisted[i + 1] == null }
                if (next != null && details.none(Char::isDigit) && WordResults.findAll(details).isEmpty() && WordResults.findAll(next).isNotEmpty()) {
                    parseText(name, "$details  $next", row)?.let { found += it.withReason(ReviewReason.VALUE_ON_NEXT_LINE); return@forEachIndexed }
                }
            }
            if (details.none(Char::isDigit)) {
                val next = rows.getOrNull(i + 1)
                if (next == null || names[i + 1] != null || unlisted[i + 1] != null || !STARTS_WITH_VALUE.containsMatchIn(next)) return@forEachIndexed
                details += "  $next"
                joined = true
            }
            // "Desirable: < 200 / Borderline: ..." tables often continue on the following lines.
            val continuation = (i + 1..minOf(i + 3, rows.lastIndex))
                .takeWhile { names[it] == null && unlisted[it] == null }
                .map { rows[it] }
            val parameter = parseDetails(name, details, continuation, row)
            if (parameter == null) {
                if (isEmptyResultRow(details)) empty += name.definition
                return@forEachIndexed
            }
            found += if (joined) parameter.withReason(ReviewReason.VALUE_ON_NEXT_LINE) else parameter
        }
        val foundKeys = found.map { it.key }.toSet()
        return Parsed(markDuplicates(found), empty.filter { it.key !in foundKeys }.map { it.name }.distinct())
    }

    /**
     * A test the catalog doesn't know. Only accepted when the row is unmistakably a result: a name,
     * exactly one value, a unit and one clear range, in that order. The user must always confirm it.
     */
    private fun parseUnlisted(printed: String): ExtractedParameter? {
        val row = printed.trim().replace(SERIAL, "")
        val nameText = if ("  " in row) row.substringBefore("  ") else UNLISTED_NAME.find(row)?.groupValues?.get(1) ?: return null
        val name = nameText.trim(' ', ':', '-', '.', ',', '*')
        if (name.length > MAX_UNLISTED_NAME || name.count(Char::isLetter) < 2 || !name.first().isLetter()) return null
        if (WORD.findAll(name).count() > MAX_LABEL_WORDS || NOT_A_TEST.containsMatchIn(name)) return null
        if (UnitMatcher.findAll(name).isNotEmpty()) return null

        val definition = ParameterDefinition("", name, ParameterCategory.BLOOD_COUNT, emptyList(), "", "", "")
        val p = parseDetails(NameMatch(definition, nameText.length, exact = true), row.substring(nameText.length), emptyList(), printed)
            ?: return null
        val clear = p.unit.isNotEmpty() && p.range != null && p.reviewReasons.none { it in setOf(ReviewReason.MULTIPLE_VALUES, ReviewReason.RANGE_UNCLEAR) }
        return if (clear) p.copy(key = null).withReason(ReviewReason.UNLISTED_TEST) else null
    }

    /** "Brucella  Negative  Negative": both the result and the expected result must be there. */
    private fun parseUnlistedWord(printed: String): ExtractedParameter? {
        val row = printed.trim().replace(SERIAL, "")
        if ("  " !in row) return null
        val nameText = row.substringBefore("  ")
        val name = nameText.trim(' ', ':', '-', '.', ',', '*')
        if (name.length > MAX_UNLISTED_NAME || name.count(Char::isLetter) < 2 || !name.first().isLetter()) return null
        if (WORD.findAll(name).count() > MAX_LABEL_WORDS || NOT_A_TEST.containsMatchIn(name) || HEADING.containsMatchIn(name)) return null
        if (WordResults.findAll(name).isNotEmpty()) return null
        val definition = ParameterDefinition("", name, ParameterCategory.INFECTION, emptyList(), "", "", "")
        val p = parseText(NameMatch(definition, nameText.length, exact = true), row.substring(nameText.length), printed) ?: return null
        val clear = p.expectedText != null && (p.reviewReasons - ReviewReason.NOT_AS_EXPECTED).isEmpty()
        return if (clear) p.copy(key = null).withReason(ReviewReason.UNLISTED_TEST) else null
    }

    /** "mg/dL  < 200": the unit and range columns are filled in, the result column is not. */
    private fun isEmptyResultRow(details: String): Boolean {
        val units = UnitMatcher.findAll(details)
        val masked = units.fold(details) { acc, u -> acc.blank(u.range) }
        return units.isNotEmpty() && (BETWEEN.containsMatchIn(masked) || COMPARATOR.containsMatchIn(masked))
    }

    // ---- Test name -------------------------------------------------------------------------

    /** Which rows follow a mention of urine without another kind of sample being named in between. */
    private fun urineRows(rows: List<String>): List<Boolean> {
        var urine = false
        return rows.map { row ->
            SPECIMEN.findAll(row).lastOrNull()?.let { urine = URINE.containsMatchIn(it.value) }
            urine
        }
    }

    private fun nameOf(row: String, inUrine: Boolean): NameMatch? {
        val saysUrine = URINE.containsMatchIn(row)
        if (inUrine || saysUrine) matchUrineName(row, saysUrine)?.let { return it }
        // "pH" and "Pus cells" are also printed on blood gas, stool and other reports.
        return matchName(row)?.takeIf { it.definition.category != ParameterCategory.URINE || inUrine || saysUrine }
    }

    /**
     * "Glucose", "RBC" and similar names shared with blood tests. The heading may be out of date, so
     * unless the row itself says urine, the result must also look like a urine result.
     */
    private fun matchUrineName(row: String, saysUrine: Boolean): NameMatch? {
        val tokens = ParameterCatalog.tokenizeName(row).dropWhile { it.text in URINE_PREFIXES || it.text.all(Char::isDigit) }
        val (alias, key) = urineNames.firstOrNull { (alias, _) ->
            alias.size <= tokens.size && alias.indices.all { alias[it] == tokens[it].text }
        } ?: return null
        val match = NameMatch(ParameterCatalog.find(key)!!, tokens[alias.size - 1].end, exact = true)
        val rest = row.substring(match.end)
        if (!isSameTest(match.definition, rest)) return null
        val looksLikeUrine = saysUrine || UnitMatcher.findAll(rest).any { it.unit.endsWith("pf") } || parseText(match, rest, row) != null
        return match.takeIf { looksLikeUrine }
    }

    /** False when the words between the name and the value make it a different test, or a sentence. */
    private fun isSameTest(definition: ParameterDefinition, rest: String): Boolean {
        var label = rest
        if (definition.allowsWords) {
            // "Nil  /hpf": neither the result nor the unit is part of the name.
            val skipped = WordResults.findAll(rest).map { it.range } + UnitMatcher.findAll(rest).filter { it.unit.endsWith("pf") }.map { it.range }
            skipped.forEach { label = label.blank(it) }
        }
        label = label.takeWhile { !it.isDigit() }
        if (definition.category == ParameterCategory.URINE) label = label.replace(URINE, "")
        if (definition.allowsWords) label = label.replace(ANTIBODY, "")
        return !NOT_THE_SAME_TEST.containsMatchIn(label) && WORD.findAll(label).count() <= MAX_LABEL_WORDS
    }

    private fun matchName(row: String): NameMatch? {
        if (ACTIVE_VITAMIN_D.containsMatchIn(row)) return null
        val tokens = ParameterCatalog.tokenizeName(row)
        // The name must begin the row (after a serial number or specimen word). This is what keeps
        // "Absolute ..." or "Urine ..." rows from being mistaken for a different test.
        var start = 0
        while (start <= MAX_PREFIX && start < tokens.size) {
            matchAt(tokens, start)?.let { m ->
                return m.takeIf { isSameTest(it.definition, row.substring(m.end)) }
                    ?.let { refineCrp(refineGlucose(it, row), row) }
            }
            if (tokens[start].text !in PREFIXES && !tokens[start].text.all(Char::isDigit)) return null
            start++
        }
        return null
    }

    private fun matchAt(tokens: List<ParameterCatalog.Token>, start: Int): NameMatch? {
        fun candidate(alias: List<String>, same: (String, String) -> Boolean) =
            start + alias.size <= tokens.size && alias.indices.all { same(alias[it], tokens[start + it].text) }

        ParameterCatalog.aliasIndex.firstOrNull { (alias, _) -> candidate(alias, String::equals) }?.let { (alias, d) ->
            return NameMatch(d, tokens[start + alias.size - 1].end, exact = true)
        }
        // Tolerate one misread character, but only in long words where that is still unambiguous.
        val fuzzy = ParameterCatalog.aliasIndex.filter { (alias, _) ->
            candidate(alias) { a, b -> a == b || (a.length >= FUZZY_MIN_LENGTH && withinOneEdit(a, b)) }
        }
        val longest = fuzzy.firstOrNull()?.first?.size ?: return null
        val best = fuzzy.filter { it.first.size == longest }.distinctBy { it.second.key }.singleOrNull() ?: return null
        return NameMatch(best.second, tokens[start + longest - 1].end, exact = false)
    }

    /** "Glucose, 2 hr Post Prandial" names the timing after the generic test name. */
    private fun refineGlucose(match: NameMatch, row: String): NameMatch {
        if (match.definition.key != "glucose_random") return match
        val rest = row.substring(match.end)
        val key = when {
            AFTER_MEAL.containsMatchIn(rest) -> "glucose_pp"
            FASTING.containsMatchIn(rest) -> "glucose_fasting"
            else -> return match
        }
        return match.copy(definition = ParameterCatalog.find(key)!!)
    }

    /** "C-Reactive Protein (High Sensitivity)" is a different test from plain CRP. */
    private fun refineCrp(match: NameMatch, row: String): NameMatch =
        if (match.definition.key == "crp" && HIGH_SENSITIVITY.containsMatchIn(row.substring(match.end))) {
            match.copy(definition = ParameterCatalog.find("hs_crp")!!)
        } else match

    // ---- Results that aren't one number --------------------------------------------------------

    /**
     * "Non Reactive", "1+" or "2-3 /hpf". Returns null unless the result comes directly after the
     * name: an unknown word in front may be a misread "Non", which would turn the result around.
     */
    private fun parseText(name: NameMatch, details: String, source: String): ExtractedParameter? {
        val units = UnitMatcher.findAll(details)
        var text = units.fold(details) { acc, u -> acc.blank(u.range) }
        NOTE_IN_BRACKETS.findAll(text).filter { WordResults.findAll(it.value).isEmpty() }.forEach { text = text.blank(it.range) }
        val reasons = mutableSetOf<ReviewReason>()
        if (!name.exact) reasons += ReviewReason.NAME_GUESSED

        val words = WordResults.findAll(text).toMutableList()
        // "Negative (-ve)" says the same thing twice.
        if (words.size > 1 && SIGN.containsMatchIn(text.substring(words[1].range)) &&
            text.substring(words[0].range.last + 1, words[1].range.first).trim() in setOf("", "(")
        ) text = text.blank(words.removeAt(1).range)

        val span = if (name.definition.key in countedInFields) {
            BETWEEN.find(text)?.takeIf { m -> CountSpan.parse(m.value) != null && words.none { it.range.first < m.range.first } }
        } else null
        val resultRange = span?.range ?: words.firstOrNull()?.range ?: return null

        val before = text.take(resultRange.first)
        if (TOKEN.findAll(before).any { it.value.lowercase() !in WORDS_BEFORE_RESULT }) return null
        if (units.any { it.range.first < resultRange.first }) return null // An empty result column.
        val after = text.substring(resultRange.last + 1)
        if (LEGEND.containsMatchIn(after)) return null // "Negative: < 0.9" or "Reactive / Non Reactive"

        var expected: String? = null
        var range: ReferenceRange? = null
        if (span != null) {
            range = rangeAfterResult(after)
            if (units.isEmpty()) reasons += ReviewReason.RANGE_UNCLEAR
        } else {
            when (words.size) {
                1 -> if (name.definition.key in countedInFields) range = rangeAfterResult(after)
                2 -> expected = words[1].result.text
                else -> reasons += ReviewReason.RANGE_UNCLEAR
            }
        }
        var rest = after
        words.filter { it.range.first > resultRange.last }.forEach { w ->
            rest = rest.blank(w.range.first - resultRange.last - 1..w.range.last - resultRange.last - 1)
        }
        if (range == null && rest.any(Char::isDigit)) reasons += ReviewReason.MULTIPLE_VALUES
        val leftover = WORD.findAll(rest).map { it.value.lowercase() }.filter { it !in WORDS_BEFORE_RESULT && it != "to" }.toList()
        if (leftover.size > MAX_WORDS_AFTER_RESULT) return null // A sentence.
        if (leftover.isNotEmpty() && range == null) reasons += ReviewReason.RANGE_UNCLEAR

        val result = span?.let { CountSpan.parse(it.value)!!.text } ?: words.first().result.text
        if (evaluator.evaluateText(result, expected, null, null) == ParameterStatus.ABNORMAL) reasons += ReviewReason.NOT_AS_EXPECTED
        return ExtractedParameter(
            key = name.definition.key, name = name.definition.name, value = 0.0, qualifier = ValueQualifier.EXACT,
            unit = units.firstOrNull()?.unit.orEmpty(), range = range, labFlag = null, sourceText = source,
            reviewReasons = reasons, textValue = result, expectedText = expected,
        )
    }

    /** [findRange] leaves a range alone on its row, as it could be the result. Here the result is already known. */
    private fun rangeAfterResult(after: String): ReferenceRange? = findRange("0 $after").range

    // ---- Value, unit, range and flag ---------------------------------------------------------

    private fun parseDetails(
        name: NameMatch,
        rawDetails: String,
        continuation: List<String>,
        source: String,
    ): ExtractedParameter? {
        val reasons = mutableSetOf<ReviewReason>()
        if (!name.exact) reasons += ReviewReason.NAME_GUESSED

        val repaired = repairDigits(rawDetails)
        if (repaired != rawDetails) reasons += ReviewReason.NUMBER_REPAIRED

        val units = UnitMatcher.findAll(repaired)
        var text = repaired
        (units.map { it.range } + (DATE.findAll(repaired) + ORDINAL.findAll(repaired) + VITAMIN_D_FORM.findAll(repaired)).map { it.range }).forEach { text = text.blank(it) }

        val rangeResult = findRange(text)
        if (rangeResult.unclear) reasons += ReviewReason.RANGE_UNCLEAR
        val unmasked = text
        rangeResult.spans.forEach { text = text.blank(it) }

        val values = VALUE.findAll(text).mapNotNull { m ->
            parseLabNumber(m.groupValues[2])?.let { m to it }
        }.toList()
        var range = rangeResult.range
        val (match, value) = values.firstOrNull() ?: return loneComparator(name, repaired, units, source, reasons)
        if (values.size > 1) reasons += ReviewReason.MULTIPLE_VALUES
        val firstSpan = rangeResult.spans.minOfOrNull { it.first }
        if (firstSpan != null && firstSpan < match.range.first) reasons += ReviewReason.RANGE_UNCLEAR

        if (units.isEmpty()) {
            val afterValue = unmasked.substring(match.range.last + 1, maxOf(firstSpan ?: unmasked.length, match.range.last + 1))
            val leftover = UNIT_LIKE.findAll(afterValue).map { it.value }.filterNot { word ->
                listOf(FLAG, NORMAL_TIER, OTHER_TIER, GROUP).any { it.containsMatchIn(word) }
            }
            if (leftover.any()) reasons += ReviewReason.UNIT_UNCLEAR
        }

        if (range == null && !rangeResult.unclear) {
            range = continuation.firstNotNullOfOrNull { line ->
                val masked = UnitMatcher.findAll(line).fold(line) { acc, u -> acc.blank(u.range) }
                findRange(masked, labelledOnly = true).range
            }
        }

        // With several tiers, words such as "High" after the first one are labels, not flags.
        val flagEnd = if (rangeResult.spans.size > 1 && firstSpan != null) firstSpan else unmasked.length
        val flag = FLAG.find(unmasked.take(flagEnd), match.range.last + 1)?.let(::flagStatus)
            ?: LEADING_FLAG.find(text.take(match.range.first))?.let(::flagStatus)
        if (range != null && hasScaleMismatch(value, range)) reasons += ReviewReason.SCALE_MISMATCH

        val qualifier = when (match.groupValues[1]) {
            "" -> ValueQualifier.EXACT
            "<", "≤" -> ValueQualifier.LESS_THAN
            else -> ValueQualifier.GREATER_THAN
        }
        if (range != null && flag != null && evaluator.evaluate(value, qualifier, range, null) != flag) {
            reasons += ReviewReason.FLAG_CONFLICT
        }

        val unit = units.firstOrNull()?.unit.orEmpty()
        val definition = absoluteCounts[name.definition.key]?.takeIf { '/' in unit }?.let(ParameterCatalog::find) ?: name.definition
        return ExtractedParameter(
            key = definition.key,
            name = definition.name,
            value = value,
            qualifier = qualifier,
            unit = unit,
            range = range,
            labFlag = flag,
            sourceText = source,
            reviewReasons = reasons,
        )
    }

    /** "TSH  <0.01" with nothing else on the row: probably the result, possibly the range. Ask. */
    private fun loneComparator(
        name: NameMatch, text: String, units: List<UnitMatcher.Match>, source: String, reasons: Set<ReviewReason>,
    ): ExtractedParameter? {
        val masked = units.fold(text) { acc, u -> acc.blank(u.range) }
        val m = COMPARATOR.findAll(masked).toList().singleOrNull() ?: return null
        if (m.range.first > 0 && masked.take(m.range.first).any(Char::isLetterOrDigit)) return null
        // "Cholesterol  mg/dL  <200": a unit before the comparator means the result column is empty and
        // this is the reference range. Reporting it as a result would be wrong.
        if (units.any { it.range.first < m.range.first }) return null
        val value = parseLabNumber(m.groupValues[2]) ?: return null
        val less = m.groupValues[1].isUpperBound()
        return ExtractedParameter(
            key = name.definition.key, name = name.definition.name, value = value,
            qualifier = if (less) ValueQualifier.LESS_THAN else ValueQualifier.GREATER_THAN,
            unit = units.firstOrNull()?.unit.orEmpty(), range = null, labFlag = null, sourceText = source,
            reviewReasons = reasons + ReviewReason.RANGE_UNCLEAR,
        )
    }

    private data class RangeResult(val range: ReferenceRange?, val spans: List<IntRange>, val unclear: Boolean)
    private data class RangeCandidate(val span: IntRange, val range: ReferenceRange?, val label: String)

    private fun findRange(text: String, labelledOnly: Boolean = false): RangeResult {
        // "11.2 - 13.0 - 17.0": read as value, then range - but always ask the user to confirm.
        CHAIN.find(text)?.let { m ->
            val low = parseLabNumber(m.groupValues[1])
            val high = parseLabNumber(m.groupValues[2])
            val range = if (low != null && high != null && low < high) ReferenceRange(low, high) else null
            return RangeResult(range, listOf(m.groups[1]!!.range.first..m.range.last), unclear = true)
        }

        val candidates = mutableListOf<RangeCandidate>()
        var remaining = text
        BETWEEN.findAll(text).forEach { m ->
            val low = parseLabNumber(m.groupValues[1])
            val high = parseLabNumber(m.groupValues[2])
            val range = if (low != null && high != null && low < high) ReferenceRange(low, high) else null
            candidates += RangeCandidate(m.range, range, labelBefore(text, m.range.first))
            remaining = remaining.blank(m.range)
        }
        COMPARATOR.findAll(remaining).forEach { m ->
            val limit = parseLabNumber(m.groupValues[2])
            val op = m.groupValues[1]
            val range = limit?.let {
                val inclusive = op.contains('=') || op in setOf("≤", "≥") || op.startsWith("up", ignoreCase = true)
                if (op.isUpperBound()) ReferenceRange(high = it, highInclusive = inclusive)
                else ReferenceRange(low = it, lowInclusive = inclusive)
            }
            candidates += RangeCandidate(m.range, range, labelBefore(text, m.range.first))
        }
        candidates.sortBy { it.span.first }

        // Tiered tables: only a tier the laboratory itself calls normal/desirable may be used.
        val normalTier = candidates.filter { NORMAL_TIER.containsMatchIn(it.label) && !OTHER_TIER.containsMatchIn(it.label) }
        if (normalTier.isNotEmpty()) {
            val one = normalTier.singleOrNull()
            return RangeResult(one?.range, candidates.map { it.span }, unclear = one?.range == null)
        }
        if (labelledOnly || candidates.isEmpty()) return RangeResult(null, emptyList(), unclear = false)

        // "<0.01  0.4 - 4.0": a leading comparator followed by a complete range is the result.
        val between = candidates.filter { it.range?.low != null && it.range.high != null }
        val first = candidates.first()
        if (candidates.size == 2 && between.size == 1 && first !== between.single() && first.label.isBlank()) {
            return RangeResult(between.single().range, listOf(between.single().span), unclear = false)
        }
        // "TSH <0.01": no other number on the row, so leave it for loneComparator().
        val only = candidates.singleOrNull()
        val outside = candidates.fold(text) { acc, c -> acc.blank(c.span) }
        if (only != null && VALUE.find(outside) == null) return RangeResult(null, listOf(only.span), unclear = false)

        // "11.2  Low  13.0 - 17.0": here Low is the result's flag, not a tier name.
        val usable = only?.takeUnless {
            val isFlag = it in between && it.label.trim().lowercase() in setOf("high", "low")
            !isFlag && (OTHER_TIER.containsMatchIn(it.label) || GROUP.containsMatchIn(it.label))
        }
        val range = usable?.range
        return RangeResult(range, candidates.map { it.span }, unclear = range == null)
    }

    /** Words directly before a range, back to the previous number or separator. */
    private fun labelBefore(text: String, start: Int): String =
        text.take(start).takeLastWhile { !it.isDigit() && it != ';' && it != ',' }

    private fun hasScaleMismatch(value: Double, range: ReferenceRange): Boolean {
        val high = range.high
        val low = range.low
        return (high != null && high > 0 && value > high * SCALE_FACTOR) ||
            (low != null && low > 0 && value < low / SCALE_FACTOR)
    }

    private fun flagStatus(m: MatchResult): ParameterStatus? = when (m.groupValues.drop(1).first(String::isNotEmpty).lowercase()) {
        "h", "hh", "high", "↑" -> ParameterStatus.HIGH
        "l", "ll", "low", "↓" -> ParameterStatus.LOW
        "n", "normal" -> ParameterStatus.NORMAL
        else -> null
    }

    private fun markDuplicates(all: List<ExtractedParameter>): List<ExtractedParameter> {
        val distinct = all.distinctBy { listOf(it.key ?: it.name, it.value, it.qualifier, it.unit, it.textValue) }
        val repeated = distinct.groupingBy { it.key ?: it.name }.eachCount().filterValues { it > 1 }.keys
        return distinct.map { if ((it.key ?: it.name) in repeated) it.withReason(ReviewReason.DUPLICATE) else it }
    }

    private fun ExtractedParameter.withReason(r: ReviewReason) = copy(reviewReasons = reviewReasons + r)

    private companion object {
        const val MAX_PREFIX = 3
        const val FUZZY_MIN_LENGTH = 7
        const val MAX_LABEL_WORDS = 6
        const val SCALE_FACTOR = 50.0

        const val MAX_UNLISTED_NAME = 60
        val SERIAL = Regex("""^\d{1,3}\s?[.)]\s*""")
        /** Shortest text before the first separate number, for rows where the columns were merged. */
        val UNLISTED_NAME = Regex("""^(\D.*?)(?=\s(?:(?:H|L|High|Low)\s)?[<>]?\s?\d)""", RegexOption.IGNORE_CASE)
        /** Rows about the patient, the page or how to read results, and sentences. */
        val NOT_A_TEST = Regex(
            """\b(name|age|sex|gender|date|time|page|phone|tel|fax|patient|sample|specimen|lab|laboratory|doctor|dr|address|ref|reference|range|interval|method|note|comment\w*|interpretation|risk|goal|target|control|category|dose|normal|borderline|desirable|optimal|high|low|very|deficien\w*|insufficien\w*|sufficien\w*|toxic\w*|diabet\w*|prediabet\w*|non|male|female|males|females|men|women|child\w*|adults?|infants?|newborn|pregnan\w*|trimester|years?|months?|weeks?|days?|is|are|was|were|the|may|should|with|than|for|if|when|and|or|to|in|of|from|by|as)\b""",
            RegexOption.IGNORE_CASE,
        )
        val HIGH_SENSITIVITY = Regex("""\b(hs|hs-?crp|high[\s-]sensitiv\w*|ultra[\s-]?sensitiv\w*|cardio|cardiac)\b""", RegexOption.IGNORE_CASE)
        val HEADING = Regex("""\b(result\w*|remark\w*|impression|conclusion|opinion|advice|status|blood group|rh)\b""", RegexOption.IGNORE_CASE)

        val URINE = Regex("""\b(?:urine|urinary|urinalysis)\b""", RegexOption.IGNORE_CASE)
        val SPECIMEN = Regex(
            """\b(?:urine|urinary|urinalysis|stools?|fa?eces|fa?ecal|semen|seminal|sputum|csf|cerebrospinal|fluid|aspirate|swab|serum|plasma|arterial|venous|blood gas|ha?emogram|ha?ematology|biochemistry|serology|complete blood count|cbc)\b""",
            RegexOption.IGNORE_CASE,
        )
        val URINE_PREFIXES = setOf("urine", "urinary")
        val ANTIBODY = Regex("""\bantibod(?:y|ies)\b""", RegexOption.IGNORE_CASE)
        val NOTE_IN_BRACKETS = Regex("""\([^()]*\)""")
        val SIGN = Regex("""^[-–+]""")
        val TOKEN = Regex("[A-Za-z0-9]+")
        val LEGEND = Regex("""^\s*[:=<>≤≥/]|^\s*or\b""", RegexOption.IGNORE_CASE)
        const val MAX_WORDS_AFTER_RESULT = 4
        /** How the test was done. These don't change what the result means. */
        val WORDS_BEFORE_RESULT = setOf(
            "method", "elisa", "elfa", "rapid", "card", "strip", "dipstick", "test", "qualitative", "qual", "serum", "plasma", "blood", "urine",
            "clia", "cmia", "eclia", "ict", "ifa", "immunochromatography", "chemiluminescence", "screening", "screen", "by",
            "antibody", "antibodies", "pcr", "rt", "microscopy",
        )
        const val NUM = """\d+(?:[.,]\d+)*"""

        val PREFIXES = setOf("serum", "plasma", "blood", "s", "sr", "no", "whole")
        val NOT_THE_SAME_TEST = Regex(
            """^\s*/|\b(ratio|clearance|kinase|urine|urinary|spot|fetal|foetal|antibod\w*|receptor|binding|uptake|electrophoresis|csf|fluoride|citrate|control|target|goal|is|are|was|were|the|may|should)\b""",
            RegexOption.IGNORE_CASE,
        )
        val STARTS_WITH_VALUE = Regex("""^\s*(?:[HL*]\s+)?[<>]?\s*\d""")
        val DATE = Regex("""(?<!\d)\d{1,2}[-/.]\d{1,2}[-/.](?:19|20)\d{2}(?!\d)|(?<!\d)(?:19|20)\d{2}-\d{2}-\d{2}(?!\d)""")
        val BETWEEN = Regex("""(?<![\d.,])($NUM)\s*(?:-|–|—|~|\bto\b)\s*($NUM)(?![\d])""", RegexOption.IGNORE_CASE)
        val CHAIN = Regex("""$NUM\s*[-–—]\s*($NUM)\s*[-–—]\s*($NUM)""")
        val COMPARATOR = Regex(
            """(<\s?=?|>\s?=?|≤|≥|\bup\s?to\b|\bupto\b|\bless than\b|\bbelow\b|\bunder\b|\bmore than\b|\bgreater than\b|\babove\b|\bover\b)\s*($NUM)""",
            RegexOption.IGNORE_CASE,
        )
        val VALUE = Regex("""([<>≤≥]?)\s?=?\s*(?<![\d.,])($NUM)""")
        val FLAG = Regex(
            """(?<![A-Za-z/])(?:(HH|LL|H|L|High|Low|↑|↓)(?![A-Za-z/]|\s*[:<>≤≥])|(Normal|N)(?![A-Za-z/]|\s*[:<>≤≥\d]))""",
            RegexOption.IGNORE_CASE,
        )
        /** "3rd generation", "2 hr" - numbers that belong to the test name. */
        val ORDINAL = Regex("""(?<![\d.,])\d+\s?(?:st|nd|rd|th|hrs?|hours?|mins?)\b""", RegexOption.IGNORE_CASE)
        /** The 25 in "25-OH" or "25(OH)D" belongs to the name of the vitamin D test. */
        val VITAMIN_D_FORM = Regex("""(?<![\d.,])25\s?[-–]?\s?\(?\s?(?:oh|hydroxy)[a-z]*\b\)?""", RegexOption.IGNORE_CASE)
        /** "1,25-dihydroxy vitamin D" is a different test from the usual 25-hydroxy one. */
        val ACTIVE_VITAMIN_D = Regex("""\bdi\s?-?hydroxy|\b1\s?,\s?25\s?[-–]?\s?\(?\s?(?:di|oh)""", RegexOption.IGNORE_CASE)
        val AFTER_MEAL = Regex("""\b(pp|post|postprandial|prandial|after)\b|\b2\s?h(ou)?rs?\b""", RegexOption.IGNORE_CASE)
        val FASTING = Regex("""\bfasting\b""", RegexOption.IGNORE_CASE)
        val UNIT_LIKE = Regex("[A-Za-zµ/%^]{2,}")
        val WORD = Regex("[A-Za-z]{2,}")
        val LEADING_FLAG = Regex("""(?<![A-Za-z/])(HH|LL|H|L|High|Low|↑|↓)\s*$""", RegexOption.IGNORE_CASE)
        val NORMAL_TIER = Regex("""\b(normal|desirable|optimal|sufficien(?:t|cy)|non[\s-]?diabetic|euthyroid)\b""", RegexOption.IGNORE_CASE)
        val OTHER_TIER = Regex(
            """\b(near|above|borderline|high|low|very|risk|pre[\s-]?diabet\w*|(?<!non[\s-])diabet\w*|deficien\w*|insufficien\w*|poor|good|fair|target|goal|hypo\w*|hyper\w*|abnormal)\b""",
            RegexOption.IGNORE_CASE,
        )
        /** Ranges that depend on who the patient is; the app must not choose for them. */
        val GROUP = Regex(
            """\b(males?|females?|men|women|m|f|child(?:ren)?|adults?|infants?|newborn|pregnan\w*|trimester|years?|yrs?)\b""",
            RegexOption.IGNORE_CASE,
        )

        private val MISREAD = Regex("""(?<![A-Za-z\d.])[\dOolI]+[.,][\dOolI]+(?![A-Za-z])""")

        /** Fixes "l3.5" and "1O.2" - only inside a token that is clearly a decimal number. */
        fun repairDigits(text: String): String = MISREAD.replace(text) { m ->
            if (m.value.none(Char::isDigit)) m.value
            else m.value.map { when (it) { 'O', 'o' -> '0'; 'l', 'I' -> '1'; else -> it } }.joinToString("")
        }

        fun String.blank(range: IntRange): String = replaceRange(range, " ".repeat(range.last - range.first + 1))

        fun String.isUpperBound(): Boolean = lowercase().let {
            it.startsWith("<") || it == "≤" || it.startsWith("up") || it == "less than" || it == "below" || it == "under"
        }

        fun withinOneEdit(a: String, b: String): Boolean {
            if (kotlin.math.abs(a.length - b.length) > 1) return false
            val prefix = a.commonPrefixWith(b).length
            val restA = a.substring(prefix)
            val restB = b.substring(prefix)
            return when {
                a.length == b.length -> restA.drop(1) == restB.drop(1)
                a.length > b.length -> restA.drop(1) == restB
                else -> restA == restB.drop(1)
            }
        }
    }
}
