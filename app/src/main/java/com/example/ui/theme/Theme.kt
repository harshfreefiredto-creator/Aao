package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val ColorMixSlate = androidx.compose.ui.graphics.Color(0xFF1F2A40)

private val AssetInjectorDarkScheme = darkColorScheme(
    primary = CobaltPrimary,
    onPrimary = TextPrimary,
    primaryContainer = CobaltContainer,
    onPrimaryContainer = CobaltBright,
    secondary = CyanAccent,
    onSecondary = ObsidianBlack,
    secondaryContainer = CyanContainer,
    onSecondaryContainer = CyanAccent,
    tertiary = EmeraldSuccess,
    onTertiary = ObsidianBlack,
    tertiaryContainer = EmeraldContainer,
    onTertiaryContainer = EmeraldSuccess,
    background = ObsidianBlack,
    onBackground = TextPrimary,
    surface = DeepSlate,
    onSurface = TextPrimary,
    surfaceVariant = CardSlate,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = ObsidianBlack,
    surfaceContainerLow = DeepSlate,
    surfaceContainer = CardSlate,
    surfaceContainerHigh = ElevatedSlate,
    surfaceContainerHighest = ColorMixSlate,
    outline = StrokeHighlight,
    outlineVariant = StrokeSlate,
    error = CrimsonError,
    onError = TextPrimary,
    errorContainer = CrimsonContainer,
    onErrorContainer = CrimsonError
)

val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun AssetInjectorTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = AssetInjectorDarkScheme,
        typography = AppTypography,
        shapes = AppShapes,
        content = content
    )
}
