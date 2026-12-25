package com.example.mediscanai.domain.repository

import com.example.mediscanai.domain.analysis.TypePrediction
import com.example.mediscanai.domain.model.AppSettings
import com.example.mediscanai.domain.model.DashboardStats
import com.example.mediscanai.domain.model.DocumentSourceType
import com.example.mediscanai.domain.model.DraftPage
import com.example.mediscanai.domain.model.ExtractionResult
import com.example.mediscanai.domain.model.MedicalReport
import com.example.mediscanai.domain.model.OcrPage
import com.example.mediscanai.domain.model.Person
import com.example.mediscanai.domain.model.ReportDraft
import com.example.mediscanai.domain.model.ReportFilter
import com.example.mediscanai.domain.model.ReportSummaryItem
import com.example.mediscanai.domain.model.RestoreSummary
import com.example.mediscanai.domain.model.TrendPoint
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/** Saved reports. All suspend functions throw [com.example.mediscanai.core.AppError]. */
interface ReportRepository {
    fun observeReports(personId: Long, filter: ReportFilter): Flow<List<ReportSummaryItem>>
    fun observeRecent(personId: Long, limit: Int): Flow<List<ReportSummaryItem>>
    fun observeReport(id: Long): Flow<MedicalReport?>
    fun observeStats(personId: Long): Flow<DashboardStats>
    fun observeTrend(personId: Long, parameterKey: String): Flow<List<TrendPoint>>
    suspend fun save(report: MedicalReport, pages: List<DraftPage>): Long
    suspend fun updateNotes(id: Long, notes: String)
    suspend fun moveToPerson(id: Long, personId: Long)
    suspend fun delete(id: Long)
    suspend fun deleteAll()
    /** Decrypts one stored page image into memory. */
    suspend fun loadPage(reportId: Long, index: Int): ByteArray?
}

/** The people reports belong to. There is always at least one. All suspend functions throw [com.example.mediscanai.core.AppError]. */
interface PeopleRepository {
    /** In the order they were added. */
    fun observePeople(): Flow<List<Person>>
    suspend fun add(name: String): Long
    suspend fun rename(id: Long, name: String)
    /** Refuses to remove the last person, or one who still has reports. */
    suspend fun delete(id: Long)
}

/** Password-protected backup files. Targets and sources are document URIs chosen by the user. */
interface BackupRepository {
    /** @return number of reports in the backup */
    suspend fun export(target: String, password: String): Int
    /** Adds what is missing and never removes or changes saved reports. Either everything is added or nothing. */
    suspend fun restore(source: String, password: String): RestoreSummary
}

/** The report currently being scanned. Files are temporary until the report is saved. */
interface DraftRepository {
    val draft: StateFlow<ReportDraft?>
    /** Validates and imports documents, replacing the current draft. */
    suspend fun import(uris: List<String>, source: DocumentSourceType)
    /** Adds a photo taken with the in-app camera. Starts a new camera draft if there is none. */
    suspend fun addCapture(filePath: String)
    fun newCapturePath(): String
    fun rotatePage(pageId: String)
    suspend fun removePage(pageId: String)
    fun setExtraction(result: ExtractionResult)
    suspend fun clear()
}

interface TextRecognitionRepository {
    suspend fun recognise(page: DraftPage, enhance: Boolean): OcrPage
}

interface ReportClassifier {
    /** Returns null when the model is unavailable; callers must work without it. */
    suspend fun classify(text: String): TypePrediction?
}

interface SettingsRepository {
    val settings: Flow<AppSettings>
    suspend fun update(transform: (AppSettings) -> AppSettings)
}
