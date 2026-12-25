package com.example.mediscanai.domain

import com.example.mediscanai.domain.analysis.OnDeviceSummaryGenerator
import com.example.mediscanai.domain.analysis.ReportTypeResolver
import com.example.mediscanai.domain.catalog.ParameterCategory
import com.example.mediscanai.domain.analysis.StatusEvaluator
import com.example.mediscanai.domain.analysis.TypePrediction
import com.example.mediscanai.domain.model.MedicalParameter
import com.example.mediscanai.domain.model.ParameterStatus
import com.example.mediscanai.domain.model.ParameterStatus.ABNORMAL
import com.example.mediscanai.domain.model.ParameterStatus.HIGH
import com.example.mediscanai.domain.model.ParameterStatus.LOW
import com.example.mediscanai.domain.model.ParameterStatus.NORMAL
import com.example.mediscanai.domain.model.ParameterStatus.UNKNOWN
import com.example.mediscanai.domain.model.ReferenceRange
import com.example.mediscanai.domain.model.ReportType
import com.example.mediscanai.domain.model.ValueQualifier
import com.example.mediscanai.domain.model.ValueQualifier.EXACT
import com.example.mediscanai.domain.model.ValueQualifier.GREATER_THAN
import com.example.mediscanai.domain.model.ValueQualifier.LESS_THAN
import java.time.Clock
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AnalysisTest {
    private val evaluator = StatusEvaluator()

    private fun status(v: Double, r: ReferenceRange?, q: ValueQualifier = EXACT, flag: ParameterStatus? = null) =
        evaluator.evaluate(v, q, r, flag)

    @Test fun `compares with the laboratory range, bounds included`() {
        val r = ReferenceRange(13.0, 17.0)
        assertEquals(LOW, status(12.9, r))
        assertEquals(NORMAL, status(13.0, r))
        assertEquals(NORMAL, status(17.0, r))
        assertEquals(HIGH, status(17.1, r))
    }

    @Test fun `strict bounds exclude the limit itself`() {
        assertEquals(HIGH, status(200.0, ReferenceRange(high = 200.0, highInclusive = false)))
        assertEquals(NORMAL, status(200.0, ReferenceRange(high = 200.0)))
        assertEquals(LOW, status(40.0, ReferenceRange(low = 40.0, lowInclusive = false)))
    }

    @Test fun `no range means no invented status`() {
        assertEquals(UNKNOWN, status(300.0, null))
        assertEquals(HIGH, status(300.0, null, flag = HIGH))
    }

    @Test fun `beyond-limit results only claim what is certain`() {
        val r = ReferenceRange(0.4, 4.0)
        assertEquals(LOW, status(0.01, r, LESS_THAN))
        assertEquals(UNKNOWN, status(2.0, r, LESS_THAN))
        assertEquals(HIGH, status(100.0, r, GREATER_THAN))
        assertEquals(UNKNOWN, status(2.0, r, GREATER_THAN))
        assertEquals(NORMAL, status(5.0, ReferenceRange(high = 10.0), LESS_THAN))
    }

    @Test fun `worded results are only compared with what the laboratory expects`() {
        fun text(t: String, expected: String? = null, r: ReferenceRange? = null) = evaluator.evaluateText(t, expected, r, null)
        assertEquals(UNKNOWN, text("Positive"))
        assertEquals(UNKNOWN, text("Negative"))
        assertEquals(NORMAL, text("Non-reactive", "Negative"))
        assertEquals(ABNORMAL, text("Reactive", "Non-reactive"))
        assertEquals(ABNORMAL, text("Trace", "Negative"))
        assertEquals(ABNORMAL, text("Negative", "Positive")) // e.g. protection after a vaccine
        assertEquals(UNKNOWN, text("Plenty", "Few"))
        assertEquals(UNKNOWN, text("1+", "Normal"))
        assertEquals(NORMAL, text("Normal", "Normal"))
        val limit = ReferenceRange(0.0, 5.0)
        assertEquals(NORMAL, text("2-3", r = limit))
        assertEquals(HIGH, text("8-10", r = limit))
        assertEquals(UNKNOWN, text("4-6", r = limit))
        assertEquals(NORMAL, text("Nil", r = limit))
    }

    @Test fun `summary explains worded results`() = runTest {
        fun word(key: String, name: String, text: String, expected: String?) = MedicalParameter(
            key = key, name = name, value = 0.0, unit = "", range = null, textValue = text, expectedText = expected,
            status = evaluator.evaluateText(text, expected, null, null),
        )
        val a = OnDeviceSummaryGenerator(Clock.systemUTC()).generate(
            ReportType.INFECTION,
            listOf(word("dengue_ns1", "Dengue NS1 Antigen", "Positive", "Negative"), word("hiv", "HIV Screening", "Reactive", null)),
        )
        assertTrue(a.abnormalNotes.single().text.startsWith("Your result is Positive, and the laboratory's expected result is Negative. A positive"))
        assertTrue(a.observations.any { "HIV Screening is reported as Reactive" in it })
        assertFalse(a.observations.any { "within the range" in it })
    }

    @Test fun `extracted tests outrank the model`() {
        val resolver = ReportTypeResolver()
        val lipid = TypePrediction(ReportType.LIPID, 0.99f)
        assertEquals(ReportType.THYROID, resolver.resolve(listOf("tsh", "ft4"), lipid).type)
        assertEquals(ReportType.GENERAL, resolver.resolve(listOf("tsh", "hdl", "urea"), lipid).type)
        assertEquals(ReportType.LIPID, resolver.resolve(listOf("tsh", "hdl"), lipid).type)
        assertEquals(ReportType.LIPID, resolver.resolve(emptyList(), lipid).type)
        assertFalse(resolver.resolve(emptyList(), TypePrediction(null, 0.9f)).looksLikeLabReport)
        assertFalse(resolver.resolve(emptyList(), null).looksLikeLabReport)
        assertTrue(resolver.resolve(listOf("tsh"), null).looksLikeLabReport)
    }

    @Test fun `every catalog category has its own report type`() {
        val resolver = ReportTypeResolver()
        val expected = mapOf(
            "folate" to ReportType.VITAMINS, "zinc" to ReportType.VITAMINS, "ferritin" to ReportType.IRON,
            "prolactin" to ReportType.HORMONES, "crp" to ReportType.INFLAMMATION, "inr" to ReportType.COAGULATION,
            "lipase" to ReportType.ENZYMES, "cea" to ReportType.TUMOR_MARKERS, "bnp" to ReportType.HEART,
            "urine_ph" to ReportType.URINE, "hbsag" to ReportType.INFECTION,
        )
        expected.forEach { (key, type) -> assertEquals(key, type, resolver.resolve(listOf(key), null).type) }
        assertTrue(ParameterCategory.entries.none { it.reportType == ReportType.GENERAL })
    }

    private fun param(key: String?, name: String, s: ParameterStatus, r: ReferenceRange? = ReferenceRange(1.0, 2.0)) =
        MedicalParameter(key = key, name = name, value = 5.0, unit = "mg/dL", range = r, status = s)

    @Test fun `summary covers abnormal, unknown and uncatalogued results`() = runTest {
        val a = OnDeviceSummaryGenerator(Clock.systemUTC()).generate(
            ReportType.LIPID,
            listOf(param("ldl", "LDL Cholesterol", HIGH), param("hdl", "HDL Cholesterol", LOW),
                param("tsh", "TSH", UNKNOWN, null), param(null, "Zinc", HIGH), param("urea", "Urea", NORMAL)),
        )
        assertEquals(listOf("LDL Cholesterol", "HDL Cholesterol", "Zinc"), a.abnormalNotes.map { it.parameterName })
        assertTrue(a.overview.contains("3 of the 4"))
        assertTrue(a.observations.any { "TSH" in it && "range" in it })
        assertTrue(a.observations.any { it.startsWith("2 results in the Lipids group") })
        assertTrue(a.doctorQuestions.isNotEmpty())
    }

    @Test fun `summary without ranges does not claim results are normal`() = runTest {
        val a = OnDeviceSummaryGenerator(Clock.systemUTC()).generate(ReportType.GENERAL, listOf(param("tsh", "TSH", UNKNOWN, null)))
        assertTrue(a.overview.contains("None could be compared"))
        assertFalse(a.overview.contains("within"))
    }
}
