package com.example.mediscanai.domain.analysis

import com.example.mediscanai.domain.model.CountSpan
import com.example.mediscanai.domain.model.ParameterStatus
import com.example.mediscanai.domain.model.ReferenceRange
import com.example.mediscanai.domain.model.ValueQualifier
import com.example.mediscanai.domain.model.WordKind
import com.example.mediscanai.domain.model.WordResults
import javax.inject.Inject

/**
 * Plain numeric comparison against the range printed by the laboratory. Without a range the
 * laboratory's own H/L mark is used; without either the status stays UNKNOWN.
 */
class StatusEvaluator @Inject constructor() {

    /**
     * For results that aren't one number. "Positive" isn't judged by itself: without an expected
     * result on the report the status stays UNKNOWN, just like a number without a range.
     */
    fun evaluateText(text: String, expected: String?, range: ReferenceRange?, labFlag: ParameterStatus?): ParameterStatus {
        val word = WordResults.parse(text)
        val status = when {
            word != null && expected != null -> WordResults.parse(expected)?.let(word::statusAgainst)
            // "Nil" cells with a range of 0 - 5.
            word?.kind == WordKind.NEGATIVE && range != null ->
                evaluate(0.0, ValueQualifier.EXACT, range, null).takeIf { it == ParameterStatus.NORMAL }
            word == null && range != null -> CountSpan.parse(text)?.let { span ->
                val low = evaluate(span.low, ValueQualifier.EXACT, range, null)
                val high = evaluate(span.high, ValueQualifier.EXACT, range, null)
                low.takeIf { it == high } // "4-6" with a limit of 5 is neither.
            }
            else -> null
        }
        return status?.takeIf { it != ParameterStatus.UNKNOWN } ?: labFlag ?: ParameterStatus.UNKNOWN
    }

    fun evaluate(
        value: Double,
        qualifier: ValueQualifier,
        range: ReferenceRange?,
        labFlag: ParameterStatus?,
    ): ParameterStatus {
        val fallback = labFlag ?: ParameterStatus.UNKNOWN
        if (range == null) return fallback
        val low = range.low
        val high = range.high
        return when (qualifier) {
            ValueQualifier.EXACT -> when {
                low != null && (value < low || (value == low && !range.lowInclusive)) -> ParameterStatus.LOW
                high != null && (value > high || (value == high && !range.highInclusive)) -> ParameterStatus.HIGH
                else -> ParameterStatus.NORMAL
            }
            // The true value is somewhere below [value]; only claim what is certain.
            ValueQualifier.LESS_THAN -> when {
                low != null && value <= low -> ParameterStatus.LOW
                low == null && high != null && value <= high -> ParameterStatus.NORMAL
                else -> fallback
            }
            ValueQualifier.GREATER_THAN -> when {
                high != null && value >= high -> ParameterStatus.HIGH
                high == null && low != null && value >= low -> ParameterStatus.NORMAL
                else -> fallback
            }
        }
    }
}
