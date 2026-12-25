package com.example.mediscanai.domain.model

enum class ThemeMode(val label: String) { SYSTEM("System"), LIGHT("Light"), DARK("Dark") }

data class AppSettings(
    val onboardingComplete: Boolean = false,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val enhanceImages: Boolean = true,
    val keepPageImages: Boolean = true,
    val blockScreenshots: Boolean = true,
)
