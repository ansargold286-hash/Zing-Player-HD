package com.example.ui.screens

import android.app.Activity
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.compose.ContentFrame
import androidx.media3.ui.compose.SURFACE_TYPE_TEXTURE_VIEW
import com.example.R
import com.example.model.VideoItem
import com.example.model.formatDurationClock
import com.example.ui.PlaybackProgress
import com.example.ui.ZingUiState
import com.example.ui.components.ChannelOtherLogoBlurOverlay
import com.example.ui.components.ImmersivePlaybackEffect
import com.example.ui.components.KeepScreenAwakeEffect
import com.example.ui.components.ToastPill
import com.example.ui.components.VideoThumbnailView
import com.example.ui.theme.CardDark
import com.example.ui.theme.CardSlate
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.GoldHdLight
import com.example.ui.theme.IndigoCore
import com.example.ui.theme.IndigoDeep
import com.example.ui.theme.ObsidianBase
import com.example.ui.theme.SubtleStroke
import com.example.ui.theme.TextSlate
import com.example.ui.theme.TextWhite
import com.example.ui.theme.VioletBright
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlin.math.roundToInt

@OptIn(UnstableApi::class)
@Composable
fun ShortsPlayerScreen(
    player: Player,
    uiState: ZingUiState,
    playbackProgressFlow: StateFlow<PlaybackProgress>,
    onBack: () -> Unit,
    onAppBackgrounded: (Boolean) -> Unit,
    onAppForegrounded: () -> Unit,
    onSelectShortPage: (Int) -> Unit,
    onTogglePlayPause: () -> Unit,
    onSeekStart: () -> Unit,
    onSeekPreview: (Long) -> Unit,
    onSeekFinish: () -> Unit,
    onToggleAutoScroll: () -> Unit,
    onToggleAudio: () -> Unit,
    onRequestDeleteShort: () -> Unit,
    onConfirmDeleteShort: () -> Unit,
    onCancelDeleteShort: () -> Unit,
    onSystemDeleteResult: (Boolean) -> Unit = {},
    onCycleSpeed: () -> Unit,
    onToggleVolumeBoost: () -> Unit = {},
    onSetVolume: (Int) -> Unit = {},
    onShowToast: (String) -> Unit
) {
    KeepScreenAwakeEffect(
        keepAwake = uiState.isPlaying ||
            (uiState.isPlayWhenReady && !uiState.isPreviewFallbackMode && uiState.playbackErrorMessage == null)
    )
    ImmersivePlaybackEffect(enabled = true)

    val context = LocalContext.current
    val shortVideos = uiState.shortVideos
    var showShortsSettings by remember { mutableStateOf(false) }
    var tapFeedbackVisible by remember { mutableStateOf(false) }

    val deleteSenderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        onSystemDeleteResult(result.resultCode == Activity.RESULT_OK)
    }

    LaunchedEffect(uiState.pendingSystemDeleteRequest?.requestId) {
        val pending = uiState.pendingSystemDeleteRequest ?: return@LaunchedEffect
        if (pending.fromShorts) {
            runCatching {
                deleteSenderLauncher.launch(
                    IntentSenderRequest.Builder(pending.intentSender).build()
                )
            }.onFailure {
                onSystemDeleteResult(false)
            }
        }
    }

    val handleExit: () -> Unit = {
        when {
            uiState.shortsDeleteConfirmVideo != null -> onCancelDeleteShort()
            showShortsSettings -> showShortsSettings = false
            else -> onBack()
        }
    }

    BackHandler(onBack = handleExit)

    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        onAppBackgrounded(false)
    }

    LifecycleEventEffect(Lifecycle.Event.ON_START) {
        onAppForegrounded()
    }

    LaunchedEffect(tapFeedbackVisible) {
        if (tapFeedbackVisible) {
            delay(750L)
            tapFeedbackVisible = false
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .testTag("shorts_player_root")
    ) {
        if (shortVideos.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "No Short Videos found on device",
                    color = TextWhite,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Short videos under 1 minute automatically appear here.",
                    color = TextSlate,
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(16.dp))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(CyanAccent)
                        .clickable(onClick = onBack)
                        .padding(horizontal = 20.dp, vertical = 10.dp)
                ) {
                    Text("Go Back", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
            }
        } else {
            val pagerState = rememberPagerState(
                initialPage = uiState.shortsCurrentIndex.coerceIn(0, shortVideos.lastIndex),
                pageCount = { shortVideos.size }
            )

            LaunchedEffect(pagerState.settledPage, shortVideos.size) {
                if (pagerState.settledPage in shortVideos.indices) {
                    onSelectShortPage(pagerState.settledPage)
                }
            }

            LaunchedEffect(uiState.shortsScrollTrigger) {
                if (uiState.shortsScrollTrigger > 0 && uiState.shortsTargetPage in shortVideos.indices) {
                    if (pagerState.currentPage != uiState.shortsTargetPage) {
                        pagerState.animateScrollToPage(uiState.shortsTargetPage)
                    }
                }
            }

            VerticalPager(
                state = pagerState,
                beyondViewportPageCount = 1,
                key = { idx -> shortVideos[idx].id },
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("shorts_vertical_pager")
            ) { pageIndex ->
                val item = shortVideos[pageIndex]
                val isSettledCurrent = pageIndex == pagerState.settledPage && uiState.isShortsActive
                val tapInteraction = remember { MutableInteractionSource() }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black)
                        .clickable(
                            interactionSource = tapInteraction,
                            indication = null
                        ) {
                            onTogglePlayPause()
                            tapFeedbackVisible = true
                        },
                    contentAlignment = Alignment.Center
                ) {
                    if (isSettledCurrent && !uiState.isPreviewFallbackMode) {
                        ContentFrame(
                            player = player,
                            modifier = Modifier.fillMaxSize(),
                            surfaceType = SURFACE_TYPE_TEXTURE_VIEW,
                            contentScale = ContentScale.Fit
                        )
                    } else {
                        VideoThumbnailView(
                            thumbnail = item.thumbnail,
                            contentDescription = item.title,
                            modifier = Modifier.fillMaxSize()
                        )
                    }

                    if (isSettledCurrent && uiState.isBuffering && !uiState.isPreviewFallbackMode) {
                        CircularProgressIndicator(
                            color = CyanAccent,
                            modifier = Modifier.size(36.dp)
                        )
                    }

                    // Center Play/Pause Overlay
                    AnimatedVisibility(
                        visible = isSettledCurrent && (!uiState.isPlaying || tapFeedbackVisible),
                        enter = fadeIn(),
                        exit = fadeOut()
                    ) {
                        Box(
                            modifier = Modifier
                                .size(68.dp)
                                .clip(CircleShape)
                                .background(Color(0x8A000000))
                                .clickable {
                                    onTogglePlayPause()
                                    tapFeedbackVisible = true
                                }
                                .testTag("shorts_play_pause_overlay"),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (uiState.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                contentDescription = stringResource(R.string.cd_play_pause),
                                tint = TextWhite,
                                modifier = Modifier.size(36.dp)
                            )
                        }
                    }

                    // Right-side Action Stack: Auto Scroll | Audio | Delete | Share | Speed
                    if (isSettledCurrent) {
                        Column(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .navigationBarsPadding()
                                .padding(end = 10.dp, bottom = 112.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ShortsRightActionButton(
                                icon = Icons.Filled.SwapVert,
                                label = "Auto Scroll",
                                active = uiState.shortsAutoScroll,
                                activeColor = CyanAccent,
                                testTag = "shorts_btn_auto_scroll",
                                onClick = onToggleAutoScroll
                            )
                            ShortsRightActionButton(
                                icon = if (uiState.shortsAudioMuted) {
                                    Icons.AutoMirrored.Filled.VolumeOff
                                } else {
                                    Icons.AutoMirrored.Filled.VolumeUp
                                },
                                label = "Audio",
                                active = !uiState.shortsAudioMuted,
                                activeColor = TextWhite,
                                testTag = "shorts_btn_audio",
                                onClick = onToggleAudio
                            )
                            ShortsRightActionButton(
                                icon = Icons.Filled.Delete,
                                label = "Delete",
                                active = false,
                                activeColor = Color(0xFFFCA5A5),
                                testTag = "shorts_btn_delete",
                                onClick = onRequestDeleteShort
                            )
                            ShortsRightActionButton(
                                icon = Icons.Filled.Share,
                                label = "Share",
                                active = false,
                                activeColor = TextWhite,
                                testTag = "shorts_btn_share",
                                onClick = {
                                    val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "video/*"
                                        putExtra(Intent.EXTRA_STREAM, Uri.parse(item.mediaUrl))
                                        putExtra(Intent.EXTRA_TEXT, item.title)
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                    val chooser = Intent.createChooser(sendIntent, "Share Short Video").apply {
                                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    }
                                    runCatching { context.startActivity(chooser) }
                                        .onFailure { onShowToast("Unable to open Share sheet") }
                                }
                            )
                            ShortsRightActionButton(
                                icon = Icons.Filled.Speed,
                                label = "${uiState.playbackSpeed}x",
                                active = uiState.playbackSpeed != 1.0f,
                                activeColor = CyanAccent,
                                testTag = "shorts_btn_speed",
                                onClick = onCycleSpeed
                            )
                        }
                    }

                    // Bottom Title & Progress Scrubber Overlay
                    if (isSettledCurrent) {
                        ShortsBottomProgressOverlay(
                            title = item.title,
                            playbackProgressFlow = playbackProgressFlow,
                            onSeekStart = onSeekStart,
                            onSeekPreview = onSeekPreview,
                            onSeekFinish = onSeekFinish,
                            modifier = Modifier.align(Alignment.BottomCenter)
                        )
                    }
                }
            }
        }

        // Top Bar: Back Arrow + "Short Video" Title + Settings Icon
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color(0xA6000000), Color.Transparent)
                    )
                )
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("shorts_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.cd_back),
                        tint = TextWhite
                    )
                }
                Text(
                    text = stringResource(R.string.title_short_video),
                    color = TextWhite,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.testTag("shorts_title")
                )
            }

            IconButton(
                onClick = { showShortsSettings = true },
                modifier = Modifier.testTag("shorts_settings_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.Settings,
                    contentDescription = "Short Video Settings",
                    tint = TextWhite
                )
            }
        }

        // Auto-blur external corner watermarks on Shorts playback cleanly without dark spots,
        // layered strictly below Zing Short's own watermark logo.
        if (shortVideos.isNotEmpty() && uiState.playbackErrorMessage == null) {
            ChannelOtherLogoBlurOverlay(
                tagPrefix = "zing_short",
                compact = false,
                modifier = Modifier
                    .fillMaxSize()
                    .zIndex(0.5f)
            )
        }

        // Custom Zing Short channel watermark logo — shown ONLY inside Shorts view while watching shorts
        if (shortVideos.isNotEmpty()) {
            Image(
                painter = painterResource(id = R.drawable.zing_short_logo),
                contentDescription = stringResource(R.string.zing_short_watermark_desc),
                contentScale = ContentScale.Fit,
                alpha = 0.92f,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .zIndex(1f)
                    .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Top + WindowInsetsSides.Start))
                    .padding(start = 14.dp, top = 58.dp)
                    .width(98.dp)
                    .wrapContentHeight()
                    .testTag("zing_short_watermark_logo")
            )
        }

        // Delete Short Confirmation Popup ("Cancel" / "OK")
        val deleteCandidate = uiState.shortsDeleteConfirmVideo
        if (deleteCandidate != null) {
            ShortsDeleteConfirmDialog(
                video = deleteCandidate,
                onConfirmDelete = onConfirmDeleteShort,
                onCancel = onCancelDeleteShort
            )
        }

        // Shorts Quick Settings Modal
        AnimatedVisibility(
            visible = showShortsSettings,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            ShortsSettingsSheet(
                uiState = uiState,
                onDismiss = { showShortsSettings = false },
                onToggleAutoScroll = onToggleAutoScroll,
                onToggleAudio = onToggleAudio,
                onCycleSpeed = onCycleSpeed,
                onToggleVolumeBoost = onToggleVolumeBoost,
                onSetVolume = onSetVolume
            )
        }

        ToastPill(
            message = uiState.toastMessage,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 56.dp)
        )
    }
}

@Composable
private fun ShortsDeleteConfirmDialog(
    video: VideoItem,
    onConfirmDelete: () -> Unit,
    onCancel: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .testTag("shorts_delete_confirm_dialog"),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(Color(0xA6000000))
                .clickable(onClick = onCancel)
        )
        Column(
            modifier = Modifier
                .padding(24.dp)
                .widthIn(max = 360.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(Color(0xFF12152B))
                .border(1.dp, Color(0x66FCA5A5), RoundedCornerShape(18.dp))
                .pointerInput(Unit) { detectTapGestures { } }
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Delete,
                    contentDescription = null,
                    tint = Color(0xFFFCA5A5),
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = stringResource(R.string.delete_short_title),
                    color = TextWhite,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Text(
                text = "Move \"${video.title}\" to Trash / Recovery? It stays recoverable until cleared from Trash.",
                color = TextSlate,
                fontSize = 13.sp,
                lineHeight = 18.sp
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(10.dp))
                        .background(CardDark)
                        .border(1.dp, SubtleStroke, RoundedCornerShape(10.dp))
                        .clickable(onClick = onCancel)
                        .padding(horizontal = 16.dp, vertical = 9.dp)
                        .testTag("shorts_delete_cancel_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = stringResource(R.string.cancel),
                        color = TextSlate,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(10.dp))
                        .background(Brush.horizontalGradient(listOf(IndigoDeep, IndigoCore)))
                        .clickable(onClick = onConfirmDelete)
                        .padding(horizontal = 20.dp, vertical = 9.dp)
                        .testTag("shorts_delete_ok_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = stringResource(R.string.ok),
                        color = TextWhite,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun ShortsRightActionButton(
    icon: ImageVector,
    label: String,
    active: Boolean,
    activeColor: Color,
    testTag: String,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 1.dp)
            .testTag(testTag),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(if (active) activeColor.copy(alpha = 0.24f) else Color(0x88000000))
                .border(
                    width = 1.dp,
                    color = if (active) activeColor else Color(0x33FFFFFF),
                    shape = CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (active) activeColor else TextWhite,
                modifier = Modifier.size(22.dp)
            )
        }
        Text(
            text = label,
            color = if (active) activeColor else TextWhite,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

@Composable
private fun ShortsBottomProgressOverlay(
    title: String,
    playbackProgressFlow: StateFlow<PlaybackProgress>,
    onSeekStart: () -> Unit,
    onSeekPreview: (Long) -> Unit,
    onSeekFinish: () -> Unit,
    modifier: Modifier = Modifier
) {
    val progress by playbackProgressFlow.collectAsStateWithLifecycle()
    val durSec = progress.durationSec.coerceAtLeast(1L)
    val posSec = progress.currentPositionSec.coerceIn(0L, durSec)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color.Transparent, Color(0xBA000000))
                )
            )
            .navigationBarsPadding()
            .padding(start = 14.dp, end = 14.dp, top = 18.dp, bottom = 10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = title,
            color = TextWhite,
            fontSize = 14.5.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .fillMaxWidth()
                .padding(end = 76.dp)
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Slider(
                value = posSec.toFloat(),
                onValueChange = { next ->
                    onSeekStart()
                    onSeekPreview(next.toLong())
                },
                onValueChangeFinished = onSeekFinish,
                valueRange = 0f..durSec.toFloat(),
                colors = SliderDefaults.colors(
                    thumbColor = CyanAccent,
                    activeTrackColor = CyanAccent,
                    inactiveTrackColor = Color(0x55FFFFFF)
                ),
                modifier = Modifier
                    .weight(1f)
                    .height(26.dp)
                    .testTag("shorts_progress_bar")
            )

            Text(
                text = "${formatDurationClock(posSec)} / ${formatDurationClock(durSec)}",
                color = TextWhite,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
private fun ShortsSettingsSheet(
    uiState: ZingUiState,
    onDismiss: () -> Unit,
    onToggleAutoScroll: () -> Unit,
    onToggleAudio: () -> Unit,
    onCycleSpeed: () -> Unit,
    onToggleVolumeBoost: () -> Unit,
    onSetVolume: (Int) -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .testTag("shorts_settings_overlay"),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(Color(0x99000000))
                .clickable(onClick = onDismiss)
        )
        Column(
            modifier = Modifier
                .padding(20.dp)
                .widthIn(max = 380.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(ObsidianBase)
                .border(1.dp, SubtleStroke, RoundedCornerShape(18.dp))
                .pointerInput(Unit) { detectTapGestures { } }
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Short Video Settings",
                    color = TextWhite,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .size(32.dp)
                        .testTag("shorts_settings_close_button")
                ) {
                    Icon(Icons.Filled.Close, contentDescription = "Close", tint = TextSlate)
                }
            }

            ShortsSettingToggleRow(
                title = "Auto Scroll",
                subtitle = "Scroll down to next video when finished",
                checked = uiState.shortsAutoScroll,
                onClick = onToggleAutoScroll
            )
            ShortsSettingToggleRow(
                title = "Audio On",
                subtitle = "Play sound for short videos",
                checked = !uiState.shortsAudioMuted,
                onClick = onToggleAudio
            )
            ShortsSettingToggleRow(
                title = "200% Volume Boost",
                subtitle = "Extra audio gain (${uiState.volumePercent}%)",
                checked = uiState.volumePercent > 100,
                testTag = "shorts_volume_boost_toggle",
                onClick = onToggleVolumeBoost
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(CardSlate)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Volume & Boost", color = TextWhite, fontWeight = FontWeight.SemiBold, fontSize = 13.5.sp)
                    Text(
                        text = if (uiState.volumePercent > 100) "${uiState.volumePercent}% BOOST" else "${uiState.volumePercent}%",
                        color = if (uiState.volumePercent > 100) GoldHdLight else CyanAccent,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.5.sp
                    )
                }
                Slider(
                    value = uiState.volumePercent.toFloat().coerceIn(0f, 200f),
                    onValueChange = { onSetVolume(it.roundToInt()) },
                    valueRange = 0f..200f,
                    colors = SliderDefaults.colors(
                        thumbColor = if (uiState.volumePercent > 100) GoldHdLight else CyanAccent,
                        activeTrackColor = if (uiState.volumePercent > 100) GoldHdLight else CyanAccent,
                        inactiveTrackColor = Color(0x55FFFFFF)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(26.dp)
                        .testTag("shorts_volume_slider")
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(CardSlate)
                    .clickable(onClick = onCycleSpeed)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Playback Speed", color = TextWhite, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                Text("${uiState.playbackSpeed}x", color = CyanAccent, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            }
        }
    }
}

@Composable
private fun ShortsSettingToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    testTag: String? = null,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
            .clip(RoundedCornerShape(12.dp))
            .background(CardSlate)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = TextWhite, fontWeight = FontWeight.SemiBold, fontSize = 13.5.sp)
            Text(subtitle, color = TextSlate, fontSize = 11.5.sp)
        }
        Switch(
            checked = checked,
            onCheckedChange = { onClick() },
            colors = SwitchDefaults.colors(
                checkedThumbColor = TextWhite,
                checkedTrackColor = VioletBright,
                uncheckedThumbColor = TextSlate,
                uncheckedTrackColor = CardDark
            )
        )
    }
}
