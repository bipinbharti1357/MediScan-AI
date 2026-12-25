package com.example.mediscanai.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [PersonEntity::class, MedicalReportEntity::class, MedicalParameterEntity::class, ReportAnalysisEntity::class],
    version = 4,
    exportSchema = true,
)
@TypeConverters(Converters::class)
abstract class MediScanDatabase : RoomDatabase() {
    abstract fun personDao(): PersonDao
    abstract fun reportDao(): ReportDao
    abstract fun parameterDao(): ParameterDao
    abstract fun analysisDao(): AnalysisDao

    companion object {
        const val NAME = "mediscan.db"

        /** The person every report belonged to before version 4, and the first one in a new database. */
        internal const val FIRST_PERSON = "Me"
        internal const val ADD_FIRST_PERSON = "INSERT INTO people (id, name) VALUES (1, '$FIRST_PERSON')"

        /** Must be added to every builder: the app relies on there being at least one person. */
        val ON_CREATE = object : Callback() {
            override fun onCreate(db: SupportSQLiteDatabase) = db.execSQL(ADD_FIRST_PERSON)
        }
    }
}
