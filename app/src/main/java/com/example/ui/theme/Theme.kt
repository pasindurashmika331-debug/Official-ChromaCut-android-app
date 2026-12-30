package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val ChromaDarkColorScheme = darkColorScheme(
    primary = LuminousAmber,
    onPrimary = ObsidianBg,
    primaryContainer = LuminousAmberDark,
    onPrimaryContainer = LuminousAmberBright,
    secondary = PrecisionCyan,
    onSecondary = ObsidianBg,
    secondaryContainer = PrecisionCyanDark,
    onSecondaryContainer = PrecisionCyan,
    tertiary = StudioViolet,
    onTertiary = ObsidianBg,
    error = StudioCoral,
    onError = ObsidianBg,
    background = ObsidianBg,
    onBackground = AlabasterText,
    surface = StudioSurface,
    onSurface = AlabasterText,
    surfaceVariant = StudioSurfaceElevated,
    onSurfaceVariant = SlateTextSecondary,
    surfaceContainerLowest = ObsidianBg,
    surfaceContainerLow = StudioSurface,
    surfaceContainer = StudioSurfaceElevated,
    surfaceContainerHigh = StudioSurfaceHighest,
    surfaceContainerHighest = ColorHelper.surfaceHighestDark,
    outline = StudioBorder,
    outlineVariant = StudioBorderSubtle,
)

private val ChromaLightColorScheme = lightColorScheme(
    primary = AmberLightAccent,
    onPrimary = PaperSurface,
    primaryContainer = AmberLightContainer,
    onPrimaryContainer = AmberLightAccent,
    secondary = CyanLightAccent,
    onSecondary = PaperSurface,
    secondaryContainer = CyanLightContainer,
    onSecondaryContainer = CyanLightAccent,
    tertiary = StudioViolet,
    onTertiary = PaperSurface,
    error = StudioCoral,
    onError = PaperSurface,
    background = PaperBg,
    onBackground = InkPrimary,
    surface = PaperSurface,
    onSurface = InkPrimary,
    surfaceVariant = PaperSurfaceElevated,
    onSurfaceVariant = InkSecondary,
    surfaceContainerLowest = PaperSurface,
    surfaceContainerLow = PaperBg,
    surfaceContainer = PaperSurfaceElevated,
    surfaceContainerHigh = PaperSurfaceHighest,
    surfaceContainerHighest = PaperBorder,
    outline = PaperBorder,
    outlineVariant = PaperSurfaceHighest,
)

private object ColorHelper {
    val surfaceHighestDark = androidx.compose.ui.graphics.Color(0xFF2C3142)
}

val ChromaShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun ChromaCutTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) ChromaDarkColorScheme else ChromaLightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = ChromaTypography,
        shapes = ChromaShapes,
        content = content,
    )
}
