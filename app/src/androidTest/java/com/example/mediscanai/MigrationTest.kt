package com.example.mediscanai

import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.mediscanai.data.local.MediScanDatabase
import com.example.mediscanai.data.local.Migrations
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MigrationTest {
    @get:Rule
    val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), MediScanDatabase::class.java)

    @Test
    fun migrate1To2_keepsReports() {
        helper.createDatabase(NAME, 1).use {
            it.execSQL(
                "INSERT INTO medical_reports (id, title, type, reportDate, createdAt, source, pageCount) " +
                    "VALUES (1, 'April labs', 'LIPID', 20000, 0, 'PDF', 1)",
            )
        }
        helper.runMigrationsAndValidate(NAME, 2, true, *Migrations.ALL).use { db ->
            db.query("SELECT title, notes FROM medical_reports").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals("April labs", c.getString(0))
                assertEquals("", c.getString(1))
            }
        }
    }

    @Test
    fun migrate2To3_keepsResults() {
        helper.createDatabase(NAME, 2).use {
            it.execSQL(
                "INSERT INTO medical_reports (id, title, type, reportDate, createdAt, source, pageCount, notes) " +
                    "VALUES (1, 'April labs', 'LIPID', 20000, 0, 'PDF', 1, 'note')",
            )
            it.execSQL(
                "INSERT INTO medical_parameters (id, reportId, position, parameterKey, name, value, qualifier, unit, rangeLow, rangeHigh, " +
                    "rangeLowInclusive, rangeHighInclusive, labFlag, status) " +
                    "VALUES (1, 1, 0, 'ldl', 'LDL Cholesterol', 160, 'EXACT', 'mg/dL', NULL, 100, 1, 0, NULL, 'HIGH')",
            )
        }
        helper.runMigrationsAndValidate(NAME, 3, true, *Migrations.ALL).use { db ->
            db.query("SELECT value, status, textValue, expectedText FROM medical_parameters").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals(160.0, c.getDouble(0), 0.0)
                assertEquals("HIGH", c.getString(1))
                assertTrue(c.isNull(2) && c.isNull(3))
            }
        }
    }

    @Test
    fun migrate3To4_givesReportsToFirstPerson() {
        helper.createDatabase(NAME, 3).use {
            it.execSQL(
                "INSERT INTO medical_reports (id, title, type, reportDate, createdAt, source, pageCount, notes) " +
                    "VALUES (7, 'April labs', 'LIPID', 20000, 0, 'PDF', 1, 'note')",
            )
        }
        helper.runMigrationsAndValidate(NAME, 4, true, *Migrations.ALL).use { db ->
            db.query("SELECT r.title, r.notes, p.name FROM medical_reports r JOIN people p ON p.id = r.personId").use { c ->
                assertEquals(1, c.count)
                assertTrue(c.moveToFirst())
                assertEquals(listOf("April labs", "note", "Me"), List(3, c::getString))
            }
        }
    }

    private companion object { const val NAME = "migration-test.db" }
}
