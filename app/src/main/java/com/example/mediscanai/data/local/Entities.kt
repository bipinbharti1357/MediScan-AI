package com.example.mediscanai.data.local

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation
import com.example.mediscanai.domain.model.DocumentSourceType
import com.example.mediscanai.domain.model.ParameterNote
import com.example.mediscanai.domain.model.ParameterStatus
import com.example.mediscanai.domain.model.ReportType
import com.example.mediscanai.domain.model.ValueQualifier
import java.time.Instant
import java.time.LocalDate

/** Added in schema version 4. */
@Entity(tableName = "people")
data class PersonEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
)

@Entity(tableName = "medical_reports", indices = [Index("reportDate"), Index("personId")])
data class MedicalReportEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val type: ReportType,
    val reportDate: LocalDate,
    val createdAt: Instant,
    val source: DocumentSourceType,
    val pageCount: Int,
    /** Added in schema version 2. */
    @ColumnInfo(defaultValue = "") val notes: String = "",
    /**
     * Added in schema version 4. Not a foreign key, because SQLite can't add a required one without rebuilding
     * the table: the repositories check in a transaction that the person exists.
     */
    @ColumnInfo(defaultValue = "1") val personId: Long,
)

@Entity(
    tableName = "medical_parameters",
    foreignKeys = [
        ForeignKey(MedicalReportEntity::class, ["id"], ["reportId"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("reportId"), Index("parameterKey")],
)
data class MedicalParameterEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val reportId: Long,
    val position: Int,
    val parameterKey: String?,
    val name: String,
    val value: Double,
    val qualifier: ValueQualifier,
    val unit: String,
    val rangeLow: Double?,
    val rangeHigh: Double?,
    val rangeLowInclusive: Boolean,
    val rangeHighInclusive: Boolean,
    val labFlag: ParameterStatus?,
    val status: ParameterStatus,
    /** Added in schema version 3. When set, [value] is 0 and must be ignored. */
    val textValue: String? = null,
    /** Added in schema version 3. */
    val expectedText: String? = null,
)

@Entity(
    tableName = "report_analyses",
    foreignKeys = [
        ForeignKey(MedicalReportEntity::class, ["id"], ["reportId"], onDelete = ForeignKey.CASCADE),
    ],
)
data class ReportAnalysisEntity(
    @PrimaryKey val reportId: Long,
    val overview: String,
    val abnormalNotes: List<ParameterNote>,
    val observations: List<String>,
    val doctorQuestions: List<String>,
    val generatedAt: Instant,
    val engine: String,
)

data class ReportWithDetails(
    @Embedded val report: MedicalReportEntity,
    @Relation(parentColumn = "id", entityColumn = "reportId") val parameters: List<MedicalParameterEntity>,
    @Relation(parentColumn = "id", entityColumn = "reportId") val analysis: ReportAnalysisEntity?,
)

data class ReportSummaryRow(
    val id: Long,
    val title: String,
    val type: ReportType,
    val reportDate: LocalDate,
    val parameterCount: Int,
    val abnormalCount: Int,
)

/** Recognises the same saved report on another device. */
data class ReportIdentity(val createdAt: Instant, val title: String, val reportDate: LocalDate)

val MedicalReportEntity.identity get() = ReportIdentity(createdAt, title, reportDate)

data class StatusCountRow(val status: ParameterStatus, val count: Int)
data class TypeCountRow(val type: ReportType, val count: Int)

data class TrendRow(
    @Embedded val parameter: MedicalParameterEntity,
    val reportDate: LocalDate,
)
