package com.example.mediscanai.data.ocr

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.example.mediscanai.core.AppError
import com.example.mediscanai.core.DefaultDispatcher
import com.example.mediscanai.domain.model.DraftPage
import com.example.mediscanai.domain.model.OcrLine
import com.example.mediscanai.domain.model.OcrPage
import com.example.mediscanai.domain.repository.TextRecognitionRepository
import com.example.mediscanai.ml.ImagePreprocessor
import com.google.mlkit.common.MlKitException
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

/** Offline OCR with the bundled ML Kit Latin model. */
@Singleton
class MlKitTextRecognition @Inject constructor(
    private val preprocessor: ImagePreprocessor,
    @param:DefaultDispatcher private val dispatcher: CoroutineDispatcher,
) : TextRecognitionRepository {

    private val recognizer by lazy { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }

    override suspend fun recognise(page: DraftPage, enhance: Boolean): OcrPage = withContext(dispatcher) {
        val decoded = BitmapFactory.decodeFile(page.path) ?: throw AppError.DraftExpired()
        val upright = preprocessor.rotate(decoded, page.rotationDegrees)
        try {
            val enhanced = if (enhance) read(preprocessor.enhance(upright)) else null
            // Enhancement can hurt unusual pages, so fall back to the untouched image.
            enhanced?.takeIf { it.lines.isNotEmpty() } ?: read(upright)
        } catch (e: MlKitException) {
            throw AppError.OcrFailed(e)
        }
    }

    private suspend fun read(bitmap: Bitmap): OcrPage {
        val text = recognizer.process(InputImage.fromBitmap(bitmap, 0)).await()
        return OcrPage(
            text.textBlocks.flatMap { it.lines }.mapNotNull { line ->
                line.boundingBox?.let {
                    OcrLine(line.text, it.left.toFloat(), it.top.toFloat(), it.right.toFloat(), it.bottom.toFloat(), line.angle)
                }
            },
        )
    }
}
