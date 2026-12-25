package com.example.mediscanai.data.security

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject

/** Page images of saved reports, encrypted one file per page. */
class EncryptedPageStore @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val vault: KeyVault,
) {
    private val root get() = File(context.filesDir, "reports")
    private fun dir(reportId: Long) = File(root, reportId.toString())

    fun write(reportId: Long, index: Int, bytes: ByteArray) {
        val dir = dir(reportId).apply { mkdirs() }
        File(dir, "$index.enc").writeBytes(AesGcm.encrypt(vault.fileKey(), bytes))
    }

    fun read(reportId: Long, index: Int): ByteArray? =
        File(dir(reportId), "$index.enc").takeIf(File::exists)?.let { AesGcm.decrypt(vault.fileKey(), it.readBytes()) }

    fun delete(reportId: Long) { dir(reportId).deleteRecursively() }
    fun deleteAll() { root.deleteRecursively() }
}
