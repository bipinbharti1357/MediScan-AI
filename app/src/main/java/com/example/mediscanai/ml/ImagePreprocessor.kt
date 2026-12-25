package com.example.mediscanai.ml

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import androidx.core.graphics.createBitmap
import androidx.core.graphics.scale
import javax.inject.Inject
import kotlin.math.max

/** Prepares a page for OCR: rotation, upscaling of small images, grayscale and contrast. */
class ImagePreprocessor @Inject constructor() {

    fun rotate(source: Bitmap, degrees: Int): Bitmap {
        if (degrees % 360 == 0) return source
        val matrix = Matrix().apply { postRotate(degrees.toFloat()) }
        return Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
    }

    fun enhance(source: Bitmap): Bitmap {
        val levels = ContrastLevels.from(luminanceHistogram(source))
        val upscale = (MIN_LONG_SIDE.toFloat() / max(source.width, source.height)).coerceIn(1f, 2f)
        val output = createBitmap((source.width * upscale).toInt(), (source.height * upscale).toInt())

        val gain = levels.gain
        val offset = levels.offset
        val filter = ColorMatrix().apply {
            setSaturation(0f)
            postConcat(
                ColorMatrix(
                    floatArrayOf(
                        gain, 0f, 0f, 0f, offset,
                        0f, gain, 0f, 0f, offset,
                        0f, 0f, gain, 0f, offset,
                        0f, 0f, 0f, 1f, 0f,
                    ),
                ),
            )
        }
        val paint = Paint(Paint.FILTER_BITMAP_FLAG).apply { colorFilter = ColorMatrixColorFilter(filter) }
        Canvas(output).apply { scale(upscale, upscale) }.drawBitmap(source, 0f, 0f, paint)
        return output
    }

    private fun luminanceHistogram(source: Bitmap): IntArray {
        val factor = (THUMBNAIL_SIDE.toFloat() / max(source.width, source.height)).coerceAtMost(1f)
        val small = source.scale(
            (source.width * factor).toInt().coerceAtLeast(1),
            (source.height * factor).toInt().coerceAtLeast(1),
        )
        val pixels = IntArray(small.width * small.height)
        small.getPixels(pixels, 0, small.width, 0, 0, small.width, small.height)
        if (small !== source) small.recycle()
        val histogram = IntArray(256)
        for (p in pixels) {
            val y = (299 * (p shr 16 and 0xFF) + 587 * (p shr 8 and 0xFF) + 114 * (p and 0xFF)) / 1000
            histogram[y]++
        }
        return histogram
    }

    private companion object {
        const val MIN_LONG_SIDE = 1600
        const val THUMBNAIL_SIDE = 512
    }
}

/** Linear stretch that maps [black]..[white] to 0..255. */
data class ContrastLevels(val black: Int, val white: Int) {
    val gain: Float get() = 255f / (white - black)
    val offset: Float get() = -black * gain

    companion object {
        private const val CLIP = 0.01
        private const val MIN_SPREAD = 60

        fun from(histogram: IntArray): ContrastLevels {
            val total = histogram.sumOf { it.toLong() }
            if (total == 0L) return ContrastLevels(0, 255)
            val clip = (total * CLIP).toLong()
            var seen = 0L
            val black = histogram.indices.first { seen += histogram[it]; seen > clip }
            seen = 0L
            val white = histogram.indices.reversed().first { seen += histogram[it]; seen > clip }
            // A nearly uniform page would only have its noise amplified.
            return if (white - black < MIN_SPREAD) ContrastLevels(0, 255) else ContrastLevels(black, white)
        }
    }
}
