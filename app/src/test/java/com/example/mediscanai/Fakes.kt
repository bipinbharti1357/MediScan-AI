package com.example.mediscanai

import com.example.mediscanai.domain.analysis.TypePrediction
import com.example.mediscanai.domain.model.AppSettings
import com.example.mediscanai.domain.model.DashboardStats
import com.example.mediscanai.domain.model.DocumentSourceType
import com.example.mediscanai.domain.model.DraftPage
import com.example.mediscanai.domain.model.ExtractionResult
import com.example.mediscanai.domain.model.MedicalReport
import com.example.mediscanai.domain.model.OcrLine
import com.example.mediscanai.domain.model.OcrPage
import com.example.mediscanai.domain.model.Person
import com.example.mediscanai.domain.model.ReportDraft
import com.example.mediscanai.domain.model.ReportFilter
import com.example.mediscanai.domain.model.ReportSummaryItem
import com.example.mediscanai.domain.model.RestoreSummary
import com.example.mediscanai.domain.model.TrendPoint
import com.example.mediscanai.domain.repository.BackupRepository
import com.example.mediscanai.domain.repository.DraftRepository
import com.example.mediscanai.domain.repository.PeopleRepository
import com.example.mediscanai.domain.repository.ReportClassifier
import com.example.mediscanai.domain.repository.ReportRepository
import com.example.mediscanai.domain.repository.SettingsRepository
import com.example.mediscanai.domain.repository.TextRecognitionRepository
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.rules.TestWatcher
import org.junit.runner.Description

@OptIn(ExperimentalCoroutinesApi::class)
class MainDispatcherRule : TestWatcher() {
    val dispatcher = UnconfinedTestDispatcher()
    override fun starting(description: Description) = Dispatchers.setMain(dispatcher)
    override fun finished(description: Description) = Dispatchers.resetMain()
}

val testClock: Clock = Clock.fixed(Instant.parse("2026-06-01T10:00:00Z"), ZoneOffset.UTC)

fun rowsPage(vararg rows: String) =
    OcrPage(rows.mapIndexed { i, r -> OcrLine(r, 0f, i * 40f, 800f, i * 40f + 24f) })

class FakeDraftRepository(initial: ReportDraft? = null) : DraftRepository {
    override val draft = MutableStateFlow(initial)
    var importError: Throwable? = null
    var importGate: CompletableDeferred<Unit>? = null
    var imports = 0

    override suspend fun import(uris: List<String>, source: DocumentSourceType) {
        imports++
        importGate?.await()
        importError?.let { throw it }
        draft.value = ReportDraft(source, "Lab report", uris.map { DraftPage(it, it) })
    }
    override suspend fun addCapture(filePath: String) = Unit
    override fun newCapturePath() = "capture.jpg"
    override fun rotatePage(pageId: String) = Unit
    override suspend fun removePage(pageId: String) = draft.update { d -> d?.copy(pages = d.pages.filterNot { it.id == pageId }) }
    override fun setExtraction(result: ExtractionResult) = draft.update { it?.copy(extraction = result) }
    override suspend fun clear() { draft.value = null }
}

class FakeReportRepository : ReportRepository {
    val reports = MutableStateFlow<List<MedicalReport>>(emptyList())
    var savedPages: List<DraftPage> = emptyList()
    var saveError: Throwable? = null
    var lastFilter: ReportFilter? = null

    override fun observeReports(personId: Long, filter: ReportFilter): Flow<List<ReportSummaryItem>> {
        lastFilter = filter
        return reports.map { all -> all.filter { it.personId == personId && filter.query in it.title && (filter.type == null || it.type == filter.type) }.map(::summary) }
    }
    override fun observeRecent(personId: Long, limit: Int) =
        reports.map { all -> all.filter { it.personId == personId }.take(limit).map(::summary) }
    override fun observeReport(id: Long) = reports.map { all -> all.find { it.id == id } }
    override fun observeStats(personId: Long) =
        reports.map { all -> DashboardStats(reportCount = all.count { it.personId == personId }) }
    override fun observeTrend(personId: Long, parameterKey: String): Flow<List<TrendPoint>> = reports.map { all ->
        all.filter { it.personId == personId }.flatMap { r -> r.parameters.filter { it.key == parameterKey }.map { TrendPoint(r.id, r.reportDate, it.value, it.unit, it.range, it.status, it.textValue, it.expectedText) } }
    }
    override suspend fun save(report: MedicalReport, pages: List<DraftPage>): Long {
        saveError?.let { throw it }
        val id = reports.value.size + 1L
        reports.update { it + report.copy(id = id) }
        savedPages = pages
        return id
    }
    override suspend fun updateNotes(id: Long, notes: String) = Unit
    override suspend fun moveToPerson(id: Long, personId: Long) =
        reports.update { all -> all.map { if (it.id == id) it.copy(personId = personId) else it } }
    override suspend fun delete(id: Long) = reports.update { all -> all.filterNot { it.id == id } }
    override suspend fun deleteAll() { reports.value = emptyList() }
    override suspend fun loadPage(reportId: Long, index: Int): ByteArray? = null

    private fun summary(r: MedicalReport) =
        ReportSummaryItem(r.id, r.title, r.type, r.reportDate, r.parameters.size, r.parameters.count { it.status.isAbnormal })
}

class FakePeopleRepository(vararg names: String = arrayOf("Me")) : PeopleRepository {
    val people = MutableStateFlow(names.mapIndexed { i, name -> Person(i + 1L, name) })
    var error: Throwable? = null

    override fun observePeople() = people
    override suspend fun add(name: String): Long {
        error?.let { throw it }
        val id = people.value.maxOf { it.id } + 1
        people.update { it + Person(id, name) }
        return id
    }
    override suspend fun rename(id: Long, name: String) =
        people.update { all -> all.map { if (it.id == id) it.copy(name = name) else it } }
    override suspend fun delete(id: Long) {
        error?.let { throw it }
        people.update { all -> all.filterNot { it.id == id } }
    }
}

class FakeBackupRepository : BackupRepository {
    val calls = mutableListOf<String>()
    var error: Throwable? = null

    override suspend fun export(target: String, password: String): Int {
        calls += "export $target $password"
        error?.let { throw it }
        return 1
    }
    override suspend fun restore(source: String, password: String): RestoreSummary {
        calls += "restore $source $password"
        error?.let { throw it }
        return RestoreSummary(added = 3, alreadyHere = 1)
    }
}

class FakeSettingsRepository(initial: AppSettings = AppSettings()) : SettingsRepository {
    override val settings = MutableStateFlow(initial)
    override suspend fun update(transform: (AppSettings) -> AppSettings) = settings.update(transform)
}

class FakeOcr(var pages: Map<String, OcrPage> = emptyMap(), var error: Throwable? = null) : TextRecognitionRepository {
    override suspend fun recognise(page: DraftPage, enhance: Boolean): OcrPage {
        error?.let { throw it }
        return pages[page.id] ?: OcrPage(emptyList())
    }
}

class FakeClassifier(var prediction: TypePrediction? = null) : ReportClassifier {
    override suspend fun classify(text: String) = prediction
}
