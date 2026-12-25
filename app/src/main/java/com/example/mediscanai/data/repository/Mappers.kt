package com.example.mediscanai.data.repository

import com.example.mediscanai.data.local.MedicalParameterEntity
import com.example.mediscanai.data.local.MedicalReportEntity
import com.example.mediscanai.data.local.ReportAnalysisEntity
import com.example.mediscanai.data.local.ReportSummaryRow
import com.example.mediscanai.data.local.ReportWithDetails
import com.example.mediscanai.data.local.TrendRow
import com.example.mediscanai.domain.model.MedicalParameter
import com.example.mediscanai.domain.model.MedicalReport
import com.example.mediscanai.domain.model.ReferenceRange
import com.example.mediscanai.domain.model.ReportAnalysis
import com.example.mediscanai.domain.model.ReportSummaryItem
import com.example.mediscanai.domain.model.TrendPoint

internal fun ReportWithDetails.toDomain() = MedicalReport(
    id = report.id, personId = report.personId, title = report.title, type = report.type, reportDate = report.reportDate,
    createdAt = report.createdAt, source = report.source, pageCount = report.pageCount, notes = report.notes,
    parameters = parameters.sortedBy { it.position }.map { it.toDomain() },
    analysis = analysis?.let {
        ReportAnalysis(it.overview, it.abnormalNotes, it.observations, it.doctorQuestions, it.generatedAt, it.engine)
    },
)

internal fun MedicalParameterEntity.toDomain() = MedicalParameter(
    id = id, key = parameterKey, name = name, value = value, qualifier = qualifier, unit = unit,
    range = range(), labFlag = labFlag, status = status, textValue = textValue, expectedText = expectedText,
)

private fun MedicalParameterEntity.range(): ReferenceRange? =
    if (rangeLow == null && rangeHigh == null) null
    else ReferenceRange(rangeLow, rangeHigh, highInclusive = rangeHighInclusive, lowInclusive = rangeLowInclusive)

internal fun MedicalReport.toEntity() = MedicalReportEntity(
    title = title, type = type, reportDate = reportDate, createdAt = createdAt, source = source,
    pageCount = pageCount, notes = notes, personId = personId,
)

internal fun MedicalParameter.toEntity(reportId: Long, position: Int) = MedicalParameterEntity(
    reportId = reportId, position = position, parameterKey = key, name = name, value = value, qualifier = qualifier,
    unit = unit, rangeLow = range?.low, rangeHigh = range?.high,
    rangeLowInclusive = range?.lowInclusive ?: true, rangeHighInclusive = range?.highInclusive ?: true,
    labFlag = labFlag, status = status, textValue = textValue, expectedText = expectedText,
)

internal fun ReportAnalysis.toEntity(reportId: Long) =
    ReportAnalysisEntity(reportId, overview, abnormalNotes, observations, doctorQuestions, generatedAt, engine)

internal fun ReportSummaryRow.toDomain() =
    ReportSummaryItem(id, title, type, reportDate, parameterCount, abnormalCount)

internal fun TrendRow.toDomain() = TrendPoint(
    reportId = parameter.reportId, date = reportDate, value = parameter.value, unit = parameter.unit,
    range = parameter.toDomain().range, status = parameter.status,
    textValue = parameter.textValue, expectedText = parameter.expectedText,
)
