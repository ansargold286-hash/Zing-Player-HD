package com.example.ui.screens

import android.app.Activity
import android.app.PictureInPictureParams
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.os.Build
import android.util.Rational
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.compose.ContentFrame
import androidx.media3.ui.compose.SURFACE_TYPE_TEXTURE_VIEW
import com.example.R
import com.example.model.AspectMode
import com.example.model.formatDurationClock
import com.example.ui.ZingUiState
import com.example.ui.components.ToastPill
import com.example.ui.theme.CardElevated
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.GoldHdLight
import com.example.ui.theme.TextSlate
import com.example.ui.theme.TextWhite
import kotlinx.coroutines.delay

private val SkyBlueThumb = Color(0xFF54B6F9)
private val PeriwinkleActive = Color(0xFF8199FF)
private val CircleOverlayBg = Color(0x8A000000)

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@OptIn(UnstableApi::class)
@Composable
fun PlayerScreen(
    player: Player,
    uiState: ZingUiState,
    onBack: () -> Unit,
    onPauseForBackground: () -> Unit,
    onToggleControlsVisibility: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onStepVideo: (Int) -> Unit,
    onSeekStart: () -> Unit,
    onSeekPreview: (Long) -> Unit,
    onSeekFinish: () -> Unit,
    onToggleLock: () -> Unit,
    onCycleBrightness: () -> Unit,
    onToggleSubtitles: () -> Unit,
    onCycleSpeed: () -> Unit,
    onCaptureFrame: () -> Unit,
    onToggleHeadphoneMode: () -> Unit,
    onToggleAudioOnlyMode: () -> Unit,
    onCycleRepeatMode: () -> Unit,
    onToggleQuickRowExpanded: () -> Unit,
    onCycleAspectMode: () -> Unit,
    onVolumeChange: (Int) -> Unit,
    onToggleFavorite: () -> Unit,
    onRetryStream: () -> Unit,
    onShowToast: (String) -> Unit
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val configuration = LocalConfiguration.current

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
        onPauseForBackground()
    }

    val isPortraitVideo = when (uiState.aspectMode) {
        AspectMode.PORTRAIT_9_16 -> true
        AspectMode.LANDSCAPE_16_9 -> false
        AspectMode.FILL -> false
        AspectMode.AUTO -> uiState.detectedPortrait ?: uiState.currentVideo.aspectHintPortrait
    }

    val animatedRotation by animateFloatAsState(
        targetValue = uiState.rotationDegrees.toFloat(),
        animationSpec = spring(),
        label = "videoRotation"
    )
    val scaleFactor = if (uiState.rotationDegrees == 90 || uiState.rotationDegrees == 270) 0.72f else 1f
    val animatedScale by animateFloatAsState(
        targetValue = scaleFactor,
        animationSpec = spring(),
        label = "videoScale"
    )

    val brightnessDimAlpha = ((100 - uiState.brightnessPercent) / 100f) * 0.75f
    val isFavorite = uiState.preferences.favoriteIds.contains(uiState.currentVideo.id)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        // Full-bleed video stage (zero washed-out overlay)
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(uiState.controlsLocked) {
                    detectTapGestures(
                        onTap = { onToggleControlsVisibility() },
                        onDoubleTap = {
                            if (!uiState.controlsLocked) {
                                onTogglePlayPause()
                            }
                        }
                    )
                },
            contentAlignment = Alignment.Center
        ) {
            val stageModifier = when {
                uiState.aspectMode == AspectMode.FILL -> Modifier.fillMaxSize()
                isPortraitVideo -> {
                    val targetW = maxHeight * (9f / 16f)
                    if (targetW <= maxWidth) {
                        Modifier
                            .fillMaxHeight()
                            .aspectRatio(9f / 16f)
                    } else {
                        Modifier
                            .fillMaxWidth()
                            .aspectRatio(9f / 16f)
                    }
                }
                else -> {
                    val targetH = maxWidth * (9f / 16f)
                    if (targetH <= maxHeight) {
                        Modifier
                            .fillMaxWidth()
                            .aspectRatio(16f / 9f)
                    } else {
                        Modifier
                            .fillMaxHeight()
                            .aspectRatio(16f / 9f)
                    }
                }
            }

            Box(
                modifier = stageModifier
                    .graphicsLayer {
                        rotationZ = animatedRotation
                        scaleX = animatedScale
                        scaleY = animatedScale
                    },
                contentAlignment = Alignment.Center
            ) {
                if (uiState.isPreviewFallbackMode) {
                    OfflinePreviewCanvas(
                        isPlaying = uiState.isPlaying,
                        speed = uiState.playbackSpeed,
                        videoId = uiState.currentVideo.id,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    ContentFrame(
                        player = player,
                        modifier = Modifier.fillMaxSize(),
                        surfaceType = SURFACE_TYPE_TEXTURE_VIEW,
                        contentScale = if (uiState.aspectMode == AspectMode.FILL) {
                            ContentScale.Crop
                        } else {
                            ContentScale.Fit
                        }
                    )
                }
            }

            if (brightnessDimAlpha > 0.01f) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = brightnessDimAlpha))
                )
            }

            if (uiState.isBuffering) {
                CircularProgressIndicator(
                    color = SkyBlueThumb,
                    modifier = Modifier.size(38.dp)
                )
            }
        }

        // Subtle offline retry pill only when stream failed
        if (uiState.isPreviewFallbackMode && uiState.showPlayerControls && !uiState.controlsLocked) {
            Row(
                modifier = Modifier
                    .align(Alignment.Center)
                    .clip(RoundedCornerShape(999.dp))
                    .background(Color(0xB8000000))
                    .clickable(onClick = onRetryStream)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Refresh,
                    contentDescription = "Retry stream",
                    tint = SkyBlueThumb,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = "Offline Preview • Tap to Retry",
                    color = TextWhite,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        // Subtitle Banner positioned cleanly above bottom controls
        AnimatedVisibility(
            visible = uiState.subtitlesEnabled,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(
                    start = 20.dp,
                    end = 20.dp,
                    bottom = if (uiState.showPlayerControls && !uiState.controlsLocked) 104.dp else 28.dp
                )
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color(0xCC000000))
                    .padding(horizontal = 12.dp, vertical = 5.dp)
            ) {
                Text(
                    text = uiState.liveCueText ?: uiState.currentVideo.fallbackCaption,
                    color = GoldHdLight,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center
                )
            }
        }

        // Top Overlay: Top Bar + Circular Quick-Action Row (matching reference screenshot)
        AnimatedVisibility(
            visible = uiState.showPlayerControls && !uiState.controlsLocked,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color(0x9E000000), Color(0x47000000), Color.Transparent)
                        )
                    )
                    .statusBarsPadding()
                    .padding(bottom = 16.dp)
            ) {
                ReferenceTopBar(
                    title = uiState.currentVideo.title,
                    isAudioOnly = uiState.isAudioOnlyMode,
                    subtitlesEnabled = uiState.subtitlesEnabled,
                    hwEnabled = uiState.preferences.hardwareDecoderEnabled,
                    isFavorite = isFavorite,
                    aspectMode = uiState.aspectMode,
                    onBack = handleBack,
                    onToggleAudio = onToggleAudioOnlyMode,
                    onToggleSubtitles = onToggleSubtitles,
                    onHwClick = {
                        val status = if (uiState.preferences.hardwareDecoderEnabled) "Active" else "Software"
                        onShowToast("HW+ Decoder $status")
                    },
                    onToggleFavorite = onToggleFavorite,
                    onCycleAspect = onCycleAspectMode,
                    onCycleBrightness = onCycleBrightness
                )

                Spacer(modifier = Modifier.height(4.dp))

                // Circular Quick-Action Row: 1X | Screenshot | Headphone | Screen Rotate | Repeat | >
                ReferenceQuickActionRow(
                    playbackSpeed = uiState.playbackSpeed,
                    isHeadphoneMode = uiState.isHeadphoneMode,
                    repeatMode = uiState.repeatMode,
                    isExpanded = uiState.isQuickRowExpanded,
                    brightnessPercent = uiState.brightnessPercent,
                    onCycleSpeed = onCycleSpeed,
                    onCaptureFrame = onCaptureFrame,
                    onToggleHeadphone = onToggleHeadphoneMode,
                    onToggleOrientation = {
                        if (activity != null) {
                            val currentlyLandscape =
                                configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
                            activity.requestedOrientation = if (currentlyLandscape) {
                                ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                            } else {
                                ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                            }
                            onShowToast(if (currentlyLandscape) "Portrait Mode" else "Landscape Mode")
                        } else {
                            onShowToast("Rotated screen")
                        }
                    },
                    onCycleRepeat = onCycleRepeatMode,
                    onToggleExpand = onToggleQuickRowExpanded,
                    onCycleBrightness = onCycleBrightness,
                    onCycleVolume = {
                        val nextVol = when {
                            uiState.volumePercent >= 100 -> 50
                            uiState.volumePercent >= 50 -> 100
                            else -> 75
                        }
                        onVolumeChange(nextVol)
                        onShowToast("Volume: $nextVol%")
                    }
                )
            }
        }

        // Bottom Overlay: Scrubber + Lock / Prev / Play-Pause / Next / Aspect & PiP (matching reference screenshot)
        AnimatedVisibility(
            visible = uiState.showPlayerControls && !uiState.controlsLocked,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            ReferenceBottomControls(
                uiState = uiState,
                onSeekStart = onSeekStart,
                onSeekPreview = onSeekPreview,
                onSeekFinish = onSeekFinish,
                onToggleLock = onToggleLock,
                onStepVideo = onStepVideo,
                onTogglePlayPause = onTogglePlayPause,
                onCycleAspectMode = onCycleAspectMode,
                onEnterPip = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && activity != null) {
                        val params = PictureInPictureParams.Builder()
                            .setAspectRatio(if (isPortraitVideo) Rational(9, 16) else Rational(16, 9))
                            .build()
                        activity.enterPictureInPictureMode(params)
                    } else {
                        onCycleAspectMode()
                    }
                }
            )
        }

        // Minimal Lock-only button when controls are locked (zero clutter)
        AnimatedVisibility(
            visible = uiState.controlsLocked,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomStart)
                .navigationBarsPadding()
                .padding(16.dp)
        ) {
            IconButton(
                onClick = onToggleLock,
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(Color(0x99000000))
                    .testTag("unlock_pill_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.LockOpen,
                    contentDescription = "Unlock player controls",
                    tint = GoldHdLight,
                    modifier = Modifier.size(22.dp)
                )
            }
        }

        ToastPill(
            message = uiState.toastMessage,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 96.dp)
        )
    }
}

@Composable
private fun ReferenceTopBar(
    title: String,
    isAudioOnly: Boolean,
    subtitlesEnabled: Boolean,
    hwEnabled: Boolean,
    isFavorite: Boolean,
    aspectMode: AspectMode,
    onBack: () -> Unit,
    onToggleAudio: () -> Unit,
    onToggleSubtitles: () -> Unit,
    onHwClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    onCycleAspect: () -> Unit,
    onCycleBrightness: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 4.dp, end = 4.dp, top = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        // Left: Back arrow + Video Title
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("player_back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.cd_back),
                    tint = TextWhite
                )
            }
            Text(
                text = title,
                color = TextWhite,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        // Right: Music/Audio | Subtitle/CC | HW | Three-dot Menu
        Row(
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onToggleAudio,
                modifier = Modifier.testTag("player_music_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.MusicNote,
                    contentDescription = "Audio track mode",
                    tint = if (isAudioOnly) SkyBlueThumb else TextWhite,
                    modifier = Modifier.size(22.dp)
                )
            }

            IconButton(
                onClick = onToggleSubtitles,
                modifier = Modifier.testTag("player_cc_top_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.Subtitles,
                    contentDescription = "Toggle subtitles",
                    tint = if (subtitlesEnabled) SkyBlueThumb else TextWhite,
                    modifier = Modifier.size(22.dp)
                )
            }

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .clickable(onClick = onHwClick)
                    .padding(horizontal = 8.dp, vertical = 8.dp)
                    .testTag("player_hw_button"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(R.string.label_hw),
                    color = if (hwEnabled) TextWhite else TextSlate,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            Box {
                IconButton(
                    onClick = { menuExpanded = true },
                    modifier = Modifier.testTag("player_more_menu")
                ) {
                    Icon(
                        imageVector = Icons.Filled.MoreVert,
                        contentDescription = stringResource(R.string.cd_menu),
                        tint = TextWhite,
                        modifier = Modifier.size(22.dp)
                    )
                }

                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                    containerColor = CardElevated
                ) {
                    DropdownMenuItem(
                        text = { Text("Aspect: ${aspectMode.label}", color = TextWhite) },
                        leadingIcon = { Icon(Icons.Filled.AspectRatio, contentDescription = null, tint = CyanAccent) },
                        onClick = {
                            menuExpanded = false
                            onCycleAspect()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Brightness", color = TextWhite) },
                        leadingIcon = { Icon(Icons.Filled.WbSunny, contentDescription = null, tint = TextWhite) },
                        onClick = {
                            menuExpanded = false
                            onCycleBrightness()
                        }
                    )
                    DropdownMenuItem(
                        text = {
                            Text(
                                if (isFavorite) "Remove Favorite" else "Add to Favorites",
                                color = TextWhite
                            )
                        },
                        leadingIcon = {
                            Icon(
                                if (isFavorite) Icons.Filled.Star else Icons.Outlined.StarBorder,
                                contentDescription = null,
                                tint = GoldHdLight
                            )
                        },
                        onClick = {
                            menuExpanded = false
                            onToggleFavorite()
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun ReferenceQuickActionRow(
    playbackSpeed: Float,
    isHeadphoneMode: Boolean,
    repeatMode: Int,
    isExpanded: Boolean,
    brightnessPercent: Int,
    onCycleSpeed: () -> Unit,
    onCaptureFrame: () -> Unit,
    onToggleHeadphone: () -> Unit,
    onToggleOrientation: () -> Unit,
    onCycleRepeat: () -> Unit,
    onToggleExpand: () -> Unit,
    onCycleBrightness: () -> Unit,
    onCycleVolume: () -> Unit
) {
    val speedLabel = if (playbackSpeed % 1f == 0f) {
        "${playbackSpeed.toInt()}X"
    } else {
        "${playbackSpeed}X"
    }
    val repeatActive = repeatMode != Player.REPEAT_MODE_OFF

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(11.dp)
    ) {
        // 1. "1X" Speed Circle
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(CircleOverlayBg)
                .clickable(onClick = onCycleSpeed)
                .testTag("quick_speed"),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = speedLabel,
                color = TextWhite,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )
        }

        // 2. Screenshot / Capture Circle
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(CircleOverlayBg)
                .clickable(onClick = onCaptureFrame)
                .testTag("quick_capture"),
            contentAlignment = Alignment.Center
        ) {
            CaptureCameraIcon(modifier = Modifier.size(19.dp))
        }

        // 3. Headphone Circle
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(if (isHeadphoneMode) PeriwinkleActive else CircleOverlayBg)
                .clickable(onClick = onToggleHeadphone)
                .testTag("quick_headphone"),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Filled.Headphones,
                contentDescription = "Headphone audio mode",
                tint = TextWhite,
                modifier = Modifier.size(19.dp)
            )
        }

        // 4. Screen Rotate Circle
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(CircleOverlayBg)
                .clickable(onClick = onToggleOrientation)
                .testTag("quick_rotate"),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Filled.ScreenRotation,
                contentDescription = stringResource(R.string.label_rotate),
                tint = TextWhite,
                modifier = Modifier.size(19.dp)
            )
        }

        // 5. Repeat / Loop Circle (highlighted periwinkle blue when active like screenshot)
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(if (repeatActive) PeriwinkleActive else CircleOverlayBg)
                .clickable(onClick = onCycleRepeat)
                .testTag("quick_repeat"),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (repeatMode == Player.REPEAT_MODE_ONE) {
                    Icons.Filled.RepeatOne
                } else {
                    Icons.Filled.Repeat
                },
                contentDescription = "Loop mode",
                tint = TextWhite,
                modifier = Modifier.size(20.dp)
            )
        }

        // Optional inline extra quick chips revealed only when ">" is tapped
        if (isExpanded) {
            Box(
                modifier = Modifier
                    .height(34.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(CircleOverlayBg)
                    .clickable(onClick = onCycleBrightness)
                    .padding(horizontal = 10.dp)
                    .testTag("quick_brightness"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "$brightnessPercent%",
                    color = TextWhite,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Box(
                modifier = Modifier
                    .height(34.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(CircleOverlayBg)
                    .clickable(onClick = onCycleVolume)
                    .padding(horizontal = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Vol",
                    color = TextWhite,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        // 6. Small ">" Expand / More Circle
        Box(
            modifier = Modifier
                .size(26.dp)
                .clip(CircleShape)
                .background(CircleOverlayBg)
                .clickable(onClick = onToggleExpand)
                .testTag("quick_expand"),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = "More quick controls",
                tint = TextWhite,
                modifier = Modifier
                    .size(18.dp)
                    .graphicsLayer { rotationZ = if (isExpanded) 180f else 0f }
            )
        }
    }
}

@Composable
private fun CaptureCameraIcon(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val stroke = Stroke(width = w * 0.11f, cap = StrokeCap.Round)
        val c = w * 0.24f

        // 4 viewfinder corner brackets matching screenshot's [o] icon
        drawLine(TextWhite, Offset(0f, c), Offset(0f, 0f), strokeWidth = stroke.width, cap = StrokeCap.Round)
        drawLine(TextWhite, Offset(0f, 0f), Offset(c, 0f), strokeWidth = stroke.width, cap = StrokeCap.Round)

        drawLine(TextWhite, Offset(w - c, 0f), Offset(w, 0f), strokeWidth = stroke.width, cap = StrokeCap.Round)
        drawLine(TextWhite, Offset(w, 0f), Offset(w, c), strokeWidth = stroke.width, cap = StrokeCap.Round)

        drawLine(TextWhite, Offset(0f, h - c), Offset(0f, h), strokeWidth = stroke.width, cap = StrokeCap.Round)
        drawLine(TextWhite, Offset(0f, h), Offset(c, h), strokeWidth = stroke.width, cap = StrokeCap.Round)

        drawLine(TextWhite, Offset(w - c, h), Offset(w, h), strokeWidth = stroke.width, cap = StrokeCap.Round)
        drawLine(TextWhite, Offset(w, h), Offset(w, h - c), strokeWidth = stroke.width, cap = StrokeCap.Round)

        // Small camera lens inside
        drawRoundRect(
            color = TextWhite,
            topLeft = Offset(w * 0.22f, h * 0.30f),
            size = Size(w * 0.56f, h * 0.42f),
            cornerRadius = CornerRadius(w * 0.1f, w * 0.1f),
            style = Stroke(width = w * 0.09f)
        )
        drawCircle(
            color = TextWhite,
            radius = w * 0.11f,
            center = Offset(w * 0.50f, h * 0.51f)
        )
    }
}

@Composable
private fun ReferenceBottomControls(
    uiState: ZingUiState,
    onSeekStart: () -> Unit,
    onSeekPreview: (Long) -> Unit,
    onSeekFinish: () -> Unit,
    onToggleLock: () -> Unit,
    onStepVideo: (Int) -> Unit,
    onTogglePlayPause: () -> Unit,
    onCycleAspectMode: () -> Unit,
    onEnterPip: () -> Unit
) {
    val maxDur = uiState.durationSec.coerceAtLeast(1L).toFloat()
    val curPos = uiState.currentPositionSec.coerceIn(0L, uiState.durationSec.coerceAtLeast(1L)).toFloat()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color.Transparent, Color(0x88000000), Color(0xCC000000))
                )
            )
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        // Timeline Row: Current Time | Progress Scrubber | Total Duration
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = formatDurationClock(uiState.currentPositionSec),
                color = TextWhite,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.width(44.dp)
            )

            Slider(
                value = curPos,
                onValueChange = { newVal ->
                    onSeekStart()
                    onSeekPreview(newVal.toLong())
                },
                onValueChangeFinished = onSeekFinish,
                valueRange = 0f..maxDur,
                colors = SliderDefaults.colors(
                    thumbColor = SkyBlueThumb,
                    activeTrackColor = SkyBlueThumb,
                    inactiveTrackColor = Color(0x6BFFFFFF)
                ),
                modifier = Modifier
                    .weight(1f)
                    .testTag("player_seek_slider")
            )

            Text(
                text = formatDurationClock(uiState.durationSec),
                color = TextWhite,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.End,
                modifier = Modifier.width(44.dp)
            )
        }

        Spacer(modifier = Modifier.height(2.dp))

        // Action Row: Lock (left) | Prev, Play/Pause, Next (center) | Aspect & PiP (right)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(
                onClick = onToggleLock,
                modifier = Modifier.testTag("player_lock_button")
            ) {
                Icon(
                    imageVector = Icons.Outlined.Lock,
                    contentDescription = stringResource(R.string.cd_lock),
                    tint = TextWhite,
                    modifier = Modifier.size(22.dp)
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(26.dp)
            ) {
                IconButton(
                    onClick = { onStepVideo(-1) },
                    modifier = Modifier.testTag("player_prev_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.SkipPrevious,
                        contentDescription = stringResource(R.string.cd_previous),
                        tint = TextWhite,
                        modifier = Modifier.size(30.dp)
                    )
                }

                IconButton(
                    onClick = onTogglePlayPause,
                    modifier = Modifier.testTag("player_bottom_play_button")
                ) {
                    Icon(
                        imageVector = if (uiState.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = stringResource(R.string.cd_play_pause),
                        tint = TextWhite,
                        modifier = Modifier.size(36.dp)
                    )
                }

                IconButton(
                    onClick = { onStepVideo(1) },
                    modifier = Modifier.testTag("player_next_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.SkipNext,
                        contentDescription = stringResource(R.string.cd_next),
                        tint = TextWhite,
                        modifier = Modifier.size(30.dp)
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onCycleAspectMode,
                    modifier = Modifier.testTag("player_aspect_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.AspectRatio,
                        contentDescription = stringResource(R.string.cd_aspect),
                        tint = TextWhite,
                        modifier = Modifier.size(21.dp)
                    )
                }
                IconButton(
                    onClick = onEnterPip,
                    modifier = Modifier.testTag("player_pip_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.PictureInPictureAlt,
                        contentDescription = "Picture-in-Picture",
                        tint = TextWhite,
                        modifier = Modifier.size(21.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun OfflinePreviewCanvas(
    isPlaying: Boolean,
    speed: Float,
    videoId: String,
    modifier: Modifier = Modifier
) {
    var phase by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(isPlaying, speed) {
        while (isPlaying) {
            delay(32L)
            phase += 0.045f * speed
        }
    }

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val horizon = h * 0.62f

        val skyColors = when (videoId) {
            "dubai" -> listOf(Color(0xFF1E1B4B), Color(0xFFF59E0B))
            "travel" -> listOf(Color(0xFFEA580C), Color(0xFFFEF08A))
            else -> listOf(Color(0xFF0284C7), Color(0xFFE0F2FE))
        }
        drawRect(
            brush = Brush.verticalGradient(skyColors),
            topLeft = Offset.Zero,
            size = Size(w, horizon)
        )

        val mountain1 = Path().apply {
            moveTo(0f, horizon)
            lineTo(w * 0.35f, h * 0.32f)
            lineTo(w * 0.72f, horizon)
            close()
        }
        val mountain2 = Path().apply {
            moveTo(w * 0.45f, horizon)
            lineTo(w * 0.78f, h * 0.26f)
            lineTo(w, horizon)
            close()
        }
        drawPath(mountain1, color = Color(0xFF334155))
        drawPath(mountain2, color = Color(0xFF1E293B))

        drawRect(
            brush = Brush.verticalGradient(listOf(Color(0xFF0369A1), Color(0xFF041E3A))),
            topLeft = Offset(0f, horizon),
            size = Size(w, h - horizon)
        )

        val rippleSpan = (w - 40f).coerceAtLeast(40f)
        for (i in 0 until 6) {
            val y = horizon + 16f + i * ((h - horizon - 20f) / 6f)
            val x = ((phase * 34f + i * 48f) % rippleSpan) + 20f
            drawLine(
                color = Color(0x5CE0F2FE),
                start = Offset(x - 18f, y),
                end = Offset(x + 18f, y),
                strokeWidth = 3f
            )
        }
    }
}
