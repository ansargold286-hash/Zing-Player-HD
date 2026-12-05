package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.core.tween
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.ui.ZingPlayerViewModel
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.PlayerScreen
import com.example.ui.theme.ZingPlayerTheme

const val ROUTE_HOME = "home"
const val ROUTE_PLAYER = "player"

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        setContent {
            ZingPlayerTheme {
                val navController = rememberNavController()
                val viewModel: ZingPlayerViewModel = viewModel()
                val uiState by viewModel.uiState.collectAsStateWithLifecycle()

                NavHost(
                    navController = navController,
                    startDestination = ROUTE_HOME,
                    enterTransition = {
                        slideIntoContainer(
                            towards = AnimatedContentTransitionScope.SlideDirection.Left,
                            animationSpec = tween(240)
                        )
                    },
                    exitTransition = {
                        slideOutOfContainer(
                            towards = AnimatedContentTransitionScope.SlideDirection.Left,
                            animationSpec = tween(240)
                        )
                    },
                    popEnterTransition = {
                        slideIntoContainer(
                            towards = AnimatedContentTransitionScope.SlideDirection.Right,
                            animationSpec = tween(240)
                        )
                    },
                    popExitTransition = {
                        slideOutOfContainer(
                            towards = AnimatedContentTransitionScope.SlideDirection.Right,
                            animationSpec = tween(240)
                        )
                    }
                ) {
                    composable(ROUTE_HOME) {
                        HomeScreen(
                            uiState = uiState,
                            onToggleSearch = viewModel::toggleSearch,
                            onSearchQueryChange = viewModel::updateSearchQuery,
                            onUrlInputChange = viewModel::updateUrlInput,
                            onPlayUrl = {
                                if (viewModel.playFromUrlInput()) {
                                    navController.navigate(ROUTE_PLAYER) {
                                        launchSingleTop = true
                                    }
                                }
                            },
                            onGalleryVideosPicked = { uris ->
                                viewModel.onGalleryVideosPicked(uris, openFirstImmediately = true) {
                                    navController.navigate(ROUTE_PLAYER) {
                                        launchSingleTop = true
                                    }
                                }
                            },
                            onFolderPermissionResult = viewModel::onFolderPermissionResult,
                            onRescanFolders = viewModel::rescanDeviceFolders,
                            onSelectCategory = viewModel::selectCategory,
                            onSelectBottomTab = viewModel::selectBottomTab,
                            onOpenVideo = { video ->
                                viewModel.openVideo(video)
                                navController.navigate(ROUTE_PLAYER) {
                                    launchSingleTop = true
                                }
                            },
                            onToggleFavorite = viewModel::toggleFavorite,
                            onTogglePlaylist = viewModel::togglePlaylist,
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
                            onShowToast = viewModel::showToast
                        )
                    }

                    composable(ROUTE_PLAYER) {
                        PlayerScreen(
                            player = viewModel.exoPlayer,
                            uiState = uiState,
                            onBack = {
                                viewModel.pausePlayback()
                                navController.popBackStack()
                            },
                            onPauseForBackground = viewModel::pausePlayback,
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
                            onToggleFavorite = { viewModel.toggleFavorite(uiState.currentVideo.id) },
                            onRetryStream = viewModel::retryStream,
                            onShowToast = viewModel::showToast
                        )
                    }
                }
            }
        }
    }
}
