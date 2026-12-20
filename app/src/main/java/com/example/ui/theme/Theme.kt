package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val StudioDarkColorScheme = darkColorScheme(
    primary = ElectricCyan,
    onPrimary = OnElectricCyan,
    primaryContainer = ColorTokens.CyanContainer,
    onPrimaryContainer = ElectricCyan,
    secondary = StudioMagenta,
    onSecondary = OnStudioMagenta,
    secondaryContainer = StudioMagentaContainer,
    onSecondaryContainer = StudioMagenta,
    tertiary = PhosphorMint,
    onTertiary = OnElectricCyan,
    tertiaryContainer = PhosphorMintContainer,
    onTertiaryContainer = PhosphorMint,
    background = StudioObsidian,
    onBackground = StudioTextPrimary,
    surface = StudioCarbonSlate,
    onSurface = StudioTextPrimary,
    surfaceVariant = StudioMidnightGraphite,
    onSurfaceVariant = StudioTextSecondary,
    surfaceContainerLowest = StudioObsidian,
    surfaceContainerLow = StudioCarbonSlate,
    surfaceContainer = StudioMidnightGraphite,
    surfaceContainerHigh = StudioPanelElevated,
    surfaceContainerHighest = ColorTokens.HighestPanel,
    outline = StudioHairlineBorder,
    outlineVariant = ColorTokens.SubtleOutline,
    error = StudioMagenta,
    onError = OnStudioMagenta,
    errorContainer = StudioMagentaContainer,
    onErrorContainer = StudioMagenta
)

private object ColorTokens {
    val CyanContainer = androidx.compose.ui.graphics.Color(0xFF0A323D)
    val HighestPanel = androidx.compose.ui.graphics.Color(0xFF283248)
    val SubtleOutline = androidx.compose.ui.graphics.Color(0xFF1E263A)
}

val StudioShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun CreatorPulseTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = StudioDarkColorScheme,
        typography = CreatorPulseTypography,
        shapes = StudioShapes,
        content = content
    )
}
