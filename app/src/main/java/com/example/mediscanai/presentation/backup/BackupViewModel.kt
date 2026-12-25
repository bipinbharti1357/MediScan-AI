package com.example.mediscanai.presentation.backup

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.mediscanai.core.AppError
import com.example.mediscanai.core.resultOf
import com.example.mediscanai.core.toAppError
import com.example.mediscanai.domain.repository.BackupRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class BackupUiState(
    /** What is happening now, or null when idle. */
    val progress: String? = null,
    /** Outcome of the last backup or restore. */
    val result: String? = null,
    val error: String? = null,
    /** The chosen backup, waiting for its password. */
    val restoreSource: String? = null,
)

sealed interface BackupEvent {
    /** Comes before [TargetPicked]. */
    data class PasswordChosen(val password: String) : BackupEvent
    /** Null when the user cancelled. */
    data class TargetPicked(val uri: String?) : BackupEvent
    data class SourcePicked(val uri: String?) : BackupEvent
    data class Restore(val password: String) : BackupEvent
    data object CancelRestore : BackupEvent
    data object ErrorShown : BackupEvent
}

@HiltViewModel
class BackupViewModel @Inject constructor(private val backups: BackupRepository) : ViewModel() {

    private val mutableState = MutableStateFlow(BackupUiState())
    val state = mutableState.asStateFlow()

    /** Only in memory, never in saved instance state, which Android writes to disk. */
    private var password: String? = null

    fun onEvent(event: BackupEvent) {
        when (event) {
            is BackupEvent.PasswordChosen -> password = event.password
            is BackupEvent.TargetPicked -> {
                val chosen = password
                password = null
                when {
                    event.uri == null -> Unit
                    // Android stopped the app while the file picker was open.
                    chosen == null -> mutableState.update { it.copy(error = AppError.Unknown().userMessage) }
                    else -> run("Saving backup…") { "Backup saved with ${reports(backups.export(event.uri, chosen))}." }
                }
            }
            is BackupEvent.SourcePicked -> mutableState.update { it.copy(restoreSource = event.uri) }
            is BackupEvent.Restore -> {
                val source = mutableState.value.restoreSource ?: return
                run("Restoring…") {
                    val summary = backups.restore(source, event.password)
                    val skipped = if (summary.alreadyHere == 0) "" else " ${reports(summary.alreadyHere)} already on this device."
                    "${reports(summary.added)} restored.$skipped"
                }
            }
            BackupEvent.CancelRestore -> mutableState.update { it.copy(restoreSource = null) }
            BackupEvent.ErrorShown -> mutableState.update { it.copy(error = null) }
        }
    }

    private fun run(progress: String, action: suspend () -> String) {
        if (mutableState.value.progress != null) return
        mutableState.value = BackupUiState(progress = progress)
        viewModelScope.launch {
            mutableState.value = resultOf { action() }
                .fold({ BackupUiState(result = it) }, { BackupUiState(error = it.toAppError().userMessage) })
        }
    }

    private fun reports(count: Int) = if (count == 1) "1 report" else "$count reports"
}
