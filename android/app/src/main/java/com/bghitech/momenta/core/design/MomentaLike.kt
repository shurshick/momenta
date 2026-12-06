package com.bghitech.momenta.core.design

import android.animation.ValueAnimator
import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.sin
import kotlinx.coroutines.delay

@Composable
fun MomentaLikeAction(
    liked: Boolean,
    count: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val accent = if (liked) MomentaError else MomentaTextSecondary
    MomentaMomentAction(
        onClick = onClick, modifier = modifier, enabled = enabled,
        selectedColor = MomentaError.takeIf { liked }
    ) {
        Icon(
            if (liked) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
            contentDescription = if (liked) "Снять лайк" else "Поставить лайк",
            tint = accent, modifier = Modifier.size(21.dp)
        )
        Spacer(Modifier.width(6.dp))
        Text(count.toString(), color = accent, fontSize = 14.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun MomentaLikeBurst(
    event: Int,
    modifier: Modifier = Modifier,
    origin: Offset = Offset(0.5f, 0.58f)
) {
    val enabled = momentaEffectsEnabled
    val progress = remember { Animatable(1f) }
    val heart = remember {
        Path().apply {
            moveTo(0f, 0.46f)
            cubicTo(-0.15f, 0.33f, -0.5f, 0.08f, -0.5f, -0.16f)
            cubicTo(-0.5f, -0.47f, -0.16f, -0.55f, 0f, -0.29f)
            cubicTo(0.16f, -0.55f, 0.5f, -0.47f, 0.5f, -0.16f)
            cubicTo(0.5f, 0.08f, 0.15f, 0.33f, 0f, 0.46f)
            close()
        }
    }
    val pink = Color(0xFFFF477E)
    val pearl = Color(0xFFFFB8CF)
    val accent = momentaPalette.bright

    LaunchedEffect(event) {
        if (event == 0 || !enabled) {
            progress.snapTo(1f)
            return@LaunchedEffect
        }

        val motionDisabled = coroutineContext[MotionDurationScale]?.scaleFactor == 0f ||
            (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !ValueAnimator.areAnimatorsEnabled())
        if (motionDisabled) {
            // Show the fully visible heart without asking Android to animate it.
            progress.snapTo(0.34f)
            withFrameNanos { }
            delay(480)
            progress.snapTo(1f)
        } else {
            progress.snapTo(0.08f)
            withFrameNanos { }
            delay(140)
            progress.animateTo(1f, tween(durationMillis = 820, easing = LinearEasing))
        }
    }

    if (!enabled || event == 0) return
    Canvas(modifier) {
        val t = progress.value
        if (t >= 1f) return@Canvas
        val center = Offset(size.width * origin.x, size.height * origin.y)
        val fade = (1f - (t - 0.47f).coerceAtLeast(0f) / 0.53f)
        val pop = (t / 0.14f).coerceAtMost(1f)
        val drift = 1f - (1f - t) * (1f - t)
        val lift = 39.dp.toPx() * t
        val main = center - Offset(0f, lift + 19.dp.toPx())
        val diameter = 55.dp.toPx() * (0.57f + pop * 0.43f + sin(pop * Math.PI).toFloat() * 0.22f)
        drawCircle(Color(0xFF1E1034).copy(alpha = 0.44f * fade), diameter * 0.59f, main)
        drawCircle(pearl.copy(alpha = fade * 0.75f * (1 - t)),
            12.dp.toPx() + 46.dp.toPx() * drift, main, style = Stroke(1.7.dp.toPx()))
        drawHeart(heart, pink.copy(alpha = fade), main, diameter, -9f + 9f * pop)
        drawHeart(heart, pearl.copy(alpha = fade),
            main + Offset(-39.dp.toPx(), -22.dp.toPx()) * drift, 23.dp.toPx(), -21f)
        drawHeart(heart, pink.copy(alpha = fade),
            main + Offset(47.dp.toPx(), -29.dp.toPx()) * drift, 26.dp.toPx(), 19f)
        drawHeart(heart, pearl.copy(alpha = fade),
            main + Offset(28.dp.toPx(), -60.dp.toPx()) * drift, 16.dp.toPx(), 12f)
        for (index in 0..5) {
            val angle = (index * 60 - 105) * Math.PI / 180
            val distance = 55.dp.toPx() * (0.54f + drift * 0.46f)
            val spark = main + Offset(kotlin.math.cos(angle).toFloat(), sin(angle).toFloat()) * distance
            val arm = (if (index % 2 == 0) 4.dp else 2.5.dp).toPx() * fade
            val color = (if (index % 2 == 0) accent else pearl).copy(alpha = fade)
            drawLine(color, spark - Offset(arm, 0f), spark + Offset(arm, 0f), 1.8.dp.toPx())
            drawLine(color, spark - Offset(0f, arm), spark + Offset(0f, arm), 1.8.dp.toPx())
        }
    }
}

private fun DrawScope.drawHeart(path: Path, color: Color, at: Offset, size: Float, angle: Float) {
    withTransform({
        translate(at.x, at.y)
        rotate(angle, pivot = Offset.Zero)
        scale(size, size, pivot = Offset.Zero)
    }) {
        drawPath(path, color = color)
    }
}
