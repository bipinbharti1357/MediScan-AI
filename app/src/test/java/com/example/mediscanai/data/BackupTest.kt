package com.example.mediscanai.data

import com.example.mediscanai.core.AppError
import com.example.mediscanai.data.backup.BackupCodec
import com.example.mediscanai.data.backup.BackupContent
import com.example.mediscanai.data.backup.BackupHeader
import com.example.mediscanai.data.backup.DecryptingStream
import com.example.mediscanai.data.backup.EncryptingStream
import com.example.mediscanai.data.local.MedicalParameterEntity
import com.example.mediscanai.data.local.MedicalReportEntity
import com.example.mediscanai.data.local.PersonEntity
import com.example.mediscanai.data.local.ReportAnalysisEntity
import com.example.mediscanai.data.local.ReportWithDetails
import com.example.mediscanai.domain.model.DocumentSourceType
import com.example.mediscanai.domain.model.ParameterNote
import com.example.mediscanai.domain.model.ParameterStatus
import com.example.mediscanai.domain.model.ReportType
import com.example.mediscanai.domain.model.ValueQualifier
import java.io.ByteArrayOutputStream
import java.time.Instant
import java.time.LocalDate
import kotlin.random.Random
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Test

class BackupTest {
    private val chunk = 64 * 1024
    private val header = 36

    private fun encrypt(plain: ByteArray, password: String = "correct horse"): ByteArray = ByteArrayOutputStream().also { out ->
        EncryptingStream(out, password, BackupHeader.create(100_000)).run { write(plain); finish() }
    }.toByteArray()

    private fun decrypt(data: ByteArray, password: String = "correct horse") = DecryptingStream(data.inputStream(), password).readBytes()

    @Test fun `any size survives encryption`() {
        for (size in listOf(0, 1, chunk - 1, chunk, chunk + 1, 2 * chunk, 3 * chunk + 17)) {
            val plain = Random(size).nextBytes(size)
            assertArrayEquals("size $size", plain, decrypt(encrypt(plain)))
        }
    }

    @Test fun `contents are hidden and need the password`() {
        val data = encrypt("Hemoglobin 11.2".toByteArray())
        assertFalse(String(data, Charsets.ISO_8859_1).contains("Hemoglobin"))
        assertThrows(AppError.BackupLocked::class.java) { decrypt(data, "correct horsf") }
        // One letter, or a letter and a combining accent.
        assertEquals("x", String(decrypt(encrypt("x".toByteArray(), "caf\u00E9 latte"), "cafe\u0301 latte")))
    }

    @Test fun `changed, shortened, extended and reordered files are rejected`() {
        val data = encrypt(Random(1).nextBytes(3 * chunk + 100))
        val stored = chunk + 16
        fun chunkAt(i: Int) = data.copyOfRange(header + i * stored, header + (i + 1) * stored)
        val rejected = mapOf(
            "changed" to data.clone().also { it[header + stored + 5] = (it[header + stored + 5] + 1).toByte() },
            "salt" to data.clone().also { it[20] = (it[20] + 1).toByte() },
            "cut" to data.copyOf(data.size - 1),
            "last chunk missing" to data.copyOf(header + 3 * stored),
            "extended" to data + 0,
            "reordered" to data.copyOf(header) + chunkAt(1) + chunkAt(0) + data.copyOfRange(header + 2 * stored, data.size),
        )
        rejected.forEach { (name, bytes) -> assertThrows(name, AppError::class.java) { decrypt(bytes) } }
    }

    @Test fun `other files are recognised before asking for much work`() {
        assertThrows(AppError.NotABackup::class.java) { decrypt(ByteArray(0)) }
        assertThrows(AppError.NotABackup::class.java) { decrypt("%PDF-1.7".padEnd(100).toByteArray()) }
        val data = encrypt(ByteArray(5))
        assertThrows(AppError.BackupTooNew::class.java) { decrypt(data.clone().also { it[8] = 2 }) }
        assertThrows(AppError.BackupDamaged::class.java) { decrypt(data.clone().also { it[9] = 0x7F }) }
    }

    @Test fun `every field survives a backup`() {
        fun parameter(position: Int) = MedicalParameterEntity(
            reportId = 0, position = position, parameterKey = "ldl", name = "LDL \"bad\"", value = 160.55, qualifier = ValueQualifier.GREATER_THAN,
            unit = "\u00B5g/dL", rangeLow = 0.1, rangeHigh = 100.0, rangeLowInclusive = true, rangeHighInclusive = false,
            labFlag = ParameterStatus.HIGH, status = ParameterStatus.HIGH, textValue = "2-3", expectedText = "Negative",
        )
        val report = MedicalReportEntity(
            title = "April \u0930\u093F\u092A\u094B\u0930\u094D\u091F", type = ReportType.LIPID, reportDate = LocalDate.of(2026, 4, 12),
            createdAt = Instant.ofEpochMilli(1_780_000_000_123), source = DocumentSourceType.CAMERA, pageCount = 2, notes = "a\nb", personId = 3,
        )
        val content = BackupContent(
            listOf(PersonEntity(1, "Me"), PersonEntity(3, "Mom")),
            listOf(
                ReportWithDetails(
                    report,
                    listOf(
                        parameter(0),
                        parameter(1).copy(parameterKey = null, rangeLow = null, rangeHigh = null, labFlag = null, textValue = null, expectedText = null),
                    ),
                    ReportAnalysisEntity(0, "Overview", listOf(ParameterNote("LDL", "high")), listOf("o"), listOf("q1", "q2"), Instant.ofEpochMilli(5), "rules"),
                ),
                ReportWithDetails(report.copy(title = "No analysis"), emptyList(), null),
            ),
        )
        assertEquals(content, BackupCodec.decode(BackupCodec.encode(content)))
        val orphan = content.copy(people = content.people.take(1))
        assertThrows(AppError.BackupDamaged::class.java) { BackupCodec.decode(BackupCodec.encode(orphan)) }
        assertThrows(AppError.BackupDamaged::class.java) { BackupCodec.decode("{".toByteArray()) }
    }
}
