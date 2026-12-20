package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

private val AbhiLightColorScheme = lightColorScheme(
    primary = AbhiElectricBlue,
    onPrimary = AbhiWhite,
    primaryContainer = AbhiMistBlue,
    onPrimaryContainer = AbhiDeepBlue,
    secondary = AbhiSoftCyan,
    onSecondary = AbhiWhite,
    secondaryContainer = AbhiPaleCyan,
    onSecondaryContainer = AbhiDeepBlue,
    tertiary = AbhiSkyCyan,
    onTertiary = AbhiInk,
    background = AbhiPearl,
    onBackground = AbhiInk,
    surface = AbhiWhite,
    onSurface = AbhiInk,
    surfaceVariant = AbhiIce,
    onSurfaceVariant = AbhiSlate,
    outline = AbhiFrostBorder,
    outlineVariant = AbhiDivider,
    error = AbhiError,
    onError = AbhiWhite,
    errorContainer = AbhiErrorContainer,
    onErrorContainer = AbhiError
)

private val AbhiDarkColorScheme = darkColorScheme(
    primary = AbhiNightBlue,
    onPrimary = AbhiNightBg,
    primaryContainer = AbhiNightElevated,
    onPrimaryContainer = AbhiSkyCyan,
    secondary = AbhiNightCyan,
    onSecondary = AbhiNightBg,
    secondaryContainer = AbhiNightElevated,
    onSecondaryContainer = AbhiAquaGlow,
    tertiary = AbhiSkyCyan,
    onTertiary = AbhiNightBg,
    background = AbhiNightBg,
    onBackground = AbhiNightText,
    surface = AbhiNightSurface,
    onSurface = AbhiNightText,
    surfaceVariant = AbhiNightElevated,
    onSurfaceVariant = AbhiNightSubtext,
    outline = AbhiNightBorder,
    outlineVariant = AbhiNightBorder,
    error = AbhiError,
    onError = AbhiWhite,
    errorContainer = AbhiNightErrorContainer,
    onErrorContainer = AbhiErrorContainer
)

val AbhiShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun AbhiAiTheme(
    darkTheme: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) AbhiDarkColorScheme else AbhiLightColorScheme
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = !darkTheme
                controller.isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = AbhiTypography,
        shapes = AbhiShapes,
        content = content
    )
}
