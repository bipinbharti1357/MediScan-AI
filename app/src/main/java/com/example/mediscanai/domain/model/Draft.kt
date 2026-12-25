package com.example.mediscanai.domain.model

import java.time.LocalDate

/** A page image in private temporary storage, waiting to be read. */
data class DraftPage(val id: String, val path: String, val rotationDegrees: Int = 0)

/** A report being scanned. Lives in memory + temporary files only until the user saves it. */
data class ReportDraft(
    val source: DocumentSourceType,
    val suggestedTitle: String,
    val pages: List<DraftPage>,
    val extraction: ExtractionResult? = null,
)

/** Text fragment with its position on the page, independent of any OCR vendor. */
data class OcrLine(
    val text: String,
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
    val angleDegrees: Float = 0f,
)

data class OcrPage(val lines: List<OcrLine>)

enum class ReviewReason(val message: String) {
    NAME_GUESSED("The test name was hard to read"),
    NUMBER_REPAIRED("The number was hard to read"),
    MULTIPLE_VALUES("More than one number was found"),
    VALUE_ON_NEXT_LINE("The value was on a different line"),
    UNIT_UNCLEAR("The unit was hard to read"),
    RANGE_UNCLEAR("The reference range couldn't be read reliably"),
    SCALE_MISMATCH("The value and range look like different units"),
    FLAG_CONFLICT("The lab's High/Low mark doesn't match the range"),
    UNLISTED_TEST("This test isn't in the app's list. Check the name and every number"),
    NOT_AS_EXPECTED("The result differs from the one the laboratory expects. Check that they weren't swapped"),
    DUPLICATE("This test appears more than once"),
}

data class ExtractedParameter(
    val key: String?,
    val name: String,
    val value: Double,
    val qualifier: ValueQualifier,
    val unit: String,
    val range: ReferenceRange?,
    val labFlag: ParameterStatus?,
    val sourceText: String,
    val reviewReasons: Set<ReviewReason> = emptySet(),
    /** Set instead of [value] when the result isn't a number. */
    val textValue: String? = null,
    val expectedText: String? = null,
)

data class ExtractionResult(
    val rows: List<String>,
    val parameters: List<ExtractedParameter>,
    val reportDate: LocalDate?,
    val type: ReportType,
    /** False when neither the rules nor the classifier recognised a lab report. */
    val looksLikeLabReport: Boolean,
    /** Known tests printed without a result, e.g. because the laboratory has not finished them. */
    val testsWithoutResult: List<String> = emptyList(),
)
