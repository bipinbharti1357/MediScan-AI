package com.example.mediscanai.presentation.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.mediscanai.core.resultOf
import com.example.mediscanai.core.toAppError
import com.example.mediscanai.domain.model.AppSettings
import com.example.mediscanai.domain.model.ThemeMode
import com.example.mediscanai.domain.repository.SettingsRepository
import com.example.mediscanai.domain.usecase.DeleteAllDataUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SettingsUiState(val settings: AppSettings = AppSettings(), val message: String? = null)

sealed interface SettingsEvent {
    data class ThemeChanged(val mode: ThemeMode) : SettingsEvent
    data class EnhanceImagesChanged(val enabled: Boolean) : SettingsEvent
    data class KeepPagesChanged(val enabled: Boolean) : SettingsEvent
    data class BlockScreenshotsChanged(val enabled: Boolean) : SettingsEvent
    data object DeleteAllData : SettingsEvent
    data object MessageShown : SettingsEvent
}

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val repository: SettingsRepository,
    private val deleteAllData: DeleteAllDataUseCase,
) : ViewModel() {

    private val message = MutableStateFlow<String?>(null)

    val state: StateFlow<SettingsUiState> = combine(repository.settings, message, ::SettingsUiState)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SettingsUiState())

    fun onEvent(event: SettingsEvent) {
        when (event) {
            is SettingsEvent.ThemeChanged -> update { it.copy(themeMode = event.mode) }
            is SettingsEvent.EnhanceImagesChanged -> update { it.copy(enhanceImages = event.enabled) }
            is SettingsEvent.KeepPagesChanged -> update { it.copy(keepPageImages = event.enabled) }
            is SettingsEvent.BlockScreenshotsChanged -> update { it.copy(blockScreenshots = event.enabled) }
            SettingsEvent.DeleteAllData -> viewModelScope.launch {
                message.value = resultOf { deleteAllData() }
                    .fold({ "All reports were deleted" }, { it.toAppError().userMessage })
            }
            SettingsEvent.MessageShown -> message.value = null
        }
    }

    private fun update(transform: (AppSettings) -> AppSettings) {
        viewModelScope.launch {
            resultOf { repository.update(transform) }.onFailure { message.value = it.toAppError().userMessage }
        }
    }
}
