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
import java.net.URLEncoder
import java.nio.ByteBuffer

sealed interface VideoDownloadOutcome {
    data class Success(
        val savedDisplayName: String,
        val folderName: String = VideoDownloadManager.PUBLIC_FOLDER_NAME
    ) : VideoDownloadOutcome

    data class Error(val message: String) : VideoDownloadOutcome
}

internal data class ResolvedMediaStream(
    val primaryVideoUrl: String,
    val adaptiveAudioUrl: String? = null,
    val titleHint: String? = null,
    val headers: Map<String, String> = emptyMap(),
    val fallbackProgressiveUrl: String? = null
)

internal data class YouTubeStreamCandidate(
    val url: String,
    val height: Int,
    val mimeType: String,
    val qualityLabel: String,
    val isProgressive: Boolean
)

object VideoDownloadManager {

    const val PUBLIC_FOLDER_NAME = "Zing Player HD"
    private const val DOWNLOAD_CHANNEL_ID = "zing_video_downloads"
    private const val DOWNLOAD_NOTIFICATION_ID = 4207

    private const val CHROME_MOBILE_UA =
        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

    val QUALITY_OPTIONS = listOf("144p", "240p", "360p", "480p", "720p", "1080p")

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

    fun targetHeightForQuality(qualityLabel: String): Int = when (qualityLabel.lowercase()) {
        "144p" -> 144
        "240p" -> 240
        "360p" -> 360
        "480p" -> 480
        "1080p" -> 1080
        else -> 720
    }

    fun isYouTubeUrl(url: String): Boolean {
        return extractYouTubeVideoId(url) != null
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
     * Ensures the public "Movies/Zing Player HD" folder exists on device storage so Gallery,
     * File Manager, and Zing Player HD can discover downloaded videos cleanly.
     */
    fun ensurePublicDownloadFolder(context: Context): File? {
        return runCatching {
            @Suppress("DEPRECATION")
            val moviesRoot = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES)
                ?: context.getExternalFilesDir(Environment.DIRECTORY_MOVIES)
                ?: context.filesDir
            File(moviesRoot, PUBLIC_FOLDER_NAME).apply {
                if (!exists()) mkdirs()
            }
        }.getOrNull()
    }

    /**
     * Downloads a real video stream directly inside the app dialog & system notification bar
     * into the public "Movies/Zing Player HD" storage folder and indexes it via MediaStore &
     * MediaScannerConnection. Never creates fake/dummy files.
     */
    suspend fun downloadVideo(
        context: Context,
        rawUrl: String,
        qualityLabel: String,
        onProgress: (Int) -> Unit
    ): VideoDownloadOutcome = withContext(Dispatchers.IO) {
        val cleanUrl = extractFirstUrl(rawUrl)
        if (cleanUrl == null || !isValidHttpUrl(cleanUrl)) {
            return@withContext VideoDownloadOutcome.Error(
                "Please enter a valid video URL starting with https:// or http://"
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
            val resolved = resolveMediaStream(context, cleanUrl, qualityLabel)
                ?: run {
                    val msg = "Unable to extract a direct downloadable video stream from this page."
                    postCompletionNotification(context, "Download Failed", msg)
                    return@withContext VideoDownloadOutcome.Error(msg)
                }

            val baseTitle = sanitizeFileTitle(resolved.titleHint)
            ensurePublicDownloadFolder(context)

            var lastNotifiedPct = -1
            val reportProgress: (Int) -> Unit = { pct ->
                val clamped = pct.coerceIn(0, 100)
                onProgress(clamped)
                if (clamped == 100 || clamped - lastNotifiedPct >= 5) {
                    lastNotifiedPct = clamped
                    postProgressNotification(
                        context = context,
                        title = "Downloading ($qualityLabel)",
                        text = "${baseTitle.ifBlank { "Video" }} • $clamped%",
                        progress = clamped,
                        ongoing = clamped < 100
                    )
                }
            }

            // Case 1: Dual adaptive YouTube MP4 video + M4A audio requiring MediaMuxer for full HD
            if (!resolved.adaptiveAudioUrl.isNullOrBlank()) {
                val muxOutcome = downloadAndMuxAdaptiveMp4(
                    context = context,
                    videoUrl = resolved.primaryVideoUrl,
                    audioUrl = resolved.adaptiveAudioUrl,
                    headers = resolved.headers,
                    baseTitle = baseTitle,
                    qualityLabel = qualityLabel,
                    onProgress = reportProgress
                )
                if (muxOutcome != null) {
                    postCompletionNotification(
                        context,
                        "Download Complete ($qualityLabel)",
                        "Saved to $PUBLIC_FOLDER_NAME: ${muxOutcome.savedDisplayName}"
                    )
                    return@withContext muxOutcome
                }
                // Fall back to progressive stream if available
                val fallbackUrl = resolved.fallbackProgressiveUrl
                if (fallbackUrl.isNullOrBlank()) {
                    val msg = "Unable to combine HD video and audio streams for this video."
                    postCompletionNotification(context, "Download Failed", msg)
                    return@withContext VideoDownloadOutcome.Error(msg)
                }
                return@withContext downloadSingleStreamToPublicFolder(
                    context = context,
                    streamUrl = fallbackUrl,
                    headers = resolved.headers,
                    baseTitle = baseTitle,
                    qualityLabel = qualityLabel,
                    onProgress = reportProgress
                )
            }

            // Case 2: Direct single playable video stream
            return@withContext downloadSingleStreamToPublicFolder(
                context = context,
                streamUrl = resolved.primaryVideoUrl,
                headers = resolved.headers,
                baseTitle = baseTitle,
                qualityLabel = qualityLabel,
                onProgress = reportProgress
            )
        } catch (t: Throwable) {
            val msg = t.localizedMessage?.takeIf { it.isNotBlank() }
                ?: "Network error while downloading video. Please check your connection."
            postCompletionNotification(context, "Download Failed", msg)
            VideoDownloadOutcome.Error(msg)
        }
    }

    private fun downloadSingleStreamToPublicFolder(
        context: Context,
        streamUrl: String,
        headers: Map<String, String>,
        baseTitle: String,
        qualityLabel: String,
        onProgress: (Int) -> Unit
    ): VideoDownloadOutcome {
        val connResult = openFollowingRedirects(streamUrl, headers)
        val connection = connResult.connection
            ?: run {
                val msg = "Unable to connect to video stream."
                postCompletionNotification(context, "Download Failed", msg)
                return VideoDownloadOutcome.Error(msg)
            }

        try {
            val status = connection.responseCode
            if (status !in 200..299) {
                val msg = "Server returned HTTP $status while downloading video."
                postCompletionNotification(context, "Download Failed", msg)
                return VideoDownloadOutcome.Error(msg)
            }

            val contentType = (connection.contentType ?: "").lowercase()
            if (contentType.contains("text/html") || contentType.contains("application/json")) {
                val msg = "This link returned a web page instead of a video stream."
                postCompletionNotification(context, "Download Failed", msg)
                return VideoDownloadOutcome.Error(msg)
            }

            val totalBytes = connection.contentLengthLong
            val ext = guessFileExtension(connection.url.toString(), contentType)
            val displayName = buildDisplayName(baseTitle, qualityLabel, ext)

            val savedOk = saveToPublicMoviesZingFolder(
                context = context,
                displayName = displayName,
                mimeType = mimeForExtension(ext)
            ) { out ->
                copyStreamWithProgress(connection, totalBytes, out, onProgress)
            }

            return if (savedOk) {
                postCompletionNotification(
                    context,
                    "Download Complete ($qualityLabel)",
                    "Saved to $PUBLIC_FOLDER_NAME: $displayName"
                )
                VideoDownloadOutcome.Success(displayName, PUBLIC_FOLDER_NAME)
            } else {
                val msg = "Storage unavailable to save downloaded video."
                postCompletionNotification(context, "Download Failed", msg)
                VideoDownloadOutcome.Error(msg)
            }
        } finally {
            connection.disconnect()
        }
    }

    private fun downloadAndMuxAdaptiveMp4(
        context: Context,
        videoUrl: String,
        audioUrl: String,
        headers: Map<String, String>,
        baseTitle: String,
        qualityLabel: String,
        onProgress: (Int) -> Unit
    ): VideoDownloadOutcome.Success? {
        val tempDir = File(context.cacheDir, "zing_dl_tmp").apply { mkdirs() }
        val tempVideo = File(tempDir, "v_${System.currentTimeMillis()}.mp4")
        val tempAudio = File(tempDir, "a_${System.currentTimeMillis()}.m4a")
        val tempMuxed = File(tempDir, "m_${System.currentTimeMillis()}.mp4")
        return try {
            val vOk = downloadToTempFile(videoUrl, headers, tempVideo) { p ->
                onProgress((p * 0.70f).toInt().coerceIn(1, 70))
            }
            if (!vOk || tempVideo.length() <= 0L) return null

            val aOk = downloadToTempFile(audioUrl, headers, tempAudio) { p ->
                onProgress(70 + (p * 0.20f).toInt().coerceIn(1, 20))
            }
            if (!aOk || tempAudio.length() <= 0L) return null

            onProgress(92)
            muxMp4AndAudio(tempVideo, tempAudio, tempMuxed)
            if (!tempMuxed.exists() || tempMuxed.length() <= 0L) return null

            onProgress(96)
            val displayName = buildDisplayName(baseTitle, qualityLabel, "mp4")
            val savedOk = saveToPublicMoviesZingFolder(
                context = context,
                displayName = displayName,
                mimeType = "video/mp4"
            ) { out ->
                FileInputStream(tempMuxed).use { input ->
                    val buffer = ByteArray(32 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        out.write(buffer, 0, read)
                    }
                    out.flush()
                }
            }
            onProgress(100)
            if (savedOk) VideoDownloadOutcome.Success(displayName, PUBLIC_FOLDER_NAME) else null
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { tempVideo.delete() }
            runCatching { tempAudio.delete() }
            runCatching { tempMuxed.delete() }
        }
    }

    private fun downloadToTempFile(
        url: String,
        headers: Map<String, String>,
        dest: File,
        onPct: (Int) -> Unit
    ): Boolean {
        val connResult = openFollowingRedirects(url, headers)
        val conn = connResult.connection ?: return false
        return try {
            if (conn.responseCode !in 200..299) return false
            val ct = (conn.contentType ?: "").lowercase()
            if (ct.contains("text/html") || ct.contains("application/json")) return false
            val total = conn.contentLengthLong
            FileOutputStream(dest).use { out ->
                copyStreamWithProgress(conn, total, out, onPct)
            }
            true
        } finally {
            conn.disconnect()
        }
    }

    private fun muxMp4AndAudio(videoFile: File, audioFile: File, outputFile: File) {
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

            videoExtractor.selectTrack(vTrackSrc)
            audioExtractor.selectTrack(aTrackSrc)

            muxer = MediaMuxer(outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            val vTrackDst = muxer.addTrack(vFormat)
            val aTrackDst = muxer.addTrack(aFormat)
            muxer.start()

            val bufferSize = 1024 * 1024
            val buffer = ByteBuffer.allocate(bufferSize)
            val bufferInfo = MediaCodec.BufferInfo()

            while (true) {
                val sampleSize = videoExtractor.readSampleData(buffer, 0)
                if (sampleSize < 0) break
                bufferInfo.offset = 0
                bufferInfo.size = sampleSize
                bufferInfo.presentationTimeUs = videoExtractor.sampleTime
                bufferInfo.flags = videoExtractor.sampleFlags
                muxer.writeSampleData(vTrackDst, buffer, bufferInfo)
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
                audioExtractor.advance()
            }
        } finally {
            runCatching { muxer?.stop() }
            runCatching { muxer?.release() }
            runCatching { videoExtractor.release() }
            runCatching { audioExtractor.release() }
        }
    }

    private fun saveToPublicMoviesZingFolder(
        context: Context,
        displayName: String,
        mimeType: String,
        writer: (java.io.OutputStream) -> Unit
    ): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, displayName)
                put(MediaStore.Video.Media.MIME_TYPE, mimeType)
                put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/$PUBLIC_FOLDER_NAME")
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val itemUri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                ?: return false
            try {
                resolver.openOutputStream(itemUri)?.use { out ->
                    writer(out)
                } ?: run {
                    runCatching { resolver.delete(itemUri, null, null) }
                    return false
                }
                values.clear()
                values.put(MediaStore.Video.Media.IS_PENDING, 0)
                resolver.update(itemUri, values, null, null)

                // Query physical path if visible & run MediaScannerConnection so Gallery + File Manager refresh right away
                val scannedPath = queryDataPath(context, itemUri)
                if (!scannedPath.isNullOrBlank()) {
                    MediaScannerConnection.scanFile(context, arrayOf(scannedPath), arrayOf(mimeType), null)
                }
                runCatching { resolver.notifyChange(itemUri, null) }
                true
            } catch (t: Throwable) {
                runCatching { resolver.delete(itemUri, null, null) }
                throw t
            }
        } else {
            @Suppress("DEPRECATION")
            val publicDir = File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES),
                PUBLIC_FOLDER_NAME
            )
            val targetDir = if (publicDir.exists() || publicDir.mkdirs()) {
                publicDir
            } else {
                File(
                    context.getExternalFilesDir(Environment.DIRECTORY_MOVIES) ?: context.filesDir,
                    PUBLIC_FOLDER_NAME
                ).apply { mkdirs() }
            }
            val outFile = File(targetDir, displayName)
            FileOutputStream(outFile).use { out ->
                writer(out)
            }
            MediaScannerConnection.scanFile(context, arrayOf(outFile.absolutePath), arrayOf(mimeType), null)
            true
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

    private fun resolveMediaStream(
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

        // Fast-path YouTube URLs cleanly before generic redirects
        extractYouTubeVideoId(inputUrl)?.let { videoId ->
            resolveYouTubeStream(context, videoId, qualityLabel)?.let { return it }
        }

        // Fast-path TikTok short & full URLs
        if (isTikTokUrl(inputUrl)) {
            resolveTikTokStream(context, inputUrl, qualityLabel)?.let { return it }
        }

        // Follow multi-hop redirects (with cookies) for all shortened/generic URLs
        val initialHeaders = defaultHeadersForUrl(context, inputUrl)
        val hopResult = openFollowingRedirects(inputUrl, initialHeaders)
        val finalUrl = hopResult.finalUrl ?: inputUrl
        val conn = hopResult.connection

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

                // Re-check if redirect landed on YouTube or TikTok
                extractYouTubeVideoId(finalUrl)?.let { redirectedYtId ->
                    conn.disconnect()
                    resolveYouTubeStream(context, redirectedYtId, qualityLabel)?.let { return it }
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
                    // Check meta refresh or canonical YouTube/TikTok inside HTML
                    extractMetaRefreshUrl(html, finalUrl)?.let { metaTarget ->
                        if (metaTarget != finalUrl) {
                            resolveMediaStream(context, metaTarget, qualityLabel)?.let { return it }
                        }
                    }
                    extractYouTubeStreamFromHtml(html, qualityLabel)?.let { return it }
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

    private fun resolveYouTubeStream(
        context: Context,
        videoId: String,
        qualityLabel: String
    ): ResolvedMediaStream? {
        val cookieHeader = readWebViewCookies("https://m.youtube.com")

        // 1. Try YouTube InnerTube player API clients (ANDROID -> IOS -> TVHTML5_SIMPLY_EMBEDDED_PLAYER)
        val clients = listOf(
            Triple(
                "ANDROID",
                "19.09.37",
                """{"context":{"client":{"clientName":"ANDROID","clientVersion":"19.09.37","androidSdkVersion":30,"hl":"en","gl":"US"}},"videoId":"$videoId","contentCheckOk":true,"racyCheckOk":true}"""
            ) to "com.google.android.youtube/19.09.37 (Linux; U; Android 11) gzip",
            Triple(
                "IOS",
                "19.09.3",
                """{"context":{"client":{"clientName":"IOS","clientVersion":"19.09.3","deviceModel":"iPhone14,3","hl":"en","gl":"US"}},"videoId":"$videoId","contentCheckOk":true,"racyCheckOk":true}"""
            ) to "com.google.ios.youtube/19.09.3 (iPhone14,3; U; CPU iOS 15_6 like Mac OS X)",
            Triple(
                "TVHTML5_SIMPLY_EMBEDDED_PLAYER",
                "2.0",
                """{"context":{"client":{"clientName":"TVHTML5_SIMPLY_EMBEDDED_PLAYER","clientVersion":"2.0","hl":"en","gl":"US"},"thirdParty":{"embedUrl":"https://www.youtube.com/"}},"videoId":"$videoId","contentCheckOk":true,"racyCheckOk":true}"""
            ) to CHROME_MOBILE_UA
        )

        for ((clientSpec, ua) in clients) {
            val (_, _, payload) = clientSpec
            val json = postYouTubeInnerTubePlayer(payload, ua, cookieHeader) ?: continue
            parseYouTubePlayerResponseJson(json, qualityLabel, ua)?.let { return it }
        }

        // 2. Try fetching the watch page directly and parsing ytInitialPlayerResponse JSON
        val watchUrls = listOf(
            "https://www.youtube.com/watch?v=$videoId&has_verified=1&bpctr=9999999999",
            "https://m.youtube.com/watch?v=$videoId"
        )
        for (watchUrl in watchUrls) {
            val hop = openFollowingRedirects(
                watchUrl,
                defaultHeadersForUrl(context, watchUrl) + mapOf("Accept-Language" to "en-US,en;q=0.9")
            )
            val conn = hop.connection ?: continue
            val html = try {
                if (conn.responseCode in 200..299) readTruncatedBody(conn, maxChars = 600_000) else ""
            } finally {
                conn.disconnect()
            }
            extractYouTubeStreamFromHtml(html, qualityLabel)?.let { return it }
        }

        return null
    }

    private fun postYouTubeInnerTubePlayer(
        payloadJson: String,
        userAgent: String,
        cookieHeader: String
    ): String? {
        return runCatching {
            val endpoint = "https://www.youtube.com/youtubei/v1/player?prettyPrint=false"
            val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = 12_000
                readTimeout = 20_000
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                setRequestProperty("User-Agent", userAgent)
                setRequestProperty("Origin", "https://www.youtube.com")
                if (cookieHeader.isNotBlank()) {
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
    }

    internal fun extractYouTubeStreamFromHtml(
        html: String,
        qualityLabel: String = "720p"
    ): ResolvedMediaStream? {
        if (html.isBlank() || !html.contains("streamingData")) return null
        val marker = "ytInitialPlayerResponse"
        val markerIdx = html.indexOf(marker)
        if (markerIdx < 0) return null
        val braceStart = html.indexOf('{', markerIdx)
        if (braceStart < 0) return null
        val jsonSlice = extractBalancedJsonObject(html, braceStart) ?: return null
        return parseYouTubePlayerResponseJson(jsonSlice, qualityLabel, CHROME_MOBILE_UA)
    }

    internal fun parseYouTubePlayerResponseJson(
        jsonText: String,
        qualityLabel: String = "720p",
        userAgent: String = CHROME_MOBILE_UA
    ): ResolvedMediaStream? {
        return runCatching {
            val root = JSONObject(jsonText)
            val streamingData = root.optJSONObject("streamingData") ?: return@runCatching null
            val title = root.optJSONObject("videoDetails")?.optString("title")?.takeIf { it.isNotBlank() }

            val progressiveFormats = collectYouTubeCandidates(
                streamingData.optJSONArray("formats"),
                isProgressive = true
            )
            val adaptiveFormats = collectYouTubeCandidates(
                streamingData.optJSONArray("adaptiveFormats"),
                isProgressive = false
            )

            val targetHeight = targetHeightForQuality(qualityLabel)
            val headers = mapOf(
                "User-Agent" to userAgent,
                "Origin" to "https://www.youtube.com",
                "Referer" to "https://www.youtube.com/"
            )

            // Best progressive MP4 matching <= targetHeight (preferring closest to targetHeight)
            val bestProgressive = pickBestVideoCandidate(progressiveFormats, targetHeight)

            // Look for matching adaptive H.264/MP4 video + AAC/M4A audio for exact quality (especially 480p/720p/1080p)
            val mp4Videos = adaptiveFormats.filter {
                it.mimeType.startsWith("video/mp4", ignoreCase = true)
            }
            val bestAdaptiveVideo = pickBestVideoCandidate(
                mp4Videos.sortedByDescending { it.mimeType.contains("avc1", ignoreCase = true) },
                targetHeight
            )
            val bestAdaptiveAudio = adaptiveFormats
                .filter { it.mimeType.startsWith("audio/mp4", ignoreCase = true) }
                .maxByOrNull { if (it.mimeType.contains("mp4a", ignoreCase = true)) 1 else 0 }

            // Prefer adaptive H.264+AAC when user requested higher quality than progressive delivers
            val progressiveHeight = bestProgressive?.height ?: 0
            val adaptiveVid = bestAdaptiveVideo
            val adaptiveAud = bestAdaptiveAudio
            if (adaptiveVid != null &&
                adaptiveAud != null &&
                (
                    bestProgressive == null ||
                        adaptiveVid.height in (progressiveHeight + 1)..targetHeight ||
                        (
                            targetHeight > progressiveHeight &&
                                adaptiveVid.height > progressiveHeight &&
                                kotlin.math.abs(adaptiveVid.height - targetHeight) <
                                kotlin.math.abs(progressiveHeight - targetHeight)
                            )
                    )
            ) {
                return@runCatching ResolvedMediaStream(
                    primaryVideoUrl = adaptiveVid.url,
                    adaptiveAudioUrl = adaptiveAud.url,
                    titleHint = title,
                    headers = headers,
                    fallbackProgressiveUrl = bestProgressive?.url
                )
            }

            if (bestProgressive != null) {
                return@runCatching ResolvedMediaStream(
                    primaryVideoUrl = bestProgressive.url,
                    titleHint = title,
                    headers = headers
                )
            }

            // Fallback: hlsManifestUrl or any valid candidate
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
        isProgressive: Boolean
    ): List<YouTubeStreamCandidate> {
        if (array == null) return emptyList()
        val list = ArrayList<YouTubeStreamCandidate>(array.length())
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            val directUrl = obj.optString("url").takeIf { it.isNotBlank() && isValidHttpUrl(it) }
                ?: continue
            val mime = obj.optString("mimeType").lowercase()
            val height = obj.optInt("height", 0).let { h ->
                if (h > 0) h else Regex("""(\d{3,4})p""").find(obj.optString("qualityLabel"))
                    ?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
            }
            val qLabel = obj.optString("qualityLabel")
            list.add(
                YouTubeStreamCandidate(
                    url = directUrl,
                    height = height,
                    mimeType = mime,
                    qualityLabel = qLabel,
                    isProgressive = isProgressive
                )
            )
        }
        return list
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
            mp4Preferred.minByOrNull { kotlin.math.abs((it.height.takeIf { h -> h > 0 } ?: targetHeight) - targetHeight) }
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
                connectTimeout = 15_000
                readTimeout = 25_000
                for ((k, v) in mergedHeaders) {
                    setRequestProperty(k, v)
                }
            }

            val code = conn.responseCode
            // Collect Set-Cookie headers across redirect hops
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
        onProgress: (Int) -> Unit
    ) {
        BufferedInputStream(connection.inputStream).use { input ->
            val buffer = ByteArray(16 * 1024)
            var downloaded = 0L
            var lastReported = -1
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                output.write(buffer, 0, read)
                downloaded += read
                if (totalBytes > 0L) {
                    val pct = ((downloaded * 100L) / totalBytes).toInt().coerceIn(1, 100)
                    if (pct != lastReported) {
                        lastReported = pct
                        onProgress(pct)
                    }
                } else if (lastReported < 50) {
                    // Chunked/unknown Content-Length stream still shows live indeterminate->moving progress
                    val est = (downloaded / (128 * 1024L)).toInt().coerceIn(5, 90)
                    if (est != lastReported) {
                        lastReported = est
                        onProgress(est)
                    }
                }
            }
            output.flush()
            onProgress(100)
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
        ongoing: Boolean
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
            manager.notify(DOWNLOAD_NOTIFICATION_ID, builder.build())
        }
    }

    private fun postCompletionNotification(
        context: Context,
        title: String,
        text: String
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
            manager.notify(DOWNLOAD_NOTIFICATION_ID, builder.build())
        }
    }

    private fun guessFileExtension(url: String, contentType: String): String {
        val path = url.substringBefore('?').lowercase()
        return when {
            contentType.contains("webm") || path.endsWith(".webm") -> "webm"
            contentType.contains("quicktime") || path.endsWith(".mov") -> "mov"
            contentType.contains("matroska") || path.endsWith(".mkv") -> "mkv"
            else -> "mp4"
        }
    }

    private fun mimeForExtension(ext: String): String = when (ext) {
        "webm" -> "video/webm"
        "mov" -> "video/quicktime"
        "mkv" -> "video/x-matroska"
        else -> "video/mp4"
    }
}
