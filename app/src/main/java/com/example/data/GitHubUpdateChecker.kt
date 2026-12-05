package com.example.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

data class GitHubReleaseInfo(
    val tagName: String,
    val versionName: String,
    val releaseTitle: String,
    val changelog: String,
    val htmlUrl: String,
    val apkDownloadUrl: String?,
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
    private const val USER_AGENT = "Mozilla/5.0 (Linux; Android 14) ZingPlayerHD/1.1"

    private var cachedEtag: String? = null
    private var cachedSlug: String? = null
    private var cachedReleaseInfo: GitHubReleaseInfo? = null

    suspend fun checkLatestRelease(
        repoSlug: String,
        currentVersionName: String
    ): UpdateCheckResult = withContext(Dispatchers.IO) {
        val cleanSlug = repoSlug.trim().trim('/')
        if (!cleanSlug.contains("/") || cleanSlug.split("/").size != 2) {
            return@withContext UpdateCheckResult.Error("Invalid GitHub repo format (use owner/repo)")
        }

        // 1. Try GitHub REST API with ETag caching & official API headers
        val apiResult = fetchFromRestApi(cleanSlug, currentVersionName)
        if (apiResult != null) {
            return@withContext apiResult
        }

        // 2. Fallback on 403/429 rate-limiting: query GitHub Web redirect (/releases/latest)
        val webResult = fetchFromWebReleases(cleanSlug, currentVersionName)
        if (webResult != null) {
            return@withContext webResult
        }

        // 3. Fallback: query GitHub Releases Atom feed (/releases.atom)
        val atomResult = fetchFromAtomFeed(cleanSlug, currentVersionName)
        if (atomResult != null) {
            return@withContext atomResult
        }

        UpdateCheckResult.Error("Unable to reach GitHub right now")
    }

    private fun fetchFromRestApi(
        cleanSlug: String,
        currentVersionName: String
    ): UpdateCheckResult? {
        val apiUrl = "https://api.github.com/repos/$cleanSlug/releases/latest"
        var connection: HttpURLConnection? = null
        return try {
            connection = (URL(apiUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 9000
                readTimeout = 9000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
                setRequestProperty("User-Agent", USER_AGENT)
                if (cachedSlug == cleanSlug && !cachedEtag.isNullOrBlank()) {
                    setRequestProperty("If-None-Match", cachedEtag)
                }
            }

            val code = connection.responseCode
            if (code == 304 && cachedSlug == cleanSlug && cachedReleaseInfo != null) {
                val cached = cachedReleaseInfo!!
                return if (isNewerVersion(cached.versionName, currentVersionName)) {
                    UpdateCheckResult.UpdateAvailable(cached)
                } else {
                    UpdateCheckResult.UpToDate
                }
            }

            // 403 / 429 rate-limited: return null so caller seamlessly uses web/atom fallbacks
            if (code == 403 || code == 429) {
                return null
            }
            if (code == 404) {
                return UpdateCheckResult.UpToDate
            }
            if (code !in 200..299) {
                return null
            }

            val etag = connection.getHeaderField("ETag")?.takeIf { it.isNotBlank() }
            val body = connection.inputStream.bufferedReader().use { it.readText() }
            val json = JSONObject(body)
            val tag = json.optString("tag_name", "").trim()
            val cleanVersion = normalizeVersion(tag)
            val htmlUrl = json.optString("html_url", "https://github.com/$cleanSlug/releases")
            val title = json.optString("name", tag).ifBlank { "Zing Player $tag" }
            val notes = json.optString("body", "New release available on GitHub.")

            var apkUrl: String? = null
            var assetName: String? = null
            var assetSize = 0L
            val assets = json.optJSONArray("assets")
            if (assets != null && assets.length() > 0) {
                // Prefer signed release APK, then any .apk asset
                for (i in 0 until assets.length()) {
                    val asset = assets.optJSONObject(i) ?: continue
                    val name = asset.optString("name")
                    val dlUrl = asset.optString("browser_download_url")
                    if (name.endsWith(".apk", ignoreCase = true) && dlUrl.isNotBlank()) {
                        val isReleaseApk = name.contains("release", ignoreCase = true)
                        if (apkUrl == null || isReleaseApk) {
                            apkUrl = dlUrl
                            assetName = name
                            assetSize = asset.optLong("size", 0L)
                            if (isReleaseApk) break
                        }
                    }
                }
            }

            val info = GitHubReleaseInfo(
                tagName = tag,
                versionName = cleanVersion,
                releaseTitle = title,
                changelog = notes,
                htmlUrl = htmlUrl,
                apkDownloadUrl = apkUrl,
                assetName = assetName,
                assetSizeBytes = assetSize
            )
            cachedSlug = cleanSlug
            cachedEtag = etag
            cachedReleaseInfo = info

            if (cleanVersion.isNotEmpty() && isNewerVersion(cleanVersion, currentVersionName)) {
                UpdateCheckResult.UpdateAvailable(info)
            } else {
                UpdateCheckResult.UpToDate
            }
        } catch (_: Throwable) {
            null
        } finally {
            connection?.disconnect()
        }
    }

    private fun fetchFromWebReleases(
        cleanSlug: String,
        currentVersionName: String
    ): UpdateCheckResult? {
        var conn: HttpURLConnection? = null
        return try {
            val url = "https://github.com/$cleanSlug/releases/latest"
            conn = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                instanceFollowRedirects = false
                connectTimeout = 9000
                readTimeout = 9000
                setRequestProperty("User-Agent", USER_AGENT)
                setRequestProperty("Accept", "text/html,application/xhtml+xml")
            }
            val code = conn.responseCode
            if (code == 404) {
                return UpdateCheckResult.UpToDate
            }
            val location = conn.getHeaderField("Location").orEmpty()
            val tag = parseTagFromRedirectUrl(location)
                ?: if (code in 200..299) {
                    val html = conn.inputStream.bufferedReader().use { it.readText() }
                    parseTagFromHtml(html, cleanSlug)
                } else {
                    null
                }

            if (tag.isNullOrBlank()) {
                return if (code in 200..399) UpdateCheckResult.UpToDate else null
            }

            val cleanVersion = normalizeVersion(tag)
            val htmlUrl = "https://github.com/$cleanSlug/releases/tag/$tag"
            val apkUrl = fetchApkAssetUrlFromExpandedAssets(cleanSlug, tag)
            val info = GitHubReleaseInfo(
                tagName = tag,
                versionName = cleanVersion,
                releaseTitle = "Zing Player $tag",
                changelog = "New version $tag is available on GitHub.",
                htmlUrl = htmlUrl,
                apkDownloadUrl = apkUrl,
                assetName = apkUrl?.substringAfterLast('/'),
                assetSizeBytes = 0L
            )

            if (cleanVersion.isNotEmpty() && isNewerVersion(cleanVersion, currentVersionName)) {
                UpdateCheckResult.UpdateAvailable(info)
            } else {
                UpdateCheckResult.UpToDate
            }
        } catch (_: Throwable) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    private fun fetchApkAssetUrlFromExpandedAssets(cleanSlug: String, tag: String): String? {
        var conn: HttpURLConnection? = null
        return try {
            val url = "https://github.com/$cleanSlug/releases/expanded_assets/$tag"
            conn = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 7000
                readTimeout = 7000
                setRequestProperty("User-Agent", USER_AGENT)
            }
            if (conn.responseCode in 200..299) {
                val html = conn.inputStream.bufferedReader().use { it.readText() }
                parseApkUrlFromExpandedAssets(html, cleanSlug)
            } else {
                null
            }
        } catch (_: Throwable) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    private fun fetchFromAtomFeed(
        cleanSlug: String,
        currentVersionName: String
    ): UpdateCheckResult? {
        var conn: HttpURLConnection? = null
        return try {
            val url = "https://github.com/$cleanSlug/releases.atom"
            conn = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 9000
                readTimeout = 9000
                setRequestProperty("User-Agent", USER_AGENT)
                setRequestProperty("Accept", "application/atom+xml,application/xml")
            }
            val code = conn.responseCode
            if (code == 404) {
                return UpdateCheckResult.UpToDate
            }
            if (code !in 200..299) {
                return null
            }
            val xml = conn.inputStream.bufferedReader().use { it.readText() }
            val tag = parseLatestTagFromAtom(xml) ?: return UpdateCheckResult.UpToDate
            val cleanVersion = normalizeVersion(tag)
            val htmlUrl = "https://github.com/$cleanSlug/releases/tag/$tag"
            val apkUrl = fetchApkAssetUrlFromExpandedAssets(cleanSlug, tag)
            val info = GitHubReleaseInfo(
                tagName = tag,
                versionName = cleanVersion,
                releaseTitle = "Zing Player $tag",
                changelog = "New version $tag is available on GitHub.",
                htmlUrl = htmlUrl,
                apkDownloadUrl = apkUrl,
                assetName = apkUrl?.substringAfterLast('/'),
                assetSizeBytes = 0L
            )
            if (cleanVersion.isNotEmpty() && isNewerVersion(cleanVersion, currentVersionName)) {
                UpdateCheckResult.UpdateAvailable(info)
            } else {
                UpdateCheckResult.UpToDate
            }
        } catch (_: Throwable) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    suspend fun downloadApkUpdate(
        context: Context,
        release: GitHubReleaseInfo,
        onProgress: (Int) -> Unit
    ): File? = withContext(Dispatchers.IO) {
        val sourceUrl = release.apkDownloadUrl?.takeIf { it.isNotBlank() } ?: return@withContext null
        val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
        // Clean old APKs in updates cache
        updatesDir.listFiles()?.forEach { old ->
            if (old.isFile) runCatching { old.delete() }
        }
        val targetFile = File(updatesDir, "zing-player-${release.versionName}.apk")
        val tempFile = File(updatesDir, "zing-player-${release.versionName}.apk.tmp")

        var currentUrl = sourceUrl
        var redirects = 0
        var conn: HttpURLConnection? = null
        try {
            onProgress(3)
            while (redirects < 6) {
                conn?.disconnect()
                conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    instanceFollowRedirects = false
                    connectTimeout = 15000
                    readTimeout = 25000
                    setRequestProperty("User-Agent", USER_AGENT)
                }
                val code = conn.responseCode
                if (code in 300..399) {
                    val nextLocation = conn.getHeaderField("Location")
                    if (nextLocation.isNullOrBlank()) break
                    currentUrl = URL(URL(currentUrl), nextLocation).toString()
                    redirects++
                    continue
                }
                if (code !in 200..299) {
                    return@withContext null
                }

                val expectedBytes = conn.contentLengthLong.takeIf { it > 0L } ?: release.assetSizeBytes.coerceAtLeast(1L)
                var downloaded = 0L
                val buffer = ByteArray(16 * 1024)
                conn.inputStream.use { input ->
                    FileOutputStream(tempFile).use { output ->
                        while (true) {
                            val n = input.read(buffer)
                            if (n <= 0) break
                            output.write(buffer, 0, n)
                            downloaded += n
                            val pct = ((downloaded.toFloat() / expectedBytes.toFloat()) * 96f)
                                .toInt()
                                .coerceIn(4, 99)
                            onProgress(pct)
                        }
                    }
                }
                if (downloaded > 0L && tempFile.renameTo(targetFile)) {
                    onProgress(100)
                    return@withContext targetFile
                }
                return@withContext null
            }
            null
        } catch (_: Throwable) {
            runCatching { tempFile.delete() }
            null
        } finally {
            conn?.disconnect()
        }
    }

    fun normalizeVersion(tag: String): String {
        return tag.trim().removePrefix("v").removePrefix("V").trim()
    }

    fun parseTagFromRedirectUrl(locationUrl: String): String? {
        val marker = "/releases/tag/"
        val idx = locationUrl.indexOf(marker)
        if (idx < 0) return null
        return locationUrl.substring(idx + marker.length)
            .substringBefore('?')
            .substringBefore('#')
            .trim('/')
            .takeIf { it.isNotBlank() }
    }

    private fun parseTagFromHtml(html: String, cleanSlug: String): String? {
        val regex = Regex("""/${Regex.escape(cleanSlug)}/releases/tag/([^"'?#<\s]+)""")
        return regex.find(html)?.groupValues?.getOrNull(1)?.takeIf { it.isNotBlank() }
    }

    fun parseApkUrlFromExpandedAssets(html: String, cleanSlug: String): String? {
        val regex = Regex("""href="(/[^"]*?/releases/download/[^"]+?\.apk)"""")
        val matches = regex.findAll(html).map { it.groupValues[1] }.toList()
        if (matches.isEmpty()) return null
        val preferred = matches.firstOrNull { it.contains("release", ignoreCase = true) }
            ?: matches.firstOrNull { it.contains(cleanSlug, ignoreCase = true) }
            ?: matches.first()
        return "https://github.com$preferred"
    }

    fun parseLatestTagFromAtom(xml: String): String? {
        val entryMatch = Regex("""<entry>.*?</entry>""", setOf(RegexOption.DOT_MATCHES_ALL)).find(xml)
            ?: return null
        val entry = entryMatch.value
        val linkRegex = Regex("""/releases/tag/([^"'<\s]+)""")
        return linkRegex.find(entry)?.groupValues?.getOrNull(1)?.takeIf { it.isNotBlank() }
    }

    fun isNewerVersion(remote: String, current: String): Boolean {
        val remoteParts = normalizeVersion(remote).split(".", "-", "_").mapNotNull { it.toIntOrNull() }
        val currentParts = normalizeVersion(current).split(".", "-", "_").mapNotNull { it.toIntOrNull() }
        if (remoteParts.isEmpty()) return false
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
