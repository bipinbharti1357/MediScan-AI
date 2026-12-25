package com.example.mediscanai.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters

@Database(
    entities = [MedicalReportEntity::class, MedicalParameterEntity::class, ReportAnalysisEntity::class],
    version = 3,
    exportSchema = true,
)
@TypeConverters(Converters::class)
abstract class MediScanDatabase : RoomDatabase() {
    abstract fun reportDao(): ReportDao
    abstract fun parameterDao(): ParameterDao
    abstract fun analysisDao(): AnalysisDao

    companion object {
        const val NAME = "mediscan.db"
    }
}
