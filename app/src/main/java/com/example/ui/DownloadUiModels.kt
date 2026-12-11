package com.example.ui

import androidx.compose.runtime.Immutable

@Immutable
data class ActiveDownloadItem(
    val id: String,
    val title: String,
    val url: String,
    val qualityLabel: String,
    val targetFolderName: String,
    val percent: Int = 0,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = -1L,
    val speedBytesPerSec: Long = 0L,
    val statusText: String = "Starting...",
    val isQueued: Boolean = false,
    val isWaitingNetwork: Boolean = false,
    val isPaused: Boolean = false,
    val isFailed: Boolean = false
)

@Immutable
data class CompletedDownloadItem(
    val id: String,
    val title: String,
    val fileName: String,
    val qualityLabel: String,
    val folderName: String,
    val mediaUri: String? = null,
    val filePath: String? = null,
    val totalBytes: Long = 0L,
    val completedAtMs: Long = System.currentTimeMillis(),
    val isAudio: Boolean = false
)
