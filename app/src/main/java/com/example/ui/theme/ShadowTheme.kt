package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val LightColorScheme = lightColorScheme(
    primary = Color(0xFF0F52BA), // Sapphire Blue
    onPrimary = Color.White,
    secondary = Color(0xFF4B8EAE),
    onSecondary = Color.White,
    background = Color(0xFFF2F5FA),
    onBackground = Color(0xFF0C1014),
    surface = Color.White,
    onSurface = Color(0xFF0C1014),
    surfaceVariant = Color(0xFFE3EBF5),
    onSurfaceVariant = Color(0xFF2C394B)
)

private val DarkColorScheme = darkColorScheme(
    primary = Color(0xFF30A2FF), // Sky cyber blue
    onPrimary = Color.Black,
    secondary = Color(0xFF00D2C4),
    onSecondary = Color.Black,
    background = Color(0xFF0A0F1D), // Dark cosmic midnight
    onBackground = Color(0xFFE2E8F0),
    surface = Color(0xFF152238), // Carbon panel
    onSurface = Color(0xFFE2E8F0),
    surfaceVariant = Color(0xFF1C2D4B),
    onSurfaceVariant = Color(0xFF94A3B8)
)

private val AmoledColorScheme = darkColorScheme(
    primary = Color(0xFF10B981), // Neon matrix green
    onPrimary = Color.Black,
    secondary = Color(0xFF00C7D5),
    onSecondary = Color.Black,
    background = Color(0xFF000000), // Pure amoled pitch black
    onBackground = Color(0xFFF3F4F6),
    surface = Color(0xFF0E0E0E), // Slate dark
    onSurface = Color(0xFFF3F4F6),
    surfaceVariant = Color(0xFF18181B),
    onSurfaceVariant = Color(0xFFD1D5DB)
)

@Composable
fun ShadowChatTheme(
    themeMode: String = "DARK", // "LIGHT", "DARK", "AMOLED"
    content: @Composable () -> Unit
) {
    val colorScheme = when (themeMode) {
        "LIGHT" -> LightColorScheme
        "AMOLED" -> AmoledColorScheme
        else -> DarkColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}
