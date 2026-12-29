package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

private val MtzLightColorScheme = lightColorScheme(
    primary = MtzBlue,
    onPrimary = Color.White,
    primaryContainer = MtzBlueSoft,
    onPrimaryContainer = MtzBlueDark,
    secondary = MtzPurple,
    onSecondary = Color.White,
    secondaryContainer = MtzPurpleSoft,
    onSecondaryContainer = MtzPurple,
    tertiary = MtzGreen,
    onTertiary = Color.White,
    tertiaryContainer = MtzGreenSoft,
    onTertiaryContainer = MtzGreen,
    error = MtzRed,
    onError = Color.White,
    errorContainer = MtzRedSoft,
    onErrorContainer = MtzRed,
    background = MtzBackground,
    onBackground = MtzText,
    surface = MtzBackground,
    onSurface = MtzText,
    surfaceVariant = MtzPanel,
    onSurfaceVariant = MtzTextSecondary,
    surfaceContainerLowest = MtzBackground,
    surfaceContainerLow = MtzPanelElevated,
    surfaceContainer = MtzPanel,
    surfaceContainerHigh = Color(0xFFE9EEF5),
    surfaceContainerHighest = Color(0xFFE0E7F0),
    outline = MtzBorder,
    outlineVariant = MtzGridLine
)

private val MtzShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun MtzAnalyzerTheme(
    content: @Composable () -> Unit
) {
    // Enforce full Persian RTL layout direction consistently across all screens and dialogs
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        MaterialTheme(
            colorScheme = MtzLightColorScheme,
            typography = MtzTypography,
            shapes = MtzShapes,
            content = content
        )
    }
}
