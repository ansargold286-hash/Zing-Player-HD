package com.example.ui

import android.Manifest
import android.app.Application
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.media.AudioManager
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.SystemClock
import android.provider.MediaStore
import androidx.annotation.OptIn
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.text.CueGroup
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import com.example.BuildConfig
import com.example.data.DeviceVideoScanner
import com.example.data.GitHubReleaseInfo
import com.example.data.GitHubUpdateChecker
import com.example.data.UpdateCheckResult
import com.example.data.UserPreferences
import com.example.data.UserPreferencesRepository
import com.example.model.AspectMode
import com.example.model.BottomNavTab
import com.example.model.MediaAccessState
import com.example.model.VideoItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.roundToInt

sealed interface UpdateDownloadState {
    data object Idle : UpdateDownloadState
    data class Downloading(val progress: Int) : UpdateDownloadState
    data class ReadyToInstall(val apkFilePath: String?) : UpdateDownloadState
}

data class ZingUiState(
    val videos: List<VideoItem> = emptyList(),
    val activeBottomTab: BottomNavTab = BottomNavTab.HOME,
    val mediaAccessState: MediaAccessState = MediaAccessState.NOT_GRANTED,
    val isScanningDeviceMedia: Boolean = false,
    val prefsLoaded: Boolean = false,
    val isSearchOpen: Boolean = false,
    val searchQuery: String = "",
    val preferences: UserPreferences = UserPreferences(),
    val currentVideo: VideoItem? = null,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val currentPositionSec: Long = 0L,
    val durationSec: Long = 1L,
    val speedOptions: List<Float> = listOf(1.0f, 1.25f, 1.5f, 2.0f, 0.5f),
    val playbackSpeed: Float = 1.0f,
    val brightnessOptions: List<Int> = listOf(100, 80, 60, 40),
    val brightnessPercent: Int = 100,
    val rotationDegrees: Int = 0,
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
    // Quick-Action & Player Overlay states
    val repeatMode: Int = Player.REPEAT_MODE_ONE,
    val isHeadphoneMode: Boolean = false,
    val isAudioOnlyMode: Boolean = false,
    val isQuickRowExpanded: Boolean = false,
    val showPlayerControls: Boolean = true,
    val isSpeedBoostActive: Boolean = false,
    // GitHub Update states
    val availableUpdate: GitHubReleaseInfo? = null,
    val updatePopupVisible: Boolean = false,
    val updateDownloadState: UpdateDownloadState = UpdateDownloadState.Idle,
    val isCheckingUpdates: Boolean = false,
    val updateCheckStatus: String? = null
)

class ZingPlayerViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val prefsRepo = UserPreferencesRepository(appContext)
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

    val exoPlayer: ExoPlayer = ExoPlayer.Builder(appContext).build()

    private val _uiState = MutableStateFlow(ZingUiState())
    val uiState: StateFlow<ZingUiState> = _uiState.asStateFlow()

    private var tickerJob: Job? = null
    private var periodicUpdateJob: Job? = null
    private var toastJob: Job? = null
    private var isScrubbing: Boolean = false
    private var appliedInitialPrefs = false
    private var lastUpdateCheckElapsedMs = 0L
    private var speedBeforeBoost: Float? = null

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (!_uiState.value.isPreviewFallbackMode) {
                _uiState.update { it.copy(isPlaying = isPlaying) }
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            val buffering = playbackState == Player.STATE_BUFFERING && !_uiState.value.isPreviewFallbackMode
            val realDurationSec = if (exoPlayer.duration != C.TIME_UNSET && exoPlayer.duration > 0L) {
                (exoPlayer.duration / 1000L).coerceAtLeast(1L)
            } else {
                _uiState.value.durationSec
            }
            _uiState.update {
                it.copy(
                    isBuffering = buffering,
                    durationSec = realDurationSec
                )
            }
            if (playbackState == Player.STATE_ENDED && !_uiState.value.isPreviewFallbackMode) {
                if (_uiState.value.repeatMode == Player.REPEAT_MODE_OFF) {
                    if (_uiState.value.preferences.autoPlayNext) {
                        stepVideo(1)
                    } else {
                        exoPlayer.seekTo(0L)
                        exoPlayer.pause()
                        _uiState.update { it.copy(isPlaying = false, currentPositionSec = 0L) }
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
            _uiState.update { it.copy(liveCueText = text) }
        }

        override fun onPlayerError(error: PlaybackException) {
            _uiState.update {
                it.copy(
                    isBuffering = false,
                    isPreviewFallbackMode = true,
                    isPlaying = false,
                    playbackErrorMessage = error.localizedMessage ?: "Unable to play video"
                )
            }
            showToast("Unable to decode video format")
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
        exoPlayer.addListener(playerListener)
        exoPlayer.volume = if (initialVolPct == 0) 0f else 1.0f
        exoPlayer.repeatMode = Player.REPEAT_MODE_ONE

        viewModelScope.launch {
            prefsRepo.preferencesFlow.collect { prefs ->
                val firstLoad = !appliedInitialPrefs
                _uiState.update { state ->
                    if (firstLoad) {
                        appliedInitialPrefs = true
                        exoPlayer.setPlaybackSpeed(prefs.defaultPlaybackSpeed)
                        state.copy(
                            preferences = prefs,
                            prefsLoaded = true,
                            aspectMode = prefs.defaultAspectMode,
                            playbackSpeed = prefs.defaultPlaybackSpeed,
                            subtitlesEnabled = prefs.subtitlesDefaultOn
                        )
                    } else {
                        state.copy(preferences = prefs, prefsLoaded = true)
                    }
                }
                if (firstLoad) {
                    syncDeviceVideosIfPermitted()
                    if (prefs.autoCheckUpdates) {
                        checkForGitHubUpdate(repoOverride = prefs.githubRepoSlug, silent = true)
                    }
                    startPeriodicUpdateSync()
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

    fun syncDeviceVideosIfPermitted() {
        if (hasMediaPermission()) {
            _uiState.update { it.copy(mediaAccessState = MediaAccessState.GRANTED) }
            scanAllDeviceVideos()
        } else if (_uiState.value.preferences.hasPromptedMediaPermission) {
            _uiState.update {
                it.copy(
                    mediaAccessState = MediaAccessState.DENIED,
                    videos = emptyList(),
                    isScanningDeviceMedia = false
                )
            }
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
            scanAllDeviceVideos()
        } else {
            _uiState.update {
                it.copy(
                    mediaAccessState = MediaAccessState.DENIED,
                    videos = emptyList(),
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
                    videos = emptyList()
                )
            }
            return
        }
        if (_uiState.value.isScanningDeviceMedia) return

        viewModelScope.launch {
            _uiState.update { it.copy(isScanningDeviceMedia = true, mediaAccessState = MediaAccessState.GRANTED) }
            val scanned = DeviceVideoScanner.queryAllDeviceVideos(appContext)
            _uiState.update { state ->
                val updatedCurrent = state.currentVideo?.let { cur ->
                    scanned.firstOrNull { it.id == cur.id } ?: cur
                }
                state.copy(
                    videos = scanned,
                    currentVideo = updatedCurrent,
                    isScanningDeviceMedia = false,
                    mediaAccessState = MediaAccessState.GRANTED
                )
            }
            if (showFeedbackToast) {
                showToast(
                    if (scanned.isEmpty()) "No Videos found on device"
                    else "Loaded ${scanned.size} video(s)"
                )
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
                if (isScrubbing || state.currentVideo == null) continue

                if (!state.isPreviewFallbackMode) {
                    val posSec = (exoPlayer.currentPosition / 1000L).coerceAtLeast(0L)
                    val durSec = if (exoPlayer.duration != C.TIME_UNSET && exoPlayer.duration > 0L) {
                        (exoPlayer.duration / 1000L).coerceAtLeast(1L)
                    } else {
                        state.durationSec
                    }
                    if (posSec != state.currentPositionSec || durSec != state.durationSec) {
                        _uiState.update {
                            it.copy(
                                currentPositionSec = posSec.coerceAtMost(durSec.coerceAtLeast(1L)),
                                durationSec = durSec
                            )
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
        _uiState.update { state ->
            val opening = !state.isSearchOpen
            state.copy(
                isSearchOpen = opening,
                searchQuery = if (!opening) "" else state.searchQuery
            )
        }
    }

    fun updateSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun selectBottomTab(tab: BottomNavTab) {
        _uiState.update { it.copy(activeBottomTab = tab) }
    }

    fun openVideo(video: VideoItem, startFromBeginning: Boolean = true) {
        speedBeforeBoost = null
        _uiState.update {
            it.copy(
                currentVideo = video,
                currentPositionSec = 0L,
                durationSec = video.durationSec.coerceAtLeast(1L),
                detectedPortrait = video.aspectHintPortrait,
                detectedAspectRatio = if (video.aspectHintPortrait) 9f / 16f else 16f / 9f,
                liveCueText = null,
                isPreviewFallbackMode = false,
                playbackErrorMessage = null,
                isBuffering = true,
                rotationDegrees = 0,
                showPlayerControls = true,
                isSpeedBoostActive = false
            )
        }
        loadMediaInPlayer(video.mediaUrl, startFromBeginning)
    }

    fun retryStream() {
        val video = _uiState.value.currentVideo ?: return
        openVideo(video, startFromBeginning = false)
    }

    private fun loadMediaInPlayer(url: String, startFromBeginning: Boolean) {
        exoPlayer.stop()
        exoPlayer.clearMediaItems()
        val mediaItem = MediaItem.fromUri(Uri.parse(url))
        exoPlayer.setMediaItem(mediaItem)
        exoPlayer.prepare()
        if (startFromBeginning) {
            exoPlayer.seekTo(0L)
        }
        exoPlayer.setPlaybackSpeed(_uiState.value.playbackSpeed)
        val liveVol = (readSystemVolumeFraction() * 100f).roundToInt().coerceIn(0, 100)
        exoPlayer.volume = if (liveVol == 0) 0f else 1.0f
        exoPlayer.repeatMode = _uiState.value.repeatMode
        exoPlayer.playWhenReady = true
    }

    fun pausePlayback() {
        if (_uiState.value.isPreviewFallbackMode) {
            _uiState.update { it.copy(isPlaying = false) }
        } else {
            exoPlayer.pause()
        }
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
            _uiState.update { it.copy(isPlaying = !it.isPlaying) }
        } else {
            if (exoPlayer.isPlaying) {
                exoPlayer.pause()
            } else {
                if (exoPlayer.playbackState == Player.STATE_ENDED) {
                    exoPlayer.seekTo(0L)
                }
                exoPlayer.play()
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
    }

    fun onSeekPreview(targetSec: Long) {
        if (_uiState.value.controlsLocked) return
        _uiState.update {
            it.copy(currentPositionSec = targetSec.coerceIn(0L, it.durationSec.coerceAtLeast(1L)))
        }
    }

    fun onSeekFinished() {
        val state = _uiState.value
        isScrubbing = false
        if (!state.controlsLocked && !state.isPreviewFallbackMode) {
            exoPlayer.seekTo(state.currentPositionSec * 1000L)
        }
    }

    fun seekBySeconds(deltaSec: Long) {
        val state = _uiState.value
        if (state.controlsLocked) return
        val durSec = state.durationSec.coerceAtLeast(1L)
        val targetSec = (state.currentPositionSec + deltaSec).coerceIn(0L, durSec)
        if (!state.isPreviewFallbackMode) {
            exoPlayer.seekTo(targetSec * 1000L)
        }
        _uiState.update { it.copy(currentPositionSec = targetSec) }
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
        _uiState.update { it.copy(brightnessPercent = clamped) }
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
        val next = !state.isHeadphoneMode
        if (next && state.volumePercent < 80) {
            setVolume(100)
        }
        _uiState.update { it.copy(isHeadphoneMode = next) }
        showToast(if (next) "Headphone Audio Boost On" else "Headphone Audio Boost Off")
    }

    fun toggleAudioOnlyMode() {
        val state = _uiState.value
        if (state.controlsLocked) return
        val next = !state.isAudioOnlyMode
        _uiState.update { it.copy(isAudioOnlyMode = next) }
        showToast(if (next) "Background Audio Mode On" else "Video Track Active")
    }

    fun toggleQuickRowExpanded() {
        _uiState.update { it.copy(isQuickRowExpanded = !it.isQuickRowExpanded) }
    }

    fun captureCurrentFrame() {
        val state = _uiState.value
        if (state.controlsLocked) return
        val video = state.currentVideo ?: return
        val posUs = state.currentPositionSec * 1_000_000L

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
        val am = audioManager ?: return (_uiState.value.volumePercent / 100f).coerceIn(0f, 1f)
        val maxVol = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val curVol = am.getStreamVolume(AudioManager.STREAM_MUSIC).coerceIn(0, maxVol)
        return (curVol.toFloat() / maxVol.toFloat()).coerceIn(0f, 1f)
    }

    fun setSystemVolumeFraction(fraction: Float) {
        val clamped = fraction.coerceIn(0f, 1f)
        val am = audioManager
        if (am != null) {
            val maxVol = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
            val targetStreamVol = (clamped * maxVol).roundToInt().coerceIn(0, maxVol)
            runCatching {
                am.setStreamVolume(AudioManager.STREAM_MUSIC, targetStreamVol, 0)
            }
        }
        val percent = (clamped * 100f).roundToInt().coerceIn(0, 100)
        exoPlayer.volume = if (percent == 0) 0f else 1.0f
        _uiState.update {
            it.copy(
                volumePercent = percent,
                previousVolumeBeforeMute = if (percent > 0) percent else it.previousVolumeBeforeMute
            )
        }
    }

    fun setVolume(percent: Int) {
        setSystemVolumeFraction(percent.coerceIn(0, 100) / 100f)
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

    @OptIn(UnstableApi::class)
    override fun onCleared() {
        tickerJob?.cancel()
        periodicUpdateJob?.cancel()
        toastJob?.cancel()
        exoPlayer.removeListener(playerListener)
        exoPlayer.release()
        super.onCleared()
    }
}
