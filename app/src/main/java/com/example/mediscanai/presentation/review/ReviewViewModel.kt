package com.example.mediscanai.presentation.review

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.mediscanai.core.resultOf
import com.example.mediscanai.core.toAppError
import com.example.mediscanai.domain.model.Person
import com.example.mediscanai.domain.model.ReportType
import com.example.mediscanai.domain.repository.DraftRepository
import com.example.mediscanai.domain.usecase.AnalyzeAndSaveReportUseCase
import com.example.mediscanai.domain.usecase.ObservePeopleUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ReviewUiState(
    val expired: Boolean = false,
    val people: List<Person> = emptyList(),
    /** Who the report belongs to. Null until the people are loaded. */
    val person: Person? = null,
    val title: String = "",
    val type: ReportType = ReportType.GENERAL,
    val date: LocalDate,
    val dateWasFound: Boolean = true,
    val looksLikeLabReport: Boolean = true,
    val parameters: List<EditableParameter> = emptyList(),
    val testsWithoutResult: List<String> = emptyList(),
    val rawRows: List<String> = emptyList(),
    val editing: EditableParameter? = null,
    val isSaving: Boolean = false,
    val error: String? = null,
) {
    val attentionCount: Int get() = parameters.count { it.needsAttention }
    val canAnalyze: Boolean get() = parameters.isNotEmpty() && attentionCount == 0 && person != null && !isSaving
}

sealed interface ReviewEvent {
    data class PersonChanged(val person: Person) : ReviewEvent
    data class TitleChanged(val title: String) : ReviewEvent
    data class TypeChanged(val type: ReportType) : ReviewEvent
    data class DateChanged(val date: LocalDate) : ReviewEvent
    data class Edit(val id: Int) : ReviewEvent
    data object AddParameter : ReviewEvent
    data class EditingChanged(val parameter: EditableParameter) : ReviewEvent
    data object SaveEdit : ReviewEvent
    data object CancelEdit : ReviewEvent
    /** The user compared the value with the report and says it is right. */
    data class Confirm(val id: Int) : ReviewEvent
    data class Remove(val id: Int) : ReviewEvent
    data object Analyze : ReviewEvent
    data object ErrorShown : ReviewEvent
}

@HiltViewModel
class ReviewViewModel @Inject constructor(
    drafts: DraftRepository,
    private val analyzeAndSave: AnalyzeAndSaveReportUseCase,
    observePeople: ObservePeopleUseCase,
    clock: Clock,
) : ViewModel() {

    private val mutableState: MutableStateFlow<ReviewUiState>
    private var nextId = 0

    private val savedChannel = Channel<Long>(Channel.BUFFERED)
    /** Emits the id of the report once it has been analysed and stored. */
    val saved = savedChannel.receiveAsFlow()

    init {
        val today = LocalDate.now(clock)
        val draft = drafts.draft.value
        val extraction = draft?.extraction
        mutableState = MutableStateFlow(
            if (extraction == null) ReviewUiState(expired = true, date = today)
            else ReviewUiState(
                title = draft.suggestedTitle,
                type = extraction.type,
                date = extraction.reportDate ?: today,
                dateWasFound = extraction.reportDate != null,
                looksLikeLabReport = extraction.looksLikeLabReport,
                parameters = extraction.parameters.map { EditableParameter.from(nextId++, it) },
                testsWithoutResult = extraction.testsWithoutResult,
                rawRows = extraction.rows,
            ),
        )
        viewModelScope.launch {
            resultOf {
                observePeople().collect { people ->
                    // Keeps the user's choice, including after a rename on the people screen.
                    mutableState.update { s ->
                        s.copy(people = people.all, person = people.all.find { it.id == s.person?.id } ?: people.active)
                    }
                }
            }.onFailure { e -> mutableState.update { it.copy(error = e.toAppError().userMessage) } }
        }
    }

    val state = mutableState.asStateFlow()

    fun onEvent(event: ReviewEvent) {
        when (event) {
            is ReviewEvent.PersonChanged -> mutableState.update { it.copy(person = event.person) }
            is ReviewEvent.TitleChanged -> mutableState.update { it.copy(title = event.title.take(MAX_TITLE)) }
            is ReviewEvent.TypeChanged -> mutableState.update { it.copy(type = event.type) }
            is ReviewEvent.DateChanged -> mutableState.update { it.copy(date = event.date, dateWasFound = true) }
            is ReviewEvent.Edit -> mutableState.update { s -> s.copy(editing = s.parameters.find { it.id == event.id }) }
            ReviewEvent.AddParameter -> mutableState.update { it.copy(editing = EditableParameter(nextId++)) }
            is ReviewEvent.EditingChanged -> mutableState.update { it.copy(editing = event.parameter) }
            ReviewEvent.SaveEdit -> saveEdit()
            ReviewEvent.CancelEdit -> mutableState.update { it.copy(editing = null) }
            is ReviewEvent.Confirm -> mutableState.update { s ->
                s.copy(parameters = s.parameters.map { if (it.id == event.id) it.copy(reviewReasons = emptySet()) else it })
            }
            is ReviewEvent.Remove -> mutableState.update { s ->
                s.copy(parameters = s.parameters.filterNot { it.id == event.id }, editing = null)
            }
            ReviewEvent.Analyze -> analyze()
            ReviewEvent.ErrorShown -> mutableState.update { it.copy(error = null) }
        }
    }

    private fun saveEdit() = mutableState.update { s ->
        val edited = s.editing?.takeIf { it.invalidFields.isEmpty() }?.copy(reviewReasons = emptySet())
            ?: return@update s
        val exists = s.parameters.any { it.id == edited.id }
        s.copy(
            parameters = if (exists) s.parameters.map { if (it.id == edited.id) edited else it } else s.parameters + edited,
            editing = null,
        )
    }

    private fun analyze() {
        val s = mutableState.value
        val person = s.person
        if (!s.canAnalyze || person == null) return
        mutableState.update { it.copy(isSaving = true) }
        viewModelScope.launch {
            resultOf { analyzeAndSave(person.id, s.title, s.type, s.date, s.parameters.mapNotNull { it.toReviewed() }) }
                .onSuccess { savedChannel.send(it) } // Stays "saving" so a second tap can't store it twice.
                .onFailure { e -> mutableState.update { it.copy(isSaving = false, error = e.toAppError().userMessage) } }
        }
    }

    private companion object { const val MAX_TITLE = 80 }
}
