package com.example.ui.screens

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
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
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.RestoreFromTrash
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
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
import com.example.data.UserPreferences
import com.example.data.VideoDownloadManager
import com.example.model.AspectMode
import com.example.model.BottomNavTab
import com.example.model.HomeVideoCategory
import com.example.model.SelectionClipboardMode
import com.example.model.VideoItem
import com.example.model.ZingTvBreakPromoCampaign
import com.example.model.ZingTvBroadcastSnapshot
import com.example.model.ZingTvScheduledSlot
import com.example.model.ZingTvScheduler
import com.example.model.formatDurationClock
import com.example.ott.OttAppId
import com.example.ott.OttAppInstallState
import com.example.ott.OttAppManager
import java.util.TimeZone
import com.example.ui.ActiveDownloadItem
import com.example.ui.CompletedDownloadItem
import com.example.ui.FolderGroup
import com.example.ui.UpdateDownloadState
import com.example.ui.ZingUiState
import com.example.ui.components.HdBadge
import com.example.ui.components.HomeSliderVideoCard
import com.example.ui.components.LargeFeedVideoCard
import com.example.ui.components.LocalIsScrollBusy
import com.example.ui.components.ToastPill
import com.example.ui.components.ZingBottomNavBar
import com.example.ui.components.ZingLogoMark
import com.example.ui.components.rememberZingScreenProfile
import com.example.ui.remote.RemoteControlUiState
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    uiState: ZingUiState,
    requiredPermission: String,
    onMediaPermissionPromptLaunched: () -> Unit,
    onMediaPermissionResult: (Boolean) -> Unit,
    onSyncDeviceVideos: () -> Unit,
    onRefreshVideos: () -> Unit,
    onPullToRefresh: () -> Unit = onRefreshVideos,
    onCheckUpdatesIfDue: () -> Unit,
    onToggleSearch: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onSelectBottomTab: (BottomNavTab) -> Unit,
    onOpenShorts: () -> Unit,
    onOpenZingTv: () -> Unit = {},
    onOpenZingKids: () -> Unit = {},
    onOpenOttApp: (OttAppId) -> Unit = {},
    onRefreshOttInstallStates: () -> Unit = {},
    onOpenHomeCategory: (HomeVideoCategory) -> Unit,
    onCloseHomeCategory: () -> Unit,
    onOpenFolder: (String) -> Unit,
    onCloseFolder: () -> Unit,
    onOpenSettings: () -> Unit,
    onCloseSettings: () -> Unit,
    onOpenTvChannelSchedule: () -> Unit = {},
    onCloseTvChannelSchedule: () -> Unit = {},
    onImportGalleryVideoForSchedule: (Uri, (VideoItem) -> Unit) -> Unit = { _, _ -> },
    onScheduleCustomZingTvVideo: (VideoItem, Long, Boolean) -> ZingTvScheduledSlot? = { _, _, _ -> null },
    onRemoveScheduledZingTvSlot: (String) -> Unit = {},
    onScheduleBreakPromo: (VideoItem, Int) -> ZingTvBreakPromoCampaign? = { _, _ -> null },
    onClearBreakPromo: () -> Unit = {},
    zingTvNowEpochMsProvider: () -> Long = { System.currentTimeMillis() },
    zingTvTimeZone: TimeZone = TimeZone.getDefault(),
    onOpenYouTube: () -> Unit = {},
    onOpenTikTok: () -> Unit = {},
    onOpenDownloader: () -> Unit,
    onCloseDownloader: () -> Unit,
    onOpenDownloads: () -> Unit = {},
    onCloseDownloads: () -> Unit = {},
    onCancelDownload: (String) -> Unit = {},
    onPauseDownload: (String) -> Unit = {},
    onResumeDownload: (String) -> Unit = {},
    onRetryDownload: (String) -> Unit = {},
    onToggleDownloadSettings: () -> Unit = {},
    onSelectCustomDownloadFolder: (Uri?) -> Unit = {},
    onClearCustomDownloadFolder: () -> Unit = {},
    onSetAllowWifiDownload: (Boolean) -> Unit = {},
    onSetAllowMobileDataDownload: (Boolean) -> Unit = {},
    onSetMaxConcurrentDownloads: (Int) -> Unit = {},
    onStartVideoDownload: (String, String) -> Unit,
    onPlayLastDownloaded: () -> Unit = {},
    onOpenLastDownloadedFolder: () -> Unit = {},
    onPlayCompletedDownload: (CompletedDownloadItem) -> Unit = {},
    onRemoveCompletedDownload: (String) -> Unit = {},
    onClearCompletedDownloads: () -> Unit = {},
    onConfirmResumePlayback: () -> Unit,
    onCancelResumePlayback: () -> Unit,
    onDismissResumePrompt: () -> Unit,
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
    onShowToast: (String) -> Unit,
    onToggleVideoSelection: (String) -> Unit = {},
    onClearVideoSelection: () -> Unit = {},
    onCopySelectedVideos: () -> Unit = {},
    onCutSelectedVideos: () -> Unit = {},
    onPasteClipboardVideos: () -> Unit = {},
    onCancelClipboardOperation: () -> Unit = {},
    onRequestDeleteSelected: () -> Unit = {},
    onConfirmDeleteSelected: () -> Unit = {},
    onCancelDeleteSelected: () -> Unit = {},
    onSystemDeleteResult: (Boolean) -> Unit = {},
    onOpenDeletedVideos: () -> Unit = {},
    onCloseDeletedVideos: () -> Unit = {},
    onToggleDeletedSearch: () -> Unit = {},
    onDeletedSearchQueryChange: (String) -> Unit = {},
    onToggleSingleDeletedSelection: (String) -> Unit = {},
    onClearSingleDeletedSelection: () -> Unit = {},
    onRecoverSingleDeleted: (String) -> Unit = {},
    onRecoverAllDeleted: () -> Unit = {},
    onPermanentlyRemoveSingleDeleted: (String) -> Unit = {},
    onClearAllDeleted: () -> Unit = {},
    remoteUiState: RemoteControlUiState = RemoteControlUiState()
) {
    val context = LocalContext.current
    val screenProfile = rememberZingScreenProfile()

    val deleteSenderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        onSystemDeleteResult(result.resultCode == Activity.RESULT_OK)
    }

    LaunchedEffect(uiState.pendingSystemDeleteRequest?.requestId) {
        val pending = uiState.pendingSystemDeleteRequest ?: return@LaunchedEffect
        if (!pending.fromShorts) {
            runCatching {
                deleteSenderLauncher.launch(
                    IntentSenderRequest.Builder(pending.intentSender).build()
                )
            }.onFailure {
                onSystemDeleteResult(false)
            }
        }
    }

    BackHandler(
        enabled = uiState.resumePromptVideo != null ||
            uiState.showDeleteSelectedDialog ||
            uiState.showDownloadsDialog ||
            uiState.showDownloaderDialog ||
            uiState.showSettingsDialog ||
            uiState.showTvChannelScheduleDialog ||
            uiState.showDeletedVideosScreen ||
            uiState.selectedVideoIds.isNotEmpty() ||
            uiState.isSearchOpen ||
            (uiState.activeBottomTab == BottomNavTab.HOME && uiState.selectedHomeCategory != null) ||
            (uiState.activeBottomTab == BottomNavTab.FOLDERS && uiState.selectedFolderName != null) ||
            uiState.activeBottomTab != BottomNavTab.HOME
    ) {
        when {
            uiState.resumePromptVideo != null -> onDismissResumePrompt()
            uiState.showDeleteSelectedDialog -> onCancelDeleteSelected()
            uiState.showDownloadsDialog -> onCloseDownloads()
            uiState.showDownloaderDialog -> onCloseDownloader()
            uiState.showTvChannelScheduleDialog -> onCloseTvChannelSchedule()
            uiState.showSettingsDialog -> onCloseSettings()
            uiState.showDeletedVideosScreen -> {
                when {
                    uiState.selectedDeletedVideoId != null -> onClearSingleDeletedSelection()
                    uiState.isDeletedSearchOpen -> onToggleDeletedSearch()
                    else -> onCloseDeletedVideos()
                }
            }
            uiState.selectedVideoIds.isNotEmpty() -> onClearVideoSelection()
            uiState.isSearchOpen -> onToggleSearch()
            uiState.activeBottomTab == BottomNavTab.HOME && uiState.selectedHomeCategory != null -> onCloseHomeCategory()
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
            onRefreshOttInstallStates()
            onSyncDeviceVideos()
            onCheckUpdatesIfDue()
        }
    }

    // Hoisted per-tab scroll states preserve exact scroll position across tabs and app switches.
    val homeListState = rememberLazyListState()
    val videosListState = rememberLazyListState()
    val foldersListState = rememberLazyListState()
    val settingsListState = rememberLazyListState()
    val deletedListState = rememberLazyListState()

    LaunchedEffect(
        remoteUiState.isRemoteModeActive,
        remoteUiState.isFocusInPageContent,
        remoteUiState.pageFocusIndex,
        uiState.activeBottomTab
    ) {
        if (remoteUiState.isRemoteModeActive && remoteUiState.isFocusInPageContent) {
            when (uiState.activeBottomTab) {
                BottomNavTab.HOME -> {
                    val target = (remoteUiState.pageFocusIndex + 1).coerceAtLeast(0)
                    runCatching { homeListState.animateScrollToItem(target.coerceAtMost(5)) }
                }
                BottomNavTab.VIDEOS -> {
                    runCatching { videosListState.animateScrollToItem(remoteUiState.pageFocusIndex.coerceAtLeast(0)) }
                }
                BottomNavTab.FOLDERS -> {
                    if (uiState.selectedFolderName == null) {
                        runCatching { foldersListState.animateScrollToItem(remoteUiState.pageFocusIndex.coerceAtLeast(0)) }
                    }
                }
                BottomNavTab.SHORTS -> Unit
            }
        }
    }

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
                selectedCount = uiState.selectedVideoIds.size,
                deletedCount = uiState.deletedVideos.size,
                activeDownloadsCount = uiState.activeDownloads.size,
                onClearSelection = onClearVideoSelection,
                onRequestDeleteSelected = onRequestDeleteSelected,
                onToggleSearch = onToggleSearch,
                onRefreshVideos = onRefreshVideos,
                onOpenYouTube = onOpenYouTube,
                onOpenTikTok = onOpenTikTok,
                onOpenDownloads = onOpenDownloads,
                onOpenDownloader = onOpenDownloader,
                onOpenDeletedVideos = onOpenDeletedVideos,
                onOpenSettings = onOpenSettings,
                onOpenTvChannelSchedule = onOpenTvChannelSchedule,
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
                        foldersListState.isScrollInProgress ||
                        deletedListState.isScrollInProgress
                }
            ) {
                BoxWithConstraints(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    val containerWidth = maxWidth.coerceAtMost(screenProfile.maxContentWidth)
                    val sliderCardWidth = if (maxWidth >= 600.dp) {
                        (containerWidth * 0.44f).coerceIn(320.dp, 420.dp)
                    } else {
                        (containerWidth * 0.93f).coerceAtLeast(240.dp)
                    }
                    val sliderThumbHeight = (sliderCardWidth * 9f / 16f).coerceIn(190.dp, 220.dp)

                    val feedCardWidth = if (maxWidth >= 600.dp) {
                        (containerWidth * 0.68f).coerceIn(420.dp, 600.dp)
                    } else {
                        (containerWidth - 28.dp).coerceAtLeast(240.dp)
                    }
                    val feedThumbHeight = if (maxWidth >= 600.dp) {
                        (feedCardWidth * 9f / 16f).coerceIn(220.dp, 300.dp)
                    } else {
                        (feedCardWidth * 9f / 16f).coerceIn(200.dp, 220.dp)
                    }

                    val contentWidthMod = Modifier
                        .widthIn(max = screenProfile.maxContentWidth)
                        .fillMaxSize()

                    val handleCardTap: (VideoItem) -> Unit = { video ->
                        if (uiState.selectedVideoIds.isNotEmpty()) {
                            onToggleVideoSelection(video.id)
                        } else {
                            onOpenVideo(video)
                        }
                    }

                    when (uiState.activeBottomTab) {
                        BottomNavTab.HOME, BottomNavTab.SHORTS -> {
                            val pullRefreshState = rememberPullToRefreshState()
                            PullToRefreshBox(
                                isRefreshing = uiState.isRefreshingHome,
                                onRefresh = onPullToRefresh,
                                state = pullRefreshState,
                                modifier = contentWidthMod.testTag("home_pull_to_refresh"),
                                indicator = {
                                    PullToRefreshDefaults.Indicator(
                                        state = pullRefreshState,
                                        isRefreshing = uiState.isRefreshingHome,
                                        containerColor = CardElevated,
                                        color = CyanAccent,
                                        modifier = Modifier
                                            .align(Alignment.TopCenter)
                                            .testTag("home_refresh_indicator")
                                    )
                                }
                            ) {
                                HomeTabContent(
                                    listState = homeListState,
                                    filteredVideos = uiState.filteredVideos,
                                    shortVideos = uiState.shortVideos,
                                    tvShowVideos = uiState.tvShowVideos,
                                    movieVideos = uiState.movieVideos,
                                    zingTvSnapshot = uiState.zingTvSnapshot,
                                    tvLibraryCount = uiState.zingTvLibrary.tvShows.size,
                                    movieLibraryCount = uiState.zingTvLibrary.movies.size,
                                    zingKidsSnapshot = uiState.zingKidsSnapshot,
                                    zingKidsSeriesName = uiState.zingKidsSeriesName,
                                    zingKidsIsLoading = uiState.zingKidsIsLoading,
                                    ottAppInstallStates = uiState.ottAppInstallStates,
                                    selectedCategory = uiState.selectedHomeCategory,
                                    selectedVideoIds = uiState.selectedVideoIds,
                                    sliderCardWidth = sliderCardWidth,
                                    sliderThumbHeight = sliderThumbHeight,
                                    feedCardWidth = feedCardWidth,
                                    feedThumbHeight = feedThumbHeight,
                                    isScanning = uiState.isScanningDeviceMedia,
                                    isSearching = isSearching,
                                    remoteUiState = remoteUiState,
                                    onOpenZingTv = onOpenZingTv,
                                    onOpenZingKids = onOpenZingKids,
                                    onOpenOttApp = onOpenOttApp,
                                    onOpenCategory = onOpenHomeCategory,
                                    onCloseCategory = onCloseHomeCategory,
                                    onOpenVideo = handleCardTap,
                                    onLongClickVideo = { video -> onToggleVideoSelection(video.id) },
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }
                        BottomNavTab.VIDEOS -> {
                            VideosTabContent(
                                listState = videosListState,
                                videos = uiState.filteredVideos,
                                selectedVideoIds = uiState.selectedVideoIds,
                                feedCardWidth = feedCardWidth,
                                feedThumbHeight = feedThumbHeight,
                                isScanning = uiState.isScanningDeviceMedia,
                                isSearching = isSearching,
                                remoteFocusedIndex = if (remoteUiState.isRemoteModeActive && remoteUiState.isFocusInPageContent) {
                                    remoteUiState.pageFocusIndex
                                } else {
                                    -1
                                },
                                onOpenVideo = handleCardTap,
                                onLongClickVideo = { video -> onToggleVideoSelection(video.id) },
                                modifier = contentWidthMod
                            )
                        }
                        BottomNavTab.FOLDERS -> {
                            FoldersTabContent(
                                listState = foldersListState,
                                folderGroups = uiState.folderGroups,
                                selectedFolderName = uiState.selectedFolderName,
                                selectedVideoIds = uiState.selectedVideoIds,
                                feedCardWidth = feedCardWidth,
                                feedThumbHeight = feedThumbHeight,
                                isScanning = uiState.isScanningDeviceMedia,
                                isSearching = isSearching,
                                remoteFocusedIndex = if (remoteUiState.isRemoteModeActive && remoteUiState.isFocusInPageContent) {
                                    remoteUiState.pageFocusIndex
                                } else {
                                    -1
                                },
                                onOpenFolder = onOpenFolder,
                                onCloseFolder = onCloseFolder,
                                onOpenVideo = handleCardTap,
                                onLongClickVideo = { video -> onToggleVideoSelection(video.id) },
                                modifier = contentWidthMod
                            )
                        }
                    }
                }
            }

            // Selection Copy & Cut bar above BottomNavBar
            AnimatedVisibility(
                visible = uiState.selectedVideoIds.isNotEmpty()
            ) {
                SelectionClipboardActionBar(
                    selectedCount = uiState.selectedVideoIds.size,
                    onCopy = onCopySelectedVideos,
                    onCut = onCutSelectedVideos
                )
            }

            // Persistent Paste & Cancel bar across folder navigation
            AnimatedVisibility(
                visible = uiState.selectedVideoIds.isEmpty() &&
                    uiState.clipboardMode != null &&
                    uiState.clipboardVideos.isNotEmpty()
            ) {
                val mode = uiState.clipboardMode ?: SelectionClipboardMode.COPY
                PersistentClipboardPasteBar(
                    mode = mode,
                    count = uiState.clipboardVideos.size,
                    targetFolderName = if (uiState.activeBottomTab == BottomNavTab.FOLDERS) {
                        uiState.selectedFolderName
                    } else {
                        null
                    },
                    isBusy = uiState.isTransferringVideos,
                    onPaste = onPasteClipboardVideos,
                    onCancel = onCancelClipboardOperation
                )
            }

            ZingBottomNavBar(
                activeTab = uiState.activeBottomTab,
                onSelectTab = { tab ->
                    if (tab == BottomNavTab.SHORTS) {
                        onOpenShorts()
                    } else {
                        onSelectBottomTab(tab)
                    }
                }
            )
        }

        // Deleted Videos recovery modal screen accessible via top 3-dot menu
        AnimatedVisibility(
            visible = uiState.showDeletedVideosScreen,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            DeletedVideosOverlay(
                listState = deletedListState,
                uiState = uiState,
                onClose = onCloseDeletedVideos,
                onToggleSearch = onToggleDeletedSearch,
                onSearchQueryChange = onDeletedSearchQueryChange,
                onToggleSingleSelection = onToggleSingleDeletedSelection,
                onClearSingleSelection = onClearSingleDeletedSelection,
                onRecoverSingle = onRecoverSingleDeleted,
                onRecoverAll = onRecoverAllDeleted,
                onRemoveSingle = onPermanentlyRemoveSingleDeleted,
                onClearAll = onClearAllDeleted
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
                onOpenTvChannelSchedule = onOpenTvChannelSchedule,
                onSetDefaultAspect = onSetDefaultAspect,
                onSetDefaultSpeed = onSetDefaultSpeed,
                onSetAutoPlayNext = onSetAutoPlayNext,
                onSetHwDecoder = onSetHwDecoder,
                onSetSubtitlesDefault = onSetSubtitlesDefault,
                onSetGithubRepoSlug = onSetGithubRepoSlug,
                onSetAutoCheckUpdates = onSetAutoCheckUpdates,
                onCheckForUpdates = onCheckForUpdates,
                onSelectCustomDownloadFolder = onSelectCustomDownloadFolder,
                onClearCustomDownloadFolder = onClearCustomDownloadFolder,
                onSetAllowWifiDownload = onSetAllowWifiDownload,
                onSetAllowMobileDataDownload = onSetAllowMobileDataDownload,
                onSetMaxConcurrentDownloads = onSetMaxConcurrentDownloads
            )
        }

        // TV Channel Schedule modal (accessible from 3-line menu or Player Settings)
        AnimatedVisibility(
            visible = uiState.showTvChannelScheduleDialog,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            TvChannelScheduleOverlay(
                uiState = uiState,
                nowEpochMs = zingTvNowEpochMsProvider(),
                timeZone = zingTvTimeZone,
                onClose = onCloseTvChannelSchedule,
                onImportGalleryUri = onImportGalleryVideoForSchedule,
                onScheduleVideo = onScheduleCustomZingTvVideo,
                onRemoveScheduledSlot = onRemoveScheduledZingTvSlot,
                onScheduleBreakPromo = onScheduleBreakPromo,
                onClearBreakPromo = onClearBreakPromo,
                remoteUiState = remoteUiState
            )
        }

        // Active Downloads manager modal (accessible via top-bar Downloads icon beside Search)
        AnimatedVisibility(
            visible = uiState.showDownloadsDialog,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            DownloadsManagerOverlay(
                activeDownloads = uiState.activeDownloads,
                completedDownloads = uiState.completedDownloads,
                preferences = uiState.preferences,
                showDownloadSettings = uiState.showDownloadSettings,
                lastDownloadedTitle = uiState.lastDownloadedTitle,
                lastDownloadedFolderName = uiState.lastDownloadedFolderName,
                lastDownloadedMediaUri = uiState.lastDownloadedMediaUri,
                lastDownloadedSizeBytes = uiState.lastDownloadedSizeBytes,
                onCancelDownload = onCancelDownload,
                onPauseDownload = onPauseDownload,
                onResumeDownload = onResumeDownload,
                onRetryDownload = onRetryDownload,
                onToggleDownloadSettings = onToggleDownloadSettings,
                onSelectCustomFolder = onSelectCustomDownloadFolder,
                onClearCustomFolder = onClearCustomDownloadFolder,
                onSetAllowWifi = onSetAllowWifiDownload,
                onSetAllowMobileData = onSetAllowMobileDataDownload,
                onSetMaxConcurrent = onSetMaxConcurrentDownloads,
                onPlayLastDownloaded = onPlayLastDownloaded,
                onOpenLastDownloadedFolder = onOpenLastDownloadedFolder,
                onPlayCompletedDownload = onPlayCompletedDownload,
                onRemoveCompletedDownload = onRemoveCompletedDownload,
                onClearCompletedDownloads = onClearCompletedDownloads,
                onClose = onCloseDownloads
            )
        }

        // Top 3-line "Video Downloader" modal
        AnimatedVisibility(
            visible = uiState.showDownloaderDialog,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            VideoDownloaderDialog(
                prefillUrl = uiState.downloaderPrefillUrl,
                progress = uiState.downloaderProgress,
                activeDownloadsCount = uiState.activeDownloads.size,
                customDownloadDisplayPath = uiState.preferences.customDownloadDisplayPath,
                statusMessage = uiState.downloaderStatusMessage,
                errorMessage = uiState.downloaderErrorMessage,
                lastDownloadedTitle = uiState.lastDownloadedTitle,
                lastDownloadedFolderName = uiState.lastDownloadedFolderName,
                lastDownloadedMediaUri = uiState.lastDownloadedMediaUri,
                lastDownloadedSizeBytes = uiState.lastDownloadedSizeBytes,
                onStartDownload = onStartVideoDownload,
                onOpenDownloads = {
                    onCloseDownloader()
                    onOpenDownloads()
                },
                onPlayNow = onPlayLastDownloaded,
                onOpenFolder = onOpenLastDownloadedFolder,
                onClose = onCloseDownloader
            )
        }

        // Delete Selected Videos confirmation dialog ("Cancel" / "OK")
        if (uiState.showDeleteSelectedDialog) {
            HomeDeleteConfirmDialog(
                count = uiState.selectedVideoIds.size,
                remoteFocusIndex = if (remoteUiState.isRemoteModeActive) remoteUiState.popupFocusIndex else -1,
                onConfirm = onConfirmDeleteSelected,
                onCancel = onCancelDeleteSelected
            )
        }

        // Resume Playback Popup ("OK" to resume from saved position, "Cancel" to start at 00:00)
        val resumeVideo = uiState.resumePromptVideo
        if (resumeVideo != null) {
            ResumePlaybackDialog(
                video = resumeVideo,
                positionSec = uiState.resumePromptPositionSec,
                remoteFocusIndex = if (remoteUiState.isRemoteModeActive) remoteUiState.popupFocusIndex else -1,
                onConfirmResume = onConfirmResumePlayback,
                onCancelStartOver = onCancelResumePlayback,
                onDismiss = onDismissResumePrompt
            )
        }

        // Small "App Update" popup when a newer GitHub release is found
        val availableRelease = uiState.availableUpdate
        AnimatedVisibility(
            visible = uiState.updatePopupVisible && availableRelease != null && !uiState.showSettingsDialog && !uiState.showDeletedVideosScreen,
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
private fun SelectionClipboardActionBar(
    selectedCount: Int,
    onCopy: () -> Unit,
    onCut: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFF151932))
            .border(1.dp, VioletStroke.copy(alpha = 0.65f))
            .padding(horizontal = 14.dp, vertical = 8.dp)
            .testTag("selection_clipboard_action_bar"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .minimumInteractiveComponentSize()
                .clip(RoundedCornerShape(10.dp))
                .background(Brush.horizontalGradient(listOf(IndigoDeep, IndigoCore)))
                .clickable(onClick = onCopy)
                .padding(horizontal = 12.dp, vertical = 10.dp)
                .testTag("selection_copy_button"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = Icons.Filled.ContentCopy,
                contentDescription = "Copy selected videos",
                tint = TextWhite,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "Copy ($selectedCount)",
                color = TextWhite,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Bold
            )
        }

        Row(
            modifier = Modifier
                .weight(1f)
                .minimumInteractiveComponentSize()
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFF282047))
                .border(1.dp, CyanAccent.copy(alpha = 0.7f), RoundedCornerShape(10.dp))
                .clickable(onClick = onCut)
                .padding(horizontal = 12.dp, vertical = 10.dp)
                .testTag("selection_cut_button"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = Icons.Filled.ContentCut,
                contentDescription = "Cut (Move) selected videos",
                tint = CyanAccent,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "Cut ($selectedCount)",
                color = CyanAccent,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun PersistentClipboardPasteBar(
    mode: SelectionClipboardMode,
    count: Int,
    targetFolderName: String?,
    isBusy: Boolean,
    onPaste: () -> Unit,
    onCancel: () -> Unit
) {
    val actionTitle = if (mode == SelectionClipboardMode.COPY) "Copy" else "Move"
    val subtitle = if (!targetFolderName.isNullOrBlank()) {
        "Into folder: $targetFolderName"
    } else {
        "Open destination folder in Folders, then tap Paste"
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFF141830))
            .border(1.dp, CyanAccent.copy(alpha = 0.6f))
            .padding(horizontal = 14.dp, vertical = 8.dp)
            .testTag("persistent_clipboard_bar"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "$actionTitle $count video(s)",
                color = TextWhite,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                color = if (!targetFolderName.isNullOrBlank()) CyanAccent else TextSlate,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Row(
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .clip(RoundedCornerShape(10.dp))
                .background(
                    if (isBusy) CardSlate
                    else IndigoCore
                )
                .clickable(enabled = !isBusy, onClick = onPaste)
                .padding(horizontal = 14.dp, vertical = 10.dp)
                .testTag("clipboard_paste_button"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (isBusy) {
                CircularProgressIndicator(
                    color = TextWhite,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(16.dp)
                )
            } else {
                Icon(
                    imageVector = Icons.Filled.ContentPaste,
                    contentDescription = "Paste videos here",
                    tint = TextWhite,
                    modifier = Modifier.size(17.dp)
                )
            }
            Text(
                text = if (isBusy) "Pasting..." else "Paste",
                color = TextWhite,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold
            )
        }

        IconButton(
            onClick = onCancel,
            enabled = !isBusy,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .clip(CircleShape)
                .background(Color(0xFF23284A))
                .testTag("clipboard_cancel_button")
        ) {
            Icon(
                imageVector = Icons.Filled.Close,
                contentDescription = "Cancel copy or move",
                tint = TextWhite,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun HomeTopBar(
    selectedCount: Int,
    deletedCount: Int,
    activeDownloadsCount: Int,
    onClearSelection: () -> Unit,
    onRequestDeleteSelected: () -> Unit,
    onToggleSearch: () -> Unit,
    onRefreshVideos: () -> Unit,
    onOpenYouTube: () -> Unit,
    onOpenTikTok: () -> Unit,
    onOpenDownloads: () -> Unit,
    onOpenDownloader: () -> Unit,
    onOpenDeletedVideos: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenTvChannelSchedule: () -> Unit = {},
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
        if (selectedCount > 0) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                IconButton(
                    onClick = onClearSelection,
                    modifier = Modifier.testTag("clear_selection_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "Clear selection",
                        tint = TextWhite
                    )
                }
                Text(
                    text = "$selectedCount selected",
                    color = CyanAccent,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.testTag("selected_count_label")
                )
            }
        } else {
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
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            if (selectedCount > 0) {
                IconButton(
                    onClick = onRequestDeleteSelected,
                    modifier = Modifier.testTag("top_delete_selected_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Delete,
                        contentDescription = "Move selected videos to Trash",
                        tint = Color(0xFFFCA5A5)
                    )
                }
            }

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

            Box(contentAlignment = Alignment.TopEnd) {
                IconButton(
                    onClick = onOpenDownloads,
                    modifier = Modifier.testTag("home_downloads_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Download,
                        contentDescription = if (activeDownloadsCount > 0) {
                            "Downloads ($activeDownloadsCount)"
                        } else {
                            "Downloads"
                        },
                        tint = if (activeDownloadsCount > 0) CyanAccent else TextWhite
                    )
                }
                if (activeDownloadsCount > 0) {
                    Box(
                        modifier = Modifier
                            .padding(top = 6.dp, end = 6.dp)
                            .clip(CircleShape)
                            .background(CyanAccent)
                            .padding(horizontal = 5.dp, vertical = 1.dp)
                            .testTag("home_downloads_badge"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = activeDownloadsCount.toString(),
                            color = Color(0xFF0A0D1C),
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }
            }

            Box {
                IconButton(
                    onClick = { menuExpanded = true },
                    modifier = Modifier.testTag("home_menu_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Menu,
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
                            text = { Text(stringResource(R.string.menu_youtube), color = TextWhite) },
                            leadingIcon = { Icon(Icons.Filled.PlayCircle, contentDescription = null, tint = Color(0xFFFF4D4D)) },
                            onClick = {
                                menuExpanded = false
                                onOpenYouTube()
                            },
                            modifier = Modifier.testTag("menu_youtube")
                        )
                        DropdownMenuItem(
                            text = { Text("TikTok", color = TextWhite) },
                            leadingIcon = { Icon(Icons.Filled.MusicNote, contentDescription = null, tint = CyanAccent) },
                            onClick = {
                                menuExpanded = false
                                onOpenTikTok()
                            },
                            modifier = Modifier.testTag("menu_tiktok")
                        )
                        DropdownMenuItem(
                            text = { Text("Video Downloader", color = TextWhite) },
                            leadingIcon = { Icon(Icons.Filled.Download, contentDescription = null, tint = VioletBright) },
                            onClick = {
                                menuExpanded = false
                                onOpenDownloader()
                            },
                            modifier = Modifier.testTag("menu_video_downloader")
                        )
                        DropdownMenuItem(
                            text = {
                                val label = if (deletedCount > 0) {
                                    "Trash / Recovery ($deletedCount)"
                                } else {
                                    "Trash / Recovery"
                                }
                                Text(label, color = TextWhite)
                            },
                            leadingIcon = {
                                Icon(
                                    Icons.Filled.RestoreFromTrash,
                                    contentDescription = null,
                                    tint = Color(0xFFFCA5A5)
                                )
                            },
                            onClick = {
                                menuExpanded = false
                                onOpenDeletedVideos()
                            },
                            modifier = Modifier.testTag("menu_deleted_videos")
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.tv_channel_schedule_title), color = TextWhite) },
                            leadingIcon = { Icon(Icons.Filled.LiveTv, contentDescription = null, tint = CyanAccent) },
                            onClick = {
                                menuExpanded = false
                                onOpenTvChannelSchedule()
                            },
                            modifier = Modifier.testTag("menu_tv_channel_schedule")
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

@Composable
private fun HomeTabContent(
    listState: LazyListState,
    filteredVideos: List<VideoItem>,
    shortVideos: List<VideoItem>,
    tvShowVideos: List<VideoItem>,
    movieVideos: List<VideoItem>,
    zingTvSnapshot: ZingTvBroadcastSnapshot?,
    tvLibraryCount: Int,
    movieLibraryCount: Int,
    zingKidsSnapshot: ZingTvBroadcastSnapshot?,
    zingKidsSeriesName: String?,
    zingKidsIsLoading: Boolean,
    ottAppInstallStates: Map<OttAppId, OttAppInstallState> = emptyMap(),
    selectedCategory: HomeVideoCategory?,
    selectedVideoIds: Set<String>,
    sliderCardWidth: Dp,
    sliderThumbHeight: Dp,
    feedCardWidth: Dp,
    feedThumbHeight: Dp,
    isScanning: Boolean,
    isSearching: Boolean,
    remoteUiState: RemoteControlUiState = RemoteControlUiState(),
    onOpenZingTv: () -> Unit,
    onOpenZingKids: () -> Unit,
    onOpenOttApp: (OttAppId) -> Unit = {},
    onOpenCategory: (HomeVideoCategory) -> Unit,
    onCloseCategory: () -> Unit,
    onOpenVideo: (VideoItem) -> Unit,
    onLongClickVideo: (VideoItem) -> Unit,
    modifier: Modifier = Modifier
) {
    if (selectedCategory != null) {
        val categoryVideos = when (selectedCategory) {
            HomeVideoCategory.SHORT_VIDEOS -> shortVideos
            HomeVideoCategory.TV_SHOWS -> tvShowVideos
            HomeVideoCategory.MOVIES -> movieVideos
        }
        val categoryFeedState = rememberLazyListState()
        val parentBusy = LocalIsScrollBusy.current
        CompositionLocalProvider(
            LocalIsScrollBusy provides { parentBusy() || categoryFeedState.isScrollInProgress }
        ) {
            Column(modifier = modifier) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    IconButton(
                        onClick = onCloseCategory,
                        modifier = Modifier.testTag("category_all_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back to Home",
                            tint = TextWhite
                        )
                    }
                    Text(
                        text = "${selectedCategory.label} (${categoryVideos.size})",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextWhite
                    )
                }
                LazyColumn(
                    state = categoryFeedState,
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("category_all_lazy_column"),
                    contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 6.dp, bottom = 22.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp)
                ) {
                    if (categoryVideos.isEmpty()) {
                    item(key = "cat_all_empty", contentType = "status") {
                        EmptyVideosCard(
                            title = "No ${selectedCategory.label}",
                            subtitle = if (isSearching) stringResource(R.string.empty_search) else null
                        )
                    }
                } else {
                    items(
                        items = categoryVideos,
                        key = { "cat_all_${selectedCategory.name}_${it.id}" },
                        contentType = { "large_feed_card" }
                    ) { video ->
                        Box(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.Center
                        ) {
                            LargeFeedVideoCard(
                                video = video,
                                thumbHeight = feedThumbHeight,
                                onPlay = { onOpenVideo(video) },
                                modifier = Modifier.width(feedCardWidth),
                                cardTestTag = "video_card_${video.id}",
                                isSelected = video.id in selectedVideoIds,
                                onLongClick = { onLongClickVideo(video) }
                            )
                        }
                    }
                }
            }
            }
        }
        return
    }

    LazyColumn(
        state = listState,
        modifier = modifier.testTag("home_lazy_column"),
        contentPadding = PaddingValues(top = 4.dp, bottom = 22.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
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

            item(key = "home_live_tv_section", contentType = "live_tv_section") {
                val isZingTvFocused = remoteUiState.isRemoteModeActive &&
                    remoteUiState.isFocusInPageContent &&
                    remoteUiState.pageFocusIndex == 0
                val isZingKidsFocused = remoteUiState.isRemoteModeActive &&
                    remoteUiState.isFocusInPageContent &&
                    remoteUiState.pageFocusIndex == 1
                LiveTvCategorySection(
                    zingTvSnapshot = zingTvSnapshot,
                    tvLibraryCount = tvLibraryCount,
                    movieLibraryCount = movieLibraryCount,
                    zingKidsSnapshot = zingKidsSnapshot,
                    zingKidsSeriesName = zingKidsSeriesName,
                    zingKidsIsLoading = zingKidsIsLoading,
                    cardWidth = (sliderCardWidth * 0.46f).coerceIn(138.dp, 204.dp),
                    isZingTvFocused = isZingTvFocused,
                    isZingKidsFocused = isZingKidsFocused,
                    onOpenZingTv = onOpenZingTv,
                    onOpenZingKids = onOpenZingKids
                )
            }

            item(key = "home_ott_apps_section", contentType = "ott_apps_section") {
                val isAryPlusFocused = remoteUiState.isRemoteModeActive &&
                    remoteUiState.isFocusInPageContent &&
                    remoteUiState.pageFocusIndex == 2
                val isTamashaFocused = remoteUiState.isRemoteModeActive &&
                    remoteUiState.isFocusInPageContent &&
                    remoteUiState.pageFocusIndex == 3
                OttAppsCategorySection(
                    installStates = ottAppInstallStates,
                    cardWidth = (sliderCardWidth * 0.46f).coerceIn(138.dp, 204.dp),
                    isAryPlusFocused = isAryPlusFocused,
                    isTamashaFocused = isTamashaFocused,
                    onOpenOttApp = onOpenOttApp
                )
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
                    selectedVideoIds = selectedVideoIds,
                    cardWidth = sliderCardWidth,
                    thumbHeight = sliderThumbHeight,
                    onClickAll = { onOpenCategory(HomeVideoCategory.SHORT_VIDEOS) },
                    onOpenVideo = onOpenVideo,
                    onLongClickVideo = onLongClickVideo
                )
            }

            item(key = "home_cat_tv", contentType = "category_slider") {
                HomeCategorySliderSection(
                    category = HomeVideoCategory.TV_SHOWS,
                    title = stringResource(R.string.section_tv_shows),
                    videos = tvShowVideos,
                    selectedVideoIds = selectedVideoIds,
                    cardWidth = sliderCardWidth,
                    thumbHeight = sliderThumbHeight,
                    onClickAll = { onOpenCategory(HomeVideoCategory.TV_SHOWS) },
                    onOpenVideo = onOpenVideo,
                    onLongClickVideo = onLongClickVideo
                )
            }

            item(key = "home_cat_movies", contentType = "category_slider") {
                HomeCategorySliderSection(
                    category = HomeVideoCategory.MOVIES,
                    title = stringResource(R.string.section_movies),
                    videos = movieVideos,
                    selectedVideoIds = selectedVideoIds,
                    cardWidth = sliderCardWidth,
                    thumbHeight = sliderThumbHeight,
                    onClickAll = { onOpenCategory(HomeVideoCategory.MOVIES) },
                    onOpenVideo = onOpenVideo,
                    onLongClickVideo = onLongClickVideo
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
    selectedVideoIds: Set<String>,
    cardWidth: Dp,
    thumbHeight: Dp,
    onClickAll: () -> Unit,
    onOpenVideo: (VideoItem) -> Unit,
    onLongClickVideo: (VideoItem) -> Unit
) {
    val rowState = rememberLazyListState()
    val parentBusy = LocalIsScrollBusy.current

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("home_category_${category.name.lowercase()}"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                color = TextWhite
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(CardSlate)
                    .border(1.dp, SubtleStroke, RoundedCornerShape(8.dp))
                    .clickable(onClick = onClickAll)
                    .padding(horizontal = 12.dp, vertical = 5.dp)
                    .testTag("category_all_${category.name.lowercase()}"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "All",
                    color = CyanAccent,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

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
                            onPlay = { onOpenVideo(video) },
                            isSelected = video.id in selectedVideoIds,
                            onLongClick = { onLongClickVideo(video) }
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
    selectedVideoIds: Set<String>,
    feedCardWidth: Dp,
    feedThumbHeight: Dp,
    isScanning: Boolean,
    isSearching: Boolean,
    remoteFocusedIndex: Int = -1,
    onOpenVideo: (VideoItem) -> Unit,
    onLongClickVideo: (VideoItem) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        state = listState,
        modifier = modifier.testTag("videos_lazy_column"),
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 22.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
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
            items(
                items = videos.indices.toList(),
                key = { idx -> "videos_feed_${videos[idx].id}" },
                contentType = { "large_feed_card" }
            ) { idx ->
                val video = videos[idx]
                val isFocused = idx == remoteFocusedIndex
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    LargeFeedVideoCard(
                        video = video,
                        thumbHeight = feedThumbHeight,
                        onPlay = { onOpenVideo(video) },
                        modifier = Modifier
                            .width(feedCardWidth)
                            .then(
                                if (isFocused) {
                                    Modifier.border(2.5.dp, CyanAccent, RoundedCornerShape(16.dp))
                                } else {
                                    Modifier
                                }
                            ),
                        cardTestTag = "video_card_${video.id}",
                        isSelected = video.id in selectedVideoIds,
                        onLongClick = { onLongClickVideo(video) }
                    )
                }
            }
        }
    }
}

@Composable
private fun FoldersTabContent(
    listState: LazyListState,
    folderGroups: List<FolderGroup>,
    selectedFolderName: String?,
    selectedVideoIds: Set<String>,
    feedCardWidth: Dp,
    feedThumbHeight: Dp,
    isScanning: Boolean,
    isSearching: Boolean,
    remoteFocusedIndex: Int = -1,
    onOpenFolder: (String) -> Unit,
    onCloseFolder: () -> Unit,
    onOpenVideo: (VideoItem) -> Unit,
    onLongClickVideo: (VideoItem) -> Unit,
    modifier: Modifier = Modifier
) {
    val activeFolder = remember(folderGroups, selectedFolderName) {
        selectedFolderName?.let { name -> folderGroups.firstOrNull { it.name == name } }
    }

    if (activeFolder != null) {
        val folderVideosState = rememberLazyListState()
        val parentBusy = LocalIsScrollBusy.current
        LaunchedEffect(remoteFocusedIndex, activeFolder.videos.size) {
            if (remoteFocusedIndex in activeFolder.videos.indices) {
                runCatching { folderVideosState.animateScrollToItem(remoteFocusedIndex) }
            }
        }
        CompositionLocalProvider(
            LocalIsScrollBusy provides { parentBusy() || folderVideosState.isScrollInProgress }
        ) {
            Column(modifier = modifier) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 4.dp),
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
                LazyColumn(
                    state = folderVideosState,
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("folder_detail_lazy_column"),
                    contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 6.dp, bottom = 22.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp)
                ) {
                    items(
                        items = activeFolder.videos.indices.toList(),
                        key = { idx -> "folder_detail_${activeFolder.name}_${activeFolder.videos[idx].id}" },
                        contentType = { "large_feed_card" }
                    ) { idx ->
                        val video = activeFolder.videos[idx]
                        val isFocused = idx == remoteFocusedIndex
                        Box(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.Center
                        ) {
                            LargeFeedVideoCard(
                                video = video,
                                thumbHeight = feedThumbHeight,
                                onPlay = { onOpenVideo(video) },
                                modifier = Modifier
                                    .width(feedCardWidth)
                                    .then(
                                        if (isFocused) {
                                            Modifier.border(2.5.dp, CyanAccent, RoundedCornerShape(16.dp))
                                        } else {
                                            Modifier
                                        }
                                    ),
                                cardTestTag = "video_card_${video.id}",
                                isSelected = video.id in selectedVideoIds,
                                onLongClick = { onLongClickVideo(video) }
                            )
                        }
                    }
                }
            }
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
                    items = folderGroups.indices.toList(),
                    key = { idx -> "folder_item_${folderGroups[idx].name}" },
                    contentType = { "folder_card" }
                ) { idx ->
                    val group = folderGroups[idx]
                    FolderItemCard(
                        group = group,
                        isRemoteFocused = idx == remoteFocusedIndex,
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
    isRemoteFocused: Boolean = false,
    onClick: () -> Unit
) {
    val countLabel = if (group.videos.size == 1) "1 video" else "${group.videos.size} videos"
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(14.dp))
            .background(if (isRemoteFocused) Color(0xFF1F2A56) else CardSlate)
            .border(
                width = if (isRemoteFocused) 2.dp else 1.dp,
                color = if (isRemoteFocused) CyanAccent else SubtleStroke,
                shape = RoundedCornerShape(14.dp)
            )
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
            .height(68.dp)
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
                .padding(horizontal = 16.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ZingLogoMark(size = 34.dp)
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
private fun LiveTvCategorySection(
    zingTvSnapshot: ZingTvBroadcastSnapshot?,
    tvLibraryCount: Int,
    movieLibraryCount: Int,
    zingKidsSnapshot: ZingTvBroadcastSnapshot?,
    zingKidsSeriesName: String?,
    zingKidsIsLoading: Boolean,
    cardWidth: Dp,
    isZingTvFocused: Boolean,
    isZingKidsFocused: Boolean,
    onOpenZingTv: () -> Unit,
    onOpenZingKids: () -> Unit
) {
    val rowState = rememberLazyListState()
    val parentBusy = LocalIsScrollBusy.current

    val zingTvBadge = when (zingTvSnapshot) {
        is ZingTvBroadcastSnapshot.CommercialBreak -> "AD BREAK"
        is ZingTvBroadcastSnapshot.Playing -> if (zingTvSnapshot.isMovieSlot) "8 PM MOVIE" else "LIVE"
        else -> "24/7 TV"
    }
    val zingTvSub = when (zingTvSnapshot) {
        is ZingTvBroadcastSnapshot.Playing -> zingTvSnapshot.program.title
        is ZingTvBroadcastSnapshot.CommercialBreak -> "Break • ${zingTvSnapshot.program.title}"
        else -> {
            val tvLabel = if (tvLibraryCount == 1) "1 TV Show" else "$tvLibraryCount TV Shows"
            val mvLabel = if (movieLibraryCount == 1) "1 Movie (8 PM)" else "$movieLibraryCount Movies (8 PM)"
            if (tvLibraryCount > 0 || movieLibraryCount > 0) "$tvLabel • $mvLabel"
            else stringResource(R.string.zing_tv_subtitle)
        }
    }

    val zingKidsBadge = when (zingKidsSnapshot) {
        is ZingTvBroadcastSnapshot.CommercialBreak -> "AD BREAK"
        is ZingTvBroadcastSnapshot.Playing -> "LIVE KIDS"
        else -> "3H BLOCK"
    }
    val zingKidsSub = when (zingKidsSnapshot) {
        is ZingTvBroadcastSnapshot.Playing -> {
            val prefix = zingKidsSeriesName?.takeIf { it.isNotBlank() }
            if (prefix != null) "$prefix • ${zingKidsSnapshot.program.title}"
            else zingKidsSnapshot.program.title
        }
        is ZingTvBroadcastSnapshot.CommercialBreak -> {
            "Break • ${zingKidsSeriesName ?: zingKidsSnapshot.program.title}"
        }
        else -> {
            when {
                !zingKidsSeriesName.isNullOrBlank() -> "Now: $zingKidsSeriesName"
                zingKidsIsLoading -> stringResource(R.string.zing_kids_loading)
                else -> stringResource(R.string.zing_kids_subtitle)
            }
        }
    }

    val fontScale = androidx.compose.ui.platform.LocalDensity.current.fontScale.coerceAtLeast(1f)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("home_live_tv_section"),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height((22f * fontScale).dp)
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.LiveTv,
                    contentDescription = null,
                    tint = CyanAccent,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = stringResource(R.string.section_live_tv),
                    fontFamily = OutfitFontFamily,
                    fontSize = 15.sp,
                    lineHeight = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextWhite
                )
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(CardSlate)
                    .border(1.dp, SubtleStroke, RoundedCornerShape(8.dp))
                    .padding(horizontal = 8.dp, vertical = 2.dp)
            ) {
                Text(
                    text = "2 Channels",
                    color = CyanAccent,
                    fontSize = 10.sp,
                    lineHeight = 13.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        CompositionLocalProvider(
            LocalIsScrollBusy provides { parentBusy() || rowState.isScrollInProgress }
        ) {
            LazyRow(
                state = rowState,
                contentPadding = PaddingValues(horizontal = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("home_live_tv_row")
            ) {
                item(key = "live_channel_zing_tv", contentType = "live_tv_channel") {
                    LiveTvChannelCard(
                        title = stringResource(R.string.zing_tv_title),
                        subtitle = zingTvSub,
                        badgeLabel = zingTvBadge,
                        badgeColor = if (zingTvSnapshot is ZingTvBroadcastSnapshot.Playing && zingTvSnapshot.isMovieSlot) {
                            GoldHdLight
                        } else {
                            Color(0xFFE11D48)
                        },
                        badgeTextColor = if (zingTvSnapshot is ZingTvBroadcastSnapshot.Playing && zingTvSnapshot.isMovieSlot) {
                            Color(0xFF140D26)
                        } else {
                            TextWhite
                        },
                        logoResId = R.drawable.zing_tv_logo,
                        stageGradient = listOf(Color(0xFF0A102E), Color(0xFF1C174A), Color(0xFF10244D)),
                        cardWidth = cardWidth,
                        isRemoteFocused = isZingTvFocused,
                        cardTestTag = "home_zing_tv_box",
                        onClick = onOpenZingTv
                    )
                }

                item(key = "live_channel_zing_kids", contentType = "live_tv_channel") {
                    LiveTvChannelCard(
                        title = stringResource(R.string.zing_kids_title),
                        subtitle = zingKidsSub,
                        badgeLabel = zingKidsBadge,
                        badgeColor = if (zingKidsSnapshot is ZingTvBroadcastSnapshot.CommercialBreak) {
                            VioletBright
                        } else {
                            Color(0xFF0284C7)
                        },
                        badgeTextColor = TextWhite,
                        logoResId = R.drawable.zing_kids_logo,
                        stageGradient = listOf(Color(0xFF081433), Color(0xFF13266B), Color(0xFF1E1B54)),
                        cardWidth = cardWidth,
                        isRemoteFocused = isZingKidsFocused,
                        cardTestTag = "home_zing_kids_box",
                        onClick = onOpenZingKids
                    )
                }
            }
        }
    }
}

@Composable
private fun LiveTvChannelCard(
    title: String,
    subtitle: String,
    badgeLabel: String,
    badgeColor: Color,
    badgeTextColor: Color,
    logoResId: Int,
    stageGradient: List<Color>,
    cardWidth: Dp,
    isRemoteFocused: Boolean,
    cardTestTag: String,
    onClick: () -> Unit
) {
    val fontScale = androidx.compose.ui.platform.LocalDensity.current.fontScale.coerceAtLeast(1f)
    Column(
        modifier = Modifier
            .width(cardWidth)
            .minimumInteractiveComponentSize()
            .shadow(8.dp, RoundedCornerShape(14.dp), ambientColor = BannerViolet, spotColor = BannerBlue)
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xFF10132A))
            .border(
                width = if (isRemoteFocused) 2.5.dp else 1.dp,
                color = if (isRemoteFocused) CyanAccent else CyanAccent.copy(alpha = 0.48f),
                shape = RoundedCornerShape(14.dp)
            )
            .clickable(onClick = onClick)
            .testTag(cardTestTag)
    ) {
        // Logo Artwork Above
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(34.dp)
                .background(Brush.horizontalGradient(colors = stageGradient))
                .padding(horizontal = 8.dp, vertical = 2.dp),
            contentAlignment = Alignment.Center
        ) {
            Image(
                painter = painterResource(id = logoResId),
                contentDescription = title,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(28.dp)
            )

            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .clip(RoundedCornerShape(999.dp))
                    .background(badgeColor)
                    .padding(horizontal = 5.dp, vertical = 1.dp)
            ) {
                Text(
                    text = badgeLabel,
                    color = badgeTextColor,
                    fontSize = 7.sp,
                    lineHeight = 9.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        // Channel Title & Active Program Below
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height((34f * fontScale).dp)
                .background(Color(0xFF0B0E20))
                .padding(horizontal = 8.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(1.dp)
            ) {
                Text(
                    text = title,
                    fontFamily = OutfitFontFamily,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 12.sp,
                    lineHeight = 14.sp,
                    color = TextWhite,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    color = TextSlate,
                    fontSize = 9.5.sp,
                    lineHeight = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Box(
                modifier = Modifier
                    .size(20.dp)
                    .clip(CircleShape)
                    .background(Brush.linearGradient(listOf(IndigoCore, VioletBright))),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.PlayArrow,
                    contentDescription = "Open $title",
                    tint = TextWhite,
                    modifier = Modifier.size(12.dp)
                )
            }
        }
    }
}

@Composable
private fun OttAppsCategorySection(
    installStates: Map<OttAppId, OttAppInstallState>,
    cardWidth: Dp,
    isAryPlusFocused: Boolean,
    isTamashaFocused: Boolean,
    onOpenOttApp: (OttAppId) -> Unit
) {
    val rowState = rememberLazyListState()
    val parentBusy = LocalIsScrollBusy.current
    val fontScale = androidx.compose.ui.platform.LocalDensity.current.fontScale.coerceAtLeast(1f)
    val tileWidth = cardWidth.coerceAtLeast(156.dp)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("home_ott_apps_section"),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height((20f * fontScale).dp)
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Apps,
                    contentDescription = null,
                    tint = CyanAccent,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = stringResource(R.string.section_ott_apps),
                    fontFamily = OutfitFontFamily,
                    fontSize = 14.5.sp,
                    lineHeight = 17.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextWhite,
                    modifier = Modifier.testTag("home_ott_apps_header")
                )
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(CardSlate)
                    .border(1.dp, SubtleStroke, RoundedCornerShape(8.dp))
                    .padding(horizontal = 7.dp, vertical = 1.dp)
            ) {
                Text(
                    text = stringResource(R.string.ott_apps_count_badge),
                    color = CyanAccent,
                    fontSize = 9.5.sp,
                    lineHeight = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        CompositionLocalProvider(
            LocalIsScrollBusy provides { parentBusy() || rowState.isScrollInProgress }
        ) {
            LazyRow(
                state = rowState,
                contentPadding = PaddingValues(horizontal = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("home_ott_apps_row")
            ) {
                items(
                    items = OttAppManager.APPS,
                    key = { "ott_app_${it.id.routeKey}" },
                    contentType = { "ott_app_card" }
                ) { spec ->
                    val installState = installStates[spec.id]
                    val isInstalledOnDevice = installState?.isInstalledOnDevice == true
                    val isRemoteFocused = when (spec.id) {
                        OttAppId.ARY_PLUS -> isAryPlusFocused
                        OttAppId.TAMASHA -> isTamashaFocused
                    }
                    OttAppCard(
                        title = spec.title,
                        subtitle = if (isInstalledOnDevice) {
                            "Installed • Launch app"
                        } else {
                            "Stream & App"
                        },
                        badgeLabel = if (isInstalledOnDevice) {
                            stringResource(R.string.ott_status_installed)
                        } else {
                            "APP"
                        },
                        badgeColor = if (isInstalledOnDevice) Color(0xFF059669) else Color(spec.badgeBgArgb),
                        badgeTextColor = Color(spec.badgeTextArgb),
                        iconResId = spec.iconResId,
                        stageGradient = listOf(Color(spec.accentStartArgb), Color(spec.accentEndArgb), Color(0xFF10132A)),
                        cardWidth = tileWidth,
                        isRemoteFocused = isRemoteFocused,
                        cardTestTag = "home_ott_${spec.id.routeKey}_box",
                        onClick = { onOpenOttApp(spec.id) }
                    )
                }
            }
        }
    }
}

@Composable
private fun OttAppCard(
    title: String,
    subtitle: String,
    badgeLabel: String,
    badgeColor: Color,
    badgeTextColor: Color,
    iconResId: Int,
    stageGradient: List<Color>,
    cardWidth: Dp,
    isRemoteFocused: Boolean,
    cardTestTag: String,
    onClick: () -> Unit
) {
    val fontScale = androidx.compose.ui.platform.LocalDensity.current.fontScale.coerceAtLeast(1f)
    Row(
        modifier = Modifier
            .width(cardWidth)
            .height((48f * fontScale).dp)
            .minimumInteractiveComponentSize()
            .shadow(6.dp, RoundedCornerShape(13.dp), ambientColor = BannerViolet, spotColor = BannerBlue)
            .clip(RoundedCornerShape(13.dp))
            .background(Brush.horizontalGradient(colors = stageGradient))
            .border(
                width = if (isRemoteFocused) 2.5.dp else 1.dp,
                color = if (isRemoteFocused) CyanAccent else CyanAccent.copy(alpha = 0.48f),
                shape = RoundedCornerShape(13.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp)
            .testTag(cardTestTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Image(
            painter = painterResource(id = iconResId),
            contentDescription = title,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(9.dp))
                .border(1.dp, Color.White.copy(alpha = 0.35f), RoundedCornerShape(9.dp))
        )

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(1.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = title,
                    fontFamily = OutfitFontFamily,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 12.sp,
                    lineHeight = 14.sp,
                    color = TextWhite,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(badgeColor)
                        .padding(horizontal = 4.dp, vertical = 1.dp)
                ) {
                    Text(
                        text = badgeLabel,
                        color = badgeTextColor,
                        fontSize = 7.sp,
                        lineHeight = 9.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Text(
                text = subtitle,
                color = Color.White.copy(alpha = 0.78f),
                fontSize = 9.5.sp,
                lineHeight = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Box(
            modifier = Modifier
                .size(20.dp)
                .clip(CircleShape)
                .background(Brush.linearGradient(listOf(IndigoCore, VioletBright))),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Filled.PlayArrow,
                contentDescription = "Open $title",
                tint = TextWhite,
                modifier = Modifier.size(12.dp)
            )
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
    onOpenTvChannelSchedule: () -> Unit = {},
    onSetDefaultAspect: (AspectMode) -> Unit,
    onSetDefaultSpeed: (Float) -> Unit,
    onSetAutoPlayNext: (Boolean) -> Unit,
    onSetHwDecoder: (Boolean) -> Unit,
    onSetSubtitlesDefault: (Boolean) -> Unit,
    onSetGithubRepoSlug: (String) -> Unit,
    onSetAutoCheckUpdates: (Boolean) -> Unit,
    onCheckForUpdates: (String?) -> Unit,
    onSelectCustomDownloadFolder: (Uri?) -> Unit,
    onClearCustomDownloadFolder: () -> Unit,
    onSetAllowWifiDownload: (Boolean) -> Unit,
    onSetAllowMobileDataDownload: (Boolean) -> Unit,
    onSetMaxConcurrentDownloads: (Int) -> Unit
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
            onOpenTvChannelSchedule = onOpenTvChannelSchedule,
            onSetDefaultAspect = onSetDefaultAspect,
            onSetDefaultSpeed = onSetDefaultSpeed,
            onSetAutoPlayNext = onSetAutoPlayNext,
            onSetHwDecoder = onSetHwDecoder,
            onSetSubtitlesDefault = onSetSubtitlesDefault,
            onSetGithubRepoSlug = onSetGithubRepoSlug,
            onSetAutoCheckUpdates = onSetAutoCheckUpdates,
            onCheckForUpdates = onCheckForUpdates,
            onSelectCustomDownloadFolder = onSelectCustomDownloadFolder,
            onClearCustomDownloadFolder = onClearCustomDownloadFolder,
            onSetAllowWifiDownload = onSetAllowWifiDownload,
            onSetAllowMobileDataDownload = onSetAllowMobileDataDownload,
            onSetMaxConcurrentDownloads = onSetMaxConcurrentDownloads,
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
    onOpenTvChannelSchedule: () -> Unit = {},
    onSetDefaultAspect: (AspectMode) -> Unit,
    onSetDefaultSpeed: (Float) -> Unit,
    onSetAutoPlayNext: (Boolean) -> Unit,
    onSetHwDecoder: (Boolean) -> Unit,
    onSetSubtitlesDefault: (Boolean) -> Unit,
    onSetGithubRepoSlug: (String) -> Unit,
    onSetAutoCheckUpdates: (Boolean) -> Unit,
    onCheckForUpdates: (String?) -> Unit,
    onSelectCustomDownloadFolder: (Uri?) -> Unit,
    onClearCustomDownloadFolder: () -> Unit,
    onSetAllowWifiDownload: (Boolean) -> Unit,
    onSetAllowMobileDataDownload: (Boolean) -> Unit,
    onSetMaxConcurrentDownloads: (Int) -> Unit,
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
        item(key = "settings_tv_channel_schedule") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(14.dp))
                    .background(CardSlate)
                    .border(1.dp, CyanAccent.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                    .clickable(onClick = onOpenTvChannelSchedule)
                    .padding(horizontal = 14.dp, vertical = 12.dp)
                    .testTag("settings_tv_channel_schedule_card"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.LiveTv,
                        contentDescription = null,
                        tint = CyanAccent,
                        modifier = Modifier.size(22.dp)
                    )
                    Column {
                        Text(
                            text = stringResource(R.string.tv_channel_schedule_title),
                            color = TextWhite,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp
                        )
                        Text(
                            text = if (prefs.zingTvScheduledSlots.isEmpty()) {
                                "Schedule gallery movies & TV shows cleanly on Zing TV"
                            } else {
                                "${prefs.zingTvScheduledSlots.size} broadcast(s) scheduled"
                            },
                            color = TextSlate,
                            fontSize = 11.5.sp
                        )
                    }
                }
                Text(
                    text = "Open",
                    color = CyanAccent,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }
        }
        item(key = "settings_download") {
            DownloadSettingsCard(
                preferences = prefs,
                onSelectFolder = onSelectCustomDownloadFolder,
                onClearFolder = onClearCustomDownloadFolder,
                onSetAllowWifi = onSetAllowWifiDownload,
                onSetAllowMobileData = onSetAllowMobileDataDownload,
                onSetMaxConcurrent = onSetMaxConcurrentDownloads,
                testTagPrefix = "settings_"
            )
        }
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

@Composable
private fun DeletedVideosOverlay(
    listState: LazyListState,
    uiState: ZingUiState,
    onClose: () -> Unit,
    onToggleSearch: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onToggleSingleSelection: (String) -> Unit,
    onClearSingleSelection: () -> Unit,
    onRecoverSingle: (String) -> Unit,
    onRecoverAll: () -> Unit,
    onRemoveSingle: (String) -> Unit,
    onClearAll: () -> Unit
) {
    val selectedId = uiState.selectedDeletedVideoId
    val deletedList = uiState.filteredDeletedVideos

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBase.copy(alpha = 0.99f))
            .statusBarsPadding()
            .navigationBarsPadding()
            .testTag("deleted_videos_screen"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Header Row: Back + Title + Search + [Single-Select Remove Video & Recovery]
        Row(
            modifier = Modifier
                .widthIn(max = 900.dp)
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.weight(1f)
            ) {
                IconButton(
                    onClick = {
                        if (selectedId != null) onClearSingleSelection() else onClose()
                    },
                    modifier = Modifier.testTag("deleted_back_button")
                ) {
                    Icon(
                        imageVector = if (selectedId != null) Icons.Filled.Close else Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.cd_back),
                        tint = TextWhite
                    )
                }
                Text(
                    text = if (selectedId != null) "1 Selected" else "${stringResource(R.string.deleted_videos_title)} (${uiState.deletedVideos.size})",
                    style = MaterialTheme.typography.titleMedium,
                    color = TextWhite,
                    maxLines = 1
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (selectedId != null) {
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0x33EF4444))
                            .border(1.dp, Color(0xFFFCA5A5), RoundedCornerShape(8.dp))
                            .clickable { onRemoveSingle(selectedId) }
                            .padding(horizontal = 10.dp, vertical = 7.dp)
                            .testTag("deleted_single_remove_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = stringResource(R.string.remove_video),
                            color = Color(0xFFFCA5A5),
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(8.dp))
                            .background(IndigoCore)
                            .border(1.dp, CyanAccent, RoundedCornerShape(8.dp))
                            .clickable { onRecoverSingle(selectedId) }
                            .padding(horizontal = 10.dp, vertical = 7.dp)
                            .testTag("deleted_single_recovery_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = stringResource(R.string.recovery),
                            color = TextWhite,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                IconButton(
                    onClick = onToggleSearch,
                    modifier = Modifier.testTag("deleted_search_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Search,
                        contentDescription = stringResource(R.string.cd_search),
                        tint = TextWhite
                    )
                }
            }
        }

        // Normal top action bar when no single item is selected: Clear Data & Recovery
        if (selectedId == null) {
            Row(
                modifier = Modifier
                    .widthIn(max = 900.dp)
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp)
                    .padding(bottom = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                val hasItems = uiState.deletedVideos.isNotEmpty()
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (hasItems) Color(0x2AEF4444) else CardDark)
                        .border(1.dp, if (hasItems) Color(0x66FCA5A5) else SubtleStroke, RoundedCornerShape(10.dp))
                        .clickable(enabled = hasItems, onClick = onClearAll)
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                        .testTag("deleted_clear_data_button"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.Delete,
                        contentDescription = null,
                        tint = if (hasItems) Color(0xFFFCA5A5) else TextDim,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.clear_data),
                        color = if (hasItems) Color(0xFFFCA5A5) else TextDim,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Row(
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (hasItems) IndigoCore else CardDark)
                        .border(1.dp, if (hasItems) CyanAccent else SubtleStroke, RoundedCornerShape(10.dp))
                        .clickable(enabled = hasItems, onClick = onRecoverAll)
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                        .testTag("deleted_recovery_all_button"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.Restore,
                        contentDescription = null,
                        tint = if (hasItems) TextWhite else TextDim,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.recovery),
                        color = if (hasItems) TextWhite else TextDim,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            if (uiState.deletedVideos.isNotEmpty()) {
                Text(
                    text = "Files remain on device until cleared with Remove Video or Clear Data.",
                    color = TextDim,
                    fontSize = 11.5.sp,
                    modifier = Modifier
                        .widthIn(max = 900.dp)
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 2.dp)
                )
            }
        }

        AnimatedVisibility(visible = uiState.isDeletedSearchOpen) {
            Box(
                modifier = Modifier
                    .widthIn(max = 900.dp)
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp)
                    .padding(bottom = 10.dp)
            ) {
                SearchInputField(
                    query = uiState.deletedSearchQuery,
                    onQueryChange = onSearchQueryChange
                )
            }
        }

        BoxWithConstraints(
            modifier = Modifier
                .widthIn(max = 900.dp)
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.TopCenter
        ) {
            val containerWidth = maxWidth.coerceAtMost(900.dp)
            val feedCardWidth = if (maxWidth >= 600.dp) {
                (containerWidth * 0.72f).coerceIn(420.dp, 560.dp)
            } else {
                (containerWidth - 28.dp).coerceAtLeast(240.dp)
            }
            val feedThumbHeight = if (maxWidth >= 600.dp) {
                (feedCardWidth * 9f / 16f).coerceIn(220.dp, 280.dp)
            } else {
                (feedCardWidth * 9f / 16f).coerceIn(200.dp, 220.dp)
            }

            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("deleted_videos_lazy_column"),
                contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 6.dp, bottom = 22.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                if (deletedList.isEmpty()) {
                    item(key = "deleted_empty", contentType = "status") {
                        EmptyVideosCard(
                            title = "No Deleted Videos",
                            subtitle = "Long-press any video or delete a Short to move it here."
                        )
                    }
                } else {
                    items(
                        items = deletedList,
                        key = { "deleted_item_${it.id}" },
                        contentType = { "large_feed_card" }
                    ) { video ->
                        Box(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.Center
                        ) {
                            LargeFeedVideoCard(
                                video = video,
                                thumbHeight = feedThumbHeight,
                                onPlay = { onToggleSingleSelection(video.id) },
                                modifier = Modifier.width(feedCardWidth),
                                cardTestTag = "deleted_video_card_${video.id}",
                                isSelected = selectedId == video.id,
                                onLongClick = { onToggleSingleSelection(video.id) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeDeleteConfirmDialog(
    count: Int,
    remoteFocusIndex: Int = -1,
    onConfirm: () -> Unit,
    onCancel: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .testTag("home_delete_confirm_dialog"),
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
                    text = stringResource(R.string.delete_videos_title),
                    color = TextWhite,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Text(
                text = if (count == 1) {
                    "Move 1 selected video to Trash / Recovery? It stays recoverable until cleared from Trash."
                } else {
                    "Move $count selected videos to Trash / Recovery? They stay recoverable until cleared from Trash."
                },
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
                        .border(
                            width = if (remoteFocusIndex == 1) 2.dp else 1.dp,
                            color = if (remoteFocusIndex == 1) CyanAccent else SubtleStroke,
                            shape = RoundedCornerShape(10.dp)
                        )
                        .clickable(onClick = onCancel)
                        .padding(horizontal = 16.dp, vertical = 9.dp)
                        .testTag("home_delete_cancel_button"),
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
                        .then(
                            if (remoteFocusIndex == 0) {
                                Modifier.border(2.dp, CyanAccent, RoundedCornerShape(10.dp))
                            } else {
                                Modifier
                            }
                        )
                        .clickable(onClick = onConfirm)
                        .padding(horizontal = 20.dp, vertical = 9.dp)
                        .testTag("home_delete_ok_button"),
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
private fun VideoDownloaderDialog(
    prefillUrl: String?,
    progress: Int?,
    activeDownloadsCount: Int,
    customDownloadDisplayPath: String?,
    statusMessage: String?,
    errorMessage: String?,
    lastDownloadedTitle: String?,
    lastDownloadedFolderName: String?,
    lastDownloadedMediaUri: String?,
    lastDownloadedSizeBytes: Long,
    onStartDownload: (String, String) -> Unit,
    onOpenDownloads: () -> Unit,
    onPlayNow: () -> Unit,
    onOpenFolder: () -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var urlInput by remember { mutableStateOf(prefillUrl.orEmpty()) }
    var selectedQuality by remember { mutableStateOf("720p") }

    LaunchedEffect(prefillUrl) {
        if (!prefillUrl.isNullOrBlank()) {
            urlInput = prefillUrl
        }
    }

    val notificationPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ -> }

    val triggerDownload: () -> Unit = {
        if (VideoDownloadManager.isValidHttpUrl(urlInput) &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            runCatching {
                notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        onStartDownload(urlInput, selectedQuality)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .testTag("video_downloader_dialog"),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(Color(0x9E000000))
                .clickable(onClick = onClose)
        )
        Column(
            modifier = Modifier
                .padding(12.dp)
                .widthIn(max = 420.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(Color(0xFF12152B))
                .border(1.dp, CyanAccent.copy(alpha = 0.45f), RoundedCornerShape(18.dp))
                .pointerInput(Unit) { detectTapGestures { } }
                .verticalScroll(rememberScrollState())
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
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
                        imageVector = Icons.Filled.Download,
                        contentDescription = null,
                        tint = CyanAccent,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "Video Downloader",
                        color = TextWhite,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                IconButton(
                    onClick = onClose,
                    modifier = Modifier
                        .size(30.dp)
                        .testTag("downloader_close_button")
                ) {
                    Icon(Icons.Filled.Close, contentDescription = "Close", tint = TextSlate)
                }
            }

            val defaultDirHint = if (VideoDownloadManager.isMp3Quality(selectedQuality)) {
                "Music / ${VideoDownloadManager.PUBLIC_FOLDER_NAME}"
            } else {
                "Movies / ${VideoDownloadManager.PUBLIC_FOLDER_NAME}"
            }
            Text(
                text = "Paste a TikTok, Instagram, Facebook, or direct MP4 URL. Saves to ${customDownloadDisplayPath ?: defaultDirHint}. Use ⋮ → YouTube for YouTube videos.",
                color = TextSlate,
                fontSize = 12.sp
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(CardDark)
                    .border(1.dp, VioletStroke, RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    if (urlInput.isEmpty()) {
                        Text(
                            text = "https://...",
                            color = TextDim,
                            fontSize = 12.5.sp
                        )
                    }
                    BasicTextField(
                        value = urlInput,
                        onValueChange = { urlInput = it },
                        singleLine = true,
                        textStyle = TextStyle(
                            color = TextWhite,
                            fontSize = 12.5.sp,
                            fontFamily = PlusJakartaFontFamily
                        ),
                        cursorBrush = SolidColor(CyanAccent),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("downloader_url_input")
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(CardSlate)
                        .clickable {
                            val clip = clipboard.getText()?.text
                            if (!clip.isNullOrBlank()) {
                                urlInput = clip.trim()
                            }
                        }
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Text("Paste", color = CyanAccent, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                }
            }

            Text(
                text = "Select Quality",
                color = TextWhite,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold
            )

            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(VideoDownloadManager.QUALITY_OPTIONS) { q ->
                    val selected = selectedQuality == q
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (selected) IndigoCore else CardDark)
                            .border(
                                width = 1.dp,
                                color = if (selected) CyanAccent else SubtleStroke,
                                shape = RoundedCornerShape(8.dp)
                            )
                            .clickable { selectedQuality = q }
                            .padding(horizontal = 12.dp, vertical = 7.dp)
                            .testTag("downloader_quality_$q")
                    ) {
                        Text(
                            text = q,
                            color = TextWhite,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            if (progress != null) {
                LinearProgressIndicator(
                    progress = { (progress / 100f).coerceIn(0f, 1f) },
                    color = CyanAccent,
                    trackColor = CardDark,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(999.dp))
                )
            }

            if (!statusMessage.isNullOrBlank()) {
                Text(
                    text = statusMessage,
                    color = CyanAccent,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
            }

            if (!errorMessage.isNullOrBlank()) {
                Text(
                    text = errorMessage,
                    color = Color(0xFFFCA5A5),
                    fontSize = 12.sp,
                    modifier = Modifier.testTag("downloader_error_text")
                )
            }

            if (progress == null && !lastDownloadedMediaUri.isNullOrBlank()) {
                val sizeLabel = lastDownloadedSizeBytes.takeIf { it > 0L }?.let {
                    " • ${VideoDownloadManager.formatBytes(it)}"
                }.orEmpty()
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF17213B))
                        .border(1.dp, CyanAccent.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                        .padding(10.dp)
                        .testTag("downloader_completed_panel"),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "${lastDownloadedTitle ?: "Download Complete"}$sizeLabel",
                        color = TextWhite,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Saved in Movies / ${lastDownloadedFolderName ?: VideoDownloadManager.PUBLIC_FOLDER_NAME}",
                        color = CyanAccent,
                        fontSize = 11.5.sp
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(10.dp))
                                .background(Brush.horizontalGradient(listOf(IndigoDeep, IndigoCore)))
                                .clickable(onClick = onPlayNow)
                                .padding(horizontal = 12.dp, vertical = 9.dp)
                                .testTag("downloader_play_now_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("Play Now", color = TextWhite, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(10.dp))
                                .background(CardDark)
                                .border(1.dp, CyanAccent.copy(alpha = 0.55f), RoundedCornerShape(10.dp))
                                .clickable(onClick = onOpenFolder)
                                .padding(horizontal = 12.dp, vertical = 9.dp)
                                .testTag("downloader_open_folder_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("Open Folder", color = CyanAccent, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (activeDownloadsCount > 0) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(CardDark)
                            .border(1.dp, CyanAccent.copy(alpha = 0.55f), RoundedCornerShape(10.dp))
                            .clickable(onClick = onOpenDownloads)
                            .padding(horizontal = 12.dp, vertical = 9.dp)
                            .testTag("downloader_open_queue_button")
                    ) {
                        Text(
                            text = "Downloads ($activeDownloadsCount)",
                            color = CyanAccent,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                } else {
                    Spacer(modifier = Modifier.width(1.dp))
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(onClick = onClose)
                            .padding(horizontal = 14.dp, vertical = 9.dp)
                    ) {
                        Text("Close", color = TextSlate, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(Brush.horizontalGradient(listOf(IndigoDeep, IndigoCore)))
                            .clickable(onClick = triggerDownload)
                            .padding(horizontal = 18.dp, vertical = 9.dp)
                            .testTag("downloader_start_button")
                    ) {
                        Text(
                            text = if (progress != null || activeDownloadsCount > 0) "Add to Queue" else "Download",
                            color = TextWhite,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ResumePlaybackDialog(
    video: VideoItem,
    positionSec: Long,
    remoteFocusIndex: Int = -1,
    onConfirmResume: () -> Unit,
    onCancelStartOver: () -> Unit,
    onDismiss: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0x9E000000))
            .clickable(onClick = onDismiss)
            .testTag("resume_playback_dialog"),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .padding(24.dp)
                .widthIn(max = 360.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(Color(0xFF12152B))
                .border(1.dp, CyanAccent.copy(alpha = 0.45f), RoundedCornerShape(18.dp))
                .clickable(enabled = false) {}
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Resume Playback",
                color = TextWhite,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Continue \"${video.title}\" from ${formatDurationClock(positionSec)}?",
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
                        .border(
                            width = if (remoteFocusIndex == 1) 2.dp else 1.dp,
                            color = if (remoteFocusIndex == 1) CyanAccent else SubtleStroke,
                            shape = RoundedCornerShape(10.dp)
                        )
                        .clickable(onClick = onCancelStartOver)
                        .padding(horizontal = 16.dp, vertical = 9.dp)
                        .testTag("resume_cancel_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Text("Cancel", color = TextSlate, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(modifier = Modifier.width(10.dp))
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(10.dp))
                        .background(Brush.horizontalGradient(listOf(IndigoDeep, IndigoCore)))
                        .then(
                            if (remoteFocusIndex == 0) {
                                Modifier.border(2.dp, CyanAccent, RoundedCornerShape(10.dp))
                            } else {
                                Modifier
                            }
                        )
                        .clickable(onClick = onConfirmResume)
                        .padding(horizontal = 20.dp, vertical = 9.dp)
                        .testTag("resume_ok_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Text("OK", color = TextWhite, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
fun DownloadSettingsCard(
    preferences: UserPreferences,
    onSelectFolder: (Uri?) -> Unit,
    onClearFolder: () -> Unit,
    onSetAllowWifi: (Boolean) -> Unit,
    onSetAllowMobileData: (Boolean) -> Unit,
    onSetMaxConcurrent: (Int) -> Unit,
    testTagPrefix: String = ""
) {
    val context = LocalContext.current
    val folderPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            runCatching {
                val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or
                    Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                context.contentResolver.takePersistableUriPermission(uri, flags)
            }
            onSelectFolder(uri)
        }
    }

    val currentLocationLabel = preferences.customDownloadDisplayPath?.takeIf { it.isNotBlank() }
        ?: "Default: Movies / ${VideoDownloadManager.YOUTUBE_PUBLIC_FOLDER_NAME} & ${VideoDownloadManager.PUBLIC_FOLDER_NAME}"
    val hasCustomLocation = !preferences.customDownloadTreeUri.isNullOrBlank()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(CardSlate)
            .border(1.dp, CyanAccent.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
            .padding(12.dp)
            .testTag("${testTagPrefix}download_settings_panel"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = "Download Settings",
            color = TextWhite,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(CardDark)
                .border(1.dp, SubtleStroke, RoundedCornerShape(10.dp))
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Folder,
                    contentDescription = null,
                    tint = CyanAccent,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "Download Location / Storage Folder",
                    color = TextWhite,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Text(
                text = currentLocationLabel,
                color = CyanAccent,
                fontSize = 11.5.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.testTag("${testTagPrefix}download_location_label")
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(9.dp))
                        .background(Brush.horizontalGradient(listOf(IndigoDeep, IndigoCore)))
                        .clickable {
                            runCatching {
                                val initial = preferences.customDownloadTreeUri?.let { Uri.parse(it) }
                                folderPickerLauncher.launch(initial)
                            }
                        }
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                        .testTag("${testTagPrefix}choose_download_folder_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Choose Folder (Internal / SD Card / USB)",
                        color = TextWhite,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (hasCustomLocation) {
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(9.dp))
                            .background(CardSlate)
                            .border(1.dp, SubtleStroke, RoundedCornerShape(9.dp))
                            .clickable(onClick = onClearFolder)
                            .padding(horizontal = 10.dp, vertical = 8.dp)
                            .testTag("${testTagPrefix}reset_download_folder_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Reset",
                            color = TextSlate,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(CardDark)
                .border(1.dp, SubtleStroke, RoundedCornerShape(10.dp))
                .clickable { onSetAllowWifi(!preferences.allowWifiDownload) }
                .padding(horizontal = 10.dp, vertical = 6.dp)
                .testTag("${testTagPrefix}download_wifi_row"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Wi-Fi Download", color = TextWhite, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                Text("Download when connected to Wi-Fi / Ethernet", color = TextDim, fontSize = 11.sp)
            }
            Switch(
                checked = preferences.allowWifiDownload,
                onCheckedChange = onSetAllowWifi,
                modifier = Modifier.testTag("${testTagPrefix}download_wifi_switch"),
                colors = SwitchDefaults.colors(
                    checkedThumbColor = TextWhite,
                    checkedTrackColor = CyanAccent,
                    uncheckedThumbColor = TextSlate,
                    uncheckedTrackColor = CardSlate
                )
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(CardDark)
                .border(1.dp, SubtleStroke, RoundedCornerShape(10.dp))
                .clickable { onSetAllowMobileData(!preferences.allowMobileDataDownload) }
                .padding(horizontal = 10.dp, vertical = 6.dp)
                .testTag("${testTagPrefix}download_mobile_data_row"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Mobile Data Download", color = TextWhite, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                Text("Download over cellular mobile data", color = TextDim, fontSize = 11.sp)
            }
            Switch(
                checked = preferences.allowMobileDataDownload,
                onCheckedChange = onSetAllowMobileData,
                modifier = Modifier.testTag("${testTagPrefix}download_mobile_data_switch"),
                colors = SwitchDefaults.colors(
                    checkedThumbColor = TextWhite,
                    checkedTrackColor = CyanAccent,
                    uncheckedThumbColor = TextSlate,
                    uncheckedTrackColor = CardSlate
                )
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(CardDark)
                .border(1.dp, SubtleStroke, RoundedCornerShape(10.dp))
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Concurrent Downloads",
                    color = TextWhite,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "${preferences.maxConcurrentDownloads.coerceIn(1, 6)} at once",
                    color = CyanAccent,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                (1..6).forEach { limit ->
                    val selected = preferences.maxConcurrentDownloads.coerceIn(1, 6) == limit
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (selected) IndigoCore else CardSlate)
                            .border(
                                width = 1.dp,
                                color = if (selected) CyanAccent else SubtleStroke,
                                shape = RoundedCornerShape(8.dp)
                            )
                            .clickable { onSetMaxConcurrent(limit) }
                            .testTag("${testTagPrefix}concurrent_limit_$limit"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = limit.toString(),
                            color = TextWhite,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun DownloadsManagerOverlay(
    activeDownloads: List<ActiveDownloadItem>,
    completedDownloads: List<CompletedDownloadItem> = emptyList(),
    preferences: UserPreferences = UserPreferences(),
    showDownloadSettings: Boolean = false,
    lastDownloadedTitle: String? = null,
    lastDownloadedFolderName: String? = null,
    lastDownloadedMediaUri: String? = null,
    lastDownloadedSizeBytes: Long = 0L,
    onCancelDownload: (String) -> Unit,
    onPauseDownload: (String) -> Unit = {},
    onResumeDownload: (String) -> Unit = {},
    onRetryDownload: (String) -> Unit = {},
    onToggleDownloadSettings: () -> Unit = {},
    onSelectCustomFolder: (Uri?) -> Unit = {},
    onClearCustomFolder: () -> Unit = {},
    onSetAllowWifi: (Boolean) -> Unit = {},
    onSetAllowMobileData: (Boolean) -> Unit = {},
    onSetMaxConcurrent: (Int) -> Unit = {},
    onPlayLastDownloaded: () -> Unit = {},
    onOpenLastDownloadedFolder: () -> Unit = {},
    onPlayCompletedDownload: (CompletedDownloadItem) -> Unit = {},
    onRemoveCompletedDownload: (String) -> Unit = {},
    onClearCompletedDownloads: () -> Unit = {},
    onClose: () -> Unit
) {
    val activeLocationSummary = preferences.customDownloadDisplayPath?.takeIf { it.isNotBlank() }
        ?: "Movies / ${VideoDownloadManager.PUBLIC_FOLDER_NAME}"

    Box(
        modifier = Modifier
            .fillMaxSize()
            .testTag("downloads_screen"),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(Color(0xB805060D))
                .clickable(onClick = onClose)
        )
        Column(
            modifier = Modifier
                .padding(14.dp)
                .widthIn(max = 460.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(Color(0xFF12152B))
                .border(1.dp, CyanAccent.copy(alpha = 0.45f), RoundedCornerShape(20.dp))
                .pointerInput(Unit) { detectTapGestures { } }
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Download,
                        contentDescription = null,
                        tint = CyanAccent,
                        modifier = Modifier.size(22.dp)
                    )
                    Column {
                        Text(
                            text = if (activeDownloads.isNotEmpty()) {
                                "Downloads (${activeDownloads.size} active)"
                            } else {
                                "Downloads"
                            },
                            color = TextWhite,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Saves to $activeLocationSummary",
                            color = TextSlate,
                            fontSize = 11.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onToggleDownloadSettings,
                        modifier = Modifier.testTag("download_settings_toggle_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Settings,
                            contentDescription = "Download Settings",
                            tint = if (showDownloadSettings) CyanAccent else TextWhite
                        )
                    }
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier.testTag("downloads_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Close Downloads",
                            tint = TextWhite
                        )
                    }
                }
            }

            if (showDownloadSettings) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    DownloadSettingsCard(
                        preferences = preferences,
                        onSelectFolder = onSelectCustomFolder,
                        onClearFolder = onClearCustomFolder,
                        onSetAllowWifi = onSetAllowWifi,
                        onSetAllowMobileData = onSetAllowMobileData,
                        onSetMaxConcurrent = onSetMaxConcurrent
                    )
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                if (activeDownloads.isEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(CardDark)
                            .border(1.dp, SubtleStroke, RoundedCornerShape(14.dp))
                            .padding(horizontal = 16.dp, vertical = 18.dp)
                            .testTag("downloads_empty_state"),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "No Active Downloads",
                            color = TextWhite,
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Any ongoing YouTube or Video Downloader transfer appears here and clears automatically once saved. Tap the gear icon above to change Download Settings.",
                            color = TextSlate,
                            fontSize = 12.sp
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 80.dp, max = 180.dp)
                            .testTag("downloads_active_list"),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(
                            items = activeDownloads,
                            key = { it.id }
                        ) { item ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(CardDark)
                                    .border(1.dp, IndigoCore.copy(alpha = 0.4f), RoundedCornerShape(14.dp))
                                    .padding(12.dp)
                                    .testTag("active_download_item_${item.id}"),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = item.title,
                                        color = TextWhite,
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    if (item.isFailed) {
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(999.dp))
                                                .background(Color(0x33EF4444))
                                                .padding(horizontal = 8.dp, vertical = 2.dp)
                                        ) {
                                            Text(
                                                text = "Failed",
                                                color = Color(0xFFFCA5A5),
                                                fontSize = 10.5.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(6.dp))
                                    } else if (item.isPaused) {
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(999.dp))
                                                .background(Color(0x33F59E0B))
                                                .padding(horizontal = 8.dp, vertical = 2.dp)
                                        ) {
                                            Text(
                                                text = "Paused",
                                                color = Color(0xFFFCD34D),
                                                fontSize = 10.5.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(6.dp))
                                    } else if (item.isQueued) {
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(999.dp))
                                                .background(
                                                    if (item.isWaitingNetwork) Color(0x33F59E0B) else Color(0x2A38BDF8)
                                                )
                                                .padding(horizontal = 8.dp, vertical = 2.dp)
                                        ) {
                                            Text(
                                                text = if (item.isWaitingNetwork) "Waiting" else "Queued",
                                                color = if (item.isWaitingNetwork) Color(0xFFFCD34D) else CyanAccent,
                                                fontSize = 10.5.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(6.dp))
                                    }
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(999.dp))
                                            .background(IndigoDeep)
                                            .padding(horizontal = 8.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            text = item.qualityLabel,
                                            color = CyanAccent,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                                Text(
                                    text = item.targetFolderName,
                                    color = TextDim,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                LinearProgressIndicator(
                                    progress = { (item.percent / 100f).coerceIn(0f, 1f) },
                                    color = when {
                                        item.isFailed -> Color(0xFFFCA5A5)
                                        item.isPaused -> Color(0xFFFCD34D)
                                        else -> CyanAccent
                                    },
                                    trackColor = Color(0x33FFFFFF),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(999.dp))
                                )
                                Text(
                                    text = item.statusText,
                                    color = when {
                                        item.isFailed -> Color(0xFFFCA5A5)
                                        item.isPaused || item.isWaitingNetwork -> Color(0xFFFCD34D)
                                        else -> CyanAccent
                                    },
                                    fontSize = 11.5.sp,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (!item.isFailed) {
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(if (item.isPaused) Color(0x2A22C55E) else Color(0x2AF59E0B))
                                                .border(
                                                    width = 1.dp,
                                                    color = if (item.isPaused) Color(0x6686EFAC) else Color(0x66FCD34D),
                                                    shape = RoundedCornerShape(8.dp)
                                                )
                                                .clickable {
                                                    if (item.isPaused) onResumeDownload(item.id)
                                                    else onPauseDownload(item.id)
                                                }
                                                .padding(horizontal = 10.dp, vertical = 5.dp)
                                                .testTag("download_pause_resume_${item.id}")
                                        ) {
                                            Text(
                                                text = if (item.isPaused) "Resume" else "Pause",
                                                color = if (item.isPaused) Color(0xFF86EFAC) else Color(0xFFFCD34D),
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(Color(0x2A38BDF8))
                                            .border(1.dp, CyanAccent.copy(alpha = 0.55f), RoundedCornerShape(8.dp))
                                            .clickable { onRetryDownload(item.id) }
                                            .padding(horizontal = 10.dp, vertical = 5.dp)
                                            .testTag("download_retry_${item.id}")
                                    ) {
                                        Text(
                                            text = "Retry",
                                            color = CyanAccent,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(Color(0x2AEF4444))
                                            .border(1.dp, Color(0x66FCA5A5), RoundedCornerShape(8.dp))
                                            .clickable { onCancelDownload(item.id) }
                                            .padding(horizontal = 10.dp, vertical = 5.dp)
                                            .testTag("download_cancel_${item.id}")
                                    ) {
                                        Text(
                                            text = "Cancel",
                                            color = Color(0xFFFCA5A5),
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (!lastDownloadedMediaUri.isNullOrBlank()) {
                    val sizeLabel = lastDownloadedSizeBytes.takeIf { it > 0L }?.let {
                        " • ${VideoDownloadManager.formatBytes(it)}"
                    }.orEmpty()
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFF17213B))
                            .border(1.dp, CyanAccent.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                            .padding(10.dp)
                            .testTag("downloads_last_saved_panel"),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Last Saved: ${lastDownloadedTitle ?: "Video"}$sizeLabel",
                            color = TextWhite,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Saved in ${lastDownloadedFolderName ?: activeLocationSummary}",
                            color = CyanAccent,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(Brush.horizontalGradient(listOf(IndigoDeep, IndigoCore)))
                                    .clickable(onClick = onPlayLastDownloaded)
                                    .padding(horizontal = 10.dp, vertical = 8.dp)
                                    .testTag("downloads_play_now_button"),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("Play Now", color = TextWhite, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(CardDark)
                                    .border(1.dp, CyanAccent.copy(alpha = 0.55f), RoundedCornerShape(9.dp))
                                    .clickable(onClick = onOpenLastDownloadedFolder)
                                    .padding(horizontal = 10.dp, vertical = 8.dp)
                                    .testTag("downloads_open_folder_button"),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("Open Folder", color = CyanAccent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                if (completedDownloads.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Saved Downloads (${completedDownloads.size})",
                            color = TextWhite,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(onClick = onClearCompletedDownloads)
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                                .testTag("downloads_clear_completed_button")
                        ) {
                            Text(
                                text = "Clear History",
                                color = Color(0xFFFCA5A5),
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 80.dp, max = 180.dp)
                            .testTag("downloads_completed_list"),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(
                            items = completedDownloads,
                            key = { "done_${it.id}" }
                        ) { doneItem ->
                            val sizeLabel = doneItem.totalBytes.takeIf { it > 0L }?.let {
                                " • ${VideoDownloadManager.formatBytes(it)}"
                            }.orEmpty()
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(CardDark)
                                    .border(1.dp, SubtleStroke, RoundedCornerShape(12.dp))
                                    .padding(horizontal = 10.dp, vertical = 8.dp)
                                    .testTag("completed_download_item_${doneItem.id}"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = if (doneItem.isAudio) Icons.Filled.MusicNote else Icons.Filled.PlayCircle,
                                    contentDescription = null,
                                    tint = CyanAccent,
                                    modifier = Modifier.size(20.dp)
                                )
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = doneItem.title,
                                        color = TextWhite,
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${doneItem.qualityLabel} • ${doneItem.folderName}$sizeLabel",
                                        color = TextDim,
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(Color(0x2A38BDF8))
                                        .border(1.dp, CyanAccent.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                                        .clickable { onPlayCompletedDownload(doneItem) }
                                        .padding(horizontal = 9.dp, vertical = 5.dp)
                                        .testTag("completed_play_${doneItem.id}")
                                ) {
                                    Text("Play", color = CyanAccent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(Color(0x2AEF4444))
                                        .clickable { onRemoveCompletedDownload(doneItem.id) }
                                        .padding(horizontal = 7.dp, vertical = 5.dp)
                                        .testTag("completed_remove_${doneItem.id}")
                                ) {
                                    Text("×", color = Color(0xFFFCA5A5), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
                }
            }
        }
    }
}


