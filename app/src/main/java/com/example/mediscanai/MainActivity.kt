package com.example.mediscanai

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.mediscanai.domain.model.ThemeMode
import com.example.mediscanai.presentation.MainViewModel
import com.example.mediscanai.presentation.navigation.MediScanNavHost
import com.example.mediscanai.presentation.theme.MediScanTheme
import com.example.mediscanai.presentation.theme.isDark
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE) // Until settings say otherwise.
        enableEdgeToEdge()
        setContent {
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            val dark = isDark(settings?.themeMode ?: ThemeMode.SYSTEM)

            LaunchedEffect(settings?.blockScreenshots) {
                if (settings?.blockScreenshots == false) window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                else window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
            }
            LaunchedEffect(dark) {
                WindowCompat.getInsetsController(window, window.decorView).apply {
                    isAppearanceLightStatusBars = !dark
                    isAppearanceLightNavigationBars = !dark
                }
            }
            MediScanTheme(dark) {
                Surface(color = MaterialTheme.colorScheme.background) {
                    MediScanNavHost(settings?.onboardingComplete, viewModel::completeOnboarding)
                }
            }
        }
    }
}
