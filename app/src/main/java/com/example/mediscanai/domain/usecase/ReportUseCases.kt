package com.example.mediscanai.domain.usecase

import com.example.mediscanai.domain.model.DashboardStats
import com.example.mediscanai.domain.model.MedicalReport
import com.example.mediscanai.domain.model.ReportFilter
import com.example.mediscanai.domain.model.ReportSummaryItem
import com.example.mediscanai.domain.model.TrendPoint
import com.example.mediscanai.domain.repository.DraftRepository
import com.example.mediscanai.domain.repository.ReportRepository
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map

data class Dashboard(val stats: DashboardStats, val recent: List<ReportSummaryItem>)

/** Dashboard of the active person. */
class ObserveDashboardUseCase @Inject constructor(
    private val reports: ReportRepository,
    private val people: ObservePeopleUseCase,
) {
    @OptIn(ExperimentalCoroutinesApi::class)
    operator fun invoke(): Flow<Dashboard> = people.activeId().flatMapLatest { id ->
        combine(reports.observeStats(id), reports.observeRecent(id, RECENT_LIMIT), ::Dashboard)
    }

    private companion object { const val RECENT_LIMIT = 5 }
}

/** Searches the reports of the active person. */
class SearchReportsUseCase @Inject constructor(
    private val reports: ReportRepository,
    private val people: ObservePeopleUseCase,
) {
    @OptIn(ExperimentalCoroutinesApi::class)
    operator fun invoke(filter: ReportFilter): Flow<List<ReportSummaryItem>> =
        people.activeId().flatMapLatest { reports.observeReports(it, filter) }
}

class ObserveReportUseCase @Inject constructor(private val reports: ReportRepository) {
    operator fun invoke(id: Long): Flow<MedicalReport?> = reports.observeReport(id)
}

data class Trend(
    val points: List<TrendPoint>,
    val hiddenOtherUnits: Int,
    /** Results that aren't one number and so can't be drawn in a chart. */
    val textPoints: List<TrendPoint> = emptyList(),
)

/** History of one parameter for one person. Results in other units are left out instead of being converted. */
class ObserveTrendUseCase @Inject constructor(private val reports: ReportRepository) {
    operator fun invoke(personId: Long, parameterKey: String, unit: String): Flow<Trend> =
        reports.observeTrend(personId, parameterKey).map { all ->
            val (text, numbers) = all.sortedWith(compareBy({ it.date }, { it.reportId })).partition { it.textValue != null }
            val same = numbers.filter { it.unit.equals(unit, ignoreCase = true) }
            Trend(same, numbers.size - same.size, text)
        }
}

class DeleteReportUseCase @Inject constructor(private val reports: ReportRepository) {
    suspend operator fun invoke(id: Long) = reports.delete(id)
}

/** Erases every saved report, page image and temporary file. */
class DeleteAllDataUseCase @Inject constructor(
    private val reports: ReportRepository,
    private val drafts: DraftRepository,
) {
    suspend operator fun invoke() {
        drafts.clear()
        reports.deleteAll()
    }
}
