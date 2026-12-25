package com.example.mediscanai.data.backup

import com.example.mediscanai.core.AppError
import com.example.mediscanai.data.local.Converters
import com.example.mediscanai.data.local.MedicalParameterEntity
import com.example.mediscanai.data.local.MedicalReportEntity
import com.example.mediscanai.data.local.PersonEntity
import com.example.mediscanai.data.local.ReportAnalysisEntity
import com.example.mediscanai.data.local.ReportWithDetails
import com.example.mediscanai.domain.model.ParameterStatus
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** Ids are those of the phone that made the backup. They only link the entries to each other. */
internal data class BackupContent(val people: List<PersonEntity>, val reports: List<ReportWithDetails>)

/**
 * Everything except page images, as JSON. Old backups must stay readable: give a new field a default when it is
 * missing, and raise [VERSION] only when an older app would misread the data.
 */
internal object BackupCodec {
    private const val VERSION = 1
    private val converters = Converters()

    fun encode(content: BackupContent): ByteArray = JSONObject()
        .put("version", VERSION)
        .put("people", JSONArray(content.people.map { JSONObject().put("id", it.id).put("name", it.name) }))
        .put("reports", JSONArray(content.reports.map(::report)))
        .toString().toByteArray()

    fun decode(bytes: ByteArray): BackupContent = try {
        val root = JSONObject(String(bytes))
        if (root.getInt("version") > VERSION) throw AppError.BackupTooNew()
        val people = root.getJSONArray("people").objects().map { PersonEntity(it.getLong("id"), it.getString("name")) }
        val reports = root.getJSONArray("reports").objects().map(::report)
        if (reports.any { r -> people.none { it.id == r.report.personId } }) throw AppError.BackupDamaged()
        BackupContent(people, reports)
    } catch (e: JSONException) {
        throw AppError.BackupDamaged(e)
    } catch (e: IllegalArgumentException) { // An unknown enum name.
        throw AppError.BackupDamaged(e)
    }

    private fun report(r: ReportWithDetails) = JSONObject()
        .put("personId", r.report.personId)
        .put("title", r.report.title)
        .put("type", r.report.type.name)
        .put("reportDate", converters.dateToLong(r.report.reportDate))
        .put("createdAt", converters.instantToLong(r.report.createdAt))
        .put("source", r.report.source.name)
        .put("pageCount", r.report.pageCount)
        .put("notes", r.report.notes)
        .put("parameters", JSONArray(r.parameters.sortedBy { it.position }.map(::parameter)))
        .also { json -> r.analysis?.let { json.put("analysis", analysis(it)) } }

    private fun report(o: JSONObject) = ReportWithDetails(
        report = MedicalReportEntity(
            personId = o.getLong("personId"),
            title = o.getString("title"),
            type = enumValueOf(o.getString("type")),
            reportDate = converters.longToDate(o.getLong("reportDate")),
            createdAt = converters.longToInstant(o.getLong("createdAt")),
            source = enumValueOf(o.getString("source")),
            pageCount = o.getInt("pageCount"),
            notes = o.getString("notes"),
        ),
        parameters = o.getJSONArray("parameters").objects().mapIndexed(::parameter),
        analysis = o.optJSONObject("analysis")?.let(::analysis),
    )

    // Absent fields mean null: JSONObject.put drops null values.
    private fun parameter(p: MedicalParameterEntity) = JSONObject()
        .put("key", p.parameterKey)
        .put("name", p.name)
        .put("value", p.value)
        .put("qualifier", p.qualifier.name)
        .put("unit", p.unit)
        .put("rangeLow", p.rangeLow as Any?)
        .put("rangeHigh", p.rangeHigh as Any?)
        .put("rangeLowInclusive", p.rangeLowInclusive)
        .put("rangeHighInclusive", p.rangeHighInclusive)
        .put("labFlag", p.labFlag?.name)
        .put("status", p.status.name)
        .put("textValue", p.textValue)
        .put("expectedText", p.expectedText)

    private fun parameter(position: Int, o: JSONObject) = MedicalParameterEntity(
        reportId = 0,
        position = position,
        parameterKey = o.text("key"),
        name = o.getString("name"),
        value = o.getDouble("value"),
        qualifier = enumValueOf(o.getString("qualifier")),
        unit = o.getString("unit"),
        rangeLow = if (o.has("rangeLow")) o.getDouble("rangeLow") else null,
        rangeHigh = if (o.has("rangeHigh")) o.getDouble("rangeHigh") else null,
        rangeLowInclusive = o.getBoolean("rangeLowInclusive"),
        rangeHighInclusive = o.getBoolean("rangeHighInclusive"),
        labFlag = o.text("labFlag")?.let { enumValueOf<ParameterStatus>(it) },
        status = enumValueOf(o.getString("status")),
        textValue = o.text("textValue"),
        expectedText = o.text("expectedText"),
    )

    private fun analysis(a: ReportAnalysisEntity) = JSONObject()
        .put("overview", a.overview)
        .put("abnormalNotes", JSONArray(converters.notesToJson(a.abnormalNotes)))
        .put("observations", JSONArray(a.observations))
        .put("doctorQuestions", JSONArray(a.doctorQuestions))
        .put("generatedAt", converters.instantToLong(a.generatedAt))
        .put("engine", a.engine)

    private fun analysis(o: JSONObject) = ReportAnalysisEntity(
        reportId = 0,
        overview = o.getString("overview"),
        abnormalNotes = converters.jsonToNotes(o.getJSONArray("abnormalNotes").toString()),
        observations = converters.jsonToStrings(o.getJSONArray("observations").toString()),
        doctorQuestions = converters.jsonToStrings(o.getJSONArray("doctorQuestions").toString()),
        generatedAt = converters.longToInstant(o.getLong("generatedAt")),
        engine = o.getString("engine"),
    )

    private fun JSONObject.text(name: String): String? = if (has(name)) getString(name) else null
    private fun JSONArray.objects(): List<JSONObject> = List(length(), ::getJSONObject)
}
