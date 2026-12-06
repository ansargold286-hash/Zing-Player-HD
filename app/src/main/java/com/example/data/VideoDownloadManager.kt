package com.example.data

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.media.MediaScannerConnection
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

sealed interface VideoDownloadOutcome {
    data class Success(
        val savedDisplayName: String,
        val folderName: String = VideoDownloadManager.PUBLIC_FOLDER_NAME
    ) : VideoDownloadOutcome

    data class Error(val message: String) : VideoDownloadOutcome
}

object VideoDownloadManager {

    const val PUBLIC_FOLDER_NAME = "Zing Player HD"
    private const val DOWNLOAD_CHANNEL_ID = "zing_video_downloads"
    private const val DOWNLOAD_NOTIFICATION_ID = 4207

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
     * Downloads a video directly inside the app dialog & system notification bar (without external
     * redirects) into the public "Zing Player HD" storage folder. Never fabricates fake files.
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
        postProgressNotification(context, title = "Zing Player HD Download", text = "Connecting ($qualityLabel)...", progress = 0, ongoing = true)

        try {
            val resolvedStreamUrl = resolveDirectVideoStreamUrl(cleanUrl, qualityLabel)
                ?: run {
                    val msg = "Unable to extract a direct downloadable video stream from this page. Try a direct MP4 link or another public video URL."
                    postCompletionNotification(context, "Download Failed", msg)
                    return@withContext VideoDownloadOutcome.Error(msg)
                }

            val connection = openConnection(resolvedStreamUrl)
            val status = connection.responseCode
            if (status !in 200..299) {
                connection.disconnect()
                val msg = "Server returned HTTP $status while downloading video."
                postCompletionNotification(context, "Download Failed", msg)
                return@withContext VideoDownloadOutcome.Error(msg)
            }

            val contentType = (connection.contentType ?: "").lowercase()
            if (contentType.contains("text/html") || contentType.contains("application/json")) {
                connection.disconnect()
                val msg = "Protected or adaptive stream detected — please paste a direct downloadable video URL."
                postCompletionNotification(context, "Download Failed", msg)
                return@withContext VideoDownloadOutcome.Error(msg)
            }

            val totalBytes = connection.contentLengthLong
            val ext = guessFileExtension(resolvedStreamUrl, contentType)
            val safeName = "Zing_${qualityLabel}_${System.currentTimeMillis()}.$ext"
            ensurePublicDownloadFolder(context)

            var lastNotifiedPct = -1
            val reportProgress: (Int) -> Unit = { pct ->
                onProgress(pct)
                if (pct == 100 || pct - lastNotifiedPct >= 5) {
                    lastNotifiedPct = pct
                    postProgressNotification(
                        context = context,
                        title = "Downloading ($qualityLabel)",
                        text = "$safeName • $pct%",
                        progress = pct,
                        ongoing = pct < 100
                    )
                }
            }

            val savedOk = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Video.Media.DISPLAY_NAME, safeName)
                    put(MediaStore.Video.Media.MIME_TYPE, mimeForExtension(ext))
                    put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/$PUBLIC_FOLDER_NAME")
                    put(MediaStore.Video.Media.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val itemUri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                    ?: run {
                        val msg = "Storage unavailable to save video."
                        postCompletionNotification(context, "Download Failed", msg)
                        return@withContext VideoDownloadOutcome.Error(msg)
                    }

                try {
                    resolver.openOutputStream(itemUri)?.use { out ->
                        copyStreamWithProgress(connection, totalBytes, out, reportProgress)
                    } ?: run {
                        val msg = "Unable to open output file."
                        postCompletionNotification(context, "Download Failed", msg)
                        return@withContext VideoDownloadOutcome.Error(msg)
                    }
                    values.clear()
                    values.put(MediaStore.Video.Media.IS_PENDING, 0)
                    resolver.update(itemUri, values, null, null)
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
                val outFile = File(targetDir, safeName)
                FileOutputStream(outFile).use { out ->
                    copyStreamWithProgress(connection, totalBytes, out, reportProgress)
                }
                MediaScannerConnection.scanFile(context, arrayOf(outFile.absolutePath), null, null)
                true
            }

            connection.disconnect()
            if (savedOk) {
                postCompletionNotification(
                    context,
                    "Download Complete ($qualityLabel)",
                    "Saved to $PUBLIC_FOLDER_NAME: $safeName"
                )
                VideoDownloadOutcome.Success(safeName, PUBLIC_FOLDER_NAME)
            } else {
                val msg = "Could not save downloaded video."
                postCompletionNotification(context, "Download Failed", msg)
                VideoDownloadOutcome.Error(msg)
            }
        } catch (t: Throwable) {
            val msg = t.localizedMessage?.takeIf { it.isNotBlank() }
                ?: "Network error while downloading video. Please check your connection."
            postCompletionNotification(context, "Download Failed", msg)
            VideoDownloadOutcome.Error(msg)
        }
    }

    private fun resolveDirectVideoStreamUrl(inputUrl: String, qualityLabel: String): String? {
        val lower = inputUrl.lowercase()
        if (lower.contains(".mp4") || lower.contains(".mov") || lower.contains(".mkv") || lower.contains(".webm")) {
            return inputUrl
        }
        val conn = openConnection(inputUrl)
        return try {
            val code = conn.responseCode
            if (code !in 200..299) return null
            val contentType = (conn.contentType ?: "").lowercase()
            if (contentType.startsWith("video/") || contentType.contains("application/octet-stream")) {
                conn.url.toString()
            } else if (contentType.contains("text/html")) {
                val html = conn.inputStream.bufferedReader().use { reader ->
                    val buf = CharArray(196_608)
                    val read = reader.read(buf)
                    if (read > 0) String(buf, 0, read) else ""
                }
                extractVideoUrlFromHtml(html, qualityLabel)
            } else {
                null
            }
        } finally {
            conn.disconnect()
        }
    }

    internal fun extractVideoUrlFromHtml(html: String, qualityLabel: String = "720p"): String? {
        if (html.isBlank()) return null
        val preferHd = qualityLabel == "720p" || qualityLabel == "1080p" || qualityLabel == "480p"
        val socialOrdered = if (preferHd) {
            listOf(
                """"browser_native_hd_url"\s*:\s*"(https?:\\?/\\?/[^"]+)"""",
                """"hd_src"\s*:\s*"(https?:\\?/\\?/[^"]+)"""",
                """"browser_native_sd_url"\s*:\s*"(https?:\\?/\\?/[^"]+)"""",
                """"sd_src"\s*:\s*"(https?:\\?/\\?/[^"]+)""""
            )
        } else {
            listOf(
                """"browser_native_sd_url"\s*:\s*"(https?:\\?/\\?/[^"]+)"""",
                """"sd_src"\s*:\s*"(https?:\\?/\\?/[^"]+)"""",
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
                val unescaped = raw
                    .replace("\\u002F", "/")
                    .replace("\\u0026", "&")
                    .replace("\\/", "/")
                    .replace("&amp;", "&")
                if (isValidHttpUrl(unescaped)) {
                    return unescaped
                }
            }
        }
        return null
    }

    private fun openConnection(urlString: String): HttpURLConnection {
        return (URL(urlString).openConnection() as HttpURLConnection).apply {
            instanceFollowRedirects = true
            connectTimeout = 15_000
            readTimeout = 25_000
            setRequestProperty("User-Agent", "Mozilla/5.0 (Android) ZingPlayerHD/1.2")
        }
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
        return when {
            contentType.contains("webm") || url.contains(".webm", ignoreCase = true) -> "webm"
            contentType.contains("quicktime") || url.contains(".mov", ignoreCase = true) -> "mov"
            contentType.contains("matroska") || url.contains(".mkv", ignoreCase = true) -> "mkv"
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
