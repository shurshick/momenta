package com.bghitech.momenta.core.design

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.bghitech.momenta.R

@Composable
fun MomentaCameraCover(content: @Composable BoxScope.() -> Unit = {}) {
    Box(
        modifier = Modifier.fillMaxWidth().aspectRatio(1.62f)
            .clip(MomentaLargeShape).background(MomentaInk)
    ) {
        Image(
            painter = painterResource(R.drawable.momenta_phone_cover),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.matchParentSize().drawWithContent {
                drawContent()
                val inset = 13.dp.toPx()
                val arm = 13.dp.toPx()
                val width = 2.dp.toPx()
                val topRight = Offset(size.width - inset, inset)
                val bottomLeft = Offset(inset, size.height - inset)
                val ink = Color.White.copy(alpha = 0.9f)
                drawLine(ink, topRight - Offset(arm, 0f), topRight, width, StrokeCap.Round)
                drawLine(ink, topRight, topRight + Offset(0f, arm), width, StrokeCap.Round)
                drawLine(ink, bottomLeft - Offset(0f, arm), bottomLeft, width, StrokeCap.Round)
                drawLine(ink, bottomLeft, bottomLeft + Offset(arm, 0f), width, StrokeCap.Round)
            }
        )
        content()
    }
}
