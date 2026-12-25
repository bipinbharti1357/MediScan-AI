package com.example.mediscanai.presentation.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.MedicalInformation
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.mediscanai.domain.model.ThemeMode
import com.example.mediscanai.presentation.components.AppCard
import com.example.mediscanai.presentation.components.AppScaffold
import com.example.mediscanai.presentation.components.BulletList
import com.example.mediscanai.presentation.components.ConfirmDialog
import com.example.mediscanai.presentation.components.DISCLAIMER
import com.example.mediscanai.presentation.components.NoticeCard

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onPeople: () -> Unit,
    onBackup: () -> Unit,
    onPrivacy: () -> Unit,
    bottomBar: @Composable () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val settings = state.settings
    var confirmDelete by remember { mutableStateOf(false) }

    AppScaffold("Settings", message = state.message, onMessageShown = { viewModel.onEvent(SettingsEvent.MessageShown) }, bottomBar = bottomBar) { padding ->
        Column(
            Modifier.padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            Arrangement.spacedBy(12.dp),
        ) {
            AppCard {
                Text("People", style = MaterialTheme.typography.titleMedium)
                Text("Keep reports of different family members separate.", style = MaterialTheme.typography.bodySmall)
                OutlinedButton(onPeople, Modifier.fillMaxWidth()) { Text("Manage people") }
            }
            AppCard {
                Text("Backup", style = MaterialTheme.typography.titleMedium)
                Text("Without a backup, reports are lost with the phone.", style = MaterialTheme.typography.bodySmall)
                OutlinedButton(onBackup, Modifier.fillMaxWidth()) { Text("Back up or restore") }
            }
            AppCard {
                Text("Appearance", style = MaterialTheme.typography.titleMedium)
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    ThemeMode.entries.forEachIndexed { i, mode ->
                        SegmentedButton(
                            settings.themeMode == mode, { viewModel.onEvent(SettingsEvent.ThemeChanged(mode)) },
                            SegmentedButtonDefaults.itemShape(i, ThemeMode.entries.size),
                        ) { Text(mode.label) }
                    }
                }
            }
            AppCard {
                Text("Scanning", style = MaterialTheme.typography.titleMedium)
                SwitchRow("Improve images before reading", "Increases contrast. Turn off if results look worse.", settings.enhanceImages) {
                    viewModel.onEvent(SettingsEvent.EnhanceImagesChanged(it))
                }
            }
            AppCard {
                Text("Privacy", style = MaterialTheme.typography.titleMedium)
                SwitchRow("Keep page images", "Stores encrypted copies of new reports' pages.", settings.keepPageImages) {
                    viewModel.onEvent(SettingsEvent.KeepPagesChanged(it))
                }
                SwitchRow("Block screenshots", "Also hides the app in the recent apps list.", settings.blockScreenshots) {
                    viewModel.onEvent(SettingsEvent.BlockScreenshotsChanged(it))
                }
                OutlinedButton(onPrivacy, Modifier.fillMaxWidth()) { Text("Privacy and disclaimer") }
                OutlinedButton({ confirmDelete = true }, Modifier.fillMaxWidth()) {
                    Text("Delete all reports", color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
    if (confirmDelete) {
        ConfirmDialog(
            "Delete all reports?", "Every report, summary, note and page image, for every person, will be permanently deleted. Only a backup file you saved can bring them back. The list of people is kept.", "Delete all",
            onConfirm = { viewModel.onEvent(SettingsEvent.DeleteAllData) }, onDismiss = { confirmDelete = false },
        )
    }
}

@Composable
private fun SwitchRow(title: String, text: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.toggleable(checked, role = Role.Switch, onValueChange = onChange).padding(vertical = 4.dp),
        Arrangement.spacedBy(12.dp),
        Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title)
            Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked, null)
    }
}

@Composable
fun PrivacyScreen(onBack: () -> Unit) {
    AppScaffold("Privacy and disclaimer", onBack) { padding ->
        Column(
            Modifier.padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            Arrangement.spacedBy(12.dp),
        ) {
            NoticeCard(DISCLAIMER, icon = Icons.Outlined.MedicalInformation)
            InfoSection(
                "Medical disclaimer",
                "The app explains lab reports in general terms. It does not diagnose, and it does not recommend treatment.",
                "High and Low come only from the range or mark printed on your report. If there is none, no status is shown.",
                "Text recognition can misread numbers. Always compare results with the original report.",
                "Do not start, stop or change medicine because of something you read here.",
                "In an emergency, contact your local emergency service.",
            )
            InfoSection(
                "Your data",
                "Reports are read, analysed and stored on this device only.",
                "The app has no internet permission, so it cannot upload your reports.",
                "Saved results, people's names and page images are encrypted with a key protected by your device.",
                "Unsaved scans are temporary and are removed the next time you add a report.",
                "Reports are not included in device backups. If you uninstall the app or lose the device, only a backup file you saved can bring them back.",
                "Backup files are encrypted with your password. If you save one to a cloud drive, that service stores the encrypted file.",
                "You can delete one report or all reports at any time.",
            )
            NoticeCard("The camera is used only while the scan screen is open.", icon = Icons.Outlined.Lock)
        }
    }
}

@Composable
private fun InfoSection(title: String, vararg points: String) = AppCard {
    Text(title, style = MaterialTheme.typography.titleMedium)
    BulletList(points.toList())
}
