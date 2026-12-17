package com.example

import android.app.PictureInPictureParams
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.util.Rational
import android.view.KeyEvent
import android.view.MotionEvent
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.core.tween
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.data.VideoDownloadManager
import com.example.model.BottomNavTab
import com.example.model.HomeVideoCategory
import com.example.model.ZingChannel
import com.example.ui.ZingPlayerViewModel
import com.example.ui.components.RemoteControlStrip
import com.example.ui.components.RemoteHomeMenuModal
import com.example.ui.components.RemoteTouchBlockerOverlay
import com.example.ui.components.rememberZingScreenProfile
import com.example.ui.remote.REMOTE_HOME_MENU_ENTRIES
import com.example.ui.remote.RemoteStripAction
import com.example.ui.remote.buildStripActionsForContext
import com.example.ott.OttAppId
import com.example.ui.screens.OttAppScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.PlayerScreen
import com.example.ui.screens.ShortsPlayerScreen
import com.example.ui.screens.TikTokBrowserScreen
import com.example.ui.screens.YouTubeBrowserScreen
import com.example.ui.screens.ZingTvScreen
import com.example.ui.theme.ZingPlayerTheme

const val ROUTE_HOME = "home"
const val ROUTE_PLAYER = "player"
const val ROUTE_SHORTS = "shorts"
const val ROUTE_YOUTUBE = "youtube"
const val ROUTE_TIKTOK = "tiktok"
const val ROUTE_ZING_TV = "zing_tv"
const val ROUTE_ZING_KIDS = "zing_kids"
const val ROUTE_OTT_APP = "ott_app/{appId}"

fun routeOttApp(appId: OttAppId): String = "ott_app/${appId.routeKey}"

class MainActivity : ComponentActivity() {
    private val sharedUrlState = mutableStateOf<String?>(null)
    private var activeViewModel: ZingPlayerViewModel? = null
    private var shouldAutoEnterPipOnLeave: Boolean = false
    private var pipAspectWidth: Int = 16
    private var pipAspectHeight: Int = 9

    override fun dispatchTouchEvent(ev: MotionEvent?): Boolean {
        if (activeViewModel?.remoteController?.state?.value?.isRemoteModeActive == true) {
            return true
        }
        return super.dispatchTouchEvent(ev)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Prevent creating a fresh root instance over an active backgrounded task when returning via launcher icon.
        if (!isTaskRoot &&
            intent?.hasCategory(Intent.CATEGORY_LAUNCHER) == true &&
            intent?.action == Intent.ACTION_MAIN
        ) {
            finish()
            return
        }

        handleIncomingShareIntent(intent)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        setContent {
            ZingPlayerTheme {
                val navController = rememberNavController()
                val viewModel: ZingPlayerViewModel = viewModel()
                val uiState by viewModel.uiState.collectAsStateWithLifecycle()
                val incomingSharedUrl by sharedUrlState
                val navBackStackEntry by navController.currentBackStackEntryAsState()

                SideEffect {
                    activeViewModel = viewModel
                    val currentRoute = navBackStackEntry?.destination?.route
                    val activelyPlaying = uiState.isPlaying || viewModel.exoPlayer.playWhenReady
                    shouldAutoEnterPipOnLeave = currentRoute == ROUTE_PLAYER &&
                        activelyPlaying &&
                        !uiState.isAudioOnlyMode &&
                        !uiState.controlsLocked &&
                        uiState.isBackgroundPlayEnabled
                    val isPortrait = uiState.currentVideo?.aspectHintPortrait == true
                    pipAspectWidth = if (isPortrait) 9 else 16
                    pipAspectHeight = if (isPortrait) 16 else 9
                }

                ZingAppRoot(
                    viewModel = viewModel,
                    navController = navController,
                    incomingSharedUrl = incomingSharedUrl,
                    onClearSharedUrl = { sharedUrlState.value = null }
                )
            }
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (Build.VERSION.SDK_INT in Build.VERSION_CODES.O until Build.VERSION_CODES.S &&
            shouldAutoEnterPipOnLeave &&
            !isInPictureInPictureMode
        ) {
            runCatching {
                val params = PictureInPictureParams.Builder()
                    .setAspectRatio(Rational(pipAspectWidth, pipAspectHeight))
                    .build()
                enterPictureInPictureMode(params)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingShareIntent(intent)
    }

    private fun handleIncomingShareIntent(intent: Intent?) {
        if (intent?.action == Intent.ACTION_SEND && intent.type == "text/plain") {
            val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT)
            if (!sharedText.isNullOrBlank()) {
                sharedUrlState.value = sharedText
            }
        }
    }
}

@Composable
fun ZingAppRoot(
    viewModel: ZingPlayerViewModel,
    navController: NavHostController = rememberNavController(),
    incomingSharedUrl: String? = null,
    onClearSharedUrl: () -> Unit = {}
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val remoteUiState by viewModel.remoteController.state.collectAsStateWithLifecycle()
    val screenProfile = rememberZingScreenProfile()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route ?: ROUTE_HOME
    var isZingTvFullscreen by remember { mutableStateOf(false) }

    val rootFocusRequester = remember { FocusRequester() }
    var remoteFocusRestoreTick by remember { mutableIntStateOf(0) }

    LaunchedEffect(
        remoteUiState.isRemoteModeActive,
        remoteFocusRestoreTick,
        currentRoute,
        remoteUiState.showRemoteMenu,
        uiState.showTvChannelScheduleDialog,
        uiState.showSettingsDialog,
        uiState.showDownloadsDialog,
        uiState.showDownloaderDialog,
        uiState.showDeletedVideosScreen
    ) {
        runCatching { rootFocusRequester.requestFocus() }
    }

    LaunchedEffect(currentRoute) {
        if (currentRoute != ROUTE_ZING_TV && currentRoute != ROUTE_ZING_KIDS) {
            isZingTvFullscreen = false
        }
        viewModel.remoteController.resetPageFocus(0)
        viewModel.remoteController.resetStripSelection()
        viewModel.remoteController.setFocusInPageContent(false)
    }

    LaunchedEffect(incomingSharedUrl) {
        val url = incomingSharedUrl
        if (!url.isNullOrBlank()) {
            val firstUrl = VideoDownloadManager.extractFirstUrl(url)
            if (firstUrl != null && VideoDownloadManager.isYouTubeUrl(firstUrl)) {
                viewModel.openYouTubeWithUrl(firstUrl)
                navController.navigate(ROUTE_YOUTUBE) {
                    launchSingleTop = true
                }
            } else {
                viewModel.openDownloaderWithUrl(url)
            }
            onClearSharedUrl()
        }
    }

    LaunchedEffect(uiState.shouldAutoRestoreShortsOnLaunch) {
        if (uiState.shouldAutoRestoreShortsOnLaunch && incomingSharedUrl.isNullOrBlank()) {
            viewModel.consumeAutoRestoreShortsFlag()
            viewModel.openShortsPlayer(restoreSavedVideoId = true)
            navController.navigate(ROUTE_SHORTS) {
                launchSingleTop = true
            }
        }
    }

    val hasPopupOpen = uiState.resumePromptVideo != null || uiState.showDeleteSelectedDialog
    val isLiveChannelRoute = currentRoute == ROUTE_ZING_TV || currentRoute == ROUTE_ZING_KIDS
    val activeChannelGuideEntries = if (currentRoute == ROUTE_ZING_KIDS) {
        uiState.zingKidsGuideEntries
    } else {
        uiState.zingTvGuideEntries
    }
    val isZingTvPlaying = if (currentRoute == ROUTE_ZING_KIDS) {
        uiState.zingKidsSnapshot !is com.example.model.ZingTvBroadcastSnapshot.NoTvShows &&
            uiState.zingKidsSnapshot != null
    } else {
        uiState.zingTvSnapshot !is com.example.model.ZingTvBroadcastSnapshot.NoTvShows
    }
    val stripActions = remember(
        currentRoute,
        isZingTvFullscreen,
        isZingTvPlaying,
        activeChannelGuideEntries.size,
        remoteUiState.showRemoteMenu,
        hasPopupOpen,
        uiState.showTvChannelScheduleDialog,
        uiState.showSettingsDialog,
        uiState.showDownloadsDialog,
        uiState.showDownloaderDialog,
        uiState.showDeletedVideosScreen
    ) {
        buildStripActionsForContext(
            route = currentRoute,
            isZingTvFullscreen = isZingTvFullscreen,
            isZingTvPlaying = isZingTvPlaying,
            hasZingTvGuide = activeChannelGuideEntries.isNotEmpty(),
            isRemoteMenuOpen = remoteUiState.showRemoteMenu,
            hasPopupOpen = hasPopupOpen,
            hasScheduleOpen = uiState.showTvChannelScheduleDialog,
            hasSettingsOpen = uiState.showSettingsDialog,
            hasDownloadsOpen = uiState.showDownloadsDialog,
            hasDownloaderOpen = uiState.showDownloaderDialog,
            hasDeletedOpen = uiState.showDeletedVideosScreen
        )
    }

    val scheduleSelectableCount = remember(uiState.movieVideos, uiState.tvShowVideos, uiState.videos) {
        (uiState.movieVideos + uiState.tvShowVideos + uiState.videos).distinctBy { it.id }.size.coerceAtLeast(1)
    }

    val openPlayerRoute: () -> Unit = {
        navController.navigate(ROUTE_PLAYER) { launchSingleTop = true }
    }

    val executeMenuEntry: (String) -> Unit = { entryId ->
        viewModel.remoteController.closeRemoteMenu()
        when (entryId) {
            "refresh" -> viewModel.scanAllDeviceVideos(showFeedbackToast = true)
            "tv_schedule" -> viewModel.openTvChannelScheduleDialog()
            "youtube" -> {
                viewModel.openYouTubeWithUrl(null)
                navController.navigate(ROUTE_YOUTUBE) { launchSingleTop = true }
            }
            "tiktok" -> {
                viewModel.openTikTokWithUrl(null)
                navController.navigate(ROUTE_TIKTOK) { launchSingleTop = true }
            }
            "downloader" -> viewModel.openDownloaderDialog()
            "downloads" -> viewModel.openDownloadsDialog()
            "trash" -> viewModel.openDeletedVideosScreen()
            "settings" -> viewModel.openSettingsDialog()
        }
    }

    val handleRemoteBack: () -> Unit = {
        when {
            remoteUiState.showRemoteMenu -> viewModel.remoteController.closeRemoteMenu()
            uiState.resumePromptVideo != null -> viewModel.dismissResumePrompt()
            uiState.showDeleteSelectedDialog -> viewModel.cancelDeleteSelectedVideos()
            uiState.showTvChannelScheduleDialog -> viewModel.closeTvChannelScheduleDialog()
            uiState.showZingKidsPlaylistDialog -> viewModel.closeZingKidsPlaylistDialog()
            uiState.showDownloadsDialog -> viewModel.closeDownloadsDialog()
            uiState.showDownloaderDialog -> viewModel.closeDownloaderDialog()
            uiState.showSettingsDialog -> viewModel.closeSettingsDialog()
            uiState.showDeletedVideosScreen -> viewModel.closeDeletedVideosScreen()
            currentRoute == ROUTE_ZING_TV || currentRoute == ROUTE_ZING_KIDS -> {
                if (isZingTvFullscreen) {
                    viewModel.remoteController.triggerZingTvFullscreenSignal()
                } else {
                    if (currentRoute == ROUTE_ZING_KIDS) viewModel.closeZingKids() else viewModel.closeZingTv()
                    navController.popBackStack()
                }
            }
            currentRoute == ROUTE_PLAYER -> {
                viewModel.closeVideo()
                navController.popBackStack()
            }
            currentRoute == ROUTE_SHORTS -> {
                viewModel.closeShortsPlayer()
                navController.popBackStack()
            }
            currentRoute == ROUTE_OTT_APP -> {
                viewModel.closeOttApp()
                navController.popBackStack()
            }
            currentRoute == ROUTE_YOUTUBE || currentRoute == ROUTE_TIKTOK -> {
                navController.popBackStack()
            }
            uiState.selectedVideoIds.isNotEmpty() -> viewModel.clearVideoSelection()
            uiState.isSearchOpen -> viewModel.toggleSearch()
            uiState.activeBottomTab == BottomNavTab.HOME && uiState.selectedHomeCategory != null -> viewModel.closeHomeCategory()
            uiState.activeBottomTab == BottomNavTab.FOLDERS && uiState.selectedFolderName != null -> viewModel.closeFolder()
            uiState.activeBottomTab != BottomNavTab.HOME -> viewModel.selectBottomTab(BottomNavTab.HOME)
            else -> viewModel.remoteController.setFocusInPageContent(false)
        }
    }

    val computeHomePageItemCount: () -> Int = {
        when (uiState.activeBottomTab) {
            BottomNavTab.HOME -> {
                val cat = uiState.selectedHomeCategory
                if (cat != null) {
                    when (cat) {
                        HomeVideoCategory.SHORT_VIDEOS -> uiState.shortVideos.size
                        HomeVideoCategory.TV_SHOWS -> uiState.tvShowVideos.size
                        HomeVideoCategory.MOVIES -> uiState.movieVideos.size
                    }.coerceAtLeast(1)
                } else {
                    // 0 = Zing TV, 1 = Zing Kids, 2 = ARY Plus, 3 = Tamasha, 4..N = filtered videos
                    (4 + uiState.filteredVideos.size).coerceAtLeast(4)
                }
            }
            BottomNavTab.VIDEOS -> uiState.filteredVideos.size.coerceAtLeast(1)
            BottomNavTab.FOLDERS -> {
                val activeFolder = uiState.selectedFolderName?.let { name ->
                    uiState.folderGroups.firstOrNull { it.name == name }
                }
                (activeFolder?.videos?.size ?: uiState.folderGroups.size).coerceAtLeast(1)
            }
            BottomNavTab.SHORTS -> 1
        }
    }

    val executeFocusedPageConfirm: () -> Unit = {
        when (currentRoute) {
            ROUTE_ZING_TV, ROUTE_ZING_KIDS -> {
                viewModel.remoteController.triggerZingTvLiveSignal()
            }
            ROUTE_PLAYER -> viewModel.togglePlayPause()
            ROUTE_SHORTS -> viewModel.togglePlayPause()
            ROUTE_HOME -> {
                val idx = remoteUiState.pageFocusIndex.coerceAtLeast(0)
                when (uiState.activeBottomTab) {
                    BottomNavTab.HOME -> {
                        val cat = uiState.selectedHomeCategory
                        if (cat != null) {
                            val list = when (cat) {
                                HomeVideoCategory.SHORT_VIDEOS -> uiState.shortVideos
                                HomeVideoCategory.TV_SHOWS -> uiState.tvShowVideos
                                HomeVideoCategory.MOVIES -> uiState.movieVideos
                            }
                            list.getOrNull(idx)?.let { v ->
                                if (viewModel.requestOpenVideo(v)) openPlayerRoute()
                            }
                        } else if (idx == 0) {
                            viewModel.openZingTv()
                            navController.navigate(ROUTE_ZING_TV) { launchSingleTop = true }
                        } else if (idx == 1) {
                            viewModel.openZingKids()
                            navController.navigate(ROUTE_ZING_KIDS) { launchSingleTop = true }
                        } else if (idx == 2) {
                            if (!viewModel.openOttApp(OttAppId.ARY_PLUS)) {
                                navController.navigate(routeOttApp(OttAppId.ARY_PLUS)) { launchSingleTop = true }
                            }
                        } else if (idx == 3) {
                            if (!viewModel.openOttApp(OttAppId.TAMASHA)) {
                                navController.navigate(routeOttApp(OttAppId.TAMASHA)) { launchSingleTop = true }
                            }
                        } else {
                            uiState.filteredVideos.getOrNull(idx - 4)?.let { v ->
                                if (viewModel.requestOpenVideo(v)) openPlayerRoute()
                            }
                        }
                    }
                    BottomNavTab.VIDEOS -> {
                        uiState.filteredVideos.getOrNull(idx)?.let { v ->
                            if (viewModel.requestOpenVideo(v)) openPlayerRoute()
                        }
                    }
                    BottomNavTab.FOLDERS -> {
                        val activeFolder = uiState.selectedFolderName?.let { name ->
                            uiState.folderGroups.firstOrNull { it.name == name }
                        }
                        if (activeFolder != null) {
                            activeFolder.videos.getOrNull(idx)?.let { v ->
                                if (viewModel.requestOpenVideo(v)) openPlayerRoute()
                            }
                        } else {
                            uiState.folderGroups.getOrNull(idx)?.let { grp ->
                                viewModel.openFolder(grp.name)
                                viewModel.remoteController.resetPageFocus(0)
                            }
                        }
                    }
                    BottomNavTab.SHORTS -> Unit
                }
            }
        }
    }

    val executeStripAction: (RemoteStripAction) -> Unit = { action ->
        when (action) {
            RemoteStripAction.HOME -> {
                viewModel.selectBottomTab(BottomNavTab.HOME)
                viewModel.remoteController.setFocusInPageContent(false)
            }
            RemoteStripAction.VIDEOS -> {
                viewModel.selectBottomTab(BottomNavTab.VIDEOS)
                viewModel.remoteController.setFocusInPageContent(false)
            }
            RemoteStripAction.FOLDERS -> {
                viewModel.selectBottomTab(BottomNavTab.FOLDERS)
                viewModel.remoteController.setFocusInPageContent(false)
            }
            RemoteStripAction.SHORTS -> {
                viewModel.openShortsPlayer(restoreSavedVideoId = true)
                navController.navigate(ROUTE_SHORTS) { launchSingleTop = true }
            }
            RemoteStripAction.ZING_TV -> {
                viewModel.openZingTv()
                navController.navigate(ROUTE_ZING_TV) { launchSingleTop = true }
            }
            RemoteStripAction.MENU -> viewModel.remoteController.openRemoteMenu()
            RemoteStripAction.TV_SCHEDULE -> viewModel.openTvChannelScheduleDialog()
            RemoteStripAction.DOWNLOADS -> viewModel.openDownloadsDialog()
            RemoteStripAction.SETTINGS -> viewModel.openSettingsDialog()
            RemoteStripAction.TRASH -> viewModel.openDeletedVideosScreen()
            RemoteStripAction.YOUTUBE -> {
                viewModel.openYouTubeWithUrl(null)
                navController.navigate(ROUTE_YOUTUBE) { launchSingleTop = true }
            }
            RemoteStripAction.TIKTOK -> {
                viewModel.openTikTokWithUrl(null)
                navController.navigate(ROUTE_TIKTOK) { launchSingleTop = true }
            }
            RemoteStripAction.SEARCH -> viewModel.toggleSearch()
            RemoteStripAction.OPEN_FOCUSED -> executeFocusedPageConfirm()
            RemoteStripAction.BACK -> handleRemoteBack()
            RemoteStripAction.TV_LIVE -> viewModel.remoteController.triggerZingTvLiveSignal()
            RemoteStripAction.TV_FULLSCREEN,
            RemoteStripAction.TV_EXIT_FULLSCREEN -> viewModel.remoteController.triggerZingTvFullscreenSignal()
            RemoteStripAction.TV_ROTATE -> viewModel.remoteController.triggerZingTvRotateSignal()
            RemoteStripAction.TV_GUIDE_UP -> {
                viewModel.remoteController.stepZingTvGuideFocus(-1, activeChannelGuideEntries.size.coerceAtLeast(1))
            }
            RemoteStripAction.TV_GUIDE_DOWN -> {
                viewModel.remoteController.stepZingTvGuideFocus(1, activeChannelGuideEntries.size.coerceAtLeast(1))
            }
            RemoteStripAction.PLAY_PAUSE -> viewModel.togglePlayPause()
            RemoteStripAction.PREV_ITEM -> {
                if (currentRoute == ROUTE_SHORTS) viewModel.stepShortPage(-1)
                else viewModel.stepVideo(-1)
            }
            RemoteStripAction.NEXT_ITEM -> {
                if (currentRoute == ROUTE_SHORTS) viewModel.stepShortPage(1)
                else viewModel.stepVideo(1)
            }
            RemoteStripAction.SEEK_BACK_10 -> viewModel.seekBySeconds(-10)
            RemoteStripAction.SEEK_FWD_10 -> viewModel.seekBySeconds(10)
            RemoteStripAction.VOL_DOWN -> viewModel.stepVolume(-10)
            RemoteStripAction.VOL_UP -> viewModel.stepVolume(10)
            RemoteStripAction.ROTATE_SCREEN -> viewModel.remoteController.triggerPlayerRotateSignal()
            RemoteStripAction.SPEED -> viewModel.cycleSpeed()
            RemoteStripAction.ASPECT -> viewModel.cycleAspectMode()
            RemoteStripAction.LOCK -> viewModel.toggleLock()
            RemoteStripAction.MUTE_AUDIO -> viewModel.toggleShortsAudio()
            RemoteStripAction.AUTO_SCROLL -> viewModel.toggleShortsAutoScroll()
            RemoteStripAction.REFRESH_VIDEOS -> viewModel.scanAllDeviceVideos(showFeedbackToast = true)
            RemoteStripAction.DOWNLOADER_OPEN -> viewModel.openDownloaderDialog()
            RemoteStripAction.GALLERY_PICK -> viewModel.remoteController.triggerScheduleGalleryPick()
            RemoteStripAction.NAV_UP -> {
                when {
                    remoteUiState.showRemoteMenu -> viewModel.remoteController.moveRemoteMenu(-1)
                    uiState.showTvChannelScheduleDialog -> viewModel.remoteController.stepScheduleFocusRow(-1, 5)
                    uiState.showSettingsDialog -> viewModel.remoteController.stepSettingsFocus(-1, 6)
                    currentRoute == ROUTE_YOUTUBE || currentRoute == ROUTE_TIKTOK ->
                        viewModel.remoteController.triggerBrowserScroll(-1)
                    else -> viewModel.remoteController.movePageFocus(-1, computeHomePageItemCount())
                }
            }
            RemoteStripAction.NAV_DOWN -> {
                when {
                    remoteUiState.showRemoteMenu -> viewModel.remoteController.moveRemoteMenu(1)
                    uiState.showTvChannelScheduleDialog -> viewModel.remoteController.stepScheduleFocusRow(1, 5)
                    uiState.showSettingsDialog -> viewModel.remoteController.stepSettingsFocus(1, 6)
                    currentRoute == ROUTE_YOUTUBE || currentRoute == ROUTE_TIKTOK ->
                        viewModel.remoteController.triggerBrowserScroll(1)
                    else -> viewModel.remoteController.movePageFocus(1, computeHomePageItemCount())
                }
            }
            RemoteStripAction.NAV_LEFT -> {
                when {
                    hasPopupOpen -> viewModel.remoteController.togglePopupFocus()
                    uiState.showTvChannelScheduleDialog -> viewModel.remoteController.stepScheduleHorizontal(
                        delta = -1,
                        videoCount = scheduleSelectableCount,
                        dateCount = 6,
                        slotCount = 48
                    )
                }
            }
            RemoteStripAction.NAV_RIGHT -> {
                when {
                    hasPopupOpen -> viewModel.remoteController.togglePopupFocus()
                    uiState.showTvChannelScheduleDialog -> viewModel.remoteController.stepScheduleHorizontal(
                        delta = 1,
                        videoCount = scheduleSelectableCount,
                        dateCount = 6,
                        slotCount = 48
                    )
                }
            }
            RemoteStripAction.CONFIRM -> {
                when {
                    remoteUiState.showRemoteMenu -> {
                        val idx = remoteUiState.remoteMenuIndex.coerceIn(0, REMOTE_HOME_MENU_ENTRIES.lastIndex)
                        executeMenuEntry(REMOTE_HOME_MENU_ENTRIES[idx].id)
                    }
                    uiState.resumePromptVideo != null -> {
                        if (remoteUiState.popupFocusIndex == 0) {
                            if (viewModel.confirmResumePlayback() != null) openPlayerRoute()
                        } else {
                            if (viewModel.cancelResumePlayback() != null) openPlayerRoute()
                        }
                    }
                    uiState.showDeleteSelectedDialog -> {
                        if (remoteUiState.popupFocusIndex == 0) {
                            viewModel.confirmDeleteSelectedVideos()
                        } else {
                            viewModel.cancelDeleteSelectedVideos()
                        }
                    }
                    uiState.showTvChannelScheduleDialog -> {
                        when (remoteUiState.scheduleFocusRow) {
                            1 -> viewModel.remoteController.triggerScheduleGalleryPick()
                            4 -> viewModel.remoteController.triggerSchedulePromoToggle()
                            5 -> viewModel.remoteController.triggerScheduleConfirm()
                            else -> viewModel.remoteController.stepScheduleFocusRow(1, 5)
                        }
                    }
                    else -> executeFocusedPageConfirm()
                }
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onPreviewKeyEvent { composeKeyEvent ->
                val nativeEvent = composeKeyEvent.nativeKeyEvent
                val keyCode = nativeEvent.keyCode

                if (viewModel.remoteController.isZeroKeyCode(keyCode)) {
                    if (composeKeyEvent.type == KeyEventType.KeyDown && nativeEvent.repeatCount == 0) {
                        val toggled = viewModel.remoteController.feedZeroKeyPress()
                        if (toggled) {
                            val msg = viewModel.remoteController.state.value.lastStatusAnnouncement
                                ?: if (viewModel.remoteController.state.value.isRemoteModeActive) {
                                    "Remote Mode ON • Touch Locked"
                                } else {
                                    "Touch Mode Restored"
                                }
                            viewModel.showToast(msg)
                        }
                        return@onPreviewKeyEvent toggled || viewModel.remoteController.state.value.isRemoteModeActive
                    }
                    return@onPreviewKeyEvent viewModel.remoteController.state.value.isRemoteModeActive
                }

                val isRemoteActive = viewModel.remoteController.state.value.isRemoteModeActive
                if (!isRemoteActive) return@onPreviewKeyEvent false

                val handledRemoteKeys = keyCode == KeyEvent.KEYCODE_DPAD_LEFT ||
                    keyCode == KeyEvent.KEYCODE_DPAD_RIGHT ||
                    keyCode == KeyEvent.KEYCODE_DPAD_UP ||
                    keyCode == KeyEvent.KEYCODE_DPAD_DOWN ||
                    keyCode == KeyEvent.KEYCODE_DPAD_CENTER ||
                    keyCode == KeyEvent.KEYCODE_ENTER ||
                    keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER ||
                    keyCode == KeyEvent.KEYCODE_BACK

                if (!handledRemoteKeys) return@onPreviewKeyEvent false

                if (composeKeyEvent.type != KeyEventType.KeyDown) {
                    return@onPreviewKeyEvent true
                }

                val currentRemoteState = viewModel.remoteController.state.value
                when {
                    keyCode == KeyEvent.KEYCODE_BACK -> {
                        handleRemoteBack()
                    }
                    currentRemoteState.showRemoteMenu -> {
                        when (keyCode) {
                            KeyEvent.KEYCODE_DPAD_UP -> viewModel.remoteController.moveRemoteMenu(-1)
                            KeyEvent.KEYCODE_DPAD_DOWN -> viewModel.remoteController.moveRemoteMenu(1)
                            KeyEvent.KEYCODE_DPAD_CENTER,
                            KeyEvent.KEYCODE_ENTER,
                            KeyEvent.KEYCODE_NUMPAD_ENTER -> {
                                val idx = currentRemoteState.remoteMenuIndex
                                    .coerceIn(0, REMOTE_HOME_MENU_ENTRIES.lastIndex)
                                executeMenuEntry(REMOTE_HOME_MENU_ENTRIES[idx].id)
                            }
                        }
                    }
                    hasPopupOpen -> {
                        when (keyCode) {
                            KeyEvent.KEYCODE_DPAD_LEFT,
                            KeyEvent.KEYCODE_DPAD_RIGHT -> viewModel.remoteController.togglePopupFocus()
                            KeyEvent.KEYCODE_DPAD_CENTER,
                            KeyEvent.KEYCODE_ENTER,
                            KeyEvent.KEYCODE_NUMPAD_ENTER -> executeStripAction(RemoteStripAction.CONFIRM)
                        }
                    }
                    uiState.showTvChannelScheduleDialog && currentRemoteState.isFocusInPageContent -> {
                        when (keyCode) {
                            KeyEvent.KEYCODE_DPAD_UP -> {
                                if (currentRemoteState.scheduleFocusRow <= 0) {
                                    viewModel.remoteController.setFocusInPageContent(false)
                                } else {
                                    viewModel.remoteController.stepScheduleFocusRow(-1, 5)
                                }
                            }
                            KeyEvent.KEYCODE_DPAD_DOWN -> {
                                if (currentRemoteState.scheduleFocusRow >= 5) {
                                    viewModel.remoteController.setFocusInPageContent(false)
                                } else {
                                    viewModel.remoteController.stepScheduleFocusRow(1, 5)
                                }
                            }
                            KeyEvent.KEYCODE_DPAD_LEFT -> {
                                viewModel.remoteController.stepScheduleHorizontal(
                                    delta = -1,
                                    videoCount = scheduleSelectableCount,
                                    dateCount = 6,
                                    slotCount = 48
                                )
                            }
                            KeyEvent.KEYCODE_DPAD_RIGHT -> {
                                viewModel.remoteController.stepScheduleHorizontal(
                                    delta = 1,
                                    videoCount = scheduleSelectableCount,
                                    dateCount = 6,
                                    slotCount = 48
                                )
                            }
                            KeyEvent.KEYCODE_DPAD_CENTER,
                            KeyEvent.KEYCODE_ENTER,
                            KeyEvent.KEYCODE_NUMPAD_ENTER -> executeStripAction(RemoteStripAction.CONFIRM)
                        }
                    }
                    !currentRemoteState.isFocusInPageContent -> {
                        when (keyCode) {
                            KeyEvent.KEYCODE_DPAD_LEFT -> {
                                viewModel.remoteController.moveStripSelection(-1, stripActions.size)
                            }
                            KeyEvent.KEYCODE_DPAD_RIGHT -> {
                                viewModel.remoteController.moveStripSelection(1, stripActions.size)
                            }
                            KeyEvent.KEYCODE_DPAD_UP -> {
                                when {
                                    isLiveChannelRoute && !isZingTvFullscreen && activeChannelGuideEntries.isNotEmpty() -> {
                                        viewModel.remoteController.setFocusInPageContent(true, activeChannelGuideEntries.size)
                                    }
                                    isLiveChannelRoute -> {
                                        viewModel.remoteController.triggerZingTvLiveSignal()
                                    }
                                    currentRoute == ROUTE_YOUTUBE || currentRoute == ROUTE_TIKTOK -> {
                                        viewModel.remoteController.triggerBrowserScroll(-1)
                                    }
                                    uiState.showTvChannelScheduleDialog -> {
                                        viewModel.remoteController.setFocusInPageContent(true, 6)
                                    }
                                    else -> {
                                        viewModel.remoteController.setFocusInPageContent(true, computeHomePageItemCount())
                                    }
                                }
                            }
                            KeyEvent.KEYCODE_DPAD_DOWN -> {
                                if (currentRoute == ROUTE_YOUTUBE || currentRoute == ROUTE_TIKTOK) {
                                    viewModel.remoteController.triggerBrowserScroll(1)
                                }
                            }
                            KeyEvent.KEYCODE_DPAD_CENTER,
                            KeyEvent.KEYCODE_ENTER,
                            KeyEvent.KEYCODE_NUMPAD_ENTER -> {
                                val selectedAction = stripActions.getOrNull(
                                    currentRemoteState.stripSelectedIndex.coerceIn(0, (stripActions.size - 1).coerceAtLeast(0))
                                )
                                if (selectedAction != null) {
                                    executeStripAction(selectedAction)
                                }
                            }
                        }
                    }
                    else -> {
                        // Page content focus active
                        when (keyCode) {
                            KeyEvent.KEYCODE_DPAD_UP -> {
                                when {
                                    isLiveChannelRoute && !isZingTvFullscreen -> {
                                        viewModel.remoteController.stepZingTvGuideFocus(-1, activeChannelGuideEntries.size.coerceAtLeast(1))
                                    }
                                    else -> {
                                        viewModel.remoteController.movePageFocus(-1, computeHomePageItemCount())
                                    }
                                }
                            }
                            KeyEvent.KEYCODE_DPAD_DOWN -> {
                                when {
                                    isLiveChannelRoute && !isZingTvFullscreen -> {
                                        val lastIdx = (activeChannelGuideEntries.size - 1).coerceAtLeast(0)
                                        if (currentRemoteState.zingTvGuideFocusIndex >= lastIdx) {
                                            viewModel.remoteController.setFocusInPageContent(false)
                                        } else {
                                            viewModel.remoteController.stepZingTvGuideFocus(1, activeChannelGuideEntries.size.coerceAtLeast(1))
                                        }
                                    }
                                    else -> {
                                        val maxItems = computeHomePageItemCount()
                                        if (currentRemoteState.pageFocusIndex >= maxItems - 1) {
                                            viewModel.remoteController.setFocusInPageContent(false)
                                        } else {
                                            viewModel.remoteController.movePageFocus(1, maxItems)
                                        }
                                    }
                                }
                            }
                            KeyEvent.KEYCODE_DPAD_LEFT -> {
                                viewModel.remoteController.setFocusInPageContent(false)
                                viewModel.remoteController.moveStripSelection(-1, stripActions.size)
                            }
                            KeyEvent.KEYCODE_DPAD_RIGHT -> {
                                viewModel.remoteController.setFocusInPageContent(false)
                                viewModel.remoteController.moveStripSelection(1, stripActions.size)
                            }
                            KeyEvent.KEYCODE_DPAD_CENTER,
                            KeyEvent.KEYCODE_ENTER,
                            KeyEvent.KEYCODE_NUMPAD_ENTER -> executeFocusedPageConfirm()
                        }
                    }
                }
                true
            }
            .focusRequester(rootFocusRequester)
            .onFocusChanged { focusState ->
                if (remoteUiState.isRemoteModeActive && !focusState.hasFocus) {
                    remoteFocusRestoreTick++
                }
            }
            .focusable()
            .testTag("zing_app_root")
    ) {
        NavHost(
            navController = navController,
            startDestination = ROUTE_HOME,
            enterTransition = {
                slideIntoContainer(
                    towards = AnimatedContentTransitionScope.SlideDirection.Left,
                    animationSpec = tween(220)
                )
            },
            exitTransition = {
                slideOutOfContainer(
                    towards = AnimatedContentTransitionScope.SlideDirection.Left,
                    animationSpec = tween(220)
                )
            },
            popEnterTransition = {
                slideIntoContainer(
                    towards = AnimatedContentTransitionScope.SlideDirection.Right,
                    animationSpec = tween(220)
                )
            },
            popExitTransition = {
                slideOutOfContainer(
                    towards = AnimatedContentTransitionScope.SlideDirection.Right,
                    animationSpec = tween(220)
                )
            }
        ) {
            composable(ROUTE_HOME) {
                HomeScreen(
                    uiState = uiState,
                    requiredPermission = viewModel.requiredVideoPermission(),
                    onMediaPermissionPromptLaunched = viewModel::onMediaPermissionPromptLaunched,
                    onMediaPermissionResult = viewModel::onMediaPermissionResult,
                    onSyncDeviceVideos = viewModel::syncDeviceVideosIfPermitted,
                    onRefreshVideos = { viewModel.scanAllDeviceVideos(showFeedbackToast = true) },
                    onPullToRefresh = viewModel::refreshHomeContent,
                    onCheckUpdatesIfDue = viewModel::checkUpdatesIfDue,
                    onToggleSearch = viewModel::toggleSearch,
                    onSearchQueryChange = viewModel::updateSearchQuery,
                    onSelectBottomTab = viewModel::selectBottomTab,
                    onOpenShorts = {
                        viewModel.openShortsPlayer(restoreSavedVideoId = true)
                        navController.navigate(ROUTE_SHORTS) {
                            launchSingleTop = true
                        }
                    },
                    onOpenZingTv = {
                        viewModel.openZingTv()
                        navController.navigate(ROUTE_ZING_TV) {
                            launchSingleTop = true
                        }
                    },
                    onOpenZingKids = {
                        viewModel.openZingKids()
                        navController.navigate(ROUTE_ZING_KIDS) {
                            launchSingleTop = true
                        }
                    },
                    onOpenOttApp = { ottAppId ->
                        if (!viewModel.openOttApp(ottAppId)) {
                            navController.navigate(routeOttApp(ottAppId)) {
                                launchSingleTop = true
                            }
                        }
                    },
                    onRefreshOttInstallStates = viewModel::refreshOttInstallStates,
                    onOpenHomeCategory = viewModel::openHomeCategory,
                    onCloseHomeCategory = viewModel::closeHomeCategory,
                    onOpenFolder = viewModel::openFolder,
                    onCloseFolder = viewModel::closeFolder,
                    onOpenSettings = viewModel::openSettingsDialog,
                    onCloseSettings = viewModel::closeSettingsDialog,
                    onOpenTvChannelSchedule = viewModel::openTvChannelScheduleDialog,
                    onCloseTvChannelSchedule = viewModel::closeTvChannelScheduleDialog,
                    onImportGalleryVideoForSchedule = viewModel::importPickedGalleryVideoForSchedule,
                    onScheduleCustomZingTvVideo = viewModel::scheduleCustomZingTvVideo,
                    onRemoveScheduledZingTvSlot = viewModel::removeScheduledZingTvSlot,
                    onScheduleBreakPromo = viewModel::scheduleBreakPromoCampaign,
                    onClearBreakPromo = viewModel::clearBreakPromoCampaign,
                    zingTvNowEpochMsProvider = viewModel::currentZingTvNowEpochMs,
                    zingTvTimeZone = viewModel.currentZingTvTimeZone(),
                    onOpenYouTube = {
                        viewModel.openYouTubeWithUrl(null)
                        navController.navigate(ROUTE_YOUTUBE) {
                            launchSingleTop = true
                        }
                    },
                    onOpenTikTok = {
                        viewModel.openTikTokWithUrl(null)
                        navController.navigate(ROUTE_TIKTOK) {
                            launchSingleTop = true
                        }
                    },
                    onOpenDownloader = viewModel::openDownloaderDialog,
                    onCloseDownloader = viewModel::closeDownloaderDialog,
                    onOpenDownloads = { viewModel.openDownloadsDialog() },
                    onCloseDownloads = viewModel::closeDownloadsDialog,
                    onCancelDownload = viewModel::cancelActiveDownload,
                    onPauseDownload = viewModel::pauseDownload,
                    onResumeDownload = viewModel::resumeDownload,
                    onRetryDownload = viewModel::retryDownload,
                    onToggleDownloadSettings = viewModel::toggleDownloadSettings,
                    onSelectCustomDownloadFolder = viewModel::setCustomDownloadLocation,
                    onClearCustomDownloadFolder = viewModel::clearCustomDownloadLocation,
                    onSetAllowWifiDownload = viewModel::setAllowWifiDownload,
                    onSetAllowMobileDataDownload = viewModel::setAllowMobileDataDownload,
                    onSetMaxConcurrentDownloads = viewModel::setMaxConcurrentDownloads,
                    onStartVideoDownload = viewModel::startVideoDownload,
                    onPlayLastDownloaded = {
                        if (viewModel.playLastDownloadedVideo()) {
                            navController.navigate(ROUTE_PLAYER) {
                                launchSingleTop = true
                            }
                        }
                    },
                    onOpenLastDownloadedFolder = viewModel::openLastDownloadedFolder,
                    onPlayCompletedDownload = { item ->
                        if (viewModel.playCompletedDownload(item)) {
                            navController.navigate(ROUTE_PLAYER) {
                                launchSingleTop = true
                            }
                        }
                    },
                    onRemoveCompletedDownload = viewModel::removeCompletedDownload,
                    onClearCompletedDownloads = viewModel::clearCompletedDownloads,
                    onConfirmResumePlayback = {
                        if (viewModel.confirmResumePlayback() != null) {
                            navController.navigate(ROUTE_PLAYER) {
                                launchSingleTop = true
                            }
                        }
                    },
                    onCancelResumePlayback = {
                        if (viewModel.cancelResumePlayback() != null) {
                            navController.navigate(ROUTE_PLAYER) {
                                launchSingleTop = true
                            }
                        }
                    },
                    onDismissResumePrompt = viewModel::dismissResumePrompt,
                    onOpenVideo = { video ->
                        if (viewModel.requestOpenVideo(video)) {
                            navController.navigate(ROUTE_PLAYER) {
                                launchSingleTop = true
                            }
                        }
                    },
                    onToggleFavorite = viewModel::toggleFavorite,
                    onSetDefaultAspect = viewModel::setDefaultAspectSetting,
                    onSetDefaultSpeed = viewModel::setDefaultSpeedSetting,
                    onSetAutoPlayNext = viewModel::setAutoPlayNextSetting,
                    onSetHwDecoder = viewModel::setHardwareDecoderSetting,
                    onSetSubtitlesDefault = viewModel::setSubtitlesDefaultSetting,
                    onSetGithubRepoSlug = viewModel::setGithubRepoSlug,
                    onSetAutoCheckUpdates = viewModel::setAutoCheckUpdates,
                    onCheckForUpdates = { slug -> viewModel.checkForGitHubUpdate(slug, silent = false) },
                    onStartUpdateDownload = viewModel::startUpdateDownload,
                    onDismissUpdatePopup = viewModel::dismissUpdatePopup,
                    onShowToast = viewModel::showToast,
                    onToggleVideoSelection = viewModel::toggleVideoSelection,
                    onClearVideoSelection = viewModel::clearVideoSelection,
                    onCopySelectedVideos = viewModel::copySelectedVideos,
                    onCutSelectedVideos = viewModel::cutSelectedVideos,
                    onPasteClipboardVideos = { viewModel.pasteClipboardVideosToCurrentFolder() },
                    onCancelClipboardOperation = viewModel::cancelClipboardOperation,
                    onRequestDeleteSelected = viewModel::requestDeleteSelectedVideos,
                    onConfirmDeleteSelected = viewModel::confirmDeleteSelectedVideos,
                    onCancelDeleteSelected = viewModel::cancelDeleteSelectedVideos,
                    onSystemDeleteResult = viewModel::onSystemDeleteConfirmationResult,
                    onOpenDeletedVideos = viewModel::openDeletedVideosScreen,
                    onCloseDeletedVideos = viewModel::closeDeletedVideosScreen,
                    onToggleDeletedSearch = viewModel::toggleDeletedSearch,
                    onDeletedSearchQueryChange = viewModel::updateDeletedSearchQuery,
                    onToggleSingleDeletedSelection = viewModel::toggleSingleDeletedVideoSelection,
                    onClearSingleDeletedSelection = viewModel::clearSingleDeletedVideoSelection,
                    onRecoverSingleDeleted = viewModel::recoverSingleDeletedVideo,
                    onRecoverAllDeleted = viewModel::recoverAllDeletedVideos,
                    onPermanentlyRemoveSingleDeleted = viewModel::permanentlyRemoveSingleDeletedVideo,
                    onClearAllDeleted = viewModel::clearAllDeletedVideos,
                    remoteUiState = remoteUiState
                )
            }

            composable(ROUTE_YOUTUBE) {
                YouTubeBrowserScreen(
                    uiState = uiState,
                    onClose = { navController.popBackStack() },
                    onInspectYouTubeQualities = viewModel::inspectYouTubeQualities,
                    onStartYouTubeDownload = viewModel::startYouTubeVideoDownload,
                    onPlayLastDownloaded = {
                        if (viewModel.playLastDownloadedVideo()) {
                            navController.popBackStack()
                            navController.navigate(ROUTE_PLAYER) {
                                launchSingleTop = true
                            }
                        }
                    },
                    onOpenLastDownloadedFolder = {
                        viewModel.openLastDownloadedFolder()
                        navController.popBackStack()
                    },
                    onOpenDownloads = { viewModel.openDownloadsDialog() },
                    onCloseDownloads = viewModel::closeDownloadsDialog,
                    onCancelDownload = viewModel::cancelActiveDownload,
                    onPauseDownload = viewModel::pauseDownload,
                    onResumeDownload = viewModel::resumeDownload,
                    onRetryDownload = viewModel::retryDownload,
                    onToggleDownloadSettings = viewModel::toggleDownloadSettings,
                    onSelectCustomDownloadFolder = viewModel::setCustomDownloadLocation,
                    onClearCustomDownloadFolder = viewModel::clearCustomDownloadLocation,
                    onSetAllowWifiDownload = viewModel::setAllowWifiDownload,
                    onSetAllowMobileDataDownload = viewModel::setAllowMobileDataDownload,
                    onSetMaxConcurrentDownloads = viewModel::setMaxConcurrentDownloads,
                    onPlayCompletedDownload = { item ->
                        if (viewModel.playCompletedDownload(item)) {
                            navController.popBackStack()
                            navController.navigate(ROUTE_PLAYER) {
                                launchSingleTop = true
                            }
                        }
                    },
                    onRemoveCompletedDownload = viewModel::removeCompletedDownload,
                    onClearCompletedDownloads = viewModel::clearCompletedDownloads,
                    onOpenDownloader = {
                        viewModel.openDownloaderDialog()
                        navController.popBackStack()
                    },
                    onOpenTikTok = {
                        viewModel.openTikTokWithUrl(null)
                        navController.navigate(ROUTE_TIKTOK) {
                            launchSingleTop = true
                        }
                    },
                    onOpenTrash = {
                        viewModel.openDeletedVideosScreen()
                        navController.popBackStack()
                    },
                    onOpenSettings = {
                        viewModel.openSettingsDialog()
                        navController.popBackStack()
                    },
                    resolvedPlaylistEntries = uiState.youtubePlaylistEntries,
                    isResolvingPlaylist = uiState.isResolvingPlaylist,
                    playlistErrorMessage = uiState.youtubePlaylistError,
                    onInspectPlaylist = viewModel::resolveYouTubePlaylist,
                    onDownloadPlaylist = viewModel::startYouTubePlaylistDownload,
                    onClearPlaylistState = viewModel::clearYouTubePlaylistState,
                    initialPageUrl = uiState.youtubeInitialUrl,
                    remoteUiState = remoteUiState
                )
            }

            composable(ROUTE_TIKTOK) {
                TikTokBrowserScreen(
                    uiState = uiState,
                    onClose = { navController.popBackStack() },
                    onStartTikTokDownload = { pageUrl, quality, titleHint, capturedStreamUrl, capturedHeaders ->
                        viewModel.startVideoDownload(
                            url = pageUrl,
                            qualityLabel = quality,
                            titleHint = titleHint,
                            capturedStreamUrl = capturedStreamUrl,
                            capturedHeaders = capturedHeaders
                        )
                    },
                    onPlayLastDownloaded = {
                        if (viewModel.playLastDownloadedVideo()) {
                            navController.popBackStack()
                            navController.navigate(ROUTE_PLAYER) {
                                launchSingleTop = true
                            }
                        }
                    },
                    onOpenLastDownloadedFolder = {
                        viewModel.openLastDownloadedFolder()
                        navController.popBackStack()
                    },
                    onOpenDownloads = { viewModel.openDownloadsDialog() },
                    onCloseDownloads = viewModel::closeDownloadsDialog,
                    onCancelDownload = viewModel::cancelActiveDownload,
                    onPauseDownload = viewModel::pauseDownload,
                    onResumeDownload = viewModel::resumeDownload,
                    onRetryDownload = viewModel::retryDownload,
                    onToggleDownloadSettings = viewModel::toggleDownloadSettings,
                    onSelectCustomDownloadFolder = viewModel::setCustomDownloadLocation,
                    onClearCustomDownloadFolder = viewModel::clearCustomDownloadLocation,
                    onSetAllowWifiDownload = viewModel::setAllowWifiDownload,
                    onSetAllowMobileDataDownload = viewModel::setAllowMobileDataDownload,
                    onSetMaxConcurrentDownloads = viewModel::setMaxConcurrentDownloads,
                    onPlayCompletedDownload = { item ->
                        if (viewModel.playCompletedDownload(item)) {
                            navController.popBackStack()
                            navController.navigate(ROUTE_PLAYER) {
                                launchSingleTop = true
                            }
                        }
                    },
                    onRemoveCompletedDownload = viewModel::removeCompletedDownload,
                    onClearCompletedDownloads = viewModel::clearCompletedDownloads,
                    onOpenYouTube = {
                        viewModel.openYouTubeWithUrl(null)
                        navController.navigate(ROUTE_YOUTUBE) {
                            launchSingleTop = true
                        }
                    },
                    onOpenDownloader = {
                        viewModel.openDownloaderDialog()
                        navController.popBackStack()
                    },
                    onOpenTrash = {
                        viewModel.openDeletedVideosScreen()
                        navController.popBackStack()
                    },
                    onOpenSettings = {
                        viewModel.openSettingsDialog()
                        navController.popBackStack()
                    },
                    initialPageUrl = uiState.tiktokInitialUrl,
                    remoteUiState = remoteUiState
                )
            }

            composable(ROUTE_SHORTS) {
                ShortsPlayerScreen(
                    player = viewModel.exoPlayer,
                    uiState = uiState,
                    playbackProgressFlow = viewModel.playbackProgress,
                    onBack = {
                        viewModel.closeShortsPlayer()
                        navController.popBackStack()
                    },
                    onAppBackgrounded = viewModel::onPlayerBackgrounded,
                    onAppForegrounded = viewModel::onPlayerForegrounded,
                    onSelectShortPage = viewModel::selectShortPage,
                    onTogglePlayPause = viewModel::togglePlayPause,
                    onSeekStart = viewModel::onSeekStarted,
                    onSeekPreview = viewModel::onSeekPreview,
                    onSeekFinish = viewModel::onSeekFinished,
                    onToggleAutoScroll = viewModel::toggleShortsAutoScroll,
                    onToggleAudio = viewModel::toggleShortsAudio,
                    onRequestDeleteShort = viewModel::requestDeleteShortVideo,
                    onConfirmDeleteShort = viewModel::confirmDeleteShortVideo,
                    onCancelDeleteShort = viewModel::cancelDeleteShortVideo,
                    onSystemDeleteResult = viewModel::onSystemDeleteConfirmationResult,
                    onCycleSpeed = viewModel::cycleSpeed,
                    onToggleVolumeBoost = viewModel::toggleHeadphoneMode,
                    onSetVolume = viewModel::setVolume,
                    onShowToast = viewModel::showToast
                )
            }

            composable(ROUTE_PLAYER) {
                PlayerScreen(
                    player = viewModel.exoPlayer,
                    uiState = uiState,
                    playbackProgressFlow = viewModel.playbackProgress,
                    onBack = {
                        viewModel.closeVideo()
                        navController.popBackStack()
                    },
                    onAppBackgrounded = viewModel::onPlayerBackgrounded,
                    onAppForegrounded = viewModel::onPlayerForegrounded,
                    onToggleControlsVisibility = viewModel::toggleControlsVisibility,
                    onTogglePlayPause = viewModel::togglePlayPause,
                    onStepVideo = viewModel::stepVideo,
                    onSeekStart = viewModel::onSeekStarted,
                    onSeekPreview = viewModel::onSeekPreview,
                    onSeekFinish = viewModel::onSeekFinished,
                    onSeekBySeconds = viewModel::seekBySeconds,
                    onToggleLock = viewModel::toggleLock,
                    onCycleBrightness = viewModel::cycleBrightness,
                    onBrightnessPercentChanged = viewModel::setBrightnessPercent,
                    onToggleSubtitles = viewModel::toggleSubtitles,
                    onCycleSpeed = viewModel::cycleSpeed,
                    onLongPressSpeedBoost = viewModel::setTemporarySpeedBoost,
                    onCaptureFrame = viewModel::captureCurrentFrame,
                    onToggleHeadphoneMode = viewModel::toggleHeadphoneMode,
                    onToggleAudioOnlyMode = viewModel::toggleAudioOnlyMode,
                    onToggleBackgroundPlay = viewModel::toggleBackgroundPlay,
                    onToggleRotationLock = viewModel::toggleRotationLock,
                    onCycleRepeatMode = viewModel::cycleRepeatMode,
                    onToggleQuickRowExpanded = viewModel::toggleQuickRowExpanded,
                    onCycleAspectMode = viewModel::cycleAspectMode,
                    onVolumeChange = viewModel::setVolume,
                    onReadSystemVolumeFraction = viewModel::readSystemVolumeFraction,
                    onSetSystemVolumeFraction = viewModel::setSystemVolumeFraction,
                    onToggleFavorite = { viewModel.toggleFavorite(uiState.currentVideo?.id) },
                    onRetryStream = viewModel::retryStream,
                    onShowToast = viewModel::showToast,
                    onStepVolume = viewModel::stepVolume,
                    remoteUiState = remoteUiState
                )
            }

            composable(ROUTE_ZING_TV) {
                ZingTvScreen(
                    player = viewModel.exoPlayer,
                    uiState = uiState,
                    onBack = {
                        viewModel.closeZingTv()
                        navController.popBackStack()
                    },
                    onAppBackgrounded = viewModel::onPlayerBackgrounded,
                    onAppForegrounded = viewModel::onPlayerForegrounded,
                    initialFullScreen = false,
                    zingTvTimeZone = viewModel.currentZingTvTimeZone(),
                    remoteUiState = remoteUiState,
                    onFullScreenModeChanged = { isZingTvFullscreen = it },
                    onSyncGuideFocusToLive = { idx ->
                        viewModel.remoteController.syncZingTvGuideFocusToLive(idx)
                    },
                    channel = ZingChannel.ZING_TV
                )
            }

            composable(ROUTE_ZING_KIDS) {
                ZingTvScreen(
                    player = viewModel.exoPlayer,
                    uiState = uiState,
                    onBack = {
                        viewModel.closeZingKids()
                        navController.popBackStack()
                    },
                    onAppBackgrounded = viewModel::onPlayerBackgrounded,
                    onAppForegrounded = viewModel::onPlayerForegrounded,
                    initialFullScreen = false,
                    zingTvTimeZone = viewModel.currentZingTvTimeZone(),
                    remoteUiState = remoteUiState,
                    onFullScreenModeChanged = { isZingTvFullscreen = it },
                    onSyncGuideFocusToLive = { idx ->
                        viewModel.remoteController.syncZingTvGuideFocusToLive(idx)
                    },
                    channel = ZingChannel.ZING_KIDS,
                    onRetryZingKids = viewModel::retryZingKids,
                    onOpenZingKidsPlaylistDialog = viewModel::openZingKidsPlaylistDialog,
                    onCloseZingKidsPlaylistDialog = viewModel::closeZingKidsPlaylistDialog,
                    onSubmitZingKidsPlaylistUrl = viewModel::submitZingKidsPlaylistUrl,
                    onClearZingKidsPlaylist = viewModel::clearZingKidsPlaylist,
                    onStartEditZingKidsItem = viewModel::startEditZingKidsVideoItem,
                    onCancelEditZingKidsItem = viewModel::cancelEditZingKidsVideoItem,
                    onDeleteZingKidsItem = viewModel::deleteZingKidsVideoItem,
                    onSelectZingKidsM3u8Stream = viewModel::selectZingKidsM3u8Stream
                )
            }

            composable(
                route = ROUTE_OTT_APP,
                arguments = listOf(navArgument("appId") { type = NavType.StringType })
            ) { backStackEntry ->
                val rawAppId = backStackEntry.arguments?.getString("appId")
                val resolvedAppId = OttAppId.fromRouteKey(rawAppId)
                OttAppScreen(
                    appId = resolvedAppId,
                    player = viewModel.exoPlayer,
                    uiState = uiState,
                    onBack = {
                        viewModel.closeOttApp()
                        navController.popBackStack()
                    },
                    onAppBackgrounded = viewModel::onPlayerBackgrounded,
                    onAppForegrounded = viewModel::onPlayerForegrounded,
                    onRefreshInstallStates = viewModel::refreshOttInstallStates,
                    onSelectChannel = viewModel::playOttChannel,
                    onRefreshChannels = { viewModel.refreshActiveOttChannels(autoPlayIfEmpty = true) },
                    onOpenAddStreamDialog = viewModel::openOttAddStreamDialog,
                    onCloseAddStreamDialog = viewModel::closeOttAddStreamDialog,
                    onAddCustomStream = viewModel::addOttCustomStream,
                    onDeleteCustomStream = viewModel::deleteOttCustomStream,
                    onShowToast = viewModel::showToast
                )
            }
        }

        RemoteHomeMenuModal(
            visible = remoteUiState.isRemoteModeActive && remoteUiState.showRemoteMenu,
            selectedIndex = remoteUiState.remoteMenuIndex,
            profile = screenProfile,
            onSelectEntry = executeMenuEntry,
            onDismiss = { viewModel.remoteController.closeRemoteMenu() }
        )

        RemoteControlStrip(
            visible = remoteUiState.isRemoteModeActive,
            actions = stripActions,
            remoteUiState = remoteUiState,
            volumePercent = uiState.volumePercent,
            profile = screenProfile,
            modifier = Modifier.align(Alignment.BottomCenter)
        )

        RemoteTouchBlockerOverlay(
            enabled = remoteUiState.isRemoteModeActive,
            onTouchBlocked = {
                remoteFocusRestoreTick++
                runCatching { rootFocusRequester.requestFocus() }
            }
        )
    }
}
