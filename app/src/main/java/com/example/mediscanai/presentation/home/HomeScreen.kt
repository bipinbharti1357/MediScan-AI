package com.example.mediscanai.presentation.home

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
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.mediscanai.domain.usecase.Dashboard
import com.example.mediscanai.presentation.components.AppCard
import com.example.mediscanai.presentation.components.AppScaffold
import com.example.mediscanai.presentation.components.LoadingState
import com.example.mediscanai.presentation.components.MessageState
import com.example.mediscanai.presentation.components.ReportCard
import com.example.mediscanai.presentation.components.SectionTitle
import com.example.mediscanai.presentation.components.StatusBreakdown
import com.example.mediscanai.presentation.people.PersonSwitcher

@Composable
fun HomeScreen(
    onUpload: () -> Unit,
    onScan: () -> Unit,
    onReport: (Long) -> Unit,
    onSeeAll: () -> Unit,
    onManagePeople: () -> Unit,
    bottomBar: @Composable () -> Unit,
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    AppScaffold("MediScan AI", actions = { PersonSwitcher(onManagePeople) }, bottomBar = bottomBar) { padding ->
        when (val s = state) {
            HomeUiState.Loading -> LoadingState(Modifier.padding(padding))
            is HomeUiState.Error ->
                MessageState(Icons.Outlined.ErrorOutline, "Couldn't load reports", s.message, Modifier.padding(padding))
            is HomeUiState.Ready -> DashboardContent(s.dashboard, padding, onUpload, onScan, onReport, onSeeAll)
        }
    }
}

@Composable
private fun DashboardContent(
    dashboard: Dashboard,
    padding: PaddingValues,
    onUpload: () -> Unit,
    onScan: () -> Unit,
    onReport: (Long) -> Unit,
    onSeeAll: () -> Unit,
) {
    val stats = dashboard.stats
    LazyColumn(
        Modifier.padding(padding),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { AddReportCard(onUpload, onScan) }
        if (stats.reportCount > 0) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    StatTile("${stats.reportCount}", "Reports analysed", Modifier.weight(1f))
                    StatTile("${stats.abnormalCount}", "Results outside range", Modifier.weight(1f))
                }
            }
            item {
                AppCard {
                    Text("All ${stats.parameterCount} results", style = MaterialTheme.typography.titleMedium)
                    StatusBreakdown(stats)
                }
            }
            item {
                AppCard {
                    Text("Reports by type", style = MaterialTheme.typography.titleMedium)
                    stats.reportsByType.entries.sortedByDescending { it.value }.forEach { (type, count) ->
                        Row {
                            Text(type.label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                            Text("$count", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SectionTitle("Recent reports", Modifier.weight(1f))
                if (stats.reportCount > 0) TextButton(onSeeAll) { Text("See all") }
            }
        }
        if (dashboard.recent.isEmpty()) {
            item {
                Text(
                    "Analysed reports will appear here.",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        items(dashboard.recent, { it.id }) { ReportCard(it, { onReport(it.id) }) }
    }
}

@Composable
private fun AddReportCard(onUpload: () -> Unit, onScan: () -> Unit) {
    Card(colors = CardDefaults.cardColors(MaterialTheme.colorScheme.primaryContainer)) {
        Column(Modifier.fillMaxWidth().padding(20.dp), Arrangement.spacedBy(12.dp)) {
            Text("Add a lab report", style = MaterialTheme.typography.titleLarge)
            Text("Read on this device and never uploaded.", style = MaterialTheme.typography.bodyMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(onUpload, Modifier.weight(1f)) {
                    Icon(Icons.Outlined.UploadFile, null, Modifier.size(18.dp))
                    Text("Upload", Modifier.padding(start = 8.dp))
                }
                OutlinedButton(onScan, Modifier.weight(1f)) {
                    Icon(Icons.Outlined.PhotoCamera, null, Modifier.size(18.dp))
                    Text("Scan", Modifier.padding(start = 8.dp))
                }
            }
        }
    }
}

@Composable
private fun StatTile(value: String, label: String, modifier: Modifier) {
    AppCard(modifier.semantics(mergeDescendants = true) {}) {
        Text(value, style = MaterialTheme.typography.headlineMedium)
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
