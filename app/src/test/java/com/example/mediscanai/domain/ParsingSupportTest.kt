package com.example.mediscanai.domain

import com.example.mediscanai.domain.catalog.ParameterCatalog
import com.example.mediscanai.domain.model.OcrLine
import com.example.mediscanai.domain.model.OcrPage
import com.example.mediscanai.domain.model.formatValue
import com.example.mediscanai.domain.model.parseLabNumber
import com.example.mediscanai.domain.parsing.ReportDateParser
import com.example.mediscanai.domain.parsing.RowAssembler
import com.example.mediscanai.domain.parsing.UnitMatcher
import java.time.LocalDate
import kotlin.math.cos
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ParsingSupportTest {

    private val table = listOf(
        Triple("Hemoglobin", 100f, 100f), Triple("Urea", 100f, 140f), Triple("TSH", 100f, 180f),
        Triple("11.2", 500f, 102f), Triple("28", 500f, 139f), Triple("2.3", 500f, 181f),
        Triple("13.0 - 17.0", 900f, 99f), Triple("15 - 40", 900f, 141f), Triple("0.4 - 4.0", 900f, 180f),
    )
    private val expected = listOf("Hemoglobin  11.2  13.0 - 17.0", "Urea  28  15 - 40", "TSH  2.3  0.4 - 4.0")

    @Test fun `column-wise OCR output is regrouped into rows`() {
        val page = OcrPage(table.map { (t, x, y) -> OcrLine(t, x, y, x + 120, y + 24) })
        assertEquals(expected, RowAssembler().assemble(page))
    }

    @Test fun `rows survive a tilted photo`() {
        val a = Math.toRadians(4.0)
        val page = OcrPage(table.map { (t, x, y) ->
            val cx = x + 60; val cy = y + 12
            val rx = (cx * cos(a) - cy * sin(a)).toFloat(); val ry = (cx * sin(a) + cy * cos(a)).toFloat()
            val halfHeight = (12 * cos(a) + 60 * sin(a)).toFloat()
            OcrLine(t, rx - 60, ry - halfHeight, rx + 60, ry + halfHeight, 4f)
        })
        assertEquals(expected, RowAssembler().assemble(page))
    }

    @Test fun `numbers`() {
        assertEquals(250000.0, parseLabNumber("2,50,000")!!, 0.0)
        assertEquals(7500.0, parseLabNumber("7,500")!!, 0.0)
        assertEquals(1234.5, parseLabNumber("1,234.5")!!, 0.0)
        assertEquals(11.2, parseLabNumber("11,2")!!, 0.0)
        assertNull(parseLabNumber("1.2.3"))
        assertEquals("0.01", 0.01.formatValue())
        assertEquals("250000", 250000.0.formatValue())
        assertEquals("11", 11.0.formatValue())
    }

    @Test fun `units typed by the user are canonicalised but unknown ones are kept`() {
        assertEquals("mg/dL", UnitMatcher.canonicalise("mg/dl"))
        assertEquals("µIU/mL", UnitMatcher.canonicalise("uIU/ml"))
        assertEquals("ratio", UnitMatcher.canonicalise(" ratio "))
    }

    @Test fun `prefers collection date and ignores birth date`() {
        val today = LocalDate.of(2026, 6, 1)
        fun parse(vararg rows: String) = ReportDateParser().parse(rows.toList(), today)
        assertEquals(LocalDate.of(2025, 4, 12), parse("DOB: 01/02/1980", "Reported: 13/04/2025", "Collected On 12-Apr-2025"))
        assertEquals(LocalDate.of(2025, 4, 25), parse("Date 04/25/2025"))
        assertEquals(LocalDate.of(2025, 4, 5), parse("Date: 2025-04-05"))
        assertNull(parse("Date: 12/12/2031", "nothing"))
    }

    @Test fun `every alias maps to exactly one parameter`() {
        val clashes = ParameterCatalog.all.flatMap { d -> d.aliases.distinct().map { it to d.key } }
            .groupBy({ it.first }, { it.second }).filterValues { it.size > 1 }
        assertEquals(emptyMap<String, List<String>>(), clashes)
        ParameterCatalog.all.forEach { d ->
            d.aliases.forEach { a -> assertEquals(a, a.split(' '), ParameterCatalog.tokenizeName(a).map { it.text }) }
        }
    }
}
