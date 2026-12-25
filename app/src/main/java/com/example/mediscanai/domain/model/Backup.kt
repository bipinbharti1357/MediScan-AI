package com.example.mediscanai.domain.model

/** @property alreadyHere reports in the backup that were on this device before, and were left alone */
data class RestoreSummary(val added: Int, val alreadyHere: Int)
