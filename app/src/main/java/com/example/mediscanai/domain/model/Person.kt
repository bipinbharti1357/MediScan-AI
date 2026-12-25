package com.example.mediscanai.domain.model

/** Someone whose reports are kept in the app. Every report belongs to exactly one person. */
data class Person(val id: Long, val name: String) {
    companion object {
        const val MAX_NAME = 40
    }
}

/** Everyone in the app, and the one whose reports are shown now. */
data class People(val all: List<Person>, val active: Person)
