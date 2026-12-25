package com.example.mediscanai.presentation.review

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.HourglassEmpty
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.mediscanai.domain.model.ParameterStatus
import com.example.mediscanai.domain.model.ReportType
import com.example.mediscanai.domain.model.WordResults
import com.example.mediscanai.presentation.components.AppCard
import com.example.mediscanai.presentation.components.AppScaffold
import com.example.mediscanai.presentation.components.MessageState
import com.example.mediscanai.presentation.components.NoticeCard
import com.example.mediscanai.presentation.components.PastDateDialog
import com.example.mediscanai.presentation.components.SectionTitle
import com.example.mediscanai.presentation.components.color
import com.example.mediscanai.presentation.components.display

@Composable
fun ReviewScreen(
    onBack: () -> Unit,
    onExpired: () -> Unit,
    onSaved: (Long) -> Unit,
    onManagePeople: () -> Unit,
    viewModel: ReviewViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(viewModel) { viewModel.saved.collect(onSaved) }

    AppScaffold(
        title = "Check the results",
        onBack = onBack,
        message = state.error,
        onMessageShown = { viewModel.onEvent(ReviewEvent.ErrorShown) },
        bottomBar = { if (!state.expired) AnalyzeBar(state) { viewModel.onEvent(ReviewEvent.Analyze) } },
    ) { padding ->
        if (state.expired) {
            MessageState(
                Icons.Outlined.HourglassEmpty, "Scan no longer available",
                "Unsaved scans are removed when the app closes. Please add the report again.",
                Modifier.padding(padding), "Go to home", onExpired,
            )
        } else {
            ReviewContent(state, padding, onManagePeople, viewModel::onEvent)
        }
    }
    state.editing?.let { EditSheet(it, isNew = state.parameters.none { p -> p.id == it.id }, viewModel::onEvent) }
}

@Composable
private fun AnalyzeBar(state: ReviewUiState, onAnalyze: () -> Unit) {
    Surface(tonalElevation = 3.dp) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp), Arrangement.spacedBy(8.dp)) {
            if (state.attentionCount > 0) {
                Text(
                    "Check ${state.attentionCount} highlighted ${if (state.attentionCount == 1) "result" else "results"} to continue.",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            Button(onAnalyze, Modifier.fillMaxWidth(), enabled = state.canAnalyze) {
                Text(if (state.isSaving) "Saving…" else "Analyse and save")
            }
        }
    }
}

@Composable
private fun ReviewContent(state: ReviewUiState, padding: PaddingValues, onManagePeople: () -> Unit, onEvent: (ReviewEvent) -> Unit) {
    var showText by remember { mutableStateOf(false) }
    LazyColumn(
        Modifier.padding(padding),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { NoticeCard("Text recognition can make mistakes. Compare every number with your report before continuing.") }
        if (!state.looksLikeLabReport) {
            item { NoticeCard("This doesn't look like a lab report. You can still add results yourself.", icon = Icons.Outlined.WarningAmber) }
        }
        item { ReportFields(state, onManagePeople, onEvent) }
        item { SectionTitle("Results (${state.parameters.size})") }
        if (state.testsWithoutResult.isNotEmpty()) {
            item {
                NoticeCard(
                    "No result was found for: ${state.testsWithoutResult.joinToString()}. The laboratory may not have " +
                        "finished these tests. If a result is printed on your report, add it yourself.",
                )
            }
        }
        if (state.parameters.isEmpty() && state.testsWithoutResult.isEmpty()) {
            item { Text("No known tests were found. Add them yourself, or go back and take a clearer picture.") }
        }
        items(state.parameters, { it.id }) { ParameterRow(it, onEvent) }
        item {
            Text(
                "Compare this list with your report and add any test that is missing.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        item {
            OutlinedButton({ onEvent(ReviewEvent.AddParameter) }, Modifier.fillMaxWidth()) {
                Icon(Icons.Default.Add, null, Modifier.size(18.dp))
                Text("Add a result", Modifier.padding(start = 8.dp))
            }
        }
        item {
            TextButton({ showText = !showText }) {
                Text(if (showText) "Hide recognised text" else "Show recognised text")
                Icon(if (showText) Icons.Default.ExpandLess else Icons.Default.ExpandMore, null)
            }
        }
        if (showText) {
            item {
                AppCard { Text(state.rawRows.joinToString("\n"), style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace) }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReportFields(state: ReviewUiState, onManagePeople: () -> Unit, onEvent: (ReviewEvent) -> Unit) {
    var personOpen by remember { mutableStateOf(false) }
    var typeOpen by remember { mutableStateOf(false) }
    var dateOpen by remember { mutableStateOf(false) }
    AppCard {
        ExposedDropdownMenuBox(personOpen, { personOpen = it }) {
            OutlinedTextField(
                state.person?.name.orEmpty(), {}, Modifier.fillMaxWidth().menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable),
                readOnly = true, label = { Text("Whose report is this?") },
                supportingText = { Text("Check the name on the report. Trends are kept separate for each person.") },
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(personOpen) },
            )
            ExposedDropdownMenu(personOpen, { personOpen = false }) {
                state.people.forEach { person ->
                    DropdownMenuItem({ Text(person.name) }, { onEvent(ReviewEvent.PersonChanged(person)); personOpen = false })
                }
                DropdownMenuItem({ Text("Add or manage people") }, { personOpen = false; onManagePeople() })
            }
        }
        OutlinedTextField(
            state.title, { onEvent(ReviewEvent.TitleChanged(it)) }, Modifier.fillMaxWidth(),
            label = { Text("Report name") }, singleLine = true,
        )
        ExposedDropdownMenuBox(typeOpen, { typeOpen = it }) {
            OutlinedTextField(
                state.type.label, {}, Modifier.fillMaxWidth().menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable),
                readOnly = true, label = { Text("Report type") },
                supportingText = { Text("Used to group and filter saved reports. It doesn't change the results below.") },
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(typeOpen) },
            )
            ExposedDropdownMenu(typeOpen, { typeOpen = false }) {
                ReportType.entries.forEach { type ->
                    DropdownMenuItem({ Text(type.label) }, { onEvent(ReviewEvent.TypeChanged(type)); typeOpen = false })
                }
            }
        }
        OutlinedButton({ dateOpen = true }, Modifier.fillMaxWidth()) {
            Icon(Icons.Outlined.CalendarMonth, null, Modifier.size(18.dp))
            Text("Report date: ${state.date.display()}", Modifier.padding(start = 8.dp))
        }
        if (!state.dateWasFound) {
            Text("No date was found on the report, so today is used. Tap to change it.", style = MaterialTheme.typography.bodySmall)
        }
    }
    if (dateOpen) PastDateDialog(state.date, { onEvent(ReviewEvent.DateChanged(it)) }, { dateOpen = false })
}

@Composable
private fun ParameterRow(p: EditableParameter, onEvent: (ReviewEvent) -> Unit) {
    AppCard(onClick = { onEvent(ReviewEvent.Edit(p.id)) }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(p.name.ifBlank { "Unnamed test" }, style = MaterialTheme.typography.titleMedium)
                Text(
                    p.rangeText + (p.labFlag?.let { " · Lab mark: ${it.label}" } ?: ""),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text("${p.value} ${p.unit}".trim(), style = MaterialTheme.typography.titleMedium)
        }
        if (p.needsAttention) {
            Surface(shape = MaterialTheme.shapes.small, color = ParameterStatus.LOW.color.copy(alpha = 0.18f)) {
                Column(Modifier.fillMaxWidth().padding(10.dp), Arrangement.spacedBy(4.dp)) {
                    p.reviewReasons.forEach { Text("• ${it.message}", style = MaterialTheme.typography.bodySmall) }
                    p.sourceText?.let { Text("Read as: $it", style = MaterialTheme.typography.bodySmall) }
                    Row {
                        TextButton({ onEvent(ReviewEvent.Confirm(p.id)) }) { Text("Looks right") }
                        TextButton({ onEvent(ReviewEvent.Edit(p.id)) }) { Text("Edit") }
                        TextButton({ onEvent(ReviewEvent.Remove(p.id)) }) { Text("Remove") }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun EditSheet(p: EditableParameter, isNew: Boolean, onEvent: (ReviewEvent) -> Unit) {
    fun change(new: EditableParameter) = onEvent(ReviewEvent.EditingChanged(new))
    val invalid = p.invalidFields
    val number = KeyboardOptions(keyboardType = KeyboardType.Decimal)
    ModalBottomSheet({ onEvent(ReviewEvent.CancelEdit) }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).imePadding().padding(horizontal = 20.dp).padding(bottom = 20.dp),
            Arrangement.spacedBy(12.dp),
        ) {
            Text(if (isNew) "Add a result" else "Edit result", style = MaterialTheme.typography.titleLarge)
            p.sourceText?.let { Text("Read as: $it", style = MaterialTheme.typography.bodySmall) }
            OutlinedTextField(p.name, { change(p.copy(name = it)) }, Modifier.fillMaxWidth(), label = { Text("Test name") }, singleLine = true)
            var words by remember(p.id) { mutableStateOf(p.isWorded) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(!words, { words = false; if (p.isWorded) change(p.copy(value = "")) }, { Text("Number") })
                FilterChip(words, { words = true; if (!p.isWorded) change(p.copy(value = "", low = "", high = "", labFlag = null)) }, { Text("Positive / Negative") })
            }
            if (words) {
                WordField("Result", p.value, EditableParameter.Field.VALUE in invalid) { change(p.copy(value = it)) }
                WordField("Expected result printed by the laboratory, if any", p.expected, EditableParameter.Field.EXPECTED in invalid) {
                    change(p.copy(expected = it))
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        p.value, { change(p.copy(value = it)) }, Modifier.weight(1f), label = { Text("Value") }, singleLine = true,
                        isError = p.value.isNotBlank() && EditableParameter.Field.VALUE in invalid, keyboardOptions = number,
                    )
                    OutlinedTextField(p.unit, { change(p.copy(unit = it)) }, Modifier.weight(1f), label = { Text("Unit") }, singleLine = true)
                }
                Text("Range printed by the laboratory", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    val rangeError = EditableParameter.Field.RANGE in invalid
                    OutlinedTextField(
                        p.low, { change(p.copy(low = it)) }, Modifier.weight(1f), label = { Text("Minimum") }, singleLine = true,
                        isError = rangeError, keyboardOptions = number,
                    )
                    OutlinedTextField(
                        p.high, { change(p.copy(high = it)) }, Modifier.weight(1f), label = { Text("Maximum") }, singleLine = true,
                        isError = rangeError, keyboardOptions = number,
                    )
                }
                Text(
                    "Leave a side empty if the report gives only one limit. Leave both empty if there is no range.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (!words && p.low.isBlank() && p.high.isBlank()) {
                Text("Laboratory's mark, if any", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(null, ParameterStatus.LOW, ParameterStatus.NORMAL, ParameterStatus.HIGH).forEach { flag ->
                        FilterChip(p.labFlag == flag, { change(p.copy(labFlag = flag)) }, { Text(flag?.label ?: "None") })
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (!isNew) {
                    OutlinedButton({ onEvent(ReviewEvent.Remove(p.id)) }, Modifier.weight(1f)) { Text("Remove") }
                }
                Button({ onEvent(ReviewEvent.SaveEdit) }, Modifier.weight(1f), enabled = invalid.isEmpty()) { Text("Save") }
            }
        }
    }
}

/** A worded result: tap a common one, or type what the report says. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WordField(label: String, value: String, isError: Boolean, onChange: (String) -> Unit) {
    Text(label, style = MaterialTheme.typography.labelLarge)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        WordResults.COMMON.forEach { word ->
            FilterChip(value == word, { onChange(if (value == word) "" else word) }, { Text(word) })
        }
    }
    OutlinedTextField(
        value, onChange, Modifier.fillMaxWidth(), label = { Text("Or type it, e.g. 1+") }, singleLine = true,
        isError = value.isNotBlank() && isError,
    )
}
