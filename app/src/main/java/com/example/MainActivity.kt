package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.core.tween
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.ui.ZingPlayerViewModel
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.PlayerScreen
import com.example.ui.screens.ShortsPlayerScreen
import com.example.ui.screens.YouTubeBrowserScreen
import com.example.ui.theme.ZingPlayerTheme

const val ROUTE_HOME = "home"
const val ROUTE_PLAYER = "player"
const val ROUTE_SHORTS = "shorts"
const val ROUTE_YOUTUBE = "youtube"

class MainActivity : ComponentActivity() {
    private val sharedUrlState = mutableStateOf<String?>(null)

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

                LaunchedEffect(incomingSharedUrl) {
                    val url = incomingSharedUrl
                    if (!url.isNullOrBlank()) {
                        viewModel.openDownloaderWithUrl(url)
                        sharedUrlState.value = null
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
                            onOpenHomeCategory = viewModel::openHomeCategory,
                            onCloseHomeCategory = viewModel::closeHomeCategory,
                            onOpenFolder = viewModel::openFolder,
                            onCloseFolder = viewModel::closeFolder,
                            onOpenSettings = viewModel::openSettingsDialog,
                            onCloseSettings = viewModel::closeSettingsDialog,
                            onOpenYouTube = {
                                navController.navigate(ROUTE_YOUTUBE) {
                                    launchSingleTop = true
                                }
                            },
                            onOpenDownloader = viewModel::openDownloaderDialog,
                            onCloseDownloader = viewModel::closeDownloaderDialog,
                            onStartVideoDownload = viewModel::startVideoDownload,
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
                            onClearAllDeleted = viewModel::clearAllDeletedVideos
                        )
                    }

                    composable(ROUTE_YOUTUBE) {
                        YouTubeBrowserScreen(
                            uiState = uiState,
                            onClose = { navController.popBackStack() },
                            onStartVideoDownload = viewModel::startVideoDownload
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
                            onCycleRepeatMode = viewModel::cycleRepeatMode,
                            onToggleQuickRowExpanded = viewModel::toggleQuickRowExpanded,
                            onCycleAspectMode = viewModel::cycleAspectMode,
                            onVolumeChange = viewModel::setVolume,
                            onReadSystemVolumeFraction = viewModel::readSystemVolumeFraction,
                            onSetSystemVolumeFraction = viewModel::setSystemVolumeFraction,
                            onToggleFavorite = { viewModel.toggleFavorite(uiState.currentVideo?.id) },
                            onRetryStream = viewModel::retryStream,
                            onShowToast = viewModel::showToast
                        )
                    }
                }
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
