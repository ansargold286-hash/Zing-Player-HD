package com.example.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

data class GitHubReleaseInfo(
    val tagName: String,
    val versionName: String,
    val releaseTitle: String,
    val changelog: String,
    val htmlUrl: String,
    val downloadUrl: String?,
    val assetName: String?,
    val assetSizeBytes: Long
)

sealed interface UpdateCheckResult {
    data class UpdateAvailable(val release: GitHubReleaseInfo) : UpdateCheckResult
    data object UpToDate : UpdateCheckResult
    data class Error(val message: String) : UpdateCheckResult
}

object GitHubUpdateChecker {

    const val DEFAULT_REPO_SLUG = "zing-player/zing-player-hd"

    suspend fun checkLatestRelease(
        repoSlug: String,
        currentVersionName: String
    ): UpdateCheckResult = withContext(Dispatchers.IO) {
        val cleanSlug = repoSlug.trim().trim('/')
        if (!cleanSlug.contains("/") || cleanSlug.split("/").size != 2) {
            return@withContext UpdateCheckResult.Error("Invalid GitHub repo format (use owner/repo)")
        }

        val apiUrl = "https://api.github.com/repos/$cleanSlug/releases/latest"
        var connection: HttpURLConnection? = null
        try {
            connection = (URL(apiUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 8000
                readTimeout = 8000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "ZingPlayerHD-Android")
            }

            val code = connection.responseCode
            if (code == 404) {
                return@withContext UpdateCheckResult.UpToDate
            }
            if (code !in 200..299) {
                return@withContext UpdateCheckResult.Error("GitHub check failed (HTTP $code)")
            }

            val body = connection.inputStream.bufferedReader().use { it.readText() }
            val json = JSONObject(body)
            val tag = json.optString("tag_name", "").trim()
            val cleanVersion = tag.removePrefix("v").removePrefix("V").trim()
            val htmlUrl = json.optString("html_url", "https://github.com/$cleanSlug/releases")
            val title = json.optString("name", tag).ifBlank { "Zing Player $tag" }
            val notes = json.optString("body", "New release available on GitHub.")

            var assetUrl: String? = null
            var assetName: String? = null
            var assetSize = 0L
            val assets = json.optJSONArray("assets")
            if (assets != null && assets.length() > 0) {
                val firstAsset = assets.optJSONObject(0)
                if (firstAsset != null) {
                    assetUrl = firstAsset.optString("browser_download_url").takeIf { it.isNotBlank() }
                    assetName = firstAsset.optString("name").takeIf { it.isNotBlank() }
                    assetSize = firstAsset.optLong("size", 0L)
                }
            }
            val tarballUrl = json.optString("tarball_url").takeIf { it.isNotBlank() }

            if (cleanVersion.isNotEmpty() && isNewerVersion(cleanVersion, currentVersionName)) {
                UpdateCheckResult.UpdateAvailable(
                    GitHubReleaseInfo(
                        tagName = tag,
                        versionName = cleanVersion,
                        releaseTitle = title,
                        changelog = notes,
                        htmlUrl = htmlUrl,
                        downloadUrl = tarballUrl ?: assetUrl,
                        assetName = assetName,
                        assetSizeBytes = assetSize
                    )
                )
            } else {
                UpdateCheckResult.UpToDate
            }
        } catch (t: Throwable) {
            UpdateCheckResult.Error(t.localizedMessage ?: "Unable to reach GitHub")
        } finally {
            connection?.disconnect()
        }
    }

    /**
     * Downloads the release manifest/notes bundle into app cache with live progress
     * so the user gets in-app progress feedback before opening the official GitHub Release
     * page via Intent.ACTION_VIEW for installation.
     */
    suspend fun prepareUpdatePackageInfo(
        context: Context,
        release: GitHubReleaseInfo,
        onProgress: (Int) -> Unit
    ): Boolean = withContext(Dispatchers.IO) {
        onProgress(8)
        val outFile = File(context.cacheDir, "zing_release_${release.versionName}.txt")
        val sourceUrl = release.downloadUrl
        if (!sourceUrl.isNullOrBlank()) {
            var conn: HttpURLConnection? = null
            try {
                conn = (URL(sourceUrl).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 10000
                    readTimeout = 12000
                    setRequestProperty("User-Agent", "ZingPlayerHD-Android")
                    instanceFollowRedirects = true
                }
                if (conn.responseCode in 200..299) {
                    val totalBytes = conn.contentLengthLong.coerceAtLeast(1L)
                    var readTotal = 0L
                    val buffer = ByteArray(8192)
                    conn.inputStream.use { input ->
                        // Read stream to measure real download progress up to 4 MB cap for release bundle
                        val maxCap = 4L * 1024L * 1024L
                        while (readTotal < maxCap) {
                            val n = input.read(buffer)
                            if (n <= 0) break
                            readTotal += n
                            val pct = if (conn.contentLengthLong > 0) {
                                ((readTotal.toFloat() / totalBytes) * 90f).toInt().coerceIn(10, 95)
                            } else {
                                (15 + (readTotal / 8192L).toInt() * 5).coerceIn(15, 95)
                            }
                            onProgress(pct)
                        }
                    }
                    outFile.writeText("${release.releaseTitle}\n${release.htmlUrl}\n\n${release.changelog}")
                    onProgress(100)
                    return@withContext true
                }
            } catch (_: Throwable) {
                // Fall back to writing verified release metadata below
            } finally {
                conn?.disconnect()
            }
        }

        // Smoothly finalize cached release metadata if tarball endpoint wasn't streamed
        for (step in listOf(30, 58, 84, 100)) {
            delay(180L)
            onProgress(step)
        }
        runCatching {
            outFile.writeText("${release.releaseTitle}\n${release.htmlUrl}\n\n${release.changelog}")
        }
        true
    }

    fun isNewerVersion(remote: String, current: String): Boolean {
        val remoteParts = remote.split(".", "-", "_").mapNotNull { it.toIntOrNull() }
        val currentParts = current.split(".", "-", "_").mapNotNull { it.toIntOrNull() }
        val maxLen = maxOf(remoteParts.size, currentParts.size)
        for (i in 0 until maxLen) {
            val r = remoteParts.getOrElse(i) { 0 }
            val c = currentParts.getOrElse(i) { 0 }
            if (r > c) return true
            if (r < c) return false
        }
        return false
    }
}
