package com.example.mediscanai.presentation.capture

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.view.CameraController
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Camera
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.mediscanai.domain.model.DocumentSourceType
import com.example.mediscanai.presentation.components.AppScaffold
import com.example.mediscanai.presentation.components.MessageState
import java.io.File

@Composable
fun CameraScreen(onBack: () -> Unit, onDone: () -> Unit, viewModel: CaptureViewModel = hiltViewModel()) {
    val context = LocalContext.current
    fun granted() =
        ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

    var hasPermission by remember { mutableStateOf(granted()) }
    var asked by rememberSaveable { mutableStateOf(false) }
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        hasPermission = it
        asked = true
    }
    LaunchedEffect(Unit) { if (!hasPermission && !asked) request.launch(Manifest.permission.CAMERA) }
    // The user may come back from system settings after allowing the camera.
    LifecycleResumeEffect(Unit) {
        hasPermission = granted()
        onPauseOrDispose { }
    }

    val state by viewModel.state.collectAsStateWithLifecycle()
    val pageCount = state.draft?.takeIf { it.source == DocumentSourceType.CAMERA && it.extraction == null }?.pages?.size ?: 0

    AppScaffold(
        title = "Scan report",
        onBack = onBack,
        message = state.error,
        onMessageShown = { viewModel.onEvent(CaptureEvent.ErrorShown) },
        actions = {
            if (pageCount > 0) TextButton(onDone, enabled = !state.isBusy) { Text("Done ($pageCount)") }
        },
    ) { padding ->
        if (hasPermission) {
            CameraPreview(Modifier.padding(padding), state.isBusy, viewModel::newCapturePath, viewModel::onEvent)
        } else {
            MessageState(
                Icons.Outlined.PhotoCamera, "Camera access needed",
                "Allow the camera to take pictures of your report. You can also upload a file instead.",
                Modifier.padding(padding), "Open app settings",
            ) {
                context.startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)),
                )
            }
        }
    }
}

@Composable
private fun CameraPreview(modifier: Modifier, busy: Boolean, newPath: () -> String, onEvent: (CaptureEvent) -> Unit) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    var torch by remember { mutableStateOf(false) }
    var capturing by remember { mutableStateOf(false) }
    val controller = remember {
        LifecycleCameraController(context).apply {
            setEnabledUseCases(CameraController.IMAGE_CAPTURE)
            imageCaptureMode = ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY
        }
    }
    DisposableEffect(owner) {
        controller.bindToLifecycle(owner)
        onDispose { controller.unbind() }
    }

    fun capture() {
        capturing = true
        val file = File(newPath())
        controller.takePicture(
            ImageCapture.OutputFileOptions.Builder(file).build(),
            ContextCompat.getMainExecutor(context),
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(results: ImageCapture.OutputFileResults) {
                    capturing = false
                    onEvent(CaptureEvent.PhotoTaken(file.path))
                }

                override fun onError(exception: ImageCaptureException) {
                    capturing = false
                    file.delete()
                    onEvent(CaptureEvent.PhotoFailed)
                }
            },
        )
    }

    Box(modifier.fillMaxSize().background(Color.Black)) {
        AndroidView({ PreviewView(it).apply { this.controller = controller } }, Modifier.fillMaxSize())
        Box(
            Modifier.align(Alignment.Center).padding(horizontal = 32.dp).padding(bottom = 80.dp).fillMaxWidth()
                .aspectRatio(0.75f).border(2.dp, Color.White.copy(alpha = 0.8f), RoundedCornerShape(12.dp)),
        )
        Text(
            "Fill the frame with one page. Avoid shadows and glare.",
            Modifier.align(Alignment.TopCenter).padding(16.dp)
                .background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(8.dp)).padding(8.dp),
            color = Color.White, style = MaterialTheme.typography.bodySmall,
        )
        Row(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Color.Black.copy(alpha = 0.6f)).padding(16.dp),
            Arrangement.SpaceEvenly, Alignment.CenterVertically,
        ) {
            IconButton({
                torch = !torch
                controller.enableTorch(torch)
            }) {
                Icon(if (torch) Icons.Default.FlashOn else Icons.Default.FlashOff, "Toggle light", tint = Color.White)
            }
            FilledIconButton(::capture, Modifier.size(72.dp), enabled = !busy && !capturing) {
                if (busy || capturing) CircularProgressIndicator(color = Color.White)
                else Icon(Icons.Default.Camera, "Take picture", Modifier.size(36.dp))
            }
            Box(Modifier.size(48.dp))
        }
    }
}
