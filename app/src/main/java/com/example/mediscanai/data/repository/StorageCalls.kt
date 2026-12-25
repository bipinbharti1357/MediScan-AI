package com.example.mediscanai.data.repository

import android.database.SQLException
import com.example.mediscanai.core.AppError
import java.io.IOException
import java.security.GeneralSecurityException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

/** Runs [block] on [io] and reports database, file and encryption failures as [AppError.Storage]. */
internal suspend fun <T> storageCall(io: CoroutineDispatcher, block: suspend () -> T): T = withContext(io) {
    try {
        block()
    } catch (e: SQLException) {
        throw AppError.Storage(e)
    } catch (e: IOException) {
        throw AppError.Storage(e)
    } catch (e: GeneralSecurityException) {
        throw AppError.Storage(e)
    }
}
