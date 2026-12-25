package com.example.mediscanai

import android.content.Context
import android.content.ContextWrapper
import androidx.core.net.toUri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.mediscanai.core.AppError
import com.example.mediscanai.core.resultOf
import com.example.mediscanai.data.backup.BackupRepositoryImpl
import com.example.mediscanai.data.local.MediScanDatabase
import com.example.mediscanai.data.repository.PeopleRepositoryImpl
import com.example.mediscanai.data.repository.ReportRepositoryImpl
import com.example.mediscanai.data.security.EncryptedPageStore
import com.example.mediscanai.data.security.KeyVault
import com.example.mediscanai.domain.analysis.OnDeviceSummaryGenerator
import com.example.mediscanai.domain.model.DocumentSourceType
import com.example.mediscanai.domain.model.DraftPage
import com.example.mediscanai.domain.model.MedicalParameter
import com.example.mediscanai.domain.model.MedicalReport
import com.example.mediscanai.domain.model.ParameterStatus
import com.example.mediscanai.domain.model.ReferenceRange
import com.example.mediscanai.domain.model.ReportFilter
import com.example.mediscanai.domain.model.ReportType
import com.example.mediscanai.domain.model.RestoreSummary
import java.io.File
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import kotlin.random.Random
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BackupRestoreTest {
    private val app: Context = ApplicationProvider.getApplicationContext()
    private val root = File(app.cacheDir, "backup-test").apply { mkdirs() }

    /** Page images go to a separate folder, so that an installed app's own reports are never touched. */
    private val context: Context = object : ContextWrapper(app) {
        override fun getFilesDir() = root
    }
    private val db = Room.inMemoryDatabaseBuilder(context, MediScanDatabase::class.java).addCallback(MediScanDatabase.ON_CREATE).build()
    private val pages = EncryptedPageStore(context, KeyVault(app))
    private val reports = ReportRepositoryImpl({ db }, pages, Dispatchers.IO)
    private val people = PeopleRepositoryImpl({ db }, Dispatchers.IO)
    private val backups = BackupRepositoryImpl(context, { db }, pages, Dispatchers.IO)
    private val file = File(root, "test.mediscan")
    private val password = "correct horse"

    @After fun cleanUp() {
        db.close()
        root.deleteRecursively()
    }

    private suspend fun save(person: Long, title: String, page: ByteArray?): Long {
        val parameters = listOf(
            MedicalParameter(key = "ldl", name = "LDL Cholesterol", value = 160.0, unit = "mg/dL",
                range = ReferenceRange(high = 100.0, highInclusive = false), status = ParameterStatus.HIGH),
            MedicalParameter(key = null, name = "Odd test", value = 0.0, unit = "", range = null,
                status = ParameterStatus.UNKNOWN, textValue = "Negative"),
        )
        val drafts = listOfNotNull(page).map { bytes ->
            DraftPage("p", File(root, "backup-page.jpg").apply { writeBytes(bytes) }.path)
        }
        return reports.save(
            MedicalReport(
                personId = person, title = title, type = ReportType.LIPID, reportDate = LocalDate.of(2026, 4, 12),
                createdAt = Instant.ofEpochMilli(1_780_000_000_123), source = DocumentSourceType.PDF, pageCount = drafts.size,
                notes = "ask about diet", parameters = parameters,
                analysis = OnDeviceSummaryGenerator(Clock.systemUTC()).generate(ReportType.LIPID, parameters),
            ),
            drafts,
        )
    }

    private suspend fun titles(person: Long) = reports.observeReports(person, ReportFilter()).first().map { it.title }.sorted()
    private suspend fun names() = people.observePeople().first().map { it.name }
    private fun MedicalReport.withoutIds() = copy(id = 0, personId = 0, parameters = parameters.map { it.copy(id = 0) })

    // Making a key from a password is slow on purpose, and very slow on an emulator.
    @Test
    fun backupBringsEverythingBackAndNeverDuplicates() = runTest(timeout = 5.minutes) {
        val uri = file.toUri().toString()
        assertTrue(resultOf { backups.export(uri, password) }.exceptionOrNull() is AppError.NothingToBackUp)

        people.rename(1, "Dad")
        val mom = people.add("Mom")
        val page = Random(1).nextBytes(300_000) // Spans several encrypted chunks.
        val dadReport = reports.observeReport(save(1, "Zebra", page)).first()!!
        save(mom, "Quokka", null)
        assertEquals(2, backups.export(uri, password))
        assertFalse(file.readBytes().toString(Charsets.ISO_8859_1).let { "Zebra" in it || "Quokka" in it })

        // Like a new phone: no reports, and only the first person.
        reports.deleteAll()
        people.delete(mom)
        people.rename(1, "Me")
        assertTrue(resultOf { backups.restore(uri, "wrong horse") }.exceptionOrNull() is AppError.BackupLocked)
        val whole = file.readBytes()
        file.writeBytes(whole.copyOf(whole.size - 10)) // Fails only after reports and pages were added.
        assertTrue(resultOf { backups.restore(uri, password) }.exceptionOrNull() is AppError.BackupDamaged)
        assertEquals(listOf("Me"), names())
        assertEquals(0, reports.observeStats(1).first().reportCount)
        assertEquals(0, File(context.filesDir, "reports").listFiles().orEmpty().size)

        file.writeBytes(whole)
        assertEquals(RestoreSummary(added = 2, alreadyHere = 0), backups.restore(uri, password))
        assertEquals(listOf("Dad", "Mom"), names())
        val dad = people.observePeople().first().first { it.name == "Dad" }.id
        assertEquals(listOf("Zebra"), titles(dad))
        val restored = reports.observeReport(reports.observeRecent(dad, 1).first().single().id).first()!!
        assertEquals(dadReport.withoutIds(), restored.withoutIds())
        assertArrayEquals(page, reports.loadPage(restored.id, 0))

        assertEquals(RestoreSummary(added = 0, alreadyHere = 2), backups.restore(uri, password))
        assertEquals(listOf("Zebra"), titles(dad))
        reports.deleteAll()
    }
}
