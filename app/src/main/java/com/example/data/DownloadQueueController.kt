package com.example.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.SystemClock
import androidx.annotation.VisibleForTesting
import com.example.download.BackgroundDownloadService
import com.example.ui.ActiveDownloadItem
import com.example.ui.CompletedDownloadItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.coroutineContext

class DownloadQueueController private constructor(
    context: Context
) {
    private val appContext = context.applicationContext
    internal val storeRootPath: String = appContext.filesDir.absolutePath

    private val queueScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val store = DownloadQueueStore(appContext)
    private val prefsRepo = UserPreferencesRepository(appContext)

    private val _snapshot = MutableStateFlow(DownloadQueueSnapshot())
    val snapshot: StateFlow<DownloadQueueSnapshot> = _snapshot.asStateFlow()

    private val queueLock = Any()
    private val pendingDownloadQueue = ArrayDeque<QueuedDownloadTask>()
    private val activeDownloadJobs = LinkedHashMap<String, Job>()
    private val activeDownloadKeysById = LinkedHashMap<String, String>()
    private val downloadTasksById = LinkedHashMap<String, QueuedDownloadTask>()
    private val pausedDownloadIds = HashSet<String>()
    private val failedDownloadIds = HashSet<String>()
    private val lastProgressPersistMs = ConcurrentHashMap<String, Pair<Int, Long>>()

    private val activeUiConsumers = java.util.concurrent.atomic.AtomicInteger(0)
    @Volatile
    private var latestPreferences: UserPreferences = UserPreferences()
    @Volatile
    private var initialized: Boolean = false
    private var prefsCollectorJob: Job? = null
    private var connectivityCallback: ConnectivityManager.NetworkCallback? = null

    fun onUiConsumerAttached() {
        activeUiConsumers.incrementAndGet()
    }

    fun onUiConsumerDetached() {
        activeUiConsumers.updateAndGet { prev -> (prev - 1).coerceAtLeast(0) }
    }

    fun ensureInitialized() {
        if (initialized) return
        val shouldStartService = synchronized(this) {
            if (initialized) return
            initialized = true
            val restored = store.load()
            synchronized(queueLock) {
                restored.activeEntries.forEach { entry ->
                    val task = entry.task
                    downloadTasksById[task.id] = task
                    when (entry.status) {
                        PersistedDownloadStatus.PAUSED -> pausedDownloadIds.add(task.id)
                        PersistedDownloadStatus.FAILED -> failedDownloadIds.add(task.id)
                        PersistedDownloadStatus.RUNNING,
                        PersistedDownloadStatus.QUEUED,
                        PersistedDownloadStatus.WAITING_NETWORK -> {
                            activeDownloadKeysById[task.id] = "${task.url}|${task.qualityLabel}"
                            pendingDownloadQueue.addLast(task)
                        }
                    }
                }
            }
            val topCompleted = restored.completedDownloads.firstOrNull()
            _snapshot.update { cur ->
                cur.copy(
                    activeDownloads = restored.activeEntries.map { it.uiItem },
                    completedDownloads = restored.completedDownloads,
                    lastCompleted = cur.lastCompleted ?: topCompleted
                )
            }
            restored.activeEntries.any {
                it.status != PersistedDownloadStatus.PAUSED && it.status != PersistedDownloadStatus.FAILED
            }
        }

        registerNetworkCallback()
        startPreferencesCollector()

        if (shouldStartService) {
            queueScope.launch {
                runCatching {
                    val diskPrefs = prefsRepo.preferencesFlow.first()
                    if (activeUiConsumers.get() == 0) {
                        latestPreferences = diskPrefs
                    }
                }
                scheduleDownloadQueue()
            }
            BackgroundDownloadService.startIfNeeded(appContext)
        }
    }

    private fun startPreferencesCollector() {
        if (prefsCollectorJob?.isActive == true) return
        prefsCollectorJob = queueScope.launch {
            prefsRepo.preferencesFlow.collect { prefs ->
                if (activeUiConsumers.get() == 0) {
                    latestPreferences = prefs
                    scheduleDownloadQueue()
                }
            }
        }
    }

    private fun registerNetworkCallback() {
        val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                scheduleDownloadQueue()
            }

            override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
                scheduleDownloadQueue()
            }

            override fun onLost(network: Network) {
                scheduleDownloadQueue()
            }
        }
        runCatching {
            cm.registerDefaultNetworkCallback(callback)
            connectivityCallback = callback
        }
    }

    fun updatePreferencesFromUi(prefs: UserPreferences) {
        ensureInitialized()
        latestPreferences = prefs
        scheduleDownloadQueue()
    }

    fun enqueueRegular(
        url: String,
        qualityLabel: String,
        titleHint: String? = null,
        capturedStreamUrl: String? = null,
        capturedHeaders: Map<String, String> = emptyMap(),
        preferencesOverride: UserPreferences? = null
    ): Boolean {
        ensureInitialized()
        if (preferencesOverride != null) latestPreferences = preferencesOverride
        val trimmed = url.trim()
        val key = "$trimmed|$qualityLabel"
        val alreadyQueued = synchronized(queueLock) { activeDownloadKeysById.containsValue(key) }
        if (alreadyQueued) {
            emitToast("Already queued or downloading ($qualityLabel) — check Downloads")
            return false
        }

        val downloadId = "dl_${System.nanoTime()}"
        val initialTitle = titleHint?.takeIf { it.isNotBlank() }
            ?: Uri.parse(trimmed).lastPathSegment?.takeIf { it.isNotBlank() }
            ?: if (VideoDownloadManager.isMp3Quality(qualityLabel)) "Audio" else "Video"
        val defaultFolder = if (VideoDownloadManager.isMp3Quality(qualityLabel)) {
            "Music / ${VideoDownloadManager.PUBLIC_FOLDER_NAME}"
        } else {
            VideoDownloadManager.PUBLIC_FOLDER_NAME
        }
        val customUri = latestPreferences.customDownloadTreeUri
        val targetFolderLabel = VideoDownloadManager.resolveEffectiveFolderLabel(
            appContext,
            customUri,
            defaultFolder
        )

        enqueueTaskInternal(
            task = QueuedDownloadTask.Regular(
                id = downloadId,
                title = initialTitle,
                url = trimmed,
                qualityLabel = qualityLabel,
                targetFolderLabel = targetFolderLabel,
                customTreeUriSnapshot = customUri,
                titleHint = titleHint,
                capturedStreamUrl = capturedStreamUrl,
                capturedHeaders = capturedHeaders
            ),
            key = key
        )
        return true
    }

    fun enqueueYouTube(
        url: String,
        qualityLabel: String,
        titleHint: String? = null,
        capturedPlayerJson: String? = null,
        capturedStreams: List<CapturedYouTubeStream> = emptyList(),
        idPrefix: String = "ytdl",
        preferencesOverride: UserPreferences? = null
    ): Boolean {
        ensureInitialized()
        if (preferencesOverride != null) latestPreferences = preferencesOverride
        val key = "$url|$qualityLabel"
        val alreadyQueued = synchronized(queueLock) { activeDownloadKeysById.containsValue(key) }
        if (alreadyQueued) {
            return false
        }

        val downloadId = "${idPrefix}_${System.nanoTime()}"
        val displayTitle = titleHint?.takeIf { it.isNotBlank() } ?: "YouTube Video"
        val defaultFolder = if (VideoDownloadManager.isMp3Quality(qualityLabel)) {
            "Music / ${VideoDownloadManager.YOUTUBE_PUBLIC_FOLDER_NAME}"
        } else {
            VideoDownloadManager.YOUTUBE_PUBLIC_FOLDER_NAME
        }
        val customUri = latestPreferences.customDownloadTreeUri
        val targetFolderLabel = VideoDownloadManager.resolveEffectiveFolderLabel(
            appContext,
            customUri,
            defaultFolder
        )

        enqueueTaskInternal(
            task = QueuedDownloadTask.YouTube(
                id = downloadId,
                title = displayTitle,
                url = url,
                qualityLabel = qualityLabel,
                titleHint = titleHint,
                capturedPlayerJson = capturedPlayerJson,
                capturedStreams = capturedStreams,
                targetFolderLabel = targetFolderLabel,
                customTreeUriSnapshot = customUri
            ),
            key = key
        )
        return true
    }

    fun enqueueYouTubePlaylist(
        entries: List<YouTubePlaylistEntry>,
        qualityLabel: String,
        preferencesOverride: UserPreferences? = null
    ): Int {
        ensureInitialized()
        if (preferencesOverride != null) latestPreferences = preferencesOverride
        var queuedCount = 0
        for (entry in entries) {
            val normalizedUrl = VideoDownloadManager.normalizeYouTubeUrl(entry.watchUrl)
            if (!VideoDownloadManager.isValidHttpUrl(normalizedUrl)) continue
            val added = enqueueYouTube(
                url = normalizedUrl,
                qualityLabel = qualityLabel,
                titleHint = entry.title.takeIf { it.isNotBlank() } ?: "Playlist Video (${entry.videoId})",
                idPrefix = "ytpl_${queuedCount}"
            )
            if (added) queuedCount++
        }
        emitToast(
            if (queuedCount > 0) {
                "Queued $queuedCount playlist item(s) ($qualityLabel)"
            } else {
                "Playlist items are already in Downloads queue"
            }
        )
        return queuedCount
    }

    fun cancelDownload(downloadId: String) {
        ensureInitialized()
        val runningJob = synchronized(queueLock) {
            pendingDownloadQueue.removeAll { it.id == downloadId }
            activeDownloadJobs.remove(downloadId)
        }
        runningJob?.cancel()
        removeActiveDownload(downloadId)
        _snapshot.update { state ->
            if (state.lastDialogDownloadId == downloadId) {
                state.copy(
                    dialogProgress = null,
                    dialogStatusMessage = null,
                    dialogErrorMessage = null
                )
            } else {
                state
            }
        }
        scheduleDownloadQueue()
        emitToast("Download cancelled")
    }

    fun pauseDownload(downloadId: String) {
        ensureInitialized()
        val runningJob = synchronized(queueLock) {
            if (!downloadTasksById.containsKey(downloadId)) return
            failedDownloadIds.remove(downloadId)
            pausedDownloadIds.add(downloadId)
            pendingDownloadQueue.removeAll { it.id == downloadId }
            activeDownloadJobs.remove(downloadId)
        }
        runningJob?.cancel()
        _snapshot.update { state ->
            state.copy(
                activeDownloads = state.activeDownloads.map { item ->
                    if (item.id == downloadId) {
                        item.copy(
                            isQueued = false,
                            isWaitingNetwork = false,
                            isPaused = true,
                            isFailed = false,
                            speedBytesPerSec = 0L,
                            statusText = "Paused"
                        )
                    } else {
                        item
                    }
                }
            )
        }
        persistCurrentQueueState()
        scheduleDownloadQueue()
        emitToast("Download paused")
    }

    fun resumeDownload(downloadId: String) {
        ensureInitialized()
        val task = synchronized(queueLock) {
            pausedDownloadIds.remove(downloadId)
            failedDownloadIds.remove(downloadId)
            val existing = downloadTasksById[downloadId] ?: return
            activeDownloadKeysById[downloadId] = "${existing.url}|${existing.qualityLabel}"
            if (!activeDownloadJobs.containsKey(downloadId) && pendingDownloadQueue.none { it.id == downloadId }) {
                pendingDownloadQueue.addLast(existing)
            }
            existing
        }
        _snapshot.update { state ->
            state.copy(
                activeDownloads = state.activeDownloads.map { item ->
                    if (item.id == downloadId) {
                        item.copy(
                            isQueued = true,
                            isWaitingNetwork = false,
                            isPaused = false,
                            isFailed = false,
                            statusText = "Queued..."
                        )
                    } else {
                        item
                    }
                }
            )
        }
        if (task is QueuedDownloadTask.YouTube) {
            VideoDownloadManager.invalidateYouTubeCachesForUrl(task.url)
        }
        persistCurrentQueueState()
        BackgroundDownloadService.startIfNeeded(appContext)
        scheduleDownloadQueue()
    }

    fun retryDownload(downloadId: String) {
        ensureInitialized()
        val prevStatus = _snapshot.value.activeDownloads.firstOrNull { it.id == downloadId }?.statusText.orEmpty()
        val isHttpOrExpiredFailure = prevStatus.contains("403", ignoreCase = true) ||
            prevStatus.contains("401", ignoreCase = true) ||
            prevStatus.contains("410", ignoreCase = true) ||
            prevStatus.contains("HTTP", ignoreCase = true) ||
            prevStatus.contains("expired", ignoreCase = true)
        val (runningJob, task) = synchronized(queueLock) {
            pausedDownloadIds.remove(downloadId)
            failedDownloadIds.remove(downloadId)
            pendingDownloadQueue.removeAll { it.id == downloadId }
            val j = activeDownloadJobs.remove(downloadId)
            val rawTask = downloadTasksById[downloadId]
            val t = if (rawTask is QueuedDownloadTask.YouTube && isHttpOrExpiredFailure) {
                rawTask.copy(
                    capturedPlayerJson = null,
                    capturedStreams = emptyList()
                ).also { downloadTasksById[downloadId] = it }
            } else {
                rawTask
            }
            j to t
        }
        runningJob?.cancel()
        if (task == null) return
        if (task is QueuedDownloadTask.YouTube) {
            VideoDownloadManager.invalidateYouTubeCachesForUrl(task.url)
        }
        synchronized(queueLock) {
            activeDownloadKeysById[downloadId] = "${task.url}|${task.qualityLabel}"
            pendingDownloadQueue.addLast(task)
        }
        _snapshot.update { state ->
            state.copy(
                activeDownloads = state.activeDownloads.map { item ->
                    if (item.id == downloadId) {
                        item.copy(
                            percent = 0,
                            downloadedBytes = 0L,
                            speedBytesPerSec = 0L,
                            isQueued = true,
                            isWaitingNetwork = false,
                            isPaused = false,
                            isFailed = false,
                            statusText = "Retrying..."
                        )
                    } else {
                        item
                    }
                },
                lastDialogDownloadId = downloadId,
                dialogProgress = 0,
                dialogErrorMessage = null,
                dialogStatusMessage = "Retrying (${task.qualityLabel})..."
            )
        }
        persistCurrentQueueState()
        BackgroundDownloadService.startIfNeeded(appContext)
        scheduleDownloadQueue()
    }

    fun removeCompletedDownload(downloadId: String) {
        ensureInitialized()
        _snapshot.update { state ->
            val updated = state.completedDownloads.filterNot { it.id == downloadId }
            state.copy(completedDownloads = updated)
        }
        persistCurrentQueueState()
    }

    fun clearCompletedDownloads() {
        ensureInitialized()
        _snapshot.update { state ->
            state.copy(completedDownloads = emptyList())
        }
        persistCurrentQueueState()
        emitToast("Download history cleared")
    }

    fun clearDialogFeedback() {
        _snapshot.update {
            it.copy(
                dialogProgress = null,
                dialogStatusMessage = null,
                dialogErrorMessage = null
            )
        }
    }

    fun setDialogError(message: String) {
        _snapshot.update {
            it.copy(
                dialogProgress = null,
                dialogStatusMessage = null,
                dialogErrorMessage = message
            )
        }
    }

    private fun enqueueTaskInternal(task: QueuedDownloadTask, key: String) {
        synchronized(queueLock) {
            pausedDownloadIds.remove(task.id)
            failedDownloadIds.remove(task.id)
            downloadTasksById[task.id] = task
            activeDownloadKeysById[task.id] = key
            pendingDownloadQueue.addLast(task)
        }
        val item = ActiveDownloadItem(
            id = task.id,
            title = task.title,
            url = task.url,
            qualityLabel = task.qualityLabel,
            targetFolderName = task.targetFolderLabel,
            percent = 0,
            statusText = "Queued...",
            isQueued = true,
            isWaitingNetwork = false,
            isPaused = false,
            isFailed = false
        )
        _snapshot.update { state ->
            val current = state.activeDownloads
            val idx = current.indexOfFirst { it.id == item.id }
            val updated = if (idx >= 0) {
                current.toMutableList().apply { set(idx, item) }
            } else {
                current + item
            }
            state.copy(
                activeDownloads = updated,
                lastDialogDownloadId = task.id,
                dialogProgress = 0,
                dialogErrorMessage = null,
                dialogStatusMessage = "Added to download queue (${task.qualityLabel})..."
            )
        }
        persistCurrentQueueState()
        BackgroundDownloadService.startIfNeeded(appContext)
        scheduleDownloadQueue()
    }

    private fun upsertActiveDownload(item: ActiveDownloadItem) {
        _snapshot.update { state ->
            val current = state.activeDownloads
            val idx = current.indexOfFirst { it.id == item.id }
            val updated = if (idx >= 0) {
                current.toMutableList().apply { set(idx, item) }
            } else {
                current + item
            }
            state.copy(activeDownloads = updated)
        }
    }

    private fun removeActiveDownload(downloadId: String) {
        synchronized(queueLock) {
            pendingDownloadQueue.removeAll { it.id == downloadId }
            activeDownloadJobs.remove(downloadId)
            activeDownloadKeysById.remove(downloadId)
            downloadTasksById.remove(downloadId)
            pausedDownloadIds.remove(downloadId)
            failedDownloadIds.remove(downloadId)
        }
        lastProgressPersistMs.remove(downloadId)
        _snapshot.update { state ->
            if (state.activeDownloads.none { it.id == downloadId }) {
                state
            } else {
                state.copy(activeDownloads = state.activeDownloads.filterNot { it.id == downloadId })
            }
        }
        persistCurrentQueueState()
    }

    fun scheduleDownloadQueue() {
        if (!initialized) return
        val prefs = latestPreferences
        val maxConcurrent = prefs.maxConcurrentDownloads.coerceIn(1, 6)
        val netPolicy = VideoDownloadManager.checkDownloadNetworkPolicy(
            context = appContext,
            allowWifi = prefs.allowWifiDownload,
            allowMobileData = prefs.allowMobileDataDownload
        )

        val startedIds = HashSet<String>()
        val startedJobs = ArrayList<Job>()
        val queuedSnapshot = synchronized(queueLock) {
            val finishedIds = activeDownloadJobs.entries.filter { it.value.isCompleted }.map { it.key }
            finishedIds.forEach { activeDownloadJobs.remove(it) }

            val toStart = ArrayList<QueuedDownloadTask>()
            if (netPolicy.allowed) {
                while (activeDownloadJobs.size + toStart.size < maxConcurrent && pendingDownloadQueue.isNotEmpty()) {
                    toStart.add(pendingDownloadQueue.removeFirst())
                }
            }
            for (task in toStart) {
                val job = queueScope.launch(
                    context = Dispatchers.IO,
                    start = CoroutineStart.LAZY
                ) {
                    executeQueuedDownloadTask(task)
                }
                activeDownloadJobs[task.id] = job
                startedIds.add(task.id)
                startedJobs.add(job)
            }
            pendingDownloadQueue.mapIndexed { idx, pending -> pending.id to idx + 1 }.toMap()
        }

        if (startedIds.isNotEmpty() || queuedSnapshot.isNotEmpty()) {
            _snapshot.update { state ->
                val updated = state.activeDownloads.map { item ->
                    val queuePos = queuedSnapshot[item.id]
                    when {
                        item.id in startedIds -> item.copy(
                            isQueued = false,
                            isWaitingNetwork = false,
                            isPaused = false,
                            isFailed = false,
                            statusText = "Starting..."
                        )
                        queuePos != null -> {
                            val status = if (!netPolicy.allowed) {
                                netPolicy.waitingReason ?: "Waiting for allowed network..."
                            } else {
                                "Queued (#$queuePos) • waiting for download slot..."
                            }
                            item.copy(
                                isQueued = true,
                                isWaitingNetwork = !netPolicy.allowed,
                                isPaused = false,
                                isFailed = false,
                                statusText = status
                            )
                        }
                        else -> item
                    }
                }
                val dialogWaitingMsg = if (!netPolicy.allowed && state.lastDialogDownloadId in queuedSnapshot.keys) {
                    netPolicy.waitingReason
                } else {
                    state.dialogStatusMessage
                }
                state.copy(
                    activeDownloads = updated,
                    dialogStatusMessage = dialogWaitingMsg
                )
            }
            persistCurrentQueueState()
            BackgroundDownloadService.startIfNeeded(appContext)
        }
        startedJobs.forEach { it.start() }
    }

    private suspend fun executeQueuedDownloadTask(task: QueuedDownloadTask) {
        val downloadId = task.id
        val myJob = coroutineContext[Job]
        val customTreeUri = latestPreferences.customDownloadTreeUri ?: task.customTreeUriSnapshot
        val isAudioTask = VideoDownloadManager.isMp3Quality(task.qualityLabel)
        val defaultFolder = when (task) {
            is QueuedDownloadTask.Regular -> if (isAudioTask) {
                "Music / ${VideoDownloadManager.PUBLIC_FOLDER_NAME}"
            } else {
                VideoDownloadManager.PUBLIC_FOLDER_NAME
            }
            is QueuedDownloadTask.YouTube -> if (isAudioTask) {
                "Music / ${VideoDownloadManager.YOUTUBE_PUBLIC_FOLDER_NAME}"
            } else {
                VideoDownloadManager.YOUTUBE_PUBLIC_FOLDER_NAME
            }
        }
        val effectiveFolderLabel = VideoDownloadManager.resolveEffectiveFolderLabel(
            appContext,
            customTreeUri,
            defaultFolder
        )

        try {
            val initialMsg = when (task) {
                is QueuedDownloadTask.Regular -> "Connecting..."
                is QueuedDownloadTask.YouTube -> "Extracting YouTube stream (${task.qualityLabel})..."
            }
            upsertActiveDownload(
                ActiveDownloadItem(
                    id = downloadId,
                    title = task.title,
                    url = task.url,
                    qualityLabel = task.qualityLabel,
                    targetFolderName = effectiveFolderLabel,
                    percent = 0,
                    statusText = initialMsg,
                    isQueued = false,
                    isWaitingNetwork = false,
                    isPaused = false,
                    isFailed = false
                )
            )
            _snapshot.update { state ->
                if (state.lastDialogDownloadId == downloadId) {
                    state.copy(
                        dialogProgress = 0,
                        dialogErrorMessage = null,
                        dialogStatusMessage = initialMsg
                    )
                } else {
                    state
                }
            }

            val onTaskProgress: (DownloadProgressInfo) -> Unit = { info ->
                val inactiveNow = synchronized(queueLock) {
                    downloadId in pausedDownloadIds || downloadId in failedDownloadIds
                }
                if (!inactiveNow) {
                    val statusText = VideoDownloadManager.formatProgressSummary(task.qualityLabel, info)
                    upsertActiveDownload(
                        ActiveDownloadItem(
                            id = downloadId,
                            title = task.title,
                            url = task.url,
                            qualityLabel = task.qualityLabel,
                            targetFolderName = effectiveFolderLabel,
                            percent = info.percent,
                            downloadedBytes = info.downloadedBytes,
                            totalBytes = info.totalBytes,
                            speedBytesPerSec = info.speedBytesPerSec,
                            statusText = statusText,
                            isQueued = false,
                            isWaitingNetwork = false,
                            isPaused = false,
                            isFailed = false
                        )
                    )
                    _snapshot.update { state ->
                        if (state.lastDialogDownloadId == downloadId) {
                            state.copy(
                                dialogProgress = info.percent,
                                dialogStatusMessage = statusText
                            )
                        } else {
                            state
                        }
                    }
                    persistProgressThrottled(downloadId, info.percent)
                }
            }

            val outcome = when (task) {
                is QueuedDownloadTask.Regular -> VideoDownloadManager.downloadVideo(
                    context = appContext,
                    rawUrl = task.url,
                    qualityLabel = task.qualityLabel,
                    customTreeUri = customTreeUri,
                    titleHint = task.titleHint,
                    capturedStreamUrl = task.capturedStreamUrl,
                    capturedHeaders = task.capturedHeaders,
                    onProgress = onTaskProgress
                )
                is QueuedDownloadTask.YouTube -> VideoDownloadManager.downloadYouTubeVideo(
                    context = appContext,
                    rawUrl = task.url,
                    qualityLabel = task.qualityLabel,
                    titleHint = task.titleHint,
                    capturedPlayerJson = task.capturedPlayerJson,
                    capturedStreams = task.capturedStreams,
                    customTreeUri = customTreeUri,
                    onProgress = onTaskProgress
                )
            }

            when (outcome) {
                is VideoDownloadOutcome.Success -> {
                    val sizeText = outcome.totalBytes.takeIf { it > 0L }?.let {
                        " (${VideoDownloadManager.formatBytes(it)})"
                    }.orEmpty()
                    val fallbackUri = outcome.savedMediaUri ?: outcome.savedFilePath?.let {
                        Uri.fromFile(File(it)).toString()
                    }
                    val completedEntry = CompletedDownloadItem(
                        id = downloadId,
                        title = task.title.ifBlank { outcome.savedDisplayName.substringBeforeLast('.') },
                        fileName = outcome.savedDisplayName,
                        qualityLabel = task.qualityLabel,
                        folderName = outcome.folderName,
                        mediaUri = fallbackUri,
                        filePath = outcome.savedFilePath,
                        totalBytes = outcome.totalBytes,
                        completedAtMs = System.currentTimeMillis(),
                        isAudio = isAudioTask || outcome.savedDisplayName.endsWith(".mp3", ignoreCase = true)
                    )

                    synchronized(queueLock) {
                        pendingDownloadQueue.removeAll { it.id == downloadId }
                        activeDownloadJobs.remove(downloadId)
                        activeDownloadKeysById.remove(downloadId)
                        downloadTasksById.remove(downloadId)
                        pausedDownloadIds.remove(downloadId)
                        failedDownloadIds.remove(downloadId)
                    }
                    lastProgressPersistMs.remove(downloadId)

                    _snapshot.update { state ->
                        val nextActive = state.activeDownloads.filterNot { it.id == downloadId }
                        val nextCompleted = (listOf(completedEntry) + state.completedDownloads.filterNot {
                            it.id == completedEntry.id
                        }).take(50)
                        val isDialogMatch = state.lastDialogDownloadId == downloadId
                        state.copy(
                            activeDownloads = nextActive,
                            completedDownloads = nextCompleted,
                            lastCompleted = completedEntry,
                            dialogProgress = if (isDialogMatch) null else state.dialogProgress,
                            dialogErrorMessage = if (isDialogMatch) null else state.dialogErrorMessage,
                            dialogStatusMessage = "Saved$sizeText to ${outcome.folderName}: ${outcome.savedDisplayName}",
                            lastToastMessage = "Downloaded to ${outcome.folderName}: ${outcome.savedDisplayName}",
                            toastSeq = state.toastSeq + 1L,
                            libraryRefreshSeq = state.libraryRefreshSeq + 1L
                        )
                    }
                    persistCurrentQueueState()
                }
                is VideoDownloadOutcome.Error -> {
                    val pausedNow = synchronized(queueLock) {
                        val isPaused = downloadId in pausedDownloadIds
                        if (activeDownloadJobs[downloadId] === myJob) {
                            activeDownloadJobs.remove(downloadId)
                        }
                        if (!isPaused) {
                            activeDownloadKeysById.remove(downloadId)
                            failedDownloadIds.add(downloadId)
                        }
                        isPaused
                    }
                    if (!pausedNow) {
                        upsertActiveDownload(
                            ActiveDownloadItem(
                                id = downloadId,
                                title = task.title,
                                url = task.url,
                                qualityLabel = task.qualityLabel,
                                targetFolderName = effectiveFolderLabel,
                                percent = 0,
                                statusText = outcome.message,
                                isQueued = false,
                                isWaitingNetwork = false,
                                isPaused = false,
                                isFailed = true
                            )
                        )
                        _snapshot.update { state ->
                            val isDialogMatch = state.lastDialogDownloadId == downloadId
                            state.copy(
                                dialogProgress = if (isDialogMatch) null else state.dialogProgress,
                                dialogStatusMessage = if (isDialogMatch) null else state.dialogStatusMessage,
                                dialogErrorMessage = if (isDialogMatch) outcome.message else state.dialogErrorMessage,
                                lastToastMessage = if (!isDialogMatch) outcome.message else state.lastToastMessage,
                                toastSeq = if (!isDialogMatch) state.toastSeq + 1L else state.toastSeq
                            )
                        }
                        persistCurrentQueueState()
                    }
                }
            }
        } catch (t: CancellationException) {
            throw t
        } finally {
            val shouldCleanup = synchronized(queueLock) {
                val currentJob = activeDownloadJobs[downloadId]
                if (currentJob === myJob) {
                    activeDownloadJobs.remove(downloadId)
                }
                downloadId !in pausedDownloadIds &&
                    downloadId !in failedDownloadIds &&
                    pendingDownloadQueue.none { it.id == downloadId } &&
                    (currentJob == null || currentJob === myJob)
            }
            if (shouldCleanup) {
                removeActiveDownload(downloadId)
            }
            scheduleDownloadQueue()
        }
    }

    private fun persistProgressThrottled(downloadId: String, percent: Int) {
        val now = SystemClock.elapsedRealtime()
        val prev = lastProgressPersistMs[downloadId]
        val pctChanged = prev == null || kotlin.math.abs(percent - prev.first) >= 5
        val elapsedOk = prev == null || (now - prev.second) >= 1500L
        if (pctChanged && elapsedOk) {
            lastProgressPersistMs[downloadId] = percent to now
            persistCurrentQueueState()
        }
    }

    private fun persistCurrentQueueState() {
        val snap = _snapshot.value
        val activeEntries = synchronized(queueLock) {
            snap.activeDownloads.mapNotNull { item ->
                val task = downloadTasksById[item.id] ?: return@mapNotNull null
                val status = when {
                    item.isFailed || item.id in failedDownloadIds -> PersistedDownloadStatus.FAILED
                    item.isPaused || item.id in pausedDownloadIds -> PersistedDownloadStatus.PAUSED
                    item.isWaitingNetwork -> PersistedDownloadStatus.WAITING_NETWORK
                    item.isQueued -> PersistedDownloadStatus.QUEUED
                    else -> PersistedDownloadStatus.RUNNING
                }
                PersistedActiveDownloadEntry(
                    task = task,
                    uiItem = item,
                    status = status
                )
            }
        }
        store.save(
            PersistedDownloadQueueState(
                activeEntries = activeEntries,
                completedDownloads = snap.completedDownloads
            )
        )
    }

    private fun emitToast(message: String) {
        _snapshot.update { state ->
            state.copy(
                lastToastMessage = message,
                toastSeq = state.toastSeq + 1L
            )
        }
    }

    private fun shutdownInternal(clearDisk: Boolean) {
        connectivityCallback?.let { cb ->
            val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            runCatching { cm?.unregisterNetworkCallback(cb) }
            connectivityCallback = null
        }
        prefsCollectorJob?.cancel()
        prefsCollectorJob = null
        synchronized(queueLock) {
            pendingDownloadQueue.clear()
            activeDownloadJobs.values.forEach { it.cancel() }
            activeDownloadJobs.clear()
            activeDownloadKeysById.clear()
            downloadTasksById.clear()
            pausedDownloadIds.clear()
            failedDownloadIds.clear()
            activeUiConsumers.set(0)
        }
        queueScope.cancel()
        if (clearDisk) {
            store.clear()
        }
    }

    companion object {
        private val instanceLock = Any()

        @Volatile
        private var instance: DownloadQueueController? = null

        fun getInstance(context: Context): DownloadQueueController {
            val appCtx = context.applicationContext
            val targetRoot = appCtx.filesDir.absolutePath
            val existing = instance
            if (existing != null && existing.storeRootPath == targetRoot) {
                existing.ensureInitialized()
                return existing
            }
            return synchronized(instanceLock) {
                val cur = instance
                if (cur != null && cur.storeRootPath == targetRoot) {
                    cur.ensureInitialized()
                    cur
                } else {
                    cur?.shutdownInternal(clearDisk = false)
                    DownloadQueueController(appCtx).also { created ->
                        instance = created
                        created.ensureInitialized()
                    }
                }
            }
        }

        /**
         * Simulates full OS process termination + cold reopen from persisted disk queue state.
         */
        @VisibleForTesting
        fun simulateProcessRestartForTest(context: Context): DownloadQueueController {
            val appCtx = context.applicationContext
            return synchronized(instanceLock) {
                instance?.shutdownInternal(clearDisk = false)
                instance = null
                DownloadQueueController(appCtx).also { created ->
                    instance = created
                    created.ensureInitialized()
                }
            }
        }

        @VisibleForTesting
        fun resetForTest(context: Context, clearDisk: Boolean = true) {
            synchronized(instanceLock) {
                instance?.shutdownInternal(clearDisk = clearDisk)
                instance = null
                if (clearDisk) {
                    DownloadQueueStore(context.applicationContext).clear()
                }
            }
        }
    }
}
