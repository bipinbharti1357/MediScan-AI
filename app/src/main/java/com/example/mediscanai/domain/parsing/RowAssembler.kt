package com.example.mediscanai.domain.parsing

import com.example.mediscanai.domain.model.OcrPage
import javax.inject.Inject
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Rebuilds table rows from OCR fragments.
 *
 * OCR engines return a lab table column by column, which separates a test name from its value.
 * Fragments whose vertical extents overlap are put back on one row, after undoing page tilt.
 */
class RowAssembler @Inject constructor() {

    private data class Box(val text: String, val left: Double, val top: Double, val bottom: Double) {
        val height get() = bottom - top
        val center get() = (top + bottom) / 2
    }

    fun assemble(page: OcrPage): List<String> {
        val lines = page.lines.filter { it.text.isNotBlank() }
        if (lines.isEmpty()) return emptyList()

        val tilt = Math.toRadians(lines.map { it.angleDegrees.toDouble() }.sorted()[lines.size / 2])
        val boxes = lines.map { l ->
            val cx = (l.left + l.right) / 2.0
            val cy = (l.top + l.bottom) / 2.0
            val width = (l.right - l.left).toDouble()
            // The axis-aligned box of a tilted line is taller than the text; recover the text height.
            val height = max((l.bottom - l.top) - width * kotlin.math.abs(sin(tilt)), 1.0)
            val x = cx * cos(tilt) + cy * sin(tilt)
            val y = -cx * sin(tilt) + cy * cos(tilt)
            Box(l.text.trim(), x - width / 2, y - height / 2, y + height / 2)
        }.sortedBy { it.center }

        val rows = mutableListOf<MutableList<Box>>()
        for (box in boxes) {
            val row = rows.lastOrNull()
            if (row != null && belongsTo(row, box)) row += box else rows += mutableListOf(box)
        }
        return rows.map { row -> row.sortedBy { it.left }.joinToString("  ") { it.text } }
    }

    private fun belongsTo(row: List<Box>, box: Box): Boolean {
        val top = row.map { it.top }.average()
        val bottom = row.map { it.bottom }.average()
        val overlap = min(bottom, box.bottom) - max(top, box.top)
        return overlap > 0.5 * min(bottom - top, box.height)
    }
}
