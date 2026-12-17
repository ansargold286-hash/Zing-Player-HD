package com.example.ui.screens

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.InstallMobile
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.compose.ContentFrame
import androidx.media3.ui.compose.SURFACE_TYPE_TEXTURE_VIEW
import com.example.R
import com.example.model.VideoItem
import com.example.ott.OttAppId
import com.example.ott.OttAppInstallState
import com.example.ott.OttAppManager
import com.example.ui.ZingUiState
import com.example.ui.components.ChannelOtherLogoBlurOverlay
import com.example.ui.components.ImmersivePlaybackEffect
import com.example.ui.components.KeepScreenAwakeEffect
import com.example.ui.components.rememberZingScreenProfile
import com.example.ui.theme.CardDark
import com.example.ui.theme.CardSlate
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.GoldHdLight
import com.example.ui.theme.IndigoCore
import com.example.ui.theme.ObsidianBase
import com.example.ui.theme.OutfitFontFamily
import com.example.ui.theme.SubtleStroke
import com.example.ui.theme.TextSlate
import com.example.ui.theme.TextWhite

@OptIn(UnstableApi::class)
@Composable
fun OttAppScreen(
    appId: OttAppId,
    player: Player,
    uiState: ZingUiState,
    onBack: () -> Unit,
    onAppBackgrounded: (Boolean) -> Unit,
    onAppForegrounded: () -> Unit,
    onRefreshInstallStates: () -> Unit,
    onSelectChannel: (VideoItem) -> Unit,
    onRefreshChannels: () -> Unit,
    onOpenAddStreamDialog: () -> Unit,
    onCloseAddStreamDialog: () -> Unit,
    onAddCustomStream: (String, String?) -> Unit,
    onDeleteCustomStream: (String) -> Unit,
    onShowToast: (String) -> Unit
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findHostActivity() }
    val configuration = LocalConfiguration.current
    val isDeviceLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    val profile = rememberZingScreenProfile()

    val spec = remember(appId) { OttAppManager.specFor(appId) }
    val installState: OttAppInstallState = uiState.ottAppInstallStates[appId]
        ?: remember(appId) { OttAppManager.resolveInstallState(context, spec) }

    var isFullScreen by remember { mutableStateOf(false) }

    val apkPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            OttAppManager.installApkFromContentUri(
                context = context,
                apkUri = uri,
                onRequireUnknownSourcePermission = {
                    onShowToast("Allow app installs from this source, then select the APK again")
                }
            )
        }
    }

    val handleInstallOrLaunch: () -> Unit = {
        if (installState.isInstalledOnDevice) {
            val launched = OttAppManager.launchInstalledApp(context, spec)
            if (!launched) {
                onShowToast("Unable to launch ${spec.title} on this device")
            }
        } else {
            val openedPlayStore = OttAppManager.openInPlayStoreApp(context, spec)
            if (!openedPlayStore) {
                onShowToast("Select a local ${spec.title} .apk file to install")
                runCatching {
                    apkPickerLauncher.launch(arrayOf("application/vnd.android.package-archive"))
                }.onFailure {
                    onShowToast("Play Store app is unavailable; install ${spec.title} APK to launch externally")
                }
            }
        }
    }

    val toggleRotate: () -> Unit = {
        if (activity != null) {
            activity.requestedOrientation = if (isDeviceLandscape) {
                ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
            } else {
                ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            }
        }
    }

    BackHandler(enabled = true) {
        when {
            uiState.showOttAddStreamDialog -> onCloseAddStreamDialog()
            isFullScreen -> isFullScreen = false
            else -> onBack()
        }
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        onRefreshInstallStates()
    }
    LifecycleEventEffect(Lifecycle.Event.ON_START) {
        onAppForegrounded()
    }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        onAppBackgrounded(false)
    }

    DisposableEffect(activity) {
        onDispose {
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    KeepScreenAwakeEffect(keepAwake = true)
    ImmersivePlaybackEffect(enabled = isFullScreen || isDeviceLandscape)

    val channels = uiState.ottAppChannels
    val selectedChannel = channels.firstOrNull { it.id == uiState.ottAppSelectedChannelId } ?: uiState.currentVideo
    val accentStart = Color(spec.accentStartArgb)
    val accentEnd = Color(spec.accentEndArgb)
    val badgeBg = Color(spec.badgeBgArgb)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBase)
            .testTag("ott_app_screen_${appId.routeKey}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (isFullScreen || isDeviceLandscape) Modifier
                    else Modifier.windowInsetsPadding(WindowInsets.safeDrawing)
                )
        ) {
            if (!isFullScreen && !isDeviceLandscape) {
                // Branded Native OTT App Top Bar (Zero Website Links)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Brush.horizontalGradient(listOf(accentStart, accentEnd, CardDark)))
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("ott_app_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back),
                            tint = TextWhite
                        )
                    }

                    Image(
                        painter = painterResource(id = spec.iconResId),
                        contentDescription = spec.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(9.dp))
                            .border(1.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(9.dp))
                    )

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(1.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = spec.title,
                                fontFamily = OutfitFontFamily,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 16.sp,
                                color = TextWhite,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.testTag("ott_app_title")
                            )
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(
                                        if (installState.isInstalledOnDevice) Color(0xFF059669)
                                        else badgeBg.copy(alpha = 0.9f)
                                    )
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                                    .testTag("ott_app_status_badge")
                            ) {
                                Text(
                                    text = if (installState.isInstalledOnDevice) {
                                        stringResource(R.string.ott_status_installed)
                                    } else {
                                        stringResource(R.string.ott_status_in_app)
                                    },
                                    color = TextWhite,
                                    fontSize = 8.5.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                        }
                        Text(
                            text = if (installState.isInstalledOnDevice) {
                                "${installState.installedPackageName} • Ready on device"
                            } else {
                                spec.subtitle
                            },
                            color = Color.White.copy(alpha = 0.78f),
                            fontSize = 10.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Row(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(999.dp))
                            .background(Color(0xD90E1630))
                            .border(1.dp, CyanAccent.copy(alpha = 0.55f), RoundedCornerShape(999.dp))
                            .clickable(onClick = handleInstallOrLaunch)
                            .padding(horizontal = 10.dp, vertical = 7.dp)
                            .testTag("ott_app_install_or_launch_button"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = if (installState.isInstalledOnDevice) {
                                Icons.AutoMirrored.Filled.OpenInNew
                            } else {
                                Icons.Filled.InstallMobile
                            },
                            contentDescription = if (installState.isInstalledOnDevice) {
                                stringResource(R.string.ott_action_launch_device_app)
                            } else {
                                stringResource(R.string.ott_action_install_app)
                            },
                            tint = CyanAccent,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = if (installState.isInstalledOnDevice) "Launch" else "Install",
                            color = TextWhite,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            // Video Player Stage
            Box(
                modifier = if (isFullScreen || isDeviceLandscape) {
                    Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .background(Color.Black)
                } else {
                    Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                        .background(Color.Black)
                },
                contentAlignment = Alignment.Center
            ) {
                if (selectedChannel != null && uiState.ottAppErrorMessage == null) {
                    BoxWithConstraints(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        val stageMod = Modifier
                            .fillMaxSize()
                            .clipToBounds()
                        Box(modifier = stageMod, contentAlignment = Alignment.Center) {
                            key(selectedChannel.id) {
                                ContentFrame(
                                    player = player,
                                    modifier = Modifier.fillMaxSize(),
                                    surfaceType = SURFACE_TYPE_TEXTURE_VIEW,
                                    contentScale = androidx.compose.ui.layout.ContentScale.Fit
                                )
                            }
                            ChannelOtherLogoBlurOverlay(
                                tagPrefix = "ott_${appId.routeKey}",
                                compact = true,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .zIndex(0.8f)
                            )
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Brush.verticalGradient(listOf(accentStart.copy(alpha = 0.65f), ObsidianBase)))
                            .padding(horizontal = 20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Image(
                            painter = painterResource(id = spec.iconResId),
                            contentDescription = spec.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(54.dp)
                                .clip(RoundedCornerShape(14.dp))
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = when {
                                uiState.ottAppIsLoading -> "Loading ${spec.title} live channels..."
                                !uiState.ottAppErrorMessage.isNullOrBlank() -> uiState.ottAppErrorMessage
                                else -> "Tap Add M3U8 or Refresh to load ${spec.title} live streams"
                            },
                            color = TextWhite,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = onRefreshChannels,
                                colors = ButtonDefaults.buttonColors(containerColor = badgeBg),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("ott_stage_retry_button")
                            ) {
                                Text("Refresh Channels", color = TextWhite, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                            OutlinedButton(
                                onClick = onOpenAddStreamDialog,
                                border = androidx.compose.foundation.BorderStroke(1.dp, CyanAccent.copy(alpha = 0.65f)),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("ott_stage_add_m3u8_button")
                            ) {
                                Text("Add M3U8", color = TextWhite, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                if (uiState.isBuffering || uiState.ottAppIsLoading) {
                    CircularProgressIndicator(
                        color = CyanAccent,
                        modifier = Modifier.size(34.dp)
                    )
                }

                // Channel Watermark Pill Top-Left (strictly above video stage blur)
                Row(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .zIndex(2f)
                        .padding(10.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(Color(0xB8090C1C))
                        .border(1.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(999.dp))
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                        .testTag("ott_app_player_watermark"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFEF4444))
                    )
                    Text(
                        text = spec.title.uppercase(),
                        color = TextWhite,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }

                // Top-right Fullscreen / Rotate / Back controls
                Row(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .zIndex(2f)
                        .padding(8.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (isFullScreen || isDeviceLandscape) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.testTag("ott_fullscreen_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(R.string.cd_back),
                                tint = TextWhite
                            )
                        }
                    }
                    IconButton(
                        onClick = toggleRotate,
                        modifier = Modifier.testTag("ott_rotate_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ScreenRotation,
                            contentDescription = stringResource(R.string.zing_tv_rotate_to_landscape),
                            tint = TextWhite
                        )
                    }
                    IconButton(
                        onClick = { isFullScreen = !isFullScreen },
                        modifier = Modifier.testTag("ott_fullscreen_button")
                    ) {
                        Icon(
                            imageVector = if (isFullScreen) Icons.Filled.FullscreenExit else Icons.Filled.Fullscreen,
                            contentDescription = stringResource(R.string.zing_tv_fullscreen_toggle),
                            tint = TextWhite
                        )
                    }
                }
            }

            if (!isFullScreen && !isDeviceLandscape) {
                // Toolbar row for channels
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(CardDark)
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = selectedChannel?.title ?: "${spec.title} Live Directory",
                            fontFamily = OutfitFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            color = TextWhite,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${channels.size} live channels • Tap any channel to stream",
                            color = TextSlate,
                            fontSize = 11.sp
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(999.dp))
                                .background(CardSlate)
                                .border(1.dp, SubtleStroke, RoundedCornerShape(999.dp))
                                .clickable(onClick = onRefreshChannels)
                                .padding(horizontal = 10.dp, vertical = 7.dp)
                                .testTag("ott_app_refresh_button"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Refresh,
                                contentDescription = stringResource(R.string.ott_action_refresh_channels),
                                tint = CyanAccent,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = "Refresh",
                                color = TextWhite,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        Row(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(999.dp))
                                .background(IndigoCore)
                                .clickable(onClick = onOpenAddStreamDialog)
                                .padding(horizontal = 10.dp, vertical = 7.dp)
                                .testTag("ott_app_add_stream_button"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Add,
                                contentDescription = stringResource(R.string.ott_action_add_stream),
                                tint = TextWhite,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = stringResource(R.string.ott_action_add_stream),
                                color = TextWhite,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                // Channel list
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .testTag("ott_channels_list"),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (channels.isEmpty() && !uiState.ottAppIsLoading) {
                        item(key = "ott_empty") {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(CardSlate)
                                    .border(1.dp, SubtleStroke, RoundedCornerShape(14.dp))
                                    .padding(18.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.LiveTv,
                                    contentDescription = null,
                                    tint = CyanAccent,
                                    modifier = Modifier.size(26.dp)
                                )
                                Text(
                                    text = "No ${spec.title} streams loaded yet",
                                    color = TextWhite,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Tap Add M3U8 to add a live stream link, or tap Install above to open Play Store / APK installer (no website links).",
                                    color = TextSlate,
                                    fontSize = 11.5.sp,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    } else {
                        itemsIndexed(
                            items = channels,
                            key = { idx, item -> "${item.id}_$idx" }
                        ) { _, item ->
                            val isSelected = selectedChannel?.id == item.id
                            val isCustom = item.id.startsWith("ott_custom_")
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (isSelected) accentStart.copy(alpha = 0.65f) else CardSlate)
                                    .border(
                                        width = if (isSelected) 1.5.dp else 1.dp,
                                        color = if (isSelected) CyanAccent else SubtleStroke,
                                        shape = RoundedCornerShape(12.dp)
                                    )
                                    .clickable { onSelectChannel(item) }
                                    .padding(horizontal = 12.dp, vertical = 10.dp)
                                    .testTag("ott_channel_item_${item.id}"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(if (isSelected) CyanAccent else CardDark),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.PlayArrow,
                                        contentDescription = item.title,
                                        tint = if (isSelected) ObsidianBase else TextWhite,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.title,
                                        color = TextWhite,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = if (isCustom) "Saved M3U8 Stream" else item.fallbackCaption,
                                        color = TextSlate,
                                        fontSize = 10.5.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(if (isCustom) GoldHdLight else badgeBg)
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = if (isCustom) "SAVED" else "LIVE",
                                        color = if (isCustom) ObsidianBase else TextWhite,
                                        fontSize = 8.5.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                }
                                if (isCustom) {
                                    IconButton(
                                        onClick = { onDeleteCustomStream(item.id) },
                                        modifier = Modifier.testTag("ott_delete_custom_${item.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Delete,
                                            contentDescription = "Remove saved stream",
                                            tint = Color(0xFFFCA5A5),
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (uiState.showOttAddStreamDialog) {
            OttAddStreamDialog(
                appTitle = spec.title,
                onDismiss = onCloseAddStreamDialog,
                onSubmit = onAddCustomStream
            )
        }
    }
}

@Composable
private fun OttAddStreamDialog(
    appTitle: String,
    onDismiss: () -> Unit,
    onSubmit: (String, String?) -> Unit
) {
    val clipboardManager = LocalClipboardManager.current
    var urlInput by remember { mutableStateOf("") }
    var titleInput by remember { mutableStateOf("") }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xB8000000))
            .clickable(onClick = onDismiss)
            .padding(16.dp)
            .testTag("ott_add_stream_dialog"),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 420.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(CardDark)
                .border(1.dp, CyanAccent.copy(alpha = 0.45f), RoundedCornerShape(18.dp))
                .clickable(enabled = false, onClick = {})
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "$appTitle • ${stringResource(R.string.ott_add_stream_dialog_title)}",
                    color = TextWhite,
                    fontFamily = OutfitFontFamily,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 15.sp
                )
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("ott_add_stream_close")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = stringResource(R.string.cancel),
                        tint = TextSlate
                    )
                }
            }

            OutlinedTextField(
                value = titleInput,
                onValueChange = { titleInput = it },
                label = { Text(stringResource(R.string.ott_add_stream_title_hint), color = TextSlate) },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = TextWhite,
                    unfocusedTextColor = TextWhite,
                    focusedBorderColor = CyanAccent,
                    unfocusedBorderColor = SubtleStroke
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("ott_add_stream_title_input")
            )

            OutlinedTextField(
                value = urlInput,
                onValueChange = { urlInput = it },
                label = { Text(stringResource(R.string.ott_add_stream_url_hint), color = TextSlate) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(
                    onDone = {
                        if (urlInput.isNotBlank()) {
                            onSubmit(urlInput.trim(), titleInput.trim().takeIf { it.isNotBlank() })
                        }
                    }
                ),
                trailingIcon = {
                    IconButton(
                        onClick = {
                            val clip = clipboardManager.getText()?.text.orEmpty().trim()
                            if (clip.isNotBlank()) urlInput = clip
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ContentPaste,
                            contentDescription = "Paste stream URL",
                            tint = CyanAccent
                        )
                    }
                },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = TextWhite,
                    unfocusedTextColor = TextWhite,
                    focusedBorderColor = CyanAccent,
                    unfocusedBorderColor = SubtleStroke
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("ott_add_stream_url_input")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Text(stringResource(R.string.cancel), color = TextWhite)
                }
                Button(
                    onClick = {
                        if (urlInput.isNotBlank()) {
                            onSubmit(urlInput.trim(), titleInput.trim().takeIf { it.isNotBlank() })
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = IndigoCore),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("ott_add_stream_submit")
                ) {
                    Text("Save & Play", color = TextWhite, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

private tailrec fun Context.findHostActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findHostActivity()
    else -> null
}
