package com.example.mediscanai.presentation.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.outlined.HealthAndSafety
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.mediscanai.presentation.components.DISCLAIMER
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun SplashScreen(onboarded: Boolean?, onReady: (Boolean) -> Unit) {
    LaunchedEffect(onboarded) {
        if (onboarded != null) {
            delay(500)
            onReady(onboarded)
        }
    }
    Column(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
        Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
        Alignment.CenterHorizontally,
    ) {
        Icon(Icons.Outlined.HealthAndSafety, null, Modifier.size(88.dp), tint = MaterialTheme.colorScheme.primary)
        Text("MediScan AI", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onBackground)
        Text("Understand your lab reports", color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private val pages = listOf(
    Triple(Icons.Outlined.DocumentScanner, "Scan your lab report", "Take a photo or choose a PDF or image. The text is read on your phone, without an internet connection."),
    Triple(Icons.Outlined.Insights, "Understand the numbers", "See what each test measures and how your result compares with the range printed by your laboratory."),
    Triple(Icons.Outlined.Lock, "Private by design", "Reports are encrypted and stay on this device. The app has no internet permission, so it can't upload them."),
    Triple(Icons.Outlined.HealthAndSafety, "Not a replacement for your doctor", DISCLAIMER),
)

@Composable
fun OnboardingScreen(onDone: () -> Unit) {
    val pager = rememberPagerState { pages.size }
    val scope = rememberCoroutineScope()
    var accepted by rememberSaveable { mutableStateOf(false) }
    val isLast = pager.currentPage == pages.lastIndex

    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        HorizontalPager(pager, Modifier.weight(1f)) { index ->
            val (icon, title, text) = pages[index]
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 8.dp),
                Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
                Alignment.CenterHorizontally,
            ) {
                Icon(icon, null, Modifier.size(96.dp), tint = MaterialTheme.colorScheme.secondary)
                Text(title, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
                Text(text, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (index == pages.lastIndex) {
                    Row(
                        Modifier.toggleable(accepted, role = Role.Checkbox) { accepted = it }.padding(8.dp),
                        Arrangement.spacedBy(12.dp),
                        Alignment.CenterVertically,
                    ) {
                        Checkbox(accepted, null)
                        Text("I understand that this app does not give a medical diagnosis.")
                    }
                }
            }
        }
        Row(Modifier.padding(vertical = 16.dp), Arrangement.spacedBy(8.dp)) {
            pages.indices.forEach { i ->
                Spacer(
                    Modifier.size(8.dp).background(
                        if (i == pager.currentPage) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                        CircleShape,
                    ),
                )
            }
        }
        Button(
            onClick = { if (isLast) onDone() else scope.launch { pager.animateScrollToPage(pager.currentPage + 1) } },
            modifier = Modifier.fillMaxWidth(),
            enabled = !isLast || accepted,
        ) { Text(if (isLast) "Get started" else "Next") }
    }
}
