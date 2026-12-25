package com.example.mediscanai.domain.analysis

import com.example.mediscanai.domain.model.MedicalParameter
import com.example.mediscanai.domain.model.ReportAnalysis
import com.example.mediscanai.domain.model.ReportType

/**
 * Produces the plain-language summary. The default implementation runs fully on the device.
 * A cloud or on-device LLM could be bound here instead, but anything that sends data off the
 * device must first obtain the user's explicit consent.
 */
interface SummaryGenerator {
    suspend fun generate(type: ReportType, parameters: List<MedicalParameter>): ReportAnalysis
}
