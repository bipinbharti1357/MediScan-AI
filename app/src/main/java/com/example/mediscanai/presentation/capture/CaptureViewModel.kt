package com.example.mediscanai.presentation.capture

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.mediscanai.core.resultOf
import com.example.mediscanai.core.toAppError
import com.example.mediscanai.domain.model.DocumentSourceType
import com.example.mediscanai.domain.model.ReportDraft
import com.example.mediscanai.domain.repository.DraftRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class CaptureUiState(
    val draft: ReportDraft? = null,
    val isBusy: Boolean = false,
    val error: String? = null,
)

sealed interface CaptureEvent {
    data class DocumentsPicked(val uris: List<String>, val source: DocumentSourceType) : CaptureEvent
    data class PhotoTaken(val path: String) : CaptureEvent
    data object PhotoFailed : CaptureEvent
    data class RotatePage(val id: String) : CaptureEvent
    data class RemovePage(val id: String) : CaptureEvent
    data object Discard : CaptureEvent
    data object ErrorShown : CaptureEvent
}

sealed interface CaptureEffect {
    data object DocumentReady : CaptureEffect
}

/** Shared logic of the upload, camera and preview screens; the draft itself lives in the repository. */
@HiltViewModel
class CaptureViewModel @Inject constructor(private val drafts: DraftRepository) : ViewModel() {

    private val busy = MutableStateFlow(false)
    private val error = MutableStateFlow<String?>(null)
    private val effectChannel = Channel<CaptureEffect>(Channel.BUFFERED)
    val effects = effectChannel.receiveAsFlow()

    val state: StateFlow<CaptureUiState> = combine(drafts.draft, busy, error, ::CaptureUiState)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CaptureUiState(drafts.draft.value))

    fun newCapturePath(): String = drafts.newCapturePath()

    fun onEvent(event: CaptureEvent) {
        when (event) {
            is CaptureEvent.DocumentsPicked -> if (event.uris.isNotEmpty()) work {
                drafts.import(event.uris, event.source)
                effectChannel.send(CaptureEffect.DocumentReady)
            }
            is CaptureEvent.PhotoTaken -> work { drafts.addCapture(event.path) }
            CaptureEvent.PhotoFailed -> error.value = "The photo couldn't be taken. Please try again."
            is CaptureEvent.RotatePage -> drafts.rotatePage(event.id)
            is CaptureEvent.RemovePage -> work { drafts.removePage(event.id) }
            CaptureEvent.Discard -> work { drafts.clear() }
            CaptureEvent.ErrorShown -> error.value = null
        }
    }

    private fun work(block: suspend () -> Unit) {
        if (!busy.compareAndSet(expect = false, update = true)) return
        viewModelScope.launch {
            try {
                resultOf { block() }.onFailure { error.value = it.toAppError().userMessage }
            } finally {
                busy.value = false
            }
        }
    }
}
