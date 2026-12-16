package com.example.data

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import com.example.audio.AudioToMp3Converter
import com.example.model.formatDurationClock
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.media.MediaScannerConnection
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.storage.StorageManager
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.system.Os
import android.webkit.CookieManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.FilterOutputStream
import java.io.IOException
import java.io.OutputStream
import java.util.Collections
import java.net.HttpURLConnection
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URL
import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.ByteBuffer
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import java.util.zip.GZIPInputStream
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLSocketFactory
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
    val contentLengthBytes: Long = -1L,
    val headers: Map<String, String> = emptyMap()
)

data class YouTubeQualityOption(
    val qualityLabel: String,
    val height: Int,
    val estimatedSizeBytes: Long = -1L,
    val hasDirectAudio: Boolean = true
)

data class M3u8ResolvedStream(
    val streamUrl: String,
    val title: String,
    val durationSec: Long,
    val isLive: Boolean,
    val hasKnownDuration: Boolean
)

data class YouTubeQualityInspectResult(
    val videoTitle: String? = null,
    val qualities: List<YouTubeQualityOption> = emptyList(),
    val resolvedPlayerJson: String? = null,
    val errorMessage: String? = null
)

data class YouTubePlaylistEntry(
    val videoId: String,
    val title: String,
    val watchUrl: String,
    val durationText: String? = null,
    val durationSec: Long = 0L
)

data class YouTubePlaylistResolvedResult(
    val playlistId: String,
    val playlistTitle: String?,
    val entries: List<YouTubePlaylistEntry>
)

data class YouTubeSearchEpisode(
    val videoId: String,
    val title: String,
    val watchUrl: String,
    val durationSec: Long
)

data class ResolvedPlayableYouTubeStream(
    val primaryUrl: String,
    val adaptiveAudioUrl: String? = null,
    val titleHint: String? = null,
    val headers: Map<String, String> = emptyMap()
)

private data class SavedMediaLocation(
    val uriString: String?,
    val filePath: String?
)

data class NetworkPolicyCheck(
    val allowed: Boolean,
    val waitingReason: String? = null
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

private data class CachedPageConfig(
    val config: YouTubePageConfig,
    val cachedAtMs: Long
)

private data class CachedPlayerSnapshot(
    val videoId: String,
    val playerJson: String,
    val userAgent: String,
    val headers: Map<String, String>,
    val isNativeUnthrottled: Boolean,
    val clientLabel: String,
    val cachedAtMs: Long
)

private data class InnerTubeClientSpec(
    val label: String,
    val clientIdNumber: String,
    val clientVersion: String,
    val userAgent: String,
    val payloadJson: String,
    val includeBrowserAuth: Boolean,
    val isNativeUnthrottled: Boolean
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

    private const val PLAYER_SNAPSHOT_TTL_MS = 20L * 60L * 1000L
    private const val PAGE_CONFIG_TTL_MS = 15L * 60L * 1000L
    private const val VISITOR_DATA_TTL_MS = 30L * 60L * 1000L

    private val playerSnapshotCache = ConcurrentHashMap<String, List<CachedPlayerSnapshot>>()
    private val pageConfigCache = ConcurrentHashMap<String, CachedPageConfig>()
    private val baseJsCache = ConcurrentHashMap<String, String>()
    @Volatile
    private var cachedVisitorData: Pair<String, Long>? = null
    @Volatile
    private var lastTempSweepMs: Long = 0L

    private val racingIoScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    internal var youtubeApiBaseUrlOverrideForTest: String? = null

    internal fun clearInternalCachesForTest() {
        playerSnapshotCache.clear()
        pageConfigCache.clear()
        baseJsCache.clear()
        cachedVisitorData = null
        youtubeApiBaseUrlOverrideForTest = null
    }

    fun invalidateYouTubeCachesForUrl(url: String) {
        extractYouTubeVideoId(url)?.let { invalidateYouTubeVideoCaches(it) }
    }

    private const val CHROME_MOBILE_UA =
        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

    val QUALITY_OPTIONS = listOf("144p", "240p", "360p", "480p", "720p", "1080p", "MP3")

    fun isMp3Quality(qualityLabel: String): Boolean =
        qualityLabel.trim().equals("MP3", ignoreCase = true)

    fun appendMp3OptionToQualities(qualities: List<YouTubeQualityOption>): List<YouTubeQualityOption> {
        if (qualities.isEmpty() || qualities.any { isMp3Quality(it.qualityLabel) }) return qualities
        return qualities + YouTubeQualityOption(
            qualityLabel = "MP3",
            height = 0,
            estimatedSizeBytes = -1L,
            hasDirectAudio = true
        )
    }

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
            if (seg.matches(Regex("[A-Za-z0-9_-]{11,20}"))) return seg
        }

        val query = parsed.query.orEmpty()
        if (query.isNotBlank()) {
            for (pair in query.split('&')) {
                val eq = pair.indexOf('=')
                if (eq > 0 && pair.substring(0, eq) == "v") {
                    val rawV = pair.substring(eq + 1).substringBefore('#')
                    if (rawV.matches(Regex("[A-Za-z0-9_-]{11,20}"))) return rawV
                    val v = rawV.take(11)
                    if (v.matches(Regex("[A-Za-z0-9_-]{11}"))) return v
                }
            }
        }

        val pathMatch = Regex("""/(?:shorts|embed|live|v)/([A-Za-z0-9_-]{11,20})""").find(parsed.path)
        return pathMatch?.groupValues?.getOrNull(1)
    }

    fun extractYouTubePlaylistId(rawUrl: String): String? {
        val clean = extractFirstUrl(rawUrl) ?: return null
        val parsed = runCatching { URL(clean) }.getOrNull() ?: return null
        val host = parsed.host.lowercase()
        if (!host.contains("youtube.com") && !host.contains("youtu.be") && !host.contains("youtube-nocookie.com")) {
            return null
        }
        val query = parsed.query.orEmpty()
        if (query.isNotBlank()) {
            for (pair in query.split('&')) {
                val eq = pair.indexOf('=')
                if (eq > 0 && pair.substring(0, eq) == "list") {
                    val listId = runCatching { URLDecoder.decode(pair.substring(eq + 1), "UTF-8") }
                        .getOrDefault(pair.substring(eq + 1))
                        .trim()
                    if (listId.length >= 2 && listId.matches(Regex("[A-Za-z0-9_-]+"))) {
                        return listId
                    }
                }
            }
        }
        return null
    }

    fun isYouTubePlaylistUrl(rawUrl: String): Boolean = extractYouTubePlaylistId(rawUrl) != null

    /**
     * Ensures a public "Movies/<folderName>" (or "Music/<folderName>" for audio) folder exists
     * on device storage so MediaStore, File Manager, and Zing Player HD can discover downloads cleanly.
     */
    fun ensurePublicDownloadFolder(
        context: Context,
        folderName: String = PUBLIC_FOLDER_NAME,
        isAudio: Boolean = false
    ): File? {
        return runCatching {
            val dirType = if (isAudio) Environment.DIRECTORY_MUSIC else Environment.DIRECTORY_MOVIES
            @Suppress("DEPRECATION")
            val mediaRoot = Environment.getExternalStoragePublicDirectory(dirType)
                ?: context.getExternalFilesDir(dirType)
                ?: context.filesDir
            File(mediaRoot, folderName).apply {
                if (!exists()) mkdirs()
            }
        }.getOrNull()
    }

    /**
     * Formats any SAF tree URI (`content://...`), `file://` URI, or null into a clear
     * human-readable storage location path (Internal Storage, SD Card, or USB / OTG Drive).
     */
    fun formatTreeUriDisplayPath(context: Context, treeUri: Uri): String {
        if (treeUri.scheme.equals("file", ignoreCase = true)) {
            return treeUri.path?.takeIf { it.isNotBlank() } ?: treeUri.toString()
        }
        val docId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull()
        if (!docId.isNullOrBlank()) {
            val colonIdx = docId.indexOf(':')
            val rootId = if (colonIdx >= 0) docId.substring(0, colonIdx) else docId
            val relPath = if (colonIdx >= 0) docId.substring(colonIdx + 1).trim('/') else ""
            val storageLabel = when {
                rootId.equals("primary", ignoreCase = true) -> "Internal Storage"
                rootId.equals("home", ignoreCase = true) -> "Documents"
                else -> resolveStorageVolumeLabel(context, rootId)
            }
            return if (relPath.isNotBlank()) "$storageLabel / $relPath" else storageLabel
        }
        return treeUri.lastPathSegment?.substringAfter(':')?.takeIf { it.isNotBlank() }
            ?: treeUri.toString()
    }

    private fun resolveStorageVolumeLabel(context: Context, rootUuid: String): String {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            val sm = context.getSystemService(Context.STORAGE_SERVICE) as? StorageManager
            val match = runCatching {
                sm?.storageVolumes?.firstOrNull { vol ->
                    vol.uuid?.equals(rootUuid, ignoreCase = true) == true
                }
            }.getOrNull()
            if (match != null) {
                val desc = runCatching { match.getDescription(context) }.getOrNull()?.trim()
                if (!desc.isNullOrBlank()) return "$desc ($rootUuid)"
            }
        }
        return "External Storage ($rootUuid)"
    }

    fun hasPersistedTreePermission(context: Context, customTreeUri: String?): Boolean {
        if (customTreeUri.isNullOrBlank()) return false
        val uri = runCatching { Uri.parse(customTreeUri) }.getOrNull() ?: return false
        if (uri.scheme.equals("file", ignoreCase = true)) {
            val dir = uri.path?.let { File(it) } ?: return false
            return dir.exists() && dir.isDirectory && dir.canWrite()
        }
        if (uri.scheme.equals("content", ignoreCase = true)) {
            val hasGrant = runCatching {
                context.contentResolver.persistedUriPermissions.any {
                    it.uri == uri && it.isWritePermission
                }
            }.getOrDefault(false)
            if (hasGrant) return true
            val docId = runCatching { DocumentsContract.getTreeDocumentId(uri) }.getOrNull() ?: return false
            val parentDoc = DocumentsContract.buildDocumentUriUsingTree(uri, docId)
            return runCatching {
                context.contentResolver.query(parentDoc, arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID), null, null, null)?.use {
                    it.count >= 0
                } ?: false
            }.getOrDefault(false)
        }
        return false
    }

    fun resolveEffectiveFolderLabel(
        context: Context,
        customTreeUri: String?,
        defaultFolderName: String
    ): String {
        if (!customTreeUri.isNullOrBlank()) {
            val uri = runCatching { Uri.parse(customTreeUri) }.getOrNull()
            if (uri != null) return formatTreeUriDisplayPath(context, uri)
        }
        return defaultFolderName
    }

    fun checkDownloadNetworkPolicy(
        context: Context,
        allowWifi: Boolean,
        allowMobileData: Boolean
    ): NetworkPolicyCheck {
        if (!allowWifi && !allowMobileData) {
            return NetworkPolicyCheck(
                allowed = false,
                waitingReason = "Waiting: enable Wi-Fi or Mobile Data in Download Settings"
            )
        }
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return NetworkPolicyCheck(allowed = true)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val network = cm.activeNetwork
            val caps = network?.let { runCatching { cm.getNetworkCapabilities(it) }.getOrNull() }
            if (caps != null) {
                val isWifiOrEth = caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
                val isCellular = caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)
                val hasKnownTransport = isWifiOrEth || isCellular ||
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
                val hasInternet = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                if (hasKnownTransport && !hasInternet) {
                    return NetworkPolicyCheck(allowed = false, waitingReason = "Waiting for internet connection...")
                }
                if (hasKnownTransport || hasInternet) {
                    if (isWifiOrEth && !allowWifi && (!isCellular || !allowMobileData)) {
                        return NetworkPolicyCheck(
                            allowed = false,
                            waitingReason = "Paused: Wi-Fi downloads disabled in Download Settings"
                        )
                    }
                    if (isCellular && !allowMobileData && (!isWifiOrEth || !allowWifi)) {
                        return NetworkPolicyCheck(
                            allowed = false,
                            waitingReason = "Waiting for Wi-Fi (Mobile Data disabled)"
                        )
                    }
                    return NetworkPolicyCheck(allowed = true)
                }
            }
        }

        @Suppress("DEPRECATION")
        val info = runCatching { cm.activeNetworkInfo }.getOrNull()
            ?: return NetworkPolicyCheck(allowed = false, waitingReason = "Waiting for internet connection...")
        @Suppress("DEPRECATION")
        if (!info.isConnected) {
            return NetworkPolicyCheck(allowed = false, waitingReason = "Waiting for internet connection...")
        }
        @Suppress("DEPRECATION")
        val type = info.type
        @Suppress("DEPRECATION")
        val isWifi = type == ConnectivityManager.TYPE_WIFI || type == ConnectivityManager.TYPE_ETHERNET
        @Suppress("DEPRECATION")
        val isMobile = type == ConnectivityManager.TYPE_MOBILE || type == ConnectivityManager.TYPE_WIMAX
        if (isWifi && !allowWifi) {
            return NetworkPolicyCheck(
                allowed = false,
                waitingReason = "Paused: Wi-Fi downloads disabled in Download Settings"
            )
        }
        if (isMobile && !allowMobileData) {
            return NetworkPolicyCheck(
                allowed = false,
                waitingReason = "Waiting for Wi-Fi (Mobile Data disabled)"
            )
        }
        return NetworkPolicyCheck(allowed = true)
    }

    /**
     * Top "Video Downloader" and In-App TikTok download flow for TikTok and non-YouTube video links.
     * Saves files into configured custom storage folder or "Movies/Zing Player HD". Rejects YouTube links cleanly.
     */
    suspend fun downloadVideo(
        context: Context,
        rawUrl: String,
        qualityLabel: String,
        customTreeUri: String? = null,
        titleHint: String? = null,
        capturedStreamUrl: String? = null,
        capturedHeaders: Map<String, String> = emptyMap(),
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
            val candidates = ArrayList<ResolvedMediaStream>()
            val seenUrls = HashSet<String>()
            val capturedClean = capturedStreamUrl?.trim()?.takeIf { it.isNotBlank() && isValidHttpUrl(it) }
            if (capturedClean != null && seenUrls.add(capturedClean)) {
                val baseHeaders = defaultHeadersForUrl(context, cleanUrl).toMutableMap()
                capturedHeaders.forEach { (k, v) -> if (v.isNotBlank()) baseHeaders[k] = v }
                if (isTikTokUrl(cleanUrl) || capturedClean.contains("tiktok", ignoreCase = true)) {
                    baseHeaders.putIfAbsent("Referer", "https://www.tiktok.com/")
                }
                candidates.add(
                    ResolvedMediaStream(
                        primaryVideoUrl = capturedClean,
                        titleHint = titleHint ?: guessTitleFromUrl(cleanUrl),
                        headers = baseHeaders
                    )
                )
            }

            runInterruptible(Dispatchers.IO) {
                resolveNonYouTubeMediaStream(context, cleanUrl, qualityLabel)
            }?.let { primaryResolved ->
                val adjusted = if (primaryResolved.titleHint.isNullOrBlank() && !titleHint.isNullOrBlank()) {
                    primaryResolved.copy(titleHint = titleHint)
                } else {
                    primaryResolved
                }
                if (seenUrls.add(adjusted.primaryVideoUrl)) {
                    candidates.add(adjusted)
                }
            }

            if (isTikTokUrl(cleanUrl)) {
                runInterruptible(Dispatchers.IO) {
                    resolveTikTokViaApi(cleanUrl, qualityLabel)
                }?.let { apiResolved ->
                    val adjusted = if (apiResolved.titleHint.isNullOrBlank() && !titleHint.isNullOrBlank()) {
                        apiResolved.copy(titleHint = titleHint)
                    } else {
                        apiResolved
                    }
                    if (seenUrls.add(adjusted.primaryVideoUrl)) {
                        candidates.add(adjusted)
                    }
                }
            }

            if (candidates.isEmpty()) {
                val msg = "Unable to extract a direct downloadable video stream from this page."
                postCompletionNotification(context, "Download Failed", msg)
                return@withContext VideoDownloadOutcome.Error(msg)
            }

            val directResult = runInterruptible(Dispatchers.IO) {
                executeResolvedDownloadCandidates(
                    context = context,
                    candidates = candidates,
                    qualityLabel = qualityLabel,
                    targetFolderName = PUBLIC_FOLDER_NAME,
                    customTreeUri = customTreeUri,
                    onProgress = onProgress
                )
            }
            if (directResult is VideoDownloadOutcome.Success) {
                return@withContext directResult
            }

            // Auto-refresh stream URLs once if initial/captured URL returned HTTP 403 / 401 / 410 or expired
            val freshCandidates = ArrayList<ResolvedMediaStream>()
            runInterruptible(Dispatchers.IO) {
                resolveNonYouTubeMediaStream(context, cleanUrl, qualityLabel)
            }?.let { refreshed ->
                if (seenUrls.add(refreshed.primaryVideoUrl)) {
                    freshCandidates.add(refreshed)
                }
            }
            if (isTikTokUrl(cleanUrl)) {
                runInterruptible(Dispatchers.IO) {
                    resolveTikTokViaApi(cleanUrl, qualityLabel)
                }?.let { apiRefreshed ->
                    if (seenUrls.add(apiRefreshed.primaryVideoUrl)) {
                        freshCandidates.add(apiRefreshed)
                    }
                }
            }
            if (freshCandidates.isNotEmpty()) {
                onProgress(
                    DownloadProgressInfo(
                        percent = 0,
                        phaseLabel = "Refreshing stream ($qualityLabel)..."
                    )
                )
                val retryResult = runInterruptible(Dispatchers.IO) {
                    executeResolvedDownloadCandidates(
                        context = context,
                        candidates = freshCandidates,
                        qualityLabel = qualityLabel,
                        targetFolderName = PUBLIC_FOLDER_NAME,
                        customTreeUri = customTreeUri,
                        onProgress = onProgress
                    )
                }
                if (retryResult is VideoDownloadOutcome.Success) {
                    return@withContext retryResult
                }
                return@withContext retryResult
            }
            directResult
        } catch (t: Throwable) {
            if (t is CancellationException) throw t
            val msg = t.localizedMessage?.takeIf { it.isNotBlank() }
                ?: "Network error while downloading video. Please check your connection."
            postCompletionNotification(context, "Download Failed", msg)
            VideoDownloadOutcome.Error(msg)
        }
    }

    /**
     * Dedicated In-App YouTube Download flow.
     * Extracts real YouTube video streams via InnerTube clients, watch-page JSON + signatureCipher deciphering,
     * HLS playlists, and WebView-captured streams, saving to customTreeUri (if set) or "Movies/Zinc Player HD YouTube Video".
     * Includes automatic HTTP 403 / timeout invalidation and cross-client failover.
     */
    suspend fun downloadYouTubeVideo(
        context: Context,
        rawUrl: String,
        qualityLabel: String,
        titleHint: String? = null,
        capturedPlayerJson: String? = null,
        capturedStreams: List<CapturedYouTubeStream> = emptyList(),
        customTreeUri: String? = null,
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
            val candidates = resolveYouTubeStreamCandidates(
                context = context,
                videoId = videoId,
                pageUrl = cleanUrl,
                qualityLabel = qualityLabel,
                titleHint = titleHint,
                capturedPlayerJson = capturedPlayerJson,
                capturedStreams = capturedStreams
            )
            val attemptedSignatures = candidates.mapTo(HashSet()) { "${it.primaryVideoUrl}|${it.adaptiveAudioUrl}" }

            var finalOutcome: VideoDownloadOutcome? = null
            if (candidates.isNotEmpty()) {
                onProgress(
                    DownloadProgressInfo(
                        percent = 0,
                        phaseLabel = "Connecting to stream ($qualityLabel)..."
                    )
                )
                val primaryOutcome = runInterruptible(Dispatchers.IO) {
                    executeResolvedDownloadCandidates(
                        context = context,
                        candidates = candidates,
                        qualityLabel = qualityLabel,
                        targetFolderName = YOUTUBE_PUBLIC_FOLDER_NAME,
                        customTreeUri = customTreeUri,
                        notificationId = notifId,
                        onProgress = onProgress
                    )
                }
                if (primaryOutcome is VideoDownloadOutcome.Success) {
                    return@withContext primaryOutcome
                }
                finalOutcome = primaryOutcome
            }

            // Automatic HTTP 403 / timeout failover: invalidate stale cached snapshots, fetch fresh native + Tier-2 clients
            if (!videoId.isNullOrBlank()) {
                onProgress(
                    DownloadProgressInfo(
                        percent = 0,
                        phaseLabel = "Refreshing stream URL ($qualityLabel)..."
                    )
                )
                invalidateYouTubeVideoCaches(videoId)

                val freshTier1Candidates = resolveYouTubeTier2BackupCandidates(
                    context = context,
                    videoId = videoId,
                    pageUrl = cleanUrl,
                    qualityLabel = qualityLabel,
                    titleHint = titleHint,
                    excludeSignatures = attemptedSignatures,
                    forceFreshNativeFirst = true
                )
                freshTier1Candidates.forEach { attemptedSignatures.add("${it.primaryVideoUrl}|${it.adaptiveAudioUrl}") }
                if (freshTier1Candidates.isNotEmpty()) {
                    onProgress(
                        DownloadProgressInfo(
                            percent = 0,
                            phaseLabel = "Connecting to stream ($qualityLabel)..."
                        )
                    )
                    val freshOutcome = runInterruptible(Dispatchers.IO) {
                        executeResolvedDownloadCandidates(
                            context = context,
                            candidates = freshTier1Candidates,
                            qualityLabel = qualityLabel,
                            targetFolderName = YOUTUBE_PUBLIC_FOLDER_NAME,
                            customTreeUri = customTreeUri,
                            notificationId = notifId,
                            onProgress = onProgress
                        )
                    }
                    if (freshOutcome is VideoDownloadOutcome.Success) {
                        return@withContext freshOutcome
                    }
                    finalOutcome = freshOutcome
                }

                val backupCandidates = resolveYouTubeTier2BackupCandidates(
                    context = context,
                    videoId = videoId,
                    pageUrl = cleanUrl,
                    qualityLabel = qualityLabel,
                    titleHint = titleHint,
                    excludeSignatures = attemptedSignatures,
                    forceFreshNativeFirst = false
                )
                backupCandidates.forEach { attemptedSignatures.add("${it.primaryVideoUrl}|${it.adaptiveAudioUrl}") }
                if (backupCandidates.isNotEmpty()) {
                    onProgress(
                        DownloadProgressInfo(
                            percent = 0,
                            phaseLabel = "Trying alternate stream source ($qualityLabel)..."
                        )
                    )
                    val backupOutcome = runInterruptible(Dispatchers.IO) {
                        executeResolvedDownloadCandidates(
                            context = context,
                            candidates = backupCandidates,
                            qualityLabel = qualityLabel,
                            targetFolderName = YOUTUBE_PUBLIC_FOLDER_NAME,
                            customTreeUri = customTreeUri,
                            notificationId = notifId,
                            onProgress = onProgress
                        )
                    }
                    if (backupOutcome is VideoDownloadOutcome.Success) {
                        return@withContext backupOutcome
                    }
                    finalOutcome = backupOutcome
                }

                // Phase 4: Try live WebView-captured streams (if not already tried) and any remaining HLS manifests from fresh snapshots
                val phase4Candidates = ArrayList<ResolvedMediaStream>()
                if (capturedStreams.isNotEmpty()) {
                    val webHeaders = buildMatchingYouTubeWebHeaders(cleanUrl)
                    selectFromCapturedYouTubeStreams(
                        capturedStreams = capturedStreams,
                        qualityLabel = qualityLabel,
                        headers = webHeaders,
                        titleHint = titleHint
                    )?.let { capStream ->
                        val sig = "${capStream.primaryVideoUrl}|${capStream.adaptiveAudioUrl}"
                        if (attemptedSignatures.add(sig)) {
                            phase4Candidates.add(capStream)
                        }
                    }
                }
                for (snap in getCachedSnapshots(videoId)) {
                    val hlsUrl = runCatching {
                        JSONObject(snap.playerJson).optJSONObject("streamingData")?.optString("hlsManifestUrl")
                    }.getOrNull()?.takeIf { !it.isNullOrBlank() && isValidHttpUrl(it) }
                    if (!hlsUrl.isNullOrBlank() && attemptedSignatures.add("$hlsUrl|null")) {
                        phase4Candidates.add(
                            ResolvedMediaStream(
                                primaryVideoUrl = hlsUrl,
                                titleHint = jsonVideoTitle(snap.playerJson) ?: titleHint,
                                headers = snap.headers
                            )
                        )
                    }
                }
                if (phase4Candidates.isNotEmpty()) {
                    val phase4Outcome = runInterruptible(Dispatchers.IO) {
                        executeResolvedDownloadCandidates(
                            context = context,
                            candidates = phase4Candidates,
                            qualityLabel = qualityLabel,
                            targetFolderName = YOUTUBE_PUBLIC_FOLDER_NAME,
                            customTreeUri = customTreeUri,
                            notificationId = notifId,
                            onProgress = onProgress
                        )
                    }
                    if (phase4Outcome is VideoDownloadOutcome.Success) {
                        return@withContext phase4Outcome
                    }
                    finalOutcome = phase4Outcome
                }
            }

            if (finalOutcome != null) {
                return@withContext finalOutcome
            }
            val msg = "Unable to extract a playable stream from this YouTube video. Try playing a few seconds and retry."
            postCompletionNotification(context, "YouTube Download Failed", msg, notifId)
            VideoDownloadOutcome.Error(msg)
        } catch (t: Throwable) {
            if (t is CancellationException) throw t
            val msg = t.localizedMessage?.takeIf { it.isNotBlank() }
                ?: "Network error while downloading YouTube video."
            postCompletionNotification(context, "YouTube Download Failed", msg, notifId)
            VideoDownloadOutcome.Error(msg)
        }
    }

    private class InsufficientStorageException(message: String) : IllegalStateException(message)

    private fun ensureNotCancelled() {
        if (Thread.currentThread().isInterrupted) {
            throw CancellationException("Download cancelled")
        }
    }

    private fun notificationIdFor(key: String): Int =
        DOWNLOAD_NOTIFICATION_ID + abs(key.hashCode() % 5000)

    private fun executeResolvedDownload(
        context: Context,
        resolved: ResolvedMediaStream,
        qualityLabel: String,
        targetFolderName: String,
        customTreeUri: String? = null,
        notificationId: Int = DOWNLOAD_NOTIFICATION_ID,
        onProgress: (DownloadProgressInfo) -> Unit
    ): VideoDownloadOutcome = executeResolvedDownloadCandidates(
        context = context,
        candidates = listOf(resolved),
        qualityLabel = qualityLabel,
        targetFolderName = targetFolderName,
        customTreeUri = customTreeUri,
        notificationId = notificationId,
        onProgress = onProgress
    )

    private fun executeResolvedDownloadCandidates(
        context: Context,
        candidates: List<ResolvedMediaStream>,
        qualityLabel: String,
        targetFolderName: String,
        customTreeUri: String? = null,
        notificationId: Int = DOWNLOAD_NOTIFICATION_ID,
        onProgress: (DownloadProgressInfo) -> Unit
    ): VideoDownloadOutcome {
        var lastErrorMsg: String? = null
        val attemptedUrls = HashSet<String>()
        val displayFolder = resolveEffectiveFolderLabel(context, customTreeUri, targetFolderName)

        val isMp3 = isMp3Quality(qualityLabel)
        for (resolved in candidates) {
            ensureNotCancelled()
            val baseTitle = sanitizeFileTitle(resolved.titleHint)
            if (customTreeUri.isNullOrBlank()) {
                ensurePublicDownloadFolder(context, targetFolderName, isAudio = isMp3)
            }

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
                        title = "${baseTitle.ifBlank { if (isMp3) "Audio" else "Video" }} ($qualityLabel)",
                        text = notifText,
                        progress = info.percent,
                        ongoing = info.percent < 100
                    )
                }
            }

            // Case 1: Dual adaptive MP4 video + M4A audio requiring MediaMuxer for HD & long videos (skipped when downloading MP3)
            if (!isMp3 && !resolved.adaptiveAudioUrl.isNullOrBlank()) {
                val adaptKey = "${resolved.primaryVideoUrl}|${resolved.adaptiveAudioUrl}"
                if (attemptedUrls.add(adaptKey)) {
                    try {
                        val muxOutcome = downloadAndMuxAdaptiveMp4(
                            context = context,
                            videoUrl = resolved.primaryVideoUrl,
                            audioUrl = resolved.adaptiveAudioUrl,
                            headers = resolved.headers,
                            baseTitle = baseTitle,
                            qualityLabel = qualityLabel,
                            targetFolderName = targetFolderName,
                            customTreeUri = customTreeUri,
                            onProgress = reportProgress
                        )
                        if (muxOutcome is VideoDownloadOutcome.Success) {
                            postCompletionNotification(
                                context,
                                "Download Complete ($qualityLabel)",
                                "Saved to $displayFolder: ${muxOutcome.savedDisplayName}",
                                notificationId
                            )
                            return muxOutcome
                        }
                        if (muxOutcome is VideoDownloadOutcome.Error) {
                            lastErrorMsg = muxOutcome.message
                        }
                    } catch (t: Throwable) {
                        if (t is CancellationException) throw t
                        if (t is InsufficientStorageException) {
                            val msg = t.message ?: "Not enough free storage space for this download."
                            postCompletionNotification(context, "Download Failed", msg, notificationId)
                            return VideoDownloadOutcome.Error(msg)
                        }
                        lastErrorMsg = t.localizedMessage
                    }
                }
            } else {
                // Case 2: Primary progressive stream, audio-only stream, or HLS stream
                val primaryTargetUrl = if (isMp3 && !resolved.adaptiveAudioUrl.isNullOrBlank()) {
                    resolved.adaptiveAudioUrl
                } else {
                    resolved.primaryVideoUrl
                }
                if (attemptedUrls.add(primaryTargetUrl)) {
                    if (isHlsUrl(primaryTargetUrl)) {
                        try {
                            val hlsOutcome = downloadHlsStreamToPublicFolder(
                                context = context,
                                masterOrMediaUrl = primaryTargetUrl,
                                headers = resolved.headers,
                                baseTitle = baseTitle,
                                qualityLabel = qualityLabel,
                                targetFolderName = targetFolderName,
                                customTreeUri = customTreeUri,
                                onProgress = reportProgress
                            )
                            if (hlsOutcome != null) {
                                postCompletionNotification(
                                    context,
                                    "Download Complete ($qualityLabel)",
                                    "Saved to $displayFolder: ${hlsOutcome.savedDisplayName}",
                                    notificationId
                                )
                                return hlsOutcome
                            }
                        } catch (t: Throwable) {
                            if (t is CancellationException) throw t
                            if (t is InsufficientStorageException) {
                                val msg = t.message ?: "Not enough free storage space for this download."
                                postCompletionNotification(context, "Download Failed", msg, notificationId)
                                return VideoDownloadOutcome.Error(msg)
                            }
                            lastErrorMsg = t.localizedMessage
                        }
                    } else {
                        val directOutcome = try {
                            downloadSingleStreamToPublicFolder(
                                context = context,
                                streamUrl = primaryTargetUrl,
                                headers = resolved.headers,
                                baseTitle = baseTitle,
                                qualityLabel = qualityLabel,
                                targetFolderName = targetFolderName,
                                customTreeUri = customTreeUri,
                                notificationId = notificationId,
                                onProgress = reportProgress
                            )
                        } catch (t: Throwable) {
                            if (t is CancellationException) throw t
                            if (t is InsufficientStorageException) {
                                val msg = t.message ?: "Not enough free storage space for this download."
                                postCompletionNotification(context, "Download Failed", msg, notificationId)
                                return VideoDownloadOutcome.Error(msg)
                            }
                            VideoDownloadOutcome.Error(t.localizedMessage ?: "Download failed.")
                        }
                        if (directOutcome is VideoDownloadOutcome.Success) {
                            return directOutcome
                        }
                        if (directOutcome is VideoDownloadOutcome.Error) {
                            lastErrorMsg = directOutcome.message
                        }
                    }
                }
            }

            // Case 3: Fallback progressive stream when adaptive or primary failed
            val fallbackProg = resolved.fallbackProgressiveUrl
            if (!fallbackProg.isNullOrBlank() && attemptedUrls.add(fallbackProg)) {
                val progOutcome = try {
                    downloadSingleStreamToPublicFolder(
                        context = context,
                        streamUrl = fallbackProg,
                        headers = resolved.headers,
                        baseTitle = baseTitle,
                        qualityLabel = qualityLabel,
                        targetFolderName = targetFolderName,
                        customTreeUri = customTreeUri,
                        notificationId = notificationId,
                        onProgress = reportProgress
                    )
                } catch (t: Throwable) {
                    if (t is CancellationException) throw t
                    if (t is InsufficientStorageException) {
                        val msg = t.message ?: "Not enough free storage space for this download."
                        postCompletionNotification(context, "Download Failed", msg, notificationId)
                        return VideoDownloadOutcome.Error(msg)
                    }
                    VideoDownloadOutcome.Error(t.localizedMessage ?: "Download failed.")
                }
                if (progOutcome is VideoDownloadOutcome.Success) {
                    return progOutcome
                }
                if (progOutcome is VideoDownloadOutcome.Error) {
                    lastErrorMsg = progOutcome.message
                }
            }

            // Case 4: Fallback HLS manifest URL
            val fallbackHls = resolved.fallbackHlsUrl
            if (!fallbackHls.isNullOrBlank() && attemptedUrls.add(fallbackHls)) {
                try {
                    val hlsOutcome = downloadHlsStreamToPublicFolder(
                        context = context,
                        masterOrMediaUrl = fallbackHls,
                        headers = resolved.headers,
                        baseTitle = baseTitle,
                        qualityLabel = qualityLabel,
                        targetFolderName = targetFolderName,
                        customTreeUri = customTreeUri,
                        onProgress = reportProgress
                    )
                    if (hlsOutcome != null) {
                        postCompletionNotification(
                            context,
                            "Download Complete ($qualityLabel)",
                            "Saved to $displayFolder: ${hlsOutcome.savedDisplayName}",
                            notificationId
                        )
                        return hlsOutcome
                    }
                } catch (t: Throwable) {
                    if (t is CancellationException) throw t
                    if (t is InsufficientStorageException) {
                        val msg = t.message ?: "Not enough free storage space for this download."
                        postCompletionNotification(context, "Download Failed", msg, notificationId)
                        return VideoDownloadOutcome.Error(msg)
                    }
                    lastErrorMsg = t.localizedMessage
                }
            }
        }

        val msg = lastErrorMsg?.takeIf { it.isNotBlank() }
            ?: "Unable to download video stream cleanly. Please try another quality or retry."
        postCompletionNotification(context, "Download Failed", msg, notificationId)
        return VideoDownloadOutcome.Error(msg)
    }

    private fun checkAvailableSpace(dir: File, requiredBytes: Long) {
        if (requiredBytes <= 0L) return
        val freeBytes = dir.usableSpace
        if (freeBytes > 0L && freeBytes < requiredBytes) {
            throw InsufficientStorageException(
                "Not enough free storage space (need ${formatBytes(requiredBytes)}, available ${formatBytes(freeBytes)})."
            )
        }
    }

    private fun checkAvailableSpaceForDestination(
        context: Context,
        customTreeUri: String?,
        defaultFolderName: String,
        requiredBytes: Long,
        isAudio: Boolean = false
    ) {
        if (requiredBytes <= 0L) return
        if (!customTreeUri.isNullOrBlank()) {
            val uri = runCatching { Uri.parse(customTreeUri) }.getOrNull()
            if (uri != null && uri.scheme.equals("file", ignoreCase = true)) {
                uri.path?.let { p ->
                    val f = File(p)
                    if (f.exists()) checkAvailableSpace(f, requiredBytes)
                }
                return
            }
            if (uri != null && uri.scheme.equals("content", ignoreCase = true)) {
                val docId = runCatching { DocumentsContract.getTreeDocumentId(uri) }.getOrNull()
                if (!docId.isNullOrBlank()) {
                    val parentDoc = DocumentsContract.buildDocumentUriUsingTree(uri, docId)
                    val freeBytes = runCatching {
                        context.contentResolver.openFileDescriptor(parentDoc, "r")?.use { pfd ->
                            val stat = Os.fstatvfs(pfd.fileDescriptor)
                            stat.f_bavail * stat.f_bsize
                        }
                    }.getOrNull()
                    if (freeBytes != null && freeBytes > 0L && freeBytes < requiredBytes) {
                        throw InsufficientStorageException(
                            "Not enough free space in selected storage (${formatBytes(freeBytes)} free, need ${formatBytes(requiredBytes)})."
                        )
                    }
                }
                return
            }
        }
        ensurePublicDownloadFolder(context, defaultFolderName, isAudio = isAudio)?.let { pubDir ->
            checkAvailableSpace(pubDir, requiredBytes)
        }
    }

    private fun clientUserAgentForGooglevideoUrl(url: String): Map<String, String>? {
        val clientParam = Regex("""(?:^|[?&])c=([^&]+)""", RegexOption.IGNORE_CASE)
            .find(url)
            ?.groupValues
            ?.getOrNull(1)
            ?.uppercase()
            ?: return null
        return when (clientParam) {
            "ANDROID_VR" -> mapOf(
                "User-Agent" to "com.google.android.apps.youtube.vr.oculus/1.61.48 (Linux; U; Android 12L; Quest 3; Build/SQ3A.220605.009.A1) gzip"
            )
            "IOS" -> mapOf(
                "User-Agent" to "com.google.ios.youtube/20.10.4 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X)"
            )
            "ANDROID_TESTSUITE" -> mapOf(
                "User-Agent" to "com.google.android.youtube.testsuite/1.9 (Linux; U; Android 11; Pixel 4)"
            )
            "ANDROID" -> mapOf(
                "User-Agent" to "com.google.android.youtube/20.10.38 (Linux; U; Android 15; Pixel 9 Pro Build/AP4A.250105.002) gzip"
            )
            "TVHTML5", "TVHTML5_SIMPLY_EMBEDDED_PLAYER" -> mapOf(
                "User-Agent" to "Mozilla/5.0 (ChromiumStylePlatform) Cobalt/Version",
                "Origin" to "https://www.youtube.com",
                "Referer" to "https://www.youtube.com/"
            )
            "MWEB" -> mapOf(
                "User-Agent" to CHROME_MOBILE_UA,
                "Origin" to "https://m.youtube.com",
                "Referer" to "https://m.youtube.com/"
            )
            "WEB", "WEB_EMBEDDED_PLAYER", "WEB_SAFARI" -> mapOf(
                "User-Agent" to CHROME_MOBILE_UA,
                "Origin" to "https://www.youtube.com",
                "Referer" to "https://www.youtube.com/"
            )
            else -> null
        }
    }

    private fun buildHeaderFallbackProfiles(
        url: String,
        baseHeaders: Map<String, String>
    ): List<Map<String, String>> {
        val profiles = LinkedHashSet<Map<String, String>>()
        if (baseHeaders.isNotEmpty()) {
            profiles.add(baseHeaders)
        }

        // Profile 2: User-Agent only (resolves 403 caused by mismatched Origin / Referer / Cookie headers on googlevideo & CDN URLs)
        val uaOnly = baseHeaders["User-Agent"]?.let { mapOf("User-Agent" to it) }
            ?: mapOf("User-Agent" to CHROME_MOBILE_UA)
        profiles.add(uaOnly)

        // Profile 3: Exact client context headers inferred from googlevideo &c= parameter
        clientUserAgentForGooglevideoUrl(url)?.let { matchedClient ->
            profiles.add(matchedClient)
            matchedClient["User-Agent"]?.let { ua ->
                profiles.add(mapOf("User-Agent" to ua))
            }
        }

        val lowerUrl = url.lowercase()
        if (lowerUrl.contains("googlevideo.com") || lowerUrl.contains("youtube.com")) {
            profiles.add(
                mapOf(
                    "User-Agent" to CHROME_MOBILE_UA,
                    "Origin" to "https://www.youtube.com",
                    "Referer" to "https://www.youtube.com/"
                )
            )
            profiles.add(
                mapOf(
                    "User-Agent" to CHROME_MOBILE_UA,
                    "Origin" to "https://m.youtube.com",
                    "Referer" to "https://m.youtube.com/"
                )
            )
        }

        // Profile N: Android native mobile UA / cleaned Referer fallback
        val altProfile = buildMap {
            put("User-Agent", CHROME_MOBILE_UA)
            if (lowerUrl.contains("tiktok") || lowerUrl.contains("byteoversea") || lowerUrl.contains("muscdn")) {
                put("Referer", "https://www.tiktok.com/")
            }
        }
        profiles.add(altProfile)
        return profiles.toList()
    }

    private fun downloadSingleStreamToPublicFolder(
        context: Context,
        streamUrl: String,
        headers: Map<String, String>,
        baseTitle: String,
        qualityLabel: String,
        targetFolderName: String,
        customTreeUri: String? = null,
        notificationId: Int = DOWNLOAD_NOTIFICATION_ID,
        onProgress: (DownloadProgressInfo) -> Unit
    ): VideoDownloadOutcome {
        if (isMp3Quality(qualityLabel)) {
            return downloadAndSaveRealMp3(
                context = context,
                streamUrl = streamUrl,
                headers = headers,
                baseTitle = baseTitle,
                targetFolderName = targetFolderName,
                customTreeUri = customTreeUri,
                notificationId = notificationId,
                onProgress = onProgress
            )
        }
        val displayFolder = resolveEffectiveFolderLabel(context, customTreeUri, targetFolderName)
        val hintTotalBytes = extractClenFromUrl(streamUrl)
        val isChunkEligible = streamUrl.contains("googlevideo.com", ignoreCase = true) || hintTotalBytes > 8L * 1024L * 1024L

        if (isChunkEligible) {
            val probeMeta = probeStreamMeta(streamUrl, headers)
            val totalKnown = (probeMeta.totalBytes.takeIf { it > 0L } ?: hintTotalBytes)
            val activeUrl = probeMeta.resolvedUrl.ifBlank { streamUrl }
            val activeHeaders = probeMeta.workingHeaders ?: headers
            if (probeMeta.isHtmlOrJson) {
                return VideoDownloadOutcome.Error("This link returned a web page instead of a video stream.")
            }
            if (totalKnown > 0L && !probeMeta.allProbesForbidden) {
                checkAvailableSpaceForDestination(
                    context = context,
                    customTreeUri = customTreeUri,
                    defaultFolderName = targetFolderName,
                    requiredBytes = totalKnown + 16L * 1024L * 1024L
                )
                val ext = guessFileExtension(activeUrl, probeMeta.contentType)
                val displayName = buildDisplayName(baseTitle, qualityLabel, ext)
                var writtenBytes = 0L
                var chunkOutcomeErr: String? = null
                val savedLocation = runCatching {
                    saveToConfiguredDownloadLocation(
                        context = context,
                        customTreeUri = customTreeUri,
                        defaultFolderName = targetFolderName,
                        displayName = displayName,
                        mimeType = mimeForExtension(ext)
                    ) { out ->
                        writtenBytes = downloadRangeChunksToOutput(
                            url = activeUrl,
                            headers = activeHeaders,
                            knownTotalBytes = totalKnown,
                            output = out,
                            onProgress = onProgress
                        )
                    }
                }.onFailure { t ->
                    if (t is CancellationException) throw t
                    if (t is InsufficientStorageException) throw t
                    chunkOutcomeErr = t.localizedMessage
                }.getOrNull()
                if (savedLocation != null && writtenBytes > 0L) {
                    val finalSize = writtenBytes.coerceAtLeast(totalKnown)
                    postCompletionNotification(
                        context,
                        "Download Complete ($qualityLabel • ${formatBytes(finalSize)})",
                        "Saved to $displayFolder: $displayName",
                        notificationId
                    )
                    return VideoDownloadOutcome.Success(
                        savedDisplayName = displayName,
                        folderName = displayFolder,
                        savedMediaUri = savedLocation.uriString,
                        savedFilePath = savedLocation.filePath,
                        totalBytes = finalSize
                    )
                }
                // If chunked download failed (e.g., 403 on range requests), fall through to full non-ranged GET across endpoints & headers
                if (chunkOutcomeErr != null && !chunkOutcomeErr.contains("403") && !chunkOutcomeErr.contains("401")) {
                    // Continue to non-ranged endpoint fallback cleanly regardless
                }
            }
        }

        val endpointCandidates = expandUrlEndpointAlternates(streamUrl)
        val headerProfiles = buildHeaderFallbackProfiles(streamUrl, headers)
        var chosenConn: HttpURLConnection? = null
        var lastHttpStatus = -1
        var sawHtmlOrJson = false

        outer@ for (epUrl in endpointCandidates) {
            for (hdrProfile in headerProfiles) {
                ensureNotCancelled()
                val hop = openFollowingRedirects(
                    startUrl = epUrl,
                    baseHeaders = hdrProfile,
                    connectTimeoutMs = 5_000,
                    readTimeoutMs = 12_000,
                    maxConnectAttempts = 1
                )
                val candidateConn = hop.connection ?: continue
                val status = runCatching { candidateConn.responseCode }.getOrDefault(-1)
                if (status in 200..299) {
                    val ct = (candidateConn.contentType ?: "").lowercase()
                    if (ct.contains("text/html") || ct.contains("application/json")) {
                        candidateConn.disconnect()
                        sawHtmlOrJson = true
                        continue
                    }
                    chosenConn = candidateConn
                    break@outer
                } else {
                    lastHttpStatus = status
                    candidateConn.disconnect()
                }
            }
        }

        val connection = chosenConn ?: return when {
            sawHtmlOrJson -> VideoDownloadOutcome.Error("This link returned a web page instead of a video stream.")
            lastHttpStatus > 0 -> VideoDownloadOutcome.Error("Server returned HTTP $lastHttpStatus while downloading video.")
            else -> VideoDownloadOutcome.Error("Unable to connect to video stream. Please check your connection or retry.")
        }

        try {
            val contentType = (connection.contentType ?: "").lowercase()
            val totalBytes = connection.contentLengthLong.takeIf { it > 0L } ?: hintTotalBytes
            if (totalBytes > 0L) {
                checkAvailableSpaceForDestination(
                    context = context,
                    customTreeUri = customTreeUri,
                    defaultFolderName = targetFolderName,
                    requiredBytes = totalBytes + 16L * 1024L * 1024L
                )
            }
            val ext = guessFileExtension(connection.url.toString(), contentType)
            val displayName = buildDisplayName(baseTitle, qualityLabel, ext)
            var writtenBytes = 0L

            val savedLocation = saveToConfiguredDownloadLocation(
                context = context,
                customTreeUri = customTreeUri,
                defaultFolderName = targetFolderName,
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
                    "Saved to $displayFolder: $displayName",
                    notificationId
                )
                VideoDownloadOutcome.Success(
                    savedDisplayName = displayName,
                    folderName = displayFolder,
                    savedMediaUri = savedLocation.uriString,
                    savedFilePath = savedLocation.filePath,
                    totalBytes = finalSize
                )
            } else {
                VideoDownloadOutcome.Error("Storage unavailable to save downloaded video.")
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
        val chosen = if (externalTmp != null && externalTmp.usableSpace > cacheTmp.usableSpace) {
            externalTmp
        } else {
            cacheTmp
        }
        val now = System.currentTimeMillis()
        if (now - lastTempSweepMs > 15L * 60L * 1000L) {
            lastTempSweepMs = now
            val cutoff = now - 3L * 60L * 60L * 1000L
            runCatching {
                chosen.listFiles()?.forEach { f ->
                    if (f.isFile && f.lastModified() in 1L until cutoff) {
                        f.delete()
                    }
                }
            }
        }
        return chosen
    }

    private fun downloadAndSaveRealMp3(
        context: Context,
        streamUrl: String,
        headers: Map<String, String>,
        baseTitle: String,
        targetFolderName: String,
        customTreeUri: String?,
        notificationId: Int,
        onProgress: (DownloadProgressInfo) -> Unit
    ): VideoDownloadOutcome {
        val tempDir = pickTempDownloadDir(context)
        val stamp = System.nanoTime()
        val tempRaw = File(tempDir, "mp3_src_$stamp.tmp")
        val tempMp3 = File(tempDir, "mp3_out_$stamp.mp3")
        val hintTotalBytes = extractClenFromUrl(streamUrl)
        if (hintTotalBytes > 0L) {
            checkAvailableSpace(tempDir, hintTotalBytes + 24L * 1024L * 1024L)
        }
        return try {
            val dlRes = downloadToTempFileWithStatus(streamUrl, headers, tempRaw) { info ->
                val scaledPct = ((info.percent * 74) / 100).coerceIn(1, 74)
                onProgress(
                    info.copy(
                        percent = scaledPct,
                        phaseLabel = null
                    )
                )
            }
            if (!dlRes.success || !tempRaw.exists() || tempRaw.length() <= 0L) {
                return when {
                    dlRes.isHtmlOrJson -> VideoDownloadOutcome.Error("This link returned a web page instead of an audio stream.")
                    dlRes.lastHttpStatus > 0 -> VideoDownloadOutcome.Error("Server returned HTTP ${dlRes.lastHttpStatus} while downloading audio.")
                    else -> VideoDownloadOutcome.Error("Unable to download audio stream. Please check your connection or retry.")
                }
            }

            val rawBytes = tempRaw.length()
            onProgress(
                DownloadProgressInfo(
                    percent = 75,
                    downloadedBytes = rawBytes,
                    totalBytes = rawBytes,
                    phaseLabel = "Converting to MP3..."
                )
            )
            var lastConvReport = -1
            val converted = AudioToMp3Converter.convertFileToMp3(
                inputFile = tempRaw,
                outputMp3File = tempMp3,
                title = baseTitle.ifBlank { null },
                bitrateKbps = 192
            ) { convPct ->
                if (convPct - lastConvReport >= 3 || convPct >= 100) {
                    lastConvReport = convPct
                    val pct = 75 + ((convPct * 20) / 100).coerceIn(0, 20)
                    onProgress(
                        DownloadProgressInfo(
                            percent = pct,
                            downloadedBytes = rawBytes,
                            totalBytes = rawBytes,
                            phaseLabel = "Converting to MP3 ($convPct%)..."
                        )
                    )
                }
            }
            runCatching { tempRaw.delete() }

            if (!converted || !AudioToMp3Converter.looksLikeValidMp3(tempMp3)) {
                return VideoDownloadOutcome.Error("Unable to convert downloaded track into a playable MP3 audio file.")
            }

            val finalBytes = tempMp3.length()
            val displayFolder = resolveEffectiveFolderLabel(context, customTreeUri, targetFolderName)
            checkAvailableSpaceForDestination(
                context = context,
                customTreeUri = customTreeUri,
                defaultFolderName = targetFolderName,
                requiredBytes = finalBytes + 4L * 1024L * 1024L,
                isAudio = true
            )
            onProgress(
                DownloadProgressInfo(
                    percent = 96,
                    downloadedBytes = finalBytes,
                    totalBytes = finalBytes,
                    phaseLabel = "Saving MP3 (${formatBytes(finalBytes)})..."
                )
            )
            val displayName = buildDisplayName(baseTitle, "MP3", "mp3")
            val savedLocation = saveToConfiguredDownloadLocation(
                context = context,
                customTreeUri = customTreeUri,
                defaultFolderName = targetFolderName,
                displayName = displayName,
                mimeType = "audio/mpeg"
            ) { out ->
                FileInputStream(tempMp3).use { input ->
                    val buf = ByteArray(128 * 1024)
                    while (true) {
                        ensureNotCancelled()
                        val read = input.read(buf)
                        if (read <= 0) break
                        out.write(buf, 0, read)
                    }
                    out.flush()
                }
            }
            if (savedLocation == null) {
                return VideoDownloadOutcome.Error("Storage unavailable to save downloaded MP3 audio.")
            }
            onProgress(DownloadProgressInfo(percent = 100, downloadedBytes = finalBytes, totalBytes = finalBytes))
            postCompletionNotification(
                context,
                "MP3 Complete (${formatBytes(finalBytes)})",
                "Saved to $displayFolder: $displayName",
                notificationId
            )
            VideoDownloadOutcome.Success(
                savedDisplayName = displayName,
                folderName = displayFolder,
                savedMediaUri = savedLocation.uriString,
                savedFilePath = savedLocation.filePath,
                totalBytes = finalBytes
            )
        } finally {
            runCatching { tempRaw.delete() }
            runCatching { tempMp3.delete() }
        }
    }

    private data class TempDownloadResult(
        val success: Boolean,
        val lastHttpStatus: Int = -1,
        val isHtmlOrJson: Boolean = false
    )

    private fun downloadAndMuxAdaptiveMp4(
        context: Context,
        videoUrl: String,
        audioUrl: String,
        headers: Map<String, String>,
        baseTitle: String,
        qualityLabel: String,
        targetFolderName: String,
        customTreeUri: String? = null,
        onProgress: (DownloadProgressInfo) -> Unit
    ): VideoDownloadOutcome {
        val tempDir = pickTempDownloadDir(context)
        val estimatedVideoTotal = extractClenFromUrl(videoUrl)
        val estimatedAudioTotal = extractClenFromUrl(audioUrl)
        val combinedHint = if (estimatedVideoTotal > 0L && estimatedAudioTotal > 0L) {
            estimatedVideoTotal + estimatedAudioTotal
        } else {
            -1L
        }
        if (combinedHint > 0L) {
            // Need temp tracks + muxed output simultaneously (~2.05x) on tempDir
            checkAvailableSpace(tempDir, (combinedHint * 21L) / 10L + 32L * 1024L * 1024L)
        }

        val stamp = System.nanoTime()
        val tempVideo = File(tempDir, "v_$stamp.mp4")
        val tempAudio = File(tempDir, "a_$stamp.m4a")
        val tempMuxed = File(tempDir, "m_$stamp.mp4")
        return try {
            var videoBytes = 0L
            val vRes = downloadToTempFileWithStatus(videoUrl, headers, tempVideo) { info ->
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
            if (!vRes.success || tempVideo.length() <= 0L) {
                return if (vRes.lastHttpStatus > 0) {
                    VideoDownloadOutcome.Error("Server returned HTTP ${vRes.lastHttpStatus} while downloading video.")
                } else {
                    VideoDownloadOutcome.Error("Unable to download adaptive video stream.")
                }
            }

            var audioBytes = 0L
            val aRes = downloadToTempFileWithStatus(audioUrl, headers, tempAudio) { info ->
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
            if (!aRes.success || tempAudio.length() <= 0L) {
                return if (aRes.lastHttpStatus > 0) {
                    VideoDownloadOutcome.Error("Server returned HTTP ${aRes.lastHttpStatus} while downloading video.")
                } else {
                    VideoDownloadOutcome.Error("Unable to download adaptive audio stream.")
                }
            }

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

            if (!tempMuxed.exists() || tempMuxed.length() <= 0L) {
                return VideoDownloadOutcome.Error("Unable to finalize adaptive video file.")
            }

            val finalBytes = tempMuxed.length()
            onProgress(
                DownloadProgressInfo(
                    percent = 96,
                    downloadedBytes = finalBytes,
                    totalBytes = finalBytes,
                    phaseLabel = "Saving (${formatBytes(finalBytes)})..."
                )
            )
            val displayFolder = resolveEffectiveFolderLabel(context, customTreeUri, targetFolderName)
            checkAvailableSpaceForDestination(
                context = context,
                customTreeUri = customTreeUri,
                defaultFolderName = targetFolderName,
                requiredBytes = finalBytes + 16L * 1024L * 1024L
            )
            val displayName = buildDisplayName(baseTitle, qualityLabel, "mp4")
            val savedLocation = saveToConfiguredDownloadLocation(
                context = context,
                customTreeUri = customTreeUri,
                defaultFolderName = targetFolderName,
                displayName = displayName,
                mimeType = "video/mp4"
            ) { out ->
                FileInputStream(tempMuxed).use { input ->
                    val buffer = ByteArray(256 * 1024)
                    var copied = 0L
                    var lastSaveUpdateNs = System.nanoTime()
                    while (true) {
                        ensureNotCancelled()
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
                    folderName = displayFolder,
                    savedMediaUri = it.uriString,
                    savedFilePath = it.filePath,
                    totalBytes = finalBytes
                )
            } ?: VideoDownloadOutcome.Error("Storage unavailable to save downloaded video.")
        } catch (t: Throwable) {
            if (t is CancellationException || t is InsufficientStorageException) throw t
            VideoDownloadOutcome.Error(t.localizedMessage ?: "Unable to download adaptive video stream.")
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
        customTreeUri: String? = null,
        onProgress: (DownloadProgressInfo) -> Unit
    ): VideoDownloadOutcome.Success? {
        ensureNotCancelled()
        val headerProfiles = buildHeaderFallbackProfiles(masterOrMediaUrl, headers)
        var workingHeaders = headers
        var playlistText = ""
        for (hdrProfile in headerProfiles) {
            val text = fetchTextBody(masterOrMediaUrl, hdrProfile, maxChars = 512_000)
            if (text.isNotBlank() && text.contains("#EXTM3U", ignoreCase = true)) {
                playlistText = text
                workingHeaders = hdrProfile
                break
            }
        }
        if (playlistText.isBlank()) return null

        val isMp3 = isMp3Quality(qualityLabel)
        val targetHeight = targetHeightForQuality(qualityLabel)
        val (videoPlaylistUrl, audioPlaylistUrl) = if (playlistText.contains("#EXT-X-STREAM-INF")) {
            selectHlsPlaylistVariants(masterOrMediaUrl, playlistText, targetHeight)
        } else {
            masterOrMediaUrl to null
        }
        val primaryPlaylistUrl = if (isMp3 && !audioPlaylistUrl.isNullOrBlank()) {
            audioPlaylistUrl
        } else {
            videoPlaylistUrl
        }
        if (primaryPlaylistUrl.isNullOrBlank()) return null

        val mediaPlaylist = if (primaryPlaylistUrl == masterOrMediaUrl) {
            playlistText
        } else {
            fetchTextBody(primaryPlaylistUrl, workingHeaders, maxChars = 1_536_000).ifBlank {
                headerProfiles.firstNotNullOfOrNull { hdrProfile ->
                    fetchTextBody(primaryPlaylistUrl, hdrProfile, maxChars = 1_536_000)
                        .takeIf { it.isNotBlank() }
                        ?.also { workingHeaders = hdrProfile }
                }.orEmpty()
            }
        }
        if (mediaPlaylist.isBlank()) return null

        val videoSegments = parseHlsMediaSegments(primaryPlaylistUrl, mediaPlaylist)
        if (videoSegments.segmentUrls.isEmpty()) return null

        val tempDir = pickTempDownloadDir(context)
        val isFmp4 = !videoSegments.initMapUrl.isNullOrBlank() ||
            videoSegments.segmentUrls.first().lowercase().contains(".m4s") ||
            videoSegments.segmentUrls.first().lowercase().contains(".mp4")

        val stamp = System.nanoTime()
        val tempVideo = File(tempDir, "hls_v_$stamp.${if (isFmp4) "mp4" else "ts"}")
        val tempAudio = File(tempDir, "hls_a_$stamp.m4a")
        val tempMuxed = File(tempDir, "hls_m_$stamp.mp4")
        val tempMp3 = File(tempDir, "hls_mp3_$stamp.mp3")

        return try {
            val audioSegments = if (!isMp3 && !audioPlaylistUrl.isNullOrBlank()) {
                val audioText = fetchTextBody(audioPlaylistUrl, workingHeaders, maxChars = 1_536_000)
                if (audioText.isNotBlank()) parseHlsMediaSegments(audioPlaylistUrl, audioText) else null
            } else {
                null
            }

            val hasAudioTrack = audioSegments != null && audioSegments.segmentUrls.isNotEmpty()
            val vWeight = when {
                isMp3 -> 74f
                hasAudioTrack -> 70f
                else -> 95f
            }
            var vBytes = 0L

            if (!downloadHlsSegmentsToFile(videoSegments, workingHeaders, tempVideo) { pct, bytes, speed ->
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

            if (isMp3) {
                onProgress(
                    DownloadProgressInfo(
                        percent = 75,
                        downloadedBytes = tempVideo.length(),
                        totalBytes = tempVideo.length(),
                        phaseLabel = "Converting to MP3..."
                    )
                )
                val converted = AudioToMp3Converter.convertFileToMp3(
                    inputFile = tempVideo,
                    outputMp3File = tempMp3,
                    title = baseTitle.ifBlank { null },
                    bitrateKbps = 192
                ) { convPct ->
                    onProgress(
                        DownloadProgressInfo(
                            percent = 75 + ((convPct * 20) / 100).coerceIn(0, 20),
                            downloadedBytes = tempVideo.length(),
                            totalBytes = tempVideo.length(),
                            phaseLabel = "Converting to MP3 ($convPct%)..."
                        )
                    )
                }
                if (!converted || !AudioToMp3Converter.looksLikeValidMp3(tempMp3)) {
                    return null
                }
                finalFile = tempMp3
                finalExt = "mp3"
                finalMime = "audio/mpeg"
            } else if (isFmp4 && audioSegments != null && audioSegments.segmentUrls.isNotEmpty()) {
                val aOk = downloadHlsSegmentsToFile(audioSegments, workingHeaders, tempAudio) { pct, bytes, speed ->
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
                    }.onFailure { if (it is CancellationException) throw it }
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
            val displayFolder = resolveEffectiveFolderLabel(context, customTreeUri, targetFolderName)
            checkAvailableSpaceForDestination(
                context = context,
                customTreeUri = customTreeUri,
                defaultFolderName = targetFolderName,
                requiredBytes = finalBytes + if (isMp3) 4L * 1024L * 1024L else 16L * 1024L * 1024L,
                isAudio = isMp3
            )
            val displayName = buildDisplayName(baseTitle, qualityLabel, finalExt)
            val savedLocation = saveToConfiguredDownloadLocation(
                context = context,
                customTreeUri = customTreeUri,
                defaultFolderName = targetFolderName,
                displayName = displayName,
                mimeType = finalMime
            ) { out ->
                FileInputStream(finalFile).use { input ->
                    val buf = ByteArray(128 * 1024)
                    while (true) {
                        ensureNotCancelled()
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
                    folderName = displayFolder,
                    savedMediaUri = it.uriString,
                    savedFilePath = it.filePath,
                    totalBytes = finalBytes
                )
            }
        } catch (t: Throwable) {
            if (t is CancellationException || t is InsufficientStorageException) throw t
            null
        } finally {
            runCatching { tempVideo.delete() }
            runCatching { tempAudio.delete() }
            runCatching { tempMuxed.delete() }
            runCatching { tempMp3.delete() }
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

    internal fun downloadHlsSegmentsToFile(
        segments: HlsMediaSegments,
        headers: Map<String, String>,
        destFile: File,
        onSegmentProgress: (Int, Long, Long) -> Unit = { _, _, _ -> }
    ): Boolean {
        val urls = buildList {
            if (!segments.initMapUrl.isNullOrBlank()) add(segments.initMapUrl)
            addAll(segments.segmentUrls)
        }
        if (urls.isEmpty()) return false
        return try {
            var totalDownloaded = 0L
            val startTimeNs = System.nanoTime()
            var lastReportNs = startTimeNs
            FileOutputStream(destFile).use { out ->
                val buf = ByteArray(64 * 1024)
                urls.forEachIndexed { idx, segUrl ->
                    ensureNotCancelled()
                    var segOk = false
                    var segBuffer: java.io.ByteArrayOutputStream? = null
                    val headerProfiles = buildHeaderFallbackProfiles(segUrl, headers)
                    var segHeaderIdx = 0
                    for (attempt in 1..4) {
                        ensureNotCancelled()
                        val segHeaders = headerProfiles[segHeaderIdx % headerProfiles.size]
                        val hop = openFollowingRedirects(
                            startUrl = segUrl,
                            baseHeaders = segHeaders,
                            connectTimeoutMs = 10_000,
                            readTimeoutMs = 25_000
                        )
                        val conn = hop.connection
                        if (conn == null) {
                            if (attempt < 4) Thread.sleep(attempt * 400L)
                            continue
                        }
                        try {
                            val code = conn.responseCode
                            if (code !in 200..299) {
                                if (code == 403 || code == 401 || code == 410) {
                                    segHeaderIdx++
                                }
                                if (attempt < 4) Thread.sleep(attempt * 300L)
                                continue
                            }
                            val baos = java.io.ByteArrayOutputStream(64 * 1024)
                            BufferedInputStream(conn.inputStream, 32 * 1024).use { input ->
                                while (true) {
                                    ensureNotCancelled()
                                    val read = input.read(buf)
                                    if (read <= 0) break
                                    baos.write(buf, 0, read)
                                }
                            }
                            if (baos.size() > 0) {
                                segBuffer = baos
                                segOk = true
                                break
                            }
                        } catch (t: Throwable) {
                            if (t is CancellationException) throw t
                            if (attempt < 4) Thread.sleep(attempt * 500L)
                        } finally {
                            conn.disconnect()
                        }
                    }
                    if (!segOk || segBuffer == null) return false
                    segBuffer.writeTo(out)
                    totalDownloaded += segBuffer.size()

                    val nowNs = System.nanoTime()
                    if (idx == urls.lastIndex || (nowNs - lastReportNs) >= 300_000_000L) {
                        lastReportNs = nowNs
                        val pct = (((idx + 1) * 100f) / urls.size).toInt().coerceIn(1, 100)
                        val elapsedSec = ((nowNs - startTimeNs) / 1_000_000_000.0).coerceAtLeast(0.05)
                        val speed = (totalDownloaded / elapsedSec).toLong()
                        onSegmentProgress(pct, totalDownloaded, speed)
                    }
                }
                out.flush()
            }
            destFile.length() > 0L
        } catch (t: Throwable) {
            if (t is CancellationException) throw t
            false
        }
    }

    private data class StreamProbeMeta(
        val totalBytes: Long = -1L,
        val contentType: String = "",
        val isHtmlOrJson: Boolean = false,
        val resolvedUrl: String = "",
        val workingHeaders: Map<String, String>? = null,
        val allProbesForbidden: Boolean = false
    )

    private fun extractClenFromUrl(url: String): Long {
        return Regex("""[?&]clen=(\d+)""").find(url)?.groupValues?.getOrNull(1)?.toLongOrNull() ?: -1L
    }

    internal fun expandUrlEndpointAlternates(url: String): List<String> {
        val out = LinkedHashSet<String>()
        out.add(url)
        val parsed = runCatching { URL(url) }.getOrNull() ?: return out.toList()
        val query = parsed.query.orEmpty()
        if (query.isBlank()) return out.toList()

        val fallbackHost = Regex("""(?:^|&)fallback_host=([^&]+)""").find(query)?.groupValues?.getOrNull(1)
            ?.let { runCatching { URLDecoder.decode(it, "UTF-8") }.getOrDefault(it) }
            ?.trim()
        if (!fallbackHost.isNullOrBlank() && !fallbackHost.equals(parsed.host, ignoreCase = true)) {
            runCatching {
                URL(parsed.protocol, fallbackHost, parsed.port, parsed.file).toString()
            }.getOrNull()?.let { out.add(it) }
        }

        val mnParam = Regex("""(?:^|&)mn=([^&]+)""").find(query)?.groupValues?.getOrNull(1)
            ?.let { runCatching { URLDecoder.decode(it, "UTF-8") }.getOrDefault(it) }
            .orEmpty()
        if (mnParam.contains(',')) {
            val nodes = mnParam.split(',').map { it.trim() }.filter { it.isNotBlank() }
            val currentPrefix = parsed.host.substringBefore("---", "")
            for (node in nodes.drop(1)) {
                val altHost = if (currentPrefix.isNotBlank()) {
                    "$currentPrefix---$node.googlevideo.com"
                } else {
                    "rr1---$node.googlevideo.com"
                }
                if (!altHost.equals(parsed.host, ignoreCase = true)) {
                    runCatching {
                        URL(parsed.protocol, altHost, parsed.port, parsed.file).toString()
                    }.getOrNull()?.let { out.add(it) }
                }
            }
        }
        return out.toList()
    }

    private fun probeStreamMeta(url: String, headers: Map<String, String>): StreamProbeMeta {
        val hintClen = extractClenFromUrl(url)
        val candidateUrls = expandUrlEndpointAlternates(url).take(2)
        val headerProfiles = buildHeaderFallbackProfiles(url, headers)
        var attempts = 0
        var sawAnyAttempt = false
        var allForbidden = true
        for (candidateUrl in candidateUrls) {
            for (hdrProfile in headerProfiles) {
                val probeAttempts = buildList {
                    if (candidateUrl.contains("googlevideo.com", ignoreCase = true) && !candidateUrl.contains("range=", ignoreCase = true)) {
                        val sep = if (candidateUrl.contains('?')) '&' else '?'
                        add("${candidateUrl}${sep}range=0-1" to hdrProfile)
                    } else {
                        add(candidateUrl to (hdrProfile + ("Range" to "bytes=0-1")))
                    }
                }
                for ((probeUrl, probeHeaders) in probeAttempts) {
                    if (++attempts > 8) break
                    sawAnyAttempt = true
                    val hop = openFollowingRedirects(
                        startUrl = probeUrl,
                        baseHeaders = probeHeaders,
                        connectTimeoutMs = 4_000,
                        readTimeoutMs = 5_000,
                        maxConnectAttempts = 1
                    )
                    val conn = hop.connection ?: run {
                        allForbidden = false
                        continue
                    }
                    try {
                        val code = conn.responseCode
                        val ct = (conn.contentType ?: "").lowercase()
                        if (ct.contains("text/html") || ct.contains("application/json")) {
                            return StreamProbeMeta(contentType = ct, isHtmlOrJson = true, resolvedUrl = candidateUrl)
                        }
                        if (code !in 200..299 && code != 206) {
                            if (code != 403 && code != 401 && code != 410) {
                                allForbidden = false
                            }
                            continue
                        }
                        val contentRange = conn.getHeaderField("Content-Range")
                        val rangeTotal = contentRange?.substringAfterLast('/')?.toLongOrNull() ?: -1L
                        val fullLen = when {
                            rangeTotal > 0L -> rangeTotal
                            probeUrl == candidateUrl && conn.contentLengthLong > 0L -> conn.contentLengthLong
                            else -> hintClen
                        }
                        return StreamProbeMeta(
                            totalBytes = fullLen,
                            contentType = ct,
                            resolvedUrl = candidateUrl,
                            workingHeaders = hdrProfile,
                            allProbesForbidden = false
                        )
                    } catch (_: IOException) {
                        allForbidden = false
                        continue
                    } finally {
                        conn.disconnect()
                    }
                }
            }
        }
        return StreamProbeMeta(
            totalBytes = hintClen,
            resolvedUrl = url,
            allProbesForbidden = sawAnyAttempt && allForbidden
        )
    }

    private fun downloadRangeChunksToOutput(
        url: String,
        headers: Map<String, String>,
        knownTotalBytes: Long,
        output: java.io.OutputStream,
        onProgress: (DownloadProgressInfo) -> Unit
    ): Long {
        val chunkSize = 5L * 1024L * 1024L // 5 MB chunks avoid ~10MB burst throttling while staying fast for 4h+ videos
        val endpointAlternates = expandUrlEndpointAlternates(url)
        val headerProfiles = buildHeaderFallbackProfiles(url, headers)
        var endpointIdx = 0
        var headerIdx = 0
        var forceHeaderRange = false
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
            ensureNotCancelled()
            val end = if (totalBytes > 0L) {
                minOf(offset + chunkSize - 1L, totalBytes - 1L)
            } else {
                offset + chunkSize - 1L
            }
            val expectedChunkLen = end - offset + 1L
            var chunkSucceeded = false
            var attempt = 0
            val maxAttempts = maxOf(8, endpointAlternates.size * headerProfiles.size * 2 + 2)
            while (attempt < maxAttempts && !chunkSucceeded) {
                ensureNotCancelled()
                attempt++
                val activeBaseUrl = endpointAlternates[endpointIdx % endpointAlternates.size]
                val activeBaseHeaders = headerProfiles[headerIdx % headerProfiles.size]
                val isGooglevideoQueryRange = !forceHeaderRange &&
                    activeBaseUrl.contains("googlevideo.com", ignoreCase = true) &&
                    !activeBaseUrl.contains("range=", ignoreCase = true)
                val reqUrl = if (isGooglevideoQueryRange) {
                    val sep = if (activeBaseUrl.contains('?')) '&' else '?'
                    "$activeBaseUrl${sep}range=$offset-$end"
                } else {
                    activeBaseUrl
                }
                val chunkHeaders = if (isGooglevideoQueryRange) activeBaseHeaders else activeBaseHeaders + ("Range" to "bytes=$offset-$end")
                val hop = openFollowingRedirects(
                    startUrl = reqUrl,
                    baseHeaders = chunkHeaders,
                    connectTimeoutMs = 5_000,
                    readTimeoutMs = 12_000,
                    maxConnectAttempts = 1
                )
                val conn = hop.connection
                if (conn == null) {
                    if (endpointAlternates.size > 1) endpointIdx++
                    if (attempt >= maxAttempts) error("Chunk connection failed at byte $offset")
                    Thread.sleep((attempt * 350L).coerceAtMost(2000L))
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
                        if (code == 403 || code == 401 || code == 410) {
                            // Failover smoothly across header profiles, range styles, and alternate CDN endpoints before giving up
                            when {
                                !forceHeaderRange && activeBaseUrl.contains("googlevideo.com", ignoreCase = true) -> {
                                    forceHeaderRange = true
                                }
                                headerIdx + 1 < headerProfiles.size -> {
                                    headerIdx++
                                    forceHeaderRange = false
                                }
                                endpointIdx + 1 < endpointAlternates.size -> {
                                    endpointIdx++
                                    headerIdx = 0
                                    forceHeaderRange = false
                                }
                                else -> {
                                    error("HTTP $code during chunked download at byte $offset")
                                }
                            }
                            continue
                        }
                        if (endpointAlternates.size > 1) endpointIdx++
                        if (attempt >= maxAttempts) error("HTTP $code during chunked download at byte $offset")
                        Thread.sleep((attempt * 450L).coerceAtMost(2000L))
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
                    } else if (code == 200 && offset == 0L && !isGooglevideoQueryRange && conn.contentLengthLong > 0L) {
                        totalBytes = conn.contentLengthLong
                    }

                    var chunkBytesRead = 0L
                    var ioFailedMidChunk = false
                    try {
                        BufferedInputStream(conn.inputStream, 64 * 1024).use { input ->
                            while (true) {
                                ensureNotCancelled()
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
                    } catch (t: Throwable) {
                        if (t is CancellationException) throw t
                        ioFailedMidChunk = true
                        if (endpointAlternates.size > 1) endpointIdx++
                        if (chunkBytesRead <= 0L && attempt >= maxAttempts) throw t
                    }

                    offset += chunkBytesRead
                    if (!ioFailedMidChunk && chunkBytesRead > 0L) {
                        chunkSucceeded = true
                        if (code == 200 && !isGooglevideoQueryRange && (chunkBytesRead > expectedChunkLen || (totalBytes in 1L..offset))) {
                            totalBytes = offset
                            break
                        }
                    } else if (ioFailedMidChunk && chunkBytesRead > 0L) {
                        break
                    } else if (!ioFailedMidChunk && chunkBytesRead == 0L) {
                        if (totalBytes > 0L && offset >= totalBytes) {
                            chunkSucceeded = true
                        } else if (attempt >= maxAttempts) {
                            error("Empty stream chunk at byte $offset")
                        } else {
                            if (endpointAlternates.size > 1) endpointIdx++
                            Thread.sleep((attempt * 400L).coerceAtMost(2000L))
                        }
                    }
                } finally {
                    conn.disconnect()
                }
            }
            if (!chunkSucceeded && offset <= 0L && attempt >= maxAttempts) {
                error("Failed downloading chunk at byte $offset")
            }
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

    private fun downloadToTempFileWithStatus(
        url: String,
        headers: Map<String, String>,
        dest: File,
        onProgress: (DownloadProgressInfo) -> Unit
    ): TempDownloadResult {
        ensureNotCancelled()
        val hintTotal = extractClenFromUrl(url)
        val useChunked = url.contains("googlevideo.com", ignoreCase = true) || hintTotal > 8L * 1024L * 1024L
        if (useChunked) {
            val meta = probeStreamMeta(url, headers)
            if (meta.isHtmlOrJson) return TempDownloadResult(success = false, isHtmlOrJson = true)
            val totalKnown = meta.totalBytes.takeIf { it > 0L } ?: hintTotal
            val activeUrl = meta.resolvedUrl.ifBlank { url }
            val activeHeaders = meta.workingHeaders ?: headers
            if (totalKnown > 0L && !meta.allProbesForbidden) {
                val ok = runCatching {
                    FileOutputStream(dest).use { out ->
                        downloadRangeChunksToOutput(activeUrl, activeHeaders, totalKnown, out, onProgress)
                    }
                    dest.length() > 0L
                }.onFailure {
                    if (it is CancellationException) {
                        runCatching { dest.delete() }
                        throw it
                    }
                }.getOrDefault(false)
                if (ok) return TempDownloadResult(success = true)
                runCatching { dest.delete() }
            }
        }

        val headerProfiles = buildHeaderFallbackProfiles(url, headers)
        var lastHttpStatus = -1
        var sawHtmlOrJson = false
        for (epUrl in expandUrlEndpointAlternates(url)) {
            for (hdrProfile in headerProfiles) {
                val connResult = openFollowingRedirects(
                    startUrl = epUrl,
                    baseHeaders = hdrProfile,
                    connectTimeoutMs = 5_000,
                    readTimeoutMs = 12_000,
                    maxConnectAttempts = 1
                )
                val conn = connResult.connection ?: continue
                val ok = try {
                    val code = conn.responseCode
                    if (code !in 200..299) {
                        lastHttpStatus = code
                        false
                    } else {
                        val ct = (conn.contentType ?: "").lowercase()
                        if (ct.contains("text/html") || ct.contains("application/json")) {
                            sawHtmlOrJson = true
                            false
                        } else {
                            val total = conn.contentLengthLong.takeIf { it > 0L } ?: hintTotal
                            FileOutputStream(dest).use { out ->
                                copyStreamWithProgress(conn, total, out, onProgress)
                            }
                            dest.length() > 0L
                        }
                    }
                } catch (t: Throwable) {
                    if (t is CancellationException) throw t
                    runCatching { dest.delete() }
                    false
                } finally {
                    conn.disconnect()
                }
                if (ok) return TempDownloadResult(success = true)
            }
        }
        return TempDownloadResult(
            success = false,
            lastHttpStatus = lastHttpStatus,
            isHtmlOrJson = sawHtmlOrJson
        )
    }

    /**
     * Produces chronological interleaved track selections (true = VIDEO, false = AUDIO)
     * so long-form 15m–4h adaptive streams mux with near-zero native buffer bloat.
     */
    internal fun buildInterleavedTrackSchedule(
        videoPtsUs: List<Long>,
        audioPtsUs: List<Long>
    ): List<Pair<Boolean, Long>> {
        val result = ArrayList<Pair<Boolean, Long>>(videoPtsUs.size + audioPtsUs.size)
        var vi = 0
        var ai = 0
        while (vi < videoPtsUs.size || ai < audioPtsUs.size) {
            val pickVideo = vi < videoPtsUs.size && (ai >= audioPtsUs.size || videoPtsUs[vi] <= audioPtsUs[ai])
            if (pickVideo) {
                result.add(true to videoPtsUs[vi])
                vi++
            } else {
                result.add(false to audioPtsUs[ai])
                ai++
            }
        }
        return result
    }

    private fun mapMediaExtractorFlags(extractorFlags: Int): Int {
        var codecFlags = 0
        if ((extractorFlags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0) {
            codecFlags = codecFlags or MediaCodec.BUFFER_FLAG_KEY_FRAME
        }
        if ((extractorFlags and MediaExtractor.SAMPLE_FLAG_PARTIAL_FRAME) != 0) {
            codecFlags = codecFlags or MediaCodec.BUFFER_FLAG_PARTIAL_FRAME
        }
        return codecFlags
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
        var muxerStarted = false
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
            muxerStarted = true

            val vMaxIn = if (vFormat.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) {
                vFormat.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE)
            } else {
                0
            }
            val aMaxIn = if (aFormat.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) {
                aFormat.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE)
            } else {
                0
            }
            var buffer = ByteBuffer.allocate(maxOf(4 * 1024 * 1024, vMaxIn, aMaxIn))
            val bufferInfo = MediaCodec.BufferInfo()
            var lastMuxPct = -1

            fun readSampleSafe(extractor: MediaExtractor): Int {
                while (true) {
                    buffer.clear()
                    return try {
                        extractor.readSampleData(buffer, 0)
                    } catch (_: IllegalArgumentException) {
                        val nextCap = (buffer.capacity() * 2).coerceAtMost(32 * 1024 * 1024)
                        if (nextCap <= buffer.capacity()) throw IllegalStateException("Frame exceeds 32MB muxer limit")
                        buffer = ByteBuffer.allocate(nextCap)
                        continue
                    }
                }
            }

            var nextVTime = videoExtractor.sampleTime
            var nextATime = audioExtractor.sampleTime
            while (nextVTime >= 0L || nextATime >= 0L) {
                ensureNotCancelled()
                val writeVideo = nextVTime >= 0L && (nextATime < 0L || nextVTime <= nextATime)
                if (writeVideo) {
                    val sampleSize = readSampleSafe(videoExtractor)
                    if (sampleSize < 0) {
                        nextVTime = -1L
                        continue
                    }
                    val ptsUs = nextVTime.coerceAtLeast(0L)
                    bufferInfo.set(0, sampleSize, ptsUs, mapMediaExtractorFlags(videoExtractor.sampleFlags))
                    muxer.writeSampleData(vTrackDst, buffer, bufferInfo)
                    if (totalDurationUs > 0L) {
                        val pct = ((ptsUs * 100L) / totalDurationUs).toInt().coerceIn(0, 99)
                        if (pct - lastMuxPct >= 4) {
                            lastMuxPct = pct
                            onMuxProgress(pct)
                        }
                    }
                    videoExtractor.advance()
                    nextVTime = videoExtractor.sampleTime
                } else {
                    val sampleSize = readSampleSafe(audioExtractor)
                    if (sampleSize < 0) {
                        nextATime = -1L
                        continue
                    }
                    val ptsUs = nextATime.coerceAtLeast(0L)
                    bufferInfo.set(0, sampleSize, ptsUs, mapMediaExtractorFlags(audioExtractor.sampleFlags))
                    muxer.writeSampleData(aTrackDst, buffer, bufferInfo)
                    if (totalDurationUs > 0L) {
                        val pct = ((ptsUs * 100L) / totalDurationUs).toInt().coerceIn(0, 99)
                        if (pct - lastMuxPct >= 4) {
                            lastMuxPct = pct
                            onMuxProgress(pct)
                        }
                    }
                    audioExtractor.advance()
                    nextATime = audioExtractor.sampleTime
                }
            }
            onMuxProgress(100)
        } finally {
            if (muxerStarted) {
                runCatching { muxer?.stop() }
            }
            runCatching { muxer?.release() }
            runCatching { videoExtractor.release() }
            runCatching { audioExtractor.release() }
        }
    }

    private class CountingOutputStream(delegate: OutputStream) : FilterOutputStream(delegate) {
        var bytesWritten: Long = 0L
            private set

        override fun write(b: Int) {
            out.write(b)
            bytesWritten++
        }

        override fun write(b: ByteArray, off: Int, len: Int) {
            out.write(b, off, len)
            if (len > 0) bytesWritten += len
        }
    }

    private fun saveToConfiguredDownloadLocation(
        context: Context,
        customTreeUri: String?,
        defaultFolderName: String,
        displayName: String,
        mimeType: String,
        writer: (java.io.OutputStream) -> Unit
    ): SavedMediaLocation? {
        if (!customTreeUri.isNullOrBlank()) {
            val treeUri = Uri.parse(customTreeUri)
            if (treeUri.scheme.equals("file", ignoreCase = true)) {
                val targetDir = File(treeUri.path ?: "")
                if (!targetDir.exists() && !targetDir.mkdirs()) {
                    throw IOException("Unable to access download folder: ${targetDir.absolutePath}")
                }
                val outFile = File(targetDir, displayName)
                try {
                    val counting = CountingOutputStream(FileOutputStream(outFile))
                    counting.use { out -> writer(out) }
                    if (counting.bytesWritten <= 0L && outFile.length() <= 0L) {
                        runCatching { outFile.delete() }
                        throw IOException("No video bytes were written to file.")
                    }
                } catch (t: Throwable) {
                    runCatching { outFile.delete() }
                    throw t
                }
                MediaScannerConnection.scanFile(context, arrayOf(outFile.absolutePath), arrayOf(mimeType), null)
                return SavedMediaLocation(
                    uriString = Uri.fromFile(outFile).toString(),
                    filePath = outFile.absolutePath
                )
            }
            if (treeUri.scheme.equals("content", ignoreCase = true)) {
                val resolver = context.contentResolver
                val docId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull()
                    ?: throw IOException("Selected storage folder permission is invalid. Please re-select it in Download Settings.")
                val parentDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                val createdDocUri = runCatching {
                    DocumentsContract.createDocument(resolver, parentDocUri, mimeType, displayName)
                }.getOrNull()
                    ?: throw IOException("Selected storage folder is unavailable or permission was revoked. Please re-select the folder in Download Settings.")
                try {
                    val rawOs = runCatching { resolver.openOutputStream(createdDocUri, "w") }.getOrNull()
                        ?: resolver.openOutputStream(createdDocUri)
                        ?: throw IOException("Unable to write to selected storage folder.")
                    val counting = CountingOutputStream(rawOs)
                    counting.use { out -> writer(out) }
                    if (counting.bytesWritten <= 0L) {
                        runCatching { DocumentsContract.deleteDocument(resolver, createdDocUri) }
                        throw IOException("No video bytes were written to selected storage.")
                    }
                    return SavedMediaLocation(uriString = createdDocUri.toString(), filePath = null)
                } catch (t: Throwable) {
                    runCatching { DocumentsContract.deleteDocument(resolver, createdDocUri) }
                    throw t
                }
            }
        }
        return saveToPublicMoviesFolder(
            context = context,
            folderName = defaultFolderName,
            displayName = displayName,
            mimeType = mimeType,
            writer = writer
        )
    }

    private fun saveToPublicMoviesFolder(
        context: Context,
        folderName: String,
        displayName: String,
        mimeType: String,
        writer: (java.io.OutputStream) -> Unit
    ): SavedMediaLocation? {
        val isAudio = mimeType.startsWith("audio/", ignoreCase = true)
        val relativeParent = if (isAudio) Environment.DIRECTORY_MUSIC else Environment.DIRECTORY_MOVIES
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                if (isAudio) {
                    put(MediaStore.Audio.Media.DISPLAY_NAME, displayName)
                    put(MediaStore.Audio.Media.MIME_TYPE, mimeType)
                    put(MediaStore.Audio.Media.RELATIVE_PATH, "$relativeParent/$folderName")
                    put(MediaStore.Audio.Media.IS_PENDING, 1)
                } else {
                    put(MediaStore.Video.Media.DISPLAY_NAME, displayName)
                    put(MediaStore.Video.Media.MIME_TYPE, mimeType)
                    put(MediaStore.Video.Media.RELATIVE_PATH, "$relativeParent/$folderName")
                    put(MediaStore.Video.Media.IS_PENDING, 1)
                }
            }
            val resolver = context.contentResolver
            val collectionUri = if (isAudio) {
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
            } else {
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI
            }
            val itemUri = resolver.insert(collectionUri, values)
                ?: return null
            try {
                resolver.openOutputStream(itemUri)?.use { out ->
                    writer(out)
                } ?: run {
                    runCatching { resolver.delete(itemUri, null, null) }
                    return null
                }
                values.clear()
                if (isAudio) {
                    values.put(MediaStore.Audio.Media.IS_PENDING, 0)
                } else {
                    values.put(MediaStore.Video.Media.IS_PENDING, 0)
                }
                resolver.update(itemUri, values, null, null)

                val scannedPath = queryDataPath(context, itemUri, isAudio = isAudio)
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
                Environment.getExternalStoragePublicDirectory(relativeParent),
                folderName
            )
            val targetDir = if (publicDir.exists() || publicDir.mkdirs()) {
                publicDir
            } else {
                File(
                    context.getExternalFilesDir(relativeParent) ?: context.filesDir,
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

    private fun queryDataPath(context: Context, uri: Uri, isAudio: Boolean = false): String? {
        return runCatching {
            @Suppress("DEPRECATION")
            val col = if (isAudio) MediaStore.Audio.Media.DATA else MediaStore.Video.Media.DATA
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
        if (isDirectVideoFileUrl(lower) || isDirectAudioFileUrl(lower)) {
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
                if (contentType.startsWith("video/") ||
                    contentType.startsWith("audio/") ||
                    contentType.contains("application/octet-stream")
                ) {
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
        if (isMp3Quality(qualityLabel)) {
            resolveTikTokViaApi(rawUrl, qualityLabel)?.let { return it }
        }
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
                if (ct.startsWith("video/") || ct.startsWith("audio/") || ct.contains("application/octet-stream")) {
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
            val rawStream = if (isMp3Quality(qualityLabel)) {
                data.optString("music").takeIf { it.isNotBlank() }
                    ?: data.optJSONObject("music_info")?.optString("play")?.takeIf { it.isNotBlank() }
                    ?: listOf("play", "hdplay", "wmplay").firstNotNullOfOrNull { key ->
                        data.optString(key).takeIf { it.isNotBlank() }
                    }
            } else {
                val preferHd = targetHeightForQuality(qualityLabel) >= 480
                val candidates = if (preferHd) {
                    listOf("hdplay", "play", "wmplay")
                } else {
                    listOf("play", "wmplay", "hdplay")
                }
                candidates.firstNotNullOfOrNull { key ->
                    data.optString(key).takeIf { it.isNotBlank() }
                }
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

    private fun buildMatchingYouTubeWebHeaders(pageUrl: String): Map<String, String> {
        val normalized = normalizeYouTubeUrl(pageUrl)
        val parsedOrig = runCatching { URL(pageUrl) }.getOrNull()
        val parsedNorm = runCatching { URL(normalized) }.getOrNull()
        val origHost = parsedOrig?.host?.lowercase().orEmpty()
        val normCookies = readWebViewCookies(normalized)
        val mCookies = readWebViewCookies("https://m.youtube.com")
        val wwwCookies = readWebViewCookies("https://www.youtube.com")
        val useMobileHost = origHost.startsWith("m.youtube.") || (wwwCookies.isBlank() && mCookies.isNotBlank())
        val matchedHost = if (useMobileHost) "m.youtube.com" else "www.youtube.com"
        val origin = "https://$matchedHost"
        val pathAndQuery = parsedNorm?.let { u ->
            buildString {
                append(if (u.path.isNullOrBlank()) "/" else u.path)
                if (!u.query.isNullOrBlank()) append("?${u.query}")
            }
        } ?: "/"
        val referer = "$origin$pathAndQuery"
        val cookies = when {
            useMobileHost -> mCookies.ifBlank { readWebViewCookies(pageUrl) }.ifBlank { normCookies }
            else -> wwwCookies.ifBlank { normCookies }.ifBlank { mCookies }
        }
        return buildMap {
            put("User-Agent", CHROME_MOBILE_UA)
            put("Origin", origin)
            put("Referer", referer)
            if (cookies.isNotBlank()) put("Cookie", cookies)
        }
    }

    private fun buildInnerTubeClients(
        videoId: String,
        stsBlock: String,
        includeSecondary: Boolean
    ): List<InnerTubeClientSpec> {
        val tier1 = listOf(
            InnerTubeClientSpec(
                label = "ANDROID_VR_1_61",
                clientIdNumber = "28",
                clientVersion = "1.61.48",
                userAgent = "com.google.android.apps.youtube.vr.oculus/1.61.48 (Linux; U; Android 12L; Quest 3; Build/SQ3A.220605.009.A1) gzip",
                payloadJson = """{"context":{"client":{"clientName":"ANDROID_VR","clientVersion":"1.61.48","deviceMake":"Oculus","deviceModel":"Quest 3","androidSdkVersion":32,"osName":"Android","osVersion":"12L","hl":"en","gl":"US"}},"videoId":"$videoId","contentCheckOk":true,"racyCheckOk":true}""",
                includeBrowserAuth = false,
                isNativeUnthrottled = true
            ),
            InnerTubeClientSpec(
                label = "ANDROID_VR_1_60",
                clientIdNumber = "28",
                clientVersion = "1.60.19",
                userAgent = "com.google.android.apps.youtube.vr.oculus/1.60.19 (Linux; U; Android 12L; Quest 3; Build/SQ3A.220605.009.A1) gzip",
                payloadJson = """{"context":{"client":{"clientName":"ANDROID_VR","clientVersion":"1.60.19","deviceMake":"Oculus","deviceModel":"Quest 3","androidSdkVersion":32,"osName":"Android","osVersion":"12L","hl":"en","gl":"US"}},"videoId":"$videoId","contentCheckOk":true,"racyCheckOk":true}""",
                includeBrowserAuth = false,
                isNativeUnthrottled = true
            ),
            InnerTubeClientSpec(
                label = "ANDROID_VR_1_56",
                clientIdNumber = "28",
                clientVersion = "1.56.21",
                userAgent = "com.google.android.apps.youtube.vr.oculus/1.56.21 (Linux; U; Android 12L; Quest 3; Build/SQ3A.220605.009.A1) gzip",
                payloadJson = """{"context":{"client":{"clientName":"ANDROID_VR","clientVersion":"1.56.21","deviceMake":"Oculus","deviceModel":"Quest 3","androidSdkVersion":32,"osName":"Android","osVersion":"12L","hl":"en","gl":"US"}},"videoId":"$videoId","contentCheckOk":true,"racyCheckOk":true}""",
                includeBrowserAuth = false,
                isNativeUnthrottled = true
            ),
            InnerTubeClientSpec(
                label = "ANDROID_TESTSUITE",
                clientIdNumber = "30",
                clientVersion = "1.9",
                userAgent = "com.google.android.youtube.testsuite/1.9 (Linux; U; Android 11; Pixel 4)",
                payloadJson = """{"context":{"client":{"clientName":"ANDROID_TESTSUITE","clientVersion":"1.9","androidSdkVersion":30,"hl":"en","gl":"US"}},"videoId":"$videoId","contentCheckOk":true,"racyCheckOk":true}""",
                includeBrowserAuth = false,
                isNativeUnthrottled = true
            ),
            InnerTubeClientSpec(
                label = "IOS",
                clientIdNumber = "5",
                clientVersion = "20.10.4",
                userAgent = "com.google.ios.youtube/20.10.4 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X)",
                payloadJson = """{"context":{"client":{"clientName":"IOS","clientVersion":"20.10.4","deviceMake":"Apple","deviceModel":"iPhone16,2","osName":"iPhone","osVersion":"18.3.2.22D82","hl":"en","gl":"US"}},"videoId":"$videoId","contentCheckOk":true,"racyCheckOk":true}""",
                includeBrowserAuth = false,
                isNativeUnthrottled = true
            ),
            InnerTubeClientSpec(
                label = "ANDROID",
                clientIdNumber = "3",
                clientVersion = "20.10.38",
                userAgent = "com.google.android.youtube/20.10.38 (Linux; U; Android 15; Pixel 9 Pro Build/AP4A.250105.002) gzip",
                payloadJson = """{"context":{"client":{"clientName":"ANDROID","clientVersion":"20.10.38","androidSdkVersion":35,"hl":"en","gl":"US"}},"videoId":"$videoId","contentCheckOk":true,"racyCheckOk":true}""",
                includeBrowserAuth = false,
                isNativeUnthrottled = true
            )
        )
        if (!includeSecondary) return tier1
        return listOf(
            InnerTubeClientSpec(
                label = "TVHTML5",
                clientIdNumber = "7",
                clientVersion = "7.20250312.16.00",
                userAgent = "Mozilla/5.0 (ChromiumStylePlatform) Cobalt/Version",
                payloadJson = """{"context":{"client":{"clientName":"TVHTML5","clientVersion":"7.20250312.16.00","hl":"en","gl":"US"}},"videoId":"$videoId"$stsBlock,"contentCheckOk":true,"racyCheckOk":true}""",
                includeBrowserAuth = true,
                isNativeUnthrottled = false
            ),
            InnerTubeClientSpec(
                label = "TVHTML5_SIMPLY_EMBEDDED",
                clientIdNumber = "85",
                clientVersion = "2.0",
                userAgent = "Mozilla/5.0 (ChromiumStylePlatform) Cobalt/Version",
                payloadJson = """{"context":{"client":{"clientName":"TVHTML5_SIMPLY_EMBEDDED_PLAYER","clientVersion":"2.0","hl":"en","gl":"US"},"thirdParty":{"embedUrl":"https://www.youtube.com/"}},"videoId":"$videoId"$stsBlock,"contentCheckOk":true,"racyCheckOk":true}""",
                includeBrowserAuth = true,
                isNativeUnthrottled = false
            ),
            InnerTubeClientSpec(
                label = "WEB_EMBEDDED",
                clientIdNumber = "56",
                clientVersion = "1.20250312.01.00",
                userAgent = CHROME_MOBILE_UA,
                payloadJson = """{"context":{"client":{"clientName":"WEB_EMBEDDED_PLAYER","clientVersion":"1.20250312.01.00","hl":"en","gl":"US"},"thirdParty":{"embedUrl":"https://www.youtube.com/"}},"videoId":"$videoId"$stsBlock,"contentCheckOk":true,"racyCheckOk":true}""",
                includeBrowserAuth = true,
                isNativeUnthrottled = false
            ),
            InnerTubeClientSpec(
                label = "MWEB",
                clientIdNumber = "2",
                clientVersion = "2.20250312.01.00",
                userAgent = CHROME_MOBILE_UA,
                payloadJson = """{"context":{"client":{"clientName":"MWEB","clientVersion":"2.20250312.01.00","hl":"en","gl":"US"}},"videoId":"$videoId"$stsBlock,"contentCheckOk":true,"racyCheckOk":true}""",
                includeBrowserAuth = true,
                isNativeUnthrottled = false
            ),
            InnerTubeClientSpec(
                label = "WEB_SAFARI",
                clientIdNumber = "1",
                clientVersion = "2.20250312.01.00",
                userAgent = "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.4 Safari/605.1.15",
                payloadJson = """{"context":{"client":{"clientName":"WEB","clientVersion":"2.20250312.01.00","hl":"en","gl":"US"}},"videoId":"$videoId"$stsBlock,"contentCheckOk":true,"racyCheckOk":true}""",
                includeBrowserAuth = true,
                isNativeUnthrottled = false
            )
        )
    }

    private fun innerTubeClientPriority(label: String): Int = when {
        label == "ANDROID_VR_1_61" -> 100
        label == "ANDROID_VR_1_60" -> 98
        label == "ANDROID_VR_1_56" -> 96
        label.startsWith("ANDROID_VR") -> 94
        label == "ANDROID_TESTSUITE" -> 90
        label == "TVHTML5" -> 82
        label == "TVHTML5_SIMPLY_EMBEDDED" -> 80
        label == "IOS" -> 70
        label == "ANDROID" -> 60
        label == "WEB_SAFARI" -> 50
        label == "MWEB" -> 40
        label == "WEB_EMBEDDED" -> 35
        label == "WEBVIEW_CAPTURED" -> 20
        else -> 10
    }

    private fun headersForClient(
        spec: InnerTubeClientSpec,
        cookieHeader: String
    ): Map<String, String> = buildMap {
        put("User-Agent", spec.userAgent)
        if (spec.includeBrowserAuth) {
            val origin = if (spec.label.startsWith("MWEB")) "https://m.youtube.com" else "https://www.youtube.com"
            put("Origin", origin)
            put("Referer", "$origin/")
            if (cookieHeader.isNotBlank()) put("Cookie", cookieHeader)
        }
    }

    private fun invalidateYouTubeVideoCaches(videoId: String) {
        playerSnapshotCache.remove(videoId)
        pageConfigCache.remove(videoId)
    }

    private fun getCachedSnapshots(videoId: String): List<CachedPlayerSnapshot> {
        val now = System.currentTimeMillis()
        val existing = playerSnapshotCache[videoId].orEmpty()
            .filter { (now - it.cachedAtMs) < PLAYER_SNAPSHOT_TTL_MS }
        if (existing.isEmpty()) {
            playerSnapshotCache.remove(videoId)
        } else {
            playerSnapshotCache[videoId] = existing
        }
        return existing
    }

    private fun cacheSnapshots(videoId: String, fresh: List<CachedPlayerSnapshot>) {
        if (fresh.isEmpty()) return
        val existing = getCachedSnapshots(videoId)
        val merged = (fresh + existing)
            .distinctBy { it.clientLabel }
            .sortedWith(
                compareByDescending<CachedPlayerSnapshot> { it.isNativeUnthrottled }
                    .thenByDescending { innerTubeClientPriority(it.clientLabel) }
            )
        playerSnapshotCache[videoId] = merged
    }

    private suspend fun fetchInnerTubeBatchParallel(
        videoId: String,
        clients: List<InnerTubeClientSpec>,
        apiKey: String?,
        visitorData: String?,
        cookieHeader: String
    ): List<CachedPlayerSnapshot> {
        if (clients.isEmpty()) return emptyList()
        val now = System.currentTimeMillis()
        val collected = Collections.synchronizedList(ArrayList<CachedPlayerSnapshot>(clients.size))
        val firstFound = CompletableDeferred<Unit>()
        val allDone = CompletableDeferred<Unit>()
        val remaining = AtomicInteger(clients.size)
        val jobs = clients.map { spec ->
            racingIoScope.launch {
                try {
                    val json = postYouTubeInnerTubePlayer(
                        payloadJson = spec.payloadJson,
                        userAgent = spec.userAgent,
                        apiKey = apiKey,
                        clientNameHeader = spec.clientIdNumber,
                        clientVersionHeader = spec.clientVersion,
                        visitorData = visitorData,
                        cookieHeader = if (spec.includeBrowserAuth) cookieHeader else ""
                    )
                    if (json != null) {
                        val snap = CachedPlayerSnapshot(
                            videoId = videoId,
                            playerJson = json,
                            userAgent = spec.userAgent,
                            headers = headersForClient(spec, cookieHeader),
                            isNativeUnthrottled = spec.isNativeUnthrottled,
                            clientLabel = spec.label,
                            cachedAtMs = now
                        )
                        collected.add(snap)
                        firstFound.complete(Unit)
                    }
                } finally {
                    if (remaining.decrementAndGet() == 0) {
                        allDone.complete(Unit)
                    }
                }
            }
        }
        try {
            withTimeoutOrNull(5_500L) {
                coroutineScope {
                    val watcher = launch {
                        firstFound.await()
                        // Allow up to 1.5s for higher-priority unthrottled clients (e.g. ANDROID_VR/TVHTML5) without waiting on hung sockets
                        delay(1_500L)
                        allDone.complete(Unit)
                    }
                    allDone.await()
                    watcher.cancel()
                }
            }
        } finally {
            jobs.forEach { it.cancel() }
        }
        return synchronized(collected) {
            collected.sortedByDescending { innerTubeClientPriority(it.clientLabel) }
        }
    }

    private fun jsonVideoId(jsonText: String): String? = runCatching {
        JSONObject(jsonText).optJSONObject("videoDetails")?.optString("videoId")?.takeIf { it.isNotBlank() }
    }.getOrNull()

    private fun jsonVideoTitle(jsonText: String): String? = runCatching {
        JSONObject(jsonText).optJSONObject("videoDetails")?.optString("title")?.takeIf { it.isNotBlank() }
    }.getOrNull()

    private fun isLikelyNativeUnthrottledJson(jsonText: String): Boolean {
        val lower = jsonText.lowercase()
        val hasDirectNativeClient = lower.contains("c=android_vr") ||
            lower.contains("c=android_testsuite") ||
            lower.contains("c=ios") ||
            lower.contains("c=android&") ||
            lower.contains("c=android\"")
        val isCustomOrNonGooglevideo = !lower.contains("googlevideo.com")
        return hasDirectNativeClient || isCustomOrNonGooglevideo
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

        // 0. Fast in-memory snapshot cache hit (< 1ms)
        val cachedNative = getCachedSnapshots(videoId).firstOrNull { snap ->
            parseAvailableYouTubeMp4Qualities(snap.playerJson).isNotEmpty()
        }
        if (cachedNative != null) {
            return@withContext YouTubeQualityInspectResult(
                videoTitle = jsonVideoTitle(cachedNative.playerJson) ?: titleHint,
                qualities = appendMp3OptionToQualities(parseAvailableYouTubeMp4Qualities(cachedNative.playerJson)),
                resolvedPlayerJson = cachedNative.playerJson
            )
        }

        // 1. Live WebView playerResponse JSON matching the current videoId
        if (!capturedPlayerJson.isNullOrBlank()) {
            val capVid = jsonVideoId(capturedPlayerJson)
            if (capVid.isNullOrBlank() || capVid == videoId) {
                val parsed = parseAvailableYouTubeMp4Qualities(capturedPlayerJson)
                if (parsed.isNotEmpty()) {
                    val title = jsonVideoTitle(capturedPlayerJson) ?: titleHint
                    val webHeaders = buildMatchingYouTubeWebHeaders(rawUrl)
                    cacheSnapshots(
                        videoId,
                        listOf(
                            CachedPlayerSnapshot(
                                videoId = videoId,
                                playerJson = capturedPlayerJson,
                                userAgent = CHROME_MOBILE_UA,
                                headers = webHeaders,
                                isNativeUnthrottled = isLikelyNativeUnthrottledJson(capturedPlayerJson),
                                clientLabel = "WEBVIEW_CAPTURED",
                                cachedAtMs = System.currentTimeMillis()
                            )
                        )
                    )
                    return@withContext YouTubeQualityInspectResult(
                        videoTitle = title,
                        qualities = appendMp3OptionToQualities(parsed),
                        resolvedPlayerJson = capturedPlayerJson
                    )
                }
            }
        }

        val cachedCfg = pageConfigCache[videoId]?.takeIf {
            (System.currentTimeMillis() - it.cachedAtMs) < PAGE_CONFIG_TTL_MS
        }?.config
        val effectiveVisitor = cachedCfg?.visitorData ?: cachedVisitorData?.takeIf {
            (System.currentTimeMillis() - it.second) < VISITOR_DATA_TTL_MS
        }?.first

        // 2. Fast Tier-1 parallel InnerTube clients (ANDROID_VR, IOS, ANDROID) — zero 4 MB HTML wait upfront
        val tier1Specs = buildInnerTubeClients(videoId, stsBlock = "", includeSecondary = false)
        val tier1Snapshots = fetchInnerTubeBatchParallel(
            videoId = videoId,
            clients = tier1Specs,
            apiKey = cachedCfg?.apiKey,
            visitorData = effectiveVisitor,
            cookieHeader = ""
        )
        cacheSnapshots(videoId, tier1Snapshots)

        for (snap in tier1Snapshots) {
            val parsed = parseAvailableYouTubeMp4Qualities(snap.playerJson)
            if (parsed.isNotEmpty()) {
                return@withContext YouTubeQualityInspectResult(
                    videoTitle = jsonVideoTitle(snap.playerJson) ?: titleHint,
                    qualities = appendMp3OptionToQualities(parsed),
                    resolvedPlayerJson = snap.playerJson
                )
            }
        }
        for (snap in tier1Snapshots) {
            val hlsUrl = runCatching {
                JSONObject(snap.playerJson).optJSONObject("streamingData")?.optString("hlsManifestUrl")
            }.getOrNull()?.takeIf { !it.isNullOrBlank() && isValidHttpUrl(it) }
            if (!hlsUrl.isNullOrBlank()) {
                val hlsBody = fetchTextBody(hlsUrl, mapOf("User-Agent" to snap.userAgent), maxChars = 128_000)
                val hlsQualities = parseHlsMasterQualities(hlsBody)
                if (hlsQualities.isNotEmpty()) {
                    return@withContext YouTubeQualityInspectResult(
                        videoTitle = jsonVideoTitle(snap.playerJson) ?: titleHint,
                        qualities = appendMp3OptionToQualities(hlsQualities),
                        resolvedPlayerJson = snap.playerJson
                    )
                }
            }
        }

        // 3. Tier-2 fallback: fetch compressed watch page config + parallel TVHTML5/WEB_EMBEDDED/MWEB
        val cookieHeader = readWebViewCookies(cleanUrl).ifBlank {
            readWebViewCookies("https://m.youtube.com")
        }.ifBlank {
            readWebViewCookies("https://www.youtube.com")
        }
        val pageConfig = cachedCfg ?: fetchYouTubePageConfig(context, videoId, cookieHeader)
        val effectiveTitle = pageConfig.htmlTitle ?: titleHint
        val tier2Visitor = pageConfig.visitorData ?: effectiveVisitor ?: fetchYouTubeVisitorData()
        val stsBlock = if (!pageConfig.sts.isNullOrBlank()) {
            ""","playbackContext":{"contentPlaybackContext":{"html5Preference":"HTML5_PREF_WANTS","signatureTimestamp":${pageConfig.sts}}}"""
        } else {
            ""","playbackContext":{"contentPlaybackContext":{"html5Preference":"HTML5_PREF_WANTS"}}"""
        }
        val tier2Specs = buildInnerTubeClients(videoId, stsBlock = stsBlock, includeSecondary = true)
        val tier2Snapshots = fetchInnerTubeBatchParallel(
            videoId = videoId,
            clients = tier2Specs,
            apiKey = pageConfig.apiKey,
            visitorData = tier2Visitor,
            cookieHeader = cookieHeader
        )
        cacheSnapshots(videoId, tier2Snapshots)

        for (snap in tier2Snapshots) {
            val parsed = parseAvailableYouTubeMp4Qualities(snap.playerJson)
            if (parsed.isNotEmpty()) {
                return@withContext YouTubeQualityInspectResult(
                    videoTitle = jsonVideoTitle(snap.playerJson) ?: effectiveTitle,
                    qualities = appendMp3OptionToQualities(parsed),
                    resolvedPlayerJson = snap.playerJson
                )
            }
        }

        // 4. Fallback to watch page HTML ytInitialPlayerResponse
        if (pageConfig.html.isNotBlank() && pageConfig.html.contains("streamingData")) {
            val match = Regex("""ytInitialPlayerResponse\s*=\s*\{""").find(pageConfig.html)
            val jsonSlice = match?.let { extractBalancedJsonObject(pageConfig.html, it.range.last) }
            if (!jsonSlice.isNullOrBlank()) {
                val parsed = parseAvailableYouTubeMp4Qualities(jsonSlice)
                if (parsed.isNotEmpty()) {
                    return@withContext YouTubeQualityInspectResult(
                        videoTitle = effectiveTitle,
                        qualities = appendMp3OptionToQualities(parsed),
                        resolvedPlayerJson = jsonSlice
                    )
                }
            }
        }

        // 5. Fallback to live captured googlevideo.com streams from playing WebView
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
                    qualities = appendMp3OptionToQualities(byHeight.values.sortedBy { it.height })
                )
            }
            if (hasAudio) {
                return@withContext YouTubeQualityInspectResult(
                    videoTitle = effectiveTitle,
                    qualities = listOf(
                        YouTubeQualityOption(
                            qualityLabel = "MP3",
                            height = 0,
                            estimatedSizeBytes = -1L,
                            hasDirectAudio = true
                        )
                    )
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

    private suspend fun resolveYouTubeStreamCandidates(
        context: Context,
        videoId: String?,
        pageUrl: String,
        qualityLabel: String,
        titleHint: String?,
        capturedPlayerJson: String?,
        capturedStreams: List<CapturedYouTubeStream>
    ): List<ResolvedMediaStream> {
        val normalizedUrl = normalizeYouTubeUrl(pageUrl)
        val webViewHeaders = buildMatchingYouTubeWebHeaders(pageUrl)
        val cookieHeader = webViewHeaders["Cookie"].orEmpty()

        val effectiveVideoId = videoId ?: extractYouTubeVideoId(normalizedUrl)
        val candidates = ArrayList<ResolvedMediaStream>()
        val seenPrimaryUrls = HashSet<String>()

        fun addCandidate(stream: ResolvedMediaStream?) {
            if (stream != null && seenPrimaryUrls.add("${stream.primaryVideoUrl}|${stream.adaptiveAudioUrl}")) {
                candidates.add(stream)
            }
        }

        var pageConfig: YouTubePageConfig? = if (!effectiveVideoId.isNullOrBlank()) {
            pageConfigCache[effectiveVideoId]?.takeIf {
                (System.currentTimeMillis() - it.cachedAtMs) < PAGE_CONFIG_TTL_MS
            }?.config
        } else {
            null
        }
        val effectiveTitle = pageConfig?.htmlTitle ?: titleHint

        val decipherSignature: (String) -> String? = { encryptedSig ->
            val cfg = pageConfig ?: if (!effectiveVideoId.isNullOrBlank()) {
                fetchYouTubePageConfig(context, effectiveVideoId, cookieHeader).also { pageConfig = it }
            } else {
                null
            }
            val jsUrl = cfg?.jsUrl
            val playerJs = if (!jsUrl.isNullOrBlank()) {
                val fullJsUrl = if (jsUrl.startsWith("http")) jsUrl else "https://www.youtube.com$jsUrl"
                baseJsCache[fullJsUrl] ?: fetchTextBody(
                    fullJsUrl,
                    mapOf("User-Agent" to CHROME_MOBILE_UA),
                    maxChars = 3_500_000,
                    allowGzip = true
                ).takeIf { it.isNotBlank() }?.also { baseJsCache[fullJsUrl] = it }
            } else {
                null
            }
            playerJs?.let { decipherSignatureWithJs(it, encryptedSig) }
        }

        val cachedSnapshots = if (!effectiveVideoId.isNullOrBlank()) {
            getCachedSnapshots(effectiveVideoId)
        } else {
            emptyList()
        }

        // Priority 1: Already cached native unthrottled snapshot (e.g. from quality inspect — 0ms lookup + exact matched headers!)
        for (snap in cachedSnapshots.filter { it.isNativeUnthrottled }) {
            addCandidate(
                parseYouTubePlayerResponseJson(
                    jsonText = snap.playerJson,
                    qualityLabel = qualityLabel,
                    userAgent = snap.userAgent,
                    customHeaders = snap.headers,
                    signatureDecipher = decipherSignature,
                    videoTitleFallback = effectiveTitle
                )
            )
        }

        // Parse capturedPlayerJson if it matches videoId
        var capturedParsed: ResolvedMediaStream? = null
        var capturedIsDirectNative = false
        if (!capturedPlayerJson.isNullOrBlank()) {
            val jsonVid = jsonVideoId(capturedPlayerJson)
            if (effectiveVideoId.isNullOrBlank() || jsonVid.isNullOrBlank() || jsonVid == effectiveVideoId) {
                capturedIsDirectNative = isLikelyNativeUnthrottledJson(capturedPlayerJson)
                val matchedCachedSnap = cachedSnapshots.firstOrNull { it.playerJson == capturedPlayerJson }
                capturedParsed = parseYouTubePlayerResponseJson(
                    jsonText = capturedPlayerJson,
                    qualityLabel = qualityLabel,
                    userAgent = matchedCachedSnap?.userAgent ?: CHROME_MOBILE_UA,
                    customHeaders = matchedCachedSnap?.headers ?: webViewHeaders,
                    signatureDecipher = decipherSignature,
                    videoTitleFallback = effectiveTitle
                )
                if (capturedIsDirectNative) {
                    addCandidate(capturedParsed)
                }
            }
        }

        // Priority 2: Parallel fast Tier-1 InnerTube race if we do not yet have a native unthrottled candidate
        if (!effectiveVideoId.isNullOrBlank() && cachedSnapshots.none { it.isNativeUnthrottled } && !capturedIsDirectNative) {
            val visitor = pageConfig?.visitorData ?: cachedVisitorData?.takeIf {
                (System.currentTimeMillis() - it.second) < VISITOR_DATA_TTL_MS
            }?.first
            val tier1Snapshots = fetchInnerTubeBatchParallel(
                videoId = effectiveVideoId,
                clients = buildInnerTubeClients(effectiveVideoId, stsBlock = "", includeSecondary = false),
                apiKey = pageConfig?.apiKey,
                visitorData = visitor,
                cookieHeader = ""
            )
            cacheSnapshots(effectiveVideoId, tier1Snapshots)
            for (snap in tier1Snapshots) {
                addCandidate(
                    parseYouTubePlayerResponseJson(
                        jsonText = snap.playerJson,
                        qualityLabel = qualityLabel,
                        userAgent = snap.userAgent,
                        customHeaders = snap.headers,
                        signatureDecipher = decipherSignature,
                        videoTitleFallback = effectiveTitle
                    )
                )
            }
        }

        // Priority 3: Captured non-native playerResponse (MWEB / WebView) if available
        if (!capturedIsDirectNative) {
            addCandidate(capturedParsed)
        }
        for (snap in cachedSnapshots.filter { !it.isNativeUnthrottled }) {
            addCandidate(
                parseYouTubePlayerResponseJson(
                    jsonText = snap.playerJson,
                    qualityLabel = qualityLabel,
                    userAgent = snap.userAgent,
                    customHeaders = snap.headers,
                    signatureDecipher = decipherSignature,
                    videoTitleFallback = effectiveTitle
                )
            )
        }

        // Priority 4: Tier-2 backup (Watch HTML + parallel TVHTML5/WEB_EMBEDDED/MWEB) only if we still have zero candidates
        if (candidates.isEmpty() && !effectiveVideoId.isNullOrBlank()) {
            val cfg = pageConfig ?: fetchYouTubePageConfig(context, effectiveVideoId, cookieHeader).also { pageConfig = it }
            val cfgTitle = cfg.htmlTitle ?: effectiveTitle
            val visitor = cfg.visitorData ?: fetchYouTubeVisitorData()
            val stsBlock = if (!cfg.sts.isNullOrBlank()) {
                ""","playbackContext":{"contentPlaybackContext":{"html5Preference":"HTML5_PREF_WANTS","signatureTimestamp":${cfg.sts}}}"""
            } else {
                ""","playbackContext":{"contentPlaybackContext":{"html5Preference":"HTML5_PREF_WANTS"}}"""
            }
            val tier2Snapshots = fetchInnerTubeBatchParallel(
                videoId = effectiveVideoId,
                clients = buildInnerTubeClients(effectiveVideoId, stsBlock = stsBlock, includeSecondary = true),
                apiKey = cfg.apiKey,
                visitorData = visitor,
                cookieHeader = cookieHeader
            )
            cacheSnapshots(effectiveVideoId, tier2Snapshots)
            for (snap in tier2Snapshots) {
                addCandidate(
                    parseYouTubePlayerResponseJson(
                        jsonText = snap.playerJson,
                        qualityLabel = qualityLabel,
                        userAgent = snap.userAgent,
                        customHeaders = snap.headers,
                        signatureDecipher = decipherSignature,
                        videoTitleFallback = cfgTitle
                    )
                )
            }
            if (cfg.html.isNotBlank()) {
                addCandidate(
                    extractYouTubeStreamFromHtml(
                        html = cfg.html,
                        qualityLabel = qualityLabel,
                        customHeaders = webViewHeaders,
                        signatureDecipher = decipherSignature,
                        videoTitleFallback = cfgTitle
                    )
                )
            }
        }

        // Priority 5: Live WebView-intercepted googlevideo.com streams
        if (capturedStreams.isNotEmpty()) {
            addCandidate(
                selectFromCapturedYouTubeStreams(
                    capturedStreams = capturedStreams,
                    qualityLabel = qualityLabel,
                    headers = webViewHeaders,
                    titleHint = effectiveTitle
                )
            )
        }

        return candidates
    }

    private suspend fun resolveYouTubeTier2BackupCandidates(
        context: Context,
        videoId: String,
        pageUrl: String,
        qualityLabel: String,
        titleHint: String?,
        excludeSignatures: Set<String>,
        forceFreshNativeFirst: Boolean = false
    ): List<ResolvedMediaStream> {
        val webViewHeaders = buildMatchingYouTubeWebHeaders(pageUrl)
        val cookieHeader = webViewHeaders["Cookie"].orEmpty()

        val cachedCfg = pageConfigCache[videoId]?.takeIf {
            (System.currentTimeMillis() - it.cachedAtMs) < PAGE_CONFIG_TTL_MS
        }?.config
        val cfg = if (forceFreshNativeFirst) {
            cachedCfg ?: YouTubePageConfig()
        } else {
            cachedCfg ?: fetchYouTubePageConfig(context, videoId, cookieHeader)
        }
        val cfgTitle = cfg.htmlTitle ?: titleHint
        val visitor = cfg.visitorData
            ?: cachedVisitorData?.takeIf { (System.currentTimeMillis() - it.second) < VISITOR_DATA_TTL_MS }?.first
            ?: if (forceFreshNativeFirst) null else fetchYouTubeVisitorData()
        val stsBlock = if (!cfg.sts.isNullOrBlank()) {
            ""","playbackContext":{"contentPlaybackContext":{"html5Preference":"HTML5_PREF_WANTS","signatureTimestamp":${cfg.sts}}}"""
        } else {
            ""","playbackContext":{"contentPlaybackContext":{"html5Preference":"HTML5_PREF_WANTS"}}"""
        }

        val decipherSignature: (String) -> String? = { encryptedSig ->
            val jsUrl = cfg.jsUrl
            val playerJs = if (!jsUrl.isNullOrBlank()) {
                val fullJsUrl = if (jsUrl.startsWith("http")) jsUrl else "https://www.youtube.com$jsUrl"
                baseJsCache[fullJsUrl] ?: fetchTextBody(
                    fullJsUrl,
                    mapOf("User-Agent" to CHROME_MOBILE_UA),
                    maxChars = 3_500_000,
                    allowGzip = true
                ).takeIf { it.isNotBlank() }?.also { baseJsCache[fullJsUrl] = it }
            } else {
                null
            }
            playerJs?.let { decipherSignatureWithJs(it, encryptedSig) }
        }

        val out = ArrayList<ResolvedMediaStream>()
        val seen = HashSet(excludeSignatures)
        fun addUnique(s: ResolvedMediaStream?) {
            if (s != null && seen.add("${s.primaryVideoUrl}|${s.adaptiveAudioUrl}")) {
                out.add(s)
            }
        }

        val snapshots = fetchInnerTubeBatchParallel(
            videoId = videoId,
            clients = buildInnerTubeClients(
                videoId = videoId,
                stsBlock = if (forceFreshNativeFirst) "" else stsBlock,
                includeSecondary = !forceFreshNativeFirst
            ),
            apiKey = cfg.apiKey,
            visitorData = visitor,
            cookieHeader = if (forceFreshNativeFirst) "" else cookieHeader
        )
        cacheSnapshots(videoId, snapshots)
        for (snap in snapshots) {
            addUnique(
                parseYouTubePlayerResponseJson(
                    jsonText = snap.playerJson,
                    qualityLabel = qualityLabel,
                    userAgent = snap.userAgent,
                    customHeaders = snap.headers,
                    signatureDecipher = decipherSignature,
                    videoTitleFallback = cfgTitle
                )
            )
        }
        if (!forceFreshNativeFirst && cfg.html.isNotBlank()) {
            addUnique(
                extractYouTubeStreamFromHtml(
                    html = cfg.html,
                    qualityLabel = qualityLabel,
                    customHeaders = webViewHeaders,
                    signatureDecipher = decipherSignature,
                    videoTitleFallback = cfgTitle
                )
            )
        }
        return out
    }

    suspend fun resolveYouTubePlaylistVideos(
        context: Context,
        playlistUrlOrId: String,
        capturedItems: List<YouTubePlaylistEntry> = emptyList(),
        browseEndpointBaseUrl: String = "https://www.youtube.com"
    ): List<YouTubePlaylistEntry> = resolveYouTubePlaylistWithDetails(
        context = context,
        playlistUrlOrId = playlistUrlOrId,
        capturedItems = capturedItems,
        browseEndpointBaseUrl = browseEndpointBaseUrl
    ).entries

    suspend fun resolveYouTubePlaylistWithDetails(
        context: Context,
        playlistUrlOrId: String,
        capturedItems: List<YouTubePlaylistEntry> = emptyList(),
        browseEndpointBaseUrl: String = "https://www.youtube.com"
    ): YouTubePlaylistResolvedResult = withContext(Dispatchers.IO) {
        val outMap = LinkedHashMap<String, YouTubePlaylistEntry>()
        for (entry in capturedItems) {
            if (entry.videoId.matches(Regex("[A-Za-z0-9_-]{11}"))) {
                val parsedDur = if (entry.durationSec > 0L) {
                    entry.durationSec
                } else {
                    parseDurationClockToSeconds(entry.durationText)
                }
                outMap.putIfAbsent(entry.videoId, entry.copy(durationSec = parsedDur))
            }
        }

        val listId = extractYouTubePlaylistId(playlistUrlOrId)
            ?: playlistUrlOrId.trim().takeIf { it.matches(Regex("[A-Za-z0-9_-]{2,}")) }
            ?: return@withContext YouTubePlaylistResolvedResult(
                playlistId = "",
                playlistTitle = null,
                entries = outMap.values.toList()
            )

        val effectiveBaseUrl = if (browseEndpointBaseUrl == "https://www.youtube.com") {
            youtubeApiBaseUrlOverrideForTest ?: browseEndpointBaseUrl
        } else {
            browseEndpointBaseUrl
        }

        val desktopUa =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
        val cookieHeader = readWebViewCookies("https://m.youtube.com").ifBlank {
            readWebViewCookies("https://www.youtube.com")
        }
        val playlistPageUrl = "$effectiveBaseUrl/playlist?list=$listId"
        val html = fetchTextBody(
            url = playlistPageUrl,
            headers = buildMap {
                put("User-Agent", desktopUa)
                put("Accept-Language", "en-US,en;q=0.9")
                if (cookieHeader.isNotBlank()) put("Cookie", cookieHeader)
            },
            maxChars = 4_000_000,
            allowGzip = true,
            connectTimeoutMs = 15_000,
            readTimeoutMs = 20_000
        )

        var apiKey: String? = null
        var visitorData: String? = null
        var playlistTitle: String? = null
        val continuationQueue = ArrayDeque<String>()
        val seenContinuations = HashSet<String>()

        if (html.isNotBlank()) {
            apiKey = Regex(""""INNERTUBE_API_KEY"\s*:\s*"([^"]+)"""").find(html)?.groupValues?.getOrNull(1)
            visitorData = Regex(""""VISITOR_DATA"\s*:\s*"([^"]+)"""").find(html)?.groupValues?.getOrNull(1)
            val parsedHtml = extractYouTubePlaylistParseResult(html)
            if (!parsedHtml.playlistTitle.isNullOrBlank()) {
                playlistTitle = parsedHtml.playlistTitle
            }
            parsedHtml.entries.forEach { entry ->
                outMap.putIfAbsent(entry.videoId, entry)
            }
            parsedHtml.continuationTokens.forEach { token ->
                if (seenContinuations.add(token)) continuationQueue.addLast(token)
            }
        }

        fun postBrowse(browseId: String?, continuationToken: String?): String {
            val endpoint = if (!apiKey.isNullOrBlank()) {
                "$effectiveBaseUrl/youtubei/v1/browse?key=${URLEncoder.encode(apiKey, "UTF-8")}&prettyPrint=false"
            } else {
                "$effectiveBaseUrl/youtubei/v1/browse?prettyPrint=false"
            }
            val payload = JSONObject().apply {
                put(
                    "context",
                    JSONObject().put(
                        "client",
                        JSONObject().apply {
                            put("clientName", "WEB")
                            put("clientVersion", "2.20250312.01.00")
                            put("hl", "en")
                            put("gl", "US")
                        }
                    )
                )
                if (!continuationToken.isNullOrBlank()) {
                    put("continuation", continuationToken)
                } else if (!browseId.isNullOrBlank()) {
                    put("browseId", browseId)
                }
            }.toString()

            return runCatching {
                val conn = openConfiguredConnection(
                    url = URL(endpoint),
                    preferIpv4First = false,
                    connectTimeoutMs = 15_000,
                    readTimeoutMs = 20_000
                ).apply {
                    requestMethod = "POST"
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                    setRequestProperty("Accept", "application/json")
                    setRequestProperty("Accept-Encoding", "gzip")
                    setRequestProperty("User-Agent", desktopUa)
                    setRequestProperty("Origin", "https://www.youtube.com")
                    setRequestProperty("Referer", "https://www.youtube.com/")
                    setRequestProperty("X-YouTube-Client-Name", "1")
                    setRequestProperty("X-YouTube-Client-Version", "2.20250312.01.00")
                    if (!visitorData.isNullOrBlank()) setRequestProperty("X-Goog-Visitor-Id", visitorData)
                    if (cookieHeader.isNotBlank()) {
                        setRequestProperty("Cookie", cookieHeader)
                    }
                }
                try {
                    conn.outputStream.use { out ->
                        out.write(payload.toByteArray(Charsets.UTF_8))
                        out.flush()
                    }
                    if (conn.responseCode in 200..299) {
                        readDecodedTextStream(conn, maxChars = 2_500_000)
                    } else {
                        ""
                    }
                } finally {
                    conn.disconnect()
                }
            }.getOrDefault("")
        }

        if (outMap.isEmpty()) {
            val browseId = if (listId.startsWith("VL")) listId else "VL$listId"
            val browseBody = postBrowse(browseId = browseId, continuationToken = null)
            if (browseBody.isNotBlank()) {
                val parsedBrowse = extractYouTubePlaylistParseResult(browseBody)
                if (playlistTitle.isNullOrBlank() && !parsedBrowse.playlistTitle.isNullOrBlank()) {
                    playlistTitle = parsedBrowse.playlistTitle
                }
                parsedBrowse.entries.forEach { entry ->
                    outMap.putIfAbsent(entry.videoId, entry)
                }
                parsedBrowse.continuationTokens.forEach { token ->
                    if (seenContinuations.add(token)) continuationQueue.addLast(token)
                }
            }
        }

        // Follow playlist continuation pages (for playlists > 100 videos), safely capped at 8 pages
        var pagesFetched = 0
        while (continuationQueue.isNotEmpty() && pagesFetched < 8) {
            val nextToken = continuationQueue.removeFirst()
            pagesFetched += 1
            val pageBody = postBrowse(browseId = null, continuationToken = nextToken)
            if (pageBody.isBlank()) break
            val parsedPage = extractYouTubePlaylistParseResult(pageBody)
            var addedCount = 0
            parsedPage.entries.forEach { entry ->
                if (outMap.putIfAbsent(entry.videoId, entry) == null) {
                    addedCount += 1
                }
            }
            if (addedCount == 0 && parsedPage.continuationTokens.isEmpty()) break
            parsedPage.continuationTokens.forEach { token ->
                if (seenContinuations.add(token)) continuationQueue.addLast(token)
            }
        }

        YouTubePlaylistResolvedResult(
            playlistId = listId,
            playlistTitle = playlistTitle,
            entries = outMap.values.toList()
        )
    }

    suspend fun resolveYouTubeWatchVideoMetadata(
        context: Context,
        watchUrlOrId: String
    ): YouTubePlaylistEntry? = withContext(Dispatchers.IO) {
        val raw = watchUrlOrId.trim()
        val videoId = extractYouTubeVideoId(raw)
            ?: raw.takeIf { it.matches(Regex("[A-Za-z0-9_-]{11}")) }
            ?: return@withContext null
        val canonicalUrl = "https://www.youtube.com/watch?v=$videoId"

        var foundTitle: String? = null
        var hasStructuredTitle = false
        var foundDurationSec = 0L

        fun isGenericYouTubeTitle(candidate: String): Boolean {
            val clean = candidate.trim().lowercase()
            return clean.isBlank() ||
                clean == "youtube" ||
                clean == "- youtube" ||
                clean.startsWith("before you continue")
        }

        fun inspectPlayerJson(jsonText: String) {
            runCatching {
                val vd = JSONObject(jsonText).optJSONObject("videoDetails") ?: return@runCatching
                val candidateTitle = vd.optString("title").trim()
                if (!isGenericYouTubeTitle(candidateTitle) && (foundTitle.isNullOrBlank() || !hasStructuredTitle)) {
                    foundTitle = candidateTitle
                    hasStructuredTitle = true
                }
                if (foundDurationSec <= 0L) {
                    foundDurationSec = vd.optString("lengthSeconds").toLongOrNull()
                        ?: vd.optLong("lengthSeconds", 0L)
                }
            }
        }

        getCachedSnapshots(videoId).forEach { inspectPlayerJson(it.playerJson) }

        if (!hasStructuredTitle || foundDurationSec <= 0L) {
            val tier1 = fetchInnerTubeBatchParallel(
                videoId = videoId,
                clients = buildInnerTubeClients(videoId, stsBlock = "", includeSecondary = false),
                apiKey = null,
                visitorData = cachedVisitorData?.takeIf {
                    (System.currentTimeMillis() - it.second) < VISITOR_DATA_TTL_MS
                }?.first,
                cookieHeader = ""
            )
            if (tier1.isNotEmpty()) {
                cacheSnapshots(videoId, tier1)
                tier1.forEach { inspectPlayerJson(it.playerJson) }
            }
        }

        if (!hasStructuredTitle || foundDurationSec <= 0L) {
            val cfg = fetchYouTubePageConfig(context, videoId, "")
            if (cfg.html.isNotBlank()) {
                if (foundDurationSec <= 0L) {
                    val lenSec = Regex(""""lengthSeconds"\s*:\s*"(\d+)"""").find(cfg.html)
                        ?.groupValues?.getOrNull(1)?.toLongOrNull()
                        ?: Regex(""""approxDurationMs"\s*:\s*"(\d+)"""").find(cfg.html)
                            ?.groupValues?.getOrNull(1)?.toLongOrNull()?.div(1000L)
                    if (lenSec != null && lenSec > 0L) {
                        foundDurationSec = lenSec
                    }
                }
                if (!hasStructuredTitle) {
                    val rawTitle = Regex("""ytInitialPlayerResponse\s*=\s*\{""").find(cfg.html)
                        ?.let { extractBalancedJsonObject(cfg.html, it.range.last) }
                        ?.let(::jsonVideoTitle)
                        ?.takeIf { !isGenericYouTubeTitle(it) }
                    if (!rawTitle.isNullOrBlank()) {
                        foundTitle = rawTitle
                        hasStructuredTitle = true
                    }
                }
            }
            if (foundTitle.isNullOrBlank()) {
                foundTitle = cfg.htmlTitle
                    ?.removeSuffix(" - YouTube")
                    ?.trim()
                    ?.takeIf { !isGenericYouTubeTitle(it) }
            }
        }

        if (!hasStructuredTitle || foundTitle.isNullOrBlank()) {
            val oEmbedBase = youtubeApiBaseUrlOverrideForTest ?: "https://www.youtube.com"
            val oEmbedUrl = "$oEmbedBase/oembed?url=${URLEncoder.encode(canonicalUrl, "UTF-8")}&format=json"
            val oEmbedBody = fetchTextBody(
                url = oEmbedUrl,
                headers = mapOf("User-Agent" to CHROME_MOBILE_UA, "Accept" to "application/json"),
                maxChars = 64_000,
                connectTimeoutMs = 4_000,
                readTimeoutMs = 5_000,
                maxConnectAttempts = 1
            )
            if (oEmbedBody.isNotBlank()) {
                runCatching {
                    val oTitle = JSONObject(oEmbedBody).optString("title").trim()
                    if (!isGenericYouTubeTitle(oTitle)) {
                        foundTitle = oTitle
                        hasStructuredTitle = true
                    }
                }
            }
        }

        val finalTitle = foundTitle?.takeIf { !isGenericYouTubeTitle(it) } ?: "YouTube Video ($videoId)"
        YouTubePlaylistEntry(
            videoId = videoId,
            title = finalTitle,
            durationText = if (foundDurationSec > 0L) formatDurationClock(foundDurationSec) else null,
            watchUrl = canonicalUrl,
            durationSec = foundDurationSec.coerceAtLeast(0L)
        )
    }

    private data class PlaylistParseOutput(
        val playlistTitle: String? = null,
        val entries: List<YouTubePlaylistEntry> = emptyList(),
        val continuationTokens: List<String> = emptyList()
    )

    internal fun extractYouTubePlaylistEntriesFromHtmlOrJson(text: String): List<YouTubePlaylistEntry> {
        return extractYouTubePlaylistParseResult(text).entries
    }

    private fun extractYouTubePlaylistParseResult(text: String): PlaylistParseOutput {
        if (text.isBlank()) return PlaylistParseOutput()
        val entries = LinkedHashMap<String, YouTubePlaylistEntry>()
        val continuationTokens = LinkedHashSet<String>()
        var foundPlaylistTitle: String? = null

        // 1. Try structured JSON extraction if ytInitialData or browse JSON is present
        val jsonCandidates = buildList {
            if (text.trimStart().startsWith("{")) {
                add(text.trimStart())
            } else {
                Regex("""ytInitialData\s*=\s*\{""").find(text)?.let { match ->
                    extractBalancedJsonObject(text, match.range.last)?.let { add(it) }
                }
            }
        }
        for (jsonText in jsonCandidates) {
            runCatching {
                val root = JSONObject(jsonText)
                val metaHolder = arrayOfNulls<String>(1)
                collectPlaylistEntriesFromJsonNode(
                    node = root,
                    out = entries,
                    continuationTokens = continuationTokens,
                    playlistTitleOut = metaHolder
                )
                if (foundPlaylistTitle.isNullOrBlank()) {
                    foundPlaylistTitle = metaHolder[0]
                }
            }
        }

        // 2. Fallback scan for watch?v=...&list=... links when lightweight HTML/JSON omits full renderers
        if (entries.isEmpty()) {
            val rendererRegex = Regex(
                """"(?:playlistVideoRenderer|playlistPanelVideoRenderer)"\s*:\s*\{[^{}]*"videoId"\s*:\s*"([A-Za-z0-9_-]{11})"""",
                RegexOption.IGNORE_CASE
            )
            for (match in rendererRegex.findAll(text)) {
                val vid = match.groupValues[1]
                entries.putIfAbsent(
                    vid,
                    YouTubePlaylistEntry(
                        videoId = vid,
                        title = "YouTube Video ($vid)",
                        watchUrl = "https://www.youtube.com/watch?v=$vid"
                    )
                )
            }
        }
        if (entries.isEmpty()) {
            val hrefRegex = Regex("""watch\?v=([A-Za-z0-9_-]{11})(?:&amp;|&)list=[A-Za-z0-9_-]+""")
            for (match in hrefRegex.findAll(text)) {
                val vid = match.groupValues[1]
                entries.putIfAbsent(
                    vid,
                    YouTubePlaylistEntry(
                        videoId = vid,
                        title = "YouTube Video ($vid)",
                        watchUrl = "https://www.youtube.com/watch?v=$vid"
                    )
                )
            }
        }
        return PlaylistParseOutput(
            playlistTitle = foundPlaylistTitle,
            entries = entries.values.toList(),
            continuationTokens = continuationTokens.toList()
        )
    }

    private fun collectPlaylistEntriesFromJsonNode(
        node: Any?,
        out: LinkedHashMap<String, YouTubePlaylistEntry>,
        continuationTokens: LinkedHashSet<String> = LinkedHashSet(),
        playlistTitleOut: Array<String?>? = null
    ) {
        when (node) {
            is JSONObject -> {
                if (playlistTitleOut != null && playlistTitleOut[0].isNullOrBlank()) {
                    node.optJSONObject("playlistHeaderRenderer")?.let { header ->
                        extractYouTubeTextValue(header.optJSONObject("title"))?.let {
                            playlistTitleOut[0] = it
                        }
                    }
                    if (playlistTitleOut[0].isNullOrBlank()) {
                        node.optJSONObject("playlistMetadataRenderer")?.optString("title")
                            ?.trim()
                            ?.takeIf { it.isNotBlank() }
                            ?.let { playlistTitleOut[0] = it }
                    }
                }
                node.optJSONObject("continuationItemRenderer")
                    ?.optJSONObject("continuationEndpoint")
                    ?.optJSONObject("continuationCommand")
                    ?.optString("token")
                    ?.trim()
                    ?.takeIf { it.isNotBlank() }
                    ?.let { continuationTokens.add(it) }

                for (rendererKey in listOf("playlistVideoRenderer", "playlistPanelVideoRenderer")) {
                    node.optJSONObject(rendererKey)?.let { itemObj ->
                        val vid = itemObj.optString("videoId").trim()
                        if (vid.matches(Regex("[A-Za-z0-9_-]{11}"))) {
                            val titleText = extractYouTubeTextValue(itemObj.optJSONObject("title"))
                                ?: "YouTube Video ($vid)"
                            val lengthText = extractYouTubeTextValue(itemObj.optJSONObject("lengthText"))
                                ?: extractOverlayDurationText(itemObj)
                            val lengthSeconds = itemObj.optString("lengthSeconds").trim().toLongOrNull()
                                ?: itemObj.optLong("lengthSeconds", 0L)
                            val durationSec = if (lengthSeconds > 0L) {
                                lengthSeconds
                            } else {
                                parseDurationClockToSeconds(lengthText)
                            }
                            out.putIfAbsent(
                                vid,
                                YouTubePlaylistEntry(
                                    videoId = vid,
                                    title = titleText,
                                    watchUrl = "https://www.youtube.com/watch?v=$vid",
                                    durationText = lengthText ?: if (durationSec > 0L) {
                                        com.example.model.formatDurationClock(durationSec)
                                    } else {
                                        null
                                    },
                                    durationSec = durationSec
                                )
                            )
                        }
                    }
                }
                val keys = node.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    collectPlaylistEntriesFromJsonNode(node.opt(key), out, continuationTokens, playlistTitleOut)
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    collectPlaylistEntriesFromJsonNode(node.opt(i), out, continuationTokens, playlistTitleOut)
                }
            }
        }
    }

    private fun fetchYouTubeVisitorData(): String? {
        val cached = cachedVisitorData
        val now = System.currentTimeMillis()
        if (cached != null && (now - cached.second) < VISITOR_DATA_TTL_MS) {
            return cached.first
        }
        val baseUrl = youtubeApiBaseUrlOverrideForTest ?: "https://www.youtube.com"
        val fresh = runCatching {
            val conn = (URL("$baseUrl/youtubei/v1/visitor_id?prettyPrint=false")
                .openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = 4_000
                readTimeout = 5_000
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                setRequestProperty("Accept-Encoding", "gzip")
                setRequestProperty("User-Agent", CHROME_MOBILE_UA)
            }
            try {
                conn.outputStream.use { out ->
                    out.write("""{"context":{"client":{"clientName":"MWEB","clientVersion":"2.20250312.01.00","hl":"en","gl":"US"}}}""".toByteArray())
                }
                if (conn.responseCode !in 200..299) return@runCatching null
                val body = readDecodedTextStream(conn, maxChars = 64_000)
                JSONObject(body).optJSONObject("responseContext")?.optString("visitorData")
                    ?.takeIf { it.isNotBlank() }
            } finally {
                conn.disconnect()
            }
        }.getOrNull()
        if (!fresh.isNullOrBlank()) {
            cachedVisitorData = fresh to now
        }
        return fresh
    }

    private fun fetchYouTubePageConfig(
        context: Context,
        videoId: String,
        cookieHeader: String
    ): YouTubePageConfig {
        val now = System.currentTimeMillis()
        pageConfigCache[videoId]?.takeIf { (now - it.cachedAtMs) < PAGE_CONFIG_TTL_MS }?.let {
            return it.config
        }
        val overrideBase = youtubeApiBaseUrlOverrideForTest
        val watchUrls = if (!overrideBase.isNullOrBlank()) {
            listOf("$overrideBase/watch?v=$videoId")
        } else {
            listOf(
                "https://www.youtube.com/watch?v=$videoId&has_verified=1&bpctr=9999999999",
                "https://m.youtube.com/watch?v=$videoId"
            )
        }
        for (watchUrl in watchUrls) {
            val reqHeaders = buildMap {
                put("User-Agent", CHROME_MOBILE_UA)
                put("Accept-Language", "en-US,en;q=0.9")
                if (cookieHeader.isNotBlank()) put("Cookie", cookieHeader)
            }
            val html = fetchTextBody(
                url = watchUrl,
                headers = reqHeaders,
                maxChars = 4_000_000,
                allowGzip = true,
                connectTimeoutMs = 4_000,
                readTimeoutMs = 5_000,
                maxConnectAttempts = 1
            )
            if (html.isBlank()) continue
            val apiKey = Regex(""""INNERTUBE_API_KEY"\s*:\s*"([^"]+)"""").find(html)?.groupValues?.getOrNull(1)
            val visitorData = Regex(""""VISITOR_DATA"\s*:\s*"([^"]+)"""").find(html)?.groupValues?.getOrNull(1)
            val jsUrl = Regex(""""(?:PLAYER_JS_URL|jsUrl)"\s*:\s*"([^"]+)"""").find(html)?.groupValues?.getOrNull(1)
                ?.let { unescapeJsonUrl(it) }
            val sts = Regex(""""STS"\s*:\s*(\d+)""").find(html)?.groupValues?.getOrNull(1)
            val title = extractHtmlTitle(html)
            if (!visitorData.isNullOrBlank()) {
                cachedVisitorData = visitorData to now
            }
            if (html.contains("ytInitialPlayerResponse") || !apiKey.isNullOrBlank()) {
                val cfg = YouTubePageConfig(
                    apiKey = apiKey,
                    visitorData = visitorData,
                    jsUrl = jsUrl,
                    sts = sts,
                    html = html,
                    htmlTitle = title
                )
                pageConfigCache[videoId] = CachedPageConfig(cfg, now)
                return cfg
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
        val baseUrl = youtubeApiBaseUrlOverrideForTest ?: "https://www.youtube.com"
        val endpoint = if (!apiKey.isNullOrBlank()) {
            "$baseUrl/youtubei/v1/player?key=${URLEncoder.encode(apiKey, "UTF-8")}&prettyPrint=false"
        } else {
            "$baseUrl/youtubei/v1/player?prettyPrint=false"
        }
        for (attempt in 1..2) {
            if (Thread.currentThread().isInterrupted) return null
            val preferIpv4 = attempt >= 2
            var nonRetryableHttpError = false
            val body = runCatching {
                val conn = openConfiguredConnection(
                    url = URL(endpoint),
                    preferIpv4First = preferIpv4,
                    connectTimeoutMs = 4_000,
                    readTimeoutMs = 5_000
                ).apply {
                    requestMethod = "POST"
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                    setRequestProperty("Accept", "application/json")
                    setRequestProperty("Accept-Encoding", "gzip")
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
                    val code = conn.responseCode
                    if (code in 400..499) {
                        nonRetryableHttpError = true
                        return@runCatching null
                    }
                    if (code !in 200..299) return@runCatching null
                    readDecodedTextStream(conn, maxChars = 1_500_000)
                } finally {
                    conn.disconnect()
                }
            }.getOrNull()
            if (!body.isNullOrBlank() && body.contains("streamingData")) {
                return body
            }
            if (nonRetryableHttpError) break
        }
        return null
    }

    internal fun extractYouTubeStreamFromHtml(
        html: String,
        qualityLabel: String = "720p",
        customHeaders: Map<String, String>? = null,
        signatureDecipher: ((String) -> String?)? = null,
        videoTitleFallback: String? = null
    ): ResolvedMediaStream? {
        if (html.isBlank() || !html.contains("streamingData")) return null
        val match = Regex("""ytInitialPlayerResponse\s*=\s*\{""").find(html) ?: return null
        val braceStart = match.range.last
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

            if (isMp3Quality(qualityLabel)) {
                val audioCandidates = adaptiveFormats.filter {
                    it.mimeType.startsWith("audio/", ignoreCase = true)
                }
                val bestAudio = audioCandidates.maxWithOrNull(
                    compareBy<YouTubeStreamCandidate>(
                        {
                            when {
                                it.mimeType.contains("mpeg", ignoreCase = true) -> 4
                                it.mimeType.startsWith("audio/mp4", ignoreCase = true) && it.mimeType.contains("mp4a", ignoreCase = true) -> 3
                                it.mimeType.startsWith("audio/mp4", ignoreCase = true) -> 2
                                else -> 1
                            }
                        },
                        { if (it.itag == 140 || it.itag == 141) 1 else 0 },
                        { it.contentLengthBytes }
                    )
                )
                if (bestAudio != null) {
                    return@runCatching ResolvedMediaStream(
                        primaryVideoUrl = bestAudio.url,
                        adaptiveAudioUrl = null,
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
            }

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

        val capHeadersByUrl = capturedStreams.associate { it.url to it.headers }
        if (isMp3Quality(qualityLabel)) {
            if (bestAud != null) {
                val mergedHeaders = LinkedHashMap<String, String>(headers).apply {
                    capHeadersByUrl[bestAud.url]?.let { putAll(it) }
                }
                return ResolvedMediaStream(
                    primaryVideoUrl = bestAud.url,
                    titleHint = titleHint,
                    headers = mergedHeaders,
                    fallbackProgressiveUrl = bestProg?.url
                )
            }
            if (bestProg != null) {
                val mergedHeaders = LinkedHashMap<String, String>(headers).apply {
                    capHeadersByUrl[bestProg.url]?.let { putAll(it) }
                }
                return ResolvedMediaStream(
                    primaryVideoUrl = bestProg.url,
                    titleHint = titleHint,
                    headers = mergedHeaders
                )
            }
            return null
        }
        if (bestVid != null && bestAud != null) {
            val mergedHeaders = LinkedHashMap<String, String>(headers).apply {
                capHeadersByUrl[bestVid.url]?.let { putAll(it) }
            }
            return ResolvedMediaStream(
                primaryVideoUrl = bestVid.url,
                adaptiveAudioUrl = bestAud.url,
                titleHint = titleHint,
                headers = mergedHeaders,
                fallbackProgressiveUrl = bestProg?.url
            )
        }
        if (bestProg != null) {
            val mergedHeaders = LinkedHashMap<String, String>(headers).apply {
                capHeadersByUrl[bestProg.url]?.let { putAll(it) }
            }
            return ResolvedMediaStream(
                primaryVideoUrl = bestProg.url,
                titleHint = titleHint,
                headers = mergedHeaders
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
        maxChars: Int = 512_000,
        allowGzip: Boolean = true,
        connectTimeoutMs: Int = 4_000,
        readTimeoutMs: Int = 5_000,
        maxConnectAttempts: Int = 1
    ): String {
        val hop = openFollowingRedirects(
            startUrl = url,
            baseHeaders = headers,
            connectTimeoutMs = connectTimeoutMs,
            readTimeoutMs = readTimeoutMs,
            allowGzip = allowGzip,
            maxConnectAttempts = maxConnectAttempts
        )
        val conn = hop.connection ?: return ""
        return try {
            if (conn.responseCode in 200..299) {
                readDecodedTextStream(conn, maxChars = maxChars)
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

    private class MultiIpFailoverSslSocketFactory(
        private val delegate: SSLSocketFactory,
        private val preferIpv4First: Boolean,
        private val connectTimeoutMs: Int
    ) : SSLSocketFactory() {

        override fun getDefaultCipherSuites(): Array<String> = delegate.defaultCipherSuites
        override fun getSupportedCipherSuites(): Array<String> = delegate.supportedCipherSuites

        private fun connectSocketWithIpFailover(host: String, port: Int): Socket {
            val allAddrs = InetAddress.getAllByName(host)
            val ordered = if (preferIpv4First) {
                allAddrs.filterIsInstance<Inet4Address>() + allAddrs.filter { it !is Inet4Address }
            } else {
                // Balanced order: still try resolved IPv4/IPv6 across every returned CDN address
                val v4 = allAddrs.filterIsInstance<Inet4Address>()
                val v6 = allAddrs.filter { it !is Inet4Address }
                if (v4.isNotEmpty() && v6.isNotEmpty()) {
                    val mixed = ArrayList<InetAddress>(allAddrs.size)
                    val maxLen = maxOf(v4.size, v6.size)
                    for (i in 0 until maxLen) {
                        if (i < v4.size) mixed.add(v4[i])
                        if (i < v6.size) mixed.add(v6[i])
                    }
                    mixed
                } else {
                    allAddrs.toList()
                }
            }
            val capped = ordered.take(3)
            val perAddrTimeout = (connectTimeoutMs / capped.size.coerceAtLeast(1)).coerceIn(1_200, connectTimeoutMs)
            var lastErr: IOException? = null
            for (addr in capped) {
                if (Thread.currentThread().isInterrupted) throw IOException("Interrupted")
                val rawSocket = Socket()
                try {
                    rawSocket.connect(InetSocketAddress(addr, port), perAddrTimeout)
                    return delegate.createSocket(rawSocket, host, port, true)
                } catch (e: IOException) {
                    runCatching { rawSocket.close() }
                    lastErr = e
                }
            }
            throw (lastErr ?: IOException("Unable to reach $host:$port"))
        }

        override fun createSocket(s: Socket?, host: String?, port: Int, autoClose: Boolean): Socket =
            delegate.createSocket(s, host, port, autoClose)

        override fun createSocket(host: String?, port: Int): Socket =
            if (!host.isNullOrBlank()) connectSocketWithIpFailover(host, port)
            else delegate.createSocket(host, port)

        override fun createSocket(host: String?, port: Int, localHost: InetAddress?, localPort: Int): Socket =
            delegate.createSocket(host, port, localHost, localPort)

        override fun createSocket(host: InetAddress?, port: Int): Socket =
            delegate.createSocket(host, port)

        override fun createSocket(address: InetAddress?, port: Int, localAddress: InetAddress?, localPort: Int): Socket =
            delegate.createSocket(address, port, localAddress, localPort)
    }

    private fun openConfiguredConnection(
        url: URL,
        preferIpv4First: Boolean,
        connectTimeoutMs: Int,
        readTimeoutMs: Int
    ): HttpURLConnection {
        val conn = url.openConnection() as HttpURLConnection
        conn.connectTimeout = connectTimeoutMs
        conn.readTimeout = readTimeoutMs
        if (conn is HttpsURLConnection) {
            val baseFactory = HttpsURLConnection.getDefaultSSLSocketFactory()
            conn.sslSocketFactory = MultiIpFailoverSslSocketFactory(
                delegate = baseFactory,
                preferIpv4First = preferIpv4First,
                connectTimeoutMs = connectTimeoutMs
            )
        }
        return conn
    }

    private fun openFollowingRedirects(
        startUrl: String,
        baseHeaders: Map<String, String>,
        connectTimeoutMs: Int = 5_000,
        readTimeoutMs: Int = 12_000,
        allowGzip: Boolean = false,
        maxConnectAttempts: Int = 2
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
            ensureNotCancelled()
            val mergedHeaders = baseHeaders.toMutableMap()
            mergedHeaders.putIfAbsent("User-Agent", CHROME_MOBILE_UA)
            if (allowGzip) {
                mergedHeaders.putIfAbsent("Accept-Encoding", "gzip")
            } else {
                mergedHeaders.putIfAbsent("Accept-Encoding", "identity")
            }
            if (cookieJar.isNotEmpty()) {
                mergedHeaders["Cookie"] = cookieJar.entries.joinToString("; ") { "${it.key}=${it.value}" }
            }

            var connectedConn: HttpURLConnection? = null
            var responseCode = -1
            val attempts = maxConnectAttempts.coerceIn(1, 3)
            for (connectAttempt in 1..attempts) {
                ensureNotCancelled()
                val preferIpv4 = connectAttempt >= 2
                var candidateConn: HttpURLConnection? = null
                try {
                    candidateConn = openConfiguredConnection(
                        url = URL(currentUrl),
                        preferIpv4First = preferIpv4,
                        connectTimeoutMs = connectTimeoutMs,
                        readTimeoutMs = readTimeoutMs
                    ).apply {
                        instanceFollowRedirects = false
                        for ((k, v) in mergedHeaders) {
                            setRequestProperty(k, v)
                        }
                    }
                    responseCode = candidateConn.responseCode
                    connectedConn = candidateConn
                    break
                } catch (e: IOException) {
                    runCatching { candidateConn?.disconnect() }
                    if (connectAttempt < attempts) {
                        runCatching { Thread.sleep(connectAttempt * 150L) }
                    }
                }
            }

            val conn = connectedConn
                ?: return RedirectHopResult(null, currentUrl, mergedHeaders["Cookie"].orEmpty(), mergedHeaders)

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

            if (responseCode in listOf(301, 302, 303, 307, 308)) {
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

    private fun readDecodedTextStream(conn: HttpURLConnection, maxChars: Int = 262_144): String {
        return try {
            val isGzip = conn.contentEncoding?.contains("gzip", ignoreCase = true) == true
            val rawStream = if (isGzip) GZIPInputStream(conn.inputStream) else conn.inputStream
            rawStream.bufferedReader(Charsets.UTF_8).use { reader ->
                val buf = CharArray(8192)
                val sb = StringBuilder()
                while (sb.length < maxChars) {
                    ensureNotCancelled()
                    val toRead = minOf(buf.size, maxChars - sb.length)
                    val read = reader.read(buf, 0, toRead)
                    if (read <= 0) break
                    sb.append(buf, 0, read)
                }
                sb.toString()
            }
        } catch (t: Throwable) {
            if (t is CancellationException) throw t
            ""
        }
    }

    private fun readTruncatedBody(conn: HttpURLConnection, maxChars: Int = 262_144): String {
        return readDecodedTextStream(conn, maxChars = maxChars)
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

    private fun isDirectAudioFileUrl(lowerUrl: String): Boolean {
        val pathOnly = lowerUrl.substringBefore('?').substringBefore('#')
        return pathOnly.endsWith(".mp3") ||
            pathOnly.endsWith(".m4a") ||
            pathOnly.endsWith(".aac") ||
            pathOnly.endsWith(".wav") ||
            pathOnly.endsWith(".ogg") ||
            pathOnly.endsWith(".flac")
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
        BufferedInputStream(connection.inputStream, 64 * 1024).use { input ->
            val buffer = ByteArray(64 * 1024)
            var downloaded = 0L
            var windowBytes = 0L
            var windowStartNs = System.nanoTime()
            var lastSpeedBps = 0L
            var lastReportedPct = -1
            var lastReportNs = windowStartNs

            while (true) {
                ensureNotCancelled()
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
            contentType.contains("audio/mpeg") || path.endsWith(".mp3") -> "mp3"
            contentType.contains("audio/mp4") || path.endsWith(".m4a") -> "m4a"
            contentType.contains("audio/aac") || path.endsWith(".aac") -> "aac"
            contentType.contains("audio/wav") || contentType.contains("audio/x-wav") || path.endsWith(".wav") -> "wav"
            contentType.contains("audio/ogg") || path.endsWith(".ogg") -> "ogg"
            contentType.contains("webm") || path.endsWith(".webm") -> "webm"
            contentType.contains("quicktime") || path.endsWith(".mov") -> "mov"
            contentType.contains("matroska") || path.endsWith(".mkv") -> "mkv"
            contentType.contains("mp2t") || path.endsWith(".ts") -> "ts"
            else -> "mp4"
        }
    }

    private fun mimeForExtension(ext: String): String = when (ext) {
        "mp3" -> "audio/mpeg"
        "m4a" -> "audio/mp4"
        "aac" -> "audio/aac"
        "wav" -> "audio/wav"
        "ogg" -> "audio/ogg"
        "webm" -> "video/webm"
        "mov" -> "video/quicktime"
        "mkv" -> "video/x-matroska"
        "ts" -> "video/mp2t"
        else -> "video/mp4"
    }

    internal fun parseDurationClockToSeconds(rawText: String?): Long {
        if (rawText.isNullOrBlank()) return 0L
        val clean = rawText.trim()
        val parts = clean.split(':')
            .mapNotNull { it.trim().toLongOrNull() }
        if (parts.isEmpty() || parts.size > 3) return 0L
        return when (parts.size) {
            1 -> parts[0].coerceAtLeast(0L)
            2 -> (parts[0] * 60L + parts[1]).coerceAtLeast(0L)
            3 -> (parts[0] * 3600L + parts[1] * 60L + parts[2]).coerceAtLeast(0L)
            else -> 0L
        }
    }

    internal fun extractYouTubeSearchEpisodesFromHtmlOrJson(
        text: String,
        maxResults: Int = 24
    ): List<YouTubeSearchEpisode> {
        if (text.isBlank()) return emptyList()
        val out = LinkedHashMap<String, YouTubeSearchEpisode>()
        val jsonCandidates = buildList {
            if (text.trimStart().startsWith("{")) {
                add(text.trimStart())
            } else {
                Regex("""ytInitialData\s*=\s*\{""").find(text)?.let { match ->
                    extractBalancedJsonObject(text, match.range.last)?.let { add(it) }
                }
            }
        }
        for (jsonText in jsonCandidates) {
            runCatching {
                collectSearchEpisodesFromJsonNode(JSONObject(jsonText), out, maxResults)
            }
            if (out.size >= maxResults) break
        }
        return out.values.toList()
    }

    private fun extractYouTubeTextValue(obj: JSONObject?): String? {
        if (obj == null) return null
        obj.optString("simpleText").takeIf { it.isNotBlank() }?.let { return it.trim() }
        val runs = obj.optJSONArray("runs") ?: return null
        val joined = (0 until runs.length()).joinToString("") { idx ->
            runs.optJSONObject(idx)?.optString("text").orEmpty()
        }.trim()
        return joined.takeIf { it.isNotBlank() }
    }

    private fun extractOverlayDurationText(itemObj: JSONObject): String? {
        val overlays = itemObj.optJSONArray("thumbnailOverlays") ?: return null
        for (i in 0 until overlays.length()) {
            val status = overlays.optJSONObject(i)
                ?.optJSONObject("thumbnailOverlayTimeStatusRenderer")
                ?: continue
            val style = status.optString("style")
            if (style.equals("LIVE", ignoreCase = true)) return null
            extractYouTubeTextValue(status.optJSONObject("text"))?.let { return it }
        }
        return null
    }

    private fun collectSearchEpisodesFromJsonNode(
        node: Any?,
        out: LinkedHashMap<String, YouTubeSearchEpisode>,
        maxResults: Int
    ) {
        if (out.size >= maxResults) return
        when (node) {
            is JSONObject -> {
                for (rendererKey in listOf(
                    "videoRenderer",
                    "compactVideoRenderer",
                    "videoWithContextRenderer",
                    "gridVideoRenderer"
                )) {
                    node.optJSONObject(rendererKey)?.let { itemObj ->
                        val vid = itemObj.optString("videoId").trim()
                        if (vid.matches(Regex("[A-Za-z0-9_-]{11}"))) {
                            val titleText = extractYouTubeTextValue(itemObj.optJSONObject("title"))
                                ?: extractYouTubeTextValue(itemObj.optJSONObject("headline"))
                                ?: return@let
                            val lengthText = extractYouTubeTextValue(itemObj.optJSONObject("lengthText"))
                                ?: extractOverlayDurationText(itemObj)
                            val durationSec = parseDurationClockToSeconds(lengthText)
                            if (durationSec > 0L && !out.containsKey(vid)) {
                                out[vid] = YouTubeSearchEpisode(
                                    videoId = vid,
                                    title = titleText,
                                    watchUrl = "https://www.youtube.com/watch?v=$vid",
                                    durationSec = durationSec
                                )
                            }
                        }
                    }
                    if (out.size >= maxResults) return
                }
                val keys = node.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    collectSearchEpisodesFromJsonNode(node.opt(key), out, maxResults)
                    if (out.size >= maxResults) return
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    collectSearchEpisodesFromJsonNode(node.opt(i), out, maxResults)
                    if (out.size >= maxResults) return
                }
            }
        }
    }

    suspend fun searchYouTubeEpisodes(
        query: String,
        maxResults: Int = 24,
        minDurationSec: Long = 120L,
        maxDurationSec: Long = 3600L
    ): List<YouTubeSearchEpisode> = withContext(Dispatchers.IO) {
        val trimmedQuery = query.trim()
        if (trimmedQuery.isBlank()) return@withContext emptyList()

        val baseUrl = youtubeApiBaseUrlOverrideForTest ?: "https://www.youtube.com"
        val desktopUa = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
        val collected = LinkedHashMap<String, YouTubeSearchEpisode>()

        fun postSearch(
            clientName: String,
            clientVersion: String,
            clientIdNumber: String,
            userAgent: String
        ): String {
            val payloadJson = JSONObject().apply {
                put(
                    "context",
                    JSONObject().put(
                        "client",
                        JSONObject().apply {
                            put("clientName", clientName)
                            put("clientVersion", clientVersion)
                            put("hl", "en")
                            put("gl", "US")
                        }
                    )
                )
                put("query", trimmedQuery)
            }.toString()

            return runCatching {
                val conn = openConfiguredConnection(
                    url = URL("$baseUrl/youtubei/v1/search?prettyPrint=false"),
                    preferIpv4First = false,
                    connectTimeoutMs = 8_000,
                    readTimeoutMs = 12_000
                ).apply {
                    requestMethod = "POST"
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                    setRequestProperty("Accept", "application/json")
                    setRequestProperty("Accept-Encoding", "gzip")
                    setRequestProperty("User-Agent", userAgent)
                    setRequestProperty("Origin", baseUrl)
                    setRequestProperty("Referer", "$baseUrl/")
                    setRequestProperty("X-YouTube-Client-Name", clientIdNumber)
                    setRequestProperty("X-YouTube-Client-Version", clientVersion)
                }
                try {
                    conn.outputStream.use { out ->
                        out.write(payloadJson.toByteArray(Charsets.UTF_8))
                        out.flush()
                    }
                    if (conn.responseCode in 200..299) {
                        readDecodedTextStream(conn, maxChars = 2_500_000)
                    } else {
                        ""
                    }
                } finally {
                    conn.disconnect()
                }
            }.getOrDefault("")
        }

        val webSearchBody = postSearch("WEB", "2.20250312.01.00", "1", desktopUa)
        if (webSearchBody.isNotBlank()) {
            extractYouTubeSearchEpisodesFromHtmlOrJson(webSearchBody, maxResults = maxResults * 2)
                .forEach { collected.putIfAbsent(it.videoId, it) }
        }

        if (collected.isEmpty()) {
            val mwebSearchBody = postSearch("MWEB", "2.20250312.01.00", "2", CHROME_MOBILE_UA)
            if (mwebSearchBody.isNotBlank()) {
                extractYouTubeSearchEpisodesFromHtmlOrJson(mwebSearchBody, maxResults = maxResults * 2)
                    .forEach { collected.putIfAbsent(it.videoId, it) }
            }
        }

        if (collected.isEmpty()) {
            val encodedQ = URLEncoder.encode(trimmedQuery, "UTF-8")
            for (ua in listOf(desktopUa, CHROME_MOBILE_UA)) {
                val html = fetchTextBody(
                    url = "$baseUrl/results?search_query=$encodedQ",
                    headers = mapOf(
                        "User-Agent" to ua,
                        "Accept-Language" to "en-US,en;q=0.9"
                    ),
                    maxChars = 3_000_000,
                    allowGzip = true,
                    connectTimeoutMs = 8_000,
                    readTimeoutMs = 12_000
                )
                if (html.isNotBlank()) {
                    extractYouTubeSearchEpisodesFromHtmlOrJson(html, maxResults = maxResults * 2)
                        .forEach { collected.putIfAbsent(it.videoId, it) }
                }
                if (collected.isNotEmpty()) break
            }
        }

        val allEpisodes = collected.values.toList()
        val preferred = allEpisodes.filter { ep ->
            ep.durationSec in minDurationSec..maxDurationSec
        }
        (if (preferred.isNotEmpty()) preferred else allEpisodes.filter { it.durationSec >= 60L })
            .distinctBy { it.title.lowercase().trim() }
            .take(maxResults)
    }

    private fun probeYouTubeStreamUrl(url: String, headers: Map<String, String>): Boolean {
        if (url.isBlank() || isHlsUrl(url)) return false
        return runCatching {
            val conn = openConfiguredConnection(
                url = URL(url),
                preferIpv4First = true,
                connectTimeoutMs = 4_000,
                readTimeoutMs = 4_000
            ).apply {
                requestMethod = "GET"
                instanceFollowRedirects = true
                setRequestProperty("Range", "bytes=0-1")
                val ua = headers.entries.firstOrNull { it.key.equals("User-Agent", ignoreCase = true) }?.value
                    ?: CHROME_MOBILE_UA
                setRequestProperty("User-Agent", ua)
                headers.forEach { (k, v) ->
                    if (!k.equals("User-Agent", ignoreCase = true) && !k.equals("Range", ignoreCase = true)) {
                        setRequestProperty(k, v)
                    }
                }
            }
            try {
                val code = conn.responseCode
                code == 200 || code == 206
            } finally {
                conn.disconnect()
            }
        }.getOrDefault(false)
    }

    private fun expandStreamOptions(
        candidates: List<ResolvedMediaStream>,
        titleHint: String?
    ): List<ResolvedPlayableYouTubeStream> {
        val seen = HashSet<String>()
        val options = ArrayList<ResolvedPlayableYouTubeStream>()
        fun addOpt(primary: String?, audio: String?, hint: String?, hdrs: Map<String, String>) {
            if (primary.isNullOrBlank() || isHlsUrl(primary)) return
            if (!audio.isNullOrBlank() && isHlsUrl(audio)) return
            val key = "$primary|${audio.orEmpty()}"
            if (seen.add(key)) {
                options.add(
                    ResolvedPlayableYouTubeStream(
                        primaryUrl = primary,
                        adaptiveAudioUrl = audio,
                        titleHint = hint ?: titleHint,
                        headers = hdrs
                    )
                )
            }
        }
        // Prefer progressive MP4 streams first (single direct stream for ExoPlayer),
        // then adaptive MP4+M4A (played cleanly via MergingMediaSource).
        for (cand in candidates) {
            if (cand.adaptiveAudioUrl == null) {
                addOpt(cand.primaryVideoUrl, null, cand.titleHint, cand.headers)
            }
            addOpt(cand.fallbackProgressiveUrl, null, cand.titleHint, cand.headers)
        }
        for (cand in candidates) {
            addOpt(cand.primaryVideoUrl, cand.adaptiveAudioUrl, cand.titleHint, cand.headers)
        }
        return options
    }

    suspend fun resolvePlayableYouTubeStream(
        context: Context,
        videoId: String,
        watchUrl: String,
        qualityLabel: String = "480p",
        titleHint: String? = null,
        forceFresh: Boolean = false
    ): ResolvedPlayableYouTubeStream? = withContext(Dispatchers.IO) {
        val cleanId = videoId.trim().ifBlank {
            extractYouTubeVideoId(watchUrl).orEmpty()
        }
        if (cleanId.isBlank()) return@withContext null
        val pageUrl = watchUrl.ifBlank { "https://www.youtube.com/watch?v=$cleanId" }

        if (forceFresh) {
            invalidateYouTubeVideoCaches(cleanId)
        }

        val primaryCandidates = resolveYouTubeStreamCandidates(
            context = context,
            videoId = cleanId,
            pageUrl = pageUrl,
            qualityLabel = qualityLabel,
            titleHint = titleHint,
            capturedPlayerJson = null,
            capturedStreams = emptyList()
        )
        val primaryOptions = expandStreamOptions(primaryCandidates, titleHint)
        for (opt in primaryOptions) {
            val videoOk = probeYouTubeStreamUrl(opt.primaryUrl, opt.headers)
            val audioOk = opt.adaptiveAudioUrl == null || probeYouTubeStreamUrl(opt.adaptiveAudioUrl, opt.headers)
            if (videoOk && audioOk) {
                return@withContext opt
            }
        }

        val primarySignatures = primaryCandidates.map { "${it.primaryVideoUrl}|${it.adaptiveAudioUrl}" }.toSet()
        val tier2Candidates = resolveYouTubeTier2BackupCandidates(
            context = context,
            videoId = cleanId,
            pageUrl = pageUrl,
            qualityLabel = qualityLabel,
            titleHint = titleHint,
            excludeSignatures = primarySignatures,
            forceFreshNativeFirst = false
        )
        val tier2Options = expandStreamOptions(tier2Candidates, titleHint)
        for (opt in tier2Options) {
            val videoOk = probeYouTubeStreamUrl(opt.primaryUrl, opt.headers)
            val audioOk = opt.adaptiveAudioUrl == null || probeYouTubeStreamUrl(opt.adaptiveAudioUrl, opt.headers)
            if (videoOk && audioOk) {
                return@withContext opt
            }
        }

        // If every probe timed out or failed due to test harness isolation, return first non-HLS option if any
        primaryOptions.firstOrNull() ?: tier2Options.firstOrNull()
    }

    fun isM3u8StreamUrl(url: String): Boolean {
        val clean = extractFirstUrl(url) ?: url.trim()
        val parsed = runCatching { URL(clean) }.getOrNull() ?: return false
        val scheme = parsed.protocol.lowercase()
        if (scheme != "http" && scheme != "https") return false
        if (isYouTubeUrl(clean)) return false
        val path = parsed.path.lowercase()
        val query = parsed.query.orEmpty().lowercase()
        return path.endsWith(".m3u8") ||
            path.endsWith(".m3u") ||
            path.contains(".m3u8") ||
            query.contains(".m3u8") ||
            query.contains("format=m3u8") ||
            query.contains("type=m3u8") ||
            clean.contains("manifest/hls", ignoreCase = true)
    }

    private fun deriveTitleFromM3u8Url(url: String): String {
        val parsed = runCatching { URL(url) }.getOrNull() ?: return "M3U8 Live Stream"
        val rawSeg = parsed.path
            .substringAfterLast('/')
            .substringBefore('?')
            .trim()
        val stem = rawSeg
            .replace(Regex("""\.(m3u8?|ts|mp4)$""", RegexOption.IGNORE_CASE), "")
            .replace('_', ' ')
            .replace('-', ' ')
            .replace(Regex("""\s+"""), " ")
            .trim()
        val genericNames = setOf("index", "master", "playlist", "stream", "live", "chunklist", "manifest", "prog_index")
        if (stem.isNotBlank() && stem.lowercase() !in genericNames) {
            return stem.split(' ').joinToString(" ") { word ->
                word.replaceFirstChar { ch -> if (ch.isLowerCase()) ch.titlecase() else ch.toString() }
            }
        }
        val parentSeg = parsed.path
            .split('/')
            .filter { it.isNotBlank() }
            .dropLast(1)
            .lastOrNull()
            ?.replace('_', ' ')
            ?.replace('-', ' ')
            ?.trim()
            ?.takeIf { it.isNotBlank() && it.lowercase() !in setOf("hls", "live", "tv", "streams", "stream") }
        if (!parentSeg.isNullOrBlank()) {
            return parentSeg.split(' ').joinToString(" ") { word ->
                word.replaceFirstChar { ch -> if (ch.isLowerCase()) ch.titlecase() else ch.toString() }
            }
        }
        return parsed.host.removePrefix("www.").ifBlank { "M3U8 Live Stream" }
    }

    private fun parseM3u8ChannelListBody(
        body: String,
        baseUrl: String?
    ): List<M3u8ResolvedStream> {
        val lines = body.lines().map { it.trim() }.filter { it.isNotBlank() }
        if (lines.none { it.startsWith("#EXTM3U", ignoreCase = true) } &&
            lines.none { it.startsWith("#EXTINF", ignoreCase = true) }
        ) {
            return emptyList()
        }
        val isHlsMediaOrMaster = lines.any {
            it.startsWith("#EXT-X-TARGETDURATION", ignoreCase = true) ||
                it.startsWith("#EXT-X-STREAM-INF", ignoreCase = true) ||
                it.startsWith("#EXT-X-MEDIA-SEQUENCE", ignoreCase = true)
        }
        if (isHlsMediaOrMaster) return emptyList()

        val result = ArrayList<M3u8ResolvedStream>()
        val seen = HashSet<String>()
        var pendingTitle: String? = null
        for (line in lines) {
            if (line.startsWith("#EXTINF", ignoreCase = true)) {
                val afterComma = line.substringAfter(',', "").trim()
                val tvName = Regex("""tvg-name\s*=\s*"([^"]+)"""", RegexOption.IGNORE_CASE)
                    .find(line)
                    ?.groupValues
                    ?.getOrNull(1)
                    ?.trim()
                pendingTitle = afterComma.ifBlank { tvName }?.takeIf { it.isNotBlank() }
            } else if (!line.startsWith("#")) {
                val resolvedUrl = when {
                    isValidHttpUrl(line) -> line
                    baseUrl != null -> resolveRelativeUrl(baseUrl, line)
                    else -> null
                }
                if (resolvedUrl != null && !isYouTubeUrl(resolvedUrl) && seen.add(resolvedUrl)) {
                    val title = pendingTitle ?: deriveTitleFromM3u8Url(resolvedUrl)
                    result.add(
                        M3u8ResolvedStream(
                            streamUrl = resolvedUrl,
                            title = title,
                            durationSec = 3600L,
                            isLive = true,
                            hasKnownDuration = false
                        )
                    )
                }
                pendingTitle = null
            }
        }
        return result
    }

    private fun inspectSingleHlsManifestBody(
        streamUrl: String,
        body: String
    ): M3u8ResolvedStream {
        val lines = body.lines().map { it.trim() }.filter { it.isNotBlank() }
        val explicitPlaylistTitle = lines.firstOrNull { it.startsWith("#PLAYLIST:", ignoreCase = true) }
            ?.substringAfter(':', "")
            ?.trim()
            ?.takeIf { it.isNotBlank() }
        val isMaster = lines.any { it.startsWith("#EXT-X-STREAM-INF", ignoreCase = true) }
        val hasEndList = lines.any { it.equals("#EXT-X-ENDLIST", ignoreCase = true) }
        var sumSeconds = 0.0
        for (line in lines) {
            if (line.startsWith("#EXTINF:", ignoreCase = true)) {
                val durToken = line.substringAfter(':', "")
                    .substringBefore(',')
                    .trim()
                    .toDoubleOrNull()
                if (durToken != null && durToken > 0.0) {
                    sumSeconds += durToken
                }
            }
        }
        val roundedVodSec = kotlin.math.ceil(sumSeconds).toLong()
        val isLive = isMaster || !hasEndList || roundedVodSec <= 0L
        val finalDurationSec = if (!isLive && roundedVodSec >= 2L) roundedVodSec else 3600L
        return M3u8ResolvedStream(
            streamUrl = streamUrl,
            title = explicitPlaylistTitle ?: deriveTitleFromM3u8Url(streamUrl),
            durationSec = finalDurationSec,
            isLive = isLive,
            hasKnownDuration = !isLive && roundedVodSec >= 2L
        )
    }

    suspend fun resolveM3u8StreamEntries(rawInput: String): List<M3u8ResolvedStream> = withContext(Dispatchers.IO) {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return@withContext emptyList()

        // 1. If user pasted an M3U / #EXTM3U channel list directly in text:
        if (trimmed.contains("#EXTM3U", ignoreCase = true) || trimmed.contains("#EXTINF", ignoreCase = true)) {
            val inlineChannels = parseM3u8ChannelListBody(trimmed, baseUrl = null)
            if (inlineChannels.isNotEmpty()) return@withContext inlineChannels
        }

        // 2. Extract multiple HTTP/HTTPS URLs if user pasted several M3U8 links separated by whitespace/newlines
        val urls = Regex("""https?://[^\s"'<>]+""", RegexOption.IGNORE_CASE)
            .findAll(trimmed)
            .map { it.value.trimEnd('.', ',', ';', ')') }
            .distinct()
            .toList()
        if (urls.isEmpty()) return@withContext emptyList()

        val resolved = ArrayList<M3u8ResolvedStream>()
        val seen = HashSet<String>()
        for (candidateUrl in urls) {
            if (isYouTubeUrl(candidateUrl) || !isValidHttpUrl(candidateUrl)) continue
            val looksM3u8 = isM3u8StreamUrl(candidateUrl)
            val probedResult = runCatching {
                val hop = openFollowingRedirects(
                    startUrl = candidateUrl,
                    baseHeaders = mapOf("User-Agent" to CHROME_MOBILE_UA),
                    connectTimeoutMs = 4_000,
                    readTimeoutMs = 5_000,
                    allowGzip = true,
                    maxConnectAttempts = 1
                )
                val conn = hop.connection
                if (conn != null) {
                    try {
                        val code = conn.responseCode
                        val contentType = conn.contentType.orEmpty().lowercase()
                        if (code in 200..299) {
                            val body = readDecodedTextStream(conn, maxChars = 256_000)
                            val finalUrl = hop.finalUrl?.takeIf { it.isNotBlank() } ?: candidateUrl
                            val multiChannel = parseM3u8ChannelListBody(body, finalUrl)
                            if (multiChannel.isNotEmpty()) {
                                multiChannel
                            } else if (body.trimStart().startsWith("#EXTM3U", ignoreCase = true) ||
                                contentType.contains("mpegurl") ||
                                looksM3u8
                            ) {
                                listOf(inspectSingleHlsManifestBody(candidateUrl, body))
                            } else {
                                emptyList()
                            }
                        } else {
                            emptyList()
                        }
                    } finally {
                        conn.disconnect()
                    }
                } else {
                    emptyList()
                }
            }.getOrDefault(emptyList())

            if (probedResult.isNotEmpty()) {
                for (item in probedResult) {
                    if (seen.add(item.streamUrl)) {
                        resolved.add(item)
                    }
                }
            } else if (looksM3u8 && seen.add(candidateUrl)) {
                resolved.add(
                    M3u8ResolvedStream(
                        streamUrl = candidateUrl,
                        title = deriveTitleFromM3u8Url(candidateUrl),
                        durationSec = 3600L,
                        isLive = true,
                        hasKnownDuration = false
                    )
                )
            }
        }
        resolved
    }
}
