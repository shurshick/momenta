package com.bghitech.momenta.core.design

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color

internal val MomentaDarkBackground = Color(0xFF141321)
internal val MomentaDarkSurface = Color(0xFF1F1E31)
internal val MomentaDarkSurfaceAlt = Color(0xFF282740)
internal val MomentaDarkText = Color(0xFFFFF6FF)
internal val MomentaDarkTextSecondary = Color(0xFFD4C3DF)
internal val MomentaDarkDivider = Color(0xFF473359)

internal val MomentaLightBackground = Color(0xFFF9F7EE)
internal val MomentaLightSurface = Color(0xFFFFFFFF)
internal val MomentaLightSurfaceAlt = Color(0xFFEAE7F9)
internal val MomentaLightText = Color(0xFF1D1930)
internal val MomentaLightTextSecondary = Color(0xFF565165)
internal val MomentaLightDivider = Color(0xFFDED8E9)

internal val MomentaViolet = Color(0xFF662ED4)
internal val MomentaVioletLight = Color(0xFFD7B5FF)
internal val MomentaBrandWarm = Color(0xFFFFCA7C)
internal val MomentaBrandBlue = Color(0xFF215F9D)
internal val MomentaBrandError = Color(0xFFB91F51)
val MomentaInk = Color(0xFF171421)

val MomentaBackground: Color
    @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.background
val MomentaSurface: Color
    @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.surface
val MomentaSurfaceAlt: Color
    @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.surfaceVariant
val MomentaGreen: Color
    @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.primary
val MomentaWarm: Color
    @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.secondary
val MomentaBlue: Color
    @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.tertiary
val MomentaText: Color
    @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.onBackground
val MomentaTextSecondary: Color
    @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.onSurfaceVariant
val MomentaDivider: Color
    @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.outlineVariant
val MomentaError: Color
    @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.error
val MomentaGreenAlpha: Color
    @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.primary.copy(alpha = 0.20f)
val MomentaGreenGlow: Color
    @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.primary.copy(alpha = 0.10f)
val MomentaCardBorder: Color
    @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.outlineVariant
