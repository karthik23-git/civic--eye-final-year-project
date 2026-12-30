package com.civiceye.app.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val CivicEyeLightColorScheme = lightColorScheme(
    primary = CivicTealPrimary,
    onPrimary = Color.White,
    primaryContainer = CivicTealContainer,
    onPrimaryContainer = CivicOnTealContainer,
    secondary = CivicSlateSecondary,
    onSecondary = Color.White,
    secondaryContainer = CivicSlateContainer,
    onSecondaryContainer = CivicTextPrimary,
    tertiary = CivicSuccess,
    onTertiary = Color.White,
    tertiaryContainer = CivicSuccessContainer,
    onTertiaryContainer = CivicTextPrimary,
    background = CivicBackground,
    onBackground = CivicTextPrimary,
    surface = CivicSurface,
    onSurface = CivicTextPrimary,
    surfaceVariant = CivicSurfaceVariant,
    onSurfaceVariant = CivicTextSecondary,
    outline = CivicOutline,
    outlineVariant = CivicOutlineVariant,
    error = CivicError,
    onError = Color.White,
    errorContainer = CivicErrorContainer,
    onErrorContainer = CivicError,
)

val CivicEyeShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

/** Light-mode Material 3 theme using Civic Eye's #0B6E5F teal brand identity and Inter font. */
@Composable
fun CivicEyeTheme(
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = CivicEyeLightColorScheme,
        typography = CivicEyeTypography,
        shapes = CivicEyeShapes,
        content = content,
    )
}
