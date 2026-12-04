package com.bghitech.momenta.core.design

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color

private val DarkColors = darkColorScheme(
    primary = MomentaVioletLight,
    onPrimary = MomentaDarkBackground,
    primaryContainer = Color(0xFF4A277A),
    onPrimaryContainer = MomentaDarkText,
    secondary = MomentaBrandWarm,
    onSecondary = MomentaDarkBackground,
    tertiary = Color(0xFF9AD7FF),
    onTertiary = MomentaDarkBackground,
    background = MomentaDarkBackground,
    onBackground = MomentaDarkText,
    surface = MomentaDarkSurface,
    onSurface = MomentaDarkText,
    surfaceVariant = MomentaDarkSurfaceAlt,
    onSurfaceVariant = MomentaDarkTextSecondary,
    outline = Color(0xFFAA93BA),
    outlineVariant = MomentaDarkDivider,
    error = Color(0xFFFF6B83),
    onError = MomentaDarkBackground
)

private val LightColors = lightColorScheme(
    primary = MomentaViolet,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFEEDCFF),
    onPrimaryContainer = Color(0xFF361567),
    secondary = Color(0xFF954910),
    onSecondary = Color.White,
    tertiary = MomentaBrandBlue,
    onTertiary = Color.White,
    background = MomentaLightBackground,
    onBackground = MomentaLightText,
    surface = MomentaLightSurface,
    onSurface = MomentaLightText,
    surfaceVariant = MomentaLightSurfaceAlt,
    onSurfaceVariant = MomentaLightTextSecondary,
    outline = Color(0xFF80638C),
    outlineVariant = MomentaLightDivider,
    error = MomentaBrandError,
    onError = Color.White
)

@Composable
fun MomentaTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    palette: MomentaPalette = MomentaPalette.NEON,
    effectsEnabled: Boolean = true,
    content: @Composable () -> Unit
) {
    val base = if (darkTheme) DarkColors else LightColors
    val accent = if (darkTheme) palette.bright else palette.lightAccent
    val background = if (darkTheme) palette.darkBackground else palette.lightBackground
    val colors = base.copy(
        primary = accent,
        onPrimary = if (darkTheme) MomentaInk else Color.White,
        background = background,
        surface = if (darkTheme) androidx.compose.ui.graphics.lerp(background, Color.White, 0.07f)
            else Color.White,
        surfaceVariant = androidx.compose.ui.graphics.lerp(background, palette.glow, 0.13f),
        outlineVariant = androidx.compose.ui.graphics.lerp(background, accent, 0.25f)
    )
    CompositionLocalProvider(
        LocalMomentaPalette provides palette,
        LocalMomentaEffects provides effectsEnabled,
        LocalMomentaDarkTheme provides darkTheme
    ) {
        MaterialTheme(
            colorScheme = colors,
            typography = MomentaTypography,
            shapes = MomentaMaterialShapes,
            content = content
        )
    }
}
