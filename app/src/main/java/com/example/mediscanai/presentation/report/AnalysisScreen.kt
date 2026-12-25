package com.example.mediscanai.presentation.report

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.mediscanai.domain.catalog.ParameterCatalog
import com.example.mediscanai.domain.model.MedicalReport
import com.example.mediscanai.presentation.components.AppCard
import com.example.mediscanai.presentation.components.AppScaffold
import com.example.mediscanai.presentation.components.BulletList
import com.example.mediscanai.presentation.components.DISCLAIMER
import com.example.mediscanai.presentation.components.LoadingState
import com.example.mediscanai.presentation.components.MessageState
import com.example.mediscanai.presentation.components.NoticeCard
import com.example.mediscanai.presentation.components.ParameterCard
import com.example.mediscanai.presentation.components.SectionTitle
import com.example.mediscanai.presentation.components.display

@Composable
internal fun ReportStateContent(state: ReportUiState, padding: PaddingValues, content: @Composable (MedicalReport) -> Unit) {
    when (state) {
        ReportUiState.Loading -> LoadingState(Modifier.padding(padding))
        is ReportUiState.Error ->
            MessageState(Icons.Outlined.ErrorOutline, "Report unavailable", state.message, Modifier.padding(padding))
        is ReportUiState.Ready -> content(state.report)
    }
}

@Composable
fun AnalysisScreen(
    onBack: () -> Unit,
    onParameter: (reportId: Long, parameterId: Long) -> Unit,
    onSummary: (Long) -> Unit,
    viewModel: ReportViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var onlyAbnormal by rememberSaveable { mutableStateOf(false) }

    AppScaffold("Analysis", onBack) { padding ->
        ReportStateContent(state, padding) { report ->
            val abnormal = report.parameters.filter { it.status.isAbnormal }
            LazyColumn(
                Modifier.padding(padding),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item {
                    Column {
                        Text(report.title, style = MaterialTheme.typography.titleLarge)
                        Text("${report.type.label} · ${report.reportDate.display()}", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                item {
                    Button({ onSummary(report.id) }, Modifier.fillMaxWidth()) {
                        Icon(Icons.Outlined.AutoAwesome, null, Modifier.size(18.dp))
                        Text("View summary", Modifier.padding(start = 8.dp))
                    }
                }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(!onlyAbnormal, { onlyAbnormal = false }, { Text("All (${report.parameters.size})") })
                        FilterChip(onlyAbnormal, { onlyAbnormal = true }, { Text("Outside range (${abnormal.size})") })
                    }
                }
                items(if (onlyAbnormal) abnormal else report.parameters, { it.id }) { p ->
                    ParameterCard(p, ParameterCatalog.find(p.key)?.about) { onParameter(report.id, p.id) }
                }
                if (onlyAbnormal && abnormal.isEmpty()) item { Text("No results are marked outside the laboratory's range.") }
                item { NoticeCard(DISCLAIMER) }
            }
        }
    }
}

@Composable
fun SummaryScreen(onBack: () -> Unit, viewModel: ReportViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    AppScaffold("Report summary", onBack) { padding ->
        ReportStateContent(state, padding) { report ->
            val analysis = report.analysis
            if (analysis == null) {
                MessageState(Icons.Outlined.ErrorOutline, "No summary", "There is no summary for this report.", Modifier.padding(padding))
                return@ReportStateContent
            }
            LazyColumn(
                Modifier.padding(padding),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item { NoticeCard(DISCLAIMER) }
                item {
                    AppCard {
                        Text("Overview", style = MaterialTheme.typography.titleMedium)
                        Text(analysis.overview, style = MaterialTheme.typography.bodyMedium)
                    }
                }
                if (analysis.abnormalNotes.isNotEmpty()) {
                    item { SectionTitle("Results outside the range") }
                    items(analysis.abnormalNotes) { note ->
                        AppCard {
                            Text(note.parameterName, style = MaterialTheme.typography.titleMedium)
                            Text(note.text, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
                item {
                    AppCard {
                        Text("Good to know", style = MaterialTheme.typography.titleMedium)
                        BulletList(analysis.observations)
                    }
                }
                item {
                    AppCard {
                        Text("Questions for your doctor", style = MaterialTheme.typography.titleMedium)
                        BulletList(analysis.doctorQuestions)
                    }
                }
                item {
                    Text(
                        "Generated on this device from the results you confirmed, using fixed rules and general health information.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
