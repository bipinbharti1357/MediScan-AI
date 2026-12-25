package com.example.mediscanai.presentation.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.mediscanai.core.resultOf
import com.example.mediscanai.core.toAppError
import com.example.mediscanai.domain.model.ReportFilter
import com.example.mediscanai.domain.model.ReportSummaryItem
import com.example.mediscanai.domain.model.ReportType
import com.example.mediscanai.domain.usecase.DeleteReportUseCase
import com.example.mediscanai.domain.usecase.SearchReportsUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class HistoryUiState(
    val filter: ReportFilter = ReportFilter(),
    /** Null while loading. */
    val reports: List<ReportSummaryItem>? = null,
    val error: String? = null,
)

sealed interface HistoryEvent {
    data class QueryChanged(val query: String) : HistoryEvent
    data class DatesChanged(val from: LocalDate?, val to: LocalDate?) : HistoryEvent
    /** Null shows every type. */
    data class TypeChanged(val type: ReportType?) : HistoryEvent
    data class Delete(val id: Long) : HistoryEvent
    data object ErrorShown : HistoryEvent
}

@HiltViewModel
class HistoryViewModel @Inject constructor(
    search: SearchReportsUseCase,
    private val deleteReport: DeleteReportUseCase,
) : ViewModel() {

    private val filter = MutableStateFlow(ReportFilter())
    private val error = MutableStateFlow<String?>(null)

    @OptIn(ExperimentalCoroutinesApi::class)
    private val reports = filter.flatMapLatest { f ->
        search(f).map<List<ReportSummaryItem>, List<ReportSummaryItem>?> { it }.catch {
            error.value = it.toAppError().userMessage
            emit(emptyList())
        }
    }

    val state: StateFlow<HistoryUiState> = combine(filter, reports, error, ::HistoryUiState)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HistoryUiState())

    fun onEvent(event: HistoryEvent) {
        when (event) {
            is HistoryEvent.QueryChanged -> filter.update { it.copy(query = event.query) }
            is HistoryEvent.DatesChanged -> filter.update { it.copy(from = event.from, to = event.to) }
            is HistoryEvent.TypeChanged -> filter.update { it.copy(type = event.type) }
            is HistoryEvent.Delete -> viewModelScope.launch {
                resultOf { deleteReport(event.id) }.onFailure { error.value = it.toAppError().userMessage }
            }
            HistoryEvent.ErrorShown -> error.value = null
        }
    }
}
