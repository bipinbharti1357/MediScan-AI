package com.example.mediscanai.data.local

import androidx.room.TypeConverter
import com.example.mediscanai.domain.model.ParameterNote
import java.time.Instant
import java.time.LocalDate
import org.json.JSONArray
import org.json.JSONObject

/** Enums are stored by name, which Room does by default. */
class Converters {
    @TypeConverter fun dateToLong(v: LocalDate): Long = v.toEpochDay()
    @TypeConverter fun longToDate(v: Long): LocalDate = LocalDate.ofEpochDay(v)
    @TypeConverter fun instantToLong(v: Instant): Long = v.toEpochMilli()
    @TypeConverter fun longToInstant(v: Long): Instant = Instant.ofEpochMilli(v)

    @TypeConverter fun stringsToJson(v: List<String>): String = JSONArray(v).toString()
    @TypeConverter fun jsonToStrings(v: String): List<String> =
        JSONArray(v).let { a -> List(a.length(), a::getString) }

    @TypeConverter fun notesToJson(v: List<ParameterNote>): String =
        JSONArray(v.map { JSONObject().put("name", it.parameterName).put("text", it.text) }).toString()
    @TypeConverter fun jsonToNotes(v: String): List<ParameterNote> = JSONArray(v).let { a ->
        List(a.length()) { i -> a.getJSONObject(i).let { ParameterNote(it.getString("name"), it.getString("text")) } }
    }
}
