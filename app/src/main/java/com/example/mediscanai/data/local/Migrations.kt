package com.example.mediscanai.data.local

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Every schema change needs a migration here plus a test in MigrationTest. Destructive fallback is
 * intentionally not enabled: losing someone's health records on update is not acceptable.
 */
object Migrations {
    /** Adds personal notes to reports. */
    val MIGRATION_1_2 = object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE medical_reports ADD COLUMN notes TEXT NOT NULL DEFAULT ''")
        }
    }

    /** Adds results that aren't numbers, such as "Negative". */
    val MIGRATION_2_3 = object : Migration(2, 3) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE medical_parameters ADD COLUMN textValue TEXT")
            db.execSQL("ALTER TABLE medical_parameters ADD COLUMN expectedText TEXT")
        }
    }

    /** Adds people. Existing reports go to a first person called "Me", who can be renamed. */
    val MIGRATION_3_4 = object : Migration(3, 4) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("CREATE TABLE people (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, name TEXT NOT NULL)")
            db.execSQL(MediScanDatabase.ADD_FIRST_PERSON)
            db.execSQL("ALTER TABLE medical_reports ADD COLUMN personId INTEGER NOT NULL DEFAULT 1")
            db.execSQL("CREATE INDEX index_medical_reports_personId ON medical_reports (personId)")
        }
    }

    val ALL = arrayOf(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
}
