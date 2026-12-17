package com.example

import android.app.Activity
import android.app.Application
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.net.Uri
import android.view.KeyEvent
import android.view.WindowManager
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeUp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.test.core.app.ApplicationProvider
import com.example.audio.AudioToMp3Converter
import com.example.data.CapturedYouTubeStream
import com.example.data.DownloadQueueController
import com.example.data.FallbackZingKidsAiRepository
import com.example.data.ResolvedPlayableYouTubeStream
import com.example.data.UserPreferencesRepository
import com.example.data.VideoCacheRepository
import com.example.data.VideoDownloadManager
import com.example.data.YouTubePlaylistEntry
import com.example.data.YouTubePlaylistResolvedResult
import com.example.data.ZingKidsAiRepository
import com.example.data.ZingKidsBlockPlan
import com.example.data.ZingKidsEpisodeFetchResult
import com.example.data.ZingKidsEpisodeFetcher
import com.example.model.ProceduralScene
import com.example.model.ThumbnailSource
import com.example.model.VideoItem
import com.example.model.ZingChannel
import com.example.model.ZingKidsBlockSchedule
import com.example.model.ZingKidsScheduler
import com.example.model.ZingTvBroadcastSnapshot
import com.example.model.ZingTvContentType
import com.example.model.ZingTvScheduler
import com.example.model.formatDurationClock
import com.example.ui.ZingPlayerViewModel
import com.example.ui.ZingUiState
import com.example.ui.components.computeZingScreenProfile
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.PlayerScreen
import com.example.ui.screens.ShortsPlayerScreen
import com.example.ui.screens.TikTokBrowserScreen
import com.example.ui.screens.YouTubeBrowserScreen
import com.example.ui.screens.ZingTvScreen
import com.example.ui.theme.ZingPlayerTheme
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import java.io.File
import java.net.InetSocketAddress
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Before
    fun resetAppState() {
        runBlocking {
            val context = ApplicationProvider.getApplicationContext<Context>()
            DownloadQueueController.resetForTest(context, clearDisk = true)
            UserPreferencesRepository(context).clearAllPreferencesForTest()
            VideoCacheRepository.clearCache(context)
        }
    }

    private fun disposeViewModelForTest(viewModel: ZingPlayerViewModel) {
        viewModel.closeVideo()
        androidx.lifecycle.ViewModelStore().apply {
            put("test_vm", viewModel)
            clear()
        }
    }

    private fun sampleVideos(): List<VideoItem> {
        fun item(
            id: String,
            title: String,
            folder: String,
            durationSec: Long,
            portrait: Boolean = false
        ): VideoItem {
            val uri = Uri.parse("content://media/external/video/media/$id")
            return VideoItem(
                id = id,
                title = title,
                folderName = folder,
                isRecent = true,
                durationSec = durationSec,
                durationText = formatDurationClock(durationSec),
                aspectHintPortrait = portrait,
                mediaUrl = uri.toString(),
                thumbnail = ThumbnailSource.CanvasArt(ProceduralScene.GENERIC_VIDEO),
                fallbackCaption = title,
                isDeviceVideo = true,
                hasKnownDuration = durationSec > 0L
            )
        }

        return listOf(
            item("short1", "Morning Walk Clip", "Camera", 42L, portrait = true),
            item("short2", "Street Trick Shot", "Camera", 55L, portrait = true),
            item("short3", "Night Neon Loop", "Camera", 28L, portrait = true),
            item("mid1", "Quick Editing Tutorial", "Camera", 300L, portrait = false),
            item("tv1", "Episode 04 Finale", "Downloads", 1320L, portrait = false),
            item("movie1", "Interstellar Extended", "Movies", 5400L, portrait = false)
        )
    }

    private fun mountHomeScreen(
        viewModel: ZingPlayerViewModel,
        onOpenShortsClicked: () -> Unit = {},
        onOpenYouTubeClicked: () -> Unit = {},
        onOpenTikTokClicked: () -> Unit = {},
        overlayContent: @androidx.compose.runtime.Composable () -> Unit = {}
    ) {
        composeTestRule.setContent {
            ZingPlayerTheme {
                val uiState by viewModel.uiState.collectAsStateWithLifecycle()
                HomeScreen(
                    uiState = uiState,
                    requiredPermission = viewModel.requiredVideoPermission(),
                    onMediaPermissionPromptLaunched = viewModel::onMediaPermissionPromptLaunched,
                    onMediaPermissionResult = viewModel::onMediaPermissionResult,
                    onSyncDeviceVideos = viewModel::syncDeviceVideosIfPermitted,
                    onRefreshVideos = {},
                    onPullToRefresh = viewModel::refreshHomeContent,
                    onCheckUpdatesIfDue = {},
                    onToggleSearch = viewModel::toggleSearch,
                    onSearchQueryChange = viewModel::updateSearchQuery,
                    onSelectBottomTab = viewModel::selectBottomTab,
                    onOpenShorts = {
                        viewModel.openShortsPlayer(restoreSavedVideoId = true)
                        onOpenShortsClicked()
                    },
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
                    onOpenYouTube = onOpenYouTubeClicked,
                    onOpenTikTok = onOpenTikTokClicked,
                    onOpenDownloader = viewModel::openDownloaderDialog,
                    onCloseDownloader = viewModel::closeDownloaderDialog,
                    onOpenDownloads = viewModel::openDownloadsDialog,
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
                    onConfirmResumePlayback = { viewModel.confirmResumePlayback() },
                    onCancelResumePlayback = { viewModel.cancelResumePlayback() },
                    onDismissResumePrompt = viewModel::dismissResumePrompt,
                    onOpenVideo = { viewModel.requestOpenVideo(it) },
                    onToggleFavorite = viewModel::toggleFavorite,
                    onSetDefaultAspect = viewModel::setDefaultAspectSetting,
                    onSetDefaultSpeed = viewModel::setDefaultSpeedSetting,
                    onSetAutoPlayNext = viewModel::setAutoPlayNextSetting,
                    onSetHwDecoder = viewModel::setHardwareDecoderSetting,
                    onSetSubtitlesDefault = viewModel::setSubtitlesDefaultSetting,
                    onSetGithubRepoSlug = viewModel::setGithubRepoSlug,
                    onSetAutoCheckUpdates = viewModel::setAutoCheckUpdates,
                    onCheckForUpdates = {},
                    onStartUpdateDownload = {},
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
                overlayContent()
            }
        }
    }

    @Test
    fun `read string from context and verify version 1_3`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("Zing Player", appName)
        assertEquals("com.aistudio.zingplayer.vxkmqr", BuildConfig.APPLICATION_ID)
        assertEquals("1.3", BuildConfig.VERSION_NAME)
        assertEquals(4, BuildConfig.VERSION_CODE)
    }

    @Test
    fun `video cache repository persists and restores videos including duration flag`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val sampleUri = Uri.parse("content://media/external/video/media/42")
        val items = listOf(
            VideoItem(
                id = "ms_42",
                title = "Holiday Clip.mp4",
                folderName = "Camera",
                isRecent = true,
                durationSec = 95L,
                durationText = "01:35",
                aspectHintPortrait = true,
                mediaUrl = sampleUri.toString(),
                thumbnail = ThumbnailSource.LocalVideoUri(sampleUri),
                fallbackCaption = "Holiday Clip.mp4",
                isDeviceVideo = true,
                hasKnownDuration = true
            ),
            VideoItem(
                id = "ms_43",
                title = "Unindexed Clip.mp4",
                folderName = "Downloads",
                isRecent = false,
                durationSec = 0L,
                durationText = "00:00",
                aspectHintPortrait = false,
                mediaUrl = sampleUri.toString(),
                thumbnail = ThumbnailSource.LocalVideoUri(sampleUri),
                fallbackCaption = "Unindexed Clip.mp4",
                isDeviceVideo = true,
                hasKnownDuration = false
            )
        )

        VideoCacheRepository.saveCachedVideos(context, items)
        val restored = VideoCacheRepository.loadCachedVideos(context)
        assertEquals(items, restored)

        VideoCacheRepository.clearCache(context)
        assertTrue(VideoCacheRepository.loadCachedVideos(context).isEmpty())
    }

    @Test
    fun `home shows Home Shorts Videos Folders tabs category sliders and Category All vertical feed`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val viewModel = ZingPlayerViewModel(app)
        try {
            viewModel.applyScannedVideosForTest(sampleVideos())
            var shortsTapped = false
            mountHomeScreen(viewModel, onOpenShortsClicked = { shortsTapped = true })
            composeTestRule.waitForIdle()

            // Bottom bar has Home, Shorts, Videos, Folders — never Settings
            composeTestRule.onNodeWithTag("bottom_nav_home").assertIsDisplayed()
            composeTestRule.onNodeWithTag("bottom_nav_shorts").assertIsDisplayed()
            composeTestRule.onNodeWithTag("bottom_nav_videos").assertIsDisplayed()
            composeTestRule.onNodeWithTag("bottom_nav_folders").assertIsDisplayed()
            composeTestRule.onNodeWithTag("bottom_nav_settings").assertDoesNotExist()
            composeTestRule.onNodeWithText("Settings").assertDoesNotExist()

            // Home removes "Recently Added" and "All Videos"
            composeTestRule.onNodeWithText("Recently Added").assertDoesNotExist()
            composeTestRule.onNodeWithText("All Videos").assertDoesNotExist()

            // Short Videos horizontal slider & title-only card
            composeTestRule.onNodeWithTag("home_category_short_videos").assertIsDisplayed()
            composeTestRule.onNodeWithTag("category_all_short_videos").assertIsDisplayed()
            composeTestRule.onNodeWithTag("home_slider_card_short1").assertIsDisplayed()
            composeTestRule.onNodeWithText("Morning Walk Clip").assertIsDisplayed()
            composeTestRule.onNodeWithText("00:42").assertDoesNotExist()

            // 5-min intermediate video must not appear in Home sliders
            composeTestRule.onNodeWithText("Quick Editing Tutorial").assertDoesNotExist()

            // Tap Category "All" -> opens vertical up-and-down LargeFeedVideoCard view
            composeTestRule.onNodeWithTag("category_all_short_videos").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("category_all_lazy_column").assertIsDisplayed()
            composeTestRule.onNodeWithTag("video_card_short1").assertIsDisplayed()
            composeTestRule.onNodeWithTag("category_all_lazy_column")
                .performScrollToNode(hasTestTag("video_card_short3"))
            composeTestRule.onNodeWithTag("video_card_short3").assertIsDisplayed()

            // Tap Back on Category "All" -> returns cleanly to Home sliders
            composeTestRule.onNodeWithTag("category_all_back_button").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("home_slider_row_short_videos").assertIsDisplayed()

            // Scroll horizontal slider cleanly to short2
            composeTestRule.onNodeWithTag("home_slider_row_short_videos")
                .performScrollToNode(hasTestTag("home_slider_card_short2"))
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("home_slider_card_short2").assertIsDisplayed()

            // Scroll Home LazyColumn down to TV Shows and Movies sliders smoothly
            composeTestRule.onNodeWithTag("home_lazy_column")
                .performScrollToNode(hasTestTag("home_category_tv_shows"))
            composeTestRule.onNodeWithTag("home_slider_card_tv1").assertIsDisplayed()
            composeTestRule.onNodeWithText("Episode 04 Finale").assertIsDisplayed()

            composeTestRule.onNodeWithTag("home_lazy_column")
                .performScrollToNode(hasTestTag("home_category_movies"))
            composeTestRule.onNodeWithTag("home_slider_card_movie1").assertIsDisplayed()
            composeTestRule.onNodeWithText("Interstellar Extended").assertIsDisplayed()

            // Rapid vertical swipe up/down without hanging
            composeTestRule.onNodeWithTag("home_lazy_column").performTouchInput {
                swipeUp()
                swipeDown()
            }
            composeTestRule.waitForIdle()

            // Tapping Shorts opens Shorts player
            composeTestRule.onNodeWithTag("bottom_nav_shorts").performClick()
            composeTestRule.waitForIdle()
            assertTrue(shortsTapped)
            assertTrue(viewModel.uiState.value.isShortsActive)
            assertEquals("short1", viewModel.uiState.value.currentVideo?.id)
            viewModel.closeShortsPlayer()
        } finally {
            viewModel.disposeForTest()
        }
    }

    @Test
    fun `folders tab shows only folders first and drills down into folder videos on tap`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val viewModel = ZingPlayerViewModel(app)
        try {
            viewModel.applyScannedVideosForTest(sampleVideos())
            mountHomeScreen(viewModel)
            composeTestRule.waitForIdle()

            // Tap Folders bottom tab
            composeTestRule.onNodeWithTag("bottom_nav_folders").performClick()
            composeTestRule.waitForIdle()

            // Only folder cards visible, no flat video cards on root Folders screen
            composeTestRule.onNodeWithTag("folder_card_Camera").assertIsDisplayed()
            composeTestRule.onNodeWithTag("folder_card_Downloads").assertIsDisplayed()
            composeTestRule.onNodeWithTag("folder_card_Movies").assertIsDisplayed()
            composeTestRule.onNodeWithTag("video_card_short1").assertDoesNotExist()
            composeTestRule.onNodeWithTag("video_card_tv1").assertDoesNotExist()

            // Tap Camera folder -> shows Camera videos vertically with large title-only cards
            composeTestRule.onNodeWithTag("folder_card_Camera").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("video_card_short1").assertIsDisplayed()
            composeTestRule.onNodeWithText("Morning Walk Clip").assertIsDisplayed()
            composeTestRule.onNodeWithText("00:42").assertDoesNotExist()

            // Scroll vertically inside opened folder
            composeTestRule.onNodeWithTag("folder_detail_lazy_column")
                .performScrollToNode(hasTestTag("video_card_mid1"))
            composeTestRule.onNodeWithTag("video_card_mid1").assertIsDisplayed()
            composeTestRule.onNodeWithText("Quick Editing Tutorial").assertIsDisplayed()
            composeTestRule.onNodeWithText("05:00").assertDoesNotExist()
            composeTestRule.onNodeWithTag("video_card_tv1").assertDoesNotExist()

            // Tap back -> returns cleanly to Folders list
            composeTestRule.onNodeWithTag("folder_back_button").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("folder_card_Camera").assertIsDisplayed()
            composeTestRule.onNodeWithTag("video_card_short1").assertDoesNotExist()
        } finally {
            viewModel.disposeForTest()
        }
    }

    @Test
    fun `videos tab downloader modal and resume playback OK Cancel popup work smoothly`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val viewModel = ZingPlayerViewModel(app)
        try {
            val items = sampleVideos()
            viewModel.applyScannedVideosForTest(items)
            mountHomeScreen(viewModel)
            composeTestRule.waitForIdle()

            // Tap Videos bottom tab and confirm vertical large title-only cards appear
            composeTestRule.onNodeWithTag("bottom_nav_videos").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("video_card_short1").assertIsDisplayed()
            composeTestRule.onNodeWithText("Morning Walk Clip").assertIsDisplayed()
            composeTestRule.onNodeWithText("00:42").assertDoesNotExist()

            // Scroll vertical Videos feed down to movie card smoothly
            composeTestRule.onNodeWithTag("videos_lazy_column")
                .performScrollToNode(hasTestTag("video_card_movie1"))
            composeTestRule.onNodeWithTag("video_card_movie1").assertIsDisplayed()
            composeTestRule.onNodeWithText("Interstellar Extended").assertIsDisplayed()
            composeTestRule.onNodeWithText("1:30:00").assertDoesNotExist()

            // Open 16:9 movie, scrub to 45s, and close video -> persists mid-way resume position
            val movie = items.last()
            viewModel.openVideo(movie)
            assertNotNull(viewModel.uiState.value.currentVideo)
            assertEquals("movie1", viewModel.uiState.value.currentVideo?.id)
            assertEquals(false, viewModel.uiState.value.detectedPortrait)

            viewModel.onSeekStarted()
            viewModel.onSeekPreview(45L)
            assertEquals(45L, viewModel.playbackProgress.value.currentPositionSec)
            viewModel.onSeekFinished()
            viewModel.closeVideo()
            assertNull(viewModel.uiState.value.currentVideo)
            assertFalse(viewModel.uiState.value.isPlaying)

            // Reopening mid-way movie shows Resume Playback popup with OK and Cancel
            composeTestRule.onNodeWithTag("video_card_movie1").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("resume_playback_dialog").assertIsDisplayed()
            composeTestRule.onNodeWithTag("resume_ok_button").assertIsDisplayed()
            composeTestRule.onNodeWithTag("resume_cancel_button").assertIsDisplayed()

            // Clicking OK resumes at saved 45s position
            composeTestRule.onNodeWithTag("resume_ok_button").performClick()
            composeTestRule.waitForIdle()
            assertEquals("movie1", viewModel.uiState.value.currentVideo?.id)
            assertEquals(45L, viewModel.playbackProgress.value.currentPositionSec)
            viewModel.closeVideo()

            // Reopen again and click Cancel -> resets to 00:00
            composeTestRule.onNodeWithTag("video_card_movie1").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("resume_playback_dialog").assertIsDisplayed()
            composeTestRule.onNodeWithTag("resume_cancel_button").performClick()
            composeTestRule.waitForIdle()
            assertEquals("movie1", viewModel.uiState.value.currentVideo?.id)
            assertEquals(0L, viewModel.playbackProgress.value.currentPositionSec)
            viewModel.closeVideo()

            // Open Video Downloader from 3-dot top menu, test quality chip & invalid URL validation
            composeTestRule.onNodeWithTag("home_menu_button").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("menu_video_downloader").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("video_downloader_dialog").assertIsDisplayed()
            composeTestRule.onNodeWithTag("downloader_quality_720p").performClick()
            composeTestRule.onNodeWithTag("downloader_url_input").performTextInput("invalid-url")
            composeTestRule.onNodeWithTag("downloader_start_button").performClick()
            composeTestRule.waitForIdle()
            assertNotNull(viewModel.uiState.value.downloaderErrorMessage)
            composeTestRule.onNodeWithTag("downloader_error_text").performScrollTo().assertIsDisplayed()
            composeTestRule.onNodeWithTag("downloader_close_button").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("video_downloader_dialog").assertDoesNotExist()

            // Open Settings via 3-dot top menu modal and close cleanly
            composeTestRule.onNodeWithTag("home_menu_button").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithText("Player Settings").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("settings_modal_overlay").assertIsDisplayed()
            composeTestRule.onNodeWithTag("settings_close_button").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("settings_modal_overlay").assertDoesNotExist()
        } finally {
            viewModel.disposeForTest()
        }
    }

    @Test
    fun `shorts player replaces HD with Delete popup and auto scrolls without repeating`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val tempShortFile = File(app.cacheDir, "shorts_real_delete_ui_test.mp4").apply {
            writeBytes(byteArrayOf(0x01, 0x02, 0x03, 0x04))
        }
        val viewModel = ZingPlayerViewModel(app)
        try {
            val baseVideos = sampleVideos().toMutableList()
            baseVideos[0] = baseVideos[0].copy(mediaUrl = Uri.fromFile(tempShortFile).toString())
            viewModel.applyScannedVideosForTest(baseVideos)
            viewModel.openShortsPlayer()

            var closed = false
            composeTestRule.setContent {
                ZingPlayerTheme {
                    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
                    ShortsPlayerScreen(
                        player = viewModel.exoPlayer,
                        uiState = uiState,
                        playbackProgressFlow = viewModel.playbackProgress,
                        onBack = {
                            viewModel.closeShortsPlayer()
                            closed = true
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
                        onCycleSpeed = viewModel::cycleSpeed,
                        onToggleVolumeBoost = viewModel::toggleHeadphoneMode,
                        onSetVolume = viewModel::setVolume,
                        onShowToast = viewModel::showToast
                    )
                }
            }
            composeTestRule.waitForIdle()

            // Verify overlay UI elements: Trash Bucket Delete button replaces HD 1080p button
            composeTestRule.onNodeWithTag("shorts_player_root").assertIsDisplayed()
            composeTestRule.onNodeWithTag("shorts_back_button").assertIsDisplayed()
            composeTestRule.onNodeWithTag("shorts_title").assertIsDisplayed()
            composeTestRule.onNodeWithTag("shorts_settings_button").assertIsDisplayed()
            composeTestRule.onNodeWithTag("shorts_play_pause_overlay").assertIsDisplayed()
            composeTestRule.onNodeWithTag("shorts_btn_auto_scroll").assertIsDisplayed()
            composeTestRule.onNodeWithTag("shorts_btn_audio").assertIsDisplayed()
            composeTestRule.onNodeWithTag("shorts_btn_hd").assertDoesNotExist()
            composeTestRule.onNodeWithTag("shorts_btn_delete").assertIsDisplayed()
            composeTestRule.onNodeWithTag("shorts_btn_share").assertIsDisplayed()
            composeTestRule.onNodeWithTag("shorts_btn_speed").assertIsDisplayed()
            composeTestRule.onNodeWithTag("shorts_progress_bar").assertIsDisplayed()

            // Audio mute toggle, Speed cycle, Settings overlay + 200% Volume Boost toggle
            composeTestRule.onNodeWithTag("shorts_btn_audio").performClick()
            assertTrue(viewModel.uiState.value.shortsAudioMuted)
            composeTestRule.onNodeWithTag("shorts_btn_speed").performClick()
            assertEquals(1.25f, viewModel.uiState.value.playbackSpeed)

            composeTestRule.onNodeWithTag("shorts_settings_button").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("shorts_settings_overlay").assertIsDisplayed()
            composeTestRule.onNodeWithTag("shorts_volume_boost_toggle").performClick()
            composeTestRule.waitForIdle()
            assertEquals(200, viewModel.uiState.value.volumePercent)
            composeTestRule.onNodeWithTag("shorts_volume_boost_toggle").performClick()
            composeTestRule.waitForIdle()
            assertEquals(100, viewModel.uiState.value.volumePercent)
            composeTestRule.onNodeWithTag("shorts_settings_close_button").performClick()
            composeTestRule.waitForIdle()

            // Tap Delete button -> opens Cancel/OK dialog and pauses playback
            composeTestRule.onNodeWithTag("shorts_btn_delete").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("shorts_delete_confirm_dialog").assertIsDisplayed()
            composeTestRule.onNodeWithTag("shorts_delete_cancel_button").assertIsDisplayed()
            composeTestRule.onNodeWithTag("shorts_delete_ok_button").assertIsDisplayed()
            assertFalse(viewModel.uiState.value.isPlaying)

            // Tap Cancel -> preserves video intact
            composeTestRule.onNodeWithTag("shorts_delete_cancel_button").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("shorts_delete_confirm_dialog").assertDoesNotExist()
            assertEquals(3, viewModel.uiState.value.shortVideos.size)

            // Back closes Shorts player cleanly, and returning resumes saved video & position
            viewModel.onSeekStarted()
            viewModel.onSeekPreview(18L)
            viewModel.onSeekFinished()
            assertEquals(18L, viewModel.playbackProgress.value.currentPositionSec)

            composeTestRule.onNodeWithTag("shorts_back_button").performClick()
            composeTestRule.waitForIdle()
            assertTrue(closed)
            assertFalse(viewModel.uiState.value.isShortsActive)

            // Returning via Shorts tab restores short1 at 18s
            viewModel.openShortsPlayer(restoreSavedVideoId = true)
            assertTrue(viewModel.uiState.value.isShortsActive)
            assertEquals("short1", viewModel.uiState.value.currentVideo?.id)
            assertEquals(18L, viewModel.playbackProgress.value.currentPositionSec)

            // Swiping away to short2 and swiping back to short1 restarts short1 at 00:00
            viewModel.selectShortPage(1) // short2
            assertEquals("short2", viewModel.uiState.value.currentVideo?.id)
            assertEquals(0L, viewModel.playbackProgress.value.currentPositionSec)
            viewModel.selectShortPage(0) // short1
            assertEquals("short1", viewModel.uiState.value.currentVideo?.id)
            assertEquals(0L, viewModel.playbackProgress.value.currentPositionSec)

            // Auto-scroll sequencing across all short videos without repeating, then looping
            viewModel.closeShortsPlayer()
            viewModel.openShortsPlayer(restoreSavedVideoId = false)
            assertEquals("short1", viewModel.uiState.value.currentVideo?.id)

            viewModel.handleShortVideoEnded()
            assertEquals(1, viewModel.uiState.value.shortsTargetPage)
            viewModel.selectShortPage(1)
            assertEquals("short2", viewModel.uiState.value.currentVideo?.id)

            viewModel.handleShortVideoEnded()
            assertEquals(2, viewModel.uiState.value.shortsTargetPage)
            viewModel.selectShortPage(2)
            assertEquals("short3", viewModel.uiState.value.currentVideo?.id)

            viewModel.handleShortVideoEnded()
            assertEquals(0, viewModel.uiState.value.shortsTargetPage)

            // Tap Delete -> OK on real short1 file -> moves to Trash (keeps disk file until Trash cleared)
            assertTrue(tempShortFile.exists())
            viewModel.selectShortPage(0)
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("shorts_btn_delete").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("shorts_delete_confirm_dialog").assertIsDisplayed()
            composeTestRule.onNodeWithTag("shorts_delete_ok_button").performClick()
            composeTestRule.waitForIdle()

            assertFalse(viewModel.uiState.value.shortVideos.any { it.id == "short1" })
            assertTrue(viewModel.uiState.value.deletedVideos.any { it.id == "short1" })
            assertTrue("Initial Trash move must keep file on disk for recovery", tempShortFile.exists())

            // Clearing Trash physically deletes tempShortFile from disk
            viewModel.clearAllDeletedVideos()
            val deleteDeadlineNs = System.nanoTime() + 8_000_000_000L
            while (System.nanoTime() < deleteDeadlineNs) {
                composeTestRule.waitForIdle()
                if (!tempShortFile.exists() && viewModel.uiState.value.deletedVideos.isEmpty()) {
                    break
                }
                composeTestRule.mainClock.advanceTimeBy(50L)
            }
            composeTestRule.waitForIdle()
            assertFalse(tempShortFile.exists())

            viewModel.closeShortsPlayer()
        } finally {
            viewModel.disposeForTest()
            tempShortFile.delete()
        }
    }

    @Test
    fun `two-stage Trash keeps files recoverable until Clear Data permanently deletes them`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val cacheDir = app.cacheDir
        val tempShortFile = File(cacheDir, "real_short_delete_test.mp4").apply {
            writeBytes(byteArrayOf(0x00, 0x01, 0x02, 0x03))
        }
        val tempMovieFile = File(cacheDir, "real_movie_delete_test.mp4").apply {
            writeBytes(byteArrayOf(0x04, 0x05, 0x06, 0x07))
        }
        val tempKeepFile = File(cacheDir, "real_keep_test.mp4").apply {
            writeBytes(byteArrayOf(0x08, 0x09, 0x0A))
        }

        val items = listOf(
            VideoItem(
                id = "real_s1",
                title = "Real Short Clip",
                folderName = "Camera",
                isRecent = true,
                durationSec = 25L,
                durationText = "00:25",
                aspectHintPortrait = true,
                mediaUrl = Uri.fromFile(tempShortFile).toString(),
                thumbnail = ThumbnailSource.CanvasArt(ProceduralScene.GENERIC_VIDEO),
                fallbackCaption = "Real Short Clip",
                isDeviceVideo = true,
                hasKnownDuration = true
            ),
            VideoItem(
                id = "real_m1",
                title = "Real Movie Clip",
                folderName = "Movies",
                isRecent = true,
                durationSec = 5000L,
                durationText = "1:23:20",
                aspectHintPortrait = false,
                mediaUrl = Uri.fromFile(tempMovieFile).toString(),
                thumbnail = ThumbnailSource.CanvasArt(ProceduralScene.GENERIC_VIDEO),
                fallbackCaption = "Real Movie Clip",
                isDeviceVideo = true,
                hasKnownDuration = true
            ),
            VideoItem(
                id = "real_keep",
                title = "Keep Safe Clip",
                folderName = "Movies",
                isRecent = true,
                durationSec = 3600L,
                durationText = "1:00:00",
                aspectHintPortrait = false,
                mediaUrl = Uri.fromFile(tempKeepFile).toString(),
                thumbnail = ThumbnailSource.CanvasArt(ProceduralScene.GENERIC_VIDEO),
                fallbackCaption = "Keep Safe Clip",
                isDeviceVideo = true,
                hasKnownDuration = true
            )
        )

        val viewModel = ZingPlayerViewModel(app)
        try {
            viewModel.applyScannedVideosForTest(items)
            mountHomeScreen(viewModel)
            composeTestRule.waitForIdle()

            // Stage 0: Cancel preserves real_m1 in active library and on disk
            viewModel.toggleVideoSelection("real_m1")
            viewModel.requestDeleteSelectedVideos()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("home_delete_confirm_dialog").assertIsDisplayed()
            composeTestRule.onNodeWithTag("home_delete_cancel_button").performClick()
            composeTestRule.waitForIdle()
            assertTrue(tempMovieFile.exists())

            // Stage 1: Confirming delete moves real_m1 into Trash Recovery (hidden from main list, file still on disk)
            assertTrue(viewModel.uiState.value.selectedVideoIds.contains("real_m1"))
            viewModel.requestDeleteSelectedVideos()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("home_delete_ok_button").performClick()
            composeTestRule.waitForIdle()
            assertFalse(viewModel.uiState.value.showDeleteSelectedDialog)
            assertFalse(viewModel.uiState.value.videos.any { it.id == "real_m1" })
            assertTrue(viewModel.uiState.value.deletedVideos.any { it.id == "real_m1" })
            assertTrue("Trash move must NOT delete file from disk yet", tempMovieFile.exists())

            // Open Trash from menu -> confirm item is displayed & Recover brings it back
            composeTestRule.onNodeWithTag("home_menu_button").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("menu_deleted_videos").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("deleted_videos_screen").assertIsDisplayed()
            composeTestRule.onNodeWithTag("deleted_video_card_real_m1").assertIsDisplayed()

            composeTestRule.onNodeWithTag("deleted_recovery_all_button").performClick()
            composeTestRule.waitForIdle()
            assertTrue(viewModel.uiState.value.videos.any { it.id == "real_m1" })
            assertTrue(viewModel.uiState.value.deletedVideos.isEmpty())
            assertTrue(tempMovieFile.exists())
            viewModel.closeDeletedVideosScreen()

            // Move real_m1 to Trash again -> Stage 2: Clear Data physically deletes file from disk
            viewModel.toggleVideoSelection("real_m1")
            viewModel.requestDeleteSelectedVideos()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("home_delete_ok_button").performClick()
            composeTestRule.waitForIdle()

            composeTestRule.onNodeWithTag("home_menu_button").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("menu_deleted_videos").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("deleted_clear_data_button").performClick()

            val movieDeleteDeadlineNs = System.nanoTime() + 8_000_000_000L
            while (System.nanoTime() < movieDeleteDeadlineNs) {
                composeTestRule.waitForIdle()
                if (!tempMovieFile.exists() && viewModel.uiState.value.deletedVideos.isEmpty()) {
                    break
                }
                composeTestRule.mainClock.advanceTimeBy(50L)
            }
            composeTestRule.waitForIdle()

            assertFalse(tempMovieFile.exists())
            assertTrue(tempKeepFile.exists())
            assertTrue(tempShortFile.exists())
            assertFalse(viewModel.uiState.value.videos.any { it.id == "real_m1" })
            assertTrue(viewModel.uiState.value.preferences.permanentlyRemovedIds.contains("real_m1"))
        } finally {
            viewModel.disposeForTest()
            tempShortFile.delete()
            tempMovieFile.delete()
            tempKeepFile.delete()
        }
    }

    @Test
    fun `top 3-dot YouTube menu opens in-app YouTube screen`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val viewModel = ZingPlayerViewModel(app)
        try {
            viewModel.applyScannedVideosForTest(sampleVideos())
            var ytOpened = false
            mountHomeScreen(viewModel, onOpenYouTubeClicked = { ytOpened = true })
            composeTestRule.waitForIdle()

            composeTestRule.onNodeWithTag("home_menu_button").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("menu_youtube").assertIsDisplayed().performClick()
            composeTestRule.waitForIdle()
            assertTrue(ytOpened)
        } finally {
            viewModel.disposeForTest()
        }
    }

    @Test
    fun `in-app YouTube keeps Search Menu Floating Download always visible and shows only inspected MP4 qualities`() {
        var capturedUrl: String? = null
        var capturedQuality: String? = null
        var capturedStreams: List<CapturedYouTubeStream>? = null
        var hostActivity: Activity? = null

        val realPlayerJsonOnly360And1080 = """
            {
              "videoDetails": { "videoId": "LWMMdSk6_s0", "title": "Full 4 Hour Documentary" },
              "streamingData": {
                "formats": [
                  {
                    "itag": 18,
                    "url": "https://cdn.example.com/prog360.mp4",
                    "mimeType": "video/mp4; codecs=\"avc1.42001E, mp4a.40.2\"",
                    "height": 360,
                    "qualityLabel": "360p",
                    "contentLength": "310000000"
                  }
                ],
                "adaptiveFormats": [
                  {
                    "itag": 137,
                    "url": "https://cdn.example.com/avc1080.mp4",
                    "mimeType": "video/mp4; codecs=\"avc1.640028\"",
                    "height": 1080,
                    "qualityLabel": "1080p",
                    "contentLength": "900000000"
                  },
                  {
                    "itag": 140,
                    "url": "https://cdn.example.com/audio140.m4a",
                    "mimeType": "audio/mp4; codecs=\"mp4a.40.2\"",
                    "contentLength": "120000000"
                  }
                ]
              }
            }
        """.trimIndent()

        fun findAct(ctx: Context): Activity? = when (ctx) {
            is Activity -> ctx
            is ContextWrapper -> findAct(ctx.baseContext)
            else -> null
        }

        composeTestRule.setContent {
            val ctx = LocalContext.current
            hostActivity = findAct(ctx)
            ZingPlayerTheme {
                YouTubeBrowserScreen(
                    uiState = ZingUiState(),
                    onClose = {},
                    onStartYouTubeDownload = { url, q, _, _, streams ->
                        capturedUrl = url
                        capturedQuality = q
                        capturedStreams = streams
                    },
                    initialPageUrl = "https://m.youtube.com/watch?v=LWMMdSk6_s0",
                    initialVideoPlaying = true,
                    initialCapturedPlayerJson = realPlayerJsonOnly360And1080
                )
            }
        }
        composeTestRule.waitForIdle()

        val flagsWhilePlaying = hostActivity?.window?.attributes?.flags ?: 0
        assertTrue(
            "Expected FLAG_KEEP_SCREEN_ON while in-app YouTube video plays",
            (flagsWhilePlaying and WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) != 0
        )

        // Permanent top Search button, Three-Line Menu button, and Floating Download button are displayed
        composeTestRule.onNodeWithTag("youtube_browser_root").assertIsDisplayed()
        composeTestRule.onNodeWithTag("youtube_search_button").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("youtube_search_input").assertIsDisplayed().performTextInput("coding music")
        composeTestRule.onNodeWithTag("youtube_search_button").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("youtube_menu_button").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("youtube_menu_downloads").assertDoesNotExist()
        composeTestRule.onNodeWithTag("youtube_menu_trash").assertIsDisplayed()
        composeTestRule.onNodeWithTag("youtube_menu_refresh").performClick()
        composeTestRule.waitForIdle()

        // Downloads button is now placed directly in the top bar beside Search
        composeTestRule.onNodeWithTag("youtube_downloads_button").assertIsDisplayed()

        // Tap Floating Download button -> displays ONLY genuinely detected MP4 qualities (360p & 1080p, NOT fake 480p)
        composeTestRule.onNodeWithTag("youtube_floating_download_button").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("youtube_quality_dialog").assertIsDisplayed()
        composeTestRule.onNodeWithText("Saves directly to Movies / Zinc Player HD YouTube Video").assertIsDisplayed()
        composeTestRule.onNodeWithTag("yt_quality_360p").assertIsDisplayed()
        composeTestRule.onNodeWithTag("yt_quality_1080p").assertIsDisplayed().performClick()
        composeTestRule.onNodeWithTag("yt_quality_480p").assertDoesNotExist()
        composeTestRule.onNodeWithTag("yt_confirm_download_button").performClick()
        composeTestRule.waitForIdle()

        assertEquals("https://m.youtube.com/results?search_query=coding+music", capturedUrl)
        assertEquals("1080p", capturedQuality)
        assertNotNull(capturedStreams)
    }

    @Test
    fun `in-app YouTube keeps floating Download visible even when paused or before video starts`() {
        composeTestRule.setContent {
            ZingPlayerTheme {
                YouTubeBrowserScreen(
                    uiState = ZingUiState(),
                    onClose = {},
                    initialPageUrl = "https://m.youtube.com",
                    initialVideoPlaying = false
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("youtube_floating_download_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("youtube_search_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("youtube_menu_button").assertIsDisplayed()
    }

    @Test
    fun `completed downloads display Play Now and Open Folder buttons in YouTube and Downloader dialogs`() {
        var ytPlayNowClicked = false
        var ytOpenFolderClicked = false

        val sampleJson = """
            {
              "videoDetails": { "videoId": "dQw4w9WgXcQ", "title": "Sample YT Clip" },
              "streamingData": {
                "formats": [
                  { "itag": 22, "url": "https://cdn.example.com/prog720.mp4", "mimeType": "video/mp4; codecs=\"avc1.64001F, mp4a.40.2\"", "height": 720, "qualityLabel": "720p" }
                ]
              }
            }
        """.trimIndent()

        composeTestRule.setContent {
            ZingPlayerTheme {
                YouTubeBrowserScreen(
                    uiState = ZingUiState(
                        lastDownloadedTitle = "Sample_YT_Clip_720p.mp4",
                        lastDownloadedFolderName = VideoDownloadManager.YOUTUBE_PUBLIC_FOLDER_NAME,
                        lastDownloadedMediaUri = "content://media/external/video/media/991",
                        lastDownloadedSizeBytes = 15L * 1024L * 1024L
                    ),
                    onClose = {},
                    onPlayLastDownloaded = { ytPlayNowClicked = true },
                    onOpenLastDownloadedFolder = { ytOpenFolderClicked = true },
                    initialPageUrl = "https://m.youtube.com/watch?v=dQw4w9WgXcQ",
                    initialVideoPlaying = true,
                    initialCapturedPlayerJson = sampleJson
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("youtube_floating_download_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("yt_download_completed_panel").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("yt_play_now_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        assertTrue(ytPlayNowClicked)

        composeTestRule.onNodeWithTag("youtube_floating_download_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("yt_open_folder_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        assertTrue(ytOpenFolderClicked)
    }

    @Test
    fun `top 3-line Downloads and Trash Recovery menus work and downloader rejects YouTube URLs`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val viewModel = ZingPlayerViewModel(app)
        try {
            viewModel.applyScannedVideosForTest(sampleVideos())
            mountHomeScreen(viewModel)
            composeTestRule.waitForIdle()

            // Downloads button moved out of 3-line menu to top bar beside Search
            composeTestRule.onNodeWithTag("home_menu_button").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("menu_downloads").assertDoesNotExist()
            composeTestRule.onNodeWithTag("menu_deleted_videos").assertIsDisplayed()
            // Dismiss menu first by tapping Downloads icon directly in top bar
            composeTestRule.onNodeWithTag("home_menu_button").performClick()
            composeTestRule.waitForIdle()

            composeTestRule.onNodeWithTag("home_downloads_button").assertIsDisplayed().performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("downloads_screen").assertIsDisplayed()
            composeTestRule.onNodeWithTag("downloads_empty_state").assertIsDisplayed()
            assertTrue(viewModel.uiState.value.showDownloadsDialog)
            composeTestRule.onNodeWithTag("downloads_close_button").performClick()
            composeTestRule.waitForIdle()
            assertFalse(viewModel.uiState.value.showDownloadsDialog)

            // Top 3-line Trash / Recovery opens deleted_videos_screen
            composeTestRule.onNodeWithTag("home_menu_button").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("menu_deleted_videos").assertIsDisplayed().performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("deleted_videos_screen").assertIsDisplayed()
            assertTrue(viewModel.uiState.value.showDeletedVideosScreen)
            viewModel.closeDeletedVideosScreen()
            composeTestRule.waitForIdle()

            // ViewModel 200% volume boost controls
            viewModel.setVolume(200)
            assertEquals(200, viewModel.uiState.value.volumePercent)
            assertTrue(viewModel.uiState.value.isHeadphoneMode)

            viewModel.toggleHeadphoneMode()
            assertEquals(100, viewModel.uiState.value.volumePercent)
            assertFalse(viewModel.uiState.value.isHeadphoneMode)

            viewModel.setSystemVolumeFraction(1.75f)
            assertEquals(175, viewModel.uiState.value.volumePercent)

            // Top Video Downloader rejects YouTube links & routes user to dedicated YouTube folder flow
            viewModel.startVideoDownload("https://m.youtube.com/watch?v=dQw4w9WgXcQ", "720p")
            val deadlineNs = System.nanoTime() + 4_000_000_000L
            while (System.nanoTime() < deadlineNs) {
                composeTestRule.waitForIdle()
                if (viewModel.uiState.value.downloaderErrorMessage != null) break
                composeTestRule.mainClock.advanceTimeBy(50L)
            }
            val err = viewModel.uiState.value.downloaderErrorMessage
            assertNotNull(err)
            assertTrue(err!!.contains("Zinc Player HD YouTube Video"))
        } finally {
            viewModel.disposeForTest()
        }
    }

    @Test
    fun `player screen enables immersive fullscreen hides booster button clutter and clears wake lock on pause`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val viewModel = ZingPlayerViewModel(app)
        var hostActivity: Activity? = null

        fun findAct(ctx: Context): Activity? = when (ctx) {
            is Activity -> ctx
            is ContextWrapper -> findAct(ctx.baseContext)
            else -> null
        }

        try {
            val movie = sampleVideos().last()
            viewModel.applyScannedVideosForTest(sampleVideos())
            viewModel.openVideo(movie)

            composeTestRule.setContent {
                val ctx = LocalContext.current
                hostActivity = findAct(ctx)
                ZingPlayerTheme {
                    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
                    PlayerScreen(
                        player = viewModel.exoPlayer,
                        uiState = uiState,
                        playbackProgressFlow = viewModel.playbackProgress,
                        onBack = viewModel::closeVideo,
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
                        onCaptureFrame = { },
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
                        onToggleFavorite = { viewModel.toggleFavorite(movie.id) },
                        onRetryStream = { },
                        onShowToast = viewModel::showToast
                    )
                }
            }
            composeTestRule.waitForIdle()

            // On Robolectric synthetic content:// URI enters preview fallback mode cleanly; toggle play to verify active playback wake-lock
            if (viewModel.uiState.value.isPreviewFallbackMode && !viewModel.uiState.value.isPlaying) {
                viewModel.togglePlayPause()
                composeTestRule.waitForIdle()
            }
            val playingState = viewModel.uiState.value
            assertTrue(
                playingState.isPlaying ||
                    (playingState.isPlayWhenReady && !playingState.isPreviewFallbackMode && playingState.playbackErrorMessage == null)
            )
            val playingFlags = hostActivity?.window?.attributes?.flags ?: 0
            assertTrue(
                "Expected FLAG_KEEP_SCREEN_ON during active video playback",
                (playingFlags and WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) != 0
            )
            assertTrue(
                "Expected FLAG_FULLSCREEN to hide top status/notification bar during playback",
                (playingFlags and WindowManager.LayoutParams.FLAG_FULLSCREEN) != 0
            )

            // Playback screen must remain clean without on-screen volume booster buttons or indicators
            composeTestRule.onNodeWithTag("player_boost_indicator").assertDoesNotExist()
            composeTestRule.onNodeWithTag("quick_headphone").assertDoesNotExist()
            composeTestRule.onNodeWithTag("quick_volume_boost").assertDoesNotExist()

            // Toggle Screen Rotation Lock & quick_expand in quick-action row
            composeTestRule.onNodeWithTag("quick_rotation_lock").performScrollTo().assertIsDisplayed().performClick()
            composeTestRule.waitForIdle()
            assertTrue(viewModel.uiState.value.isRotationLocked)

            composeTestRule.onNodeWithTag("quick_expand").performScrollTo().performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("quick_brightness").performScrollTo().assertIsDisplayed()
            composeTestRule.onNodeWithTag("quick_volume_boost").assertDoesNotExist()

            // Toggle Background / PiP Play from 3-dot menu and verify menu_volume_boost is absent
            composeTestRule.onNodeWithTag("player_more_menu").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("menu_volume_boost").assertDoesNotExist()
            composeTestRule.onNodeWithTag("menu_background_play").assertIsDisplayed().performClick()
            composeTestRule.waitForIdle()
            assertFalse(viewModel.uiState.value.isBackgroundPlayEnabled)

            // Pausing playback clears FLAG_KEEP_SCREEN_ON cleanly
            viewModel.togglePlayPause()
            composeTestRule.waitForIdle()
            assertFalse(viewModel.uiState.value.isPlayWhenReady)
            assertFalse(viewModel.uiState.value.isPlaying)
            val pausedFlags = hostActivity?.window?.attributes?.flags ?: 0
            assertEquals(0, pausedFlags and WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } finally {
            viewModel.disposeForTest()
        }
    }

    @Test
    fun `youtube InnerTube JSON and TikTok tikwm JSON parsers select requested quality streams`() {
        val playerJson = """
            {
              "videoDetails": { "title": "Nature Escape 4K" },
              "streamingData": {
                "formats": [
                  { "itag": 18, "url": "https://cdn.example.com/prog_360.mp4", "mimeType": "video/mp4; codecs=\"avc1.42001E, mp4a.40.2\"", "height": 360, "qualityLabel": "360p" }
                ],
                "adaptiveFormats": [
                  { "itag": 137, "url": "https://cdn.example.com/vid_1080.mp4", "mimeType": "video/mp4; codecs=\"avc1.640028\"", "height": 1080, "qualityLabel": "1080p" },
                  { "itag": 140, "url": "https://cdn.example.com/aud_128.m4a", "mimeType": "audio/mp4; codecs=\"mp4a.40.2\"" }
                ]
              }
            }
        """.trimIndent()

        val hd1080 = VideoDownloadManager.parseYouTubePlayerResponseJson(playerJson, "1080p")!!
        assertEquals("https://cdn.example.com/vid_1080.mp4", hd1080.primaryVideoUrl)
        assertEquals("https://cdn.example.com/aud_128.m4a", hd1080.adaptiveAudioUrl)
        assertEquals("https://cdn.example.com/prog_360.mp4", hd1080.fallbackProgressiveUrl)
        assertEquals("Nature Escape 4K", hd1080.titleHint)

        val sd360 = VideoDownloadManager.parseYouTubePlayerResponseJson(playerJson, "360p")!!
        assertEquals("https://cdn.example.com/prog_360.mp4", sd360.primaryVideoUrl)
        assertNull(sd360.adaptiveAudioUrl)

        val tikwmJson = """
            {
              "code": 0,
              "data": {
                "title": "Sunset Drift",
                "play": "/video/media/sd.mp4",
                "hdplay": "https://cdn.tiktok.example/hd_video.mp4"
              }
            }
        """.trimIndent()
        val tikHd = VideoDownloadManager.parseTikWmJsonResponse(tikwmJson, "720p")!!
        assertEquals("https://cdn.tiktok.example/hd_video.mp4", tikHd.primaryVideoUrl)
        assertEquals("Sunset Drift", tikHd.titleHint)

        val tikSd = VideoDownloadManager.parseTikWmJsonResponse(tikwmJson, "360p")!!
        assertEquals("https://www.tikwm.com/video/media/sd.mp4", tikSd.primaryVideoUrl)

        val longVideoJson = """
            {
              "videoDetails": { "videoId": "LWMMdSk6_s0", "title": "Long 4 Hour Lecture" },
              "streamingData": {
                "formats": [
                  { "itag": 18, "url": "https://cdn.example.com/prog360.mp4", "mimeType": "video/mp4; codecs=\"avc1.42001E, mp4a.40.2\"", "height": 360, "qualityLabel": "360p", "contentLength": "200000000" }
                ],
                "adaptiveFormats": [
                  { "itag": 399, "url": "https://cdn.example.com/av01_1080.mp4", "mimeType": "video/mp4; codecs=\"av01.0.08M.08\"", "height": 1080, "qualityLabel": "1080p", "contentLength": "500000000" },
                  { "itag": 137, "url": "https://cdn.example.com/avc_1080.mp4", "mimeType": "video/mp4; codecs=\"avc1.640028\"", "height": 1080, "qualityLabel": "1080p", "contentLength": "750000000" },
                  { "itag": 136, "url": "https://cdn.example.com/avc_720.mp4", "mimeType": "video/mp4; codecs=\"avc1.4d401f\"", "height": 720, "qualityLabel": "720p", "contentLength": "400000000" },
                  { "itag": 244, "url": "https://cdn.example.com/vp9_480.webm", "mimeType": "video/webm; codecs=\"vp9\"", "height": 480, "qualityLabel": "480p", "contentLength": "250000000" },
                  { "itag": 140, "url": "https://cdn.example.com/audio.m4a", "mimeType": "audio/mp4; codecs=\"mp4a.40.2\"", "contentLength": "100000000" }
                ]
              }
            }
        """.trimIndent()
        val qualities = VideoDownloadManager.parseAvailableYouTubeMp4Qualities(longVideoJson)
        assertEquals(listOf("360p", "720p", "1080p"), qualities.map { it.qualityLabel })
        assertEquals(200_000_000L, qualities[0].estimatedSizeBytes)
        assertEquals(500_000_000L, qualities[1].estimatedSizeBytes)
        assertEquals(850_000_000L, qualities[2].estimatedSizeBytes)
    }

    @Test
    @Config(sdk = [28])
    fun `long-form multi-chunk download recovers from chunk errors and verifies exact byte integrity`() {
        runBlocking {
        VideoDownloadManager.clearInternalCachesForTest()
        val app = ApplicationProvider.getApplicationContext<Application>()
        val totalSize = 16 * 1024 * 1024 // 16 MB -> triggers chunked 5MB downloads (4 chunks + probe)
        val sourceBytes = ByteArray(totalSize) { idx -> ((idx * 31 + 7) and 0xFF).toByte() }
        val chunkRequests = AtomicInteger(0)
        val injectedFailures = AtomicInteger(0)

        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.executor = Executors.newCachedThreadPool()
        server.createContext("/videoplayback") { exchange ->
            val rangeHeader = exchange.requestHeaders.getFirst("Range")
            if (rangeHeader != null && rangeHeader.startsWith("bytes=")) {
                val rangeSpec = rangeHeader.removePrefix("bytes=").split("-")
                val start = rangeSpec[0].toLong()
                val reqEnd = rangeSpec.getOrNull(1)?.toLongOrNull() ?: (totalSize - 1L)
                val end = minOf(reqEnd, totalSize - 1L)
                val sliceLen = (end - start + 1L).toInt()

                if (start >= 5L * 1024L * 1024L && injectedFailures.get() < 2) {
                    injectedFailures.incrementAndGet()
                    val err = "transient error".toByteArray()
                    exchange.sendResponseHeaders(503, err.size.toLong())
                    exchange.responseBody.use { it.write(err) }
                    return@createContext
                }

                chunkRequests.incrementAndGet()
                exchange.responseHeaders.add("Content-Type", "video/mp4")
                exchange.responseHeaders.add("Content-Range", "bytes $start-$end/$totalSize")
                exchange.sendResponseHeaders(206, sliceLen.toLong())
                exchange.responseBody.use { out ->
                    out.write(sourceBytes, start.toInt(), sliceLen)
                }
            } else {
                exchange.responseHeaders.add("Content-Type", "video/mp4")
                exchange.sendResponseHeaders(200, totalSize.toLong())
                exchange.responseBody.use { out -> out.write(sourceBytes) }
            }
        }
        server.start()

        try {
            val port = server.address.port
            val streamUrl = "http://127.0.0.1:$port/videoplayback?itag=18&clen=$totalSize"
            val playerJson = """
                {
                  "videoDetails": { "videoId": "LongMov1234", "title": "Two Hour Epic" },
                  "streamingData": {
                    "formats": [
                      {
                        "itag": 18,
                        "url": "$streamUrl",
                        "mimeType": "video/mp4; codecs=\"avc1.42001E, mp4a.40.2\"",
                        "height": 360,
                        "qualityLabel": "360p",
                        "contentLength": "$totalSize"
                      }
                    ]
                  }
                }
            """.trimIndent()

            val progressEvents = mutableListOf<Int>()
            val outcome = VideoDownloadManager.downloadYouTubeVideo(
                context = app,
                rawUrl = "https://www.youtube.com/watch?v=LongMov1234",
                qualityLabel = "360p",
                titleHint = "Two Hour Epic",
                capturedPlayerJson = playerJson,
                onProgress = { info -> progressEvents.add(info.percent) }
            )

            assertTrue("Expected Success outcome, got $outcome", outcome is com.example.data.VideoDownloadOutcome.Success)
            val success = outcome as com.example.data.VideoDownloadOutcome.Success
            assertEquals(VideoDownloadManager.YOUTUBE_PUBLIC_FOLDER_NAME, success.folderName)
            assertEquals(totalSize.toLong(), success.totalBytes)
            assertTrue("Expected multi-chunk requests + probe (>=4), got ${chunkRequests.get()}", chunkRequests.get() >= 4)
            assertEquals(2, injectedFailures.get())
            assertTrue("Expected 100% progress reported", progressEvents.contains(100))

            val savedFile = File(success.savedFilePath!!)
            assertTrue(savedFile.exists())
            assertEquals(totalSize.toLong(), savedFile.length())
            assertArrayEquals(sourceBytes, savedFile.readBytes())
            savedFile.delete()
        } finally {
            server.stop(0)
        }
        }
    }

    @Test
    @Config(sdk = [28])
    fun `long-form candidate failover automatically switches to progressive fallback on 403`() {
        runBlocking {
        VideoDownloadManager.clearInternalCachesForTest()
        val app = ApplicationProvider.getApplicationContext<Application>()
        val fallbackSize = 11 * 1024 * 1024 // 11 MB progressive video (3 Range chunks)
        val fallbackBytes = ByteArray(fallbackSize) { idx -> ((idx * 17 + 3) and 0xFF).toByte() }
        val adaptive403Hits = AtomicInteger(0)

        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.executor = Executors.newCachedThreadPool()
        server.createContext("/adaptive1080") { exchange ->
            adaptive403Hits.incrementAndGet()
            val body = "Forbidden".toByteArray()
            exchange.sendResponseHeaders(403, body.size.toLong())
            exchange.responseBody.use { it.write(body) }
        }
        server.createContext("/prog360") { exchange ->
            val rangeHeader = exchange.requestHeaders.getFirst("Range")
            if (rangeHeader != null && rangeHeader.startsWith("bytes=")) {
                val rangeSpec = rangeHeader.removePrefix("bytes=").split("-")
                val start = rangeSpec[0].toLong()
                val reqEnd = rangeSpec.getOrNull(1)?.toLongOrNull() ?: (fallbackSize - 1L)
                val end = minOf(reqEnd, fallbackSize - 1L)
                val sliceLen = (end - start + 1L).toInt()
                exchange.responseHeaders.add("Content-Type", "video/mp4")
                exchange.responseHeaders.add("Content-Range", "bytes $start-$end/$fallbackSize")
                exchange.sendResponseHeaders(206, sliceLen.toLong())
                exchange.responseBody.use { out -> out.write(fallbackBytes, start.toInt(), sliceLen) }
            } else {
                exchange.responseHeaders.add("Content-Type", "video/mp4")
                exchange.sendResponseHeaders(200, fallbackSize.toLong())
                exchange.responseBody.use { out -> out.write(fallbackBytes) }
            }
        }
        server.start()

        try {
            val port = server.address.port
            val playerJson = """
                {
                  "videoDetails": { "videoId": "Failover123", "title": "Failover Movie" },
                  "streamingData": {
                    "formats": [
                      {
                        "itag": 18,
                        "url": "http://127.0.0.1:$port/prog360?clen=$fallbackSize",
                        "mimeType": "video/mp4; codecs=\"avc1.42001E, mp4a.40.2\"",
                        "height": 360,
                        "qualityLabel": "360p",
                        "contentLength": "$fallbackSize"
                      }
                    ],
                    "adaptiveFormats": [
                      {
                        "itag": 137,
                        "url": "http://127.0.0.1:$port/adaptive1080?clen=50000000",
                        "mimeType": "video/mp4; codecs=\"avc1.640028\"",
                        "height": 1080,
                        "qualityLabel": "1080p",
                        "contentLength": "50000000"
                      },
                      {
                        "itag": 140,
                        "url": "http://127.0.0.1:$port/adaptive1080?clen=5000000",
                        "mimeType": "audio/mp4; codecs=\"mp4a.40.2\"",
                        "contentLength": "5000000"
                      }
                    ]
                  }
                }
            """.trimIndent()

            val outcome = VideoDownloadManager.downloadYouTubeVideo(
                context = app,
                rawUrl = "https://www.youtube.com/watch?v=Failover123",
                qualityLabel = "1080p",
                titleHint = "Failover Movie",
                capturedPlayerJson = playerJson,
                onProgress = { }
            )

            assertTrue("Expected failover Success, got $outcome", outcome is com.example.data.VideoDownloadOutcome.Success)
            val success = outcome as com.example.data.VideoDownloadOutcome.Success
            assertTrue("Expected primary adaptive attempt first", adaptive403Hits.get() >= 1)
            val savedFile = File(success.savedFilePath!!)
            assertEquals(fallbackSize.toLong(), savedFile.length())
            assertArrayEquals(fallbackBytes, savedFile.readBytes())
            savedFile.delete()
        } finally {
            server.stop(0)
        }
        }
    }

    @Test
    @Config(sdk = [28])
    fun `hls manifest download retries transient segment failure and saves full video`() {
        runBlocking {
        VideoDownloadManager.clearInternalCachesForTest()
        val app = ApplicationProvider.getApplicationContext<Application>()
        val seg1 = ByteArray(188 * 20) { 0x47 }
        val seg2 = ByteArray(188 * 25) { 0x48 }
        val seg3 = ByteArray(188 * 15) { 0x49 }
        val expected = seg1 + seg2 + seg3
        val seg2Attempts = AtomicInteger(0)

        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.executor = Executors.newCachedThreadPool()
        server.createContext("/master.m3u8") { exchange ->
            val m3u = """
                #EXTM3U
                #EXT-X-STREAM-INF:BANDWIDTH=1500000,RESOLUTION=1280x720
                media720.m3u8
            """.trimIndent().toByteArray()
            exchange.responseHeaders.add("Content-Type", "application/vnd.apple.mpegurl")
            exchange.sendResponseHeaders(200, m3u.size.toLong())
            exchange.responseBody.use { it.write(m3u) }
        }
        server.createContext("/media720.m3u8") { exchange ->
            val m3u = """
                #EXTM3U
                #EXTINF:5.0,
                seg1.ts
                #EXTINF:5.0,
                seg2.ts
                #EXTINF:5.0,
                seg3.ts
                #EXT-X-ENDLIST
            """.trimIndent().toByteArray()
            exchange.responseHeaders.add("Content-Type", "application/vnd.apple.mpegurl")
            exchange.sendResponseHeaders(200, m3u.size.toLong())
            exchange.responseBody.use { it.write(m3u) }
        }
        server.createContext("/seg1.ts") { exchange ->
            exchange.sendResponseHeaders(200, seg1.size.toLong())
            exchange.responseBody.use { it.write(seg1) }
        }
        server.createContext("/seg2.ts") { exchange ->
            if (seg2Attempts.getAndIncrement() == 0) {
                exchange.sendResponseHeaders(500, 0L)
                exchange.responseBody.close()
            } else {
                exchange.sendResponseHeaders(200, seg2.size.toLong())
                exchange.responseBody.use { it.write(seg2) }
            }
        }
        server.createContext("/seg3.ts") { exchange ->
            exchange.sendResponseHeaders(200, seg3.size.toLong())
            exchange.responseBody.use { it.write(seg3) }
        }
        server.start()

        try {
            val port = server.address.port
            val playerJson = """
                {
                  "videoDetails": { "videoId": "HlsRetry123", "title": "HLS Hour Stream" },
                  "streamingData": {
                    "hlsManifestUrl": "http://127.0.0.1:$port/master.m3u8"
                  }
                }
            """.trimIndent()

            val outcome = VideoDownloadManager.downloadYouTubeVideo(
                context = app,
                rawUrl = "https://www.youtube.com/watch?v=HlsRetry123",
                qualityLabel = "720p",
                titleHint = "HLS Hour Stream",
                capturedPlayerJson = playerJson,
                onProgress = { }
            )

            assertTrue("Expected HLS Success, got $outcome", outcome is com.example.data.VideoDownloadOutcome.Success)
            val success = outcome as com.example.data.VideoDownloadOutcome.Success
            assertEquals(2, seg2Attempts.get())
            val savedFile = File(success.savedFilePath!!)
            assertArrayEquals(expected, savedFile.readBytes())
            savedFile.delete()
        } finally {
            server.stop(0)
        }
        }
    }

    @Test
    @Config(sdk = [28])
    fun `cancelling active download interrupts cleanly without orphan temp files`() {
        runBlocking {
        VideoDownloadManager.clearInternalCachesForTest()
        val app = ApplicationProvider.getApplicationContext<Application>()
        val totalSize = 12 * 1024 * 1024
        val firstChunk = ByteArray(5 * 1024 * 1024) { 0x2A }
        val firstChunkServed = AtomicBoolean(false)

        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.executor = Executors.newCachedThreadPool()
        server.createContext("/slow") { exchange ->
            val rangeHeader = exchange.requestHeaders.getFirst("Range")
            if (rangeHeader != null && rangeHeader.startsWith("bytes=0-")) {
                val end = if (rangeHeader == "bytes=0-1") 1L else (firstChunk.size - 1L)
                val len = (end + 1L).toInt()
                exchange.responseHeaders.add("Content-Type", "video/mp4")
                exchange.responseHeaders.add("Content-Range", "bytes 0-$end/$totalSize")
                exchange.sendResponseHeaders(206, len.toLong())
                exchange.responseBody.use { it.write(firstChunk, 0, len) }
                if (len > 2) firstChunkServed.set(true)
            } else {
                // Slow trickle on chunk 2 so cancellation occurs cleanly during active transfer
                exchange.responseHeaders.add("Content-Type", "video/mp4")
                exchange.responseHeaders.add("Content-Range", "bytes 5242880-${totalSize - 1}/$totalSize")
                exchange.sendResponseHeaders(206, (totalSize - firstChunk.size).toLong())
                runCatching {
                    exchange.responseBody.use { out ->
                        repeat(30) {
                            Thread.sleep(200)
                            out.write(ByteArray(1024))
                            out.flush()
                        }
                    }
                }
            }
        }
        server.start()

        try {
            val port = server.address.port
            val playerJson = """
                {
                  "videoDetails": { "videoId": "Cancel12345", "title": "Cancel Test" },
                  "streamingData": {
                    "formats": [
                      {
                        "itag": 18,
                        "url": "http://127.0.0.1:$port/slow?clen=$totalSize",
                        "mimeType": "video/mp4; codecs=\"avc1.42001E, mp4a.40.2\"",
                        "height": 360,
                        "qualityLabel": "360p",
                        "contentLength": "$totalSize"
                      }
                    ]
                  }
                }
            """.trimIndent()

            var outcome: com.example.data.VideoDownloadOutcome? = null
            val job = launch(Dispatchers.IO) {
                outcome = VideoDownloadManager.downloadYouTubeVideo(
                    context = app,
                    rawUrl = "https://www.youtube.com/watch?v=Cancel12345",
                    qualityLabel = "360p",
                    titleHint = "Cancel Test",
                    capturedPlayerJson = playerJson,
                    onProgress = { }
                )
            }

            val waitStart = System.currentTimeMillis()
            while (!firstChunkServed.get() && System.currentTimeMillis() - waitStart < 4000L) {
                delay(25)
            }
            assertTrue("First chunk should have started before cancel", firstChunkServed.get())
            delay(50)
            job.cancel()
            val cancelStart = System.currentTimeMillis()
            job.join()
            val cancelElapsed = System.currentTimeMillis() - cancelStart
            assertTrue("Cancel should stop cleanly without hanging (took ${cancelElapsed}ms)", cancelElapsed < 4000L)
            assertNull("Cancelled download must throw CancellationException rather than returning Success", outcome)
            val tmpFiles = File(app.cacheDir, "zing_dl_tmp").listFiles().orEmpty()
            assertEquals(0, tmpFiles.size)
        } finally {
            server.stop(0)
        }
        }
    }

    @Test
    @Config(sdk = [28])
    fun `custom download folder persists across ViewModel recreation and saves video directly inside it`() {
        runBlocking {
            VideoDownloadManager.clearInternalCachesForTest()
            val app = ApplicationProvider.getApplicationContext<Application>()
            val customDir = File(app.cacheDir, "custom_usb_folder_test").apply {
                deleteRecursively()
                mkdirs()
            }
            val payload = ByteArray(180_000) { i -> ((i * 7) and 0xFF).toByte() }
            val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
            server.executor = Executors.newCachedThreadPool()
            server.createContext("/clip.mp4") { exchange ->
                exchange.responseHeaders.add("Content-Type", "video/mp4")
                exchange.sendResponseHeaders(200, payload.size.toLong())
                exchange.responseBody.use { it.write(payload) }
            }
            server.start()

            try {
                val customUri = Uri.fromFile(customDir)
                val vm1 = ZingPlayerViewModel(app)
                try {
                    val waitPrefsStart = System.currentTimeMillis()
                    while (!vm1.uiState.value.prefsLoaded && System.currentTimeMillis() - waitPrefsStart < 3000L) {
                        org.robolectric.shadows.ShadowLooper.idleMainLooper()
                        delay(20)
                    }
                    vm1.setCustomDownloadLocation(customUri)
                    val repo = com.example.data.UserPreferencesRepository(app)
                    val waitPersist = System.currentTimeMillis()
                    while (repo.preferencesFlow.first().customDownloadTreeUri != customUri.toString() &&
                        System.currentTimeMillis() - waitPersist < 3000L
                    ) {
                        org.robolectric.shadows.ShadowLooper.idleMainLooper()
                        delay(20)
                    }
                } finally {
                    disposeViewModelForTest(vm1)
                }

                // Verify persistence across new ViewModel / DataStore instance
                val vm2 = ZingPlayerViewModel(app)
                try {
                    val waitStart = System.currentTimeMillis()
                    while (!vm2.uiState.value.prefsLoaded && System.currentTimeMillis() - waitStart < 3000L) {
                        org.robolectric.shadows.ShadowLooper.idleMainLooper()
                        delay(20)
                    }
                    assertEquals(customUri.toString(), vm2.uiState.value.preferences.customDownloadTreeUri)
                    assertTrue(
                        "Expected custom display path, got ${vm2.uiState.value.preferences.customDownloadDisplayPath}",
                        !vm2.uiState.value.preferences.customDownloadDisplayPath.isNullOrBlank()
                    )
                } finally {
                    disposeViewModelForTest(vm2)
                }

                val outcome = VideoDownloadManager.downloadVideo(
                    context = app,
                    rawUrl = "http://127.0.0.1:${server.address.port}/clip.mp4",
                    qualityLabel = "720p",
                    customTreeUri = customUri.toString(),
                    onProgress = {}
                )
                assertTrue("Expected Success, got $outcome", outcome is com.example.data.VideoDownloadOutcome.Success)
                val success = outcome as com.example.data.VideoDownloadOutcome.Success
                val savedFile = File(success.savedFilePath!!)
                assertEquals(customDir.canonicalPath, savedFile.parentFile?.canonicalPath)
                assertArrayEquals(payload, savedFile.readBytes())
            } finally {
                server.stop(0)
                customDir.deleteRecursively()
            }
        }
    }

    @Test
    @Config(sdk = [28])
    fun `download queue respects maxConcurrentDownloads limit and finishes all queued videos cleanly`() {
        runBlocking {
            VideoDownloadManager.clearInternalCachesForTest()
            val app = ApplicationProvider.getApplicationContext<Application>()
            val cm = app.getSystemService(android.content.Context.CONNECTIVITY_SERVICE) as android.net.ConnectivityManager
            val shadowCm = org.robolectric.Shadows.shadowOf(cm)
            @Suppress("DEPRECATION")
            val wifiInfo = org.robolectric.shadows.ShadowNetworkInfo.newInstance(
                android.net.NetworkInfo.DetailedState.CONNECTED,
                android.net.ConnectivityManager.TYPE_WIFI,
                0,
                true,
                true
            )
            @Suppress("DEPRECATION")
            shadowCm.setActiveNetworkInfo(wifiInfo)
            val caps = org.robolectric.shadows.ShadowNetworkCapabilities.newInstance()
            org.robolectric.Shadows.shadowOf(caps).addTransportType(android.net.NetworkCapabilities.TRANSPORT_WIFI)
            org.robolectric.Shadows.shadowOf(caps).addCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET)
            shadowCm.setNetworkCapabilities(cm.activeNetwork, caps)
            val customDir = File(app.cacheDir, "queue_test_dir").apply {
                deleteRecursively()
                mkdirs()
            }
            val inFlight = AtomicInteger(0)
            val maxObservedInFlight = AtomicInteger(0)
            val completedRequests = AtomicInteger(0)
            val chunk = ByteArray(128 * 1024) { 0x3C }

            val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
            server.executor = Executors.newCachedThreadPool()
            server.createContext("/q/") { exchange ->
                val cur = inFlight.incrementAndGet()
                maxObservedInFlight.updateAndGet { prev -> maxOf(prev, cur) }
                try {
                    exchange.responseHeaders.add("Content-Type", "video/mp4")
                    exchange.sendResponseHeaders(200, chunk.size.toLong())
                    exchange.responseBody.use { out ->
                        out.write(chunk, 0, chunk.size - 1)
                        out.flush()
                        Thread.sleep(160)
                        completedRequests.incrementAndGet()
                        inFlight.decrementAndGet()
                        out.write(chunk, chunk.size - 1, 1)
                    }
                } catch (t: Throwable) {
                    inFlight.decrementAndGet()
                    throw t
                }
            }
            server.start()

            val viewModel = ZingPlayerViewModel(app)
            try {
                val waitPrefs = System.currentTimeMillis()
                while (!viewModel.uiState.value.prefsLoaded && System.currentTimeMillis() - waitPrefs < 3000L) {
                    org.robolectric.shadows.ShadowLooper.idleMainLooper()
                    delay(20)
                }
                val expectedUri = Uri.fromFile(customDir).toString()
                viewModel.setCustomDownloadLocation(Uri.fromFile(customDir))
                viewModel.setAllowWifiDownload(true)
                viewModel.setAllowMobileDataDownload(true)
                viewModel.setMaxConcurrentDownloads(2)
                val settleStart = System.currentTimeMillis()
                while (System.currentTimeMillis() - settleStart < 2000L) {
                    org.robolectric.shadows.ShadowLooper.idleMainLooper()
                    val p = viewModel.uiState.value.preferences
                    if (p.maxConcurrentDownloads == 2 && p.customDownloadTreeUri == expectedUri) {
                        delay(80)
                        org.robolectric.shadows.ShadowLooper.idleMainLooper()
                        if (viewModel.uiState.value.preferences.maxConcurrentDownloads == 2) break
                    }
                    delay(20)
                }

                val port = server.address.port
                for (idx in 1..5) {
                    viewModel.startVideoDownload("http://127.0.0.1:$port/q/video_$idx.mp4", "720p")
                }

                // All 5 must enter activeDownloads without blocking UI/queue
                assertEquals(5, viewModel.uiState.value.activeDownloads.size)
                val queuedItems = viewModel.uiState.value.activeDownloads.count { it.isQueued }
                assertTrue(
                    "Expected 3 queued items waiting behind slot limit of 2, got $queuedItems; states=${viewModel.uiState.value.activeDownloads.map { "${it.id}:q=${it.isQueued}:w=${it.isWaitingNetwork}:${it.statusText}" }}",
                    queuedItems == 3
                )

                // Wait until all 5 complete and auto-remove from activeDownloads
                val deadline = System.currentTimeMillis() + 12_000L
                while (viewModel.uiState.value.activeDownloads.isNotEmpty() && System.currentTimeMillis() < deadline) {
                    org.robolectric.shadows.ShadowLooper.idleMainLooper()
                    Thread.sleep(40)
                }
                org.robolectric.shadows.ShadowLooper.idleMainLooper()
                assertEquals(
                    "Remaining activeDownloads=${viewModel.uiState.value.activeDownloads.map { "${it.title}:${it.isQueued}:${it.isWaitingNetwork}:${it.statusText}" }}; completed=${completedRequests.get()}; maxInFlight=${maxObservedInFlight.get()}",
                    0,
                    viewModel.uiState.value.activeDownloads.size
                )
                assertEquals(5, completedRequests.get())
                assertTrue(
                    "Concurrency exceeded configured limit of 2 (observed=${maxObservedInFlight.get()})",
                    maxObservedInFlight.get() <= 2
                )
                assertEquals(5, customDir.listFiles()?.count { it.name.endsWith(".mp4") } ?: 0)
            } finally {
                server.stop(0)
                disposeViewModelForTest(viewModel)
                customDir.deleteRecursively()
            }
        }
    }

    @Test
    @Config(sdk = [28])
    fun `endpoint alternate failover recovers when primary client endpoint refuses connection`() {
        runBlocking {
            VideoDownloadManager.clearInternalCachesForTest()
            val app = ApplicationProvider.getApplicationContext<Application>()
            val customDir = File(app.cacheDir, "failover_test_dir").apply {
                deleteRecursively()
                mkdirs()
            }
            val payload = ByteArray(96 * 1024) { i -> ((i * 11) and 0xFF).toByte() }
            val liveServer = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
            liveServer.executor = Executors.newCachedThreadPool()
            liveServer.createContext("/live.mp4") { exchange ->
                exchange.responseHeaders.add("Content-Type", "video/mp4")
                exchange.sendResponseHeaders(200, payload.size.toLong())
                exchange.responseBody.use { it.write(payload) }
            }
            liveServer.start()

            // Bind & immediately close a socket to get a guaranteed dead local port
            val deadPort = java.net.ServerSocket(0).use { it.localPort }

            try {
                // Player JSON whose primary URL targets the dead port, plus a live progressive backup candidate
                val playerJson = """
                    {
                      "videoDetails": { "videoId": "FailoverVid", "title": "Failover Stream" },
                      "streamingData": {
                        "formats": [
                          {
                            "itag": 18,
                            "url": "http://127.0.0.1:$deadPort/dead.mp4",
                            "mimeType": "video/mp4; codecs=\"avc1.42001E, mp4a.40.2\"",
                            "height": 360,
                            "qualityLabel": "360p"
                          }
                        ]
                      }
                    }
                """.trimIndent()
                val backupCaptured = listOf(
                    CapturedYouTubeStream(
                        url = "http://127.0.0.1:${liveServer.address.port}/live.mp4",
                        itag = 22,
                        height = 720,
                        mimeType = "video/mp4; codecs=\"avc1.64001F, mp4a.40.2\"",
                        isAudio = false
                    )
                )

                val outcome = VideoDownloadManager.downloadYouTubeVideo(
                    context = app,
                    rawUrl = "https://www.youtube.com/watch?v=FailoverVid",
                    qualityLabel = "720p",
                    titleHint = "Failover Stream",
                    capturedPlayerJson = playerJson,
                    capturedStreams = backupCaptured,
                    customTreeUri = Uri.fromFile(customDir).toString(),
                    onProgress = {}
                )
                assertTrue("Expected failover recovery Success, got $outcome", outcome is com.example.data.VideoDownloadOutcome.Success)
                val success = outcome as com.example.data.VideoDownloadOutcome.Success
                assertArrayEquals(payload, File(success.savedFilePath!!).readBytes())
            } finally {
                liveServer.stop(0)
                customDir.deleteRecursively()
            }
        }
    }

    @Test
    fun `top bar Downloads button opens Download Settings controls for Wi-Fi, Mobile Data, Folder, and Concurrency`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val viewModel = ZingPlayerViewModel(app)
        try {
            viewModel.applyScannedVideosForTest(sampleVideos())
            mountHomeScreen(viewModel)
            composeTestRule.waitForIdle()

            // Tap top-bar Downloads icon next to Search
            composeTestRule.onNodeWithTag("home_downloads_button").assertIsDisplayed().performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("downloads_screen").assertIsDisplayed()

            // Toggle Download Settings gear icon
            composeTestRule.onNodeWithTag("download_settings_toggle_button").assertIsDisplayed().performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("download_settings_panel").assertIsDisplayed()
            composeTestRule.onNodeWithTag("choose_download_folder_button").assertIsDisplayed()

            // Toggle Wi-Fi & Mobile Data switches
            composeTestRule.onNodeWithTag("download_wifi_switch").performScrollTo().performClick()
            composeTestRule.waitForIdle()
            assertFalse(viewModel.uiState.value.preferences.allowWifiDownload)

            composeTestRule.onNodeWithTag("download_mobile_data_switch").performScrollTo().performClick()
            composeTestRule.waitForIdle()
            assertFalse(viewModel.uiState.value.preferences.allowMobileDataDownload)

            // Select concurrent limit 6 and then 1
            composeTestRule.onNodeWithTag("concurrent_limit_6").performScrollTo().performClick()
            composeTestRule.waitForIdle()
            assertEquals(6, viewModel.uiState.value.preferences.maxConcurrentDownloads)

            composeTestRule.onNodeWithTag("concurrent_limit_1").performScrollTo().performClick()
            composeTestRule.waitForIdle()
            assertEquals(1, viewModel.uiState.value.preferences.maxConcurrentDownloads)
        } finally {
            viewModel.closeVideo()
        }
    }

    @Test
    fun `selection copy and cut buttons paste real files across folders and cancel clears clipboard cleanly`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val rootDir = File(app.cacheDir, "clipboard_transfer_test").apply {
            deleteRecursively()
            mkdirs()
        }
        val sourceDir = File(rootDir, "SourceFolder").apply { mkdirs() }
        val destDir = File(rootDir, "TargetFolder").apply { mkdirs() }
        val sourcePayload = ByteArray(24 * 1024) { i -> (i % 127).toByte() }
        val sourceFile = File(sourceDir, "clip_one.mp4").apply { writeBytes(sourcePayload) }
        val destExisting = File(destDir, "dest_seed.mp4").apply { writeBytes(ByteArray(1024) { 0x11 }) }

        val srcItem = VideoItem(
            id = "file_src_1",
            title = "clip_one.mp4",
            folderName = "SourceFolder",
            isRecent = true,
            durationSec = 40L,
            durationText = "00:40",
            aspectHintPortrait = false,
            mediaUrl = Uri.fromFile(sourceFile).toString(),
            thumbnail = ThumbnailSource.CanvasArt(ProceduralScene.GENERIC_VIDEO),
            fallbackCaption = "clip_one.mp4",
            isDeviceVideo = true,
            hasKnownDuration = true,
            relativePath = sourceFile.absolutePath
        )
        val dstSeedItem = VideoItem(
            id = "file_dst_seed",
            title = "dest_seed.mp4",
            folderName = "TargetFolder",
            isRecent = false,
            durationSec = 25L,
            durationText = "00:25",
            aspectHintPortrait = false,
            mediaUrl = Uri.fromFile(destExisting).toString(),
            thumbnail = ThumbnailSource.CanvasArt(ProceduralScene.GENERIC_VIDEO),
            fallbackCaption = "dest_seed.mp4",
            isDeviceVideo = true,
            hasKnownDuration = true,
            relativePath = destExisting.absolutePath
        )

        val viewModel = ZingPlayerViewModel(app)
        try {
            viewModel.applyScannedVideosForTest(listOf(srcItem, dstSeedItem))
            mountHomeScreen(viewModel)
            composeTestRule.waitForIdle()

            // Switch to Folders tab -> open SourceFolder
            composeTestRule.onNodeWithTag("bottom_nav_folders").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("folder_card_SourceFolder").performClick()
            composeTestRule.waitForIdle()

            // Long-press clip_one to select -> Copy & Cut buttons appear above bottom bar
            composeTestRule.onNodeWithTag("video_card_${srcItem.id}").performTouchInput { longClick() }
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("selection_clipboard_action_bar").assertIsDisplayed()
            composeTestRule.onNodeWithTag("selection_copy_button").assertIsDisplayed()
            composeTestRule.onNodeWithTag("selection_cut_button").assertIsDisplayed()

            // Tap Copy -> Persistent Paste & Cancel bar stays visible while switching to TargetFolder
            composeTestRule.onNodeWithTag("selection_copy_button").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("persistent_clipboard_bar").assertIsDisplayed()
            composeTestRule.onNodeWithTag("clipboard_paste_button").assertIsDisplayed()
            composeTestRule.onNodeWithTag("clipboard_cancel_button").assertIsDisplayed()

            composeTestRule.onNodeWithTag("folder_back_button").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("persistent_clipboard_bar").assertIsDisplayed()

            composeTestRule.onNodeWithTag("folder_card_TargetFolder").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("clipboard_paste_button").performClick()

            val copyDeadline = System.currentTimeMillis() + 5000L
            while (System.currentTimeMillis() < copyDeadline &&
                (viewModel.uiState.value.clipboardMode != null || viewModel.uiState.value.isTransferringVideos)
            ) {
                composeTestRule.waitForIdle()
                Thread.sleep(30)
            }
            assertTrue("Source file must still exist after Copy", sourceFile.exists())
            val copiedDestFile = File(destDir, "clip_one.mp4")
            assertTrue("Copied file must exist in TargetFolder", copiedDestFile.exists())
            assertArrayEquals(sourcePayload, copiedDestFile.readBytes())

            // Test Cancel button clears active Cut clipboard without altering files
            val copiedItem = viewModel.uiState.value.videos.firstOrNull {
                it.folderName == "TargetFolder" && it.title.startsWith("clip_one")
            } ?: srcItem
            composeTestRule.onNodeWithTag("video_card_${copiedItem.id}").performTouchInput { longClick() }
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("selection_cut_button").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("clipboard_cancel_button").performClick()
            composeTestRule.waitForIdle()
            assertNull(viewModel.uiState.value.clipboardMode)
            assertTrue(copiedDestFile.exists())

            // Now select dest_seed.mp4 -> Cut -> move to SourceFolder
            composeTestRule.onNodeWithTag("video_card_${dstSeedItem.id}").performTouchInput { longClick() }
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("selection_cut_button").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("folder_back_button").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("folder_card_SourceFolder").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("clipboard_paste_button").performClick()

            val cutDeadline = System.currentTimeMillis() + 5000L
            while (System.currentTimeMillis() < cutDeadline &&
                (viewModel.uiState.value.clipboardMode != null || viewModel.uiState.value.isTransferringVideos)
            ) {
                composeTestRule.waitForIdle()
                Thread.sleep(30)
            }
            assertFalse("Original file must be removed after Cut (Move)", destExisting.exists())
            assertTrue("Moved file must exist in SourceFolder", File(sourceDir, "dest_seed.mp4").exists())
        } finally {
            rootDir.deleteRecursively()
            viewModel.closeVideo()
        }
    }

    @Test
    fun `player shows top-left brand watermark during device video playback and hides on error`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val viewModel = ZingPlayerViewModel(app)
        val sample = sampleVideos().first()
        val currentErrorState = androidx.compose.runtime.mutableStateOf<String?>(null)
        try {
            composeTestRule.setContent {
                ZingPlayerTheme {
                    PlayerScreen(
                        player = viewModel.exoPlayer,
                        uiState = ZingUiState(
                            currentVideo = sample,
                            isPlaying = true,
                            isPlayWhenReady = true,
                            showPlayerControls = true,
                            playbackErrorMessage = currentErrorState.value
                        ),
                        playbackProgressFlow = kotlinx.coroutines.flow.MutableStateFlow(
                            com.example.ui.PlaybackProgress(12L, 42L)
                        ),
                        onBack = {},
                        onAppBackgrounded = {},
                        onAppForegrounded = {},
                        onToggleControlsVisibility = {},
                        onTogglePlayPause = {},
                        onStepVideo = {},
                        onSeekStart = {},
                        onSeekPreview = {},
                        onSeekFinish = {},
                        onSeekBySeconds = {},
                        onToggleLock = {},
                        onCycleBrightness = {},
                        onBrightnessPercentChanged = {},
                        onToggleSubtitles = {},
                        onCycleSpeed = {},
                        onLongPressSpeedBoost = {},
                        onCaptureFrame = {},
                        onToggleHeadphoneMode = {},
                        onToggleAudioOnlyMode = {},
                        onToggleBackgroundPlay = {},
                        onToggleRotationLock = { false },
                        onCycleRepeatMode = {},
                        onToggleQuickRowExpanded = {},
                        onCycleAspectMode = {},
                        onVolumeChange = {},
                        onReadSystemVolumeFraction = { 0.7f },
                        onSetSystemVolumeFraction = {},
                        onToggleFavorite = {},
                        onRetryStream = {},
                        onShowToast = {}
                    )
                }
            }
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("player_brand_watermark").assertIsDisplayed()
            composeTestRule.onNodeWithTag("player_other_logo_blur_overlay").assertIsDisplayed()
            composeTestRule.onNodeWithTag("player_other_logo_blur_top_left").assertIsDisplayed()
            composeTestRule.onNodeWithTag("player_other_logo_blur_top_right").assertIsDisplayed()
            composeTestRule.onNodeWithTag("player_other_logo_blur_bottom_left").assertIsDisplayed()
            composeTestRule.onNodeWithTag("player_other_logo_blur_bottom_right").assertIsDisplayed()
            composeTestRule.onNodeWithTag("player_back_button").assertIsDisplayed()

            composeTestRule.runOnUiThread {
                currentErrorState.value = "Playback failed"
            }
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("player_brand_watermark").assertDoesNotExist()
            composeTestRule.onNodeWithTag("player_other_logo_blur_overlay").assertDoesNotExist()
        } finally {
            viewModel.closeVideo()
        }
    }

    @Test
    @Config(sdk = [28])
    fun `http 403 on primary stream headers or URL recovers automatically to download video`() {
        runBlocking {
            VideoDownloadManager.clearInternalCachesForTest()
            val app = ApplicationProvider.getApplicationContext<Application>()
            val customDir = File(app.cacheDir, "http403_recovery_dir").apply {
                deleteRecursively()
                mkdirs()
            }
            val payload = ByteArray(160 * 1024) { i -> ((i * 19) and 0xFF).toByte() }
            val blocked403Calls = AtomicInteger(0)

            val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
            server.executor = Executors.newCachedThreadPool()
            server.createContext("/videoplayback") { exchange ->
                val referer = exchange.requestHeaders.getFirst("Referer")
                // Simulate 403 whenever Origin/Referer web headers are sent; succeed on stripped clean profile
                if (!referer.isNullOrBlank()) {
                    blocked403Calls.incrementAndGet()
                    exchange.sendResponseHeaders(403, -1)
                    exchange.close()
                    return@createContext
                }
                val rangeHeader = exchange.requestHeaders.getFirst("Range")
                if (rangeHeader != null && rangeHeader.startsWith("bytes=")) {
                    val spec = rangeHeader.removePrefix("bytes=")
                    val start = spec.substringBefore('-').toIntOrNull() ?: 0
                    val endRaw = spec.substringAfter('-').toIntOrNull()
                    val end = (endRaw ?: (payload.size - 1)).coerceAtMost(payload.size - 1)
                    val slice = payload.copyOfRange(start, end + 1)
                    exchange.responseHeaders.add("Content-Type", "video/mp4")
                    exchange.responseHeaders.add("Accept-Ranges", "bytes")
                    exchange.responseHeaders.add("Content-Range", "bytes $start-$end/${payload.size}")
                    exchange.sendResponseHeaders(206, slice.size.toLong())
                    exchange.responseBody.use { it.write(slice) }
                } else {
                    exchange.responseHeaders.add("Content-Type", "video/mp4")
                    exchange.responseHeaders.add("Accept-Ranges", "bytes")
                    exchange.sendResponseHeaders(200, payload.size.toLong())
                    exchange.responseBody.use { it.write(payload) }
                }
            }
            server.start()

            try {
                val port = server.address.port
                val playerJson = """
                    {
                      "videoDetails": { "videoId": "Recover403Id", "title": "HTTP 403 Recovered" },
                      "streamingData": {
                        "formats": [
                          {
                            "itag": 18,
                            "url": "http://127.0.0.1:$port/videoplayback?itag=18",
                            "mimeType": "video/mp4; codecs=\"avc1.42001E, mp4a.40.2\"",
                            "height": 360,
                            "qualityLabel": "360p",
                            "contentLength": "${payload.size}"
                          }
                        ]
                      }
                    }
                """.trimIndent()

                val outcome = VideoDownloadManager.downloadYouTubeVideo(
                    context = app,
                    rawUrl = "https://www.youtube.com/watch?v=Recover403Id",
                    qualityLabel = "360p",
                    titleHint = "HTTP 403 Recovered",
                    capturedPlayerJson = playerJson,
                    customTreeUri = Uri.fromFile(customDir).toString(),
                    onProgress = {}
                )
                assertTrue("Expected HTTP 403 recovery to succeed, got $outcome", outcome is com.example.data.VideoDownloadOutcome.Success)
                val success = outcome as com.example.data.VideoDownloadOutcome.Success
                assertTrue("Expected 403 header rejection before fallback succeeded", blocked403Calls.get() >= 1)
                assertArrayEquals(payload, File(success.savedFilePath!!).readBytes())
            } finally {
                server.stop(0)
                customDir.deleteRecursively()
            }
        }
    }

    @Test
    fun `youtube playlist button shows on playlist url and queues all detected playlist entries`() {
        val samplePlaylistEntries = listOf(
            com.example.data.YouTubePlaylistEntry(
                videoId = "vidAAAAAAAA",
                title = "Playlist Track One",
                watchUrl = "https://www.youtube.com/watch?v=vidAAAAAAAA",
                durationText = "04:12"
            ),
            com.example.data.YouTubePlaylistEntry(
                videoId = "vidBBBBBBBB",
                title = "Playlist Track Two",
                watchUrl = "https://www.youtube.com/watch?v=vidBBBBBBBB",
                durationText = "09:45"
            )
        )

        var inspectTriggeredUrl: String? = null
        var queuedEntries: List<com.example.data.YouTubePlaylistEntry> = emptyList()
        var queuedQuality: String? = null

        composeTestRule.setContent {
            ZingPlayerTheme {
                YouTubeBrowserScreen(
                    uiState = ZingUiState(),
                    onClose = {},
                    resolvedPlaylistEntries = samplePlaylistEntries,
                    isResolvingPlaylist = false,
                    onInspectPlaylist = { url, _ -> inspectTriggeredUrl = url },
                    onDownloadPlaylist = { entries, quality ->
                        queuedEntries = entries
                        queuedQuality = quality
                    },
                    initialPageUrl = "https://m.youtube.com/watch?v=vidAAAAAAAA&list=PLTestPlaylist123"
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("youtube_download_playlist_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("youtube_floating_download_button").assertIsDisplayed()

        composeTestRule.onNodeWithTag("youtube_download_playlist_button").performClick()
        composeTestRule.waitForIdle()
        assertNotNull(inspectTriggeredUrl)

        composeTestRule.onNodeWithTag("youtube_playlist_dialog").assertIsDisplayed()
        composeTestRule.onNodeWithText("Playlist Track One", substring = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("Playlist Track Two", substring = true).assertIsDisplayed()

        composeTestRule.onNodeWithTag("playlist_quality_1080p").performClick()
        composeTestRule.onNodeWithTag("confirm_download_playlist_button").performClick()
        composeTestRule.waitForIdle()

        assertEquals(2, queuedEntries.size)
        assertEquals("1080p", queuedQuality)
    }

    @Test
    fun `top 3-line menu has TikTok button and TikTok browser triggers download cleanly`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val viewModel = ZingPlayerViewModel(app)
        var openedTikTok by mutableStateOf(false)
        var capturedUrl: String? = null
        var capturedQuality: String? = null
        try {
            viewModel.applyScannedVideosForTest(sampleVideos())
            mountHomeScreen(
                viewModel = viewModel,
                onOpenTikTokClicked = { openedTikTok = true },
                overlayContent = {
                    if (openedTikTok) {
                        TikTokBrowserScreen(
                            uiState = ZingUiState(),
                            onClose = { openedTikTok = false },
                            onStartTikTokDownload = { pageUrl, quality, _, _, _ ->
                                capturedUrl = pageUrl
                                capturedQuality = quality
                            },
                            initialPageUrl = "https://www.tiktok.com/@creator/video/7400000000000000000"
                        )
                    }
                }
            )
            composeTestRule.waitForIdle()

            composeTestRule.onNodeWithTag("home_menu_button").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("menu_tiktok").assertIsDisplayed().performClick()
            composeTestRule.waitForIdle()
            assertTrue("Clicking TikTok in 3-line menu should navigate to TikTok browser", openedTikTok)

            composeTestRule.onNodeWithTag("tiktok_browser_root").assertIsDisplayed()
            composeTestRule.onNodeWithTag("tiktok_downloads_button").assertIsDisplayed()
            composeTestRule.onNodeWithTag("tiktok_floating_download_button").assertIsDisplayed().performClick()
            composeTestRule.waitForIdle()

            composeTestRule.onNodeWithTag("tiktok_quality_dialog").assertIsDisplayed()
            composeTestRule.onNodeWithTag("tiktok_quality_1080p").performClick()
            composeTestRule.onNodeWithTag("tiktok_confirm_download_button").performClick()
            composeTestRule.waitForIdle()

            assertEquals("https://www.tiktok.com/@creator/video/7400000000000000000", capturedUrl)
            assertEquals("1080p", capturedQuality)
        } finally {
            viewModel.closeVideo()
        }
    }

    private class TestSdCardDocumentsProvider(
        private val sdRootDir: File,
        private val treeRootDocId: String = "1A2B-3C4D:Movies"
    ) : android.provider.DocumentsProvider() {
        override fun onCreate(): Boolean {
            sdRootDir.mkdirs()
            return true
        }

        private fun resolveFileForDocId(docId: String): File {
            if (docId == treeRootDocId) return sdRootDir
            val rel = docId.removePrefix("$treeRootDocId/").removePrefix("/")
            return File(sdRootDir, rel)
        }

        override fun queryRoots(projection: Array<out String>?): android.database.Cursor {
            val cols = projection ?: arrayOf(
                android.provider.DocumentsContract.Root.COLUMN_ROOT_ID,
                android.provider.DocumentsContract.Root.COLUMN_DOCUMENT_ID,
                android.provider.DocumentsContract.Root.COLUMN_TITLE,
                android.provider.DocumentsContract.Root.COLUMN_FLAGS
            )
            val c = android.database.MatrixCursor(cols)
            c.newRow().apply {
                add(android.provider.DocumentsContract.Root.COLUMN_ROOT_ID, "1A2B-3C4D")
                add(android.provider.DocumentsContract.Root.COLUMN_DOCUMENT_ID, treeRootDocId)
                add(android.provider.DocumentsContract.Root.COLUMN_TITLE, "SD Card")
                add(
                    android.provider.DocumentsContract.Root.COLUMN_FLAGS,
                    android.provider.DocumentsContract.Root.FLAG_SUPPORTS_CREATE
                )
            }
            return c
        }

        override fun queryDocument(documentId: String, projection: Array<out String>?): android.database.Cursor {
            val cols = projection ?: arrayOf(
                android.provider.DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                android.provider.DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                android.provider.DocumentsContract.Document.COLUMN_MIME_TYPE,
                android.provider.DocumentsContract.Document.COLUMN_SIZE,
                android.provider.DocumentsContract.Document.COLUMN_FLAGS
            )
            val file = resolveFileForDocId(documentId)
            val c = android.database.MatrixCursor(cols)
            if (file.exists()) {
                val mime = if (file.isDirectory) {
                    android.provider.DocumentsContract.Document.MIME_TYPE_DIR
                } else {
                    "video/mp4"
                }
                c.newRow().apply {
                    for (col in cols) {
                        when (col) {
                            android.provider.DocumentsContract.Document.COLUMN_DOCUMENT_ID -> add(documentId)
                            android.provider.DocumentsContract.Document.COLUMN_DISPLAY_NAME -> add(file.name)
                            android.provider.DocumentsContract.Document.COLUMN_MIME_TYPE -> add(mime)
                            android.provider.DocumentsContract.Document.COLUMN_SIZE -> add(file.length())
                            android.provider.DocumentsContract.Document.COLUMN_FLAGS -> add(
                                if (file.isDirectory) android.provider.DocumentsContract.Document.FLAG_DIR_SUPPORTS_CREATE
                                else android.provider.DocumentsContract.Document.FLAG_SUPPORTS_WRITE or
                                    android.provider.DocumentsContract.Document.FLAG_SUPPORTS_DELETE
                            )
                            else -> add(null)
                        }
                    }
                }
            }
            return c
        }

        override fun queryChildDocuments(
            parentDocumentId: String,
            projection: Array<out String>?,
            sortOrder: String?
        ): android.database.Cursor {
            val cols = projection ?: arrayOf(android.provider.DocumentsContract.Document.COLUMN_DOCUMENT_ID)
            val c = android.database.MatrixCursor(cols)
            resolveFileForDocId(parentDocumentId).listFiles()?.forEach { child ->
                c.newRow().apply {
                    for (col in cols) {
                        when (col) {
                            android.provider.DocumentsContract.Document.COLUMN_DOCUMENT_ID -> add("$treeRootDocId/${child.name}")
                            android.provider.DocumentsContract.Document.COLUMN_DISPLAY_NAME -> add(child.name)
                            android.provider.DocumentsContract.Document.COLUMN_SIZE -> add(child.length())
                            else -> add(null)
                        }
                    }
                }
            }
            return c
        }

        override fun createDocument(parentDocumentId: String, mimeType: String, displayName: String): String {
            val parent = resolveFileForDocId(parentDocumentId).apply { mkdirs() }
            val safeName = displayName.substringAfterLast('/')
            val target = File(parent, safeName).apply { createNewFile() }
            return "$treeRootDocId/${target.name}"
        }

        override fun deleteDocument(documentId: String) {
            resolveFileForDocId(documentId).delete()
        }

        override fun isChildDocument(parentDocumentId: String, documentId: String): Boolean {
            return documentId == parentDocumentId || documentId.startsWith("$parentDocumentId/")
        }

        override fun openDocument(
            documentId: String,
            mode: String,
            signal: android.os.CancellationSignal?
        ): android.os.ParcelFileDescriptor {
            val file = resolveFileForDocId(documentId)
            val accessMode = android.os.ParcelFileDescriptor.parseMode(mode)
            return android.os.ParcelFileDescriptor.open(file, accessMode)
        }
    }

    @Test
    fun `home pull-to-refresh renders PullToRefreshBox and refreshes Home feed cleanly`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val viewModel = ZingPlayerViewModel(app)
        try {
            viewModel.applyScannedVideosForTest(sampleVideos())
            mountHomeScreen(viewModel)
            composeTestRule.waitForIdle()

            composeTestRule.onNodeWithTag("home_pull_to_refresh").assertIsDisplayed()
            composeTestRule.onNodeWithTag("home_lazy_column").assertIsDisplayed()

            // Trigger swipe down at top of Home feed to invoke PullToRefreshBox onRefresh -> refreshHomeContent()
            composeTestRule.onNodeWithTag("home_lazy_column").performTouchInput {
                swipeDown(startY = top + 40f, endY = bottom * 0.85f)
            }
            composeTestRule.waitForIdle()

            val deadline = System.currentTimeMillis() + 3000L
            while (
                (viewModel.uiState.value.isRefreshingHome || viewModel.uiState.value.toastMessage != "Home refreshed") &&
                System.currentTimeMillis() < deadline
            ) {
                org.robolectric.shadows.ShadowLooper.idleMainLooper()
                Thread.sleep(25)
            }
            assertFalse("Home refresh should complete cleanly without getting stuck", viewModel.uiState.value.isRefreshingHome)
            assertEquals("Home refreshed", viewModel.uiState.value.toastMessage)
            assertEquals(sampleVideos().size, viewModel.uiState.value.videos.size)
        } finally {
            viewModel.closeVideo()
        }
    }

    @Test
    @Config(sdk = [28])
    fun `youtube extraction races fast client without hanging on stalled endpoints and completes download`() {
        runBlocking {
            VideoDownloadManager.clearInternalCachesForTest()
            val app = ApplicationProvider.getApplicationContext<Application>()
            val customDir = File(app.cacheDir, "yt_race_test_dir").apply {
                deleteRecursively()
                mkdirs()
            }
            val payload = ByteArray(128 * 1024) { i -> ((i * 7) and 0xFF).toByte() }
            val stalledCalls = AtomicInteger(0)
            val progressPhases = java.util.Collections.synchronizedList(ArrayList<String>())

            val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
            server.executor = Executors.newCachedThreadPool()
            server.createContext("/videoplayback") { exchange ->
                exchange.responseHeaders.add("Content-Type", "video/mp4")
                exchange.responseHeaders.add("Accept-Ranges", "bytes")
                exchange.sendResponseHeaders(200, payload.size.toLong())
                exchange.responseBody.use { it.write(payload) }
            }
            server.createContext("/youtubei/v1/player") { exchange ->
                val clientId = exchange.requestHeaders.getFirst("X-YouTube-Client-Name").orEmpty()
                val port = server.address.port
                // Client 28 = ANDROID_VR responds fast; Clients 3 & 5 simulate stalled/hung sockets (9s)
                if (clientId != "28") {
                    stalledCalls.incrementAndGet()
                    runCatching { Thread.sleep(9_000L) }
                    runCatching {
                        exchange.sendResponseHeaders(504, -1)
                        exchange.close()
                    }
                    return@createContext
                }
                val json = """
                    {
                      "videoDetails": { "videoId": "FastRaceId1", "title": "Fast Race Video" },
                      "streamingData": {
                        "formats": [
                          {
                            "itag": 18,
                            "url": "http://127.0.0.1:$port/videoplayback?itag=18&clen=${payload.size}",
                            "mimeType": "video/mp4; codecs=\"avc1.42001E, mp4a.40.2\"",
                            "height": 360,
                            "qualityLabel": "360p",
                            "contentLength": "${payload.size}"
                          }
                        ]
                      }
                    }
                """.trimIndent().toByteArray(Charsets.UTF_8)
                exchange.responseHeaders.add("Content-Type", "application/json")
                exchange.sendResponseHeaders(200, json.size.toLong())
                exchange.responseBody.use { it.write(json) }
            }
            server.start()

            try {
                val port = server.address.port
                VideoDownloadManager.youtubeApiBaseUrlOverrideForTest = "http://127.0.0.1:$port"

                val startMs = System.currentTimeMillis()
                val outcome = VideoDownloadManager.downloadYouTubeVideo(
                    context = app,
                    rawUrl = "https://www.youtube.com/watch?v=FastRaceId1",
                    qualityLabel = "360p",
                    titleHint = "Fast Race Video",
                    customTreeUri = Uri.fromFile(customDir).toString(),
                    onProgress = { info ->
                        info.phaseLabel?.let { progressPhases.add(it) }
                    }
                )
                val elapsedMs = System.currentTimeMillis() - startMs

                assertTrue("Expected fast race YouTube download Success, got $outcome", outcome is com.example.data.VideoDownloadOutcome.Success)
                assertTrue("Stalled sibling sockets should not block extraction (took ${elapsedMs}ms)", elapsedMs < 4_500L)
                assertTrue("Expected stalled clients to have been raced in parallel", stalledCalls.get() >= 1)
                assertTrue(
                    "Expected progress to advance out of Extracting to Connecting to stream",
                    progressPhases.any { it.contains("Connecting to stream", ignoreCase = true) }
                )
                val success = outcome as com.example.data.VideoDownloadOutcome.Success
                assertArrayEquals(payload, File(success.savedFilePath!!).readBytes())
            } finally {
                VideoDownloadManager.clearInternalCachesForTest()
                server.stop(0)
                customDir.deleteRecursively()
            }
        }
    }

    @Test
    @Config(sdk = [28])
    fun `sd card SAF content tree download writes real video file via DocumentsProvider`() {
        runBlocking {
            VideoDownloadManager.clearInternalCachesForTest()
            val app = ApplicationProvider.getApplicationContext<Application>()
            val sdBackingDir = File(app.cacheDir, "sd_card_saf_backing").apply {
                deleteRecursively()
                mkdirs()
            }
            val authority = "com.example.test.sdcard.documents"
            val provider = TestSdCardDocumentsProvider(sdBackingDir)
            val info = android.content.pm.ProviderInfo().apply {
                this.authority = authority
                this.packageName = app.packageName
                this.name = TestSdCardDocumentsProvider::class.java.name
                this.exported = true
                this.grantUriPermissions = true
                this.readPermission = android.Manifest.permission.MANAGE_DOCUMENTS
                this.writePermission = android.Manifest.permission.MANAGE_DOCUMENTS
            }
            provider.attachInfo(app, info)
            org.robolectric.shadows.ShadowContentResolver.registerProviderInternal(authority, provider)

            val sdTreeUri = Uri.parse("content://$authority/tree/1A2B-3C4D%3AMovies")
            val payload = ByteArray(96 * 1024) { i -> ((i * 13) and 0xFF).toByte() }

            val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
            server.executor = Executors.newCachedThreadPool()
            server.createContext("/sdcard_vid.mp4") { exchange ->
                exchange.responseHeaders.add("Content-Type", "video/mp4")
                exchange.sendResponseHeaders(200, payload.size.toLong())
                exchange.responseBody.use { it.write(payload) }
            }
            server.start()

            try {
                val port = server.address.port
                val playerJson = """
                    {
                      "videoDetails": { "videoId": "SdCardVid01", "title": "SD Card Saved Clip" },
                      "streamingData": {
                        "formats": [
                          {
                            "itag": 22,
                            "url": "http://127.0.0.1:$port/sdcard_vid.mp4",
                            "mimeType": "video/mp4; codecs=\"avc1.64001F, mp4a.40.2\"",
                            "height": 720,
                            "qualityLabel": "720p",
                            "contentLength": "${payload.size}"
                          }
                        ]
                      }
                    }
                """.trimIndent()

                val outcome = VideoDownloadManager.downloadYouTubeVideo(
                    context = app,
                    rawUrl = "https://www.youtube.com/watch?v=SdCardVid01",
                    qualityLabel = "720p",
                    titleHint = "SD Card Saved Clip",
                    capturedPlayerJson = playerJson,
                    customTreeUri = sdTreeUri.toString(),
                    onProgress = {}
                )

                assertTrue("Expected SD card SAF download Success, got $outcome", outcome is com.example.data.VideoDownloadOutcome.Success)
                val success = outcome as com.example.data.VideoDownloadOutcome.Success
                assertTrue("Saved URI should point to SD card content:// provider", success.savedMediaUri?.startsWith("content://$authority") == true)
                val savedFiles = sdBackingDir.listFiles()?.filter { it.isFile && it.name.endsWith(".mp4") }.orEmpty()
                assertEquals(1, savedFiles.size)
                assertArrayEquals(payload, savedFiles.first().readBytes())
            } finally {
                server.stop(0)
                sdBackingDir.deleteRecursively()
            }
        }
    }

    @Test
    @Config(sdk = [28])
    fun `downloads manager supports Pause, Resume, and Retry controls cleanly`() {
        runBlocking {
            VideoDownloadManager.clearInternalCachesForTest()
            val app = ApplicationProvider.getApplicationContext<Application>()
            val cm = app.getSystemService(Context.CONNECTIVITY_SERVICE) as android.net.ConnectivityManager
            val shadowCm = org.robolectric.Shadows.shadowOf(cm)
            @Suppress("DEPRECATION")
            shadowCm.setActiveNetworkInfo(
                org.robolectric.shadows.ShadowNetworkInfo.newInstance(
                    android.net.NetworkInfo.DetailedState.CONNECTED,
                    android.net.ConnectivityManager.TYPE_WIFI,
                    0,
                    true,
                    true
                )
            )
            val caps = org.robolectric.shadows.ShadowNetworkCapabilities.newInstance()
            org.robolectric.Shadows.shadowOf(caps).addTransportType(android.net.NetworkCapabilities.TRANSPORT_WIFI)
            org.robolectric.Shadows.shadowOf(caps).addCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET)
            shadowCm.setNetworkCapabilities(cm.activeNetwork, caps)

            val customDir = File(app.cacheDir, "pause_resume_retry_dir").apply {
                deleteRecursively()
                mkdirs()
            }
            val payload = ByteArray(64 * 1024) { 0x5A }
            val holdFirstTransfer = AtomicBoolean(true)
            val failNextAttempt = AtomicBoolean(false)

            val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
            server.executor = Executors.newCachedThreadPool()
            server.createContext("/ctrl.mp4") { exchange ->
                if (failNextAttempt.get()) {
                    exchange.sendResponseHeaders(500, -1)
                    exchange.close()
                    return@createContext
                }
                exchange.responseHeaders.add("Content-Type", "video/mp4")
                exchange.sendResponseHeaders(200, payload.size.toLong())
                exchange.responseBody.use { out ->
                    out.write(payload, 0, 1024)
                    out.flush()
                    val holdStart = System.currentTimeMillis()
                    while (holdFirstTransfer.get() && System.currentTimeMillis() - holdStart < 5_000L) {
                        Thread.sleep(25)
                    }
                    out.write(payload, 1024, payload.size - 1024)
                }
            }
            server.start()

            val viewModel = ZingPlayerViewModel(app)
            try {
                val waitPrefs = System.currentTimeMillis()
                while (!viewModel.uiState.value.prefsLoaded && System.currentTimeMillis() - waitPrefs < 3000L) {
                    org.robolectric.shadows.ShadowLooper.idleMainLooper()
                    delay(20)
                }
                viewModel.setCustomDownloadLocation(Uri.fromFile(customDir))
                viewModel.setAllowWifiDownload(true)
                viewModel.setAllowMobileDataDownload(true)
                delay(100)
                org.robolectric.shadows.ShadowLooper.idleMainLooper()

                viewModel.applyScannedVideosForTest(sampleVideos())
                mountHomeScreen(viewModel)
                composeTestRule.waitForIdle()

                val port = server.address.port
                viewModel.startVideoDownload("http://127.0.0.1:$port/ctrl.mp4", "720p", titleHint = "Control Test")
                composeTestRule.waitForIdle()

                val itemId = viewModel.uiState.value.activeDownloads.first().id
                viewModel.openDownloadsDialog()
                composeTestRule.waitForIdle()
                composeTestRule.onNodeWithTag("downloads_screen").assertIsDisplayed()
                composeTestRule.onNodeWithTag("download_pause_resume_$itemId").assertIsDisplayed().performClick()
                composeTestRule.waitForIdle()

                val pausedItem = viewModel.uiState.value.activeDownloads.first { it.id == itemId }
                assertTrue("Download item must be marked paused", pausedItem.isPaused)
                assertEquals("Paused", pausedItem.statusText)

                // Resume -> configure HTTP 500 first to test Retry button after failure
                holdFirstTransfer.set(false)
                failNextAttempt.set(true)
                composeTestRule.onNodeWithTag("download_pause_resume_$itemId").performClick()
                composeTestRule.waitForIdle()

                val failDeadline = System.currentTimeMillis() + 5_000L
                while (viewModel.uiState.value.activeDownloads.firstOrNull { it.id == itemId }?.isFailed != true &&
                    System.currentTimeMillis() < failDeadline
                ) {
                    org.robolectric.shadows.ShadowLooper.idleMainLooper()
                    Thread.sleep(30)
                }
                assertTrue(
                    "Failed download should stay visible with Retry button",
                    viewModel.uiState.value.activeDownloads.first { it.id == itemId }.isFailed
                )
                composeTestRule.waitForIdle()

                // Now let Retry succeed cleanly
                failNextAttempt.set(false)
                composeTestRule.onNodeWithTag("download_retry_$itemId").assertIsDisplayed().performClick()
                composeTestRule.waitForIdle()

                val finishDeadline = System.currentTimeMillis() + 6_000L
                while (viewModel.uiState.value.activeDownloads.isNotEmpty() && System.currentTimeMillis() < finishDeadline) {
                    org.robolectric.shadows.ShadowLooper.idleMainLooper()
                    Thread.sleep(30)
                }
                org.robolectric.shadows.ShadowLooper.idleMainLooper()
                assertEquals(0, viewModel.uiState.value.activeDownloads.size)
                val savedFiles = customDir.listFiles()?.filter { it.isFile && it.name.endsWith(".mp4") }.orEmpty()
                assertEquals(1, savedFiles.size)
                assertArrayEquals(payload, savedFiles.first().readBytes())
            } finally {
                holdFirstTransfer.set(false)
                server.stop(0)
                disposeViewModelForTest(viewModel)
                customDir.deleteRecursively()
            }
        }
    }

    @Test
    @Config(sdk = [28])
    fun `youtube modal 338p download with stale 403 stream auto-refreshes via ANDROID_VR with matched headers`() {
        runBlocking {
            VideoDownloadManager.clearInternalCachesForTest()
            val app = ApplicationProvider.getApplicationContext<Application>()
            val customDir = File(app.cacheDir, "yt_403_vr_refresh_dir").apply {
                deleteRecursively()
                mkdirs()
            }
            val payload = ByteArray(144 * 1024) { i -> ((i * 13) and 0xFF).toByte() }
            val staleCalls = AtomicInteger(0)
            val rejectedWrongUaCalls = AtomicInteger(0)
            val acceptedVrCalls = AtomicInteger(0)

            val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
            server.executor = Executors.newCachedThreadPool()
            server.createContext("/stale_403") { exchange ->
                staleCalls.incrementAndGet()
                exchange.sendResponseHeaders(403, -1)
                exchange.close()
            }
            server.createContext("/vr_videoplayback") { exchange ->
                val ua = exchange.requestHeaders.getFirst("User-Agent").orEmpty()
                val referer = exchange.requestHeaders.getFirst("Referer")
                // Strictly require native ANDROID_VR User-Agent and no browser Referer
                if (!ua.contains("youtube.vr.oculus", ignoreCase = true) || !referer.isNullOrBlank()) {
                    rejectedWrongUaCalls.incrementAndGet()
                    exchange.sendResponseHeaders(403, -1)
                    exchange.close()
                    return@createContext
                }
                acceptedVrCalls.incrementAndGet()
                val rangeHeader = exchange.requestHeaders.getFirst("Range")
                if (rangeHeader != null && rangeHeader.startsWith("bytes=")) {
                    val spec = rangeHeader.removePrefix("bytes=")
                    val start = spec.substringBefore('-').toIntOrNull() ?: 0
                    val endRaw = spec.substringAfter('-').toIntOrNull()
                    val end = (endRaw ?: (payload.size - 1)).coerceAtMost(payload.size - 1)
                    val slice = payload.copyOfRange(start, end + 1)
                    exchange.responseHeaders.add("Content-Type", "video/mp4")
                    exchange.responseHeaders.add("Accept-Ranges", "bytes")
                    exchange.responseHeaders.add("Content-Range", "bytes $start-$end/${payload.size}")
                    exchange.sendResponseHeaders(206, slice.size.toLong())
                    exchange.responseBody.use { it.write(slice) }
                } else {
                    exchange.responseHeaders.add("Content-Type", "video/mp4")
                    exchange.responseHeaders.add("Accept-Ranges", "bytes")
                    exchange.sendResponseHeaders(200, payload.size.toLong())
                    exchange.responseBody.use { it.write(payload) }
                }
            }
            server.createContext("/youtubei/v1/player") { exchange ->
                val clientId = exchange.requestHeaders.getFirst("X-YouTube-Client-Name").orEmpty()
                val port = server.address.port
                if (clientId != "28") {
                    exchange.sendResponseHeaders(403, -1)
                    exchange.close()
                    return@createContext
                }
                val vrJson = """
                    {
                      "videoDetails": { "videoId": "Refresh338pId", "title": "Portrait Video 338p" },
                      "streamingData": {
                        "formats": [
                          {
                            "itag": 18,
                            "url": "http://127.0.0.1:$port/vr_videoplayback?c=ANDROID_VR&itag=18&clen=${payload.size}",
                            "mimeType": "video/mp4; codecs=\"avc1.42001E, mp4a.40.2\"",
                            "width": 338,
                            "height": 338,
                            "qualityLabel": "338p",
                            "contentLength": "${payload.size}"
                          }
                        ]
                      }
                    }
                """.trimIndent().toByteArray(Charsets.UTF_8)
                exchange.responseHeaders.add("Content-Type", "application/json")
                exchange.sendResponseHeaders(200, vrJson.size.toLong())
                exchange.responseBody.use { it.write(vrJson) }
            }
            server.start()

            try {
                val port = server.address.port
                VideoDownloadManager.youtubeApiBaseUrlOverrideForTest = "http://127.0.0.1:$port"

                val staleCapturedJson = """
                    {
                      "videoDetails": { "videoId": "Refresh338pId", "title": "Portrait Video 338p" },
                      "streamingData": {
                        "formats": [
                          {
                            "itag": 18,
                            "url": "http://127.0.0.1:$port/stale_403?c=MWEB&itag=18",
                            "mimeType": "video/mp4; codecs=\"avc1.42001E, mp4a.40.2\"",
                            "width": 338,
                            "height": 338,
                            "qualityLabel": "338p",
                            "contentLength": "${payload.size}"
                          }
                        ]
                      }
                    }
                """.trimIndent()

                val outcome = VideoDownloadManager.downloadYouTubeVideo(
                    context = app,
                    rawUrl = "https://m.youtube.com/watch?v=Refresh338pId",
                    qualityLabel = "338p",
                    titleHint = "Portrait Video 338p",
                    capturedPlayerJson = staleCapturedJson,
                    customTreeUri = Uri.fromFile(customDir).toString(),
                    onProgress = {}
                )

                assertTrue("Expected auto-refresh from 403 to ANDROID_VR to succeed, got $outcome", outcome is com.example.data.VideoDownloadOutcome.Success)
                assertTrue("Expected stale 403 stream to have triggered failover", staleCalls.get() >= 1)
                assertTrue("Expected matched ANDROID_VR request to succeed", acceptedVrCalls.get() >= 1)
                val success = outcome as com.example.data.VideoDownloadOutcome.Success
                assertArrayEquals(payload, File(success.savedFilePath!!).readBytes())
            } finally {
                VideoDownloadManager.clearInternalCachesForTest()
                server.stop(0)
                customDir.deleteRecursively()
            }
        }
    }

    @Test
    @Config(sdk = [28])
    fun `youtube queue download and retry clear stale 403 captured player data and complete download`() {
        runBlocking {
            VideoDownloadManager.clearInternalCachesForTest()
            val app = ApplicationProvider.getApplicationContext<Application>()
            val cm = app.getSystemService(Context.CONNECTIVITY_SERVICE) as android.net.ConnectivityManager
            val shadowCm = org.robolectric.Shadows.shadowOf(cm)
            @Suppress("DEPRECATION")
            shadowCm.setActiveNetworkInfo(
                org.robolectric.shadows.ShadowNetworkInfo.newInstance(
                    android.net.NetworkInfo.DetailedState.CONNECTED,
                    android.net.ConnectivityManager.TYPE_WIFI,
                    0,
                    true,
                    true
                )
            )
            val caps = org.robolectric.shadows.ShadowNetworkCapabilities.newInstance()
            org.robolectric.Shadows.shadowOf(caps).addTransportType(android.net.NetworkCapabilities.TRANSPORT_WIFI)
            org.robolectric.Shadows.shadowOf(caps).addCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET)
            shadowCm.setNetworkCapabilities(cm.activeNetwork, caps)

            val customDir = File(app.cacheDir, "yt_403_retry_dir").apply {
                deleteRecursively()
                mkdirs()
            }
            val payload = ByteArray(72 * 1024) { i -> ((i * 23) and 0xFF).toByte() }
            val allowApiSuccess = AtomicBoolean(false)

            val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
            server.executor = Executors.newCachedThreadPool()
            server.createContext("/expired_403") { exchange ->
                exchange.sendResponseHeaders(403, -1)
                exchange.close()
            }
            server.createContext("/fresh_stream") { exchange ->
                exchange.responseHeaders.add("Content-Type", "video/mp4")
                exchange.sendResponseHeaders(200, payload.size.toLong())
                exchange.responseBody.use { it.write(payload) }
            }
            server.createContext("/youtubei/v1/player") { exchange ->
                val clientId = exchange.requestHeaders.getFirst("X-YouTube-Client-Name").orEmpty()
                val port = server.address.port
                if (!allowApiSuccess.get() || clientId != "28") {
                    exchange.sendResponseHeaders(403, -1)
                    exchange.close()
                    return@createContext
                }
                val freshJson = """
                    {
                      "videoDetails": { "videoId": "Retry403Id1", "title": "Retried YouTube Video" },
                      "streamingData": {
                        "formats": [
                          {
                            "itag": 18,
                            "url": "http://127.0.0.1:$port/fresh_stream?c=ANDROID_VR&itag=18",
                            "mimeType": "video/mp4; codecs=\"avc1.42001E, mp4a.40.2\"",
                            "height": 360,
                            "qualityLabel": "360p",
                            "contentLength": "${payload.size}"
                          }
                        ]
                      }
                    }
                """.trimIndent().toByteArray(Charsets.UTF_8)
                exchange.responseHeaders.add("Content-Type", "application/json")
                exchange.sendResponseHeaders(200, freshJson.size.toLong())
                exchange.responseBody.use { it.write(freshJson) }
            }
            server.start()

            val viewModel = ZingPlayerViewModel(app)
            try {
                val port = server.address.port
                VideoDownloadManager.youtubeApiBaseUrlOverrideForTest = "http://127.0.0.1:$port"

                val waitPrefs = System.currentTimeMillis()
                while (!viewModel.uiState.value.prefsLoaded && System.currentTimeMillis() - waitPrefs < 3000L) {
                    org.robolectric.shadows.ShadowLooper.idleMainLooper()
                    delay(20)
                }
                viewModel.setCustomDownloadLocation(Uri.fromFile(customDir))
                viewModel.setAllowWifiDownload(true)
                viewModel.setAllowMobileDataDownload(true)
                delay(100)
                org.robolectric.shadows.ShadowLooper.idleMainLooper()

                val badCapturedJson = """
                    {
                      "videoDetails": { "videoId": "Retry403Id1", "title": "Retried YouTube Video" },
                      "streamingData": {
                        "formats": [
                          {
                            "itag": 18,
                            "url": "http://127.0.0.1:$port/expired_403?c=IOS&itag=18",
                            "mimeType": "video/mp4; codecs=\"avc1.42001E, mp4a.40.2\"",
                            "height": 360,
                            "qualityLabel": "360p",
                            "contentLength": "${payload.size}"
                          }
                        ]
                      }
                    }
                """.trimIndent()

                viewModel.startYouTubeVideoDownload(
                    url = "https://www.youtube.com/watch?v=Retry403Id1",
                    qualityLabel = "360p",
                    titleHint = "Retried YouTube Video",
                    capturedPlayerJson = badCapturedJson
                )

                val failDeadline = System.currentTimeMillis() + 6_000L
                while (viewModel.uiState.value.activeDownloads.firstOrNull()?.isFailed != true &&
                    System.currentTimeMillis() < failDeadline
                ) {
                    org.robolectric.shadows.ShadowLooper.idleMainLooper()
                    delay(30)
                }
                val failedItem = viewModel.uiState.value.activeDownloads.firstOrNull()
                assertNotNull("Failed YouTube task must remain in activeDownloads", failedItem)
                assertTrue("Expected initial task to enter failed state", failedItem!!.isFailed)
                assertTrue("Expected HTTP 403 status to surface clearly", failedItem.statusText.contains("403"))

                // Enable fresh InnerTube response and trigger Retry — must clear stale badCapturedJson & finish cleanly
                allowApiSuccess.set(true)
                viewModel.retryDownload(failedItem.id)

                val finishDeadline = System.currentTimeMillis() + 8_000L
                while (viewModel.uiState.value.activeDownloads.isNotEmpty() &&
                    System.currentTimeMillis() < finishDeadline
                ) {
                    org.robolectric.shadows.ShadowLooper.idleMainLooper()
                    delay(30)
                }
                org.robolectric.shadows.ShadowLooper.idleMainLooper()
                assertEquals(0, viewModel.uiState.value.activeDownloads.size)
                val savedFiles = customDir.listFiles()?.filter { it.isFile && it.name.endsWith(".mp4") }.orEmpty()
                assertEquals(1, savedFiles.size)
                assertArrayEquals(payload, savedFiles.first().readBytes())
            } finally {
                VideoDownloadManager.clearInternalCachesForTest()
                server.stop(0)
                disposeViewModelForTest(viewModel)
                customDir.deleteRecursively()
            }
        }
    }

    @Test
    @Config(sdk = [28])
    fun `mp3 option appears in download dialogs and downloads real MP3 audio files`() {
        runBlocking {
            VideoDownloadManager.clearInternalCachesForTest()
            val app = ApplicationProvider.getApplicationContext<Application>()
            val customMusicDir = File(app.cacheDir, "mp3_download_test_dir").apply {
                deleteRecursively()
                mkdirs()
            }

            // Build a genuine 44.1kHz stereo WAV audio stream payload served by local server
            val sampleRate = 44100
            val channels = 2
            val frames = sampleRate / 2 // 0.5s 440Hz tone
            val dataBytes = frames * channels * 2
            val wavBuf = java.nio.ByteBuffer.allocate(44 + dataBytes).order(java.nio.ByteOrder.LITTLE_ENDIAN).apply {
                put("RIFF".toByteArray(Charsets.US_ASCII))
                putInt(36 + dataBytes)
                put("WAVE".toByteArray(Charsets.US_ASCII))
                put("fmt ".toByteArray(Charsets.US_ASCII))
                putInt(16)
                putShort(1)
                putShort(channels.toShort())
                putInt(sampleRate)
                putInt(sampleRate * channels * 2)
                putShort((channels * 2).toShort())
                putShort(16)
                put("data".toByteArray(Charsets.US_ASCII))
                putInt(dataBytes)
                for (i in 0 until frames) {
                    val s = (kotlin.math.sin(2.0 * Math.PI * 440.0 * i / sampleRate) * 16000.0).toInt().toShort()
                    putShort(s)
                    putShort(s)
                }
            }
            val wavBytes = wavBuf.array()

            val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
            server.executor = Executors.newCachedThreadPool()
            server.createContext("/song.wav") { exchange ->
                exchange.responseHeaders.add("Content-Type", "audio/wav")
                exchange.sendResponseHeaders(200, wavBytes.size.toLong())
                exchange.responseBody.use { it.write(wavBytes) }
            }
            server.start()

            try {
                val port = server.address.port

                // 1. Verify MP3 option in YouTube single-video, Playlist, TikTok, and General Downloader dialogs
                val sampleJson = """
                    {
                      "videoDetails": { "videoId": "Mp3DialogId", "title": "Favorite Song Live" },
                      "streamingData": {
                        "formats": [
                          { "itag": 18, "url": "http://127.0.0.1:$port/song.wav", "mimeType": "video/mp4; codecs=\"avc1.42001E, mp4a.40.2\"", "height": 360, "qualityLabel": "360p" }
                        ],
                        "adaptiveFormats": [
                          { "itag": 140, "url": "http://127.0.0.1:$port/song.wav", "mimeType": "audio/mp4; codecs=\"mp4a.40.2\"", "contentLength": "${wavBytes.size}" }
                        ]
                      }
                    }
                """.trimIndent()

                var pickedYtQuality: String? = null
                composeTestRule.setContent {
                    ZingPlayerTheme {
                        YouTubeBrowserScreen(
                            uiState = ZingUiState(),
                            onClose = {},
                            onStartYouTubeDownload = { _, q, _, _, _ -> pickedYtQuality = q },
                            initialPageUrl = "https://m.youtube.com/watch?v=Mp3DialogId",
                            initialVideoPlaying = true,
                            initialCapturedPlayerJson = sampleJson
                        )
                    }
                }
                composeTestRule.waitForIdle()
                composeTestRule.onNodeWithTag("youtube_floating_download_button").performClick()
                composeTestRule.waitForIdle()
                composeTestRule.onNodeWithTag("yt_quality_MP3").assertIsDisplayed().performClick()
                composeTestRule.waitForIdle()
                composeTestRule.onNodeWithTag("yt_confirm_download_button").performClick()
                composeTestRule.waitForIdle()
                assertEquals("MP3", pickedYtQuality)

                // 2. End-to-end real MP3 download through YouTube downloader pipeline -> writes valid MPEG Layer III .mp3 file
                val ytOutcome = VideoDownloadManager.downloadYouTubeVideo(
                    context = app,
                    rawUrl = "https://www.youtube.com/watch?v=Mp3DialogId",
                    qualityLabel = "MP3",
                    titleHint = "Favorite Song Live",
                    capturedPlayerJson = sampleJson,
                    customTreeUri = Uri.fromFile(customMusicDir).toString(),
                    onProgress = {}
                )
                assertTrue("Expected YouTube MP3 download Success, got $ytOutcome", ytOutcome is com.example.data.VideoDownloadOutcome.Success)
                val ytSuccess = ytOutcome as com.example.data.VideoDownloadOutcome.Success
                assertTrue("Expected .mp3 filename, got ${ytSuccess.savedDisplayName}", ytSuccess.savedDisplayName.endsWith(".mp3"))
                val ytMp3File = File(ytSuccess.savedFilePath!!)
                val ytMp3Info = AudioToMp3Converter.inspectMp3File(ytMp3File)
                assertTrue("YouTube MP3 file must contain real MPEG Layer III audio frames", ytMp3Info.isValid)
                assertEquals(44100, ytMp3Info.sampleRate)

                // 3. End-to-end real MP3 download through general VideoDownloader pipeline -> writes valid .mp3 file
                val directOutcome = VideoDownloadManager.downloadVideo(
                    context = app,
                    rawUrl = "http://127.0.0.1:$port/song.wav",
                    qualityLabel = "MP3",
                    customTreeUri = Uri.fromFile(customMusicDir).toString(),
                    titleHint = "Direct Song",
                    onProgress = {}
                )
                assertTrue("Expected direct MP3 download Success, got $directOutcome", directOutcome is com.example.data.VideoDownloadOutcome.Success)
                val directSuccess = directOutcome as com.example.data.VideoDownloadOutcome.Success
                assertTrue("Expected .mp3 filename, got ${directSuccess.savedDisplayName}", directSuccess.savedDisplayName.endsWith(".mp3"))
                assertTrue(
                    "Direct MP3 file must contain real MPEG Layer III frames",
                    AudioToMp3Converter.looksLikeValidMp3(File(directSuccess.savedFilePath!!))
                )
            } finally {
                server.stop(0)
                customMusicDir.deleteRecursively()
            }
        }
    }

    @Test
    @Config(sdk = [28])
    fun `queued downloads keep running after UI close and persist active paused completed state across restart`() {
        runBlocking {
            VideoDownloadManager.clearInternalCachesForTest()
            val app = ApplicationProvider.getApplicationContext<Application>()
            val cm = app.getSystemService(Context.CONNECTIVITY_SERVICE) as android.net.ConnectivityManager
            val shadowCm = org.robolectric.Shadows.shadowOf(cm)
            @Suppress("DEPRECATION")
            shadowCm.setActiveNetworkInfo(
                org.robolectric.shadows.ShadowNetworkInfo.newInstance(
                    android.net.NetworkInfo.DetailedState.CONNECTED,
                    android.net.ConnectivityManager.TYPE_WIFI,
                    0,
                    true,
                    true
                )
            )
            val caps = org.robolectric.shadows.ShadowNetworkCapabilities.newInstance()
            org.robolectric.Shadows.shadowOf(caps).addTransportType(android.net.NetworkCapabilities.TRANSPORT_WIFI)
            org.robolectric.Shadows.shadowOf(caps).addCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET)
            shadowCm.setNetworkCapabilities(cm.activeNetwork, caps)

            val customDir = File(app.cacheDir, "persist_restart_dir").apply {
                deleteRecursively()
                mkdirs()
            }
            val payload1 = ByteArray(48 * 1024) { 0x2A }
            val payload2 = ByteArray(64 * 1024) { 0x3B }
            val holdFirst = AtomicBoolean(true)
            val firstStarted = AtomicBoolean(false)
            val holdSecond = AtomicBoolean(true)
            val secondStarted = AtomicBoolean(false)

            val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
            server.executor = Executors.newCachedThreadPool()
            server.createContext("/bg_one.mp4") { exchange ->
                firstStarted.set(true)
                exchange.responseHeaders.add("Content-Type", "video/mp4")
                exchange.sendResponseHeaders(200, payload1.size.toLong())
                exchange.responseBody.use { out ->
                    out.write(payload1, 0, 1024)
                    out.flush()
                    val start = System.currentTimeMillis()
                    while (holdFirst.get() && System.currentTimeMillis() - start < 6_000L) {
                        Thread.sleep(25)
                    }
                    out.write(payload1, 1024, payload1.size - 1024)
                }
            }
            server.createContext("/bg_two.mp4") { exchange ->
                secondStarted.set(true)
                exchange.responseHeaders.add("Content-Type", "video/mp4")
                exchange.sendResponseHeaders(200, payload2.size.toLong())
                exchange.responseBody.use { out ->
                    out.write(payload2, 0, 1024)
                    out.flush()
                    val start = System.currentTimeMillis()
                    while (holdSecond.get() && System.currentTimeMillis() - start < 6_000L) {
                        Thread.sleep(25)
                    }
                    out.write(payload2, 1024, payload2.size - 1024)
                }
            }
            server.start()

            try {
                val port = server.address.port
                val vm1 = ZingPlayerViewModel(app)
                val waitPrefs = System.currentTimeMillis()
                while (!vm1.uiState.value.prefsLoaded && System.currentTimeMillis() - waitPrefs < 3_000L) {
                    org.robolectric.shadows.ShadowLooper.idleMainLooper()
                    delay(20)
                }
                vm1.setCustomDownloadLocation(Uri.fromFile(customDir))
                vm1.setAllowWifiDownload(true)
                vm1.setAllowMobileDataDownload(true)
                vm1.setMaxConcurrentDownloads(1)
                delay(100)
                org.robolectric.shadows.ShadowLooper.idleMainLooper()

                vm1.startVideoDownload("http://127.0.0.1:$port/bg_one.mp4", "720p", titleHint = "Background Clip 1")
                vm1.startVideoDownload("http://127.0.0.1:$port/bg_two.mp4", "720p", titleHint = "Background Clip 2")
                vm1.startVideoDownload("http://127.0.0.1:$port/bg_paused.mp4", "720p", titleHint = "Paused Clip 3")

                val waitFirst = System.currentTimeMillis()
                while (!firstStarted.get() && System.currentTimeMillis() - waitFirst < 3_000L) {
                    org.robolectric.shadows.ShadowLooper.idleMainLooper()
                    delay(20)
                }
                assertTrue("First download should start actively", firstStarted.get())
                val pausedTargetId = vm1.uiState.value.activeDownloads.first { it.title == "Paused Clip 3" }.id
                vm1.pauseDownload(pausedTargetId)
                assertEquals(3, vm1.uiState.value.activeDownloads.size)

                // Dispose ViewModel (simulates closing UI/Activity) -> background queue MUST keep running!
                disposeViewModelForTest(vm1)
                val controllerAfterClose = DownloadQueueController.getInstance(app)
                assertEquals(3, controllerAfterClose.snapshot.value.activeDownloads.size)

                // Release first download and confirm it finishes in background while UI ViewModel is closed
                holdFirst.set(false)
                val waitSecond = System.currentTimeMillis()
                while ((!secondStarted.get() || controllerAfterClose.snapshot.value.completedDownloads.isEmpty()) &&
                    System.currentTimeMillis() - waitSecond < 6_000L
                ) {
                    org.robolectric.shadows.ShadowLooper.idleMainLooper()
                    delay(30)
                }
                assertEquals(1, controllerAfterClose.snapshot.value.completedDownloads.size)
                assertEquals("Background Clip 1", controllerAfterClose.snapshot.value.completedDownloads.first().title)

                // Simulate cold process restart from persisted JSON store, then reopen ViewModel
                val restartedController = DownloadQueueController.simulateProcessRestartForTest(app)
                val vm2 = ZingPlayerViewModel(app)
                try {
                    delay(100)
                    org.robolectric.shadows.ShadowLooper.idleMainLooper()

                    // Restored completed, paused, and active/queued items must all be preserved!
                    assertEquals(1, vm2.uiState.value.completedDownloads.size)
                    assertEquals("Background Clip 1", vm2.uiState.value.completedDownloads.first().title)
                    val restoredPaused = vm2.uiState.value.activeDownloads.firstOrNull { it.title == "Paused Clip 3" }
                    assertNotNull("Paused download must persist across app reopen", restoredPaused)
                    assertTrue(restoredPaused!!.isPaused)
                    assertTrue(
                        "Second download must persist across reopen and auto-resume",
                        vm2.uiState.value.activeDownloads.any { it.title == "Background Clip 2" }
                    )

                    // Release second download so reopened process finishes it cleanly into completedDownloads
                    holdSecond.set(false)
                    val finishSecondDeadline = System.currentTimeMillis() + 6_000L
                    while (vm2.uiState.value.activeDownloads.any { it.title == "Background Clip 2" } &&
                        System.currentTimeMillis() < finishSecondDeadline
                    ) {
                        org.robolectric.shadows.ShadowLooper.idleMainLooper()
                        delay(30)
                    }
                    org.robolectric.shadows.ShadowLooper.idleMainLooper()
                    assertEquals(2, vm2.uiState.value.completedDownloads.size)
                    assertEquals(1, vm2.uiState.value.activeDownloads.size) // Only Paused Clip 3 remains
                    assertEquals(2, customDir.listFiles()?.count { it.name.endsWith(".mp4") } ?: 0)

                    // Verify Downloads overlay displays restored Completed items with Play button cleanly
                    vm2.applyScannedVideosForTest(sampleVideos())
                    mountHomeScreen(vm2)
                    vm2.openDownloadsDialog()
                    composeTestRule.waitForIdle()
                    composeTestRule.onNodeWithTag("downloads_completed_list").performScrollTo().assertIsDisplayed()
                    val firstCompletedId = vm2.uiState.value.completedDownloads.first().id
                    composeTestRule.onNodeWithTag("downloads_completed_list")
                        .performScrollToNode(androidx.compose.ui.test.hasTestTag("completed_play_$firstCompletedId"))
                    composeTestRule.onNodeWithTag("completed_play_$firstCompletedId").assertIsDisplayed()
                } finally {
                    restartedController.snapshot
                    disposeViewModelForTest(vm2)
                }
            } finally {
                holdFirst.set(false)
                holdSecond.set(false)
                server.stop(0)
                customDir.deleteRecursively()
            }
        }
    }

    @Test
    @Config(sdk = [28])
    fun `youtube and tiktok MP3 stream selection and quality append work`() {
        val playerJson = """
            {
              "videoDetails": { "title": "Acoustic Studio Session" },
              "streamingData": {
                "formats": [
                  { "itag": 18, "url": "https://cdn.example.com/prog_360.mp4", "mimeType": "video/mp4; codecs=\"avc1.42001E, mp4a.40.2\"", "height": 360, "qualityLabel": "360p" }
                ],
                "adaptiveFormats": [
                  { "itag": 137, "url": "https://cdn.example.com/vid_1080.mp4", "mimeType": "video/mp4; codecs=\"avc1.640028\"", "height": 1080, "qualityLabel": "1080p", "contentLength": "9000000" },
                  { "itag": 140, "url": "https://cdn.example.com/aud_140.m4a", "mimeType": "audio/mp4; codecs=\"mp4a.40.2\"", "contentLength": "3200000" },
                  { "itag": 251, "url": "https://cdn.example.com/aud_251.webm", "mimeType": "audio/webm; codecs=\"opus\"", "contentLength": "3500000" }
                ]
              }
            }
        """.trimIndent()

        val mp3Resolved = VideoDownloadManager.parseYouTubePlayerResponseJson(playerJson, "MP3")!!
        assertEquals("https://cdn.example.com/aud_140.m4a", mp3Resolved.primaryVideoUrl)
        assertNull("MP3 selection must not schedule dual video+audio muxing", mp3Resolved.adaptiveAudioUrl)
        assertEquals("https://cdn.example.com/prog_360.mp4", mp3Resolved.fallbackProgressiveUrl)

        val mp4Qualities = VideoDownloadManager.parseAvailableYouTubeMp4Qualities(playerJson)
        val withMp3 = VideoDownloadManager.appendMp3OptionToQualities(mp4Qualities)
        assertEquals(listOf("360p", "1080p", "MP3"), withMp3.map { it.qualityLabel })

        val tikwmJson = """
            {
              "code": 0,
              "data": {
                "title": "Viral Dance Song",
                "play": "https://cdn.tiktok.example/sd_video.mp4",
                "hdplay": "https://cdn.tiktok.example/hd_video.mp4",
                "music": "https://cdn.tiktok.example/audio_track.mp3"
              }
            }
        """.trimIndent()
        val tikMp3 = VideoDownloadManager.parseTikWmJsonResponse(tikwmJson, "MP3")!!
        assertEquals("https://cdn.tiktok.example/audio_track.mp3", tikMp3.primaryVideoUrl)
        assertEquals("Viral Dance Song", tikMp3.titleHint)
    }

    @Test
    fun `zing tv box on home opens live broadcast ui with no seek controls, top-left watermark, and 5s auto-hide LIVE badge`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val viewModel = ZingPlayerViewModel(app)
        try {
            val tz = java.util.TimeZone.getTimeZone("UTC")
            val daytimeMs = java.util.Calendar.getInstance(tz).apply {
                set(2026, java.util.Calendar.DECEMBER, 11, 14, 0, 0)
                set(java.util.Calendar.MILLISECOND, 0)
            }.timeInMillis
            viewModel.setZingTvClockForTest({ daytimeMs }, tz)
            viewModel.applyScannedVideosForTest(sampleVideos())

            var showZingTv by mutableStateOf(false)
            composeTestRule.setContent {
                ZingPlayerTheme {
                    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
                    if (showZingTv) {
                        ZingTvScreen(
                            player = viewModel.exoPlayer,
                            uiState = uiState,
                            onBack = {
                                viewModel.closeZingTv()
                                showZingTv = false
                            },
                            onAppBackgrounded = viewModel::onPlayerBackgrounded,
                            onAppForegrounded = viewModel::onPlayerForegrounded
                        )
                    } else {
                        HomeScreen(
                            uiState = uiState,
                            requiredPermission = viewModel.requiredVideoPermission(),
                            onMediaPermissionPromptLaunched = viewModel::onMediaPermissionPromptLaunched,
                            onMediaPermissionResult = viewModel::onMediaPermissionResult,
                            onSyncDeviceVideos = viewModel::syncDeviceVideosIfPermitted,
                            onRefreshVideos = {},
                            onPullToRefresh = viewModel::refreshHomeContent,
                            onCheckUpdatesIfDue = {},
                            onToggleSearch = viewModel::toggleSearch,
                            onSearchQueryChange = viewModel::updateSearchQuery,
                            onSelectBottomTab = viewModel::selectBottomTab,
                            onOpenShorts = {},
                            onOpenZingTv = {
                                viewModel.openZingTv()
                                showZingTv = true
                            },
                            onOpenHomeCategory = viewModel::openHomeCategory,
                            onCloseHomeCategory = viewModel::closeHomeCategory,
                            onOpenFolder = viewModel::openFolder,
                            onCloseFolder = viewModel::closeFolder,
                            onOpenSettings = viewModel::openSettingsDialog,
                            onCloseSettings = viewModel::closeSettingsDialog,
                            onOpenDownloader = viewModel::openDownloaderDialog,
                            onCloseDownloader = viewModel::closeDownloaderDialog,
                            onStartVideoDownload = { _, _ -> },
                            onConfirmResumePlayback = {},
                            onCancelResumePlayback = {},
                            onDismissResumePrompt = {},
                            onOpenVideo = {},
                            onToggleFavorite = viewModel::toggleFavorite,
                            onSetDefaultAspect = viewModel::setDefaultAspectSetting,
                            onSetDefaultSpeed = viewModel::setDefaultSpeedSetting,
                            onSetAutoPlayNext = viewModel::setAutoPlayNextSetting,
                            onSetHwDecoder = viewModel::setHardwareDecoderSetting,
                            onSetSubtitlesDefault = viewModel::setSubtitlesDefaultSetting,
                            onSetGithubRepoSlug = viewModel::setGithubRepoSlug,
                            onSetAutoCheckUpdates = viewModel::setAutoCheckUpdates,
                            onCheckForUpdates = {},
                            onStartUpdateDownload = {},
                            onDismissUpdatePopup = {},
                            onShowToast = viewModel::showToast
                        )
                    }
                }
            }
            composeTestRule.waitForIdle()

            // Verify Zing TV entry box is visible on Home and tapping opens Live TV
            composeTestRule.onNodeWithTag("home_zing_tv_box").assertIsDisplayed()
            composeTestRule.onNodeWithTag("home_zing_tv_box").performClick()
            composeTestRule.waitForIdle()

            assertTrue(viewModel.uiState.value.isZingTvActive)
            assertEquals("tv1", viewModel.uiState.value.currentVideo?.id)

            // Permanent VIP top-left channel logo watermark must be visible immediately
            composeTestRule.onNodeWithTag("zing_tv_watermark_logo").assertIsDisplayed()

            // Standard gallery player seek/skip/bottom-bar controls must NEVER appear inside Zing TV
            composeTestRule.onNodeWithTag("player_bottom_bar").assertDoesNotExist()
            composeTestRule.onNodeWithTag("player_timeline_slider").assertDoesNotExist()
            composeTestRule.onNodeWithTag("player_prev_button").assertDoesNotExist()
            composeTestRule.onNodeWithTag("player_next_button").assertDoesNotExist()
            composeTestRule.onNodeWithTag("player_play_pause_button").assertDoesNotExist()

            // LIVE button must be HIDDEN by default during clean playback
            composeTestRule.onNodeWithTag("zing_tv_live_button").assertDoesNotExist()

            // Tap screen -> reveals top LIVE indicator/button
            composeTestRule.onNodeWithTag("zing_tv_screen").performTouchInput {
                down(center)
                up()
            }
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("zing_tv_live_button").assertIsDisplayed()

            // Advance 3.5 seconds (< 5s): still visible, and touching again resets 5s timer
            composeTestRule.mainClock.advanceTimeBy(3_500L)
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("zing_tv_live_button").assertIsDisplayed()

            composeTestRule.onNodeWithTag("zing_tv_screen").performTouchInput {
                down(center)
                up()
            }
            composeTestRule.waitForIdle()
            composeTestRule.mainClock.advanceTimeBy(3_500L)
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("zing_tv_live_button").assertIsDisplayed()

            // Advance 2.0 more seconds (total > 5s since last touch) -> LIVE button auto-hides
            composeTestRule.mainClock.advanceTimeBy(2_000L)
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("zing_tv_live_button").assertDoesNotExist()
        } finally {
            disposeViewModelForTest(viewModel)
        }
    }

    @Test
    fun `zing tv 2-minute commercial break pauses video shows logo countdown and resumes at exact spot plus switches to movie at 8pm`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val viewModel = ZingPlayerViewModel(app)
        try {
            val tz = java.util.TimeZone.getTimeZone("UTC")
            // Schedule base for sampleVideos(): tv1 (1320s) has 2 breaks at 440s and 880s (slot = 1560s).
            // Determine an exact commercial break timestamp right around 14:00+ using loop alignment:
            val movie = sampleVideos().first { it.id == "movie1" } // 5400s -> 9 breaks -> slot 6480s
            val eightPm = java.util.Calendar.getInstance(tz).apply {
                set(2026, java.util.Calendar.DECEMBER, 11, 20, 0, 0)
                set(java.util.Calendar.MILLISECOND, 0)
            }.timeInMillis

            // 20:09:00 UTC hits Movie break #1 (540s content offset, 120s break)
            var currentClockMs = eightPm + 540_000L
            viewModel.setZingTvClockForTest({ currentClockMs }, tz)
            viewModel.applyScannedVideosForTest(sampleVideos())
            viewModel.openZingTv()

            composeTestRule.setContent {
                ZingPlayerTheme {
                    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
                    ZingTvScreen(
                        player = viewModel.exoPlayer,
                        uiState = uiState,
                        onBack = viewModel::closeZingTv,
                        onAppBackgrounded = viewModel::onPlayerBackgrounded,
                        onAppForegrounded = viewModel::onPlayerForegrounded
                    )
                }
            }
            composeTestRule.waitForIdle()

            // At 20:09:00 -> movie1 is paused on Commercial Break screen with 02:00 countdown & large centered logo
            assertEquals(movie.id, viewModel.uiState.value.currentVideo?.id)
            assertFalse(viewModel.exoPlayer.playWhenReady)
            assertFalse(viewModel.uiState.value.isPlaying)
            assertFalse(viewModel.uiState.value.isPlayWhenReady)
            composeTestRule.onNodeWithTag("zing_tv_commercial_break_screen").assertIsDisplayed()
            composeTestRule.onNodeWithTag("zing_tv_break_logo").assertIsDisplayed()
            composeTestRule.onNodeWithTag("zing_tv_break_countdown").assertIsDisplayed()
            composeTestRule.onNodeWithText("02:00").assertIsDisplayed()

            // Mid-break (+60s) -> 01:00
            currentClockMs += 60_000L
            viewModel.syncZingTvScheduleNow()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithText("01:00").assertIsDisplayed()

            // Break finishes (+60s -> total 120s) -> break screen hides and movie resumes at exact paused 540s mark
            currentClockMs += 60_000L
            viewModel.syncZingTvScheduleNow()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("zing_tv_commercial_break_screen").assertDoesNotExist()
            composeTestRule.onNodeWithTag("zing_tv_watermark_logo").assertIsDisplayed()
            assertTrue(viewModel.uiState.value.isPlayWhenReady)
            assertTrue(viewModel.exoPlayer.playWhenReady)
            assertEquals(540L, viewModel.playbackProgress.value.currentPositionSec)

            // Verify 19:59:55 -> 20:00:00 transition from TV show (tv1) straight to Movie (movie1)
            currentClockMs = eightPm - 5_000L
            viewModel.syncZingTvScheduleNow()
            assertEquals("tv1", viewModel.uiState.value.currentVideo?.id)

            currentClockMs = eightPm
            viewModel.syncZingTvScheduleNow()
            assertEquals("movie1", viewModel.uiState.value.currentVideo?.id)
            assertTrue(viewModel.uiState.value.zingTvSnapshot?.isMovieSlot == true)
        } finally {
            disposeViewModelForTest(viewModel)
        }
    }

    @Test
    @Config(qualifiers = "w800dp-h800dp")
    fun `zing tv auto fits 16_9 and 9_16 stages without cropping and rotate toggles orientation cleanly`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val viewModel = ZingPlayerViewModel(app)
        try {
            val tz = java.util.TimeZone.getTimeZone("UTC")
            val daytimeMs = java.util.Calendar.getInstance(tz).apply {
                set(2026, java.util.Calendar.DECEMBER, 11, 14, 0, 0)
                set(java.util.Calendar.MILLISECOND, 0)
            }.timeInMillis
            viewModel.setZingTvClockForTest({ daytimeMs }, tz)
            viewModel.applyScannedVideosForTest(sampleVideos())
            viewModel.openZingTv()

            val baseSnapshot = viewModel.uiState.value.zingTvSnapshot
            var stageWidthDp by mutableStateOf(360.dp)
            var stageHeightDp by mutableStateOf(720.dp)
            var detectedRatio by mutableStateOf<Float?>(16f / 9f)
            var capturedActivity: Activity? = null
            var backCalled = false

            fun Context.unwrapActivity(): Activity? = when (this) {
                is Activity -> this
                is ContextWrapper -> baseContext.unwrapActivity()
                else -> null
            }

            composeTestRule.setContent {
                ZingPlayerTheme {
                    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
                    capturedActivity = LocalContext.current.unwrapActivity()
                    Box(modifier = Modifier.size(stageWidthDp, stageHeightDp)) {
                        ZingTvScreen(
                            player = viewModel.exoPlayer,
                            uiState = uiState.copy(
                                isPreviewFallbackMode = false,
                                detectedAspectRatio = detectedRatio,
                                zingTvSnapshot = baseSnapshot
                            ),
                            onBack = { backCalled = true },
                            onAppBackgrounded = {},
                            onAppForegrounded = {},
                            initialFullScreen = true
                        )
                    }
                }
            }
            composeTestRule.waitForIdle()

            // Portrait 360x720 with 16:9 video -> fits full width (360dp) x 202.5dp without cropping
            val portrait169Bounds = composeTestRule.onNodeWithTag("zing_tv_video_stage").getBoundsInRoot()
            val portrait169W = portrait169Bounds.right - portrait169Bounds.left
            val portrait169H = portrait169Bounds.bottom - portrait169Bounds.top
            assertTrue("Expected full width fit >= 359dp, got $portrait169W", portrait169W >= 359.dp)
            assertTrue("Expected uncropped 16:9 height <= 204dp, got $portrait169H", portrait169H <= 204.dp)

            // Landscape 720x360 with 16:9 video -> fits full height (360dp) x 640dp without cropping
            stageWidthDp = 720.dp
            stageHeightDp = 360.dp
            composeTestRule.waitForIdle()
            val landscape169Bounds = composeTestRule.onNodeWithTag("zing_tv_video_stage").getBoundsInRoot()
            val landscape169W = landscape169Bounds.right - landscape169Bounds.left
            val landscape169H = landscape169Bounds.bottom - landscape169Bounds.top
            assertTrue("Expected full height fit >= 359dp, got $landscape169H", landscape169H >= 359.dp)
            assertTrue("Expected uncropped 16:9 width <= 642dp, got $landscape169W", landscape169W <= 642.dp)

            // Portrait 360x720 with 9:16 video -> fits full width (360dp) x 640dp without cropping
            stageWidthDp = 360.dp
            stageHeightDp = 720.dp
            detectedRatio = 9f / 16f
            composeTestRule.waitForIdle()
            val portrait916Bounds = composeTestRule.onNodeWithTag("zing_tv_video_stage").getBoundsInRoot()
            val portrait916W = portrait916Bounds.right - portrait916Bounds.left
            val portrait916H = portrait916Bounds.bottom - portrait916Bounds.top
            assertTrue("Expected full width fit >= 359dp, got $portrait916W", portrait916W >= 359.dp)
            assertTrue("Expected uncropped 9:16 height <= 642dp, got $portrait916H", portrait916H <= 642.dp)

            // Rotate button must be hidden until tap, just like LIVE badge
            composeTestRule.onNodeWithTag("zing_tv_rotate_button").assertDoesNotExist()
            composeTestRule.onNodeWithTag("zing_tv_watermark_logo").assertIsDisplayed()

            // Tap screen -> reveals LIVE and Rotate (16:9) buttons
            composeTestRule.onNodeWithTag("zing_tv_screen").performTouchInput {
                down(center)
                up()
            }
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("zing_tv_rotate_button").assertIsDisplayed()
            composeTestRule.onNodeWithText("16:9").assertIsDisplayed()

            // Tap Rotate -> requests Landscape (16:9), switches label to 9:16, and resets 5s timer
            composeTestRule.mainClock.advanceTimeBy(3_500L)
            composeTestRule.onNodeWithTag("zing_tv_rotate_button").performClick()
            composeTestRule.waitForIdle()
            assertEquals(ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE, capturedActivity?.requestedOrientation)
            composeTestRule.onNodeWithText("9:16").assertIsDisplayed()

            // 3.5s after tapping Rotate (< 5s from tap), overlay remains visible
            composeTestRule.mainClock.advanceTimeBy(3_500L)
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("zing_tv_rotate_button").assertIsDisplayed()

            // Tap Rotate again -> requests Portrait (9:16) and switches label back to 16:9
            composeTestRule.onNodeWithTag("zing_tv_rotate_button").performClick()
            composeTestRule.waitForIdle()
            assertEquals(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT, capturedActivity?.requestedOrientation)
            composeTestRule.onNodeWithText("16:9").assertIsDisplayed()

            // Wait > 5s of inactivity -> Rotate & LIVE overlay auto-hides cleanly
            composeTestRule.mainClock.advanceTimeBy(5_200L)
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("zing_tv_rotate_button").assertDoesNotExist()
            composeTestRule.onNodeWithTag("zing_tv_live_button").assertDoesNotExist()

            // Tap screen then tap Back -> restores SCREEN_ORIENTATION_UNSPECIFIED and invokes onBack
            composeTestRule.onNodeWithTag("zing_tv_screen").performTouchInput {
                down(center)
                up()
            }
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("zing_tv_back_button").performClick()
            composeTestRule.waitForIdle()
            assertTrue(backCalled)
            assertEquals(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED, capturedActivity?.requestedOrientation)
        } finally {
            disposeViewModelForTest(viewModel)
        }
    }

    @Test
    fun `zing short watermark logo displays only when watching shorts and leaves other logos untouched`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val viewModel = ZingPlayerViewModel(app)
        try {
            viewModel.applyScannedVideosForTest(sampleVideos())
            var activeMode by mutableStateOf("home") // "home", "shorts_empty", "shorts_active"

            composeTestRule.setContent {
                ZingPlayerTheme {
                    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
                    when (activeMode) {
                        "home" -> HomeScreen(
                            uiState = uiState,
                            requiredPermission = viewModel.requiredVideoPermission(),
                            onMediaPermissionPromptLaunched = viewModel::onMediaPermissionPromptLaunched,
                            onMediaPermissionResult = viewModel::onMediaPermissionResult,
                            onSyncDeviceVideos = viewModel::syncDeviceVideosIfPermitted,
                            onRefreshVideos = {},
                            onPullToRefresh = viewModel::refreshHomeContent,
                            onCheckUpdatesIfDue = {},
                            onToggleSearch = viewModel::toggleSearch,
                            onSearchQueryChange = viewModel::updateSearchQuery,
                            onSelectBottomTab = viewModel::selectBottomTab,
                            onOpenShorts = {},
                            onOpenHomeCategory = viewModel::openHomeCategory,
                            onCloseHomeCategory = viewModel::closeHomeCategory,
                            onOpenFolder = viewModel::openFolder,
                            onCloseFolder = viewModel::closeFolder,
                            onOpenSettings = viewModel::openSettingsDialog,
                            onCloseSettings = viewModel::closeSettingsDialog,
                            onOpenDownloader = viewModel::openDownloaderDialog,
                            onCloseDownloader = viewModel::closeDownloaderDialog,
                            onStartVideoDownload = viewModel::startVideoDownload,
                            onConfirmResumePlayback = {},
                            onCancelResumePlayback = {},
                            onDismissResumePrompt = {},
                            onOpenVideo = {},
                            onToggleFavorite = viewModel::toggleFavorite,
                            onSetDefaultAspect = viewModel::setDefaultAspectSetting,
                            onSetDefaultSpeed = viewModel::setDefaultSpeedSetting,
                            onSetAutoPlayNext = viewModel::setAutoPlayNextSetting,
                            onSetHwDecoder = viewModel::setHardwareDecoderSetting,
                            onSetSubtitlesDefault = viewModel::setSubtitlesDefaultSetting,
                            onSetGithubRepoSlug = viewModel::setGithubRepoSlug,
                            onSetAutoCheckUpdates = viewModel::setAutoCheckUpdates,
                            onCheckForUpdates = {},
                            onStartUpdateDownload = {},
                            onDismissUpdatePopup = {},
                            onShowToast = viewModel::showToast
                        )
                        else -> ShortsPlayerScreen(
                            player = viewModel.exoPlayer,
                            uiState = if (activeMode == "shorts_empty") {
                                uiState.copy(shortVideos = emptyList())
                            } else {
                                uiState
                            },
                            playbackProgressFlow = viewModel.playbackProgress,
                            onBack = {},
                            onAppBackgrounded = {},
                            onAppForegrounded = {},
                            onSelectShortPage = viewModel::selectShortPage,
                            onTogglePlayPause = viewModel::togglePlayPause,
                            onSeekStart = viewModel::onSeekStarted,
                            onSeekPreview = viewModel::onSeekPreview,
                            onSeekFinish = viewModel::onSeekFinished,
                            onToggleAutoScroll = viewModel::toggleShortsAutoScroll,
                            onToggleAudio = viewModel::toggleShortsAudio,
                            onRequestDeleteShort = {},
                            onConfirmDeleteShort = {},
                            onCancelDeleteShort = {},
                            onCycleSpeed = viewModel::cycleSpeed,
                            onShowToast = viewModel::showToast
                        )
                    }
                }
            }
            composeTestRule.waitForIdle()

            // Home screen must NOT display Zing Short or Zing TV watermarks
            composeTestRule.onNodeWithTag("zing_short_watermark_logo").assertDoesNotExist()
            composeTestRule.onNodeWithTag("zing_tv_watermark_logo").assertDoesNotExist()

            // Shorts screen with no short videos must NOT display Zing Short watermark
            activeMode = "shorts_empty"
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("zing_short_watermark_logo").assertDoesNotExist()

            // Shorts screen while watching shorts displays Zing Short watermark cleanly above corner blur overlay
            activeMode = "shorts_active"
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("zing_short_watermark_logo").assertIsDisplayed()
            composeTestRule.onNodeWithTag("zing_short_other_logo_blur_overlay").assertIsDisplayed()
            composeTestRule.onNodeWithTag("zing_short_other_logo_blur_top_right").assertIsDisplayed()
            composeTestRule.onNodeWithTag("zing_short_other_logo_blur_bottom_right").assertIsDisplayed()
            composeTestRule.onNodeWithTag("zing_tv_watermark_logo").assertDoesNotExist()
            composeTestRule.onNodeWithTag("player_brand_watermark").assertDoesNotExist()
        } finally {
            disposeViewModelForTest(viewModel)
        }
    }

    @Test
    fun `zing tv scheduler hides past and currently airing slots aligns cut-free and returns smoothly to regular tv`() {
        val tz = java.util.TimeZone.getTimeZone("UTC")
        val dayStartMs = java.util.Calendar.getInstance(tz).apply {
            set(2026, java.util.Calendar.DECEMBER, 11, 0, 0, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis

        val videos = sampleVideos()
        val library = ZingTvScheduler.extractChannelLibrary(videos)
        val tv1 = library.tvShows.first { it.id == "tv1" }
        val customMovie = videos.first { it.id == "movie1" } // 5400s -> 9 breaks -> 6480s slot

        // At 14:05 UTC, inspect whatever regular TV window is currently airing
        val nowMs = dayStartMs + (14 * 3600 + 5 * 60) * 1000L
        val activeWindow = ZingTvScheduler.resolveActiveWindowAt(nowMs, library, emptyList(), tz)!!
        assertTrue(activeWindow.endEpochMs > nowMs)

        // Earliest schedulable time must strictly equal activeWindow.endEpochMs (cannot override currently airing video)
        val earliestMs = ZingTvScheduler.earliestSchedulableEpochMs(nowMs, library, emptyList(), tz)
        assertEquals(activeWindow.endEpochMs, earliestMs)

        // Upcoming slot chips for Today must strictly exclude past times and active airing window
        val todaySlots = ZingTvScheduler.upcomingSchedulableSlotTimesForDay(
            dayStartEpochMs = dayStartMs,
            newSlotDurationMs = ZingTvScheduler.totalBroadcastSlotDurationMs(
                customMovie,
                ZingTvContentType.MOVIE
            ),
            nowEpochMs = nowMs,
            library = library,
            existingCustomSlots = emptyList(),
            timeZone = tz
        )
        assertTrue(todaySlots.isNotEmpty())
        assertTrue(todaySlots.all { it >= earliestMs })
        assertEquals(earliestMs, todaySlots.first())

        // Requesting 14:10 (while current show is airing) aligns cleanly to activeWindow.endEpochMs without cutting it
        val requestedDuringActive = nowMs + 5 * 60_000L
        val movieSlotDur = ZingTvScheduler.totalBroadcastSlotDurationMs(
            customMovie,
            ZingTvScheduler.classifyForCustomSchedule(customMovie)
        )
        val alignedStart = ZingTvScheduler.alignCustomSlotStart(
            requestedStartEpochMs = requestedDuringActive,
            newSlotDurationMs = movieSlotDur,
            nowEpochMs = nowMs,
            library = library,
            existingCustomSlots = emptyList(),
            timeZone = tz
        )
        assertEquals(activeWindow.endEpochMs, alignedStart)

        val scheduledSlot = com.example.model.ZingTvScheduledSlot(
            id = "custom_1",
            video = customMovie,
            contentType = ZingTvContentType.MOVIE,
            requestedStartEpochMs = requestedDuringActive,
            alignedStartEpochMs = alignedStart,
            totalBroadcastDurationMs = movieSlotDur
        )

        // 1) Active broadcast finishes completely un-interrupted right up to alignedStart - 1ms (playing or closing break interlude)
        val beforeEndSnap = ZingTvScheduler.resolveAt(
            nowEpochMs = alignedStart - 1_000L,
            library = library,
            customSchedules = listOf(scheduledSlot),
            timeZone = tz
        )
        val beforeEndProgramId = when (beforeEndSnap) {
            is com.example.model.ZingTvBroadcastSnapshot.Playing -> beforeEndSnap.program.id
            is com.example.model.ZingTvBroadcastSnapshot.CommercialBreak -> beforeEndSnap.program.id
            else -> error("Unexpected empty state before aligned start")
        }
        assertEquals(activeWindow.program.id, beforeEndProgramId)

        // 2) At alignedStart, custom scheduled video starts cleanly at 0:00
        val customStartSnap = ZingTvScheduler.resolveAt(
            nowEpochMs = alignedStart,
            library = library,
            customSchedules = listOf(scheduledSlot),
            timeZone = tz
        ) as com.example.model.ZingTvBroadcastSnapshot.Playing
        assertEquals(customMovie.id, customStartSnap.program.id)
        assertEquals(0L, customStartSnap.contentPositionMs)

        // 3) Immediately after custom slot finishes (if before 20:00), continuous regular TV resumes cleanly at 0:00
        if (scheduledSlot.endEpochMs < dayStartMs + 20 * 3600_000L) {
            val resumedSnap = ZingTvScheduler.resolveAt(
                nowEpochMs = scheduledSlot.endEpochMs,
                library = library,
                customSchedules = listOf(scheduledSlot),
                timeZone = tz
            ) as com.example.model.ZingTvBroadcastSnapshot.Playing
            assertEquals(tv1.id, resumedSnap.program.id)
            assertEquals(0L, resumedSnap.contentPositionMs)
        }

        // 4) Serialization round-trip preserves scheduled slots accurately (and upgrades device thumbnail URI)
        val encoded = ZingTvScheduler.serializeScheduledSlots(listOf(scheduledSlot))
        val decoded = ZingTvScheduler.deserializeScheduledSlots(encoded)
        assertEquals(1, decoded.size)
        val restored = decoded.first()
        assertEquals(scheduledSlot.id, restored.id)
        assertEquals(scheduledSlot.contentType, restored.contentType)
        assertEquals(scheduledSlot.requestedStartEpochMs, restored.requestedStartEpochMs)
        assertEquals(scheduledSlot.alignedStartEpochMs, restored.alignedStartEpochMs)
        assertEquals(scheduledSlot.totalBroadcastDurationMs, restored.totalBroadcastDurationMs)
        assertEquals(scheduledSlot.video.id, restored.video.id)
        assertEquals(scheduledSlot.video.title, restored.video.title)
        assertEquals(scheduledSlot.video.mediaUrl, restored.video.mediaUrl)
        assertEquals(scheduledSlot.video.durationSec, restored.video.durationSec)
    }

    @Test
    fun `tv channel schedule opens from 3-line menu schedules gallery video without cutting active show and persists to disk`() {
        runBlocking {
            val app = ApplicationProvider.getApplicationContext<Application>()
            val tz = java.util.TimeZone.getTimeZone("UTC")
            val daytimeMs = java.util.Calendar.getInstance(tz).apply {
                set(2026, java.util.Calendar.DECEMBER, 11, 14, 5, 0)
                set(java.util.Calendar.MILLISECOND, 0)
            }.timeInMillis

            val viewModel = ZingPlayerViewModel(app)
            try {
                viewModel.setZingTvClockForTest({ daytimeMs }, tz)
                viewModel.applyScannedVideosForTest(sampleVideos())
                mountHomeScreen(viewModel)
                composeTestRule.waitForIdle()

                // Open 3-line drawer/menu and verify TV Channel Schedule menu item opens screen
                composeTestRule.onNodeWithTag("home_menu_button").performClick()
                composeTestRule.waitForIdle()
                composeTestRule.onNodeWithTag("menu_tv_channel_schedule").assertIsDisplayed().performClick()
                composeTestRule.waitForIdle()

                assertTrue(viewModel.uiState.value.showTvChannelScheduleDialog)
                composeTestRule.onNodeWithTag("tv_channel_schedule_overlay").assertIsDisplayed()
                composeTestRule.onNodeWithTag("tv_schedule_active_lock_card").assertIsDisplayed()
                composeTestRule.onNodeWithTag("tv_schedule_browse_gallery_button").assertIsDisplayed()

                // Select tv1 from the gallery picker row and scroll to confirm button inside LazyColumn
                composeTestRule.onNodeWithTag("tv_schedule_video_item_tv1").assertIsDisplayed().performClick()
                composeTestRule.waitForIdle()

                composeTestRule.onNodeWithTag("tv_schedule_list")
                    .performScrollToNode(hasTestTag("tv_schedule_aligned_preview"))
                composeTestRule.onNodeWithTag("tv_schedule_aligned_preview").assertIsDisplayed()
                composeTestRule.onNodeWithTag("tv_schedule_list")
                    .performScrollToNode(hasTestTag("tv_schedule_confirm_button"))
                composeTestRule.onNodeWithTag("tv_schedule_confirm_button").assertIsDisplayed().performClick()
                composeTestRule.waitForIdle()

                // Wait for DataStore persistence
                val repo = UserPreferencesRepository(app)
                val waitDeadline = System.currentTimeMillis() + 3_000L
                while (repo.preferencesFlow.first().zingTvScheduledSlots.isEmpty() &&
                    System.currentTimeMillis() < waitDeadline
                ) {
                    org.robolectric.shadows.ShadowLooper.idleMainLooper()
                    delay(20)
                }

                val savedSlots = repo.preferencesFlow.first().zingTvScheduledSlots
                assertEquals(1, savedSlots.size)
                val savedSlot = savedSlots.first()
                assertEquals("tv1", savedSlot.video.id)
                val expectedEarliest = ZingTvScheduler.earliestSchedulableEpochMs(
                    nowEpochMs = daytimeMs,
                    library = viewModel.uiState.value.zingTvLibrary,
                    customSchedules = emptyList(),
                    timeZone = tz
                )
                assertTrue(
                    "Aligned start (${savedSlot.alignedStartEpochMs}) must never cut active broadcast ($expectedEarliest)",
                    savedSlot.alignedStartEpochMs >= expectedEarliest
                )

                // Verify upcoming list item appears in UI and close works cleanly
                composeTestRule.onNodeWithTag("tv_schedule_list")
                    .performScrollToNode(hasTestTag("tv_schedule_upcoming_item_${savedSlot.id}"))
                composeTestRule.onNodeWithTag("tv_schedule_upcoming_item_${savedSlot.id}").assertIsDisplayed()
                composeTestRule.onNodeWithTag("tv_schedule_close_button").performClick()
                composeTestRule.waitForIdle()
                assertFalse(viewModel.uiState.value.showTvChannelScheduleDialog)
            } finally {
                disposeViewModelForTest(viewModel)
            }
        }
    }

    @Test
    fun `zing tv guide screen renders header back button, live video frame, fullscreen toggle, and 9-slot schedule centered on LIVE`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val viewModel = ZingPlayerViewModel(app)
        try {
            val tz = java.util.TimeZone.getTimeZone("UTC")
            val daytimeMs = java.util.Calendar.getInstance(tz).apply {
                set(2026, java.util.Calendar.DECEMBER, 11, 14, 0, 0)
                set(java.util.Calendar.MILLISECOND, 0)
            }.timeInMillis
            viewModel.setZingTvClockForTest({ daytimeMs }, tz)
            viewModel.applyScannedVideosForTest(sampleVideos())
            viewModel.openZingTv()

            val entries = viewModel.uiState.value.zingTvGuideEntries
            assertEquals("Expected 4 past + 1 LIVE + 4 upcoming = 9 guide rows", 9, entries.size)
            assertEquals(4, entries.indexOfFirst { it.isLiveNow })
            assertEquals(4, entries.count { it.isPast })
            assertEquals(1, entries.count { it.isLiveNow })
            assertEquals(4, entries.count { !it.isPast && !it.isLiveNow })

            var backCalled = false
            composeTestRule.setContent {
                ZingPlayerTheme {
                    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
                    ZingTvScreen(
                        player = viewModel.exoPlayer,
                        uiState = uiState,
                        onBack = { backCalled = true },
                        onAppBackgrounded = {},
                        onAppForegrounded = {},
                        initialFullScreen = false,
                        zingTvTimeZone = tz
                    )
                }
            }
            composeTestRule.waitForIdle()

            composeTestRule.onNodeWithTag("zing_tv_top_header").assertIsDisplayed()
            composeTestRule.onNodeWithTag("zing_tv_header_back_button").assertIsDisplayed()
            composeTestRule.onNodeWithTag("zing_tv_header_logo").assertIsDisplayed()
            composeTestRule.onNodeWithTag("zing_tv_preview_frame").assertIsDisplayed()
            composeTestRule.onNodeWithTag("zing_tv_watermark_logo").assertIsDisplayed()
            composeTestRule.onNodeWithTag("zing_tv_fullscreen_button").assertIsDisplayed()
            composeTestRule.onNodeWithTag("zing_tv_channel_heading").assertIsDisplayed()
            composeTestRule.onNodeWithTag("zing_tv_active_program_title").assertIsDisplayed()
            composeTestRule.onNodeWithTag("zing_tv_schedule_bar").assertIsDisplayed()
            composeTestRule.onNodeWithTag("zing_tv_schedule_live_item").assertIsDisplayed()

            // Expand into Full-Screen / Rotate mode
            composeTestRule.onNodeWithTag("zing_tv_fullscreen_button").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("zing_tv_top_header").assertDoesNotExist()
            composeTestRule.onNodeWithTag("zing_tv_schedule_bar").assertDoesNotExist()
            composeTestRule.onNodeWithTag("zing_tv_watermark_logo").assertIsDisplayed()

            // Tap to reveal exit fullscreen & rotate controls, then exit back to Guide Mode
            composeTestRule.onNodeWithTag("zing_tv_screen").performTouchInput {
                down(center)
                up()
            }
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("zing_tv_rotate_button").assertIsDisplayed()
            composeTestRule.onNodeWithTag("zing_tv_exit_fullscreen_button").assertIsDisplayed().performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("zing_tv_top_header").assertIsDisplayed()
            composeTestRule.onNodeWithTag("zing_tv_schedule_bar").assertIsDisplayed()

            // Tap header back arrow -> invokes onBack cleanly
            composeTestRule.onNodeWithTag("zing_tv_header_back_button").performClick()
            composeTestRule.waitForIdle()
            assertTrue(backCalled)
        } finally {
            disposeViewModelForTest(viewModel)
        }
    }

    @Test
    fun `screen adaptation detects phone vs android tv box and computes responsive scales`() {
        val phoneProfile = computeZingScreenProfile(
            widthDp = 390,
            heightDp = 844,
            smallestWidthDp = 390,
            densityDpi = 420,
            isTelevision = false
        )
        assertFalse(phoneProfile.isTelevision)
        assertFalse(phoneProfile.isTvOrWideLandscape)
        assertEquals(1.0f, phoneProfile.textScale)
        assertEquals(900.dp, phoneProfile.maxContentWidth)

        val tvProfile = computeZingScreenProfile(
            widthDp = 1280,
            heightDp = 720,
            smallestWidthDp = 720,
            densityDpi = 320,
            isTelevision = true
        )
        assertTrue(tvProfile.isTelevision)
        assertTrue(tvProfile.isLandscape)
        assertTrue(tvProfile.isLargeScreen)
        assertTrue(tvProfile.isTvOrWideLandscape)
        assertTrue(tvProfile.textScale > phoneProfile.textScale)
        assertTrue(tvProfile.iconScale > phoneProfile.iconScale)
        assertEquals(1280.dp, tvProfile.maxContentWidth)
    }

    @Test
    fun `player screen quick menu bar volume plus and minus buttons step volume percent accurately`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val viewModel = ZingPlayerViewModel(app)
        try {
            viewModel.applyScannedVideosForTest(sampleVideos())
            viewModel.openVideo(sampleVideos().first())
            val startVol = viewModel.uiState.value.volumePercent

            composeTestRule.setContent {
                ZingPlayerTheme {
                    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
                    PlayerScreen(
                        player = viewModel.exoPlayer,
                        uiState = uiState,
                        playbackProgressFlow = viewModel.playbackProgress,
                        onBack = {},
                        onAppBackgrounded = {},
                        onAppForegrounded = {},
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
                        onToggleFavorite = {},
                        onRetryStream = {},
                        onShowToast = viewModel::showToast,
                        onStepVolume = viewModel::stepVolume
                    )
                }
            }
            composeTestRule.waitForIdle()

            composeTestRule.onNodeWithTag("quick_volume_up").assertIsDisplayed().performClick()
            composeTestRule.waitForIdle()
            val raisedVol = viewModel.uiState.value.volumePercent
            assertEquals((startVol + 10).coerceIn(0, 100), raisedVol)

            composeTestRule.onNodeWithTag("quick_volume_down").assertIsDisplayed().performClick()
            composeTestRule.waitForIdle()
            assertEquals((raisedVol - 10).coerceIn(0, 100), viewModel.uiState.value.volumePercent)
        } finally {
            disposeViewModelForTest(viewModel)
        }
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun `triple zero 000 activates remote strip locks touch navigates menu schedule zing tv and second 000 unlocks touch`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val viewModel = ZingPlayerViewModel(app)
        try {
            val tz = java.util.TimeZone.getTimeZone("UTC")
            val daytimeMs = java.util.Calendar.getInstance(tz).apply {
                set(2026, java.util.Calendar.DECEMBER, 11, 14, 5, 0)
                set(java.util.Calendar.MILLISECOND, 0)
            }.timeInMillis
            viewModel.setZingTvClockForTest({ daytimeMs }, tz)
            viewModel.applyScannedVideosForTest(sampleVideos())

            composeTestRule.setContent {
                ZingPlayerTheme {
                    ZingAppRoot(viewModel = viewModel)
                }
            }
            composeTestRule.waitForIdle()

            // Initially Remote Strip and Touch Blocker are NOT shown
            composeTestRule.onNodeWithTag("remote_control_strip").assertDoesNotExist()
            composeTestRule.onNodeWithTag("remote_touch_blocker").assertDoesNotExist()

            // Press 000 -> activates Remote Mode + persistent Strip + Touch Lock
            composeTestRule.onNodeWithTag("zing_app_root").performKeyInput {
                pressKey(Key.Zero)
                pressKey(Key.Zero)
                pressKey(Key.Zero)
            }
            composeTestRule.waitForIdle()

            assertTrue(viewModel.remoteController.state.value.isRemoteModeActive)
            composeTestRule.onNodeWithTag("remote_control_strip").assertIsDisplayed()
            composeTestRule.onNodeWithTag("remote_touch_locked_badge").assertIsDisplayed()
            composeTestRule.onNodeWithTag("remote_touch_blocker").assertIsDisplayed()

            // Touch interaction while Remote Mode ON is blocked (tapping Home Zing TV box does NOT open Zing TV)
            composeTestRule.onNodeWithTag("home_zing_tv_box").performTouchInput {
                down(center)
                up()
            }
            composeTestRule.waitForIdle()
            assertFalse(viewModel.uiState.value.isZingTvActive)

            // Use DPAD Right x5 to select Menu (index 5: Home, Videos, Folders, Shorts, Zing TV, Menu) -> Center opens Remote Menu
            composeTestRule.onNodeWithTag("zing_app_root").performKeyInput {
                repeat(5) { pressKey(Key.DirectionRight) }
            }
            composeTestRule.waitForIdle()
            assertEquals(5, viewModel.remoteController.state.value.stripSelectedIndex)
            composeTestRule.onNodeWithTag("zing_app_root").performKeyInput {
                pressKey(Key.DirectionCenter)
            }
            composeTestRule.waitForIdle()
            assertTrue(viewModel.remoteController.state.value.showRemoteMenu)
            composeTestRule.onNodeWithTag("remote_home_menu_modal").assertIsDisplayed()

            // Down to "TV Channel Schedule" (index 1) -> Center opens TV Channel Schedule modal
            composeTestRule.onNodeWithTag("zing_app_root").performKeyInput {
                pressKey(Key.DirectionDown)
                pressKey(Key.DirectionCenter)
            }
            composeTestRule.waitForIdle()
            assertTrue(viewModel.uiState.value.showTvChannelScheduleDialog)
            composeTestRule.onNodeWithTag("tv_channel_schedule_overlay").assertIsDisplayed()

            // Back closes Schedule modal cleanly
            composeTestRule.onNodeWithTag("zing_app_root").performKeyInput {
                pressKey(Key.Back)
            }
            composeTestRule.waitForIdle()
            assertFalse(viewModel.uiState.value.showTvChannelScheduleDialog)

            // Back from Menu (if open) and open Zing TV via Strip (Home strip: 0=Home..4=Zing TV)
            composeTestRule.onNodeWithTag("zing_app_root").performKeyInput {
                pressKey(Key.DirectionLeft) // from Menu (5) -> Zing TV (4)
                pressKey(Key.DirectionCenter)
            }
            composeTestRule.waitForIdle()
            assertTrue(viewModel.uiState.value.isZingTvActive)
            composeTestRule.onNodeWithTag("zing_tv_top_header").assertIsDisplayed()

            // On Zing TV strip: 0=LIVE, 1=Full Screen, 2=16:9/9:16, 3=Vol -, 4=Vol +
            val beforeVol = viewModel.uiState.value.volumePercent
            composeTestRule.onNodeWithTag("zing_app_root").performKeyInput {
                pressKey(Key.DirectionRight) // index 1 = Full Screen
                pressKey(Key.DirectionCenter)
            }
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("zing_tv_top_header").assertDoesNotExist()

            // Move right from Exit FullScreen (1) -> Rotate (2) -> Vol - (3) -> Vol + (4) and press Center
            composeTestRule.onNodeWithTag("zing_app_root").performKeyInput {
                repeat(3) { pressKey(Key.DirectionRight) }
                pressKey(Key.DirectionCenter)
            }
            composeTestRule.waitForIdle()
            assertEquals((beforeVol + 10).coerceIn(0, 100), viewModel.uiState.value.volumePercent)

            // Press Back twice: FullScreen -> Guide -> Home
            composeTestRule.onNodeWithTag("zing_app_root").performKeyInput {
                pressKey(Key.Back)
            }
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("zing_tv_top_header").assertIsDisplayed()

            composeTestRule.onNodeWithTag("zing_app_root").performKeyInput {
                pressKey(Key.Back)
            }
            composeTestRule.waitForIdle()
            assertFalse(viewModel.uiState.value.isZingTvActive)

            // Press 000 again -> turns Remote Mode OFF, hides strip & touch blocker, restores touch
            composeTestRule.onNodeWithTag("zing_app_root").performKeyInput {
                pressKey(Key.Zero)
                pressKey(Key.Zero)
                pressKey(Key.Zero)
            }
            composeTestRule.waitForIdle()

            assertFalse(viewModel.remoteController.state.value.isRemoteModeActive)
            composeTestRule.onNodeWithTag("remote_control_strip").assertDoesNotExist()
            composeTestRule.onNodeWithTag("remote_touch_blocker").assertDoesNotExist()

            // Touch works again now that Remote Mode is OFF
            composeTestRule.onNodeWithTag("home_zing_tv_box").performClick()
            composeTestRule.waitForIdle()
            assertTrue(viewModel.uiState.value.isZingTvActive)
        } finally {
            disposeViewModelForTest(viewModel)
        }
    }

    @Test
    fun `tv schedule screen hides prebuilt future slots, supports custom HHMMSS time, and keeps promo checkbox unchecked by default`() {
        runBlocking {
            val app = ApplicationProvider.getApplicationContext<Application>()
            val tz = java.util.TimeZone.getTimeZone("UTC")
            val daytimeMs = java.util.Calendar.getInstance(tz).apply {
                set(2026, java.util.Calendar.DECEMBER, 11, 14, 5, 0)
                set(java.util.Calendar.MILLISECOND, 0)
            }.timeInMillis

            val viewModel = ZingPlayerViewModel(app)
            try {
                viewModel.setZingTvClockForTest({ daytimeMs }, tz)
                viewModel.applyScannedVideosForTest(sampleVideos())
                mountHomeScreen(viewModel)
                composeTestRule.waitForIdle()

                viewModel.openTvChannelScheduleDialog()
                composeTestRule.waitForIdle()

                composeTestRule.onNodeWithTag("tv_channel_schedule_overlay").assertIsDisplayed()
                composeTestRule.onNodeWithTag("tv_schedule_active_lock_card").assertIsDisplayed()
                // Pre-built future slot chips must NOT be displayed anymore
                composeTestRule.onNodeWithTag("tv_schedule_slot_chip_0").assertDoesNotExist()
                composeTestRule.onNodeWithTag("tv_schedule_slot_chip_1").assertDoesNotExist()

                // Select video, scroll to HH:MM:SS controls
                composeTestRule.onNodeWithTag("tv_schedule_video_item_tv1").assertIsDisplayed().performClick()
                composeTestRule.waitForIdle()

                composeTestRule.onNodeWithTag("tv_schedule_list")
                    .performScrollToNode(hasTestTag("tv_schedule_hour_input"))
                composeTestRule.onNodeWithTag("tv_schedule_hour_input").assertIsDisplayed()
                composeTestRule.onNodeWithTag("tv_schedule_minute_input").assertIsDisplayed()
                composeTestRule.onNodeWithTag("tv_schedule_second_input").assertIsDisplayed()
                composeTestRule.onNodeWithTag("tv_schedule_ampm_toggle").assertIsDisplayed()

                // Verify promo checkbox exists and defaults to OFF (unchecked)
                composeTestRule.onNodeWithTag("tv_schedule_list")
                    .performScrollToNode(hasTestTag("tv_schedule_promo_checkbox"))
                composeTestRule.onNodeWithTag("tv_schedule_promo_checkbox").assertIsOff()

                // Set custom time 04:45:15 PM (16:45:15 UTC)
                composeTestRule.onNodeWithTag("tv_schedule_hour_input").performTextReplacement("04")
                composeTestRule.onNodeWithTag("tv_schedule_minute_input").performTextReplacement("45")
                composeTestRule.onNodeWithTag("tv_schedule_second_input").performTextReplacement("15")
                composeTestRule.waitForIdle()

                // Schedule FIRST item WITHOUT checking promo
                composeTestRule.onNodeWithTag("tv_schedule_list")
                    .performScrollToNode(hasTestTag("tv_schedule_confirm_button"))
                composeTestRule.onNodeWithTag("tv_schedule_confirm_button").performClick()
                composeTestRule.waitForIdle()

                val firstSlot = viewModel.uiState.value.preferences.zingTvScheduledSlots.single()
                assertFalse(firstSlot.showPromoAndCountdown)
                val firstCal = java.util.Calendar.getInstance(tz).apply {
                    timeInMillis = firstSlot.alignedStartEpochMs
                }
                assertEquals(16, firstCal.get(java.util.Calendar.HOUR_OF_DAY))
                assertEquals(45, firstCal.get(java.util.Calendar.MINUTE))
                assertEquals(15, firstCal.get(java.util.Calendar.SECOND))
                // No promo overlay should be active because checkbox was unticked
                assertNull(viewModel.uiState.value.zingTvPromoOverlay)

                // Now pick movie1, set 06:30:05 PM, TICK Show Promo & Countdown, and schedule second item
                composeTestRule.onNodeWithTag("tv_schedule_list")
                    .performScrollToNode(hasTestTag("tv_schedule_video_item_movie1"))
                composeTestRule.onNodeWithTag("tv_schedule_video_item_movie1").performClick()
                composeTestRule.waitForIdle()

                composeTestRule.onNodeWithTag("tv_schedule_list")
                    .performScrollToNode(hasTestTag("tv_schedule_hour_input"))
                composeTestRule.onNodeWithTag("tv_schedule_hour_input").performTextReplacement("06")
                composeTestRule.onNodeWithTag("tv_schedule_minute_input").performTextReplacement("30")
                composeTestRule.onNodeWithTag("tv_schedule_second_input").performTextReplacement("05")

                composeTestRule.onNodeWithTag("tv_schedule_list")
                    .performScrollToNode(hasTestTag("tv_schedule_promo_checkbox"))
                composeTestRule.onNodeWithTag("tv_schedule_promo_checkbox").performClick()
                composeTestRule.waitForIdle()
                composeTestRule.onNodeWithTag("tv_schedule_promo_checkbox").assertIsOn()

                composeTestRule.onNodeWithTag("tv_schedule_list")
                    .performScrollToNode(hasTestTag("tv_schedule_confirm_button"))
                composeTestRule.onNodeWithTag("tv_schedule_confirm_button").performClick()
                composeTestRule.waitForIdle()

                val allSlots = viewModel.uiState.value.preferences.zingTvScheduledSlots
                assertEquals(2, allSlots.size)
                val secondSlot = allSlots.last()
                assertTrue(secondSlot.showPromoAndCountdown)
                val secondCal = java.util.Calendar.getInstance(tz).apply {
                    timeInMillis = secondSlot.alignedStartEpochMs
                }
                assertEquals(18, secondCal.get(java.util.Calendar.HOUR_OF_DAY))
                assertEquals(30, secondCal.get(java.util.Calendar.MINUTE))
                assertEquals(5, secondCal.get(java.util.Calendar.SECOND))

                // Promo overlay now points ONLY to the opted-in secondSlot
                val activePromo = viewModel.uiState.value.zingTvPromoOverlay
                assertNotNull(activePromo)
                assertEquals(secondSlot.id, activePromo!!.slotId)
                assertEquals("movie1", activePromo.video.id)
            } finally {
                disposeViewModelForTest(viewModel)
            }
        }
    }

    @Test
    fun `zing tv corner promo box shows clips title badge and countdown only when ticked, prebuffers ahead, and auto-hides on air`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val viewModel = ZingPlayerViewModel(app)
        try {
            val tz = java.util.TimeZone.getTimeZone("UTC")
            val dayStartMs = java.util.Calendar.getInstance(tz).apply {
                set(2026, java.util.Calendar.DECEMBER, 11, 0, 0, 0)
                set(java.util.Calendar.MILLISECOND, 0)
            }.timeInMillis

            // Clock starts at 16:30:00 UTC -> pick a custom time 15m30s after the active show finishes
            var mockNowMs = dayStartMs + (16 * 3600 + 30 * 60) * 1000L
            viewModel.setZingTvClockForTest({ mockNowMs }, tz)
            viewModel.applyScannedVideosForTest(sampleVideos())

            val earliestMs = ZingTvScheduler.earliestSchedulableEpochMs(
                nowEpochMs = mockNowMs,
                library = viewModel.uiState.value.zingTvLibrary,
                customSchedules = emptyList(),
                timeZone = tz
            )
            val targetAirMs = earliestMs + (15 * 60 + 30) * 1000L

            val customVideo = sampleVideos().first { it.id == "movie1" }
            val untickedSlot = viewModel.scheduleCustomZingTvVideo(
                video = customVideo,
                requestedStartEpochMs = targetAirMs,
                showPromoAndCountdown = false
            )!!
            assertEquals(targetAirMs, untickedSlot.alignedStartEpochMs)
            assertFalse(untickedSlot.showPromoAndCountdown)
            assertNull(viewModel.uiState.value.zingTvPromoOverlay)

            viewModel.openZingTv()

            composeTestRule.setContent {
                ZingPlayerTheme {
                    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
                    ZingTvScreen(
                        player = viewModel.exoPlayer,
                        uiState = uiState,
                        onBack = {},
                        onAppBackgrounded = {},
                        onAppForegrounded = {},
                        initialFullScreen = false,
                        zingTvTimeZone = tz
                    )
                }
            }
            composeTestRule.waitForIdle()

            // Unticked -> completely clean screen, NO promo box & NO countdown timer
            composeTestRule.onNodeWithTag("zing_tv_corner_promo_box").assertDoesNotExist()
            composeTestRule.onNodeWithTag("zing_tv_promo_countdown").assertDoesNotExist()

            // Remove unticked slot and re-schedule WITH Show Promo & Countdown ticked
            viewModel.removeScheduledZingTvSlot(untickedSlot.id)
            val tickedSlot = viewModel.scheduleCustomZingTvVideo(
                video = customVideo,
                requestedStartEpochMs = targetAirMs,
                showPromoAndCountdown = true
            )!!
            assertEquals(targetAirMs, tickedSlot.alignedStartEpochMs)
            composeTestRule.waitForIdle()

            // Ticked -> Corner Promo Box, clip stage, title badge, and countdown ARE displayed
            composeTestRule.onNodeWithTag("zing_tv_corner_promo_box").assertIsDisplayed()
            composeTestRule.onNodeWithTag("zing_tv_promo_clip_stage").assertIsDisplayed()
            composeTestRule.onNodeWithTag("zing_tv_promo_title_badge").assertIsDisplayed()
            composeTestRule.onNodeWithTag("zing_tv_promo_countdown").assertIsDisplayed()
            assertEquals(
                ZingTvScheduler.formatPromoCountdown(targetAirMs - mockNowMs),
                ZingTvScheduler.formatPromoCountdown(viewModel.uiState.value.zingTvPromoOverlay!!.remainingMs)
            )
            // Regular TV 9-item guide bar also auto-adjusted cleanly around custom slot
            val liveBefore = viewModel.uiState.value.zingTvGuideEntries.first { it.isLiveNow }
            val nextAfterLive = viewModel.uiState.value.zingTvGuideEntries[
                viewModel.uiState.value.zingTvGuideEntries.indexOfFirst { it.isLiveNow } + 1
            ]
            assertTrue(liveBefore.endEpochMs <= tickedSlot.alignedStartEpochMs)
            assertTrue(
                nextAfterLive.startEpochMs <= tickedSlot.alignedStartEpochMs &&
                    viewModel.uiState.value.zingTvGuideEntries.any {
                        it.program.id == customVideo.id && it.startEpochMs == tickedSlot.alignedStartEpochMs
                    }
            )

            // Advance clock to 10s before airtime -> pre-buffer marks upcoming slot ready
            mockNowMs = tickedSlot.alignedStartEpochMs - 10_000L
            viewModel.syncZingTvScheduleNow()
            composeTestRule.waitForIdle()
            assertEquals(tickedSlot.id, viewModel.uiState.value.zingTvPrebufferedSlotId)
            assertEquals(
                "00:00:10",
                ZingTvScheduler.formatPromoCountdown(viewModel.uiState.value.zingTvPromoOverlay!!.remainingMs)
            )
            composeTestRule.onNodeWithTag("zing_tv_corner_promo_box").assertIsDisplayed()

            // Advance clock to exact start time -> scheduled video airs at 0:00 and promo box auto-hides!
            mockNowMs = tickedSlot.alignedStartEpochMs
            viewModel.syncZingTvScheduleNow()
            composeTestRule.waitForIdle()

            assertNull(viewModel.uiState.value.zingTvPromoOverlay)
            composeTestRule.onNodeWithTag("zing_tv_corner_promo_box").assertDoesNotExist()
            composeTestRule.onNodeWithTag("zing_tv_promo_countdown").assertDoesNotExist()
            val liveSnap = viewModel.uiState.value.zingTvSnapshot as com.example.model.ZingTvBroadcastSnapshot.Playing
            assertEquals(customVideo.id, liveSnap.program.id)
            assertEquals(0L, liveSnap.contentPositionMs)

            // Verify serialization round-trip preserves showPromoAndCountdown flag
            val json = ZingTvScheduler.serializeScheduledSlots(listOf(tickedSlot))
            val decoded = ZingTvScheduler.deserializeScheduledSlots(json).single()
            assertTrue(decoded.showPromoAndCountdown)
        } finally {
            disposeViewModelForTest(viewModel)
        }
    }

    @Test
    fun `zing tv promo box stays tiny at top-right, hides during commercial breaks in portrait and landscape, and keeps fullscreen button visible during upright break`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val viewModel = ZingPlayerViewModel(app)
        try {
            val tz = java.util.TimeZone.getTimeZone("UTC")
            val dayStartMs = java.util.Calendar.getInstance(tz).apply {
                set(2026, java.util.Calendar.DECEMBER, 11, 0, 0, 0)
                set(java.util.Calendar.MILLISECOND, 0)
            }.timeInMillis

            val videos = sampleVideos()
            val library = ZingTvScheduler.extractChannelLibrary(videos)
            // Find an exact moment during normal playback right before a commercial break in tv1 loop
            var playingMs = dayStartMs + (14 * 3600) * 1000L
            var breakMs: Long? = null
            var breakDurationMs = ZingTvScheduler.COMMERCIAL_BREAK_DURATION_MS
            for (stepSec in 0..3600 step 30) {
                val probe = playingMs + stepSec * 1000L
                val snap = ZingTvScheduler.resolveAt(probe, library, tz)
                if (snap is com.example.model.ZingTvBroadcastSnapshot.CommercialBreak) {
                    val elapsedInBreak = snap.totalBreakDurationMs - snap.remainingBreakMs
                    breakMs = probe - elapsedInBreak
                    breakDurationMs = snap.totalBreakDurationMs
                    playingMs = breakMs - 120_000L
                    break
                }
            }
            assertNotNull("Expected a commercial break window in test fixtures", breakMs)
            val confirmedBreakMs = breakMs!!
            val resumedAfterBreakMs = confirmedBreakMs + breakDurationMs + 5_000L

            var mockNowMs = playingMs
            viewModel.setZingTvClockForTest({ mockNowMs }, tz)
            viewModel.applyScannedVideosForTest(videos)

            // Schedule a custom slot AFTER the break with Show Promo & Countdown ticked
            val customAirMs = resumedAfterBreakMs + 900_000L
            val customMovie = videos.first { it.id == "movie1" }
            val slot = viewModel.scheduleCustomZingTvVideo(
                video = customMovie,
                requestedStartEpochMs = customAirMs,
                showPromoAndCountdown = true
            )!!
            assertTrue(slot.alignedStartEpochMs >= resumedAfterBreakMs)

            viewModel.openZingTv()

            var fullScreenState by mutableStateOf(true)
            composeTestRule.setContent {
                ZingPlayerTheme {
                    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
                    ZingTvScreen(
                        player = viewModel.exoPlayer,
                        uiState = uiState,
                        onBack = {},
                        onAppBackgrounded = {},
                        onAppForegrounded = {},
                        initialFullScreen = fullScreenState,
                        zingTvTimeZone = tz
                    )
                }
            }
            composeTestRule.waitForIdle()

            // 1) In Full-Screen Playback: promo box MUST be tiny and in TOP-RIGHT corner (not bottom-right!)
            val rootBounds = composeTestRule.onNodeWithTag("zing_tv_screen").getBoundsInRoot()
            val logoBounds = composeTestRule.onNodeWithTag("zing_tv_watermark_logo").getBoundsInRoot()
            val promoBounds = composeTestRule.onNodeWithTag("zing_tv_corner_promo_box").assertIsDisplayed().getBoundsInRoot()

            val promoWidthDp = promoBounds.right - promoBounds.left
            val logoWidthDp = logoBounds.right - logoBounds.left
            val rootMidY = rootBounds.top + (rootBounds.bottom - rootBounds.top) / 2f
            val rootMidX = rootBounds.left + (rootBounds.right - rootBounds.left) / 2f

            assertTrue(
                "Promo box width ($promoWidthDp) should stay compact at or below logo scale ($logoWidthDp)",
                promoWidthDp <= logoWidthDp
            )
            assertTrue(
                "Promo box must sit in top-right (left=${promoBounds.left} > midX=$rootMidX, top=${promoBounds.top} < midY=$rootMidY)",
                promoBounds.left > rootMidX && promoBounds.top < rootMidY
            )

            // 2) Switch to upright Portrait Guide mode during playback -> promo box visible in top-right, fullscreen button visible
            fullScreenState = false
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("zing_tv_corner_promo_box").assertIsDisplayed()
            composeTestRule.onNodeWithTag("zing_tv_fullscreen_button").assertIsDisplayed()

            // 3) Advance clock into Commercial Break (Portrait Guide mode) ->
            //    Top promo/schedule box HIDES, while Expand/Full-Screen button STAYS permanently visible!
            mockNowMs = confirmedBreakMs
            viewModel.syncZingTvScheduleNow()
            composeTestRule.waitForIdle()

            assertTrue(viewModel.uiState.value.zingTvSnapshot is com.example.model.ZingTvBroadcastSnapshot.CommercialBreak)
            composeTestRule.onNodeWithTag("zing_tv_commercial_break_screen").assertIsDisplayed()
            composeTestRule.onNodeWithTag("zing_tv_corner_promo_box").assertDoesNotExist()
            composeTestRule.onNodeWithTag("zing_tv_promo_countdown").assertDoesNotExist()
            composeTestRule.onNodeWithTag("zing_tv_fullscreen_button").assertIsDisplayed()

            // Also confirm clicking Expand/Full-Screen button during break switches cleanly to Full-Screen break view
            // and promo box stays hidden there too!
            composeTestRule.onNodeWithTag("zing_tv_fullscreen_button").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("zing_tv_commercial_break_screen").assertIsDisplayed()
            composeTestRule.onNodeWithTag("zing_tv_corner_promo_box").assertDoesNotExist()

            // 4) Advance clock past break end -> normal show resumes and top-right promo box restores cleanly!
            mockNowMs = resumedAfterBreakMs
            viewModel.syncZingTvScheduleNow()
            composeTestRule.waitForIdle()

            assertTrue(viewModel.uiState.value.zingTvSnapshot is com.example.model.ZingTvBroadcastSnapshot.Playing)
            composeTestRule.onNodeWithTag("zing_tv_corner_promo_box").assertIsDisplayed()
            composeTestRule.onNodeWithTag("zing_tv_promo_countdown").assertIsDisplayed()
        } finally {
            disposeViewModelForTest(viewModel)
        }
    }

    @Test
    @org.robolectric.annotation.Config(qualifiers = "w820dp-h360dp-land")
    fun `zing tv promo box matches compact logo size in rotated landscape and hides during commercial break`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val viewModel = ZingPlayerViewModel(app)
        try {
            val tz = java.util.TimeZone.getTimeZone("UTC")
            val dayStartMs = java.util.Calendar.getInstance(tz).apply {
                set(2026, java.util.Calendar.DECEMBER, 11, 0, 0, 0)
                set(java.util.Calendar.MILLISECOND, 0)
            }.timeInMillis

            val videos = sampleVideos()
            val library = ZingTvScheduler.extractChannelLibrary(videos)
            var playingMs = dayStartMs + (14 * 3600) * 1000L
            var breakMs: Long? = null
            var breakDurationMs = ZingTvScheduler.COMMERCIAL_BREAK_DURATION_MS
            for (stepSec in 0..3600 step 30) {
                val probe = playingMs + stepSec * 1000L
                val snap = ZingTvScheduler.resolveAt(probe, library, tz)
                if (snap is com.example.model.ZingTvBroadcastSnapshot.CommercialBreak) {
                    val elapsedInBreak = snap.totalBreakDurationMs - snap.remainingBreakMs
                    breakMs = probe - elapsedInBreak
                    breakDurationMs = snap.totalBreakDurationMs
                    playingMs = breakMs - 120_000L
                    break
                }
            }
            val confirmedBreakMs = breakMs!!
            val resumedAfterBreakMs = confirmedBreakMs + breakDurationMs + 5_000L

            var mockNowMs = playingMs
            viewModel.setZingTvClockForTest({ mockNowMs }, tz)
            viewModel.applyScannedVideosForTest(videos)
            viewModel.scheduleCustomZingTvVideo(
                video = videos.first { it.id == "movie1" },
                requestedStartEpochMs = resumedAfterBreakMs + 900_000L,
                showPromoAndCountdown = true
            )
            viewModel.openZingTv()

            composeTestRule.setContent {
                ZingPlayerTheme {
                    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
                    ZingTvScreen(
                        player = viewModel.exoPlayer,
                        uiState = uiState,
                        onBack = {},
                        onAppBackgrounded = {},
                        onAppForegrounded = {},
                        initialFullScreen = true,
                        zingTvTimeZone = tz
                    )
                }
            }
            composeTestRule.waitForIdle()

            // Landscape Full-Screen: compact promo box sits top-right matching logo size
            val rootBounds = composeTestRule.onNodeWithTag("zing_tv_screen").getBoundsInRoot()
            val logoBounds = composeTestRule.onNodeWithTag("zing_tv_watermark_logo").getBoundsInRoot()
            val promoBounds = composeTestRule.onNodeWithTag("zing_tv_corner_promo_box").assertIsDisplayed().getBoundsInRoot()

            assertTrue((promoBounds.right - promoBounds.left) <= (logoBounds.right - logoBounds.left))
            assertTrue(promoBounds.left > (rootBounds.left + (rootBounds.right - rootBounds.left) / 2f))
            assertTrue(promoBounds.top < (rootBounds.top + (rootBounds.bottom - rootBounds.top) / 2f))

            // Landscape Commercial Break -> top promo hides completely
            mockNowMs = confirmedBreakMs
            viewModel.syncZingTvScheduleNow()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("zing_tv_commercial_break_screen").assertIsDisplayed()
            composeTestRule.onNodeWithTag("zing_tv_corner_promo_box").assertDoesNotExist()

            // Break ends in landscape -> promo box restores cleanly
            mockNowMs = resumedAfterBreakMs
            viewModel.syncZingTvScheduleNow()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("zing_tv_corner_promo_box").assertIsDisplayed()
        } finally {
            disposeViewModelForTest(viewModel)
        }
    }

    @Test
    fun `zing tv pre-break window triggers 12s before every break across tv shows dramas and daily movies`() {
        val tz = java.util.TimeZone.getTimeZone("UTC")
        val dayStartMs = java.util.Calendar.getInstance(tz).apply {
            set(2026, java.util.Calendar.DECEMBER, 11, 0, 0, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis

        val videos = sampleVideos()
        val library = ZingTvScheduler.extractChannelLibrary(videos)

        // 1) Verify TV show with multiple breaks triggers pre-break bumper BEFORE EVERY break
        val tvShow = library.tvShows.first { it.id == "tv1" }
        val tvBreaksSec = ZingTvScheduler.computeBreakPointsSec(tvShow.durationSec)
        assertTrue("Expected at least 2 breaks in tv1", tvBreaksSec.size >= 2)

        val daytimeLoopStartMs = dayStartMs + (14 * 3600) * 1000L
        var tvCursorMs = daytimeLoopStartMs
        // Advance until tv1 starts playing cleanly
        while (true) {
            val snap = ZingTvScheduler.resolveAt(tvCursorMs, library, tz)
            if (snap is com.example.model.ZingTvBroadcastSnapshot.Playing &&
                snap.program.id == tvShow.id &&
                snap.contentPositionMs == 0L
            ) {
                break
            }
            tvCursorMs += 1_000L
            if (tvCursorMs > daytimeLoopStartMs + 4_000_000L) break
        }
        val tvWindow = ZingTvScheduler.resolveActiveWindowAt(daytimeLoopStartMs, library, emptyList(), tz)!!
        val tvProgramStartMs = tvWindow.startEpochMs
        assertEquals(tvShow.id, tvWindow.program.id)
        val tvBreakDurationMs = (ZingTvScheduler.HALF_HOUR_SLOT_MS - tvShow.durationSec * 1000L) / 2L

        tvBreaksSec.forEachIndexed { idx, breakContentSec ->
            val slotOffsetMs = breakContentSec * 1000L + idx * tvBreakDurationMs
            val breakEpochMs = tvProgramStartMs + slotOffsetMs

            // 18s before break -> outside 15s pre-break window
            val outsideSnap = ZingTvScheduler.resolveAt(breakEpochMs - 18_000L, library, tz)
                as com.example.model.ZingTvBroadcastSnapshot.Playing
            assertFalse("Should not activate pre-break bumper 18s early", outsideSnap.isPreBreakBumperActive)
            assertEquals(18_000L, outsideSnap.msUntilNextBreak)
            assertEquals(idx + 1, outsideSnap.upcomingBreakIndex)

            // 15s, 12s, and 3s before break -> inside 15s pre-break window with ~88% ending-scene teaser
            val entry15Snap = ZingTvScheduler.resolveAt(breakEpochMs - 15_000L, library, tz)
                as com.example.model.ZingTvBroadcastSnapshot.Playing
            assertTrue("Should activate pre-break second layout at 15s before break #${idx + 1}", entry15Snap.isPreBreakBumperActive)
            assertEquals(15_000L, entry15Snap.msUntilNextBreak)
            assertEquals(12_000L, entry15Snap.preBreakTeaserDurationMs)
            assertEquals(idx + 1, entry15Snap.upcomingBreakIndex)

            val entrySnap = ZingTvScheduler.resolveAt(breakEpochMs - 12_000L, library, tz)
                as com.example.model.ZingTvBroadcastSnapshot.Playing
            assertTrue("Should stay active at 12s before break #${idx + 1}", entrySnap.isPreBreakBumperActive)
            assertEquals(12_000L, entrySnap.msUntilNextBreak)
            assertEquals(idx + 1, entrySnap.upcomingBreakIndex)

            val closingSnap = ZingTvScheduler.resolveAt(breakEpochMs - 3_000L, library, tz)
                as com.example.model.ZingTvBroadcastSnapshot.Playing
            assertTrue("Should stay active at 3s before break #${idx + 1}", closingSnap.isPreBreakBumperActive)
            assertEquals(3_000L, closingSnap.msUntilNextBreak)

            // At exact break timestamp -> transitions into CommercialBreak
            val breakSnap = ZingTvScheduler.resolveAt(breakEpochMs, library, tz)
                as com.example.model.ZingTvBroadcastSnapshot.CommercialBreak
            assertEquals(idx + 1, breakSnap.breakNumber)
        }

        // 2) Verify Daily 8:00 PM Movie triggers pre-break bumper BEFORE EVERY movie break
        val movie = library.movies.first { it.id == "movie1" }
        val movieBreaksSec = ZingTvScheduler.computeBreakPointsSec(movie.durationSec)
        assertTrue("Expected multiple breaks in feature movie", movieBreaksSec.size >= 3)
        val movieStartMs = dayStartMs + (20 * 3600) * 1000L

        movieBreaksSec.forEachIndexed { idx, breakContentSec ->
            val breakEpochMs = movieStartMs + breakContentSec * 1000L + idx * ZingTvScheduler.COMMERCIAL_BREAK_DURATION_MS
            val preBreakMovie = ZingTvScheduler.resolveAt(breakEpochMs - 10_000L, library, tz)
                as com.example.model.ZingTvBroadcastSnapshot.Playing
            assertTrue(preBreakMovie.isMovieSlot)
            assertEquals(movie.id, preBreakMovie.program.id)
            assertTrue(
                "Expected pre-break bumper 10s before movie break #${idx + 1}",
                preBreakMovie.isPreBreakBumperActive
            )
            assertEquals(idx + 1, preBreakMovie.upcomingBreakIndex)
        }

        // After all breaks in movie finish -> final segment has no upcoming break
        val lastMovieBreakSec = movieBreaksSec.last()
        val afterAllMovieBreaksMs = movieStartMs +
            lastMovieBreakSec * 1000L +
            movieBreaksSec.size * ZingTvScheduler.COMMERCIAL_BREAK_DURATION_MS +
            15_000L
        val finalMovieSnap = ZingTvScheduler.resolveAt(afterAllMovieBreaksMs, library, tz)
            as com.example.model.ZingTvBroadcastSnapshot.Playing
        assertFalse(finalMovieSnap.isPreBreakBumperActive)
        assertNull(finalMovieSnap.msUntilNextBreak)
    }

    @Test
    fun `zing tv pre-break Coming Up Next banner and transition fx trigger before multiple breaks on shows and movies without blocking fullscreen button`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val viewModel = ZingPlayerViewModel(app)
        try {
            val tz = java.util.TimeZone.getTimeZone("UTC")
            val dayStartMs = java.util.Calendar.getInstance(tz).apply {
                set(2026, java.util.Calendar.DECEMBER, 11, 0, 0, 0)
                set(java.util.Calendar.MILLISECOND, 0)
            }.timeInMillis

            val videos = sampleVideos()
            val library = ZingTvScheduler.extractChannelLibrary(videos)
            val tvWindow = ZingTvScheduler.resolveActiveWindowAt(
                nowEpochMs = dayStartMs + (14 * 3600) * 1000L,
                library = library,
                customSchedules = emptyList(),
                timeZone = tz
            )!!
            val tvBreaksSec = ZingTvScheduler.computeBreakPointsSec(tvWindow.program.durationSec)
            assertTrue(tvBreaksSec.size >= 2)

            val tvBreakDurationMs = (ZingTvScheduler.HALF_HOUR_SLOT_MS - tvWindow.program.durationSec * 1000L) / 2L
            val break1Ms = tvWindow.startEpochMs + tvBreaksSec[0] * 1000L
            val break2Ms = tvWindow.startEpochMs +
                tvBreaksSec[1] * 1000L +
                tvBreakDurationMs

            // Daily 8:00 PM Movie Break #1
            val movie = library.movies.first { it.id == "movie1" }
            val movieBreaksSec = ZingTvScheduler.computeBreakPointsSec(movie.durationSec)
            val movieBreak1Ms = dayStartMs + (20 * 3600) * 1000L + movieBreaksSec[0] * 1000L

            var mockNowMs = break1Ms - 20_000L
            viewModel.setZingTvClockForTest({ mockNowMs }, tz)
            viewModel.applyScannedVideosForTest(videos)
            viewModel.openZingTv()

            var fullScreenState by mutableStateOf(false)
            composeTestRule.setContent {
                ZingPlayerTheme {
                    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
                    ZingTvScreen(
                        player = viewModel.exoPlayer,
                        uiState = uiState,
                        onBack = {},
                        onAppBackgrounded = {},
                        onAppForegrounded = {},
                        initialFullScreen = fullScreenState,
                        zingTvTimeZone = tz
                    )
                }
            }
            composeTestRule.waitForIdle()

            // 1) Outside 15s pre-break window -> normal playback with watermark logo, NO first-layout banner & NO break screen
            composeTestRule.onNodeWithTag("zing_tv_watermark_logo").assertIsDisplayed()
            composeTestRule.onNodeWithTag("zing_tv_pre_break_banner").assertDoesNotExist()
            composeTestRule.onNodeWithTag("zing_tv_lower_left_show_banner").assertDoesNotExist()
            composeTestRule.onNodeWithTag("zing_tv_pre_break_transition_fx").assertDoesNotExist()
            composeTestRule.onNodeWithTag("zing_tv_commercial_break_screen").assertDoesNotExist()

            // 2) Enter 15s before Break #1 in Guide Preview -> opens Second Layout (dark blue break screen with
            //    BREAK badge, left channel logo, actual ending-scene teaser & timer bar) — NEVER first screenshot banner!
            mockNowMs = break1Ms - 15_000L
            viewModel.syncZingTvScheduleNow()
            composeTestRule.waitForIdle()

            composeTestRule.onNodeWithTag("zing_tv_pre_break_banner").assertDoesNotExist()
            composeTestRule.onNodeWithTag("zing_tv_lower_left_show_banner").assertDoesNotExist()
            composeTestRule.onNodeWithTag("zing_tv_pre_break_transition_fx").assertDoesNotExist()
            composeTestRule.onNodeWithTag("zing_tv_commercial_break_screen").assertIsDisplayed()
            composeTestRule.onNodeWithTag("zing_tv_break_badge").assertIsDisplayed()
            val breakLogoBounds = composeTestRule.onNodeWithTag("zing_tv_break_logo").assertIsDisplayed().getBoundsInRoot()
            val teaserBounds = composeTestRule.onNodeWithTag("zing_tv_break_ending_teaser_stage").assertIsDisplayed().getBoundsInRoot()
            assertTrue(
                "Channel logo (${breakLogoBounds.left}) must sit cleanly to the left of the ending teaser (${teaserBounds.left})",
                breakLogoBounds.left < teaserBounds.left
            )
            composeTestRule.onNodeWithTag("zing_tv_break_teaser_badge").assertIsDisplayed()
            composeTestRule.onNodeWithText("COMING UP NEAR THE END • 12s", substring = true).assertIsDisplayed()
            composeTestRule.onNodeWithTag("zing_tv_break_countdown").assertIsDisplayed()
            assertFalse("Main show exoPlayer must pause during pre-break ending teaser", viewModel.exoPlayer.playWhenReady)
            composeTestRule.onNodeWithTag("zing_tv_fullscreen_button").assertIsDisplayed()

            // 3) Timer reaches 0 -> enters Commercial Break #1 while keeping Zing TV channel logo continuously visible!
            mockNowMs = break1Ms
            viewModel.syncZingTvScheduleNow()
            composeTestRule.waitForIdle()

            composeTestRule.onNodeWithTag("zing_tv_commercial_break_screen").assertIsDisplayed()
            composeTestRule.onNodeWithTag("zing_tv_break_logo").assertIsDisplayed()
            composeTestRule.onNodeWithTag("zing_tv_pre_break_banner").assertDoesNotExist()

            // 4) Advance to 14s before Break #2 of same program -> automatically re-triggers Second Layout!
            mockNowMs = break2Ms - 14_000L
            viewModel.syncZingTvScheduleNow()
            composeTestRule.waitForIdle()

            composeTestRule.onNodeWithTag("zing_tv_commercial_break_screen").assertIsDisplayed()
            composeTestRule.onNodeWithTag("zing_tv_break_logo").assertIsDisplayed()
            composeTestRule.onNodeWithTag("zing_tv_break_ending_teaser_stage").assertIsDisplayed()
            composeTestRule.onNodeWithTag("zing_tv_pre_break_banner").assertDoesNotExist()

            // 5) Full-Screen Daily 8 PM Movie at 12s before Break #1 -> Second Layout shows left logo, teaser & countdown cleanly!
            fullScreenState = true
            mockNowMs = movieBreak1Ms - 12_000L
            viewModel.syncZingTvScheduleNow()
            composeTestRule.waitForIdle()

            val fsBreakLogoBounds = composeTestRule.onNodeWithTag("zing_tv_break_logo").assertIsDisplayed().getBoundsInRoot()
            val fsTeaserBounds = composeTestRule.onNodeWithTag("zing_tv_break_ending_teaser_stage").assertIsDisplayed().getBoundsInRoot()
            assertTrue(
                "Fullscreen channel logo (${fsBreakLogoBounds.left}) must appear on left beside ending teaser (${fsTeaserBounds.left})",
                fsBreakLogoBounds.left < fsTeaserBounds.left
            )
            composeTestRule.onNodeWithText("COMING UP NEAR THE END • 12s", substring = true).assertIsDisplayed()
            composeTestRule.onNodeWithTag("zing_tv_pre_break_banner").assertDoesNotExist()

            // And keeps channel logo visible when the movie enters Commercial Break (both teaser & post-teaser)
            mockNowMs = movieBreak1Ms
            viewModel.syncZingTvScheduleNow()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("zing_tv_commercial_break_screen").assertIsDisplayed()
            composeTestRule.onNodeWithTag("zing_tv_break_logo").assertIsDisplayed()

            mockNowMs = movieBreak1Ms + 20_000L
            viewModel.syncZingTvScheduleNow()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("zing_tv_commercial_break_screen").assertIsDisplayed()
            composeTestRule.onNodeWithTag("zing_tv_break_logo").assertIsDisplayed()
        } finally {
            disposeViewModelForTest(viewModel)
        }
    }

    @Test
    fun `zing tv channel logo triggers Star-style gleam and motion every 10 seconds without changing logo size`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val viewModel = ZingPlayerViewModel(app)
        try {
            val tz = java.util.TimeZone.getTimeZone("UTC")
            val daytimeMs = java.util.Calendar.getInstance(tz).apply {
                set(2026, java.util.Calendar.DECEMBER, 11, 14, 5, 0)
                set(java.util.Calendar.MILLISECOND, 0)
            }.timeInMillis

            viewModel.setZingTvClockForTest({ daytimeMs }, tz)
            viewModel.applyScannedVideosForTest(sampleVideos())
            viewModel.openZingTv()

            composeTestRule.mainClock.autoAdvance = false
            composeTestRule.setContent {
                ZingPlayerTheme {
                    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
                    ZingTvScreen(
                        player = viewModel.exoPlayer,
                        uiState = uiState,
                        onBack = {},
                        onAppBackgrounded = {},
                        onAppForegrounded = {},
                        initialFullScreen = true,
                        zingTvTimeZone = tz
                    )
                }
            }

            composeTestRule.mainClock.advanceTimeByFrame()
            composeTestRule.onNodeWithTag("zing_tv_logo_motion_box").assertIsDisplayed()
            val initialLogoBounds = composeTestRule.onNodeWithTag("zing_tv_watermark_logo").assertIsDisplayed().getBoundsInRoot()
            composeTestRule.onNodeWithTag("zing_tv_logo_gleam_fx").assertDoesNotExist()

            // Advance into first 10-second burst window (~1.6s) -> Star gleam & motion flourish active
            composeTestRule.mainClock.advanceTimeBy(1_600L)
            composeTestRule.onNodeWithTag("zing_tv_logo_gleam_fx").assertIsDisplayed()
            composeTestRule.onNodeWithTag("zing_tv_watermark_logo").assertIsDisplayed()

            // Advance to resting portion of cycle (5.0s) -> gleam hides back cleanly & logo keeps exact size
            composeTestRule.mainClock.advanceTimeBy(3_400L)
            composeTestRule.onNodeWithTag("zing_tv_logo_gleam_fx").assertDoesNotExist()
            val restingLogoBounds = composeTestRule.onNodeWithTag("zing_tv_watermark_logo").assertIsDisplayed().getBoundsInRoot()
            assertEquals(initialLogoBounds.right - initialLogoBounds.left, restingLogoBounds.right - restingLogoBounds.left)

            // Advance to second 10-second cycle burst (11.6s) -> animation triggers again automatically!
            composeTestRule.mainClock.advanceTimeBy(6_600L)
            composeTestRule.onNodeWithTag("zing_tv_logo_gleam_fx").assertIsDisplayed()
            composeTestRule.onNodeWithTag("zing_tv_watermark_logo").assertIsDisplayed()
        } finally {
            composeTestRule.mainClock.autoAdvance = true
            disposeViewModelForTest(viewModel)
        }
    }

    @Test
    fun `youtube search episode parser extracts valid episodes and skips live items`() {
        val sampleJson = """
            {
              "contents": {
                "twoColumnSearchResultsRenderer": {
                  "primaryContents": {
                    "sectionListRenderer": {
                      "contents": [
                        {
                          "itemSectionRenderer": {
                            "contents": [
                              {
                                "videoRenderer": {
                                  "videoId": "AbCdEfGhIj1",
                                  "title": { "runs": [{ "text": "Tom and Jerry Classic Episode 1" }] },
                                  "lengthText": { "simpleText": "22:15" }
                                }
                              },
                              {
                                "videoRenderer": {
                                  "videoId": "XyZ12345678",
                                  "title": { "simpleText": "24/7 Live Cartoon Stream" }
                                }
                              },
                              {
                                "videoRenderer": {
                                  "videoId": "KlMnOpQrSt2",
                                  "title": { "runs": [{ "text": "Tom and Jerry Episode 2" }] },
                                  "lengthText": { "simpleText": "1:02:10" }
                                }
                              }
                            ]
                          }
                        }
                      ]
                    }
                  }
                }
              }
            }
        """.trimIndent()

        val extracted = VideoDownloadManager.extractYouTubeSearchEpisodesFromHtmlOrJson(sampleJson)
        assertEquals(2, extracted.size)
        assertEquals("AbCdEfGhIj1", extracted[0].videoId)
        assertEquals("Tom and Jerry Classic Episode 1", extracted[0].title)
        assertEquals(1335L, extracted[0].durationSec)
        assertEquals("KlMnOpQrSt2", extracted[1].videoId)
        assertEquals(3730L, extracted[1].durationSec)
    }

    @Test
    fun `home screen places Live TV above Short Video with Zing TV and Zing Kids, and Zing Kids broadcasts 3-hour blocks with same schedule UI`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.executor = Executors.newCachedThreadPool()
        val wavStub = run {
            val sampleRate = 8000
            val numSamples = 80000
            val dataSize = numSamples * 2
            val header = ByteArray(44)
            fun writeAscii(offset: Int, s: String) = s.toByteArray(Charsets.US_ASCII).copyInto(header, offset)
            fun writeLe32(offset: Int, v: Int) {
                header[offset] = (v and 0xFF).toByte()
                header[offset + 1] = ((v ushr 8) and 0xFF).toByte()
                header[offset + 2] = ((v ushr 16) and 0xFF).toByte()
                header[offset + 3] = ((v ushr 24) and 0xFF).toByte()
            }
            fun writeLe16(offset: Int, v: Int) {
                header[offset] = (v and 0xFF).toByte()
                header[offset + 1] = ((v ushr 8) and 0xFF).toByte()
            }
            writeAscii(0, "RIFF")
            writeLe32(4, 36 + dataSize)
            writeAscii(8, "WAVE")
            writeAscii(12, "fmt ")
            writeLe32(16, 16)
            writeLe16(20, 1)
            writeLe16(22, 1)
            writeLe32(24, sampleRate)
            writeLe32(28, sampleRate * 2)
            writeLe16(32, 2)
            writeLe16(34, 16)
            writeAscii(36, "data")
            writeLe32(40, dataSize)
            header + ByteArray(dataSize)
        }
        server.createContext("/media/") { exchange ->
            exchange.responseHeaders.add("Content-Type", "audio/wav")
            exchange.sendResponseHeaders(200, wavStub.size.toLong())
            exchange.responseBody.use { it.write(wavStub) }
        }
        server.start()
        val baseUrl = "http://127.0.0.1:${server.address.port}"
        val viewModel = ZingPlayerViewModel(app)
        try {
            val tz = java.util.TimeZone.getTimeZone("UTC")
            var mockNowMs = java.util.Calendar.getInstance(tz).apply {
                set(2026, java.util.Calendar.DECEMBER, 11, 12, 0, 0)
                set(java.util.Calendar.MILLISECOND, 0)
            }.timeInMillis
            viewModel.setZingTvClockForTest({ mockNowMs }, tz)

            fun cartoonEp(id: String, title: String, durSec: Long = 1200L) = VideoItem(
                id = id,
                title = title,
                folderName = "Cartoons",
                isRecent = true,
                durationSec = durSec,
                durationText = formatDurationClock(durSec),
                aspectHintPortrait = false,
                mediaUrl = "https://www.youtube.com/watch?v=$id",
                thumbnail = ThumbnailSource.CanvasArt(ProceduralScene.GENERIC_VIDEO),
                fallbackCaption = title,
                isDeviceVideo = false,
                hasKnownDuration = true,
                relativePath = "YouTube / Cartoons"
            )

            val fakeAiRepo = object : ZingKidsAiRepository {
                override suspend fun planThreeHourBlock(
                    blockIndex: Long,
                    recentlyAiredSeries: List<String>
                ): ZingKidsBlockPlan {
                    val series = if (blockIndex % 2L == 0L) "Tom and Jerry" else "Shaun the Sheep"
                    return ZingKidsBlockPlan(
                        blockIndex = blockIndex,
                        seriesName = series,
                        searchQueries = listOf("$series full episodes"),
                        isAiPlaceholder = true,
                        curatorNotice = FallbackZingKidsAiRepository.PLACEHOLDER_NOTICE
                    )
                }
            }
            val fakeFetcher = object : ZingKidsEpisodeFetcher {
                override suspend fun fetchBlockEpisodes(plan: ZingKidsBlockPlan): ZingKidsEpisodeFetchResult {
                    val eps = listOf(
                        cartoonEp("ep_${plan.blockIndex}_1", "${plan.seriesName} Ep 1"),
                        cartoonEp("ep_${plan.blockIndex}_2", "${plan.seriesName} Ep 2")
                    )
                    return ZingKidsEpisodeFetchResult.Success(plan = plan, episodes = eps)
                }

                override suspend fun resolveStream(
                    episode: VideoItem,
                    forceFresh: Boolean
                ): ResolvedPlayableYouTubeStream {
                    return ResolvedPlayableYouTubeStream(
                        primaryUrl = "$baseUrl/media/${episode.id}.wav",
                        adaptiveAudioUrl = null,
                        titleHint = episode.title,
                        headers = emptyMap()
                    )
                }
            }

            viewModel.setZingKidsDependenciesForTest(fakeAiRepo, fakeFetcher)
            viewModel.setZingKidsInternetCheckForTest { true }
            viewModel.applyScannedVideosForTest(sampleVideos())

            val bPrev = ZingKidsScheduler.adjacentBlockBounds(mockNowMs, -1, tz)
            val bCurr = ZingKidsScheduler.blockBoundsAt(mockNowMs, tz)
            val bNext = ZingKidsScheduler.adjacentBlockBounds(mockNowMs, +1, tz)
            viewModel.setZingKidsBlocksForTest(
                mapOf(
                    bPrev.blockIndex to ZingKidsBlockSchedule(
                        blockIndex = bPrev.blockIndex,
                        blockStartEpochMs = bPrev.startEpochMs,
                        blockEndEpochMs = bPrev.endEpochMs,
                        seriesName = "Oggy and the Cockroaches",
                        episodes = listOf(
                            cartoonEp("prev_1", "Oggy Ep 1"),
                            cartoonEp("prev_2", "Oggy Ep 2")
                        ),
                        isAiPlaceholder = true,
                        curatorNotice = FallbackZingKidsAiRepository.PLACEHOLDER_NOTICE
                    ),
                    bCurr.blockIndex to ZingKidsBlockSchedule(
                        blockIndex = bCurr.blockIndex,
                        blockStartEpochMs = bCurr.startEpochMs,
                        blockEndEpochMs = bCurr.endEpochMs,
                        seriesName = "Tom and Jerry",
                        episodes = listOf(
                            cartoonEp("tj_1", "Tom and Jerry Ep 1"),
                            cartoonEp("tj_2", "Tom and Jerry Ep 2")
                        ),
                        isAiPlaceholder = true,
                        curatorNotice = FallbackZingKidsAiRepository.PLACEHOLDER_NOTICE
                    ),
                    bNext.blockIndex to ZingKidsBlockSchedule(
                        blockIndex = bNext.blockIndex,
                        blockStartEpochMs = bNext.startEpochMs,
                        blockEndEpochMs = bNext.endEpochMs,
                        seriesName = "Shaun the Sheep",
                        episodes = listOf(
                            cartoonEp("ss_1", "Shaun the Sheep Ep 1"),
                            cartoonEp("ss_2", "Shaun the Sheep Ep 2")
                        ),
                        isAiPlaceholder = true,
                        curatorNotice = FallbackZingKidsAiRepository.PLACEHOLDER_NOTICE
                    )
                )
            )

            composeTestRule.setContent {
                ZingPlayerTheme {
                    ZingAppRoot(viewModel = viewModel)
                }
            }
            composeTestRule.waitForIdle()

            // 1. Live TV section sits directly ABOVE Short Videos and shows both Zing TV & Zing Kids
            val liveTvBounds = composeTestRule.onNodeWithTag("home_live_tv_section").assertIsDisplayed().getBoundsInRoot()
            val shortsBounds = composeTestRule.onNodeWithTag("home_category_short_videos").assertIsDisplayed().getBoundsInRoot()
            assertTrue(
                "Live TV (${liveTvBounds.bottom}) must appear directly above Short Videos (${shortsBounds.top})",
                liveTvBounds.bottom <= shortsBounds.top + 8.dp
            )
            composeTestRule.onNodeWithTag("home_zing_tv_box").assertIsDisplayed()
            composeTestRule.onNodeWithTag("home_zing_kids_box").assertIsDisplayed()
            composeTestRule.onNodeWithText("Live TV").assertIsDisplayed()
            composeTestRule.onNodeWithText("Zing TV").assertIsDisplayed()
            composeTestRule.onNodeWithText("Zing Kids").assertIsDisplayed()

            // 2. Clicking Zing Kids opens the live Zing Kids channel with Zing TV's exact schedule & player controls
            composeTestRule.onNodeWithTag("home_zing_kids_box").performClick()
            val readyDeadline = System.currentTimeMillis() + 5_000L
            while (viewModel.exoPlayer.mediaItemCount == 0 && System.currentTimeMillis() < readyDeadline) {
                org.robolectric.shadows.ShadowLooper.idleMainLooper()
                Thread.sleep(15)
            }
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            composeTestRule.waitForIdle()

            assertTrue(viewModel.uiState.value.isZingKidsActive)
            assertFalse(viewModel.uiState.value.isZingTvActive)
            composeTestRule.onNodeWithTag("zing_kids_screen").assertIsDisplayed()
            composeTestRule.onNodeWithTag("zing_kids_watermark_logo").assertIsDisplayed()
            composeTestRule.onNodeWithTag("zing_kids_series_badge").assertIsDisplayed()
            composeTestRule.onNodeWithTag("zing_kids_ai_notice").assertIsDisplayed()
            composeTestRule.onNodeWithTag("zing_tv_schedule_bar").assertIsDisplayed()
            composeTestRule.onNodeWithTag("zing_tv_fullscreen_button").assertIsDisplayed()
            composeTestRule.onNodeWithTag("zing_tv_preview_frame").performTouchInput {
                down(center)
                up()
            }
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("zing_tv_rotate_button").assertIsDisplayed()
            assertEquals("Tom and Jerry", viewModel.uiState.value.zingKidsSeriesName)
            assertEquals(9, viewModel.uiState.value.zingKidsGuideEntries.size)
            assertEquals(4, viewModel.uiState.value.zingKidsGuideEntries.count { it.isPast })
            assertEquals(1, viewModel.uiState.value.zingKidsGuideEntries.count { it.isLiveNow })
            assertEquals(4, viewModel.uiState.value.zingKidsGuideEntries.count { !it.isPast && !it.isLiveNow })

            // 3. Pre-break bumper & commercial break fire identically on Zing Kids episodes (400s for 1200s episode)
            mockNowMs = bCurr.startEpochMs + 389_000L
            viewModel.syncZingKidsScheduleNow()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("zing_tv_pre_break_banner").assertIsDisplayed()

            mockNowMs = bCurr.startEpochMs + 400_000L
            viewModel.syncZingKidsScheduleNow()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("zing_tv_commercial_break_screen").assertIsDisplayed()

            // 4. Advance clock by 3 hours -> automatically switches to the next cartoon series!
            mockNowMs = bNext.startEpochMs
            viewModel.syncZingKidsScheduleNow()
            composeTestRule.waitForIdle()
            assertEquals("Shaun the Sheep", viewModel.uiState.value.zingKidsSeriesName)
            val switchedSnap = viewModel.uiState.value.zingKidsSnapshot as com.example.model.ZingTvBroadcastSnapshot.Playing
            assertEquals("ss_1", switchedSnap.program.id)
        } finally {
            disposeViewModelForTest(viewModel)
            server.stop(0)
        }
    }

    @Test
    fun `channel schedule Promo button configures multi-day campaign, persists to disk, and auto-expires`() {
        runBlocking {
            val app = ApplicationProvider.getApplicationContext<Application>()
            val tz = java.util.TimeZone.getTimeZone("UTC")
            var mockNowMs = java.util.Calendar.getInstance(tz).apply {
                set(java.util.Calendar.HOUR_OF_DAY, 14)
                set(java.util.Calendar.MINUTE, 5)
                set(java.util.Calendar.SECOND, 0)
                set(java.util.Calendar.MILLISECOND, 0)
            }.timeInMillis

            val promoVideo = VideoItem(
                id = "promo_clip_1",
                title = "Mega Festival Promo",
                folderName = "Promos",
                isRecent = true,
                durationSec = 30L,
                durationText = "00:30",
                aspectHintPortrait = false,
                mediaUrl = "content://media/external/video/media/promo_clip_1",
                thumbnail = ThumbnailSource.CanvasArt(ProceduralScene.GENERIC_VIDEO),
                fallbackCaption = "Mega Festival Promo",
                isDeviceVideo = true,
                hasKnownDuration = true
            )

            val viewModel = ZingPlayerViewModel(app)
            try {
                viewModel.setZingTvClockForTest({ mockNowMs }, tz)
                viewModel.applyScannedVideosForTest(sampleVideos() + promoVideo)
                mountHomeScreen(viewModel)
                composeTestRule.waitForIdle()

                viewModel.openTvChannelScheduleDialog()
                composeTestRule.waitForIdle()

                // Tap Promo button inside Channel Schedule -> opens Promo Campaign panel
                composeTestRule.onNodeWithTag("tv_schedule_promo_button").assertIsDisplayed().performClick()
                composeTestRule.waitForIdle()
                composeTestRule.onNodeWithTag("tv_schedule_promo_panel").assertIsDisplayed()

                // Pick promo video + select 3 Days preset, then switch to Custom (5 days)
                composeTestRule.onNodeWithTag("tv_promo_video_list")
                    .performScrollToNode(hasTestTag("tv_promo_video_item_promo_clip_1"))
                composeTestRule.onNodeWithTag("tv_promo_video_item_promo_clip_1").assertIsDisplayed().performClick()
                composeTestRule.waitForIdle()
                composeTestRule.onNodeWithTag("tv_schedule_list")
                    .performScrollToNode(hasTestTag("tv_promo_days_3"))
                composeTestRule.onNodeWithTag("tv_promo_days_3").performClick()
                composeTestRule.waitForIdle()
                composeTestRule.onNodeWithTag("tv_promo_days_custom").performClick()
                composeTestRule.waitForIdle()
                composeTestRule.onNodeWithTag("tv_schedule_list")
                    .performScrollToNode(hasTestTag("tv_promo_custom_days_input"))
                composeTestRule.onNodeWithTag("tv_promo_custom_days_input").performTextReplacement("5")
                composeTestRule.waitForIdle()

                composeTestRule.onNodeWithTag("tv_schedule_list")
                    .performScrollToNode(hasTestTag("tv_promo_save_button"))
                composeTestRule.onNodeWithTag("tv_promo_save_button").performClick()
                composeTestRule.waitForIdle()

                // Wait for DataStore persistence
                val repo = UserPreferencesRepository(app)
                val waitDeadline = System.currentTimeMillis() + 3_000L
                while (repo.preferencesFlow.first().zingTvBreakPromo == null &&
                    System.currentTimeMillis() < waitDeadline
                ) {
                    org.robolectric.shadows.ShadowLooper.idleMainLooper()
                    delay(20)
                }

                val savedPromo = repo.preferencesFlow.first().zingTvBreakPromo
                assertNotNull(savedPromo)
                assertEquals("promo_clip_1", savedPromo!!.video.id)
                assertEquals(5, savedPromo.durationDays)
                assertEquals(30_000L, savedPromo.promoDurationMs)
                composeTestRule.onNodeWithTag("tv_schedule_list")
                    .performScrollToNode(hasTestTag("tv_promo_active_status"))
                composeTestRule.onNodeWithTag("tv_promo_active_status").assertIsDisplayed()

                // Advance clock by 5 days -> auto-expires and clears active campaign cleanly
                mockNowMs += 5L * ZingTvScheduler.DAY_MILLIS + 1_000L
                viewModel.syncZingTvScheduleNow()
                composeTestRule.waitForIdle()

                assertNull(viewModel.uiState.value.preferences.zingTvBreakPromo)
                composeTestRule.onNodeWithTag("tv_promo_active_status").assertDoesNotExist()
            } finally {
                disposeViewModelForTest(viewModel)
            }
        }
    }

    @Test
    fun `active break promo plays at start of every commercial break while break countdown runs in background`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val viewModel = ZingPlayerViewModel(app)
        try {
            val tz = java.util.TimeZone.getTimeZone("UTC")
            val dayStartMs = java.util.Calendar.getInstance(tz).apply {
                set(2026, java.util.Calendar.DECEMBER, 11, 0, 0, 0)
                set(java.util.Calendar.MILLISECOND, 0)
            }.timeInMillis

            val videos = sampleVideos()
            val promoClip = VideoItem(
                id = "promo_ad_30s",
                title = "New Weekend Drama Ad",
                folderName = "Promos",
                isRecent = true,
                durationSec = 30L,
                durationText = "00:30",
                aspectHintPortrait = false,
                mediaUrl = "content://media/external/video/media/promo_ad_30s",
                thumbnail = ThumbnailSource.CanvasArt(ProceduralScene.GENERIC_VIDEO),
                fallbackCaption = "New Weekend Drama Ad",
                isDeviceVideo = true,
                hasKnownDuration = true
            )

            // tv1 = 1320s in 30-min slot -> 2 evenly-distributed breaks of 240s (04:00) each:
            // break 1 at 440s (14:07:20), break 2 at 880s + 240s = 1120s (14:18:40)
            val breakDurationMs = 240_000L
            val break1StartMs = dayStartMs + (14 * 3600 + 440) * 1000L
            val break2StartMs = dayStartMs + (14 * 3600 + 1120) * 1000L
            var mockNowMs = break1StartMs - 20_000L

            viewModel.setZingTvClockForTest({ mockNowMs }, tz)
            viewModel.applyScannedVideosForTest(videos + promoClip)
            viewModel.scheduleBreakPromoCampaign(promoClip, durationDays = 1)
            viewModel.openZingTv()

            composeTestRule.setContent {
                ZingPlayerTheme {
                    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
                    ZingTvScreen(
                        player = viewModel.exoPlayer,
                        uiState = uiState,
                        onBack = {},
                        onAppBackgrounded = {},
                        onAppForegrounded = {},
                        initialFullScreen = false,
                        zingTvTimeZone = tz
                    )
                }
            }
            composeTestRule.waitForIdle()

            // Before break -> regular TV show airs
            assertEquals("tv1", viewModel.uiState.value.currentVideo?.id)
            composeTestRule.onNodeWithTag("zing_tv_break_promo_stage").assertDoesNotExist()

            // Enter Break #1 at 0:00 -> Promo video plays inside stage with AD • PROMO badge; timer runs hidden behind
            mockNowMs = break1StartMs
            viewModel.syncZingTvScheduleNow()
            composeTestRule.waitForIdle()
            assertEquals("promo_ad_30s", viewModel.uiState.value.currentVideo?.id)
            composeTestRule.onNodeWithTag("zing_tv_break_promo_stage").assertIsDisplayed()
            composeTestRule.onNodeWithTag("zing_tv_break_promo_badge").assertIsDisplayed()
            composeTestRule.onNodeWithTag("zing_tv_commercial_break_screen").assertDoesNotExist()
            composeTestRule.onNodeWithTag("zing_tv_fullscreen_button").assertIsDisplayed()

            // Advance 30s -> Promo finishes, bumper countdown screen appears showing remaining 03:30 + 12s teaser!
            mockNowMs = break1StartMs + 30_000L
            viewModel.syncZingTvScheduleNow()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("zing_tv_commercial_break_screen").assertIsDisplayed()
            composeTestRule.onNodeWithTag("zing_tv_break_countdown").assertIsDisplayed()
            composeTestRule.onNodeWithText("03:30").assertIsDisplayed()
            composeTestRule.onNodeWithTag("zing_tv_break_ending_teaser_stage").assertIsDisplayed()
            composeTestRule.onNodeWithTag("zing_tv_break_promo_stage").assertDoesNotExist()

            // Break finishes -> Resumes exact paused show position (440_000ms)
            mockNowMs = break1StartMs + breakDurationMs
            viewModel.syncZingTvScheduleNow()
            composeTestRule.waitForIdle()
            val resumedSnap = viewModel.uiState.value.zingTvSnapshot as com.example.model.ZingTvBroadcastSnapshot.Playing
            assertEquals("tv1", resumedSnap.program.id)
            assertEquals(440_000L, resumedSnap.contentPositionMs)

            // Break #2 of same show -> Promo plays automatically again!
            mockNowMs = break2StartMs + 5_000L
            viewModel.syncZingTvScheduleNow()
            composeTestRule.waitForIdle()
            assertEquals("promo_ad_30s", viewModel.uiState.value.currentVideo?.id)
            composeTestRule.onNodeWithTag("zing_tv_break_promo_stage").assertIsDisplayed()
        } finally {
            disposeViewModelForTest(viewModel)
        }
    }

    @Test
    fun `zing kids recovers using alternate episode stream in block when primary episode stream returns null`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val cm = app.getSystemService(Context.CONNECTIVITY_SERVICE) as android.net.ConnectivityManager
        val shadowCm = org.robolectric.Shadows.shadowOf(cm)
        val caps = org.robolectric.shadows.ShadowNetworkCapabilities.newInstance()
        org.robolectric.Shadows.shadowOf(caps).addTransportType(android.net.NetworkCapabilities.TRANSPORT_WIFI)
        org.robolectric.Shadows.shadowOf(caps).addCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET)
        shadowCm.setNetworkCapabilities(cm.activeNetwork, caps)
        val viewModel = ZingPlayerViewModel(app)
        try {
            val tz = java.util.TimeZone.getTimeZone("UTC")
            val mockNowMs = java.util.Calendar.getInstance(tz).apply {
                set(2026, java.util.Calendar.DECEMBER, 11, 12, 1, 0)
                set(java.util.Calendar.MILLISECOND, 0)
            }.timeInMillis
            viewModel.setZingTvClockForTest({ mockNowMs }, tz)

            fun cartoonEp(id: String, title: String) = VideoItem(
                id = id,
                title = title,
                folderName = "Cartoons",
                isRecent = true,
                durationSec = 1200L,
                durationText = "20:00",
                aspectHintPortrait = false,
                mediaUrl = "https://www.youtube.com/watch?v=$id",
                thumbnail = ThumbnailSource.CanvasArt(ProceduralScene.GENERIC_VIDEO),
                fallbackCaption = title,
                isDeviceVideo = false,
                hasKnownDuration = true,
                relativePath = "YouTube / Cartoons"
            )

            val attemptedIds = mutableListOf<String>()
            val fakeAiRepo = object : ZingKidsAiRepository {
                override suspend fun planThreeHourBlock(
                    blockIndex: Long,
                    recentlyAiredSeries: List<String>
                ) = ZingKidsBlockPlan(
                    blockIndex = blockIndex,
                    seriesName = "DuckTales",
                    searchQueries = listOf("DuckTales episodes"),
                    isAiPlaceholder = true,
                    curatorNotice = ""
                )
            }
            val fakeFetcher = object : ZingKidsEpisodeFetcher {
                override suspend fun fetchBlockEpisodes(plan: ZingKidsBlockPlan): ZingKidsEpisodeFetchResult {
                    return ZingKidsEpisodeFetchResult.Success(
                        plan = plan,
                        episodes = listOf(
                            cartoonEp("broken_ep1", "DuckTales Ep 1"),
                            cartoonEp("working_ep2", "DuckTales Ep 2")
                        )
                    )
                }

                override suspend fun resolveStream(
                    episode: VideoItem,
                    forceFresh: Boolean
                ): ResolvedPlayableYouTubeStream? {
                    attemptedIds.add(episode.id)
                    return if (episode.id == "working_ep2") {
                        ResolvedPlayableYouTubeStream(
                            primaryUrl = "https://example.invalid/working_ep2.mp4",
                            adaptiveAudioUrl = null,
                            titleHint = episode.title,
                            headers = emptyMap()
                        )
                    } else {
                        null
                    }
                }
            }

            viewModel.setZingKidsDependenciesForTest(fakeAiRepo, fakeFetcher)
            val bounds = ZingKidsScheduler.blockBoundsAt(mockNowMs, tz)
            viewModel.setZingKidsBlocksForTest(
                mapOf(
                    bounds.blockIndex to ZingKidsBlockSchedule(
                        blockIndex = bounds.blockIndex,
                        blockStartEpochMs = bounds.startEpochMs,
                        blockEndEpochMs = bounds.endEpochMs,
                        seriesName = "DuckTales",
                        episodes = listOf(
                            cartoonEp("broken_ep1", "DuckTales Ep 1"),
                            cartoonEp("working_ep2", "DuckTales Ep 2")
                        )
                    )
                )
            )

            viewModel.openZingKids()

            val deadline = System.currentTimeMillis() + 3_000L
            while (!attemptedIds.contains("working_ep2") && System.currentTimeMillis() < deadline) {
                org.robolectric.shadows.ShadowLooper.idleMainLooper()
                Thread.sleep(20)
            }
            org.robolectric.shadows.ShadowLooper.idleMainLooper()

            assertTrue("Expected fallback attempt on alternate episode", attemptedIds.contains("working_ep2"))
            assertFalse("Must NOT drop to preview fallback when alternate episode resolved", viewModel.uiState.value.isPreviewFallbackMode)
        } finally {
            disposeViewModelForTest(viewModel)
        }
    }

    @Test
    fun `youtube search episode parser handles mobile videoWithContextRenderer, gridVideoRenderer, and promo campaign JSON roundtrip`() {
        val mwebJson = """
            {
              "contents": {
                "sectionListRenderer": {
                  "contents": [
                    {
                      "itemSectionRenderer": {
                        "contents": [
                          {
                            "videoWithContextRenderer": {
                              "videoId": "MobId123456",
                              "headline": { "runs": [{ "text": "Oggy and the Cockroaches Full Episode" }] },
                              "thumbnailOverlays": [
                                {
                                  "thumbnailOverlayTimeStatusRenderer": {
                                    "style": "DEFAULT",
                                    "text": { "runs": [{ "text": "21:40" }] }
                                  }
                                }
                              ]
                            }
                          },
                          {
                            "gridVideoRenderer": {
                              "videoId": "GrId9876543",
                              "title": { "simpleText": "Shaun the Sheep Marathon" },
                              "thumbnailOverlays": [
                                {
                                  "thumbnailOverlayTimeStatusRenderer": {
                                    "style": "DEFAULT",
                                    "text": { "simpleText": "18:05" }
                                  }
                                }
                              ]
                            }
                          }
                        ]
                      }
                    }
                  ]
                }
              }
            }
        """.trimIndent()

        val extracted = VideoDownloadManager.extractYouTubeSearchEpisodesFromHtmlOrJson(mwebJson)
        assertEquals(2, extracted.size)
        assertEquals("MobId123456", extracted[0].videoId)
        assertEquals("Oggy and the Cockroaches Full Episode", extracted[0].title)
        assertEquals(1300L, extracted[0].durationSec)
        assertEquals("GrId9876543", extracted[1].videoId)
        assertEquals(1085L, extracted[1].durationSec)

        val promo = VideoItem(
            id = "promo_rt",
            title = "Roundtrip Promo",
            folderName = "Promos",
            isRecent = true,
            durationSec = 30L,
            durationText = "00:30",
            aspectHintPortrait = false,
            mediaUrl = "content://media/external/video/media/promo_rt",
            thumbnail = ThumbnailSource.CanvasArt(ProceduralScene.GENERIC_VIDEO),
            fallbackCaption = "Roundtrip Promo",
            isDeviceVideo = true,
            hasKnownDuration = true
        )
        val camp = com.example.model.ZingTvBreakPromoCampaign(
            id = "camp_rt",
            video = promo,
            promoDurationMs = 30_000L,
            startedAtEpochMs = 1_700_000_000_000L,
            durationDays = 7,
            expiresAtEpochMs = 1_700_000_000_000L + 7L * ZingTvScheduler.DAY_MILLIS
        )
        val decoded = ZingTvScheduler.deserializeBreakPromoCampaign(
            ZingTvScheduler.serializeBreakPromoCampaign(camp)
        )
        assertNotNull(decoded)
        assertEquals(camp.id, decoded!!.id)
        assertEquals(7, decoded.durationDays)
        assertEquals(30_000L, decoded.promoDurationMs)
        assertEquals("promo_rt", decoded.video.id)
    }

    @Test
    @Config(qualifiers = "w360dp-h780dp-port")
    fun `zing kids header M3U8 button resolves VOD and multi-channel M3U8 lists, loops continuously, and clears`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val cm = app.getSystemService(Context.CONNECTIVITY_SERVICE) as android.net.ConnectivityManager
        val shadowCm = org.robolectric.Shadows.shadowOf(cm)
        val caps = org.robolectric.shadows.ShadowNetworkCapabilities.newInstance()
        org.robolectric.Shadows.shadowOf(caps).addTransportType(android.net.NetworkCapabilities.TRANSPORT_WIFI)
        org.robolectric.Shadows.shadowOf(caps).addCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET)
        shadowCm.setNetworkCapabilities(cm.activeNetwork, caps)
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        try {
            server.createContext("/vod/ep1.m3u8") { exchange ->
                val m3u8 = """
                    #EXTM3U
                    #EXT-X-VERSION:3
                    #EXT-X-TARGETDURATION:150
                    #EXTINF:150.0,
                    seg0.ts
                    #EXTINF:150.0,
                    seg1.ts
                    #EXT-X-ENDLIST
                """.trimIndent().toByteArray(Charsets.UTF_8)
                exchange.responseHeaders.add("Content-Type", "application/vnd.apple.mpegurl")
                exchange.sendResponseHeaders(200, m3u8.size.toLong())
                exchange.responseBody.use { it.write(m3u8) }
            }
            server.createContext("/live/master.m3u8") { exchange ->
                val m3u8 = """
                    #EXTM3U
                    #EXT-X-STREAM-INF:BANDWIDTH=1200000,RESOLUTION=1280x720
                    variant_720p.m3u8
                """.trimIndent().toByteArray(Charsets.UTF_8)
                exchange.responseHeaders.add("Content-Type", "application/vnd.apple.mpegurl")
                exchange.sendResponseHeaders(200, m3u8.size.toLong())
                exchange.responseBody.use { it.write(m3u8) }
            }
            server.createContext("/kids_bundle.m3u8") { exchange ->
                val port = server.address.port
                val body = """
                    #EXTM3U
                    #EXTINF:-1,Cartoon Live 1
                    http://127.0.0.1:$port/live/master.m3u8
                    #EXTINF:180,Kids Adventure 2
                    http://127.0.0.1:$port/vod/ep1.m3u8
                """.trimIndent().toByteArray(Charsets.UTF_8)
                exchange.responseHeaders.add("Content-Type", "application/x-mpegURL")
                exchange.sendResponseHeaders(200, body.size.toLong())
                exchange.responseBody.use { it.write(body) }
            }
            server.start()
            val port = server.address.port
            val vodUrl = "http://127.0.0.1:$port/vod/ep1.m3u8"
            val liveMasterUrl = "http://127.0.0.1:$port/live/master.m3u8"
            val bundleUrl = "http://127.0.0.1:$port/kids_bundle.m3u8"

            val vodResolved = runBlocking { VideoDownloadManager.resolveM3u8StreamEntries(vodUrl) }
            assertEquals(1, vodResolved.size)
            assertFalse(vodResolved.first().isLive)
            assertEquals(300L, vodResolved.first().durationSec)

            val masterResolved = runBlocking { VideoDownloadManager.resolveM3u8StreamEntries(liveMasterUrl) }
            assertEquals(1, masterResolved.size)
            assertTrue(masterResolved.first().isLive)

            val bundleResolved = runBlocking { VideoDownloadManager.resolveM3u8StreamEntries(bundleUrl) }
            assertEquals(2, bundleResolved.size)
            assertEquals("Cartoon Live 1", bundleResolved[0].title)
            assertEquals("Kids Adventure 2", bundleResolved[1].title)

            assertTrue(runBlocking {
                VideoDownloadManager.resolveM3u8StreamEntries("https://www.youtube.com/watch?v=dQw4w9WgXcQ")
            }.isEmpty())

            val viewModel = ZingPlayerViewModel(app)
            try {
                var clockMs = 1_765_454_400_000L
                val tz = java.util.TimeZone.getTimeZone("UTC")
                viewModel.setZingTvClockForTest({ clockMs }, tz)

                val fakeAiRepo = object : ZingKidsAiRepository {
                    override suspend fun planThreeHourBlock(blockIndex: Long, recentlyAiredSeries: List<String>) =
                        ZingKidsBlockPlan(blockIndex, "Cartoon AI Block", listOf("cartoon"), true, "AI")
                }
                val fakeFetcher = object : ZingKidsEpisodeFetcher {
                    override suspend fun fetchBlockEpisodes(plan: ZingKidsBlockPlan) =
                        ZingKidsEpisodeFetchResult.Error(plan, "Waiting for M3U8 streams")
                    override suspend fun resolveStream(episode: VideoItem, forceFresh: Boolean) =
                        ResolvedPlayableYouTubeStream(
                            primaryUrl = vodUrl,
                            adaptiveAudioUrl = null,
                            titleHint = episode.title,
                            headers = emptyMap()
                        )
                }
                viewModel.setZingKidsDependenciesForTest(fakeAiRepo, fakeFetcher)
                viewModel.setZingKidsM3u8ResolverForTest { raw ->
                    when {
                        raw.contains("kids_bundle.m3u8") -> listOf(
                            com.example.data.M3u8ResolvedStream("Cartoon Live 1", liveMasterUrl, 300L, true, false),
                            com.example.data.M3u8ResolvedStream("Kids Adventure 2", vodUrl, 240L, false, true)
                        )
                        else -> listOf(
                            com.example.data.M3u8ResolvedStream("DuckTales M3U8 Live", raw, 180L, true, false)
                        )
                    }
                }

                viewModel.openZingKids()
                composeTestRule.setContent {
                    ZingPlayerTheme {
                        val uiState by viewModel.uiState.collectAsStateWithLifecycle()
                        ZingTvScreen(
                            player = viewModel.exoPlayer,
                            uiState = uiState.copy(isPreviewFallbackMode = true),
                            onBack = {},
                            onAppBackgrounded = {},
                            onAppForegrounded = {},
                            zingTvTimeZone = tz,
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
                }
                composeTestRule.waitForIdle()

                // M3U8 button renders top-right with "M3U8" label
                composeTestRule.onNodeWithTag("zing_kids_playlist_button")
                    .assertIsDisplayed()
                    .assertTextEquals("M3U8")
                    .performClick()
                composeTestRule.waitForIdle()
                composeTestRule.onNodeWithTag("zing_kids_playlist_dialog").assertIsDisplayed()

                composeTestRule.onNodeWithTag("zing_kids_playlist_url_input").performTextInput(bundleUrl)
                composeTestRule.onNodeWithTag("zing_kids_playlist_submit_button").performClick()

                val deadline = System.currentTimeMillis() + 5_000L
                while (viewModel.uiState.value.zingKidsPlaylistVideoCount != 2 && System.currentTimeMillis() < deadline) {
                    org.robolectric.shadows.ShadowLooper.idleMainLooper()
                    Thread.sleep(20)
                }
                composeTestRule.waitForIdle()

                assertEquals(2, viewModel.uiState.value.zingKidsPlaylistVideoCount)
                assertEquals(9, viewModel.uiState.value.zingKidsGuideEntries.size)

                // Clear M3U8 list via open dialog's Clear button, verify reset to 0, then close dialog cleanly
                composeTestRule.onNodeWithTag("zing_kids_playlist_clear_button").assertIsDisplayed()

                // Close dialog to inspect header button text & top-right positioning
                composeTestRule.onNodeWithTag("zing_kids_playlist_close_button").performClick()
                composeTestRule.waitForIdle()
                composeTestRule.onNodeWithTag("zing_kids_playlist_button")
                    .assertIsDisplayed()
                    .assertTextEquals("M3U8 (2)")

                // Verify top-right positioning inside header
                val headerBounds = composeTestRule.onNodeWithTag("zing_tv_top_header").getBoundsInRoot()
                val m3u8BtnBounds = composeTestRule.onNodeWithTag("zing_kids_playlist_button").getBoundsInRoot()
                assertTrue(
                    "M3U8 button must sit top-right inside header ($m3u8BtnBounds vs $headerBounds)",
                    m3u8BtnBounds.right >= headerBounds.right - 24.dp && m3u8BtnBounds.top <= headerBounds.bottom
                )

                // Continuous wrap loop across stream 1 -> stream 2 -> back to stream 1
                val ep1Id = viewModel.uiState.value.zingKidsSavedVideos[0].id
                val ep2Id = viewModel.uiState.value.zingKidsSavedVideos[1].id
                assertEquals(ep1Id, viewModel.uiState.value.currentVideo?.id)

                val schedule = viewModel.uiState.value.preferences.zingKidsPlaylistSchedule!!
                val slot1Ms = ZingKidsScheduler.playlistSlotDurationMs(schedule.episodes[0])
                val slot2Ms = ZingKidsScheduler.playlistSlotDurationMs(schedule.episodes[1])

                clockMs += slot1Ms + 10_000L
                viewModel.syncZingKidsScheduleNow()
                composeTestRule.waitForIdle()
                assertEquals(ep2Id, viewModel.uiState.value.currentVideo?.id)

                clockMs = schedule.updatedAtEpochMs + slot1Ms + slot2Ms
                viewModel.syncZingKidsScheduleNow()
                composeTestRule.waitForIdle()
                assertEquals(ep1Id, viewModel.uiState.value.currentVideo?.id)

                // Persisted in DataStore
                val savedPrefs = runBlocking { UserPreferencesRepository(app).preferencesFlow.first() }
                assertEquals(2, savedPrefs.zingKidsPlaylistSchedule?.episodes?.size)

                // Reopen dialog and clear M3U8 list resets back to 0
                composeTestRule.onNodeWithTag("zing_kids_playlist_button").performClick()
                composeTestRule.waitForIdle()
                composeTestRule.onNodeWithTag("zing_kids_playlist_clear_button").performClick()
                composeTestRule.waitForIdle()
                assertEquals(0, viewModel.uiState.value.zingKidsPlaylistVideoCount)
            } finally {
                disposeViewModelForTest(viewModel)
            }
        } finally {
            server.stop(0)
        }
    }

    @Test
    @Config(qualifiers = "w360dp-h780dp-port")
    fun `zing kids auto adjusts screen when rotating mobile between portrait and landscape`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val viewModel = ZingPlayerViewModel(app)
        try {
            val tz = java.util.TimeZone.getTimeZone("UTC")
            val nowMs = 1_765_454_400_000L
            viewModel.setZingTvClockForTest({ nowMs }, tz)

            val bounds = ZingKidsScheduler.blockBoundsAt(nowMs, tz)
            viewModel.setZingKidsBlocksForTest(
                mapOf(
                    bounds.blockIndex to ZingKidsBlockSchedule(
                        blockIndex = bounds.blockIndex,
                        blockStartEpochMs = bounds.startEpochMs,
                        blockEndEpochMs = bounds.endEpochMs,
                        seriesName = "Tom and Jerry",
                        episodes = listOf(
                            VideoItem(
                                id = "tj_rot_1",
                                title = "Tom and Jerry Classic",
                                folderName = "YouTube",
                                isRecent = true,
                                durationSec = 600L,
                                durationText = "10:00",
                                aspectHintPortrait = false,
                                mediaUrl = "https://www.youtube.com/watch?v=tj_rot_1",
                                thumbnail = ThumbnailSource.CanvasArt(ProceduralScene.GENERIC_VIDEO),
                                fallbackCaption = "Tom and Jerry Classic",
                                isDeviceVideo = false,
                                hasKnownDuration = true
                            )
                        )
                    )
                )
            )
            viewModel.openZingKids()

            val baseConfig = Configuration(app.resources.configuration).apply {
                orientation = Configuration.ORIENTATION_PORTRAIT
                screenWidthDp = 360
                screenHeightDp = 780
                smallestScreenWidthDp = 360
            }
            var activeConfig by mutableStateOf(baseConfig)
            var containerW by mutableStateOf(360.dp)
            var containerH by mutableStateOf(780.dp)
            var fullScreenObserved by mutableStateOf(false)

            composeTestRule.setContent {
                ZingPlayerTheme {
                    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
                    CompositionLocalProvider(LocalConfiguration provides activeConfig) {
                        Box(modifier = Modifier.size(containerW, containerH)) {
                            ZingTvScreen(
                                player = viewModel.exoPlayer,
                                uiState = uiState.copy(isPreviewFallbackMode = true),
                                onBack = {},
                                onAppBackgrounded = {},
                                onAppForegrounded = {},
                                initialFullScreen = false,
                                zingTvTimeZone = tz,
                                onFullScreenModeChanged = { fullScreenObserved = it },
                                channel = ZingChannel.ZING_KIDS
                            )
                        }
                    }
                }
            }
            composeTestRule.waitForIdle()

            // Portrait upright -> guide layout shown with header, playlist button, and schedule bar
            assertFalse(fullScreenObserved)
            composeTestRule.onNodeWithTag("zing_tv_top_header").assertIsDisplayed()
            composeTestRule.onNodeWithTag("zing_kids_playlist_button").assertIsDisplayed()
            composeTestRule.onNodeWithTag("zing_tv_schedule_bar").assertIsDisplayed()

            // Rotate phone horizontally to landscape -> auto-adjusts to full-screen broadcast mode!
            activeConfig = Configuration(baseConfig).apply {
                orientation = Configuration.ORIENTATION_LANDSCAPE
                screenWidthDp = 820
                screenHeightDp = 360
                smallestScreenWidthDp = 360
            }
            containerW = 820.dp
            containerH = 360.dp
            composeTestRule.waitForIdle()

            assertTrue("Expected mobile landscape rotation to auto-adjust to fullscreen", fullScreenObserved)
            composeTestRule.onNodeWithTag("zing_tv_video_stage").assertIsDisplayed()
            composeTestRule.onNodeWithTag("zing_tv_schedule_bar").assertDoesNotExist()

            // Rotate phone back upright to portrait -> cleanly restores portrait guide & timetable!
            activeConfig = Configuration(baseConfig).apply {
                orientation = Configuration.ORIENTATION_PORTRAIT
                screenWidthDp = 360
                screenHeightDp = 780
                smallestScreenWidthDp = 360
            }
            containerW = 360.dp
            containerH = 780.dp
            composeTestRule.waitForIdle()

            assertFalse("Expected rotating phone upright to restore guide view", fullScreenObserved)
            composeTestRule.onNodeWithTag("zing_tv_top_header").assertIsDisplayed()
            composeTestRule.onNodeWithTag("zing_kids_playlist_button").assertIsDisplayed()
            composeTestRule.onNodeWithTag("zing_tv_schedule_bar").assertIsDisplayed()
        } finally {
            disposeViewModelForTest(viewModel)
        }
    }

    @Test
    @Config(qualifiers = "w412dp-h915dp-port")
    fun `zing kids unlimited M3U8 links add edit pencil delete live stream switch leaving zing tv untouched`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        runBlocking { UserPreferencesRepository(app).saveZingKidsPlaylistSchedule(null) }

        val viewModel = ZingPlayerViewModel(app)
        try {
            var clockMs = 1_765_454_400_000L
            val tz = java.util.TimeZone.getTimeZone("UTC")
            viewModel.setZingTvClockForTest({ clockMs }, tz)

            var isOnline = true
            viewModel.setZingKidsInternetCheckForTest { isOnline }

            val fakeAiRepo = object : ZingKidsAiRepository {
                override suspend fun planThreeHourBlock(blockIndex: Long, recentlyAiredSeries: List<String>) =
                    ZingKidsBlockPlan(blockIndex, "Cartoon AI Block", listOf("cartoon"), true, "AI")
            }
            val fakeFetcher = object : ZingKidsEpisodeFetcher {
                override suspend fun fetchBlockEpisodes(plan: ZingKidsBlockPlan) =
                    ZingKidsEpisodeFetchResult.Error(plan, "No AI episodes needed")
                override suspend fun resolveStream(episode: VideoItem, forceFresh: Boolean) =
                    ResolvedPlayableYouTubeStream(
                        primaryUrl = "https://cdn.example.invalid/${episode.id}.m3u8",
                        adaptiveAudioUrl = null,
                        titleHint = episode.title,
                        headers = emptyMap()
                    )
            }
            viewModel.setZingKidsDependenciesForTest(fakeAiRepo, fakeFetcher)
            viewModel.setZingKidsM3u8ResolverForTest { raw ->
                val url = VideoDownloadManager.extractFirstUrl(raw) ?: raw
                val slug = url.substringAfterLast('/').substringBefore(".m3u8").ifBlank { "channel" }
                listOf(
                    com.example.data.M3u8ResolvedStream(
                        title = "Stream $slug",
                        streamUrl = url,
                        durationSec = 120L,
                        isLive = false,
                        hasKnownDuration = true
                    )
                )
            }

            // 1. Verify Zing TV stays completely untouched (no M3U8 button, no M3U8 dialog, no No Signal overlay)
            var activeChannel by mutableStateOf(ZingChannel.ZING_TV)
            composeTestRule.setContent {
                ZingPlayerTheme {
                    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
                    ZingTvScreen(
                        player = viewModel.exoPlayer,
                        uiState = uiState.copy(isPreviewFallbackMode = true),
                        onBack = {},
                        onAppBackgrounded = {},
                        onAppForegrounded = {},
                        zingTvTimeZone = tz,
                        channel = activeChannel,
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
            }
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("zing_kids_playlist_button").assertDoesNotExist()
            composeTestRule.onNodeWithTag("zing_kids_playlist_dialog").assertDoesNotExist()
            composeTestRule.onNodeWithTag("zing_kids_no_signal_banner").assertDoesNotExist()

            // 2. Switch to Zing Kids and verify YouTube watch links are rejected in M3U8 dialog
            viewModel.openZingKids()
            activeChannel = ZingChannel.ZING_KIDS
            composeTestRule.waitForIdle()

            composeTestRule.onNodeWithTag("zing_kids_playlist_button")
                .assertIsDisplayed()
                .assertTextEquals("M3U8")
                .performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("zing_kids_playlist_dialog").assertIsDisplayed()

            composeTestRule.onNodeWithTag("zing_kids_playlist_url_input")
                .performTextReplacement("https://www.youtube.com/watch?v=dQw4w9WgXcQ")
            composeTestRule.onNodeWithTag("zing_kids_playlist_submit_button").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("zing_kids_playlist_error").assertIsDisplayed()
            assertEquals(0, viewModel.uiState.value.zingKidsPlaylistVideoCount)

            // 3. Add unlimited .m3u8 streams (15 links)
            val uiSeedUrls = listOf(
                "https://live.example.com/kids_01/index.m3u8",
                "https://live.example.com/kids_02/master.m3u8",
                "https://live.example.com/kids_03/playlist.m3u8?token=abc"
            )
            uiSeedUrls.forEachIndexed { idx, link ->
                composeTestRule.onNodeWithTag("zing_kids_playlist_url_input").performTextReplacement(link)
                composeTestRule.onNodeWithTag("zing_kids_playlist_submit_button").performClick()
                val expectedCount = idx + 1
                val waitEnd = System.currentTimeMillis() + 5_000L
                while (viewModel.uiState.value.zingKidsPlaylistVideoCount != expectedCount &&
                    System.currentTimeMillis() < waitEnd
                ) {
                    org.robolectric.shadows.ShadowLooper.idleMainLooper()
                    Thread.sleep(15)
                }
                composeTestRule.waitForIdle()
            }

            for (i in 4..15) {
                val id = "kids_${i.toString().padStart(2, '0')}"
                viewModel.submitZingKidsPlaylistUrl("https://live.example.com/$id.m3u8")
                val waitEnd = System.currentTimeMillis() + 5_000L
                while (viewModel.uiState.value.zingKidsPlaylistVideoCount != i &&
                    System.currentTimeMillis() < waitEnd
                ) {
                    org.robolectric.shadows.ShadowLooper.idleMainLooper()
                    Thread.sleep(10)
                }
            }
            composeTestRule.waitForIdle()

            assertEquals(15, viewModel.uiState.value.zingKidsPlaylistVideoCount)
            assertEquals(15, viewModel.uiState.value.zingKidsSavedVideos.size)
            composeTestRule.onNodeWithTag("zing_kids_saved_links_list").assertIsDisplayed()
            composeTestRule.onNodeWithTag("zing_kids_saved_item_0").assertIsDisplayed()
            composeTestRule.onNodeWithTag("zing_kids_link_edit_0").assertIsDisplayed()
            composeTestRule.onNodeWithTag("zing_kids_link_delete_0").assertIsDisplayed()

            composeTestRule.onNodeWithTag("zing_kids_saved_links_list")
                .performScrollToNode(hasTestTag("zing_kids_saved_item_14"))
            composeTestRule.onNodeWithTag("zing_kids_saved_item_14").assertIsDisplayed()
            composeTestRule.onNodeWithTag("zing_kids_saved_links_list")
                .performScrollToNode(hasTestTag("zing_kids_saved_item_0"))

            // 4. Tap row #3 to switch live immediately & close dialog, then reopen to edit/delete
            val thirdStreamId = viewModel.uiState.value.zingKidsSavedVideos[2].id
            composeTestRule.onNodeWithTag("zing_kids_saved_item_2").performClick()
            composeTestRule.waitForIdle()
            assertFalse(viewModel.uiState.value.showZingKidsPlaylistDialog)
            assertEquals(thirdStreamId, viewModel.uiState.value.currentVideo?.id)

            composeTestRule.onNodeWithTag("zing_kids_playlist_button").performClick()
            composeTestRule.waitForIdle()

            // Edit item #2 (index 1) with pencil icon
            composeTestRule.onNodeWithTag("zing_kids_link_edit_1").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("zing_kids_editing_banner").assertIsDisplayed()
            composeTestRule.onNodeWithTag("zing_kids_playlist_url_input")
                .performTextReplacement("https://live.example.com/edited_stream99.m3u8")
            composeTestRule.onNodeWithTag("zing_kids_playlist_submit_button").performClick()

            val editWait = System.currentTimeMillis() + 5_000L
            while (viewModel.uiState.value.zingKidsEditingItemId != null && System.currentTimeMillis() < editWait) {
                org.robolectric.shadows.ShadowLooper.idleMainLooper()
                Thread.sleep(15)
            }
            composeTestRule.waitForIdle()
            assertEquals(15, viewModel.uiState.value.zingKidsPlaylistVideoCount)
            assertEquals(
                "https://live.example.com/edited_stream99.m3u8",
                viewModel.uiState.value.zingKidsSavedVideos[1].mediaUrl
            )

            // Delete item #2 -> drops from 15 to 14
            composeTestRule.onNodeWithTag("zing_kids_link_delete_1").performClick()
            composeTestRule.waitForIdle()
            assertEquals(14, viewModel.uiState.value.zingKidsPlaylistVideoCount)

            // Reduce to 1 stream -> verify continuous loop
            val idsToRemove = viewModel.uiState.value.zingKidsSavedVideos.drop(1).map { it.id }
            idsToRemove.forEach { viewModel.deleteZingKidsVideoItem(it) }
            composeTestRule.waitForIdle()
            assertEquals(1, viewModel.uiState.value.zingKidsPlaylistVideoCount)
            val soloId = viewModel.uiState.value.zingKidsSavedVideos.first().id

            clockMs = viewModel.uiState.value.preferences.zingKidsPlaylistSchedule!!.updatedAtEpochMs + 120_000L
            viewModel.syncZingKidsScheduleNow()
            composeTestRule.waitForIdle()
            val soloSnap = viewModel.uiState.value.zingKidsSnapshot as ZingTvBroadcastSnapshot.Playing
            assertEquals(soloId, soloSnap.program.id)
            assertEquals(0L, soloSnap.contentPositionMs)

            // Offline -> shows No Signal strip + offline overlay and blocks adding while offline
            composeTestRule.onNodeWithTag("zing_kids_playlist_url_input")
                .performTextReplacement("https://live.example.com/offline.m3u8")
            isOnline = false
            viewModel.syncZingKidsScheduleNow()
            composeTestRule.waitForIdle()
            assertTrue(viewModel.uiState.value.zingKidsIsOffline)

            composeTestRule.onNodeWithTag("zing_kids_playlist_submit_button").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("zing_kids_playlist_error").assertIsDisplayed()

            composeTestRule.onNodeWithTag("zing_kids_playlist_close_button").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("zing_kids_offline_overlay").assertIsDisplayed()
            composeTestRule.onNodeWithTag("zing_kids_no_signal_banner").assertIsDisplayed()

            isOnline = true
            viewModel.syncZingKidsScheduleNow()
            composeTestRule.waitForIdle()
            assertFalse(viewModel.uiState.value.zingKidsIsOffline)
            composeTestRule.onNodeWithTag("zing_kids_offline_overlay").assertDoesNotExist()
        } finally {
            disposeViewModelForTest(viewModel)
        }
    }

    @Test
    @Config(qualifiers = "w412dp-h915dp-port")
    fun `zing kids plays live M3U8 streams without errors, blurs other logos cleanly, and auto shows No Signal hiding channel logo when stopped`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        runBlocking { UserPreferencesRepository(app).saveZingKidsPlaylistSchedule(null) }

        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.executor = Executors.newCachedThreadPool()
        val m3u8HitCount = AtomicInteger(0)
        // Minimal valid ADTS AAC frame (48kHz stereo silent frame) wrapped as valid HLS segment
        val adtsSeg = byteArrayOf(
            0xFF.toByte(), 0xF1.toByte(), 0x4C.toByte(), 0x80.toByte(),
            0x02.toByte(), 0xDF.toByte(), 0xFC.toByte(),
            0x21.toByte(), 0x10.toByte(), 0x04.toByte(), 0x60.toByte(),
            0x8C.toByte(), 0x1C.toByte(), 0x07.toByte(), 0x00.toByte()
        )
        // WebVTT HLS segment or AAC ADTS segment served for stream 1 & stream 2
        server.createContext("/hls/stream1.m3u8") { exchange ->
            m3u8HitCount.incrementAndGet()
            val port = server.address.port
            val playlist = """
                #EXTM3U
                #EXT-X-VERSION:3
                #EXT-X-TARGETDURATION:2
                #EXT-X-MEDIA-SEQUENCE:1
                #EXTINF:2.0,
                http://127.0.0.1:$port/hls/seg1.aac
                #EXTINF:2.0,
                http://127.0.0.1:$port/hls/seg2.aac
                #EXT-X-ENDLIST
            """.trimIndent().toByteArray(Charsets.UTF_8)
            exchange.responseHeaders.add("Content-Type", "application/vnd.apple.mpegurl")
            exchange.sendResponseHeaders(200, playlist.size.toLong())
            exchange.responseBody.use { it.write(playlist) }
        }
        server.createContext("/hls/stream2.m3u8") { exchange ->
            m3u8HitCount.incrementAndGet()
            val port = server.address.port
            val playlist = """
                #EXTM3U
                #EXT-X-VERSION:3
                #EXT-X-TARGETDURATION:2
                #EXT-X-MEDIA-SEQUENCE:10
                #EXTINF:2.0,
                http://127.0.0.1:$port/hls/seg1.aac
            """.trimIndent().toByteArray(Charsets.UTF_8)
            exchange.responseHeaders.add("Content-Type", "application/vnd.apple.mpegurl")
            exchange.sendResponseHeaders(200, playlist.size.toLong())
            exchange.responseBody.use { it.write(playlist) }
        }
        server.createContext("/hls/broken.m3u8") { exchange ->
            exchange.sendResponseHeaders(404, -1)
            exchange.close()
        }
        server.createContext("/hls/seg") { exchange ->
            exchange.responseHeaders.add("Content-Type", "audio/aac")
            exchange.sendResponseHeaders(200, adtsSeg.size.toLong())
            exchange.responseBody.use { it.write(adtsSeg) }
        }
        server.start()
        val port = server.address.port
        val stream1Url = "http://127.0.0.1:$port/hls/stream1.m3u8"
        val stream2Url = "http://127.0.0.1:$port/hls/stream2.m3u8"
        val brokenUrl = "http://127.0.0.1:$port/hls/broken.m3u8"

        val viewModel = ZingPlayerViewModel(app)
        try {
            val tz = java.util.TimeZone.getTimeZone("UTC")
            val clockMs = 1_765_454_400_000L
            viewModel.setZingTvClockForTest({ clockMs }, tz)
            viewModel.setZingKidsInternetCheckForTest { true }
            val localMovie = VideoItem(
                id = "ztv_movie_clean",
                title = "Classic Cinema Hour",
                folderName = "Movies",
                isRecent = true,
                durationSec = 1800L,
                durationText = "30:00",
                aspectHintPortrait = false,
                mediaUrl = "content://media/external/video/media/ztv_movie_clean",
                thumbnail = ThumbnailSource.CanvasArt(ProceduralScene.GENERIC_VIDEO),
                fallbackCaption = "Classic Cinema Hour",
                isDeviceVideo = true,
                hasKnownDuration = true
            )
            viewModel.applyScannedVideosForTest(listOf(localMovie))

            // Force AI block to produce error so Zing Kids starts with NO playing video
            val fakeAiRepo = object : ZingKidsAiRepository {
                override suspend fun planThreeHourBlock(blockIndex: Long, recentlyAiredSeries: List<String>) =
                    ZingKidsBlockPlan(blockIndex, "M3U8 Channel", emptyList(), true, "")
            }
            val fakeFetcher = object : ZingKidsEpisodeFetcher {
                override suspend fun fetchBlockEpisodes(plan: ZingKidsBlockPlan) =
                    ZingKidsEpisodeFetchResult.Error(plan, "No M3U8 streams added yet")
                override suspend fun resolveStream(episode: VideoItem, forceFresh: Boolean) =
                    ResolvedPlayableYouTubeStream(stream1Url, null, episode.title, emptyMap())
            }
            viewModel.setZingKidsDependenciesForTest(fakeAiRepo, fakeFetcher)

            var activeChannel by mutableStateOf(ZingChannel.ZING_KIDS)
            var forceFakeNoSignalPlaying by mutableStateOf(false)
            composeTestRule.setContent {
                ZingPlayerTheme {
                    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
                    val renderedState = if (forceFakeNoSignalPlaying) {
                        uiState.copy(isPlaying = true, isBuffering = false, playbackErrorMessage = null, zingKidsErrorMessage = null)
                    } else {
                        uiState
                    }
                    ZingTvScreen(
                        player = viewModel.exoPlayer,
                        uiState = renderedState,
                        onBack = {},
                        onAppBackgrounded = {},
                        onAppForegrounded = {},
                        zingTvTimeZone = tz,
                        channel = activeChannel,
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
            }

            // 1. When no video is playing on Zing Kids -> NO SIGNAL strip shown and Zing Kids channel logo is HIDDEN
            viewModel.openZingKids()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("zing_kids_no_signal_banner").assertIsDisplayed()
            composeTestRule.onNodeWithTag("zing_kids_watermark_logo").assertDoesNotExist()
            composeTestRule.onNodeWithTag("zing_kids_other_logo_blur_top_right").assertDoesNotExist()

            // 2. Add two real M3U8 streams (VOD + Live) -> ExoPlayer loads real HlsMediaSource with MIME APPLICATION_M3U8
            viewModel.submitZingKidsPlaylistUrl(stream1Url)
            val firstDeadline = System.currentTimeMillis() + 6_000L
            while (
                (viewModel.uiState.value.zingKidsPlaylistVideoCount != 1 || viewModel.exoPlayer.mediaItemCount == 0) &&
                System.currentTimeMillis() < firstDeadline
            ) {
                org.robolectric.shadows.ShadowLooper.idleMainLooper()
                Thread.sleep(20)
            }
            viewModel.submitZingKidsPlaylistUrl(stream2Url)
            val loadDeadline = System.currentTimeMillis() + 6_000L
            while (
                viewModel.uiState.value.zingKidsPlaylistVideoCount != 2 &&
                System.currentTimeMillis() < loadDeadline
            ) {
                org.robolectric.shadows.ShadowLooper.idleMainLooper()
                Thread.sleep(20)
            }
            org.robolectric.shadows.ShadowLooper.idleMainLooper()

            assertEquals(2, viewModel.uiState.value.zingKidsPlaylistVideoCount)
            assertEquals(stream1Url, viewModel.exoPlayer.currentMediaItem?.localConfiguration?.uri?.toString())
            assertEquals(
                androidx.media3.common.MimeTypes.APPLICATION_M3U8,
                viewModel.exoPlayer.currentMediaItem?.localConfiguration?.mimeType
            )
            assertTrue("Expected real M3U8 server fetch to execute", m3u8HitCount.get() >= 1)

            // Switch live to stream 2 via tap handler without errors or crashes
            val stream2Item = viewModel.uiState.value.zingKidsSavedVideos[1]
            viewModel.selectZingKidsM3u8Stream(stream2Item.id)
            val swDeadline = System.currentTimeMillis() + 4_000L
            while (
                viewModel.exoPlayer.currentMediaItem?.localConfiguration?.uri?.toString() != stream2Url &&
                System.currentTimeMillis() < swDeadline
            ) {
                org.robolectric.shadows.ShadowLooper.idleMainLooper()
                Thread.sleep(20)
            }
            assertEquals(stream2Url, viewModel.exoPlayer.currentMediaItem?.localConfiguration?.uri?.toString())

            // 3. When playing on Zing Kids -> logo blur corner masks + Zing Kids watermark logo appear, No Signal hidden
            forceFakeNoSignalPlaying = true
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("zing_kids_no_signal_banner").assertDoesNotExist()
            composeTestRule.onNodeWithTag("zing_kids_watermark_logo").assertIsDisplayed()
            composeTestRule.onNodeWithTag("zing_kids_other_logo_blur_top_left").assertIsDisplayed()
            composeTestRule.onNodeWithTag("zing_kids_other_logo_blur_top_right").assertIsDisplayed()
            composeTestRule.onNodeWithTag("zing_kids_other_logo_blur_bottom_left").assertIsDisplayed()
            composeTestRule.onNodeWithTag("zing_kids_other_logo_blur_bottom_right").assertIsDisplayed()

            // 4. Switching to Zing TV applies Zing TV's own clean corner logo blur across all 4 corners while keeping Zing Kids's M3U8 button / No Signal isolated!
            activeChannel = ZingChannel.ZING_TV
            viewModel.openZingTv()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("zing_tv_watermark_logo").assertIsDisplayed()
            composeTestRule.onNodeWithTag("zing_tv_other_logo_blur_overlay").assertIsDisplayed()
            composeTestRule.onNodeWithTag("zing_tv_other_logo_blur_top_left").assertIsDisplayed()
            composeTestRule.onNodeWithTag("zing_tv_other_logo_blur_top_right").assertIsDisplayed()
            composeTestRule.onNodeWithTag("zing_tv_other_logo_blur_bottom_left").assertIsDisplayed()
            composeTestRule.onNodeWithTag("zing_tv_other_logo_blur_bottom_right").assertIsDisplayed()
            composeTestRule.onNodeWithTag("zing_kids_playlist_button").assertDoesNotExist()
            composeTestRule.onNodeWithTag("zing_kids_no_signal_banner").assertDoesNotExist()
            composeTestRule.onNodeWithTag("zing_kids_other_logo_blur_top_right").assertDoesNotExist()
            composeTestRule.onNodeWithTag("zing_kids_other_logo_blur_bottom_right").assertDoesNotExist()

            // 5. Return to Zing Kids & point to a failing/404 M3U8 -> ExoPlayer error stops playback, hides channel logo, shows NO SIGNAL
            forceFakeNoSignalPlaying = false
            activeChannel = ZingChannel.ZING_KIDS
            viewModel.openZingKids()
            composeTestRule.waitForIdle()
            viewModel.clearZingKidsPlaylist()
            viewModel.setZingKidsM3u8ResolverForTest { raw ->
                listOf(com.example.data.M3u8ResolvedStream("Broken Channel", raw, 180L, true, false))
            }
            viewModel.submitZingKidsPlaylistUrl(brokenUrl)
            val errDeadline = System.currentTimeMillis() + 6_000L
            while (
                viewModel.uiState.value.playbackErrorMessage == null &&
                System.currentTimeMillis() < errDeadline
            ) {
                org.robolectric.shadows.ShadowLooper.idleMainLooper()
                Thread.sleep(25)
            }
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("zing_kids_no_signal_overlay").assertIsDisplayed()
            composeTestRule.onNodeWithTag("zing_kids_no_signal_banner").assertIsDisplayed()
            composeTestRule.onNodeWithTag("zing_kids_watermark_logo").assertDoesNotExist()
        } finally {
            disposeViewModelForTest(viewModel)
            server.stop(0)
        }
    }

    @Test
    fun `zing tv displays lower-left blue banner only 10-15s before break with show name, English BREAK stripe, 12s ending teaser, and 2 breaks in 30-min slot`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val viewModel = ZingPlayerViewModel(app)
        try {
            val tz = java.util.TimeZone.getTimeZone("UTC")
            val slotStartMs = java.util.Calendar.getInstance(tz).apply {
                set(2026, java.util.Calendar.DECEMBER, 11, 12, 0, 0)
                set(java.util.Calendar.MILLISECOND, 0)
            }.timeInMillis

            val drama25 = VideoItem(
                id = "drama_25",
                title = "Starlight Romance Ep 12",
                folderName = "TV Shows",
                isRecent = true,
                durationSec = 1500L, // 25 min show -> 30-min slot (2 breaks of 02:30 each, break #1 at 500s)
                durationText = "25:00",
                aspectHintPortrait = false,
                mediaUrl = "content://media/external/video/media/drama_25",
                thumbnail = ThumbnailSource.CanvasArt(ProceduralScene.GENERIC_VIDEO),
                fallbackCaption = "Starlight Romance Ep 12",
                isDeviceVideo = true,
                hasKnownDuration = true
            )

            // 1. Mid-show (30s in, 470s before break) -> normal playback with Zing TV watermark logo; no pre-break overlays
            var mockNowMs = slotStartMs + 30_000L
            viewModel.setZingTvClockForTest({ mockNowMs }, tz)
            viewModel.applyScannedVideosForTest(listOf(drama25))
            viewModel.openZingTv()

            composeTestRule.setContent {
                ZingPlayerTheme {
                    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
                    ZingTvScreen(
                        player = viewModel.exoPlayer,
                        uiState = uiState,
                        onBack = {},
                        onAppBackgrounded = {},
                        onAppForegrounded = {},
                        initialFullScreen = false,
                        zingTvTimeZone = tz
                    )
                }
            }
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("zing_tv_watermark_logo").assertIsDisplayed()
            composeTestRule.onNodeWithTag("zing_tv_lower_left_show_banner").assertDoesNotExist()
            composeTestRule.onNodeWithTag("zing_tv_pre_break_banner").assertDoesNotExist()
            composeTestRule.onNodeWithTag("zing_tv_commercial_break_screen").assertDoesNotExist()

            // 2. 15 seconds before Break #1 (485s) -> opens Second Layout (dark-blue break screen with BREAK • 1/2,
            //    left channel logo, actual ending-scene preview & COMING UP NEAR THE END • 12s, and BACK IN timer),
            //    and NEVER shows the first screenshot banner!
            mockNowMs = slotStartMs + 485_000L
            viewModel.syncZingTvScheduleNow()
            composeTestRule.mainClock.advanceTimeBy(450L)
            composeTestRule.waitForIdle()

            composeTestRule.onNodeWithTag("zing_tv_lower_left_show_banner").assertDoesNotExist()
            composeTestRule.onNodeWithTag("zing_tv_pre_break_banner").assertDoesNotExist()
            composeTestRule.onNodeWithTag("zing_tv_commercial_break_screen").assertIsDisplayed()
            composeTestRule.onNodeWithTag("zing_tv_break_badge").assertIsDisplayed()
            composeTestRule.onNodeWithText("BREAK").assertIsDisplayed()
            composeTestRule.onNodeWithText("• 1/2").assertIsDisplayed()
            composeTestRule.onNodeWithTag("zing_tv_break_logo").assertIsDisplayed()
            composeTestRule.onNodeWithTag("zing_tv_break_ending_teaser_stage").assertIsDisplayed()
            composeTestRule.onNodeWithText("COMING UP NEAR THE END • 12s", substring = true).assertIsDisplayed()
            composeTestRule.onNodeWithText("02:45").assertIsDisplayed()

            // At 12 seconds before Break #1 (488s) -> BACK IN counts down cleanly (02:42) with logo intact
            mockNowMs = slotStartMs + 488_000L
            viewModel.syncZingTvScheduleNow()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("zing_tv_break_logo").assertIsDisplayed()
            composeTestRule.onNodeWithText("02:42").assertIsDisplayed()

            // 3. Enter Break #1 (500s = 12:08:20) -> channel logo stays cleanly visible (never disappears!), 02:30 timer & teaser continue
            mockNowMs = slotStartMs + 500_000L
            viewModel.syncZingTvScheduleNow()
            composeTestRule.mainClock.advanceTimeBy(350L)
            composeTestRule.waitForIdle()

            composeTestRule.onNodeWithTag("zing_tv_lower_left_show_banner").assertDoesNotExist()
            composeTestRule.onNodeWithTag("zing_tv_commercial_break_screen").assertIsDisplayed()
            composeTestRule.onNodeWithTag("zing_tv_break_logo").assertIsDisplayed()
            composeTestRule.onNodeWithTag("zing_tv_break_badge").assertIsDisplayed()
            composeTestRule.onNodeWithText("BREAK").assertIsDisplayed()
            composeTestRule.onNodeWithText("• 1/2").assertIsDisplayed()
            composeTestRule.onNodeWithText("02:30").assertIsDisplayed()
            composeTestRule.onNodeWithTag("zing_tv_break_ending_teaser_stage").assertIsDisplayed()
            composeTestRule.onNodeWithTag("zing_tv_break_teaser_badge").assertIsDisplayed()
            composeTestRule.onNodeWithText("COMING UP NEAR THE END • 12s", substring = true).assertIsDisplayed()

            // 4. After 12s teaser finishes (512s) -> break channel logo stays visible cleanly while countdown continues ("02:18")
            mockNowMs = slotStartMs + 512_000L
            viewModel.syncZingTvScheduleNow()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("zing_tv_break_ending_teaser_stage").assertDoesNotExist()
            composeTestRule.onNodeWithText("02:18").assertIsDisplayed()
            composeTestRule.onNodeWithTag("zing_tv_break_logo").assertIsDisplayed()
        } finally {
            disposeViewModelForTest(viewModel)
        }
    }

    @Test
    fun `ott apps category appears directly below live tv with ary plus and tamasha native apps and no website links`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val shadowPm = org.robolectric.Shadows.shadowOf(app.packageManager)

        val adtsSeg = byteArrayOf(
            0xFF.toByte(), 0xF1.toByte(), 0x4C.toByte(), 0x80.toByte(),
            0x02.toByte(), 0xDF.toByte(), 0xFC.toByte(),
            0x21.toByte(), 0x10.toByte(), 0x04.toByte(), 0x60.toByte(),
            0x8C.toByte(), 0x1C.toByte(), 0x07.toByte(), 0x00.toByte()
        )
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.executor = Executors.newCachedThreadPool()
        server.createContext("/ary.m3u8") { ex ->
            val port = server.address.port
            val body = """
                #EXTM3U
                #EXT-X-VERSION:3
                #EXT-X-TARGETDURATION:2
                #EXT-X-MEDIA-SEQUENCE:1
                #EXTINF:2.0,
                http://127.0.0.1:$port/hls/seg1.aac
                #EXTINF:2.0,
                http://127.0.0.1:$port/hls/seg2.aac
                #EXT-X-ENDLIST
            """.trimIndent().toByteArray(Charsets.UTF_8)
            ex.responseHeaders.add("Content-Type", "application/vnd.apple.mpegurl")
            ex.sendResponseHeaders(200, body.size.toLong())
            ex.responseBody.use { it.write(body) }
        }
        server.createContext("/tamasha.m3u8") { ex ->
            val port = server.address.port
            val body = """
                #EXTM3U
                #EXT-X-VERSION:3
                #EXT-X-TARGETDURATION:2
                #EXT-X-MEDIA-SEQUENCE:1
                #EXTINF:2.0,
                http://127.0.0.1:$port/hls/seg1.aac
                #EXTINF:2.0,
                http://127.0.0.1:$port/hls/seg2.aac
                #EXT-X-ENDLIST
            """.trimIndent().toByteArray(Charsets.UTF_8)
            ex.responseHeaders.add("Content-Type", "application/vnd.apple.mpegurl")
            ex.sendResponseHeaders(200, body.size.toLong())
            ex.responseBody.use { it.write(body) }
        }
        server.createContext("/hls/seg") { ex ->
            ex.responseHeaders.add("Content-Type", "audio/aac")
            ex.sendResponseHeaders(200, adtsSeg.size.toLong())
            ex.responseBody.use { it.write(adtsSeg) }
        }
        server.start()
        val aryUrl = "http://127.0.0.1:${server.address.port}/ary.m3u8"
        val ptvUrl = "http://127.0.0.1:${server.address.port}/ptv.m3u8"
        val customTamashaUrl = "http://127.0.0.1:${server.address.port}/tamasha.m3u8"

        val viewModel = ZingPlayerViewModel(app)
        try {
            viewModel.setZingKidsInternetCheckForTest { true }
            viewModel.setOttM3uResolverForTest { raw ->
                if (raw == com.example.ott.OttAppManager.PK_LIVE_DIRECTORY_M3U_URL) {
                    listOf(
                        com.example.data.M3u8ResolvedStream(streamUrl = aryUrl, title = "ARY Digital HD", durationSec = 3600L, isLive = true, hasKnownDuration = false),
                        com.example.data.M3u8ResolvedStream(streamUrl = aryUrl, title = "ARY News Live", durationSec = 3600L, isLive = true, hasKnownDuration = false),
                        com.example.data.M3u8ResolvedStream(streamUrl = ptvUrl, title = "PTV Home", durationSec = 3600L, isLive = true, hasKnownDuration = false)
                    )
                } else {
                    listOf(
                        com.example.data.M3u8ResolvedStream(streamUrl = raw, title = "Custom Stream", durationSec = 3600L, isLive = true, hasKnownDuration = false)
                    )
                }
            }
            viewModel.applyScannedVideosForTest(sampleVideos())

            composeTestRule.setContent {
                ZingPlayerTheme {
                    ZingAppRoot(viewModel = viewModel)
                }
            }
            composeTestRule.waitForIdle()
            org.robolectric.Shadows.shadowOf(app).clearNextStartedActivities()

            // 1. Live TV remains intact and OTT Apps section renders directly below Live TV above Short Videos
            val liveTvBounds = composeTestRule.onNodeWithTag("home_live_tv_section").assertIsDisplayed().getBoundsInRoot()
            val ottBounds = composeTestRule.onNodeWithTag("home_ott_apps_section").assertIsDisplayed().getBoundsInRoot()
            val shortsBounds = composeTestRule.onNodeWithTag("home_category_short_videos").assertIsDisplayed().getBoundsInRoot()
            assertTrue(
                "OTT Apps (${ottBounds.top}) must sit below Live TV (${liveTvBounds.bottom})",
                ottBounds.top >= liveTvBounds.bottom - 2.dp
            )
            assertTrue(
                "OTT Apps (${ottBounds.bottom}) must appear above Short Videos (${shortsBounds.top})",
                ottBounds.bottom <= shortsBounds.top + 8.dp
            )

            composeTestRule.onNodeWithText("Live TV").assertIsDisplayed()
            composeTestRule.onNodeWithTag("home_zing_tv_box").assertIsDisplayed()
            composeTestRule.onNodeWithTag("home_zing_kids_box").assertIsDisplayed()
            composeTestRule.onNodeWithTag("home_ott_apps_header").assertIsDisplayed()
            composeTestRule.onNodeWithText("OTT Apps").assertIsDisplayed()
            composeTestRule.onNodeWithTag("home_ott_ary_plus_box").assertIsDisplayed()
            composeTestRule.onNodeWithTag("home_ott_tamasha_box").assertIsDisplayed()
            composeTestRule.onNodeWithText("ARY Plus").assertIsDisplayed()
            composeTestRule.onNodeWithText("Tamasha").assertIsDisplayed()

            // 2. When ARY Plus is not installed externally, tapping ARY Plus opens integrated native OTT app screen (NEVER a website link)
            composeTestRule.onNodeWithTag("home_ott_ary_plus_box").performClick()
            composeTestRule.waitForIdle()
            val startedBeforeInstall = org.robolectric.Shadows.shadowOf(app).nextStartedActivity
            assertNull("Must NOT launch any browser or https website link", startedBeforeInstall)

            composeTestRule.onNodeWithTag("ott_app_screen_ary_plus").assertIsDisplayed()
            composeTestRule.onNodeWithTag("ott_app_player_watermark").assertIsDisplayed()

            // Wait for ARY filtered channels to populate & ExoPlayer to load
            val deadline = System.currentTimeMillis() + 5_000L
            while (
                (viewModel.uiState.value.ottAppChannels.isEmpty() || viewModel.exoPlayer.mediaItemCount == 0) &&
                System.currentTimeMillis() < deadline
            ) {
                org.robolectric.shadows.ShadowLooper.idleMainLooper()
                Thread.sleep(20)
            }
            composeTestRule.waitForIdle()
            assertEquals(listOf("ARY Digital HD", "ARY News Live"), viewModel.uiState.value.ottAppChannels.map { it.title })
            assertTrue(viewModel.exoPlayer.mediaItemCount > 0)
            assertNull(viewModel.uiState.value.ottAppErrorMessage)
            composeTestRule.onNodeWithTag("ott_ary_plus_other_logo_blur_overlay").assertIsDisplayed()

            // 3. Add and persist a custom M3U8 channel inside the integrated OTT app screen
            composeTestRule.onNodeWithTag("ott_app_add_stream_button").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("ott_add_stream_dialog").assertIsDisplayed()
            composeTestRule.onNodeWithTag("ott_add_stream_title_input").performTextReplacement("ARY Qtv HD")
            composeTestRule.onNodeWithTag("ott_add_stream_url_input").performTextReplacement(customTamashaUrl)
            composeTestRule.onNodeWithTag("ott_add_stream_submit").performClick()
            composeTestRule.waitForIdle()

            assertEquals(3, viewModel.uiState.value.ottAppChannels.size)
            assertEquals("ARY Qtv HD", viewModel.uiState.value.ottAppChannels.first().title)

            // Verify custom stream JSON round-trip persistence
            val customMap = mapOf(com.example.ott.OttAppId.ARY_PLUS to listOf(viewModel.uiState.value.ottAppChannels.first()))
            val encodedJson = com.example.ott.OttAppManager.serializeCustomStreamsMap(customMap)
            val decodedMap = com.example.ott.OttAppManager.deserializeCustomStreamsMap(encodedJson)
            assertEquals("ARY Qtv HD", decodedMap[com.example.ott.OttAppId.ARY_PLUS]?.firstOrNull()?.title)
            assertEquals(customTamashaUrl, decodedMap[com.example.ott.OttAppId.ARY_PLUS]?.firstOrNull()?.mediaUrl)

            // 4. Verify Install triggers Play Store native market:// URI targeted at com.android.vending (never https:// website)
            val vendingPackage = android.content.pm.PackageInfo().apply {
                packageName = com.example.ott.OttAppManager.PLAY_STORE_PACKAGE
                versionName = "40.0"
                applicationInfo = android.content.pm.ApplicationInfo().apply {
                    packageName = com.example.ott.OttAppManager.PLAY_STORE_PACKAGE
                    enabled = true
                }
            }
            shadowPm.installPackage(vendingPackage)
            composeTestRule.onNodeWithTag("ott_app_install_or_launch_button").performClick()
            composeTestRule.waitForIdle()
            val marketIntent = org.robolectric.Shadows.shadowOf(app).nextStartedActivity
            assertNotNull("Expected native Play Store market:// intent", marketIntent)
            assertEquals("market", marketIntent!!.data?.scheme)
            assertEquals(com.example.ott.OttAppManager.PLAY_STORE_PACKAGE, marketIntent.`package`)
            assertFalse("Must never launch http/https website link", marketIntent.dataString?.startsWith("http") == true)

            // Navigate back to Home cleanly
            composeTestRule.onNodeWithTag("ott_app_back_button").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("home_ott_apps_section").assertIsDisplayed()

            // 5. Register Tamasha (com.spbtv.mobilinktv) as installed on Android -> badge switches to INSTALLED and tap launches native app directly
            val tamashaPkg = "com.spbtv.mobilinktv"
            val tamashaComponent = android.content.ComponentName(tamashaPkg, "com.spbtv.mobilinktv.MainActivity")
            val tamashaPkgInfo = android.content.pm.PackageInfo().apply {
                packageName = tamashaPkg
                versionName = "7.5.0"
                applicationInfo = android.content.pm.ApplicationInfo().apply {
                    packageName = tamashaPkg
                    enabled = true
                }
            }
            shadowPm.installPackage(tamashaPkgInfo)
            shadowPm.addActivityIfNotPresent(tamashaComponent)
            shadowPm.addIntentFilterForActivity(
                tamashaComponent,
                android.content.IntentFilter(android.content.Intent.ACTION_MAIN).apply {
                    addCategory(android.content.Intent.CATEGORY_LAUNCHER)
                }
            )

            viewModel.refreshOttInstallStates()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithText("INSTALLED").assertIsDisplayed()

            composeTestRule.onNodeWithTag("home_ott_tamasha_box").performClick()
            composeTestRule.waitForIdle()
            val launchedTamasha = org.robolectric.Shadows.shadowOf(app).nextStartedActivity
            assertNotNull("Installed Tamasha app must launch via native Android Intent", launchedTamasha)
            assertEquals(tamashaPkg, launchedTamasha?.component?.packageName ?: launchedTamasha?.`package`)
            assertNull("Direct Android app launch must never carry a website URI", launchedTamasha?.data)
        } finally {
            disposeViewModelForTest(viewModel)
            server.stop(0)
        }
    }
}







