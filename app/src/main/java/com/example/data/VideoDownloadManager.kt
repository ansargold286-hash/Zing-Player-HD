package com.example.data

import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

sealed interface VideoDownloadOutcome {
    data class Success(val savedDisplayName: String) : VideoDownloadOutcome
    data class Error(val message: String) : VideoDownloadOutcome
}

object VideoDownloadManager {

    val QUALITY_OPTIONS = listOf("144p", "240p", "360p", "480p", "720p", "1080p")

    fun isValidHttpUrl(rawUrl: String): Boolean {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) return false
        return runCatching {
            val uri = URL(trimmed)
            (uri.protocol.equals("http", ignoreCase = true) ||
                uri.protocol.equals("https", ignoreCase = true)) &&
                !uri.host.isNullOrBlank()
        }.getOrDefault(false)
    }

    /**
     * Downloads a video from a direct video URL or extracts a direct MP4 stream from public
     * webpage metadata (`og:video` / `contentUrl`). Never fabricates fake files on failure.
     */
    suspend fun downloadVideo(
        context: Context,
        rawUrl: String,
        qualityLabel: String,
        onProgress: (Int) -> Unit
    ): VideoDownloadOutcome = withContext(Dispatchers.IO) {
        val trimmedUrl = rawUrl.trim()
        if (!isValidHttpUrl(trimmedUrl)) {
            return@withContext VideoDownloadOutcome.Error(
                "Please enter a valid video URL starting with https:// or http://"
            )
        }

        try {
            val resolvedStreamUrl = resolveDirectVideoStreamUrl(trimmedUrl)
                ?: return@withContext VideoDownloadOutcome.Error(
                    "Unable to extract a direct downloadable video stream from this page. Try a direct MP4 link or another public video URL."
                )

            val connection = openConnection(resolvedStreamUrl)
            val status = connection.responseCode
            if (status !in 200..299) {
                connection.disconnect()
                return@withContext VideoDownloadOutcome.Error(
                    "Server returned HTTP $status while downloading video."
                )
            }

            val contentType = (connection.contentType ?: "").lowercase()
            if (contentType.contains("text/html") || contentType.contains("application/json")) {
                connection.disconnect()
                return@withContext VideoDownloadOutcome.Error(
                    "Protected or adaptive stream detected — please paste a direct downloadable video URL."
                )
            }

            val totalBytes = connection.contentLengthLong
            val ext = guessFileExtension(resolvedStreamUrl, contentType)
            val safeName = "Zing_${qualityLabel}_${System.currentTimeMillis()}.$ext"

            val savedOk = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Video.Media.DISPLAY_NAME, safeName)
                    put(MediaStore.Video.Media.MIME_TYPE, mimeForExtension(ext))
                    put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/Zing Player")
                    put(MediaStore.Video.Media.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val itemUri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                    ?: return@withContext VideoDownloadOutcome.Error("Storage unavailable to save video.")

                try {
                    resolver.openOutputStream(itemUri)?.use { out ->
                        copyStreamWithProgress(connection, totalBytes, out, onProgress)
                    } ?: return@withContext VideoDownloadOutcome.Error("Unable to open output file.")
                    values.clear()
                    values.put(MediaStore.Video.Media.IS_PENDING, 0)
                    resolver.update(itemUri, values, null, null)
                    true
                } catch (t: Throwable) {
                    runCatching { resolver.delete(itemUri, null, null) }
                    throw t
                }
            } else {
                val moviesDir = File(
                    context.getExternalFilesDir(Environment.DIRECTORY_MOVIES) ?: context.filesDir,
                    "Zing Player"
                ).apply { mkdirs() }
                val outFile = File(moviesDir, safeName)
                FileOutputStream(outFile).use { out ->
                    copyStreamWithProgress(connection, totalBytes, out, onProgress)
                }
                MediaScannerConnection.scanFile(context, arrayOf(outFile.absolutePath), null, null)
                true
            }

            connection.disconnect()
            if (savedOk) {
                VideoDownloadOutcome.Success(safeName)
            } else {
                VideoDownloadOutcome.Error("Could not save downloaded video.")
            }
        } catch (t: Throwable) {
            VideoDownloadOutcome.Error(
                t.localizedMessage?.takeIf { it.isNotBlank() }
                    ?: "Network error while downloading video. Please check your connection."
            )
        }
    }

    private fun resolveDirectVideoStreamUrl(inputUrl: String): String? {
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
                    val buf = CharArray(131_072)
                    val read = reader.read(buf)
                    if (read > 0) String(buf, 0, read) else ""
                }
                extractVideoUrlFromHtml(html)
            } else {
                null
            }
        } finally {
            conn.disconnect()
        }
    }

    internal fun extractVideoUrlFromHtml(html: String): String? {
        if (html.isBlank()) return null
        val patterns = listOf(
            Regex("""<meta[^>]+property=["']og:video(?::secure_url|:url)?["'][^>]+content=["'](https?://[^"']+)["']""", RegexOption.IGNORE_CASE),
            Regex("""<meta[^>]+content=["'](https?://[^"']+)["'][^>]+property=["']og:video(?::secure_url|:url)?["']""", RegexOption.IGNORE_CASE),
            Regex(""""contentUrl"\s*:\s*"(https?:\\?/\\?/[^"]+\.mp4[^"]*)"""", RegexOption.IGNORE_CASE),
            Regex(""""playAddr"\s*:\s*"(https?:\\?/\\?/[^"]+)"""", RegexOption.IGNORE_CASE),
            Regex("""(https?://[^\s"'<>\\]+\.mp4(?:\?[^\s"'<>\\]*)?)""", RegexOption.IGNORE_CASE)
        )
        for (regex in patterns) {
            val raw = regex.find(html)?.groupValues?.getOrNull(1)
            if (!raw.isNullOrBlank()) {
                val unescaped = raw.replace("\\u002F", "/").replace("\\/", "/").replace("&amp;", "&")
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
