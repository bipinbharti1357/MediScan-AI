package com.example.mediscanai.presentation.report

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.mediscanai.domain.model.ParameterStatus
import com.example.mediscanai.domain.model.TrendPoint
import com.example.mediscanai.domain.model.formatValue
import com.example.mediscanai.domain.usecase.Trend
import com.example.mediscanai.presentation.components.AppCard
import com.example.mediscanai.presentation.components.AppScaffold
import com.example.mediscanai.presentation.components.DISCLAIMER
import com.example.mediscanai.presentation.components.LoadingState
import com.example.mediscanai.presentation.components.MessageState
import com.example.mediscanai.presentation.components.NoticeCard
import com.example.mediscanai.presentation.components.StatusChip
import com.example.mediscanai.presentation.components.TrendChart
import com.example.mediscanai.presentation.components.display

@Composable
fun ParameterScreen(onBack: () -> Unit, viewModel: ParameterViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    AppScaffold((state as? ParameterUiState.Ready)?.parameter?.name ?: "Test result", onBack) { padding ->
        when (val s = state) {
            ParameterUiState.Loading -> LoadingState(Modifier.padding(padding))
            is ParameterUiState.Error ->
                MessageState(Icons.Outlined.ErrorOutline, "Result unavailable", s.message, Modifier.padding(padding))
            is ParameterUiState.Ready -> Column(
                Modifier.padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
                Arrangement.spacedBy(12.dp),
            ) { ParameterContent(s) }
        }
    }
}

@Composable
private fun ParameterContent(s: ParameterUiState.Ready) {
    val p = s.parameter
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    AppCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("${p.displayValue} ${p.unit}".trim(), Modifier.weight(1f), style = MaterialTheme.typography.headlineMedium)
            StatusChip(p.status)
        }
        Text("${if (p.isWorded) "Laboratory reference" else "Laboratory range"}: ${p.referenceText ?: "not on the report"}", color = muted)
        if (p.referenceText == null && p.status != ParameterStatus.UNKNOWN) {
            Text("Status comes from the laboratory's own mark.", style = MaterialTheme.typography.bodySmall, color = muted)
        }
    }
    AppCard {
        Text("What it measures", style = MaterialTheme.typography.titleMedium)
        Text(
            s.definition?.about ?: "There is no description for this test yet. Your doctor can explain what it measures.",
            style = MaterialTheme.typography.bodyMedium,
        )
    }
    s.definition?.let { d ->
        if (p.status != ParameterStatus.LOW) AppCard {
            Text(if (p.isWorded) "When it is positive" else "When it is high", style = MaterialTheme.typography.titleMedium)
            Text(d.whenHigh, style = MaterialTheme.typography.bodyMedium)
        }
        if (p.status != ParameterStatus.HIGH) AppCard {
            Text(if (p.isWorded) "When it is negative" else "When it is low", style = MaterialTheme.typography.titleMedium)
            Text(d.whenLow, style = MaterialTheme.typography.bodyMedium)
        }
    }
    TrendCard(s.trend, p.textValue != null)
    NoticeCard(DISCLAIMER)
}

@Composable
private fun TrendCard(trend: Trend, showText: Boolean) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    AppCard {
        Text("Your trend", style = MaterialTheme.typography.titleMedium)
        if (showText && trend.textPoints.size > 1) {
            trend.textPoints.asReversed().forEach { point ->
                TrendRow("${point.textValue} ${point.unit}", point, point.expectedText?.let { "Expected $it" })
            }
        } else if (showText || trend.points.size < 2) {
            Text("Add another report with this test to see how it changes over time.", style = MaterialTheme.typography.bodyMedium)
        } else {
            TrendChart(trend.points)
            trend.points.asReversed().forEach { point ->
                TrendRow("${point.value.formatValue()} ${point.unit}", point, null)
            }
            Text("Laboratories use different methods, so small changes between them can be normal.", style = MaterialTheme.typography.bodySmall, color = muted)
        }
        val hiddenKind = if (showText) trend.points.size + trend.hiddenOtherUnits else trend.textPoints.size
        if (hiddenKind > 0) {
            val kind = if (showText) "a number" else "a word or count"
            Text("$hiddenKind reported as $kind not shown.", style = MaterialTheme.typography.bodySmall, color = muted)
        }
        if (!showText && trend.hiddenOtherUnits > 0) {
            Text("${trend.hiddenOtherUnits} in a different unit not shown.", style = MaterialTheme.typography.bodySmall, color = muted)
        }
    }
}

@Composable
private fun TrendRow(value: String, point: TrendPoint, reference: String?) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(value.trim(), style = MaterialTheme.typography.bodyMedium)
            Text(
                "${point.date.display()} · ${reference ?: "Range ${point.range?.format() ?: "not given"}"}",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        StatusChip(point.status)
    }
}
