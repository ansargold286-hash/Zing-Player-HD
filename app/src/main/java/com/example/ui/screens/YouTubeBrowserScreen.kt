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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.example.data.CapturedYouTubeStream
import com.example.data.VideoDownloadManager
import com.example.ui.ZingUiState
import com.example.ui.components.KeepScreenAwakeEffect
import com.example.ui.components.ToastPill
import com.example.ui.theme.CardDark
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

private const val YOUTUBE_MOBILE_URL = "https://m.youtube.com"

private const val YOUTUBE_VIDEO_STATE_OBSERVER_JS = """
    (function() {
        if (!window.__zingYtBridgeInstalled) {
            window.__zingYtBridgeInstalled = true;
            window.__zingLastPlayerKey = '';
            window.__zingCapturePlayerJson = function(forceReport) {
                try {
                    if (!window.ZingYouTubeBridge || !window.ZingYouTubeBridge.onPlayerResponseJson) return;
                    var href = window.location.href || '';
                    var mp = document.getElementById('movie_player') || document.querySelector('.html5-video-player');
                    var pr = (mp && typeof mp.getPlayerResponse === 'function') ? mp.getPlayerResponse() : null;
                    if (!pr && window.ytInitialPlayerResponse) {
                        pr = window.ytInitialPlayerResponse;
                    }
                    if (pr && pr.streamingData) {
                        var vid = (pr.videoDetails && pr.videoDetails.videoId) ? pr.videoDetails.videoId : href;
                        if (forceReport || window.__zingLastPlayerKey !== vid) {
                            window.__zingLastPlayerKey = vid;
                            window.ZingYouTubeBridge.onPlayerResponseJson(href, JSON.stringify(pr));
                        }
                    }
                } catch (e) {}
            };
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
            var events = ['play', 'playing', 'pause', 'ended', 'loadeddata', 'timeupdate'];
            for (var j = 0; j < events.length; j++) {
                document.addEventListener(events[j], window.__zingReportState, true);
            }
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
    initialPageUrl: String = YOUTUBE_MOBILE_URL,
    initialVideoPlaying: Boolean = false
) {
    val context = LocalContext.current
    var currentUrl by remember { mutableStateOf(initialPageUrl) }
    var currentTitle by remember { mutableStateOf("YouTube") }
    var isVideoPlaying by remember { mutableStateOf(initialVideoPlaying) }
    var pageLoadProgress by remember { mutableIntStateOf(0) }
    var showQualityDialog by remember { mutableStateOf(false) }
    var customFullscreenView by remember { mutableStateOf<View?>(null) }
    var customViewCallback by remember { mutableStateOf<WebChromeClient.CustomViewCallback?>(null) }

    val capturedPlayerJsonByVideoId = remember {
        java.util.Collections.synchronizedMap(LinkedHashMap<String, String>())
    }
    val capturedStreamsByVideoId = remember {
        java.util.Collections.synchronizedMap(LinkedHashMap<String, MutableList<CapturedYouTubeStream>>())
    }
    var latestCapturedJson by remember { mutableStateOf<String?>(null) }

    KeepScreenAwakeEffect(keepAwake = isVideoPlaying)

    val webViewHolder = remember { arrayOfNulls<WebView>(1) }

    val handleBackNavigation: () -> Unit = {
        val wv = webViewHolder[0]
        when {
            showQualityDialog -> showQualityDialog = false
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
                val vid = VideoDownloadManager.extractYouTubeVideoId(url) ?: "active"
                synchronized(capturedPlayerJsonByVideoId) {
                    capturedPlayerJsonByVideoId[vid] = json
                }
                latestCapturedJson = json
            }
        }
    }

    val showFloatingDownload = isVideoPlaying && VideoDownloadManager.isYouTubeUrl(currentUrl)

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
            // Top Chrome-style In-App YouTube Toolbar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MidnightTop)
                    .padding(horizontal = 6.dp, vertical = 6.dp),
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
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Lock,
                            contentDescription = null,
                            tint = Color(0xFF4ADE80),
                            modifier = Modifier.size(14.dp)
                        )
                        Icon(
                            imageVector = Icons.Filled.PlayCircle,
                            contentDescription = null,
                            tint = Color(0xFFFF4D4D),
                            modifier = Modifier.size(16.dp)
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
                        onClick = { webViewHolder[0]?.reload() },
                        modifier = Modifier.testTag("youtube_refresh_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = "Refresh YouTube",
                            tint = TextSlate
                        )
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
                            setLayerType(View.LAYER_TYPE_HARDWARE, null)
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
                                userAgentString =
                                    "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
                            }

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
                                        VideoDownloadManager.normalizeCapturedPlaybackUrl(reqUrl)?.let { stream ->
                                            val key = VideoDownloadManager.extractYouTubeVideoId(currentUrl) ?: "active"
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
                                    // Prevent intent:// or vnd.youtube:// from breaking WebView or kicking to external app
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
                            loadUrl(initialPageUrl)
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

                // Medium-sized Floating Side Download Button shown whenever a YouTube video is playing
                androidx.compose.animation.AnimatedVisibility(
                    visible = showFloatingDownload,
                    enter = fadeIn() + scaleIn(initialScale = 0.85f),
                    exit = fadeOut() + scaleOut(targetScale = 0.85f),
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .padding(end = 12.dp)
                ) {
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
                                webViewHolder[0]?.evaluateJavascript(
                                    "if (window.__zingCapturePlayerJson) window.__zingCapturePlayerJson(true);",
                                    null
                                )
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

        // Quality selection popup with bottom "Download" button
        if (showQualityDialog) {
            YouTubeQualityDownloadDialog(
                videoTitle = currentTitle,
                videoUrl = currentUrl,
                progress = uiState.downloaderProgress,
                statusMessage = uiState.downloaderStatusMessage,
                errorMessage = uiState.downloaderErrorMessage,
                onStartDownload = { quality ->
                    val vid = VideoDownloadManager.extractYouTubeVideoId(currentUrl)
                    val playerJson = synchronized(capturedPlayerJsonByVideoId) {
                        vid?.let { capturedPlayerJsonByVideoId[it] } ?: latestCapturedJson
                    }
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
                            currentTitle.takeIf { it.isNotBlank() && it != "YouTube" },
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
    progress: Int?,
    statusMessage: String?,
    errorMessage: String?,
    lastDownloadedTitle: String? = null,
    lastDownloadedFolderName: String? = null,
    lastDownloadedMediaUri: String? = null,
    lastDownloadedSizeBytes: Long = 0L,
    onStartDownload: (String) -> Unit,
    onPlayNow: () -> Unit = {},
    onOpenFolder: () -> Unit = {},
    onClose: () -> Unit
) {
    val context = LocalContext.current
    var selectedQuality by remember { mutableStateOf("720p") }

    val notificationPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ -> }

    val triggerDownload: () -> Unit = {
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
                Text(
                    text = "Saves directly to Movies / ${VideoDownloadManager.YOUTUBE_PUBLIC_FOLDER_NAME}",
                    color = CyanAccent,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium
                )
            }

            Text(
                text = "Select Video Quality",
                color = TextWhite,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold
            )

            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("yt_quality_grid")
            ) {
                VideoDownloadManager.QUALITY_OPTIONS.chunked(3).forEach { rowOptions ->
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        rowOptions.forEach { q ->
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
                                    .padding(horizontal = 10.dp, vertical = 8.dp)
                                    .testTag("yt_quality_$q"),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = q,
                                    color = TextWhite,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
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
                        .background(Brush.horizontalGradient(listOf(IndigoDeep, IndigoCore)))
                        .clickable(enabled = progress == null, onClick = triggerDownload)
                        .padding(horizontal = 20.dp, vertical = 10.dp)
                        .testTag("yt_confirm_download_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (progress != null) "Downloading..." else "Download",
                        color = TextWhite,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}
