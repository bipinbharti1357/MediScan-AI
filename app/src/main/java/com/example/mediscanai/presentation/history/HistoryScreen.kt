package com.example.mediscanai.presentation.history

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.mediscanai.domain.model.ReportFilter
import com.example.mediscanai.domain.model.ReportSummaryItem
import com.example.mediscanai.domain.model.ReportType
import com.example.mediscanai.presentation.components.AppScaffold
import com.example.mediscanai.presentation.components.ConfirmDialog
import com.example.mediscanai.presentation.components.DateRangeDialog
import com.example.mediscanai.presentation.components.LoadingState
import com.example.mediscanai.presentation.components.MessageState
import com.example.mediscanai.presentation.components.ReportCard
import com.example.mediscanai.presentation.components.display
import com.example.mediscanai.presentation.people.PersonSwitcher

@Composable
fun HistoryScreen(
    onReport: (Long) -> Unit,
    onUpload: () -> Unit,
    onManagePeople: () -> Unit,
    bottomBar: @Composable () -> Unit,
    viewModel: HistoryViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var toDelete by remember { mutableStateOf<ReportSummaryItem?>(null) }

    AppScaffold(
        "Reports", message = state.error, onMessageShown = { viewModel.onEvent(HistoryEvent.ErrorShown) },
        actions = { PersonSwitcher(onManagePeople) }, bottomBar = bottomBar,
    ) { padding ->
        Column(Modifier.padding(padding)) {
            FilterBar(state.filter, viewModel::onEvent)
            val reports = state.reports
            when {
                reports == null -> LoadingState()
                reports.isEmpty() && state.filter.isActive ->
                    MessageState(Icons.Outlined.SearchOff, "No matching reports", "Try a different name, type or date.")
                reports.isEmpty() -> MessageState(
                    Icons.Outlined.FolderOpen, "No reports yet", "Reports you analyse are saved here.", action = "Add report", onAction = onUpload,
                )
                else -> LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(reports, { it.id }) { report ->
                        ReportCard(report, { onReport(report.id) }) {
                            IconButton({ toDelete = report }) { Icon(Icons.Outlined.Delete, "Delete ${report.title}") }
                        }
                    }
                }
            }
        }
    }
    toDelete?.let { report ->
        ConfirmDialog(
            "Delete \"${report.title}\"?", "The report will be permanently deleted from this device.", "Delete",
            onConfirm = { viewModel.onEvent(HistoryEvent.Delete(report.id)) }, onDismiss = { toDelete = null },
        )
    }
}

@Composable
private fun FilterBar(filter: ReportFilter, onEvent: (HistoryEvent) -> Unit) {
    var datesOpen by remember { mutableStateOf(false) }
    // Kept locally so typing isn't delayed by the round trip through the ViewModel.
    var query by remember { mutableStateOf(filter.query) }
    val hasDates = filter.from != null || filter.to != null
    Column(Modifier.padding(horizontal = 16.dp)) {
        OutlinedTextField(
            query, { query = it; onEvent(HistoryEvent.QueryChanged(it)) }, Modifier.fillMaxWidth(),
            placeholder = { Text("Search by name") }, singleLine = true,
            leadingIcon = { Icon(Icons.Default.Search, null) },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton({ query = ""; onEvent(HistoryEvent.QueryChanged("")) }) { Icon(Icons.Default.Close, "Clear search") }
                }
            },
        )
        Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
            TypeFilter(filter.type) { onEvent(HistoryEvent.TypeChanged(it)) }
            FilterChip(
                selected = hasDates,
                onClick = { if (hasDates) onEvent(HistoryEvent.DatesChanged(null, null)) else datesOpen = true },
                label = {
                    Text(if (hasDates) "${filter.from?.display().orEmpty()} – ${filter.to?.display().orEmpty()}" else "Any date")
                },
                leadingIcon = { Icon(Icons.Outlined.CalendarMonth, null) },
                trailingIcon = { if (hasDates) Icon(Icons.Default.Close, "Clear dates") },
            )
        }
    }
    if (datesOpen) {
        DateRangeDialog(filter.from, filter.to, { from, to -> onEvent(HistoryEvent.DatesChanged(from, to)) }) { datesOpen = false }
    }
}

@Composable
private fun TypeFilter(selected: ReportType?, onSelected: (ReportType?) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        FilterChip(
            selected = selected != null,
            onClick = { open = true },
            label = { Text(selected?.label ?: ANY_TYPE) },
            trailingIcon = { Icon(Icons.Default.ArrowDropDown, null) },
        )
        DropdownMenu(open, { open = false }) {
            (listOf(null) + ReportType.entries).forEach { type ->
                DropdownMenuItem({ Text(type?.label ?: ANY_TYPE) }, { onSelected(type); open = false })
            }
        }
    }
}

private const val ANY_TYPE = "Any type"
