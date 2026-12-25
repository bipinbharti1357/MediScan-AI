package com.example.mediscanai.presentation.capture

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.mediscanai.domain.usecase.ExtractionProgress
import com.example.mediscanai.presentation.components.AppScaffold
import com.example.mediscanai.presentation.components.MessageState

@Composable
fun ProcessingScreen(onBack: () -> Unit, onFinished: () -> Unit, viewModel: ProcessingViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state) { if (state == ProcessingUiState.Finished) onFinished() }

    AppScaffold("Reading report", onBack) { padding ->
        when (val s = state) {
            is ProcessingUiState.Failed -> MessageState(
                Icons.Outlined.ErrorOutline, "Couldn't read the report", s.message, Modifier.padding(padding), "Try again", viewModel::retry,
            )
            ProcessingUiState.Finished, is ProcessingUiState.Running -> {
                val progress = (s as? ProcessingUiState.Running)?.progress
                Column(
                    Modifier.padding(padding).fillMaxSize().padding(32.dp),
                    Arrangement.spacedBy(20.dp, Alignment.CenterVertically),
                    Alignment.CenterHorizontally,
                ) {
                    CircularProgressIndicator()
                    Text(
                        when (progress) {
                            is ExtractionProgress.ReadingPage -> "Reading page ${progress.page} of ${progress.total}"
                            ExtractionProgress.FindingResults, ExtractionProgress.Done -> "Finding test results"
                            null -> "Getting ready"
                        },
                        Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                        style = MaterialTheme.typography.titleMedium,
                    )
                    if (progress is ExtractionProgress.ReadingPage && progress.total > 1) {
                        LinearProgressIndicator({ (progress.page - 1f) / progress.total }, Modifier.fillMaxWidth())
                    }
                    Text(
                        "This happens on your device.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
