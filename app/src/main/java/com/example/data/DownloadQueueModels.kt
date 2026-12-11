package com.example.data

import com.example.ui.ActiveDownloadItem
import com.example.ui.CompletedDownloadItem

sealed interface QueuedDownloadTask {
    val id: String
    val title: String
    val url: String
    val qualityLabel: String
    val targetFolderLabel: String
    val customTreeUriSnapshot: String?
    val createdAtMs: Long

    data class Regular(
        override val id: String,
        override val title: String,
        override val url: String,
        override val qualityLabel: String,
        override val targetFolderLabel: String,
        override val customTreeUriSnapshot: String? = null,
        override val createdAtMs: Long = System.currentTimeMillis(),
        val titleHint: String? = null,
        val capturedStreamUrl: String? = null,
        val capturedHeaders: Map<String, String> = emptyMap()
    ) : QueuedDownloadTask

    data class YouTube(
        override val id: String,
        override val title: String,
        override val url: String,
        override val qualityLabel: String,
        val titleHint: String?,
        val capturedPlayerJson: String?,
        val capturedStreams: List<CapturedYouTubeStream>,
        override val targetFolderLabel: String,
        override val customTreeUriSnapshot: String? = null,
        override val createdAtMs: Long = System.currentTimeMillis()
    ) : QueuedDownloadTask
}

enum class PersistedDownloadStatus {
    RUNNING,
    QUEUED,
    WAITING_NETWORK,
    PAUSED,
    FAILED
}

data class PersistedActiveDownloadEntry(
    val task: QueuedDownloadTask,
    val uiItem: ActiveDownloadItem,
    val status: PersistedDownloadStatus
)

data class PersistedDownloadQueueState(
    val activeEntries: List<PersistedActiveDownloadEntry> = emptyList(),
    val completedDownloads: List<CompletedDownloadItem> = emptyList()
)

data class DownloadQueueSnapshot(
    val activeDownloads: List<ActiveDownloadItem> = emptyList(),
    val completedDownloads: List<CompletedDownloadItem> = emptyList(),
    val lastCompleted: CompletedDownloadItem? = null,
    val lastDialogDownloadId: String? = null,
    val dialogProgress: Int? = null,
    val dialogStatusMessage: String? = null,
    val dialogErrorMessage: String? = null,
    val lastToastMessage: String? = null,
    val toastSeq: Long = 0L,
    val libraryRefreshSeq: Long = 0L
) {
    val hasRunningOrQueuedWork: Boolean
        get() = activeDownloads.any { !it.isPaused && !it.isFailed }
}
