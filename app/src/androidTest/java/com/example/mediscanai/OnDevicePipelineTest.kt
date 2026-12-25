package com.example.mediscanai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import androidx.core.net.toUri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.mediscanai.core.AppError
import com.example.mediscanai.core.resultOf
import com.example.mediscanai.data.document.DocumentDataSource
import com.example.mediscanai.data.local.MediScanDatabase
import com.example.mediscanai.data.ocr.MlKitTextRecognition
import com.example.mediscanai.data.repository.PeopleRepositoryImpl
import com.example.mediscanai.data.repository.ReportRepositoryImpl
import com.example.mediscanai.data.security.EncryptedPageStore
import com.example.mediscanai.data.security.KeyVault
import com.example.mediscanai.domain.analysis.OnDeviceSummaryGenerator
import com.example.mediscanai.domain.analysis.StatusEvaluator
import com.example.mediscanai.domain.model.DocumentSourceType
import com.example.mediscanai.domain.model.DraftPage
import com.example.mediscanai.domain.model.MedicalParameter
import com.example.mediscanai.domain.model.MedicalReport
import com.example.mediscanai.domain.model.ParameterStatus
import com.example.mediscanai.domain.model.ReferenceRange
import com.example.mediscanai.domain.model.ReportFilter
import com.example.mediscanai.domain.model.ReportType
import com.example.mediscanai.domain.parsing.LabRowParser
import com.example.mediscanai.domain.parsing.RowAssembler
import com.example.mediscanai.ml.ImagePreprocessor
import com.example.mediscanai.ml.LiteRtReportClassifier
import com.example.mediscanai.ml.ModelManager
import java.io.File
import java.time.Clock
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Exercises the real PDF renderer, ML Kit, LiteRT, Keystore and SQLCipher. */
@RunWith(AndroidJUnit4::class)
class OnDevicePipelineTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val documents = DocumentDataSource(context)
    private val ocr = MlKitTextRecognition(ImagePreprocessor(), Dispatchers.Default)

    private val table = listOf(
        listOf("Hemoglobin", "11.2", "g/dL", "13.0 - 17.0"),
        listOf("Total WBC Count", "7,500", "/cumm", "4,000 - 11,000"),
        listOf("Platelet Count", "250", "10^3/uL", "150 - 450"),
        listOf("Serum Creatinine", "0.9", "mg/dL", "0.7 - 1.3"),
        listOf("LDL Cholesterol", "160", "mg/dL", "< 100"),
        listOf("SGPT (ALT)", "80", "U/L", "Up to 40"),
        listOf("HbA1c", "7.8", "%", "4.0 - 5.6"),
        listOf("TSH", "2.31", "uIU/mL", "0.40 - 4.00"),
        listOf("Sodium (Na+)", "140", "mmol/L", "136 - 145"),
        listOf("Potassium (K+)", "4.2", "mmol/L", "3.5 - 5.1"),
        listOf("Vitamin B12", "310", "pg/mL", "211 - 911"),
        listOf("25-Hydroxy Vitamin D", "18.4", "ng/mL", "30 - 100"),
    )

    private fun samplePdf(pages: Int = 1): File {
        val doc = PdfDocument()
        repeat(pages) { n ->
            val page = doc.startPage(PdfDocument.PageInfo.Builder(595, 842, n + 1).create())
            val paint = Paint().apply { textSize = 12f }
            page.canvas.drawText("City Diagnostics - sample report", 40f, 50f, paint)
            table.forEachIndexed { i, row ->
                listOf(40f, 230f, 320f, 420f).forEachIndexed { c, x -> page.canvas.drawText(row[c], x, 120f + i * 28, paint) }
            }
            doc.finishPage(page)
        }
        return File(context.cacheDir, "sample.pdf").also { f -> f.outputStream().use(doc::writeTo); doc.close() }
    }

    @Test
    fun pdfTableIsReadCorrectly() = runTest {
        val page = documents.import(samplePdf().toUri(), 20).single()
        for (enhance in listOf(true, false)) {
            val parameters = LabRowParser(StatusEvaluator()).parse(RowAssembler().assemble(ocr.recognise(page, enhance)))
            assertEquals(
                listOf("hemoglobin" to 11.2, "wbc" to 7500.0, "platelets" to 250.0, "creatinine" to 0.9, "ldl" to 160.0,
                    "alt" to 80.0, "hba1c" to 7.8, "tsh" to 2.31,
                    "sodium" to 140.0, "potassium" to 4.2, "vitamin_b12" to 310.0, "vitamin_d" to 18.4),
                parameters.map { it.key to it.value },
            )
            assertEquals(
                listOf("g/dL", "/µL", "10^3/µL", "mg/dL", "mg/dL", "U/L", "%", "µIU/mL", "mmol/L", "mmol/L", "pg/mL", "ng/mL"),
                parameters.map { it.unit },
            )
            assertEquals(ReferenceRange(13.0, 17.0), parameters[0].range)
            assertEquals(100.0, parameters[4].range?.high)
            assertEquals(40.0, parameters[5].range?.high)
        }
    }

    @Test
    fun rotatedPageIsReadAfterRotation() = runTest {
        val page = documents.import(samplePdf().toUri(), 20).single()
        val upright = android.graphics.BitmapFactory.decodeFile(page.path)
        val sideways = ImagePreprocessor().rotate(upright, 270)
        val file = documents.newFile().also { f -> f.outputStream().use { sideways.compress(Bitmap.CompressFormat.JPEG, 90, it) } }
        val rows = RowAssembler().assemble(ocr.recognise(DraftPage("r", file.path, 90), true))
        assertEquals(table.size, LabRowParser(StatusEvaluator()).parse(rows).size)
    }

    @Test
    fun invalidDocumentsAreRejected() = runTest {
        suspend fun expect(file: File, max: Int, check: (Throwable) -> Boolean) {
            try {
                documents.import(file.toUri(), max)
                fail("Expected ${file.name} to be rejected")
            } catch (e: AppError) {
                assertTrue("$e", check(e))
            }
        }
        fun file(name: String, bytes: ByteArray) = File(context.cacheDir, name).apply { writeBytes(bytes) }
        expect(file("a.pdf", "PK not a pdf at all".toByteArray()), 20) { it is AppError.UnsupportedFormat }
        expect(file("b.pdf", "%PDF-1.4 but broken".toByteArray()), 20) { it is AppError.CorruptDocument }
        expect(file("c.pdf", ByteArray(0)), 20) { it is AppError.EmptyDocument }
        expect(file("d.pdf", ByteArray(21 * 1024 * 1024)), 20) { it is AppError.FileTooLarge }
        expect(samplePdf(3), 2) { it is AppError.TooManyPages }
    }

    @Test
    fun blankPageHasNoText() = runTest {
        val blank = Bitmap.createBitmap(800, 1000, Bitmap.Config.ARGB_8888).also { Canvas(it).drawColor(Color.WHITE) }
        val file = documents.newFile().also { f -> f.outputStream().use { blank.compress(Bitmap.CompressFormat.JPEG, 90, it) } }
        assertTrue(ocr.recognise(DraftPage("b", file.path), true).lines.isEmpty())
    }

    @Test
    fun classifierRunsOnDevice() = runTest {
        // LiteRT ships no 32-bit x86 library; the app then works without a suggestion.
        assumeTrue(android.os.Build.SUPPORTED_ABIS.first() != "x86")
        val classifier = LiteRtReportClassifier(ModelManager(context), Dispatchers.Default)
        assertEquals(ReportType.THYROID, classifier.classify("Thyroid profile TSH 2.1 Total T3 1.1 Total T4 7.6")?.type)
        val other = classifier.classify("Invoice amount due, payment to bank account")
        assertTrue(other != null)
        assertNull(other!!.type)
    }

    @Test
    fun reportsAreStoredEncryptedAndCanBeSearchedAndDeleted() = runTest {
        val name = "encrypted-test.db"
        context.deleteDatabase(name)
        val vault = KeyVault(context)
        System.loadLibrary("sqlcipher")
        fun open() = Room.databaseBuilder(context, MediScanDatabase::class.java, name)
            .openHelperFactory(SupportOpenHelperFactory(vault.databaseKey())).addCallback(MediScanDatabase.ON_CREATE).build()
        var db = open()
        val repository = ReportRepositoryImpl({ db }, EncryptedPageStore(context, vault), Dispatchers.IO)

        val parameters = listOf(
            MedicalParameter(key = "ldl", name = "LDL Cholesterol", value = 160.0, unit = "mg/dL",
                range = ReferenceRange(high = 100.0, highInclusive = false), status = ParameterStatus.HIGH),
        )
        val pageFile = documents.newFile().apply { writeBytes(ByteArray(5000) { 7 }) }
        val id = repository.save(
            MedicalReport(
                personId = 1, title = "Zebra 100% clinic", type = ReportType.LIPID, reportDate = LocalDate.of(2026, 4, 12),
                createdAt = Clock.systemUTC().instant(), source = DocumentSourceType.PDF, pageCount = 1, parameters = parameters,
                analysis = OnDeviceSummaryGenerator(Clock.systemUTC()).generate(ReportType.LIPID, parameters),
            ),
            listOf(DraftPage("x", pageFile.path)),
        )
        db.close() // Forces everything to be read back from the file with the unwrapped key.
        db = open()

        val saved = repository.observeReport(id).first()!!
        assertEquals(parameters.single().range, saved.parameters.single().range)
        assertEquals(1, saved.analysis!!.abnormalNotes.size)
        assertEquals(1, repository.observeStats(1).first().highCount)

        suspend fun search(q: String, from: LocalDate? = null, type: ReportType? = null) =
            repository.observeReports(1, ReportFilter(q, from, type = type)).first().size
        assertEquals(1, search("zebra"))
        assertEquals(1, search("100%"))
        assertEquals(0, search("1%c"))
        assertEquals(0, search("_ebra"))
        assertEquals(0, search("", LocalDate.of(2026, 5, 1)))
        assertEquals(1, search("", type = ReportType.LIPID))
        assertEquals(0, search("", type = ReportType.THYROID))

        val people = PeopleRepositoryImpl({ db }, Dispatchers.IO)
        suspend fun fails(block: suspend () -> Unit) = resultOf { block() }.exceptionOrNull()
        assertTrue(fails { people.delete(1) } is AppError.PersonHasReports)
        assertTrue(fails { people.add(" me ") } is AppError.NameTaken)
        val mom = people.add("Quokka")
        assertTrue(fails { repository.moveToPerson(id, 99) } is AppError.PersonNotFound)
        repository.moveToPerson(id, mom)
        assertEquals(0, repository.observeStats(1).first().parameterCount)
        assertEquals(1, repository.observeStats(mom).first().highCount)
        assertEquals(0, repository.observeTrend(1, "ldl").first().size)
        assertEquals(1, repository.observeTrend(mom, "ldl").first().size)
        assertEquals(0, search("zebra"))
        people.delete(1)
        assertEquals(listOf("Quokka"), people.observePeople().first().map { it.name })
        assertTrue(fails { people.delete(mom) } is AppError.PersonHasReports)

        val raw = context.getDatabasePath(name).readBytes().toString(Charsets.ISO_8859_1)
        assertFalse(raw.startsWith("SQLite format 3"))
        assertFalse(raw.contains("Zebra"))
        assertFalse(raw.contains("Quokka"))
        val encryptedPage = File(context.filesDir, "reports/$id/0.enc")
        assertFalse(encryptedPage.readBytes().contentEquals(pageFile.readBytes()))
        assertTrue(repository.loadPage(id, 0)!!.contentEquals(pageFile.readBytes()))

        repository.delete(id)
        assertNull(repository.observeReport(id).first())
        assertFalse(encryptedPage.exists())
        assertTrue(fails { people.delete(mom) } is AppError.LastPerson)
        db.close()
        context.deleteDatabase(name)
    }
}
