package com.example.mediscanai.presentation.navigation

object Routes {
    const val REPORT_ID = "reportId"
    const val PARAMETER_ID = "parameterId"

    const val SPLASH = "splash"
    const val ONBOARDING = "onboarding"
    const val HOME = "home"
    const val HISTORY = "history"
    const val SETTINGS = "settings"
    const val PEOPLE = "people"
    const val BACKUP = "backup"
    const val PRIVACY = "privacy"
    const val UPLOAD = "upload"
    const val CAMERA = "camera"
    const val PREVIEW = "preview"
    const val PROCESSING = "processing"
    const val REVIEW = "review"
    const val ANALYSIS = "analysis/{$REPORT_ID}"
    const val SUMMARY = "summary/{$REPORT_ID}"
    const val DETAILS = "details/{$REPORT_ID}"
    const val PARAMETER = "parameter/{$REPORT_ID}/{$PARAMETER_ID}"

    fun analysis(id: Long) = "analysis/$id"
    fun summary(id: Long) = "summary/$id"
    fun details(id: Long) = "details/$id"
    fun parameter(reportId: Long, parameterId: Long) = "parameter/$reportId/$parameterId"
}
