package com.bghitech.momenta.feature.today

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.platform.LocalLifecycleOwner
import coil.compose.AsyncImage
import com.bghitech.momenta.R
import com.bghitech.momenta.core.design.MomentaAvatar
import com.bghitech.momenta.core.design.MomentaCard
import com.bghitech.momenta.core.design.MomentaError
import com.bghitech.momenta.core.design.MomentaDivider
import com.bghitech.momenta.core.design.MomentaDisplayTitle
import com.bghitech.momenta.core.design.MomentaGreen
import com.bghitech.momenta.core.design.MomentaInk
import com.bghitech.momenta.core.design.MomentaLargeShape
import com.bghitech.momenta.core.design.MomentaMediumShape
import com.bghitech.momenta.core.design.MomentaSurface
import com.bghitech.momenta.core.design.MomentaOfflineBanner
import com.bghitech.momenta.core.design.MomentaScreen
import com.bghitech.momenta.core.design.MomentaSecondaryButton
import com.bghitech.momenta.core.design.MomentaSurfaceAlt
import com.bghitech.momenta.core.design.MomentaText
import com.bghitech.momenta.core.design.MomentaTextSecondary
import com.bghitech.momenta.core.design.MomentaWarm
import com.bghitech.momenta.core.design.momentaPalette
import com.bghitech.momenta.core.design.rememberCountdownTime
import com.bghitech.momenta.domain.model.Challenge
import com.bghitech.momenta.domain.model.Post

@Composable
fun TodayScreen(
    onCaptureClick: () -> Unit,
    onOpenFeed: () -> Unit,
    onOpenBestPost: (String) -> Unit,
    viewModel: TodayViewModel = hiltViewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) viewModel.onScreenResumed()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val configuration = LocalConfiguration.current
    val compact = configuration.screenWidthDp <= 360 || configuration.fontScale > 1.25f
    MomentaScreen {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(start = 18.dp, end = 18.dp, bottom = 22.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            val challenge = state.challenge
            TodayHeader(compact)
            if (state.isOffline && (challenge != null || state.bestPost != null)) {
                MomentaOfflineBanner()
            }
            when {
                challenge != null -> ChallengeDetails(
                    challenge = challenge,
                    userPosted = state.userPostedToday || challenge.userPosted,
                    onCapture = onCaptureClick,
                    compact = compact
                )
                state.isChallengeLoading -> LoadingBar()
                else -> Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        state.challengeError ?: "Не удалось загрузить задание дня",
                        color = MomentaTextSecondary
                    )
                    MomentaSecondaryButton("Повторить", viewModel::loadChallenge)
                }
            }
            BestMomentSection(
                state = state,
                onOpenFeed = onOpenFeed,
                onOpenBestPost = onOpenBestPost,
                onRetry = viewModel::refreshBestMoment
            )
        }
    }
}

@Composable
private fun TodayHeader(compact: Boolean) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            MomentaDisplayTitle(
                "Момент дня",
                fontSize = if (compact) 26.sp else 33.sp,
                textAlign = TextAlign.Center
            )
            Icon(Icons.Default.Bolt, null, tint = MomentaWarm, modifier = Modifier.size(29.dp))
        }
        if (!compact) {
            Text("Один момент. Все вместе.", color = MomentaTextSecondary, fontSize = 13.sp)
        }
    }
}

@Composable
private fun ChallengeDetails(
    challenge: Challenge,
    userPosted: Boolean,
    onCapture: () -> Unit,
    compact: Boolean
) {
    val palette = momentaPalette
    val surface = MomentaSurface
    val cardBrush = Brush.linearGradient(listOf(
        lerp(surface, palette.bright, 0.19f),
        lerp(surface, palette.glow, 0.29f)
    ))
    Column(
        modifier = Modifier.fillMaxWidth().clip(MomentaLargeShape)
            .background(cardBrush).border(1.dp, MomentaDivider, MomentaLargeShape)
            .padding(if (compact) 12.dp else 16.dp),
        verticalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "Тема дня", color = MomentaGreen, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.clip(CircleShape).background(MomentaSurface.copy(alpha = 0.8f))
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            )
            if (challenge.participantsCount > 0) {
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.Groups, null, tint = MomentaGreen, modifier = Modifier.size(17.dp))
                    Text("${challenge.participantsCount} в теме", color = MomentaTextSecondary, fontSize = 12.sp)
                }
            }
        }
        Text(
            text = challenge.title.ifBlank { stringResource(R.string.default_challenge_title) },
            color = MomentaText,
            fontSize = if (compact) 24.sp else 29.sp,
            lineHeight = if (compact) 28.sp else 33.sp,
            letterSpacing = (-0.6).sp,
            fontWeight = FontWeight.Black,
            modifier = Modifier.semantics { heading() }
        )
        Text(
            text = challenge.prompt?.takeIf { it.isNotBlank() }
                ?: challenge.description?.takeIf { it.isNotBlank() }
                ?: stringResource(R.string.default_challenge_description),
            color = MomentaTextSecondary,
            fontSize = 16.sp,
            lineHeight = 22.sp
        )
        val timeLeft = challenge.endsAt?.let { rememberCountdownTime(it) }.orEmpty()
        BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 5.dp)) {
            if (timeLeft.isEmpty()) {
                CaptureAction(userPosted, onCapture, Modifier.fillMaxWidth())
            } else if (compact || maxWidth < 290.dp) {
                Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    CaptureAction(userPosted, onCapture, Modifier.fillMaxWidth())
                    DeadlineTile(timeLeft, Modifier.fillMaxWidth())
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    DeadlineTile(timeLeft, Modifier.weight(1f))
                    CaptureAction(userPosted, onCapture, Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun DeadlineTile(timeLeft: String, modifier: Modifier) {
    Column(
        modifier = modifier.heightIn(min = 70.dp).clip(MomentaMediumShape)
            .background(MomentaWarm.copy(alpha = 0.16f))
            .border(1.dp, MomentaWarm.copy(alpha = 0.28f), MomentaMediumShape)
            .padding(horizontal = 10.dp, vertical = 9.dp),
        verticalArrangement = Arrangement.Center
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Default.AccessTime, null, tint = MomentaWarm, modifier = Modifier.size(15.dp))
            Text("До конца дня", color = MomentaWarm, fontSize = 12.sp)
        }
        Text(
            timeLeft, color = MomentaText, fontFamily = FontFamily.Monospace,
            fontSize = 20.sp, lineHeight = 22.sp, fontWeight = FontWeight.Black
        )
    }
}

@Composable
private fun CaptureAction(userPosted: Boolean, onCapture: () -> Unit, modifier: Modifier) {
    val inset = modifier.heightIn(min = 70.dp).clip(MomentaMediumShape)
    if (userPosted) {
        Row(
            modifier = inset.background(MomentaSurface.copy(alpha = 0.88f)).padding(8.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Default.Check, null, tint = MomentaGreen, modifier = Modifier.size(17.dp))
            Text("Момент снят", color = MomentaText, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        }
    } else {
        Surface(
            onClick = onCapture,
            modifier = inset.background(momentaPalette.action),
            color = Color.Transparent,
            contentColor = MomentaInk,
            shape = MomentaMediumShape
        ) {
            Column(
                modifier = Modifier.padding(vertical = 8.dp, horizontal = 5.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(Icons.Default.PhotoCamera, null, modifier = Modifier.size(26.dp))
                Text("Снять момент", fontSize = 14.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.Center)
            }
        }
    }
}

@Composable
private fun BestMomentSection(
    state: TodayUiState,
    onOpenFeed: () -> Unit,
    onOpenBestPost: (String) -> Unit,
    onRetry: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Лучший момент дня",
                modifier = Modifier.weight(1f).semantics { heading() },
                color = MomentaText,
                fontSize = 19.sp,
                lineHeight = 23.sp,
                fontWeight = FontWeight.Black
            )
            TextButton(onClick = onOpenFeed) {
                Text("В ленту", color = MomentaGreen, fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(end = 5.dp))
                Icon(Icons.AutoMirrored.Filled.ArrowForward, null, tint = MomentaGreen,
                    modifier = Modifier.size(17.dp))
            }
        }
        val post = state.bestPost
        when {
            post != null -> BestMomentCard(post) { onOpenBestPost(post.id) }
            state.isBestMomentLoading -> LoadingBar()
            state.bestMomentOffline -> {
                Text("Лента пока недоступна", color = MomentaTextSecondary, fontSize = 15.sp)
                TextButton(onClick = onRetry) { Text("Загрузить снова") }
            }
            else -> MomentaCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(9.dp)
                ) {
                    Box(
                        modifier = Modifier.size(52.dp).clip(MomentaMediumShape)
                            .background(MomentaWarm.copy(alpha = 0.17f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.AutoAwesome, null, tint = MomentaWarm, modifier = Modifier.size(24.dp))
                    }
                    Text("Лучший кадр ещё впереди", color = MomentaText, fontWeight = FontWeight.Bold)
                    Text("Сегодня ещё нет снимков.", color = MomentaTextSecondary, fontSize = 14.sp)
                }
            }
        }
    }
}

@Composable
private fun LoadingBar() {
    Box(
        Modifier.fillMaxWidth().height(64.dp)
            .clip(MomentaLargeShape).background(MomentaSurfaceAlt)
    )
}

@Composable
private fun BestMomentCard(post: Post, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = MomentaLargeShape,
        color = MomentaSurfaceAlt,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column {
            Box(
                modifier = Modifier.fillMaxWidth().aspectRatio(1.65f),
                contentAlignment = Alignment.Center
            ) {
                AsyncImage(
                    model = post.previewUrl.ifBlank { post.thumbUrl.orEmpty() },
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
                if (post.mediaType == "video") {
                    Icon(
                        Icons.Default.PlayArrow,
                        "Видео",
                        tint = Color.White,
                        modifier = Modifier.size(42.dp).clip(CircleShape)
                            .background(MomentaInk.copy(alpha = 0.75f)).padding(8.dp)
                    )
                }
            }
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    MomentaAvatar(
                        avatarUrl = post.user.avatarUrl,
                        avatarKey = post.user.avatarKey,
                        username = post.user.username,
                        size = 34.dp
                    )
                    Text(
                        text = post.user.displayName ?: post.user.username,
                        color = MomentaText,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    Icon(Icons.Default.Favorite, "Лайки", tint = MomentaError, modifier = Modifier.size(17.dp))
                    Text(post.likesCount.toString(), color = MomentaText, fontWeight = FontWeight.Bold)
                }
                post.caption?.takeIf { it.isNotBlank() }?.let {
                    Text(it, color = MomentaTextSecondary, maxLines = 3)
                }
            }
        }
    }
}
