package com.example.mediscanai.core

import kotlinx.coroutines.CancellationException

/**
 * Every failure the app knows how to explain. Messages are safe to show and never contain
 * report content.
 */
sealed class AppError(val userMessage: String, cause: Throwable? = null) : Exception(userMessage, cause) {
    class UnsupportedFormat : AppError("This file type isn't supported. Choose a PDF, JPG, PNG, WebP or HEIC file.")
    class FileTooLarge(limitMb: Int) : AppError("This file is larger than $limitMb MB. Choose a smaller file.")
    class TooManyPages(limit: Int) : AppError("A report can have at most $limit pages.")
    class EmptyDocument : AppError("This document has no pages to read.")
    class PasswordProtected : AppError("This PDF is password protected. Remove the password and try again.")
    class CorruptDocument(cause: Throwable? = null) :
        AppError("This file couldn't be opened. It may be damaged.", cause)
    class NoTextFound :
        AppError("No readable text was found. Try a sharper, well-lit photo with the page filling the frame.")
    class OcrFailed(cause: Throwable? = null) : AppError("Text recognition failed. Please try again.", cause)
    class DraftExpired : AppError("This scan is no longer available. Please add the report again.")
    class NothingToSave : AppError("Add at least one test result before continuing.")
    class NameMissing : AppError("Enter a name.")
    class NameTaken : AppError("There is already a person with this name.")
    class PersonHasReports : AppError("This person still has reports. Move or delete them first.")
    class PersonNotFound : AppError("This person is no longer in the app. Choose someone else.")
    class LastPerson : AppError("The app needs at least one person. You can rename this one instead.")
    class NothingToBackUp : AppError("There are no reports to back up yet.")
    class BackupNotWritten(cause: Throwable? = null) :
        AppError("The backup couldn't be saved there. Check the free space, or choose another place.", cause)
    class NotABackup : AppError("This isn't a MediScan AI backup file.")
    class BackupTooNew : AppError("This backup was made with a newer version of the app. Update the app and try again.")
    class BackupLocked : AppError("The password is wrong, or the file is damaged. Nothing was changed.")
    class BackupDamaged(cause: Throwable? = null) :
        AppError("This backup is damaged or incomplete. Nothing was changed.", cause)
    class NotFound : AppError("This report no longer exists.")
    class Storage(cause: Throwable? = null) : AppError("The report couldn't be read or saved on this device.", cause)
    class Unknown(cause: Throwable? = null) : AppError("Something went wrong. Please try again.", cause)
}

fun Throwable.toAppError(): AppError = this as? AppError ?: AppError.Unknown(this)

/** Like [runCatching], but never swallows coroutine cancellation and always fails with an [AppError]. */
inline fun <T> resultOf(block: () -> T): Result<T> = try {
    Result.success(block())
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    Result.failure(e.toAppError())
} catch (e: OutOfMemoryError) {
    Result.failure(AppError.Unknown(e))
}
