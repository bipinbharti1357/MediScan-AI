package com.example.mediscanai.ml

import com.example.mediscanai.core.DefaultDispatcher
import com.example.mediscanai.domain.analysis.TypePrediction
import com.example.mediscanai.domain.model.ReportType
import com.example.mediscanai.domain.repository.ReportClassifier
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

/** Suggests a report category. Optional by design: any failure means "no suggestion". */
class LiteRtReportClassifier @Inject constructor(
    private val models: ModelManager,
    @param:DefaultDispatcher private val dispatcher: CoroutineDispatcher,
) : ReportClassifier {

    override suspend fun classify(text: String): TypePrediction? = withContext(dispatcher) {
        try {
            val model = models.classifier
            val scores = model.engine.run(TextFeatureExtractor(model.vocabulary).extract(text))
            val best = scores.indices.maxBy { scores[it] }
            TypePrediction(ReportType.entries.find { it.name == model.labels[best] }, scores[best])
        } catch (_: Exception) {
            null
        } catch (_: LinkageError) { // No native library for this CPU.
            null
        }
    }
}
