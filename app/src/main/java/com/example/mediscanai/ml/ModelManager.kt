package com.example.mediscanai.ml

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel
import javax.inject.Inject
import javax.inject.Singleton
import org.tensorflow.lite.Interpreter

/** Runs one forward pass. Keeps the rest of the app independent of the ML runtime. */
interface InferenceEngine {
    fun run(input: FloatArray): FloatArray
}

data class ClassifierModel(val engine: InferenceEngine, val vocabulary: List<String>, val labels: List<String>)

/** Loads the bundled model and checks that it matches its vocabulary and label files. */
@Singleton
class ModelManager @Inject constructor(@param:ApplicationContext private val context: Context) {

    val classifier: ClassifierModel by lazy {
        val vocabulary = readLines("$DIR/report_type_vocab.txt")
        val labels = readLines("$DIR/report_type_labels.txt")
        ClassifierModel(LiteRtInferenceEngine(map("$DIR/report_type_classifier.tflite"), vocabulary.size, labels.size), vocabulary, labels)
    }

    private fun readLines(asset: String): List<String> =
        context.assets.open(asset).bufferedReader().useLines { lines -> lines.filter(String::isNotBlank).toList() }

    private fun map(asset: String): ByteBuffer = context.assets.openFd(asset).use { fd ->
        FileInputStream(fd.fileDescriptor).use {
            it.channel.map(FileChannel.MapMode.READ_ONLY, fd.startOffset, fd.declaredLength)
        }
    }

    private companion object { const val DIR = "ml" }
}

class LiteRtInferenceEngine(model: ByteBuffer, inputSize: Int, outputSize: Int) : InferenceEngine {

    private val interpreter = Interpreter(model, Interpreter.Options().apply { numThreads = 1 })
    private val input = ByteBuffer.allocateDirect(inputSize * Float.SIZE_BYTES).order(ByteOrder.nativeOrder())
    private val output = Array(1) { FloatArray(outputSize) }

    init {
        require(interpreter.getInputTensor(0).shape().contentEquals(intArrayOf(1, inputSize))) { "Model input mismatch" }
        require(interpreter.getOutputTensor(0).shape().contentEquals(intArrayOf(1, outputSize))) { "Model output mismatch" }
    }

    /** The interpreter isn't thread-safe. */
    @Synchronized
    override fun run(input: FloatArray): FloatArray {
        this.input.rewind()
        input.forEach(this.input::putFloat)
        this.input.rewind()
        interpreter.run(this.input, output)
        return output[0].copyOf()
    }
}
