package com.example.mediscanai.presentation.components

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

// Material date pickers work with midnight UTC.
private fun LocalDate.toUtcMillis() = atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
private fun Long.toUtcDate(): LocalDate = Instant.ofEpochMilli(this).atZone(ZoneOffset.UTC).toLocalDate()

@OptIn(ExperimentalMaterial3Api::class)
private object PastDates : SelectableDates {
    override fun isSelectableDate(utcTimeMillis: Long) = !utcTimeMillis.toUtcDate().isAfter(LocalDate.now())
    override fun isSelectableYear(year: Int) = year <= LocalDate.now().year
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PastDateDialog(initial: LocalDate, onPicked: (LocalDate) -> Unit, onDismiss: () -> Unit) {
    val state = rememberDatePickerState(initial.toUtcMillis(), selectableDates = PastDates)
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton({ state.selectedDateMillis?.let { onPicked(it.toUtcDate()) }; onDismiss() }) { Text("OK") }
        },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
    ) { DatePicker(state) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateRangeDialog(from: LocalDate?, to: LocalDate?, onPicked: (LocalDate?, LocalDate?) -> Unit, onDismiss: () -> Unit) {
    val state = rememberDateRangePickerState(from?.toUtcMillis(), to?.toUtcMillis(), selectableDates = PastDates)
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton({
                val start = state.selectedStartDateMillis?.toUtcDate()
                onPicked(start, state.selectedEndDateMillis?.toUtcDate() ?: start)
                onDismiss()
            }) { Text("Apply") }
        },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
    ) {
        DateRangePicker(state, Modifier.weight(1f), title = { Text("Report dates", Modifier.padding(16.dp)) })
    }
}
