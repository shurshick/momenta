package com.bghitech.momenta.feature.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bghitech.momenta.core.design.MomentaCameraCover
import com.bghitech.momenta.core.design.momentaPalette
import com.bghitech.momenta.core.design.MomentaGreen
import com.bghitech.momenta.core.design.MomentaInk
import com.bghitech.momenta.core.design.MomentaLargeShape
import com.bghitech.momenta.core.design.MomentaLogoMark
import com.bghitech.momenta.core.design.MomentaScreen
import com.bghitech.momenta.core.design.MomentaText
import com.bghitech.momenta.core.design.MomentaTextSecondary

@Composable
fun OnboardingScreen(onCreateAccount: () -> Unit, onLogin: () -> Unit) {
    MomentaScreen {
        Column(
            modifier = Modifier.fillMaxSize().safeDrawingPadding()
                .verticalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(9.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                MomentaLogoMark(size = 29)
                Text(
                    "Момент", color = MomentaText, fontSize = 30.sp,
                    fontWeight = FontWeight.Black, letterSpacing = (-1.4).sp
                )
            }
            MomentaCameraCover()
            Text(
                text = "Один момент.\nВсе вместе.",
                color = MomentaText,
                fontSize = 45.sp,
                lineHeight = 46.sp,
                letterSpacing = (-1.8).sp,
                fontWeight = FontWeight.Black
            )
            Text(
                text = "Каждый день новая тема. Сними свой момент и посмотри, что сняли другие.",
                color = MomentaTextSecondary,
                fontSize = 17.sp,
                lineHeight = 23.sp
            )
            Surface(
                onClick = onCreateAccount,
                color = Color.Transparent,
                contentColor = MomentaInk,
                shape = MomentaLargeShape,
                modifier = Modifier.fillMaxWidth().heightIn(min = 60.dp)
                    .clip(MomentaLargeShape).background(momentaPalette.action)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Создать аккаунт", modifier = Modifier.weight(1f), fontSize = 19.sp,
                        fontWeight = FontWeight.Black)
                    Icon(Icons.AutoMirrored.Filled.ArrowForward, null, modifier = Modifier.size(21.dp))
                }
            }
            TextButton(onClick = onLogin, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                Text("Уже есть аккаунт? Войти", color = MomentaGreen, fontWeight = FontWeight.Bold)
            }
        }
    }
}
