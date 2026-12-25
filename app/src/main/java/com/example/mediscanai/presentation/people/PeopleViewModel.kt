package com.example.mediscanai.presentation.people

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.mediscanai.core.resultOf
import com.example.mediscanai.core.toAppError
import com.example.mediscanai.domain.model.People
import com.example.mediscanai.domain.repository.PeopleRepository
import com.example.mediscanai.domain.usecase.ObservePeopleUseCase
import com.example.mediscanai.domain.usecase.SelectPersonUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class PeopleUiState(
    /** Null while loading. */
    val people: People? = null,
    val message: String? = null,
)

sealed interface PeopleEvent {
    data class Select(val id: Long) : PeopleEvent
    data class Add(val name: String) : PeopleEvent
    data class Rename(val id: Long, val name: String) : PeopleEvent
    data class Delete(val id: Long) : PeopleEvent
    data object MessageShown : PeopleEvent
}

/** Used by the people screen and by [PersonSwitcher]. */
@HiltViewModel
class PeopleViewModel @Inject constructor(
    observePeople: ObservePeopleUseCase,
    private val selectPerson: SelectPersonUseCase,
    private val repository: PeopleRepository,
) : ViewModel() {

    private val message = MutableStateFlow<String?>(null)

    private val people = observePeople().map<People, People?> { it }.catch {
        message.value = it.toAppError().userMessage
        emit(null)
    }

    val state: StateFlow<PeopleUiState> = combine(people, message, ::PeopleUiState)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PeopleUiState())

    fun onEvent(event: PeopleEvent) {
        when (event) {
            is PeopleEvent.Select -> run { selectPerson(event.id) }
            is PeopleEvent.Add -> run { repository.add(event.name) }
            is PeopleEvent.Rename -> run { repository.rename(event.id, event.name) }
            is PeopleEvent.Delete -> run { repository.delete(event.id) }
            PeopleEvent.MessageShown -> message.value = null
        }
    }

    private fun run(action: suspend () -> Unit) {
        viewModelScope.launch { resultOf { action() }.onFailure { message.value = it.toAppError().userMessage } }
    }
}
