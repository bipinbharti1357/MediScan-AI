package com.example.mediscanai.data.repository

import androidx.room.withTransaction
import com.example.mediscanai.core.AppError
import com.example.mediscanai.core.IoDispatcher
import com.example.mediscanai.data.local.MediScanDatabase
import com.example.mediscanai.data.local.PersonEntity
import com.example.mediscanai.domain.model.Person
import com.example.mediscanai.domain.repository.PeopleRepository
import dagger.Lazy
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map

@Singleton
class PeopleRepositoryImpl @Inject constructor(
    /** Lazy for the same reason as in [ReportRepositoryImpl]. */
    private val database: Lazy<MediScanDatabase>,
    @param:IoDispatcher private val io: CoroutineDispatcher,
) : PeopleRepository {

    override fun observePeople(): Flow<List<Person>> = flow {
        emitAll(database.get().personDao().observeAll().map { rows -> rows.map { Person(it.id, it.name) } })
    }.flowOn(io)

    override suspend fun add(name: String): Long = change { db ->
        db.personDao().insert(PersonEntity(name = db.checkedName(name, ownId = null)))
    }

    override suspend fun rename(id: Long, name: String) = change { db ->
        db.personDao().rename(id, db.checkedName(name, ownId = id))
    }

    override suspend fun delete(id: Long) = change { db ->
        if (db.reportDao().countForPerson(id) > 0) throw AppError.PersonHasReports()
        if (db.personDao().all().none { it.id != id }) throw AppError.LastPerson()
        db.personDao().delete(id)
    }

    /** Two people with the same name couldn't be told apart when choosing who a report is for. */
    private suspend fun MediScanDatabase.checkedName(name: String, ownId: Long?): String {
        val clean = name.trim().take(Person.MAX_NAME)
        if (clean.isEmpty()) throw AppError.NameMissing()
        if (personDao().all().any { it.id != ownId && it.name.equals(clean, ignoreCase = true) }) throw AppError.NameTaken()
        return clean
    }

    private suspend fun <T> change(block: suspend (MediScanDatabase) -> T): T = storageCall(io) {
        val db = database.get()
        db.withTransaction { block(db) }
    }
}
