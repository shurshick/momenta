package com.bghitech.momenta.core.design

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

enum class MomentaPalette(
    val label: String,
    val bright: Color,
    val finish: Color,
    val glow: Color,
    val lightAccent: Color,
    val darkBackground: Color,
    val lightBackground: Color,
) {
    NEON("Неон Вайб", Color(0xFF22F59E), Color(0xFF38BDF8), Color(0xFFA855F7),
        Color(0xFF006347), Color(0xFF0F0A1F), Color(0xFFF4F0FB)),
    SUNSET("Сансет Поп", Color(0xFFFFA06E), Color(0xFFFF72A9), Color(0xFFEF4899),
        Color(0xFF9E2459), Color(0xFF1B0A1E), Color(0xFFFFF3F4)),
    CYBER("Кибер Лайм", Color(0xFFC6FF45), Color(0xFF46E8FA), Color(0xFF00BCD4),
        Color(0xFF456200), Color(0xFF0D1214), Color(0xFFF4F8E9));

    val action: Brush = Brush.horizontalGradient(listOf(bright, finish))

    companion object {
        fun fromStorage(value: String?): MomentaPalette = entries.firstOrNull {
            it.name == value
        } ?: NEON
    }
}

internal val LocalMomentaPalette = staticCompositionLocalOf { MomentaPalette.NEON }
internal val LocalMomentaEffects = staticCompositionLocalOf { true }
internal val LocalMomentaDarkTheme = staticCompositionLocalOf { true }

val momentaPalette: MomentaPalette
    @Composable @ReadOnlyComposable get() = LocalMomentaPalette.current

val momentaEffectsEnabled: Boolean
    @Composable @ReadOnlyComposable get() = LocalMomentaEffects.current
