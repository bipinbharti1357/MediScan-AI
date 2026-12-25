package com.example.mediscanai.presentation.report

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.mediscanai.core.AppError
import com.example.mediscanai.core.toAppError
import com.example.mediscanai.domain.catalog.ParameterCatalog
import com.example.mediscanai.domain.catalog.ParameterDefinition
import com.example.mediscanai.domain.model.MedicalParameter
import com.example.mediscanai.domain.usecase.ObserveReportUseCase
import com.example.mediscanai.domain.usecase.ObserveTrendUseCase
import com.example.mediscanai.domain.usecase.Trend
import com.example.mediscanai.presentation.navigation.Routes
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

sealed interface ParameterUiState {
    data object Loading : ParameterUiState
    data class Ready(
        val parameter: MedicalParameter,
        /** Null for tests that aren't in the catalog. */
        val definition: ParameterDefinition?,
        val trend: Trend,
    ) : ParameterUiState
    data class Error(val message: String) : ParameterUiState
}

@HiltViewModel
class ParameterViewModel @Inject constructor(
    savedState: SavedStateHandle,
    observeReport: ObserveReportUseCase,
    observeTrend: ObserveTrendUseCase,
) : ViewModel() {

    private val reportId: Long = checkNotNull(savedState[Routes.REPORT_ID])
    private val parameterId: Long = checkNotNull(savedState[Routes.PARAMETER_ID])

    @OptIn(ExperimentalCoroutinesApi::class)
    val state: StateFlow<ParameterUiState> = observeReport(reportId)
        .flatMapLatest { report ->
            if (report == null) throw AppError.NotFound()
            val parameter = report.parameters.find { it.id == parameterId } ?: throw AppError.NotFound()
            val trend = parameter.key?.let { observeTrend(report.personId, it, parameter.unit) } ?: flowOf(Trend(emptyList(), 0))
            trend.map<Trend, ParameterUiState> {
                ParameterUiState.Ready(parameter, ParameterCatalog.find(parameter.key), it)
            }
        }
        .catch { emit(ParameterUiState.Error(it.toAppError().userMessage)) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ParameterUiState.Loading)
}
