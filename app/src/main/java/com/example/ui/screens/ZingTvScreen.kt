package com.example.ui.screens

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.compose.ContentFrame
import androidx.media3.ui.compose.SURFACE_TYPE_TEXTURE_VIEW
import com.example.R
import com.example.model.ZingTvBroadcastSnapshot
import com.example.model.ZingTvScheduler
import com.example.ui.ZingUiState
import com.example.ui.components.ImmersivePlaybackEffect
import com.example.ui.components.KeepScreenAwakeEffect
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.GoldHdLight
import com.example.ui.theme.IndigoCore
import com.example.ui.theme.ObsidianBase
import com.example.ui.theme.OutfitFontFamily
import com.example.ui.theme.TextSlate
import com.example.ui.theme.TextWhite
import com.example.ui.theme.VioletBright
import kotlinx.coroutines.delay

const val ZING_TV_LIVE_OVERLAY_TIMEOUT_MS = 5_000L

private tailrec fun Context.findZingTvActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findZingTvActivity()
    else -> null
}

@OptIn(UnstableApi::class)
@Composable
fun ZingTvScreen(
    player: Player,
    uiState: ZingUiState,
    onBack: () -> Unit,
    onAppBackgrounded: (Boolean) -> Unit,
    onAppForegrounded: () -> Unit,
    onLiveTouchInteraction: () -> Unit = {}
) {
    ImmersivePlaybackEffect(enabled = true)
    KeepScreenAwakeEffect(keepAwake = uiState.isZingTvActive)

    val context = LocalContext.current
    val activity = remember(context) { context.findZingTvActivity() }
    val configuration = LocalConfiguration.current
    var isLandscapeOrientation by remember {
        mutableStateOf(configuration.orientation == Configuration.ORIENTATION_LANDSCAPE)
    }
    LaunchedEffect(configuration.orientation) {
        isLandscapeOrientation = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    }

    val handleBack = {
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        onBack()
    }

    BackHandler(onBack = handleBack)

    DisposableEffect(Unit) {
        onDispose {
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        onAppBackgrounded(false)
    }

    LifecycleEventEffect(Lifecycle.Event.ON_START) {
        onAppForegrounded()
    }

    val snapshot = uiState.zingTvSnapshot
    var showLiveOverlay by remember { mutableStateOf(false) }
    var isTouchingScreen by remember { mutableStateOf(false) }
    var liveOverlayInteractionTick by remember { mutableIntStateOf(0) }

    LaunchedEffect(showLiveOverlay, isTouchingScreen, liveOverlayInteractionTick) {
        if (showLiveOverlay && !isTouchingScreen) {
            delay(ZING_TV_LIVE_OVERLAY_TIMEOUT_MS)
            showLiveOverlay = false
        }
    }

    val registerTouchInteraction: () -> Unit = {
        showLiveOverlay = true
        liveOverlayInteractionTick += 1
        onLiveTouchInteraction()
    }

    val toggleOrientation: () -> Unit = {
        val targetLandscape = !isLandscapeOrientation
        isLandscapeOrientation = targetLandscape
        activity?.requestedOrientation = if (targetLandscape) {
            ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        } else {
            ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        }
        registerTouchInteraction()
    }

    val resolvedAspectRatio: Float = (
        uiState.detectedAspectRatio
            ?: if (
                uiState.detectedPortrait
                    ?: ((snapshot as? ZingTvBroadcastSnapshot.Playing)?.program?.aspectHintPortrait
                        ?: uiState.currentVideo?.aspectHintPortrait) == true
            ) {
                9f / 16f
            } else {
                16f / 9f
            }
        ).coerceIn(0.35f, 3.0f)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    isTouchingScreen = true
                    showLiveOverlay = true
                    liveOverlayInteractionTick += 1
                    onLiveTouchInteraction()
                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            if (event.changes.none { it.pressed }) break
                        }
                    } finally {
                        isTouchingScreen = false
                        liveOverlayInteractionTick += 1
                    }
                }
            }
            .testTag("zing_tv_screen")
    ) {
        when (snapshot) {
            is ZingTvBroadcastSnapshot.NoTvShows -> {
                NoTvShowsBroadcastScreen(
                    moviesAvailableCount = snapshot.moviesAvailableCount,
                    onBack = handleBack
                )
            }

            is ZingTvBroadcastSnapshot.CommercialBreak -> {
                CommercialBreakBumperScreen(
                    snapshot = snapshot,
                    modifier = Modifier
                        .fillMaxSize()
                        .zIndex(3f)
                )
            }

            is ZingTvBroadcastSnapshot.Playing, null -> {
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxSize()
                        .clipToBounds()
                        .zIndex(0f),
                    contentAlignment = Alignment.Center
                ) {
                    val targetW = maxHeight * resolvedAspectRatio
                    val stageModifier = if (targetW <= maxWidth) {
                        Modifier
                            .fillMaxHeight()
                            .aspectRatio(resolvedAspectRatio)
                    } else {
                        Modifier
                            .fillMaxWidth()
                            .aspectRatio(resolvedAspectRatio)
                    }

                    if (uiState.isPreviewFallbackMode) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        listOf(Color(0xFF0A0D1E), Color(0xFF13193B), Color(0xFF090B16))
                                    )
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.LiveTv,
                                    contentDescription = null,
                                    tint = CyanAccent,
                                    modifier = Modifier.size(44.dp)
                                )
                                Text(
                                    text = snapshot?.program?.title ?: "Zing TV Live Broadcast",
                                    color = TextWhite,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(horizontal = 24.dp)
                                )
                            }
                        }
                    } else {
                        Box(
                            modifier = stageModifier
                                .clipToBounds()
                                .testTag("zing_tv_video_stage"),
                            contentAlignment = Alignment.Center
                        ) {
                            key(snapshot?.program?.id) {
                                ContentFrame(
                                    player = player,
                                    modifier = Modifier.fillMaxSize(),
                                    surfaceType = SURFACE_TYPE_TEXTURE_VIEW,
                                    contentScale = ContentScale.Fit
                                )
                            }
                        }
                    }

                    if (uiState.isBuffering && !uiState.isPreviewFallbackMode) {
                        CircularProgressIndicator(
                            color = CyanAccent,
                            modifier = Modifier.size(38.dp)
                        )
                    }
                }

                // Permanent VIP Top-Left ZING TV channel logo watermark (always visible during broadcast)
                Image(
                    painter = painterResource(id = R.drawable.zing_tv_logo),
                    contentDescription = stringResource(R.string.zing_tv_watermark_desc),
                    contentScale = ContentScale.Fit,
                    alpha = 0.92f,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .zIndex(2f)
                        .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Top + WindowInsetsSides.Start))
                        .padding(start = 14.dp, top = 12.dp)
                        .width(116.dp)
                        .wrapContentHeight()
                        .testTag("zing_tv_watermark_logo")
                )

                // Top "LIVE" indicator & 16:9 / 9:16 Rotate overlay — hidden by default during clean broadcast;
                // reveals on screen touch and auto-hides after 5 seconds of inactivity.
                AnimatedVisibility(
                    visible = showLiveOverlay,
                    enter = fadeIn(tween(180)),
                    exit = fadeOut(tween(240)),
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .zIndex(4f)
                ) {
                    ZingTvTopLiveOverlay(
                        isMovieSlot = snapshot?.isMovieSlot == true,
                        isLandscapeOrientation = isLandscapeOrientation,
                        onLiveClick = registerTouchInteraction,
                        onRotateClick = toggleOrientation,
                        onBack = handleBack
                    )
                }
            }
        }
    }
}

@Composable
private fun ZingTvTopLiveOverlay(
    isMovieSlot: Boolean,
    isLandscapeOrientation: Boolean,
    onLiveClick: () -> Unit,
    onRotateClick: () -> Unit,
    onBack: () -> Unit
) {
    val infiniteTransition = rememberInfiniteTransition(label = "liveDotPulse")
    val dotAlpha by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = 0.35f,
        animationSpec = infiniteRepeatable(
            animation = tween(750),
            repeatMode = RepeatMode.Reverse
        ),
        label = "liveDotAlpha"
    )

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .testTag("zing_tv_live_overlay")
    ) {
        if (maxWidth >= 520.dp) {
            LiveBadgePill(
                dotAlpha = dotAlpha,
                isMovieSlot = isMovieSlot,
                onClick = onLiveClick,
                modifier = Modifier.align(Alignment.Center)
            )

            Row(
                modifier = Modifier.align(Alignment.CenterEnd),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ZingTvRotatePill(
                    isLandscapeOrientation = isLandscapeOrientation,
                    onClick = onRotateClick
                )
                ZingTvBackIconButton(onBack = onBack)
            }
        } else {
            Column(
                modifier = Modifier.align(Alignment.TopEnd),
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    LiveBadgePill(
                        dotAlpha = dotAlpha,
                        isMovieSlot = false,
                        onClick = onLiveClick
                    )
                    ZingTvRotatePill(
                        isLandscapeOrientation = isLandscapeOrientation,
                        onClick = onRotateClick
                    )
                    ZingTvBackIconButton(onBack = onBack)
                }

                if (isMovieSlot) {
                    Text(
                        text = "8 PM MOVIE",
                        color = GoldHdLight,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(Color(0xD9101325))
                            .border(1.dp, GoldHdLight.copy(alpha = 0.45f), RoundedCornerShape(999.dp))
                            .padding(horizontal = 10.dp, vertical = 3.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun LiveBadgePill(
    dotAlpha: Float,
    isMovieSlot: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(999.dp))
            .background(Color(0xD9101325))
            .border(1.dp, Color(0x88EF4444), RoundedCornerShape(999.dp))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 14.dp, vertical = 7.dp)
            .testTag("zing_tv_live_button"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .alpha(dotAlpha)
                .clip(CircleShape)
                .background(Color(0xFFEF4444))
        )
        Text(
            text = stringResource(R.string.zing_tv_live_badge),
            color = TextWhite,
            fontSize = 12.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 0.8.sp
        )
        if (isMovieSlot) {
            Text(
                text = "• 8 PM MOVIE",
                color = GoldHdLight,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun ZingTvRotatePill(
    isLandscapeOrientation: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val targetLabel = if (isLandscapeOrientation) "9:16" else "16:9"
    val contentDesc = stringResource(
        if (isLandscapeOrientation) {
            R.string.zing_tv_rotate_to_portrait
        } else {
            R.string.zing_tv_rotate_to_landscape
        }
    )
    Row(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(999.dp))
            .background(Color(0xD9101325))
            .border(1.dp, CyanAccent.copy(alpha = 0.65f), RoundedCornerShape(999.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp)
            .testTag("zing_tv_rotate_button"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(
            imageVector = Icons.Filled.ScreenRotation,
            contentDescription = contentDesc,
            tint = CyanAccent,
            modifier = Modifier.size(16.dp)
        )
        Text(
            text = targetLabel,
            color = TextWhite,
            fontSize = 12.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 0.4.sp
        )
    }
}

@Composable
private fun ZingTvBackIconButton(onBack: () -> Unit) {
    IconButton(
        onClick = onBack,
        modifier = Modifier
            .clip(CircleShape)
            .background(Color(0xA6101325))
            .testTag("zing_tv_back_button")
    ) {
        Icon(
            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
            contentDescription = stringResource(R.string.cd_back),
            tint = TextWhite
        )
    }
}

@Composable
private fun CommercialBreakBumperScreen(
    snapshot: ZingTvBroadcastSnapshot.CommercialBreak,
    modifier: Modifier = Modifier
) {
    val countdownText = ZingTvScheduler.formatBreakCountdown(snapshot.remainingBreakMs)
    val elapsedFraction = (
        1f - (snapshot.remainingBreakMs.toFloat() / ZingTvScheduler.COMMERCIAL_BREAK_DURATION_MS.toFloat())
        ).coerceIn(0f, 1f)

    Box(
        modifier = modifier
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF070917),
                        Color(0xFF15143B),
                        Color(0xFF21124A),
                        Color(0xFF090B1A)
                    )
                )
            )
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp, vertical = 20.dp)
            .testTag("zing_tv_commercial_break_screen")
    ) {
        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .clip(RoundedCornerShape(999.dp))
                .background(Color(0x88161C38))
                .border(1.dp, CyanAccent.copy(alpha = 0.45f), RoundedCornerShape(999.dp))
                .padding(horizontal = 14.dp, vertical = 6.dp)
                .testTag("zing_tv_break_badge"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.LiveTv,
                contentDescription = null,
                tint = CyanAccent,
                modifier = Modifier.size(15.dp)
            )
            Text(
                text = stringResource(R.string.zing_tv_break_headline),
                color = CyanAccent,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 1.1.sp
            )
            if (snapshot.totalBreaksInProgram > 1) {
                Text(
                    text = "• ${snapshot.breakNumber}/${snapshot.totalBreaksInProgram}",
                    color = TextSlate,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .widthIn(max = 420.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Image(
                painter = painterResource(id = R.drawable.zing_tv_logo),
                contentDescription = stringResource(R.string.zing_tv_title),
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxWidth(0.66f)
                    .widthIn(max = 320.dp)
                    .wrapContentHeight()
                    .testTag("zing_tv_break_logo")
            )

            Text(
                text = stringResource(R.string.zing_tv_break_subtext),
                color = TextWhite.copy(alpha = 0.9f),
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center
            )

            Text(
                text = snapshot.program.title,
                color = TextSlate,
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .widthIn(max = 360.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(Color(0xA60E1228))
                .border(1.dp, VioletBright.copy(alpha = 0.4f), RoundedCornerShape(16.dp))
                .padding(horizontal = 18.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "BACK IN",
                    color = TextSlate,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp
                )
                Text(
                    text = countdownText,
                    color = GoldHdLight,
                    fontFamily = OutfitFontFamily,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Black,
                    modifier = Modifier.testTag("zing_tv_break_countdown")
                )
            }

            LinearProgressIndicator(
                progress = { elapsedFraction },
                color = CyanAccent,
                trackColor = Color(0xFF1D2345),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(999.dp))
            )
        }
    }
}

@Composable
private fun NoTvShowsBroadcastScreen(
    moviesAvailableCount: Int,
    onBack: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(listOf(ObsidianBase, Color(0xFF15143B), ObsidianBase))
            )
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(24.dp)
            .testTag("zing_tv_empty_screen"),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier.widthIn(max = 380.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Image(
                painter = painterResource(id = R.drawable.zing_tv_logo),
                contentDescription = stringResource(R.string.zing_tv_title),
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .width(200.dp)
                    .wrapContentHeight()
            )
            Text(
                text = stringResource(R.string.zing_tv_no_shows),
                color = TextWhite,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            Text(
                text = if (moviesAvailableCount > 0) {
                    "Zing TV plays TV shows all day and automatically airs your movies daily at 8:00 PM."
                } else {
                    "Add TV shows or episodes (15–59 min or in a TV Shows folder) to broadcast 24/7, plus movies for the daily 8:00 PM slot."
                },
                color = TextSlate,
                fontSize = 13.sp,
                textAlign = TextAlign.Center,
                lineHeight = 19.sp
            )
            Spacer(modifier = Modifier.height(4.dp))
            Button(
                onClick = onBack,
                colors = ButtonDefaults.buttonColors(containerColor = IndigoCore),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("zing_tv_empty_back_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.Movie,
                    contentDescription = null,
                    tint = TextWhite,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Back to Home", color = TextWhite, fontWeight = FontWeight.Bold)
            }
        }
    }
}
