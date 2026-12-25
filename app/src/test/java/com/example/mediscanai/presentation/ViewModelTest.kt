package com.example.mediscanai.presentation

import com.example.mediscanai.FakeBackupRepository
import com.example.mediscanai.FakeClassifier
import com.example.mediscanai.FakeDraftRepository
import com.example.mediscanai.FakeOcr
import com.example.mediscanai.FakePeopleRepository
import com.example.mediscanai.FakeReportRepository
import com.example.mediscanai.FakeSettingsRepository
import com.example.mediscanai.MainDispatcherRule
import com.example.mediscanai.core.AppError
import com.example.mediscanai.domain.analysis.OnDeviceSummaryGenerator
import com.example.mediscanai.domain.analysis.ReportTypeResolver
import com.example.mediscanai.domain.analysis.StatusEvaluator
import com.example.mediscanai.domain.model.AppSettings
import com.example.mediscanai.domain.model.DocumentSourceType
import com.example.mediscanai.domain.model.DraftPage
import com.example.mediscanai.domain.model.OcrPage
import com.example.mediscanai.domain.model.ParameterStatus
import com.example.mediscanai.domain.model.Person
import com.example.mediscanai.domain.model.ReportDraft
import com.example.mediscanai.domain.model.ReportType
import com.example.mediscanai.domain.parsing.LabRowParser
import com.example.mediscanai.domain.parsing.ReportDateParser
import com.example.mediscanai.domain.parsing.RowAssembler
import com.example.mediscanai.domain.usecase.AnalyzeAndSaveReportUseCase
import com.example.mediscanai.domain.usecase.DeleteReportUseCase
import com.example.mediscanai.domain.usecase.ExtractReportUseCase
import com.example.mediscanai.domain.usecase.ObserveDashboardUseCase
import com.example.mediscanai.domain.usecase.ObservePeopleUseCase
import com.example.mediscanai.domain.usecase.ObserveTrendUseCase
import com.example.mediscanai.domain.usecase.SearchReportsUseCase
import com.example.mediscanai.domain.usecase.SelectPersonUseCase
import com.example.mediscanai.presentation.backup.BackupEvent
import com.example.mediscanai.presentation.backup.BackupViewModel
import com.example.mediscanai.presentation.capture.CaptureEffect
import com.example.mediscanai.presentation.capture.CaptureEvent
import com.example.mediscanai.presentation.capture.CaptureViewModel
import com.example.mediscanai.presentation.capture.ProcessingUiState
import com.example.mediscanai.presentation.capture.ProcessingViewModel
import com.example.mediscanai.presentation.history.HistoryEvent
import com.example.mediscanai.presentation.history.HistoryViewModel
import com.example.mediscanai.presentation.home.HomeUiState
import com.example.mediscanai.presentation.home.HomeViewModel
import com.example.mediscanai.presentation.people.PeopleEvent
import com.example.mediscanai.presentation.people.PeopleViewModel
import com.example.mediscanai.presentation.review.EditableParameter
import com.example.mediscanai.presentation.review.ReviewEvent
import com.example.mediscanai.presentation.review.ReviewViewModel
import com.example.mediscanai.rowsPage
import com.example.mediscanai.testClock
import java.time.LocalDate
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class ViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    private val page = DraftPage("p1", "p1.jpg")
    private val drafts = FakeDraftRepository(ReportDraft(DocumentSourceType.PDF, "April labs", listOf(page)))
    private val reports = FakeReportRepository()
    private val settings = FakeSettingsRepository()
    private val people = FakePeopleRepository("Me", "Mom")
    private val observePeople = ObservePeopleUseCase(people, settings)
    private val evaluator = StatusEvaluator()

    private fun extract(ocr: FakeOcr) = ExtractReportUseCase(
        drafts, ocr, FakeClassifier(), settings, RowAssembler(), LabRowParser(evaluator), ReportDateParser(),
        ReportTypeResolver(), testClock, main.dispatcher,
    )

    private fun reviewModel() = ReviewViewModel(
        drafts, AnalyzeAndSaveReportUseCase(drafts, reports, settings, evaluator, OnDeviceSummaryGenerator(testClock), testClock),
        observePeople, testClock,
    )

    private fun scan(vararg rows: String): ProcessingUiState =
        ProcessingViewModel(extract(FakeOcr(mapOf("p1" to rowsPage(*rows))))).state.value

    @Test fun `scan, review and save a report`() = runTest {
        assertEquals(
            ProcessingUiState.Finished,
            scan("Collected: 12/04/2026", "Hemoglobin  11.2  g/dL  13.0 - 17.0", "Total WBC Count  7,500  /cumm  4000 - 11000"),
        )
        val vm = reviewModel()
        with(vm.state.value) {
            assertEquals("April labs", title)
            assertEquals(LocalDate.of(2026, 4, 12), date)
            assertEquals(ReportType.BLOOD_COUNT, type)
            assertTrue(canAnalyze)
        }
        vm.onEvent(ReviewEvent.Analyze)
        vm.onEvent(ReviewEvent.Analyze) // double tap
        assertEquals(1L, vm.saved.first())

        val saved = reports.reports.value.single()
        assertEquals(listOf(ParameterStatus.LOW, ParameterStatus.NORMAL), saved.parameters.map { it.status })
        assertEquals("Hemoglobin", saved.analysis!!.abnormalNotes.single().parameterName)
        assertEquals(listOf(page), reports.savedPages)
        assertNull(drafts.draft.value)
    }

    @Test fun `doubtful results must be confirmed first`() {
        scan("Hemoglobin  11.2  12.4  g/dL  13.0 - 17.0")
        val vm = reviewModel()
        assertFalse(vm.state.value.canAnalyze)
        vm.onEvent(ReviewEvent.Analyze)
        assertTrue(reports.reports.value.isEmpty())
        vm.onEvent(ReviewEvent.Confirm(vm.state.value.parameters.single().id))
        assertTrue(vm.state.value.canAnalyze)
    }

    @Test fun `manual entry is validated and normalised`() {
        scan("nothing useful here")
        val vm = reviewModel()
        assertFalse(vm.state.value.looksLikeLabReport)
        assertFalse(vm.state.value.canAnalyze)
        vm.onEvent(ReviewEvent.AddParameter)
        fun type(value: String, low: String, high: String) = vm.onEvent(
            ReviewEvent.EditingChanged(vm.state.value.editing!!.copy(name = "sgpt", value = value, unit = "iu/l", low = low, high = high)),
        )
        type("abc", "", ""); vm.onEvent(ReviewEvent.SaveEdit)
        type("80", "50", "10"); vm.onEvent(ReviewEvent.SaveEdit)
        assertTrue(vm.state.value.parameters.isEmpty())
        type("80", "", "40"); vm.onEvent(ReviewEvent.SaveEdit)
        val reviewed = vm.state.value.parameters.single().toReviewed()!!
        assertEquals("alt", reviewed.key)
        assertEquals("U/L", reviewed.unit)
        assertNull(reviewed.range!!.low)
    }

    @Test fun `worded results are saved as text`() {
        scan("HBsAg  Reactive  Non Reactive", "VDRL  Non Reactive  Non Reactive")
        val vm = reviewModel()
        assertEquals(ReportType.INFECTION, vm.state.value.type)
        assertEquals(1, vm.state.value.attentionCount) // A positive result must be confirmed.
        vm.onEvent(ReviewEvent.Confirm(vm.state.value.parameters.first().id))
        vm.onEvent(ReviewEvent.Analyze)
        val saved = reports.reports.value.single().parameters
        assertEquals(listOf("Reactive", "Non-reactive"), saved.map { it.displayValue })
        assertEquals(listOf(ParameterStatus.ABNORMAL, ParameterStatus.NORMAL), saved.map { it.status })
    }

    @Test fun `typed words are normalised and glucose Nil is a urine test`() {
        val r = EditableParameter(1, "Glucose", "nil", expected = "NEGATIVE").toReviewed()!!
        assertEquals(listOf("urine_glucose", "Nil", "Negative"), listOf(r.key, r.textValue, r.expectedText))
        assertEquals("2-3", EditableParameter(1, "Pus cells", "2 - 3", high = "5").toReviewed()!!.textValue)
        assertNull(EditableParameter(1, "HIV", "maybe").toReviewed())
        assertNull(EditableParameter(1, "HIV", "Negative", expected = "maybe").toReviewed())
    }

    @Test fun `strict limits are shown as printed`() {
        assertEquals("Below 1", EditableParameter(1, "x", "1", high = "1", highInclusive = false).rangeText)
        assertEquals("Max 40", EditableParameter(1, "x", "1", high = "40").rangeText)
        assertEquals("Min 13 · Max 17", EditableParameter(1, "x", "1", low = "13", high = "17").rangeText)
        assertEquals("No range", EditableParameter(1, "x", "1").rangeText)
    }

    @Test fun `failed save can be retried and keeps the draft`() {
        scan("Hemoglobin  11.2  g/dL  13.0 - 17.0")
        val vm = reviewModel()
        reports.saveError = AppError.Storage()
        vm.onEvent(ReviewEvent.Analyze)
        assertEquals(AppError.Storage().userMessage, vm.state.value.error)
        assertTrue(vm.state.value.canAnalyze)
        assertTrue(drafts.draft.value != null)
    }

    @Test fun `page images are not stored when the user opted out`() {
        settings.settings.value = AppSettings(keepPageImages = false)
        scan("Hemoglobin  11.2  g/dL  13.0 - 17.0")
        reviewModel().onEvent(ReviewEvent.Analyze)
        assertTrue(reports.savedPages.isEmpty())
        assertEquals(0, reports.reports.value.single().pageCount)
    }

    @Test fun `review without a draft reports expiry`() {
        drafts.draft.value = null
        assertTrue(reviewModel().state.value.expired)
    }

    @Test fun `processing explains failures and can retry`() {
        val ocr = FakeOcr(mapOf("p1" to OcrPage(emptyList())))
        val vm = ProcessingViewModel(extract(ocr))
        assertEquals(ProcessingUiState.Failed(AppError.NoTextFound().userMessage), vm.state.value)
        ocr.error = IllegalStateException("internal detail")
        vm.retry()
        assertEquals(ProcessingUiState.Failed(AppError.Unknown().userMessage), vm.state.value)
        ocr.error = null
        ocr.pages = mapOf("p1" to rowsPage("TSH 2.1 uIU/mL 0.4 - 4.0"))
        vm.retry()
        assertEquals(ProcessingUiState.Finished, vm.state.value)
    }

    @Test fun `import reports errors and ignores taps while busy`() = runTest {
        val vm = CaptureViewModel(drafts)
        backgroundScope.launch(main.dispatcher) { vm.state.collect {} }
        val pick = CaptureEvent.DocumentsPicked(listOf("content://a"), DocumentSourceType.PDF)

        drafts.importError = AppError.PasswordProtected()
        vm.onEvent(pick)
        assertEquals(AppError.PasswordProtected().userMessage, vm.state.value.error)
        assertFalse(vm.state.value.isBusy)

        drafts.importError = null
        drafts.importGate = CompletableDeferred()
        vm.onEvent(pick)
        assertTrue(vm.state.value.isBusy)
        vm.onEvent(pick)
        assertEquals(2, drafts.imports)
        drafts.importGate!!.complete(Unit)
        assertEquals(CaptureEffect.DocumentReady, vm.effects.first())
        assertFalse(vm.state.value.isBusy)
    }

    @Test fun `history filters and deletes`() = runTest {
        listOf("Hemoglobin  11.2  g/dL  13.0 - 17.0").forEach { scan(it); reviewModel().onEvent(ReviewEvent.Analyze) }
        val vm = HistoryViewModel(SearchReportsUseCase(reports, observePeople), DeleteReportUseCase(reports))
        backgroundScope.launch(main.dispatcher) { vm.state.collect {} }
        assertEquals(1, vm.state.value.reports!!.size)
        vm.onEvent(HistoryEvent.QueryChanged("zzz"))
        assertTrue(vm.state.value.reports!!.isEmpty())
        vm.onEvent(HistoryEvent.QueryChanged(""))
        vm.onEvent(HistoryEvent.TypeChanged(ReportType.LIPID))
        assertTrue(vm.state.value.reports!!.isEmpty())
        vm.onEvent(HistoryEvent.TypeChanged(ReportType.BLOOD_COUNT))
        assertEquals(1, vm.state.value.reports!!.size)
        vm.onEvent(HistoryEvent.TypeChanged(null))
        vm.onEvent(HistoryEvent.QueryChanged("April"))
        val day = LocalDate.of(2026, 4, 1)
        vm.onEvent(HistoryEvent.DatesChanged(day, day))
        assertEquals(day, reports.lastFilter!!.from)
        vm.onEvent(HistoryEvent.Delete(vm.state.value.reports!!.single().id))
        assertTrue(vm.state.value.reports!!.isEmpty())
    }

    private fun saveFor(person: Int, row: String) {
        drafts.draft.value = ReportDraft(DocumentSourceType.PDF, "x", listOf(page))
        scan(row)
        val vm = reviewModel()
        vm.onEvent(ReviewEvent.PersonChanged(people.people.value[person]))
        vm.onEvent(ReviewEvent.Analyze)
    }

    @Test fun `trend, dashboard and history never mix people`() = runTest {
        saveFor(0, "Glucose 98 mg/dL")
        saveFor(1, "Glucose 140 mg/dL")
        val trend = ObserveTrendUseCase(reports)
        assertEquals(listOf(98.0), trend(1, "glucose_random", "mg/dL").first().points.map { it.value })
        assertEquals(listOf(140.0), trend(2, "glucose_random", "mg/dL").first().points.map { it.value })

        // Saving switched to Mom, so the new report is the one on screen.
        val home = HomeViewModel(ObserveDashboardUseCase(reports, observePeople))
        val history = HistoryViewModel(SearchReportsUseCase(reports, observePeople), DeleteReportUseCase(reports))
        backgroundScope.launch(main.dispatcher) { home.state.collect {} }
        backgroundScope.launch(main.dispatcher) { history.state.collect {} }
        fun shown() = (home.state.value as HomeUiState.Ready).dashboard.recent.map { it.id } to history.state.value.reports!!.map { it.id }
        assertEquals(listOf(2L) to listOf(2L), shown())
        assertEquals(1, (home.state.value as HomeUiState.Ready).dashboard.stats.reportCount)
        SelectPersonUseCase(settings)(1)
        assertEquals(listOf(1L) to listOf(1L), shown())
    }

    @Test fun `review starts with the active person and keeps the choice`() {
        settings.settings.value = AppSettings(activePersonId = 2)
        scan("Hemoglobin  11.2  g/dL  13.0 - 17.0")
        val vm = reviewModel()
        assertEquals("Mom", vm.state.value.person!!.name)
        vm.onEvent(ReviewEvent.PersonChanged(people.people.value[0]))
        people.people.value = listOf(Person(1, "Dad"), Person(2, "Mom"))
        assertEquals("Dad", vm.state.value.person!!.name)
        vm.onEvent(ReviewEvent.Analyze)
        assertEquals(1L, reports.reports.value.single().personId)
        assertEquals(1L, settings.settings.value.activePersonId)
    }

    @Test fun `removed active person falls back to the first one and errors are shown`() = runTest {
        settings.settings.value = AppSettings(activePersonId = 2)
        val vm = PeopleViewModel(observePeople, SelectPersonUseCase(settings), people)
        backgroundScope.launch(main.dispatcher) { vm.state.collect {} }
        assertEquals("Mom", vm.state.value.people!!.active.name)
        people.error = AppError.PersonHasReports()
        vm.onEvent(PeopleEvent.Delete(2))
        assertEquals(AppError.PersonHasReports().userMessage, vm.state.value.message)
        people.error = null
        vm.onEvent(PeopleEvent.Delete(2))
        assertEquals("Me", vm.state.value.people!!.active.name)
        vm.onEvent(PeopleEvent.Add("Dad"))
        assertEquals(listOf("Me", "Dad"), vm.state.value.people!!.all.map { it.name })
    }

    @Test fun `backup needs a password and a place, and explains the outcome`() {
        val backups = FakeBackupRepository()
        val vm = BackupViewModel(backups)
        vm.onEvent(BackupEvent.PasswordChosen("secret123"))
        vm.onEvent(BackupEvent.TargetPicked(null)) // cancelled
        vm.onEvent(BackupEvent.TargetPicked("file")) // password was dropped
        assertTrue(backups.calls.isEmpty())
        assertEquals(AppError.Unknown().userMessage, vm.state.value.error)

        vm.onEvent(BackupEvent.PasswordChosen("secret123"))
        vm.onEvent(BackupEvent.TargetPicked("file"))
        assertEquals("Backup saved with 1 report.", vm.state.value.result)

        vm.onEvent(BackupEvent.SourcePicked("file"))
        backups.error = AppError.BackupLocked()
        vm.onEvent(BackupEvent.Restore("wrong"))
        assertEquals(AppError.BackupLocked().userMessage, vm.state.value.error)
        backups.error = null
        vm.onEvent(BackupEvent.SourcePicked("file"))
        vm.onEvent(BackupEvent.Restore("secret123"))
        assertEquals("3 reports restored. 1 report already on this device.", vm.state.value.result)
        assertEquals(listOf("export file secret123", "restore file wrong", "restore file secret123"), backups.calls)
    }

    @Test fun `trend never mixes units`() = runTest {
        listOf("Glucose 5.4 mmol/L", "Glucose 98 mg/dL").forEach { row ->
            drafts.draft.value = ReportDraft(DocumentSourceType.PDF, "x", listOf(page))
            scan(row)
            reviewModel().onEvent(ReviewEvent.Analyze)
        }
        val trend = ObserveTrendUseCase(reports)(1, "glucose_random", "mg/dL").first()
        assertEquals(listOf(98.0), trend.points.map { it.value })
        assertEquals(1, trend.hiddenOtherUnits)
    }
}
