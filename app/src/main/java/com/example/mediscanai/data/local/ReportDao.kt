package com.example.mediscanai.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import com.example.mediscanai.domain.model.ReportType
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow

@Dao
interface ReportDao {

    /** [query] must already be escaped for LIKE with a backslash. */
    @Query(
        """
        SELECT r.id, r.title, r.type, r.reportDate, COUNT(p.id) AS parameterCount,
               COALESCE(SUM(p.status IN ('HIGH', 'LOW', 'ABNORMAL')), 0) AS abnormalCount
        FROM medical_reports r LEFT JOIN medical_parameters p ON p.reportId = r.id
        WHERE (:query = '' OR r.title LIKE '%' || :query || '%' ESCAPE '\')
          AND (:from IS NULL OR r.reportDate >= :from)
          AND (:to IS NULL OR r.reportDate <= :to)
          AND (:type IS NULL OR r.type = :type)
        GROUP BY r.id ORDER BY r.reportDate DESC, r.id DESC LIMIT :limit
        """,
    )
    fun observeSummaries(
        query: String, from: LocalDate?, to: LocalDate?, type: ReportType?, limit: Int,
    ): Flow<List<ReportSummaryRow>>

    @Transaction
    @Query("SELECT * FROM medical_reports WHERE id = :id")
    fun observeReport(id: Long): Flow<ReportWithDetails?>

    @Query("SELECT type, COUNT(*) AS count FROM medical_reports GROUP BY type")
    fun observeTypeCounts(): Flow<List<TypeCountRow>>

    @Insert
    suspend fun insertReport(report: MedicalReportEntity): Long

    @Query("UPDATE medical_reports SET notes = :notes WHERE id = :id")
    suspend fun updateNotes(id: Long, notes: String)

    @Query("DELETE FROM medical_reports WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM medical_reports")
    suspend fun deleteAll()
}

@Dao
interface ParameterDao {
    @Query("SELECT status, COUNT(*) AS count FROM medical_parameters GROUP BY status")
    fun observeStatusCounts(): Flow<List<StatusCountRow>>

    @Query(
        """
        SELECT p.*, r.reportDate FROM medical_parameters p JOIN medical_reports r ON r.id = p.reportId
        WHERE p.parameterKey = :key ORDER BY r.reportDate, r.id
        """,
    )
    fun observeTrend(key: String): Flow<List<TrendRow>>

    @Insert
    suspend fun insertAll(parameters: List<MedicalParameterEntity>)
}

@Dao
interface AnalysisDao {
    @Insert
    suspend fun insert(analysis: ReportAnalysisEntity)
}
