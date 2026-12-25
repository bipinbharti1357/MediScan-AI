package com.example.mediscanai.data.backup

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import androidx.core.net.toUri
import androidx.room.withTransaction
import com.example.mediscanai.core.AppError
import com.example.mediscanai.core.IoDispatcher
import com.example.mediscanai.data.local.MediScanDatabase
import com.example.mediscanai.data.local.PersonEntity
import com.example.mediscanai.data.local.identity
import com.example.mediscanai.data.repository.storageCall
import com.example.mediscanai.data.security.EncryptedPageStore
import com.example.mediscanai.domain.model.RestoreSummary
import com.example.mediscanai.domain.repository.BackupRepository
import dagger.Lazy
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/**
 * Contents of a backup, inside the encrypted container: a [BackupCodec] block, then for every page image its
 * report's position in the list, its page number and a block with the JPEG, then [END].
 */
class BackupRepositoryImpl @Inject constructor(
    @param:ApplicationContext private val context: Context,
    /** Lazy for the same reason as in ReportRepositoryImpl. */
    private val database: Lazy<MediScanDatabase>,
    private val pageStore: EncryptedPageStore,
    @param:IoDispatcher private val io: CoroutineDispatcher,
) : BackupRepository {

    override suspend fun export(target: String, password: String): Int = storageCall(io) {
        val uri = target.toUri()
        try {
            // "t" matters when an older, longer backup is replaced.
            val out = context.contentResolver.openOutputStream(uri, "wt") ?: throw IOException()
            out.buffered().use { write(it, password) }
        } catch (e: Throwable) {
            discard(uri) // An incomplete backup must not be mistaken for a good one.
            throw if (e is IOException || e is SecurityException) AppError.BackupNotWritten(e) else e
        }
    }

    override suspend fun restore(source: String, password: String): RestoreSummary = storageCall(io) {
        val input = try {
            context.contentResolver.openInputStream(source.toUri()) ?: throw IOException()
        } catch (e: IOException) {
            throw AppError.CorruptDocument(e)
        } catch (e: SecurityException) {
            throw AppError.CorruptDocument(e)
        }
        input.buffered().use { read(it, password) }
    }

    /** @return number of reports written */
    internal suspend fun write(out: OutputStream, password: String): Int {
        val db = database.get()
        val content = db.withTransaction { BackupContent(db.personDao().all(), db.reportDao().allWithDetails()) }
        if (content.reports.isEmpty()) throw AppError.NothingToBackUp()

        val encrypted = EncryptingStream(out, password)
        val data = DataOutputStream(encrypted)
        data.writeBlock(BackupCodec.encode(content))
        content.reports.forEachIndexed { index, r ->
            repeat(r.report.pageCount) { page ->
                currentCoroutineContext().ensureActive()
                pageStore.read(r.report.id, page)?.let {
                    data.writeInt(index)
                    data.writeInt(page)
                    data.writeBlock(it)
                }
            }
        }
        data.writeInt(END)
        encrypted.finish()
        return content.reports.size
    }

    /** Everything is stored in one transaction that ends only after the whole file was authenticated. */
    internal suspend fun read(input: InputStream, password: String): RestoreSummary {
        val db = database.get()
        val added = mutableListOf<Long>()
        try {
            val data = DataInputStream(DecryptingStream(input, password))
            val content = BackupCodec.decode(data.readBlock())
            return db.withTransaction {
                val peopleBefore = db.personDao().all()
                val known = db.reportDao().identities().toSet()
                val personIds = content.people.associate { it.id to db.personFor(it.name) }

                // Null for a report that is already here.
                val ids = content.reports.map { r ->
                    if (r.report.identity in known) return@map null
                    val id = db.reportDao().insertReport(r.report.copy(personId = personIds.getValue(r.report.personId)))
                    added += id
                    db.parameterDao().insertAll(r.parameters.map { it.copy(reportId = id) })
                    r.analysis?.let { db.analysisDao().insert(it.copy(reportId = id)) }
                    id
                }
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val index = data.readInt()
                    if (index == END) break
                    val page = data.readInt()
                    val bytes = data.readBlock()
                    if (index !in ids.indices) throw AppError.BackupDamaged()
                    ids[index]?.let { pageStore.write(it, page, bytes) }
                }
                if (data.read() != -1) throw AppError.BackupDamaged()

                // On a new phone, the unused first person would only be in the way.
                val placeholder = peopleBefore.singleOrNull()?.takeIf { known.isEmpty() && it.name == MediScanDatabase.FIRST_PERSON }
                if (placeholder != null && personIds.isNotEmpty() && placeholder.id !in personIds.values) {
                    db.personDao().delete(placeholder.id)
                }
                RestoreSummary(added = added.size, alreadyHere = ids.size - added.size)
            }
        } catch (e: Throwable) {
            added.forEach(pageStore::delete)
            throw if (e is EOFException) AppError.BackupDamaged(e) else e
        }
    }

    private suspend fun MediScanDatabase.personFor(name: String): Long =
        personDao().all().find { it.name.equals(name, ignoreCase = true) }?.id ?: personDao().insert(PersonEntity(name = name))

    private fun discard(uri: Uri) {
        try {
            DocumentsContract.deleteDocument(context.contentResolver, uri)
        } catch (_: Exception) { // Not every provider can delete. The file is unreadable in any case.
        }
    }

    private companion object { const val END = -1 }
}
