package com.example.mediscanai.domain.model

import java.math.BigDecimal
import java.math.RoundingMode

/** Locale-independent on purpose: "11.2" must never be shown as "11,2" next to a printed lab report. */
fun Double.formatValue(): String =
    BigDecimal.valueOf(this).setScale(4, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()

private val GROUPED = Regex("""\d{1,3}(?:,\d{2,3})*,\d{3}""") // 7,500  150,000  2,50,000
private val DECIMAL_COMMA = Regex("""\d+,\d{1,2}""")
private val PLAIN = Regex("""\d+(?:\.\d+)?|\.\d+""")

/** Parses a printed number, or returns null when the text is ambiguous. */
fun parseLabNumber(text: String): Double? {
    val t = text.trim()
    val normalised = when {
        PLAIN.matches(t) -> t
        GROUPED.matches(t.substringBefore('.')) && t.count { it == '.' } <= 1 -> t.replace(",", "")
        DECIMAL_COMMA.matches(t) -> t.replace(',', '.')
        else -> return null
    }
    return normalised.toDoubleOrNull()?.takeIf { it.isFinite() }
}
