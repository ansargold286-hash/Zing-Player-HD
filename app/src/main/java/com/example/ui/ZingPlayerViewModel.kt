package com.example.ui

import android.Manifest
import android.app.Application
import android.content.ContentValues
import android.content.Context
import android.content.IntentSender
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.media.AudioManager
import android.media.MediaMetadataRetriever
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.SystemClock
import android.provider.MediaStore
import androidx.annotation.OptIn
import androidx.annotation.VisibleForTesting
import androidx.compose.runtime.Immutable
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.text.CueGroup
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.SeekParameters
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import com.example.BuildConfig
import com.example.audio.BoostAudioProcessor
import com.example.media.CornerWatermarkBlurGlEffect
import com.example.data.CapturedYouTubeStream
import com.example.data.DeviceDeleteResult
import com.example.data.DeviceVideoFileDeleter
import com.example.data.DeviceVideoFileTransfer
import com.example.data.DeviceVideoScanner
import com.example.data.DownloadQueueController
import com.example.data.DownloadQueueSnapshot
import com.example.data.GitHubReleaseInfo
import com.example.data.GitHubUpdateChecker
import com.example.data.UpdateCheckResult
import com.example.data.UserPreferences
import com.example.data.UserPreferencesRepository
import com.example.data.VideoCacheRepository
import com.example.data.VideoDownloadManager
import com.example.data.VideoDownloadOutcome
import com.example.data.YouTubePlaylistEntry
import com.example.data.YouTubeQualityOption
import com.example.model.AspectMode
import com.example.model.BottomNavTab
import com.example.model.HomeVideoCategory
import com.example.model.MediaAccessState
import com.example.model.ProceduralScene
import com.example.model.SelectionClipboardMode
import com.example.model.ThumbnailSource
import com.example.model.VideoItem
import android.content.Intent
import androidx.media3.common.MimeTypes
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.source.BehindLiveWindowException
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import com.example.data.FallbackZingKidsAiRepository
import com.example.data.M3u8ResolvedStream
import com.example.data.ResolvedPlayableYouTubeStream
import com.example.data.YouTubePlaylistResolvedResult
import com.example.data.YouTubeZingKidsEpisodeFetcher
import com.example.data.ZingKidsAiRepository
import com.example.data.ZingKidsEpisodeFetchResult
import com.example.data.ZingKidsEpisodeFetcher
import com.example.model.ZingKidsBlockSchedule
import com.example.model.ZingKidsPlaylistSchedule
import com.example.model.ZingKidsScheduler
import com.example.model.ZingTvActiveWindow
import com.example.model.ZingTvBreakPromoCampaign
import com.example.model.ZingTvBroadcastSnapshot
import com.example.model.ZingTvGuideEntry
import com.example.model.ZingTvLibrary
import com.example.model.ZingTvPromoOverlayState
import com.example.model.ZingTvScheduledSlot
import com.example.model.ZingTvScheduler
import com.example.ott.OttAppId
import com.example.ott.OttAppInstallState
import com.example.ott.OttAppManager
import com.example.ui.remote.RemoteControlController
import com.example.model.classifyHomeVideoCategory
import com.example.model.formatDurationClock
import com.example.model.nextNonRepeatingShortIndex
import android.provider.OpenableColumns
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.coroutines.coroutineContext
import kotlin.math.roundToInt

sealed interface UpdateDownloadState {
    data object Idle : UpdateDownloadState
    data class Downloading(val progress: Int) : UpdateDownloadState
    data class ReadyToInstall(val apkFilePath: String?) : UpdateDownloadState
}

@Immutable
data class FolderGroup(
    val name: String,
    val videos: List<VideoItem>
)

@Immutable
data class PlaybackProgress(
    val currentPositionSec: Long = 0L,
    val durationSec: Long = 1L
)

@Immutable
data class PendingSystemDeleteRequest(
    val requestId: Long,
    val intentSender: IntentSender,
    val targetVideoIds: Set<String>,
    val fromShorts: Boolean,
    val fromCutMove: Boolean = false
)

@Immutable
data class ZingUiState(
    val videos: List<VideoItem> = emptyList(),
    val filteredVideos: List<VideoItem> = emptyList(),
    val shortVideos: List<VideoItem> = emptyList(),
    val tvShowVideos: List<VideoItem> = emptyList(),
    val movieVideos: List<VideoItem> = emptyList(),
    val folderGroups: List<FolderGroup> = emptyList(),
    val activeBottomTab: BottomNavTab = BottomNavTab.HOME,
    val selectedFolderName: String? = null,
    val selectedHomeCategory: HomeVideoCategory? = null,
    val showSettingsDialog: Boolean = false,
    val showDownloaderDialog: Boolean = false,
    val showDownloadsDialog: Boolean = false,
    val showDownloadSettings: Boolean = false,
    val downloaderPrefillUrl: String? = null,
    val youtubeInitialUrl: String = "https://m.youtube.com",
    val tiktokInitialUrl: String = "https://www.tiktok.com",
    val downloaderProgress: Int? = null,
    val downloaderStatusMessage: String? = null,
    val downloaderErrorMessage: String? = null,
    val activeDownloads: List<ActiveDownloadItem> = emptyList(),
    val completedDownloads: List<CompletedDownloadItem> = emptyList(),
    val youtubeInspectedQualities: List<YouTubeQualityOption> = emptyList(),
    val isInspectingYoutubeQualities: Boolean = false,
    val youtubeQualitiesInspectError: String? = null,
    val youtubeInspectedPlayerJson: String? = null,
    val youtubeInspectedVideoId: String? = null,
    val youtubeInspectedTitle: String? = null,
    val youtubePlaylistEntries: List<YouTubePlaylistEntry> = emptyList(),
    val isResolvingPlaylist: Boolean = false,
    val youtubePlaylistError: String? = null,
    val lastDownloadedTitle: String? = null,
    val lastDownloadedFolderName: String? = null,
    val lastDownloadedMediaUri: String? = null,
    val lastDownloadedSizeBytes: Long = 0L,
    val resumePromptVideo: VideoItem? = null,
    val resumePromptPositionSec: Long = 0L,
    val mediaAccessState: MediaAccessState = MediaAccessState.NOT_GRANTED,
    val isScanningDeviceMedia: Boolean = false,
    val isRefreshingHome: Boolean = false,
    val cacheInitialized: Boolean = false,
    val prefsLoaded: Boolean = false,
    val isSearchOpen: Boolean = false,
    val searchQuery: String = "",
    val preferences: UserPreferences = UserPreferences(),
    val deletedVideos: List<VideoItem> = emptyList(),
    val filteredDeletedVideos: List<VideoItem> = emptyList(),
    val selectedVideoIds: Set<String> = emptySet(),
    val clipboardMode: SelectionClipboardMode? = null,
    val clipboardVideos: List<VideoItem> = emptyList(),
    val isTransferringVideos: Boolean = false,
    val showDeleteSelectedDialog: Boolean = false,
    val showDeletedVideosScreen: Boolean = false,
    val isDeletedSearchOpen: Boolean = false,
    val deletedSearchQuery: String = "",
    val selectedDeletedVideoId: String? = null,
    val pendingSystemDeleteRequest: PendingSystemDeleteRequest? = null,
    val currentVideo: VideoItem? = null,
    val isShortsActive: Boolean = false,
    val shortsCurrentIndex: Int = 0,
    val shortsTargetPage: Int = 0,
    val shortsScrollTrigger: Int = 0,
    val shortsPlayedInCycleIds: Set<String> = emptySet(),
    val shortsAutoScroll: Boolean = true,
    val shortsAudioMuted: Boolean = false,
    val shortsDeleteConfirmVideo: VideoItem? = null,
    val shouldAutoRestoreShortsOnLaunch: Boolean = false,
    val isPlaying: Boolean = false,
    val isPlayWhenReady: Boolean = false,
    val isBuffering: Boolean = false,
    val speedOptions: List<Float> = listOf(1.0f, 1.25f, 1.5f, 2.0f, 0.5f),
    val playbackSpeed: Float = 1.0f,
    val brightnessOptions: List<Int> = listOf(100, 80, 60, 40),
    val brightnessPercent: Int = 100,
    val rotationDegrees: Int = 0,
    val isRotationLocked: Boolean = false,
    val subtitlesEnabled: Boolean = false,
    val liveCueText: String? = null,
    val controlsLocked: Boolean = false,
    val volumePercent: Int = 75,
    val previousVolumeBeforeMute: Int = 75,
    val aspectMode: AspectMode = AspectMode.AUTO,
    val detectedPortrait: Boolean? = null,
    val detectedAspectRatio: Float? = null,
    val isPreviewFallbackMode: Boolean = false,
    val playbackErrorMessage: String? = null,
    val toastMessage: String? = null,
    val repeatMode: Int = Player.REPEAT_MODE_ONE,
    val isHeadphoneMode: Boolean = false,
    val isAudioOnlyMode: Boolean = false,
    val isBackgroundPlayEnabled: Boolean = true,
    val isQuickRowExpanded: Boolean = false,
    val showPlayerControls: Boolean = true,
    val isSpeedBoostActive: Boolean = false,
    val availableUpdate: GitHubReleaseInfo? = null,
    val updatePopupVisible: Boolean = false,
    val updateDownloadState: UpdateDownloadState = UpdateDownloadState.Idle,
    val isCheckingUpdates: Boolean = false,
    val updateCheckStatus: String? = null,
    val isZingTvActive: Boolean = false,
    val zingTvLibrary: ZingTvLibrary = ZingTvLibrary(emptyList(), emptyList()),
    val zingTvSnapshot: ZingTvBroadcastSnapshot? = null,
    val zingTvActiveWindow: ZingTvActiveWindow? = null,
    val zingTvGuideEntries: List<ZingTvGuideEntry> = emptyList(),
    val zingTvPromoOverlay: ZingTvPromoOverlayState? = null,
    val zingTvPrebufferedSlotId: String? = null,
    val showTvChannelScheduleDialog: Boolean = false,
    val isZingKidsActive: Boolean = false,
    val zingKidsSeriesName: String? = null,
    val zingKidsSnapshot: ZingTvBroadcastSnapshot? = null,
    val zingKidsActiveWindow: ZingTvActiveWindow? = null,
    val zingKidsGuideEntries: List<ZingTvGuideEntry> = emptyList(),
    val zingKidsIsLoading: Boolean = false,
    val zingKidsErrorMessage: String? = null,
    val zingKidsAiNotice: String? = null,
    val zingKidsPlaylistUrl: String? = null,
    val zingKidsPlaylistTitle: String? = null,
    val zingKidsPlaylistVideoCount: Int = 0,
    val zingKidsSavedVideos: List<VideoItem> = emptyList(),
    val zingKidsEditingItemId: String? = null,
    val zingKidsIsOffline: Boolean = false,
    val zingKidsIsUpdatingPlaylist: Boolean = false,
    val zingKidsPlaylistError: String? = null,
    val showZingKidsPlaylistDialog: Boolean = false,
    val ottAppInstallStates: Map<OttAppId, OttAppInstallState> = emptyMap(),
    val activeOttAppId: OttAppId? = null,
    val ottAppChannels: List<VideoItem> = emptyList(),
    val ottAppSelectedChannelId: String? = null,
    val ottAppIsLoading: Boolean = false,
    val ottAppErrorMessage: String? = null,
    val showOttAddStreamDialog: Boolean = false
)

@OptIn(UnstableApi::class)
class ZingPlayerViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val prefsRepo = UserPreferencesRepository(appContext)
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

    private val boostAudioProcessor = BoostAudioProcessor()
    private var videoWatermarkBlurEnabled: Boolean = false

    val exoPlayer: ExoPlayer = ExoPlayer.Builder(
        appContext,
        object : DefaultRenderersFactory(appContext) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean
            ): AudioSink {
                return DefaultAudioSink.Builder(context)
                    .setAudioProcessors(arrayOf(boostAudioProcessor))
                    .build()
            }
        }
    ).setLoadControl(
        DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                2_000,
                30_000,
                250,
                500
            )
            .build()
    ).build().apply {
        setSeekParameters(SeekParameters.CLOSEST_SYNC)
        setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                .build(),
            true
        )
    }

    private val _uiState = MutableStateFlow(ZingUiState())
    val uiState: StateFlow<ZingUiState> = _uiState.asStateFlow()

    private val _playbackProgress = MutableStateFlow(PlaybackProgress())
    val playbackProgress: StateFlow<PlaybackProgress> = _playbackProgress.asStateFlow()

    val remoteController: RemoteControlController = RemoteControlController()

    private val downloadController = DownloadQueueController.getInstance(appContext)
    private var downloadControllerJob: Job? = null
    private var lastDownloadToastSeq: Long = 0L
    private var lastDownloadRefreshSeq: Long = 0L

    private var tickerJob: Job? = null
    private var periodicUpdateJob: Job? = null
    private var toastJob: Job? = null
    private var scanJob: Job? = null
    private var filterJob: Job? = null
    private var seekDebounceJob: Job? = null
    private var inspectQualitiesJob: Job? = null

    private val prefLock = Any()
    private val prefWriteMutex = Mutex()
    private var pendingCustomDownloadOverride: Pair<String?, String?>? = null
    private var hasPendingCustomDownloadOverride: Boolean = false
    private var customDownloadWriteSeq: Long = 0L
    private var pendingAllowWifiOverride: Boolean? = null
    private var allowWifiWriteSeq: Long = 0L
    private var pendingAllowMobileDataOverride: Boolean? = null
    private var allowMobileDataWriteSeq: Long = 0L
    private var pendingMaxConcurrentOverride: Int? = null
    private var maxConcurrentWriteSeq: Long = 0L
    private var pendingBreakPromoOverride: ZingTvBreakPromoCampaign? = null
    private var hasPendingBreakPromoOverride: Boolean = false
    private var breakPromoWriteSeq: Long = 0L
    private var pendingKidsPlaylistOverride: ZingKidsPlaylistSchedule? = null
    private var hasPendingKidsPlaylistOverride: Boolean = false
    private var kidsPlaylistWriteSeq: Long = 0L

    private var isScrubbing: Boolean = false
    private var pendingSeekTargetMs: Long? = null
    private var appliedInitialPrefs = false
    private var hasInitializedLibrary = false
    private var lastUpdateCheckElapsedMs = 0L
    private var lastMediaSyncElapsedMs = 0L
    private var lastSavedPosElapsedMs = 0L
    private var speedBeforeBoost: Float? = null
    private var shouldResumeOnForeground: Boolean = false
    private var skipDeviceSyncForTest: Boolean = false
    private var rawLibraryVideos: List<VideoItem> = emptyList()
    private val knownVideosById = LinkedHashMap<String, VideoItem>()
    private var shortsWasPlayingBeforeDeleteDialog: Boolean = false
    private var pendingRestoreShortId: String? = null
    private var pendingRestoreShortPositionMs: Long = 0L
    private var lastExitedShortId: String? = null
    private var lastExitedShortPositionMs: Long = 0L
    private val sessionPermanentlyRemovedIds = LinkedHashSet<String>()
    private var zingTvTimeProvider: () -> Long = { System.currentTimeMillis() }
    private var zingTvTimeZone: TimeZone = TimeZone.getDefault()
    private var zingTvLoadedVideoId: String? = null
    private var zingTvWasInBreak: Boolean = false
    private var zingTvBreakPromoKey: String? = null
    private var zingTvBreakPromoFinishedKey: String? = null
    private var zingTvLastExpiredPromoPrunedId: String? = null
    private var lastHomeTvSummaryTickMs: Long = 0L
    private var zingTvPrebufferJob: Job? = null
    private var zingTvLastPrebufferedKey: String? = null
    private var zingTvBufferingStallMs: Long = 0L

    private data class CachedResolvedKidsStream(
        val stream: ResolvedPlayableYouTubeStream,
        val resolvedAtMs: Long,
        val attemptCount: Int
    )

    private var zingKidsAiRepository: ZingKidsAiRepository = FallbackZingKidsAiRepository()
    private var zingKidsEpisodeFetcher: ZingKidsEpisodeFetcher = YouTubeZingKidsEpisodeFetcher(appContext)
    private var zingKidsPlaylistResolver: suspend (String) -> YouTubePlaylistResolvedResult = { url ->
        VideoDownloadManager.resolveYouTubePlaylistWithDetails(
            context = appContext,
            playlistUrlOrId = url
        )
    }
    private var zingKidsWatchMetadataResolver: suspend (String) -> YouTubePlaylistEntry? = { url ->
        VideoDownloadManager.resolveYouTubeWatchVideoMetadata(
            context = appContext,
            watchUrlOrId = url
        )
    }
    private var zingKidsM3u8Resolver: suspend (String) -> List<M3u8ResolvedStream> = { rawInput ->
        VideoDownloadManager.resolveM3u8StreamEntries(rawInput)
    }
    private var zingKidsInternetCheck: () -> Boolean = ::isSystemInternetConnected
    private var zingKidsNetworkCallback: ConnectivityManager.NetworkCallback? = null
    private val zingKidsBlocksByIndex = LinkedHashMap<Long, ZingKidsBlockSchedule>()
    private val zingKidsInFlightBlockIndices = HashSet<Long>()
    private val zingKidsFailedBlocks = HashMap<Long, String>()
    private var zingKidsBlockLoadJob: Job? = null
    private var zingKidsPlaylistLoadJob: Job? = null
    private var zingKidsStreamResolveJob: Job? = null
    private var zingKidsLoadedVideoId: String? = null
    private var zingKidsLoadedSlotStartMs: Long = Long.MIN_VALUE
    private var zingKidsWasInBreak: Boolean = false
    private var zingKidsBufferingStallMs: Long = 0L
    private var zingKidsResolvingVideoId: String? = null
    private var zingKidsItemSeq: Long = 0L
    private var zingKidsLiveWindowRecoveryCount: Int = 0
    private val zingKidsResolvedStreamsById = HashMap<String, CachedResolvedKidsStream>()
    private val zingKidsRetriedVideoIds = HashSet<String>()
    private var zingKidsHomePrefetchRequested: Boolean = false
    private var lastHomeKidsSummaryTickMs: Long = 0L

    private var ottDirectoryLoadJob: Job? = null
    private var ottDirectoryCache: List<M3u8ResolvedStream>? = null
    private var ottLiveWindowRecoveryCount: Int = 0
    private var ottM3uResolver: suspend (String) -> List<M3u8ResolvedStream> = { rawInput ->
        VideoDownloadManager.resolveM3u8StreamEntries(rawInput)
    }

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (!_uiState.value.isPreviewFallbackMode) {
                _uiState.update { it.copy(isPlaying = isPlaying) }
            }
        }

        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            if (!_uiState.value.isPreviewFallbackMode) {
                _uiState.update { it.copy(isPlayWhenReady = playWhenReady) }
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            val buffering = playbackState == Player.STATE_BUFFERING && !_uiState.value.isPreviewFallbackMode
            val realDurationSec = if (exoPlayer.duration != C.TIME_UNSET && exoPlayer.duration > 0L) {
                (exoPlayer.duration / 1000L).coerceAtLeast(1L)
            } else {
                _playbackProgress.value.durationSec
            }
            _uiState.update { it.copy(isBuffering = buffering) }
            if (realDurationSec != _playbackProgress.value.durationSec) {
                _playbackProgress.update { it.copy(durationSec = realDurationSec) }
            }
            if (playbackState == Player.STATE_READY && !_uiState.value.isPreviewFallbackMode) {
                val curState = _uiState.value
                if (curState.isZingKidsActive) {
                    zingKidsLiveWindowRecoveryCount = 0
                    reconcileActiveKidsPlaylistDurationFromPlayer()
                }
            }
            if (playbackState == Player.STATE_ENDED && !_uiState.value.isPreviewFallbackMode) {
                val curState = _uiState.value
                if (curState.isZingTvActive) {
                    val curBreak = curState.zingTvSnapshot as? ZingTvBroadcastSnapshot.CommercialBreak
                    if (curBreak != null && curBreak.isBreakPromoPlaying && zingTvBreakPromoKey != null) {
                        zingTvBreakPromoFinishedKey = zingTvBreakPromoKey
                        exoPlayer.playWhenReady = false
                        exoPlayer.pause()
                    }
                    syncZingTvScheduleNow()
                } else if (curState.isZingKidsActive) {
                    handleZingKidsVideoEnded()
                } else if (curState.isShortsActive) {
                    handleShortVideoEnded()
                } else if (curState.repeatMode == Player.REPEAT_MODE_OFF) {
                    curState.currentVideo?.let { finished ->
                        persistVideoPosition(finished.id, 0L)
                    }
                    if (curState.preferences.autoPlayNext) {
                        stepVideo(1)
                    } else {
                        exoPlayer.seekTo(0L)
                        exoPlayer.pause()
                        _uiState.update { it.copy(isPlaying = false) }
                        _playbackProgress.update { it.copy(currentPositionSec = 0L) }
                    }
                }
            }
        }

        override fun onVideoSizeChanged(videoSize: VideoSize) {
            if (videoSize.width > 0 && videoSize.height > 0) {
                val effectiveWidth = (videoSize.width * videoSize.pixelWidthHeightRatio).coerceAtLeast(1f)
                val ratio = (effectiveWidth / videoSize.height.toFloat()).coerceIn(0.25f, 4.0f)
                _uiState.update {
                    it.copy(
                        detectedPortrait = ratio < 1f,
                        detectedAspectRatio = ratio
                    )
                }
            }
        }

        override fun onCues(cueGroup: CueGroup) {
            val text = cueGroup.cues.mapNotNull { it.text?.toString() }
                .joinToString("\n")
                .takeIf { it.isNotBlank() }
            if (text != _uiState.value.liveCueText) {
                _uiState.update { it.copy(liveCueText = text) }
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            if (videoWatermarkBlurEnabled && CornerWatermarkBlurGlEffect.isVideoFrameProcessingError(error)) {
                videoWatermarkBlurEnabled = false
                val resumePosMs = exoPlayer.currentPosition.coerceAtLeast(0L)
                val shouldPlay = exoPlayer.playWhenReady
                runCatching {
                    exoPlayer.setVideoEffects(emptyList())
                    if (exoPlayer.mediaItemCount > 0) {
                        exoPlayer.seekTo(resumePosMs)
                        exoPlayer.prepare()
                        exoPlayer.playWhenReady = shouldPlay
                    }
                }
                return
            }
            val state = _uiState.value
            if (state.isZingKidsActive) {
                val activeKidsProgram = state.currentVideo
                val isBehindLiveWindow = error.errorCode == PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW ||
                    error.cause is BehindLiveWindowException
                if (isBehindLiveWindow && zingKidsLiveWindowRecoveryCount < 3) {
                    zingKidsLiveWindowRecoveryCount += 1
                    exoPlayer.seekToDefaultPosition()
                    exoPlayer.prepare()
                    exoPlayer.playWhenReady = true
                    return
                }
                if (activeKidsProgram != null &&
                    VideoDownloadManager.isYouTubeUrl(activeKidsProgram.mediaUrl) &&
                    zingKidsRetriedVideoIds.add(activeKidsProgram.id)
                ) {
                    zingKidsResolvedStreamsById.remove(activeKidsProgram.id)
                    val targetPosMs = (state.zingKidsSnapshot as? ZingTvBroadcastSnapshot.Playing)?.contentPositionMs ?: 0L
                    resolveAndPlayZingKidsEpisode(
                        program = activeKidsProgram,
                        targetPosMs = targetPosMs,
                        forceFresh = true
                    )
                    return
                }
                exoPlayer.playWhenReady = false
                exoPlayer.stop()
                exoPlayer.clearMediaItems()
                _uiState.update {
                    it.copy(
                        isBuffering = false,
                        isPreviewFallbackMode = false,
                        isPlaying = false,
                        isPlayWhenReady = false,
                        playbackErrorMessage = error.localizedMessage ?: "No Signal — Stream stopped or unavailable"
                    )
                }
                return
            }
            if (state.activeOttAppId != null) {
                val isBehindLiveWindow = error.errorCode == PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW ||
                    error.cause is BehindLiveWindowException
                if (isBehindLiveWindow && ottLiveWindowRecoveryCount < 3) {
                    ottLiveWindowRecoveryCount += 1
                    exoPlayer.seekToDefaultPosition()
                    exoPlayer.prepare()
                    exoPlayer.playWhenReady = true
                    return
                }
                exoPlayer.playWhenReady = false
                exoPlayer.stop()
                exoPlayer.clearMediaItems()
                _uiState.update {
                    it.copy(
                        isBuffering = false,
                        isPreviewFallbackMode = false,
                        isPlaying = false,
                        isPlayWhenReady = false,
                        ottAppErrorMessage = error.localizedMessage ?: "Stream unavailable — select another channel or add an M3U8 stream"
                    )
                }
                return
            }
            val isBroadcast = state.isZingTvActive
            _uiState.update {
                it.copy(
                    isBuffering = false,
                    isPreviewFallbackMode = true,
                    isPlaying = isBroadcast,
                    isPlayWhenReady = isBroadcast,
                    playbackErrorMessage = error.localizedMessage ?: "Unable to play video"
                )
            }
            if (!isBroadcast) {
                showToast("Unable to decode video format")
            }
        }
    }

    init {
        val initialVolPct = (readSystemVolumeFraction() * 100f).roundToInt().coerceIn(0, 100)
        _uiState.update {
            it.copy(
                volumePercent = initialVolPct,
                previousVolumeBeforeMute = if (initialVolPct > 0) initialVolPct else 75
            )
        }
        videoWatermarkBlurEnabled = CornerWatermarkBlurGlEffect.applyToPlayerIfSupported(exoPlayer)
        exoPlayer.addListener(playerListener)
        exoPlayer.volume = if (initialVolPct == 0) 0f else 1.0f
        exoPlayer.repeatMode = Player.REPEAT_MODE_ONE
        refreshOttInstallStates()

        viewModelScope.launch {
            prefsRepo.preferencesFlow.collect { rawPrefs ->
                val withSession = if (sessionPermanentlyRemovedIds.isEmpty()) {
                    rawPrefs
                } else {
                    rawPrefs.copy(
                        permanentlyRemovedIds = rawPrefs.permanentlyRemovedIds + sessionPermanentlyRemovedIds,
                        deletedVideoIds = rawPrefs.deletedVideoIds - sessionPermanentlyRemovedIds
                    )
                }
                val prefs = applyAndReconcilePendingPrefs(withSession)
                val firstLoad = !appliedInitialPrefs
                val deletionSetsChanged =
                    prefs.deletedVideoIds != _uiState.value.preferences.deletedVideoIds ||
                        prefs.permanentlyRemovedIds != _uiState.value.preferences.permanentlyRemovedIds
                val schedulesChanged =
                    prefs.zingTvScheduledSlots != _uiState.value.preferences.zingTvScheduledSlots ||
                        prefs.zingTvBreakPromo != _uiState.value.preferences.zingTvBreakPromo
                val kidsPlaylistChanged =
                    prefs.zingKidsPlaylistSchedule != _uiState.value.preferences.zingKidsPlaylistSchedule
                val tvLibNow = _uiState.value.zingTvLibrary
                val nowMs = zingTvTimeProvider()
                val activePromo = resolveActiveBreakPromoAndPrune(prefs, nowMs)
                val effectivePrefs = if (prefs.zingTvBreakPromo != null && activePromo == null) {
                    prefs.copy(zingTvBreakPromo = null)
                } else {
                    prefs
                }
                val updatedTvSnap = if (schedulesChanged || firstLoad) {
                    ZingTvScheduler.resolveAt(nowMs, tvLibNow, zingTvTimeZone, effectivePrefs.zingTvScheduledSlots, activePromo)
                } else null
                val updatedTvWin = if (schedulesChanged || firstLoad) {
                    ZingTvScheduler.resolveActiveWindowAt(nowMs, tvLibNow, effectivePrefs.zingTvScheduledSlots, zingTvTimeZone)
                } else null
                val updatedTvGuide = if (schedulesChanged || firstLoad) {
                    ZingTvScheduler.buildNineItemScheduleBar(nowMs, tvLibNow, effectivePrefs.zingTvScheduledSlots, zingTvTimeZone)
                } else null
                val updatedTvPromo = if (schedulesChanged || firstLoad) {
                    ZingTvScheduler.resolveActivePromoOverlay(nowMs, effectivePrefs.zingTvScheduledSlots)
                } else null
                val customKidsPlaylist = effectivePrefs.zingKidsPlaylistSchedule
                val updatedKidsSnap = if ((kidsPlaylistChanged || firstLoad) && customKidsPlaylist != null) {
                    ZingKidsScheduler.resolveAt(nowMs, zingKidsBlocksByIndex, zingTvTimeZone, customKidsPlaylist)
                } else null
                val updatedKidsWin = if ((kidsPlaylistChanged || firstLoad) && customKidsPlaylist != null) {
                    ZingKidsScheduler.resolveActiveWindowAt(nowMs, zingKidsBlocksByIndex, zingTvTimeZone, customKidsPlaylist)
                } else null
                val updatedKidsGuide = if ((kidsPlaylistChanged || firstLoad) && customKidsPlaylist != null) {
                    ZingKidsScheduler.buildNineItemScheduleBar(nowMs, zingKidsBlocksByIndex, zingTvTimeZone, customKidsPlaylist)
                } else null
                _uiState.update { state ->
                    if (firstLoad) {
                        appliedInitialPrefs = true
                        exoPlayer.setPlaybackSpeed(effectivePrefs.defaultPlaybackSpeed)
                        lastExitedShortId = effectivePrefs.lastShortVideoId
                        lastExitedShortPositionMs = effectivePrefs.lastShortPositionMs
                        if (effectivePrefs.lastActiveRouteIsShorts) {
                            pendingRestoreShortId = effectivePrefs.lastShortVideoId
                            pendingRestoreShortPositionMs = effectivePrefs.lastShortPositionMs
                        }
                        state.copy(
                            preferences = effectivePrefs,
                            prefsLoaded = true,
                            aspectMode = effectivePrefs.defaultAspectMode,
                            playbackSpeed = effectivePrefs.defaultPlaybackSpeed,
                            subtitlesEnabled = effectivePrefs.subtitlesDefaultOn,
                            shortsAutoScroll = effectivePrefs.shortsAutoScroll,
                            shouldAutoRestoreShortsOnLaunch = effectivePrefs.lastActiveRouteIsShorts,
                            zingTvSnapshot = updatedTvSnap ?: state.zingTvSnapshot,
                            zingTvActiveWindow = updatedTvWin ?: state.zingTvActiveWindow,
                            zingTvGuideEntries = updatedTvGuide ?: state.zingTvGuideEntries,
                            zingTvPromoOverlay = updatedTvPromo,
                            zingKidsPlaylistUrl = customKidsPlaylist?.playlistUrl,
                            zingKidsPlaylistTitle = customKidsPlaylist?.playlistTitle,
                            zingKidsPlaylistVideoCount = customKidsPlaylist?.episodes?.size ?: 0,
                            zingKidsSavedVideos = customKidsPlaylist?.episodes.orEmpty(),
                            zingKidsEditingItemId = state.zingKidsEditingItemId?.takeIf { editId ->
                                customKidsPlaylist?.episodes?.any { it.id == editId } == true
                            },
                            zingKidsSeriesName = customKidsPlaylist?.playlistTitle ?: state.zingKidsSeriesName,
                            zingKidsSnapshot = updatedKidsSnap ?: state.zingKidsSnapshot,
                            zingKidsActiveWindow = updatedKidsWin ?: state.zingKidsActiveWindow,
                            zingKidsGuideEntries = updatedKidsGuide ?: state.zingKidsGuideEntries,
                            zingKidsAiNotice = if (customKidsPlaylist != null) {
                                buildKidsCustomNotice(customKidsPlaylist)
                            } else {
                                state.zingKidsAiNotice
                            }
                        )
                    } else {
                        state.copy(
                            preferences = effectivePrefs,
                            prefsLoaded = true,
                            zingTvSnapshot = updatedTvSnap ?: state.zingTvSnapshot,
                            zingTvActiveWindow = updatedTvWin ?: state.zingTvActiveWindow,
                            zingTvGuideEntries = updatedTvGuide ?: state.zingTvGuideEntries,
                            zingTvPromoOverlay = if (schedulesChanged) updatedTvPromo else state.zingTvPromoOverlay,
                            zingKidsPlaylistUrl = customKidsPlaylist?.playlistUrl,
                            zingKidsPlaylistTitle = customKidsPlaylist?.playlistTitle,
                            zingKidsPlaylistVideoCount = customKidsPlaylist?.episodes?.size ?: 0,
                            zingKidsSavedVideos = customKidsPlaylist?.episodes.orEmpty(),
                            zingKidsEditingItemId = state.zingKidsEditingItemId?.takeIf { editId ->
                                customKidsPlaylist?.episodes?.any { it.id == editId } == true
                            },
                            zingKidsSeriesName = if (kidsPlaylistChanged) {
                                customKidsPlaylist?.playlistTitle
                            } else {
                                state.zingKidsSeriesName
                            },
                            zingKidsSnapshot = updatedKidsSnap ?: state.zingKidsSnapshot,
                            zingKidsActiveWindow = updatedKidsWin ?: state.zingKidsActiveWindow,
                            zingKidsGuideEntries = updatedKidsGuide ?: state.zingKidsGuideEntries,
                            zingKidsAiNotice = if (kidsPlaylistChanged && customKidsPlaylist != null) {
                                buildKidsCustomNotice(customKidsPlaylist)
                            } else {
                                state.zingKidsAiNotice
                            }
                        )
                    }
                }
                if (effectivePrefs.ottCustomStreams != _uiState.value.preferences.ottCustomStreams &&
                    _uiState.value.activeOttAppId != null
                ) {
                    rebuildActiveOttChannelList()
                }
                if (firstLoad) {
                    downloadController.updatePreferencesFromUi(effectivePrefs)
                    initializeVideoLibraryFromCacheThenSync()
                    if (effectivePrefs.autoCheckUpdates) {
                        checkForGitHubUpdate(repoOverride = effectivePrefs.githubRepoSlug, silent = true)
                    }
                    startPeriodicUpdateSync()
                } else {
                    downloadController.updatePreferencesFromUi(effectivePrefs)
                    if (deletionSetsChanged && rawLibraryVideos.isNotEmpty()) {
                        applyVideoListOffMainThread(
                            newVideos = rawLibraryVideos,
                            accessState = _uiState.value.mediaAccessState,
                            isScanning = _uiState.value.isScanningDeviceMedia,
                            cacheReady = _uiState.value.cacheInitialized
                        )
                    } else if (schedulesChanged && _uiState.value.isZingTvActive) {
                        syncZingTvScheduleNow()
                    }
                    if (kidsPlaylistChanged) {
                        zingKidsLoadedVideoId = null
                        zingKidsWasInBreak = false
                        zingKidsResolvingVideoId = null
                        if (customKidsPlaylist == null) {
                            ensureZingKidsBlocksLoaded(nowMs, forceReloadCurrent = true)
                        }
                        if (_uiState.value.isZingKidsActive) {
                            syncZingKidsScheduleNow(forcePrepare = true)
                        } else {
                            refreshZingKidsUiSummaryAt(nowMs)
                        }
                    }
                }
            }
        }

        downloadController.onUiConsumerAttached()
        val initialSnap = downloadController.snapshot.value
        lastDownloadToastSeq = initialSnap.toastSeq
        lastDownloadRefreshSeq = initialSnap.libraryRefreshSeq
        syncDownloadSnapshotNow(initialSnap)
        downloadControllerJob = viewModelScope.launch {
            downloadController.snapshot.collect { snap ->
                val newToast = if (snap.toastSeq != lastDownloadToastSeq) {
                    lastDownloadToastSeq = snap.toastSeq
                    snap.lastToastMessage
                } else {
                    null
                }
                val shouldRefreshLib = snap.libraryRefreshSeq != lastDownloadRefreshSeq
                if (shouldRefreshLib) {
                    lastDownloadRefreshSeq = snap.libraryRefreshSeq
                }
                syncDownloadSnapshotNow(snap)
                if (!newToast.isNullOrBlank()) {
                    showToast(newToast)
                }
                if (shouldRefreshLib && hasMediaPermission()) {
                    refreshDeviceVideosInBackground(
                        showSpinner = false,
                        showFeedbackToast = false,
                        forceScan = true
                    )
                }
            }
        }

        startPositionTicker()
    }

    fun requiredVideoPermission(): String {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_VIDEO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }
    }

    fun hasMediaPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            appContext,
            requiredVideoPermission()
        ) == PackageManager.PERMISSION_GRANTED
    }

    private fun initializeVideoLibraryFromCacheThenSync() {
        if (skipDeviceSyncForTest) return
        if (hasInitializedLibrary) return
        hasInitializedLibrary = true

        if (!hasMediaPermission()) {
            val stateIfPrompted = if (_uiState.value.preferences.hasPromptedMediaPermission) {
                MediaAccessState.DENIED
            } else {
                MediaAccessState.NOT_GRANTED
            }
            _uiState.update {
                it.copy(
                    mediaAccessState = stateIfPrompted,
                    cacheInitialized = true,
                    isScanningDeviceMedia = false
                )
            }
            return
        }

        viewModelScope.launch {
            val cached = VideoCacheRepository.loadCachedVideos(appContext)
            if (cached.isNotEmpty()) {
                applyVideoListOffMainThread(
                    newVideos = cached,
                    accessState = MediaAccessState.GRANTED,
                    isScanning = false,
                    cacheReady = true
                )
                refreshDeviceVideosInBackground(showSpinner = false, showFeedbackToast = false)
            } else {
                _uiState.update {
                    it.copy(
                        mediaAccessState = MediaAccessState.GRANTED,
                        cacheInitialized = true
                    )
                }
                refreshDeviceVideosInBackground(showSpinner = true, showFeedbackToast = false)
            }
        }
    }

    fun syncDeviceVideosIfPermitted() {
        if (skipDeviceSyncForTest) return
        if (!hasMediaPermission()) {
            val state = _uiState.value
            if (state.videos.isNotEmpty() || state.mediaAccessState == MediaAccessState.GRANTED) {
                viewModelScope.launch { VideoCacheRepository.clearCache(appContext) }
            }
            if (state.preferences.hasPromptedMediaPermission) {
                _uiState.update {
                    it.copy(
                        mediaAccessState = MediaAccessState.DENIED,
                        videos = emptyList(),
                        filteredVideos = emptyList(),
                        shortVideos = emptyList(),
                        tvShowVideos = emptyList(),
                        movieVideos = emptyList(),
                        folderGroups = emptyList(),
                        selectedFolderName = null,
                        isScanningDeviceMedia = false
                    )
                }
            }
            return
        }

        val currentState = _uiState.value
        val now = SystemClock.elapsedRealtime()
        if (currentState.videos.isEmpty() && !currentState.isScanningDeviceMedia) {
            if (!currentState.cacheInitialized) {
                initializeVideoLibraryFromCacheThenSync()
            } else {
                refreshDeviceVideosInBackground(showSpinner = true, showFeedbackToast = false)
            }
        } else if (now - lastMediaSyncElapsedMs >= 60_000L) {
            refreshDeviceVideosInBackground(showSpinner = false, showFeedbackToast = false)
        }
    }

    fun onMediaPermissionPromptLaunched() {
        viewModelScope.launch {
            prefsRepo.markMediaPermissionPrompted()
        }
    }

    fun onMediaPermissionResult(granted: Boolean) {
        viewModelScope.launch {
            prefsRepo.markMediaPermissionPrompted()
        }
        if (granted || hasMediaPermission()) {
            _uiState.update { it.copy(mediaAccessState = MediaAccessState.GRANTED) }
            refreshDeviceVideosInBackground(
                showSpinner = _uiState.value.videos.isEmpty(),
                showFeedbackToast = false
            )
        } else {
            _uiState.update {
                it.copy(
                    mediaAccessState = MediaAccessState.DENIED,
                    videos = emptyList(),
                    filteredVideos = emptyList(),
                    shortVideos = emptyList(),
                    tvShowVideos = emptyList(),
                    movieVideos = emptyList(),
                    folderGroups = emptyList(),
                    selectedFolderName = null,
                    isScanningDeviceMedia = false
                )
            }
        }
    }

    fun scanAllDeviceVideos(showFeedbackToast: Boolean = false) {
        if (!hasMediaPermission()) {
            _uiState.update {
                it.copy(
                    isScanningDeviceMedia = false,
                    videos = emptyList(),
                    filteredVideos = emptyList(),
                    shortVideos = emptyList(),
                    tvShowVideos = emptyList(),
                    movieVideos = emptyList(),
                    folderGroups = emptyList(),
                    selectedFolderName = null
                )
            }
            return
        }
        refreshDeviceVideosInBackground(
            showSpinner = _uiState.value.videos.isEmpty(),
            showFeedbackToast = showFeedbackToast,
            forceScan = true
        )
    }

    @VisibleForTesting
    fun applyScannedVideosForTest(items: List<VideoItem>) {
        skipDeviceSyncForTest = true
        rawLibraryVideos = items
        items.forEach { knownVideosById[it.id] = it }
        val prefs = _uiState.value.preferences
        val split = splitActiveAndDeleted(items, prefs.deletedVideoIds, prefs.permanentlyRemovedIds)
        val computed = computeProjectionsSync(split.active, _uiState.value.searchQuery)
        val filteredDeleted = filterDeletedVideosSync(split.deleted, _uiState.value.deletedSearchQuery)
        val zingTvLib = ZingTvScheduler.extractChannelLibrary(split.active)
        val nowMs = zingTvTimeProvider()
        val activePromo = resolveActiveBreakPromoAndPrune(prefs, nowMs)
        val zingTvSnap = ZingTvScheduler.resolveAt(nowMs, zingTvLib, zingTvTimeZone, prefs.zingTvScheduledSlots, activePromo)
        val zingTvWin = ZingTvScheduler.resolveActiveWindowAt(nowMs, zingTvLib, prefs.zingTvScheduledSlots, zingTvTimeZone)
        val zingTvGuide = ZingTvScheduler.buildNineItemScheduleBar(nowMs, zingTvLib, prefs.zingTvScheduledSlots, zingTvTimeZone)
        _uiState.update {
            it.copy(
                videos = split.active,
                filteredVideos = computed.filtered,
                shortVideos = computed.shorts,
                tvShowVideos = computed.tvShows,
                movieVideos = computed.movies,
                folderGroups = computed.folders,
                deletedVideos = split.deleted,
                filteredDeletedVideos = filteredDeleted,
                mediaAccessState = MediaAccessState.GRANTED,
                isScanningDeviceMedia = false,
                cacheInitialized = true,
                zingTvLibrary = zingTvLib,
                zingTvSnapshot = zingTvSnap,
                zingTvActiveWindow = zingTvWin,
                zingTvGuideEntries = zingTvGuide
            )
        }
        reconcileActiveShortsAfterLibraryChange()
        if (_uiState.value.isZingTvActive) {
            syncZingTvScheduleNow()
        }
    }

    fun refreshHomeContent() {
        if (_uiState.value.isRefreshingHome) return
        if (!hasMediaPermission()) {
            if (skipDeviceSyncForTest) {
                _uiState.update { it.copy(isRefreshingHome = true) }
                viewModelScope.launch {
                    try {
                        val currentVideos = _uiState.value.videos
                        val computed = withContext(Dispatchers.Default) {
                            computeProjectionsSync(currentVideos, _uiState.value.searchQuery)
                        }
                        _uiState.update {
                            it.copy(
                                filteredVideos = computed.filtered,
                                shortVideos = computed.shorts,
                                tvShowVideos = computed.tvShows,
                                movieVideos = computed.movies,
                                folderGroups = computed.folders,
                                isRefreshingHome = false
                            )
                        }
                        showToast("Home refreshed")
                    } finally {
                        _uiState.update { it.copy(isRefreshingHome = false) }
                    }
                }
                return
            }
            _uiState.update {
                it.copy(
                    mediaAccessState = MediaAccessState.NOT_GRANTED,
                    isScanningDeviceMedia = false,
                    isRefreshingHome = false
                )
            }
            return
        }
        _uiState.update { it.copy(isRefreshingHome = true) }
        refreshDeviceVideosInBackground(
            showSpinner = _uiState.value.videos.isEmpty(),
            showFeedbackToast = true,
            forceScan = true
        )
    }

    private fun refreshDeviceVideosInBackground(
        showSpinner: Boolean,
        showFeedbackToast: Boolean,
        forceScan: Boolean = false
    ) {
        if (!hasMediaPermission()) {
            _uiState.update { it.copy(isRefreshingHome = false) }
            return
        }
        if (!forceScan && scanJob?.isActive == true) {
            _uiState.update { it.copy(isRefreshingHome = false) }
            return
        }
        scanJob?.cancel()
        lastMediaSyncElapsedMs = SystemClock.elapsedRealtime()

        scanJob = viewModelScope.launch {
            try {
                if (showSpinner && _uiState.value.videos.isEmpty()) {
                    _uiState.update {
                        it.copy(isScanningDeviceMedia = true, mediaAccessState = MediaAccessState.GRANTED)
                    }
                }

                val progressiveCallback: (suspend (List<VideoItem>) -> Unit)? =
                    if (_uiState.value.videos.isEmpty()) {
                        { initialBatch ->
                            applyVideoListOffMainThread(
                                newVideos = initialBatch,
                                accessState = MediaAccessState.GRANTED,
                                isScanning = false,
                                cacheReady = true
                            )
                        }
                    } else {
                        null
                    }

                val scanned = DeviceVideoScanner.queryAllDeviceVideos(
                    context = appContext,
                    onInitialBatch = progressiveCallback
                )
                lastMediaSyncElapsedMs = SystemClock.elapsedRealtime()

                val permanentlyRemoved = _uiState.value.preferences.permanentlyRemovedIds
                val cleanScanned = if (permanentlyRemoved.isEmpty()) {
                    scanned
                } else {
                    scanned.filter { it.id !in permanentlyRemoved }
                }

                if (cleanScanned != rawLibraryVideos || _uiState.value.isScanningDeviceMedia) {
                    applyVideoListOffMainThread(
                        newVideos = cleanScanned,
                        accessState = MediaAccessState.GRANTED,
                        isScanning = false,
                        cacheReady = true
                    )
                    VideoCacheRepository.saveCachedVideos(appContext, cleanScanned)
                }

                if (showFeedbackToast) {
                    val activeCount = _uiState.value.videos.size
                    showToast(
                        if (activeCount == 0) "No Videos found on device"
                        else "Loaded $activeCount video(s)"
                    )
                }
            } finally {
                _uiState.update { it.copy(isRefreshingHome = false) }
            }
        }
    }

    private data class ActiveDeletedSplit(
        val active: List<VideoItem>,
        val deleted: List<VideoItem>
    )

    private fun splitActiveAndDeleted(
        source: List<VideoItem>,
        deletedIds: Set<String>,
        permanentlyRemovedIds: Set<String>
    ): ActiveDeletedSplit {
        val active = ArrayList<VideoItem>(source.size)
        val deleted = ArrayList<VideoItem>()
        val seenIds = HashSet<String>(source.size)
        for (item in source) {
            if (item.id in permanentlyRemovedIds) continue
            seenIds.add(item.id)
            if (item.id in deletedIds) {
                deleted.add(item)
            } else {
                active.add(item)
            }
        }
        // Preserve metadata for deleted IDs cached in memory even if device rescan omits them
        for (id in deletedIds) {
            if (id !in permanentlyRemovedIds && id !in seenIds) {
                knownVideosById[id]?.let { deleted.add(it) }
            }
        }
        return ActiveDeletedSplit(active = active, deleted = deleted)
    }

    private fun filterDeletedVideosSync(source: List<VideoItem>, rawQuery: String): List<VideoItem> {
        val q = rawQuery.trim().lowercase()
        return if (q.isEmpty()) {
            source
        } else {
            source.filter {
                it.title.lowercase().contains(q) || it.folderName.lowercase().contains(q)
            }
        }
    }

    private suspend fun applyVideoListOffMainThread(
        newVideos: List<VideoItem>,
        accessState: MediaAccessState,
        isScanning: Boolean,
        cacheReady: Boolean
    ) {
        rawLibraryVideos = newVideos
        newVideos.forEach { knownVideosById[it.id] = it }
        val stateSnapshot = _uiState.value
        val prefs = stateSnapshot.preferences
        val query = stateSnapshot.searchQuery
        val deletedQuery = stateSnapshot.deletedSearchQuery
        val result = withContext(Dispatchers.Default) {
            val split = splitActiveAndDeleted(newVideos, prefs.deletedVideoIds, prefs.permanentlyRemovedIds)
            val projections = computeProjectionsSync(split.active, query)
            val filteredDeleted = filterDeletedVideosSync(split.deleted, deletedQuery)
            val tvLib = ZingTvScheduler.extractChannelLibrary(split.active)
            val nowMs = zingTvTimeProvider()
            val activePromo = prefs.zingTvBreakPromo?.takeIf { it.isActiveAt(nowMs) }
            val tvSnap = ZingTvScheduler.resolveAt(nowMs, tvLib, zingTvTimeZone, prefs.zingTvScheduledSlots, activePromo)
            val tvWin = ZingTvScheduler.resolveActiveWindowAt(nowMs, tvLib, prefs.zingTvScheduledSlots, zingTvTimeZone)
            val tvGuide = ZingTvScheduler.buildNineItemScheduleBar(nowMs, tvLib, prefs.zingTvScheduledSlots, zingTvTimeZone)
            listOf(split, projections, filteredDeleted, tvLib, tvSnap, tvWin, tvGuide)
        }
        val split = result[0] as ActiveDeletedSplit
        val computed = result[1] as VideoProjections
        @Suppress("UNCHECKED_CAST")
        val filteredDeleted = result[2] as List<VideoItem>
        val tvLib = result[3] as ZingTvLibrary
        val tvSnap = result[4] as ZingTvBroadcastSnapshot
        val tvWin = result[5] as ZingTvActiveWindow?
        @Suppress("UNCHECKED_CAST")
        val tvGuide = result[6] as List<ZingTvGuideEntry>

        _uiState.update { state ->
            val updatedCurrent = state.currentVideo?.let { cur ->
                split.active.firstOrNull { it.id == cur.id } ?: cur
            }
            val validSelectedFolder = state.selectedFolderName?.takeIf { sel ->
                computed.folders.any { it.name == sel }
            }
            val validSelection = state.selectedVideoIds.filter { id -> split.active.any { it.id == id } }.toSet()
            val validSelectedDeleted = state.selectedDeletedVideoId?.takeIf { id ->
                split.deleted.any { it.id == id }
            }
            if (state.searchQuery == query) {
                state.copy(
                    videos = split.active,
                    filteredVideos = computed.filtered,
                    shortVideos = computed.shorts,
                    tvShowVideos = computed.tvShows,
                    movieVideos = computed.movies,
                    folderGroups = computed.folders,
                    deletedVideos = split.deleted,
                    filteredDeletedVideos = filteredDeleted,
                    selectedVideoIds = validSelection,
                    selectedDeletedVideoId = validSelectedDeleted,
                    selectedFolderName = validSelectedFolder,
                    currentVideo = updatedCurrent,
                    mediaAccessState = accessState,
                    isScanningDeviceMedia = isScanning,
                    cacheInitialized = cacheReady,
                    zingTvLibrary = tvLib,
                    zingTvSnapshot = tvSnap,
                    zingTvActiveWindow = tvWin,
                    zingTvGuideEntries = tvGuide
                )
            } else {
                state.copy(
                    videos = split.active,
                    deletedVideos = split.deleted,
                    filteredDeletedVideos = filteredDeleted,
                    selectedVideoIds = validSelection,
                    selectedDeletedVideoId = validSelectedDeleted,
                    currentVideo = updatedCurrent,
                    mediaAccessState = accessState,
                    isScanningDeviceMedia = isScanning,
                    cacheInitialized = cacheReady,
                    zingTvLibrary = tvLib,
                    zingTvSnapshot = tvSnap,
                    zingTvActiveWindow = tvWin,
                    zingTvGuideEntries = tvGuide
                )
            }
        }
        if (_uiState.value.searchQuery != query) {
            scheduleProjectionUpdate(_uiState.value.videos, _uiState.value.searchQuery)
        }
        reconcileActiveShortsAfterLibraryChange()
        if (_uiState.value.isZingTvActive) {
            syncZingTvScheduleNow()
        }
    }

    private fun reconcileActiveShortsAfterLibraryChange() {
        val state = _uiState.value
        if (!state.isShortsActive) return
        val shorts = state.shortVideos
        if (shorts.isEmpty()) {
            if (state.currentVideo != null) {
                exoPlayer.playWhenReady = false
                exoPlayer.stop()
                exoPlayer.clearMediaItems()
                _uiState.update { it.copy(currentVideo = null, isPlaying = false, isBuffering = false) }
                _playbackProgress.value = PlaybackProgress()
            }
            return
        }

        val restoreId = pendingRestoreShortId
        if (restoreId != null) {
            val restoredIdx = shorts.indexOfFirst { it.id == restoreId }
            val resumePosMs = if (restoredIdx >= 0) pendingRestoreShortPositionMs.coerceAtLeast(0L) else 0L
            pendingRestoreShortId = null
            pendingRestoreShortPositionMs = 0L
            val targetIdx = if (restoredIdx >= 0) restoredIdx else 0
            val target = shorts[targetIdx]
            _uiState.update {
                it.copy(
                    shortsCurrentIndex = targetIdx,
                    shortsTargetPage = targetIdx,
                    shortsScrollTrigger = it.shortsScrollTrigger + 1,
                    shortsPlayedInCycleIds = setOf(target.id),
                    currentVideo = target,
                    isBuffering = true
                )
            }
            loadShortInPlayer(target, startPositionMs = resumePosMs)
            return
        }

        val cur = state.currentVideo
        if (cur == null) {
            val first = shorts.first()
            _uiState.update {
                it.copy(
                    shortsCurrentIndex = 0,
                    shortsTargetPage = 0,
                    shortsPlayedInCycleIds = setOf(first.id),
                    currentVideo = first,
                    isBuffering = true
                )
            }
            loadShortInPlayer(first)
            return
        }

        val existingIdx = shorts.indexOfFirst { it.id == cur.id }
        if (existingIdx >= 0 && existingIdx != state.shortsCurrentIndex) {
            _uiState.update {
                it.copy(
                    shortsCurrentIndex = existingIdx,
                    shortsTargetPage = existingIdx,
                    shortsScrollTrigger = it.shortsScrollTrigger + 1
                )
            }
        }
    }

    private data class VideoProjections(
        val filtered: List<VideoItem>,
        val shorts: List<VideoItem>,
        val tvShows: List<VideoItem>,
        val movies: List<VideoItem>,
        val folders: List<FolderGroup>
    )

    private fun computeProjectionsSync(source: List<VideoItem>, rawQuery: String): VideoProjections {
        val q = rawQuery.trim().lowercase()
        val filtered = if (q.isEmpty()) {
            source
        } else {
            source.filter {
                it.title.lowercase().contains(q) || it.folderName.lowercase().contains(q)
            }
        }
        val shorts = ArrayList<VideoItem>()
        val tvShows = ArrayList<VideoItem>()
        val movies = ArrayList<VideoItem>()
        val folderMap = LinkedHashMap<String, MutableList<VideoItem>>()

        for (item in filtered) {
            when (classifyHomeVideoCategory(item.durationSec, item.hasKnownDuration)) {
                HomeVideoCategory.SHORT_VIDEOS -> shorts.add(item)
                HomeVideoCategory.TV_SHOWS -> tvShows.add(item)
                HomeVideoCategory.MOVIES -> movies.add(item)
                null -> Unit
            }
            folderMap.getOrPut(item.folderName) { ArrayList() }.add(item)
        }

        val folders = folderMap.entries.map { (name, list) ->
            FolderGroup(name = name, videos = list)
        }

        return VideoProjections(
            filtered = filtered,
            shorts = shorts,
            tvShows = tvShows,
            movies = movies,
            folders = folders
        )
    }

    private suspend fun computeProjections(
        source: List<VideoItem>,
        rawQuery: String
    ): VideoProjections = withContext(Dispatchers.Default) {
        computeProjectionsSync(source, rawQuery)
    }

    private fun scheduleProjectionUpdate(source: List<VideoItem>, query: String) {
        filterJob?.cancel()
        filterJob = viewModelScope.launch {
            val computed = computeProjections(source, query)
            _uiState.update { state ->
                if (state.searchQuery == query && state.videos == source) {
                    state.copy(
                        filteredVideos = computed.filtered,
                        shortVideos = computed.shorts,
                        tvShowVideos = computed.tvShows,
                        movieVideos = computed.movies,
                        folderGroups = computed.folders
                    )
                } else {
                    state
                }
            }
        }
    }

    private fun startPeriodicUpdateSync() {
        periodicUpdateJob?.cancel()
        periodicUpdateJob = viewModelScope.launch {
            while (isActive) {
                delay(30L * 60L * 1000L)
                val prefs = _uiState.value.preferences
                if (prefs.autoCheckUpdates) {
                    checkForGitHubUpdate(repoOverride = prefs.githubRepoSlug, silent = true)
                }
            }
        }
    }

    fun checkUpdatesIfDue() {
        val prefs = _uiState.value.preferences
        if (!prefs.autoCheckUpdates || !_uiState.value.prefsLoaded) return
        val now = SystemClock.elapsedRealtime()
        if (lastUpdateCheckElapsedMs == 0L || (now - lastUpdateCheckElapsedMs) >= 15L * 60L * 1000L) {
            checkForGitHubUpdate(repoOverride = prefs.githubRepoSlug, silent = true)
        }
    }

    fun checkForGitHubUpdate(
        repoOverride: String? = null,
        silent: Boolean = false
    ) {
        val repoSlug = (repoOverride ?: _uiState.value.preferences.githubRepoSlug).trim()
        lastUpdateCheckElapsedMs = SystemClock.elapsedRealtime()
        viewModelScope.launch {
            _uiState.update { it.copy(isCheckingUpdates = true) }
            when (val result = GitHubUpdateChecker.checkLatestRelease(repoSlug, BuildConfig.VERSION_NAME)) {
                is UpdateCheckResult.UpdateAvailable -> {
                    _uiState.update {
                        it.copy(
                            isCheckingUpdates = false,
                            availableUpdate = result.release,
                            updatePopupVisible = true,
                            updateDownloadState = UpdateDownloadState.Idle,
                            updateCheckStatus = "Update available: ${result.release.tagName}"
                        )
                    }
                }
                UpdateCheckResult.UpToDate -> {
                    _uiState.update {
                        it.copy(
                            isCheckingUpdates = false,
                            availableUpdate = null,
                            updatePopupVisible = false,
                            updateCheckStatus = "Up to date (v${BuildConfig.VERSION_NAME})"
                        )
                    }
                    if (!silent) {
                        showToast("You are on the latest version (v${BuildConfig.VERSION_NAME})")
                    }
                }
                is UpdateCheckResult.Error -> {
                    _uiState.update {
                        it.copy(
                            isCheckingUpdates = false,
                            updateCheckStatus = if (silent) {
                                "Auto-check will retry later"
                            } else {
                                result.message
                            }
                        )
                    }
                    if (!silent) {
                        showToast(result.message)
                    }
                }
            }
        }
    }

    fun startUpdateDownload() {
        val release = _uiState.value.availableUpdate ?: return
        if (_uiState.value.updateDownloadState is UpdateDownloadState.Downloading) return

        viewModelScope.launch {
            if (release.apkDownloadUrl.isNullOrBlank()) {
                _uiState.update {
                    it.copy(updateDownloadState = UpdateDownloadState.ReadyToInstall(apkFilePath = null))
                }
                return@launch
            }

            _uiState.update { it.copy(updateDownloadState = UpdateDownloadState.Downloading(4)) }
            val apkFile = GitHubUpdateChecker.downloadApkUpdate(appContext, release) { pct ->
                _uiState.update { it.copy(updateDownloadState = UpdateDownloadState.Downloading(pct)) }
            }
            if (apkFile != null && apkFile.exists()) {
                _uiState.update {
                    it.copy(updateDownloadState = UpdateDownloadState.ReadyToInstall(apkFilePath = apkFile.absolutePath))
                }
            } else {
                _uiState.update { it.copy(updateDownloadState = UpdateDownloadState.Idle) }
                showToast("APK download failed — tap to retry")
            }
        }
    }

    fun dismissUpdatePopup() {
        _uiState.update { it.copy(updatePopupVisible = false) }
    }

    fun setGithubRepoSlug(slug: String) {
        viewModelScope.launch {
            prefsRepo.setGithubRepoSlug(slug)
        }
        showToast("Repository saved")
    }

    fun setAutoCheckUpdates(enabled: Boolean) {
        viewModelScope.launch {
            prefsRepo.setAutoCheckUpdates(enabled)
        }
    }

    private fun startPositionTicker() {
        tickerJob?.cancel()
        tickerJob = viewModelScope.launch {
            while (isActive) {
                delay(250L)
                val state = _uiState.value
                if (state.isZingTvActive) {
                    syncZingTvScheduleNow()
                    continue
                } else if (state.isZingKidsActive) {
                    syncZingKidsScheduleNow()
                    continue
                } else {
                    val elapsedNow = SystemClock.elapsedRealtime()
                    if (state.showTvChannelScheduleDialog ||
                        state.zingTvLibrary.tvShows.isNotEmpty() ||
                        state.zingTvLibrary.movies.isNotEmpty() ||
                        state.preferences.zingTvScheduledSlots.isNotEmpty()
                    ) {
                        if (elapsedNow - lastHomeTvSummaryTickMs >= 1000L) {
                            lastHomeTvSummaryTickMs = elapsedNow
                            val nowMs = zingTvTimeProvider()
                            val customSlots = state.preferences.zingTvScheduledSlots
                            val activePromo = resolveActiveBreakPromoAndPrune(state.preferences, nowMs)
                            val homeSnap = ZingTvScheduler.resolveAt(
                                nowEpochMs = nowMs,
                                library = state.zingTvLibrary,
                                timeZone = zingTvTimeZone,
                                customSchedules = customSlots,
                                activeBreakPromo = activePromo
                            )
                            val homeWin = ZingTvScheduler.resolveActiveWindowAt(
                                nowEpochMs = nowMs,
                                library = state.zingTvLibrary,
                                customSchedules = customSlots,
                                timeZone = zingTvTimeZone
                            )
                            val homeGuide = ZingTvScheduler.buildNineItemScheduleBar(
                                nowEpochMs = nowMs,
                                library = state.zingTvLibrary,
                                customSchedules = customSlots,
                                timeZone = zingTvTimeZone
                            )
                            val homePromo = ZingTvScheduler.resolveActivePromoOverlay(
                                nowEpochMs = nowMs,
                                customSchedules = customSlots
                            )
                            if (homeSnap != state.zingTvSnapshot ||
                                homeWin != state.zingTvActiveWindow ||
                                homeGuide != state.zingTvGuideEntries ||
                                homePromo != state.zingTvPromoOverlay
                            ) {
                                _uiState.update {
                                    it.copy(
                                        zingTvSnapshot = homeSnap,
                                        zingTvActiveWindow = homeWin,
                                        zingTvGuideEntries = homeGuide,
                                        zingTvPromoOverlay = homePromo
                                    )
                                }
                            }
                        }
                    }

                    val activeKidsPlaylist = state.preferences.zingKidsPlaylistSchedule
                    if (!zingKidsHomePrefetchRequested && !skipDeviceSyncForTest && activeKidsPlaylist == null) {
                        zingKidsHomePrefetchRequested = true
                        ensureZingKidsBlocksLoaded(zingTvTimeProvider())
                    }
                    if ((zingKidsBlocksByIndex.isNotEmpty() || activeKidsPlaylist != null) &&
                        elapsedNow - lastHomeKidsSummaryTickMs >= 1000L
                    ) {
                        lastHomeKidsSummaryTickMs = elapsedNow
                        val nowMs = zingTvTimeProvider()
                        ensureZingKidsBlocksLoaded(nowMs)
                        refreshZingKidsUiSummaryAt(nowMs)
                    }
                }
                if (isScrubbing || pendingSeekTargetMs != null || state.currentVideo == null) continue

                if (!state.isPreviewFallbackMode && exoPlayer.playbackState != Player.STATE_IDLE) {
                    val posSec = (exoPlayer.currentPosition / 1000L).coerceAtLeast(0L)
                    val curProg = _playbackProgress.value
                    val durSec = if (exoPlayer.duration != C.TIME_UNSET && exoPlayer.duration > 0L) {
                        (exoPlayer.duration / 1000L).coerceAtLeast(1L)
                    } else {
                        curProg.durationSec
                    }
                    val clampedPos = posSec.coerceAtMost(durSec.coerceAtLeast(1L))
                    if (clampedPos != curProg.currentPositionSec || durSec != curProg.durationSec) {
                        _playbackProgress.value = PlaybackProgress(
                            currentPositionSec = clampedPos,
                            durationSec = durSec
                        )
                    }
                    val now = SystemClock.elapsedRealtime()
                    if (exoPlayer.isPlaying) {
                        if (state.isShortsActive) {
                            val liveMs = exoPlayer.currentPosition.coerceAtLeast(0L)
                            lastExitedShortId = state.currentVideo.id
                            lastExitedShortPositionMs = liveMs
                            if ((now - lastSavedPosElapsedMs) >= 2000L) {
                                lastSavedPosElapsedMs = now
                                viewModelScope.launch {
                                    prefsRepo.setShortsSession(
                                        active = true,
                                        videoId = state.currentVideo.id,
                                        positionMs = liveMs
                                    )
                                }
                            }
                        } else if ((now - lastSavedPosElapsedMs) >= 3000L) {
                            lastSavedPosElapsedMs = now
                            persistVideoPosition(state.currentVideo.id, clampedPos)
                        }
                    }
                }
            }
        }
    }

    fun showToast(message: String) {
        toastJob?.cancel()
        _uiState.update { it.copy(toastMessage = message) }
        toastJob = viewModelScope.launch {
            delay(2200L)
            _uiState.update { it.copy(toastMessage = null) }
        }
    }

    fun toggleSearch() {
        val current = _uiState.value
        val opening = !current.isSearchOpen
        val nextQuery = if (!opening) "" else current.searchQuery
        _uiState.update {
            it.copy(
                isSearchOpen = opening,
                searchQuery = nextQuery
            )
        }
        if (!opening && current.searchQuery.isNotEmpty()) {
            scheduleProjectionUpdate(current.videos, "")
        }
    }

    fun updateSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
        scheduleProjectionUpdate(_uiState.value.videos, query)
    }

    fun selectBottomTab(tab: BottomNavTab) {
        if (tab == BottomNavTab.SHORTS) return
        _uiState.update { state ->
            when {
                tab == BottomNavTab.HOME &&
                    state.activeBottomTab == BottomNavTab.HOME &&
                    state.selectedHomeCategory != null -> {
                    state.copy(selectedHomeCategory = null)
                }
                tab == BottomNavTab.FOLDERS &&
                    state.activeBottomTab == BottomNavTab.FOLDERS &&
                    state.selectedFolderName != null -> {
                    state.copy(selectedFolderName = null)
                }
                state.activeBottomTab != tab -> state.copy(activeBottomTab = tab)
                else -> state
            }
        }
    }

    fun openHomeCategory(category: HomeVideoCategory) {
        _uiState.update { it.copy(selectedHomeCategory = category) }
    }

    fun closeHomeCategory() {
        _uiState.update { it.copy(selectedHomeCategory = null) }
    }

    fun openFolder(folderName: String) {
        _uiState.update { it.copy(selectedFolderName = folderName) }
    }

    fun closeFolder() {
        _uiState.update { it.copy(selectedFolderName = null) }
    }

    fun openSettingsDialog() {
        _uiState.update { it.copy(showSettingsDialog = true) }
    }

    fun closeSettingsDialog() {
        _uiState.update { it.copy(showSettingsDialog = false) }
    }

    fun openTvChannelScheduleDialog() {
        val state = _uiState.value
        val library = if (state.zingTvLibrary.tvShows.isNotEmpty() || state.zingTvLibrary.movies.isNotEmpty()) {
            state.zingTvLibrary
        } else {
            ZingTvScheduler.extractChannelLibrary(state.videos)
        }
        val nowMs = zingTvTimeProvider()
        val customSlots = state.preferences.zingTvScheduledSlots
        val activePromo = resolveActiveBreakPromoAndPrune(state.preferences, nowMs)
        val snap = ZingTvScheduler.resolveAt(nowMs, library, zingTvTimeZone, customSlots, activePromo)
        val win = ZingTvScheduler.resolveActiveWindowAt(nowMs, library, customSlots, zingTvTimeZone)
        val guide = ZingTvScheduler.buildNineItemScheduleBar(nowMs, library, customSlots, zingTvTimeZone)
        _uiState.update {
            it.copy(
                showSettingsDialog = false,
                showTvChannelScheduleDialog = true,
                zingTvLibrary = library,
                zingTvSnapshot = snap,
                zingTvActiveWindow = win,
                zingTvGuideEntries = guide
            )
        }
    }

    fun closeTvChannelScheduleDialog() {
        _uiState.update { it.copy(showTvChannelScheduleDialog = false) }
    }

    fun currentZingTvNowEpochMs(): Long = zingTvTimeProvider()

    fun currentZingTvTimeZone(): TimeZone = zingTvTimeZone

    private fun resolveActiveBreakPromoAndPrune(
        prefs: UserPreferences,
        nowMs: Long
    ): ZingTvBreakPromoCampaign? {
        val campaign = prefs.zingTvBreakPromo ?: return null
        if (campaign.isActiveAt(nowMs)) return campaign
        if (nowMs >= campaign.expiresAtEpochMs && zingTvLastExpiredPromoPrunedId != campaign.id) {
            zingTvLastExpiredPromoPrunedId = campaign.id
            zingTvBreakPromoKey = null
            zingTvBreakPromoFinishedKey = null
            val clearedPrefs = prefs.copy(zingTvBreakPromo = null)
            _uiState.update { it.copy(preferences = clearedPrefs) }
            val seq = synchronized(prefLock) {
                breakPromoWriteSeq += 1L
                hasPendingBreakPromoOverride = true
                pendingBreakPromoOverride = null
                breakPromoWriteSeq
            }
            viewModelScope.launch {
                prefWriteMutex.withLock {
                    if (synchronized(prefLock) { breakPromoWriteSeq == seq }) {
                        prefsRepo.saveZingTvBreakPromo(null)
                        prefsRepo.saveZingTvScheduledSlots(clearedPrefs.zingTvScheduledSlots)
                        cleanupUnusedScheduledCacheFile(campaign.video.mediaUrl, clearedPrefs.zingTvScheduledSlots, null)
                    }
                }
            }
        }
        return null
    }

    fun scheduleBreakPromoCampaign(
        video: VideoItem,
        durationDays: Int
    ): ZingTvBreakPromoCampaign {
        val state = _uiState.value
        val library = if (state.zingTvLibrary.tvShows.isNotEmpty() || state.zingTvLibrary.movies.isNotEmpty()) {
            state.zingTvLibrary
        } else {
            ZingTvScheduler.extractChannelLibrary(state.videos)
        }
        val clampedDays = durationDays.coerceIn(1, 3650)
        val nowMs = zingTvTimeProvider()
        val promoDurMs = if (video.hasKnownDuration && video.durationSec > 0L) {
            video.durationSec * 1000L
        } else {
            30_000L
        }.coerceAtLeast(1_000L)

        val campaign = ZingTvBreakPromoCampaign(
            id = "promo_${nowMs}_${video.id}",
            video = video,
            promoDurationMs = promoDurMs,
            startedAtEpochMs = nowMs,
            durationDays = clampedDays,
            expiresAtEpochMs = nowMs + clampedDays.toLong() * ZingTvScheduler.DAY_MILLIS
        )
        zingTvLastExpiredPromoPrunedId = null
        zingTvBreakPromoKey = null
        zingTvBreakPromoFinishedKey = null

        val seq = synchronized(prefLock) {
            breakPromoWriteSeq += 1L
            hasPendingBreakPromoOverride = true
            pendingBreakPromoOverride = campaign
            breakPromoWriteSeq
        }

        val updatedPrefs = state.preferences.copy(zingTvBreakPromo = campaign)
        val snap = ZingTvScheduler.resolveAt(
            nowEpochMs = nowMs,
            library = library,
            timeZone = zingTvTimeZone,
            customSchedules = updatedPrefs.zingTvScheduledSlots,
            activeBreakPromo = campaign
        )
        val win = ZingTvScheduler.resolveActiveWindowAt(nowMs, library, updatedPrefs.zingTvScheduledSlots, zingTvTimeZone)
        val guide = ZingTvScheduler.buildNineItemScheduleBar(nowMs, library, updatedPrefs.zingTvScheduledSlots, zingTvTimeZone)
        _uiState.update {
            it.copy(
                preferences = updatedPrefs,
                zingTvLibrary = library,
                zingTvSnapshot = snap,
                zingTvActiveWindow = win,
                zingTvGuideEntries = guide
            )
        }
        viewModelScope.launch {
            prefWriteMutex.withLock {
                if (synchronized(prefLock) { breakPromoWriteSeq == seq }) {
                    prefsRepo.saveZingTvBreakPromo(campaign)
                }
            }
        }
        if (state.isZingTvActive) {
            syncZingTvScheduleNow()
        }
        val dayLabel = if (clampedDays == 1) "1 Day" else "$clampedDays Days"
        showToast("Break promo active for $dayLabel: ${video.title}")
        return campaign
    }

    fun clearBreakPromoCampaign() {
        val state = _uiState.value
        val previous = state.preferences.zingTvBreakPromo ?: return
        zingTvBreakPromoKey = null
        zingTvBreakPromoFinishedKey = null

        val seq = synchronized(prefLock) {
            breakPromoWriteSeq += 1L
            hasPendingBreakPromoOverride = true
            pendingBreakPromoOverride = null
            breakPromoWriteSeq
        }

        val updatedPrefs = state.preferences.copy(zingTvBreakPromo = null)
        val nowMs = zingTvTimeProvider()
        val library = state.zingTvLibrary
        val snap = ZingTvScheduler.resolveAt(nowMs, library, zingTvTimeZone, updatedPrefs.zingTvScheduledSlots, null)
        val win = ZingTvScheduler.resolveActiveWindowAt(nowMs, library, updatedPrefs.zingTvScheduledSlots, zingTvTimeZone)
        val guide = ZingTvScheduler.buildNineItemScheduleBar(nowMs, library, updatedPrefs.zingTvScheduledSlots, zingTvTimeZone)
        _uiState.update {
            it.copy(
                preferences = updatedPrefs,
                zingTvSnapshot = snap,
                zingTvActiveWindow = win,
                zingTvGuideEntries = guide
            )
        }
        viewModelScope.launch {
            prefWriteMutex.withLock {
                if (synchronized(prefLock) { breakPromoWriteSeq == seq }) {
                    prefsRepo.saveZingTvBreakPromo(null)
                    cleanupUnusedScheduledCacheFile(previous.video.mediaUrl, updatedPrefs.zingTvScheduledSlots, null)
                }
            }
        }
        if (state.isZingTvActive) {
            syncZingTvScheduleNow()
        }
        showToast("Break promo removed")
    }

    fun scheduleCustomZingTvVideo(
        video: VideoItem,
        requestedStartEpochMs: Long,
        showPromoAndCountdown: Boolean = false
    ): ZingTvScheduledSlot? {
        val state = _uiState.value
        val library = if (state.zingTvLibrary.tvShows.isNotEmpty() || state.zingTvLibrary.movies.isNotEmpty()) {
            state.zingTvLibrary
        } else {
            ZingTvScheduler.extractChannelLibrary(state.videos)
        }
        val nowMs = zingTvTimeProvider()
        val existing = state.preferences.zingTvScheduledSlots
            .filter { it.endEpochMs >= nowMs - 48L * 3_600_000L }
        val contentType = ZingTvScheduler.classifyForCustomSchedule(video)
        val slotDurMs = ZingTvScheduler.totalBroadcastSlotDurationMs(video, contentType)
        val alignedStartMs = ZingTvScheduler.alignCustomSlotStart(
            requestedStartEpochMs = requestedStartEpochMs,
            newSlotDurationMs = slotDurMs,
            nowEpochMs = nowMs,
            library = library,
            existingCustomSlots = existing,
            timeZone = zingTvTimeZone
        )
        val slot = ZingTvScheduledSlot(
            id = "sched_${alignedStartMs}_${video.id}_${existing.size}",
            video = video,
            contentType = contentType,
            requestedStartEpochMs = requestedStartEpochMs,
            alignedStartEpochMs = alignedStartMs,
            totalBroadcastDurationMs = slotDurMs,
            showPromoAndCountdown = showPromoAndCountdown
        )
        val updatedSlots = (existing + slot).sortedBy { it.alignedStartEpochMs }
        val updatedPrefs = state.preferences.copy(zingTvScheduledSlots = updatedSlots)
        val activePromo = resolveActiveBreakPromoAndPrune(updatedPrefs, nowMs)
        val snap = ZingTvScheduler.resolveAt(nowMs, library, zingTvTimeZone, updatedSlots, activePromo)
        val win = ZingTvScheduler.resolveActiveWindowAt(nowMs, library, updatedSlots, zingTvTimeZone)
        val guide = ZingTvScheduler.buildNineItemScheduleBar(nowMs, library, updatedSlots, zingTvTimeZone)
        val promo = ZingTvScheduler.resolveActivePromoOverlay(nowMs, updatedSlots)
        _uiState.update {
            it.copy(
                preferences = updatedPrefs,
                zingTvLibrary = library,
                zingTvSnapshot = snap,
                zingTvActiveWindow = win,
                zingTvGuideEntries = guide,
                zingTvPromoOverlay = promo
            )
        }
        viewModelScope.launch {
            prefsRepo.saveZingTvScheduledSlots(updatedSlots)
        }
        prebufferUpcomingCustomSlotIfDue(nowMs, updatedSlots)
        if (state.isZingTvActive) {
            syncZingTvScheduleNow()
        }
        val fmt = SimpleDateFormat("MMM d, h:mm:ss a", Locale.getDefault()).apply {
            timeZone = zingTvTimeZone
        }
        val timeText = fmt.format(Date(alignedStartMs))
        val msg = if (alignedStartMs > requestedStartEpochMs + 1_000L) {
            "Scheduled ${video.title} for $timeText (aligned after busy slot)"
        } else {
            "Scheduled ${video.title} on Zing TV for $timeText"
        }
        showToast(msg)
        return slot
    }

    fun removeScheduledZingTvSlot(slotId: String) {
        val state = _uiState.value
        val nowMs = zingTvTimeProvider()
        val target = state.preferences.zingTvScheduledSlots.firstOrNull { it.id == slotId } ?: return
        if (nowMs >= target.alignedStartEpochMs && nowMs < target.endEpochMs) {
            showToast("Currently airing broadcast cannot be cut")
            return
        }
        val updatedSlots = state.preferences.zingTvScheduledSlots.filterNot { it.id == slotId }
        val updatedPrefs = state.preferences.copy(zingTvScheduledSlots = updatedSlots)
        val library = state.zingTvLibrary
        val activePromo = resolveActiveBreakPromoAndPrune(updatedPrefs, nowMs)
        val snap = ZingTvScheduler.resolveAt(nowMs, library, zingTvTimeZone, updatedSlots, activePromo)
        val win = ZingTvScheduler.resolveActiveWindowAt(nowMs, library, updatedSlots, zingTvTimeZone)
        val guide = ZingTvScheduler.buildNineItemScheduleBar(nowMs, library, updatedSlots, zingTvTimeZone)
        val promo = ZingTvScheduler.resolveActivePromoOverlay(nowMs, updatedSlots)
        _uiState.update {
            it.copy(
                preferences = updatedPrefs,
                zingTvSnapshot = snap,
                zingTvActiveWindow = win,
                zingTvGuideEntries = guide,
                zingTvPromoOverlay = promo,
                zingTvPrebufferedSlotId = if (it.zingTvPrebufferedSlotId == slotId) null else it.zingTvPrebufferedSlotId
            )
        }
        if (zingTvLastPrebufferedKey == slotId) {
            zingTvLastPrebufferedKey = null
        }
        viewModelScope.launch {
            prefsRepo.saveZingTvScheduledSlots(updatedSlots)
            cleanupUnusedScheduledCacheFile(target.video.mediaUrl, updatedSlots, updatedPrefs.zingTvBreakPromo)
        }
        if (state.isZingTvActive) {
            syncZingTvScheduleNow()
        }
        showToast("Removed scheduled broadcast")
    }

    private fun cleanupUnusedScheduledCacheFile(
        mediaUrl: String,
        remainingSlots: List<ZingTvScheduledSlot>,
        activeBreakPromo: ZingTvBreakPromoCampaign? = _uiState.value.preferences.zingTvBreakPromo
    ) {
        if (remainingSlots.any { it.video.mediaUrl == mediaUrl }) return
        if (activeBreakPromo?.video?.mediaUrl == mediaUrl) return
        val cacheDir = File(appContext.filesDir, "zing_tv_scheduled_media")
        val parsed = runCatching { Uri.parse(mediaUrl) }.getOrNull() ?: return
        if (parsed.scheme != "file") return
        val file = parsed.path?.let { File(it) } ?: return
        if (file.parentFile?.absolutePath == cacheDir.absolutePath && file.exists()) {
            runCatching { file.delete() }
        }
    }

    fun importPickedGalleryVideoForSchedule(uri: Uri, onImported: (VideoItem) -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            val persistedPermissionOk = runCatching {
                appContext.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
                appContext.contentResolver.persistedUriPermissions.any { it.uri == uri && it.isReadPermission }
            }.getOrDefault(false)

            var displayName: String? = null
            runCatching {
                appContext.contentResolver.query(
                    uri,
                    arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                    null,
                    null,
                    null
                )?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (nameIdx >= 0) displayName = cursor.getString(nameIdx)
                    }
                }
            }

            val effectiveUri: Uri = if (persistedPermissionOk || uri.scheme == "file") {
                uri
            } else {
                // Photo Picker or temporary provider URIs can lose access across restart or delayed air times;
                // persist a clean local broadcast copy inside app storage so playback never breaks.
                val cacheDir = File(appContext.filesDir, "zing_tv_scheduled_media").apply { mkdirs() }
                val ext = displayName?.substringAfterLast('.', "")
                    ?.takeIf { it.length in 2..5 && it.all(Char::isLetterOrDigit) }
                    ?: "mp4"
                val destFile = File(cacheDir, "sched_${uri.toString().hashCode().toUInt()}.$ext")
                val copied = runCatching {
                    appContext.contentResolver.openInputStream(uri)?.use { input ->
                        FileOutputStream(destFile).use { output ->
                            input.copyTo(output, bufferSize = 64 * 1024)
                        }
                    }
                    destFile.exists() && destFile.length() > 0L
                }.getOrDefault(false)
                if (copied) Uri.fromFile(destFile) else uri
            }

            var durationMs = 0L
            var width = 0
            var height = 0
            val retriever = MediaMetadataRetriever()
            runCatching {
                retriever.setDataSource(appContext, effectiveUri)
                durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
                height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
            }
            runCatching { retriever.release() }

            val durSec = (durationMs / 1000L).coerceAtLeast(0L)
            val titleClean = (displayName ?: uri.lastPathSegment ?: "Gallery Video")
                .substringBeforeLast('.')
                .ifBlank { "Gallery Video" }
            val uriStr = effectiveUri.toString()
            val durText = if (durSec > 0L) formatDurationClock(durSec) else "--:--"
            val item = VideoItem(
                id = "gallery_${uriStr.hashCode().toUInt()}",
                title = titleClean,
                folderName = "Gallery",
                isRecent = true,
                durationSec = durSec,
                durationText = durText,
                aspectHintPortrait = height > width && width > 0,
                mediaUrl = uriStr,
                thumbnail = ThumbnailSource.LocalVideoUri(effectiveUri),
                fallbackCaption = titleClean,
                isDeviceVideo = true,
                hasKnownDuration = durSec > 0L
            )
            withContext(Dispatchers.Main) {
                onImported(item)
            }
        }
    }

    fun openDownloaderDialog() {
        downloadController.clearDialogFeedback()
        _uiState.update {
            it.copy(
                showDownloaderDialog = true,
                downloaderErrorMessage = null
            )
        }
    }

    fun openDownloaderWithUrl(rawText: String?) {
        downloadController.clearDialogFeedback()
        val url = rawText?.let { VideoDownloadManager.extractFirstUrl(it) }
            ?.takeIf { VideoDownloadManager.isValidHttpUrl(it) }
        _uiState.update {
            it.copy(
                showDownloaderDialog = true,
                downloaderPrefillUrl = url ?: it.downloaderPrefillUrl,
                downloaderErrorMessage = null
            )
        }
    }

    fun openYouTubeWithUrl(rawText: String?) {
        downloadController.clearDialogFeedback()
        val url = rawText?.let { VideoDownloadManager.extractFirstUrl(it) }
            ?.takeIf { VideoDownloadManager.isValidHttpUrl(it) }
        _uiState.update {
            it.copy(
                youtubeInitialUrl = url ?: "https://m.youtube.com",
                downloaderErrorMessage = null,
                downloaderStatusMessage = null
            )
        }
    }

    fun openTikTokWithUrl(rawText: String?) {
        downloadController.clearDialogFeedback()
        val url = rawText?.let { VideoDownloadManager.extractFirstUrl(it) }
            ?.takeIf { VideoDownloadManager.isValidHttpUrl(it) }
        _uiState.update {
            it.copy(
                tiktokInitialUrl = url ?: "https://www.tiktok.com",
                downloaderErrorMessage = null,
                downloaderStatusMessage = null
            )
        }
    }

    fun closeDownloaderDialog() {
        downloadController.clearDialogFeedback()
        _uiState.update {
            it.copy(
                showDownloaderDialog = false,
                downloaderPrefillUrl = null,
                downloaderErrorMessage = null
            )
        }
    }

    fun openDownloadsDialog(openSettings: Boolean = false) {
        _uiState.update {
            it.copy(
                showDownloadsDialog = true,
                showDownloadSettings = openSettings
            )
        }
    }

    fun closeDownloadsDialog() {
        _uiState.update {
            it.copy(
                showDownloadsDialog = false,
                showDownloadSettings = false
            )
        }
    }

    fun toggleDownloadSettings() {
        _uiState.update { it.copy(showDownloadSettings = !it.showDownloadSettings) }
    }

    private fun applyAndReconcilePendingPrefs(rawPrefs: UserPreferences): UserPreferences =
        synchronized(prefLock) {
            var resolved = rawPrefs
            if (hasPendingCustomDownloadOverride) {
                val target = pendingCustomDownloadOverride
                if (rawPrefs.customDownloadTreeUri == target?.first &&
                    rawPrefs.customDownloadDisplayPath == target?.second
                ) {
                    hasPendingCustomDownloadOverride = false
                    pendingCustomDownloadOverride = null
                } else {
                    resolved = resolved.copy(
                        customDownloadTreeUri = target?.first,
                        customDownloadDisplayPath = target?.second
                    )
                }
            }
            pendingAllowWifiOverride?.let { targetWifi ->
                if (rawPrefs.allowWifiDownload == targetWifi) {
                    pendingAllowWifiOverride = null
                } else {
                    resolved = resolved.copy(allowWifiDownload = targetWifi)
                }
            }
            pendingAllowMobileDataOverride?.let { targetMobile ->
                if (rawPrefs.allowMobileDataDownload == targetMobile) {
                    pendingAllowMobileDataOverride = null
                } else {
                    resolved = resolved.copy(allowMobileDataDownload = targetMobile)
                }
            }
            pendingMaxConcurrentOverride?.let { targetMax ->
                if (rawPrefs.maxConcurrentDownloads == targetMax) {
                    pendingMaxConcurrentOverride = null
                } else {
                    resolved = resolved.copy(maxConcurrentDownloads = targetMax)
                }
            }
            if (hasPendingBreakPromoOverride) {
                val targetPromo = pendingBreakPromoOverride
                if (rawPrefs.zingTvBreakPromo == targetPromo) {
                    hasPendingBreakPromoOverride = false
                    pendingBreakPromoOverride = null
                } else {
                    resolved = resolved.copy(zingTvBreakPromo = targetPromo)
                }
            }
            if (hasPendingKidsPlaylistOverride) {
                val targetKidsPlaylist = pendingKidsPlaylistOverride
                if (rawPrefs.zingKidsPlaylistSchedule == targetKidsPlaylist) {
                    hasPendingKidsPlaylistOverride = false
                    pendingKidsPlaylistOverride = null
                } else {
                    resolved = resolved.copy(zingKidsPlaylistSchedule = targetKidsPlaylist)
                }
            }
            resolved
        }

    @VisibleForTesting
    suspend fun awaitPreferenceWritesForTest() {
        prefWriteMutex.withLock { }
    }

    fun setCustomDownloadLocation(treeUri: Uri?) {
        if (treeUri == null) return
        val displayPath = VideoDownloadManager.formatTreeUriDisplayPath(appContext, treeUri)
        val uriStr = treeUri.toString()
        synchronized(prefLock) {
            customDownloadWriteSeq += 1L
            hasPendingCustomDownloadOverride = true
            pendingCustomDownloadOverride = uriStr to displayPath
        }
        _uiState.update { state ->
            state.copy(
                preferences = state.preferences.copy(
                    customDownloadTreeUri = uriStr,
                    customDownloadDisplayPath = displayPath
                )
            )
        }
        downloadController.updatePreferencesFromUi(_uiState.value.preferences)
        viewModelScope.launch {
            prefWriteMutex.withLock {
                prefsRepo.setCustomDownloadLocation(uriStr, displayPath)
            }
        }
        showToast("Download folder set to $displayPath")
    }

    fun clearCustomDownloadLocation() {
        synchronized(prefLock) {
            customDownloadWriteSeq += 1L
            hasPendingCustomDownloadOverride = true
            pendingCustomDownloadOverride = null to null
        }
        _uiState.update { state ->
            state.copy(
                preferences = state.preferences.copy(
                    customDownloadTreeUri = null,
                    customDownloadDisplayPath = null
                )
            )
        }
        downloadController.updatePreferencesFromUi(_uiState.value.preferences)
        viewModelScope.launch {
            prefWriteMutex.withLock {
                prefsRepo.setCustomDownloadLocation(null, null)
            }
        }
        showToast("Download location reset to Default (Movies)")
    }

    fun setAllowWifiDownload(enabled: Boolean) {
        synchronized(prefLock) {
            allowWifiWriteSeq += 1L
            pendingAllowWifiOverride = enabled
        }
        _uiState.update { state ->
            state.copy(preferences = state.preferences.copy(allowWifiDownload = enabled))
        }
        downloadController.updatePreferencesFromUi(_uiState.value.preferences)
        viewModelScope.launch {
            prefWriteMutex.withLock {
                prefsRepo.setAllowWifiDownload(enabled)
            }
        }
    }

    fun setAllowMobileDataDownload(enabled: Boolean) {
        synchronized(prefLock) {
            allowMobileDataWriteSeq += 1L
            pendingAllowMobileDataOverride = enabled
        }
        _uiState.update { state ->
            state.copy(preferences = state.preferences.copy(allowMobileDataDownload = enabled))
        }
        downloadController.updatePreferencesFromUi(_uiState.value.preferences)
        viewModelScope.launch {
            prefWriteMutex.withLock {
                prefsRepo.setAllowMobileDataDownload(enabled)
            }
        }
    }

    fun setMaxConcurrentDownloads(limit: Int) {
        val clamped = limit.coerceIn(1, 6)
        synchronized(prefLock) {
            maxConcurrentWriteSeq += 1L
            pendingMaxConcurrentOverride = clamped
        }
        _uiState.update { state ->
            state.copy(preferences = state.preferences.copy(maxConcurrentDownloads = clamped))
        }
        downloadController.updatePreferencesFromUi(_uiState.value.preferences)
        viewModelScope.launch {
            prefWriteMutex.withLock {
                prefsRepo.setMaxConcurrentDownloads(clamped)
            }
        }
    }

    private fun syncDownloadSnapshotNow(snap: DownloadQueueSnapshot = downloadController.snapshot.value) {
        val completed = snap.lastCompleted ?: snap.completedDownloads.firstOrNull()
        _uiState.update { state ->
            state.copy(
                activeDownloads = snap.activeDownloads,
                completedDownloads = snap.completedDownloads,
                downloaderProgress = snap.dialogProgress,
                downloaderStatusMessage = snap.dialogStatusMessage,
                downloaderErrorMessage = snap.dialogErrorMessage,
                lastDownloadedTitle = completed?.fileName ?: state.lastDownloadedTitle,
                lastDownloadedFolderName = completed?.folderName ?: state.lastDownloadedFolderName,
                lastDownloadedMediaUri = completed?.mediaUri
                    ?: completed?.filePath?.let { Uri.fromFile(File(it)).toString() }
                    ?: state.lastDownloadedMediaUri,
                lastDownloadedSizeBytes = completed?.totalBytes ?: state.lastDownloadedSizeBytes
            )
        }
    }

    fun cancelActiveDownload(downloadId: String) {
        downloadController.cancelDownload(downloadId)
        syncDownloadSnapshotNow()
    }

    fun pauseDownload(downloadId: String) {
        downloadController.pauseDownload(downloadId)
        syncDownloadSnapshotNow()
    }

    fun resumeDownload(downloadId: String) {
        downloadController.resumeDownload(downloadId)
        syncDownloadSnapshotNow()
    }

    fun retryDownload(downloadId: String) {
        downloadController.retryDownload(downloadId)
        syncDownloadSnapshotNow()
    }

    fun removeCompletedDownload(downloadId: String) {
        downloadController.removeCompletedDownload(downloadId)
        syncDownloadSnapshotNow()
    }

    fun clearCompletedDownloads() {
        downloadController.clearCompletedDownloads()
        syncDownloadSnapshotNow()
    }

    fun inspectYouTubeQualities(
        url: String,
        titleHint: String? = null,
        capturedPlayerJson: String? = null,
        capturedStreams: List<CapturedYouTubeStream> = emptyList(),
        forceRefresh: Boolean = false
    ) {
        val normalizedUrl = VideoDownloadManager.extractFirstUrl(url)
            ?.let { VideoDownloadManager.normalizeYouTubeUrl(it) }
            .orEmpty()
        val videoId = VideoDownloadManager.extractYouTubeVideoId(normalizedUrl)
        val state = _uiState.value
        if (!forceRefresh &&
            !videoId.isNullOrBlank() &&
            state.youtubeInspectedVideoId == videoId &&
            state.youtubeInspectedQualities.isNotEmpty()
        ) {
            _uiState.update {
                it.copy(
                    isInspectingYoutubeQualities = false,
                    youtubeQualitiesInspectError = null,
                    youtubeInspectedTitle = titleHint?.takeIf { t -> t.isNotBlank() } ?: it.youtubeInspectedTitle
                )
            }
            return
        }

        inspectQualitiesJob?.cancel()
        _uiState.update {
            it.copy(
                isInspectingYoutubeQualities = true,
                youtubeInspectedQualities = emptyList(),
                youtubeQualitiesInspectError = null,
                youtubeInspectedVideoId = videoId,
                youtubeInspectedPlayerJson = capturedPlayerJson,
                youtubeInspectedTitle = titleHint
            )
        }
        inspectQualitiesJob = viewModelScope.launch {
            val result = VideoDownloadManager.inspectAvailableYouTubeMp4Qualities(
                context = appContext,
                rawUrl = normalizedUrl.ifBlank { url },
                titleHint = titleHint,
                capturedPlayerJson = capturedPlayerJson,
                capturedStreams = capturedStreams
            )
            _uiState.update { cur ->
                cur.copy(
                    isInspectingYoutubeQualities = false,
                    youtubeInspectedQualities = result.qualities,
                    youtubeQualitiesInspectError = result.errorMessage
                        ?: if (result.qualities.isEmpty()) "No downloadable MP4 qualities detected for this video." else null,
                    youtubeInspectedPlayerJson = result.resolvedPlayerJson ?: cur.youtubeInspectedPlayerJson,
                    youtubeInspectedTitle = result.videoTitle ?: titleHint ?: cur.youtubeInspectedTitle
                )
            }
        }
    }

    fun clearYouTubeQualityInspection() {
        inspectQualitiesJob?.cancel()
        _uiState.update {
            it.copy(
                isInspectingYoutubeQualities = false,
                youtubeInspectedQualities = emptyList(),
                youtubeQualitiesInspectError = null,
                youtubeInspectedPlayerJson = null,
                youtubeInspectedVideoId = null,
                youtubeInspectedTitle = null
            )
        }
    }

    // --- Long-press multi-selection & Deleted Videos recovery ---

    fun toggleVideoSelection(videoId: String) {
        _uiState.update { state ->
            val next = state.selectedVideoIds.toMutableSet()
            if (!next.add(videoId)) next.remove(videoId)
            state.copy(selectedVideoIds = next)
        }
    }

    fun clearVideoSelection() {
        _uiState.update {
            it.copy(selectedVideoIds = emptySet(), showDeleteSelectedDialog = false)
        }
    }

    fun copySelectedVideos() {
        val selectedIds = _uiState.value.selectedVideoIds
        if (selectedIds.isEmpty()) return
        val selectedItems = _uiState.value.videos.filter { it.id in selectedIds }
        if (selectedItems.isEmpty()) return
        _uiState.update {
            it.copy(
                clipboardMode = SelectionClipboardMode.COPY,
                clipboardVideos = selectedItems,
                selectedVideoIds = emptySet()
            )
        }
        showToast("Copied ${selectedItems.size} video(s) — open a folder and tap Paste")
    }

    fun cutSelectedVideos() {
        val selectedIds = _uiState.value.selectedVideoIds
        if (selectedIds.isEmpty()) return
        val selectedItems = _uiState.value.videos.filter { it.id in selectedIds }
        if (selectedItems.isEmpty()) return
        _uiState.update {
            it.copy(
                clipboardMode = SelectionClipboardMode.CUT,
                clipboardVideos = selectedItems,
                selectedVideoIds = emptySet()
            )
        }
        showToast("Cut ${selectedItems.size} video(s) — open a folder and tap Paste")
    }

    fun cancelClipboardOperation() {
        _uiState.update {
            it.copy(
                clipboardMode = null,
                clipboardVideos = emptyList(),
                isTransferringVideos = false
            )
        }
        showToast("Cancelled")
    }

    fun pasteClipboardVideosToCurrentFolder(folderNameOverride: String? = null) {
        val state = _uiState.value
        val mode = state.clipboardMode ?: return
        val sources = state.clipboardVideos
        if (sources.isEmpty() || state.isTransferringVideos) return

        val destFolderName = folderNameOverride?.takeIf { it.isNotBlank() }
            ?: state.selectedFolderName?.takeIf { it.isNotBlank() }
        if (destFolderName.isNullOrBlank()) {
            _uiState.update { it.copy(activeBottomTab = BottomNavTab.FOLDERS) }
            showToast("Open a target folder inside Folders, then tap Paste")
            return
        }

        val destSampleVideos = state.folderGroups
            .firstOrNull { it.name.equals(destFolderName, ignoreCase = true) }
            ?.videos
            .orEmpty()

        _uiState.update { it.copy(isTransferringVideos = true) }
        viewModelScope.launch {
            val result = DeviceVideoFileTransfer.transferVideosToFolder(
                context = appContext,
                mode = mode,
                sources = sources,
                destinationFolderName = destFolderName,
                destinationFolderVideos = destSampleVideos
            )

            // Reconcile library immediately so both copied & moved items reflect cleanly in target folder
            if (result.transferredVideos.isNotEmpty() || result.removedSourceIds.isNotEmpty()) {
                val updatedRaw = rawLibraryVideos
                    .filter { it.id !in result.removedSourceIds }
                    .let { base ->
                        val existingUrls = base.mapTo(HashSet()) { it.mediaUrl }
                        base + result.transferredVideos.filter { it.mediaUrl !in existingUrls }
                    }
                result.removedSourceIds.forEach { knownVideosById.remove(it) }
                applyVideoListOffMainThread(
                    newVideos = updatedRaw,
                    accessState = _uiState.value.mediaAccessState,
                    isScanning = false,
                    cacheReady = true
                )
                VideoCacheRepository.saveCachedVideos(appContext, updatedRaw)
            }

            _uiState.update { current ->
                current.copy(
                    clipboardMode = null,
                    clipboardVideos = emptyList(),
                    isTransferringVideos = false,
                    pendingSystemDeleteRequest = if (result.pendingDeleteIntentSender != null &&
                        result.pendingSystemDeleteIds.isNotEmpty()
                    ) {
                        PendingSystemDeleteRequest(
                            requestId = SystemClock.elapsedRealtime(),
                            intentSender = result.pendingDeleteIntentSender,
                            targetVideoIds = result.pendingSystemDeleteIds,
                            fromShorts = false,
                            fromCutMove = true
                        )
                    } else {
                        current.pendingSystemDeleteRequest
                    }
                )
            }

            val actionVerb = if (mode == SelectionClipboardMode.COPY) "Copied" else "Moved"
            val doneCount = result.transferredVideos.size
            when {
                doneCount > 0 && result.failedCount == 0 ->
                    showToast("$actionVerb $doneCount video(s) to $destFolderName")
                doneCount > 0 ->
                    showToast("$actionVerb $doneCount video(s); ${result.failedCount} failed")
                else ->
                    showToast("Unable to ${if (mode == SelectionClipboardMode.COPY) "copy" else "move"} video(s) to $destFolderName")
            }

            if (hasMediaPermission()) {
                refreshDeviceVideosInBackground(
                    showSpinner = false,
                    showFeedbackToast = false,
                    forceScan = true
                )
            }
        }
    }

    fun requestDeleteSelectedVideos() {
        if (_uiState.value.selectedVideoIds.isEmpty()) return
        _uiState.update { it.copy(showDeleteSelectedDialog = true) }
    }

    fun cancelDeleteSelectedVideos() {
        _uiState.update { it.copy(showDeleteSelectedDialog = false) }
    }

    fun confirmDeleteSelectedVideos() {
        val toDelete = _uiState.value.selectedVideoIds
        if (toDelete.isEmpty()) {
            _uiState.update { it.copy(showDeleteSelectedDialog = false) }
            return
        }
        val targetVideos = _uiState.value.videos.filter { it.id in toDelete }
        _uiState.update {
            it.copy(
                selectedVideoIds = emptySet(),
                showDeleteSelectedDialog = false
            )
        }
        if (targetVideos.isEmpty()) return
        moveVideosToTrash(targetVideos, fromShorts = false)
    }

    private fun moveVideosToTrash(targets: List<VideoItem>, fromShorts: Boolean) {
        if (targets.isEmpty()) return
        val ids = targets.map { it.id }.toSet()
        targets.forEach { knownVideosById[it.id] = it }
        val previousShortsIndex = _uiState.value.shortsCurrentIndex
        applyDeletedIdsImmediately(ids)
        viewModelScope.launch {
            prefsRepo.moveVideosToDeleted(ids.toList())
        }
        if (fromShorts && _uiState.value.isShortsActive) {
            advanceShortsAfterRemoval(ids, previousShortsIndex)
        }
        showToast(
            if (ids.size == 1) "Moved to Trash / Recovery"
            else "Moved ${ids.size} videos to Trash / Recovery"
        )
    }

    private fun advanceShortsAfterRemoval(removedIds: Set<String>, previousIndex: Int) {
        if (lastExitedShortId in removedIds) {
            lastExitedShortId = null
            lastExitedShortPositionMs = 0L
        }
        if (pendingRestoreShortId in removedIds) {
            pendingRestoreShortId = null
            pendingRestoreShortPositionMs = 0L
        }
        val remainingShorts = _uiState.value.shortVideos
        val nextIdx = if (remainingShorts.isEmpty()) 0 else previousIndex.coerceIn(0, remainingShorts.lastIndex)
        val nextShort = remainingShorts.getOrNull(nextIdx)
        val updatedPlayed = (_uiState.value.shortsPlayedInCycleIds - removedIds).let { set ->
            if (nextShort != null) set + nextShort.id else set
        }
        _uiState.update { state ->
            state.copy(
                shortsCurrentIndex = nextIdx,
                shortsTargetPage = nextIdx,
                shortsScrollTrigger = if (remainingShorts.isNotEmpty()) state.shortsScrollTrigger + 1 else state.shortsScrollTrigger,
                shortsPlayedInCycleIds = updatedPlayed,
                currentVideo = nextShort,
                isPreviewFallbackMode = false,
                playbackErrorMessage = null,
                isBuffering = nextShort != null
            )
        }
        viewModelScope.launch {
            prefsRepo.setShortsSession(
                active = true,
                videoId = nextShort?.id,
                positionMs = 0L
            )
        }
        if (nextShort != null) {
            loadShortInPlayer(nextShort, startPositionMs = 0L)
        } else {
            exoPlayer.playWhenReady = false
            exoPlayer.stop()
            exoPlayer.clearMediaItems()
            _playbackProgress.value = PlaybackProgress()
        }
    }

    fun onSystemDeleteConfirmationResult(granted: Boolean) {
        val req = _uiState.value.pendingSystemDeleteRequest ?: return
        _uiState.update { it.copy(pendingSystemDeleteRequest = null) }
        if (granted) {
            if (req.fromCutMove) {
                viewModelScope.launch {
                    val updated = rawLibraryVideos.filter { it.id !in req.targetVideoIds }
                    req.targetVideoIds.forEach { knownVideosById.remove(it) }
                    applyVideoListOffMainThread(
                        newVideos = updated,
                        accessState = _uiState.value.mediaAccessState,
                        isScanning = false,
                        cacheReady = true
                    )
                    VideoCacheRepository.saveCachedVideos(appContext, updated)
                    if (hasMediaPermission()) {
                        refreshDeviceVideosInBackground(showSpinner = false, showFeedbackToast = false, forceScan = true)
                    }
                }
                showToast("Move completed — original file removed")
            } else {
                finalizePermanentDeletion(req.targetVideoIds, fromShorts = req.fromShorts)
                showToast(
                    if (req.targetVideoIds.size == 1) "Video permanently deleted from device"
                    else "Permanently deleted ${req.targetVideoIds.size} videos from device"
                )
            }
        } else {
            if (req.fromShorts && _uiState.value.isShortsActive && _uiState.value.currentVideo != null) {
                exoPlayer.play()
                _uiState.update { it.copy(isPlaying = true) }
            }
            showToast(if (req.fromCutMove) "Original file kept on device" else "Permanent delete cancelled")
        }
    }

    private fun executeRealDeviceDelete(targets: List<VideoItem>, fromShorts: Boolean) {
        viewModelScope.launch {
            when (val result = DeviceVideoFileDeleter.deleteVideosFromDevice(appContext, targets)) {
                is DeviceDeleteResult.Completed -> {
                    if (result.deletedIds.isNotEmpty()) {
                        finalizePermanentDeletion(result.deletedIds, fromShorts = fromShorts)
                    }
                    when {
                        result.deletedIds.isNotEmpty() && result.failedIds.isEmpty() -> showToast(
                            if (result.deletedIds.size == 1) "Video permanently deleted from device"
                            else "Permanently deleted ${result.deletedIds.size} videos from device"
                        )
                        result.deletedIds.isNotEmpty() -> showToast(
                            "Permanently deleted ${result.deletedIds.size} video(s); ${result.failedIds.size} could not be removed"
                        )
                        else -> showToast("Unable to delete video file from device storage")
                    }
                }
                is DeviceDeleteResult.RequiresSystemConfirmation -> {
                    if (result.directlyDeletedIds.isNotEmpty()) {
                        finalizePermanentDeletion(result.directlyDeletedIds, fromShorts = fromShorts)
                    }
                    _uiState.update {
                        it.copy(
                            pendingSystemDeleteRequest = PendingSystemDeleteRequest(
                                requestId = SystemClock.elapsedRealtime(),
                                intentSender = result.intentSender,
                                targetVideoIds = result.pendingApprovalIds,
                                fromShorts = fromShorts
                            )
                        )
                    }
                }
            }
        }
    }

    private fun finalizePermanentDeletion(deletedIds: Set<String>, fromShorts: Boolean) {
        if (deletedIds.isEmpty()) return
        deletedIds.forEach { knownVideosById.remove(it) }
        if (lastExitedShortId in deletedIds) {
            lastExitedShortId = null
            lastExitedShortPositionMs = 0L
        }
        if (pendingRestoreShortId in deletedIds) {
            pendingRestoreShortId = null
            pendingRestoreShortPositionMs = 0L
        }

        val currentIdx = _uiState.value.shortsCurrentIndex
        applyPermanentRemovalImmediately(deletedIds)
        viewModelScope.launch {
            prefsRepo.permanentlyRemoveDeletedVideos(deletedIds)
            deletedIds.forEach { prefsRepo.saveVideoPosition(it, 0L) }
        }

        if (fromShorts && _uiState.value.isShortsActive) {
            advanceShortsAfterRemoval(deletedIds, currentIdx)
        }
    }

    fun openDeletedVideosScreen() {
        _uiState.update {
            it.copy(
                showDeletedVideosScreen = true,
                selectedDeletedVideoId = null,
                isDeletedSearchOpen = false,
                deletedSearchQuery = "",
                filteredDeletedVideos = it.deletedVideos
            )
        }
    }

    fun closeDeletedVideosScreen() {
        _uiState.update {
            it.copy(
                showDeletedVideosScreen = false,
                selectedDeletedVideoId = null,
                isDeletedSearchOpen = false,
                deletedSearchQuery = ""
            )
        }
    }

    fun toggleDeletedSearch() {
        _uiState.update { state ->
            val opening = !state.isDeletedSearchOpen
            val nextQuery = if (!opening) "" else state.deletedSearchQuery
            state.copy(
                isDeletedSearchOpen = opening,
                deletedSearchQuery = nextQuery,
                filteredDeletedVideos = filterDeletedVideosSync(state.deletedVideos, nextQuery)
            )
        }
    }

    fun updateDeletedSearchQuery(query: String) {
        _uiState.update { state ->
            state.copy(
                deletedSearchQuery = query,
                filteredDeletedVideos = filterDeletedVideosSync(state.deletedVideos, query)
            )
        }
    }

    fun toggleSingleDeletedVideoSelection(videoId: String) {
        _uiState.update { state ->
            val nextId = if (state.selectedDeletedVideoId == videoId) null else videoId
            state.copy(selectedDeletedVideoId = nextId)
        }
    }

    fun clearSingleDeletedVideoSelection() {
        _uiState.update { it.copy(selectedDeletedVideoId = null) }
    }

    fun recoverSingleDeletedVideo(videoId: String) {
        applyRecoverIdsImmediately(setOf(videoId))
        viewModelScope.launch { prefsRepo.recoverDeletedVideos(listOf(videoId)) }
        showToast("Video recovered")
    }

    fun recoverAllDeletedVideos() {
        val count = _uiState.value.deletedVideos.size
        if (count == 0) return
        applyRecoverIdsImmediately(_uiState.value.deletedVideos.map { it.id }.toSet())
        viewModelScope.launch { prefsRepo.recoverAllDeletedVideos() }
        showToast(if (count == 1) "Recovered 1 video" else "Recovered $count videos")
    }

    fun permanentlyRemoveSingleDeletedVideo(videoId: String) {
        val targets = _uiState.value.deletedVideos.filter { it.id == videoId }
        if (targets.isEmpty()) return
        executeRealDeviceDelete(targets, fromShorts = false)
    }

    fun clearAllDeletedVideos() {
        val targets = _uiState.value.deletedVideos
        if (targets.isEmpty()) return
        executeRealDeviceDelete(targets, fromShorts = false)
    }

    private fun applyDeletedIdsImmediately(ids: Set<String>) {
        val updatedDeletedSet = _uiState.value.preferences.deletedVideoIds + ids
        val prefs = _uiState.value.preferences.copy(deletedVideoIds = updatedDeletedSet)
        val split = splitActiveAndDeleted(rawLibraryVideos, prefs.deletedVideoIds, prefs.permanentlyRemovedIds)
        val computed = computeProjectionsSync(split.active, _uiState.value.searchQuery)
        val filteredDeleted = filterDeletedVideosSync(split.deleted, _uiState.value.deletedSearchQuery)
        val tvLib = ZingTvScheduler.extractChannelLibrary(split.active)
        val nowMs = zingTvTimeProvider()
        val activePromo = resolveActiveBreakPromoAndPrune(prefs, nowMs)
        val tvSnap = ZingTvScheduler.resolveAt(nowMs, tvLib, zingTvTimeZone, prefs.zingTvScheduledSlots, activePromo)
        val tvWin = ZingTvScheduler.resolveActiveWindowAt(nowMs, tvLib, prefs.zingTvScheduledSlots, zingTvTimeZone)
        val tvGuide = ZingTvScheduler.buildNineItemScheduleBar(nowMs, tvLib, prefs.zingTvScheduledSlots, zingTvTimeZone)
        _uiState.update { state ->
            state.copy(
                preferences = prefs,
                videos = split.active,
                filteredVideos = computed.filtered,
                shortVideos = computed.shorts,
                tvShowVideos = computed.tvShows,
                movieVideos = computed.movies,
                folderGroups = computed.folders,
                deletedVideos = split.deleted,
                filteredDeletedVideos = filteredDeleted,
                selectedFolderName = state.selectedFolderName?.takeIf { sel ->
                    computed.folders.any { it.name == sel }
                },
                zingTvLibrary = tvLib,
                zingTvSnapshot = tvSnap,
                zingTvActiveWindow = tvWin,
                zingTvGuideEntries = tvGuide
            )
        }
        if (_uiState.value.isZingTvActive) {
            syncZingTvScheduleNow()
        }
    }

    private fun applyRecoverIdsImmediately(ids: Set<String>) {
        val updatedDeletedSet = _uiState.value.preferences.deletedVideoIds - ids
        val prefs = _uiState.value.preferences.copy(deletedVideoIds = updatedDeletedSet)
        val split = splitActiveAndDeleted(rawLibraryVideos, prefs.deletedVideoIds, prefs.permanentlyRemovedIds)
        val computed = computeProjectionsSync(split.active, _uiState.value.searchQuery)
        val filteredDeleted = filterDeletedVideosSync(split.deleted, _uiState.value.deletedSearchQuery)
        val tvLib = ZingTvScheduler.extractChannelLibrary(split.active)
        val nowMs = zingTvTimeProvider()
        val activePromo = resolveActiveBreakPromoAndPrune(prefs, nowMs)
        val tvSnap = ZingTvScheduler.resolveAt(nowMs, tvLib, zingTvTimeZone, prefs.zingTvScheduledSlots, activePromo)
        val tvWin = ZingTvScheduler.resolveActiveWindowAt(nowMs, tvLib, prefs.zingTvScheduledSlots, zingTvTimeZone)
        val tvGuide = ZingTvScheduler.buildNineItemScheduleBar(nowMs, tvLib, prefs.zingTvScheduledSlots, zingTvTimeZone)
        _uiState.update { state ->
            state.copy(
                preferences = prefs,
                videos = split.active,
                filteredVideos = computed.filtered,
                shortVideos = computed.shorts,
                tvShowVideos = computed.tvShows,
                movieVideos = computed.movies,
                folderGroups = computed.folders,
                deletedVideos = split.deleted,
                filteredDeletedVideos = filteredDeleted,
                selectedDeletedVideoId = state.selectedDeletedVideoId?.takeIf { sel ->
                    split.deleted.any { it.id == sel }
                },
                zingTvLibrary = tvLib,
                zingTvSnapshot = tvSnap,
                zingTvActiveWindow = tvWin,
                zingTvGuideEntries = tvGuide
            )
        }
        if (_uiState.value.isZingTvActive) {
            syncZingTvScheduleNow()
        }
    }

    private fun applyPermanentRemovalImmediately(ids: Set<String>) {
        sessionPermanentlyRemovedIds.addAll(ids)
        val updatedDeletedSet = _uiState.value.preferences.deletedVideoIds - ids
        val updatedRemovedSet = _uiState.value.preferences.permanentlyRemovedIds + ids
        val prefs = _uiState.value.preferences.copy(
            deletedVideoIds = updatedDeletedSet,
            permanentlyRemovedIds = updatedRemovedSet
        )
        rawLibraryVideos = rawLibraryVideos.filter { it.id !in updatedRemovedSet }
        val split = splitActiveAndDeleted(rawLibraryVideos, prefs.deletedVideoIds, prefs.permanentlyRemovedIds)
        val computed = computeProjectionsSync(split.active, _uiState.value.searchQuery)
        val filteredDeleted = filterDeletedVideosSync(split.deleted, _uiState.value.deletedSearchQuery)
        val tvLib = ZingTvScheduler.extractChannelLibrary(split.active)
        val nowMs = zingTvTimeProvider()
        val activePromo = resolveActiveBreakPromoAndPrune(prefs, nowMs)
        val tvSnap = ZingTvScheduler.resolveAt(nowMs, tvLib, zingTvTimeZone, prefs.zingTvScheduledSlots, activePromo)
        val tvWin = ZingTvScheduler.resolveActiveWindowAt(nowMs, tvLib, prefs.zingTvScheduledSlots, zingTvTimeZone)
        val tvGuide = ZingTvScheduler.buildNineItemScheduleBar(nowMs, tvLib, prefs.zingTvScheduledSlots, zingTvTimeZone)
        _uiState.update { state ->
            state.copy(
                preferences = prefs,
                videos = split.active,
                filteredVideos = computed.filtered,
                shortVideos = computed.shorts,
                tvShowVideos = computed.tvShows,
                movieVideos = computed.movies,
                folderGroups = computed.folders,
                deletedVideos = split.deleted,
                filteredDeletedVideos = filteredDeleted,
                selectedDeletedVideoId = state.selectedDeletedVideoId?.takeIf { sel ->
                    split.deleted.any { it.id == sel }
                },
                zingTvLibrary = tvLib,
                zingTvSnapshot = tvSnap,
                zingTvActiveWindow = tvWin,
                zingTvGuideEntries = tvGuide
            )
        }
        if (_uiState.value.isZingTvActive) {
            syncZingTvScheduleNow()
        }
        viewModelScope.launch {
            VideoCacheRepository.saveCachedVideos(appContext, rawLibraryVideos)
        }
    }

    fun startVideoDownload(
        url: String,
        qualityLabel: String,
        titleHint: String? = null,
        capturedStreamUrl: String? = null,
        capturedHeaders: Map<String, String> = emptyMap()
    ) {
        val trimmed = url.trim()
        if (!VideoDownloadManager.isValidHttpUrl(trimmed)) {
            val msg = "Please enter a valid video URL starting with https:// or http://"
            downloadController.setDialogError(msg)
            _uiState.update {
                it.copy(
                    downloaderProgress = null,
                    downloaderStatusMessage = null,
                    downloaderErrorMessage = msg
                )
            }
            return
        }
        if (VideoDownloadManager.isYouTubeUrl(trimmed)) {
            val msg = "Please download YouTube videos inside the menu → YouTube (saved to Movies / ${VideoDownloadManager.YOUTUBE_PUBLIC_FOLDER_NAME})."
            downloadController.setDialogError(msg)
            _uiState.update {
                it.copy(
                    downloaderProgress = null,
                    downloaderStatusMessage = null,
                    downloaderErrorMessage = msg
                )
            }
            return
        }
        downloadController.enqueueRegular(
            url = trimmed,
            qualityLabel = qualityLabel,
            titleHint = titleHint,
            capturedStreamUrl = capturedStreamUrl,
            capturedHeaders = capturedHeaders,
            preferencesOverride = _uiState.value.preferences
        )
        syncDownloadSnapshotNow()
    }

    fun clearYouTubePlaylistState() {
        _uiState.update {
            it.copy(
                isResolvingPlaylist = false,
                youtubePlaylistEntries = emptyList(),
                youtubePlaylistError = null
            )
        }
    }

    fun resolveYouTubePlaylist(
        playlistUrl: String,
        capturedItems: List<YouTubePlaylistEntry> = emptyList()
    ) {
        _uiState.update {
            it.copy(
                isResolvingPlaylist = true,
                youtubePlaylistEntries = capturedItems,
                youtubePlaylistError = null
            )
        }
        viewModelScope.launch {
            val resolved = VideoDownloadManager.resolveYouTubePlaylistVideos(
                context = appContext,
                playlistUrlOrId = playlistUrl,
                capturedItems = capturedItems
            )
            _uiState.update { state ->
                state.copy(
                    isResolvingPlaylist = false,
                    youtubePlaylistEntries = resolved,
                    youtubePlaylistError = if (resolved.isEmpty()) {
                        "No videos detected in this playlist yet. Scroll playlist and retry."
                    } else {
                        null
                    }
                )
            }
        }
    }

    fun startYouTubePlaylistDownload(
        entries: List<YouTubePlaylistEntry>,
        qualityLabel: String
    ) {
        if (entries.isEmpty()) return
        downloadController.enqueueYouTubePlaylist(
            entries = entries,
            qualityLabel = qualityLabel,
            preferencesOverride = _uiState.value.preferences
        )
        syncDownloadSnapshotNow()
    }

    fun startYouTubeVideoDownload(
        url: String,
        qualityLabel: String,
        titleHint: String? = null,
        capturedPlayerJson: String? = null,
        capturedStreams: List<CapturedYouTubeStream> = emptyList()
    ) {
        val normalizedUrl = VideoDownloadManager.extractFirstUrl(url)
            ?.let { VideoDownloadManager.normalizeYouTubeUrl(it) }
            ?: url.trim()
        if (!VideoDownloadManager.isValidHttpUrl(normalizedUrl)) {
            val msg = "No valid YouTube video URL found on this page."
            downloadController.setDialogError(msg)
            _uiState.update {
                it.copy(
                    downloaderProgress = null,
                    downloaderStatusMessage = null,
                    downloaderErrorMessage = msg
                )
            }
            return
        }
        val requestedVideoId = VideoDownloadManager.extractYouTubeVideoId(normalizedUrl)
        val inspectedMatches = requestedVideoId == null ||
            _uiState.value.youtubeInspectedVideoId == null ||
            _uiState.value.youtubeInspectedVideoId == requestedVideoId
        val effectivePlayerJson = capturedPlayerJson
            ?: if (inspectedMatches) _uiState.value.youtubeInspectedPlayerJson else null

        val added = downloadController.enqueueYouTube(
            url = normalizedUrl,
            qualityLabel = qualityLabel,
            titleHint = titleHint,
            capturedPlayerJson = effectivePlayerJson,
            capturedStreams = capturedStreams,
            preferencesOverride = _uiState.value.preferences
        )
        syncDownloadSnapshotNow()
        if (!added) {
            showToast("Already queued or downloading ($qualityLabel) — check Downloads")
        }
    }

    fun playLastDownloadedVideo(): Boolean {
        val state = _uiState.value
        val uri = state.lastDownloadedMediaUri
        val title = state.lastDownloadedTitle ?: "Downloaded Video"
        val folder = state.lastDownloadedFolderName ?: VideoDownloadManager.PUBLIC_FOLDER_NAME
        val matchingLibraryItem = state.videos.firstOrNull {
            (!uri.isNullOrBlank() && it.mediaUrl == uri) ||
                it.title.equals(title.substringBeforeLast('.'), ignoreCase = true) ||
                it.title.equals(title, ignoreCase = true)
        }
        val isAudioItem = title.endsWith(".mp3", ignoreCase = true) ||
            uri?.substringBefore('?')?.endsWith(".mp3", ignoreCase = true) == true
        val targetVideo = matchingLibraryItem ?: if (!uri.isNullOrBlank()) {
            VideoItem(
                id = "dl_${title.hashCode()}",
                title = title.substringBeforeLast('.').ifBlank { title },
                folderName = folder,
                isRecent = true,
                durationSec = 0L,
                durationText = "00:00",
                aspectHintPortrait = false,
                mediaUrl = uri,
                thumbnail = ThumbnailSource.CanvasArt(ProceduralScene.GENERIC_VIDEO),
                fallbackCaption = title,
                isDeviceVideo = true,
                hasKnownDuration = false
            )
        } else {
            return false
        }
        _uiState.update { it.copy(showDownloaderDialog = false, showDownloadsDialog = false) }
        openVideo(targetVideo, startFromBeginning = true, startPositionSec = 0L, forceAudioOnly = isAudioItem)
        return true
    }

    fun playCompletedDownload(item: CompletedDownloadItem): Boolean {
        val state = _uiState.value
        val uri = item.mediaUri ?: item.filePath?.let { Uri.fromFile(File(it)).toString() }
        val matchingLibraryItem = state.videos.firstOrNull {
            (!uri.isNullOrBlank() && it.mediaUrl == uri) ||
                it.title.equals(item.fileName.substringBeforeLast('.'), ignoreCase = true) ||
                it.title.equals(item.title, ignoreCase = true)
        }
        val isAudioItem = item.isAudio ||
            VideoDownloadManager.isMp3Quality(item.qualityLabel) ||
            item.fileName.endsWith(".mp3", ignoreCase = true)
        val targetVideo = matchingLibraryItem ?: if (!uri.isNullOrBlank()) {
            VideoItem(
                id = "dl_${item.id}",
                title = item.fileName.substringBeforeLast('.').ifBlank { item.title },
                folderName = item.folderName,
                isRecent = true,
                durationSec = 0L,
                durationText = "00:00",
                aspectHintPortrait = false,
                mediaUrl = uri,
                thumbnail = ThumbnailSource.CanvasArt(ProceduralScene.GENERIC_VIDEO),
                fallbackCaption = item.fileName,
                isDeviceVideo = true,
                hasKnownDuration = false
            )
        } else {
            return false
        }
        _uiState.update { it.copy(showDownloaderDialog = false, showDownloadsDialog = false) }
        openVideo(targetVideo, startFromBeginning = true, startPositionSec = 0L, forceAudioOnly = isAudioItem)
        return true
    }

    fun openLastDownloadedFolder() {
        val state = _uiState.value
        val folderName = state.lastDownloadedFolderName ?: VideoDownloadManager.PUBLIC_FOLDER_NAME
        val leafName = folderName.substringAfterLast('/').trim()
        val matchedFolder = state.folderGroups.firstOrNull {
            it.name.equals(folderName, ignoreCase = true) || it.name.equals(leafName, ignoreCase = true)
        }?.name
        _uiState.update {
            it.copy(
                showDownloaderDialog = false,
                showDownloadsDialog = false,
                activeBottomTab = BottomNavTab.FOLDERS,
                selectedFolderName = matchedFolder,
                selectedHomeCategory = null,
                showDeletedVideosScreen = false
            )
        }
    }

    private fun persistVideoPosition(videoId: String, positionSec: Long) {
        val safeSec = positionSec.coerceAtLeast(0L)
        _uiState.update { state ->
            val updatedMap = state.preferences.savedPositionsSec.toMutableMap()
            if (safeSec <= 0L) {
                updatedMap.remove(videoId)
            } else {
                updatedMap[videoId] = safeSec
            }
            state.copy(preferences = state.preferences.copy(savedPositionsSec = updatedMap))
        }
        viewModelScope.launch {
            prefsRepo.saveVideoPosition(videoId, safeSec)
        }
    }

    /**
     * Checks if [video] has a saved mid-way playback position. If yes, triggers the Resume Playback
     * popup ("OK" / "Cancel") and returns false; otherwise opens playback immediately and returns true.
     */
    fun requestOpenVideo(video: VideoItem): Boolean {
        val savedSec = _uiState.value.preferences.savedPositionsSec[video.id] ?: 0L
        val maxThreshold = if (video.durationSec > 6L) video.durationSec - 3L else Long.MAX_VALUE
        return if (savedSec >= 5L && savedSec < maxThreshold) {
            _uiState.update {
                it.copy(
                    resumePromptVideo = video,
                    resumePromptPositionSec = savedSec
                )
            }
            false
        } else {
            openVideo(video, startFromBeginning = true, startPositionSec = 0L)
            true
        }
    }

    fun confirmResumePlayback(): VideoItem? {
        val video = _uiState.value.resumePromptVideo ?: return null
        val savedSec = _uiState.value.resumePromptPositionSec
        _uiState.update { it.copy(resumePromptVideo = null, resumePromptPositionSec = 0L) }
        openVideo(video, startFromBeginning = false, startPositionSec = savedSec)
        return video
    }

    fun cancelResumePlayback(): VideoItem? {
        val video = _uiState.value.resumePromptVideo ?: return null
        _uiState.update { it.copy(resumePromptVideo = null, resumePromptPositionSec = 0L) }
        persistVideoPosition(video.id, 0L)
        openVideo(video, startFromBeginning = true, startPositionSec = 0L)
        return video
    }

    fun dismissResumePrompt() {
        _uiState.update { it.copy(resumePromptVideo = null, resumePromptPositionSec = 0L) }
    }

    fun openVideo(
        video: VideoItem,
        startFromBeginning: Boolean = true,
        startPositionSec: Long = 0L,
        forceAudioOnly: Boolean = false
    ) {
        seekDebounceJob?.cancel()
        pendingSeekTargetMs = null
        speedBeforeBoost = null
        shouldResumeOnForeground = false
        isScrubbing = false

        val clampedStartSec = if (startFromBeginning) 0L else startPositionSec.coerceAtLeast(0L)
        val isAudioTrack = forceAudioOnly ||
            video.mediaUrl.substringBefore('?').endsWith(".mp3", ignoreCase = true)
        _playbackProgress.value = PlaybackProgress(
            currentPositionSec = clampedStartSec,
            durationSec = video.durationSec.coerceAtLeast(1L)
        )
        _uiState.update {
            it.copy(
                isShortsActive = false,
                currentVideo = video,
                detectedPortrait = video.aspectHintPortrait,
                detectedAspectRatio = if (video.aspectHintPortrait) 9f / 16f else 16f / 9f,
                liveCueText = null,
                isPreviewFallbackMode = false,
                playbackErrorMessage = null,
                isPlayWhenReady = true,
                isBuffering = true,
                rotationDegrees = 0,
                showPlayerControls = true,
                isSpeedBoostActive = false,
                isAudioOnlyMode = isAudioTrack
            )
        }
        loadMediaInPlayer(video.mediaUrl, startFromBeginning = clampedStartSec == 0L, startPositionMs = clampedStartSec * 1000L)
    }

    fun closeVideo() {
        seekDebounceJob?.cancel()
        pendingSeekTargetMs = null
        speedBeforeBoost = null
        shouldResumeOnForeground = false
        isScrubbing = false

        val activeVideo = _uiState.value.currentVideo
        if (activeVideo != null && !_uiState.value.isShortsActive) {
            val posSec = if (!_uiState.value.isPreviewFallbackMode && exoPlayer.currentPosition > 0L) {
                (exoPlayer.currentPosition / 1000L).coerceAtLeast(0L)
            } else {
                _playbackProgress.value.currentPositionSec
            }
            val durSec = _playbackProgress.value.durationSec
            val finalPosToSave = if (posSec >= 5L && (durSec <= 6L || posSec < durSec - 3L)) posSec else 0L
            persistVideoPosition(activeVideo.id, finalPosToSave)
        }

        exoPlayer.playWhenReady = false
        exoPlayer.stop()
        exoPlayer.clearMediaItems()

        _uiState.update {
            it.copy(
                currentVideo = null,
                isShortsActive = false,
                isPlaying = false,
                isPlayWhenReady = false,
                isBuffering = false,
                isSpeedBoostActive = false,
                liveCueText = null
            )
        }
        _playbackProgress.value = PlaybackProgress()
    }

    fun consumeAutoRestoreShortsFlag() {
        _uiState.update { it.copy(shouldAutoRestoreShortsOnLaunch = false) }
    }

    fun openShortsPlayer(restoreSavedVideoId: Boolean = true) {
        seekDebounceJob?.cancel()
        pendingSeekTargetMs = null
        speedBeforeBoost = null
        shouldResumeOnForeground = false
        isScrubbing = false

        val shorts = _uiState.value.shortVideos
        val desiredId = if (restoreSavedVideoId) {
            lastExitedShortId ?: pendingRestoreShortId ?: _uiState.value.preferences.lastShortVideoId
        } else {
            null
        }
        val savedPosMs = if (restoreSavedVideoId && desiredId != null) {
            when {
                desiredId == lastExitedShortId -> lastExitedShortPositionMs
                desiredId == pendingRestoreShortId && pendingRestoreShortPositionMs > 0L -> pendingRestoreShortPositionMs
                desiredId == _uiState.value.preferences.lastShortVideoId -> _uiState.value.preferences.lastShortPositionMs
                else -> 0L
            }
        } else {
            0L
        }.coerceAtLeast(0L)

        val restoredRawIdx = if (!desiredId.isNullOrBlank()) {
            shorts.indexOfFirst { it.id == desiredId }
        } else {
            -1
        }
        val restoredIndex = if (restoredRawIdx >= 0) restoredRawIdx else 0
        val resumePosMs = if (restoredRawIdx >= 0) savedPosMs else 0L

        if (shorts.isNotEmpty()) {
            pendingRestoreShortId = null
            pendingRestoreShortPositionMs = 0L
        } else if (restoreSavedVideoId && !desiredId.isNullOrBlank()) {
            pendingRestoreShortId = desiredId
            pendingRestoreShortPositionMs = savedPosMs
        }

        val targetShort = shorts.getOrNull(restoredIndex)
        _uiState.update {
            it.copy(
                isShortsActive = true,
                shortsCurrentIndex = restoredIndex,
                shortsTargetPage = restoredIndex,
                shortsScrollTrigger = if (restoredIndex > 0) it.shortsScrollTrigger + 1 else 0,
                shortsPlayedInCycleIds = if (targetShort != null) setOf(targetShort.id) else emptySet(),
                shortsDeleteConfirmVideo = null,
                shouldAutoRestoreShortsOnLaunch = false,
                currentVideo = targetShort,
                isPreviewFallbackMode = false,
                playbackErrorMessage = null,
                isPlayWhenReady = targetShort != null,
                isBuffering = targetShort != null,
                isSpeedBoostActive = false
            )
        }
        if (targetShort != null) {
            lastExitedShortId = targetShort.id
            lastExitedShortPositionMs = resumePosMs
            viewModelScope.launch {
                prefsRepo.setShortsSession(
                    active = true,
                    videoId = targetShort.id,
                    positionMs = resumePosMs
                )
            }
            loadShortInPlayer(targetShort, startPositionMs = resumePosMs)
        } else {
            viewModelScope.launch {
                prefsRepo.setShortsSession(active = true, videoId = desiredId, positionMs = savedPosMs)
            }
            exoPlayer.playWhenReady = false
            exoPlayer.stop()
            exoPlayer.clearMediaItems()
            _playbackProgress.value = PlaybackProgress()
        }
    }

    fun selectShortPage(pageIndex: Int) {
        val state = _uiState.value
        if (!state.isShortsActive) return
        val shorts = state.shortVideos
        if (pageIndex !in shorts.indices) return
        val target = shorts[pageIndex]
        if (state.shortsCurrentIndex == pageIndex && state.currentVideo?.id == target.id) return

        val allIds = shorts.map { it.id }.toSet()
        val updatedPlayed = if (state.shortsPlayedInCycleIds.containsAll(allIds)) {
            setOf(target.id)
        } else {
            state.shortsPlayedInCycleIds + target.id
        }

        lastExitedShortId = target.id
        lastExitedShortPositionMs = 0L
        _uiState.update {
            it.copy(
                shortsCurrentIndex = pageIndex,
                shortsTargetPage = pageIndex,
                currentVideo = target,
                shortsPlayedInCycleIds = updatedPlayed,
                isPreviewFallbackMode = false,
                playbackErrorMessage = null,
                isBuffering = true
            )
        }
        viewModelScope.launch {
            prefsRepo.setShortsSession(active = true, videoId = target.id, positionMs = 0L)
        }
        // Always start from 00:00 when explicitly swiping to another short page inside Shorts
        loadShortInPlayer(target, startPositionMs = 0L)
    }

    fun stepShortPage(delta: Int) {
        val state = _uiState.value
        if (!state.isShortsActive || state.shortVideos.isEmpty()) return
        val nextIdx = (state.shortsCurrentIndex + delta).coerceIn(0, state.shortVideos.lastIndex)
        if (nextIdx == state.shortsCurrentIndex) return
        _uiState.update {
            it.copy(
                shortsTargetPage = nextIdx,
                shortsScrollTrigger = it.shortsScrollTrigger + 1
            )
        }
        selectShortPage(nextIdx)
    }

    fun handleShortVideoEnded() {
        val state = _uiState.value
        if (!state.isShortsActive) return
        if (state.shortsDeleteConfirmVideo != null) return
        val shorts = state.shortVideos
        if (shorts.isEmpty()) return

        val step = nextNonRepeatingShortIndex(
            videos = shorts,
            currentIndex = state.shortsCurrentIndex,
            playedInCycleIds = state.shortsPlayedInCycleIds
        ) ?: return

        if (state.shortsAutoScroll) {
            if (shorts.size > 1 && step.nextIndex != state.shortsCurrentIndex) {
                val nextPlayed = if (step.restartedCycle) {
                    emptySet()
                } else {
                    step.updatedPlayedIds
                }
                val nextShort = shorts[step.nextIndex]
                lastExitedShortId = nextShort.id
                lastExitedShortPositionMs = 0L
                _uiState.update {
                    it.copy(
                        shortsPlayedInCycleIds = nextPlayed,
                        shortsTargetPage = step.nextIndex,
                        shortsScrollTrigger = it.shortsScrollTrigger + 1
                    )
                }
                viewModelScope.launch {
                    prefsRepo.setShortsSession(active = true, videoId = nextShort.id, positionMs = 0L)
                }
            } else {
                lastExitedShortPositionMs = 0L
                _uiState.update { it.copy(shortsPlayedInCycleIds = step.updatedPlayedIds) }
                exoPlayer.seekTo(0L)
                exoPlayer.play()
            }
        } else {
            _uiState.update { it.copy(isPlaying = false, shortsPlayedInCycleIds = step.updatedPlayedIds) }
            exoPlayer.seekTo(0L)
            exoPlayer.pause()
        }
    }

    fun toggleShortsAutoScroll() {
        val next = !_uiState.value.shortsAutoScroll
        _uiState.update { it.copy(shortsAutoScroll = next) }
        viewModelScope.launch { prefsRepo.setShortsAutoScroll(next) }
        showToast(if (next) "Auto Scroll On" else "Auto Scroll Off")
    }

    fun toggleShortsAudio() {
        val nextMuted = !_uiState.value.shortsAudioMuted
        val activePct = if (nextMuted) 0 else _uiState.value.volumePercent
        boostAudioProcessor.setVolumePercent(activePct)
        exoPlayer.volume = if (nextMuted || activePct == 0) 0f else 1f
        _uiState.update { it.copy(shortsAudioMuted = nextMuted) }
        showToast(if (nextMuted) "Audio Muted" else "Audio On")
    }

    fun requestDeleteShortVideo() {
        val state = _uiState.value
        val active = state.currentVideo ?: return
        shortsWasPlayingBeforeDeleteDialog = state.isPlaying || exoPlayer.isPlaying || exoPlayer.playWhenReady
        exoPlayer.pause()
        _uiState.update {
            it.copy(
                isPlaying = false,
                shortsDeleteConfirmVideo = active
            )
        }
    }

    fun cancelDeleteShortVideo() {
        if (_uiState.value.shortsDeleteConfirmVideo == null) return
        val resumePlayback = shortsWasPlayingBeforeDeleteDialog
        shortsWasPlayingBeforeDeleteDialog = false
        _uiState.update { it.copy(shortsDeleteConfirmVideo = null) }
        if (resumePlayback) {
            exoPlayer.play()
            _uiState.update { it.copy(isPlaying = true) }
        }
    }

    fun confirmDeleteShortVideo() {
        val target = _uiState.value.shortsDeleteConfirmVideo ?: return
        shortsWasPlayingBeforeDeleteDialog = false
        _uiState.update { it.copy(shortsDeleteConfirmVideo = null) }
        moveVideosToTrash(listOf(target), fromShorts = true)
    }

    fun closeShortsPlayer() {
        seekDebounceJob?.cancel()
        pendingSeekTargetMs = null
        speedBeforeBoost = null
        shouldResumeOnForeground = false
        shortsWasPlayingBeforeDeleteDialog = false
        pendingRestoreShortId = null
        pendingRestoreShortPositionMs = 0L
        isScrubbing = false

        val activeShort = _uiState.value.currentVideo
        val livePosMs = if (activeShort != null) currentLivePlaybackPositionMs() else 0L
        if (activeShort != null) {
            lastExitedShortId = activeShort.id
            lastExitedShortPositionMs = livePosMs
        }

        exoPlayer.playWhenReady = false
        exoPlayer.stop()
        exoPlayer.clearMediaItems()
        exoPlayer.repeatMode = _uiState.value.repeatMode
        val restoredPct = _uiState.value.volumePercent.coerceIn(0, 200)
        boostAudioProcessor.setVolumePercent(restoredPct)
        exoPlayer.volume = if (restoredPct == 0) 0f else 1.0f

        _uiState.update {
            it.copy(
                isShortsActive = false,
                shortsDeleteConfirmVideo = null,
                currentVideo = null,
                isPlaying = false,
                isPlayWhenReady = false,
                isBuffering = false,
                shortsAudioMuted = false,
                liveCueText = null
            )
        }
        _playbackProgress.value = PlaybackProgress()
        viewModelScope.launch {
            prefsRepo.setShortsSession(
                active = false,
                videoId = activeShort?.id ?: lastExitedShortId,
                positionMs = livePosMs
            )
        }
    }

    private fun currentLivePlaybackPositionMs(): Long {
        val state = _uiState.value
        val playerPos = if (!state.isPreviewFallbackMode && exoPlayer.currentPosition > 0L) {
            exoPlayer.currentPosition
        } else {
            _playbackProgress.value.currentPositionSec * 1000L
        }
        return playerPos.coerceAtLeast(0L)
    }

    private fun loadShortInPlayer(video: VideoItem, startPositionMs: Long = 0L) {
        val clampedStartMs = startPositionMs.coerceAtLeast(0L)
        val durSec = video.durationSec.coerceAtLeast(1L)
        val startSec = (clampedStartMs / 1000L).coerceIn(0L, durSec)
        _playbackProgress.value = PlaybackProgress(
            currentPositionSec = startSec,
            durationSec = durSec
        )
        exoPlayer.stop()
        exoPlayer.clearMediaItems()
        exoPlayer.setMediaItem(MediaItem.fromUri(Uri.parse(video.mediaUrl)))
        exoPlayer.prepare()
        exoPlayer.seekTo(clampedStartMs)
        exoPlayer.setPlaybackSpeed(_uiState.value.playbackSpeed)
        val activePct = if (_uiState.value.shortsAudioMuted) 0 else _uiState.value.volumePercent
        boostAudioProcessor.setVolumePercent(activePct)
        exoPlayer.volume = if (_uiState.value.shortsAudioMuted || activePct == 0) 0f else 1.0f
        exoPlayer.repeatMode = Player.REPEAT_MODE_OFF
        exoPlayer.playWhenReady = true
    }

    fun openZingTv() {
        seekDebounceJob?.cancel()
        pendingSeekTargetMs = null
        speedBeforeBoost = null
        shouldResumeOnForeground = false
        isScrubbing = false
        zingTvLoadedVideoId = null
        zingTvWasInBreak = false
        zingTvBreakPromoKey = null
        zingTvBreakPromoFinishedKey = null
        zingKidsStreamResolveJob?.cancel()
        zingKidsLoadedVideoId = null
        zingKidsWasInBreak = false

        val library = ZingTvScheduler.extractChannelLibrary(_uiState.value.videos)
        _uiState.update {
            it.copy(
                isZingTvActive = true,
                isZingKidsActive = false,
                isShortsActive = false,
                showPlayerControls = false,
                isPreviewFallbackMode = false,
                playbackErrorMessage = null,
                liveCueText = null,
                zingTvLibrary = library
            )
        }
        syncZingTvScheduleNow(forcePrepare = true)
    }

    fun closeZingTv() {
        seekDebounceJob?.cancel()
        pendingSeekTargetMs = null
        speedBeforeBoost = null
        shouldResumeOnForeground = false
        isScrubbing = false
        zingTvLoadedVideoId = null
        zingTvWasInBreak = false
        zingTvBreakPromoKey = null
        zingTvBreakPromoFinishedKey = null

        exoPlayer.playWhenReady = false
        exoPlayer.stop()
        exoPlayer.clearMediaItems()
        exoPlayer.repeatMode = _uiState.value.repeatMode
        exoPlayer.setPlaybackSpeed(_uiState.value.playbackSpeed)

        _uiState.update {
            it.copy(
                isZingTvActive = false,
                currentVideo = null,
                isPlaying = false,
                isPlayWhenReady = false,
                isBuffering = false,
                isPreviewFallbackMode = false,
                playbackErrorMessage = null,
                liveCueText = null
            )
        }
        _playbackProgress.value = PlaybackProgress()
    }

    @VisibleForTesting
    fun setZingKidsDependenciesForTest(
        aiRepository: ZingKidsAiRepository,
        episodeFetcher: ZingKidsEpisodeFetcher
    ) {
        zingKidsAiRepository = aiRepository
        zingKidsEpisodeFetcher = episodeFetcher
        zingKidsBlocksByIndex.clear()
        zingKidsInFlightBlockIndices.clear()
        zingKidsFailedBlocks.clear()
        zingKidsResolvedStreamsById.clear()
        zingKidsRetriedVideoIds.clear()
        zingKidsHomePrefetchRequested = false
    }

    @VisibleForTesting
    fun setZingKidsBlocksForTest(blocks: Map<Long, ZingKidsBlockSchedule>) {
        zingKidsBlockLoadJob?.cancel()
        zingKidsBlocksByIndex.clear()
        zingKidsInFlightBlockIndices.clear()
        zingKidsFailedBlocks.clear()
        zingKidsBlocksByIndex.putAll(blocks)
        zingKidsHomePrefetchRequested = true
        val nowMs = zingTvTimeProvider()
        refreshZingKidsUiSummaryAt(nowMs)
        if (_uiState.value.isZingKidsActive) {
            syncZingKidsScheduleNow(forcePrepare = true)
        }
    }

    @VisibleForTesting
    fun setZingKidsPlaylistResolverForTest(
        resolver: suspend (String) -> YouTubePlaylistResolvedResult
    ) {
        zingKidsPlaylistResolver = resolver
    }

    @VisibleForTesting
    fun setZingKidsWatchMetadataResolverForTest(
        resolver: suspend (String) -> YouTubePlaylistEntry?
    ) {
        zingKidsWatchMetadataResolver = resolver
    }

    @VisibleForTesting
    fun setZingKidsM3u8ResolverForTest(
        resolver: suspend (String) -> List<M3u8ResolvedStream>
    ) {
        zingKidsM3u8Resolver = resolver
    }

    @VisibleForTesting
    fun setZingKidsInternetCheckForTest(check: () -> Boolean) {
        zingKidsInternetCheck = check
        if (_uiState.value.isZingKidsActive) {
            syncZingKidsScheduleNow(forcePrepare = check())
        }
    }

    private fun isSystemInternetConnected(): Boolean {
        val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return true
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val network = cm.activeNetwork
            val caps = network?.let { runCatching { cm.getNetworkCapabilities(it) }.getOrNull() }
            if (caps != null) {
                val hasKnownTransport = caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) ||
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) ||
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
                val hasInternet = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                if (hasKnownTransport && !hasInternet) return false
                if (hasKnownTransport || hasInternet) return true
            }
        }
        @Suppress("DEPRECATION")
        val info = runCatching { cm.activeNetworkInfo }.getOrNull()
        @Suppress("DEPRECATION")
        return info?.isConnected == true
    }

    private fun registerZingKidsNetworkCallback() {
        if (zingKidsNetworkCallback != null) return
        val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                viewModelScope.launch {
                    if (_uiState.value.isZingKidsActive && zingKidsInternetCheck()) {
                        if (_uiState.value.zingKidsIsOffline) {
                            syncZingKidsScheduleNow(forcePrepare = true)
                        }
                    }
                }
            }

            override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
                viewModelScope.launch {
                    if (_uiState.value.isZingKidsActive) {
                        val online = zingKidsInternetCheck()
                        if (!online) {
                            syncZingKidsScheduleNow(forcePrepare = false)
                        } else if (_uiState.value.zingKidsIsOffline) {
                            syncZingKidsScheduleNow(forcePrepare = true)
                        }
                    }
                }
            }

            override fun onLost(network: Network) {
                viewModelScope.launch {
                    if (_uiState.value.isZingKidsActive && !zingKidsInternetCheck()) {
                        syncZingKidsScheduleNow(forcePrepare = false)
                    }
                }
            }
        }
        val registered = runCatching {
            val req = NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build()
            cm.registerNetworkCallback(req, callback)
            true
        }.getOrDefault(false)
        if (registered) {
            zingKidsNetworkCallback = callback
        }
    }

    private fun unregisterZingKidsNetworkCallback() {
        val cb = zingKidsNetworkCallback ?: return
        zingKidsNetworkCallback = null
        val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
        runCatching { cm.unregisterNetworkCallback(cb) }
    }

    fun openZingKidsPlaylistDialog() {
        _uiState.update {
            it.copy(
                showZingKidsPlaylistDialog = true,
                zingKidsPlaylistError = null
            )
        }
    }

    fun closeZingKidsPlaylistDialog() {
        _uiState.update {
            it.copy(
                showZingKidsPlaylistDialog = false,
                zingKidsEditingItemId = null,
                zingKidsPlaylistError = null
            )
        }
    }

    fun startEditZingKidsVideoItem(itemId: String) {
        val exists = _uiState.value.zingKidsSavedVideos.any { it.id == itemId }
        if (!exists) return
        _uiState.update {
            it.copy(
                zingKidsEditingItemId = itemId,
                zingKidsPlaylistError = null
            )
        }
    }

    fun cancelEditZingKidsVideoItem() {
        _uiState.update {
            it.copy(
                zingKidsEditingItemId = null,
                zingKidsPlaylistError = null
            )
        }
    }

    fun deleteZingKidsVideoItem(itemId: String) {
        val existing = _uiState.value.preferences.zingKidsPlaylistSchedule ?: return
        val remaining = existing.episodes.filterNot { it.id == itemId }
        if (remaining.size == existing.episodes.size) return

        zingKidsResolvedStreamsById.remove(itemId)
        if (remaining.isEmpty()) {
            clearZingKidsPlaylist(keepDialogOpen = true)
            showToast("Removed last link — switched to AI schedule")
            return
        }

        val nowMs = zingTvTimeProvider()
        val deletedActiveItem = (_uiState.value.currentVideo?.id == itemId)
        val activeSlot = ZingKidsScheduler.resolvePlaylistSlotAt(nowMs, existing)
        val anchorMs = when {
            activeSlot == null -> nowMs
            deletedActiveItem -> {
                val targetIdx = activeSlot.first.coerceAtMost(remaining.lastIndex)
                ZingKidsScheduler.computeAnchorEpochMsForSlotPosition(
                    nowEpochMs = nowMs,
                    targetIndex = targetIdx,
                    elapsedInSlotMs = 0L,
                    episodes = remaining
                )
            }
            else -> {
                val survivingIdx = remaining.indexOfFirst { it.id == activeSlot.second.program.id }
                if (survivingIdx >= 0) {
                    ZingKidsScheduler.computeAnchorEpochMsForSlotPosition(
                        nowEpochMs = nowMs,
                        targetIndex = survivingIdx,
                        elapsedInSlotMs = (nowMs - activeSlot.second.startEpochMs).coerceAtLeast(0L),
                        episodes = remaining
                    )
                } else {
                    nowMs
                }
            }
        }

        val updatedSchedule = existing.copy(
            playlistUrl = if (existing.playlistId == CUSTOM_ZING_KIDS_M3U8_LIST_ID ||
                existing.playlistId == CUSTOM_ZING_KIDS_WATCH_LIST_ID
            ) {
                remaining.first().mediaUrl
            } else {
                existing.playlistUrl
            },
            updatedAtEpochMs = anchorMs,
            episodes = remaining
        )
        if (!deletedActiveItem) {
            val preservedWin = ZingKidsScheduler.resolvePlaylistSlotAt(nowMs, updatedSchedule)?.second
            if (preservedWin != null && preservedWin.program.id == zingKidsLoadedVideoId) {
                zingKidsLoadedSlotStartMs = preservedWin.startEpochMs
            }
        }
        applyAndPersistCustomKidsSchedule(
            schedule = updatedSchedule,
            closeDialog = false,
            resetPlayerState = deletedActiveItem,
            toastMessage = "Removed M3U8 stream from Zing Kids (${remaining.size} saved)"
        )
    }

    fun selectZingKidsM3u8Stream(itemId: String) {
        val existing = _uiState.value.preferences.zingKidsPlaylistSchedule ?: return
        val targetIdx = existing.episodes.indexOfFirst { it.id == itemId }
        if (targetIdx < 0) return
        val selected = existing.episodes[targetIdx]
        val nowMs = zingTvTimeProvider()
        val newAnchorMs = ZingKidsScheduler.computeAnchorEpochMsForSlotPosition(
            nowEpochMs = nowMs,
            targetIndex = targetIdx,
            elapsedInSlotMs = 0L,
            episodes = existing.episodes
        )
        val updatedSchedule = existing.copy(
            playlistUrl = selected.mediaUrl,
            updatedAtEpochMs = newAnchorMs
        )
        zingKidsLiveWindowRecoveryCount = 0
        applyAndPersistCustomKidsSchedule(
            schedule = updatedSchedule,
            closeDialog = true,
            resetPlayerState = true,
            toastMessage = "Playing ${selected.title} live on Zing Kids"
        )
    }

    fun submitZingKidsPlaylistUrl(rawUrl: String) {
        if (!zingKidsInternetCheck()) {
            _uiState.update {
                it.copy(
                    zingKidsIsOffline = true,
                    zingKidsIsUpdatingPlaylist = false,
                    zingKidsPlaylistError = "Internet connection required to verify and stream Zing Kids M3U8 links."
                )
            }
            return
        }

        val trimmed = rawUrl.trim()
        val editingId = _uiState.value.zingKidsEditingItemId
        if (trimmed.isEmpty()) {
            _uiState.update {
                it.copy(
                    zingKidsIsUpdatingPlaylist = false,
                    zingKidsPlaylistError = "Enter a valid M3U8 stream link (e.g. https://.../stream.m3u8)"
                )
            }
            return
        }
        val firstUrl = VideoDownloadManager.extractFirstUrl(trimmed) ?: trimmed
        val looksLikeYouTube = VideoDownloadManager.isYouTubeUrl(firstUrl) ||
            VideoDownloadManager.extractYouTubePlaylistId(firstUrl) != null
        val hasInlineM3uText = trimmed.contains("#EXTM3U", ignoreCase = true) ||
            trimmed.contains("#EXTINF", ignoreCase = true)

        if (looksLikeYouTube && !VideoDownloadManager.isM3u8StreamUrl(firstUrl)) {
            _uiState.update {
                it.copy(
                    zingKidsIsUpdatingPlaylist = false,
                    zingKidsPlaylistError = "Zing Kids uses M3U8 streams only — paste a valid .m3u8 stream link."
                )
            }
            return
        }
        if (editingId != null && hasInlineM3uText) {
            _uiState.update {
                it.copy(
                    zingKidsIsUpdatingPlaylist = false,
                    zingKidsPlaylistError = "Enter a single M3U8 stream URL while editing."
                )
            }
            return
        }
        if (!hasInlineM3uText && !firstUrl.startsWith("http://", ignoreCase = true) && !firstUrl.startsWith("https://", ignoreCase = true)) {
            _uiState.update {
                it.copy(
                    zingKidsIsUpdatingPlaylist = false,
                    zingKidsPlaylistError = "Enter a valid http/https M3U8 stream URL (e.g. https://.../live.m3u8)"
                )
            }
            return
        }

        zingKidsPlaylistLoadJob?.cancel()
        _uiState.update {
            it.copy(
                zingKidsIsUpdatingPlaylist = true,
                zingKidsPlaylistError = null
            )
        }
        zingKidsPlaylistLoadJob = viewModelScope.launch {
            val resolvedStreams = runCatching {
                zingKidsM3u8Resolver(trimmed)
            }.getOrDefault(emptyList())

            if (resolvedStreams.isEmpty()) {
                _uiState.update {
                    it.copy(
                        zingKidsIsUpdatingPlaylist = false,
                        zingKidsPlaylistError = "No valid M3U8 stream found. Enter an .m3u8 URL (live or VOD) and retry."
                    )
                }
                return@launch
            }

            val existing = _uiState.value.preferences.zingKidsPlaylistSchedule
            val existingEpisodes = existing?.episodes.orEmpty()
            val nowMs = zingTvTimeProvider()

            val updatedSchedule: ZingKidsPlaylistSchedule
            val resetPlayback: Boolean
            val toastMessage: String

            if (editingId != null && existing != null && existingEpisodes.any { it.id == editingId }) {
                val editIdx = existingEpisodes.indexOfFirst { it.id == editingId }
                val replacement = resolvedStreams.first()
                zingKidsItemSeq += 1L
                val targetFolder = existing.playlistTitle
                    .takeIf { it.isNotBlank() && it != "Zing Kids Links" }
                    ?: "Zing Kids M3U8"
                val durSec = replacement.durationSec.coerceAtLeast(2L)
                val updatedItem = VideoItem(
                    id = "m3u8_kids_${nowMs}_${zingKidsItemSeq}",
                    title = replacement.title,
                    folderName = targetFolder,
                    isRecent = true,
                    durationSec = durSec,
                    durationText = if (replacement.isLive) "LIVE" else formatDurationClock(durSec),
                    aspectHintPortrait = false,
                    mediaUrl = replacement.streamUrl,
                    thumbnail = ThumbnailSource.CanvasArt(ProceduralScene.GENERIC_VIDEO),
                    fallbackCaption = "$targetFolder • ${replacement.title}",
                    isDeviceVideo = false,
                    hasKnownDuration = replacement.hasKnownDuration,
                    relativePath = "M3U8 Live / Zing Kids"
                )
                val updatedEpisodes = existingEpisodes.toMutableList().apply {
                    set(editIdx, updatedItem)
                }
                val activeSlot = ZingKidsScheduler.resolvePlaylistSlotAt(nowMs, existing)
                val editedActiveItem = activeSlot != null && activeSlot.second.program.id == editingId
                val newAnchorMs = if (activeSlot != null) {
                    val targetIdx = activeSlot.first.coerceIn(0, updatedEpisodes.lastIndex)
                    val elapsedMs = if (editedActiveItem) 0L else (nowMs - activeSlot.second.startEpochMs).coerceAtLeast(0L)
                    ZingKidsScheduler.computeAnchorEpochMsForSlotPosition(
                        nowEpochMs = nowMs,
                        targetIndex = targetIdx,
                        elapsedInSlotMs = elapsedMs,
                        episodes = updatedEpisodes
                    )
                } else {
                    nowMs
                }
                zingKidsResolvedStreamsById.remove(editingId)
                updatedSchedule = existing.copy(
                    playlistUrl = if (editIdx == 0) updatedItem.mediaUrl else existing.playlistUrl,
                    playlistId = CUSTOM_ZING_KIDS_M3U8_LIST_ID,
                    playlistTitle = targetFolder,
                    updatedAtEpochMs = newAnchorMs,
                    episodes = updatedEpisodes
                )
                if (!editedActiveItem) {
                    val preservedWin = ZingKidsScheduler.resolvePlaylistSlotAt(nowMs, updatedSchedule)?.second
                    if (preservedWin != null && preservedWin.program.id == zingKidsLoadedVideoId) {
                        zingKidsLoadedSlotStartMs = preservedWin.startEpochMs
                    }
                }
                resetPlayback = editedActiveItem || !_uiState.value.playbackErrorMessage.isNullOrBlank()
                toastMessage = "Updated M3U8 stream in Zing Kids (${updatedEpisodes.size} saved)"
            } else {
                val targetTitle = existing?.playlistTitle
                    ?.takeIf { it.isNotBlank() && it != "Zing Kids Links" && existingEpisodes.isNotEmpty() }
                    ?: "Zing Kids M3U8"
                val targetUrl = existing?.playlistUrl
                    ?.takeIf { it.isNotBlank() && existingEpisodes.isNotEmpty() }
                    ?: resolvedStreams.first().streamUrl
                val newItems = resolvedStreams.map { entry ->
                    zingKidsItemSeq += 1L
                    val durSec = entry.durationSec.coerceAtLeast(2L)
                    VideoItem(
                        id = "m3u8_kids_${nowMs}_${zingKidsItemSeq}",
                        title = entry.title,
                        folderName = targetTitle,
                        isRecent = true,
                        durationSec = durSec,
                        durationText = if (entry.isLive) "LIVE" else formatDurationClock(durSec),
                        aspectHintPortrait = false,
                        mediaUrl = entry.streamUrl,
                        thumbnail = ThumbnailSource.CanvasArt(ProceduralScene.GENERIC_VIDEO),
                        fallbackCaption = "$targetTitle • ${entry.title}",
                        isDeviceVideo = false,
                        hasKnownDuration = entry.hasKnownDuration,
                        relativePath = "M3U8 Live / Zing Kids"
                    )
                }
                val updatedEpisodes = existingEpisodes + newItems
                val hadErrorOrEmpty = existingEpisodes.isEmpty() || !_uiState.value.playbackErrorMessage.isNullOrBlank()
                val activeSlot = existing?.takeIf { existingEpisodes.isNotEmpty() && !hadErrorOrEmpty }
                    ?.let { ZingKidsScheduler.resolvePlaylistSlotAt(nowMs, it) }
                val newAnchorMs = if (activeSlot != null) {
                    ZingKidsScheduler.computeAnchorEpochMsForSlotPosition(
                        nowEpochMs = nowMs,
                        targetIndex = activeSlot.first,
                        elapsedInSlotMs = (nowMs - activeSlot.second.startEpochMs).coerceAtLeast(0L),
                        episodes = updatedEpisodes
                    )
                } else {
                    nowMs
                }
                updatedSchedule = ZingKidsPlaylistSchedule(
                    playlistUrl = targetUrl,
                    playlistId = CUSTOM_ZING_KIDS_M3U8_LIST_ID,
                    playlistTitle = targetTitle,
                    updatedAtEpochMs = newAnchorMs,
                    episodes = updatedEpisodes
                )
                if (!hadErrorOrEmpty) {
                    val preservedWin = ZingKidsScheduler.resolvePlaylistSlotAt(nowMs, updatedSchedule)?.second
                    if (preservedWin != null && preservedWin.program.id == zingKidsLoadedVideoId) {
                        zingKidsLoadedSlotStartMs = preservedWin.startEpochMs
                    }
                }
                resetPlayback = hadErrorOrEmpty
                toastMessage = if (newItems.size > 1) {
                    "Added ${newItems.size} M3U8 streams to Zing Kids (${updatedEpisodes.size} saved)"
                } else {
                    "Added M3U8 stream to Zing Kids (${updatedEpisodes.size} saved)"
                }
            }

            applyAndPersistCustomKidsSchedule(
                schedule = updatedSchedule,
                closeDialog = false,
                resetPlayerState = resetPlayback,
                toastMessage = toastMessage
            )
        }
    }

    private fun buildKidsCustomNotice(schedule: ZingKidsPlaylistSchedule): String {
        val count = schedule.episodes.size
        return if (schedule.playlistId == CUSTOM_ZING_KIDS_M3U8_LIST_ID ||
            schedule.episodes.any { VideoDownloadManager.isM3u8StreamUrl(it.mediaUrl) }
        ) {
            "M3U8 Live • $count Stream${if (count == 1) "" else "s"} • Tap M3U8 to Switch"
        } else {
            "Unlimited Loop • $count Saved Video${if (count == 1) "" else "s"} • Live Schedule"
        }
    }

    private fun applyAndPersistCustomKidsSchedule(
        schedule: ZingKidsPlaylistSchedule,
        closeDialog: Boolean,
        resetPlayerState: Boolean,
        toastMessage: String?
    ) {
        val nowMs = zingTvTimeProvider()
        zingKidsBlockLoadJob?.cancel()
        if (resetPlayerState) {
            zingKidsStreamResolveJob?.cancel()
            zingKidsLoadedVideoId = null
            zingKidsLoadedSlotStartMs = Long.MIN_VALUE
            zingKidsWasInBreak = false
            zingKidsResolvingVideoId = null
            zingKidsBufferingStallMs = 0L
            zingKidsLiveWindowRecoveryCount = 0
            zingKidsRetriedVideoIds.clear()
        }

        val seq = synchronized(prefLock) {
            kidsPlaylistWriteSeq += 1L
            hasPendingKidsPlaylistOverride = true
            pendingKidsPlaylistOverride = schedule
            kidsPlaylistWriteSeq
        }

        val updatedPrefs = _uiState.value.preferences.copy(zingKidsPlaylistSchedule = schedule)
        val snap = ZingKidsScheduler.resolveAt(nowMs, zingKidsBlocksByIndex, zingTvTimeZone, schedule)
        val win = ZingKidsScheduler.resolveActiveWindowAt(nowMs, zingKidsBlocksByIndex, zingTvTimeZone, schedule)
        val guide = ZingKidsScheduler.buildNineItemScheduleBar(nowMs, zingKidsBlocksByIndex, zingTvTimeZone, schedule)
        val count = schedule.episodes.size
        val notice = buildKidsCustomNotice(schedule)

        _uiState.update {
            it.copy(
                preferences = updatedPrefs,
                zingKidsPlaylistUrl = schedule.playlistUrl,
                zingKidsPlaylistTitle = schedule.playlistTitle,
                zingKidsPlaylistVideoCount = count,
                zingKidsSavedVideos = schedule.episodes,
                zingKidsEditingItemId = null,
                zingKidsSeriesName = schedule.playlistTitle,
                zingKidsSnapshot = snap,
                zingKidsActiveWindow = win,
                zingKidsGuideEntries = guide,
                zingKidsIsLoading = false,
                zingKidsErrorMessage = null,
                playbackErrorMessage = if (resetPlayerState) null else it.playbackErrorMessage,
                zingKidsAiNotice = notice,
                zingKidsIsUpdatingPlaylist = false,
                zingKidsPlaylistError = null,
                showZingKidsPlaylistDialog = if (closeDialog) false else it.showZingKidsPlaylistDialog
            )
        }

        viewModelScope.launch {
            prefWriteMutex.withLock {
                if (synchronized(prefLock) { kidsPlaylistWriteSeq == seq }) {
                    prefsRepo.saveZingKidsPlaylistSchedule(schedule)
                }
            }
        }

        if (_uiState.value.isZingKidsActive) {
            syncZingKidsScheduleNow(forcePrepare = resetPlayerState)
        }
        if (!toastMessage.isNullOrBlank()) {
            showToast(toastMessage)
        }
    }

    fun clearZingKidsPlaylist(keepDialogOpen: Boolean = false) {
        zingKidsPlaylistLoadJob?.cancel()
        zingKidsStreamResolveJob?.cancel()
        zingKidsLoadedVideoId = null
        zingKidsLoadedSlotStartMs = Long.MIN_VALUE
        zingKidsWasInBreak = false
        zingKidsResolvingVideoId = null
        zingKidsBufferingStallMs = 0L
        zingKidsRetriedVideoIds.clear()

        val seq = synchronized(prefLock) {
            kidsPlaylistWriteSeq += 1L
            hasPendingKidsPlaylistOverride = true
            pendingKidsPlaylistOverride = null
            kidsPlaylistWriteSeq
        }

        val nowMs = zingTvTimeProvider()
        val updatedPrefs = _uiState.value.preferences.copy(zingKidsPlaylistSchedule = null)
        val snap = ZingKidsScheduler.resolveAt(nowMs, zingKidsBlocksByIndex, zingTvTimeZone, null)
        val win = ZingKidsScheduler.resolveActiveWindowAt(nowMs, zingKidsBlocksByIndex, zingTvTimeZone, null)
        val guide = ZingKidsScheduler.buildNineItemScheduleBar(nowMs, zingKidsBlocksByIndex, zingTvTimeZone, null)
        val bounds = ZingKidsScheduler.blockBoundsAt(nowMs, zingTvTimeZone)
        val curBlock = zingKidsBlocksByIndex[bounds.blockIndex]

        _uiState.update {
            it.copy(
                preferences = updatedPrefs,
                zingKidsPlaylistUrl = null,
                zingKidsPlaylistTitle = null,
                zingKidsPlaylistVideoCount = 0,
                zingKidsSavedVideos = emptyList(),
                zingKidsEditingItemId = null,
                zingKidsSeriesName = curBlock?.seriesName,
                zingKidsSnapshot = snap,
                zingKidsActiveWindow = win,
                zingKidsGuideEntries = guide,
                zingKidsIsLoading = curBlock == null,
                zingKidsErrorMessage = null,
                zingKidsAiNotice = curBlock?.curatorNotice?.takeIf { c -> curBlock.isAiPlaceholder && c.isNotBlank() },
                zingKidsIsUpdatingPlaylist = false,
                zingKidsPlaylistError = null,
                showZingKidsPlaylistDialog = if (keepDialogOpen) it.showZingKidsPlaylistDialog else false
            )
        }

        viewModelScope.launch {
            prefWriteMutex.withLock {
                if (synchronized(prefLock) { kidsPlaylistWriteSeq == seq }) {
                    prefsRepo.saveZingKidsPlaylistSchedule(null)
                }
            }
        }

        ensureZingKidsBlocksLoaded(nowMs, forceReloadCurrent = true)
        if (_uiState.value.isZingKidsActive) {
            syncZingKidsScheduleNow(forcePrepare = true)
        }
        if (!keepDialogOpen) {
            showToast("Switched back to AI 3-hour cartoon schedule")
        }
    }

    private fun reconcileActiveKidsPlaylistDurationFromPlayer() {
        if (exoPlayer.isCurrentMediaItemLive || !exoPlayer.isCurrentMediaItemSeekable) return
        val customSchedule = _uiState.value.preferences.zingKidsPlaylistSchedule
            ?.takeIf { it.episodes.isNotEmpty() } ?: return
        val activeId = _uiState.value.currentVideo?.id ?: return
        val actualDurMs = exoPlayer.duration
        if (actualDurMs == C.TIME_UNSET || actualDurMs < 2_000L) return
        val actualDurSec = ((actualDurMs + 500L) / 1000L).coerceAtLeast(2L)

        val idx = customSchedule.episodes.indexOfFirst { it.id == activeId }
        if (idx < 0) return
        val ep = customSchedule.episodes[idx]
        if (ep.hasKnownDuration && abs(ep.durationSec - actualDurSec) <= 3L) return

        val nowMs = zingTvTimeProvider()
        val curElapsedMs = exoPlayer.currentPosition.coerceIn(0L, (actualDurMs - 1_000L).coerceAtLeast(0L))
        val updatedEp = ep.copy(
            durationSec = actualDurSec,
            durationText = formatDurationClock(actualDurSec),
            hasKnownDuration = true
        )
        val updatedEpisodes = customSchedule.episodes.toMutableList().apply { set(idx, updatedEp) }
        val newAnchorMs = ZingKidsScheduler.computeAnchorEpochMsForSlotPosition(
            nowEpochMs = nowMs,
            targetIndex = idx,
            elapsedInSlotMs = curElapsedMs,
            episodes = updatedEpisodes
        )
        val updatedSchedule = customSchedule.copy(
            updatedAtEpochMs = newAnchorMs,
            episodes = updatedEpisodes
        )
        val updatedWin = ZingKidsScheduler.resolvePlaylistSlotAt(nowMs, updatedSchedule)?.second
        if (updatedWin != null && updatedWin.program.id == zingKidsLoadedVideoId) {
            zingKidsLoadedSlotStartMs = updatedWin.startEpochMs
        }

        applyAndPersistCustomKidsSchedule(
            schedule = updatedSchedule,
            closeDialog = false,
            resetPlayerState = false,
            toastMessage = null
        )
    }

    private fun handleZingKidsVideoEnded() {
        val customSchedule = _uiState.value.preferences.zingKidsPlaylistSchedule
            ?.takeIf { it.episodes.isNotEmpty() }
        if (customSchedule == null) {
            syncZingKidsScheduleNow()
            return
        }
        val nowMs = zingTvTimeProvider()
        val slot = ZingKidsScheduler.resolvePlaylistSlotAt(nowMs, customSchedule)
        if (slot != null) {
            val (idx, _) = slot
            val nextIdx = (idx + 1) % customSchedule.episodes.size
            val newAnchorMs = ZingKidsScheduler.computeAnchorEpochMsForSlotPosition(
                nowEpochMs = nowMs,
                targetIndex = nextIdx,
                elapsedInSlotMs = 0L,
                episodes = customSchedule.episodes
            )
            val reanchored = customSchedule.copy(updatedAtEpochMs = newAnchorMs)
            val seq = synchronized(prefLock) {
                kidsPlaylistWriteSeq += 1L
                hasPendingKidsPlaylistOverride = true
                pendingKidsPlaylistOverride = reanchored
                kidsPlaylistWriteSeq
            }
            val updatedPrefs = _uiState.value.preferences.copy(zingKidsPlaylistSchedule = reanchored)
            _uiState.update {
                it.copy(
                    preferences = updatedPrefs,
                    zingKidsSavedVideos = reanchored.episodes
                )
            }
            viewModelScope.launch {
                prefWriteMutex.withLock {
                    if (synchronized(prefLock) { kidsPlaylistWriteSeq == seq }) {
                        prefsRepo.saveZingKidsPlaylistSchedule(reanchored)
                    }
                }
            }
            if (customSchedule.episodes.size == 1 &&
                zingKidsLoadedVideoId == customSchedule.episodes[0].id &&
                exoPlayer.playbackState == Player.STATE_ENDED
            ) {
                val newWin = ZingKidsScheduler.resolvePlaylistSlotAt(nowMs, reanchored)?.second
                zingKidsLoadedSlotStartMs = newWin?.startEpochMs ?: nowMs
                exoPlayer.seekTo(0L)
                exoPlayer.playWhenReady = true
                exoPlayer.play()
                syncZingKidsScheduleNow()
                return
            }
        }
        syncZingKidsScheduleNow()
    }

    fun openZingKids() {
        seekDebounceJob?.cancel()
        pendingSeekTargetMs = null
        speedBeforeBoost = null
        shouldResumeOnForeground = false
        isScrubbing = false
        zingTvLoadedVideoId = null
        zingTvWasInBreak = false
        zingTvBreakPromoKey = null
        zingTvBreakPromoFinishedKey = null
        zingKidsStreamResolveJob?.cancel()
        zingKidsLoadedVideoId = null
        zingKidsLoadedSlotStartMs = Long.MIN_VALUE
        zingKidsWasInBreak = false
        zingKidsResolvingVideoId = null
        zingKidsBufferingStallMs = 0L

        registerZingKidsNetworkCallback()

        val nowMs = zingTvTimeProvider()
        val customPlaylist = _uiState.value.preferences.zingKidsPlaylistSchedule
        val curBounds = ZingKidsScheduler.blockBoundsAt(nowMs, zingTvTimeZone)
        val curBlock = zingKidsBlocksByIndex[curBounds.blockIndex]
        if (customPlaylist == null && (curBlock == null || curBlock.episodes.isEmpty())) {
            zingKidsFailedBlocks.remove(curBounds.blockIndex)
        }
        val onlineNow = zingKidsInternetCheck()

        _uiState.update {
            it.copy(
                isZingKidsActive = true,
                isZingTvActive = false,
                isShortsActive = false,
                showPlayerControls = false,
                isPreviewFallbackMode = false,
                playbackErrorMessage = null,
                liveCueText = null,
                zingKidsIsOffline = !onlineNow,
                zingKidsErrorMessage = if (!onlineNow) {
                    "Internet connection required for Zing Kids live playback"
                } else {
                    null
                },
                zingKidsIsLoading = if (!onlineNow) {
                    false
                } else if (customPlaylist != null && customPlaylist.episodes.isNotEmpty()) {
                    false
                } else {
                    curBlock == null || curBlock.episodes.isEmpty()
                },
                zingKidsSeriesName = customPlaylist?.playlistTitle ?: curBlock?.seriesName ?: it.zingKidsSeriesName,
                zingKidsPlaylistUrl = customPlaylist?.playlistUrl,
                zingKidsPlaylistTitle = customPlaylist?.playlistTitle,
                zingKidsPlaylistVideoCount = customPlaylist?.episodes?.size ?: 0,
                zingKidsSavedVideos = customPlaylist?.episodes.orEmpty()
            )
        }
        if (onlineNow && customPlaylist == null) {
            ensureZingKidsBlocksLoaded(
                nowMs = nowMs,
                forceReloadCurrent = (curBlock == null || curBlock.episodes.isEmpty()) && zingKidsBlockLoadJob?.isActive != true
            )
        }
        syncZingKidsScheduleNow(forcePrepare = true)
    }

    fun closeZingKids() {
        seekDebounceJob?.cancel()
        pendingSeekTargetMs = null
        speedBeforeBoost = null
        shouldResumeOnForeground = false
        isScrubbing = false
        unregisterZingKidsNetworkCallback()
        zingKidsStreamResolveJob?.cancel()
        zingKidsLoadedVideoId = null
        zingKidsLoadedSlotStartMs = Long.MIN_VALUE
        zingKidsWasInBreak = false
        zingKidsResolvingVideoId = null
        zingKidsBufferingStallMs = 0L

        exoPlayer.playWhenReady = false
        exoPlayer.stop()
        exoPlayer.clearMediaItems()
        exoPlayer.repeatMode = _uiState.value.repeatMode
        exoPlayer.setPlaybackSpeed(_uiState.value.playbackSpeed)

        _uiState.update {
            it.copy(
                isZingKidsActive = false,
                showZingKidsPlaylistDialog = false,
                zingKidsEditingItemId = null,
                zingKidsIsOffline = false,
                currentVideo = null,
                isPlaying = false,
                isPlayWhenReady = false,
                isBuffering = false,
                isPreviewFallbackMode = false,
                playbackErrorMessage = null,
                liveCueText = null
            )
        }
        _playbackProgress.value = PlaybackProgress()
    }

    fun retryZingKids() {
        val nowMs = zingTvTimeProvider()
        val onlineNow = zingKidsInternetCheck()
        if (!onlineNow) {
            _uiState.update {
                it.copy(
                    zingKidsIsOffline = true,
                    zingKidsIsLoading = false,
                    zingKidsErrorMessage = "Internet connection required for Zing Kids live playback"
                )
            }
            showToast("Connect to internet to play Zing Kids")
            return
        }
        _uiState.update {
            it.copy(
                zingKidsIsOffline = false,
                zingKidsErrorMessage = null,
                playbackErrorMessage = null
            )
        }
        zingKidsLiveWindowRecoveryCount = 0
        val customPlaylist = _uiState.value.preferences.zingKidsPlaylistSchedule
        if (customPlaylist != null && customPlaylist.episodes.isNotEmpty()) {
            zingKidsLoadedVideoId = null
            zingKidsLoadedSlotStartMs = Long.MIN_VALUE
            zingKidsResolvingVideoId = null
            zingKidsRetriedVideoIds.clear()
            syncZingKidsScheduleNow(forcePrepare = true)
            return
        }
        val curBounds = ZingKidsScheduler.blockBoundsAt(nowMs, zingTvTimeZone)
        zingKidsFailedBlocks.remove(curBounds.blockIndex)
        zingKidsFailedBlocks.remove(curBounds.blockIndex - 1L)
        zingKidsFailedBlocks.remove(curBounds.blockIndex + 1L)
        zingKidsLoadedVideoId = null
        zingKidsLoadedSlotStartMs = Long.MIN_VALUE
        zingKidsResolvingVideoId = null
        _uiState.update {
            it.copy(
                zingKidsErrorMessage = null,
                playbackErrorMessage = null,
                zingKidsIsLoading = true
            )
        }
        ensureZingKidsBlocksLoaded(nowMs, forceReloadCurrent = true)
    }

    private fun refreshZingKidsUiSummaryAt(nowMs: Long) {
        val customPlaylist = _uiState.value.preferences.zingKidsPlaylistSchedule
            ?.takeIf { it.episodes.isNotEmpty() }
        val bounds = ZingKidsScheduler.blockBoundsAt(nowMs, zingTvTimeZone)
        val curBlock = zingKidsBlocksByIndex[bounds.blockIndex]
        val snapshot = ZingKidsScheduler.resolveAt(nowMs, zingKidsBlocksByIndex, zingTvTimeZone, customPlaylist)
        val activeWin = ZingKidsScheduler.resolveActiveWindowAt(nowMs, zingKidsBlocksByIndex, zingTvTimeZone, customPlaylist)
        val guide = ZingKidsScheduler.buildNineItemScheduleBar(nowMs, zingKidsBlocksByIndex, zingTvTimeZone, customPlaylist)
        val seriesName = customPlaylist?.playlistTitle ?: curBlock?.seriesName
        val aiNotice = if (customPlaylist != null) {
            buildKidsCustomNotice(customPlaylist)
        } else {
            curBlock?.curatorNotice?.takeIf { curBlock.isAiPlaceholder && it.isNotBlank() }
        }
        val errorMsg = if (customPlaylist == null && curBlock == null) zingKidsFailedBlocks[bounds.blockIndex] else null
        val loadingNow = customPlaylist == null &&
            curBlock == null &&
            errorMsg == null &&
            (bounds.blockIndex in zingKidsInFlightBlockIndices || zingKidsBlockLoadJob?.isActive == true)

        _uiState.update { state ->
            state.copy(
                zingKidsSeriesName = seriesName ?: state.zingKidsSeriesName,
                zingKidsSnapshot = snapshot,
                zingKidsActiveWindow = activeWin,
                zingKidsGuideEntries = guide,
                zingKidsIsLoading = loadingNow,
                zingKidsErrorMessage = errorMsg,
                zingKidsAiNotice = aiNotice ?: state.zingKidsAiNotice,
                zingKidsPlaylistUrl = customPlaylist?.playlistUrl,
                zingKidsPlaylistTitle = customPlaylist?.playlistTitle,
                zingKidsPlaylistVideoCount = customPlaylist?.episodes?.size ?: 0,
                zingKidsSavedVideos = customPlaylist?.episodes.orEmpty()
            )
        }
    }

    private fun ensureZingKidsBlocksLoaded(
        nowMs: Long,
        forceReloadCurrent: Boolean = false
    ) {
        if (_uiState.value.preferences.zingKidsPlaylistSchedule?.episodes?.isNotEmpty() == true) {
            return
        }
        if (!zingKidsInternetCheck()) {
            return
        }
        val prevBounds = ZingKidsScheduler.adjacentBlockBounds(nowMs, -1, zingTvTimeZone)
        val curBounds = ZingKidsScheduler.blockBoundsAt(nowMs, zingTvTimeZone)
        val nextBounds = ZingKidsScheduler.adjacentBlockBounds(nowMs, 1, zingTvTimeZone)
        val targetBounds = listOf(prevBounds, curBounds, nextBounds)

        // Order load targets with current block prioritized after prev block finishes so
        // sequential cartoon anti-repeat always sees prev -> cur -> next cleanly.
        val missingBounds = targetBounds.filter { b ->
            val alreadyLoaded = zingKidsBlocksByIndex[b.blockIndex]?.episodes?.isNotEmpty() == true
            val alreadyFailed = !forceReloadCurrent && zingKidsFailedBlocks.containsKey(b.blockIndex)
            val alreadyRunning = b.blockIndex in zingKidsInFlightBlockIndices
            !alreadyLoaded && !alreadyFailed && !alreadyRunning
        }
        if (missingBounds.isEmpty()) return
        if (zingKidsBlockLoadJob?.isActive == true && !forceReloadCurrent) return

        zingKidsBlockLoadJob?.cancel()
        zingKidsBlockLoadJob = viewModelScope.launch {
            val activeBounds = listOf(curBounds, prevBounds, nextBounds)
            val keepMinIdx = curBounds.blockIndex - 2L
            val keepMaxIdx = curBounds.blockIndex + 2L
            val toPrune = zingKidsBlocksByIndex.keys.filter { it < keepMinIdx || it > keepMaxIdx }
            toPrune.forEach { zingKidsBlocksByIndex.remove(it) }

            val newlyMissing = targetBounds.filter { b ->
                val alreadyLoaded = zingKidsBlocksByIndex[b.blockIndex]?.episodes?.isNotEmpty() == true
                val alreadyFailed = !forceReloadCurrent && zingKidsFailedBlocks.containsKey(b.blockIndex)
                !alreadyLoaded && !alreadyFailed
            }
            if (newlyMissing.isEmpty()) return@launch

            if (zingKidsBlocksByIndex[curBounds.blockIndex] == null) {
                _uiState.update { it.copy(zingKidsIsLoading = true, zingKidsErrorMessage = null) }
            }

            // Ensure current block starts immediately after checking prev block series if prev is loaded,
            // otherwise load in order: cur -> next, and prev alongside so live channel opens quickly.
            val orderedTargets = buildList {
                if (curBounds in newlyMissing) add(curBounds)
                if (nextBounds in newlyMissing) add(nextBounds)
                if (prevBounds in newlyMissing) add(prevBounds)
            }

            for (b in orderedTargets) {
                if (!isActive) break
                zingKidsInFlightBlockIndices.add(b.blockIndex)
                try {
                    val recentSeries = buildList {
                        zingKidsBlocksByIndex[b.blockIndex - 1L]?.seriesName?.let { add(it) }
                        zingKidsBlocksByIndex[b.blockIndex - 2L]?.seriesName?.let { add(it) }
                        zingKidsBlocksByIndex[b.blockIndex + 1L]?.seriesName?.let { add(it) }
                    }
                    val plan = zingKidsAiRepository.planThreeHourBlock(
                        blockIndex = b.blockIndex,
                        recentlyAiredSeries = recentSeries
                    )
                    when (val result = zingKidsEpisodeFetcher.fetchBlockEpisodes(plan)) {
                        is ZingKidsEpisodeFetchResult.Success -> {
                            zingKidsFailedBlocks.remove(b.blockIndex)
                            zingKidsBlocksByIndex[b.blockIndex] = ZingKidsBlockSchedule(
                                blockIndex = b.blockIndex,
                                blockStartEpochMs = b.startEpochMs,
                                blockEndEpochMs = b.endEpochMs,
                                seriesName = result.plan.seriesName,
                                episodes = result.episodes,
                                isAiPlaceholder = result.plan.isAiPlaceholder,
                                curatorNotice = result.plan.curatorNotice
                            )
                        }
                        is ZingKidsEpisodeFetchResult.Error -> {
                            zingKidsFailedBlocks[b.blockIndex] = result.message
                            _uiState.update { state ->
                                state.copy(
                                    zingKidsSeriesName = state.zingKidsSeriesName ?: result.plan.seriesName,
                                    zingKidsAiNotice = result.plan.curatorNotice.takeIf { result.plan.isAiPlaceholder && it.isNotBlank() }
                                        ?: state.zingKidsAiNotice
                                )
                            }
                        }
                    }
                } finally {
                    zingKidsInFlightBlockIndices.remove(b.blockIndex)
                }

                val nowAfterFetch = zingTvTimeProvider()
                refreshZingKidsUiSummaryAt(nowAfterFetch)
                if (_uiState.value.isZingKidsActive && activeBounds.any { it.blockIndex == b.blockIndex }) {
                    syncZingKidsScheduleNow()
                }
            }
        }
    }

    @VisibleForTesting
    fun syncZingKidsScheduleNow(forcePrepare: Boolean = false) {
        val state = _uiState.value
        val nowMs = zingTvTimeProvider()
        val customPlaylist = state.preferences.zingKidsPlaylistSchedule
            ?.takeIf { it.episodes.isNotEmpty() }
        val onlineNow = zingKidsInternetCheck()
        if (customPlaylist == null && onlineNow) {
            ensureZingKidsBlocksLoaded(nowMs)
        }

        val bounds = ZingKidsScheduler.blockBoundsAt(nowMs, zingTvTimeZone)
        val curBlock = zingKidsBlocksByIndex[bounds.blockIndex]
        val snapshot = ZingKidsScheduler.resolveAt(nowMs, zingKidsBlocksByIndex, zingTvTimeZone, customPlaylist)
        val activeWin = ZingKidsScheduler.resolveActiveWindowAt(nowMs, zingKidsBlocksByIndex, zingTvTimeZone, customPlaylist)
        val guideEntries = ZingKidsScheduler.buildNineItemScheduleBar(nowMs, zingKidsBlocksByIndex, zingTvTimeZone, customPlaylist)
        val seriesName = customPlaylist?.playlistTitle ?: curBlock?.seriesName ?: state.zingKidsSeriesName
        val aiNotice = if (customPlaylist != null) {
            buildKidsCustomNotice(customPlaylist)
        } else {
            curBlock?.curatorNotice?.takeIf { curBlock.isAiPlaceholder && it.isNotBlank() }
                ?: state.zingKidsAiNotice
        }
        val errorMsg = when {
            !onlineNow && state.isZingKidsActive -> "Internet connection required for Zing Kids live playback"
            customPlaylist == null && curBlock == null -> zingKidsFailedBlocks[bounds.blockIndex]
            else -> null
        }
        val isLoading = onlineNow && customPlaylist == null && curBlock == null && errorMsg == null

        if (!state.isZingKidsActive) {
            if (snapshot != state.zingKidsSnapshot ||
                activeWin != state.zingKidsActiveWindow ||
                guideEntries != state.zingKidsGuideEntries ||
                seriesName != state.zingKidsSeriesName ||
                isLoading != state.zingKidsIsLoading ||
                errorMsg != state.zingKidsErrorMessage
            ) {
                _uiState.update {
                    it.copy(
                        zingKidsSeriesName = seriesName,
                        zingKidsSnapshot = snapshot,
                        zingKidsActiveWindow = activeWin,
                        zingKidsGuideEntries = guideEntries,
                        zingKidsIsLoading = isLoading,
                        zingKidsErrorMessage = errorMsg,
                        zingKidsAiNotice = aiNotice,
                        zingKidsSavedVideos = customPlaylist?.episodes.orEmpty()
                    )
                }
            }
            return
        }

        if (!onlineNow) {
            zingKidsStreamResolveJob?.cancel()
            zingKidsResolvingVideoId = null
            zingKidsLoadedVideoId = null
            zingKidsLoadedSlotStartMs = Long.MIN_VALUE
            zingKidsWasInBreak = false
            zingKidsBufferingStallMs = 0L
            if (!state.isPreviewFallbackMode && exoPlayer.playbackState != Player.STATE_IDLE) {
                exoPlayer.playWhenReady = false
                exoPlayer.stop()
                exoPlayer.clearMediaItems()
            }
            _uiState.update {
                it.copy(
                    zingKidsIsOffline = true,
                    zingKidsSeriesName = seriesName,
                    zingKidsSnapshot = snapshot,
                    zingKidsActiveWindow = activeWin,
                    zingKidsGuideEntries = guideEntries,
                    zingKidsIsLoading = false,
                    zingKidsErrorMessage = "Internet connection required for Zing Kids live playback",
                    zingKidsAiNotice = aiNotice,
                    zingKidsSavedVideos = customPlaylist?.episodes.orEmpty(),
                    currentVideo = null,
                    isPlaying = false,
                    isPlayWhenReady = false,
                    isBuffering = false,
                    isPreviewFallbackMode = false
                )
            }
            return
        }

        val recoveredFromOffline = state.zingKidsIsOffline

        when (snapshot) {
            is ZingTvBroadcastSnapshot.NoTvShows -> {
                zingKidsLoadedVideoId = null
                zingKidsLoadedSlotStartMs = Long.MIN_VALUE
                zingKidsWasInBreak = false
                zingKidsBufferingStallMs = 0L
                zingKidsResolvingVideoId = null
                if (exoPlayer.playbackState != Player.STATE_IDLE) {
                    exoPlayer.playWhenReady = false
                    exoPlayer.stop()
                    exoPlayer.clearMediaItems()
                }
                _uiState.update {
                    it.copy(
                        zingKidsIsOffline = false,
                        zingKidsSeriesName = seriesName,
                        zingKidsSnapshot = snapshot,
                        zingKidsActiveWindow = activeWin,
                        zingKidsGuideEntries = guideEntries,
                        zingKidsIsLoading = isLoading,
                        zingKidsErrorMessage = errorMsg,
                        zingKidsAiNotice = aiNotice,
                        zingKidsSavedVideos = customPlaylist?.episodes.orEmpty(),
                        currentVideo = null,
                        isPlaying = false,
                        isPlayWhenReady = false,
                        isBuffering = false
                    )
                }
            }

            is ZingTvBroadcastSnapshot.CommercialBreak -> {
                val program = snapshot.program
                val pausedMs = snapshot.pausedContentPositionMs
                zingKidsBufferingStallMs = 0L
                if (zingKidsLoadedVideoId == program.id) {
                    if (!zingKidsWasInBreak) {
                        exoPlayer.playWhenReady = false
                        exoPlayer.pause()
                    }
                } else {
                    zingKidsLoadedVideoId = null
                    zingKidsLoadedSlotStartMs = Long.MIN_VALUE
                    exoPlayer.playWhenReady = false
                    exoPlayer.pause()
                }
                zingKidsWasInBreak = true
                _uiState.update {
                    it.copy(
                        zingKidsIsOffline = false,
                        zingKidsSeriesName = seriesName,
                        zingKidsSnapshot = snapshot,
                        zingKidsActiveWindow = activeWin,
                        zingKidsGuideEntries = guideEntries,
                        zingKidsIsLoading = false,
                        zingKidsErrorMessage = null,
                        zingKidsAiNotice = aiNotice,
                        zingKidsSavedVideos = customPlaylist?.episodes.orEmpty(),
                        currentVideo = program,
                        isPlaying = false,
                        isPlayWhenReady = false,
                        isBuffering = false
                    )
                }
                _playbackProgress.value = PlaybackProgress(
                    currentPositionSec = (pausedMs / 1000L).coerceAtLeast(0L),
                    durationSec = (snapshot.contentDurationMs / 1000L).coerceAtLeast(1L)
                )
            }

            is ZingTvBroadcastSnapshot.Playing -> {
                val program = snapshot.program
                val targetPosMs = snapshot.contentPositionMs
                val activeSlotStartMs = activeWin?.startEpochMs ?: Long.MIN_VALUE
                val isCycleWrapSameId = zingKidsLoadedVideoId == program.id &&
                    activeSlotStartMs != Long.MIN_VALUE &&
                    zingKidsLoadedSlotStartMs != Long.MIN_VALUE &&
                    zingKidsLoadedSlotStartMs != activeSlotStartMs
                val isNewProgram = zingKidsLoadedVideoId != program.id || isCycleWrapSameId
                val hasStreamError = !_uiState.value.playbackErrorMessage.isNullOrBlank()
                val isLiveHlsStream = (!program.hasKnownDuration && VideoDownloadManager.isM3u8StreamUrl(program.mediaUrl)) ||
                    exoPlayer.isCurrentMediaItemLive
                val needsLoad = isNewProgram || forcePrepare || recoveredFromOffline ||
                    (!hasStreamError &&
                        !_uiState.value.isPreviewFallbackMode &&
                        zingKidsResolvingVideoId != program.id &&
                        exoPlayer.playbackState == Player.STATE_IDLE)

                if (needsLoad) {
                    val canSeekRestartInPlace = isCycleWrapSameId &&
                        !forcePrepare &&
                        !recoveredFromOffline &&
                        !isLiveHlsStream &&
                        !_uiState.value.isPreviewFallbackMode &&
                        (exoPlayer.playbackState == Player.STATE_READY || exoPlayer.playbackState == Player.STATE_ENDED)

                    zingKidsLoadedVideoId = program.id
                    zingKidsLoadedSlotStartMs = activeSlotStartMs
                    zingKidsWasInBreak = false
                    zingKidsBufferingStallMs = 0L
                    zingKidsLiveWindowRecoveryCount = 0
                    _uiState.update {
                        it.copy(
                            zingKidsIsOffline = false,
                            zingKidsSeriesName = seriesName,
                            zingKidsSnapshot = snapshot,
                            zingKidsActiveWindow = activeWin,
                            zingKidsGuideEntries = guideEntries,
                            zingKidsIsLoading = false,
                            zingKidsErrorMessage = null,
                            zingKidsAiNotice = aiNotice,
                            zingKidsSavedVideos = customPlaylist?.episodes.orEmpty(),
                            currentVideo = program,
                            detectedPortrait = program.aspectHintPortrait,
                            detectedAspectRatio = if (program.aspectHintPortrait) 9f / 16f else 16f / 9f,
                            isPreviewFallbackMode = false,
                            playbackErrorMessage = null,
                            isPlayWhenReady = true,
                            isBuffering = !canSeekRestartInPlace
                        )
                    }
                    if (canSeekRestartInPlace) {
                        exoPlayer.seekTo(targetPosMs)
                        exoPlayer.playWhenReady = true
                        exoPlayer.play()
                    } else if (VideoDownloadManager.isYouTubeUrl(program.mediaUrl)) {
                        resolveAndPlayZingKidsEpisode(
                            program = program,
                            targetPosMs = targetPosMs,
                            forceFresh = false
                        )
                    } else {
                        prepareZingTvMedia(
                            url = program.mediaUrl,
                            positionMs = if (isLiveHlsStream) 0L else targetPosMs,
                            playWhenReady = true,
                            isLiveStream = isLiveHlsStream
                        )
                    }
                } else if (zingKidsWasInBreak) {
                    zingKidsWasInBreak = false
                    zingKidsBufferingStallMs = 0L
                    if (!hasStreamError && !_uiState.value.isPreviewFallbackMode && zingKidsResolvingVideoId != program.id) {
                        if (!isLiveHlsStream && exoPlayer.isCurrentMediaItemSeekable) {
                            exoPlayer.seekTo(targetPosMs)
                        }
                        exoPlayer.playWhenReady = true
                        exoPlayer.play()
                    }
                    _uiState.update {
                        it.copy(
                            zingKidsIsOffline = false,
                            zingKidsSeriesName = seriesName,
                            zingKidsSnapshot = snapshot,
                            zingKidsActiveWindow = activeWin,
                            zingKidsGuideEntries = guideEntries,
                            zingKidsIsLoading = false,
                            zingKidsErrorMessage = null,
                            zingKidsAiNotice = aiNotice,
                            zingKidsSavedVideos = customPlaylist?.episodes.orEmpty(),
                            currentVideo = program,
                            isPlaying = if (it.isPreviewFallbackMode) true else it.isPlaying,
                            isPlayWhenReady = !hasStreamError
                        )
                    }
                } else {
                    if (!hasStreamError && !_uiState.value.isPreviewFallbackMode && zingKidsResolvingVideoId != program.id) {
                        if (exoPlayer.playbackState == Player.STATE_READY) {
                            zingKidsBufferingStallMs = 0L
                            if (!isLiveHlsStream && exoPlayer.isCurrentMediaItemSeekable) {
                                val driftMs = abs(exoPlayer.currentPosition - targetPosMs)
                                if (driftMs > 4_000L) {
                                    exoPlayer.seekTo(targetPosMs)
                                }
                            }
                            if (!exoPlayer.playWhenReady) {
                                exoPlayer.playWhenReady = true
                                exoPlayer.play()
                            }
                        } else if (exoPlayer.playbackState == Player.STATE_ENDED) {
                            if (!isLiveHlsStream && exoPlayer.isCurrentMediaItemSeekable) {
                                exoPlayer.seekTo(targetPosMs)
                                exoPlayer.playWhenReady = true
                                exoPlayer.play()
                            } else {
                                prepareZingTvMedia(
                                    url = program.mediaUrl,
                                    positionMs = 0L,
                                    playWhenReady = true,
                                    isLiveStream = isLiveHlsStream
                                )
                            }
                        } else if (exoPlayer.playbackState == Player.STATE_BUFFERING) {
                            zingKidsBufferingStallMs += 250L
                            if (zingKidsBufferingStallMs >= 8_000L) {
                                zingKidsBufferingStallMs = 0L
                                if (VideoDownloadManager.isYouTubeUrl(program.mediaUrl)) {
                                    resolveAndPlayZingKidsEpisode(
                                        program = program,
                                        targetPosMs = targetPosMs,
                                        forceFresh = true
                                    )
                                } else {
                                    prepareZingTvMedia(
                                        url = program.mediaUrl,
                                        positionMs = if (isLiveHlsStream) 0L else targetPosMs,
                                        playWhenReady = true,
                                        isLiveStream = isLiveHlsStream
                                    )
                                }
                            }
                        }
                    }
                    _uiState.update {
                        it.copy(
                            zingKidsIsOffline = false,
                            zingKidsSeriesName = seriesName,
                            zingKidsSnapshot = snapshot,
                            zingKidsActiveWindow = activeWin,
                            zingKidsGuideEntries = guideEntries,
                            zingKidsIsLoading = false,
                            zingKidsErrorMessage = null,
                            zingKidsAiNotice = aiNotice,
                            zingKidsSavedVideos = customPlaylist?.episodes.orEmpty(),
                            currentVideo = program,
                            isPlaying = if (it.isPreviewFallbackMode) true else it.isPlaying,
                            isPlayWhenReady = if (hasStreamError) false else true
                        )
                    }
                }
                _playbackProgress.value = PlaybackProgress(
                    currentPositionSec = (targetPosMs / 1000L).coerceAtLeast(0L),
                    durationSec = (snapshot.contentDurationMs / 1000L).coerceAtLeast(1L)
                )
            }
        }
    }

    private fun resolveAndPlayZingKidsEpisode(
        program: VideoItem,
        targetPosMs: Long,
        forceFresh: Boolean
    ) {
        if (!zingKidsInternetCheck()) {
            zingKidsResolvingVideoId = null
            return
        }
        val nowWallMs = System.currentTimeMillis()
        val cached = if (!forceFresh) {
            zingKidsResolvedStreamsById[program.id]?.takeIf {
                nowWallMs - it.resolvedAtMs < 30L * 60L * 1000L
            }
        } else {
            null
        }
        if (cached != null) {
            zingKidsResolvingVideoId = null
            prepareZingTvMedia(
                url = cached.stream.primaryUrl,
                positionMs = targetPosMs,
                playWhenReady = true,
                adaptiveAudioUrl = cached.stream.adaptiveAudioUrl,
                headers = cached.stream.headers
            )
            return
        }

        zingKidsStreamResolveJob?.cancel()
        zingKidsResolvingVideoId = program.id
        exoPlayer.stop()
        exoPlayer.clearMediaItems()
        zingKidsStreamResolveJob = viewModelScope.launch {
            var resolved = zingKidsEpisodeFetcher.resolveStream(program, forceFresh = forceFresh)
                ?: if (!forceFresh) zingKidsEpisodeFetcher.resolveStream(program, forceFresh = true) else null

            val customPlaylist = _uiState.value.preferences.zingKidsPlaylistSchedule
            if (resolved == null && customPlaylist == null) {
                val curBounds = ZingKidsScheduler.blockBoundsAt(zingTvTimeProvider(), zingTvTimeZone)
                val pool = zingKidsBlocksByIndex[curBounds.blockIndex]?.episodes
                val altEpisodes = pool
                    ?.filter { it.id != program.id && VideoDownloadManager.isYouTubeUrl(it.mediaUrl) }
                    ?.take(4)
                    .orEmpty()
                for (altEp in altEpisodes) {
                    if (!isActive) break
                    val altStream = zingKidsEpisodeFetcher.resolveStream(altEp, forceFresh = false)
                    if (altStream != null) {
                        resolved = altStream
                        break
                    }
                }
            }

            val liveState = _uiState.value
            if (!liveState.isZingKidsActive || liveState.zingKidsIsOffline || liveState.currentVideo?.id != program.id) {
                if (zingKidsResolvingVideoId == program.id) {
                    zingKidsResolvingVideoId = null
                }
                return@launch
            }
            zingKidsResolvingVideoId = null
            if (resolved != null) {
                zingKidsResolvedStreamsById[program.id] = CachedResolvedKidsStream(
                    stream = resolved,
                    resolvedAtMs = System.currentTimeMillis(),
                    attemptCount = if (forceFresh) 2 else 1
                )
                val latestPosMs = (_uiState.value.zingKidsSnapshot as? ZingTvBroadcastSnapshot.Playing)
                    ?.takeIf { it.program.id == program.id }
                    ?.contentPositionMs
                    ?: targetPosMs
                if (_uiState.value.zingKidsSnapshot is ZingTvBroadcastSnapshot.CommercialBreak) {
                    // Break started while stream was resolving; keep ready for resume
                    prepareZingTvMedia(
                        url = resolved.primaryUrl,
                        positionMs = latestPosMs,
                        playWhenReady = false,
                        adaptiveAudioUrl = resolved.adaptiveAudioUrl,
                        headers = resolved.headers
                    )
                } else {
                    prepareZingTvMedia(
                        url = resolved.primaryUrl,
                        positionMs = latestPosMs,
                        playWhenReady = true,
                        adaptiveAudioUrl = resolved.adaptiveAudioUrl,
                        headers = resolved.headers
                    )
                }
            } else {
                exoPlayer.playWhenReady = false
                exoPlayer.stop()
                exoPlayer.clearMediaItems()
                _uiState.update {
                    it.copy(
                        isBuffering = false,
                        isPreviewFallbackMode = false,
                        isPlaying = false,
                        isPlayWhenReady = false,
                        playbackErrorMessage = "No Signal — Stream unavailable"
                    )
                }
            }
        }
    }

    @VisibleForTesting
    fun setZingTvClockForTest(
        timeProvider: () -> Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ) {
        zingTvTimeProvider = timeProvider
        zingTvTimeZone = timeZone
        val state = _uiState.value
        val library = ZingTvScheduler.extractChannelLibrary(state.videos)
        val customSlots = state.preferences.zingTvScheduledSlots
        val nowMs = zingTvTimeProvider()
        val activePromo = resolveActiveBreakPromoAndPrune(state.preferences, nowMs)
        val snap = ZingTvScheduler.resolveAt(nowMs, library, zingTvTimeZone, customSlots, activePromo)
        val win = ZingTvScheduler.resolveActiveWindowAt(nowMs, library, customSlots, zingTvTimeZone)
        val guide = ZingTvScheduler.buildNineItemScheduleBar(nowMs, library, customSlots, zingTvTimeZone)
        val promo = ZingTvScheduler.resolveActivePromoOverlay(nowMs, customSlots)
        _uiState.update {
            it.copy(
                zingTvLibrary = library,
                zingTvSnapshot = snap,
                zingTvActiveWindow = win,
                zingTvGuideEntries = guide,
                zingTvPromoOverlay = promo
            )
        }
        prebufferUpcomingCustomSlotIfDue(nowMs, customSlots)
        if (state.isZingTvActive) {
            syncZingTvScheduleNow()
        }
        if (zingKidsBlocksByIndex.isNotEmpty() || state.preferences.zingKidsPlaylistSchedule != null) {
            refreshZingKidsUiSummaryAt(nowMs)
            if (state.isZingKidsActive) {
                syncZingKidsScheduleNow()
            }
        }
    }

    private fun prebufferUpcomingCustomSlotIfDue(
        nowMs: Long,
        customSlots: List<ZingTvScheduledSlot>
    ) {
        val nextDue = customSlots
            .filter { it.alignedStartEpochMs > nowMs && (it.alignedStartEpochMs - nowMs) <= 25_000L }
            .minByOrNull { it.alignedStartEpochMs }
            ?: return
        if (zingTvLastPrebufferedKey == nextDue.id) return
        zingTvLastPrebufferedKey = nextDue.id
        _uiState.update { it.copy(zingTvPrebufferedSlotId = nextDue.id) }

        zingTvPrebufferJob?.cancel()
        zingTvPrebufferJob = viewModelScope.launch(Dispatchers.IO) {
            val targetUri = runCatching { Uri.parse(nextDue.video.mediaUrl) }.getOrNull() ?: return@launch
            runCatching {
                if (targetUri.scheme == "file") {
                    val file = targetUri.path?.let { File(it) }
                    if (file != null && file.exists() && file.canRead()) {
                        file.inputStream().use { stream ->
                            val buf = ByteArray(64 * 1024)
                            var total = 0
                            while (total < 1024 * 1024) {
                                val read = stream.read(buf)
                                if (read <= 0) break
                                total += read
                            }
                        }
                    }
                } else {
                    appContext.contentResolver.openInputStream(targetUri)?.use { stream ->
                        val buf = ByteArray(64 * 1024)
                        var total = 0
                        while (total < 1024 * 1024) {
                            val read = stream.read(buf)
                            if (read <= 0) break
                            total += read
                        }
                    }
                }
            }
        }
    }

    @VisibleForTesting
    fun syncZingTvScheduleNow(forcePrepare: Boolean = false) {
        val state = _uiState.value
        val library = if (state.zingTvLibrary.tvShows.isNotEmpty() || state.zingTvLibrary.movies.isNotEmpty()) {
            state.zingTvLibrary
        } else {
            ZingTvScheduler.extractChannelLibrary(state.videos)
        }
        val customSlots = state.preferences.zingTvScheduledSlots
        val nowMs = zingTvTimeProvider()
        val activePromo = resolveActiveBreakPromoAndPrune(state.preferences, nowMs)
        val snapshot = ZingTvScheduler.resolveAt(nowMs, library, zingTvTimeZone, customSlots, activePromo)
        val activeWin = ZingTvScheduler.resolveActiveWindowAt(nowMs, library, customSlots, zingTvTimeZone)
        val guideEntries = ZingTvScheduler.buildNineItemScheduleBar(nowMs, library, customSlots, zingTvTimeZone)
        val promoOverlay = ZingTvScheduler.resolveActivePromoOverlay(nowMs, customSlots)
        prebufferUpcomingCustomSlotIfDue(nowMs, customSlots)

        if (!state.isZingTvActive) {
            if (snapshot != state.zingTvSnapshot ||
                library != state.zingTvLibrary ||
                activeWin != state.zingTvActiveWindow ||
                guideEntries != state.zingTvGuideEntries ||
                promoOverlay != state.zingTvPromoOverlay
            ) {
                _uiState.update {
                    it.copy(
                        zingTvLibrary = library,
                        zingTvSnapshot = snapshot,
                        zingTvActiveWindow = activeWin,
                        zingTvGuideEntries = guideEntries,
                        zingTvPromoOverlay = promoOverlay
                    )
                }
            }
            return
        }

        when (snapshot) {
            is ZingTvBroadcastSnapshot.NoTvShows -> {
                zingTvLoadedVideoId = null
                zingTvWasInBreak = false
                zingTvBreakPromoKey = null
                zingTvBreakPromoFinishedKey = null
                zingTvBufferingStallMs = 0L
                if (exoPlayer.playbackState != Player.STATE_IDLE) {
                    exoPlayer.playWhenReady = false
                    exoPlayer.stop()
                    exoPlayer.clearMediaItems()
                }
                _uiState.update {
                    it.copy(
                        zingTvLibrary = library,
                        zingTvSnapshot = snapshot,
                        zingTvActiveWindow = activeWin,
                        zingTvGuideEntries = guideEntries,
                        zingTvPromoOverlay = promoOverlay,
                        currentVideo = null,
                        isPlaying = false,
                        isPlayWhenReady = false,
                        isBuffering = false
                    )
                }
            }

            is ZingTvBroadcastSnapshot.CommercialBreak -> {
                val program = snapshot.program
                val pausedMs = snapshot.pausedContentPositionMs
                val promoVideo = snapshot.activeBreakPromo
                val promoKey = if (snapshot.isBreakPromoPlaying && promoVideo != null) {
                    "${promoVideo.id}_b${snapshot.breakNumber}_${program.id}_${pausedMs}"
                } else {
                    null
                }
                zingTvWasInBreak = true

                if (snapshot.isBreakPromoPlaying && promoVideo != null && promoKey != null) {
                    zingTvLoadedVideoId = null
                    zingTvBufferingStallMs = 0L
                    val needsPromoLoad = zingTvBreakPromoKey != promoKey ||
                        (zingTvBreakPromoFinishedKey != promoKey &&
                            !_uiState.value.isPreviewFallbackMode &&
                            exoPlayer.playbackState == Player.STATE_IDLE)

                    if (needsPromoLoad && zingTvBreakPromoFinishedKey != promoKey) {
                        zingTvBreakPromoKey = promoKey
                        _uiState.update {
                            it.copy(
                                zingTvLibrary = library,
                                zingTvSnapshot = snapshot,
                                zingTvActiveWindow = activeWin,
                                zingTvGuideEntries = guideEntries,
                                zingTvPromoOverlay = promoOverlay,
                                currentVideo = promoVideo,
                                detectedPortrait = promoVideo.aspectHintPortrait,
                                detectedAspectRatio = if (promoVideo.aspectHintPortrait) 9f / 16f else 16f / 9f,
                                isPreviewFallbackMode = false,
                                playbackErrorMessage = null,
                                isPlayWhenReady = true,
                                isBuffering = true
                            )
                        }
                        prepareZingTvMedia(
                            url = promoVideo.mediaUrl,
                            positionMs = snapshot.breakPromoPositionMs,
                            playWhenReady = true
                        )
                    } else {
                        if (zingTvBreakPromoFinishedKey != promoKey &&
                            !_uiState.value.isPreviewFallbackMode &&
                            exoPlayer.playbackState == Player.STATE_READY
                        ) {
                            val driftMs = abs(exoPlayer.currentPosition - snapshot.breakPromoPositionMs)
                            if (driftMs > 4_000L) {
                                exoPlayer.seekTo(snapshot.breakPromoPositionMs)
                            }
                            if (!exoPlayer.playWhenReady) {
                                exoPlayer.playWhenReady = true
                                exoPlayer.play()
                            }
                        }
                        _uiState.update {
                            it.copy(
                                zingTvLibrary = library,
                                zingTvSnapshot = snapshot,
                                zingTvActiveWindow = activeWin,
                                zingTvGuideEntries = guideEntries,
                                zingTvPromoOverlay = promoOverlay,
                                currentVideo = promoVideo,
                                isPlaying = if (it.isPreviewFallbackMode) true else it.isPlaying,
                                isPlayWhenReady = true
                            )
                        }
                    }
                    _playbackProgress.value = PlaybackProgress(
                        currentPositionSec = (snapshot.breakPromoPositionMs / 1000L).coerceAtLeast(0L),
                        durationSec = (snapshot.breakPromoPlayableDurationMs / 1000L).coerceAtLeast(1L)
                    )
                } else {
                    zingTvBufferingStallMs = 0L
                    if (zingTvBreakPromoKey != null) {
                        zingTvBreakPromoKey = null
                        exoPlayer.playWhenReady = false
                        exoPlayer.stop()
                        exoPlayer.clearMediaItems()
                    } else if (zingTvLoadedVideoId == program.id) {
                        if (exoPlayer.playWhenReady || exoPlayer.isPlaying) {
                            exoPlayer.playWhenReady = false
                            exoPlayer.pause()
                        }
                    } else {
                        zingTvLoadedVideoId = null
                        exoPlayer.playWhenReady = false
                        exoPlayer.pause()
                    }
                    _uiState.update {
                        it.copy(
                            zingTvLibrary = library,
                            zingTvSnapshot = snapshot,
                            zingTvActiveWindow = activeWin,
                            zingTvGuideEntries = guideEntries,
                            zingTvPromoOverlay = promoOverlay,
                            currentVideo = program,
                            isPreviewFallbackMode = false,
                            playbackErrorMessage = null,
                            isPlaying = false,
                            isPlayWhenReady = false,
                            isBuffering = false
                        )
                    }
                    _playbackProgress.value = PlaybackProgress(
                        currentPositionSec = (pausedMs / 1000L).coerceAtLeast(0L),
                        durationSec = (snapshot.contentDurationMs / 1000L).coerceAtLeast(1L)
                    )
                }
            }

            is ZingTvBroadcastSnapshot.Playing -> {
                val program = snapshot.program
                val targetPosMs = snapshot.contentPositionMs
                zingTvBreakPromoKey = null
                zingTvBreakPromoFinishedKey = null
                val isNewProgram = zingTvLoadedVideoId != program.id
                val needsLoad = isNewProgram || forcePrepare ||
                    (!_uiState.value.isPreviewFallbackMode && exoPlayer.playbackState == Player.STATE_IDLE)

                if (snapshot.isPreBreakBumperActive) {
                    zingTvWasInBreak = true
                    zingTvBufferingStallMs = 0L
                    if (needsLoad) {
                        zingTvLoadedVideoId = program.id
                        _uiState.update {
                            it.copy(
                                zingTvLibrary = library,
                                zingTvSnapshot = snapshot,
                                zingTvActiveWindow = activeWin,
                                zingTvGuideEntries = guideEntries,
                                zingTvPromoOverlay = promoOverlay,
                                currentVideo = program,
                                detectedPortrait = program.aspectHintPortrait,
                                detectedAspectRatio = if (program.aspectHintPortrait) 9f / 16f else 16f / 9f,
                                isPreviewFallbackMode = false,
                                playbackErrorMessage = null,
                                isPlaying = false,
                                isPlayWhenReady = false,
                                isBuffering = false
                            )
                        }
                        prepareZingTvMedia(
                            url = program.mediaUrl,
                            positionMs = targetPosMs,
                            playWhenReady = false
                        )
                    } else {
                        if (exoPlayer.playWhenReady || exoPlayer.isPlaying) {
                            exoPlayer.playWhenReady = false
                            exoPlayer.pause()
                        }
                        _uiState.update {
                            it.copy(
                                zingTvLibrary = library,
                                zingTvSnapshot = snapshot,
                                zingTvActiveWindow = activeWin,
                                zingTvGuideEntries = guideEntries,
                                zingTvPromoOverlay = promoOverlay,
                                currentVideo = program,
                                isPreviewFallbackMode = false,
                                playbackErrorMessage = null,
                                isPlaying = false,
                                isPlayWhenReady = false,
                                isBuffering = false
                            )
                        }
                    }
                } else if (needsLoad) {
                    zingTvLoadedVideoId = program.id
                    zingTvWasInBreak = false
                    zingTvBufferingStallMs = 0L
                    _uiState.update {
                        it.copy(
                            zingTvLibrary = library,
                            zingTvSnapshot = snapshot,
                            zingTvActiveWindow = activeWin,
                            zingTvGuideEntries = guideEntries,
                            zingTvPromoOverlay = promoOverlay,
                            currentVideo = program,
                            detectedPortrait = program.aspectHintPortrait,
                            detectedAspectRatio = if (program.aspectHintPortrait) 9f / 16f else 16f / 9f,
                            isPreviewFallbackMode = false,
                            playbackErrorMessage = null,
                            isPlayWhenReady = true,
                            isBuffering = true
                        )
                    }
                    prepareZingTvMedia(
                        url = program.mediaUrl,
                        positionMs = targetPosMs,
                        playWhenReady = true
                    )
                } else if (zingTvWasInBreak) {
                    zingTvWasInBreak = false
                    zingTvBufferingStallMs = 0L
                    if (!_uiState.value.isPreviewFallbackMode) {
                        exoPlayer.seekTo(targetPosMs)
                        exoPlayer.playWhenReady = true
                        exoPlayer.play()
                    }
                    _uiState.update {
                        it.copy(
                            zingTvLibrary = library,
                            zingTvSnapshot = snapshot,
                            zingTvActiveWindow = activeWin,
                            zingTvGuideEntries = guideEntries,
                            zingTvPromoOverlay = promoOverlay,
                            currentVideo = program,
                            isPlaying = if (it.isPreviewFallbackMode) true else it.isPlaying,
                            isPlayWhenReady = true
                        )
                    }
                } else {
                    if (!_uiState.value.isPreviewFallbackMode && exoPlayer.playbackState == Player.STATE_READY) {
                        zingTvBufferingStallMs = 0L
                        val driftMs = abs(exoPlayer.currentPosition - targetPosMs)
                        if (driftMs > 4_000L) {
                            exoPlayer.seekTo(targetPosMs)
                        }
                        if (!exoPlayer.playWhenReady) {
                            exoPlayer.playWhenReady = true
                            exoPlayer.play()
                        }
                    } else if (!_uiState.value.isPreviewFallbackMode && exoPlayer.playbackState == Player.STATE_BUFFERING) {
                        zingTvBufferingStallMs += 250L
                        if (zingTvBufferingStallMs >= 8_000L) {
                            zingTvBufferingStallMs = 0L
                            prepareZingTvMedia(
                                url = program.mediaUrl,
                                positionMs = targetPosMs,
                                playWhenReady = true
                            )
                        }
                    }
                    _uiState.update {
                        it.copy(
                            zingTvLibrary = library,
                            zingTvSnapshot = snapshot,
                            zingTvActiveWindow = activeWin,
                            zingTvGuideEntries = guideEntries,
                            zingTvPromoOverlay = promoOverlay,
                            currentVideo = program,
                            isPlaying = if (it.isPreviewFallbackMode) true else it.isPlaying,
                            isPlayWhenReady = true
                        )
                    }
                }
                _playbackProgress.value = PlaybackProgress(
                    currentPositionSec = (targetPosMs / 1000L).coerceAtLeast(0L),
                    durationSec = (snapshot.contentDurationMs / 1000L).coerceAtLeast(1L)
                )
            }
        }
    }

    private fun prepareZingTvMedia(
        url: String,
        positionMs: Long,
        playWhenReady: Boolean,
        adaptiveAudioUrl: String? = null,
        headers: Map<String, String> = emptyMap(),
        isLiveStream: Boolean = false
    ) {
        exoPlayer.stop()
        exoPlayer.clearMediaItems()
        val uri = Uri.parse(url)
        val isHttp = uri.scheme.equals("http", ignoreCase = true) || uri.scheme.equals("https", ignoreCase = true)
        val isHls = VideoDownloadManager.isM3u8StreamUrl(url)
        if (isHttp) {
            val userAgent = headers.entries.firstOrNull { it.key.equals("User-Agent", ignoreCase = true) }?.value
                ?: "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
            val extraHeaders = headers.filterKeys { !it.equals("User-Agent", ignoreCase = true) }
            val httpFactory = DefaultHttpDataSource.Factory()
                .setUserAgent(userAgent)
                .setAllowCrossProtocolRedirects(true)
                .setConnectTimeoutMs(15_000)
                .setReadTimeoutMs(20_000)
            if (extraHeaders.isNotEmpty()) {
                httpFactory.setDefaultRequestProperties(extraHeaders)
            }
            val dataSourceFactory = DefaultDataSource.Factory(appContext, httpFactory)
            if (isHls) {
                val hlsItem = MediaItem.Builder()
                    .setUri(uri)
                    .setMimeType(MimeTypes.APPLICATION_M3U8)
                    .build()
                val hlsSource = HlsMediaSource.Factory(dataSourceFactory)
                    .setAllowChunklessPreparation(true)
                    .createMediaSource(hlsItem)
                exoPlayer.setMediaSource(hlsSource)
            } else {
                val mediaSourceFactory = ProgressiveMediaSource.Factory(dataSourceFactory)
                if (!adaptiveAudioUrl.isNullOrBlank()) {
                    val videoSource = mediaSourceFactory.createMediaSource(MediaItem.fromUri(uri))
                    val audioSource = mediaSourceFactory.createMediaSource(MediaItem.fromUri(Uri.parse(adaptiveAudioUrl)))
                    exoPlayer.setMediaSource(MergingMediaSource(videoSource, audioSource))
                } else {
                    exoPlayer.setMediaSource(mediaSourceFactory.createMediaSource(MediaItem.fromUri(uri)))
                }
            }
        } else {
            exoPlayer.setMediaItem(MediaItem.fromUri(uri))
        }
        exoPlayer.prepare()
        if (!isLiveStream && positionMs > 0L) {
            exoPlayer.seekTo(positionMs)
        }
        exoPlayer.setPlaybackSpeed(1.0f)
        val liveVol = (readSystemVolumeFraction() * 100f).roundToInt().coerceIn(0, 200)
        boostAudioProcessor.setVolumePercent(liveVol)
        exoPlayer.volume = if (liveVol == 0) 0f else 1.0f
        exoPlayer.repeatMode = Player.REPEAT_MODE_OFF
        exoPlayer.playWhenReady = playWhenReady
    }

    fun onPlayerBackgrounded(isInPip: Boolean) {
        if (_uiState.value.isZingTvActive || _uiState.value.isZingKidsActive || _uiState.value.activeOttAppId != null) {
            shouldResumeOnForeground = true
            exoPlayer.playWhenReady = false
            exoPlayer.pause()
            return
        }
        setTemporarySpeedBoost(false)
        val keepPlayingInBg = isInPip || _uiState.value.isAudioOnlyMode || _uiState.value.isBackgroundPlayEnabled
        if (!keepPlayingInBg) {
            shouldResumeOnForeground = exoPlayer.isPlaying || exoPlayer.playWhenReady
            exoPlayer.pause()
        }
        val activeVideo = _uiState.value.currentVideo
        if (activeVideo != null) {
            if (_uiState.value.isShortsActive) {
                val livePosMs = currentLivePlaybackPositionMs()
                lastExitedShortId = activeVideo.id
                lastExitedShortPositionMs = livePosMs
                viewModelScope.launch {
                    prefsRepo.setShortsSession(
                        active = true,
                        videoId = activeVideo.id,
                        positionMs = livePosMs
                    )
                }
            } else {
                val posSec = if (!_uiState.value.isPreviewFallbackMode && exoPlayer.currentPosition > 0L) {
                    (exoPlayer.currentPosition / 1000L).coerceAtLeast(0L)
                } else {
                    _playbackProgress.value.currentPositionSec
                }
                val durSec = _playbackProgress.value.durationSec
                if (posSec >= 5L && (durSec <= 6L || posSec < durSec - 3L)) {
                    persistVideoPosition(activeVideo.id, posSec)
                }
            }
        }
    }

    fun onPlayerForegrounded() {
        if (_uiState.value.isZingTvActive) {
            shouldResumeOnForeground = false
            syncZingTvScheduleNow(forcePrepare = !_uiState.value.isPreviewFallbackMode && exoPlayer.playbackState == Player.STATE_IDLE)
            return
        }
        if (_uiState.value.isZingKidsActive) {
            shouldResumeOnForeground = false
            syncZingKidsScheduleNow(forcePrepare = !_uiState.value.isPreviewFallbackMode && exoPlayer.playbackState == Player.STATE_IDLE)
            return
        }
        if (_uiState.value.currentVideo != null && shouldResumeOnForeground && !_uiState.value.controlsLocked) {
            shouldResumeOnForeground = false
            if (exoPlayer.playbackState == Player.STATE_IDLE) {
                exoPlayer.prepare()
            }
            exoPlayer.play()
        } else {
            shouldResumeOnForeground = false
        }
    }

    fun retryStream() {
        val video = _uiState.value.currentVideo ?: return
        openVideo(video, startFromBeginning = false)
    }

    private fun loadMediaInPlayer(
        url: String,
        startFromBeginning: Boolean,
        startPositionMs: Long = 0L
    ) {
        exoPlayer.stop()
        exoPlayer.clearMediaItems()
        val mediaItem = MediaItem.fromUri(Uri.parse(url))
        exoPlayer.setMediaItem(mediaItem)
        exoPlayer.prepare()
        if (startFromBeginning) {
            exoPlayer.seekTo(0L)
        } else if (startPositionMs > 0L) {
            exoPlayer.seekTo(startPositionMs)
        }
        exoPlayer.setPlaybackSpeed(_uiState.value.playbackSpeed)
        val liveVol = (readSystemVolumeFraction() * 100f).roundToInt().coerceIn(0, 200)
        boostAudioProcessor.setVolumePercent(liveVol)
        exoPlayer.volume = if (liveVol == 0) 0f else 1.0f
        exoPlayer.repeatMode = _uiState.value.repeatMode
        exoPlayer.playWhenReady = true
    }

    fun toggleControlsVisibility() {
        _uiState.update { it.copy(showPlayerControls = !it.showPlayerControls) }
    }

    fun togglePlayPause() {
        val state = _uiState.value
        if (state.controlsLocked) {
            showToast("Screen locked — tap unlock button")
            return
        }
        if (state.isPreviewFallbackMode) {
            val next = !state.isPlaying
            _uiState.update { it.copy(isPlaying = next, isPlayWhenReady = next) }
        } else {
            val activeNow = exoPlayer.isPlaying ||
                (exoPlayer.playWhenReady &&
                    exoPlayer.playbackState != Player.STATE_ENDED &&
                    exoPlayer.playbackState != Player.STATE_IDLE)
            if (activeNow) {
                shouldResumeOnForeground = false
                exoPlayer.pause()
                _uiState.update { it.copy(isPlaying = false, isPlayWhenReady = false) }
            } else {
                if (exoPlayer.playbackState == Player.STATE_ENDED) {
                    exoPlayer.seekTo(0L)
                }
                exoPlayer.play()
                _uiState.update { it.copy(isPlayWhenReady = true) }
            }
        }
    }

    fun stepVideo(delta: Int) {
        val state = _uiState.value
        if (state.controlsLocked) return
        val list = state.videos
        if (list.isEmpty()) return
        val currentId = state.currentVideo?.id
        val currentIdx = list.indexOfFirst { it.id == currentId }.coerceAtLeast(0)
        val nextIdx = (currentIdx + delta + list.size) % list.size
        openVideo(list[nextIdx], startFromBeginning = true)
    }

    fun onSeekStarted() {
        isScrubbing = true
        seekDebounceJob?.cancel()
        pendingSeekTargetMs = null
    }

    fun onSeekPreview(targetSec: Long) {
        if (_uiState.value.controlsLocked) return
        val cur = _playbackProgress.value
        val clamped = targetSec.coerceIn(0L, cur.durationSec.coerceAtLeast(1L))
        if (clamped != cur.currentPositionSec) {
            _playbackProgress.value = cur.copy(currentPositionSec = clamped)
        }
    }

    fun onSeekFinished() {
        val state = _uiState.value
        val targetMs = _playbackProgress.value.currentPositionSec * 1000L
        isScrubbing = false
        if (!state.controlsLocked && !state.isPreviewFallbackMode) {
            exoPlayer.seekTo(targetMs)
        }
    }

    fun seekBySeconds(deltaSec: Long) {
        val state = _uiState.value
        if (state.controlsLocked) return
        val curProg = _playbackProgress.value
        val durSec = curProg.durationSec.coerceAtLeast(1L)
        val durMs = if (exoPlayer.duration != C.TIME_UNSET && exoPlayer.duration > 0L) {
            exoPlayer.duration
        } else {
            durSec * 1000L
        }
        val baseMs = pendingSeekTargetMs ?: if (!state.isPreviewFallbackMode) {
            exoPlayer.currentPosition.coerceAtLeast(0L)
        } else {
            curProg.currentPositionSec * 1000L
        }
        val targetMs = (baseMs + deltaSec * 1000L).coerceIn(0L, durMs.coerceAtLeast(1000L))
        pendingSeekTargetMs = targetMs
        _playbackProgress.value = curProg.copy(
            currentPositionSec = (targetMs / 1000L).coerceIn(0L, durSec)
        )

        if (!state.isPreviewFallbackMode) {
            seekDebounceJob?.cancel()
            seekDebounceJob = viewModelScope.launch {
                delay(120L)
                val finalMs = pendingSeekTargetMs ?: targetMs
                pendingSeekTargetMs = null
                exoPlayer.seekTo(finalMs)
            }
        } else {
            pendingSeekTargetMs = null
        }
    }

    fun setTemporarySpeedBoost(active: Boolean) {
        val state = _uiState.value
        if (state.controlsLocked && active) return
        if (active) {
            if (speedBeforeBoost == null) {
                speedBeforeBoost = state.playbackSpeed
                exoPlayer.setPlaybackSpeed(2.0f)
                _uiState.update { it.copy(playbackSpeed = 2.0f, isSpeedBoostActive = true) }
            }
        } else {
            val restore = speedBeforeBoost ?: return
            speedBeforeBoost = null
            exoPlayer.setPlaybackSpeed(restore)
            _uiState.update { it.copy(playbackSpeed = restore, isSpeedBoostActive = false) }
        }
    }

    fun toggleLock() {
        val newLocked = !_uiState.value.controlsLocked
        if (newLocked) {
            setTemporarySpeedBoost(false)
        }
        _uiState.update { it.copy(controlsLocked = newLocked) }
        showToast(if (newLocked) "Controls Locked" else "Controls Unlocked")
    }

    fun setBrightnessPercent(percent: Int) {
        val clamped = percent.coerceIn(0, 100)
        if (_uiState.value.brightnessPercent != clamped) {
            _uiState.update { it.copy(brightnessPercent = clamped) }
        }
    }

    fun cycleBrightness() {
        val state = _uiState.value
        if (state.controlsLocked) return
        val idx = state.brightnessOptions.indexOf(state.brightnessPercent)
        val next = state.brightnessOptions[(idx + 1) % state.brightnessOptions.size]
        _uiState.update { it.copy(brightnessPercent = next) }
        showToast("Brightness: $next%")
    }

    fun toggleSubtitles() {
        val state = _uiState.value
        if (state.controlsLocked) return
        val next = !state.subtitlesEnabled
        _uiState.update { it.copy(subtitlesEnabled = next) }
        showToast(if (next) "Subtitles On" else "Subtitles Off")
    }

    fun cycleSpeed() {
        val state = _uiState.value
        if (state.controlsLocked) return
        speedBeforeBoost = null
        val idx = state.speedOptions.indexOf(state.playbackSpeed)
        val next = state.speedOptions[(idx + 1) % state.speedOptions.size]
        exoPlayer.setPlaybackSpeed(next)
        _uiState.update { it.copy(playbackSpeed = next, isSpeedBoostActive = false) }
        showToast("Speed: ${next}x")
    }

    fun cycleRepeatMode() {
        val state = _uiState.value
        if (state.controlsLocked) return
        val nextMode = when (state.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ONE
            Player.REPEAT_MODE_ONE -> Player.REPEAT_MODE_ALL
            else -> Player.REPEAT_MODE_OFF
        }
        exoPlayer.repeatMode = nextMode
        _uiState.update { it.copy(repeatMode = nextMode) }
        val label = when (nextMode) {
            Player.REPEAT_MODE_ONE -> "Repeat One"
            Player.REPEAT_MODE_ALL -> "Repeat All"
            else -> "Repeat Off"
        }
        showToast(label)
    }

    fun toggleHeadphoneMode() {
        val state = _uiState.value
        if (state.controlsLocked) return
        val enableBoost = state.volumePercent <= 100 && !state.isHeadphoneMode
        if (enableBoost) {
            setVolume(200)
            showToast("200% Volume Boost Active")
        } else {
            setVolume(100)
            showToast("Volume Boost Off (100%)")
        }
    }

    fun toggleAudioOnlyMode() {
        val state = _uiState.value
        if (state.controlsLocked) return
        val next = !state.isAudioOnlyMode
        _uiState.update { it.copy(isAudioOnlyMode = next) }
        showToast(if (next) "Background Audio Mode On" else "Video Track Active")
    }

    fun toggleBackgroundPlay() {
        val next = !_uiState.value.isBackgroundPlayEnabled
        _uiState.update { it.copy(isBackgroundPlayEnabled = next) }
        showToast(if (next) "Background Playback On" else "Background Playback Off")
    }

    fun toggleRotationLock(): Boolean {
        val next = !_uiState.value.isRotationLocked
        _uiState.update { it.copy(isRotationLocked = next) }
        showToast(if (next) "Screen Rotation Locked" else "Auto-Rotate Unlocked")
        return next
    }

    fun setRotationLocked(locked: Boolean) {
        _uiState.update { it.copy(isRotationLocked = locked) }
    }

    fun toggleQuickRowExpanded() {
        _uiState.update { it.copy(isQuickRowExpanded = !it.isQuickRowExpanded) }
    }

    fun captureCurrentFrame() {
        val state = _uiState.value
        if (state.controlsLocked) return
        val video = state.currentVideo ?: return
        val posUs = _playbackProgress.value.currentPositionSec * 1_000_000L

        viewModelScope.launch {
            val saved = withContext(Dispatchers.IO) {
                val retriever = MediaMetadataRetriever()
                try {
                    val uri = Uri.parse(video.mediaUrl)
                    retriever.setDataSource(appContext, uri)
                    val bmp = retriever.getFrameAtTime(posUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                        ?: retriever.frameAtTime
                    if (bmp != null) {
                        saveScreenshotBitmap(bmp, video.title)
                        true
                    } else {
                        false
                    }
                } catch (_: Throwable) {
                    false
                } finally {
                    runCatching { retriever.release() }
                }
            }
            showToast(if (saved) "Screenshot saved to Pictures" else "Unable to capture frame")
        }
    }

    private fun saveScreenshotBitmap(bitmap: Bitmap, title: String) {
        val cleanName = title.substringBeforeLast('.').replace(Regex("[^A-Za-z0-9_-]"), "_")
        val fileName = "Zing_${cleanName}_${System.currentTimeMillis()}.jpg"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/Zing Player")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val resolver = appContext.contentResolver
            val itemUri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return
            resolver.openOutputStream(itemUri)?.use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 92, out)
            }
            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            resolver.update(itemUri, values, null, null)
        } else {
            val dir = File(appContext.filesDir, "screenshots").apply { mkdirs() }
            FileOutputStream(File(dir, fileName)).use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 92, out)
            }
        }
    }

    fun cycleAspectMode() {
        val state = _uiState.value
        if (state.controlsLocked) return
        val next = state.aspectMode.next()
        _uiState.update { it.copy(aspectMode = next) }
        showToast("Aspect Ratio: ${next.label}")
    }

    fun readSystemVolumeFraction(): Float {
        val currentPct = _uiState.value.volumePercent
        val am = audioManager ?: return (currentPct / 100f).coerceIn(0f, 2f)
        val maxVol = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val curVol = am.getStreamVolume(AudioManager.STREAM_MUSIC).coerceIn(0, maxVol)
        if (curVol >= maxVol && currentPct > 100) {
            return (currentPct / 100f).coerceIn(1f, 2f)
        }
        return (curVol.toFloat() / maxVol.toFloat()).coerceIn(0f, 1f)
    }

    fun setSystemVolumeFraction(fraction: Float) {
        val clamped = fraction.coerceIn(0f, 2f)
        val hardwareFraction = clamped.coerceIn(0f, 1f)
        val am = audioManager
        if (am != null) {
            val maxVol = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
            val targetStreamVol = (hardwareFraction * maxVol).roundToInt().coerceIn(0, maxVol)
            runCatching {
                am.setStreamVolume(AudioManager.STREAM_MUSIC, targetStreamVol, 0)
            }
        }
        val percent = (clamped * 100f).roundToInt().coerceIn(0, 200)
        boostAudioProcessor.setVolumePercent(percent)
        val muteForShorts = _uiState.value.isShortsActive && _uiState.value.shortsAudioMuted
        exoPlayer.volume = if (percent == 0 || muteForShorts) 0f else 1.0f
        _uiState.update {
            it.copy(
                volumePercent = percent,
                isHeadphoneMode = percent > 100,
                previousVolumeBeforeMute = if (percent > 0) percent else it.previousVolumeBeforeMute
            )
        }
    }

    fun setVolume(percent: Int) {
        setSystemVolumeFraction(percent.coerceIn(0, 200) / 100f)
    }

    fun stepVolume(deltaPercent: Int) {
        val state = _uiState.value
        if (state.controlsLocked && !state.isZingTvActive && !state.isZingKidsActive) {
            showToast("Screen locked — tap unlock button")
            return
        }
        val next = (state.volumePercent + deltaPercent).coerceIn(0, 200)
        if (deltaPercent > 0 && state.isShortsActive && state.shortsAudioMuted) {
            _uiState.update { it.copy(shortsAudioMuted = false) }
        }
        setVolume(next)
        showToast("Volume $next%")
    }

    fun toggleFavorite(videoId: String?) {
        if (videoId.isNullOrBlank()) return
        val wasFavorite = _uiState.value.preferences.favoriteIds.contains(videoId)
        viewModelScope.launch {
            prefsRepo.toggleFavorite(videoId)
        }
        showToast(if (wasFavorite) "Removed from Favorites" else "Added to Favorites")
    }

    fun setDefaultAspectSetting(mode: AspectMode) {
        viewModelScope.launch { prefsRepo.setDefaultAspectMode(mode) }
        _uiState.update { it.copy(aspectMode = mode) }
        showToast("Default Aspect: ${mode.label}")
    }

    fun setDefaultSpeedSetting(speed: Float) {
        viewModelScope.launch { prefsRepo.setDefaultPlaybackSpeed(speed) }
        exoPlayer.setPlaybackSpeed(speed)
        _uiState.update { it.copy(playbackSpeed = speed) }
        showToast("Default Speed: ${speed}x")
    }

    fun setAutoPlayNextSetting(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setAutoPlayNext(enabled) }
    }

    fun setHardwareDecoderSetting(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setHardwareDecoder(enabled) }
    }

    fun setSubtitlesDefaultSetting(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setSubtitlesDefault(enabled) }
    }

    fun refreshOttInstallStates() {
        val states = OttAppManager.resolveInstallStates(appContext)
        _uiState.update { it.copy(ottAppInstallStates = states) }
    }

    /**
     * Opens ARY Plus or Tamasha cleanly with zero website links:
     * - If the standalone Android app is installed on device, launches it directly via PackageManager Intent.
     * - Otherwise prepares and opens the integrated in-app OTT App screen inside Zing Player.
     */
    fun openOttApp(appId: OttAppId): Boolean {
        val spec = OttAppManager.specFor(appId)
        val states = OttAppManager.resolveInstallStates(appContext)
        _uiState.update { it.copy(ottAppInstallStates = states) }
        if (states[appId]?.isInstalledOnDevice == true) {
            if (OttAppManager.launchInstalledApp(appContext, spec)) {
                return true
            }
        }
        openOttInAppExperience(appId)
        return false
    }

    fun openOttInAppExperience(appId: OttAppId) {
        seekDebounceJob?.cancel()
        pendingSeekTargetMs = null
        speedBeforeBoost = null
        shouldResumeOnForeground = false
        isScrubbing = false
        unregisterZingKidsNetworkCallback()
        zingKidsStreamResolveJob?.cancel()
        zingTvLoadedVideoId = null
        zingKidsLoadedVideoId = null
        ottLiveWindowRecoveryCount = 0

        val savedCustom = _uiState.value.preferences.ottCustomStreams[appId].orEmpty()
        val cachedDirectory = ottDirectoryCache?.let { OttAppManager.filterStreamsForApp(appId, it) }.orEmpty()
        val initialChannels = (savedCustom + cachedDirectory).distinctBy { "${it.title.trim().lowercase()}|${it.mediaUrl}" }
        val firstChannel = initialChannels.firstOrNull()

        _uiState.update {
            it.copy(
                activeOttAppId = appId,
                isZingTvActive = false,
                isZingKidsActive = false,
                isShortsActive = false,
                showPlayerControls = false,
                isPreviewFallbackMode = false,
                playbackErrorMessage = null,
                ottAppChannels = initialChannels,
                ottAppSelectedChannelId = firstChannel?.id,
                ottAppIsLoading = cachedDirectory.isEmpty(),
                ottAppErrorMessage = null,
                showOttAddStreamDialog = false,
                currentVideo = firstChannel
            )
        }

        if (firstChannel != null) {
            playOttChannel(firstChannel)
        } else {
            exoPlayer.stop()
            exoPlayer.clearMediaItems()
        }
        refreshActiveOttChannels(autoPlayIfEmpty = firstChannel == null)
    }

    fun closeOttApp() {
        ottDirectoryLoadJob?.cancel()
        ottLiveWindowRecoveryCount = 0
        exoPlayer.playWhenReady = false
        exoPlayer.stop()
        exoPlayer.clearMediaItems()
        exoPlayer.repeatMode = _uiState.value.repeatMode
        exoPlayer.setPlaybackSpeed(_uiState.value.playbackSpeed)
        _uiState.update {
            it.copy(
                activeOttAppId = null,
                ottAppChannels = emptyList(),
                ottAppSelectedChannelId = null,
                ottAppIsLoading = false,
                ottAppErrorMessage = null,
                showOttAddStreamDialog = false,
                currentVideo = null,
                isPlaying = false,
                isPlayWhenReady = false,
                isBuffering = false,
                playbackErrorMessage = null
            )
        }
    }

    fun playOttChannel(channel: VideoItem) {
        ottLiveWindowRecoveryCount = 0
        _uiState.update {
            it.copy(
                ottAppSelectedChannelId = channel.id,
                ottAppErrorMessage = null,
                playbackErrorMessage = null,
                currentVideo = channel,
                isPreviewFallbackMode = false
            )
        }
        val isLive = channel.durationText == "LIVE" || !channel.hasKnownDuration
        prepareZingTvMedia(
            url = channel.mediaUrl,
            positionMs = 0L,
            playWhenReady = true,
            isLiveStream = isLive
        )
    }

    fun refreshActiveOttChannels(autoPlayIfEmpty: Boolean = true) {
        val appId = _uiState.value.activeOttAppId ?: return
        ottDirectoryLoadJob?.cancel()
        _uiState.update { it.copy(ottAppIsLoading = true, ottAppErrorMessage = null) }
        ottDirectoryLoadJob = viewModelScope.launch {
            val resolved = runCatching {
                ottM3uResolver(OttAppManager.PK_LIVE_DIRECTORY_M3U_URL)
            }.getOrDefault(emptyList())
            if (resolved.isNotEmpty()) {
                ottDirectoryCache = resolved
            }
            if (_uiState.value.activeOttAppId != appId) return@launch
            val savedCustom = _uiState.value.preferences.ottCustomStreams[appId].orEmpty()
            val dirStreams = (ottDirectoryCache ?: emptyList()).let {
                OttAppManager.filterStreamsForApp(appId, it)
            }
            val merged = (savedCustom + dirStreams).distinctBy { "${it.title.trim().lowercase()}|${it.mediaUrl}" }
            val currentSelectedId = _uiState.value.ottAppSelectedChannelId
            val currentStillPresent = merged.firstOrNull { it.id == currentSelectedId }
            val chosen = currentStillPresent ?: merged.firstOrNull()
            _uiState.update {
                it.copy(
                    ottAppChannels = merged,
                    ottAppSelectedChannelId = chosen?.id,
                    ottAppIsLoading = false,
                    ottAppErrorMessage = if (merged.isEmpty() && !zingKidsInternetCheck()) {
                        "Connect to internet or tap Add M3U8 to play streams"
                    } else {
                        null
                    }
                )
            }
            if (autoPlayIfEmpty && currentStillPresent == null && chosen != null) {
                playOttChannel(chosen)
            }
        }
    }

    fun openOttAddStreamDialog() {
        _uiState.update { it.copy(showOttAddStreamDialog = true) }
    }

    fun closeOttAddStreamDialog() {
        _uiState.update { it.copy(showOttAddStreamDialog = false) }
    }

    fun addOttCustomStream(rawUrlOrM3u: String, customTitle: String?) {
        val appId = _uiState.value.activeOttAppId ?: return
        val trimmed = rawUrlOrM3u.trim()
        if (trimmed.isBlank()) return
        viewModelScope.launch {
            val resolved = runCatching { ottM3uResolver(trimmed) }.getOrDefault(emptyList())
            if (resolved.isEmpty()) {
                showToast("Enter a valid .m3u8 or streaming playlist URL")
                return@launch
            }
            val newItems = resolved.mapIndexed { idx, stream ->
                val titledStream = if (!customTitle.isNullOrBlank() && resolved.size == 1) {
                    stream.copy(title = customTitle.trim())
                } else {
                    stream
                }
                OttAppManager.streamToVideoItem(appId = appId, stream = titledStream, isCustom = true, index = idx)
            }
            val currentMap = _uiState.value.preferences.ottCustomStreams.toMutableMap()
            val updatedAppList = (newItems + currentMap[appId].orEmpty()).distinctBy { "${it.title.trim().lowercase()}|${it.mediaUrl}" }
            currentMap[appId] = updatedAppList
            val updatedPrefs = _uiState.value.preferences.copy(ottCustomStreams = currentMap)
            val dirStreams = (ottDirectoryCache ?: emptyList()).let { OttAppManager.filterStreamsForApp(appId, it) }
            val merged = (updatedAppList + dirStreams).distinctBy { "${it.title.trim().lowercase()}|${it.mediaUrl}" }
            val firstNew = newItems.first()
            _uiState.update {
                it.copy(
                    preferences = updatedPrefs,
                    ottAppChannels = merged,
                    showOttAddStreamDialog = false,
                    ottAppErrorMessage = null
                )
            }
            playOttChannel(firstNew)
            prefWriteMutex.withLock {
                prefsRepo.saveOttCustomStreams(currentMap)
            }
            showToast("Added ${newItems.size} stream(s) to ${OttAppManager.specFor(appId).title}")
        }
    }

    fun deleteOttCustomStream(channelId: String) {
        val appId = _uiState.value.activeOttAppId ?: return
        val currentMap = _uiState.value.preferences.ottCustomStreams.toMutableMap()
        val existing = currentMap[appId].orEmpty()
        val updated = existing.filterNot { it.id == channelId }
        if (updated.size == existing.size) return
        if (updated.isEmpty()) currentMap.remove(appId) else currentMap[appId] = updated
        val updatedPrefs = _uiState.value.preferences.copy(ottCustomStreams = currentMap)
        val dirStreams = (ottDirectoryCache ?: emptyList()).let { OttAppManager.filterStreamsForApp(appId, it) }
        val merged = (updated + dirStreams).distinctBy { "${it.title.trim().lowercase()}|${it.mediaUrl}" }
        val needSwitch = _uiState.value.ottAppSelectedChannelId == channelId
        _uiState.update {
            it.copy(
                preferences = updatedPrefs,
                ottAppChannels = merged,
                ottAppSelectedChannelId = if (needSwitch) merged.firstOrNull()?.id else it.ottAppSelectedChannelId
            )
        }
        if (needSwitch) {
            val next = merged.firstOrNull()
            if (next != null) {
                playOttChannel(next)
            } else {
                exoPlayer.stop()
                exoPlayer.clearMediaItems()
                _uiState.update { it.copy(currentVideo = null, isPlaying = false, isPlayWhenReady = false) }
            }
        }
        viewModelScope.launch {
            prefWriteMutex.withLock {
                prefsRepo.saveOttCustomStreams(currentMap)
            }
        }
    }

    private fun rebuildActiveOttChannelList() {
        val appId = _uiState.value.activeOttAppId ?: return
        val savedCustom = _uiState.value.preferences.ottCustomStreams[appId].orEmpty()
        val dirStreams = (ottDirectoryCache ?: emptyList()).let { OttAppManager.filterStreamsForApp(appId, it) }
        val merged = (savedCustom + dirStreams).distinctBy { "${it.title.trim().lowercase()}|${it.mediaUrl}" }
        _uiState.update { it.copy(ottAppChannels = merged) }
    }

    @VisibleForTesting
    fun setOttM3uResolverForTest(resolver: suspend (String) -> List<M3u8ResolvedStream>) {
        ottM3uResolver = resolver
    }

    @VisibleForTesting
    fun disposeForTest() {
        onCleared()
    }

    override fun onCleared() {
        // NOTE: Do NOT cancel or clear DownloadQueueController here — active/queued downloads must
        // keep running in the background foreground service after the UI/activity closes.
        downloadControllerJob?.cancel()
        downloadController.onUiConsumerDetached()
        tickerJob?.cancel()
        periodicUpdateJob?.cancel()
        toastJob?.cancel()
        scanJob?.cancel()
        filterJob?.cancel()
        seekDebounceJob?.cancel()
        inspectQualitiesJob?.cancel()
        unregisterZingKidsNetworkCallback()
        zingTvPrebufferJob?.cancel()
        zingKidsBlockLoadJob?.cancel()
        zingKidsPlaylistLoadJob?.cancel()
        zingKidsStreamResolveJob?.cancel()
        ottDirectoryLoadJob?.cancel()
        exoPlayer.removeListener(playerListener)
        exoPlayer.release()
        super.onCleared()
    }

    companion object {
        const val CUSTOM_ZING_KIDS_WATCH_LIST_ID = "zing_kids_custom_watch_list"
        const val CUSTOM_ZING_KIDS_M3U8_LIST_ID = "zing_kids_custom_m3u8_list"
    }
}
