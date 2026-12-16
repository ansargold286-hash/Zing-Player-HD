package com.example.ui.screens

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Loop
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.compose.ContentFrame
import androidx.media3.ui.compose.SURFACE_TYPE_TEXTURE_VIEW
import com.example.R
import com.example.media.CornerWatermarkBlurGlEffect
import com.example.model.VideoItem
import com.example.model.ZingChannel
import com.example.model.ZingTvBroadcastSnapshot
import com.example.model.ZingTvGuideEntry
import com.example.model.ZingTvPromoOverlayState
import com.example.model.ZingTvScheduler
import com.example.ui.ZingUiState
import com.example.ui.components.ChannelOtherLogoBlurOverlay
import com.example.ui.components.ImmersivePlaybackEffect
import com.example.ui.components.KeepScreenAwakeEffect
import com.example.ui.components.ZingScreenProfile
import com.example.ui.components.rememberZingScreenProfile
import com.example.ui.remote.RemoteControlUiState
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.GoldHdLight
import com.example.ui.theme.IndigoCore
import com.example.ui.theme.ObsidianBase
import com.example.ui.theme.OutfitFontFamily
import com.example.ui.theme.TextSlate
import com.example.ui.theme.TextWhite
import com.example.ui.theme.VioletBright
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

const val ZING_TV_LIVE_OVERLAY_TIMEOUT_MS = 5_000L
const val ZING_TV_LOGO_MOTION_CYCLE_MS = 10_000

private val HeaderBlueTop = Color(0xFF040B26)
private val HeaderBlueBottom = Color(0xFF0B2268)
private val HeaderGlowAccent = Color(0xFF1543A8)
private val GuideDarkTop = Color(0xFF060B1E)
private val GuideDarkBottom = Color(0xFF0A1130)
private val GuideLiveVioletStart = Color(0xFF5B14F5)
private val GuideLiveVioletEnd = Color(0xFF7B2FF7)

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
    onLiveTouchInteraction: () -> Unit = {},
    initialFullScreen: Boolean = false,
    zingTvTimeZone: TimeZone = TimeZone.getDefault(),
    remoteUiState: RemoteControlUiState = RemoteControlUiState(),
    onFullScreenModeChanged: (Boolean) -> Unit = {},
    onSyncGuideFocusToLive: (Int) -> Unit = {},
    channel: ZingChannel = ZingChannel.ZING_TV,
    onRetryZingKids: () -> Unit = {},
    onOpenZingKidsPlaylistDialog: () -> Unit = {},
    onCloseZingKidsPlaylistDialog: () -> Unit = {},
    onSubmitZingKidsPlaylistUrl: (String) -> Unit = {},
    onClearZingKidsPlaylist: () -> Unit = {},
    onStartEditZingKidsItem: (String) -> Unit = {},
    onCancelEditZingKidsItem: () -> Unit = {},
    onDeleteZingKidsItem: (String) -> Unit = {},
    onSelectZingKidsM3u8Stream: (String) -> Unit = {}
) {
    val profile = rememberZingScreenProfile()
    val context = LocalContext.current
    val activity = remember(context) { context.findZingTvActivity() }
    val configuration = LocalConfiguration.current
    val isKidsChannel = channel == ZingChannel.ZING_KIDS
    val isPhoneDevice = !profile.isTelevision && profile.smallestWidthDp < 600

    var previousOrientation by remember { mutableIntStateOf(configuration.orientation) }
    var manualPortraitFullScreen by remember(initialFullScreen) { mutableStateOf(false) }
    var isFullScreen by remember(initialFullScreen) {
        mutableStateOf(
            initialFullScreen ||
                (isPhoneDevice && configuration.orientation == Configuration.ORIENTATION_LANDSCAPE)
        )
    }
    var isLandscapeOrientation by remember {
        mutableStateOf(configuration.orientation == Configuration.ORIENTATION_LANDSCAPE)
    }

    ImmersivePlaybackEffect(enabled = isFullScreen)
    KeepScreenAwakeEffect(keepAwake = if (isKidsChannel) uiState.isZingKidsActive else uiState.isZingTvActive)

    LaunchedEffect(configuration.orientation, isPhoneDevice) {
        val nowLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        isLandscapeOrientation = nowLandscape
        if (configuration.orientation != previousOrientation) {
            previousOrientation = configuration.orientation
            if (isPhoneDevice) {
                if (nowLandscape) {
                    manualPortraitFullScreen = false
                    isFullScreen = true
                } else {
                    if (!manualPortraitFullScreen && !initialFullScreen) {
                        isFullScreen = false
                    }
                    manualPortraitFullScreen = false
                }
            }
        }
    }

    LaunchedEffect(isFullScreen) {
        onFullScreenModeChanged(isFullScreen)
    }

    val handleExitScreen: () -> Unit = {
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        onBack()
    }

    val handleBackNavigation: () -> Unit = {
        if (isFullScreen && !initialFullScreen) {
            manualPortraitFullScreen = false
            isFullScreen = false
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        } else {
            handleExitScreen()
        }
    }

    BackHandler(onBack = handleBackNavigation)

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

    val snapshot = if (isKidsChannel) uiState.zingKidsSnapshot else uiState.zingTvSnapshot
    val guideEntries = if (isKidsChannel) uiState.zingKidsGuideEntries else uiState.zingTvGuideEntries
    val activePromoOverlay = if (isKidsChannel) null else uiState.zingTvPromoOverlay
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
        if (!targetLandscape) {
            manualPortraitFullScreen = false
        }
        activity?.requestedOrientation = if (targetLandscape) {
            ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        } else {
            ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        }
        registerTouchInteraction()
    }

    val toggleFullScreenMode: () -> Unit = {
        val nextFs = !isFullScreen
        isFullScreen = nextFs
        manualPortraitFullScreen = nextFs && !isLandscapeOrientation
        if (!nextFs) {
            manualPortraitFullScreen = false
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
        registerTouchInteraction()
    }

    LaunchedEffect(remoteUiState.zingTvLiveOverlaySignalTick) {
        if (remoteUiState.zingTvLiveOverlaySignalTick > 0) {
            registerTouchInteraction()
        }
    }
    LaunchedEffect(remoteUiState.zingTvFullscreenSignalTick) {
        if (remoteUiState.zingTvFullscreenSignalTick > 0) {
            toggleFullScreenMode()
        }
    }
    LaunchedEffect(remoteUiState.zingTvRotateSignalTick) {
        if (remoteUiState.zingTvRotateSignalTick > 0) {
            toggleOrientation()
        }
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
            .testTag(if (isKidsChannel) "zing_kids_screen" else "zing_tv_screen")
    ) {
        if (snapshot == null || snapshot is ZingTvBroadcastSnapshot.NoTvShows) {
            if (isKidsChannel) {
                ZingKidsEmptyOrLoadingScreen(
                    seriesName = uiState.zingKidsSeriesName,
                    isLoading = uiState.zingKidsIsLoading,
                    isOffline = uiState.zingKidsIsOffline,
                    errorMessage = uiState.zingKidsErrorMessage,
                    aiNotice = uiState.zingKidsAiNotice,
                    hasCustomPlaylist = uiState.zingKidsPlaylistVideoCount > 0,
                    playlistVideoCount = uiState.zingKidsPlaylistVideoCount,
                    isUpdatingPlaylist = uiState.zingKidsIsUpdatingPlaylist,
                    profile = profile,
                    onRetry = onRetryZingKids,
                    onOpenPlaylistDialog = onOpenZingKidsPlaylistDialog,
                    onBack = handleExitScreen
                )
            } else {
                val moviesCount = (snapshot as? ZingTvBroadcastSnapshot.NoTvShows)?.moviesAvailableCount ?: 0
                NoTvShowsBroadcastScreen(
                    moviesAvailableCount = moviesCount,
                    profile = profile,
                    promoOverlay = activePromoOverlay,
                    isPreviewFallbackMode = uiState.isPreviewFallbackMode,
                    onBack = handleExitScreen
                )
            }
        } else if (isFullScreen) {
            // Full-Screen Live Broadcast Mode
            Box(modifier = Modifier.fillMaxSize()) {
                ZingTvStageOrBreakContent(
                    player = player,
                    uiState = uiState,
                    channel = channel,
                    snapshot = snapshot,
                    resolvedAspectRatio = resolvedAspectRatio,
                    profile = profile,
                    compactInPreview = false,
                    showLiveOverlay = showLiveOverlay,
                    isLandscapeOrientation = isLandscapeOrientation,
                    onLiveClick = registerTouchInteraction,
                    onToggleFullScreen = toggleFullScreenMode,
                    onToggleRotate = toggleOrientation,
                    onRetryZingKids = onRetryZingKids,
                    onOpenZingKidsPlaylistDialog = onOpenZingKidsPlaylistDialog,
                    onBack = handleBackNavigation,
                    label = "fullScreenBreakTransition",
                    modifier = Modifier.fillMaxSize()
                )

                val hideCornerOverlaysForBreak =
                    snapshot is ZingTvBroadcastSnapshot.CommercialBreak ||
                        (!isKidsChannel && snapshot is ZingTvBroadcastSnapshot.Playing && snapshot.isPreBreakBumperActive)
                if (!hideCornerOverlaysForBreak) {
                    activePromoOverlay?.let { promo ->
                        ZingTvCornerPromoOverlay(
                            promo = promo,
                            compact = false,
                            isLandscape = isLandscapeOrientation || profile.isLandscape,
                            profile = profile,
                            isPreviewFallbackMode = uiState.isPreviewFallbackMode,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .zIndex(5f)
                                .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Top + WindowInsetsSides.End))
                                .padding(
                                    top = if (showLiveOverlay) 62.dp else 12.dp,
                                    end = 14.dp
                                )
                        )
                    }
                }
            }
        } else {
            // Sample-Aligned Guide Layout: Top Blue Header + Live Video Frame + Channel Heading + 9-Slot Schedule Bar
            ZingTvGuideBroadcastLayout(
                player = player,
                uiState = uiState,
                channel = channel,
                snapshot = snapshot,
                guideEntries = guideEntries,
                resolvedAspectRatio = resolvedAspectRatio,
                profile = profile,
                zingTvTimeZone = zingTvTimeZone,
                showLiveOverlay = showLiveOverlay,
                isLandscapeOrientation = isLandscapeOrientation,
                remoteUiState = remoteUiState,
                onBack = handleExitScreen,
                onLiveClick = registerTouchInteraction,
                onToggleFullScreen = toggleFullScreenMode,
                onToggleRotate = toggleOrientation,
                onRetryZingKids = onRetryZingKids,
                onSyncGuideFocusToLive = onSyncGuideFocusToLive,
                onOpenZingKidsPlaylistDialog = onOpenZingKidsPlaylistDialog
            )
        }

        if (isKidsChannel && uiState.showZingKidsPlaylistDialog) {
            ZingKidsPlaylistDialog(
                currentUrl = uiState.zingKidsPlaylistUrl.orEmpty(),
                currentTitle = uiState.zingKidsPlaylistTitle,
                currentVideoCount = uiState.zingKidsPlaylistVideoCount,
                savedVideos = uiState.zingKidsSavedVideos,
                editingItemId = uiState.zingKidsEditingItemId,
                activeLiveVideoId = uiState.currentVideo?.id ?: uiState.zingKidsActiveWindow?.program?.id,
                isOffline = uiState.zingKidsIsOffline,
                isUpdating = uiState.zingKidsIsUpdatingPlaylist,
                errorMessage = uiState.zingKidsPlaylistError,
                profile = profile,
                onDismiss = onCloseZingKidsPlaylistDialog,
                onSubmitUrl = onSubmitZingKidsPlaylistUrl,
                onClearPlaylist = { onClearZingKidsPlaylist() },
                onStartEditItem = onStartEditZingKidsItem,
                onCancelEditItem = onCancelEditZingKidsItem,
                onDeleteItem = onDeleteZingKidsItem,
                onSelectItem = onSelectZingKidsM3u8Stream
            )
        }
    }
}

@Composable
private fun ZingTvGuideBroadcastLayout(
    player: Player,
    uiState: ZingUiState,
    channel: ZingChannel,
    snapshot: ZingTvBroadcastSnapshot?,
    guideEntries: List<ZingTvGuideEntry>,
    resolvedAspectRatio: Float,
    profile: ZingScreenProfile,
    zingTvTimeZone: TimeZone,
    showLiveOverlay: Boolean,
    isLandscapeOrientation: Boolean,
    remoteUiState: RemoteControlUiState,
    onBack: () -> Unit,
    onLiveClick: () -> Unit,
    onToggleFullScreen: () -> Unit,
    onToggleRotate: () -> Unit,
    onRetryZingKids: () -> Unit,
    onSyncGuideFocusToLive: (Int) -> Unit,
    onOpenZingKidsPlaylistDialog: () -> Unit
) {
    val guideListState = rememberLazyListState()
    val liveIndex = remember(guideEntries) { guideEntries.indexOfFirst { it.isLiveNow } }

    LaunchedEffect(guideEntries.size, liveIndex, profile.heightDp) {
        if (liveIndex >= 0) {
            onSyncGuideFocusToLive(liveIndex)
            val pastContextRows = if (profile.heightDp < 600.dp) 1 else 2
            val scrollTarget = (liveIndex - pastContextRows).coerceAtLeast(0)
            guideListState.scrollToItem(scrollTarget)
        }
    }

    LaunchedEffect(remoteUiState.isRemoteModeActive, remoteUiState.zingTvGuideFocusIndex, guideEntries.size) {
        if (remoteUiState.isRemoteModeActive && remoteUiState.zingTvGuideFocusIndex in guideEntries.indices) {
            guideListState.animateScrollToItem(remoteUiState.zingTvGuideFocusIndex)
        }
    }

    val timeFormat = remember(zingTvTimeZone) {
        SimpleDateFormat("h:mm a", Locale.getDefault()).apply { timeZone = zingTvTimeZone }
    }

    val isKidsChannel = channel == ZingChannel.ZING_KIDS
    val activeTitle = when (snapshot) {
        is ZingTvBroadcastSnapshot.Playing -> snapshot.program.title
        is ZingTvBroadcastSnapshot.CommercialBreak -> "Commercial Break • ${snapshot.program.title}"
        is ZingTvBroadcastSnapshot.NoTvShows -> stringResource(
            if (isKidsChannel) R.string.zing_kids_loading else R.string.zing_tv_no_shows
        )
        null -> stringResource(if (isKidsChannel) R.string.zing_kids_title else R.string.zing_tv_title)
    }
    val upNextTitle = (snapshot as? ZingTvBroadcastSnapshot.Playing)?.upNextTitle
    val headerLogoResId = if (isKidsChannel) R.drawable.zing_kids_logo else R.drawable.zing_tv_logo
    val channelHeadingText = stringResource(if (isKidsChannel) R.string.zing_kids_title else R.string.zing_tv_title)
    val headerBadgeText = if (isKidsChannel) {
        "${uiState.zingKidsSeriesName?.uppercase() ?: "3H BLOCK"} • 24/7"
    } else {
        if (snapshot?.isMovieSlot == true) "8 PM MOVIE" else "24/7 CHANNEL"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(GuideDarkTop, GuideDarkBottom)))
            .navigationBarsPadding()
    ) {
        // Royal-Blue Top Header with Back Arrow & Zing TV / Zing Kids Logo
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(HeaderBlueTop, HeaderBlueBottom, HeaderGlowAccent)
                    )
                )
                .statusBarsPadding()
                .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
                .padding(horizontal = 8.dp, vertical = 6.dp)
                .testTag("zing_tv_top_header")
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
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("zing_tv_header_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back),
                            tint = TextWhite,
                            modifier = Modifier.size((24f * profile.iconScale).dp)
                        )
                    }
                    Image(
                        painter = painterResource(id = headerLogoResId),
                        contentDescription = channelHeadingText,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .height((34f * profile.iconScale).dp)
                            .width((96f * profile.iconScale).dp)
                            .testTag("zing_tv_header_logo")
                    )
                }

                Row(
                    modifier = Modifier.weight(1f, fill = false),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .then(if (!isKidsChannel) Modifier.padding(end = 8.dp) else Modifier)
                            .clip(RoundedCornerShape(999.dp))
                            .background(Color(0x33FFFFFF))
                            .border(1.dp, CyanAccent.copy(alpha = 0.45f), RoundedCornerShape(999.dp))
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                            .testTag("zing_tv_header_badge")
                    ) {
                        Text(
                            text = headerBadgeText,
                            color = if (!isKidsChannel && snapshot?.isMovieSlot == true) GoldHdLight else TextWhite,
                            fontSize = (10.5f * profile.textScale).sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 0.6.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    if (isKidsChannel) {
                        ZingKidsPlaylistHeaderButton(
                            hasCustomPlaylist = uiState.zingKidsPlaylistVideoCount > 0,
                            videoCount = uiState.zingKidsPlaylistVideoCount,
                            isLoading = uiState.zingKidsIsUpdatingPlaylist,
                            profile = profile,
                            onClick = onOpenZingKidsPlaylistDialog,
                            modifier = Modifier.padding(end = 4.dp)
                        )
                    }
                }
            }
        }

        if (profile.isTvOrWideLandscape || profile.isLandscape) {
            // Android TV / Wide Tablet Landscape: Live video on left, channel info + 9-item schedule on right
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = profile.horizontalPadding, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Column(
                    modifier = Modifier
                        .weight(0.58f)
                        .fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .border(1.dp, Color(0x33FFFFFF), RoundedCornerShape(12.dp))
                            .background(Color.Black)
                    ) {
                        ZingTvStageOrBreakContent(
                            player = player,
                            uiState = uiState,
                            channel = channel,
                            snapshot = snapshot,
                            resolvedAspectRatio = resolvedAspectRatio,
                            profile = profile,
                            compactInPreview = true,
                            showLiveOverlay = showLiveOverlay,
                            isLandscapeOrientation = isLandscapeOrientation,
                            onLiveClick = onLiveClick,
                            onToggleFullScreen = onToggleFullScreen,
                            onToggleRotate = onToggleRotate,
                            onRetryZingKids = onRetryZingKids,
                            onOpenZingKidsPlaylistDialog = onOpenZingKidsPlaylistDialog,
                            onBack = onBack,
                            label = "wideGuideBreakTransition",
                            modifier = Modifier.fillMaxSize()
                        )

                        val isBreakOrZingTvPreBreak =
                            snapshot is ZingTvBroadcastSnapshot.CommercialBreak ||
                                (!isKidsChannel && snapshot is ZingTvBroadcastSnapshot.Playing && snapshot.isPreBreakBumperActive)
                        ZingTvPreviewFrameControls(
                            profile = profile,
                            showLiveOverlay = showLiveOverlay,
                            isLandscapeOrientation = isLandscapeOrientation,
                            isMovieSlot = !isKidsChannel && snapshot?.isMovieSlot == true,
                            showLiveAndRotate = !isBreakOrZingTvPreBreak,
                            onLiveClick = onLiveClick,
                            onToggleRotate = onToggleRotate,
                            onToggleFullScreen = onToggleFullScreen,
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .zIndex(4f)
                                .padding(end = 10.dp, bottom = 10.dp)
                        )

                        if (!isKidsChannel && !isBreakOrZingTvPreBreak) {
                            uiState.zingTvPromoOverlay?.let { promo ->
                                ZingTvCornerPromoOverlay(
                                    promo = promo,
                                    compact = true,
                                    isLandscape = isLandscapeOrientation || profile.isLandscape,
                                    profile = profile,
                                    isPreviewFallbackMode = uiState.isPreviewFallbackMode,
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .zIndex(5f)
                                        .padding(top = 8.dp, end = 10.dp)
                                )
                            }
                        }
                    }

                    ZingTvChannelSummaryHeader(
                        channelHeading = channelHeadingText,
                        seriesLabel = if (isKidsChannel) uiState.zingKidsSeriesName else null,
                        activeTitle = activeTitle,
                        upNextTitle = upNextTitle,
                        aiNotice = if (isKidsChannel) uiState.zingKidsAiNotice else null,
                        isMovieSlot = !isKidsChannel && snapshot?.isMovieSlot == true,
                        isBreak = snapshot is ZingTvBroadcastSnapshot.CommercialBreak,
                        profile = profile
                    )
                }

                Column(
                    modifier = Modifier
                        .weight(0.42f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0x990C153A))
                        .border(1.dp, Color(0x2EFFFFFF), RoundedCornerShape(12.dp))
                ) {
                    Text(
                        text = "TV Schedule Guide",
                        color = CyanAccent,
                        fontSize = (13f * profile.textScale).sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                    )
                    ZingTvScheduleBarList(
                        entries = guideEntries,
                        listState = guideListState,
                        timeFormat = timeFormat,
                        profile = profile,
                        remoteFocusedIndex = if (remoteUiState.isRemoteModeActive) {
                            remoteUiState.zingTvGuideFocusIndex
                        } else {
                            -1
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        } else {
            // Mobile Portrait / Compact Layout matching Sample Screenshot:
            // Top Header -> 16:9 Live Preview Frame -> Zing TV + Program Heading -> 9-Slot Schedule List
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .background(Color.Black)
                    .testTag("zing_tv_preview_frame")
            ) {
                ZingTvStageOrBreakContent(
                    player = player,
                    uiState = uiState,
                    channel = channel,
                    snapshot = snapshot,
                    resolvedAspectRatio = resolvedAspectRatio,
                    profile = profile,
                    compactInPreview = true,
                    showLiveOverlay = showLiveOverlay,
                    isLandscapeOrientation = isLandscapeOrientation,
                    onLiveClick = onLiveClick,
                    onToggleFullScreen = onToggleFullScreen,
                    onToggleRotate = onToggleRotate,
                    onRetryZingKids = onRetryZingKids,
                    onOpenZingKidsPlaylistDialog = onOpenZingKidsPlaylistDialog,
                    onBack = onBack,
                    label = "compactGuideBreakTransition",
                    modifier = Modifier.fillMaxSize()
                )

                val isBreakOrZingTvPreBreak =
                    snapshot is ZingTvBroadcastSnapshot.CommercialBreak ||
                        (!isKidsChannel && snapshot is ZingTvBroadcastSnapshot.Playing && snapshot.isPreBreakBumperActive)
                // Expand / Full-screen button stays permanently visible during portrait playback AND breaks
                ZingTvPreviewFrameControls(
                    profile = profile,
                    showLiveOverlay = showLiveOverlay,
                    isLandscapeOrientation = isLandscapeOrientation,
                    isMovieSlot = !isKidsChannel && snapshot?.isMovieSlot == true,
                    showLiveAndRotate = !isBreakOrZingTvPreBreak,
                    onLiveClick = onLiveClick,
                    onToggleRotate = onToggleRotate,
                    onToggleFullScreen = onToggleFullScreen,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .zIndex(4f)
                        .padding(end = 10.dp, bottom = 10.dp)
                )

                if (!isKidsChannel && !isBreakOrZingTvPreBreak) {
                    uiState.zingTvPromoOverlay?.let { promo ->
                        ZingTvCornerPromoOverlay(
                            promo = promo,
                            compact = true,
                            isLandscape = isLandscapeOrientation || profile.isLandscape,
                            profile = profile,
                            isPreviewFallbackMode = uiState.isPreviewFallbackMode,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .zIndex(5f)
                                .padding(top = 8.dp, end = 10.dp)
                        )
                    }
                }
            }

            ZingTvChannelSummaryHeader(
                channelHeading = channelHeadingText,
                seriesLabel = if (isKidsChannel) uiState.zingKidsSeriesName else null,
                activeTitle = activeTitle,
                upNextTitle = upNextTitle,
                aiNotice = if (isKidsChannel) uiState.zingKidsAiNotice else null,
                isMovieSlot = !isKidsChannel && snapshot?.isMovieSlot == true,
                isBreak = snapshot is ZingTvBroadcastSnapshot.CommercialBreak,
                profile = profile,
                modifier = Modifier.padding(
                    horizontal = 16.dp,
                    vertical = if (profile.heightDp < 600.dp) 8.dp else 12.dp
                )
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(Color(0x1EFFFFFF))
            )

            ZingTvScheduleBarList(
                entries = guideEntries,
                listState = guideListState,
                timeFormat = timeFormat,
                profile = profile,
                remoteFocusedIndex = if (remoteUiState.isRemoteModeActive) {
                    remoteUiState.zingTvGuideFocusIndex
                } else {
                    -1
                },
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            )
        }
    }
}

@Composable
private fun ZingTvChannelSummaryHeader(
    channelHeading: String,
    seriesLabel: String?,
    activeTitle: String,
    upNextTitle: String?,
    aiNotice: String?,
    isMovieSlot: Boolean,
    isBreak: Boolean,
    profile: ZingScreenProfile,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = channelHeading,
                fontFamily = OutfitFontFamily,
                fontSize = (21f * profile.textScale).sp,
                fontWeight = FontWeight.ExtraBold,
                color = TextWhite,
                modifier = Modifier.testTag("zing_tv_channel_heading")
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(
                        when {
                            isBreak -> VioletBright
                            isMovieSlot -> GoldHdLight
                            else -> Color(0xFFE11D48)
                        }
                    )
                    .padding(horizontal = 8.dp, vertical = 2.dp)
            ) {
                Text(
                    text = when {
                        isBreak -> "AD BREAK"
                        isMovieSlot -> "8 PM MOVIE"
                        else -> "ON AIR"
                    },
                    color = if (isMovieSlot && !isBreak) Color(0xFF140D26) else TextWhite,
                    fontSize = (9.5f * profile.textScale).sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 0.5.sp
                )
            }
            if (!seriesLabel.isNullOrBlank()) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(Color(0xFF172554))
                        .border(1.dp, CyanAccent.copy(alpha = 0.5f), RoundedCornerShape(999.dp))
                        .padding(horizontal = 8.dp, vertical = 2.dp)
                        .testTag("zing_kids_series_badge")
                ) {
                    Text(
                        text = seriesLabel,
                        color = CyanAccent,
                        fontSize = (9.5f * profile.textScale).sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        Text(
            text = activeTitle,
            color = Color(0xFFE2E8F0),
            fontSize = (14.5f * profile.textScale).sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.testTag("zing_tv_active_program_title")
        )
        if (!upNextTitle.isNullOrBlank() && !isBreak) {
            Text(
                text = "Up Next: $upNextTitle",
                color = TextSlate,
                fontSize = (11.5f * profile.textScale).sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (!aiNotice.isNullOrBlank()) {
            Text(
                text = aiNotice,
                color = CyanAccent.copy(alpha = 0.85f),
                fontSize = (10f * profile.textScale).sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.testTag("zing_kids_ai_notice")
            )
        }
    }
}

@Composable
private fun ZingTvScheduleBarList(
    entries: List<ZingTvGuideEntry>,
    listState: androidx.compose.foundation.lazy.LazyListState,
    timeFormat: SimpleDateFormat,
    profile: ZingScreenProfile,
    remoteFocusedIndex: Int,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        state = listState,
        modifier = modifier.testTag("zing_tv_schedule_bar"),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        itemsIndexed(
            items = entries,
            key = { idx, item -> "${idx}_${item.id}" }
        ) { idx, entry ->
            val timeRange = "${timeFormat.format(Date(entry.startEpochMs))} – ${timeFormat.format(Date(entry.endEpochMs))}"
            val isRemoteFocused = remoteFocusedIndex == idx
            val rowBackground = when {
                entry.isLiveNow -> Brush.horizontalGradient(
                    colors = listOf(GuideLiveVioletStart, GuideLiveVioletEnd)
                )
                else -> Brush.horizontalGradient(
                    colors = listOf(Color.Transparent, Color.Transparent)
                )
            }
            val textAlpha = when {
                entry.isLiveNow -> 1f
                entry.isPast -> 0.58f
                else -> 0.92f
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(rowBackground)
                    .then(
                        if (isRemoteFocused) {
                            Modifier.border(2.dp, CyanAccent, RoundedCornerShape(10.dp))
                        } else if (entry.isLiveNow) {
                            Modifier.border(1.dp, Color(0x66FFFFFF), RoundedCornerShape(10.dp))
                        } else {
                            Modifier
                        }
                    )
                    .testTag("zing_tv_schedule_item_$idx")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(
                            if (entry.isLiveNow) Modifier.testTag("zing_tv_schedule_live_item") else Modifier
                        )
                        .padding(
                            horizontal = 12.dp,
                            vertical = if (profile.heightDp < 600.dp) 7.dp else 10.dp
                        )
                        .alpha(textAlpha),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = timeRange,
                        color = TextWhite,
                        fontSize = (12.5f * profile.textScale).sp,
                        fontWeight = if (entry.isLiveNow) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1,
                        modifier = Modifier.widthIn(min = 122.dp)
                    )
                    Box(
                        modifier = Modifier
                            .width(1.5.dp)
                            .height(16.dp)
                            .background(Color(0x66FFFFFF))
                    )
                    Text(
                        text = entry.program.title,
                        color = TextWhite,
                        fontSize = (13f * profile.textScale).sp,
                        fontWeight = if (entry.isLiveNow) FontWeight.Bold else FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (entry.isLiveNow) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(Color(0xFFE11D48))
                                .padding(horizontal = 7.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = "LIVE",
                                color = TextWhite,
                                fontSize = (9.5f * profile.textScale).sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    } else if (entry.isCustomScheduled) {
                        Text(
                            text = "SCHEDULED",
                            color = CyanAccent,
                            fontSize = (9.5f * profile.textScale).sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    } else if (entry.isMovieSlot) {
                        Text(
                            text = "MOVIE",
                            color = GoldHdLight,
                            fontSize = (9.5f * profile.textScale).sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ZingTvStageOrBreakContent(
    player: Player,
    uiState: ZingUiState,
    channel: ZingChannel,
    snapshot: ZingTvBroadcastSnapshot?,
    resolvedAspectRatio: Float,
    profile: ZingScreenProfile,
    compactInPreview: Boolean,
    showLiveOverlay: Boolean,
    isLandscapeOrientation: Boolean,
    onLiveClick: () -> Unit,
    onToggleFullScreen: () -> Unit,
    onToggleRotate: () -> Unit,
    onRetryZingKids: () -> Unit,
    onOpenZingKidsPlaylistDialog: () -> Unit = {},
    onBack: () -> Unit,
    label: String,
    modifier: Modifier = Modifier
) {
    val isPreBreakSecondLayout =
        channel == ZingChannel.ZING_TV &&
            snapshot is ZingTvBroadcastSnapshot.Playing &&
            snapshot.isPreBreakBumperActive
    val isPromoPlayingInBreak = (snapshot as? ZingTvBroadcastSnapshot.CommercialBreak)?.isBreakPromoPlaying == true
    val showCountdownScreen =
        isPreBreakSecondLayout ||
            (snapshot is ZingTvBroadcastSnapshot.CommercialBreak && !isPromoPlayingInBreak)

    val activeBumperState = when {
        snapshot is ZingTvBroadcastSnapshot.CommercialBreak && !snapshot.isBreakPromoPlaying -> {
            val teaserTotalSec = (snapshot.endingTeaserDurationMs / 1000L).coerceIn(1L, 15L)
            val elapsedInTeaserMs = (snapshot.endingTeaserPositionMs - snapshot.endingTeaserStartMs).coerceAtLeast(0L)
            val teaserRemainingSec = ((snapshot.endingTeaserDurationMs - elapsedInTeaserMs + 999L) / 1000L)
                .coerceIn(1L, teaserTotalSec)
            CommercialBreakBumperUiState(
                program = snapshot.program,
                breakNumber = snapshot.breakNumber,
                totalBreaksInProgram = snapshot.totalBreaksInProgram,
                remainingBreakMs = snapshot.remainingBreakMs,
                totalSpanMs = snapshot.totalBreakDurationMs.coerceAtLeast(1_000L),
                showEndingTeaser = channel == ZingChannel.ZING_TV && snapshot.isEndingTeaserPlaying,
                endingTeaserStartMs = snapshot.endingTeaserStartMs,
                endingTeaserDurationMs = snapshot.endingTeaserDurationMs,
                endingTeaserPositionMs = snapshot.endingTeaserPositionMs,
                endingTeaserCountdownSec = teaserRemainingSec
            )
        }
        isPreBreakSecondLayout && snapshot is ZingTvBroadcastSnapshot.Playing -> {
            val msToBreak = (snapshot.msUntilNextBreak ?: 0L).coerceAtLeast(1L)
            val teaserTotalSec = (snapshot.preBreakTeaserDurationMs / 1000L).coerceIn(1L, 15L)
            val secToBreak = ((msToBreak + 999L) / 1000L).coerceAtLeast(1L)
            val teaserRemainingSec = minOf(teaserTotalSec, secToBreak).coerceIn(1L, teaserTotalSec)
            CommercialBreakBumperUiState(
                program = snapshot.program,
                breakNumber = snapshot.upcomingBreakIndex ?: 1,
                totalBreaksInProgram = snapshot.totalBreaksInProgram,
                remainingBreakMs = msToBreak + snapshot.upcomingBreakDurationMs,
                totalSpanMs = (snapshot.preBreakWindowDurationMs + snapshot.upcomingBreakDurationMs).coerceAtLeast(1_000L),
                showEndingTeaser = snapshot.preBreakTeaserDurationMs > 0L,
                endingTeaserStartMs = snapshot.preBreakTeaserStartMs,
                endingTeaserDurationMs = snapshot.preBreakTeaserDurationMs,
                endingTeaserPositionMs = snapshot.preBreakTeaserPositionMs,
                endingTeaserCountdownSec = teaserRemainingSec
            )
        }
        else -> null
    }

    var lastBumperState by remember { mutableStateOf<CommercialBreakBumperUiState?>(null) }
    if (activeBumperState != null) {
        lastBumperState = activeBumperState
    }

    AnimatedContent(
        targetState = showCountdownScreen,
        transitionSpec = {
            fadeIn(tween(340, easing = FastOutSlowInEasing)) togetherWith
                fadeOut(tween(320, easing = FastOutSlowInEasing))
        },
        label = label,
        modifier = modifier
    ) { inBreakCountdown ->
        val bumperState = activeBumperState ?: lastBumperState
        if (inBreakCountdown && bumperState != null) {
            CommercialBreakBumperScreen(
                bumperState = bumperState,
                channel = channel,
                compactInPreview = compactInPreview,
                isPreviewFallbackMode = uiState.isPreviewFallbackMode,
                modifier = Modifier
                    .fillMaxSize()
                    .then(if (!compactInPreview) Modifier.zIndex(3f) else Modifier)
            )
        } else {
            ZingTvLiveVideoStageBox(
                player = player,
                uiState = uiState,
                channel = channel,
                snapshot = snapshot as? ZingTvBroadcastSnapshot.Playing,
                breakPromoSnapshot = (snapshot as? ZingTvBroadcastSnapshot.CommercialBreak)?.takeIf { it.isBreakPromoPlaying },
                resolvedAspectRatio = resolvedAspectRatio,
                profile = profile,
                compactHeaderMode = compactInPreview,
                showFullscreenToggle = false,
                showLiveOverlay = showLiveOverlay,
                isLandscapeOrientation = isLandscapeOrientation,
                onLiveClick = onLiveClick,
                onToggleFullScreen = onToggleFullScreen,
                onToggleRotate = onToggleRotate,
                onRetryZingKids = onRetryZingKids,
                onOpenZingKidsPlaylistDialog = onOpenZingKidsPlaylistDialog,
                onBack = onBack,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun ZingTvLiveVideoStageBox(
    player: Player,
    uiState: ZingUiState,
    channel: ZingChannel,
    snapshot: ZingTvBroadcastSnapshot.Playing?,
    breakPromoSnapshot: ZingTvBroadcastSnapshot.CommercialBreak? = null,
    resolvedAspectRatio: Float,
    profile: ZingScreenProfile,
    compactHeaderMode: Boolean,
    showFullscreenToggle: Boolean,
    showLiveOverlay: Boolean,
    isLandscapeOrientation: Boolean,
    onLiveClick: () -> Unit,
    onToggleFullScreen: () -> Unit,
    onToggleRotate: () -> Unit,
    onRetryZingKids: () -> Unit,
    onOpenZingKidsPlaylistDialog: () -> Unit = {},
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val activeBreakPromoVideo = breakPromoSnapshot?.activeBreakPromo
    val isBreakPromoMode = breakPromoSnapshot != null && activeBreakPromoVideo != null
    val isPreBreakActive = channel == ZingChannel.ZING_KIDS && !isBreakPromoMode && snapshot?.isPreBreakBumperActive == true
    val msUntilNextBreak = snapshot?.msUntilNextBreak
    val preBreakTriggerKey = "${snapshot?.program?.id.orEmpty()}_${snapshot?.upcomingBreakIndex ?: 0}"

    val impactPulse = remember(preBreakTriggerKey) { Animatable(0f) }
    val lightSweepProgress = remember(preBreakTriggerKey) { Animatable(-0.35f) }
    val stageLiftFraction = remember { Animatable(0f) }

    LaunchedEffect(isPreBreakActive, preBreakTriggerKey) {
        if (isPreBreakActive) {
            impactPulse.snapTo(0f)
            lightSweepProgress.snapTo(-0.35f)
            launch {
                // Star Plus / Star Utsav style broadcast stinger punch: crisp zoom hit + elastic settle
                impactPulse.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 190, easing = FastOutSlowInEasing)
                )
                impactPulse.animateTo(
                    targetValue = 0f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessMediumLow
                    )
                )
            }
            launch {
                lightSweepProgress.animateTo(
                    targetValue = 1.45f,
                    animationSpec = tween(durationMillis = 820, easing = FastOutSlowInEasing)
                )
            }
            launch {
                stageLiftFraction.animateTo(
                    targetValue = 1f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessMediumLow
                    )
                )
            }
        } else {
            impactPulse.snapTo(0f)
            lightSweepProgress.snapTo(-0.35f)
            stageLiftFraction.animateTo(
                targetValue = 0f,
                animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing)
            )
        }
    }

    val isKidsChannel = channel == ZingChannel.ZING_KIDS
    val isKidsNoSignal = isKidsChannel && (
        uiState.zingKidsIsOffline ||
            !uiState.zingKidsErrorMessage.isNullOrBlank() ||
            !uiState.playbackErrorMessage.isNullOrBlank() ||
            snapshot == null ||
            (!uiState.isPlaying && !uiState.isBuffering && !(uiState.isPreviewFallbackMode && uiState.isPlayWhenReady))
        )
    val isOtherLogoBlurActive = if (isKidsChannel) {
        !isKidsNoSignal && snapshot != null
    } else {
        snapshot != null || isBreakPromoMode
    }
    val otherLogoBlurTagPrefix = if (isKidsChannel) "zing_kids" else "zing_tv"

    val cutFlashAlpha = if (isPreBreakActive && msUntilNextBreak != null && msUntilNextBreak in 1L..700L) {
        ((700L - msUntilNextBreak) / 700f).coerceIn(0f, 1f) * 0.48f
    } else {
        0f
    }

    Box(
        modifier = modifier
            .clipToBounds()
            .background(Color.Black)
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .clipToBounds()
                .graphicsLayer {
                    val pulse = impactPulse.value
                    val lift = stageLiftFraction.value
                    val punchScale = 1f + (0.055f * pulse) - (0.018f * lift * (1f - pulse))
                    scaleX = punchScale
                    scaleY = punchScale
                    rotationZ = -0.85f * pulse
                    translationY = -lift * (if (compactHeaderMode) 5.dp.toPx() else 10.dp.toPx())
                }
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

            if (uiState.isPreviewFallbackMode && !isKidsNoSignal) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(Color(0xFF0A0D1E), Color(0xFF13193B), Color(0xFF090B16))
                            )
                        )
                        .testTag(if (isBreakPromoMode) "zing_tv_break_promo_stage" else "zing_tv_video_stage"),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.LiveTv,
                            contentDescription = null,
                            tint = CyanAccent,
                            modifier = Modifier.size((36f * profile.iconScale).dp)
                        )
                        Text(
                            text = if (isBreakPromoMode) {
                                activeBreakPromoVideo.title
                            } else {
                                snapshot?.program?.title ?: "Zing TV Live Broadcast"
                            },
                            color = TextWhite,
                            fontSize = (15f * profile.textScale).sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 24.dp)
                        )
                    }

                    if (isOtherLogoBlurActive) {
                        ChannelOtherLogoBlurOverlay(
                            tagPrefix = otherLogoBlurTagPrefix,
                            compact = compactHeaderMode,
                            modifier = Modifier
                                .fillMaxSize()
                                .zIndex(1.2f)
                        )
                    }
                }
            } else {
                Box(
                    modifier = stageModifier
                        .clipToBounds()
                        .testTag(if (isBreakPromoMode) "zing_tv_break_promo_stage" else "zing_tv_video_stage"),
                    contentAlignment = Alignment.Center
                ) {
                    val mediaStageKey = if (isBreakPromoMode) {
                        "promo_${activeBreakPromoVideo.id}_${breakPromoSnapshot.breakNumber}"
                    } else {
                        snapshot?.program?.id
                    }
                    key(mediaStageKey) {
                        ContentFrame(
                            player = player,
                            modifier = Modifier.fillMaxSize(),
                            surfaceType = SURFACE_TYPE_TEXTURE_VIEW,
                            contentScale = ContentScale.Fit
                        )
                    }

                    if (isOtherLogoBlurActive) {
                        ChannelOtherLogoBlurOverlay(
                            tagPrefix = otherLogoBlurTagPrefix,
                            compact = compactHeaderMode,
                            modifier = Modifier
                                .fillMaxSize()
                                .zIndex(1.2f)
                        )
                    }
                }
            }

            if (isBreakPromoMode) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = 12.dp, bottom = 10.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(Color(0xB30D1128))
                        .border(1.dp, GoldHdLight.copy(alpha = 0.7f), RoundedCornerShape(999.dp))
                        .padding(horizontal = 9.dp, vertical = 4.dp)
                        .testTag("zing_tv_break_promo_badge")
                ) {
                    Text(
                        text = stringResource(R.string.zing_tv_break_promo_badge),
                        color = GoldHdLight,
                        fontSize = (9.5f * profile.textScale).sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 0.6.sp
                    )
                }
            }

            if (uiState.isBuffering && !uiState.isPreviewFallbackMode && !isKidsNoSignal) {
                CircularProgressIndicator(
                    color = CyanAccent,
                    modifier = Modifier.size(36.dp)
                )
            }
        }

        if (isKidsChannel && uiState.zingKidsIsOffline) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xEB040816))
                    .zIndex(2.4f)
                    .testTag("zing_kids_offline_overlay"),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    modifier = Modifier
                        .widthIn(max = 360.dp)
                        .padding(horizontal = 18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ZingKidsNoSignalStripBadge(compact = compactHeaderMode)
                    Icon(
                        imageVector = Icons.Filled.WifiOff,
                        contentDescription = null,
                        tint = GoldHdLight,
                        modifier = Modifier.size(if (compactHeaderMode) 24.dp else 34.dp)
                    )
                    Text(
                        text = stringResource(R.string.zing_kids_offline_title),
                        color = TextWhite,
                        fontSize = (if (compactHeaderMode) 13.5f else 16.5f * profile.textScale).sp,
                        fontWeight = FontWeight.ExtraBold,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = stringResource(R.string.zing_kids_offline_subtitle),
                        color = TextSlate,
                        fontSize = (if (compactHeaderMode) 10.5f else 12.5f * profile.textScale).sp,
                        textAlign = TextAlign.Center,
                        lineHeight = if (compactHeaderMode) 14.sp else 18.sp
                    )
                    Button(
                        onClick = onRetryZingKids,
                        colors = ButtonDefaults.buttonColors(containerColor = IndigoCore),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("zing_kids_offline_retry_button")
                    ) {
                        Text(
                            text = stringResource(R.string.zing_kids_retry),
                            color = TextWhite,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        } else if (isKidsNoSignal) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color(0xF5040816), Color(0xF50B122E), Color(0xF5040816))
                        )
                    )
                    .zIndex(2.4f)
                    .testTag("zing_kids_no_signal_overlay"),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    modifier = Modifier
                        .widthIn(max = 380.dp)
                        .padding(horizontal = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(if (compactHeaderMode) 6.dp else 10.dp)
                ) {
                    ZingKidsNoSignalStripBadge(compact = compactHeaderMode)
                    Text(
                        text = uiState.playbackErrorMessage
                            ?: uiState.zingKidsErrorMessage
                            ?: stringResource(R.string.zing_kids_no_signal_subtitle),
                        color = TextSlate,
                        fontSize = (if (compactHeaderMode) 10.5f else 13f * profile.textScale).sp,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        lineHeight = if (compactHeaderMode) 14.sp else 18.sp
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = onOpenZingKidsPlaylistDialog,
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0E7490)),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("zing_kids_no_signal_m3u8_button")
                        ) {
                            Text(
                                text = stringResource(R.string.zing_kids_playlist_button),
                                color = TextWhite,
                                fontSize = (11.5f * profile.textScale).sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                        OutlinedButton(
                            onClick = onRetryZingKids,
                            border = androidx.compose.foundation.BorderStroke(1.dp, CyanAccent.copy(alpha = 0.65f)),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("zing_kids_no_signal_retry_button")
                        ) {
                            Text(
                                text = stringResource(R.string.zing_kids_retry),
                                color = TextWhite,
                                fontSize = (11.5f * profile.textScale).sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }

        // Star Plus / Star Utsav style pre-break stinger light-sweep + broadcast cut flash overlay
        if (isPreBreakActive && !isKidsNoSignal) {
            ZingTvPreBreakTransitionOverlay(
                impactPulse = impactPulse.value,
                lightSweepProgress = lightSweepProgress.value,
                cutFlashAlpha = cutFlashAlpha,
                modifier = Modifier
                    .fillMaxSize()
                    .zIndex(1.8f)
                    .testTag("zing_tv_pre_break_transition_fx")
            )
        }

        val logoWidth = if (compactHeaderMode) (88f * profile.iconScale).dp else (116f * profile.iconScale).dp

        // Top-Left Channel Identity Stack:
        // Hidden cleanly on Zing Kids whenever No Signal / offline / stream stopped or errored so no logo sits over a dead screen.
        if (!isKidsNoSignal) {
            Column(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .zIndex(3f)
                    .then(
                        if (compactHeaderMode) {
                            Modifier.padding(start = 10.dp, top = 8.dp)
                        } else {
                            Modifier
                                .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Top + WindowInsetsSides.Start))
                                .padding(start = 14.dp, top = 12.dp)
                        }
                    ),
                horizontalAlignment = Alignment.Start,
                verticalArrangement = Arrangement.spacedBy(if (compactHeaderMode) 4.dp else 6.dp)
            ) {
                ZingTvAnimatedChannelLogoWatermark(
                    logoResId = if (isKidsChannel) R.drawable.zing_kids_logo else R.drawable.zing_tv_logo,
                    contentDesc = stringResource(
                        if (isKidsChannel) R.string.zing_kids_watermark_desc else R.string.zing_tv_watermark_desc
                    ),
                    watermarkTestTag = if (isKidsChannel) "zing_kids_watermark_logo" else "zing_tv_watermark_logo",
                    logoWidth = logoWidth
                )

                // Animated "Zing TV Coming Up Next" Break Poster (last 10–15s clip before EVERY break)
                var lastBannerTitle by remember { mutableStateOf("") }
                if (snapshot != null && isPreBreakActive) {
                    lastBannerTitle = snapshot.program.title
                }
                AnimatedVisibility(
                    visible = isPreBreakActive,
                    enter = slideInHorizontally(
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioMediumBouncy,
                            stiffness = Spring.StiffnessMediumLow
                        ),
                        initialOffsetX = { fullWidth -> -fullWidth - (fullWidth / 3) }
                    ) + slideInVertically(
                        animationSpec = tween(240, easing = FastOutSlowInEasing),
                        initialOffsetY = { fullHeight -> -fullHeight / 3 }
                    ) + fadeIn(tween(220)),
                    exit = slideOutHorizontally(
                        animationSpec = tween(220, easing = FastOutSlowInEasing),
                        targetOffsetX = { fullWidth -> -fullWidth }
                    ) + fadeOut(tween(200))
                ) {
                    ZingTvPreBreakComingUpBanner(
                        programTitle = snapshot?.program?.title ?: lastBannerTitle,
                        msUntilBreak = snapshot?.msUntilNextBreak ?: 0L,
                        logoWidth = logoWidth,
                        compact = compactHeaderMode,
                        profile = profile
                    )
                }
            }
        }

        // First screenshot lower-left pre-break stripe is disabled on Zing TV (Zing TV switches directly to the dark-blue second break layout ~15s before break).
        var lastLowerLeftTitle by remember { mutableStateOf("") }
        val showLowerLeftPreBreakBanner = false
        val lowerLeftTriggerKey = "${snapshot?.program?.id.orEmpty()}_${snapshot?.upcomingBreakIndex ?: 0}"

        AnimatedVisibility(
            visible = showLowerLeftPreBreakBanner,
            enter = slideInHorizontally(
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMediumLow
                ),
                initialOffsetX = { fullWidth -> -fullWidth - (fullWidth / 3) }
            ) + fadeIn(tween(180)),
            exit = slideOutHorizontally(
                animationSpec = tween(220, easing = FastOutSlowInEasing),
                targetOffsetX = { fullWidth -> -fullWidth - (fullWidth / 4) }
            ) + fadeOut(tween(180)),
            modifier = Modifier
                .align(Alignment.BottomStart)
                .zIndex(2.6f)
                .then(
                    if (compactHeaderMode) {
                        Modifier.padding(start = 10.dp, bottom = 10.dp)
                    } else {
                        Modifier
                            .windowInsetsPadding(
                                WindowInsets.displayCutout.only(
                                    WindowInsetsSides.Bottom + WindowInsetsSides.Start
                                )
                            )
                            .padding(start = 14.dp, bottom = 14.dp)
                    }
                )
        ) {
            ZingTvLowerLeftShowBanner(
                showTitle = snapshot?.program?.title ?: lastLowerLeftTitle,
                triggerKey = lowerLeftTriggerKey,
                compact = compactHeaderMode,
                profile = profile
            )
        }

        if (!showFullscreenToggle && !compactHeaderMode) {
            // Full-Screen Mode Overlay: hidden by default, shows on tap and auto-hides after 5 seconds.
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
                    showExitFullscreenButton = true,
                    onLiveClick = onLiveClick,
                    onRotateClick = onToggleRotate,
                    onExitFullscreen = onToggleFullScreen,
                    onBack = onBack
                )
            }
        } else if (showFullscreenToggle) {
            ZingTvPreviewFrameControls(
                profile = profile,
                showLiveOverlay = showLiveOverlay,
                isLandscapeOrientation = isLandscapeOrientation,
                isMovieSlot = snapshot?.isMovieSlot == true,
                showLiveAndRotate = true,
                onLiveClick = onLiveClick,
                onToggleRotate = onToggleRotate,
                onToggleFullScreen = onToggleFullScreen,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .zIndex(4f)
                    .padding(end = 10.dp, bottom = 10.dp)
            )
        }
    }
}

private val ZingTvSlantedRightBannerShape: Shape = GenericShape { size, _ ->
    val w = size.width
    val h = size.height
    val slant = (h * 0.48f).coerceIn(10f, (w * 0.24f).coerceAtLeast(10f))
    moveTo(0f, 0f)
    lineTo(w, 0f)
    lineTo((w - slant).coerceAtLeast(0f), h)
    lineTo(0f, h)
    close()
}

@Composable
private fun ZingTvLowerLeftShowBanner(
    showTitle: String,
    triggerKey: String,
    compact: Boolean,
    profile: ZingScreenProfile,
    modifier: Modifier = Modifier
) {
    val cleanTitle = showTitle.trim()
    if (cleanTitle.isEmpty()) return

    val slideProgress = remember(triggerKey) { Animatable(0f) }
    val slantSheen = remember(triggerKey) { Animatable(-0.35f) }

    LaunchedEffect(triggerKey) {
        slideProgress.snapTo(0f)
        slantSheen.snapTo(-0.35f)
        launch {
            slideProgress.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMediumLow
                )
            )
        }
        launch {
            slantSheen.animateTo(
                targetValue = 1.45f,
                animationSpec = tween(durationMillis = 880, easing = FastOutSlowInEasing)
            )
        }
    }

    val maxBannerWidth = if (compact) {
        (178f * profile.textScale).coerceIn(145f, 215f).dp
    } else {
        (290f * profile.textScale).coerceIn(220f, 340f).dp
    }

    Box(
        modifier = modifier
            .widthIn(min = if (compact) 84.dp else 112.dp, max = maxBannerWidth)
            .graphicsLayer {
                val p = slideProgress.value.coerceIn(0f, 1.15f)
                alpha = p.coerceIn(0f, 1f)
                translationX = (1f - p) * (-56f * density)
                rotationZ = (1f - p.coerceIn(0f, 1f)) * -2.2f
            }
            .clip(ZingTvSlantedRightBannerShape)
            .background(
                Brush.horizontalGradient(
                    colors = listOf(
                        Color(0xEE051242),
                        Color(0xF50B2978),
                        Color(0xEE144AC0)
                    )
                )
            )
            .testTag("zing_tv_lower_left_show_banner")
    ) {
        // Zing TV blue metallic slanted trim & diagonal sweep sheen
        Canvas(modifier = Modifier.matchParentSize()) {
            val w = size.width
            val h = size.height
            if (w <= 0f || h <= 0f) return@Canvas
            val slant = (h * 0.48f).coerceIn(10f, (w * 0.24f).coerceAtLeast(10f))
            val accentW = (if (compact) 3.5.dp else 4.5.dp).toPx()

            // Crisp cyan-blue vertical left anchor stripe
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(CyanAccent, HeaderGlowAccent, CyanAccent.copy(alpha = 0.85f))
                ),
                topLeft = Offset.Zero,
                size = androidx.compose.ui.geometry.Size(accentW, h)
            )

            // Diagonal entry light sheen
            val sheen = slantSheen.value
            if (sheen in -0.3f..1.4f) {
                val beamW = w * 0.22f
                val cx = w * sheen
                val sheenPath = Path().apply {
                    moveTo(cx - beamW * 0.5f, 0f)
                    lineTo(cx + beamW * 0.5f, 0f)
                    lineTo(cx + beamW * 0.5f - slant, h)
                    lineTo(cx - beamW * 0.5f - slant, h)
                    close()
                }
                drawPath(
                    path = sheenPath,
                    brush = Brush.linearGradient(
                        colors = listOf(
                            Color.Transparent,
                            CyanAccent.copy(alpha = 0.28f),
                            Color.White.copy(alpha = 0.34f),
                            Color.Transparent
                        ),
                        start = Offset(cx - beamW * 0.5f, 0f),
                        end = Offset(cx + beamW * 0.5f, h)
                    )
                )
            }

            // Sharp slanted right cut & top/bottom blue-cyan rim
            val outlinePath = Path().apply {
                moveTo(0f, 0f)
                lineTo(w, 0f)
                lineTo((w - slant).coerceAtLeast(0f), h)
                lineTo(0f, h)
                close()
            }
            drawPath(
                path = outlinePath,
                brush = Brush.horizontalGradient(
                    colors = listOf(
                        CyanAccent.copy(alpha = 0.85f),
                        Color(0xFF60A5FA),
                        CyanAccent
                    )
                ),
                style = Stroke(width = (if (compact) 1.1.dp else 1.5.dp).toPx())
            )
        }

        Text(
            text = cleanTitle,
            color = TextWhite,
            fontFamily = OutfitFontFamily,
            fontSize = if (compact) (10.5f * profile.textScale).sp else (13.5f * profile.textScale).sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 0.25.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .padding(
                    start = if (compact) 10.dp else 14.dp,
                    end = if (compact) 18.dp else 26.dp,
                    top = if (compact) 4.5.dp else 7.dp,
                    bottom = if (compact) 4.5.dp else 7.dp
                )
                .testTag("zing_tv_lower_left_show_title")
        )
    }
}

@Composable
private fun ZingTvAnimatedChannelLogoWatermark(
    logoResId: Int,
    contentDesc: String,
    watermarkTestTag: String,
    logoWidth: androidx.compose.ui.unit.Dp,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "zingTvChannelLogoStarCycle")

    // Star Plus / Star Network-style 10-second on-air logo flourish:
    // Calm resting watermark -> vibrant ~1.7s motion & specular gleam burst every 10 seconds.
    val logoScale by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = keyframes {
                durationMillis = ZING_TV_LOGO_MOTION_CYCLE_MS
                1f at 0
                1f at 1200
                1.18f at 1460 using FastOutSlowInEasing
                0.94f at 1720 using FastOutSlowInEasing
                1.13f at 1980 using FastOutSlowInEasing
                1f at 2420 using FastOutSlowInEasing
                1f at ZING_TV_LOGO_MOTION_CYCLE_MS
            },
            repeatMode = RepeatMode.Restart
        ),
        label = "logoCycleScale"
    )
    val logoTiltZ by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = keyframes {
                durationMillis = ZING_TV_LOGO_MOTION_CYCLE_MS
                0f at 0
                0f at 1200
                -8.5f at 1440 using FastOutSlowInEasing
                7.2f at 1760 using FastOutSlowInEasing
                -3.8f at 2080 using FastOutSlowInEasing
                0f at 2480 using FastOutSlowInEasing
                0f at ZING_TV_LOGO_MOTION_CYCLE_MS
            },
            repeatMode = RepeatMode.Restart
        ),
        label = "logoCycleTiltZ"
    )
    val logoTurnY by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = keyframes {
                durationMillis = ZING_TV_LOGO_MOTION_CYCLE_MS
                0f at 0
                0f at 1200
                20f at 1540 using FastOutSlowInEasing
                -14f at 1940 using FastOutSlowInEasing
                0f at 2460 using FastOutSlowInEasing
                0f at ZING_TV_LOGO_MOTION_CYCLE_MS
            },
            repeatMode = RepeatMode.Restart
        ),
        label = "logoCycleTurnY"
    )
    val logoWaveY by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = keyframes {
                durationMillis = ZING_TV_LOGO_MOTION_CYCLE_MS
                0f at 0
                0f at 1200
                -3.5f at 1480 using FastOutSlowInEasing
                1.8f at 1860 using FastOutSlowInEasing
                0f at 2360 using FastOutSlowInEasing
                0f at ZING_TV_LOGO_MOTION_CYCLE_MS
            },
            repeatMode = RepeatMode.Restart
        ),
        label = "logoCycleWaveY"
    )
    val gleamProgress by infiniteTransition.animateFloat(
        initialValue = -0.5f,
        targetValue = -0.5f,
        animationSpec = infiniteRepeatable(
            animation = keyframes {
                durationMillis = ZING_TV_LOGO_MOTION_CYCLE_MS
                -0.5f at 0
                -0.5f at 1200
                1.5f at 2480 using LinearEasing
                -0.5f at 2481
                -0.5f at ZING_TV_LOGO_MOTION_CYCLE_MS
            },
            repeatMode = RepeatMode.Restart
        ),
        label = "logoCycleGleam"
    )

    Box(
        modifier = modifier
            .width(logoWidth)
            .wrapContentHeight()
            .graphicsLayer {
                scaleX = logoScale
                scaleY = logoScale
                rotationZ = logoTiltZ
                rotationY = logoTurnY
                translationY = logoWaveY * density
                cameraDistance = 12f * density
            }
            .testTag("zing_tv_logo_motion_box")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .wrapContentHeight()
                .graphicsLayer {
                    compositingStrategy = CompositingStrategy.Offscreen
                }
        ) {
            Image(
                painter = painterResource(id = logoResId),
                contentDescription = contentDesc,
                contentScale = ContentScale.Fit,
                alpha = 0.92f,
                modifier = Modifier
                    .fillMaxWidth()
                    .wrapContentHeight()
                    .testTag(watermarkTestTag)
            )

            if (gleamProgress in -0.35f..1.45f) {
                Canvas(
                    modifier = Modifier
                        .matchParentSize()
                        .testTag("zing_tv_logo_gleam_fx")
                ) {
                    val w = size.width
                    val h = size.height
                    if (w > 0f && h > 0f) {
                        val beamW = w * 0.28f
                        val slant = w * 0.22f
                        val cx = w * gleamProgress
                        val path = Path().apply {
                            moveTo(cx - beamW * 0.5f, 0f)
                            lineTo(cx + beamW * 0.5f, 0f)
                            lineTo(cx + beamW * 0.5f - slant, h)
                            lineTo(cx - beamW * 0.5f - slant, h)
                            close()
                        }
                        drawPath(
                            path = path,
                            brush = Brush.linearGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    CyanAccent.copy(alpha = 0.45f),
                                    Color.White.copy(alpha = 0.85f),
                                    GoldHdLight.copy(alpha = 0.55f),
                                    Color.Transparent
                                ),
                                start = Offset(cx - beamW * 0.6f, 0f),
                                end = Offset(cx + beamW * 0.6f, h)
                            ),
                            blendMode = BlendMode.SrcAtop
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ZingTvPreBreakTransitionOverlay(
    impactPulse: Float,
    lightSweepProgress: Float,
    cutFlashAlpha: Float,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas

        // Subtle top-left corner broadcast aura behind channel logo & Coming Up Next poster
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color(0x9906091F),
                    Color(0x550B1033),
                    Color.Transparent
                ),
                center = Offset(w * 0.14f, h * 0.22f),
                radius = maxOf(w, h) * 0.42f
            )
        )

        // Impact pulse neon-violet edge flash on stinger hit
        if (impactPulse > 0.01f) {
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.22f * impactPulse),
                        CyanAccent.copy(alpha = 0.16f * impactPulse),
                        VioletBright.copy(alpha = 0.12f * impactPulse),
                        Color.Transparent
                    ),
                    center = Offset(w * 0.28f, h * 0.28f),
                    radius = maxOf(w, h) * 0.78f
                )
            )
        }

        // Diagonal Star-Plus style prism sweep across frame
        if (lightSweepProgress in -0.3f..1.42f) {
            val beamWidth = w * 0.22f
            val slant = w * 0.18f
            val centerX = w * lightSweepProgress
            val path = Path().apply {
                moveTo(centerX - beamWidth * 0.5f, 0f)
                lineTo(centerX + beamWidth * 0.5f, 0f)
                lineTo(centerX + beamWidth * 0.5f - slant, h)
                lineTo(centerX - beamWidth * 0.5f - slant, h)
                close()
            }
            drawPath(
                path = path,
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color.Transparent,
                        CyanAccent.copy(alpha = 0.34f),
                        Color.White.copy(alpha = 0.54f),
                        VioletBright.copy(alpha = 0.32f),
                        Color.Transparent
                    ),
                    start = Offset(centerX - beamWidth * 0.6f, 0f),
                    end = Offset(centerX + beamWidth * 0.6f, h)
                )
            )
        }

        // Final-moment cut glow right before commercial break starts
        if (cutFlashAlpha > 0.005f) {
            drawRect(
                brush = Brush.horizontalGradient(
                    colors = listOf(
                        VioletBright.copy(alpha = cutFlashAlpha * 0.75f),
                        Color.White.copy(alpha = cutFlashAlpha),
                        CyanAccent.copy(alpha = cutFlashAlpha * 0.8f)
                    )
                )
            )
        }
    }
}

@Composable
private fun ZingTvPreBreakComingUpBanner(
    programTitle: String,
    msUntilBreak: Long,
    logoWidth: androidx.compose.ui.unit.Dp,
    compact: Boolean,
    profile: ZingScreenProfile,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "preBreakBannerMotion")
    val bobY by infiniteTransition.animateFloat(
        initialValue = -1.5f,
        targetValue = 1.5f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1250, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "bannerBobY"
    )
    val glideX by infiniteTransition.animateFloat(
        initialValue = -2f,
        targetValue = 2f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "bannerGlideX"
    )
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 0.985f,
        targetValue = 1.035f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "bannerPulseScale"
    )
    val tiltDeg by infiniteTransition.animateFloat(
        initialValue = -0.8f,
        targetValue = 0.8f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "bannerTiltDeg"
    )
    val sheenOffset by infiniteTransition.animateFloat(
        initialValue = -0.35f,
        targetValue = 1.45f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2100, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "bannerSheen"
    )

    val countdownSec = ((msUntilBreak + 999L) / 1000L).coerceAtLeast(1L)

    Column(
        modifier = modifier
            .width(logoWidth)
            .graphicsLayer {
                translationX = glideX * density
                translationY = bobY * density
                scaleX = pulseScale
                scaleY = pulseScale
                rotationZ = tiltDeg
            }
            .testTag("zing_tv_pre_break_banner"),
        horizontalAlignment = Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1200f / 308f)
                .clip(RoundedCornerShape(if (compact) 5.dp else 7.dp))
        ) {
            Image(
                painter = painterResource(id = R.drawable.zing_tv_coming_up_next_banner),
                contentDescription = "${stringResource(R.string.zing_tv_coming_up_next_banner_desc)} ($programTitle)",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("zing_tv_pre_break_banner_image")
            )

            // Glossy sweeping light highlight across the compact break poster
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                if (w > 0f && h > 0f) {
                    val beamW = w * 0.18f
                    val slant = w * 0.14f
                    val cx = w * sheenOffset
                    val sheenPath = Path().apply {
                        moveTo(cx - beamW * 0.5f, 0f)
                        lineTo(cx + beamW * 0.5f, 0f)
                        lineTo(cx + beamW * 0.5f - slant, h)
                        lineTo(cx - beamW * 0.5f - slant, h)
                        close()
                    }
                    drawPath(
                        path = sheenPath,
                        brush = Brush.linearGradient(
                            colors = listOf(
                                Color.Transparent,
                                Color.White.copy(alpha = 0.28f),
                                GoldHdLight.copy(alpha = 0.22f),
                                Color.Transparent
                            ),
                            start = Offset(cx - beamW * 0.5f, 0f),
                            end = Offset(cx + beamW * 0.5f, h)
                        )
                    )
                }
            }
        }

        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(999.dp))
                .background(Color(0xD90A0F26))
                .border(0.7.dp, CyanAccent.copy(alpha = 0.72f), RoundedCornerShape(999.dp))
                .padding(
                    horizontal = if (compact) 6.dp else 7.dp,
                    vertical = if (compact) 1.5.dp else 2.dp
                )
                .testTag("zing_tv_pre_break_countdown_badge"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(if (compact) 4.dp else 5.dp)
                    .clip(CircleShape)
                    .background(GoldHdLight)
            )
            Text(
                text = "BREAK IN ${countdownSec}s",
                color = TextWhite,
                fontFamily = OutfitFontFamily,
                fontSize = if (compact) (7f * profile.textScale).sp else (8.5f * profile.textScale).sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 0.25.sp,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

@Composable
private fun ZingTvPreviewFrameControls(
    profile: ZingScreenProfile,
    showLiveOverlay: Boolean,
    isLandscapeOrientation: Boolean,
    isMovieSlot: Boolean,
    showLiveAndRotate: Boolean,
    onLiveClick: () -> Unit,
    onToggleRotate: () -> Unit,
    onToggleFullScreen: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (showLiveAndRotate) {
            AnimatedVisibility(
                visible = showLiveOverlay,
                enter = fadeIn(tween(180)),
                exit = fadeOut(tween(240))
            ) {
                val infiniteTransition = rememberInfiniteTransition(label = "previewLivePulse")
                val dotAlpha by infiniteTransition.animateFloat(
                    initialValue = 1f,
                    targetValue = 0.35f,
                    animationSpec = infiniteRepeatable(tween(750), RepeatMode.Reverse),
                    label = "previewLiveDotAlpha"
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    LiveBadgePill(
                        dotAlpha = dotAlpha,
                        isMovieSlot = isMovieSlot,
                        onClick = onLiveClick
                    )
                    ZingTvRotatePill(
                        isLandscapeOrientation = isLandscapeOrientation,
                        onClick = onToggleRotate
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xB80A0D1C))
                .border(1.dp, Color(0x55FFFFFF), RoundedCornerShape(10.dp))
                .clickable(onClick = onToggleFullScreen)
                .padding(8.dp)
                .testTag("zing_tv_fullscreen_button"),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Filled.Fullscreen,
                contentDescription = stringResource(R.string.zing_tv_fullscreen_toggle),
                tint = TextWhite,
                modifier = Modifier.size((22f * profile.iconScale).dp)
            )
        }
    }
}

@Composable
private fun ZingTvTopLiveOverlay(
    isMovieSlot: Boolean,
    isLandscapeOrientation: Boolean,
    showExitFullscreenButton: Boolean,
    onLiveClick: () -> Unit,
    onRotateClick: () -> Unit,
    onExitFullscreen: () -> Unit,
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
                if (showExitFullscreenButton) {
                    ZingTvExitFullscreenButton(onClick = onExitFullscreen)
                }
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
                    if (showExitFullscreenButton) {
                        ZingTvExitFullscreenButton(onClick = onExitFullscreen)
                    }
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
private fun ZingTvExitFullscreenButton(onClick: () -> Unit) {
    IconButton(
        onClick = onClick,
        modifier = Modifier
            .clip(CircleShape)
            .background(Color(0xA6101325))
            .testTag("zing_tv_exit_fullscreen_button")
    ) {
        Icon(
            imageVector = Icons.Filled.FullscreenExit,
            contentDescription = stringResource(R.string.zing_tv_fullscreen_toggle),
            tint = TextWhite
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

private data class CommercialBreakBumperUiState(
    val program: VideoItem,
    val breakNumber: Int,
    val totalBreaksInProgram: Int,
    val remainingBreakMs: Long,
    val totalSpanMs: Long,
    val showEndingTeaser: Boolean,
    val endingTeaserStartMs: Long,
    val endingTeaserDurationMs: Long,
    val endingTeaserPositionMs: Long,
    val endingTeaserCountdownSec: Long
)

@OptIn(UnstableApi::class)
@Composable
private fun CommercialBreakBumperScreen(
    bumperState: CommercialBreakBumperUiState,
    channel: ZingChannel = ZingChannel.ZING_TV,
    compactInPreview: Boolean,
    isPreviewFallbackMode: Boolean = false,
    modifier: Modifier = Modifier
) {
    val countdownText = ZingTvScheduler.formatBreakCountdown(bumperState.remainingBreakMs)
    val totalSpanMs = bumperState.totalSpanMs
        .coerceAtLeast(1_000L)
        .toFloat()
    val elapsedFraction = (
        1f - (bumperState.remainingBreakMs.toFloat() / totalSpanMs)
        ).coerceIn(0f, 1f)
    val showEndingTeaser = channel == ZingChannel.ZING_TV && bumperState.showEndingTeaser
    val breakLogoResId = if (channel == ZingChannel.ZING_KIDS) R.drawable.zing_kids_logo else R.drawable.zing_tv_logo
    val breakLogoContentDesc = stringResource(
        if (channel == ZingChannel.ZING_KIDS) R.string.zing_kids_title else R.string.zing_tv_title
    )

    Column(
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
            .then(
                if (compactInPreview) Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                else Modifier
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top))
                    .padding(horizontal = 24.dp, vertical = 18.dp)
            )
            .testTag("zing_tv_commercial_break_screen"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        // Bold English "BREAK" Stripe Banner at top center
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(999.dp))
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(HeaderBlueTop, HeaderBlueBottom, HeaderGlowAccent)
                    )
                )
                .border(1.dp, CyanAccent.copy(alpha = 0.65f), RoundedCornerShape(999.dp))
                .padding(horizontal = if (compactInPreview) 12.dp else 16.dp, vertical = if (compactInPreview) 4.dp else 6.dp)
                .testTag("zing_tv_break_badge"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.LiveTv,
                contentDescription = null,
                tint = CyanAccent,
                modifier = Modifier.size(if (compactInPreview) 13.dp else 15.dp)
            )
            Text(
                text = stringResource(R.string.zing_tv_break_headline),
                color = TextWhite,
                fontFamily = OutfitFontFamily,
                fontSize = if (compactInPreview) 11.5.sp else 13.5.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = 1.6.sp
            )
            if (bumperState.totalBreaksInProgram > 1) {
                Text(
                    text = "• ${bumperState.breakNumber}/${bumperState.totalBreaksInProgram}",
                    color = CyanAccent,
                    fontSize = if (compactInPreview) 10.sp else 11.5.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }
        }

        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(vertical = if (compactInPreview) 4.dp else 10.dp),
            contentAlignment = Alignment.Center
        ) {
            val availableH = maxHeight
            val availableW = maxWidth

            if (showEndingTeaser) {
                val requestedLogoW = if (compactInPreview) 76.dp else 112.dp
                val gapDp = if (compactInPreview) 10.dp else 16.dp
                val maxLogoH = (availableH - 4.dp).coerceIn(32.dp, if (compactInPreview) 66.dp else 102.dp)
                val maxStageByHeight = ((availableH - 4.dp).coerceAtLeast(48.dp)) * (16f / 9f)
                val maxStageByWidth = (availableW - requestedLogoW - gapDp - 8.dp).coerceAtLeast(96.dp)
                val stageW = minOf(if (compactInPreview) 204.dp else 360.dp, maxStageByHeight, maxStageByWidth)

                Row(
                    modifier = Modifier
                        .widthIn(max = if (compactInPreview) 340.dp else 560.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(gapDp, Alignment.CenterHorizontally)
                ) {
                    Image(
                        painter = painterResource(id = breakLogoResId),
                        contentDescription = breakLogoContentDesc,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .width(requestedLogoW)
                            .heightIn(max = maxLogoH)
                            .testTag("zing_tv_break_logo")
                    )

                    ZingTvBreakEndingTeaserStage(
                        programTitle = bumperState.program.title,
                        mediaUrl = bumperState.program.mediaUrl,
                        teaserStartMs = bumperState.endingTeaserStartMs,
                        teaserDurationMs = bumperState.endingTeaserDurationMs,
                        teaserPositionMs = bumperState.endingTeaserPositionMs,
                        teaserCountdownSec = bumperState.endingTeaserCountdownSec,
                        isPreviewFallbackMode = isPreviewFallbackMode,
                        compactInPreview = compactInPreview,
                        modifier = Modifier.width(stageW)
                    )
                }
            } else {
                val maxLogoH = (availableH - (if (compactInPreview) 6.dp else 48.dp))
                    .coerceIn(36.dp, if (compactInPreview) 76.dp else 128.dp)
                Column(
                    modifier = Modifier.widthIn(max = if (compactInPreview) 280.dp else 420.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(if (compactInPreview) 6.dp else 12.dp)
                ) {
                    Image(
                        painter = painterResource(id = breakLogoResId),
                        contentDescription = breakLogoContentDesc,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .widthIn(max = if (compactInPreview) 160.dp else 280.dp)
                            .heightIn(max = maxLogoH)
                            .wrapContentHeight()
                            .testTag("zing_tv_break_logo")
                    )

                    if (!compactInPreview && availableH >= 150.dp) {
                        Text(
                            text = stringResource(R.string.zing_tv_break_subtext),
                            color = TextWhite.copy(alpha = 0.9f),
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = bumperState.program.title,
                            color = TextSlate,
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }

        Column(
            modifier = Modifier
                .then(
                    if (compactInPreview) {
                        Modifier.padding(horizontal = 54.dp)
                    } else {
                        Modifier
                    }
                )
                .widthIn(max = 360.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(Color(0xA60E1228))
                .border(1.dp, VioletBright.copy(alpha = 0.4f), RoundedCornerShape(14.dp))
                .padding(horizontal = 14.dp, vertical = if (compactInPreview) 5.dp else 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(if (compactInPreview) 4.dp else 8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "BACK IN",
                    color = TextSlate,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp
                )
                Text(
                    text = countdownText,
                    color = GoldHdLight,
                    fontFamily = OutfitFontFamily,
                    fontSize = if (compactInPreview) 17.sp else 24.sp,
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
                    .height(if (compactInPreview) 4.dp else 5.dp)
                    .clip(RoundedCornerShape(999.dp))
            )
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun ZingTvBreakEndingTeaserStage(
    programTitle: String,
    mediaUrl: String,
    teaserStartMs: Long,
    teaserDurationMs: Long,
    teaserPositionMs: Long,
    teaserCountdownSec: Long,
    isPreviewFallbackMode: Boolean,
    compactInPreview: Boolean,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var teaserPlayerHasError by remember(mediaUrl, teaserStartMs) {
        mutableStateOf(false)
    }
    var teaserBlurEnabled by remember(context, mediaUrl, teaserStartMs, isPreviewFallbackMode) {
        mutableStateOf(false)
    }
    val teaserPlayer: ExoPlayer? = remember(context, mediaUrl, teaserStartMs, isPreviewFallbackMode) {
        if (isPreviewFallbackMode || mediaUrl.isBlank()) {
            null
        } else {
            runCatching {
                val teaserLoadControl = DefaultLoadControl.Builder()
                    .setBufferDurationsMs(1_500, 10_000, 200, 400)
                    .build()
                ExoPlayer.Builder(context)
                    .setLoadControl(teaserLoadControl)
                    .build().apply {
                        teaserBlurEnabled = CornerWatermarkBlurGlEffect.applyToPlayerIfSupported(this)
                        repeatMode = Player.REPEAT_MODE_OFF
                        setMediaItem(MediaItem.fromUri(Uri.parse(mediaUrl)))
                        prepare()
                        seekTo(teaserStartMs)
                        playWhenReady = true
                    }
            }.getOrNull()
        }
    }

    DisposableEffect(teaserPlayer) {
        if (teaserPlayer != null) {
            val listener = object : Player.Listener {
                override fun onPlayerError(error: PlaybackException) {
                    if (teaserBlurEnabled && CornerWatermarkBlurGlEffect.isVideoFrameProcessingError(error)) {
                        teaserBlurEnabled = false
                        runCatching {
                            teaserPlayer.setVideoEffects(emptyList())
                            teaserPlayer.seekTo(teaserStartMs)
                            teaserPlayer.prepare()
                            teaserPlayer.playWhenReady = true
                        }
                        return
                    }
                    teaserPlayerHasError = true
                }

                override fun onPlaybackStateChanged(playbackState: Int) {
                    if (playbackState == Player.STATE_ENDED) {
                        runCatching {
                            teaserPlayer.seekTo(teaserStartMs)
                            teaserPlayer.playWhenReady = true
                        }
                    }
                }
            }
            teaserPlayer.addListener(listener)
            onDispose {
                runCatching {
                    teaserPlayer.removeListener(listener)
                    teaserPlayer.stop()
                    teaserPlayer.clearMediaItems()
                    teaserPlayer.release()
                }
            }
        } else {
            onDispose {}
        }
    }

    LaunchedEffect(teaserPlayer, teaserPositionMs, teaserPlayerHasError) {
        if (teaserPlayer != null && !teaserPlayerHasError && teaserPlayer.playbackState == Player.STATE_READY) {
            if (kotlin.math.abs(teaserPlayer.currentPosition - teaserPositionMs) > 4_000L) {
                teaserPlayer.seekTo(teaserPositionMs)
            }
        }
    }

    val safeBadgeSeconds = teaserCountdownSec.coerceIn(1L, (teaserDurationMs / 1000L).coerceIn(1L, 15L))

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xD907102E))
            .border(1.dp, CyanAccent.copy(alpha = 0.7f), RoundedCornerShape(10.dp))
            .testTag("zing_tv_break_ending_teaser_stage"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .background(Color.Black)
                .clipToBounds(),
            contentAlignment = Alignment.Center
        ) {
            if (teaserPlayer == null || teaserPlayerHasError) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(HeaderBlueBottom, Color(0xFF0A1238), ObsidianBase)
                            )
                        )
                        .padding(horizontal = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.zing_tv_break_teaser_hint),
                            color = GoldHdLight,
                            fontSize = if (compactInPreview) 8.sp else 11.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = programTitle,
                            color = TextWhite,
                            fontSize = if (compactInPreview) 9.5.sp else 13.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            } else {
                key(mediaUrl, teaserStartMs) {
                    ContentFrame(
                        player = teaserPlayer,
                        modifier = Modifier.fillMaxSize(),
                        surfaceType = SURFACE_TYPE_TEXTURE_VIEW,
                        contentScale = ContentScale.Crop
                    )
                }
            }

            ChannelOtherLogoBlurOverlay(
                tagPrefix = "zing_tv_teaser",
                compact = true,
                modifier = Modifier.fillMaxSize()
            )

            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(4.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(Color(0xCC060D2A))
                    .border(0.7.dp, GoldHdLight.copy(alpha = 0.75f), RoundedCornerShape(999.dp))
                    .padding(horizontal = 6.dp, vertical = 2.dp)
                    .testTag("zing_tv_break_teaser_badge")
            ) {
                Text(
                    text = "${stringResource(R.string.zing_tv_break_teaser_badge)} • ${safeBadgeSeconds}s",
                    color = GoldHdLight,
                    fontSize = if (compactInPreview) 6.5.sp else 8.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1
                )
            }
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun ZingTvCornerPromoOverlay(
    promo: ZingTvPromoOverlayState,
    compact: Boolean,
    isLandscape: Boolean,
    profile: ZingScreenProfile,
    isPreviewFallbackMode: Boolean,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var promoPlayerHasError by remember(promo.slotId, promo.video.mediaUrl) {
        mutableStateOf(false)
    }

    var promoBlurEnabled by remember(context, promo.slotId, promo.video.mediaUrl, isPreviewFallbackMode) {
        mutableStateOf(false)
    }

    val promoPlayer: ExoPlayer? = remember(context, promo.slotId, promo.video.mediaUrl, isPreviewFallbackMode) {
        if (isPreviewFallbackMode) {
            null
        } else {
            runCatching {
                val promoLoadControl = DefaultLoadControl.Builder()
                    .setBufferDurationsMs(1_500, 12_000, 200, 400)
                    .build()
                ExoPlayer.Builder(context)
                    .setLoadControl(promoLoadControl)
                    .build().apply {
                        promoBlurEnabled = CornerWatermarkBlurGlEffect.applyToPlayerIfSupported(this)
                        volume = 0f
                        repeatMode = Player.REPEAT_MODE_ALL
                        setMediaItem(MediaItem.fromUri(Uri.parse(promo.video.mediaUrl)))
                        prepare()
                        if (promo.clipOffsetsMs.isNotEmpty()) {
                            seekTo(promo.clipOffsetsMs.first())
                        }
                        playWhenReady = true
                    }
            }.getOrNull()
        }
    }

    DisposableEffect(promoPlayer) {
        if (promoPlayer != null) {
            val listener = object : Player.Listener {
                override fun onPlayerError(error: PlaybackException) {
                    if (promoBlurEnabled && CornerWatermarkBlurGlEffect.isVideoFrameProcessingError(error)) {
                        promoBlurEnabled = false
                        runCatching {
                            promoPlayer.setVideoEffects(emptyList())
                            promoPlayer.prepare()
                            promoPlayer.playWhenReady = true
                        }
                        return
                    }
                    promoPlayerHasError = true
                }
            }
            promoPlayer.addListener(listener)
            onDispose {
                runCatching {
                    promoPlayer.removeListener(listener)
                    promoPlayer.stop()
                    promoPlayer.clearMediaItems()
                    promoPlayer.release()
                }
            }
        } else {
            onDispose {}
        }
    }

    // Cycle short preview clips from the scheduled video alternating with a compact title spotlight
    var cycleStep by remember(promo.slotId) { mutableIntStateOf(0) }
    val showTitleSlate = (cycleStep % 2) == 1
    val clipOffsets = promo.clipOffsetsMs.ifEmpty { listOf(0L) }
    val currentClipIdx = (cycleStep / 2) % clipOffsets.size

    LaunchedEffect(promo.slotId, clipOffsets) {
        while (true) {
            delay(if ((cycleStep % 2) == 0) 3_600L else 2_000L)
            cycleStep += 1
            val nextClipMode = (cycleStep % 2) == 0
            if (nextClipMode && promoPlayer != null && !promoPlayerHasError) {
                val offset = clipOffsets[(cycleStep / 2) % clipOffsets.size]
                runCatching {
                    promoPlayer.seekTo(offset)
                    promoPlayer.playWhenReady = true
                }
            }
        }
    }

    // Match the compact footprint of the opposite Zing TV channel logo in both portrait and landscape/tilted views
    val cardWidth = when {
        compact -> (78f * profile.iconScale).dp
        isLandscape -> (88f * profile.iconScale).dp
        else -> (96f * profile.iconScale).dp
    }
    val countdownText = ZingTvScheduler.formatPromoCountdown(promo.remainingMs)

    Column(
        modifier = modifier
            .width(cardWidth)
            .clip(RoundedCornerShape(7.dp))
            .background(Color(0xDB0A0F24))
            .border(0.8.dp, CyanAccent.copy(alpha = 0.72f), RoundedCornerShape(7.dp))
            .testTag("zing_tv_corner_promo_box"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Compact 16:9 Mini Preview Viewport cycling short video clips <-> title badge slate
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .background(Color.Black)
                .clipToBounds()
                .testTag("zing_tv_promo_clip_stage"),
            contentAlignment = Alignment.Center
        ) {
            AnimatedContent(
                targetState = showTitleSlate || promoPlayer == null || promoPlayerHasError,
                transitionSpec = { fadeIn(tween(260)) togetherWith fadeOut(tween(260)) },
                label = "promoClipTitleCycle"
            ) { renderTitleSlate ->
                if (renderTitleSlate || promoPlayer == null) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(Color(0xFF141B4D), Color(0xFF0A0E26))
                                )
                            )
                            .padding(horizontal = 4.dp, vertical = 2.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(1.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.zing_tv_promo_coming_up),
                                color = GoldHdLight,
                                fontSize = if (compact || isLandscape) 6.5.sp else 7.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 0.5.sp
                            )
                            Text(
                                text = promo.video.title,
                                color = TextWhite,
                                fontSize = if (compact || isLandscape) 7.5.sp else 8.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                } else {
                    key(promo.slotId) {
                        ContentFrame(
                            player = promoPlayer,
                            modifier = Modifier.fillMaxSize(),
                            surfaceType = SURFACE_TYPE_TEXTURE_VIEW,
                            contentScale = ContentScale.Crop
                        )
                    }
                    ChannelOtherLogoBlurOverlay(
                        tagPrefix = "zing_tv_promo",
                        compact = true,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }

            // Tiny corner micro-pill indicating Coming Up / Clip index
            Row(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(2.5.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(Color(0xBF080C1C))
                    .padding(horizontal = 4.dp, vertical = 1.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.5.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(4.dp)
                        .clip(CircleShape)
                        .background(GoldHdLight)
                )
                Text(
                    text = if (showTitleSlate) "NEXT" else "CLIP ${currentClipIdx + 1}",
                    color = TextWhite,
                    fontSize = 6.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }
        }

        // Small Title Badge below clip frame
        Text(
            text = promo.video.title,
            color = TextWhite,
            fontSize = if (compact || isLandscape) 7.5.sp else 8.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF121A3D))
                .padding(horizontal = 4.dp, vertical = 1.5.dp)
                .testTag("zing_tv_promo_title_badge")
        )

        // Compact Countdown Timer strictly below the Corner Promo Box
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF070B19))
                .padding(horizontal = 4.dp, vertical = 2.dp)
                .testTag("zing_tv_promo_countdown"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = Icons.Filled.Timer,
                contentDescription = null,
                tint = GoldHdLight,
                modifier = Modifier.size(if (compact || isLandscape) 9.dp else 10.dp)
            )
            Spacer(modifier = Modifier.width(3.dp))
            Text(
                text = "IN $countdownText",
                color = GoldHdLight,
                fontFamily = OutfitFontFamily,
                fontSize = if (compact || isLandscape) 7.5.sp else 8.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 0.2.sp,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

@Composable
private fun NoTvShowsBroadcastScreen(
    moviesAvailableCount: Int,
    profile: ZingScreenProfile,
    promoOverlay: ZingTvPromoOverlayState? = null,
    isPreviewFallbackMode: Boolean = false,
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
            .padding(profile.horizontalPadding)
            .testTag("zing_tv_empty_screen"),
        contentAlignment = Alignment.Center
    ) {
        promoOverlay?.let { promo ->
            ZingTvCornerPromoOverlay(
                promo = promo,
                compact = true,
                isLandscape = profile.isLandscape,
                profile = profile,
                isPreviewFallbackMode = isPreviewFallbackMode,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .zIndex(4f)
            )
        }

        Column(
            modifier = Modifier.widthIn(max = 420.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Image(
                painter = painterResource(id = R.drawable.zing_tv_logo),
                contentDescription = stringResource(R.string.zing_tv_title),
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .width((200f * profile.iconScale).dp)
                    .wrapContentHeight()
            )
            Text(
                text = stringResource(R.string.zing_tv_no_shows),
                color = TextWhite,
                fontSize = (17f * profile.textScale).sp,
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
                fontSize = (13f * profile.textScale).sp,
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

@Composable
private fun ZingKidsEmptyOrLoadingScreen(
    seriesName: String?,
    isLoading: Boolean,
    isOffline: Boolean,
    errorMessage: String?,
    aiNotice: String?,
    hasCustomPlaylist: Boolean,
    playlistVideoCount: Int,
    isUpdatingPlaylist: Boolean,
    profile: ZingScreenProfile,
    onRetry: () -> Unit,
    onOpenPlaylistDialog: () -> Unit,
    onBack: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(listOf(ObsidianBase, Color(0xFF0E1D4B), ObsidianBase))
            )
            .statusBarsPadding()
            .navigationBarsPadding()
            .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
            .padding(profile.horizontalPadding)
            .testTag("zing_kids_empty_screen"),
        contentAlignment = Alignment.Center
    ) {
        ZingKidsPlaylistHeaderButton(
            hasCustomPlaylist = hasCustomPlaylist,
            videoCount = playlistVideoCount,
            isLoading = isUpdatingPlaylist,
            profile = profile,
            onClick = onOpenPlaylistDialog,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 6.dp, end = 2.dp)
        )

        Column(
            modifier = Modifier.widthIn(max = 420.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Hide Zing Kids channel logo whenever no video is playing or stream fails/stops.
            ZingKidsNoSignalStripBadge(compact = false)
            if (isOffline) {
                Icon(
                    imageVector = Icons.Filled.WifiOff,
                    contentDescription = null,
                    tint = GoldHdLight,
                    modifier = Modifier.size(32.dp)
                )
                Text(
                    text = stringResource(R.string.zing_kids_offline_title),
                    color = TextWhite,
                    fontSize = (16f * profile.textScale).sp,
                    fontWeight = FontWeight.ExtraBold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.testTag("zing_kids_offline_overlay")
                )
                Text(
                    text = stringResource(R.string.zing_kids_offline_subtitle),
                    color = TextSlate,
                    fontSize = (13f * profile.textScale).sp,
                    textAlign = TextAlign.Center,
                    lineHeight = 18.sp
                )
                Button(
                    onClick = onRetry,
                    colors = ButtonDefaults.buttonColors(containerColor = IndigoCore),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("zing_kids_retry_button")
                ) {
                    Text(
                        text = stringResource(R.string.zing_kids_retry),
                        color = TextWhite,
                        fontWeight = FontWeight.Bold
                    )
                }
            } else {
                if (!seriesName.isNullOrBlank()) {
                    Text(
                        text = seriesName,
                        color = CyanAccent,
                        fontSize = (13.5f * profile.textScale).sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )
                }
                if (isLoading && errorMessage.isNullOrBlank()) {
                    CircularProgressIndicator(
                        color = CyanAccent,
                        modifier = Modifier
                            .size(34.dp)
                            .testTag("zing_kids_loading_indicator")
                    )
                    Text(
                        text = stringResource(R.string.zing_kids_loading),
                        color = TextWhite,
                        fontSize = (15f * profile.textScale).sp,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center
                    )
                } else {
                    Text(
                        text = errorMessage ?: stringResource(R.string.zing_kids_no_signal_subtitle),
                        color = TextWhite,
                        fontSize = (15f * profile.textScale).sp,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                        lineHeight = 20.sp
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = onOpenPlaylistDialog,
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0E7490)),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("zing_kids_empty_m3u8_button")
                        ) {
                            Text(
                                text = stringResource(R.string.zing_kids_playlist_button),
                                color = TextWhite,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                        Button(
                            onClick = onRetry,
                            colors = ButtonDefaults.buttonColors(containerColor = IndigoCore),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("zing_kids_retry_button")
                        ) {
                            Text(
                                text = stringResource(R.string.zing_kids_retry),
                                color = TextWhite,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
            if (!aiNotice.isNullOrBlank()) {
                Text(
                    text = aiNotice,
                    color = TextSlate,
                    fontSize = (11f * profile.textScale).sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.testTag("zing_kids_ai_notice")
                )
            }
            Button(
                onClick = onBack,
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1E293B)),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("zing_tv_empty_back_button")
            ) {
                Text("Back to Home", color = TextWhite, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun ZingKidsNoSignalStripBadge(
    compact: Boolean,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(
                Brush.horizontalGradient(
                    colors = listOf(Color(0xFF7F1D1D), Color(0xFFDC2626), Color(0xFF7F1D1D))
                )
            )
            .border(1.dp, Color(0xFFFCA5A5).copy(alpha = 0.7f), RoundedCornerShape(10.dp))
            .padding(
                horizontal = if (compact) 12.dp else 18.dp,
                vertical = if (compact) 5.dp else 8.dp
            )
            .testTag("zing_kids_no_signal_banner"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = Icons.Filled.LiveTv,
            contentDescription = null,
            tint = TextWhite,
            modifier = Modifier.size(if (compact) 15.dp else 19.dp)
        )
        Text(
            text = stringResource(R.string.zing_kids_no_signal_title),
            color = TextWhite,
            fontFamily = OutfitFontFamily,
            fontSize = if (compact) 12.sp else 15.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 1.4.sp
        )
    }
}

@Composable
private fun ZingKidsPlaylistHeaderButton(
    hasCustomPlaylist: Boolean,
    videoCount: Int,
    isLoading: Boolean,
    profile: ZingScreenProfile,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val label = if (hasCustomPlaylist && videoCount > 0) {
        "${stringResource(R.string.zing_kids_playlist_button)} ($videoCount)"
    } else {
        stringResource(R.string.zing_kids_playlist_button)
    }
    Row(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(999.dp))
            .background(
                if (hasCustomPlaylist) {
                    Brush.horizontalGradient(listOf(Color(0xFF0E7490), Color(0xFF2563EB)))
                } else {
                    Brush.horizontalGradient(listOf(Color(0xFF172554), Color(0xFF1E3A8A)))
                }
            )
            .border(
                width = 1.dp,
                color = if (hasCustomPlaylist) GoldHdLight.copy(alpha = 0.78f) else CyanAccent.copy(alpha = 0.65f),
                shape = RoundedCornerShape(999.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp)
            .testTag("zing_kids_playlist_button"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        if (isLoading) {
            CircularProgressIndicator(
                color = GoldHdLight,
                strokeWidth = 2.dp,
                modifier = Modifier.size((14f * profile.iconScale).dp)
            )
        } else {
            Icon(
                imageVector = Icons.Filled.LiveTv,
                contentDescription = stringResource(R.string.cd_zing_kids_playlist),
                tint = if (hasCustomPlaylist) GoldHdLight else CyanAccent,
                modifier = Modifier.size((17f * profile.iconScale).dp)
            )
        }
        Text(
            text = label,
            color = TextWhite,
            fontSize = (10.5f * profile.textScale).sp,
            fontWeight = FontWeight.ExtraBold,
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
private fun ZingKidsPlaylistDialog(
    currentUrl: String,
    currentTitle: String?,
    currentVideoCount: Int,
    savedVideos: List<VideoItem>,
    editingItemId: String?,
    activeLiveVideoId: String?,
    isOffline: Boolean,
    isUpdating: Boolean,
    errorMessage: String?,
    profile: ZingScreenProfile,
    onDismiss: () -> Unit,
    onSubmitUrl: (String) -> Unit,
    onClearPlaylist: () -> Unit,
    onStartEditItem: (String) -> Unit,
    onCancelEditItem: () -> Unit,
    onDeleteItem: (String) -> Unit,
    onSelectItem: (String) -> Unit = {}
) {
    val clipboardManager = LocalClipboardManager.current
    val editingIndex = remember(savedVideos, editingItemId) {
        if (editingItemId == null) -1 else savedVideos.indexOfFirst { it.id == editingItemId }
    }
    val editingItem = if (editingIndex in savedVideos.indices) savedVideos[editingIndex] else null
    var urlInput by remember(editingItemId) {
        mutableStateOf(editingItem?.mediaUrl.orEmpty())
    }
    var wasUpdating by remember { mutableStateOf(false) }

    LaunchedEffect(isUpdating, errorMessage, savedVideos.size, editingItemId) {
        if (wasUpdating && !isUpdating && errorMessage == null && editingItemId == null) {
            urlInput = ""
        }
        wasUpdating = isUpdating
    }

    BackHandler(enabled = !isUpdating, onBack = onDismiss)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(25f)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 14.dp)
            .testTag("zing_kids_playlist_dialog"),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xBA040816))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = { if (!isUpdating) onDismiss() }
                )
        )
        BoxWithConstraints(
            modifier = Modifier
                .widthIn(max = 500.dp)
                .fillMaxWidth()
                .heightIn(max = (profile.heightDp.value * 0.92f).dp)
                .clip(RoundedCornerShape(20.dp))
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color(0xFF0E173B), Color(0xFF090E26))
                    )
                )
                .border(1.dp, CyanAccent.copy(alpha = 0.55f), RoundedCornerShape(20.dp))
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            awaitPointerEvent().changes.forEach { it.consume() }
                        }
                    }
                }
        ) {
            val dialogScrollState = rememberScrollState()
            val listMaxHeight = (maxHeight * 0.34f).coerceIn(124.dp, 240.dp)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(dialogScrollState)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Loop,
                            contentDescription = null,
                            tint = CyanAccent,
                            modifier = Modifier.size(22.dp)
                        )
                        Text(
                            text = stringResource(R.string.zing_kids_playlist_dialog_title),
                            color = TextWhite,
                            fontFamily = OutfitFontFamily,
                            fontSize = (17.5f * profile.textScale).sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(
                        onClick = { if (!isUpdating) onDismiss() },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("zing_kids_playlist_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = stringResource(R.string.cancel),
                            tint = TextSlate
                        )
                    }
                }

                Text(
                    text = stringResource(R.string.zing_kids_playlist_dialog_subtitle),
                    color = TextSlate,
                    fontSize = (11.5f * profile.textScale).sp,
                    lineHeight = 15.sp
                )

                if (isOffline) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0x33F59E0B))
                            .border(1.dp, GoldHdLight.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.WifiOff,
                            contentDescription = null,
                            tint = GoldHdLight,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = stringResource(R.string.zing_kids_offline_title),
                            color = GoldHdLight,
                            fontSize = (11.5f * profile.textScale).sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                if (editingItem != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFF1A2960))
                            .border(1.dp, CyanAccent.copy(alpha = 0.65f), RoundedCornerShape(10.dp))
                            .padding(horizontal = 10.dp, vertical = 7.dp)
                            .testTag("zing_kids_editing_banner"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Edit,
                            contentDescription = null,
                            tint = CyanAccent,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Editing #${editingIndex + 1}: ${editingItem.title}",
                            color = TextWhite,
                            fontSize = (12f * profile.textScale).sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = stringResource(R.string.zing_kids_playlist_cancel_edit),
                            color = GoldHdLight,
                            fontSize = (11.5f * profile.textScale).sp,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable(enabled = !isUpdating, onClick = onCancelEditItem)
                                .padding(horizontal = 6.dp, vertical = 3.dp)
                                .testTag("zing_kids_cancel_edit_button")
                        )
                    }
                }

                OutlinedTextField(
                    value = urlInput,
                    onValueChange = { urlInput = it },
                    singleLine = true,
                    enabled = !isUpdating,
                    placeholder = {
                        Text(
                            text = stringResource(R.string.zing_kids_playlist_url_hint),
                            color = TextSlate.copy(alpha = 0.7f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    trailingIcon = {
                        IconButton(
                            enabled = !isUpdating,
                            onClick = {
                                val clip = clipboardManager.getText()?.text?.trim().orEmpty()
                                if (clip.isNotEmpty()) {
                                    urlInput = clip
                                }
                            },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("zing_kids_playlist_paste_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.ContentPaste,
                                contentDescription = stringResource(R.string.zing_kids_playlist_paste),
                                tint = CyanAccent
                            )
                        }
                    },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(
                        onDone = { if (!isUpdating && urlInput.isNotBlank()) onSubmitUrl(urlInput) }
                    ),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = TextWhite,
                        unfocusedTextColor = TextWhite,
                        disabledTextColor = TextSlate,
                        focusedBorderColor = CyanAccent,
                        unfocusedBorderColor = Color(0xFF334155),
                        focusedContainerColor = Color(0xFF0A102B),
                        unfocusedContainerColor = Color(0xFF0A102B),
                        cursorColor = CyanAccent
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("zing_kids_playlist_url_input")
                )

                if (!errorMessage.isNullOrBlank()) {
                    Text(
                        text = errorMessage,
                        color = Color(0xFFF87171),
                        fontSize = (12f * profile.textScale).sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.testTag("zing_kids_playlist_error")
                    )
                }

                if (isUpdating) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CircularProgressIndicator(
                            color = CyanAccent,
                            strokeWidth = 2.5.dp,
                            modifier = Modifier
                                .size(18.dp)
                                .testTag("zing_kids_playlist_loading")
                        )
                        Text(
                            text = if (editingItem != null) {
                                "Updating M3U8 stream & refreshing…"
                            } else {
                                "Verifying M3U8 stream & tuning live…"
                            },
                            color = CyanAccent,
                            fontSize = (12f * profile.textScale).sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                if (savedVideos.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = currentTitle?.takeIf { it.isNotBlank() } ?: "Saved M3U8 Streams",
                            color = CyanAccent,
                            fontSize = (12f * profile.textScale).sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "${savedVideos.size} M3U8 • Tap to Play",
                            color = GoldHdLight,
                            fontSize = (11f * profile.textScale).sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 124.dp, max = listMaxHeight)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFF0A102B))
                            .border(1.dp, Color(0x33FFFFFF), RoundedCornerShape(12.dp))
                            .testTag("zing_kids_saved_links_list"),
                        contentPadding = PaddingValues(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        itemsIndexed(
                            items = savedVideos,
                            key = { idx, item -> "${idx}_${item.id}" }
                        ) { idx, item ->
                            val isLive = item.id == activeLiveVideoId
                            val isBeingEdited = item.id == editingItemId
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(
                                        when {
                                            isBeingEdited -> Color(0xFF1D2E6B)
                                            isLive -> Color(0xFF182458)
                                            else -> Color(0xFF10183B)
                                        }
                                    )
                                    .border(
                                        width = 1.dp,
                                        color = when {
                                            isBeingEdited -> CyanAccent
                                            isLive -> GoldHdLight.copy(alpha = 0.65f)
                                            else -> Color(0x22FFFFFF)
                                        },
                                        shape = RoundedCornerShape(10.dp)
                                    )
                                    .clickable(enabled = !isUpdating, onClick = { onSelectItem(item.id) })
                                    .padding(start = 10.dp, end = 4.dp, top = 6.dp, bottom = 6.dp)
                                    .testTag("zing_kids_saved_item_$idx"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(if (isLive) Color(0xFFE11D48) else Color(0xFF1E293B))
                                        .padding(horizontal = 6.dp, vertical = 3.dp)
                                ) {
                                    Text(
                                        text = if (isLive) "LIVE #${idx + 1}" else "#${idx + 1}",
                                        color = TextWhite,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                }

                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.title,
                                        color = TextWhite,
                                        fontSize = (12.5f * profile.textScale).sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${item.durationText} • ${item.mediaUrl}",
                                        color = TextSlate,
                                        fontSize = (10.5f * profile.textScale).sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                IconButton(
                                    enabled = !isUpdating,
                                    onClick = { onStartEditItem(item.id) },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("zing_kids_link_edit_$idx")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Edit,
                                        contentDescription = stringResource(R.string.cd_zing_kids_edit_link),
                                        tint = CyanAccent,
                                        modifier = Modifier.size(19.dp)
                                    )
                                }

                                IconButton(
                                    enabled = !isUpdating,
                                    onClick = { onDeleteItem(item.id) },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("zing_kids_link_delete_$idx")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Delete,
                                        contentDescription = stringResource(R.string.cd_zing_kids_delete_link),
                                        tint = Color(0xFFF87171),
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (currentVideoCount > 0) {
                        OutlinedButton(
                            onClick = onClearPlaylist,
                            enabled = !isUpdating,
                            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF475569)),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("zing_kids_playlist_clear_button")
                        ) {
                            Text(
                                text = stringResource(R.string.zing_kids_playlist_reset_ai),
                                color = TextWhite,
                                fontSize = (12f * profile.textScale).sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    } else {
                        OutlinedButton(
                            onClick = onDismiss,
                            enabled = !isUpdating,
                            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF475569)),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("zing_kids_playlist_cancel_button")
                        ) {
                            Text(
                                text = stringResource(R.string.cancel),
                                color = TextWhite,
                                fontSize = (12.5f * profile.textScale).sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    Button(
                        onClick = { onSubmitUrl(urlInput) },
                        enabled = !isUpdating && urlInput.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(containerColor = IndigoCore),
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("zing_kids_playlist_submit_button")
                    ) {
                        Text(
                            text = stringResource(
                                if (editingItem != null) {
                                    R.string.zing_kids_playlist_save_edit
                                } else {
                                    R.string.zing_kids_playlist_submit
                                }
                            ),
                            color = TextWhite,
                            fontSize = (12.5f * profile.textScale).sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}
