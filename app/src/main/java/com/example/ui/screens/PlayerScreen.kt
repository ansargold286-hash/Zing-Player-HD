package com.example.ui.screens

import android.app.Activity
import android.app.PictureInPictureParams
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import android.util.Rational
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.ScreenLockRotation
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material.icons.filled.ZoomIn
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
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
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.compose.ContentFrame
import androidx.media3.ui.compose.SURFACE_TYPE_TEXTURE_VIEW
import com.example.R
import com.example.model.AspectMode
import com.example.model.formatDurationClock
import com.example.ui.PlaybackProgress
import com.example.ui.ZingUiState
import com.example.ui.components.KeepScreenAwakeEffect
import com.example.ui.components.ToastPill
import com.example.ui.theme.CardElevated
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.GoldHdLight
import com.example.ui.theme.TextSlate
import com.example.ui.theme.TextWhite
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

private val SkyBlueThumb = Color(0xFF54B6F9)
private val PeriwinkleActive = Color(0xFF8199FF)
private val CircleOverlayBg = Color(0x8A000000)

private enum class TouchGestureMode {
    UNDECIDED,
    BRIGHTNESS,
    VOLUME,
    PINCH_ZOOM,
    LONG_PRESS_SPEED,
    IGNORED_DRAG
}

private sealed interface GestureHudState {
    data class Brightness(val percent: Int) : GestureHudState
    data class Volume(val percent: Int) : GestureHudState
    data class Zoom(val percent: Int) : GestureHudState
    data class SeekSkip(val deltaSec: Long, val isRightSide: Boolean) : GestureHudState
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

private fun readCurrentWindowBrightness(activity: Activity?, context: Context): Float {
    val winVal = activity?.window?.attributes?.screenBrightness ?: -1f
    if (winVal >= 0f) return winVal.coerceIn(0.01f, 1.0f)
    val sys = runCatching {
        Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, 128)
    }.getOrDefault(128)
    return (sys / 255f).coerceIn(0.05f, 1.0f)
}

private fun applyWindowBrightness(activity: Activity?, fraction: Float) {
    val window = activity?.window ?: return
    val params = window.attributes
    params.screenBrightness = fraction.coerceIn(0.01f, 1.0f)
    window.attributes = params
}

private fun resetWindowBrightness(activity: Activity?) {
    val window = activity?.window ?: return
    val params = window.attributes
    params.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
    window.attributes = params
}

@OptIn(UnstableApi::class)
@Composable
fun PlayerScreen(
    player: Player,
    uiState: ZingUiState,
    playbackProgressFlow: StateFlow<PlaybackProgress>,
    onBack: () -> Unit,
    onAppBackgrounded: (Boolean) -> Unit,
    onAppForegrounded: () -> Unit,
    onToggleControlsVisibility: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onStepVideo: (Int) -> Unit,
    onSeekStart: () -> Unit,
    onSeekPreview: (Long) -> Unit,
    onSeekFinish: () -> Unit,
    onSeekBySeconds: (Long) -> Unit,
    onToggleLock: () -> Unit,
    onCycleBrightness: () -> Unit,
    onBrightnessPercentChanged: (Int) -> Unit,
    onToggleSubtitles: () -> Unit,
    onCycleSpeed: () -> Unit,
    onLongPressSpeedBoost: (Boolean) -> Unit,
    onCaptureFrame: () -> Unit,
    onToggleHeadphoneMode: () -> Unit,
    onToggleAudioOnlyMode: () -> Unit,
    onToggleBackgroundPlay: () -> Unit = {},
    onToggleRotationLock: () -> Boolean = { false },
    onCycleRepeatMode: () -> Unit,
    onToggleQuickRowExpanded: () -> Unit,
    onCycleAspectMode: () -> Unit,
    onVolumeChange: (Int) -> Unit,
    onReadSystemVolumeFraction: () -> Float,
    onSetSystemVolumeFraction: (Float) -> Unit,
    onToggleFavorite: () -> Unit,
    onRetryStream: () -> Unit,
    onShowToast: (String) -> Unit
) {
    val currentVideo = uiState.currentVideo
    if (currentVideo == null) {
        Box(modifier = Modifier.fillMaxSize().background(Color.Black))
        return
    }

    val isActivelyPlaying = uiState.isPlaying ||
        (uiState.isPlayWhenReady && !uiState.isPreviewFallbackMode && uiState.playbackErrorMessage == null)
    KeepScreenAwakeEffect(keepAwake = isActivelyPlaying && !uiState.isAudioOnlyMode)

    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val configuration = LocalConfiguration.current
    val viewConfiguration = LocalViewConfiguration.current
    val coroutineScope = rememberCoroutineScope()
    val isInPipMode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
        activity?.isInPictureInPictureMode == true
    } else {
        false
    }

    val handleBack = {
        resetWindowBrightness(activity)
        onLongPressSpeedBoost(false)
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        onBack()
    }

    BackHandler(onBack = handleBack)

    DisposableEffect(Unit) {
        onDispose {
            resetWindowBrightness(activity)
            onLongPressSpeedBoost(false)
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && activity != null) {
                runCatching {
                    activity.setPictureInPictureParams(
                        PictureInPictureParams.Builder().setAutoEnterEnabled(false).build()
                    )
                }
            }
        }
    }

    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        onLongPressSpeedBoost(false)
        val inPip = Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && activity?.isInPictureInPictureMode == true
        onAppBackgrounded(inPip)
    }

    LifecycleEventEffect(Lifecycle.Event.ON_START) {
        onAppForegrounded()
    }

    val stageAspectRatio: Float? = when (uiState.aspectMode) {
        AspectMode.PORTRAIT_9_16 -> 9f / 16f
        AspectMode.LANDSCAPE_16_9 -> 16f / 9f
        AspectMode.FILL -> null
        AspectMode.AUTO -> {
            val detected = uiState.detectedAspectRatio
            when {
                detected != null && detected < 0.75f -> 9f / 16f
                detected != null && detected >= 1.35f -> 16f / 9f
                detected != null -> detected
                uiState.detectedPortrait ?: currentVideo.aspectHintPortrait -> 9f / 16f
                else -> 16f / 9f
            }
        }
    }
    val isPortraitVideo = stageAspectRatio != null && stageAspectRatio < 1f

    LaunchedEffect(activity, isActivelyPlaying, uiState.isAudioOnlyMode, uiState.controlsLocked, isPortraitVideo) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && activity != null) {
            runCatching {
                val params = PictureInPictureParams.Builder()
                    .setAspectRatio(if (isPortraitVideo) Rational(9, 16) else Rational(16, 9))
                    .setAutoEnterEnabled(isActivelyPlaying && !uiState.isAudioOnlyMode && !uiState.controlsLocked)
                    .build()
                activity.setPictureInPictureParams(params)
            }
        }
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

    var videoZoom by remember(currentVideo.id) { mutableFloatStateOf(1f) }
    var videoPan by remember(currentVideo.id) { mutableStateOf(Offset.Zero) }
    var activeGestureHud by remember { mutableStateOf<GestureHudState?>(null) }
    var hudHideTrigger by remember { mutableIntStateOf(0) }
    var showVolumeBoostSheet by remember { mutableStateOf(false) }

    LaunchedEffect(hudHideTrigger) {
        if (hudHideTrigger > 0) {
            delay(900L)
            activeGestureHud = null
        }
    }

    val currentControlsLocked by rememberUpdatedState(uiState.controlsLocked)
    val currentOnToggleControls by rememberUpdatedState(onToggleControlsVisibility)
    val currentOnSeekBySeconds by rememberUpdatedState(onSeekBySeconds)
    val currentOnLongPressSpeedBoost by rememberUpdatedState(onLongPressSpeedBoost)
    val currentOnReadVolumeFraction by rememberUpdatedState(onReadSystemVolumeFraction)
    val currentOnSetVolumeFraction by rememberUpdatedState(onSetSystemVolumeFraction)
    val currentOnBrightnessPercentChanged by rememberUpdatedState(onBrightnessPercentChanged)

    val handleCycleBrightness: () -> Unit = {
        val opts = uiState.brightnessOptions
        val idx = opts.indexOf(uiState.brightnessPercent)
        val next = opts[(idx + 1) % opts.size]
        applyWindowBrightness(activity, (next / 100f).coerceIn(0.01f, 1.0f))
        onCycleBrightness()
        activeGestureHud = GestureHudState.Brightness(next)
        hudHideTrigger++
    }

    val isFavorite = uiState.preferences.favoriteIds.contains(currentVideo.id)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        // Full-bleed video stage with MX-style vertical swipe (brightness/volume), pinch-to-zoom, double-tap +/-10s, and 2X long-press
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .clipToBounds()
                .pointerInput(currentVideo.id) {
                    var lastTapTimeMs = 0L
                    var lastTapX = 0f
                    var singleTapJob: Job? = null

                    awaitEachGesture {
                        val firstDown = awaitFirstDown(requireUnconsumed = false)
                        val widthPx = size.width.toFloat().coerceAtLeast(1f)
                        val heightPx = size.height.toFloat().coerceAtLeast(1f)
                        val touchSlop = viewConfiguration.touchSlop
                        val downPos = firstDown.position
                        val isRightHalf = downPos.x >= widthPx / 2f

                        var mode = TouchGestureMode.UNDECIDED
                        var totalDrag = Offset.Zero
                        var currentBrightness = 0f
                        var currentVolume = 0f
                        var longPressActivated = false

                        val longPressJob = if (!currentControlsLocked) {
                            coroutineScope.launch {
                                delay(viewConfiguration.longPressTimeoutMillis)
                                if (mode == TouchGestureMode.UNDECIDED) {
                                    mode = TouchGestureMode.LONG_PRESS_SPEED
                                    longPressActivated = true
                                    currentOnLongPressSpeedBoost(true)
                                }
                            }
                        } else {
                            null
                        }

                        try {
                            while (true) {
                                val event = awaitPointerEvent()
                                val pressedCount = event.changes.count { it.pressed }
                                if (pressedCount == 0) break

                                if (pressedCount >= 2 && !currentControlsLocked) {
                                    if (mode != TouchGestureMode.PINCH_ZOOM) {
                                        longPressJob?.cancel()
                                        if (longPressActivated) {
                                            longPressActivated = false
                                            currentOnLongPressSpeedBoost(false)
                                        }
                                        mode = TouchGestureMode.PINCH_ZOOM
                                    }
                                    val zoomChange = event.calculateZoom()
                                    val panChange = event.calculatePan()
                                    if (zoomChange != 1f || panChange != Offset.Zero) {
                                        val newZoom = (videoZoom * zoomChange).coerceIn(0.4f, 5.0f)
                                        videoZoom = newZoom
                                        if (newZoom > 1.02f) {
                                            val maxPanX = (widthPx * (newZoom - 1f)) / 2f
                                            val maxPanY = (heightPx * (newZoom - 1f)) / 2f
                                            videoPan = Offset(
                                                x = (videoPan.x + panChange.x).coerceIn(-maxPanX, maxPanX),
                                                y = (videoPan.y + panChange.y).coerceIn(-maxPanY, maxPanY)
                                            )
                                        } else {
                                            videoPan = Offset.Zero
                                        }
                                        activeGestureHud = GestureHudState.Zoom((newZoom * 100f).roundToInt())
                                    }
                                    event.changes.forEach { if (it.positionChanged()) it.consume() }
                                    continue
                                }

                                if (mode == TouchGestureMode.PINCH_ZOOM) {
                                    event.changes.forEach { if (it.positionChanged()) it.consume() }
                                    continue
                                }

                                val change = event.changes.firstOrNull { it.id == firstDown.id }
                                    ?: event.changes.first()
                                val delta = change.positionChange()
                                totalDrag += delta

                                if (mode == TouchGestureMode.UNDECIDED && !currentControlsLocked) {
                                    if (totalDrag.getDistance() > touchSlop) {
                                        longPressJob?.cancel()
                                        if (abs(totalDrag.y) >= abs(totalDrag.x)) {
                                            if (isRightHalf) {
                                                mode = TouchGestureMode.VOLUME
                                                currentVolume = currentOnReadVolumeFraction()
                                            } else {
                                                mode = TouchGestureMode.BRIGHTNESS
                                                currentBrightness = readCurrentWindowBrightness(activity, context)
                                            }
                                        } else {
                                            mode = TouchGestureMode.IGNORED_DRAG
                                        }
                                    }
                                }

                                when (mode) {
                                    TouchGestureMode.BRIGHTNESS -> {
                                        val fractionDelta = -delta.y / (heightPx * 0.65f)
                                        currentBrightness = (currentBrightness + fractionDelta).coerceIn(0.01f, 1.0f)
                                        applyWindowBrightness(activity, currentBrightness)
                                        val pct = if (currentBrightness <= 0.015f) {
                                            0
                                        } else {
                                            (currentBrightness * 100f).roundToInt().coerceIn(0, 100)
                                        }
                                        currentOnBrightnessPercentChanged(pct)
                                        activeGestureHud = GestureHudState.Brightness(pct)
                                        if (change.positionChanged()) change.consume()
                                    }
                                    TouchGestureMode.VOLUME -> {
                                        val fractionDelta = -delta.y / (heightPx * 0.45f)
                                        currentVolume = (currentVolume + fractionDelta).coerceIn(0f, 2f)
                                        currentOnSetVolumeFraction(currentVolume)
                                        val pct = (currentVolume * 100f).roundToInt().coerceIn(0, 200)
                                        activeGestureHud = GestureHudState.Volume(pct)
                                        if (change.positionChanged()) change.consume()
                                    }
                                    TouchGestureMode.LONG_PRESS_SPEED -> {
                                        if (change.positionChanged()) change.consume()
                                    }
                                    else -> Unit
                                }
                            }
                        } finally {
                            longPressJob?.cancel()
                            if (longPressActivated) {
                                longPressActivated = false
                                currentOnLongPressSpeedBoost(false)
                            }
                            if (mode == TouchGestureMode.BRIGHTNESS ||
                                mode == TouchGestureMode.VOLUME ||
                                mode == TouchGestureMode.PINCH_ZOOM
                            ) {
                                hudHideTrigger++
                            }
                        }

                        if (mode == TouchGestureMode.UNDECIDED && totalDrag.getDistance() <= touchSlop) {
                            if (currentControlsLocked) {
                                currentOnToggleControls()
                            } else {
                                val now = SystemClock.uptimeMillis()
                                val doubleTapTimeout = viewConfiguration.doubleTapTimeoutMillis
                                val sameSide = isRightHalf == (lastTapX >= widthPx / 2f)
                                if (now - lastTapTimeMs <= doubleTapTimeout && sameSide) {
                                    singleTapJob?.cancel()
                                    lastTapTimeMs = 0L
                                    val skipSec = if (isRightHalf) 10L else -10L
                                    currentOnSeekBySeconds(skipSec)
                                    activeGestureHud = GestureHudState.SeekSkip(skipSec, isRightHalf)
                                    hudHideTrigger++
                                } else {
                                    lastTapTimeMs = now
                                    lastTapX = downPos.x
                                    singleTapJob?.cancel()
                                    singleTapJob = coroutineScope.launch {
                                        delay(doubleTapTimeout)
                                        currentOnToggleControls()
                                    }
                                }
                            }
                        }
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            val stageModifier = if (stageAspectRatio == null) {
                Modifier.fillMaxSize()
            } else {
                val targetW = maxHeight * stageAspectRatio
                if (targetW <= maxWidth) {
                    Modifier
                        .fillMaxHeight()
                        .aspectRatio(stageAspectRatio)
                } else {
                    Modifier
                        .fillMaxWidth()
                        .aspectRatio(stageAspectRatio)
                }
            }

            Box(
                modifier = stageModifier
                    .graphicsLayer {
                        rotationZ = animatedRotation
                        scaleX = animatedScale * videoZoom
                        scaleY = animatedScale * videoZoom
                        translationX = videoPan.x
                        translationY = videoPan.y
                    },
                contentAlignment = Alignment.Center
            ) {
                if (uiState.isPreviewFallbackMode) {
                    OfflinePreviewCanvas(
                        isPlaying = uiState.isPlaying,
                        speed = uiState.playbackSpeed,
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

            if (uiState.isBuffering) {
                CircularProgressIndicator(
                    color = SkyBlueThumb,
                    modifier = Modifier.size(38.dp)
                )
            }
        }

        // MX-style Gesture Indicators (Brightness, Volume, Pinch Zoom, +/-10s Double-Tap, and 2X Long-Press)
        GestureHudOverlay(
            hudState = activeGestureHud,
            isSpeedBoostActive = uiState.isSpeedBoostActive,
            modifier = Modifier.fillMaxSize()
        )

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
                    text = uiState.liveCueText ?: currentVideo.fallbackCaption,
                    color = GoldHdLight,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center
                )
            }
        }

        // Top Overlay: Top Bar + Circular Quick-Action Row (hidden cleanly in PiP pop-up mode)
        AnimatedVisibility(
            visible = uiState.showPlayerControls && !uiState.controlsLocked && !isInPipMode,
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
                    title = currentVideo.title,
                    isAudioOnly = uiState.isAudioOnlyMode,
                    isBackgroundPlayEnabled = uiState.isBackgroundPlayEnabled,
                    isRotationLocked = uiState.isRotationLocked,
                    subtitlesEnabled = uiState.subtitlesEnabled,
                    hwEnabled = uiState.preferences.hardwareDecoderEnabled,
                    isFavorite = isFavorite,
                    aspectMode = uiState.aspectMode,
                    volumePercent = uiState.volumePercent,
                    onBack = handleBack,
                    onToggleAudio = onToggleAudioOnlyMode,
                    onToggleBackgroundPlay = onToggleBackgroundPlay,
                    onToggleRotationLock = {
                        val lockedNow = onToggleRotationLock()
                        if (activity != null) {
                            activity.requestedOrientation = if (lockedNow) {
                                ActivityInfo.SCREEN_ORIENTATION_LOCKED
                            } else {
                                ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                            }
                        }
                    },
                    onToggleSubtitles = onToggleSubtitles,
                    onHwClick = {
                        val status = if (uiState.preferences.hardwareDecoderEnabled) "Active" else "Software"
                        onShowToast("HW+ Decoder $status")
                    },
                    onToggleFavorite = onToggleFavorite,
                    onCycleAspect = onCycleAspectMode,
                    onCycleBrightness = handleCycleBrightness,
                    onOpenVolumeBoost = { showVolumeBoostSheet = true }
                )

                Spacer(modifier = Modifier.height(4.dp))

                // Circular Quick-Action Row: 1X | Screenshot | Headphone (200% Boost) | Rotate | Rotation Lock | Repeat | >
                ReferenceQuickActionRow(
                    playbackSpeed = uiState.playbackSpeed,
                    isHeadphoneMode = uiState.isHeadphoneMode || uiState.volumePercent > 100,
                    volumePercent = uiState.volumePercent,
                    isRotationLocked = uiState.isRotationLocked,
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
                                ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
                            }
                            onShowToast(if (currentlyLandscape) "Portrait Mode" else "Landscape Mode")
                        } else {
                            onShowToast("Rotated screen")
                        }
                    },
                    onToggleRotationLock = {
                        val lockedNow = onToggleRotationLock()
                        if (activity != null) {
                            activity.requestedOrientation = if (lockedNow) {
                                ActivityInfo.SCREEN_ORIENTATION_LOCKED
                            } else {
                                ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                            }
                        }
                    },
                    onCycleRepeat = onCycleRepeatMode,
                    onToggleExpand = onToggleQuickRowExpanded,
                    onCycleBrightness = handleCycleBrightness,
                    onOpenVolumeBoost = { showVolumeBoostSheet = true }
                )
            }
        }

        // Always-visible compact boost badge when volume > 100% (so user clearly sees 150% / 200% boost)
        if (uiState.volumePercent > 100 && !isInPipMode) {
            Row(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(top = if (uiState.showPlayerControls && !uiState.controlsLocked) 104.dp else 14.dp, end = 14.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(Color(0xD91E1605))
                    .border(1.dp, GoldHdLight, RoundedCornerShape(999.dp))
                    .clickable { showVolumeBoostSheet = true }
                    .padding(horizontal = 10.dp, vertical = 4.dp)
                    .testTag("player_boost_indicator"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Headphones,
                    contentDescription = "Volume Boost Active",
                    tint = GoldHdLight,
                    modifier = Modifier.size(13.dp)
                )
                Text(
                    text = "${uiState.volumePercent}% BOOST",
                    color = GoldHdLight,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }
        }

        // Bottom Overlay: Scrubber + Lock / Prev / Play-Pause / Next / Aspect & PiP (hidden cleanly in PiP mode)
        AnimatedVisibility(
            visible = uiState.showPlayerControls && !uiState.controlsLocked && !isInPipMode,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            ReferenceBottomControls(
                uiState = uiState,
                playbackProgressFlow = playbackProgressFlow,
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
            visible = uiState.controlsLocked && !isInPipMode,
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

        if (showVolumeBoostSheet && !isInPipMode) {
            VolumeBoostOverlay(
                volumePercent = uiState.volumePercent,
                onVolumeChange = onVolumeChange,
                onDismiss = { showVolumeBoostSheet = false }
            )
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
    isBackgroundPlayEnabled: Boolean,
    isRotationLocked: Boolean,
    subtitlesEnabled: Boolean,
    hwEnabled: Boolean,
    isFavorite: Boolean,
    aspectMode: AspectMode,
    volumePercent: Int,
    onBack: () -> Unit,
    onToggleAudio: () -> Unit,
    onToggleBackgroundPlay: () -> Unit,
    onToggleRotationLock: () -> Unit,
    onToggleSubtitles: () -> Unit,
    onHwClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    onCycleAspect: () -> Unit,
    onCycleBrightness: () -> Unit,
    onOpenVolumeBoost: () -> Unit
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
                        text = { Text("Volume Boost ($volumePercent%)", color = TextWhite) },
                        leadingIcon = {
                            Icon(
                                Icons.Filled.Headphones,
                                contentDescription = null,
                                tint = if (volumePercent > 100) GoldHdLight else SkyBlueThumb
                            )
                        },
                        onClick = {
                            menuExpanded = false
                            onOpenVolumeBoost()
                        },
                        modifier = Modifier.testTag("menu_volume_boost")
                    )
                    DropdownMenuItem(
                        text = {
                            Text(
                                if (isRotationLocked) "Rotation Lock: ON" else "Rotation Lock: OFF",
                                color = TextWhite
                            )
                        },
                        leadingIcon = {
                            Icon(
                                Icons.Filled.ScreenLockRotation,
                                contentDescription = null,
                                tint = if (isRotationLocked) CyanAccent else TextSlate
                            )
                        },
                        onClick = {
                            menuExpanded = false
                            onToggleRotationLock()
                        },
                        modifier = Modifier.testTag("menu_rotation_lock")
                    )
                    DropdownMenuItem(
                        text = {
                            Text(
                                if (isBackgroundPlayEnabled) "Background Play: ON" else "Background Play: OFF",
                                color = TextWhite
                            )
                        },
                        leadingIcon = {
                            Icon(
                                Icons.Filled.PlayCircle,
                                contentDescription = null,
                                tint = if (isBackgroundPlayEnabled) SkyBlueThumb else TextSlate
                            )
                        },
                        onClick = {
                            menuExpanded = false
                            onToggleBackgroundPlay()
                        },
                        modifier = Modifier.testTag("menu_background_play")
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
    volumePercent: Int,
    isRotationLocked: Boolean,
    repeatMode: Int,
    isExpanded: Boolean,
    brightnessPercent: Int,
    onCycleSpeed: () -> Unit,
    onCaptureFrame: () -> Unit,
    onToggleHeadphone: () -> Unit,
    onToggleOrientation: () -> Unit,
    onToggleRotationLock: () -> Unit,
    onCycleRepeat: () -> Unit,
    onToggleExpand: () -> Unit,
    onCycleBrightness: () -> Unit,
    onOpenVolumeBoost: () -> Unit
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
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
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

        // 3. Headphone / 200% Boost Circle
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

        // 5. Screen Rotation Lock Circle (locks orientation to prevent accidental tilting flips)
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(if (isRotationLocked) PeriwinkleActive else CircleOverlayBg)
                .clickable(onClick = onToggleRotationLock)
                .testTag("quick_rotation_lock"),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Filled.ScreenLockRotation,
                contentDescription = "Lock screen rotation",
                tint = if (isRotationLocked) GoldHdLight else TextWhite,
                modifier = Modifier.size(19.dp)
            )
        }

        // 6. Repeat / Loop Circle (highlighted periwinkle blue when active like screenshot)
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
                    .background(if (volumePercent > 100) Color(0xCC2A1F0A) else CircleOverlayBg)
                    .border(
                        width = 1.dp,
                        color = if (volumePercent > 100) GoldHdLight else Color.Transparent,
                        shape = RoundedCornerShape(999.dp)
                    )
                    .clickable(onClick = onOpenVolumeBoost)
                    .padding(horizontal = 10.dp)
                    .testTag("quick_volume_boost"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (volumePercent > 100) "${volumePercent}% BOOST" else "${volumePercent}%",
                    color = if (volumePercent > 100) GoldHdLight else TextWhite,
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
    playbackProgressFlow: StateFlow<PlaybackProgress>,
    onSeekStart: () -> Unit,
    onSeekPreview: (Long) -> Unit,
    onSeekFinish: () -> Unit,
    onToggleLock: () -> Unit,
    onStepVideo: (Int) -> Unit,
    onTogglePlayPause: () -> Unit,
    onCycleAspectMode: () -> Unit,
    onEnterPip: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color.Transparent, Color(0x88000000), Color(0xCC000000))
                )
            )
            .navigationBarsPadding()
            .padding(horizontal = 10.dp, vertical = 10.dp)
    ) {
        TimelineSeekRow(
            playbackProgressFlow = playbackProgressFlow,
            onSeekStart = onSeekStart,
            onSeekPreview = onSeekPreview,
            onSeekFinish = onSeekFinish
        )

        Spacer(modifier = Modifier.height(2.dp))

        // Action Row: Lock (left) | Prev, Play/Pause, Next (exact horizontal center, larger) | Aspect & PiP (right)
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val isCompactWidth = maxWidth < 380.dp
            val centerSpacing = if (isCompactWidth) 0.dp else 18.dp
            val stepBtnSize = if (isCompactWidth) 48.dp else 54.dp
            val stepIconSize = if (isCompactWidth) 33.dp else 36.dp
            val playBtnSize = if (isCompactWidth) 52.dp else 60.dp
            val playIconSize = if (isCompactWidth) 40.dp else 44.dp

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.CenterStart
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
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(centerSpacing)
                ) {
                    IconButton(
                        onClick = { onStepVideo(-1) },
                        modifier = Modifier
                            .size(stepBtnSize)
                            .testTag("player_prev_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.SkipPrevious,
                            contentDescription = stringResource(R.string.cd_previous),
                            tint = TextWhite,
                            modifier = Modifier.size(stepIconSize)
                        )
                    }

                    IconButton(
                        onClick = onTogglePlayPause,
                        modifier = Modifier
                            .size(playBtnSize)
                            .testTag("player_bottom_play_button")
                    ) {
                        Icon(
                            imageVector = if (uiState.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                            contentDescription = stringResource(R.string.cd_play_pause),
                            tint = TextWhite,
                            modifier = Modifier.size(playIconSize)
                        )
                    }

                    IconButton(
                        onClick = { onStepVideo(1) },
                        modifier = Modifier
                            .size(stepBtnSize)
                            .testTag("player_next_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.SkipNext,
                            contentDescription = stringResource(R.string.cd_next),
                            tint = TextWhite,
                            modifier = Modifier.size(stepIconSize)
                        )
                    }
                }

                Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.CenterEnd
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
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
    }
}

@Composable
private fun TimelineSeekRow(
    playbackProgressFlow: StateFlow<PlaybackProgress>,
    onSeekStart: () -> Unit,
    onSeekPreview: (Long) -> Unit,
    onSeekFinish: () -> Unit
) {
    val progress by playbackProgressFlow.collectAsStateWithLifecycle()
    val maxDur = progress.durationSec.coerceAtLeast(1L).toFloat()
    val curPos = progress.currentPositionSec.coerceIn(0L, progress.durationSec.coerceAtLeast(1L)).toFloat()

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = formatDurationClock(progress.currentPositionSec),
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
            text = formatDurationClock(progress.durationSec),
            color = TextWhite,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.End,
            modifier = Modifier.width(44.dp)
        )
    }
}

@Composable
private fun GestureHudOverlay(
    hudState: GestureHudState?,
    isSpeedBoostActive: Boolean,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier) {
        // 2X Long-Press Speed Indicator at top center while finger is held
        AnimatedVisibility(
            visible = isSpeedBoostActive,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 64.dp)
        ) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(Color(0xCC0D1021))
                    .border(1.dp, SkyBlueThumb.copy(alpha = 0.7f), RoundedCornerShape(999.dp))
                    .padding(horizontal = 14.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.FastForward,
                    contentDescription = null,
                    tint = SkyBlueThumb,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "2X Speed",
                    color = TextWhite,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        // Brightness / Volume / Zoom vertical or center capsule
        when (hudState) {
            is GestureHudState.Brightness -> {
                VerticalLevelMeterPill(
                    icon = Icons.Filled.WbSunny,
                    percent = hudState.percent,
                    accent = GoldHdLight,
                    modifier = Modifier.align(Alignment.Center)
                )
            }
            is GestureHudState.Volume -> {
                VerticalLevelMeterPill(
                    icon = if (hudState.percent == 0) {
                        Icons.AutoMirrored.Filled.VolumeOff
                    } else {
                        Icons.AutoMirrored.Filled.VolumeUp
                    },
                    percent = hudState.percent,
                    maxPercent = 200,
                    accent = if (hudState.percent > 100) GoldHdLight else SkyBlueThumb,
                    subtitle = if (hudState.percent > 100) "BOOST" else null,
                    modifier = Modifier.align(Alignment.Center)
                )
            }
            is GestureHudState.Zoom -> {
                Row(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xC80A0D1C))
                        .border(1.dp, Color(0x4DFFFFFF), RoundedCornerShape(14.dp))
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.ZoomIn,
                        contentDescription = null,
                        tint = SkyBlueThumb,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "${hudState.percent}%",
                        color = TextWhite,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            is GestureHudState.SeekSkip -> {
                Row(
                    modifier = Modifier
                        .align(if (hudState.isRightSide) Alignment.CenterEnd else Alignment.CenterStart)
                        .padding(horizontal = 32.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(Color(0xBA0A0D1C))
                        .border(1.dp, SkyBlueThumb.copy(alpha = 0.5f), RoundedCornerShape(999.dp))
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = if (hudState.isRightSide) Icons.Filled.FastForward else Icons.Filled.FastRewind,
                        contentDescription = null,
                        tint = SkyBlueThumb,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = if (hudState.deltaSec > 0) "+${hudState.deltaSec}s" else "${hudState.deltaSec}s",
                        color = TextWhite,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            null -> Unit
        }
    }
}

@Composable
private fun VerticalLevelMeterPill(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    percent: Int,
    accent: Color,
    maxPercent: Int = 100,
    subtitle: String? = null,
    modifier: Modifier = Modifier
) {
    val safeMax = maxPercent.coerceAtLeast(100)
    val totalFraction = (percent.toFloat() / safeMax.toFloat()).coerceIn(0f, 1f)
    val baseFraction = if (safeMax > 100) {
        (percent.coerceAtMost(100).toFloat() / safeMax.toFloat()).coerceIn(0f, 1f)
    } else {
        totalFraction
    }

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xCC0A0D1C))
            .border(1.dp, Color(0x40FFFFFF), RoundedCornerShape(16.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .testTag("gesture_level_meter_pill"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(20.dp)
        )
        Box(
            modifier = Modifier
                .width(7.dp)
                .height(96.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(Color(0x40FFFFFF)),
            contentAlignment = Alignment.BottomCenter
        ) {
            if (safeMax > 100 && percent > 100) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .fillMaxHeight(totalFraction)
                        .clip(RoundedCornerShape(999.dp))
                        .background(GoldHdLight)
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(baseFraction)
                    .clip(RoundedCornerShape(999.dp))
                    .background(if (safeMax > 100) SkyBlueThumb else accent)
            )
        }
        Text(
            text = "$percent%",
            color = TextWhite,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold
        )
        if (!subtitle.isNullOrBlank()) {
            Text(
                text = subtitle,
                color = GoldHdLight,
                fontSize = 9.5.sp,
                fontWeight = FontWeight.ExtraBold
            )
        }
    }
}

@Composable
private fun VolumeBoostOverlay(
    volumePercent: Int,
    onVolumeChange: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0x88000000))
            .clickable(onClick = onDismiss)
            .testTag("volume_boost_overlay"),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .padding(horizontal = 24.dp)
                .width(340.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(Color(0xF012152B))
                .border(1.dp, if (volumePercent > 100) GoldHdLight else CyanAccent, RoundedCornerShape(18.dp))
                .clickable(enabled = false) {}
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Headphones,
                        contentDescription = null,
                        tint = if (volumePercent > 100) GoldHdLight else SkyBlueThumb,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "Volume & Boost",
                        color = TextWhite,
                        fontSize = 15.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = if (volumePercent > 100) "${volumePercent}% BOOST" else "${volumePercent}%",
                        color = if (volumePercent > 100) GoldHdLight else SkyBlueThumb,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.testTag("volume_boost_percent_label")
                    )
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(28.dp)
                            .testTag("volume_boost_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Close",
                            tint = TextSlate,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            Slider(
                value = volumePercent.toFloat().coerceIn(0f, 200f),
                onValueChange = { onVolumeChange(it.roundToInt()) },
                valueRange = 0f..200f,
                colors = SliderDefaults.colors(
                    thumbColor = if (volumePercent > 100) GoldHdLight else SkyBlueThumb,
                    activeTrackColor = if (volumePercent > 100) GoldHdLight else SkyBlueThumb,
                    inactiveTrackColor = Color(0x55FFFFFF)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("volume_boost_slider")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(100, 150, 200).forEach { preset ->
                    val active = volumePercent == preset
                    val accent = if (preset > 100) GoldHdLight else SkyBlueThumb
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (active) accent.copy(alpha = 0.22f) else Color(0xFF1A1F3C))
                            .border(
                                width = 1.dp,
                                color = if (active) accent else Color(0x33FFFFFF),
                                shape = RoundedCornerShape(10.dp)
                            )
                            .clickable { onVolumeChange(preset) }
                            .padding(vertical = 8.dp)
                            .testTag("volume_preset_$preset"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (preset == 200) "200% Max" else "$preset%",
                            color = if (active) accent else TextWhite,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OfflinePreviewCanvas(
    isPlaying: Boolean,
    speed: Float,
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

        val skyColors = listOf(Color(0xFF0284C7), Color(0xFFE0F2FE))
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
