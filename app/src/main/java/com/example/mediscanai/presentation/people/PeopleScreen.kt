package com.example.mediscanai.presentation.people

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.mediscanai.domain.model.Person
import com.example.mediscanai.presentation.components.AppCard
import com.example.mediscanai.presentation.components.AppScaffold
import com.example.mediscanai.presentation.components.ConfirmDialog
import com.example.mediscanai.presentation.components.LoadingState

@Composable
fun PeopleScreen(onBack: () -> Unit, viewModel: PeopleViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var adding by rememberSaveable { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<Person?>(null) }
    var deleting by remember { mutableStateOf<Person?>(null) }

    AppScaffold(
        "People", onBack, message = state.message, onMessageShown = { viewModel.onEvent(PeopleEvent.MessageShown) },
    ) { padding ->
        val people = state.people
        if (people == null) LoadingState(Modifier.padding(padding))
        else LazyColumn(
            Modifier.padding(padding), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Text(
                    "Keep each person's reports separate, so their results and trends are never mixed. Tap someone to see their reports.",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            items(people.all, { it.id }) { person ->
                AppCard(onClick = { viewModel.onEvent(PeopleEvent.Select(person.id)) }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(person.name, style = MaterialTheme.typography.titleMedium)
                            if (person.id == people.active.id) {
                                Text("Showing now", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                            }
                        }
                        IconButton({ renaming = person }) { Icon(Icons.Outlined.Edit, "Rename ${person.name}") }
                        if (people.all.size > 1) {
                            IconButton({ deleting = person }) { Icon(Icons.Outlined.Delete, "Remove ${person.name}") }
                        }
                    }
                }
            }
            item {
                OutlinedButton({ adding = true }, Modifier.fillMaxWidth()) {
                    Icon(Icons.Default.Add, null, Modifier.size(18.dp))
                    Text("Add a person", Modifier.padding(start = 8.dp))
                }
            }
        }
    }
    if (adding) NameDialog("Add a person", "", "Add", { viewModel.onEvent(PeopleEvent.Add(it)) }) { adding = false }
    renaming?.let { person ->
        NameDialog("Rename", person.name, "Save", { viewModel.onEvent(PeopleEvent.Rename(person.id, it)) }) { renaming = null }
    }
    deleting?.let { person ->
        ConfirmDialog(
            "Remove ${person.name}?", "Someone who still has reports can't be removed.", "Remove",
            onConfirm = { viewModel.onEvent(PeopleEvent.Delete(person.id)) }, onDismiss = { deleting = null },
        )
    }
}

@Composable
private fun NameDialog(title: String, initial: String, confirm: String, onConfirm: (String) -> Unit, onDismiss: () -> Unit) {
    var name by rememberSaveable { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                name, { name = it.take(Person.MAX_NAME) }, Modifier.fillMaxWidth(), label = { Text("Name") }, singleLine = true,
            )
        },
        confirmButton = { TextButton({ onDismiss(); onConfirm(name) }, enabled = name.isNotBlank()) { Text(confirm) } },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
    )
}

/** Shows whose reports are on screen, for the top bar. */
@Composable
fun PersonSwitcher(onManage: () -> Unit, viewModel: PeopleViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val people = state.people ?: return
    var open by remember { mutableStateOf(false) }
    Box {
        TextButton({ open = true }, Modifier.semantics { contentDescription = "Showing reports of ${people.active.name}. Change person" }) {
            Icon(Icons.Outlined.Person, null, Modifier.size(18.dp))
            Text(
                people.active.name, Modifier.padding(start = 6.dp).widthIn(max = 120.dp),
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Icon(Icons.Default.ArrowDropDown, null)
        }
        DropdownMenu(open, { open = false }) {
            people.all.forEach { person ->
                DropdownMenuItem({ Text(person.name) }, { open = false; viewModel.onEvent(PeopleEvent.Select(person.id)) })
            }
            HorizontalDivider()
            DropdownMenuItem({ Text("Add or manage people") }, { open = false; onManage() })
        }
    }
}
