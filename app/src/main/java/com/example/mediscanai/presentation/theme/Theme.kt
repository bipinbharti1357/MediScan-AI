package com.example.mediscanai.presentation.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.example.mediscanai.domain.model.ThemeMode

private val LightColors = lightColorScheme(
    primary = Color(0xFF0B5CAD), onPrimary = Color.White,
    primaryContainer = Color(0xFFD6E7FA), onPrimaryContainer = Color(0xFF062F59),
    secondary = Color(0xFF00797A), onSecondary = Color.White,
    secondaryContainer = Color(0xFFCDEFEE), onSecondaryContainer = Color(0xFF003F40),
    tertiary = Color(0xFF00797A), onTertiary = Color.White,
    background = Color(0xFFF6FAFC), onBackground = Color(0xFF14202A),
    surface = Color(0xFFF6FAFC), onSurface = Color(0xFF14202A),
    surfaceVariant = Color(0xFFE3ECF2), onSurfaceVariant = Color(0xFF45545F),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color.White,
    surfaceContainer = Color(0xFFEDF4F8), surfaceContainerHigh = Color(0xFFE7F0F5),
    surfaceContainerHighest = Color(0xFFE0EAF0),
    outline = Color(0xFF6E7E8A), outlineVariant = Color(0xFFC8D5DE),
    error = Color(0xFFB3261E),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF9CCAFF), onPrimary = Color(0xFF00325A),
    primaryContainer = Color(0xFF12487C), onPrimaryContainer = Color(0xFFD6E7FA),
    secondary = Color(0xFF7ED5D3), onSecondary = Color(0xFF003737),
    secondaryContainer = Color(0xFF0D4F50), onSecondaryContainer = Color(0xFFCDEFEE),
    tertiary = Color(0xFF7ED5D3), onTertiary = Color(0xFF003737),
    background = Color(0xFF0D1518), onBackground = Color(0xFFE1E8EC),
    surface = Color(0xFF0D1518), onSurface = Color(0xFFE1E8EC),
    surfaceVariant = Color(0xFF27343B), onSurfaceVariant = Color(0xFFB6C4CD),
    surfaceContainerLowest = Color(0xFF091013), surfaceContainerLow = Color(0xFF152025),
    surfaceContainer = Color(0xFF18242A), surfaceContainerHigh = Color(0xFF1F2C32),
    surfaceContainerHighest = Color(0xFF28363D),
    outline = Color(0xFF87969F), outlineVariant = Color(0xFF38474F),
)

/** Reserved for result status; always shown together with an icon and a word. */
@Immutable
data class StatusColors(val normal: Color, val high: Color, val low: Color, val unknown: Color)

private val Status = StatusColors(
    normal = Color(0xFF0AAC23), high = Color(0xFFDC3C3D), low = Color(0xFFFBB315), unknown = Color(0xFF87969F),
)

val LocalStatusColors = staticCompositionLocalOf { Status }

private val AppTypography = Typography().run {
    copy(
        headlineSmall = headlineSmall.copy(fontWeight = FontWeight.SemiBold),
        titleLarge = titleLarge.copy(fontWeight = FontWeight.SemiBold),
        titleMedium = titleMedium.copy(fontWeight = FontWeight.SemiBold),
        bodyMedium = bodyMedium.copy(fontSize = 15.sp, lineHeight = 22.sp),
        bodySmall = bodySmall.copy(fontSize = 13.sp, lineHeight = 18.sp),
    )
}

@Composable
fun isDark(mode: ThemeMode): Boolean = when (mode) {
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
}

@Composable
fun MediScanTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalStatusColors provides Status) {
        MaterialTheme(if (dark) DarkColors else LightColors, typography = AppTypography, content = content)
    }
}
