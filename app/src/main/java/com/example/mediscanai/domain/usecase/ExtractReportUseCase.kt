package com.example.mediscanai.domain.usecase

import com.example.mediscanai.core.AppError
import com.example.mediscanai.core.DefaultDispatcher
import com.example.mediscanai.domain.analysis.ReportTypeResolver
import com.example.mediscanai.domain.model.ExtractionResult
import com.example.mediscanai.domain.parsing.LabRowParser
import com.example.mediscanai.domain.parsing.ReportDateParser
import com.example.mediscanai.domain.parsing.RowAssembler
import com.example.mediscanai.domain.repository.DraftRepository
import com.example.mediscanai.domain.repository.ReportClassifier
import com.example.mediscanai.domain.repository.SettingsRepository
import com.example.mediscanai.domain.repository.TextRecognitionRepository
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn

sealed interface ExtractionProgress {
    data class ReadingPage(val page: Int, val total: Int) : ExtractionProgress
    data object FindingResults : ExtractionProgress
    data object Done : ExtractionProgress
}

/** OCR -> table rows -> structured parameters. The outcome is stored on the draft for review. */
class ExtractReportUseCase @Inject constructor(
    private val drafts: DraftRepository,
    private val ocr: TextRecognitionRepository,
    private val classifier: ReportClassifier,
    private val settings: SettingsRepository,
    private val rowAssembler: RowAssembler,
    private val rowParser: LabRowParser,
    private val dateParser: ReportDateParser,
    private val typeResolver: ReportTypeResolver,
    private val clock: Clock,
    @param:DefaultDispatcher private val dispatcher: CoroutineDispatcher,
) {
    operator fun invoke(): Flow<ExtractionProgress> = flow {
        val pages = drafts.draft.value?.pages?.takeIf { it.isNotEmpty() } ?: throw AppError.DraftExpired()
        val enhance = settings.settings.first().enhanceImages

        val rows = pages.flatMapIndexed { index, page ->
            emit(ExtractionProgress.ReadingPage(index + 1, pages.size))
            rowAssembler.assemble(ocr.recognise(page, enhance))
        }
        if (rows.isEmpty()) throw AppError.NoTextFound()

        emit(ExtractionProgress.FindingResults)
        val (parameters, withoutResult) = rowParser.parseReport(rows)
        val resolution = typeResolver.resolve(parameters.map { it.key }, classifier.classify(rows.joinToString("\n")))
        drafts.setExtraction(
            ExtractionResult(
                rows = rows,
                parameters = parameters,
                reportDate = dateParser.parse(rows, LocalDate.now(clock)),
                type = resolution.type,
                looksLikeLabReport = resolution.looksLikeLabReport || withoutResult.isNotEmpty(),
                testsWithoutResult = withoutResult,
            ),
        )
        emit(ExtractionProgress.Done)
    }.flowOn(dispatcher)
}
