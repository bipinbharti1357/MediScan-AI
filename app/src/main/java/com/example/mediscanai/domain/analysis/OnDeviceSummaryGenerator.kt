package com.example.mediscanai.domain.analysis

import com.example.mediscanai.domain.catalog.ParameterCatalog
import com.example.mediscanai.domain.model.MedicalParameter
import com.example.mediscanai.domain.model.ParameterNote
import com.example.mediscanai.domain.model.ParameterStatus
import com.example.mediscanai.domain.model.ReportAnalysis
import com.example.mediscanai.domain.model.ReportType
import com.example.mediscanai.domain.model.WordKind
import com.example.mediscanai.domain.model.WordResults
import java.time.Clock
import javax.inject.Inject

/**
 * Rule-based summary built from reviewed text blocks. It is deterministic, so it cannot invent
 * ("hallucinate") a finding: every sentence is traceable to a parameter in the report.
 */
class OnDeviceSummaryGenerator @Inject constructor(private val clock: Clock) : SummaryGenerator {

    override suspend fun generate(type: ReportType, parameters: List<MedicalParameter>): ReportAnalysis {
        val abnormal = parameters.filter { it.status.isAbnormal }
        return ReportAnalysis(
            overview = overview(type, parameters, abnormal),
            abnormalNotes = abnormal.map(::note),
            observations = observations(parameters, abnormal),
            doctorQuestions = questions(parameters, abnormal),
            generatedAt = clock.instant(),
            engine = ENGINE,
        )
    }

    private fun overview(type: ReportType, all: List<MedicalParameter>, abnormal: List<MedicalParameter>): String {
        val compared = all.count { it.status != ParameterStatus.UNKNOWN }
        val kind = if (type == ReportType.GENERAL) "report" else "${type.label.lowercase()} report"
        val start = "This $kind contains ${count(all.size, "test result")}."
        val worded = all.any { it.expectedText != null }
        val ranges = if (worded) "ranges and expected results" else "ranges"
        val finding = when {
            compared == 0 -> "None could be compared, because no laboratory reference range was available."
            abnormal.isEmpty() && compared == all.size -> "All of them are within the $ranges given by the laboratory."
            abnormal.isEmpty() -> "The $compared that could be compared are within the $ranges given by the laboratory."
            else -> "${abnormal.size} of the $compared that could be compared ${if (abnormal.size == 1) "is" else "are"} " +
                "marked outside the laboratory's ${if (worded) "range or expected result" else "range"}: ${abnormal.joinToString { "${it.name} (${it.status.label.lowercase()})" }}."
        }
        return "$start $finding"
    }

    private fun note(p: MedicalParameter): ParameterNote {
        val definition = ParameterCatalog.find(p.key)
        val measured = "Your result is ${"${p.displayValue} ${p.unit}".trim()}, " +
            if (p.expectedText != null) "and the laboratory's expected result is ${p.expectedText}."
            else if (p.range != null) "and the laboratory's range is ${p.range.format()}."
            else "which the laboratory marked as ${p.status.label.lowercase()}."
        val meaning = when {
            definition == null -> "Your doctor can explain what this test measures and why it may be outside the range."
            p.status == ParameterStatus.HIGH -> definition.whenHigh
            p.status == ParameterStatus.ABNORMAL && p.textValue?.let(WordResults::parse)?.kind != WordKind.NEGATIVE -> definition.whenHigh
            else -> definition.whenLow
        }
        return ParameterNote(p.name, "$measured $meaning")
    }

    private fun observations(all: List<MedicalParameter>, abnormal: List<MedicalParameter>): List<String> = buildList {
        abnormal.mapNotNull { p -> ParameterCatalog.find(p.key)?.let { it.category to p.name } }
            .groupBy({ it.first }, { it.second })
            .filterValues { it.size > 1 }
            .forEach { (category, names) ->
                add("${names.size} results in the ${category.label} group are outside the range (${names.joinToString()}). Doctors usually read related results together.")
            }
        val unknown = all.filter { it.status == ParameterStatus.UNKNOWN }
        if (unknown.isNotEmpty()) {
            add("No usable laboratory range or expected result was found for ${unknown.joinToString { it.name }}, so no status is shown. This app does not assume a standard range.")
        }
        val positive = unknown.filter { p -> p.textValue?.let(WordResults::parse)?.kind.let { it == WordKind.POSITIVE || it == WordKind.GRADED } }
        if (positive.isNotEmpty()) {
            add("${positive.joinToString { "${it.name} is reported as ${it.textValue}" }}. The report doesn't say which result is expected, so ask your doctor what this means for you.")
        }
        if (abnormal.any { it.status != ParameterStatus.ABNORMAL }) {
            add("A result slightly outside the range is common and can be affected by food, exercise, medicines, or how the sample was taken.")
        }
        if (abnormal.any { it.status == ParameterStatus.ABNORMAL }) {
            add("A single positive or negative test can be wrong. Doctors often confirm it with a second test.")
        }
        if (abnormal.isNotEmpty()) {
            add("If you feel unwell, or the laboratory marked a result as critical, contact a doctor promptly instead of waiting.")
        } else if (positive.isEmpty()) {
            add("Results within the range do not rule out every condition. If you have symptoms, talk to your doctor.")
        }
        add("A single report is a snapshot. Trends over several reports are often more useful.")
    }

    private fun questions(all: List<MedicalParameter>, abnormal: List<MedicalParameter>): List<String> = buildList {
        abnormal.take(MAX_SPECIFIC_QUESTIONS).forEach {
            add("What could explain my ${it.status.label.lowercase()} ${it.name} result, and does it matter in my case?")
        }
        if (abnormal.isNotEmpty()) {
            add("Should any of these tests be repeated, and when?")
            add("Do I need any further tests?")
            add("Could my medicines, diet or recent illness have affected these results?")
        } else {
            add("Are these results what you would expect for my age and health history?")
            add("When should I have these tests again?")
        }
        if (all.any { it.status == ParameterStatus.UNKNOWN }) add("What range should I compare the results without a printed range to?")
    }

    private fun count(n: Int, noun: String) = "$n $noun${if (n == 1) "" else "s"}"

    companion object {
        const val ENGINE = "on-device-rules-1"
        private const val MAX_SPECIFIC_QUESTIONS = 4
    }
}
