package com.example.data

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.webkit.CookieManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.ByteBuffer
import kotlin.math.abs

sealed interface VideoDownloadOutcome {
    data class Success(
        val savedDisplayName: String,
        val folderName: String = VideoDownloadManager.PUBLIC_FOLDER_NAME,
        val savedMediaUri: String? = null,
        val savedFilePath: String? = null,
        val totalBytes: Long = 0L
    ) : VideoDownloadOutcome

    data class Error(val message: String) : VideoDownloadOutcome
}

data class DownloadProgressInfo(
    val percent: Int,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = -1L,
    val speedBytesPerSec: Long = 0L,
    val phaseLabel: String? = null
)

data class CapturedYouTubeStream(
    val url: String,
    val itag: Int = 0,
    val height: Int = 0,
    val mimeType: String = "",
    val isAudio: Boolean = false,
    val contentLengthBytes: Long = -1L
)

data class YouTubeQualityOption(
    val qualityLabel: String,
    val height: Int,
    val estimatedSizeBytes: Long = -1L,
    val hasDirectAudio: Boolean = true
)

data class YouTubeQualityInspectResult(
    val videoTitle: String? = null,
    val qualities: List<YouTubeQualityOption> = emptyList(),
    val resolvedPlayerJson: String? = null,
    val errorMessage: String? = null
)

private data class SavedMediaLocation(
    val uriString: String?,
    val filePath: String?
)

internal data class ResolvedMediaStream(
    val primaryVideoUrl: String,
    val adaptiveAudioUrl: String? = null,
    val titleHint: String? = null,
    val headers: Map<String, String> = emptyMap(),
    val fallbackProgressiveUrl: String? = null,
    val fallbackHlsUrl: String? = null
)

internal data class YouTubeStreamCandidate(
    val url: String,
    val height: Int,
    val mimeType: String,
    val qualityLabel: String,
    val isProgressive: Boolean,
    val itag: Int = 0,
    val contentLengthBytes: Long = -1L
)

private data class YouTubePageConfig(
    val apiKey: String? = null,
    val visitorData: String? = null,
    val jsUrl: String? = null,
    val sts: String? = null,
    val html: String = "",
    val htmlTitle: String? = null
)

private data class HlsVariant(
    val url: String,
    val height: Int,
    val bandwidth: Long,
    val audioGroupId: String? = null,
    val codecs: String = ""
)

object VideoDownloadManager {

    const val PUBLIC_FOLDER_NAME = "Zing Player HD"
    const val YOUTUBE_PUBLIC_FOLDER_NAME = "Zinc Player HD YouTube Video"
    private const val DOWNLOAD_CHANNEL_ID = "zing_video_downloads"
    private const val DOWNLOAD_NOTIFICATION_ID = 4207

    private const val CHROME_MOBILE_UA =
        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

    val QUALITY_OPTIONS = listOf("144p", "240p", "360p", "480p", "720p", "1080p")

    fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return "0 MB"
        val kb = bytes / 1024.0
        val mb = kb / 1024.0
        val gb = mb / 1024.0
        return when {
            gb >= 1.0 -> String.format(java.util.Locale.US, "%.2f GB", gb)
            mb >= 1.0 -> String.format(java.util.Locale.US, "%.1f MB", mb)
            else -> "${kb.toInt().coerceAtLeast(1)} KB"
        }
    }

    fun formatSpeed(bytesPerSec: Long): String {
        if (bytesPerSec <= 0L) return ""
        val kb = bytesPerSec / 1024.0
        val mb = kb / 1024.0
        return when {
            mb >= 1.0 -> String.format(java.util.Locale.US, "%.1f MB/s", mb)
            else -> "${kb.toInt().coerceAtLeast(1)} KB/s"
        }
    }

    fun formatProgressSummary(qualityLabel: String, info: DownloadProgressInfo): String {
        if (!info.phaseLabel.isNullOrBlank()) {
            return info.phaseLabel
        }
        val sizePart = when {
            info.totalBytes > 0L && info.downloadedBytes > 0L ->
                "${formatBytes(info.downloadedBytes)} / ${formatBytes(info.totalBytes)}"
            info.downloadedBytes > 0L ->
                formatBytes(info.downloadedBytes)
            else -> null
        }
        val speedPart = formatSpeed(info.speedBytesPerSec).takeIf { it.isNotBlank() }
        val details = listOfNotNull(sizePart, speedPart).joinToString(" • ")
        return if (details.isNotEmpty()) {
            "Downloading ($qualityLabel) ${info.percent}% • $details"
        } else {
            "Downloading ($qualityLabel)... ${info.percent}%"
        }
    }

    fun isValidHttpUrl(rawUrl: String): Boolean {
        val trimmed = extractFirstUrl(rawUrl) ?: return false
        return runCatching {
            val uri = URL(trimmed)
            (uri.protocol.equals("http", ignoreCase = true) ||
                uri.protocol.equals("https", ignoreCase = true)) &&
                !uri.host.isNullOrBlank()
        }.getOrDefault(false)
    }

    /**
     * Extracts the first http/https URL if the user pasted or shared text containing a title + link.
     */
    fun extractFirstUrl(rawInput: String): String? {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return null
        val match = Regex("""https?://[^\s"'<>]+""", RegexOption.IGNORE_CASE).find(trimmed)
        return match?.value?.trimEnd('.', ',', ';', ')') ?: trimmed
    }

    fun targetHeightForQuality(qualityLabel: String): Int =
        Regex("""(\d{3,4})""").find(qualityLabel)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 720

    fun normalizeYouTubeUrl(rawUrl: String): String {
        val clean = extractFirstUrl(rawUrl) ?: return rawUrl.trim()
        val parsed = runCatching { URL(clean) }.getOrNull() ?: return clean
        val host = parsed.host.lowercase()
        val isYt = host == "youtube.com" ||
            host.endsWith(".youtube.com") ||
            host == "youtu.be" ||
            host.endsWith(".youtu.be") ||
            host.contains("youtube-nocookie.com")
        if (!isYt) return clean
        val pathAndQuery = buildString {
            append(parsed.path.ifEmpty { "/" })
            if (!parsed.query.isNullOrBlank()) {
                append('?').append(parsed.query)
            }
        }
        return "https://${parsed.host}$pathAndQuery"
    }

    fun isYouTubeUrl(url: String): Boolean {
        if (extractYouTubeVideoId(url) != null) return true
        val clean = extractFirstUrl(url) ?: return false
        val host = runCatching { URL(clean).host.lowercase() }.getOrDefault("")
        return host == "youtube.com" ||
            host.endsWith(".youtube.com") ||
            host == "youtu.be" ||
            host.endsWith(".youtu.be") ||
            host.contains("youtube-nocookie.com")
    }

    fun isTikTokUrl(url: String): Boolean {
        val host = runCatching { URL(url).host.lowercase() }.getOrDefault("")
        return host.contains("tiktok.com") || host.contains("douyin.com")
    }

    /**
     * Extracts an 11-character YouTube video ID from standard watch URLs, Shorts URLs,
     * youtu.be short links, mobile URLs, or embed/live URLs.
     */
    fun extractYouTubeVideoId(rawUrl: String): String? {
        val clean = extractFirstUrl(rawUrl) ?: return null
        val parsed = runCatching { URL(clean) }.getOrNull() ?: return null
        val host = parsed.host.lowercase()
        if (!host.contains("youtube.com") && !host.contains("youtu.be") && !host.contains("youtube-nocookie.com")) {
            return null
        }

        if (host.contains("youtu.be")) {
            val seg = parsed.path.trim('/').substringBefore('/')
            if (seg.matches(Regex("[A-Za-z0-9_-]{11}"))) return seg
        }

        val query = parsed.query.orEmpty()
        if (query.isNotBlank()) {
            for (pair in query.split('&')) {
                val eq = pair.indexOf('=')
                if (eq > 0 && pair.substring(0, eq) == "v") {
                    val v = pair.substring(eq + 1).take(11)
                    if (v.matches(Regex("[A-Za-z0-9_-]{11}"))) return v
                }
            }
        }

        val pathMatch = Regex("""/(?:shorts|embed|live|v)/([A-Za-z0-9_-]{11})""").find(parsed.path)
        return pathMatch?.groupValues?.getOrNull(1)
    }

    /**
     * Ensures a public "Movies/<folderName>" folder exists on device storage so Gallery,
     * File Manager, and Zing Player HD can discover downloaded videos cleanly.
     */
    fun ensurePublicDownloadFolder(
        context: Context,
        folderName: String = PUBLIC_FOLDER_NAME
    ): File? {
        return runCatching {
            @Suppress("DEPRECATION")
            val moviesRoot = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES)
                ?: context.getExternalFilesDir(Environment.DIRECTORY_MOVIES)
                ?: context.filesDir
            File(moviesRoot, folderName).apply {
                if (!exists()) mkdirs()
            }
        }.getOrNull()
    }

    /**
     * Top "Video Downloader" flow strictly for TikTok and non-YouTube video links.
     * Saves files into "Movies/Zing Player HD". Rejects YouTube links cleanly.
     */
    suspend fun downloadVideo(
        context: Context,
        rawUrl: String,
        qualityLabel: String,
        onProgress: (DownloadProgressInfo) -> Unit
    ): VideoDownloadOutcome = withContext(Dispatchers.IO) {
        val cleanUrl = extractFirstUrl(rawUrl)
        if (cleanUrl == null || !isValidHttpUrl(cleanUrl)) {
            return@withContext VideoDownloadOutcome.Error(
                "Please enter a valid video URL starting with https:// or http://"
            )
        }

        if (isYouTubeUrl(cleanUrl)) {
            return@withContext VideoDownloadOutcome.Error(
                "YouTube links must be downloaded inside ⋮ → YouTube (saved to Movies / $YOUTUBE_PUBLIC_FOLDER_NAME)."
            )
        }

        ensureNotificationChannel(context)
        postProgressNotification(
            context = context,
            title = "Zing Player HD Download",
            text = "Resolving stream ($qualityLabel)...",
            progress = 0,
            ongoing = true
        )

        try {
            val resolved = resolveNonYouTubeMediaStream(context, cleanUrl, qualityLabel)
                ?: run {
                    val msg = "Unable to extract a direct downloadable video stream from this page."
                    postCompletionNotification(context, "Download Failed", msg)
                    return@withContext VideoDownloadOutcome.Error(msg)
                }

            executeResolvedDownload(
                context = context,
                resolved = resolved,
                qualityLabel = qualityLabel,
                targetFolderName = PUBLIC_FOLDER_NAME,
                onProgress = onProgress
            )
        } catch (t: Throwable) {
            val msg = t.localizedMessage?.takeIf { it.isNotBlank() }
                ?: "Network error while downloading video. Please check your connection."
            postCompletionNotification(context, "Download Failed", msg)
            VideoDownloadOutcome.Error(msg)
        }
    }

    /**
     * Dedicated In-App YouTube Download flow.
     * Extracts real YouTube video streams via InnerTube clients, watch-page JSON + signatureCipher deciphering,
     * HLS playlists, and WebView-captured streams, saving ONLY to "Movies/Zinc Player HD YouTube Video".
     */
    suspend fun downloadYouTubeVideo(
        context: Context,
        rawUrl: String,
        qualityLabel: String,
        titleHint: String? = null,
        capturedPlayerJson: String? = null,
        capturedStreams: List<CapturedYouTubeStream> = emptyList(),
        onProgress: (DownloadProgressInfo) -> Unit
    ): VideoDownloadOutcome = withContext(Dispatchers.IO) {
        val cleanUrl = extractFirstUrl(rawUrl)?.let { normalizeYouTubeUrl(it) }
        if (cleanUrl == null || !isValidHttpUrl(cleanUrl)) {
            return@withContext VideoDownloadOutcome.Error(
                "No valid YouTube video URL detected for this page."
            )
        }

        val notifId = notificationIdFor(cleanUrl)
        ensureNotificationChannel(context)
        postProgressNotification(
            context = context,
            notificationId = notifId,
            title = "YouTube Video Download",
            text = "Extracting YouTube stream ($qualityLabel)...",
            progress = 0,
            ongoing = true
        )

        try {
            val videoId = extractYouTubeVideoId(cleanUrl)
            val resolved = resolveYouTubeStream(
                context = context,
                videoId = videoId,
                pageUrl = cleanUrl,
                qualityLabel = qualityLabel,
                titleHint = titleHint,
                capturedPlayerJson = capturedPlayerJson,
                capturedStreams = capturedStreams
            ) ?: run {
                val msg = "Unable to extract a playable stream from this YouTube video. Try playing a few seconds and retry."
                postCompletionNotification(context, "YouTube Download Failed", msg, notifId)
                return@withContext VideoDownloadOutcome.Error(msg)
            }

            executeResolvedDownload(
                context = context,
                resolved = resolved,
                qualityLabel = qualityLabel,
                targetFolderName = YOUTUBE_PUBLIC_FOLDER_NAME,
                notificationId = notifId,
                onProgress = onProgress
            )
        } catch (t: Throwable) {
            if (t is kotlinx.coroutines.CancellationException) throw t
            val msg = t.localizedMessage?.takeIf { it.isNotBlank() }
                ?: "Network error while downloading YouTube video."
            postCompletionNotification(context, "YouTube Download Failed", msg, notifId)
            VideoDownloadOutcome.Error(msg)
        }
    }

    private fun notificationIdFor(key: String): Int =
        DOWNLOAD_NOTIFICATION_ID + abs(key.hashCode() % 5000)

    private fun executeResolvedDownload(
        context: Context,
        resolved: ResolvedMediaStream,
        qualityLabel: String,
        targetFolderName: String,
        notificationId: Int = DOWNLOAD_NOTIFICATION_ID,
        onProgress: (DownloadProgressInfo) -> Unit
    ): VideoDownloadOutcome {
        val baseTitle = sanitizeFileTitle(resolved.titleHint)
        ensurePublicDownloadFolder(context, targetFolderName)

        var lastNotifiedPct = -1
        val reportProgress: (DownloadProgressInfo) -> Unit = { rawInfo ->
            val info = rawInfo.copy(percent = rawInfo.percent.coerceIn(0, 100))
            onProgress(info)
            if (info.percent == 100 || info.percent - lastNotifiedPct >= 5) {
                lastNotifiedPct = info.percent
                val notifText = formatProgressSummary(qualityLabel, info)
                postProgressNotification(
                    context = context,
                    notificationId = notificationId,
                    title = "${baseTitle.ifBlank { "Video" }} ($qualityLabel)",
                    text = notifText,
                    progress = info.percent,
                    ongoing = info.percent < 100
                )
            }
        }

        // Case 1: Dual adaptive MP4 video + M4A audio requiring MediaMuxer for HD & long videos
        if (!resolved.adaptiveAudioUrl.isNullOrBlank()) {
            val muxOutcome = downloadAndMuxAdaptiveMp4(
                context = context,
                videoUrl = resolved.primaryVideoUrl,
                audioUrl = resolved.adaptiveAudioUrl,
                headers = resolved.headers,
                baseTitle = baseTitle,
                qualityLabel = qualityLabel,
                targetFolderName = targetFolderName,
                onProgress = reportProgress
            )
            if (muxOutcome != null) {
                postCompletionNotification(
                    context,
                    "Download Complete ($qualityLabel)",
                    "Saved to $targetFolderName: ${muxOutcome.savedDisplayName}",
                    notificationId
                )
                return muxOutcome
            }
        }

        // Case 2: Primary progressive stream or HLS stream
        if (resolved.adaptiveAudioUrl.isNullOrBlank()) {
            if (isHlsUrl(resolved.primaryVideoUrl)) {
                val hlsOutcome = downloadHlsStreamToPublicFolder(
                    context = context,
                    masterOrMediaUrl = resolved.primaryVideoUrl,
                    headers = resolved.headers,
                    baseTitle = baseTitle,
                    qualityLabel = qualityLabel,
                    targetFolderName = targetFolderName,
                    onProgress = reportProgress
                )
                if (hlsOutcome != null) {
                    postCompletionNotification(
                        context,
                        "Download Complete ($qualityLabel)",
                        "Saved to $targetFolderName: ${hlsOutcome.savedDisplayName}",
                        notificationId
                    )
                    return hlsOutcome
                }
            } else {
                val directOutcome = downloadSingleStreamToPublicFolder(
                    context = context,
                    streamUrl = resolved.primaryVideoUrl,
                    headers = resolved.headers,
                    baseTitle = baseTitle,
                    qualityLabel = qualityLabel,
                    targetFolderName = targetFolderName,
                    notificationId = notificationId,
                    onProgress = reportProgress
                )
                if (directOutcome is VideoDownloadOutcome.Success) {
                    return directOutcome
                }
                if (resolved.fallbackProgressiveUrl == null && resolved.fallbackHlsUrl == null) {
                    return directOutcome
                }
            }
        }

        // Case 3: Fallback progressive stream when adaptive or primary failed
        val fallbackProg = resolved.fallbackProgressiveUrl
        if (!fallbackProg.isNullOrBlank() && fallbackProg != resolved.primaryVideoUrl) {
            val progOutcome = downloadSingleStreamToPublicFolder(
                context = context,
                streamUrl = fallbackProg,
                headers = resolved.headers,
                baseTitle = baseTitle,
                qualityLabel = qualityLabel,
                targetFolderName = targetFolderName,
                notificationId = notificationId,
                onProgress = reportProgress
            )
            if (progOutcome is VideoDownloadOutcome.Success) {
                return progOutcome
            }
        }

        // Case 4: Fallback HLS manifest URL
        val fallbackHls = resolved.fallbackHlsUrl
        if (!fallbackHls.isNullOrBlank()) {
            val hlsOutcome = downloadHlsStreamToPublicFolder(
                context = context,
                masterOrMediaUrl = fallbackHls,
                headers = resolved.headers,
                baseTitle = baseTitle,
                qualityLabel = qualityLabel,
                targetFolderName = targetFolderName,
                onProgress = reportProgress
            )
            if (hlsOutcome != null) {
                postCompletionNotification(
                    context,
                    "Download Complete ($qualityLabel)",
                    "Saved to $targetFolderName: ${hlsOutcome.savedDisplayName}",
                    notificationId
                )
                return hlsOutcome
            }
        }

        val msg = "Unable to download video stream cleanly. Please try another quality or retry."
        postCompletionNotification(context, "Download Failed", msg, notificationId)
        return VideoDownloadOutcome.Error(msg)
    }

    private fun downloadSingleStreamToPublicFolder(
        context: Context,
        streamUrl: String,
        headers: Map<String, String>,
        baseTitle: String,
        qualityLabel: String,
        targetFolderName: String,
        notificationId: Int = DOWNLOAD_NOTIFICATION_ID,
        onProgress: (DownloadProgressInfo) -> Unit
    ): VideoDownloadOutcome {
        val hintTotalBytes = extractClenFromUrl(streamUrl)
        val isChunkEligible = streamUrl.contains("googlevideo.com", ignoreCase = true) || hintTotalBytes > 10L * 1024L * 1024L

        if (isChunkEligible) {
            val probeMeta = probeStreamMeta(streamUrl, headers)
            val totalKnown = (probeMeta.totalBytes.takeIf { it > 0L } ?: hintTotalBytes)
            if (probeMeta.isHtmlOrJson) {
                val msg = "This link returned a web page instead of a video stream."
                postCompletionNotification(context, "Download Failed", msg, notificationId)
                return VideoDownloadOutcome.Error(msg)
            }
            if (totalKnown > 0L) {
                val ext = guessFileExtension(streamUrl, probeMeta.contentType)
                val displayName = buildDisplayName(baseTitle, qualityLabel, ext)
                var writtenBytes = 0L
                val savedLocation = saveToPublicMoviesFolder(
                    context = context,
                    folderName = targetFolderName,
                    displayName = displayName,
                    mimeType = mimeForExtension(ext)
                ) { out ->
                    writtenBytes = downloadRangeChunksToOutput(
                        url = streamUrl,
                        headers = headers,
                        knownTotalBytes = totalKnown,
                        output = out,
                        onProgress = onProgress
                    )
                }
                if (savedLocation != null && writtenBytes > 0L) {
                    val finalSize = writtenBytes.coerceAtLeast(totalKnown)
                    postCompletionNotification(
                        context,
                        "Download Complete ($qualityLabel • ${formatBytes(finalSize)})",
                        "Saved to $targetFolderName: $displayName",
                        notificationId
                    )
                    return VideoDownloadOutcome.Success(
                        savedDisplayName = displayName,
                        folderName = targetFolderName,
                        savedMediaUri = savedLocation.uriString,
                        savedFilePath = savedLocation.filePath,
                        totalBytes = finalSize
                    )
                }
            }
        }

        val connResult = openFollowingRedirects(streamUrl, headers)
        val connection = connResult.connection
            ?: run {
                val msg = "Unable to connect to video stream."
                postCompletionNotification(context, "Download Failed", msg, notificationId)
                return VideoDownloadOutcome.Error(msg)
            }

        try {
            val status = connection.responseCode
            if (status !in 200..299) {
                val msg = "Server returned HTTP $status while downloading video."
                postCompletionNotification(context, "Download Failed", msg, notificationId)
                return VideoDownloadOutcome.Error(msg)
            }

            val contentType = (connection.contentType ?: "").lowercase()
            if (contentType.contains("text/html") || contentType.contains("application/json")) {
                val msg = "This link returned a web page instead of a video stream."
                postCompletionNotification(context, "Download Failed", msg, notificationId)
                return VideoDownloadOutcome.Error(msg)
            }

            val totalBytes = connection.contentLengthLong.takeIf { it > 0L } ?: hintTotalBytes
            val ext = guessFileExtension(connection.url.toString(), contentType)
            val displayName = buildDisplayName(baseTitle, qualityLabel, ext)
            var writtenBytes = 0L

            val savedLocation = saveToPublicMoviesFolder(
                context = context,
                folderName = targetFolderName,
                displayName = displayName,
                mimeType = mimeForExtension(ext)
            ) { out ->
                writtenBytes = copyStreamWithProgress(connection, totalBytes, out, onProgress)
            }

            return if (savedLocation != null) {
                val finalSize = writtenBytes.coerceAtLeast(totalBytes.coerceAtLeast(0L))
                postCompletionNotification(
                    context,
                    "Download Complete ($qualityLabel • ${formatBytes(finalSize)})",
                    "Saved to $targetFolderName: $displayName",
                    notificationId
                )
                VideoDownloadOutcome.Success(
                    savedDisplayName = displayName,
                    folderName = targetFolderName,
                    savedMediaUri = savedLocation.uriString,
                    savedFilePath = savedLocation.filePath,
                    totalBytes = finalSize
                )
            } else {
                val msg = "Storage unavailable to save downloaded video."
                postCompletionNotification(context, "Download Failed", msg, notificationId)
                VideoDownloadOutcome.Error(msg)
            }
        } finally {
            connection.disconnect()
        }
    }

    private fun pickTempDownloadDir(context: Context): File {
        val externalTmp = runCatching {
            context.getExternalFilesDir("zing_dl_tmp")?.apply { mkdirs() }
        }.getOrNull()
        val cacheTmp = File(context.cacheDir, "zing_dl_tmp").apply { mkdirs() }
        return if (externalTmp != null && externalTmp.usableSpace > cacheTmp.usableSpace) {
            externalTmp
        } else {
            cacheTmp
        }
    }

    private fun downloadAndMuxAdaptiveMp4(
        context: Context,
        videoUrl: String,
        audioUrl: String,
        headers: Map<String, String>,
        baseTitle: String,
        qualityLabel: String,
        targetFolderName: String,
        onProgress: (DownloadProgressInfo) -> Unit
    ): VideoDownloadOutcome.Success? {
        val tempDir = pickTempDownloadDir(context)
        val stamp = System.nanoTime()
        val tempVideo = File(tempDir, "v_$stamp.mp4")
        val tempAudio = File(tempDir, "a_$stamp.m4a")
        val tempMuxed = File(tempDir, "m_$stamp.mp4")
        return try {
            var videoBytes = 0L
            val estimatedVideoTotal = extractClenFromUrl(videoUrl)
            val estimatedAudioTotal = extractClenFromUrl(audioUrl)
            val combinedHint = if (estimatedVideoTotal > 0L && estimatedAudioTotal > 0L) {
                estimatedVideoTotal + estimatedAudioTotal
            } else {
                -1L
            }

            val vOk = downloadToTempFile(videoUrl, headers, tempVideo) { info ->
                videoBytes = info.downloadedBytes
                val vTotal = info.totalBytes.takeIf { it > 0L } ?: estimatedVideoTotal
                val pct = if (vTotal > 0L) {
                    ((info.downloadedBytes * 70L) / vTotal).toInt().coerceIn(1, 70)
                } else {
                    (info.percent * 0.70f).toInt().coerceIn(1, 70)
                }
                onProgress(
                    info.copy(
                        percent = pct,
                        totalBytes = combinedHint.takeIf { it > 0L } ?: vTotal
                    )
                )
            }
            if (!vOk || tempVideo.length() <= 0L) return null

            var audioBytes = 0L
            val aOk = downloadToTempFile(audioUrl, headers, tempAudio) { info ->
                audioBytes = info.downloadedBytes
                val aTotal = info.totalBytes.takeIf { it > 0L } ?: estimatedAudioTotal
                val aPct = if (aTotal > 0L) {
                    ((info.downloadedBytes * 20L) / aTotal).toInt().coerceIn(1, 20)
                } else {
                    (info.percent * 0.20f).toInt().coerceIn(1, 20)
                }
                onProgress(
                    info.copy(
                        percent = 70 + aPct,
                        downloadedBytes = videoBytes + info.downloadedBytes,
                        totalBytes = combinedHint.takeIf { it > 0L }
                            ?: if (aTotal > 0L) videoBytes + aTotal else -1L
                    )
                )
            }
            if (!aOk || tempAudio.length() <= 0L) return null

            val totalDownloaded = (tempVideo.length() + tempAudio.length()).coerceAtLeast(videoBytes + audioBytes)
            onProgress(
                DownloadProgressInfo(
                    percent = 91,
                    downloadedBytes = totalDownloaded,
                    totalBytes = totalDownloaded,
                    phaseLabel = "Merging video & audio (${formatBytes(totalDownloaded)})..."
                )
            )
            muxMp4AndAudio(tempVideo, tempAudio, tempMuxed) { muxPct ->
                val scaled = 91 + ((muxPct * 5) / 100).coerceIn(0, 5)
                onProgress(
                    DownloadProgressInfo(
                        percent = scaled,
                        downloadedBytes = totalDownloaded,
                        totalBytes = totalDownloaded,
                        phaseLabel = "Merging video & audio ($muxPct%)..."
                    )
                )
            }
            // Free source tracks immediately before copying muxed file to MediaStore (critical for 4h+ multi-GB videos)
            runCatching { tempVideo.delete() }
            runCatching { tempAudio.delete() }

            if (!tempMuxed.exists() || tempMuxed.length() <= 0L) return null

            val finalBytes = tempMuxed.length()
            onProgress(
                DownloadProgressInfo(
                    percent = 96,
                    downloadedBytes = finalBytes,
                    totalBytes = finalBytes,
                    phaseLabel = "Saving (${formatBytes(finalBytes)})..."
                )
            )
            val displayName = buildDisplayName(baseTitle, qualityLabel, "mp4")
            val savedLocation = saveToPublicMoviesFolder(
                context = context,
                folderName = targetFolderName,
                displayName = displayName,
                mimeType = "video/mp4"
            ) { out ->
                FileInputStream(tempMuxed).use { input ->
                    val buffer = ByteArray(128 * 1024)
                    var copied = 0L
                    var lastSaveUpdateNs = System.nanoTime()
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        out.write(buffer, 0, read)
                        copied += read
                        val nowNs = System.nanoTime()
                        if (nowNs - lastSaveUpdateNs >= 500_000_000L) {
                            lastSaveUpdateNs = nowNs
                            val savePct = 96 + ((copied * 3L) / finalBytes.coerceAtLeast(1L)).toInt().coerceIn(0, 3)
                            onProgress(
                                DownloadProgressInfo(
                                    percent = savePct,
                                    downloadedBytes = finalBytes,
                                    totalBytes = finalBytes,
                                    phaseLabel = "Saving (${formatBytes(copied)} / ${formatBytes(finalBytes)})..."
                                )
                            )
                        }
                    }
                    out.flush()
                }
            }
            onProgress(DownloadProgressInfo(percent = 100, downloadedBytes = finalBytes, totalBytes = finalBytes))
            savedLocation?.let {
                VideoDownloadOutcome.Success(
                    savedDisplayName = displayName,
                    folderName = targetFolderName,
                    savedMediaUri = it.uriString,
                    savedFilePath = it.filePath,
                    totalBytes = finalBytes
                )
            }
        } catch (t: Throwable) {
            if (t is kotlinx.coroutines.CancellationException) throw t
            null
        } finally {
            runCatching { tempVideo.delete() }
            runCatching { tempAudio.delete() }
            runCatching { tempMuxed.delete() }
        }
    }

    private fun downloadHlsStreamToPublicFolder(
        context: Context,
        masterOrMediaUrl: String,
        headers: Map<String, String>,
        baseTitle: String,
        qualityLabel: String,
        targetFolderName: String,
        onProgress: (DownloadProgressInfo) -> Unit
    ): VideoDownloadOutcome.Success? {
        val playlistText = fetchTextBody(masterOrMediaUrl, headers, maxChars = 512_000)
        if (playlistText.isBlank()) return null

        val targetHeight = targetHeightForQuality(qualityLabel)
        val (videoPlaylistUrl, audioPlaylistUrl) = if (playlistText.contains("#EXT-X-STREAM-INF")) {
            selectHlsPlaylistVariants(masterOrMediaUrl, playlistText, targetHeight)
        } else {
            masterOrMediaUrl to null
        }
        if (videoPlaylistUrl.isNullOrBlank()) return null

        val mediaPlaylist = if (videoPlaylistUrl == masterOrMediaUrl) {
            playlistText
        } else {
            fetchTextBody(videoPlaylistUrl, headers, maxChars = 512_000)
        }
        if (mediaPlaylist.isBlank()) return null

        val videoSegments = parseHlsMediaSegments(videoPlaylistUrl, mediaPlaylist)
        if (videoSegments.segmentUrls.isEmpty()) return null

        val tempDir = File(context.cacheDir, "zing_dl_tmp").apply { mkdirs() }
        val isFmp4 = !videoSegments.initMapUrl.isNullOrBlank() ||
            videoSegments.segmentUrls.first().lowercase().contains(".m4s") ||
            videoSegments.segmentUrls.first().lowercase().contains(".mp4")

        val tempVideo = File(tempDir, "hls_v_${System.currentTimeMillis()}.${if (isFmp4) "mp4" else "ts"}")
        val tempAudio = File(tempDir, "hls_a_${System.currentTimeMillis()}.m4a")
        val tempMuxed = File(tempDir, "hls_m_${System.currentTimeMillis()}.mp4")

        return try {
            val audioSegments = if (!audioPlaylistUrl.isNullOrBlank()) {
                val audioText = fetchTextBody(audioPlaylistUrl, headers, maxChars = 512_000)
                if (audioText.isNotBlank()) parseHlsMediaSegments(audioPlaylistUrl, audioText) else null
            } else {
                null
            }

            val hasAudioTrack = audioSegments != null && audioSegments.segmentUrls.isNotEmpty()
            val vWeight = if (hasAudioTrack) 70f else 95f
            var vBytes = 0L

            if (!downloadHlsSegmentsToFile(videoSegments, headers, tempVideo) { pct, bytes, speed ->
                    vBytes = bytes
                    onProgress(
                        DownloadProgressInfo(
                            percent = ((pct * vWeight) / 100f).toInt().coerceIn(1, vWeight.toInt()),
                            downloadedBytes = bytes,
                            totalBytes = -1L,
                            speedBytesPerSec = speed
                        )
                    )
                }
            ) {
                return null
            }

            var finalFile = tempVideo
            var finalExt = if (isFmp4) "mp4" else "ts"
            var finalMime = if (isFmp4) "video/mp4" else "video/mp2t"

            if (isFmp4 && audioSegments != null && audioSegments.segmentUrls.isNotEmpty()) {
                val aOk = downloadHlsSegmentsToFile(audioSegments, headers, tempAudio) { pct, bytes, speed ->
                    onProgress(
                        DownloadProgressInfo(
                            percent = 70 + ((pct * 20f) / 100f).toInt().coerceIn(1, 20),
                            downloadedBytes = vBytes + bytes,
                            totalBytes = -1L,
                            speedBytesPerSec = speed
                        )
                    )
                }
                if (aOk && tempAudio.length() > 0L) {
                    runCatching {
                        muxMp4AndAudio(tempVideo, tempAudio, tempMuxed)
                        if (tempMuxed.exists() && tempMuxed.length() > 0L) {
                            finalFile = tempMuxed
                            finalExt = "mp4"
                            finalMime = "video/mp4"
                        }
                    }
                }
            }

            if (!finalFile.exists() || finalFile.length() <= 0L) return null

            val finalBytes = finalFile.length()
            onProgress(
                DownloadProgressInfo(
                    percent = 96,
                    downloadedBytes = finalBytes,
                    totalBytes = finalBytes,
                    phaseLabel = "Saving (${formatBytes(finalBytes)})..."
                )
            )
            val displayName = buildDisplayName(baseTitle, qualityLabel, finalExt)
            val savedLocation = saveToPublicMoviesFolder(
                context = context,
                folderName = targetFolderName,
                displayName = displayName,
                mimeType = finalMime
            ) { out ->
                FileInputStream(finalFile).use { input ->
                    val buf = ByteArray(32 * 1024)
                    while (true) {
                        val read = input.read(buf)
                        if (read <= 0) break
                        out.write(buf, 0, read)
                    }
                    out.flush()
                }
            }
            onProgress(DownloadProgressInfo(percent = 100, downloadedBytes = finalBytes, totalBytes = finalBytes))
            savedLocation?.let {
                VideoDownloadOutcome.Success(
                    savedDisplayName = displayName,
                    folderName = targetFolderName,
                    savedMediaUri = it.uriString,
                    savedFilePath = it.filePath,
                    totalBytes = finalBytes
                )
            }
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { tempVideo.delete() }
            runCatching { tempAudio.delete() }
            runCatching { tempMuxed.delete() }
        }
    }

    internal data class HlsMediaSegments(
        val initMapUrl: String?,
        val segmentUrls: List<String>
    )

    internal fun selectHlsPlaylistVariants(
        masterUrl: String,
        masterPlaylist: String,
        targetHeight: Int
    ): Pair<String?, String?> {
        val lines = masterPlaylist.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val audioGroups = HashMap<String, String>()
        val variants = ArrayList<HlsVariant>()

        for (i in lines.indices) {
            val line = lines[i]
            if (line.startsWith("#EXT-X-MEDIA:") && line.contains("TYPE=AUDIO")) {
                val groupId = Regex("""GROUP-ID="([^"]+)"""").find(line)?.groupValues?.getOrNull(1)
                val uri = Regex("""URI="([^"]+)"""").find(line)?.groupValues?.getOrNull(1)
                if (!groupId.isNullOrBlank() && !uri.isNullOrBlank()) {
                    val absUri = resolveRelativeUrl(masterUrl, uri)
                    if (!absUri.isNullOrBlank() && !audioGroups.containsKey(groupId)) {
                        audioGroups[groupId] = absUri
                    }
                }
            } else if (line.startsWith("#EXT-X-STREAM-INF:")) {
                val nextUriLine = lines.drop(i + 1).firstOrNull { !it.startsWith("#") } ?: continue
                val absUri = resolveRelativeUrl(masterUrl, nextUriLine) ?: continue
                val resolution = Regex("""RESOLUTION=(\d+)x(\d+)""").find(line)
                val w = resolution?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
                val h = resolution?.groupValues?.getOrNull(2)?.toIntOrNull() ?: 0
                val effectiveHeight = if (w > 0 && h > 0) minOf(w, h).takeIf { w < h } ?: h else 0
                val bw = Regex("""BANDWIDTH=(\d+)""").find(line)?.groupValues?.getOrNull(1)?.toLongOrNull() ?: 0L
                val audioGrp = Regex("""AUDIO="([^"]+)"""").find(line)?.groupValues?.getOrNull(1)
                val codecs = Regex("""CODECS="([^"]+)"""").find(line)?.groupValues?.getOrNull(1).orEmpty()
                variants.add(
                    HlsVariant(
                        url = absUri,
                        height = effectiveHeight,
                        bandwidth = bw,
                        audioGroupId = audioGrp,
                        codecs = codecs
                    )
                )
            }
        }

        if (variants.isEmpty()) return null to null
        val avcPreferred = variants.filter { it.codecs.contains("avc1", ignoreCase = true) }
            .ifEmpty { variants }
        val atOrBelow = avcPreferred.filter { it.height in 1..targetHeight }
        val picked = if (atOrBelow.isNotEmpty()) {
            atOrBelow.maxWithOrNull(compareBy<HlsVariant> { it.height }.thenBy { it.bandwidth })
        } else {
            avcPreferred.minByOrNull { abs((it.height.takeIf { h -> h > 0 } ?: targetHeight) - targetHeight) }
        } ?: return null to null

        val audioUri = picked.audioGroupId?.let { audioGroups[it] }
        return picked.url to audioUri
    }

    internal fun parseHlsMediaSegments(
        playlistUrl: String,
        playlistText: String
    ): HlsMediaSegments {
        var initMap: String? = null
        val segments = ArrayList<String>()
        for (rawLine in playlistText.lines()) {
            val line = rawLine.trim()
            if (line.isEmpty()) continue
            if (line.startsWith("#EXT-X-MAP:")) {
                val uri = Regex("""URI="([^"]+)"""").find(line)?.groupValues?.getOrNull(1)
                if (!uri.isNullOrBlank()) {
                    initMap = resolveRelativeUrl(playlistUrl, uri)
                }
            } else if (!line.startsWith("#")) {
                resolveRelativeUrl(playlistUrl, line)?.let { segments.add(it) }
            }
        }
        return HlsMediaSegments(initMapUrl = initMap, segmentUrls = segments)
    }

    private fun downloadHlsSegmentsToFile(
        segments: HlsMediaSegments,
        headers: Map<String, String>,
        destFile: File,
        onSegmentProgress: (Int, Long, Long) -> Unit
    ): Boolean {
        val urls = buildList {
            if (!segments.initMapUrl.isNullOrBlank()) add(segments.initMapUrl)
            addAll(segments.segmentUrls)
        }
        if (urls.isEmpty()) return false
        return try {
            var totalDownloaded = 0L
            val startTimeNs = System.nanoTime()
            FileOutputStream(destFile).use { out ->
                val buf = ByteArray(16 * 1024)
                urls.forEachIndexed { idx, segUrl ->
                    val hop = openFollowingRedirects(segUrl, headers)
                    val conn = hop.connection ?: return false
                    try {
                        if (conn.responseCode !in 200..299) return false
                        BufferedInputStream(conn.inputStream).use { input ->
                            while (true) {
                                val read = input.read(buf)
                                if (read <= 0) break
                                out.write(buf, 0, read)
                                totalDownloaded += read
                            }
                        }
                    } finally {
                        conn.disconnect()
                    }
                    val pct = (((idx + 1) * 100f) / urls.size).toInt().coerceIn(1, 100)
                    val elapsedSec = ((System.nanoTime() - startTimeNs) / 1_000_000_000.0).coerceAtLeast(0.05)
                    val speed = (totalDownloaded / elapsedSec).toLong()
                    onSegmentProgress(pct, totalDownloaded, speed)
                }
                out.flush()
            }
            destFile.length() > 0L
        } catch (_: Throwable) {
            false
        }
    }

    private data class StreamProbeMeta(
        val totalBytes: Long = -1L,
        val contentType: String = "",
        val isHtmlOrJson: Boolean = false
    )

    private fun extractClenFromUrl(url: String): Long {
        return Regex("""[?&]clen=(\d+)""").find(url)?.groupValues?.getOrNull(1)?.toLongOrNull() ?: -1L
    }

    private fun probeStreamMeta(url: String, headers: Map<String, String>): StreamProbeMeta {
        val hintClen = extractClenFromUrl(url)
        val probeHeaders = headers + ("Range" to "bytes=0-1")
        val hop = openFollowingRedirects(url, probeHeaders)
        val conn = hop.connection ?: return StreamProbeMeta(totalBytes = hintClen)
        return try {
            val code = conn.responseCode
            val ct = (conn.contentType ?: "").lowercase()
            if (ct.contains("text/html") || ct.contains("application/json")) {
                return StreamProbeMeta(contentType = ct, isHtmlOrJson = true)
            }
            if (code !in 200..299 && code != 206) {
                return StreamProbeMeta(totalBytes = hintClen, contentType = ct)
            }
            val contentRange = conn.getHeaderField("Content-Range")
            val rangeTotal = contentRange?.substringAfterLast('/')?.toLongOrNull() ?: -1L
            val fullLen = if (rangeTotal > 0L) rangeTotal else conn.contentLengthLong.takeIf { it > 0L } ?: hintClen
            StreamProbeMeta(totalBytes = fullLen, contentType = ct)
        } finally {
            conn.disconnect()
        }
    }

    private fun downloadRangeChunksToOutput(
        url: String,
        headers: Map<String, String>,
        knownTotalBytes: Long,
        output: java.io.OutputStream,
        onProgress: (DownloadProgressInfo) -> Unit
    ): Long {
        val chunkSize = 8L * 1024L * 1024L // 8 MB chunks bypass YouTube ~10MB CDN throttling & handle 4h+ videos
        var offset = 0L
        var totalBytes = knownTotalBytes
        var totalDownloaded = 0L
        val buffer = ByteArray(64 * 1024)
        var windowBytes = 0L
        var windowStartNs = System.nanoTime()
        var lastSpeedBps = 0L
        var lastReportNs = windowStartNs
        var lastReportedPct = -1

        while (totalBytes <= 0L || offset < totalBytes) {
            val end = if (totalBytes > 0L) {
                minOf(offset + chunkSize - 1L, totalBytes - 1L)
            } else {
                offset + chunkSize - 1L
            }
            var chunkSucceeded = false
            var attempt = 0
            while (attempt < 5 && !chunkSucceeded) {
                attempt++
                val reqUrl = if (url.contains("googlevideo.com", ignoreCase = true) && !url.contains("range=", ignoreCase = true)) {
                    val sep = if (url.contains('?')) '&' else '?'
                    "$url${sep}range=$offset-$end"
                } else {
                    url
                }
                val chunkHeaders = if (reqUrl != url) headers else headers + ("Range" to "bytes=$offset-$end")
                val hop = openFollowingRedirects(reqUrl, chunkHeaders)
                val conn = hop.connection
                if (conn == null) {
                    if (attempt >= 5) error("Chunk connection failed at byte $offset")
                    Thread.sleep((attempt * 500L).coerceAtMost(2500L))
                    continue
                }
                try {
                    val code = conn.responseCode
                    if (code !in 200..299 && code != 206) {
                        if (code == 416 && offset > 0L) {
                            chunkSucceeded = true
                            totalBytes = offset
                            break
                        }
                        if (attempt >= 5) error("HTTP $code during chunked download at byte $offset")
                        Thread.sleep((attempt * 600L).coerceAtMost(2500L))
                        continue
                    }
                    val ct = (conn.contentType ?: "").lowercase()
                    if (ct.contains("text/html") || ct.contains("application/json")) {
                        error("Unexpected web response during stream download")
                    }
                    if (code == 206) {
                        val crTotal = conn.getHeaderField("Content-Range")
                            ?.substringAfterLast('/')
                            ?.toLongOrNull()
                        if (crTotal != null && crTotal > 0L) {
                            totalBytes = crTotal
                        }
                    } else if (code == 200 && offset == 0L && conn.contentLengthLong > 0L && reqUrl == url) {
                        // Server ignored Range and returned the full body in one shot
                        totalBytes = conn.contentLengthLong
                    }

                    var chunkBytesRead = 0L
                    val expectedChunkLen = end - offset + 1L
                    BufferedInputStream(conn.inputStream, 64 * 1024).use { input ->
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            output.write(buffer, 0, read)
                            chunkBytesRead += read
                            totalDownloaded += read
                            windowBytes += read

                            val nowNs = System.nanoTime()
                            val windowElapsedNs = nowNs - windowStartNs
                            if (windowElapsedNs >= 350_000_000L) {
                                lastSpeedBps = ((windowBytes * 1_000_000_000L) / windowElapsedNs.coerceAtLeast(1L))
                                windowBytes = 0L
                                windowStartNs = nowNs
                            }
                            val pct = if (totalBytes > 0L) {
                                ((totalDownloaded * 100L) / totalBytes).toInt().coerceIn(1, 100)
                            } else {
                                15
                            }
                            if (pct != lastReportedPct || (nowNs - lastReportNs) >= 500_000_000L) {
                                lastReportedPct = pct
                                lastReportNs = nowNs
                                onProgress(
                                    DownloadProgressInfo(
                                        percent = pct,
                                        downloadedBytes = totalDownloaded,
                                        totalBytes = totalBytes,
                                        speedBytesPerSec = lastSpeedBps
                                    )
                                )
                            }
                        }
                    }
                    offset += chunkBytesRead
                    chunkSucceeded = chunkBytesRead > 0L
                    if (!chunkSucceeded) {
                        if (chunkBytesRead == 0L && totalBytes > 0L && offset >= totalBytes) {
                            chunkSucceeded = true
                        } else if (attempt >= 5) {
                            error("Empty stream chunk at byte $offset")
                        }
                    } else if (code == 200 && reqUrl == url && (chunkBytesRead > expectedChunkLen || totalBytes == offset)) {
                        // Full stream was delivered cleanly in one 200 response
                        totalBytes = offset
                        break
                    }
                } finally {
                    conn.disconnect()
                }
            }
            if (!chunkSucceeded) error("Failed downloading chunk at byte $offset")
        }

        output.flush()
        onProgress(
            DownloadProgressInfo(
                percent = 100,
                downloadedBytes = totalDownloaded,
                totalBytes = totalBytes.takeIf { it > 0L } ?: totalDownloaded,
                speedBytesPerSec = lastSpeedBps
            )
        )
        return totalDownloaded
    }

    private fun downloadToTempFile(
        url: String,
        headers: Map<String, String>,
        dest: File,
        onProgress: (DownloadProgressInfo) -> Unit
    ): Boolean {
        val hintTotal = extractClenFromUrl(url)
        val useChunked = url.contains("googlevideo.com", ignoreCase = true) || hintTotal > 8L * 1024L * 1024L
        if (useChunked) {
            val meta = probeStreamMeta(url, headers)
            if (meta.isHtmlOrJson) return false
            val totalKnown = meta.totalBytes.takeIf { it > 0L } ?: hintTotal
            if (totalKnown > 0L) {
                val ok = runCatching {
                    FileOutputStream(dest).use { out ->
                        downloadRangeChunksToOutput(url, headers, totalKnown, out, onProgress)
                    }
                    dest.length() > 0L
                }.getOrDefault(false)
                if (ok) return true
                runCatching { dest.delete() }
            }
        }

        val connResult = openFollowingRedirects(url, headers)
        val conn = connResult.connection ?: return false
        return try {
            if (conn.responseCode !in 200..299) return false
            val ct = (conn.contentType ?: "").lowercase()
            if (ct.contains("text/html") || ct.contains("application/json")) return false
            val total = conn.contentLengthLong.takeIf { it > 0L } ?: hintTotal
            FileOutputStream(dest).use { out ->
                copyStreamWithProgress(conn, total, out, onProgress)
            }
            true
        } finally {
            conn.disconnect()
        }
    }

    private fun muxMp4AndAudio(
        videoFile: File,
        audioFile: File,
        outputFile: File,
        onMuxProgress: (Int) -> Unit = {}
    ) {
        val videoExtractor = MediaExtractor()
        val audioExtractor = MediaExtractor()
        var muxer: MediaMuxer? = null
        try {
            videoExtractor.setDataSource(videoFile.absolutePath)
            audioExtractor.setDataSource(audioFile.absolutePath)

            var vTrackSrc = -1
            var vFormat: MediaFormat? = null
            for (i in 0 until videoExtractor.trackCount) {
                val fmt = videoExtractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME) ?: ""
                if (mime.startsWith("video/")) {
                    vTrackSrc = i
                    vFormat = fmt
                    break
                }
            }

            var aTrackSrc = -1
            var aFormat: MediaFormat? = null
            for (i in 0 until audioExtractor.trackCount) {
                val fmt = audioExtractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME) ?: ""
                if (mime.startsWith("audio/")) {
                    aTrackSrc = i
                    aFormat = fmt
                    break
                }
            }

            if (vTrackSrc < 0 || vFormat == null || aTrackSrc < 0 || aFormat == null) {
                error("Missing video or audio track for muxing")
            }

            val totalDurationUs = maxOf(
                if (vFormat.containsKey(MediaFormat.KEY_DURATION)) vFormat.getLong(MediaFormat.KEY_DURATION) else 0L,
                if (aFormat.containsKey(MediaFormat.KEY_DURATION)) aFormat.getLong(MediaFormat.KEY_DURATION) else 0L
            )

            videoExtractor.selectTrack(vTrackSrc)
            audioExtractor.selectTrack(aTrackSrc)

            muxer = MediaMuxer(outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            val vTrackDst = muxer.addTrack(vFormat)
            val aTrackDst = muxer.addTrack(aFormat)
            muxer.start()

            val bufferSize = 2 * 1024 * 1024
            val buffer = ByteBuffer.allocate(bufferSize)
            val bufferInfo = MediaCodec.BufferInfo()
            var lastMuxPct = -1

            while (true) {
                val sampleSize = videoExtractor.readSampleData(buffer, 0)
                if (sampleSize < 0) break
                bufferInfo.offset = 0
                bufferInfo.size = sampleSize
                bufferInfo.presentationTimeUs = videoExtractor.sampleTime
                bufferInfo.flags = videoExtractor.sampleFlags
                muxer.writeSampleData(vTrackDst, buffer, bufferInfo)
                if (totalDurationUs > 0L) {
                    val pct = ((bufferInfo.presentationTimeUs * 75L) / totalDurationUs).toInt().coerceIn(0, 75)
                    if (pct - lastMuxPct >= 5) {
                        lastMuxPct = pct
                        onMuxProgress(pct)
                    }
                }
                videoExtractor.advance()
            }

            while (true) {
                val sampleSize = audioExtractor.readSampleData(buffer, 0)
                if (sampleSize < 0) break
                bufferInfo.offset = 0
                bufferInfo.size = sampleSize
                bufferInfo.presentationTimeUs = audioExtractor.sampleTime
                bufferInfo.flags = audioExtractor.sampleFlags
                muxer.writeSampleData(aTrackDst, buffer, bufferInfo)
                if (totalDurationUs > 0L) {
                    val pct = 75 + ((bufferInfo.presentationTimeUs * 25L) / totalDurationUs).toInt().coerceIn(0, 25)
                    if (pct - lastMuxPct >= 5) {
                        lastMuxPct = pct
                        onMuxProgress(pct)
                    }
                }
                audioExtractor.advance()
            }
            onMuxProgress(100)
        } finally {
            runCatching { muxer?.stop() }
            runCatching { muxer?.release() }
            runCatching { videoExtractor.release() }
            runCatching { audioExtractor.release() }
        }
    }

    private fun saveToPublicMoviesFolder(
        context: Context,
        folderName: String,
        displayName: String,
        mimeType: String,
        writer: (java.io.OutputStream) -> Unit
    ): SavedMediaLocation? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, displayName)
                put(MediaStore.Video.Media.MIME_TYPE, mimeType)
                put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/$folderName")
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val itemUri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                ?: return null
            try {
                resolver.openOutputStream(itemUri)?.use { out ->
                    writer(out)
                } ?: run {
                    runCatching { resolver.delete(itemUri, null, null) }
                    return null
                }
                values.clear()
                values.put(MediaStore.Video.Media.IS_PENDING, 0)
                resolver.update(itemUri, values, null, null)

                val scannedPath = queryDataPath(context, itemUri)
                if (!scannedPath.isNullOrBlank()) {
                    MediaScannerConnection.scanFile(context, arrayOf(scannedPath), arrayOf(mimeType), null)
                }
                runCatching { resolver.notifyChange(itemUri, null) }
                SavedMediaLocation(uriString = itemUri.toString(), filePath = scannedPath)
            } catch (t: Throwable) {
                runCatching { resolver.delete(itemUri, null, null) }
                throw t
            }
        } else {
            @Suppress("DEPRECATION")
            val publicDir = File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES),
                folderName
            )
            val targetDir = if (publicDir.exists() || publicDir.mkdirs()) {
                publicDir
            } else {
                File(
                    context.getExternalFilesDir(Environment.DIRECTORY_MOVIES) ?: context.filesDir,
                    folderName
                ).apply { mkdirs() }
            }
            val outFile = File(targetDir, displayName)
            FileOutputStream(outFile).use { out ->
                writer(out)
            }
            MediaScannerConnection.scanFile(context, arrayOf(outFile.absolutePath), arrayOf(mimeType), null)
            SavedMediaLocation(uriString = Uri.fromFile(outFile).toString(), filePath = outFile.absolutePath)
        }
    }

    private fun queryDataPath(context: Context, uri: Uri): String? {
        return runCatching {
            @Suppress("DEPRECATION")
            val col = MediaStore.Video.Media.DATA
            context.contentResolver.query(uri, arrayOf(col), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        }.getOrNull()
    }

    private fun resolveNonYouTubeMediaStream(
        context: Context,
        inputUrl: String,
        qualityLabel: String
    ): ResolvedMediaStream? {
        val lower = inputUrl.lowercase()
        if (isDirectVideoFileUrl(lower)) {
            return ResolvedMediaStream(
                primaryVideoUrl = inputUrl,
                titleHint = guessTitleFromUrl(inputUrl),
                headers = defaultHeadersForUrl(context, inputUrl)
            )
        }

        if (isTikTokUrl(inputUrl)) {
            resolveTikTokStream(context, inputUrl, qualityLabel)?.let { return it }
        }

        val initialHeaders = defaultHeadersForUrl(context, inputUrl)
        val hopResult = openFollowingRedirects(inputUrl, initialHeaders)
        val finalUrl = hopResult.finalUrl ?: inputUrl
        val conn = hopResult.connection

        if (isYouTubeUrl(finalUrl)) {
            runCatching { conn?.disconnect() }
            return null
        }

        if (conn != null) {
            try {
                val contentType = (conn.contentType ?: "").lowercase()
                if (contentType.startsWith("video/") || contentType.contains("application/octet-stream")) {
                    return ResolvedMediaStream(
                        primaryVideoUrl = conn.url.toString(),
                        titleHint = guessTitleFromUrl(conn.url.toString()),
                        headers = hopResult.forwardHeaders
                    )
                }

                if (isTikTokUrl(finalUrl)) {
                    val html = readTruncatedBody(conn)
                    val title = extractHtmlTitle(html)
                    extractTikTokStreamFromHtml(html, qualityLabel)?.let { streamUrl ->
                        return ResolvedMediaStream(
                            primaryVideoUrl = streamUrl,
                            titleHint = title,
                            headers = mapOf(
                                "User-Agent" to CHROME_MOBILE_UA,
                                "Referer" to "https://www.tiktok.com/",
                                "Cookie" to hopResult.cookieHeader
                            ).filterValues { it.isNotBlank() }
                        )
                    }
                    resolveTikTokViaApi(finalUrl, qualityLabel)?.let { return it }
                }

                if (contentType.contains("text/html") || contentType.isBlank()) {
                    val html = readTruncatedBody(conn)
                    val title = extractHtmlTitle(html)
                    extractMetaRefreshUrl(html, finalUrl)?.let { metaTarget ->
                        if (metaTarget != finalUrl && !isYouTubeUrl(metaTarget)) {
                            resolveNonYouTubeMediaStream(context, metaTarget, qualityLabel)?.let { return it }
                        }
                    }
                    extractVideoUrlFromHtml(html, qualityLabel)?.let { extracted ->
                        return ResolvedMediaStream(
                            primaryVideoUrl = extracted,
                            titleHint = title,
                            headers = hopResult.forwardHeaders + ("Referer" to finalUrl)
                        )
                    }
                }
            } finally {
                runCatching { conn.disconnect() }
            }
        } else if (isTikTokUrl(finalUrl)) {
            resolveTikTokViaApi(finalUrl, qualityLabel)?.let { return it }
        }

        return null
    }

    private fun resolveTikTokStream(
        context: Context,
        rawUrl: String,
        qualityLabel: String
    ): ResolvedMediaStream? {
        val headers = defaultHeadersForUrl(context, rawUrl) + mapOf(
            "Referer" to "https://www.tiktok.com/",
            "Accept" to "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8"
        )
        val hop = openFollowingRedirects(rawUrl, headers)
        val finalUrl = hop.finalUrl ?: rawUrl
        val conn = hop.connection
        if (conn != null) {
            try {
                val ct = (conn.contentType ?: "").lowercase()
                if (ct.startsWith("video/") || ct.contains("application/octet-stream")) {
                    return ResolvedMediaStream(
                        primaryVideoUrl = conn.url.toString(),
                        headers = hop.forwardHeaders
                    )
                }
                val html = readTruncatedBody(conn)
                val title = extractHtmlTitle(html)
                val extracted = extractTikTokStreamFromHtml(html, qualityLabel)
                if (!extracted.isNullOrBlank()) {
                    return ResolvedMediaStream(
                        primaryVideoUrl = extracted,
                        titleHint = title,
                        headers = mapOf(
                            "User-Agent" to CHROME_MOBILE_UA,
                            "Referer" to finalUrl,
                            "Cookie" to hop.cookieHeader
                        ).filterValues { it.isNotBlank() }
                    )
                }
            } finally {
                runCatching { conn.disconnect() }
            }
        }
        return resolveTikTokViaApi(finalUrl, qualityLabel)
            ?: if (finalUrl != rawUrl) resolveTikTokViaApi(rawUrl, qualityLabel) else null
    }

    private fun resolveTikTokViaApi(videoUrl: String, qualityLabel: String): ResolvedMediaStream? {
        return runCatching {
            val encoded = URLEncoder.encode(videoUrl, "UTF-8")
            val apiUrl = "https://www.tikwm.com/api/?url=$encoded&hd=1"
            val conn = (URL(apiUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 20_000
                setRequestProperty("User-Agent", CHROME_MOBILE_UA)
                setRequestProperty("Accept", "application/json")
            }
            try {
                if (conn.responseCode !in 200..299) return@runCatching null
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                parseTikWmJsonResponse(body, qualityLabel)
            } finally {
                conn.disconnect()
            }
        }.getOrNull()
    }

    internal fun parseTikWmJsonResponse(jsonText: String, qualityLabel: String = "720p"): ResolvedMediaStream? {
        return runCatching {
            val root = JSONObject(jsonText)
            val data = root.optJSONObject("data") ?: return@runCatching null
            val preferHd = targetHeightForQuality(qualityLabel) >= 480
            val candidates = if (preferHd) {
                listOf("hdplay", "play", "wmplay")
            } else {
                listOf("play", "wmplay", "hdplay")
            }
            val rawStream = candidates.firstNotNullOfOrNull { key ->
                data.optString(key).takeIf { it.isNotBlank() }
            } ?: return@runCatching null

            val resolvedUrl = if (rawStream.startsWith("http", ignoreCase = true)) {
                rawStream
            } else {
                URL(URL("https://www.tikwm.com"), rawStream).toString()
            }
            if (!isValidHttpUrl(resolvedUrl)) return@runCatching null
            val title = data.optString("title").takeIf { it.isNotBlank() }
            ResolvedMediaStream(
                primaryVideoUrl = resolvedUrl,
                titleHint = title,
                headers = mapOf(
                    "User-Agent" to CHROME_MOBILE_UA,
                    "Referer" to "https://www.tikwm.com/"
                )
            )
        }.getOrNull()
    }

    internal fun extractTikTokStreamFromHtml(html: String, qualityLabel: String = "720p"): String? {
        if (html.isBlank()) return null
        val preferHd = targetHeightForQuality(qualityLabel) >= 480
        val regexes = buildList {
            if (preferHd) {
                add(Regex(""""downloadAddr"\s*:\s*"(https?:\\?/\\?/[^"]+)""""))
                add(Regex(""""playAddr"\s*:\s*"(https?:\\?/\\?/[^"]+)""""))
            } else {
                add(Regex(""""playAddr"\s*:\s*"(https?:\\?/\\?/[^"]+)""""))
                add(Regex(""""downloadAddr"\s*:\s*"(https?:\\?/\\?/[^"]+)""""))
            }
            add(Regex(""""PlayUrl"\s*:\s*"(https?:\\?/\\?/[^"]+)""""))
            add(Regex(""""UrlList"\s*:\s*\[\s*"(https?:\\?/\\?/[^"]+)""""))
        }
        for (regex in regexes) {
            val raw = regex.find(html)?.groupValues?.getOrNull(1) ?: continue
            val clean = unescapeJsonUrl(raw)
            if (isValidHttpUrl(clean) && !clean.contains(".js") && !clean.contains(".css")) {
                return clean
            }
        }
        return extractVideoUrlFromHtml(html, qualityLabel)
    }

    suspend fun inspectAvailableYouTubeMp4Qualities(
        context: Context,
        rawUrl: String,
        titleHint: String? = null,
        capturedPlayerJson: String? = null,
        capturedStreams: List<CapturedYouTubeStream> = emptyList()
    ): YouTubeQualityInspectResult = withContext(Dispatchers.IO) {
        val cleanUrl = extractFirstUrl(rawUrl)?.let { normalizeYouTubeUrl(it) }
            ?: return@withContext YouTubeQualityInspectResult(
                errorMessage = "Open a YouTube video first to detect downloadable qualities."
            )
        val videoId = extractYouTubeVideoId(cleanUrl)
            ?: return@withContext YouTubeQualityInspectResult(
                errorMessage = "Open a YouTube video page first to see its downloadable MP4 qualities."
            )

        // 1. Live WebView playerResponse JSON matching the current videoId
        if (!capturedPlayerJson.isNullOrBlank()) {
            val jsonVideoId = runCatching {
                JSONObject(capturedPlayerJson).optJSONObject("videoDetails")?.optString("videoId")
            }.getOrNull()
            if (jsonVideoId.isNullOrBlank() || jsonVideoId == videoId) {
                val parsed = parseAvailableYouTubeMp4Qualities(capturedPlayerJson)
                if (parsed.isNotEmpty()) {
                    val title = runCatching {
                        JSONObject(capturedPlayerJson).optJSONObject("videoDetails")?.optString("title")
                    }.getOrNull()?.takeIf { it.isNotBlank() } ?: titleHint
                    return@withContext YouTubeQualityInspectResult(
                        videoTitle = title,
                        qualities = parsed,
                        resolvedPlayerJson = capturedPlayerJson
                    )
                }
            }
        }

        val cookieHeader = readWebViewCookies(cleanUrl).ifBlank {
            readWebViewCookies("https://m.youtube.com")
        }.ifBlank {
            readWebViewCookies("https://www.youtube.com")
        }
        val pageConfig = fetchYouTubePageConfig(context, videoId, cookieHeader)
        val effectiveTitle = pageConfig.htmlTitle ?: titleHint
        val effectiveVisitor = pageConfig.visitorData ?: fetchYouTubeVisitorData()

        // 2. InnerTube Player API across clients (prefer fastest native + embedded responses)
        val stsBlock = if (!pageConfig.sts.isNullOrBlank()) {
            ""","playbackContext":{"contentPlaybackContext":{"html5Preference":"HTML5_PREF_WANTS","signatureTimestamp":${pageConfig.sts}}}"""
        } else {
            ""","playbackContext":{"contentPlaybackContext":{"html5Preference":"HTML5_PREF_WANTS"}}"""
        }

        val inspectClients = listOf(
            Triple(
                "28" to "1.61.48",
                "com.google.android.apps.youtube.vr.oculus/1.61.48 (Linux; U; Android 12L; Quest 3; Build/SQ3A.220605.009.A1) gzip",
                """{"context":{"client":{"clientName":"ANDROID_VR","clientVersion":"1.61.48","deviceMake":"Oculus","deviceModel":"Quest 3","androidSdkVersion":32,"osName":"Android","osVersion":"12L","hl":"en","gl":"US"}},"videoId":"$videoId","contentCheckOk":true,"racyCheckOk":true}"""
            ),
            Triple(
                "5" to "20.10.4",
                "com.google.ios.youtube/20.10.4 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X)",
                """{"context":{"client":{"clientName":"IOS","clientVersion":"20.10.4","deviceMake":"Apple","deviceModel":"iPhone16,2","osName":"iPhone","osVersion":"18.3.2.22D82","hl":"en","gl":"US"}},"videoId":"$videoId","contentCheckOk":true,"racyCheckOk":true}"""
            ),
            Triple(
                "85" to "2.0",
                CHROME_MOBILE_UA,
                """{"context":{"client":{"clientName":"TVHTML5_SIMPLY_EMBEDDED_PLAYER","clientVersion":"2.0","hl":"en","gl":"US"},"thirdParty":{"embedUrl":"https://www.youtube.com/"}},"videoId":"$videoId"$stsBlock,"contentCheckOk":true,"racyCheckOk":true}"""
            ),
            Triple(
                "2" to "2.20250312.01.00",
                CHROME_MOBILE_UA,
                """{"context":{"client":{"clientName":"MWEB","clientVersion":"2.20250312.01.00","hl":"en","gl":"US"}},"videoId":"$videoId"$stsBlock,"contentCheckOk":true,"racyCheckOk":true}"""
            ),
            Triple(
                "3" to "20.10.38",
                "com.google.android.youtube/20.10.38 (Linux; U; Android 15; Pixel 9 Pro Build/AP4A.250105.002) gzip",
                """{"context":{"client":{"clientName":"ANDROID","clientVersion":"20.10.38","androidSdkVersion":35,"hl":"en","gl":"US"}},"videoId":"$videoId","contentCheckOk":true,"racyCheckOk":true}"""
            )
        )

        for ((idVer, ua, payload) in inspectClients) {
            val useCookies = idVer.first == "85" || idVer.first == "2"
            val json = postYouTubeInnerTubePlayer(
                payloadJson = payload,
                userAgent = ua,
                apiKey = pageConfig.apiKey,
                clientNameHeader = idVer.first,
                clientVersionHeader = idVer.second,
                visitorData = effectiveVisitor,
                cookieHeader = if (useCookies) cookieHeader else ""
            ) ?: continue

            val parsed = parseAvailableYouTubeMp4Qualities(json)
            if (parsed.isNotEmpty()) {
                val jsonTitle = runCatching {
                    JSONObject(json).optJSONObject("videoDetails")?.optString("title")
                }.getOrNull()?.takeIf { it.isNotBlank() }
                return@withContext YouTubeQualityInspectResult(
                    videoTitle = jsonTitle ?: effectiveTitle,
                    qualities = parsed,
                    resolvedPlayerJson = json
                )
            }

            val hlsUrl = runCatching {
                JSONObject(json).optJSONObject("streamingData")?.optString("hlsManifestUrl")
            }.getOrNull()?.takeIf { !it.isNullOrBlank() && isValidHttpUrl(it) }
            if (!hlsUrl.isNullOrBlank()) {
                val hlsBody = fetchTextBody(hlsUrl, mapOf("User-Agent" to ua), maxChars = 128_000)
                val hlsQualities = parseHlsMasterQualities(hlsBody)
                if (hlsQualities.isNotEmpty()) {
                    return@withContext YouTubeQualityInspectResult(
                        videoTitle = effectiveTitle,
                        qualities = hlsQualities,
                        resolvedPlayerJson = json
                    )
                }
            }
        }

        // 3. Fallback to watch page HTML ytInitialPlayerResponse
        if (pageConfig.html.isNotBlank() && pageConfig.html.contains("streamingData")) {
            val markerIdx = pageConfig.html.indexOf("ytInitialPlayerResponse")
            val braceIdx = if (markerIdx >= 0) pageConfig.html.indexOf('{', markerIdx) else -1
            val jsonSlice = if (braceIdx >= 0) extractBalancedJsonObject(pageConfig.html, braceIdx) else null
            if (!jsonSlice.isNullOrBlank()) {
                val parsed = parseAvailableYouTubeMp4Qualities(jsonSlice)
                if (parsed.isNotEmpty()) {
                    return@withContext YouTubeQualityInspectResult(
                        videoTitle = effectiveTitle,
                        qualities = parsed,
                        resolvedPlayerJson = jsonSlice
                    )
                }
            }
        }

        // 4. Fallback to live captured googlevideo.com streams from playing WebView
        if (capturedStreams.isNotEmpty()) {
            val hasAudio = capturedStreams.any { it.isAudio || it.mimeType.startsWith("audio/") }
            val byHeight = LinkedHashMap<Int, YouTubeQualityOption>()
            for (stream in capturedStreams) {
                if (stream.isAudio || stream.mimeType.startsWith("audio/")) continue
                val itag = if (stream.itag > 0) stream.itag else extractItagFromUrl(stream.url)
                val mime = stream.mimeType.ifBlank { inferMimeForYouTubeItag(itag) }.lowercase()
                if (mime.isNotBlank() && !mime.contains("mp4")) continue
                val h = if (stream.height > 0) stream.height else heightForYouTubeItag(itag)
                val isProg = itag == 18 || itag == 22 || itag == 37
                if (h in 144..2160 && (isProg || hasAudio)) {
                    byHeight.putIfAbsent(
                        h,
                        YouTubeQualityOption(
                            qualityLabel = "${h}p",
                            height = h,
                            estimatedSizeBytes = stream.contentLengthBytes.takeIf { it > 0L }
                                ?: extractClenFromUrl(stream.url),
                            hasDirectAudio = isProg
                        )
                    )
                }
            }
            if (byHeight.isNotEmpty()) {
                return@withContext YouTubeQualityInspectResult(
                    videoTitle = effectiveTitle,
                    qualities = byHeight.values.sortedBy { it.height }
                )
            }
        }

        YouTubeQualityInspectResult(
            videoTitle = effectiveTitle,
            errorMessage = "Could not detect downloadable MP4 qualities for this video. Play a few seconds and tap Retry."
        )
    }

    internal fun parseAvailableYouTubeMp4Qualities(jsonText: String): List<YouTubeQualityOption> {
        return runCatching {
            val root = JSONObject(jsonText)
            val streamingData = root.optJSONObject("streamingData") ?: return@runCatching emptyList()

            val progArray = streamingData.optJSONArray("formats")
            val adaptArray = streamingData.optJSONArray("adaptiveFormats")

            // Best MP4 audio size to accurately estimate muxed adaptive MP4 file sizes
            var bestAudioSize = -1L
            var hasMp4Audio = false
            if (adaptArray != null) {
                for (i in 0 until adaptArray.length()) {
                    val obj = adaptArray.optJSONObject(i) ?: continue
                    val mime = obj.optString("mimeType").lowercase()
                    if (mime.startsWith("audio/mp4")) {
                        hasMp4Audio = true
                        val clen = obj.optString("contentLength").toLongOrNull()
                            ?: obj.optString("url").takeIf { it.isNotBlank() }?.let { extractClenFromUrl(it) }
                            ?: -1L
                        if (mime.contains("mp4a") && clen > bestAudioSize) {
                            bestAudioSize = clen
                        } else if (bestAudioSize <= 0L && clen > 0L) {
                            bestAudioSize = clen
                        }
                    }
                }
            }

            data class QualityEntry(
                val option: YouTubeQualityOption,
                val priorityScore: Int
            )

            val bestByHeight = LinkedHashMap<Int, QualityEntry>()

            fun considerArray(array: JSONArray?, isProgressive: Boolean) {
                if (array == null) return
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    val hasUrl = obj.optString("url").isNotBlank() ||
                        obj.optString("signatureCipher").isNotBlank() ||
                        obj.optString("cipher").isNotBlank()
                    if (!hasUrl) continue

                    val mime = obj.optString("mimeType").lowercase()
                    if (!mime.startsWith("video/mp4")) continue
                    if (!isProgressive && !hasMp4Audio) continue

                    val itag = obj.optInt("itag", 0)
                    val height = obj.optInt("height", 0).let { h ->
                        if (h > 0) h else Regex("""(\d{3,4})p""").find(obj.optString("qualityLabel"))
                            ?.groupValues?.getOrNull(1)?.toIntOrNull()
                            ?: heightForYouTubeItag(itag)
                    }
                    if (height <= 0) continue

                    val isAvc1 = mime.contains("avc1")
                    // Prefer avc1 over av01/mp4v for guaranteed MediaMuxer MP4 output on Android
                    val score = (if (isAvc1) 4 else 1) + (if (isProgressive) 2 else 0)
                    val rawLen = obj.optString("contentLength").toLongOrNull()
                        ?: obj.optString("url").takeIf { it.isNotBlank() }?.let { extractClenFromUrl(it) }
                        ?: -1L
                    val estTotal = when {
                        isProgressive -> rawLen
                        rawLen > 0L && bestAudioSize > 0L -> rawLen + bestAudioSize
                        else -> rawLen
                    }
                    val existing = bestByHeight[height]
                    if (existing == null || score > existing.priorityScore) {
                        bestByHeight[height] = QualityEntry(
                            option = YouTubeQualityOption(
                                qualityLabel = "${height}p",
                                height = height,
                                estimatedSizeBytes = estTotal,
                                hasDirectAudio = isProgressive
                            ),
                            priorityScore = score
                        )
                    }
                }
            }

            considerArray(progArray, isProgressive = true)
            considerArray(adaptArray, isProgressive = false)

            bestByHeight.values
                .map { it.option }
                .sortedBy { it.height }
        }.getOrDefault(emptyList())
    }

    internal fun parseHlsMasterQualities(masterPlaylist: String): List<YouTubeQualityOption> {
        if (masterPlaylist.isBlank() || !masterPlaylist.contains("#EXT-X-STREAM-INF")) return emptyList()
        val byHeight = LinkedHashMap<Int, YouTubeQualityOption>()
        for (rawLine in masterPlaylist.lines()) {
            val line = rawLine.trim()
            if (!line.startsWith("#EXT-X-STREAM-INF:")) continue
            val res = Regex("""RESOLUTION=(\d+)x(\d+)""").find(line) ?: continue
            val w = res.groupValues[1].toIntOrNull() ?: 0
            val h = res.groupValues[2].toIntOrNull() ?: 0
            val effectiveHeight = if (w > 0 && h > 0) minOf(w, h).takeIf { w < h } ?: h else 0
            if (effectiveHeight in 144..2160) {
                byHeight.putIfAbsent(
                    effectiveHeight,
                    YouTubeQualityOption(
                        qualityLabel = "${effectiveHeight}p",
                        height = effectiveHeight,
                        estimatedSizeBytes = -1L,
                        hasDirectAudio = true
                    )
                )
            }
        }
        return byHeight.values.sortedBy { it.height }
    }

    private fun resolveYouTubeStream(
        context: Context,
        videoId: String?,
        pageUrl: String,
        qualityLabel: String,
        titleHint: String?,
        capturedPlayerJson: String?,
        capturedStreams: List<CapturedYouTubeStream>
    ): ResolvedMediaStream? {
        val normalizedUrl = normalizeYouTubeUrl(pageUrl)
        val cookieHeader = readWebViewCookies(normalizedUrl).ifBlank {
            readWebViewCookies(pageUrl)
        }.ifBlank {
            readWebViewCookies("https://m.youtube.com")
        }.ifBlank {
            readWebViewCookies("https://www.youtube.com")
        }
        val webViewHeaders = buildMap {
            put("User-Agent", CHROME_MOBILE_UA)
            put("Origin", "https://m.youtube.com")
            put("Referer", normalizedUrl)
            if (cookieHeader.isNotBlank()) put("Cookie", cookieHeader)
        }

        val effectiveVideoId = videoId ?: extractYouTubeVideoId(normalizedUrl)

        // Fetch watch page config early if needed for JS deciphering + visitorData
        val pageConfig = if (!effectiveVideoId.isNullOrBlank()) {
            fetchYouTubePageConfig(context, effectiveVideoId, cookieHeader)
        } else {
            YouTubePageConfig(htmlTitle = titleHint)
        }
        val effectiveTitle = pageConfig.htmlTitle ?: titleHint
        val effectiveVisitor = pageConfig.visitorData ?: fetchYouTubeVisitorData()

        // Lazy base.js loader for signatureCipher fallback
        var cachedPlayerJs: String? = null
        var attemptedJsLoad = false
        val decipherSignature: (String) -> String? = { encryptedSig ->
            if (!attemptedJsLoad && !pageConfig.jsUrl.isNullOrBlank()) {
                attemptedJsLoad = true
                val fullJsUrl = if (pageConfig.jsUrl.startsWith("http")) {
                    pageConfig.jsUrl
                } else {
                    "https://www.youtube.com${pageConfig.jsUrl}"
                }
                cachedPlayerJs = fetchTextBody(fullJsUrl, mapOf("User-Agent" to CHROME_MOBILE_UA), maxChars = 3_500_000)
            }
            cachedPlayerJs?.let { decipherSignatureWithJs(it, encryptedSig) }
        }

        // Layer 1: Live playerResponse JSON captured straight from the playing WebView or quality inspector
        if (!capturedPlayerJson.isNullOrBlank()) {
            val jsonVideoId = runCatching {
                JSONObject(capturedPlayerJson).optJSONObject("videoDetails")?.optString("videoId")
            }.getOrNull()
            if (effectiveVideoId.isNullOrBlank() || jsonVideoId.isNullOrBlank() || jsonVideoId == effectiveVideoId) {
                val parsedLive = parseYouTubePlayerResponseJson(
                    jsonText = capturedPlayerJson,
                    qualityLabel = qualityLabel,
                    userAgent = CHROME_MOBILE_UA,
                    customHeaders = webViewHeaders,
                    signatureDecipher = decipherSignature,
                    videoTitleFallback = effectiveTitle
                )
                if (parsedLive != null) {
                    verifyAndNarrowStream(parsedLive)?.let { return it }
                }
            }
        }

        if (!effectiveVideoId.isNullOrBlank()) {
            // Layer 2: InnerTube Player API across modern native & mobile web clients
            data class InnerTubeClient(
                val clientIdNumber: String,
                val clientVersion: String,
                val userAgent: String,
                val payloadJson: String,
                val includeBrowserAuth: Boolean
            )

            val stsBlock = if (!pageConfig.sts.isNullOrBlank()) {
                ""","playbackContext":{"contentPlaybackContext":{"html5Preference":"HTML5_PREF_WANTS","signatureTimestamp":${pageConfig.sts}}}"""
            } else {
                ""","playbackContext":{"contentPlaybackContext":{"html5Preference":"HTML5_PREF_WANTS"}}"""
            }

            val clients = listOf(
                InnerTubeClient(
                    clientIdNumber = "28",
                    clientVersion = "1.61.48",
                    userAgent = "com.google.android.apps.youtube.vr.oculus/1.61.48 (Linux; U; Android 12L; Quest 3; Build/SQ3A.220605.009.A1) gzip",
                    payloadJson = """{"context":{"client":{"clientName":"ANDROID_VR","clientVersion":"1.61.48","deviceMake":"Oculus","deviceModel":"Quest 3","androidSdkVersion":32,"osName":"Android","osVersion":"12L","hl":"en","gl":"US"}},"videoId":"$effectiveVideoId","contentCheckOk":true,"racyCheckOk":true}""",
                    includeBrowserAuth = false
                ),
                InnerTubeClient(
                    clientIdNumber = "28",
                    clientVersion = "1.60.19",
                    userAgent = "com.google.android.apps.youtube.vr.oculus/1.60.19 (Linux; U; Android 12L; Quest 3; Build/SQ3A.220605.009.A1) gzip",
                    payloadJson = """{"context":{"client":{"clientName":"ANDROID_VR","clientVersion":"1.60.19","deviceMake":"Oculus","deviceModel":"Quest 3","androidSdkVersion":32,"osName":"Android","osVersion":"12L","hl":"en","gl":"US"}},"videoId":"$effectiveVideoId","contentCheckOk":true,"racyCheckOk":true}""",
                    includeBrowserAuth = false
                ),
                InnerTubeClient(
                    clientIdNumber = "5",
                    clientVersion = "20.10.4",
                    userAgent = "com.google.ios.youtube/20.10.4 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X)",
                    payloadJson = """{"context":{"client":{"clientName":"IOS","clientVersion":"20.10.4","deviceMake":"Apple","deviceModel":"iPhone16,2","osName":"iPhone","osVersion":"18.3.2.22D82","hl":"en","gl":"US"}},"videoId":"$effectiveVideoId","contentCheckOk":true,"racyCheckOk":true}""",
                    includeBrowserAuth = false
                ),
                InnerTubeClient(
                    clientIdNumber = "85",
                    clientVersion = "2.0",
                    userAgent = CHROME_MOBILE_UA,
                    payloadJson = """{"context":{"client":{"clientName":"TVHTML5_SIMPLY_EMBEDDED_PLAYER","clientVersion":"2.0","hl":"en","gl":"US"},"thirdParty":{"embedUrl":"https://www.youtube.com/"}},"videoId":"$effectiveVideoId"$stsBlock,"contentCheckOk":true,"racyCheckOk":true}""",
                    includeBrowserAuth = true
                ),
                InnerTubeClient(
                    clientIdNumber = "2",
                    clientVersion = "2.20250312.01.00",
                    userAgent = CHROME_MOBILE_UA,
                    payloadJson = """{"context":{"client":{"clientName":"MWEB","clientVersion":"2.20250312.01.00","hl":"en","gl":"US"}},"videoId":"$effectiveVideoId"$stsBlock,"contentCheckOk":true,"racyCheckOk":true}""",
                    includeBrowserAuth = true
                ),
                InnerTubeClient(
                    clientIdNumber = "3",
                    clientVersion = "20.10.38",
                    userAgent = "com.google.android.youtube/20.10.38 (Linux; U; Android 15; Pixel 9 Pro Build/AP4A.250105.002) gzip",
                    payloadJson = """{"context":{"client":{"clientName":"ANDROID","clientVersion":"20.10.38","androidSdkVersion":35,"hl":"en","gl":"US"}},"videoId":"$effectiveVideoId","contentCheckOk":true,"racyCheckOk":true}""",
                    includeBrowserAuth = false
                )
            )

            for (client in clients) {
                val json = postYouTubeInnerTubePlayer(
                    payloadJson = client.payloadJson,
                    userAgent = client.userAgent,
                    apiKey = pageConfig.apiKey,
                    clientNameHeader = client.clientIdNumber,
                    clientVersionHeader = client.clientVersion,
                    visitorData = effectiveVisitor,
                    cookieHeader = if (client.includeBrowserAuth) cookieHeader else ""
                ) ?: continue

                val streamHeaders = buildMap {
                    put("User-Agent", client.userAgent)
                    if (client.includeBrowserAuth) {
                        put("Origin", "https://www.youtube.com")
                        put("Referer", "https://www.youtube.com/")
                        if (cookieHeader.isNotBlank()) put("Cookie", cookieHeader)
                    }
                }
                val parsed = parseYouTubePlayerResponseJson(
                    jsonText = json,
                    qualityLabel = qualityLabel,
                    userAgent = client.userAgent,
                    customHeaders = streamHeaders,
                    signatureDecipher = decipherSignature,
                    videoTitleFallback = effectiveTitle
                ) ?: continue

                verifyAndNarrowStream(parsed)?.let { return it }
            }

            // Layer 3: Parse watch page HTML ytInitialPlayerResponse (supports signatureCipher + HLS)
            if (pageConfig.html.isNotBlank()) {
                extractYouTubeStreamFromHtml(
                    html = pageConfig.html,
                    qualityLabel = qualityLabel,
                    customHeaders = webViewHeaders,
                    signatureDecipher = decipherSignature,
                    videoTitleFallback = effectiveTitle
                )?.let { parsedHtml ->
                    verifyAndNarrowStream(parsedHtml)?.let { return it }
                }
            }
        }

        // Layer 4: Captured live googlevideo.com/videoplayback URLs intercepted directly from the playing WebView
        if (capturedStreams.isNotEmpty()) {
            selectFromCapturedYouTubeStreams(
                capturedStreams = capturedStreams,
                qualityLabel = qualityLabel,
                headers = webViewHeaders,
                titleHint = effectiveTitle
            )?.let { capturedResolved ->
                verifyAndNarrowStream(capturedResolved)?.let { return it }
            }
        }

        return null
    }

    private fun fetchYouTubeVisitorData(): String? {
        return runCatching {
            val conn = (URL("https://www.youtube.com/youtubei/v1/visitor_id?prettyPrint=false")
                .openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = 8_000
                readTimeout = 10_000
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                setRequestProperty("User-Agent", CHROME_MOBILE_UA)
            }
            try {
                conn.outputStream.use { out ->
                    out.write("""{"context":{"client":{"clientName":"MWEB","clientVersion":"2.20250312.01.00","hl":"en","gl":"US"}}}""".toByteArray())
                }
                if (conn.responseCode !in 200..299) return@runCatching null
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                JSONObject(body).optJSONObject("responseContext")?.optString("visitorData")
                    ?.takeIf { it.isNotBlank() }
            } finally {
                conn.disconnect()
            }
        }.getOrNull()
    }

    private fun fetchYouTubePageConfig(
        context: Context,
        videoId: String,
        cookieHeader: String
    ): YouTubePageConfig {
        val watchUrls = listOf(
            "https://www.youtube.com/watch?v=$videoId&has_verified=1&bpctr=9999999999",
            "https://m.youtube.com/watch?v=$videoId"
        )
        for (watchUrl in watchUrls) {
            val reqHeaders = buildMap {
                put("User-Agent", CHROME_MOBILE_UA)
                put("Accept-Language", "en-US,en;q=0.9")
                if (cookieHeader.isNotBlank()) put("Cookie", cookieHeader)
            }
            val html = fetchTextBody(watchUrl, reqHeaders, maxChars = 4_000_000)
            if (html.isBlank()) continue
            val apiKey = Regex(""""INNERTUBE_API_KEY"\s*:\s*"([^"]+)"""").find(html)?.groupValues?.getOrNull(1)
            val visitorData = Regex(""""VISITOR_DATA"\s*:\s*"([^"]+)"""").find(html)?.groupValues?.getOrNull(1)
            val jsUrl = Regex(""""(?:PLAYER_JS_URL|jsUrl)"\s*:\s*"([^"]+)"""").find(html)?.groupValues?.getOrNull(1)
                ?.let { unescapeJsonUrl(it) }
            val sts = Regex(""""STS"\s*:\s*(\d+)""").find(html)?.groupValues?.getOrNull(1)
            val title = extractHtmlTitle(html)
            if (html.contains("ytInitialPlayerResponse") || !apiKey.isNullOrBlank()) {
                return YouTubePageConfig(
                    apiKey = apiKey,
                    visitorData = visitorData,
                    jsUrl = jsUrl,
                    sts = sts,
                    html = html,
                    htmlTitle = title
                )
            }
        }
        return YouTubePageConfig()
    }

    private fun postYouTubeInnerTubePlayer(
        payloadJson: String,
        userAgent: String,
        apiKey: String?,
        clientNameHeader: String,
        clientVersionHeader: String,
        visitorData: String?,
        cookieHeader: String
    ): String? {
        val endpoints = buildList {
            if (!apiKey.isNullOrBlank()) {
                add("https://www.youtube.com/youtubei/v1/player?key=${URLEncoder.encode(apiKey, "UTF-8")}&prettyPrint=false")
            }
            add("https://www.youtube.com/youtubei/v1/player?prettyPrint=false")
        }
        for (endpoint in endpoints) {
            val body = runCatching {
                val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    doOutput = true
                    connectTimeout = 15_000
                    readTimeout = 25_000
                    setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                    setRequestProperty("Accept", "application/json")
                    setRequestProperty("User-Agent", userAgent)
                    setRequestProperty("X-YouTube-Client-Name", clientNameHeader)
                    setRequestProperty("X-YouTube-Client-Version", clientVersionHeader)
                    if (!visitorData.isNullOrBlank()) {
                        setRequestProperty("X-Goog-Visitor-Id", visitorData)
                    }
                    if (cookieHeader.isNotBlank()) {
                        setRequestProperty("Origin", "https://www.youtube.com")
                        setRequestProperty("Referer", "https://www.youtube.com/")
                        setRequestProperty("Cookie", cookieHeader)
                    }
                }
                try {
                    conn.outputStream.use { out ->
                        out.write(payloadJson.toByteArray(Charsets.UTF_8))
                        out.flush()
                    }
                    if (conn.responseCode !in 200..299) return@runCatching null
                    conn.inputStream.bufferedReader().use { it.readText() }
                } finally {
                    conn.disconnect()
                }
            }.getOrNull()
            if (!body.isNullOrBlank() && body.contains("streamingData")) {
                return body
            }
        }
        return null
    }

    /**
     * Verifies via a lightweight Range HTTP request that extracted CDN stream URLs actually return
     * playable bytes (HTTP 200/206) rather than 403-gated links, narrowing or falling back cleanly.
     */
    private fun verifyAndNarrowStream(candidate: ResolvedMediaStream): ResolvedMediaStream? {
        val headers = candidate.headers
        if (!candidate.adaptiveAudioUrl.isNullOrBlank()) {
            val vOk = isStreamReachable(candidate.primaryVideoUrl, headers)
            val aOk = if (vOk) isStreamReachable(candidate.adaptiveAudioUrl, headers) else false
            if (vOk && aOk) {
                return candidate
            }
        } else {
            if (isStreamReachable(candidate.primaryVideoUrl, headers)) {
                return candidate
            }
        }

        val progFallback = candidate.fallbackProgressiveUrl
        if (!progFallback.isNullOrBlank() &&
            progFallback != candidate.primaryVideoUrl &&
            isStreamReachable(progFallback, headers)
        ) {
            return candidate.copy(
                primaryVideoUrl = progFallback,
                adaptiveAudioUrl = null
            )
        }

        val hlsFallback = candidate.fallbackHlsUrl
        if (!hlsFallback.isNullOrBlank() && isHlsReachable(hlsFallback, headers)) {
            return candidate.copy(
                primaryVideoUrl = hlsFallback,
                adaptiveAudioUrl = null
            )
        }

        return null
    }

    private fun isStreamReachable(url: String, headers: Map<String, String>): Boolean {
        if (isHlsUrl(url)) return isHlsReachable(url, headers)
        if (checkRangeGet(url, headers + ("Range" to "bytes=0-1023"))) return true
        if (url.contains("googlevideo.com", ignoreCase = true) && !url.contains("range=", ignoreCase = true)) {
            val sep = if (url.contains('?')) '&' else '?'
            return checkRangeGet("${url}${sep}range=0-1023", headers)
        }
        return false
    }

    private fun checkRangeGet(url: String, headers: Map<String, String>): Boolean {
        return runCatching {
            val hop = openFollowingRedirects(url, headers)
            val conn = hop.connection ?: return@runCatching false
            try {
                val code = conn.responseCode
                if (code !in 200..299 && code != 206) return@runCatching false
                val ct = (conn.contentType ?: "").lowercase()
                if (ct.contains("text/html") || ct.contains("application/json")) return@runCatching false
                val buf = ByteArray(64)
                val read = conn.inputStream.use { it.read(buf) }
                read > 0
            } finally {
                conn.disconnect()
            }
        }.getOrDefault(false)
    }

    private fun isHlsReachable(url: String, headers: Map<String, String>): Boolean {
        return runCatching {
            val body = fetchTextBody(url, headers, maxChars = 16_384)
            body.contains("#EXTM3U")
        }.getOrDefault(false)
    }

    internal fun extractYouTubeStreamFromHtml(
        html: String,
        qualityLabel: String = "720p",
        customHeaders: Map<String, String>? = null,
        signatureDecipher: ((String) -> String?)? = null,
        videoTitleFallback: String? = null
    ): ResolvedMediaStream? {
        if (html.isBlank() || !html.contains("streamingData")) return null
        val marker = "ytInitialPlayerResponse"
        val markerIdx = html.indexOf(marker)
        if (markerIdx < 0) return null
        val braceStart = html.indexOf('{', markerIdx)
        if (braceStart < 0) return null
        val jsonSlice = extractBalancedJsonObject(html, braceStart) ?: return null
        return parseYouTubePlayerResponseJson(
            jsonText = jsonSlice,
            qualityLabel = qualityLabel,
            userAgent = CHROME_MOBILE_UA,
            customHeaders = customHeaders,
            signatureDecipher = signatureDecipher,
            videoTitleFallback = videoTitleFallback ?: extractHtmlTitle(html)
        )
    }

    internal fun parseYouTubePlayerResponseJson(
        jsonText: String,
        qualityLabel: String = "720p",
        userAgent: String = CHROME_MOBILE_UA,
        customHeaders: Map<String, String>? = null,
        signatureDecipher: ((String) -> String?)? = null,
        videoTitleFallback: String? = null
    ): ResolvedMediaStream? {
        return runCatching {
            val root = JSONObject(jsonText)
            val streamingData = root.optJSONObject("streamingData") ?: return@runCatching null
            val title = root.optJSONObject("videoDetails")?.optString("title")?.takeIf { it.isNotBlank() }
                ?: videoTitleFallback

            val progressiveFormats = collectYouTubeCandidates(
                array = streamingData.optJSONArray("formats"),
                isProgressive = true,
                signatureDecipher = signatureDecipher
            )
            val adaptiveFormats = collectYouTubeCandidates(
                array = streamingData.optJSONArray("adaptiveFormats"),
                isProgressive = false,
                signatureDecipher = signatureDecipher
            )
            val hlsManifestUrl = streamingData.optString("hlsManifestUrl")
                .takeIf { it.isNotBlank() && isValidHttpUrl(it) }

            val targetHeight = targetHeightForQuality(qualityLabel)
            val headers = customHeaders ?: mapOf(
                "User-Agent" to userAgent,
                "Origin" to "https://www.youtube.com",
                "Referer" to "https://www.youtube.com/"
            )

            val bestProgressive = pickBestVideoCandidate(progressiveFormats, targetHeight)

            val mp4Videos = adaptiveFormats.filter {
                it.mimeType.startsWith("video/mp4", ignoreCase = true)
            }
            // MediaMuxer reliably supports avc1 (H.264) across all Android API levels; prefer it over av01
            val avcVideos = mp4Videos.filter { it.mimeType.contains("avc1", ignoreCase = true) }
            val bestAdaptiveVideo = pickBestVideoCandidate(
                avcVideos.ifEmpty { mp4Videos },
                targetHeight
            )
            val bestAdaptiveAudio = adaptiveFormats
                .filter { it.mimeType.startsWith("audio/mp4", ignoreCase = true) }
                .maxByOrNull { if (it.mimeType.contains("mp4a", ignoreCase = true)) 1 else 0 }

            val progressiveHeight = bestProgressive?.height ?: 0
            val adaptiveVid = bestAdaptiveVideo
            val adaptiveAud = bestAdaptiveAudio
            val progressiveMatchesTarget = bestProgressive != null &&
                targetHeight <= progressiveHeight &&
                (adaptiveVid == null || adaptiveVid.height > targetHeight || progressiveHeight == adaptiveVid.height)

            if (!progressiveMatchesTarget &&
                adaptiveVid != null &&
                adaptiveAud != null &&
                (
                    bestProgressive == null ||
                        adaptiveVid.height in (progressiveHeight + 1)..targetHeight ||
                        (
                            targetHeight > progressiveHeight &&
                                adaptiveVid.height > progressiveHeight &&
                                abs(adaptiveVid.height - targetHeight) <
                                abs(progressiveHeight - targetHeight)
                            )
                    )
            ) {
                return@runCatching ResolvedMediaStream(
                    primaryVideoUrl = adaptiveVid.url,
                    adaptiveAudioUrl = adaptiveAud.url,
                    titleHint = title,
                    headers = headers,
                    fallbackProgressiveUrl = bestProgressive?.url,
                    fallbackHlsUrl = hlsManifestUrl
                )
            }

            if (bestProgressive != null) {
                return@runCatching ResolvedMediaStream(
                    primaryVideoUrl = bestProgressive.url,
                    titleHint = title,
                    headers = headers,
                    fallbackHlsUrl = hlsManifestUrl
                )
            }

            if (!hlsManifestUrl.isNullOrBlank()) {
                return@runCatching ResolvedMediaStream(
                    primaryVideoUrl = hlsManifestUrl,
                    titleHint = title,
                    headers = headers
                )
            }

            val anyFallback = progressiveFormats.firstOrNull() ?: bestAdaptiveVideo
            anyFallback?.let {
                ResolvedMediaStream(
                    primaryVideoUrl = it.url,
                    titleHint = title,
                    headers = headers
                )
            }
        }.getOrNull()
    }

    private fun collectYouTubeCandidates(
        array: JSONArray?,
        isProgressive: Boolean,
        signatureDecipher: ((String) -> String?)? = null
    ): List<YouTubeStreamCandidate> {
        if (array == null) return emptyList()
        val list = ArrayList<YouTubeStreamCandidate>(array.length())
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            val directUrl = obj.optString("url").takeIf { it.isNotBlank() && isValidHttpUrl(it) }
                ?: resolveSignatureCipherUrl(
                    cipherText = obj.optString("signatureCipher").ifBlank { obj.optString("cipher") },
                    signatureDecipher = signatureDecipher
                )
                ?: continue
            val mime = obj.optString("mimeType").lowercase()
            val itag = obj.optInt("itag", 0)
            val height = obj.optInt("height", 0).let { h ->
                if (h > 0) h else Regex("""(\d{3,4})p""").find(obj.optString("qualityLabel"))
                    ?.groupValues?.getOrNull(1)?.toIntOrNull()
                    ?: heightForYouTubeItag(itag)
            }
            val qLabel = obj.optString("qualityLabel")
            val clen = obj.optString("contentLength").toLongOrNull() ?: extractClenFromUrl(directUrl)
            list.add(
                YouTubeStreamCandidate(
                    url = directUrl,
                    height = height,
                    mimeType = mime,
                    qualityLabel = qLabel,
                    isProgressive = isProgressive,
                    itag = itag,
                    contentLengthBytes = clen
                )
            )
        }
        return list
    }

    internal fun resolveSignatureCipherUrl(
        cipherText: String,
        signatureDecipher: ((String) -> String?)?
    ): String? {
        if (cipherText.isBlank() || signatureDecipher == null) return null
        val params = LinkedHashMap<String, String>()
        for (pair in cipherText.split('&')) {
            val eq = pair.indexOf('=')
            if (eq > 0) {
                val key = runCatching { URLDecoder.decode(pair.substring(0, eq), "UTF-8") }.getOrDefault("")
                val value = runCatching { URLDecoder.decode(pair.substring(eq + 1), "UTF-8") }.getOrDefault("")
                if (key.isNotEmpty()) params[key] = value
            }
        }
        val baseUrl = params["url"]?.takeIf { isValidHttpUrl(it) } ?: return null
        val encryptedSig = params["s"] ?: return null
        val sigParamName = params["sp"]?.takeIf { it.isNotBlank() } ?: "signature"
        val deciphered = signatureDecipher(encryptedSig)?.takeIf { it.isNotBlank() } ?: return null
        val sep = if (baseUrl.contains('?')) '&' else '?'
        return "$baseUrl$sep$sigParamName=${URLEncoder.encode(deciphered, "UTF-8")}"
    }

    /**
     * Deciphers YouTube `signatureCipher` `s=` tokens using the player `base.js` split/join
     * decipher function and helper transformation object (reverse, splice, swap).
     */
    internal fun decipherSignatureWithJs(playerJs: String, encryptedSig: String): String? {
        if (playerJs.isBlank() || encryptedSig.isBlank()) return null

        val fnMatch = Regex(
            """=function\(([A-Za-z0-9_$]+)\)\{\1=\1\.split\(""\);([^}]+);return \1\.join\(""\)\}"""
        ).find(playerJs) ?: return null

        val bodyStatements = fnMatch.groupValues[2].split(';')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        if (bodyStatements.isEmpty()) return null

        val callRegex = Regex("""([A-Za-z0-9_$]+)(?:\.([A-Za-z0-9_$]+)|\["([^"]+)"\])\([^,)]+(?:,\s*(\d+))?\)""")
        val helperNames = bodyStatements.mapNotNull { stmt ->
            callRegex.find(stmt)?.groupValues?.getOrNull(1)
        }.distinct()
        val helperObjName = helperNames.firstOrNull() ?: return null

        val escapedHelper = Regex.escape(helperObjName)
        val helperBlockMatch = Regex(
            """var $escapedHelper=\{([\s\S]{1,1200}?)\};"""
        ).find(playerJs) ?: return null
        val helperBlock = helperBlockMatch.groupValues[1]

        val methodOps = HashMap<String, String>()
        val methodDefRegex = Regex("""([A-Za-z0-9_$]+):function\([^)]*\)\{([^}]+)\}""")
        for (m in methodDefRegex.findAll(helperBlock)) {
            val methodName = m.groupValues[1]
            val methodBody = m.groupValues[2]
            val op = when {
                methodBody.contains("reverse()") -> "REVERSE"
                methodBody.contains("splice(") -> "SPLICE"
                else -> "SWAP"
            }
            methodOps[methodName] = op
        }
        if (methodOps.isEmpty()) return null

        val chars = encryptedSig.toMutableList()
        for (stmt in bodyStatements) {
            val match = callRegex.find(stmt) ?: continue
            val methodName = match.groupValues[2].ifBlank { match.groupValues[3] }
            val arg = match.groupValues[4].toIntOrNull() ?: 0
            when (methodOps[methodName]) {
                "REVERSE" -> chars.reverse()
                "SPLICE" -> {
                    val removeCount = arg.coerceIn(0, chars.size)
                    repeat(removeCount) { if (chars.isNotEmpty()) chars.removeAt(0) }
                }
                "SWAP" -> {
                    if (chars.isNotEmpty()) {
                        val idx = ((arg % chars.size) + chars.size) % chars.size
                        val tmp = chars[0]
                        chars[0] = chars[idx]
                        chars[idx] = tmp
                    }
                }
            }
        }
        return chars.joinToString("")
    }

    internal fun selectFromCapturedYouTubeStreams(
        capturedStreams: List<CapturedYouTubeStream>,
        qualityLabel: String,
        headers: Map<String, String>,
        titleHint: String?
    ): ResolvedMediaStream? {
        if (capturedStreams.isEmpty()) return null
        val targetHeight = targetHeightForQuality(qualityLabel)
        val normalized = capturedStreams.distinctBy { it.url }.map { cap ->
            val resolvedItag = if (cap.itag > 0) cap.itag else extractItagFromUrl(cap.url)
            val resolvedMime = cap.mimeType.ifBlank { inferMimeForYouTubeItag(resolvedItag) }
            val resolvedHeight = if (cap.height > 0) cap.height else heightForYouTubeItag(resolvedItag)
            val isProg = resolvedItag == 18 || resolvedItag == 22 || resolvedItag == 37
            YouTubeStreamCandidate(
                url = cap.url,
                height = resolvedHeight,
                mimeType = resolvedMime.lowercase(),
                qualityLabel = if (resolvedHeight > 0) "${resolvedHeight}p" else qualityLabel,
                isProgressive = isProg,
                itag = resolvedItag
            )
        }

        val progressive = normalized.filter { it.isProgressive }
        val videoOnly = normalized.filter { !it.isProgressive && it.mimeType.startsWith("video/") }
        val audioOnly = normalized.filter { it.mimeType.startsWith("audio/") }

        val bestProg = pickBestVideoCandidate(progressive, targetHeight)
        val bestVid = pickBestVideoCandidate(videoOnly, targetHeight)
        val bestAud = audioOnly
            .filter { it.mimeType.contains("mp4", ignoreCase = true) }
            .maxByOrNull { if (it.itag == 140) 2 else 1 }
            ?: audioOnly.firstOrNull()

        if (bestVid != null && bestAud != null) {
            return ResolvedMediaStream(
                primaryVideoUrl = bestVid.url,
                adaptiveAudioUrl = bestAud.url,
                titleHint = titleHint,
                headers = headers,
                fallbackProgressiveUrl = bestProg?.url
            )
        }
        if (bestProg != null) {
            return ResolvedMediaStream(
                primaryVideoUrl = bestProg.url,
                titleHint = titleHint,
                headers = headers
            )
        }
        return null
    }

    fun normalizeCapturedPlaybackUrl(rawUrl: String): CapturedYouTubeStream? {
        val parsed = runCatching { URL(rawUrl) }.getOrNull() ?: return null
        val host = parsed.host.lowercase()
        if (!host.contains("googlevideo.com") || !parsed.path.contains("/videoplayback")) {
            return null
        }
        val query = parsed.query.orEmpty()
        if (query.isBlank()) return null

        val keptPairs = ArrayList<String>()
        var itag = 0
        var mime = ""
        for (pair in query.split('&')) {
            val eq = pair.indexOf('=')
            val key = if (eq > 0) pair.substring(0, eq) else pair
            val valEnc = if (eq > 0) pair.substring(eq + 1) else ""
            when (key.lowercase()) {
                "range", "rn", "rbuf", "ump", "srfvp", "cmo", "alr" -> continue
                "itag" -> {
                    itag = valEnc.toIntOrNull() ?: 0
                    keptPairs.add(pair)
                }
                "mime" -> {
                    mime = runCatching { URLDecoder.decode(valEnc, "UTF-8") }.getOrDefault(valEnc)
                    keptPairs.add(pair)
                }
                else -> keptPairs.add(pair)
            }
        }
        if (keptPairs.isEmpty()) return null
        val cleanUrl = "${parsed.protocol}://${parsed.host}${parsed.path}?${keptPairs.joinToString("&")}"
        val resolvedMime = mime.ifBlank { inferMimeForYouTubeItag(itag) }
        val resolvedHeight = heightForYouTubeItag(itag)
        val isAudio = resolvedMime.startsWith("audio/", ignoreCase = true) ||
            itag in setOf(139, 140, 141, 249, 250, 251)
        return CapturedYouTubeStream(
            url = cleanUrl,
            itag = itag,
            height = resolvedHeight,
            mimeType = resolvedMime,
            isAudio = isAudio
        )
    }

    private fun extractItagFromUrl(url: String): Int {
        return Regex("""[?&]itag=(\d+)""").find(url)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
    }

    private fun heightForYouTubeItag(itag: Int): Int = when (itag) {
        160, 278, 394 -> 144
        133, 242, 395 -> 240
        18, 134, 243, 396 -> 360
        135, 244, 397 -> 480
        22, 136, 247, 298, 302, 398 -> 720
        37, 137, 248, 299, 303, 399 -> 1080
        264, 271, 308, 400 -> 1440
        266, 313, 315, 401 -> 2160
        else -> 0
    }

    private fun inferMimeForYouTubeItag(itag: Int): String = when (itag) {
        139, 140, 141 -> "audio/mp4"
        249, 250, 251 -> "audio/webm"
        242, 243, 244, 247, 248, 271, 278, 302, 303, 308, 313, 315 -> "video/webm"
        18, 22, 37, 133, 134, 135, 136, 137, 160, 264, 266, 298, 299, 394, 395, 396, 397, 398, 399, 400, 401 -> "video/mp4"
        else -> ""
    }

    private fun isHlsUrl(url: String): Boolean {
        val path = url.substringBefore('?').lowercase()
        return path.endsWith(".m3u8") || url.contains("manifest/hls", ignoreCase = true)
    }

    private fun resolveRelativeUrl(baseUrl: String, ref: String): String? {
        return runCatching {
            val u = URL(URL(baseUrl), ref).toString()
            if (isValidHttpUrl(u)) u else null
        }.getOrNull()
    }

    private fun fetchTextBody(
        url: String,
        headers: Map<String, String>,
        maxChars: Int = 512_000
    ): String {
        val hop = openFollowingRedirects(url, headers)
        val conn = hop.connection ?: return ""
        return try {
            if (conn.responseCode in 200..299) {
                readTruncatedBody(conn, maxChars = maxChars)
            } else {
                ""
            }
        } finally {
            conn.disconnect()
        }
    }

    private fun pickBestVideoCandidate(
        candidates: List<YouTubeStreamCandidate>,
        targetHeight: Int
    ): YouTubeStreamCandidate? {
        val videos = candidates.filter { it.mimeType.startsWith("video/") }
        if (videos.isEmpty()) return null
        val mp4Preferred = videos.filter { it.mimeType.contains("mp4", ignoreCase = true) }
            .ifEmpty { videos }
        val atOrBelow = mp4Preferred.filter { it.height in 1..targetHeight }
        return if (atOrBelow.isNotEmpty()) {
            atOrBelow.maxByOrNull { it.height }
        } else {
            mp4Preferred.minByOrNull { abs((it.height.takeIf { h -> h > 0 } ?: targetHeight) - targetHeight) }
        }
    }

    internal fun extractVideoUrlFromHtml(html: String, qualityLabel: String = "720p"): String? {
        if (html.isBlank()) return null
        val preferHd = targetHeightForQuality(qualityLabel) >= 480
        val socialOrdered = if (preferHd) {
            listOf(
                """"playable_url_quality_hd"\s*:\s*"(https?:\\?/\\?/[^"]+)"""",
                """"browser_native_hd_url"\s*:\s*"(https?:\\?/\\?/[^"]+)"""",
                """"hd_src_no_ratelimit"\s*:\s*"(https?:\\?/\\?/[^"]+)"""",
                """"hd_src"\s*:\s*"(https?:\\?/\\?/[^"]+)"""",
                """"playable_url"\s*:\s*"(https?:\\?/\\?/[^"]+)"""",
                """"browser_native_sd_url"\s*:\s*"(https?:\\?/\\?/[^"]+)"""",
                """"sd_src"\s*:\s*"(https?:\\?/\\?/[^"]+)""""
            )
        } else {
            listOf(
                """"playable_url"\s*:\s*"(https?:\\?/\\?/[^"]+)"""",
                """"browser_native_sd_url"\s*:\s*"(https?:\\?/\\?/[^"]+)"""",
                """"sd_src"\s*:\s*"(https?:\\?/\\?/[^"]+)"""",
                """"playable_url_quality_hd"\s*:\s*"(https?:\\?/\\?/[^"]+)"""",
                """"browser_native_hd_url"\s*:\s*"(https?:\\?/\\?/[^"]+)"""",
                """"hd_src"\s*:\s*"(https?:\\?/\\?/[^"]+)""""
            )
        }

        val patterns = buildList {
            add(Regex("""<meta[^>]+property=["']og:video(?::secure_url|:url)?["'][^>]+content=["'](https?://[^"']+)["']""", RegexOption.IGNORE_CASE))
            add(Regex("""<meta[^>]+content=["'](https?://[^"']+)["'][^>]+property=["']og:video(?::secure_url|:url)?["']""", RegexOption.IGNORE_CASE))
            add(Regex("""<meta[^>]+(?:name|property)=["']twitter:player:stream["'][^>]+content=["'](https?://[^"']+)["']""", RegexOption.IGNORE_CASE))
            socialOrdered.forEach { add(Regex(it, RegexOption.IGNORE_CASE)) }
            add(Regex(""""downloadAddr"\s*:\s*"(https?:\\?/\\?/[^"]+)"""", RegexOption.IGNORE_CASE))
            add(Regex(""""video_url"\s*:\s*"(https?:\\?/\\?/[^"]+)"""", RegexOption.IGNORE_CASE))
            add(Regex(""""contentUrl"\s*:\s*"(https?:\\?/\\?/[^"]+\.mp4[^"]*)"""", RegexOption.IGNORE_CASE))
            add(Regex(""""playAddr"\s*:\s*"(https?:\\?/\\?/[^"]+)"""", RegexOption.IGNORE_CASE))
            add(Regex("""<(?:video|source)[^>]+src=["'](https?://[^"']+)["']""", RegexOption.IGNORE_CASE))
            add(Regex("""(https?://[^\s"'<>\\]+\.mp4(?:\?[^\s"'<>\\]*)?)""", RegexOption.IGNORE_CASE))
        }

        for (regex in patterns) {
            val raw = regex.find(html)?.groupValues?.getOrNull(1)
            if (!raw.isNullOrBlank()) {
                val unescaped = unescapeJsonUrl(raw)
                if (isValidHttpUrl(unescaped)) {
                    return unescaped
                }
            }
        }
        return null
    }

    private data class RedirectHopResult(
        val connection: HttpURLConnection?,
        val finalUrl: String?,
        val cookieHeader: String,
        val forwardHeaders: Map<String, String>
    )

    private fun openFollowingRedirects(
        startUrl: String,
        baseHeaders: Map<String, String>
    ): RedirectHopResult {
        var currentUrl = startUrl
        val cookieJar = LinkedHashMap<String, String>()
        baseHeaders["Cookie"]?.split(';')?.forEach { part ->
            val eq = part.indexOf('=')
            if (eq > 0) {
                cookieJar[part.substring(0, eq).trim()] = part.substring(eq + 1).trim()
            }
        }

        for (hop in 0 until 10) {
            val mergedHeaders = baseHeaders.toMutableMap()
            mergedHeaders.putIfAbsent("User-Agent", CHROME_MOBILE_UA)
            if (cookieJar.isNotEmpty()) {
                mergedHeaders["Cookie"] = cookieJar.entries.joinToString("; ") { "${it.key}=${it.value}" }
            }

            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = 20_000
                readTimeout = 45_000
                for ((k, v) in mergedHeaders) {
                    setRequestProperty(k, v)
                }
            }

            val code = conn.responseCode
            conn.headerFields?.forEach { (key, values) ->
                if (key != null && key.equals("Set-Cookie", ignoreCase = true)) {
                    values.forEach { setCookie ->
                        val pair = setCookie.substringBefore(';')
                        val eq = pair.indexOf('=')
                        if (eq > 0) {
                            cookieJar[pair.substring(0, eq).trim()] = pair.substring(eq + 1).trim()
                        }
                    }
                }
            }

            if (code in listOf(301, 302, 303, 307, 308)) {
                val location = conn.getHeaderField("Location")
                conn.disconnect()
                if (location.isNullOrBlank()) {
                    return RedirectHopResult(null, currentUrl, mergedHeaders["Cookie"].orEmpty(), mergedHeaders)
                }
                currentUrl = URL(URL(currentUrl), location).toString()
                continue
            }

            return RedirectHopResult(
                connection = conn,
                finalUrl = conn.url?.toString() ?: currentUrl,
                cookieHeader = mergedHeaders["Cookie"].orEmpty(),
                forwardHeaders = mergedHeaders
            )
        }
        return RedirectHopResult(null, currentUrl, "", baseHeaders)
    }

    private fun readTruncatedBody(conn: HttpURLConnection, maxChars: Int = 262_144): String {
        return runCatching {
            conn.inputStream.bufferedReader().use { reader ->
                val buf = CharArray(8192)
                val sb = StringBuilder()
                while (sb.length < maxChars) {
                    val read = reader.read(buf)
                    if (read <= 0) break
                    sb.append(buf, 0, read)
                }
                sb.toString()
            }
        }.getOrDefault("")
    }

    private fun extractMetaRefreshUrl(html: String, baseUrl: String): String? {
        val raw = Regex(
            """<meta[^>]+http-equiv=["']refresh["'][^>]+content=["'][^"']*url=([^"'\s>]+)["']""",
            RegexOption.IGNORE_CASE
        ).find(html)?.groupValues?.getOrNull(1) ?: return null
        return runCatching { URL(URL(baseUrl), raw).toString() }
            .getOrNull()
            ?.takeIf { isValidHttpUrl(it) }
    }

    private fun extractHtmlTitle(html: String): String? {
        val raw = Regex("""<title>([^<]+)</title>""", RegexOption.IGNORE_CASE)
            .find(html)
            ?.groupValues
            ?.getOrNull(1)
            ?.trim()
            ?.replace(Regex("""\s*-\s*YouTube$""", RegexOption.IGNORE_CASE), "")
            ?.replace(Regex("""\s*\|\s*TikTok$""", RegexOption.IGNORE_CASE), "")
            ?.trim()
        return raw?.takeIf { it.isNotBlank() && it.length >= 2 }
    }

    private fun extractBalancedJsonObject(text: String, openBraceIndex: Int): String? {
        if (openBraceIndex < 0 || openBraceIndex >= text.length || text[openBraceIndex] != '{') return null
        var depth = 0
        var inString = false
        var escaped = false
        for (i in openBraceIndex until text.length) {
            val c = text[i]
            if (escaped) {
                escaped = false
                continue
            }
            if (inString) {
                when (c) {
                    '\\' -> escaped = true
                    '"' -> inString = false
                }
                continue
            }
            when (c) {
                '"' -> inString = true
                '{' -> depth++
                '}' -> {
                    depth--
                    if (depth == 0) {
                        return text.substring(openBraceIndex, i + 1)
                    }
                }
            }
        }
        return null
    }

    private fun unescapeJsonUrl(raw: String): String {
        return raw
            .replace("\\u002F", "/")
            .replace("\\u002f", "/")
            .replace("\\u0026", "&")
            .replace("\\/", "/")
            .replace("&amp;", "&")
    }

    private fun defaultHeadersForUrl(context: Context, url: String): Map<String, String> {
        val cookies = readWebViewCookies(url)
        return buildMap {
            put("User-Agent", CHROME_MOBILE_UA)
            if (cookies.isNotBlank()) put("Cookie", cookies)
        }
    }

    private fun readWebViewCookies(url: String): String {
        return runCatching {
            CookieManager.getInstance().getCookie(url).orEmpty()
        }.getOrDefault("")
    }

    private fun isDirectVideoFileUrl(lowerUrl: String): Boolean {
        val pathOnly = lowerUrl.substringBefore('?').substringBefore('#')
        return pathOnly.endsWith(".mp4") ||
            pathOnly.endsWith(".mov") ||
            pathOnly.endsWith(".mkv") ||
            pathOnly.endsWith(".webm") ||
            pathOnly.endsWith(".m4v")
    }

    private fun sanitizeFileTitle(title: String?): String {
        if (title.isNullOrBlank()) return ""
        return title
            .replace(Regex("""[^A-Za-z0-9._\-\s]"""), "")
            .trim()
            .replace(Regex("""\s+"""), "_")
            .take(48)
            .trim('_', '.')
    }

    private fun guessTitleFromUrl(url: String): String? {
        return runCatching {
            val seg = URL(url).path.substringAfterLast('/').substringBeforeLast('.')
            sanitizeFileTitle(seg).takeIf { it.length >= 2 }
        }.getOrNull()
    }

    private fun buildDisplayName(baseTitle: String, qualityLabel: String, ext: String): String {
        val prefix = if (baseTitle.isNotBlank()) baseTitle else "Zing"
        return "${prefix}_${qualityLabel}_${System.currentTimeMillis()}.$ext"
    }

    private fun copyStreamWithProgress(
        connection: HttpURLConnection,
        totalBytes: Long,
        output: java.io.OutputStream,
        onProgress: (DownloadProgressInfo) -> Unit
    ): Long {
        BufferedInputStream(connection.inputStream).use { input ->
            val buffer = ByteArray(16 * 1024)
            var downloaded = 0L
            var windowBytes = 0L
            var windowStartNs = System.nanoTime()
            var lastSpeedBps = 0L
            var lastReportedPct = -1
            var lastReportNs = windowStartNs

            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                output.write(buffer, 0, read)
                downloaded += read
                windowBytes += read

                val nowNs = System.nanoTime()
                val windowElapsedNs = nowNs - windowStartNs
                if (windowElapsedNs >= 350_000_000L) {
                    lastSpeedBps = ((windowBytes * 1_000_000_000L) / windowElapsedNs.coerceAtLeast(1L))
                    windowBytes = 0L
                    windowStartNs = nowNs
                }

                val pct = if (totalBytes > 0L) {
                    ((downloaded * 100L) / totalBytes).toInt().coerceIn(1, 100)
                } else {
                    (downloaded / (128 * 1024L)).toInt().coerceIn(5, 90)
                }

                if (pct != lastReportedPct || (nowNs - lastReportNs) >= 500_000_000L) {
                    lastReportedPct = pct
                    lastReportNs = nowNs
                    onProgress(
                        DownloadProgressInfo(
                            percent = pct,
                            downloadedBytes = downloaded,
                            totalBytes = totalBytes,
                            speedBytesPerSec = lastSpeedBps
                        )
                    )
                }
            }
            output.flush()
            onProgress(
                DownloadProgressInfo(
                    percent = 100,
                    downloadedBytes = downloaded,
                    totalBytes = totalBytes.takeIf { it > 0L } ?: downloaded,
                    speedBytesPerSec = lastSpeedBps
                )
            )
            return downloaded
        }
    }

    private fun ensureNotificationChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                ?: return
            if (manager.getNotificationChannel(DOWNLOAD_CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    DOWNLOAD_CHANNEL_ID,
                    "Video Downloads",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "Live progress notifications for Zing Player HD downloads"
                }
                manager.createNotificationChannel(channel)
            }
        }
    }

    private fun canPostNotifications(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    private fun postProgressNotification(
        context: Context,
        title: String,
        text: String,
        progress: Int,
        ongoing: Boolean,
        notificationId: Int = DOWNLOAD_NOTIFICATION_ID
    ) {
        if (!canPostNotifications(context)) return
        runCatching {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                ?: return
            val builder = NotificationCompat.Builder(context, DOWNLOAD_CHANNEL_ID)
                .setSmallIcon(android.R.drawable.stat_sys_download)
                .setContentTitle(title)
                .setContentText(text)
                .setOnlyAlertOnce(true)
                .setOngoing(ongoing)
                .setProgress(100, progress.coerceIn(0, 100), progress <= 0)
            manager.notify(notificationId, builder.build())
        }
    }

    private fun postCompletionNotification(
        context: Context,
        title: String,
        text: String,
        notificationId: Int = DOWNLOAD_NOTIFICATION_ID
    ) {
        if (!canPostNotifications(context)) return
        runCatching {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                ?: return
            val builder = NotificationCompat.Builder(context, DOWNLOAD_CHANNEL_ID)
                .setSmallIcon(android.R.drawable.stat_sys_download_done)
                .setContentTitle(title)
                .setContentText(text)
                .setAutoCancel(true)
                .setOngoing(false)
                .setProgress(0, 0, false)
            manager.notify(notificationId, builder.build())
        }
    }

    private fun guessFileExtension(url: String, contentType: String): String {
        val path = url.substringBefore('?').lowercase()
        return when {
            contentType.contains("webm") || path.endsWith(".webm") -> "webm"
            contentType.contains("quicktime") || path.endsWith(".mov") -> "mov"
            contentType.contains("matroska") || path.endsWith(".mkv") -> "mkv"
            contentType.contains("mp2t") || path.endsWith(".ts") -> "ts"
            else -> "mp4"
        }
    }

    private fun mimeForExtension(ext: String): String = when (ext) {
        "webm" -> "video/webm"
        "mov" -> "video/quicktime"
        "mkv" -> "video/x-matroska"
        "ts" -> "video/mp2t"
        else -> "video/mp4"
    }
}
