package com.example.ui.screens

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.PlaylistPlay
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RestoreFromTrash
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.example.data.CapturedYouTubeStream
import com.example.data.VideoDownloadManager
import com.example.data.YouTubePlaylistEntry
import com.example.data.YouTubeQualityOption
import com.example.ui.ZingUiState
import com.example.ui.components.KeepScreenAwakeEffect
import com.example.ui.components.ToastPill
import com.example.ui.remote.RemoteControlUiState
import com.example.ui.theme.CardDark
import com.example.ui.theme.CardElevated
import com.example.ui.theme.CardSlate
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.IndigoCore
import com.example.ui.theme.IndigoDeep
import com.example.ui.theme.MidnightTop
import com.example.ui.theme.ObsidianBase
import com.example.ui.theme.SubtleStroke
import com.example.ui.theme.TextDim
import com.example.ui.theme.TextSlate
import com.example.ui.theme.TextWhite
import com.example.ui.theme.VioletBright
import java.net.URLEncoder

private const val YOUTUBE_MOBILE_URL = "https://m.youtube.com"

private const val YOUTUBE_VIDEO_STATE_OBSERVER_JS = """
    (function() {
        if (!window.__zingYtBridgeInstalled) {
            window.__zingYtBridgeInstalled = true;
            window.__zingLastPlayerKey = '';
            window.__zingReportPlayerObject = function(pr, forceReport) {
                try {
                    if (!pr || !pr.streamingData) return;
                    if (!window.ZingYouTubeBridge || !window.ZingYouTubeBridge.onPlayerResponseJson) return;
                    var href = window.location.href || '';
                    var vid = (pr.videoDetails && pr.videoDetails.videoId) ? pr.videoDetails.videoId : href;
                    if (forceReport || window.__zingLastPlayerKey !== vid) {
                        window.__zingLastPlayerKey = vid;
                        window.ZingYouTubeBridge.onPlayerResponseJson(href, JSON.stringify(pr));
                    }
                } catch (e) {}
            };
            window.__zingCapturePlayerJson = function(forceReport) {
                try {
                    var mp = document.getElementById('movie_player') || document.querySelector('.html5-video-player');
                    var pr = (mp && typeof mp.getPlayerResponse === 'function') ? mp.getPlayerResponse() : null;
                    if (!pr && window.ytInitialPlayerResponse) {
                        pr = window.ytInitialPlayerResponse;
                    }
                    if (!pr && window.ytplayer && window.ytplayer.config && window.ytplayer.config.args) {
                        var raw = window.ytplayer.config.args.raw_player_response || window.ytplayer.config.args.player_response;
                        pr = (typeof raw === 'string') ? JSON.parse(raw) : raw;
                    }
                    if (pr) {
                        window.__zingReportPlayerObject(pr, forceReport);
                    }
                } catch (e) {}
            };
            if (typeof window.fetch === 'function' && !window.__zingFetchWrapped) {
                window.__zingFetchWrapped = true;
                var origFetch = window.fetch;
                window.fetch = function() {
                    var reqUrl = '';
                    try {
                        reqUrl = (typeof arguments[0] === 'string') ? arguments[0] : (arguments[0] && arguments[0].url) || '';
                    } catch (e) {}
                    return origFetch.apply(this, arguments).then(function(resp) {
                        try {
                            if (reqUrl.indexOf('/youtubei/v1/player') !== -1) {
                                resp.clone().json().then(function(data) {
                                    window.__zingReportPlayerObject(data, true);
                                }).catch(function() {});
                            }
                        } catch (e) {}
                        return resp;
                    });
                };
            }
            window.__zingReportState = function() {
                try {
                    var href = window.location.href || '';
                    var title = document.title || 'YouTube';
                    var videos = document.querySelectorAll('video');
                    var playing = false;
                    for (var i = 0; i < videos.length; i++) {
                        var v = videos[i];
                        if (!v.paused && !v.ended && (v.readyState >= 1 || v.currentTime > 0)) {
                            playing = true;
                            break;
                        }
                    }
                    if (window.ZingYouTubeBridge) {
                        window.ZingYouTubeBridge.onPlayerStateChanged(href, title, playing);
                    }
                    window.__zingCapturePlayerJson(false);
                } catch (e) {}
            };
            window.__zingCollectPlaylistEntries = function() {
                try {
                    if (!window.ZingYouTubeBridge || !window.ZingYouTubeBridge.onPlaylistEntriesJson) return '[]';
                    var results = [];
                    var seen = {};
                    function addEntry(vid, title, dur) {
                        if (!vid || !/^[A-Za-z0-9_-]{11}$/.test(vid) || seen[vid]) return;
                        seen[vid] = true;
                        var cleanTitle = (title || '').replace(/\s+/g, ' ').trim();
                        if (!cleanTitle) cleanTitle = 'YouTube Video (' + vid + ')';
                        results.push({
                            videoId: vid,
                            title: cleanTitle,
                            watchUrl: 'https://www.youtube.com/watch?v=' + vid,
                            durationText: (dur || '').trim()
                        });
                    }
                    var links = document.querySelectorAll('a[href*="watch?v="]');
                    for (var k = 0; k < links.length; k++) {
                        var a = links[k];
                        var hrefAttr = a.getAttribute('href') || '';
                        var mVid = hrefAttr.match(/[?&]v=([A-Za-z0-9_-]{11})/);
                        if (!mVid) continue;
                        var hasList = hrefAttr.indexOf('list=') !== -1 || (window.location.href || '').indexOf('list=') !== -1;
                        if (!hasList) continue;
                        var container = a.closest('ytm-playlist-video-renderer, ytd-playlist-video-renderer, ytd-playlist-panel-video-renderer, ytm-playlist-panel-video-renderer, li, div');
                        var titleNode = container ? container.querySelector('#video-title, h3, h4, .media-item-headline, span[role="heading"]') : null;
                        var durNode = container ? container.querySelector('.badge-shape-wiz__text, ytd-thumbnail-overlay-time-status-renderer, .ytm-thumbnail-overlay-time-status-renderer') : null;
                        var t = (titleNode && titleNode.innerText) || a.getAttribute('title') || a.innerText || '';
                        var d = (durNode && durNode.innerText) || '';
                        addEntry(mVid[1], t, d);
                    }
                    var payload = JSON.stringify(results);
                    window.ZingYouTubeBridge.onPlaylistEntriesJson(window.location.href || '', payload);
                    return payload;
                } catch (e) {
                    return '[]';
                }
            };
            var events = ['play', 'playing', 'pause', 'ended', 'loadeddata', 'timeupdate', 'yt-navigate-finish', 'yt-page-data-updated'];
            for (var j = 0; j < events.length; j++) {
                document.addEventListener(events[j], window.__zingReportState, true);
            }
            window.addEventListener('yt-navigate-finish', function() {
                window.__zingLastPlayerKey = '';
                window.__zingCapturePlayerJson(true);
                window.__zingCollectPlaylistEntries();
                window.__zingReportState();
            }, true);
            setInterval(window.__zingReportState, 700);
        }
        if (window.__zingReportState) {
            window.__zingReportState();
        }
    })();
"""

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun YouTubeBrowserScreen(
    uiState: ZingUiState,
    onClose: () -> Unit,
    onInspectYouTubeQualities: (
        url: String,
        titleHint: String?,
        capturedPlayerJson: String?,
        capturedStreams: List<CapturedYouTubeStream>,
        forceRefresh: Boolean
    ) -> Unit = { _, _, _, _, _ -> },
    onStartYouTubeDownload: (
        url: String,
        quality: String,
        titleHint: String?,
        capturedPlayerJson: String?,
        capturedStreams: List<CapturedYouTubeStream>
    ) -> Unit = { _, _, _, _, _ -> },
    onStartVideoDownload: ((String, String) -> Unit)? = null,
    onPlayLastDownloaded: () -> Unit = {},
    onOpenLastDownloadedFolder: () -> Unit = {},
    onOpenDownloads: () -> Unit = {},
    onCloseDownloads: () -> Unit = {},
    onCancelDownload: (String) -> Unit = {},
    onPauseDownload: (String) -> Unit = {},
    onResumeDownload: (String) -> Unit = {},
    onRetryDownload: (String) -> Unit = {},
    onToggleDownloadSettings: () -> Unit = {},
    onSelectCustomDownloadFolder: (Uri?) -> Unit = {},
    onClearCustomDownloadFolder: () -> Unit = {},
    onSetAllowWifiDownload: (Boolean) -> Unit = {},
    onSetAllowMobileDataDownload: (Boolean) -> Unit = {},
    onSetMaxConcurrentDownloads: (Int) -> Unit = {},
    onPlayCompletedDownload: (com.example.ui.CompletedDownloadItem) -> Unit = {},
    onRemoveCompletedDownload: (String) -> Unit = {},
    onClearCompletedDownloads: () -> Unit = {},
    onOpenDownloader: () -> Unit = {},
    onOpenTikTok: () -> Unit = {},
    onOpenTrash: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    resolvedPlaylistEntries: List<YouTubePlaylistEntry> = emptyList(),
    isResolvingPlaylist: Boolean = false,
    playlistErrorMessage: String? = null,
    onInspectPlaylist: (String, List<YouTubePlaylistEntry>) -> Unit = { _, _ -> },
    onDownloadPlaylist: (List<YouTubePlaylistEntry>, String) -> Unit = { _, _ -> },
    onClearPlaylistState: () -> Unit = {},
    initialPageUrl: String = YOUTUBE_MOBILE_URL,
    initialVideoPlaying: Boolean = false,
    initialCapturedPlayerJson: String? = null,
    remoteUiState: RemoteControlUiState = RemoteControlUiState()
) {
    val keyboardController = LocalSoftwareKeyboardController.current
    var currentUrl by remember { mutableStateOf(initialPageUrl) }
    var currentTitle by remember { mutableStateOf("YouTube") }
    var isVideoPlaying by remember { mutableStateOf(initialVideoPlaying) }
    var pageLoadProgress by remember { mutableIntStateOf(0) }
    var showQualityDialog by remember { mutableStateOf(false) }
    var showPlaylistDialog by remember { mutableStateOf(false) }
    var isSearchActive by remember { mutableStateOf(false) }
    var searchQueryText by remember { mutableStateOf("") }
    var menuExpanded by remember { mutableStateOf(false) }
    var customFullscreenView by remember { mutableStateOf<View?>(null) }
    var customViewCallback by remember { mutableStateOf<WebChromeClient.CustomViewCallback?>(null) }
    var capturedPlaylistEntries by remember { mutableStateOf<List<YouTubePlaylistEntry>>(emptyList()) }

    var capturedJsonVersion by remember { mutableIntStateOf(0) }
    val capturedPlayerJsonByVideoId = remember {
        java.util.Collections.synchronizedMap(LinkedHashMap<String, String>()).apply {
            if (!initialCapturedPlayerJson.isNullOrBlank()) {
                val vid = VideoDownloadManager.extractYouTubeVideoId(initialPageUrl) ?: "active"
                put(vid, initialCapturedPlayerJson)
            }
        }
    }
    val capturedStreamsByVideoId = remember {
        java.util.Collections.synchronizedMap(LinkedHashMap<String, MutableList<CapturedYouTubeStream>>())
    }
    var latestCapturedJson by remember { mutableStateOf(initialCapturedPlayerJson) }

    LaunchedEffect(initialCapturedPlayerJson) {
        if (!initialCapturedPlayerJson.isNullOrBlank()) {
            latestCapturedJson = initialCapturedPlayerJson
            val vid = VideoDownloadManager.extractYouTubeVideoId(currentUrl) ?: "active"
            synchronized(capturedPlayerJsonByVideoId) {
                capturedPlayerJsonByVideoId[vid] = initialCapturedPlayerJson
            }
            capturedJsonVersion++
        }
    }

    KeepScreenAwakeEffect(keepAwake = isVideoPlaying)

    val webViewHolder = remember { arrayOfNulls<WebView>(1) }

    LaunchedEffect(remoteUiState.browserScrollTrigger) {
        if (remoteUiState.browserScrollTrigger > 0 && remoteUiState.browserScrollSignal != 0) {
            webViewHolder[0]?.scrollBy(0, remoteUiState.browserScrollSignal * 420)
        }
    }

    val submitSearchOrUrl: () -> Unit = {
        val raw = searchQueryText.trim()
        if (raw.isNotEmpty()) {
            val targetUrl = when {
                raw.startsWith("http://", ignoreCase = true) ||
                    raw.startsWith("https://", ignoreCase = true) ->
                    VideoDownloadManager.normalizeYouTubeUrl(raw)
                raw.contains("youtube.com/", ignoreCase = true) ||
                    raw.contains("youtu.be/", ignoreCase = true) ->
                    VideoDownloadManager.normalizeYouTubeUrl("https://$raw")
                else -> {
                    val encoded = runCatching { URLEncoder.encode(raw, "UTF-8") }.getOrDefault(raw)
                    "$YOUTUBE_MOBILE_URL/results?search_query=$encoded"
                }
            }
            isSearchActive = false
            keyboardController?.hide()
            currentUrl = targetUrl
            webViewHolder[0]?.loadUrl(targetUrl)
        }
    }

    val triggerQualityInspect: (Boolean) -> Unit = { forceRefresh ->
        val vid = VideoDownloadManager.extractYouTubeVideoId(currentUrl)
        val playerJson = synchronized(capturedPlayerJsonByVideoId) {
            if (vid != null) capturedPlayerJsonByVideoId[vid] else latestCapturedJson
        }
        val streams = synchronized(capturedStreamsByVideoId) {
            val keyList = vid?.let { capturedStreamsByVideoId[it] }
                ?: capturedStreamsByVideoId["active"]
                ?: emptyList()
            keyList.toList()
        }
        onInspectYouTubeQualities(
            currentUrl,
            currentTitle.takeIf { it.isNotBlank() && it != "YouTube" },
            playerJson,
            streams,
            forceRefresh
        )
        webViewHolder[0]?.evaluateJavascript(
            """(function(){
                if (window.__zingCapturePlayerJson) window.__zingCapturePlayerJson(true);
                var mp = document.getElementById('movie_player') || document.querySelector('.html5-video-player');
                var pr = (mp && typeof mp.getPlayerResponse === 'function') ? mp.getPlayerResponse() : window.ytInitialPlayerResponse;
                return pr && pr.streamingData ? JSON.stringify(pr) : '';
            })();""",
            { rawResult ->
                val unquoted = rawResult?.takeIf { it.length > 10 && it != "null" && it != "\"\"" }?.let { raw ->
                    runCatching { org.json.JSONTokener(raw).nextValue() as? String }.getOrNull() ?: raw
                }
                if (!unquoted.isNullOrBlank() && unquoted.contains("streamingData")) {
                    val jsonVid = Regex(""""videoId"\s*:\s*"([A-Za-z0-9_-]{6,})"""").find(unquoted)?.groupValues?.getOrNull(1)
                    val targetVid = jsonVid ?: vid
                    if (!targetVid.isNullOrBlank()) {
                        synchronized(capturedPlayerJsonByVideoId) {
                            capturedPlayerJsonByVideoId[targetVid] = unquoted
                        }
                    }
                    latestCapturedJson = unquoted
                    capturedJsonVersion++
                    if (forceRefresh || playerJson.isNullOrBlank()) {
                        if (vid == null || jsonVid == null || jsonVid == vid) {
                            onInspectYouTubeQualities(
                                currentUrl,
                                currentTitle.takeIf { it.isNotBlank() && it != "YouTube" },
                                unquoted,
                                streams,
                                false
                            )
                        }
                    }
                }
            }
        )
    }

    val currentPlaylistId = remember(currentUrl) {
        VideoDownloadManager.extractYouTubePlaylistId(currentUrl)
    }

    LaunchedEffect(currentPlaylistId) {
        capturedPlaylistEntries = emptyList()
        if (currentPlaylistId == null) {
            showPlaylistDialog = false
            onClearPlaylistState()
        }
    }

    val triggerPlaylistInspect: () -> Unit = {
        val snapshot = capturedPlaylistEntries
        onInspectPlaylist(currentUrl, snapshot)
        webViewHolder[0]?.evaluateJavascript(
            "(function(){ return window.__zingCollectPlaylistEntries ? window.__zingCollectPlaylistEntries() : '[]'; })();"
        ) { rawResult ->
            val unquoted = rawResult?.takeIf { it.length > 4 && it != "null" && it != "\"[]\"" }?.let { raw ->
                runCatching { org.json.JSONTokener(raw).nextValue() as? String }.getOrNull() ?: raw
            }
            if (!unquoted.isNullOrBlank()) {
                val parsed = parseCapturedPlaylistJson(unquoted)
                if (parsed.isNotEmpty()) {
                    capturedPlaylistEntries = parsed
                    onInspectPlaylist(currentUrl, parsed)
                }
            }
        }
    }

    val handleBackNavigation: () -> Unit = {
        val wv = webViewHolder[0]
        when {
            uiState.showDownloadsDialog -> onCloseDownloads()
            showPlaylistDialog -> {
                showPlaylistDialog = false
                onClearPlaylistState()
            }
            showQualityDialog -> showQualityDialog = false
            isSearchActive -> isSearchActive = false
            customFullscreenView != null -> {
                customViewCallback?.onCustomViewHidden()
                customFullscreenView = null
                customViewCallback = null
            }
            wv != null && wv.canGoBack() -> wv.goBack()
            else -> onClose()
        }
    }

    BackHandler(onBack = handleBackNavigation)

    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) {
        webViewHolder[0]?.onPause()
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        webViewHolder[0]?.onResume()
    }

    DisposableEffect(Unit) {
        onDispose {
            webViewHolder[0]?.apply {
                stopLoading()
                removeJavascriptInterface("ZingYouTubeBridge")
                destroy()
            }
            webViewHolder[0] = null
        }
    }

    val bridge = remember {
        object {
            @JavascriptInterface
            fun onPlayerStateChanged(url: String, title: String, playing: Boolean) {
                webViewHolder[0]?.post {
                    if (url.isNotBlank()) currentUrl = url
                    if (title.isNotBlank()) {
                        currentTitle = title.replace(Regex("""\s*-\s*YouTube$"""), "").trim()
                            .ifBlank { "YouTube" }
                    }
                    isVideoPlaying = playing
                }
            }

            @JavascriptInterface
            fun onPlayerResponseJson(url: String, json: String) {
                if (json.isBlank()) return
                val jsonVid = Regex(""""videoId"\s*:\s*"([A-Za-z0-9_-]{6,})"""").find(json)?.groupValues?.getOrNull(1)
                val vid = jsonVid ?: VideoDownloadManager.extractYouTubeVideoId(url) ?: "active"
                synchronized(capturedPlayerJsonByVideoId) {
                    capturedPlayerJsonByVideoId[vid] = json
                }
                latestCapturedJson = json
                capturedJsonVersion++
            }

            @JavascriptInterface
            fun onPlaylistEntriesJson(url: String, json: String) {
                val parsed = parseCapturedPlaylistJson(json)
                if (parsed.isNotEmpty()) {
                    webViewHolder[0]?.post {
                        capturedPlaylistEntries = parsed
                    }
                }
            }
        }
    }

    val inspectedQualities: List<YouTubeQualityOption> = remember(
        uiState.youtubeInspectedQualities,
        uiState.isInspectingYoutubeQualities,
        uiState.youtubeQualitiesInspectError,
        latestCapturedJson,
        capturedJsonVersion,
        currentUrl
    ) {
        val currentVid = VideoDownloadManager.extractYouTubeVideoId(currentUrl)
        val matchingCaptured = synchronized(capturedPlayerJsonByVideoId) {
            val byId = if (currentVid != null) capturedPlayerJsonByVideoId[currentVid] else null
            byId ?: latestCapturedJson?.takeIf { json ->
                if (currentVid == null) return@takeIf true
                val jsonVid = Regex(""""videoId"\s*:\s*"([A-Za-z0-9_-]{6,})"""").find(json)?.groupValues?.getOrNull(1)
                jsonVid == null || jsonVid == currentVid
            }
        }
        when {
            uiState.youtubeInspectedQualities.isNotEmpty() -> uiState.youtubeInspectedQualities
            !uiState.isInspectingYoutubeQualities &&
                uiState.youtubeQualitiesInspectError == null &&
                !matchingCaptured.isNullOrBlank() ->
                VideoDownloadManager.appendMp3OptionToQualities(
                    VideoDownloadManager.parseAvailableYouTubeMp4Qualities(matchingCaptured)
                )
            else -> emptyList()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBase)
            .testTag("youtube_browser_root")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            // Permanent Top Chrome-Style Bar with Back, Search, Three-Line Menu & Close
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MidnightTop)
                    .padding(horizontal = 4.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    IconButton(
                        onClick = handleBackNavigation,
                        modifier = Modifier.testTag("youtube_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = TextWhite
                        )
                    }

                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(20.dp))
                            .background(CardDark)
                            .border(1.dp, SubtleStroke, RoundedCornerShape(20.dp))
                            .clickable { isSearchActive = !isSearchActive }
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                            .testTag("youtube_url_pill"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Lock,
                            contentDescription = null,
                            tint = Color(0xFF4ADE80),
                            modifier = Modifier.size(13.dp)
                        )
                        Icon(
                            imageVector = Icons.Filled.PlayCircle,
                            contentDescription = null,
                            tint = Color(0xFFFF4D4D),
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = currentTitle.ifBlank { "YouTube" },
                            color = TextWhite,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = {
                            if (isSearchActive && searchQueryText.isNotBlank()) {
                                submitSearchOrUrl()
                            } else {
                                isSearchActive = !isSearchActive
                            }
                        },
                        modifier = Modifier.testTag("youtube_search_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Search,
                            contentDescription = "Search YouTube",
                            tint = if (isSearchActive) CyanAccent else TextWhite
                        )
                    }

                    val activeCount = uiState.activeDownloads.size
                    Box(contentAlignment = Alignment.TopEnd) {
                        IconButton(
                            onClick = onOpenDownloads,
                            modifier = Modifier.testTag("youtube_downloads_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Download,
                                contentDescription = if (activeCount > 0) "Downloads ($activeCount)" else "Downloads",
                                tint = if (activeCount > 0) CyanAccent else TextWhite
                            )
                        }
                        if (activeCount > 0) {
                            Box(
                                modifier = Modifier
                                    .padding(top = 6.dp, end = 6.dp)
                                    .clip(CircleShape)
                                    .background(CyanAccent)
                                    .padding(horizontal = 5.dp, vertical = 1.dp)
                                    .testTag("youtube_downloads_badge"),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = activeCount.toString(),
                                    color = Color(0xFF0A0D1C),
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                        }
                    }

                    Box {
                        IconButton(
                            onClick = { menuExpanded = true },
                            modifier = Modifier.testTag("youtube_menu_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Menu,
                                contentDescription = "YouTube Menu",
                                tint = TextWhite
                            )
                        }

                        if (menuExpanded) {
                            DropdownMenu(
                                expanded = true,
                                onDismissRequest = { menuExpanded = false },
                                containerColor = CardElevated
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Refresh Page", color = TextWhite) },
                                    leadingIcon = { Icon(Icons.Filled.Refresh, contentDescription = null, tint = CyanAccent) },
                                    onClick = {
                                        menuExpanded = false
                                        webViewHolder[0]?.reload()
                                    },
                                    modifier = Modifier.testTag("youtube_menu_refresh")
                                )
                                DropdownMenuItem(
                                    text = {
                                        val delCount = uiState.deletedVideos.size
                                        Text(
                                            text = if (delCount > 0) "Trash / Recovery ($delCount)" else "Trash / Recovery",
                                            color = TextWhite
                                        )
                                    },
                                    leadingIcon = { Icon(Icons.Filled.RestoreFromTrash, contentDescription = null, tint = Color(0xFFFCA5A5)) },
                                    onClick = {
                                        menuExpanded = false
                                        onOpenTrash()
                                    },
                                    modifier = Modifier.testTag("youtube_menu_trash")
                                )
                                DropdownMenuItem(
                                    text = { Text("TikTok", color = TextWhite) },
                                    leadingIcon = { Icon(Icons.Filled.MusicNote, contentDescription = null, tint = CyanAccent) },
                                    onClick = {
                                        menuExpanded = false
                                        onOpenTikTok()
                                    },
                                    modifier = Modifier.testTag("youtube_menu_tiktok")
                                )
                                DropdownMenuItem(
                                    text = { Text("Video Downloader", color = TextWhite) },
                                    leadingIcon = { Icon(Icons.Filled.Download, contentDescription = null, tint = VioletBright) },
                                    onClick = {
                                        menuExpanded = false
                                        onOpenDownloader()
                                    },
                                    modifier = Modifier.testTag("youtube_menu_downloader")
                                )
                                DropdownMenuItem(
                                    text = { Text("Player Settings", color = TextWhite) },
                                    leadingIcon = { Icon(Icons.Filled.Settings, contentDescription = null, tint = VioletBright) },
                                    onClick = {
                                        menuExpanded = false
                                        onOpenSettings()
                                    },
                                    modifier = Modifier.testTag("youtube_menu_settings")
                                )
                            }
                        }
                    }

                    IconButton(
                        onClick = onClose,
                        modifier = Modifier.testTag("youtube_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Close YouTube",
                            tint = TextWhite
                        )
                    }
                }
            }

            androidx.compose.animation.AnimatedVisibility(visible = isSearchActive) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MidnightTop)
                        .padding(start = 12.dp, end = 12.dp, bottom = 8.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 42.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .background(CardDark)
                            .border(1.dp, CyanAccent, RoundedCornerShape(20.dp))
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Search,
                            contentDescription = null,
                            tint = CyanAccent,
                            modifier = Modifier.size(16.dp)
                        )
                        BasicTextField(
                            value = searchQueryText,
                            onValueChange = { searchQueryText = it },
                            singleLine = true,
                            textStyle = TextStyle(color = TextWhite, fontSize = 13.sp),
                            cursorBrush = SolidColor(CyanAccent),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = { submitSearchOrUrl() }),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("youtube_search_input"),
                            decorationBox = { inner ->
                                Box {
                                    if (searchQueryText.isEmpty()) {
                                        Text(
                                            text = "Search YouTube or paste link...",
                                            color = TextDim,
                                            fontSize = 12.5.sp,
                                            maxLines = 1
                                        )
                                    }
                                    inner()
                                }
                            }
                        )
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(IndigoCore)
                                .clickable(onClick = submitSearchOrUrl)
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                                .testTag("youtube_search_submit")
                        ) {
                            Text("Go", color = TextWhite, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                        IconButton(
                            onClick = {
                                if (searchQueryText.isNotEmpty()) {
                                    searchQueryText = ""
                                } else {
                                    isSearchActive = false
                                }
                            },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = "Clear search",
                                tint = TextSlate,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }

            if (pageLoadProgress in 1..99) {
                LinearProgressIndicator(
                    progress = { pageLoadProgress / 100f },
                    color = Color(0xFFFF4D4D),
                    trackColor = CardDark,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.5.dp)
                )
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                AndroidView(
                    factory = { ctx ->
                        WebView(ctx).apply {
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                            setLayerType(View.LAYER_TYPE_NONE, null)
                            isFocusable = true
                            isFocusableInTouchMode = true

                            settings.apply {
                                javaScriptEnabled = true
                                domStorageEnabled = true
                                databaseEnabled = true
                                mediaPlaybackRequiresUserGesture = false
                                loadsImagesAutomatically = true
                                useWideViewPort = true
                                loadWithOverviewMode = true
                                builtInZoomControls = false
                                displayZoomControls = false
                                setSupportMultipleWindows(false)
                                mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                                cacheMode = WebSettings.LOAD_DEFAULT
                                    val webViewUa = "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
                                    userAgentString = webViewUa
                            }

                            val webViewUa = settings.userAgentString
                            val cookieManager = CookieManager.getInstance()
                            cookieManager.setAcceptCookie(true)
                            cookieManager.setAcceptThirdPartyCookies(this, true)

                            addJavascriptInterface(bridge, "ZingYouTubeBridge")

                            webChromeClient = object : WebChromeClient() {
                                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                    pageLoadProgress = newProgress
                                }

                                override fun onShowCustomView(
                                    view: View?,
                                    callback: CustomViewCallback?
                                ) {
                                    customViewCallback?.onCustomViewHidden()
                                    customFullscreenView = view
                                    customViewCallback = callback
                                }

                                override fun onHideCustomView() {
                                    customViewCallback = null
                                    customFullscreenView = null
                                }
                            }

                            webViewClient = object : WebViewClient() {
                                override fun onPageStarted(
                                    view: WebView?,
                                    url: String?,
                                    favicon: Bitmap?
                                ) {
                                    if (!url.isNullOrBlank()) {
                                        currentUrl = url
                                    }
                                }

                                override fun doUpdateVisitedHistory(
                                    view: WebView?,
                                    url: String?,
                                    isReload: Boolean
                                ) {
                                    if (!url.isNullOrBlank()) {
                                        val prevVid = VideoDownloadManager.extractYouTubeVideoId(currentUrl)
                                        val nextVid = VideoDownloadManager.extractYouTubeVideoId(url)
                                        if (prevVid != null && nextVid != null && prevVid != nextVid) {
                                            capturedStreamsByVideoId.remove("active")
                                        }
                                        currentUrl = url
                                        if (!VideoDownloadManager.isYouTubeUrl(url)) {
                                            isVideoPlaying = false
                                        }
                                    }
                                    view?.evaluateJavascript(YOUTUBE_VIDEO_STATE_OBSERVER_JS, null)
                                }

                                override fun onPageFinished(view: WebView?, url: String?) {
                                    if (!url.isNullOrBlank()) {
                                        currentUrl = url
                                    }
                                    view?.evaluateJavascript(YOUTUBE_VIDEO_STATE_OBSERVER_JS, null)
                                }

                                override fun shouldInterceptRequest(
                                    view: WebView?,
                                    request: WebResourceRequest?
                                ): WebResourceResponse? {
                                    val reqUrl = request?.url?.toString()
                                    if (!reqUrl.isNullOrBlank()) {
                                        VideoDownloadManager.normalizeCapturedPlaybackUrl(reqUrl)?.let { baseStream ->
                                            val reqHeaders = request.requestHeaders.orEmpty()
                                            val refererHeader = reqHeaders.entries.firstOrNull {
                                                it.key.equals("Referer", ignoreCase = true)
                                            }?.value
                                            val originHeader = reqHeaders.entries.firstOrNull {
                                                it.key.equals("Origin", ignoreCase = true)
                                            }?.value
                                            val uaHeader = reqHeaders.entries.firstOrNull {
                                                it.key.equals("User-Agent", ignoreCase = true)
                                            }?.value ?: webViewUa
                                            val cookieFromReq = reqHeaders.entries.firstOrNull {
                                                it.key.equals("Cookie", ignoreCase = true)
                                            }?.value
                                            val cookieUrl = refererHeader ?: "https://m.youtube.com"
                                            val cookies = cookieFromReq?.takeIf { it.isNotBlank() }
                                                ?: runCatching { cookieManager.getCookie(cookieUrl) }.getOrNull()
                                                    ?.takeIf { it.isNotBlank() }
                                                ?: runCatching { cookieManager.getCookie("https://www.youtube.com") }.getOrNull()
                                                    .orEmpty()
                                            val capturedHeaders = buildMap {
                                                put("User-Agent", uaHeader)
                                                if (!originHeader.isNullOrBlank()) {
                                                    put("Origin", originHeader)
                                                } else if (!refererHeader.isNullOrBlank()) {
                                                    runCatching {
                                                        val u = java.net.URL(refererHeader)
                                                        put("Origin", "${u.protocol}://${u.host}")
                                                    }
                                                }
                                                if (!refererHeader.isNullOrBlank()) {
                                                    put("Referer", refererHeader)
                                                }
                                                if (cookies.isNotBlank()) {
                                                    put("Cookie", cookies)
                                                }
                                            }
                                            val stream = baseStream.copy(headers = capturedHeaders)
                                            val refVid = refererHeader?.let { VideoDownloadManager.extractYouTubeVideoId(it) }
                                            val activeVid = refVid ?: VideoDownloadManager.extractYouTubeVideoId(currentUrl)
                                            val key = activeVid ?: "active"
                                            synchronized(capturedStreamsByVideoId) {
                                                val list = capturedStreamsByVideoId.getOrPut(key) { mutableListOf() }
                                                list.removeAll { it.itag > 0 && it.itag == stream.itag }
                                                list.add(stream)
                                                if (list.size > 24) list.removeAt(0)
                                            }
                                        }
                                    }
                                    return null
                                }

                                override fun shouldOverrideUrlLoading(
                                    view: WebView?,
                                    request: WebResourceRequest?
                                ): Boolean {
                                    val target = request?.url ?: return false
                                    val scheme = target.scheme?.lowercase().orEmpty()
                                    if (scheme == "http" || scheme == "https") {
                                        return false
                                    }
                                    if (scheme == "intent") {
                                        val parsedIntent = runCatching {
                                            Intent.parseUri(target.toString(), Intent.URI_INTENT_SCHEME)
                                        }.getOrNull()
                                        val fallbackUrl = parsedIntent?.getStringExtra("browser_fallback_url")
                                        if (!fallbackUrl.isNullOrBlank() && fallbackUrl.startsWith("http")) {
                                            view?.loadUrl(fallbackUrl)
                                        }
                                    }
                                    return true
                                }
                            }

                            webViewHolder[0] = this
                            loadUrl(VideoDownloadManager.normalizeYouTubeUrl(initialPageUrl))
                        }
                    },
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("youtube_webview")
                )

                // Fullscreen YouTube <video> host container
                val fsView = customFullscreenView
                if (fsView != null) {
                    AndroidView(
                        factory = { ctx ->
                            FrameLayout(ctx).apply {
                                (fsView.parent as? ViewGroup)?.removeView(fsView)
                                addView(
                                    fsView,
                                    FrameLayout.LayoutParams(
                                        ViewGroup.LayoutParams.MATCH_PARENT,
                                        ViewGroup.LayoutParams.MATCH_PARENT
                                    )
                                )
                            }
                        },
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black)
                    )
                }

                // Permanent Floating Side Download Buttons inside YouTube screen
                val isPlaylistPage = remember(currentUrl) {
                    VideoDownloadManager.isYouTubePlaylistUrl(currentUrl)
                }
                androidx.compose.animation.AnimatedVisibility(
                    visible = !showQualityDialog && !showPlaylistDialog && !uiState.showDownloadsDialog,
                    enter = fadeIn() + scaleIn(initialScale = 0.85f),
                    exit = fadeOut() + scaleOut(targetScale = 0.85f),
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .padding(end = 12.dp)
                ) {
                    Column(
                        horizontalAlignment = Alignment.End,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (isPlaylistPage) {
                            Row(
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .shadow(12.dp, RoundedCornerShape(24.dp))
                                    .clip(RoundedCornerShape(24.dp))
                                    .background(
                                        Brush.horizontalGradient(
                                            colors = listOf(Color(0xFF19244A), Color(0xFF283A75))
                                        )
                                    )
                                    .border(1.2.dp, VioletBright.copy(alpha = 0.9f), RoundedCornerShape(24.dp))
                                    .clickable {
                                        triggerPlaylistInspect()
                                        showPlaylistDialog = true
                                    }
                                    .padding(horizontal = 14.dp, vertical = 10.dp)
                                    .testTag("youtube_download_playlist_button"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(7.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(24.dp)
                                        .clip(CircleShape)
                                        .background(VioletBright.copy(alpha = 0.22f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.PlaylistPlay,
                                        contentDescription = "Download playlist",
                                        tint = CyanAccent,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                Text(
                                    text = "Download Playlist",
                                    color = TextWhite,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        Row(
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .shadow(12.dp, RoundedCornerShape(24.dp))
                                .clip(RoundedCornerShape(24.dp))
                                .background(
                                    Brush.horizontalGradient(
                                        colors = listOf(IndigoDeep, IndigoCore)
                                    )
                                )
                                .border(1.2.dp, CyanAccent.copy(alpha = 0.85f), RoundedCornerShape(24.dp))
                                .clickable {
                                    triggerQualityInspect(false)
                                    showQualityDialog = true
                                }
                                .padding(horizontal = 14.dp, vertical = 10.dp)
                                .testTag("youtube_floating_download_button"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(24.dp)
                                    .clip(CircleShape)
                                    .background(CyanAccent.copy(alpha = 0.18f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Download,
                                    contentDescription = "Download playing video",
                                    tint = CyanAccent,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            Text(
                                text = "Download",
                                color = TextWhite,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }

        if (showPlaylistDialog) {
            val combinedEntries = remember(resolvedPlaylistEntries, capturedPlaylistEntries) {
                val merged = LinkedHashMap<String, YouTubePlaylistEntry>()
                resolvedPlaylistEntries.forEach { merged.putIfAbsent(it.videoId, it) }
                capturedPlaylistEntries.forEach { entry ->
                    val existing = merged[entry.videoId]
                    if (existing == null || existing.title.startsWith("YouTube Video (")) {
                        merged[entry.videoId] = entry
                    }
                }
                merged.values.toList()
            }
            YouTubePlaylistDownloadDialog(
                playlistEntries = combinedEntries,
                isResolving = isResolvingPlaylist,
                errorMessage = playlistErrorMessage,
                customDownloadDisplayPath = uiState.preferences.customDownloadDisplayPath,
                onRetry = triggerPlaylistInspect,
                onDownloadAll = { entries, quality ->
                    onDownloadPlaylist(entries, quality)
                    showPlaylistDialog = false
                    onClearPlaylistState()
                },
                onClose = {
                    showPlaylistDialog = false
                    onClearPlaylistState()
                }
            )
        }

        // Quality selection popup with genuine inspected MP4 qualities only
        if (showQualityDialog) {
            YouTubeQualityDownloadDialog(
                videoTitle = uiState.youtubeInspectedTitle ?: currentTitle,
                videoUrl = currentUrl,
                qualities = inspectedQualities,
                isInspecting = uiState.isInspectingYoutubeQualities,
                inspectError = uiState.youtubeQualitiesInspectError,
                progress = uiState.downloaderProgress,
                statusMessage = uiState.downloaderStatusMessage,
                errorMessage = uiState.downloaderErrorMessage,
                onRetryInspect = { triggerQualityInspect(true) },
                onStartDownload = { quality ->
                    val vid = VideoDownloadManager.extractYouTubeVideoId(currentUrl)
                    val matchingCaptured = synchronized(capturedPlayerJsonByVideoId) {
                        if (vid != null) capturedPlayerJsonByVideoId[vid] else latestCapturedJson
                    }
                    val playerJson = uiState.youtubeInspectedPlayerJson?.takeIf {
                        vid == null || uiState.youtubeInspectedVideoId == null || uiState.youtubeInspectedVideoId == vid
                    } ?: matchingCaptured
                    val streams = synchronized(capturedStreamsByVideoId) {
                        val keyList = vid?.let { capturedStreamsByVideoId[it] }
                            ?: capturedStreamsByVideoId["active"]
                            ?: emptyList()
                        keyList.toList()
                    }
                    if (onStartVideoDownload != null) {
                        onStartVideoDownload(currentUrl, quality)
                    } else {
                        onStartYouTubeDownload(
                            currentUrl,
                            quality,
                            (uiState.youtubeInspectedTitle ?: currentTitle).takeIf {
                                it.isNotBlank() && it != "YouTube"
                            },
                            playerJson,
                            streams
                        )
                    }
                },
                onClose = { showQualityDialog = false },
                lastDownloadedTitle = uiState.lastDownloadedTitle,
                lastDownloadedFolderName = uiState.lastDownloadedFolderName,
                lastDownloadedMediaUri = uiState.lastDownloadedMediaUri,
                lastDownloadedSizeBytes = uiState.lastDownloadedSizeBytes,
                activeDownloadsCount = uiState.activeDownloads.size,
                customDownloadDisplayPath = uiState.preferences.customDownloadDisplayPath,
                onOpenDownloads = {
                    showQualityDialog = false
                    onOpenDownloads()
                },
                onPlayNow = {
                    showQualityDialog = false
                    onPlayLastDownloaded()
                },
                onOpenFolder = {
                    showQualityDialog = false
                    onOpenLastDownloadedFolder()
                }
            )
        }

        AnimatedVisibility(
            visible = uiState.showDownloadsDialog,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            DownloadsManagerOverlay(
                activeDownloads = uiState.activeDownloads,
                completedDownloads = uiState.completedDownloads,
                preferences = uiState.preferences,
                showDownloadSettings = uiState.showDownloadSettings,
                lastDownloadedTitle = uiState.lastDownloadedTitle,
                lastDownloadedFolderName = uiState.lastDownloadedFolderName,
                lastDownloadedMediaUri = uiState.lastDownloadedMediaUri,
                lastDownloadedSizeBytes = uiState.lastDownloadedSizeBytes,
                onCancelDownload = onCancelDownload,
                onPauseDownload = onPauseDownload,
                onResumeDownload = onResumeDownload,
                onRetryDownload = onRetryDownload,
                onToggleDownloadSettings = onToggleDownloadSettings,
                onSelectCustomFolder = onSelectCustomDownloadFolder,
                onClearCustomFolder = onClearCustomDownloadFolder,
                onSetAllowWifi = onSetAllowWifiDownload,
                onSetAllowMobileData = onSetAllowMobileDataDownload,
                onSetMaxConcurrent = onSetMaxConcurrentDownloads,
                onPlayLastDownloaded = onPlayLastDownloaded,
                onOpenLastDownloadedFolder = onOpenLastDownloadedFolder,
                onPlayCompletedDownload = onPlayCompletedDownload,
                onRemoveCompletedDownload = onRemoveCompletedDownload,
                onClearCompletedDownloads = onClearCompletedDownloads,
                onClose = onCloseDownloads
            )
        }

        ToastPill(
            message = uiState.toastMessage,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 24.dp)
        )
    }
}

@Composable
private fun YouTubeQualityDownloadDialog(
    videoTitle: String,
    videoUrl: String,
    qualities: List<YouTubeQualityOption>,
    isInspecting: Boolean,
    inspectError: String?,
    progress: Int?,
    statusMessage: String?,
    errorMessage: String?,
    lastDownloadedTitle: String? = null,
    lastDownloadedFolderName: String? = null,
    lastDownloadedMediaUri: String? = null,
    lastDownloadedSizeBytes: Long = 0L,
    activeDownloadsCount: Int = 0,
    customDownloadDisplayPath: String? = null,
    onOpenDownloads: () -> Unit = {},
    onRetryInspect: () -> Unit = {},
    onStartDownload: (String) -> Unit,
    onPlayNow: () -> Unit = {},
    onOpenFolder: () -> Unit = {},
    onClose: () -> Unit
) {
    val context = LocalContext.current
    var selectedQuality by remember { mutableStateOf("") }

    LaunchedEffect(qualities) {
        if (qualities.isNotEmpty() && qualities.none { it.qualityLabel == selectedQuality }) {
            val videoOnly = qualities.filterNot { VideoDownloadManager.isMp3Quality(it.qualityLabel) }
            val preferred = videoOnly.firstOrNull { it.height == 720 }
                ?: videoOnly.lastOrNull { it.height <= 720 }
                ?: videoOnly.lastOrNull()
                ?: qualities.last()
            selectedQuality = preferred.qualityLabel
        } else if (qualities.isEmpty()) {
            selectedQuality = ""
        }
    }

    val notificationPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ -> }

    val triggerDownload: () -> Unit = {
        if (selectedQuality.isNotBlank()) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                runCatching {
                    notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }
            onStartDownload(selectedQuality)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .testTag("youtube_quality_dialog"),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(Color(0xA6000000))
                .clickable(onClick = onClose)
        )
        Column(
            modifier = Modifier
                .padding(16.dp)
                .widthIn(max = 400.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(Color(0xFF12152B))
                .border(1.dp, CyanAccent.copy(alpha = 0.5f), RoundedCornerShape(18.dp))
                .pointerInput(Unit) { detectTapGestures { } }
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Download,
                        contentDescription = null,
                        tint = CyanAccent,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "Download YouTube Video",
                        color = TextWhite,
                        fontSize = 15.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                IconButton(
                    onClick = onClose,
                    modifier = Modifier
                        .size(30.dp)
                        .testTag("yt_dialog_close_button")
                ) {
                    Icon(Icons.Filled.Close, contentDescription = "Close", tint = TextSlate)
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(CardSlate)
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = videoTitle.ifBlank { "YouTube Video" },
                    color = TextWhite,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = videoUrl,
                    color = TextDim,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val defaultSaveLabel = if (VideoDownloadManager.isMp3Quality(selectedQuality)) {
                    "Music / ${VideoDownloadManager.YOUTUBE_PUBLIC_FOLDER_NAME}"
                } else {
                    "Movies / ${VideoDownloadManager.YOUTUBE_PUBLIC_FOLDER_NAME}"
                }
                Text(
                    text = if (!customDownloadDisplayPath.isNullOrBlank()) {
                        "Saves directly to $customDownloadDisplayPath"
                    } else {
                        "Saves directly to $defaultSaveLabel"
                    },
                    color = CyanAccent,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium
                )
            }

            Text(
                text = "Available Qualities (MP4 / MP3)",
                color = TextWhite,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold
            )

            when {
                isInspecting -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(CardDark)
                            .border(1.dp, SubtleStroke, RoundedCornerShape(12.dp))
                            .padding(horizontal = 14.dp, vertical = 14.dp)
                            .testTag("yt_quality_loading"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator(
                            color = CyanAccent,
                            strokeWidth = 2.5.dp,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "Detecting real MP4 formats for this video...",
                            color = TextSlate,
                            fontSize = 12.5.sp
                        )
                    }
                }
                qualities.isNotEmpty() -> {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("yt_quality_grid")
                    ) {
                        qualities.chunked(3).forEach { rowOptions ->
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                rowOptions.forEach { option ->
                                    val selected = selectedQuality == option.qualityLabel
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .minimumInteractiveComponentSize()
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(if (selected) IndigoCore else CardDark)
                                            .border(
                                                width = 1.dp,
                                                color = if (selected) CyanAccent else SubtleStroke,
                                                shape = RoundedCornerShape(10.dp)
                                            )
                                            .clickable { selectedQuality = option.qualityLabel }
                                            .padding(horizontal = 8.dp, vertical = 8.dp)
                                            .testTag("yt_quality_${option.qualityLabel}"),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                            Text(
                                                text = option.qualityLabel,
                                                color = TextWhite,
                                                fontSize = 12.5.sp,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                            if (option.estimatedSizeBytes > 0L) {
                                                Text(
                                                    text = VideoDownloadManager.formatBytes(option.estimatedSizeBytes),
                                                    color = CyanAccent,
                                                    fontSize = 10.sp
                                                )
                                            }
                                        }
                                    }
                                }
                                repeat((3 - rowOptions.size).coerceAtLeast(0)) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
                else -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(CardDark)
                            .border(1.dp, Color(0x66FCA5A5), RoundedCornerShape(12.dp))
                            .padding(12.dp)
                            .testTag("yt_quality_error_box"),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = inspectError
                                ?: "Open a playing YouTube video to detect its real MP4 download qualities.",
                            color = Color(0xFFFCA5A5),
                            fontSize = 12.sp
                        )
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(IndigoCore)
                                .clickable(onClick = onRetryInspect)
                                .padding(horizontal = 12.dp, vertical = 7.dp)
                                .testTag("yt_retry_inspect_button")
                        ) {
                            Text(
                                text = "Retry Detection",
                                color = TextWhite,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            if (progress != null) {
                LinearProgressIndicator(
                    progress = { (progress / 100f).coerceIn(0f, 1f) },
                    color = CyanAccent,
                    trackColor = CardDark,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(999.dp))
                )
            }

            if (!statusMessage.isNullOrBlank()) {
                Text(
                    text = statusMessage,
                    color = CyanAccent,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
            }

            if (!errorMessage.isNullOrBlank()) {
                Text(
                    text = errorMessage,
                    color = Color(0xFFFCA5A5),
                    fontSize = 12.sp,
                    modifier = Modifier.testTag("yt_dialog_error_text")
                )
            }

            if (progress == null && !lastDownloadedMediaUri.isNullOrBlank()) {
                val sizeLabel = lastDownloadedSizeBytes.takeIf { it > 0L }?.let {
                    " • ${VideoDownloadManager.formatBytes(it)}"
                }.orEmpty()
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF17213B))
                        .border(1.dp, CyanAccent.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                        .padding(10.dp)
                        .testTag("yt_download_completed_panel"),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "${lastDownloadedTitle ?: "Download Complete"}$sizeLabel",
                        color = TextWhite,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Saved in Movies / ${lastDownloadedFolderName ?: VideoDownloadManager.YOUTUBE_PUBLIC_FOLDER_NAME}",
                        color = CyanAccent,
                        fontSize = 11.5.sp
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(10.dp))
                                .background(Brush.horizontalGradient(listOf(IndigoDeep, IndigoCore)))
                                .clickable(onClick = onPlayNow)
                                .padding(horizontal = 12.dp, vertical = 9.dp)
                                .testTag("yt_play_now_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("Play Now", color = TextWhite, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(10.dp))
                                .background(CardDark)
                                .border(1.dp, CyanAccent.copy(alpha = 0.55f), RoundedCornerShape(10.dp))
                                .clickable(onClick = onOpenFolder)
                                .padding(horizontal = 12.dp, vertical = 9.dp)
                                .testTag("yt_open_folder_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("Open Folder", color = CyanAccent, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            val canStartDownload = !isInspecting && selectedQuality.isNotBlank()
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (activeDownloadsCount > 0) {
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(10.dp))
                            .background(CardDark)
                            .border(1.dp, CyanAccent.copy(alpha = 0.55f), RoundedCornerShape(10.dp))
                            .clickable(onClick = onOpenDownloads)
                            .padding(horizontal = 12.dp, vertical = 9.dp)
                            .testTag("yt_open_queue_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Downloads ($activeDownloadsCount)",
                            color = CyanAccent,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                } else {
                    Spacer(modifier = Modifier.width(1.dp))
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(onClick = onClose)
                            .padding(horizontal = 14.dp, vertical = 9.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("Cancel", color = TextSlate, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(10.dp))
                            .background(
                                if (canStartDownload) {
                                    Brush.horizontalGradient(listOf(IndigoDeep, IndigoCore))
                                } else {
                                    Brush.horizontalGradient(listOf(CardDark, CardDark))
                                }
                            )
                            .clickable(enabled = canStartDownload, onClick = triggerDownload)
                            .padding(horizontal = 20.dp, vertical = 10.dp)
                            .testTag("yt_confirm_download_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (progress != null || activeDownloadsCount > 0) "Add to Queue" else "Download",
                            color = if (canStartDownload) TextWhite else TextDim,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

private fun parseCapturedPlaylistJson(jsonText: String): List<YouTubePlaylistEntry> {
    if (jsonText.isBlank()) return emptyList()
    return runCatching {
        val arr = org.json.JSONArray(jsonText)
        val entries = ArrayList<YouTubePlaylistEntry>(arr.length())
        val seen = HashSet<String>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val vid = obj.optString("videoId").trim()
            if (vid.length != 11 || !seen.add(vid)) continue
            val title = obj.optString("title").trim().ifBlank { "YouTube Video ($vid)" }
            val watchUrl = obj.optString("watchUrl").trim().ifBlank {
                "https://www.youtube.com/watch?v=$vid"
            }
            val dur = obj.optString("durationText").trim().takeIf { it.isNotBlank() }
            entries.add(
                YouTubePlaylistEntry(
                    videoId = vid,
                    title = title,
                    watchUrl = watchUrl,
                    durationText = dur
                )
            )
        }
        entries
    }.getOrDefault(emptyList())
}

@Composable
private fun YouTubePlaylistDownloadDialog(
    playlistEntries: List<YouTubePlaylistEntry>,
    isResolving: Boolean,
    errorMessage: String?,
    customDownloadDisplayPath: String?,
    onRetry: () -> Unit,
    onDownloadAll: (List<YouTubePlaylistEntry>, String) -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    var selectedQuality by remember { mutableStateOf("720p") }
    val qualityOptions = remember { listOf("360p", "480p", "720p", "1080p", "MP3") }

    val notificationPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ -> }

    val triggerDownload: () -> Unit = {
        if (playlistEntries.isNotEmpty()) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                runCatching {
                    notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }
            onDownloadAll(playlistEntries, selectedQuality)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .testTag("youtube_playlist_dialog"),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(Color(0xA6000000))
                .clickable(onClick = onClose)
        )
        Column(
            modifier = Modifier
                .padding(16.dp)
                .widthIn(max = 420.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(Color(0xFF12152B))
                .border(1.dp, VioletBright.copy(alpha = 0.6f), RoundedCornerShape(18.dp))
                .pointerInput(Unit) { detectTapGestures { } }
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.PlaylistPlay,
                        contentDescription = null,
                        tint = CyanAccent,
                        modifier = Modifier.size(22.dp)
                    )
                    Text(
                        text = "Download Playlist",
                        color = TextWhite,
                        fontSize = 15.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                IconButton(
                    onClick = onClose,
                    modifier = Modifier.size(30.dp)
                ) {
                    Icon(Icons.Filled.Close, contentDescription = "Close", tint = TextSlate)
                }
            }

            Text(
                text = if (!customDownloadDisplayPath.isNullOrBlank()) {
                    "Saves to $customDownloadDisplayPath"
                } else {
                    "Saves to Movies / ${VideoDownloadManager.YOUTUBE_PUBLIC_FOLDER_NAME}"
                },
                color = CyanAccent,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Medium
            )

            when {
                isResolving && playlistEntries.isEmpty() -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(CardDark)
                            .border(1.dp, SubtleStroke, RoundedCornerShape(12.dp))
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator(
                            color = CyanAccent,
                            strokeWidth = 2.5.dp,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "Detecting playlist videos...",
                            color = TextSlate,
                            fontSize = 12.5.sp
                        )
                    }
                }
                playlistEntries.isNotEmpty() -> {
                    Text(
                        text = "Detected ${playlistEntries.size} video(s)",
                        color = TextWhite,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.testTag("playlist_detected_count")
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 200.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(CardDark)
                            .border(1.dp, SubtleStroke, RoundedCornerShape(12.dp))
                            .verticalScroll(rememberScrollState())
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        playlistEntries.forEachIndexed { idx, entry ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${idx + 1}. ${entry.title}",
                                    color = TextWhite,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                if (!entry.durationText.isNullOrBlank()) {
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = entry.durationText,
                                        color = CyanAccent,
                                        fontSize = 11.sp
                                    )
                                }
                            }
                        }
                    }
                }
                else -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(CardDark)
                            .border(1.dp, Color(0x66FCA5A5), RoundedCornerShape(12.dp))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = errorMessage ?: "No videos detected in playlist yet.",
                            color = Color(0xFFFCA5A5),
                            fontSize = 12.sp
                        )
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(IndigoCore)
                                .clickable(onClick = onRetry)
                                .padding(horizontal = 12.dp, vertical = 7.dp)
                        ) {
                            Text("Retry", color = TextWhite, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            Text(
                text = "Playlist Video Quality",
                color = TextWhite,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                qualityOptions.forEach { q ->
                    val selected = selectedQuality == q
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (selected) IndigoCore else CardDark)
                            .border(
                                width = 1.dp,
                                color = if (selected) CyanAccent else SubtleStroke,
                                shape = RoundedCornerShape(10.dp)
                            )
                            .clickable { selectedQuality = q }
                            .padding(horizontal = 8.dp, vertical = 8.dp)
                            .testTag("playlist_quality_$q"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = q,
                            color = TextWhite,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            val canStart = playlistEntries.isNotEmpty()
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(onClick = onClose)
                        .padding(horizontal = 14.dp, vertical = 9.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("Cancel", color = TextSlate, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
                Spacer(modifier = Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(10.dp))
                        .background(
                            if (canStart) {
                                Brush.horizontalGradient(listOf(IndigoDeep, IndigoCore))
                            } else {
                                Brush.horizontalGradient(listOf(CardDark, CardDark))
                            }
                        )
                        .clickable(enabled = canStart, onClick = triggerDownload)
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                        .testTag("confirm_download_playlist_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (playlistEntries.isNotEmpty()) {
                            "Download Playlist (${playlistEntries.size})"
                        } else {
                            "Download Playlist"
                        },
                        color = if (canStart) TextWhite else TextDim,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}
