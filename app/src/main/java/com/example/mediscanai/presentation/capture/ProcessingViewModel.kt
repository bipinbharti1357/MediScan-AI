package com.example.mediscanai.presentation.capture

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.mediscanai.core.toAppError
import com.example.mediscanai.domain.usecase.ExtractReportUseCase
import com.example.mediscanai.domain.usecase.ExtractionProgress
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach

sealed interface ProcessingUiState {
    data class Running(val progress: ExtractionProgress?) : ProcessingUiState
    data object Finished : ProcessingUiState
    data class Failed(val message: String) : ProcessingUiState
}

@HiltViewModel
class ProcessingViewModel @Inject constructor(private val extractReport: ExtractReportUseCase) : ViewModel() {

    private val mutableState = MutableStateFlow<ProcessingUiState>(ProcessingUiState.Running(null))
    val state = mutableState.asStateFlow()
    private var job: Job? = null

    init { start() }

    fun retry() = start()

    private fun start() {
        job?.cancel()
        mutableState.value = ProcessingUiState.Running(null)
        job = extractReport()
            .onEach {
                mutableState.value =
                    if (it == ExtractionProgress.Done) ProcessingUiState.Finished else ProcessingUiState.Running(it)
            }
            .catch { mutableState.value = ProcessingUiState.Failed(it.toAppError().userMessage) }
            .launchIn(viewModelScope)
    }
}
