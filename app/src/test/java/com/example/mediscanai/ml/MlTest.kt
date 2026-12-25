package com.example.mediscanai.ml

import com.example.mediscanai.domain.model.ReportType
import java.io.File
import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MlTest {
    private val assets = File("src/main/assets/ml")

    @Test fun `Kotlin features match the training script`() {
        val extractor = TextFeatureExtractor(File(assets, "report_type_vocab.txt").readLines().filter(String::isNotBlank))
        val golden = JSONArray(File("src/test/resources/classifier_golden.json").readText())
        assertTrue(golden.length() > 0)
        for (i in 0 until golden.length()) {
            val case = golden.getJSONObject(i)
            val expected = case.getJSONArray("active").let { a -> List(a.length(), a::getInt) }
            val vector = extractor.extract(case.getString("text"))
            assertEquals(case.getString("text"), expected, vector.indices.filter { vector[it] == 1f })
        }
    }

    @Test fun `labels map to report types, OTHER means not recognised`() {
        val labels = File(assets, "report_type_labels.txt").readLines().filter(String::isNotBlank)
        assertEquals(listOf("OTHER"), labels.filter { l -> ReportType.entries.none { it.name == l } })
    }

    @Test fun `contrast stretch`() {
        val gray = IntArray(256).also { h -> (100..200).forEach { h[it] = 100 } }
        val levels = ContrastLevels.from(gray)
        assertEquals(0f, levels.black * levels.gain + levels.offset, 0.01f)
        assertEquals(255f, levels.white * levels.gain + levels.offset, 0.01f)
        val flat = IntArray(256).also { it[128] = 1000 }
        assertEquals(ContrastLevels(0, 255), ContrastLevels.from(flat))
        assertEquals(ContrastLevels(0, 255), ContrastLevels.from(IntArray(256)))
    }
}
