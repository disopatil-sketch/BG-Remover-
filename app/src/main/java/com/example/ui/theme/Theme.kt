package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val LightColors = lightColorScheme(
    primary = VioletPrimary,
    onPrimary = Color.White,
    primaryContainer = VioletPrimaryContainer,
    onPrimaryContainer = OnVioletPrimaryContainer,
    secondary = VioletSecondary,
    onSecondary = Color.White,
    secondaryContainer = VioletSecondaryContainer,
    onSecondaryContainer = OnVioletSecondaryContainer,
    tertiary = OrchidTertiary,
    onTertiary = Color.White,
    tertiaryContainer = OrchidTertiaryContainer,
    onTertiaryContainer = OnOrchidTertiaryContainer,
    background = LightBackground,
    onBackground = LightOnSurface,
    surface = LightSurface,
    onSurface = LightOnSurface,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightOnSurfaceVariant,
    outline = LightOutline,
    error = RoseError
)

private val DarkColors = darkColorScheme(
    primary = DarkVioletPrimary,
    onPrimary = DarkOnVioletPrimary,
    primaryContainer = DarkVioletPrimaryContainer,
    onPrimaryContainer = DarkOnVioletPrimaryContainer,
    secondary = DarkVioletSecondary,
    onSecondary = Color(0xFF1F0B3A),
    secondaryContainer = DarkVioletSecondaryContainer,
    onSecondaryContainer = DarkOnVioletSecondaryContainer,
    tertiary = DarkOrchidTertiary,
    onTertiary = Color(0xFF3E0446),
    tertiaryContainer = DarkOrchidTertiaryContainer,
    onTertiaryContainer = Color(0xFFFAE8FF),
    background = DarkBackground,
    onBackground = DarkOnSurface,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkOnSurfaceVariant,
    outline = DarkOutline,
    error = Color(0xFFFCA5A5)
)

val AppShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

enum class ThemeMode {
    SYSTEM, LIGHT, DARK
}

@Composable
fun BgRemoverTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit
) {
    val isDark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    MaterialTheme(
        colorScheme = if (isDark) DarkColors else LightColors,
        typography = AppTypography,
        shapes = AppShapes,
        content = content
    )
}
