package com.example.mediscanai.presentation.report

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.mediscanai.core.AppError
import com.example.mediscanai.core.resultOf
import com.example.mediscanai.core.toAppError
import com.example.mediscanai.domain.model.MedicalReport
import com.example.mediscanai.domain.model.Person
import com.example.mediscanai.domain.repository.PeopleRepository
import com.example.mediscanai.domain.repository.ReportRepository
import com.example.mediscanai.domain.usecase.DeleteReportUseCase
import com.example.mediscanai.domain.usecase.ObserveReportUseCase
import com.example.mediscanai.presentation.navigation.Routes
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface ReportUiState {
    data object Loading : ReportUiState
    data class Ready(val report: MedicalReport) : ReportUiState
    data class Error(val message: String) : ReportUiState
}

sealed interface ReportEvent {
    data class SaveNotes(val notes: String) : ReportEvent
    data class MoveTo(val person: Person) : ReportEvent
    data object Delete : ReportEvent
    data object MessageShown : ReportEvent
}

/** Used by the analysis, AI summary and report details screens. */
@HiltViewModel
class ReportViewModel @Inject constructor(
    savedState: SavedStateHandle,
    observeReport: ObserveReportUseCase,
    private val deleteReport: DeleteReportUseCase,
    private val reports: ReportRepository,
    people: PeopleRepository,
) : ViewModel() {

    private val reportId: Long = checkNotNull(savedState[Routes.REPORT_ID])

    private val mutableMessage = MutableStateFlow<String?>(null)
    val message = mutableMessage.asStateFlow()

    private val deletedChannel = Channel<Unit>(Channel.BUFFERED)
    val deleted = deletedChannel.receiveAsFlow()

    val state: StateFlow<ReportUiState> = observeReport(reportId)
        .map { if (it == null) ReportUiState.Error(AppError.NotFound().userMessage) else ReportUiState.Ready(it) }
        .catch { emit(ReportUiState.Error(it.toAppError().userMessage)) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ReportUiState.Loading)

    /** Empty while loading or when unavailable; the report itself can still be shown. */
    val people: StateFlow<List<Person>> = people.observePeople()
        .catch { emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun onEvent(event: ReportEvent) {
        when (event) {
            is ReportEvent.SaveNotes -> viewModelScope.launch {
                resultOf { reports.updateNotes(reportId, event.notes.trim()) }
                    .onSuccess { mutableMessage.value = "Notes saved" }
                    .onFailure { mutableMessage.value = it.toAppError().userMessage }
            }
            is ReportEvent.MoveTo -> viewModelScope.launch {
                resultOf { reports.moveToPerson(reportId, event.person.id) }
                    .onSuccess { mutableMessage.value = "Moved to ${event.person.name}" }
                    .onFailure { mutableMessage.value = it.toAppError().userMessage }
            }
            ReportEvent.Delete -> viewModelScope.launch {
                resultOf { deleteReport(reportId) }
                    .onSuccess { deletedChannel.send(Unit) }
                    .onFailure { mutableMessage.value = it.toAppError().userMessage }
            }
            ReportEvent.MessageShown -> mutableMessage.value = null
        }
    }

    suspend fun loadPage(index: Int): ByteArray? = resultOf { reports.loadPage(reportId, index) }.getOrNull()
}
