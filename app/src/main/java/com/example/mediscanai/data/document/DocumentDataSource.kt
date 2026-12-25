package com.example.mediscanai.data.document

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import androidx.core.graphics.createBitmap
import androidx.exifinterface.media.ExifInterface
import com.example.mediscanai.core.AppError
import com.example.mediscanai.domain.model.DraftPage
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.IOException
import java.util.UUID
import javax.inject.Inject
import kotlin.math.max
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/**
 * Validates documents and converts every page to an upright JPEG in private temporary storage.
 * Re-encoding also drops photo metadata such as GPS position.
 */
class DocumentDataSource @Inject constructor(@param:ApplicationContext private val context: Context) {

    private val root get() = File(context.cacheDir, "drafts")

    fun newFile(): File = File(root.apply { mkdirs() }, "${UUID.randomUUID()}.jpg")

    fun clear() { root.deleteRecursively() }

    fun removeOlderThan(timeMillis: Long) {
        root.listFiles()?.filter { it.lastModified() < timeMillis }?.forEach(File::delete)
    }

    fun displayName(uri: Uri): String? = try {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { if (it.moveToFirst()) it.getString(0) else null }
    } catch (_: RuntimeException) { // Providers may throw anything; a name is optional.
        null
    }

    /** @param maxPages pages that may still be added */
    suspend fun import(uri: Uri, maxPages: Int): List<DraftPage> {
        val copy = copyToCache(uri)
        try {
            val header = copy.inputStream().use { s -> ByteArray(DocumentFormat.HEADER_BYTES).also { s.read(it) } }
            return when (DocumentFormat.detect(header)) {
                DocumentFormat.PDF -> renderPdf(copy, maxPages)
                DocumentFormat.IMAGE -> {
                    if (maxPages < 1) throw AppError.TooManyPages(MAX_PAGES)
                    listOf(normaliseImage(copy))
                }
                null -> throw AppError.UnsupportedFormat()
            }
        } finally {
            copy.delete()
        }
    }

    /** Fixes orientation and size of a photo and removes the original. */
    fun importCapture(file: File): DraftPage = try { normaliseImage(file) } finally { file.delete() }

    private fun copyToCache(uri: Uri): File {
        val target = File(root.apply { mkdirs() }, "${UUID.randomUUID()}.tmp")
        try {
            val input = context.contentResolver.openInputStream(uri) ?: throw AppError.CorruptDocument()
            input.use { source ->
                target.outputStream().use { sink ->
                    val buffer = ByteArray(64 * 1024)
                    var total = 0L
                    while (true) {
                        val n = source.read(buffer)
                        if (n < 0) break
                        total += n
                        // Counted while copying: the size a provider reports is optional and may be wrong.
                        if (total > MAX_FILE_MB * 1024L * 1024L) throw AppError.FileTooLarge(MAX_FILE_MB)
                        sink.write(buffer, 0, n)
                    }
                    if (total == 0L) throw AppError.EmptyDocument()
                }
            }
            return target
        } catch (e: Exception) {
            target.delete()
            throw when (e) {
                is AppError -> e
                is IOException, is SecurityException -> AppError.CorruptDocument(e)
                else -> e
            }
        }
    }

    private suspend fun renderPdf(file: File, maxPages: Int): List<DraftPage> {
        val pages = mutableListOf<DraftPage>()
        try {
            ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
                PdfRenderer(fd).use { renderer ->
                    if (renderer.pageCount == 0) throw AppError.EmptyDocument()
                    if (renderer.pageCount > maxPages) throw AppError.TooManyPages(MAX_PAGES)
                    repeat(renderer.pageCount) { index ->
                        currentCoroutineContext().ensureActive()
                        renderer.openPage(index).use { page ->
                            val scale = PDF_LONG_SIDE.toFloat() / max(page.width, page.height).coerceAtLeast(1)
                            val bitmap = createBitmap(
                                (page.width * scale).toInt().coerceAtLeast(1),
                                (page.height * scale).toInt().coerceAtLeast(1),
                            )
                            bitmap.eraseColor(Color.WHITE) // PDF pages are transparent by default.
                            page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            pages += save(bitmap)
                        }
                    }
                }
            }
            return pages
        } catch (e: Exception) {
            pages.forEach { File(it.path).delete() }
            throw when (e) {
                is AppError -> e
                is SecurityException -> AppError.PasswordProtected()
                is IOException -> AppError.CorruptDocument(e)
                else -> e
            }
        }
    }

    private fun normaliseImage(file: File): DraftPage {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        val longSide = max(bounds.outWidth, bounds.outHeight)
        if (longSide <= 0) throw AppError.CorruptDocument()

        var sample = 1
        while (longSide / (sample * 2) >= IMAGE_LONG_SIDE) sample *= 2
        val decoded = BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample })
            ?: throw AppError.CorruptDocument()

        val matrix = exifMatrix(file)
        val scale = IMAGE_LONG_SIDE.toFloat() / max(decoded.width, decoded.height)
        if (scale < 1f) matrix.postScale(scale, scale)
        val upright = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
        if (upright !== decoded) decoded.recycle()
        return save(upright)
    }

    private fun exifMatrix(file: File): Matrix = Matrix().apply {
        val orientation = try {
            ExifInterface(file).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
        } catch (_: IOException) {
            ExifInterface.ORIENTATION_NORMAL
        }
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> { postRotate(90f); postScale(-1f, 1f) }
            ExifInterface.ORIENTATION_TRANSVERSE -> { postRotate(270f); postScale(-1f, 1f) }
        }
    }

    private fun save(bitmap: Bitmap): DraftPage {
        val file = newFile()
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, it) }
        bitmap.recycle()
        return DraftPage(id = file.nameWithoutExtension, path = file.path)
    }

    companion object {
        const val MAX_FILE_MB = 20
        const val MAX_PAGES = 20
        private const val PDF_LONG_SIDE = 2400
        private const val IMAGE_LONG_SIDE = 2600
        private const val JPEG_QUALITY = 90
    }
}
