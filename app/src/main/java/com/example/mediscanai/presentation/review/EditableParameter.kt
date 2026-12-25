package com.example.mediscanai.presentation.review

import com.example.mediscanai.domain.catalog.ParameterCatalog
import com.example.mediscanai.domain.model.CountSpan
import com.example.mediscanai.domain.model.ExtractedParameter
import com.example.mediscanai.domain.model.ParameterStatus
import com.example.mediscanai.domain.model.ReferenceRange
import com.example.mediscanai.domain.model.ReviewReason
import com.example.mediscanai.domain.model.ValueQualifier
import com.example.mediscanai.domain.model.WordResults
import com.example.mediscanai.domain.model.formatValue
import com.example.mediscanai.domain.model.parseLabNumber
import com.example.mediscanai.domain.parsing.UnitMatcher
import com.example.mediscanai.domain.usecase.ReviewedParameter

/** A result as text fields, so half-typed input can be represented. */
data class EditableParameter(
    val id: Int,
    val name: String = "",
    val value: String = "",
    val unit: String = "",
    val low: String = "",
    val high: String = "",
    /** The worded result printed as expected, only used when [value] is a word. */
    val expected: String = "",
    val labFlag: ParameterStatus? = null,
    val sourceText: String? = null,
    /** Doubts that the user hasn't confirmed yet. */
    val reviewReasons: Set<ReviewReason> = emptySet(),
    private val lowInclusive: Boolean = true,
    private val highInclusive: Boolean = true,
) {
    enum class Field { NAME, VALUE, RANGE, EXPECTED }

    /** "Negative" or "2-3", in the app's spelling; null for numbers and for text that isn't understood. */
    private val textValue: String? get() = WordResults.parse(value)?.text ?: CountSpan.parse(value)?.text
    val isWorded: Boolean get() = WordResults.parse(value) != null

    val invalidFields: Set<Field>
        get() = buildSet {
            if (name.isBlank()) add(Field.NAME)
            if (parsedValue() == null && textValue == null) add(Field.VALUE)
            if (isWorded && expected.isNotBlank() && WordResults.parse(expected) == null) add(Field.EXPECTED)
            if (parsedRange() == null) add(Field.RANGE)
        }

    /** "Below 1" and "Max 1" differ when the result is exactly 1. */
    val rangeText: String get() = expected.takeIf { isWorded && it.isNotBlank() }?.let { "Expected $it" } ?: parsedRange()?.getOrNull()?.let { it.formatMinMax() } ?: "No range"

    val needsAttention: Boolean get() = reviewReasons.isNotEmpty() || invalidFields.isNotEmpty()

    fun toReviewed(): ReviewedParameter? {
        if (invalidFields.isNotEmpty()) return null
        textValue?.let { text ->
            val definition = ParameterCatalog.findByNameForText(name)
            return ReviewedParameter(
                key = definition?.key, name = definition?.name ?: name.trim(), value = 0.0, qualifier = ValueQualifier.EXACT,
                unit = UnitMatcher.canonicalise(unit), range = parsedRange()!!.getOrNull(), labFlag = labFlag,
                textValue = text, expectedText = if (isWorded) WordResults.parse(expected)?.text else null,
            )
        }
        val (qualifier, number) = parsedValue()!!
        val definition = ParameterCatalog.findByName(name)
        return ReviewedParameter(
            key = definition?.key, name = definition?.name ?: name.trim(), value = number, qualifier = qualifier,
            unit = UnitMatcher.canonicalise(unit), range = parsedRange()!!.getOrNull(), labFlag = labFlag,
        )
    }

    private fun parsedValue(): Pair<ValueQualifier, Double>? {
        val text = value.trim()
        val qualifier = when (text.firstOrNull()) {
            '<' -> ValueQualifier.LESS_THAN
            '>' -> ValueQualifier.GREATER_THAN
            else -> ValueQualifier.EXACT
        }
        return parseLabNumber(text.removePrefix("<").removePrefix(">"))?.let { qualifier to it }
    }

    /** Null when the text is invalid; a success holding null when no range was entered. */
    private fun parsedRange(): Result<ReferenceRange?>? {
        val lowNumber = parseLabNumber(low)
        val highNumber = parseLabNumber(high)
        return when {
            low.isNotBlank() && lowNumber == null || high.isNotBlank() && highNumber == null -> null
            lowNumber == null && highNumber == null -> Result.success(null)
            lowNumber != null && highNumber != null && lowNumber > highNumber -> null
            else -> Result.success(ReferenceRange(lowNumber, highNumber, highInclusive, lowInclusive))
        }
    }

    companion object {
        fun from(id: Int, p: ExtractedParameter) = EditableParameter(
            id = id,
            name = p.name,
            value = p.textValue ?: (p.qualifier.symbol + p.value.formatValue()),
            expected = p.expectedText.orEmpty(),
            unit = p.unit,
            low = p.range?.low?.formatValue().orEmpty(),
            high = p.range?.high?.formatValue().orEmpty(),
            labFlag = p.labFlag,
            sourceText = p.sourceText,
            reviewReasons = p.reviewReasons,
            lowInclusive = p.range?.lowInclusive ?: true,
            highInclusive = p.range?.highInclusive ?: true,
        )
    }
}
