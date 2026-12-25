package com.example.mediscanai.presentation.capture

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.mediscanai.domain.model.DocumentSourceType
import com.example.mediscanai.presentation.components.AppCard
import com.example.mediscanai.presentation.components.AppScaffold
import com.example.mediscanai.presentation.components.NoticeCard

@Composable
fun UploadScreen(
    onBack: () -> Unit,
    onCamera: () -> Unit,
    onReady: () -> Unit,
    viewModel: CaptureViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(viewModel) { viewModel.effects.collect { onReady() } }

    fun picked(uris: List<Uri>, source: DocumentSourceType) =
        viewModel.onEvent(CaptureEvent.DocumentsPicked(uris.map(Uri::toString), source))

    val pdfPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) {
        picked(listOfNotNull(it), DocumentSourceType.PDF)
    }
    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(20)) {
        picked(it, DocumentSourceType.GALLERY)
    }

    AppScaffold("Add report", onBack, state.error, { viewModel.onEvent(CaptureEvent.ErrorShown) }) { padding ->
        Column(
            Modifier.padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            Arrangement.spacedBy(12.dp),
        ) {
            if (state.isBusy) {
                Text("Preparing pages…")
                LinearProgressIndicator(Modifier.fillMaxWidth())
            }
            SourceCard(Icons.Outlined.PictureAsPdf, "PDF document", "Choose a report saved as PDF", !state.isBusy) {
                pdfPicker.launch(arrayOf("application/pdf"))
            }
            SourceCard(Icons.Outlined.Image, "Photos", "Choose one or more pictures, in page order", !state.isBusy) {
                photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            }
            SourceCard(Icons.Outlined.PhotoCamera, "Camera", "Take a picture of each page", !state.isBusy, onCamera)
            Text(
                "Up to 20 pages and 20 MB per file. PDF, JPG, PNG, WebP and HEIC are supported.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            NoticeCard("Your report is processed on this device. It is not uploaded.", icon = Icons.Outlined.Lock)
        }
    }
}

@Composable
private fun SourceCard(icon: ImageVector, title: String, text: String, enabled: Boolean, onClick: () -> Unit) {
    AppCard(onClick = { if (enabled) onClick() }) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Icon(icon, null, Modifier.size(32.dp), tint = MaterialTheme.colorScheme.primary)
            Column {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
