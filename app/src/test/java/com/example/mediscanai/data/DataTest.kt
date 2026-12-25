package com.example.mediscanai.data

import com.example.mediscanai.data.document.DocumentFormat
import com.example.mediscanai.data.local.Converters
import com.example.mediscanai.data.security.AesGcm
import com.example.mediscanai.domain.model.ParameterNote
import java.security.GeneralSecurityException
import javax.crypto.spec.SecretKeySpec
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class DataTest {
    @Test fun `format is detected from content`() {
        fun detect(s: String) = DocumentFormat.detect(s.toByteArray(Charsets.ISO_8859_1))
        assertEquals(DocumentFormat.PDF, detect("%PDF-1.7\n..."))
        assertEquals(DocumentFormat.IMAGE, detect("\u00FF\u00D8\u00FF\u00E0........"))
        assertEquals(DocumentFormat.IMAGE, detect("\u0089PNG\r\n......"))
        assertEquals(DocumentFormat.IMAGE, detect("RIFF1234WEBP"))
        assertEquals(DocumentFormat.IMAGE, detect("\u0000\u0000\u0000\u0018ftypheic"))
        assertNull(detect("PK\u0003\u0004 a zip"))
        assertNull(detect("\u0000\u0000\u0000\u0018ftypmp42"))
        assertNull(detect(""))
    }

    @Test fun `lists survive storage`() {
        val c = Converters()
        val notes = listOf(ParameterNote("LDL \"bad\"", "line\nbreak, µIU"))
        assertEquals(notes, c.jsonToNotes(c.notesToJson(notes)))
        assertEquals(listOf("a,b", ""), c.jsonToStrings(c.stringsToJson(listOf("a,b", ""))))
    }

    @Test fun `encrypted pages can't be read or altered`() {
        val key = SecretKeySpec(ByteArray(32) { it.toByte() }, "AES")
        val plain = "Hemoglobin 11.2".toByteArray()
        val data = AesGcm.encrypt(key, plain)
        assertArrayEquals(plain, AesGcm.decrypt(key, data))
        assertThrows(GeneralSecurityException::class.java) { AesGcm.decrypt(SecretKeySpec(ByteArray(32), "AES"), data) }
        data[data.lastIndex] = (data.last() + 1).toByte()
        assertThrows(GeneralSecurityException::class.java) { AesGcm.decrypt(key, data) }
    }
}
