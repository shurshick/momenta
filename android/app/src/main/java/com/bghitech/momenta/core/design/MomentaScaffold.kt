package com.bghitech.momenta.core.design

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Composable
fun MomentaScreen(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val palette = momentaPalette
    val effectsEnabled = momentaEffectsEnabled
    val opacity = if (LocalMomentaDarkTheme.current) 0.20f else 0.08f
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MomentaBackground)
            .drawWithCache {
                val radius = size.minDimension.coerceAtLeast(1f)
                val topGlow = Brush.radialGradient(
                    listOf(palette.glow.copy(alpha = opacity), Color.Transparent),
                    center = Offset(size.width * 0.9f, size.height * 0.1f),
                    radius = radius * 0.68f
                )
                val bottomGlow = Brush.radialGradient(
                    listOf(palette.bright.copy(alpha = opacity * 0.64f), Color.Transparent),
                    center = Offset(size.width * 0.1f, size.height * 0.78f),
                    radius = radius * 0.74f
                )
                onDrawBehind {
                    if (effectsEnabled) {
                        drawRect(topGlow)
                        drawRect(bottomGlow)
                    }
                }
            },
    ) {
        Box(
            modifier = modifier
                .widthIn(max = 720.dp)
                .fillMaxSize()
                .align(Alignment.TopCenter),
            content = content
        )
    }
}
