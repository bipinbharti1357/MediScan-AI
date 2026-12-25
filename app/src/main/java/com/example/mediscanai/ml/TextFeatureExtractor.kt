package com.example.mediscanai.ml

/** Bag-of-words features. Must stay identical to `features()` in tools/ml/train_report_classifier.py. */
class TextFeatureExtractor(vocabulary: List<String>) {
    private val index = vocabulary.withIndex().associate { (i, w) -> w to i }

    fun extract(text: String): FloatArray {
        val vector = FloatArray(index.size)
        TOKEN.findAll(text.lowercase()).forEach { m -> index[m.value]?.let { vector[it] = 1f } }
        return vector
    }

    private companion object { val TOKEN = Regex("[a-z][a-z0-9]*") }
}
