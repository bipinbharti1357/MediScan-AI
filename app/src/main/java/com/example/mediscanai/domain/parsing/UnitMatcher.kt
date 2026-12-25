package com.example.mediscanai.domain.parsing

/** Finds measurement units and gives them one spelling, so results can be compared over time. */
object UnitMatcher {

    data class Match(val unit: String, val range: IntRange)

    private const val VOL = """(u?l|cu\.?\s?mm|cmm|mm3|mm³|c\.?mm)"""

    private val patterns: List<Pair<Regex, (MatchResult) -> String>> = listOf(
        // 10^3/µL, x10³/uL, 10*9/L - contain digits, so they must be recognised before numbers.
        rx("""(?:[x×]\s?|\b)10\s?[\^*~'’]?\s?(12|3|6|9|¹²|³|⁶|⁹)\s?/\s?$VOL(?![a-z])""") to { m ->
            val exponent = when (m.groupValues[1]) { "³" -> "3"; "⁶" -> "6"; "⁹" -> "9"; "¹²" -> "12"; else -> m.groupValues[1] }
            "10^$exponent/${volume(m.groupValues[2])}"
        },
        rx("""\bml\s?/\s?min(?:\s?/\s?1[.,]73\s?(?:m2|m²|sq\.?\s?m|m\^2|m))?(?![a-z])""") to { _ -> "mL/min/1.73m²" },
        rx("""\b(lakhs?|lacs?)\s?/\s?$VOL(?![a-z])""") to { m -> "lakh/${volume(m.groupValues[2])}" },
        rx("""\b(millions?|mill?)\s?/\s?$VOL(?![a-z])""") to { m -> "million/${volume(m.groupValues[2])}" },
        rx("""\b(thousands?|thou)\s?/\s?$VOL(?![a-z])""") to { m -> "10^3/${volume(m.groupValues[2])}" },
        // OCR often reads "/cumm" as "fcumm" or "lcumm".
        rx("""(?<![a-z\d])[fli]cu\.?\s?mm(?![a-z])""") to { _ -> "/µL" },
        rx("""(?:\bcells?\s?|(?<![a-z]))/\s?(ul|cu\.?\s?mm|cmm|mm3|mm³|c\.?mm)(?![a-z])""") to { m -> "/${volume(m.groupValues[1])}" },
        rx("""(?<![a-z])(m|u|n|p)?g(?:ms?)?\s?/\s?(dl|ml|l)(?![a-z])""") to { m ->
            "${m.groupValues[1].lowercase().replace("u", "µ")}g/${litre(m.groupValues[2])}"
        },
        // "mg/dL" with the slash read as a letter: "mgldL".
        rx("""(?<![a-z])(m|u|n|p)?g[il1|](dl|ml|l)(?![a-z])""") to { m ->
            "${m.groupValues[1].lowercase().replace("u", "µ")}g/${litre(m.groupValues[2])}"
        },
        // "ng/mL" with the last letter lost: "ng/m". No laboratory unit ends that way.
        rx("""(?<![a-z])(m|u|n|p)g\s?/\s?m(?![a-z\d²³^])""") to { m -> "${m.groupValues[1].lowercase().replace("u", "µ")}g/mL" },
        rx("""(?<![a-z])(m|u|n|p)mol\s?/\s?(l|mol)(?![a-z])""") to { m ->
            "${m.groupValues[1].lowercase().replace("u", "µ")}mol/${if (m.groupValues[2].equals("l", true)) "L" else "mol"}"
        },
        rx("""(?<![a-z])(?:u|micro)\s?[il1]u\s?/\s?ml(?![a-z])""") to { _ -> "µIU/mL" },
        rx("""(?<![a-z])m\s?[il1]?u\s?/\s?ml(?![a-z])""") to { _ -> "mIU/mL" },
        rx("""(?<![a-z])[il1]u\s?/\s?ml(?![a-z])""") to { _ -> "IU/mL" },
        rx("""(?<![a-z])u\s?/\s?ml(?![a-z])""") to { _ -> "U/mL" },
        rx("""(?<![a-z])mg\s?/\s?(?:g|gm)(?![a-z])""") to { _ -> "mg/g" },
        rx("""(?<![a-z])mm\s?(?:/|in|at)?\s?(?:the\s)?(?:1\s?st|first|1)?\s?(?:hr|hour|h)(?![a-z])""") to { _ -> "mm/hr" },
        rx("""(?<=[\d\s(])(?:seconds?|secs?)(?![a-z])""") to { _ -> "sec" },
        rx("""(?<![a-z])m\s?[il1]u\s?/\s?l(?![a-z])""") to { _ -> "mIU/L" },
        rx("""(?<![a-z])m?eq\s?/\s?l(?![a-z])""") to { _ -> "mEq/L" },
        rx("""(?<![a-z])i?u\s?/\s?l(?![a-z])""") to { _ -> "U/L" },
        // "U/L" with the slash lost. Case-sensitive, because "uL" is a volume.
        Regex("""(?<![A-Za-z/\d^])I?U[|1Il]?L(?![A-Za-z])""") to { _ -> "U/L" },
        rx("""(?<=[\d\s(])fl(?![a-z])""") to { _ -> "fL" },
        rx("""(?<=[\d\s(])pg(?![a-z/])""") to { _ -> "pg" },
        rx("""(?<=[\d\s(])g\s?%""") to { _ -> "g/dL" },
        rx("""(?<=[\d\s(])mg\s?%""") to { _ -> "mg/dL" },
        // Cells seen per microscope field.
        rx("""(?:/\s?|\bper\s|(?<=[\d\s(]))([hl])\.?\s?p\.?\s?f\b\.?""") to { m -> "/${m.groupValues[1].lowercase()}pf" },
        rx("""(?<![a-z])s\s?/\s?co(?![a-z])""") to { _ -> "S/CO" },
        rx("""(?<=[\d\s(])coi(?![a-z])""") to { _ -> "COI" },
        rx("""(?<![a-z])(a|r)u\s?/\s?ml(?![a-z])""") to { m -> "${m.groupValues[1].uppercase()}U/mL" },
        rx("""(?<![a-z])copies\s?/\s?ml(?![a-z])""") to { _ -> "copies/mL" },
        rx("""(?<![a-z])mosm\s?/\s?kg(?![a-z])""") to { _ -> "mOsm/kg" },
        rx("""%""") to { _ -> "%" },
    )

    private fun rx(p: String) = Regex(p, RegexOption.IGNORE_CASE)
    private fun volume(v: String) = if (v.lowercase() in setOf("ul", "l")) litre(v) else "µL" // 1 mm³ == 1 µL
    private fun litre(v: String) = when (v.lowercase()) { "ul" -> "µL"; "dl" -> "dL"; "ml" -> "mL"; else -> "L" }

    /** All unit occurrences, without overlaps, in reading order. */
    fun findAll(text: String): List<Match> {
        val t = normaliseMicro(text)
        val found = mutableListOf<Match>()
        for ((regex, canonical) in patterns) {
            regex.findAll(t).forEach { m ->
                if (found.none { it.range.first <= m.range.last && m.range.first <= it.range.last }) {
                    found += Match(canonical(m), m.range)
                }
            }
        }
        return found.sortedBy { it.range.first }
    }

    fun canonicalise(unit: String): String {
        val trimmed = unit.trim()
        val match = findAll(" $trimmed").singleOrNull()
        return if (match != null && match.range.last - match.range.first + 1 >= trimmed.length) match.unit else trimmed
    }

    /** Length-preserving, so match positions stay valid for the original text. */
    private fun normaliseMicro(text: String) = text.replace('µ', 'u').replace('μ', 'u')
}
