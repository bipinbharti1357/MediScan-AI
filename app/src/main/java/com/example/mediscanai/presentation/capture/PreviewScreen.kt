package com.example.mediscanai.presentation.capture

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.RotateRight
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.mediscanai.presentation.components.AppScaffold
import com.example.mediscanai.presentation.components.ConfirmDialog
import com.example.mediscanai.presentation.components.LoadingState
import com.example.mediscanai.presentation.components.MessageState
import com.example.mediscanai.presentation.components.ZoomableImage
import com.example.mediscanai.presentation.components.rememberPageBitmap

/** Preview of the PDF pages or photos before they are read. */
@Composable
fun PreviewScreen(onBack: () -> Unit, onContinue: () -> Unit, viewModel: CaptureViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val pages = state.draft?.pages.orEmpty()
    val pager = rememberPagerState { pages.size }
    val current = pages.getOrNull(pager.currentPage)
    var confirmRemove by remember { mutableStateOf(false) }

    AppScaffold(
        title = "Check pages",
        onBack = onBack,
        message = state.error,
        onMessageShown = { viewModel.onEvent(CaptureEvent.ErrorShown) },
        actions = {
            if (current != null) {
                IconButton({ viewModel.onEvent(CaptureEvent.RotatePage(current.id)) }) {
                    Icon(Icons.AutoMirrored.Outlined.RotateRight, "Rotate page")
                }
                IconButton({ confirmRemove = true }) { Icon(Icons.Outlined.Delete, "Remove page") }
            }
        },
    ) { padding ->
        if (current == null) {
            MessageState(
                Icons.Outlined.Description, "No pages", "Add a report to continue.", Modifier.padding(padding), "Go back", onBack,
            )
            return@AppScaffold
        }
        Column(Modifier.padding(padding).fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            HorizontalPager(pager, Modifier.weight(1f), key = { pages[it].id }) { index ->
                val page = pages[index]
                val bitmap = rememberPageBitmap(page.id, 1600) { page.path }
                if (bitmap == null) LoadingState()
                else ZoomableImage(
                    bitmap, "Page ${index + 1}", Modifier.fillMaxSize().padding(16.dp), page.rotationDegrees.toFloat(),
                )
            }
            Text("Page ${pager.currentPage + 1} of ${pages.size}", style = MaterialTheme.typography.labelLarge)
            Text(
                "Text should be upright and easy to read.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(Modifier.padding(16.dp), Arrangement.spacedBy(12.dp)) {
                Button(onContinue, Modifier.fillMaxWidth(), enabled = !state.isBusy) { Text("Read report") }
            }
        }
        if (confirmRemove) {
            ConfirmDialog(
                "Remove this page?", "The page will be left out of this report.", "Remove",
                onConfirm = { viewModel.onEvent(CaptureEvent.RemovePage(current.id)) },
                onDismiss = { confirmRemove = false },
            )
        }
    }
}
