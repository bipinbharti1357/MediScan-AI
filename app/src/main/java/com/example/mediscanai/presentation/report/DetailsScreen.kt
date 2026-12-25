package com.example.mediscanai.presentation.report

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.mediscanai.domain.model.MedicalReport
import com.example.mediscanai.domain.model.Person
import com.example.mediscanai.presentation.components.AppCard
import com.example.mediscanai.presentation.components.AppScaffold
import com.example.mediscanai.presentation.components.ConfirmDialog
import com.example.mediscanai.presentation.components.ZoomableImage
import com.example.mediscanai.presentation.components.display
import com.example.mediscanai.presentation.components.rememberPageBitmap
import java.time.ZoneId

@Composable
fun DetailsScreen(
    onBack: () -> Unit,
    onAnalysis: (Long) -> Unit,
    onSummary: (Long) -> Unit,
    viewModel: ReportViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val people by viewModel.people.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    var confirmDelete by remember { mutableStateOf(false) }
    var openPage by rememberSaveable { mutableStateOf<Int?>(null) }
    LaunchedEffect(viewModel) { viewModel.deleted.collect { onBack() } }

    AppScaffold(
        title = "Report details",
        onBack = onBack,
        message = message,
        onMessageShown = { viewModel.onEvent(ReportEvent.MessageShown) },
        actions = {
            if (state is ReportUiState.Ready) {
                IconButton({ confirmDelete = true }) { Icon(Icons.Outlined.Delete, "Delete report") }
            }
        },
    ) { padding ->
        ReportStateContent(state, padding) { report ->
            Column(
                Modifier.padding(padding).consumeWindowInsets(padding).imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
                Arrangement.spacedBy(12.dp),
            ) {
                InfoCard(report, people) { viewModel.onEvent(ReportEvent.MoveTo(it)) }
                Button({ onAnalysis(report.id) }, Modifier.fillMaxWidth()) { Text("View analysis") }
                OutlinedButton({ onSummary(report.id) }, Modifier.fillMaxWidth()) { Text("View summary") }
                if (report.pageCount > 0) PagesCard(report, viewModel::loadPage) { openPage = it }
                NotesCard(report) { viewModel.onEvent(ReportEvent.SaveNotes(it)) }
            }
            openPage?.let { index ->
                PageDialog(report.id, index, viewModel::loadPage) { openPage = null }
            }
        }
    }
    if (confirmDelete) {
        ConfirmDialog(
            "Delete this report?", "The results, summary, notes and page images will be permanently deleted from this device.", "Delete",
            onConfirm = { viewModel.onEvent(ReportEvent.Delete) }, onDismiss = { confirmDelete = false },
        )
    }
}

@Composable
private fun InfoCard(report: MedicalReport, people: List<Person>, onMove: (Person) -> Unit) = AppCard {
    Text(report.title, style = MaterialTheme.typography.titleLarge)
    listOfNotNull(
        people.find { it.id == report.personId }?.let { "Person" to it.name },
        "Type" to report.type.label,
        "Report date" to report.reportDate.display(),
        "Added" to report.createdAt.atZone(ZoneId.systemDefault()).toLocalDate().display(),
        "Source" to report.source.label,
        "Results" to "${report.parameters.size}",
        "Outside range" to "${report.parameters.count { it.status.isAbnormal }}",
    ).forEach { (label, value) ->
        Row {
            Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.bodyMedium)
        }
    }
    val others = people.filter { it.id != report.personId }
    if (others.isNotEmpty()) MoveButton(others, onMove)
}

@Composable
private fun MoveButton(others: List<Person>, onMove: (Person) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        TextButton({ open = true }) { Text("Move to another person") }
        DropdownMenu(open, { open = false }) {
            others.forEach { person -> DropdownMenuItem({ Text(person.name) }, { open = false; onMove(person) }) }
        }
    }
}

@Composable
private fun PagesCard(report: MedicalReport, load: suspend (Int) -> ByteArray?, onOpen: (Int) -> Unit) = AppCard {
    Text("Original pages", style = MaterialTheme.typography.titleMedium)
    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        items(report.pageCount) { index ->
            Card(Modifier.width(110.dp).height(150.dp).clickable(onClickLabel = "Open page") { onOpen(index) }) {
                Box(Modifier.fillMaxSize(), Alignment.Center) {
                    val bitmap = rememberPageBitmap(report.id to index, 300) { load(index) }
                    if (bitmap == null) CircularProgressIndicator()
                    else Image(bitmap.asImageBitmap(), "Page ${index + 1}", Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                }
            }
        }
    }
}

@Composable
private fun PageDialog(reportId: Long, index: Int, load: suspend (Int) -> ByteArray?, onClose: () -> Unit) {
    Dialog(onClose, DialogProperties(usePlatformDefaultWidth = false, securePolicy = SecureFlagPolicy.Inherit)) {
        Box(Modifier.fillMaxSize().background(Color.Black).safeDrawingPadding(), Alignment.Center) {
            val bitmap = rememberPageBitmap(reportId to index, 2000) { load(index) }
            if (bitmap == null) CircularProgressIndicator()
            else ZoomableImage(bitmap, "Page ${index + 1}", Modifier.fillMaxSize())
            IconButton(onClose, Modifier.align(Alignment.TopEnd).padding(8.dp).background(Color.Black.copy(alpha = 0.6f), MaterialTheme.shapes.small)) {
                Icon(Icons.Default.Close, "Close", tint = Color.White)
            }
        }
    }
}

@Composable
private fun NotesCard(report: MedicalReport, onSave: (String) -> Unit) = AppCard {
    var notes by rememberSaveable(report.id, report.notes) { mutableStateOf(report.notes) }
    Text("Notes", style = MaterialTheme.typography.titleMedium)
    OutlinedTextField(
        notes, { notes = it.take(2000) }, Modifier.fillMaxWidth(), minLines = 2,
        placeholder = { Text("For example, what your doctor said") },
    )
    TextButton({ onSave(notes) }, Modifier.align(Alignment.End), enabled = notes.trim() != report.notes) { Text("Save notes") }
}
