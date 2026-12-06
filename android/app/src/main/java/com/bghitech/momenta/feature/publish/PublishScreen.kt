package com.bghitech.momenta.feature.publish

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.bghitech.momenta.R
import com.bghitech.momenta.core.design.MomentaCard
import com.bghitech.momenta.core.design.MomentaDisplayTitle
import com.bghitech.momenta.core.design.MomentaError
import com.bghitech.momenta.core.design.MomentaInk
import com.bghitech.momenta.core.design.MomentaLoading
import com.bghitech.momenta.core.design.MomentaMediumShape
import com.bghitech.momenta.core.design.MomentaPrimaryButton
import com.bghitech.momenta.core.design.MomentaScreen
import com.bghitech.momenta.core.design.MomentaText
import com.bghitech.momenta.core.design.MomentaVideoPlayer

@Composable
fun PublishScreen(
    imagePath: String,
    onBack: () -> Unit,
    onUploadSuccess: (String?) -> Unit,
    viewModel: PublishViewModel = hiltViewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var caption by rememberSaveable(imagePath) { mutableStateOf("") }

    LaunchedEffect(imagePath) { viewModel.loadImage(imagePath) }
    LaunchedEffect(state.uploaded) {
        if (state.uploaded) onUploadSuccess(state.uploadedPost?.id)
    }

    MomentaScreen {
        Column(
            modifier = Modifier.fillMaxSize().safeDrawingPadding().imePadding()
                .padding(start = 16.dp, end = 16.dp, bottom = 10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back), tint = MomentaText)
                }
                MomentaDisplayTitle("Новый момент", fontSize = 27.sp)
            }

            val previewModifier = Modifier.fillMaxWidth().aspectRatio(4f / 3f)
                .clip(MomentaMediumShape).background(MomentaInk)
            Column(
                modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                MomentaCard(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(6.dp)
                ) {
                    Box(modifier = previewModifier, contentAlignment = Alignment.Center) {
                        if (imagePath.substringAfterLast('.').lowercase() in setOf("mp4", "mov", "webm", "m4v")) {
                            MomentaVideoPlayer(videoUrl = imagePath, modifier = Modifier.fillMaxSize())
                        } else {
                            AsyncImage(
                                model = imagePath, contentDescription = "Предпросмотр снимка",
                                modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Fit
                            )
                        }
                    }
                }
                MomentaCard(modifier = Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = caption,
                            onValueChange = { caption = it },
                            label = { Text(stringResource(R.string.caption)) },
                            placeholder = { Text("Необязательно") },
                            shape = MomentaMediumShape,
                            modifier = Modifier.fillMaxWidth(),
                            minLines = 2,
                            maxLines = 4,
                            enabled = !state.isUploading
                        )
                        state.error?.let { message ->
                            Text(message, color = MomentaError, fontSize = 14.sp)
                        }
                        if (state.isCompressing) MomentaLoading(message = "Готовим файл…")
                        MomentaPrimaryButton(
                            text = stringResource(R.string.publish),
                            onClick = {
                                viewModel.publish("today", caption.trim().ifBlank { null }, null, null)
                            },
                            enabled = state.isReady,
                            loading = state.isUploading,
                            height = 55.dp
                        )
                    }
                }
            }
        }
    }
}
