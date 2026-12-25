package com.example.mediscanai.domain.usecase

import com.example.mediscanai.core.AppError
import com.example.mediscanai.domain.model.People
import com.example.mediscanai.domain.repository.PeopleRepository
import com.example.mediscanai.domain.repository.SettingsRepository
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

class ObservePeopleUseCase @Inject constructor(
    private val people: PeopleRepository,
    private val settings: SettingsRepository,
) {
    operator fun invoke(): Flow<People> = combine(
        people.observePeople(),
        settings.settings.map { it.activePersonId }.distinctUntilChanged(),
    ) { all, activeId ->
        People(all, all.find { it.id == activeId } ?: all.firstOrNull() ?: throw AppError.Storage())
    }

    /** Changes only when another person is chosen, not when someone is renamed. */
    fun activeId(): Flow<Long> = invoke().map { it.active.id }.distinctUntilChanged()
}

class SelectPersonUseCase @Inject constructor(private val settings: SettingsRepository) {
    suspend operator fun invoke(id: Long) = settings.update { it.copy(activePersonId = id) }
}
