package com.example.mediscanai.domain.model

import java.time.Instant
import java.time.LocalDate

enum class ReportType(val label: String) {
    BLOOD_COUNT("Blood count"),
    LIPID("Lipid profile"),
    LIVER("Liver function"),
    KIDNEY("Kidney function"),
    THYROID("Thyroid profile"),
    DIABETES("Blood sugar"),
    HEART("Heart health"),
    VITAMINS("Vitamins and minerals"),
    IRON("Iron studies"),
    HORMONES("Hormone profile"),
    INFLAMMATION("Inflammation and immunity"),
    COAGULATION("Clotting profile"),
    ENZYMES("Enzymes"),
    TUMOR_MARKERS("Tumor markers"),
    URINE("Urine test"),
    INFECTION("Infection test"),
    GENERAL("General report"),
}

enum class DocumentSourceType(val label: String) { PDF("PDF"), GALLERY("Gallery image"), CAMERA("Camera") }

/** [UNKNOWN] means there was no usable laboratory range or flag - the app never guesses one. */
enum class ParameterStatus(val label: String) {
    NORMAL("Normal"),
    HIGH("High"),
    LOW("Low"),
    UNKNOWN("No range"),
    /** A worded result that contradicts the one the laboratory expects, e.g. Positive instead of Negative. */
    ABNORMAL("Abnormal");

    val isAbnormal: Boolean get() = this == HIGH || this == LOW || this == ABNORMAL
}

/** "<0.01" and ">1000" are reported by analysers when a result is beyond the measurable limit. */
enum class ValueQualifier(val symbol: String) { EXACT(""), LESS_THAN("<"), GREATER_THAN(">") }

/** Range exactly as printed by the laboratory; either side may be open. */
data class ReferenceRange(
    val low: Double? = null,
    val high: Double? = null,
    /** False for "< 200", true for "up to 200", "≤ 200" and "100 - 200". */
    val highInclusive: Boolean = true,
    val lowInclusive: Boolean = true,
) {
    init {
        require(low != null || high != null) { "A range needs at least one bound" }
        require(low == null || high == null || low <= high) { "Range bounds are reversed" }
    }

    /** For display on its own, e.g. "Min 13 · Max 17". */
    fun formatMinMax(): String = listOfNotNull(
        low?.let { if (lowInclusive) "Min ${it.formatValue()}" else "Above ${it.formatValue()}" },
        high?.let { if (highInclusive) "Max ${it.formatValue()}" else "Below ${it.formatValue()}" },
    ).joinToString(" · ")

    fun format(): String = when {
        low != null && high != null -> "${low.formatValue()} – ${high.formatValue()}"
        high != null -> "${if (highInclusive) "≤" else "<"} ${high.formatValue()}"
        else -> "${if (lowInclusive) "≥" else ">"} ${low!!.formatValue()}"
    }
}

data class MedicalParameter(
    val id: Long = 0,
    /** Key into the parameter catalog, or null for a test the user typed in that isn't catalogued. */
    val key: String?,
    val name: String,
    /** Meaningless (0) when [textValue] is set. */
    val value: Double,
    val qualifier: ValueQualifier = ValueQualifier.EXACT,
    val unit: String,
    val range: ReferenceRange?,
    /** Status printed by the laboratory (H / L / *), if any. */
    val labFlag: ParameterStatus? = null,
    val status: ParameterStatus,
    /** The result when it isn't a number: "Negative", "1+" or "2-3". */
    val textValue: String? = null,
    /** The worded result printed by the laboratory as expected. */
    val expectedText: String? = null,
) {
    val displayValue: String get() = textValue ?: "${qualifier.symbol}${value.formatValue()}"

    /** What the laboratory compares with, or null if the report doesn't say. */
    val referenceText: String? get() = expectedText?.let { "Expected $it" } ?: range?.formatMinMax()

    /** True for "Negative", false for numbers and for counts such as "2-3". */
    val isWorded: Boolean get() = textValue != null && WordResults.parse(textValue) != null
}

data class MedicalReport(
    val id: Long = 0,
    val personId: Long,
    val title: String,
    val type: ReportType,
    val reportDate: LocalDate,
    val createdAt: Instant,
    val source: DocumentSourceType,
    val pageCount: Int,
    val notes: String = "",
    val parameters: List<MedicalParameter>,
    val analysis: ReportAnalysis?,
)

data class ReportSummaryItem(
    val id: Long,
    val title: String,
    val type: ReportType,
    val reportDate: LocalDate,
    val parameterCount: Int,
    val abnormalCount: Int,
)

data class ParameterNote(val parameterName: String, val text: String)

data class ReportAnalysis(
    val overview: String,
    val abnormalNotes: List<ParameterNote>,
    val observations: List<String>,
    val doctorQuestions: List<String>,
    val generatedAt: Instant,
    val engine: String,
)

data class ReportFilter(
    val query: String = "",
    val from: LocalDate? = null,
    val to: LocalDate? = null,
    /** Null means every type. */
    val type: ReportType? = null,
) {
    val isActive: Boolean get() = query.isNotBlank() || from != null || to != null || type != null
}

data class DashboardStats(
    val reportCount: Int = 0,
    val normalCount: Int = 0,
    val highCount: Int = 0,
    val lowCount: Int = 0,
    val unknownCount: Int = 0,
    /** Worded results that differ from the expected one. */
    val unexpectedCount: Int = 0,
    val reportsByType: Map<ReportType, Int> = emptyMap(),
) {
    val abnormalCount: Int get() = highCount + lowCount + unexpectedCount
    val parameterCount: Int get() = normalCount + abnormalCount + unknownCount
}

data class TrendPoint(
    val reportId: Long,
    val date: LocalDate,
    val value: Double,
    val unit: String,
    val range: ReferenceRange?,
    val status: ParameterStatus,
    val textValue: String? = null,
    val expectedText: String? = null,
)
