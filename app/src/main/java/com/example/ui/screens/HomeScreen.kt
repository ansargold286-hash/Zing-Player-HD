package com.example.ui.screens

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.example.BuildConfig
import com.example.R
import com.example.data.GitHubReleaseInfo
import com.example.model.AspectMode
import com.example.model.BottomNavTab
import com.example.model.HomeVideoCategory
import com.example.model.VideoItem
import com.example.ui.FolderGroup
import com.example.ui.UpdateDownloadState
import com.example.ui.ZingUiState
import com.example.ui.components.HdBadge
import com.example.ui.components.HomeSliderVideoCard
import com.example.ui.components.LocalIsScrollBusy
import com.example.ui.components.ToastPill
import com.example.ui.components.VideoGridCard
import com.example.ui.components.ZingBottomNavBar
import com.example.ui.components.ZingLogoMark
import com.example.ui.theme.BannerBlue
import com.example.ui.theme.BannerNavy
import com.example.ui.theme.BannerViolet
import com.example.ui.theme.CardDark
import com.example.ui.theme.CardElevated
import com.example.ui.theme.CardSlate
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.GoldHdLight
import com.example.ui.theme.IndigoCore
import com.example.ui.theme.IndigoDeep
import com.example.ui.theme.MidnightTop
import com.example.ui.theme.ObsidianBase
import com.example.ui.theme.OutfitFontFamily
import com.example.ui.theme.PlusJakartaFontFamily
import com.example.ui.theme.SubtleStroke
import com.example.ui.theme.TextDim
import com.example.ui.theme.TextSlate
import com.example.ui.theme.TextWhite
import com.example.ui.theme.VioletBright
import com.example.ui.theme.VioletStroke
import java.io.File

@Composable
fun HomeScreen(
    uiState: ZingUiState,
    requiredPermission: String,
    onMediaPermissionPromptLaunched: () -> Unit,
    onMediaPermissionResult: (Boolean) -> Unit,
    onSyncDeviceVideos: () -> Unit,
    onRefreshVideos: () -> Unit,
    onCheckUpdatesIfDue: () -> Unit,
    onToggleSearch: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onSelectBottomTab: (BottomNavTab) -> Unit,
    onOpenFolder: (String) -> Unit,
    onCloseFolder: () -> Unit,
    onOpenSettings: () -> Unit,
    onCloseSettings: () -> Unit,
    onOpenVideo: (VideoItem) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onSetDefaultAspect: (AspectMode) -> Unit,
    onSetDefaultSpeed: (Float) -> Unit,
    onSetAutoPlayNext: (Boolean) -> Unit,
    onSetHwDecoder: (Boolean) -> Unit,
    onSetSubtitlesDefault: (Boolean) -> Unit,
    onSetGithubRepoSlug: (String) -> Unit,
    onSetAutoCheckUpdates: (Boolean) -> Unit,
    onCheckForUpdates: (String?) -> Unit,
    onStartUpdateDownload: () -> Unit,
    onDismissUpdatePopup: () -> Unit,
    onShowToast: (String) -> Unit
) {
    val context = LocalContext.current

    BackHandler(
        enabled = uiState.showSettingsDialog ||
            uiState.isSearchOpen ||
            (uiState.activeBottomTab == BottomNavTab.FOLDERS && uiState.selectedFolderName != null) ||
            uiState.activeBottomTab != BottomNavTab.HOME
    ) {
        when {
            uiState.showSettingsDialog -> onCloseSettings()
            uiState.isSearchOpen -> onToggleSearch()
            uiState.activeBottomTab == BottomNavTab.FOLDERS && uiState.selectedFolderName != null -> onCloseFolder()
            uiState.activeBottomTab != BottomNavTab.HOME -> onSelectBottomTab(BottomNavTab.HOME)
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        onMediaPermissionResult(granted)
    }

    // Automatic one-time permission prompt immediately on first launch
    LaunchedEffect(uiState.prefsLoaded) {
        if (!uiState.prefsLoaded) return@LaunchedEffect
        val alreadyGranted = ContextCompat.checkSelfPermission(
            context,
            requiredPermission
        ) == PackageManager.PERMISSION_GRANTED

        if (alreadyGranted) {
            onSyncDeviceVideos()
        } else if (!uiState.preferences.hasPromptedMediaPermission) {
            onMediaPermissionPromptLaunched()
            permissionLauncher.launch(requiredPermission)
        } else {
            onSyncDeviceVideos()
        }
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        if (uiState.prefsLoaded) {
            onSyncDeviceVideos()
            onCheckUpdatesIfDue()
        }
    }

    // Hoisted per-tab scroll states preserve exact scroll position across tabs and app switches.
    val homeListState = rememberLazyListState()
    val videosListState = rememberLazyListState()
    val foldersListState = rememberLazyListState()
    val settingsListState = rememberLazyListState()

    val backgroundBrush = remember {
        Brush.verticalGradient(
            colors = listOf(MidnightTop, Color(0xFF0D0B1E), ObsidianBase)
        )
    }

    val isSearching = uiState.searchQuery.isNotBlank()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(backgroundBrush)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
        ) {
            HomeTopBar(
                onToggleSearch = onToggleSearch,
                onRefreshVideos = onRefreshVideos,
                onOpenSettings = onOpenSettings,
                onShowDecoderStatus = {
                    val status = if (uiState.preferences.hardwareDecoderEnabled) "HW+ Active" else "Software"
                    onShowToast("Zing Player HD • $status")
                }
            )

            AnimatedVisibility(visible = uiState.isSearchOpen) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp)
                        .padding(bottom = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    SearchInputField(
                        query = uiState.searchQuery,
                        onQueryChange = onSearchQueryChange,
                        modifier = Modifier.widthIn(max = 900.dp)
                    )
                }
            }

            CompositionLocalProvider(
                LocalIsScrollBusy provides {
                    homeListState.isScrollInProgress ||
                        videosListState.isScrollInProgress ||
                        foldersListState.isScrollInProgress
                }
            ) {
                BoxWithConstraints(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    val containerWidth = maxWidth.coerceAtMost(900.dp)
                    val columns = if (maxWidth >= 600.dp) 4 else 3
                    val sliderCardWidth = if (maxWidth >= 600.dp) {
                        (containerWidth * 0.56f).coerceIn(340.dp, 420.dp)
                    } else {
                        (containerWidth * 0.93f).coerceAtLeast(240.dp)
                    }
                    val sliderThumbHeight = (sliderCardWidth * 9f / 16f).coerceIn(200.dp, 220.dp)

                    val contentWidthMod = Modifier
                        .widthIn(max = 900.dp)
                        .fillMaxSize()

                    when (uiState.activeBottomTab) {
                        BottomNavTab.HOME -> {
                            HomeTabContent(
                                listState = homeListState,
                                filteredVideos = uiState.filteredVideos,
                                shortVideos = uiState.shortVideos,
                                tvShowVideos = uiState.tvShowVideos,
                                movieVideos = uiState.movieVideos,
                                sliderCardWidth = sliderCardWidth,
                                sliderThumbHeight = sliderThumbHeight,
                                isScanning = uiState.isScanningDeviceMedia,
                                isSearching = isSearching,
                                onOpenVideo = onOpenVideo,
                                modifier = contentWidthMod
                            )
                        }
                        BottomNavTab.VIDEOS -> {
                            VideosTabContent(
                                listState = videosListState,
                                videos = uiState.filteredVideos,
                                isScanning = uiState.isScanningDeviceMedia,
                                isSearching = isSearching,
                                columns = columns,
                                favoriteIds = uiState.preferences.favoriteIds,
                                onOpenVideo = onOpenVideo,
                                onToggleFavorite = onToggleFavorite,
                                modifier = contentWidthMod
                            )
                        }
                        BottomNavTab.FOLDERS -> {
                            FoldersTabContent(
                                listState = foldersListState,
                                folderGroups = uiState.folderGroups,
                                selectedFolderName = uiState.selectedFolderName,
                                isScanning = uiState.isScanningDeviceMedia,
                                isSearching = isSearching,
                                columns = columns,
                                favoriteIds = uiState.preferences.favoriteIds,
                                onOpenFolder = onOpenFolder,
                                onCloseFolder = onCloseFolder,
                                onOpenVideo = onOpenVideo,
                                onToggleFavorite = onToggleFavorite,
                                modifier = contentWidthMod
                            )
                        }
                    }
                }
            }

            ZingBottomNavBar(
                activeTab = uiState.activeBottomTab,
                onSelectTab = onSelectBottomTab
            )
        }

        // Player Settings accessible cleanly via top 3-dot menu (removed from bottom bar)
        AnimatedVisibility(
            visible = uiState.showSettingsDialog,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            SettingsModalOverlay(
                listState = settingsListState,
                uiState = uiState,
                onClose = onCloseSettings,
                onSetDefaultAspect = onSetDefaultAspect,
                onSetDefaultSpeed = onSetDefaultSpeed,
                onSetAutoPlayNext = onSetAutoPlayNext,
                onSetHwDecoder = onSetHwDecoder,
                onSetSubtitlesDefault = onSetSubtitlesDefault,
                onSetGithubRepoSlug = onSetGithubRepoSlug,
                onSetAutoCheckUpdates = onSetAutoCheckUpdates,
                onCheckForUpdates = onCheckForUpdates
            )
        }

        // Small "App Update" popup when a newer GitHub release is found
        val availableRelease = uiState.availableUpdate
        AnimatedVisibility(
            visible = uiState.updatePopupVisible && availableRelease != null && !uiState.showSettingsDialog,
            enter = fadeIn() + slideInVertically { it / 2 },
            exit = fadeOut() + slideOutVertically { it / 2 },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = 16.dp)
                .padding(bottom = 86.dp)
        ) {
            if (availableRelease != null) {
                AppUpdatePopupCard(
                    release = availableRelease,
                    downloadState = uiState.updateDownloadState,
                    onTapDownload = onStartUpdateDownload,
                    onInstallApk = { apkPath ->
                        installDownloadedUpdate(
                            context = context,
                            release = availableRelease,
                            apkFilePath = apkPath,
                            onShowToast = onShowToast
                        )
                    },
                    onDismiss = onDismissUpdatePopup
                )
            }
        }

        ToastPill(
            message = uiState.toastMessage,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 84.dp)
        )
    }
}

private fun installDownloadedUpdate(
    context: Context,
    release: GitHubReleaseInfo,
    apkFilePath: String?,
    onShowToast: (String) -> Unit
) {
    if (!apkFilePath.isNullOrBlank()) {
        val apkFile = File(apkFilePath)
        if (apkFile.exists()) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                !context.packageManager.canRequestPackageInstalls()
            ) {
                onShowToast("Allow app installs from this source, then tap Install")
                val settingsIntent = Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:${context.packageName}")
                ).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                runCatching { context.startActivity(settingsIntent) }
                return
            }

            val apkUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                apkFile
            )
            val installIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(apkUri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val started = runCatching { context.startActivity(installIntent) }.isSuccess
            if (started) return
        }
    }

    val browserIntent = Intent(Intent.ACTION_VIEW, Uri.parse(release.htmlUrl)).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(browserIntent) }
}

@Composable
private fun AppUpdatePopupCard(
    release: GitHubReleaseInfo,
    downloadState: UpdateDownloadState,
    onTapDownload: () -> Unit,
    onInstallApk: (String?) -> Unit,
    onDismiss: () -> Unit
) {
    Column(
        modifier = Modifier
            .widthIn(max = 360.dp)
            .fillMaxWidth()
            .shadow(16.dp, RoundedCornerShape(16.dp))
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xF513162B))
            .border(1.dp, CyanAccent.copy(alpha = 0.55f), RoundedCornerShape(16.dp))
            .clickable(enabled = downloadState is UpdateDownloadState.Idle, onClick = onTapDownload)
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .testTag("app_update_popup"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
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
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(IndigoCore.copy(alpha = 0.25f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.SystemUpdate,
                        contentDescription = null,
                        tint = CyanAccent,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Column {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "App Update",
                            color = TextWhite,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(GoldHdLight)
                                .padding(horizontal = 5.dp, vertical = 1.dp)
                        ) {
                            Text(
                                text = release.tagName,
                                color = Color(0xFF130E26),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    }
                    Text(
                        text = when (downloadState) {
                            is UpdateDownloadState.Idle -> "Tap to download new GitHub release"
                            is UpdateDownloadState.Downloading -> "Downloading update... ${downloadState.progress}%"
                            is UpdateDownloadState.ReadyToInstall -> "Update ready • Tap Install to continue"
                        },
                        color = TextSlate,
                        fontSize = 11.5.sp
                    )
                }
            }

            IconButton(
                onClick = onDismiss,
                modifier = Modifier.size(28.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = "Dismiss update",
                    tint = TextSlate,
                    modifier = Modifier.size(16.dp)
                )
            }
        }

        when (downloadState) {
            is UpdateDownloadState.Idle -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(Brush.horizontalGradient(listOf(IndigoDeep, IndigoCore)))
                            .clickable(onClick = onTapDownload)
                            .padding(horizontal = 14.dp, vertical = 7.dp)
                            .testTag("app_update_download_button")
                    ) {
                        Text("Download Update", color = TextWhite, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
            is UpdateDownloadState.Downloading -> {
                LinearProgressIndicator(
                    progress = { (downloadState.progress / 100f).coerceIn(0f, 1f) },
                    color = CyanAccent,
                    trackColor = CardDark,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(999.dp))
                )
            }
            is UpdateDownloadState.ReadyToInstall -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(Brush.horizontalGradient(listOf(Color(0xFF0284C7), IndigoCore)))
                            .clickable { onInstallApk(downloadState.apkFilePath) }
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                            .testTag("app_update_install_button")
                    ) {
                        Text("Install", color = TextWhite, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeTopBar(
    onToggleSearch: () -> Unit,
    onRefreshVideos: () -> Unit,
    onOpenSettings: () -> Unit,
    onShowDecoderStatus: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ZingLogoMark(size = 28.dp)
            Text(
                text = stringResource(R.string.brand_zing_player),
                fontFamily = OutfitFontFamily,
                fontWeight = FontWeight.Black,
                fontStyle = FontStyle.Italic,
                fontSize = 21.sp,
                color = TextWhite,
                letterSpacing = (-0.4).sp
            )
            HdBadge()
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(
                onClick = onToggleSearch,
                modifier = Modifier.testTag("home_search_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.Search,
                    contentDescription = stringResource(R.string.cd_search),
                    tint = TextWhite
                )
            }

            Box {
                IconButton(
                    onClick = { menuExpanded = true },
                    modifier = Modifier.testTag("home_menu_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.MoreVert,
                        contentDescription = stringResource(R.string.cd_menu),
                        tint = TextWhite
                    )
                }

                if (menuExpanded) {
                    DropdownMenu(
                        expanded = true,
                        onDismissRequest = { menuExpanded = false },
                        containerColor = CardElevated
                    ) {
                        DropdownMenuItem(
                            text = { Text("Refresh Videos", color = TextWhite) },
                            leadingIcon = { Icon(Icons.Filled.Refresh, contentDescription = null, tint = CyanAccent) },
                            onClick = {
                                menuExpanded = false
                                onRefreshVideos()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Player Settings", color = TextWhite) },
                            leadingIcon = { Icon(Icons.Filled.Settings, contentDescription = null, tint = VioletBright) },
                            onClick = {
                                menuExpanded = false
                                onOpenSettings()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Decoder Status", color = TextWhite) },
                            leadingIcon = { Icon(Icons.Filled.Movie, contentDescription = null, tint = TextSlate) },
                            onClick = {
                                menuExpanded = false
                                onShowDecoderStatus()
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchInputField(
    query: String,
    onQueryChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFF12152B))
            .border(1.dp, VioletStroke, RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.Filled.Search,
            contentDescription = null,
            tint = TextDim,
            modifier = Modifier.size(16.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Box(modifier = Modifier.weight(1f)) {
            if (query.isEmpty()) {
                Text(
                    text = stringResource(R.string.search_hint),
                    color = TextDim,
                    fontSize = 12.sp
                )
            }
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                textStyle = TextStyle(
                    color = TextWhite,
                    fontSize = 12.5.sp,
                    fontFamily = PlusJakartaFontFamily
                ),
                cursorBrush = SolidColor(CyanAccent),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("search_input")
            )
        }
        if (query.isNotEmpty()) {
            Icon(
                imageVector = Icons.Filled.Close,
                contentDescription = "Clear search",
                tint = TextSlate,
                modifier = Modifier
                    .size(18.dp)
                    .clickable { onQueryChange("") }
            )
        }
    }
}

private fun LazyListScope.virtualizedVideoGridRows(
    keyPrefix: String,
    videos: List<VideoItem>,
    columns: Int,
    favoriteIds: Set<String>,
    onOpenVideo: (VideoItem) -> Unit,
    onToggleFavorite: (String) -> Unit
) {
    val rows = videos.chunked(columns)
    items(
        items = rows,
        key = { row -> "${keyPrefix}_${row.first().id}" },
        contentType = { "video_row" }
    ) { rowItems ->
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            rowItems.forEach { video ->
                VideoGridCard(
                    video = video,
                    isFavorite = favoriteIds.contains(video.id),
                    onPlay = { onOpenVideo(video) },
                    onToggleFavorite = { onToggleFavorite(video.id) },
                    modifier = Modifier.weight(1f)
                )
            }
            repeat(columns - rowItems.size) {
                Spacer(modifier = Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun HomeTabContent(
    listState: LazyListState,
    filteredVideos: List<VideoItem>,
    shortVideos: List<VideoItem>,
    tvShowVideos: List<VideoItem>,
    movieVideos: List<VideoItem>,
    sliderCardWidth: Dp,
    sliderThumbHeight: Dp,
    isScanning: Boolean,
    isSearching: Boolean,
    onOpenVideo: (VideoItem) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        state = listState,
        modifier = modifier.testTag("home_lazy_column"),
        contentPadding = PaddingValues(top = 6.dp, bottom = 22.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        if (!isSearching) {
            item(key = "home_hero_banner", contentType = "banner") {
                Box(modifier = Modifier.padding(horizontal = 14.dp)) {
                    HeroPromoBanner(
                        onClick = {
                            (shortVideos.firstOrNull()
                                ?: tvShowVideos.firstOrNull()
                                ?: movieVideos.firstOrNull()
                                ?: filteredVideos.firstOrNull())?.let(onOpenVideo)
                        }
                    )
                }
            }
        }

        if (isScanning && filteredVideos.isEmpty()) {
            item(key = "home_scanning", contentType = "status") {
                Box(modifier = Modifier.padding(horizontal = 14.dp)) {
                    ScanningVideosCard()
                }
            }
        } else if (filteredVideos.isEmpty()) {
            item(key = "home_empty", contentType = "status") {
                Box(modifier = Modifier.padding(horizontal = 14.dp)) {
                    EmptyVideosCard(
                        title = stringResource(R.string.empty_no_videos),
                        subtitle = if (isSearching) stringResource(R.string.empty_search) else null
                    )
                }
            }
        } else {
            item(key = "home_cat_short", contentType = "category_slider") {
                HomeCategorySliderSection(
                    category = HomeVideoCategory.SHORT_VIDEOS,
                    title = stringResource(R.string.section_short_videos),
                    videos = shortVideos,
                    cardWidth = sliderCardWidth,
                    thumbHeight = sliderThumbHeight,
                    onOpenVideo = onOpenVideo
                )
            }

            item(key = "home_cat_tv", contentType = "category_slider") {
                HomeCategorySliderSection(
                    category = HomeVideoCategory.TV_SHOWS,
                    title = stringResource(R.string.section_tv_shows),
                    videos = tvShowVideos,
                    cardWidth = sliderCardWidth,
                    thumbHeight = sliderThumbHeight,
                    onOpenVideo = onOpenVideo
                )
            }

            item(key = "home_cat_movies", contentType = "category_slider") {
                HomeCategorySliderSection(
                    category = HomeVideoCategory.MOVIES,
                    title = stringResource(R.string.section_movies),
                    videos = movieVideos,
                    cardWidth = sliderCardWidth,
                    thumbHeight = sliderThumbHeight,
                    onOpenVideo = onOpenVideo
                )
            }
        }
    }
}

@Composable
private fun HomeCategorySliderSection(
    category: HomeVideoCategory,
    title: String,
    videos: List<VideoItem>,
    cardWidth: Dp,
    thumbHeight: Dp,
    onOpenVideo: (VideoItem) -> Unit
) {
    val rowState = rememberLazyListState()
    val parentBusy = LocalIsScrollBusy.current

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("home_category_${category.name.lowercase()}"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold,
            color = TextWhite,
            modifier = Modifier.padding(horizontal = 14.dp)
        )

        if (videos.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(CardSlate)
                    .border(1.dp, SubtleStroke, RoundedCornerShape(14.dp))
                    .padding(horizontal = 16.dp, vertical = 18.dp)
                    .testTag("empty_category_${category.name.lowercase()}"),
                contentAlignment = Alignment.CenterStart
            ) {
                Text(
                    text = "No $title detected",
                    color = TextDim,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        } else {
            CompositionLocalProvider(
                LocalIsScrollBusy provides { parentBusy() || rowState.isScrollInProgress }
            ) {
                LazyRow(
                    state = rowState,
                    contentPadding = PaddingValues(horizontal = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("home_slider_row_${category.name.lowercase()}")
                ) {
                    items(
                        items = videos,
                        key = { "${category.name}_${it.id}" },
                        contentType = { "home_slider_card" }
                    ) { video ->
                        HomeSliderVideoCard(
                            video = video,
                            cardWidth = cardWidth,
                            thumbHeight = thumbHeight,
                            onPlay = { onOpenVideo(video) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun VideosTabContent(
    listState: LazyListState,
    videos: List<VideoItem>,
    isScanning: Boolean,
    isSearching: Boolean,
    columns: Int,
    favoriteIds: Set<String>,
    onOpenVideo: (VideoItem) -> Unit,
    onToggleFavorite: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        state = listState,
        modifier = modifier.testTag("videos_lazy_column"),
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "videos_hdr", contentType = "header") {
            Text(
                text = "All Videos (${videos.size})",
                style = MaterialTheme.typography.titleMedium,
                color = TextWhite
            )
        }
        if (isScanning && videos.isEmpty()) {
            item(key = "videos_scanning", contentType = "status") {
                ScanningVideosCard()
            }
        } else if (videos.isEmpty()) {
            item(key = "videos_empty", contentType = "status") {
                EmptyVideosCard(
                    title = stringResource(R.string.empty_no_videos),
                    subtitle = if (isSearching) stringResource(R.string.empty_search) else null
                )
            }
        } else {
            virtualizedVideoGridRows(
                keyPrefix = "videos_grid",
                videos = videos,
                columns = columns,
                favoriteIds = favoriteIds,
                onOpenVideo = onOpenVideo,
                onToggleFavorite = onToggleFavorite
            )
        }
    }
}

@Composable
private fun FoldersTabContent(
    listState: LazyListState,
    folderGroups: List<FolderGroup>,
    selectedFolderName: String?,
    isScanning: Boolean,
    isSearching: Boolean,
    columns: Int,
    favoriteIds: Set<String>,
    onOpenFolder: (String) -> Unit,
    onCloseFolder: () -> Unit,
    onOpenVideo: (VideoItem) -> Unit,
    onToggleFavorite: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val activeFolder = remember(folderGroups, selectedFolderName) {
        selectedFolderName?.let { name -> folderGroups.firstOrNull { it.name == name } }
    }

    if (activeFolder != null) {
        val folderVideosState = rememberLazyListState()
        LazyColumn(
            state = folderVideosState,
            modifier = modifier.testTag("folder_detail_lazy_column"),
            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "folder_detail_hdr", contentType = "header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    IconButton(
                        onClick = onCloseFolder,
                        modifier = Modifier.testTag("folder_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back to folders",
                            tint = TextWhite
                        )
                    }
                    Icon(
                        imageVector = Icons.Filled.Folder,
                        contentDescription = null,
                        tint = CyanAccent,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "${activeFolder.name} (${activeFolder.videos.size})",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextWhite
                    )
                }
            }
            virtualizedVideoGridRows(
                keyPrefix = "folder_detail_${activeFolder.name}",
                videos = activeFolder.videos,
                columns = columns,
                favoriteIds = favoriteIds,
                onOpenVideo = onOpenVideo,
                onToggleFavorite = onToggleFavorite
            )
        }
    } else {
        LazyColumn(
            state = listState,
            modifier = modifier.testTag("folders_lazy_column"),
            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item(key = "folders_hdr", contentType = "header") {
                Text(
                    text = "Folders (${folderGroups.size})",
                    style = MaterialTheme.typography.titleMedium,
                    color = TextWhite,
                    modifier = Modifier.padding(bottom = 2.dp)
                )
            }
            if (isScanning && folderGroups.isEmpty()) {
                item(key = "folders_scanning", contentType = "status") {
                    ScanningVideosCard()
                }
            } else if (folderGroups.isEmpty()) {
                item(key = "folders_empty", contentType = "status") {
                    EmptyVideosCard(
                        title = stringResource(R.string.empty_no_videos),
                        subtitle = if (isSearching) stringResource(R.string.empty_search) else null
                    )
                }
            } else {
                items(
                    items = folderGroups,
                    key = { "folder_item_${it.name}" },
                    contentType = { "folder_card" }
                ) { group ->
                    FolderItemCard(
                        group = group,
                        onClick = { onOpenFolder(group.name) }
                    )
                }
            }
        }
    }
}

@Composable
private fun FolderItemCard(
    group: FolderGroup,
    onClick: () -> Unit
) {
    val countLabel = if (group.videos.size == 1) "1 video" else "${group.videos.size} videos"
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(14.dp))
            .background(CardSlate)
            .border(1.dp, SubtleStroke, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 14.dp)
            .testTag("folder_card_${group.name}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.weight(1f)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(IndigoCore.copy(alpha = 0.22f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.Folder,
                    contentDescription = null,
                    tint = CyanAccent,
                    modifier = Modifier.size(22.dp)
                )
            }
            Column {
                Text(
                    text = group.name,
                    color = TextWhite,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                )
                Text(
                    text = countLabel,
                    color = TextSlate,
                    fontSize = 12.sp
                )
            }
        }

        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = "Open folder",
            tint = TextSlate
        )
    }
}

@Composable
private fun HeroPromoBanner(onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(118.dp)
            .shadow(14.dp, RoundedCornerShape(16.dp), ambientColor = BannerBlue, spotColor = BannerBlue)
            .clip(RoundedCornerShape(16.dp))
            .border(1.dp, Color(0x5938BDF8), RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .testTag("hero_promo_banner")
    ) {
        Image(
            painter = painterResource(id = R.drawable.img_hero_banner),
            contentDescription = stringResource(R.string.brand_zing_player),
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(
                            BannerNavy.copy(alpha = 0.88f),
                            BannerBlue.copy(alpha = 0.45f),
                            BannerViolet.copy(alpha = 0.30f)
                        )
                    )
                )
        )

        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ZingLogoMark(size = 38.dp)
            Spacer(modifier = Modifier.width(12.dp))
            Column {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Text(
                        text = stringResource(R.string.brand_zing_player),
                        fontFamily = OutfitFontFamily,
                        fontWeight = FontWeight.Black,
                        fontStyle = FontStyle.Italic,
                        fontSize = 19.sp,
                        color = TextWhite
                    )
                    HdBadge()
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.hero_subtitle),
                    color = Color(0xFFDBEAFE),
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}

@Composable
private fun ScanningVideosCard() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(CardSlate)
            .border(1.dp, SubtleStroke, RoundedCornerShape(16.dp))
            .padding(20.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        CircularProgressIndicator(
            color = CyanAccent,
            strokeWidth = 2.5.dp,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text("Loading videos...", color = TextWhite, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun EmptyVideosCard(
    title: String,
    subtitle: String? = null
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(CardSlate)
            .border(1.dp, SubtleStroke, RoundedCornerShape(16.dp))
            .padding(vertical = 32.dp, horizontal = 24.dp)
            .testTag("empty_no_videos"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = Icons.Filled.VideoLibrary,
            contentDescription = null,
            tint = TextSlate,
            modifier = Modifier.size(34.dp)
        )
        Text(
            text = title,
            color = TextWhite,
            fontWeight = FontWeight.Bold,
            fontSize = 15.sp
        )
        if (!subtitle.isNullOrBlank()) {
            Text(
                text = subtitle,
                color = TextDim,
                fontSize = 12.sp
            )
        }
    }
}

@Composable
private fun SettingsModalOverlay(
    listState: LazyListState,
    uiState: ZingUiState,
    onClose: () -> Unit,
    onSetDefaultAspect: (AspectMode) -> Unit,
    onSetDefaultSpeed: (Float) -> Unit,
    onSetAutoPlayNext: (Boolean) -> Unit,
    onSetHwDecoder: (Boolean) -> Unit,
    onSetSubtitlesDefault: (Boolean) -> Unit,
    onSetGithubRepoSlug: (String) -> Unit,
    onSetAutoCheckUpdates: (Boolean) -> Unit,
    onCheckForUpdates: (String?) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBase.copy(alpha = 0.98f))
            .statusBarsPadding()
            .navigationBarsPadding()
            .testTag("settings_modal_overlay"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier
                .widthIn(max = 900.dp)
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                IconButton(
                    onClick = onClose,
                    modifier = Modifier.testTag("settings_close_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Close Settings",
                        tint = TextWhite
                    )
                }
                Text(
                    text = "Player Settings",
                    style = MaterialTheme.typography.titleMedium,
                    color = TextWhite
                )
            }
        }

        SettingsContent(
            listState = listState,
            uiState = uiState,
            onSetDefaultAspect = onSetDefaultAspect,
            onSetDefaultSpeed = onSetDefaultSpeed,
            onSetAutoPlayNext = onSetAutoPlayNext,
            onSetHwDecoder = onSetHwDecoder,
            onSetSubtitlesDefault = onSetSubtitlesDefault,
            onSetGithubRepoSlug = onSetGithubRepoSlug,
            onSetAutoCheckUpdates = onSetAutoCheckUpdates,
            onCheckForUpdates = onCheckForUpdates,
            modifier = Modifier
                .widthIn(max = 900.dp)
                .fillMaxSize()
        )
    }
}

@Composable
private fun SettingsContent(
    listState: LazyListState,
    uiState: ZingUiState,
    onSetDefaultAspect: (AspectMode) -> Unit,
    onSetDefaultSpeed: (Float) -> Unit,
    onSetAutoPlayNext: (Boolean) -> Unit,
    onSetHwDecoder: (Boolean) -> Unit,
    onSetSubtitlesDefault: (Boolean) -> Unit,
    onSetGithubRepoSlug: (String) -> Unit,
    onSetAutoCheckUpdates: (Boolean) -> Unit,
    onCheckForUpdates: (String?) -> Unit,
    modifier: Modifier = Modifier
) {
    val prefs = uiState.preferences
    var repoText by remember(prefs.githubRepoSlug) { mutableStateOf(prefs.githubRepoSlug) }

    LazyColumn(
        state = listState,
        modifier = modifier,
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "settings_aspect") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(CardSlate)
                    .border(1.dp, SubtleStroke, RoundedCornerShape(14.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Default Aspect Ratio", color = TextWhite, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AspectMode.entries.forEach { mode ->
                        val selected = prefs.defaultAspectMode == mode
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (selected) IndigoCore else CardDark)
                                .border(1.dp, if (selected) CyanAccent else SubtleStroke, RoundedCornerShape(10.dp))
                                .clickable { onSetDefaultAspect(mode) },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(mode.label, color = TextWhite, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }

        item(key = "settings_speed") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(CardSlate)
                    .border(1.dp, SubtleStroke, RoundedCornerShape(14.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Default Playback Speed", color = TextWhite, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    uiState.speedOptions.forEach { speed ->
                        val selected = prefs.defaultPlaybackSpeed == speed
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (selected) VioletBright else CardDark)
                                .border(1.dp, SubtleStroke, RoundedCornerShape(10.dp))
                                .clickable { onSetDefaultSpeed(speed) },
                            contentAlignment = Alignment.Center
                        ) {
                            Text("${speed}x", color = TextWhite, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }

        item(key = "settings_autoplay") {
            SettingsToggleRow(
                title = "Auto-Play Next Video",
                subtitle = "Continue seamlessly through videos",
                checked = prefs.autoPlayNext,
                onCheckedChange = onSetAutoPlayNext
            )
        }
        item(key = "settings_hw") {
            SettingsToggleRow(
                title = "HW+ Hardware Acceleration",
                subtitle = "Use MediaCodec hardware video decoding",
                checked = prefs.hardwareDecoderEnabled,
                onCheckedChange = onSetHwDecoder
            )
        }
        item(key = "settings_cc") {
            SettingsToggleRow(
                title = "Subtitles Enabled by Default",
                subtitle = "Automatically display CC banner on start",
                checked = prefs.subtitlesDefaultOn,
                onCheckedChange = onSetSubtitlesDefault
            )
        }

        item(key = "settings_github") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(CardSlate)
                    .border(1.dp, SubtleStroke, RoundedCornerShape(14.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("GitHub Auto-Update", color = TextWhite, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    Text("v${BuildConfig.VERSION_NAME}", color = CyanAccent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }

                SettingsToggleRow(
                    title = "Auto-check for updates",
                    subtitle = "Automatically notify when a new release is posted",
                    checked = prefs.autoCheckUpdates,
                    onCheckedChange = onSetAutoCheckUpdates
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(CardDark)
                        .border(1.dp, SubtleStroke, RoundedCornerShape(10.dp))
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    BasicTextField(
                        value = repoText,
                        onValueChange = { repoText = it },
                        singleLine = true,
                        textStyle = TextStyle(
                            color = TextWhite,
                            fontSize = 12.sp,
                            fontFamily = PlusJakartaFontFamily
                        ),
                        cursorBrush = SolidColor(CyanAccent),
                        modifier = Modifier.weight(1f)
                    )
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(IndigoCore)
                            .clickable {
                                onSetGithubRepoSlug(repoText)
                                onCheckForUpdates(repoText)
                            }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = if (uiState.isCheckingUpdates) "Checking..." else "Check",
                            color = TextWhite,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                uiState.updateCheckStatus?.let { status ->
                    Text(status, color = TextSlate, fontSize = 11.5.sp)
                }
            }
        }
    }
}

@Composable
private fun SettingsToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(CardSlate)
            .border(1.dp, SubtleStroke, RoundedCornerShape(14.dp))
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = TextWhite, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            Text(subtitle, color = TextDim, fontSize = 12.sp)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = TextWhite,
                checkedTrackColor = VioletBright,
                uncheckedThumbColor = TextSlate,
                uncheckedTrackColor = CardDark
            )
        )
    }
}
