package com.example.mediscanai.data.repository

import androidx.core.net.toUri
import com.example.mediscanai.core.AppError
import com.example.mediscanai.core.IoDispatcher
import com.example.mediscanai.data.document.DocumentDataSource
import com.example.mediscanai.domain.model.DocumentSourceType
import com.example.mediscanai.domain.model.DraftPage
import com.example.mediscanai.domain.model.ExtractionResult
import com.example.mediscanai.domain.model.ReportDraft
import com.example.mediscanai.domain.repository.DraftRepository
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

@Singleton
class DraftRepositoryImpl @Inject constructor(
    private val documents: DocumentDataSource,
    @param:IoDispatcher private val io: CoroutineDispatcher,
) : DraftRepository {

    private val mutex = Mutex()
    private var staleFilesRemoved = false
    private val state = MutableStateFlow<ReportDraft?>(null)
    override val draft: StateFlow<ReportDraft?> = state.asStateFlow()

    override suspend fun import(uris: List<String>, source: DocumentSourceType) = exclusive {
        val previous = state.value?.pages.orEmpty()
        val pages = mutableListOf<DraftPage>()
        try {
            uris.forEach { pages += documents.import(it.toUri(), DocumentDataSource.MAX_PAGES - pages.size) }
            if (pages.isEmpty()) throw AppError.EmptyDocument()
        } catch (e: Throwable) {
            pages.deleteFiles() // Also on cancellation; the previous draft stays untouched.
            throw e
        }
        val name = uris.firstOrNull()?.let { documents.displayName(it.toUri()) }
        state.value = ReportDraft(source, suggestTitle(name, source), pages)
        previous.deleteFiles()
    }

    override suspend fun addCapture(filePath: String) = exclusive {
        val current = state.value?.takeIf { it.source == DocumentSourceType.CAMERA && it.extraction == null }
        if ((current?.pages?.size ?: 0) >= DocumentDataSource.MAX_PAGES) {
            File(filePath).delete()
            throw AppError.TooManyPages(DocumentDataSource.MAX_PAGES)
        }
        val page = documents.importCapture(File(filePath))
        if (current == null) state.value?.pages?.deleteFiles()
        state.value = current?.copy(pages = current.pages + page)
            ?: ReportDraft(DocumentSourceType.CAMERA, suggestTitle(null, DocumentSourceType.CAMERA), listOf(page))
    }

    override fun newCapturePath(): String = documents.newFile().path

    override fun rotatePage(pageId: String) = state.update { d ->
        d?.copy(
            pages = d.pages.map { if (it.id == pageId) it.copy(rotationDegrees = (it.rotationDegrees + 90) % 360) else it },
            extraction = null,
        )
    }

    override suspend fun removePage(pageId: String) = exclusive {
        val current = state.value ?: return@exclusive
        val (removed, kept) = current.pages.partition { it.id == pageId }
        state.value = if (kept.isEmpty()) null else current.copy(pages = kept, extraction = null)
        removed.deleteFiles()
    }

    override fun setExtraction(result: ExtractionResult) = state.update { it?.copy(extraction = result) }

    override suspend fun clear() = exclusive {
        state.value = null
        documents.clear()
    }

    /** Files left behind by a previous process are removed before the first use. */
    private suspend fun <T> exclusive(block: suspend () -> T): T = withContext(io) {
        mutex.withLock {
            if (!staleFilesRemoved) {
                staleFilesRemoved = true
                if (state.value == null) documents.removeOlderThan(PROCESS_START)
            }
            block()
        }
    }

    private fun List<DraftPage>.deleteFiles() = forEach { File(it.path).delete() }

    private fun suggestTitle(fileName: String?, source: DocumentSourceType): String {
        val base = fileName?.substringBeforeLast('.')?.replace('_', ' ')?.trim().orEmpty()
        val meaningful = source == DocumentSourceType.PDF && base.any(Char::isLetter)
        return if (meaningful) base.take(60) else "Lab report"
    }

    private companion object { val PROCESS_START = System.currentTimeMillis() }
}
