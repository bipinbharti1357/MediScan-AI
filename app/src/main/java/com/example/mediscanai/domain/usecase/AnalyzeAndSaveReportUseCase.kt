package com.example.mediscanai.domain.usecase

import com.example.mediscanai.core.AppError
import com.example.mediscanai.core.resultOf
import com.example.mediscanai.domain.analysis.StatusEvaluator
import com.example.mediscanai.domain.analysis.SummaryGenerator
import com.example.mediscanai.domain.model.MedicalParameter
import com.example.mediscanai.domain.model.MedicalReport
import com.example.mediscanai.domain.model.ParameterStatus
import com.example.mediscanai.domain.model.ReferenceRange
import com.example.mediscanai.domain.model.ReportType
import com.example.mediscanai.domain.model.ValueQualifier
import com.example.mediscanai.domain.repository.DraftRepository
import com.example.mediscanai.domain.repository.ReportRepository
import com.example.mediscanai.domain.repository.SettingsRepository
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.flow.first

/** A result after the user has reviewed it. */
data class ReviewedParameter(
    val key: String?,
    val name: String,
    val value: Double,
    val qualifier: ValueQualifier,
    val unit: String,
    val range: ReferenceRange?,
    val labFlag: ParameterStatus?,
    val textValue: String? = null,
    val expectedText: String? = null,
)

class AnalyzeAndSaveReportUseCase @Inject constructor(
    private val drafts: DraftRepository,
    private val reports: ReportRepository,
    private val settings: SettingsRepository,
    private val evaluator: StatusEvaluator,
    private val summaries: SummaryGenerator,
    private val clock: Clock,
) {
    /** @return id of the saved report */
    suspend operator fun invoke(
        personId: Long,
        title: String,
        type: ReportType,
        date: LocalDate,
        reviewed: List<ReviewedParameter>,
    ): Long {
        val draft = drafts.draft.value ?: throw AppError.DraftExpired()
        if (reviewed.isEmpty()) throw AppError.NothingToSave()

        val parameters = reviewed.map {
            MedicalParameter(
                key = it.key, name = it.name, value = it.value, qualifier = it.qualifier, unit = it.unit,
                range = it.range, labFlag = it.labFlag,
                status = if (it.textValue != null) evaluator.evaluateText(it.textValue, it.expectedText, it.range, it.labFlag)
                else evaluator.evaluate(it.value, it.qualifier, it.range, it.labFlag),
                textValue = it.textValue, expectedText = it.expectedText,
            )
        }
        val pages = if (settings.settings.first().keepPageImages) draft.pages else emptyList()
        val id = reports.save(
            MedicalReport(
                personId = personId,
                title = title.trim().ifBlank { draft.suggestedTitle },
                type = type,
                reportDate = date,
                createdAt = clock.instant(),
                source = draft.source,
                pageCount = pages.size,
                parameters = parameters,
                analysis = summaries.generate(type, parameters),
            ),
            pages,
        )
        drafts.clear()
        // Otherwise the new report would seem to be missing from the home screen. The report is already
        // saved, so a failure here must not look like a failed save.
        resultOf { settings.update { it.copy(activePersonId = personId) } }
        return id
    }
}
