package com.example.mediscanai.domain.analysis

import com.example.mediscanai.domain.catalog.ParameterCatalog
import com.example.mediscanai.domain.model.ReportType
import javax.inject.Inject

/** Output of the on-device model. [type] is null when it thinks the text isn't a lab report. */
data class TypePrediction(val type: ReportType?, val confidence: Float)

/**
 * Combines extracted parameters (strong evidence) with the ML suggestion (weak evidence).
 * The model can only choose a label for the report; it never influences a value or status.
 */
class ReportTypeResolver @Inject constructor() {

    data class Resolution(val type: ReportType, val looksLikeLabReport: Boolean)

    fun resolve(parameterKeys: List<String?>, prediction: TypePrediction?): Resolution {
        val counts = parameterKeys.mapNotNull { ParameterCatalog.find(it)?.category?.reportType }
            .groupingBy { it }.eachCount()
        val confident = prediction?.takeIf { it.confidence >= MIN_CONFIDENCE }

        if (counts.isEmpty()) {
            return Resolution(confident?.type ?: ReportType.GENERAL, looksLikeLabReport = confident?.type != null)
        }
        val (topType, topCount) = counts.maxBy { it.value }
        val type = when {
            topCount >= DOMINANT_SHARE * counts.values.sum() -> topType
            // Mixed page: accept the model only if the page really contains that kind of test.
            counts.size == 2 && confident?.type in counts -> confident!!.type!!
            else -> ReportType.GENERAL
        }
        return Resolution(type, looksLikeLabReport = true)
    }

    private companion object {
        const val MIN_CONFIDENCE = 0.6f
        const val DOMINANT_SHARE = 0.7
    }
}
