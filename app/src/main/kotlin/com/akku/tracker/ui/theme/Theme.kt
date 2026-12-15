package com.akku.tracker.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

private val FallbackLightColors = lightColorScheme(
    primary = BentoIndigoPrimaryLight,
    onPrimary = BentoOnPrimaryLight,
    primaryContainer = BentoLavenderContainerLight,
    onPrimaryContainer = BentoOnLavenderContainerLight,
    secondary = BentoSlateSecondaryLight,
    secondaryContainer = BentoSecondaryContainerLight,
    tertiary = BentoTealTertiaryLight,
    tertiaryContainer = BentoTertiaryContainerLight,
    background = BentoSurfaceLight,
    surface = BentoSurfaceLight,
    surfaceContainerLow = BentoSurfaceLowLight,
    surfaceContainer = BentoSurfaceContainerLight,
    surfaceContainerHigh = BentoSurfaceHighLight
)

private val FallbackDarkColors = darkColorScheme(
    primary = BentoIndigoPrimaryDark,
    onPrimary = BentoOnPrimaryDark,
    primaryContainer = BentoLavenderContainerDark,
    onPrimaryContainer = BentoOnLavenderContainerDark,
    secondary = BentoSlateSecondaryDark,
    secondaryContainer = BentoSecondaryContainerDark,
    tertiary = BentoTealTertiaryDark,
    tertiaryContainer = BentoTertiaryContainerDark,
    background = BentoSurfaceDark,
    surface = BentoSurfaceDark,
    surfaceContainerLow = BentoSurfaceLowDark,
    surfaceContainer = BentoSurfaceContainerDark,
    surfaceContainerHigh = BentoSurfaceHighDark
)

@Composable
fun AkkuTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    amoledPitchBlack: Boolean = false,
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val baseScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> FallbackDarkColors
        else -> FallbackLightColors
    }

    val colorScheme = if (darkTheme && amoledPitchBlack) {
        baseScheme.copy(
            background = Color.Black,
            surface = Color.Black,
            surfaceContainerLowest = Color.Black,
            surfaceContainerLow = Color(0xFF0B0B0E),
            surfaceContainer = Color(0xFF131318),
            surfaceContainerHigh = Color(0xFF1C1C23)
        )
    } else {
        baseScheme
    }

    ProvideReducedMotion {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AkkuTypography,
            shapes = AkkuShapes,
            content = content
        )
    }
}
