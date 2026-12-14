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
    primary = PixelGreenPrimaryLight,
    onPrimary = PixelGreenOnPrimaryLight,
    primaryContainer = PixelGreenContainerLight,
    onPrimaryContainer = PixelGreenOnContainerLight,
    secondary = PixelTealSecondaryLight,
    secondaryContainer = PixelTealContainerLight,
    tertiary = PixelBlueTertiaryLight,
    tertiaryContainer = PixelBlueContainerLight,
    background = PixelSurfaceLight,
    surface = PixelSurfaceLight,
    surfaceContainerLow = PixelSurfaceLowLight,
    surfaceContainer = PixelSurfaceContainerLight,
    surfaceContainerHigh = PixelSurfaceHighLight
)

private val FallbackDarkColors = darkColorScheme(
    primary = PixelGreenPrimaryDark,
    onPrimary = PixelGreenOnPrimaryDark,
    primaryContainer = PixelGreenContainerDark,
    onPrimaryContainer = PixelGreenOnContainerDark,
    secondary = PixelTealSecondaryDark,
    secondaryContainer = PixelTealContainerDark,
    tertiary = PixelBlueTertiaryDark,
    tertiaryContainer = PixelBlueContainerDark,
    background = PixelSurfaceDark,
    surface = PixelSurfaceDark,
    surfaceContainerLow = PixelSurfaceLowDark,
    surfaceContainer = PixelSurfaceContainerDark,
    surfaceContainerHigh = PixelSurfaceHighDark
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
            surfaceContainerLow = Color(0xFF0A0A0A),
            surfaceContainer = Color(0xFF121212),
            surfaceContainerHigh = Color(0xFF1A1A1A)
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
