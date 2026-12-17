package com.example.ott

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.annotation.DrawableRes
import com.example.R
import com.example.data.M3u8ResolvedStream
import com.example.model.ProceduralScene
import com.example.model.ThumbnailSource
import com.example.model.VideoItem
import com.example.model.formatDurationClock
import org.json.JSONArray
import org.json.JSONObject

enum class OttAppId(val routeKey: String) {
    ARY_PLUS("ary_plus"),
    TAMASHA("tamasha");

    companion object {
        fun fromRouteKey(raw: String?): OttAppId {
            val clean = raw?.trim()?.lowercase()
            return entries.firstOrNull { it.routeKey == clean } ?: ARY_PLUS
        }
    }
}

data class OttAppSpec(
    val id: OttAppId,
    val title: String,
    val subtitle: String,
    val categoryTag: String,
    @DrawableRes val iconResId: Int,
    val primaryPackageName: String,
    val candidatePackageNames: List<String>,
    val directoryKeywords: List<String>,
    val accentStartArgb: Long,
    val accentEndArgb: Long,
    val badgeBgArgb: Long,
    val badgeTextArgb: Long
)

data class OttAppInstallState(
    val spec: OttAppSpec,
    val installedPackageName: String? = null,
    val versionName: String? = null,
    val canLaunchExternalApp: Boolean = false,
    val isPlayStoreInstalled: Boolean = false
) {
    val isInstalledOnDevice: Boolean
        get() = !installedPackageName.isNullOrBlank() && canLaunchExternalApp
}

object OttAppManager {

    const val PLAY_STORE_PACKAGE = "com.android.vending"
    const val PK_LIVE_DIRECTORY_M3U_URL = "https://iptv-org.github.io/iptv/countries/pk.m3u"

    val APPS: List<OttAppSpec> = listOf(
        OttAppSpec(
            id = OttAppId.ARY_PLUS,
            title = "ARY Plus",
            subtitle = "ARY Dramas, Live TV & Sports",
            categoryTag = "OTT APP",
            iconResId = R.drawable.img_ott_ary_plus_1797484390538,
            primaryPackageName = "com.release.arylive",
            candidatePackageNames = listOf(
                "com.release.arylive",
                "com.release.aryzaptv",
                "pk.ary.aryplus",
                "com.arydigital.aryplus"
            ),
            directoryKeywords = listOf("ary", "a-sports", "a sports", "qtv"),
            accentStartArgb = 0xFF3A0A14L,
            accentEndArgb = 0xFF7A1424L,
            badgeBgArgb = 0xFFDC2626L,
            badgeTextArgb = 0xFFFFFFFFL
        ),
        OttAppSpec(
            id = OttAppId.TAMASHA,
            title = "Tamasha",
            subtitle = "Live Pakistani TV, Cricket & Movies",
            categoryTag = "OTT APP",
            iconResId = R.drawable.img_ott_tamasha_1797484391442,
            primaryPackageName = "com.spbtv.mobilinktv",
            candidatePackageNames = listOf(
                "com.spbtv.mobilinktv",
                "com.jazz.tamasha",
                "com.tamasha.tv"
            ),
            directoryKeywords = emptyList(),
            accentStartArgb = 0xFF062B27L,
            accentEndArgb = 0xFF0E4D5EL,
            badgeBgArgb = 0xFF059669L,
            badgeTextArgb = 0xFFFFFFFFL
        )
    )

    fun specFor(appId: OttAppId): OttAppSpec =
        APPS.firstOrNull { it.id == appId } ?: APPS.first()

    fun isPlayStoreInstalled(context: Context): Boolean {
        val pm = context.packageManager
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(PLAY_STORE_PACKAGE, PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(PLAY_STORE_PACKAGE, 0)
            }
            true
        }.getOrDefault(false)
    }

    fun resolveInstallStates(context: Context): Map<OttAppId, OttAppInstallState> {
        val playStoreReady = isPlayStoreInstalled(context)
        return APPS.associate { spec ->
            spec.id to resolveInstallState(context, spec, playStoreReady)
        }
    }

    fun resolveInstallState(
        context: Context,
        spec: OttAppSpec,
        playStoreReady: Boolean = isPlayStoreInstalled(context)
    ): OttAppInstallState {
        val pm = context.packageManager
        for (pkg in spec.candidatePackageNames) {
            val launchIntent = findLaunchIntent(pm, pkg)
            val versionName = readInstalledVersionName(pm, pkg)
            if (launchIntent != null || versionName != null) {
                return OttAppInstallState(
                    spec = spec,
                    installedPackageName = pkg,
                    versionName = versionName,
                    canLaunchExternalApp = launchIntent != null,
                    isPlayStoreInstalled = playStoreReady
                )
            }
        }
        return OttAppInstallState(
            spec = spec,
            installedPackageName = null,
            versionName = null,
            canLaunchExternalApp = false,
            isPlayStoreInstalled = playStoreReady
        )
    }

    private fun findLaunchIntent(pm: PackageManager, packageName: String): Intent? {
        return runCatching {
            pm.getLaunchIntentForPackage(packageName)
                ?: pm.getLeanbackLaunchIntentForPackage(packageName)
        }.getOrNull()
    }

    private fun readInstalledVersionName(pm: PackageManager, packageName: String): String? {
        return runCatching {
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(packageName, 0)
            }
            info.versionName?.takeIf { it.isNotBlank() } ?: "Installed"
        }.getOrNull()
    }

    /**
     * Launches the installed native Android app for ARY Plus or Tamasha directly.
     * Never falls back to a website URL.
     */
    fun launchInstalledApp(context: Context, spec: OttAppSpec): Boolean {
        val pm = context.packageManager
        for (pkg in spec.candidatePackageNames) {
            val intent = findLaunchIntent(pm, pkg) ?: continue
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            val launched = runCatching {
                context.startActivity(intent)
                true
            }.getOrDefault(false)
            if (launched) return true
        }
        return false
    }

    /**
     * Opens the Google Play Store native app directly via `market://details?id=...` (strictly NO https website fallback).
     */
    fun openInPlayStoreApp(context: Context, spec: OttAppSpec): Boolean {
        if (!isPlayStoreInstalled(context)) return false
        val marketIntent = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("market://details?id=${spec.primaryPackageName}")
        ).apply {
            setPackage(PLAY_STORE_PACKAGE)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(marketIntent)
            true
        }.getOrDefault(false)
    }

    /**
     * Installs a user-chosen local `.apk` file via Android's native Package Installer (never downloads remote executables).
     */
    fun installApkFromContentUri(
        context: Context,
        apkUri: Uri,
        onRequireUnknownSourcePermission: () -> Unit
    ): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !context.packageManager.canRequestPackageInstalls()
        ) {
            onRequireUnknownSourcePermission()
            val settingsIntent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching { context.startActivity(settingsIntent) }
            return false
        }
        val installIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(apkUri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(installIntent)
            true
        }.getOrDefault(false)
    }

    fun filterStreamsForApp(
        appId: OttAppId,
        resolved: List<M3u8ResolvedStream>
    ): List<VideoItem> {
        val spec = specFor(appId)
        val keywords = spec.directoryKeywords
        val matching = if (keywords.isEmpty()) {
            resolved
        } else {
            resolved.filter { stream ->
                val lowerTitle = stream.title.lowercase()
                val lowerUrl = stream.streamUrl.lowercase()
                keywords.any { kw -> lowerTitle.contains(kw) || lowerUrl.contains(kw) }
            }
        }
        return matching.mapIndexed { idx, stream ->
            streamToVideoItem(appId = appId, stream = stream, isCustom = false, index = idx)
        }
    }

    fun streamToVideoItem(
        appId: OttAppId,
        stream: M3u8ResolvedStream,
        isCustom: Boolean,
        index: Int = 0
    ): VideoItem {
        val spec = specFor(appId)
        val stableHash = (stream.streamUrl.hashCode().toLong() and 0x7FFFFFFFL)
        val prefix = if (isCustom) "ott_custom" else "ott_live"
        return VideoItem(
            id = "${prefix}_${appId.routeKey}_${stableHash}_$index",
            title = stream.title.ifBlank { "${spec.title} Live" },
            folderName = spec.title,
            isRecent = true,
            durationSec = stream.durationSec.coerceAtLeast(60L),
            durationText = if (stream.isLive) "LIVE" else formatDurationClock(stream.durationSec),
            aspectHintPortrait = false,
            mediaUrl = stream.streamUrl,
            thumbnail = ThumbnailSource.CanvasArt(ProceduralScene.GENERIC_VIDEO),
            fallbackCaption = if (isCustom) "Saved Stream • ${spec.title}" else "${spec.title} Live Channel",
            isDeviceVideo = false,
            hasKnownDuration = stream.hasKnownDuration,
            relativePath = if (isCustom) "OTT/${spec.title}/Saved" else "OTT/${spec.title}/Live"
        )
    }

    fun serializeCustomStreamsMap(map: Map<OttAppId, List<VideoItem>>): String {
        val root = JSONObject()
        for ((appId, list) in map) {
            val arr = JSONArray()
            for (item in list) {
                arr.put(
                    JSONObject().apply {
                        put("id", item.id)
                        put("title", item.title)
                        put("mediaUrl", item.mediaUrl)
                        put("durationSec", item.durationSec)
                        put("hasKnownDuration", item.hasKnownDuration)
                    }
                )
            }
            root.put(appId.routeKey, arr)
        }
        return root.toString()
    }

    fun deserializeCustomStreamsMap(rawJson: String?): Map<OttAppId, List<VideoItem>> {
        if (rawJson.isNullOrBlank()) return emptyMap()
        return runCatching {
            val root = JSONObject(rawJson)
            val result = LinkedHashMap<OttAppId, List<VideoItem>>()
            for (appId in OttAppId.entries) {
                val arr = root.optJSONArray(appId.routeKey) ?: continue
                val items = ArrayList<VideoItem>(arr.length())
                val seenUrls = HashSet<String>()
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val mediaUrl = obj.optString("mediaUrl").trim()
                    if (mediaUrl.isBlank() || !seenUrls.add(mediaUrl)) continue
                    val title = obj.optString("title").trim().ifBlank { "${specFor(appId).title} Stream" }
                    val durSec = obj.optLong("durationSec", 3600L).coerceAtLeast(60L)
                    val hasKnown = obj.optBoolean("hasKnownDuration", false)
                    val id = obj.optString("id").trim().ifBlank {
                        "ott_custom_${appId.routeKey}_${(mediaUrl.hashCode().toLong() and 0x7FFFFFFFL)}_$i"
                    }
                    items.add(
                        VideoItem(
                            id = id,
                            title = title,
                            folderName = specFor(appId).title,
                            isRecent = true,
                            durationSec = durSec,
                            durationText = if (hasKnown) formatDurationClock(durSec) else "LIVE",
                            aspectHintPortrait = false,
                            mediaUrl = mediaUrl,
                            thumbnail = ThumbnailSource.CanvasArt(ProceduralScene.GENERIC_VIDEO),
                            fallbackCaption = "Saved Stream • ${specFor(appId).title}",
                            isDeviceVideo = false,
                            hasKnownDuration = hasKnown,
                            relativePath = "OTT/${specFor(appId).title}/Saved"
                        )
                    )
                }
                if (items.isNotEmpty()) {
                    result[appId] = items
                }
            }
            result
        }.getOrDefault(emptyMap())
    }
}
