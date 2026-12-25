package com.example.mediscanai.data.repository

import android.database.SQLException
import androidx.room.withTransaction
import com.example.mediscanai.core.AppError
import com.example.mediscanai.core.IoDispatcher
import com.example.mediscanai.data.local.MediScanDatabase
import com.example.mediscanai.data.security.EncryptedPageStore
import com.example.mediscanai.domain.model.DashboardStats
import com.example.mediscanai.domain.model.DraftPage
import com.example.mediscanai.domain.model.MedicalReport
import com.example.mediscanai.domain.model.ParameterStatus
import com.example.mediscanai.domain.model.ReportFilter
import com.example.mediscanai.domain.model.ReportSummaryItem
import com.example.mediscanai.domain.model.TrendPoint
import com.example.mediscanai.domain.repository.ReportRepository
import dagger.Lazy
import java.io.File
import java.io.IOException
import java.security.GeneralSecurityException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

@Singleton
class ReportRepositoryImpl @Inject constructor(
    /** Lazy: creating it unwraps the encryption key, which must not happen on the main thread. */
    private val database: Lazy<MediScanDatabase>,
    private val pageStore: EncryptedPageStore,
    @param:IoDispatcher private val io: CoroutineDispatcher,
) : ReportRepository {

    private fun <T> observe(block: (MediScanDatabase) -> Flow<T>): Flow<T> =
        flow { emitAll(block(database.get())) }.flowOn(io)

    override fun observeReports(filter: ReportFilter): Flow<List<ReportSummaryItem>> = observe { db ->
        val query = filter.query.trim().replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")
        db.reportDao().observeSummaries(query, filter.from, filter.to, filter.type, NO_LIMIT).map { rows -> rows.map { it.toDomain() } }
    }

    override fun observeRecent(limit: Int): Flow<List<ReportSummaryItem>> = observe { db ->
        db.reportDao().observeSummaries("", null, null, null, limit).map { rows -> rows.map { it.toDomain() } }
    }

    override fun observeReport(id: Long): Flow<MedicalReport?> =
        observe { db -> db.reportDao().observeReport(id).map { it?.toDomain() } }

    override fun observeStats(): Flow<DashboardStats> = observe { db ->
        combine(db.reportDao().observeTypeCounts(), db.parameterDao().observeStatusCounts()) { types, statuses ->
            val byStatus = statuses.associate { it.status to it.count }
            DashboardStats(
                reportCount = types.sumOf { it.count },
                normalCount = byStatus[ParameterStatus.NORMAL] ?: 0,
                highCount = byStatus[ParameterStatus.HIGH] ?: 0,
                lowCount = byStatus[ParameterStatus.LOW] ?: 0,
                unknownCount = byStatus[ParameterStatus.UNKNOWN] ?: 0,
                unexpectedCount = byStatus[ParameterStatus.ABNORMAL] ?: 0,
                reportsByType = types.associate { it.type to it.count },
            )
        }
    }

    override fun observeTrend(parameterKey: String): Flow<List<TrendPoint>> =
        observe { db -> db.parameterDao().observeTrend(parameterKey).map { rows -> rows.map { it.toDomain() } } }

    override suspend fun save(report: MedicalReport, pages: List<DraftPage>): Long = storage {
        val db = database.get()
        val id = db.withTransaction {
            val id = db.reportDao().insertReport(report.toEntity())
            db.parameterDao().insertAll(report.parameters.mapIndexed { i, p -> p.toEntity(id, i) })
            report.analysis?.let { db.analysisDao().insert(it.toEntity(id)) }
            id
        }
        try {
            pages.forEachIndexed { i, page -> pageStore.write(id, i, uprightJpeg(File(page.path), page.rotationDegrees)) }
        } catch (e: Throwable) {
            withContext(NonCancellable) { // Never keep a half-saved report.
                db.reportDao().delete(id)
                pageStore.delete(id)
            }
            throw e
        }
        id
    }

    override suspend fun updateNotes(id: Long, notes: String) =
        storage { database.get().reportDao().updateNotes(id, notes) }

    override suspend fun delete(id: Long) = storage {
        database.get().reportDao().delete(id)
        pageStore.delete(id)
    }

    override suspend fun deleteAll() = storage {
        database.get().reportDao().deleteAll()
        pageStore.deleteAll()
    }

    override suspend fun loadPage(reportId: Long, index: Int): ByteArray? = storage { pageStore.read(reportId, index) }

    private suspend fun <T> storage(block: suspend () -> T): T = withContext(io) {
        try {
            block()
        } catch (e: SQLException) {
            throw AppError.Storage(e)
        } catch (e: IOException) {
            throw AppError.Storage(e)
        } catch (e: GeneralSecurityException) {
            throw AppError.Storage(e)
        }
    }

    private companion object { const val NO_LIMIT = -1 }
}
