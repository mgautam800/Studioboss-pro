package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val StudioDarkColorScheme = darkColorScheme(
    primary = StudioViolet,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF2B184B),
    onPrimaryContainer = StudioVioletBright,
    secondary = StudioBlue,
    onSecondary = Color(0xFF06131C),
    secondaryContainer = Color(0xFF102A3C),
    onSecondaryContainer = Color(0xFF8BE2FF),
    tertiary = StudioGold,
    onTertiary = Color(0xFF1A1200),
    background = StudioObsidian,
    onBackground = StudioTextPrimary,
    surface = StudioCharcoal,
    onSurface = StudioTextPrimary,
    surfaceVariant = StudioSurfaceHigh,
    onSurfaceVariant = StudioTextSecondary,
    surfaceContainer = StudioSurface,
    surfaceContainerHigh = StudioSurfaceHigh,
    outline = StudioBorder,
    error = StudioRose,
    onError = Color.White
)

private val StudioLightColorScheme = lightColorScheme(
    primary = StudioViolet,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFEDE7FF),
    onPrimaryContainer = Color(0xFF2E1065),
    secondary = StudioBlue,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFDBEAFE),
    onSecondaryContainer = Color(0xFF1E3A8A),
    tertiary = StudioCyan,
    onTertiary = Color.White,
    background = LightBackground,
    onBackground = LightTextPrimary,
    surface = LightSurface,
    onSurface = LightTextPrimary,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightTextSecondary,
    surfaceContainer = LightSurface,
    surfaceContainerHigh = LightSurfaceVariant,
    outline = Color(0xFFD2D8EA),
    error = StudioRose,
    onError = Color.White
)

val StudioShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun StudioBossProTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) StudioDarkColorScheme else StudioLightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = StudioTypography,
        shapes = StudioShapes,
        content = content
    )
}
