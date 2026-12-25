package com.example.mediscanai.presentation.backup

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.mediscanai.presentation.components.AppCard
import com.example.mediscanai.presentation.components.AppScaffold
import com.example.mediscanai.presentation.components.NoticeCard
import java.time.LocalDate

private const val MIN_PASSWORD = 8

@Composable
fun BackupScreen(onBack: () -> Unit, viewModel: BackupViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var choosingPassword by remember { mutableStateOf(false) }
    val target = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) {
        viewModel.onEvent(BackupEvent.TargetPicked(it?.toString()))
    }
    // Any type: file managers and cloud drives don't agree on the type of an unknown extension.
    val source = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) {
        viewModel.onEvent(BackupEvent.SourcePicked(it?.toString()))
    }
    val busy = state.progress != null
    BackHandler(busy) {} // Leaving would cancel the work.

    AppScaffold(
        "Backup", { if (!busy) onBack() }, message = state.error, onMessageShown = { viewModel.onEvent(BackupEvent.ErrorShown) },
    ) { padding ->
        Column(
            Modifier.padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            Arrangement.spacedBy(12.dp),
        ) {
            state.progress?.let {
                Text("$it Keep the app open.")
                LinearProgressIndicator(Modifier.fillMaxWidth())
            }
            state.result?.let { NoticeCard(it, icon = Icons.Outlined.CheckCircle) }
            AppCard {
                Text("Save a backup", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Puts everyone's reports, notes and page images in one encrypted file. Keep it somewhere other than " +
                        "this phone, so you still have it if the phone is lost.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Button({ choosingPassword = true }, Modifier.fillMaxWidth(), enabled = !busy) { Text("Save backup") }
            }
            AppCard {
                Text("Restore a backup", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Adds the reports from a backup file. Reports already on this device stay as they are.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                OutlinedButton({ source.launch(arrayOf("*/*")) }, Modifier.fillMaxWidth(), enabled = !busy) { Text("Choose backup file") }
            }
            NoticeCard("The app can't reset a forgotten backup password. Without it, the backup can't be opened.", icon = Icons.Outlined.Key)
        }
    }
    if (choosingPassword) {
        NewPasswordDialog(
            onConfirm = {
                choosingPassword = false
                viewModel.onEvent(BackupEvent.PasswordChosen(it))
                target.launch("MediScan-backup-${LocalDate.now()}.mediscan")
            },
            onDismiss = { choosingPassword = false },
        )
    }
    if (state.restoreSource != null) {
        RestoreDialog({ viewModel.onEvent(BackupEvent.Restore(it)) }) { viewModel.onEvent(BackupEvent.CancelRestore) }
    }
}

@Composable
private fun NewPasswordDialog(onConfirm: (String) -> Unit, onDismiss: () -> Unit) {
    var password by remember { mutableStateOf("") }
    var repeated by remember { mutableStateOf("") }
    val mismatch = repeated.isNotEmpty() && repeated != password
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Choose a password") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("You need this password to restore the backup. Write it down: it can't be recovered.")
                PasswordField(password, { password = it }, "Password", "At least $MIN_PASSWORD characters. Several words are best.")
                PasswordField(repeated, { repeated = it }, "Repeat password", if (mismatch) "The passwords are different" else null, mismatch)
            }
        },
        confirmButton = {
            TextButton({ onConfirm(password) }, enabled = password.length >= MIN_PASSWORD && password == repeated) { Text("Continue") }
        },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun RestoreDialog(onConfirm: (String) -> Unit, onDismiss: () -> Unit) {
    var password by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Restore backup") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("People with the same name are treated as the same person. If a name here belongs to someone else, cancel and rename them first.")
                PasswordField(password, { password = it }, "Backup password")
            }
        },
        confirmButton = { TextButton({ onConfirm(password) }, enabled = password.isNotEmpty()) { Text("Restore") } },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun PasswordField(value: String, onChange: (String) -> Unit, label: String, hint: String? = null, isError: Boolean = false) {
    var visible by remember { mutableStateOf(false) }
    OutlinedTextField(
        value, onChange, Modifier.fillMaxWidth(), label = { Text(label) }, singleLine = true, isError = isError,
        supportingText = hint?.let { { Text(it) } },
        visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        trailingIcon = {
            IconButton({ visible = !visible }) {
                Icon(
                    if (visible) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                    if (visible) "Hide password" else "Show password",
                )
            }
        },
    )
}
