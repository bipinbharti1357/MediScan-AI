package com.example.mediscanai.presentation.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.mediscanai.core.toAppError
import com.example.mediscanai.domain.usecase.Dashboard
import com.example.mediscanai.domain.usecase.ObserveDashboardUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

sealed interface HomeUiState {
    data object Loading : HomeUiState
    data class Ready(val dashboard: Dashboard) : HomeUiState
    data class Error(val message: String) : HomeUiState
}

@HiltViewModel
class HomeViewModel @Inject constructor(observeDashboard: ObserveDashboardUseCase) : ViewModel() {
    val state: StateFlow<HomeUiState> = observeDashboard()
        .map<Dashboard, HomeUiState>(HomeUiState::Ready)
        .catch { emit(HomeUiState.Error(it.toAppError().userMessage)) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState.Loading)
}
