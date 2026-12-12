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
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RestoreFromTrash
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import com.example.data.VideoDownloadManager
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

private const val TIKTOK_HOME_URL = "https://www.tiktok.com"
private const val TIKTOK_CHROME_MOBILE_UA =
    "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

private const val TIKTOK_VIDEO_OBSERVER_JS = """
    (function() {
        if (!window.__zingTtBridgeInstalled) {
            window.__zingTtBridgeInstalled = true;
            window.__zingTtFindVideoUrl = function() {
                try {
                    var vids = document.querySelectorAll('video');
                    for (var i = 0; i < vids.length; i++) {
                        var v = vids[i];
                        var src = v.currentSrc || v.src || '';
                        if (!src) {
                            var s = v.querySelector('source');
                            if (s) src = s.src || '';
                        }
                        if (src && (src.indexOf('http://') === 0 || src.indexOf('https://') === 0)) {
                            return src;
                        }
                    }
                    var og = document.querySelector('meta[property="og:video"], meta[property="og:video:secure_url"]');
                    if (og && og.content && og.content.indexOf('http') === 0) return og.content;
                } catch (e) {}
                return '';
            };
            window.__zingTtFindTitle = function() {
                try {
                    var desc = document.querySelector('[data-e2e="browse-video-desc"], [data-e2e="video-desc"], h1');
                    if (desc && desc.innerText && desc.innerText.trim().length >= 2) {
                        return desc.innerText.trim();
                    }
                } catch (e) {}
                return (document.title || 'TikTok').trim();
            };
            window.__zingTtReportState = function() {
                try {
                    var href = window.location.href || '';
                    var title = window.__zingTtFindTitle();
                    var streamUrl = window.__zingTtFindVideoUrl();
                    var videos = document.querySelectorAll('video');
                    var playing = false;
                    for (var i = 0; i < videos.length; i++) {
                        var v = videos[i];
                        if (!v.paused && !v.ended && (v.readyState >= 1 || v.currentTime > 0)) {
                            playing = true;
                            break;
                        }
                    }
                    if (window.ZingTikTokBridge && window.ZingTikTokBridge.onPageStateChanged) {
                        window.ZingTikTokBridge.onPageStateChanged(href, title, playing, streamUrl);
                    }
                } catch (e) {}
            };
            var events = ['play', 'playing', 'pause', 'loadeddata', 'timeupdate', 'popstate', 'hashchange'];
            for (var j = 0; j < events.length; j++) {
                document.addEventListener(events[j], window.__zingTtReportState, true);
            }
            setInterval(window.__zingTtReportState, 800);
        }
        if (window.__zingTtReportState) {
            window.__zingTtReportState();
        }
    })();
"""

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun TikTokBrowserScreen(
    uiState: ZingUiState,
    onClose: () -> Unit,
    onStartTikTokDownload: (
        pageUrl: String,
        quality: String,
        titleHint: String?,
        capturedStreamUrl: String?,
        capturedHeaders: Map<String, String>
    ) -> Unit = { _, _, _, _, _ -> },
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
    onOpenYouTube: () -> Unit = {},
    onOpenDownloader: () -> Unit = {},
    onOpenTrash: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    initialPageUrl: String = TIKTOK_HOME_URL,
    remoteUiState: RemoteControlUiState = RemoteControlUiState()
) {
    val keyboardController = LocalSoftwareKeyboardController.current
    var currentUrl by remember { mutableStateOf(initialPageUrl) }
    var currentTitle by remember { mutableStateOf("TikTok") }
    var isVideoPlaying by remember { mutableStateOf(false) }
    var pageLoadProgress by remember { mutableIntStateOf(0) }
    var showQualityDialog by remember { mutableStateOf(false) }
    var isSearchActive by remember { mutableStateOf(false) }
    var searchQueryText by remember { mutableStateOf("") }
    var menuExpanded by remember { mutableStateOf(false) }
    var customFullscreenView by remember { mutableStateOf<View?>(null) }
    var customViewCallback by remember { mutableStateOf<WebChromeClient.CustomViewCallback?>(null) }

    val capturedStreamsByPage = remember {
        java.util.Collections.synchronizedMap(LinkedHashMap<String, String>())
    }
    var latestCapturedStreamUrl by remember { mutableStateOf<String?>(null) }

    KeepScreenAwakeEffect(keepAwake = isVideoPlaying)

    val webViewHolder = remember { arrayOfNulls<WebView>(1) }

    androidx.compose.runtime.LaunchedEffect(remoteUiState.browserScrollTrigger) {
        if (remoteUiState.browserScrollTrigger > 0 && remoteUiState.browserScrollSignal != 0) {
            webViewHolder[0]?.scrollBy(0, remoteUiState.browserScrollSignal * 420)
        }
    }

    val submitSearchOrUrl: () -> Unit = {
        val raw = searchQueryText.trim()
        if (raw.isNotEmpty()) {
            val targetUrl = when {
                raw.startsWith("http://", ignoreCase = true) ||
                    raw.startsWith("https://", ignoreCase = true) -> raw
                raw.contains("tiktok.com", ignoreCase = true) -> "https://$raw"
                else -> {
                    val encoded = runCatching { URLEncoder.encode(raw, "UTF-8") }.getOrDefault(raw)
                    "$TIKTOK_HOME_URL/search?q=$encoded"
                }
            }
            isSearchActive = false
            keyboardController?.hide()
            currentUrl = targetUrl
            webViewHolder[0]?.loadUrl(targetUrl)
        }
    }

    val handleBackNavigation: () -> Unit = {
        val wv = webViewHolder[0]
        when {
            uiState.showDownloadsDialog -> onCloseDownloads()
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
                removeJavascriptInterface("ZingTikTokBridge")
                destroy()
            }
            webViewHolder[0] = null
        }
    }

    val bridge = remember {
        object {
            @JavascriptInterface
            fun onPageStateChanged(url: String, title: String, playing: Boolean, streamUrl: String) {
                webViewHolder[0]?.post {
                    if (url.isNotBlank()) currentUrl = url
                    if (title.isNotBlank()) {
                        currentTitle = title.replace(Regex("""\s*\|\s*TikTok$""", RegexOption.IGNORE_CASE), "")
                            .trim()
                            .ifBlank { "TikTok" }
                    }
                    isVideoPlaying = playing
                    if (streamUrl.isNotBlank() && VideoDownloadManager.isValidHttpUrl(streamUrl)) {
                        val pageKey = currentUrl.ifBlank { "active" }
                        synchronized(capturedStreamsByPage) {
                            capturedStreamsByPage[pageKey] = streamUrl
                        }
                        latestCapturedStreamUrl = streamUrl
                    }
                }
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBase)
            .testTag("tiktok_browser_root")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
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
                        modifier = Modifier.testTag("tiktok_back_button")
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
                            .testTag("tiktok_url_pill"),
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
                            imageVector = Icons.Filled.MusicNote,
                            contentDescription = null,
                            tint = CyanAccent,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = currentTitle.ifBlank { "TikTok" },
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
                        modifier = Modifier.testTag("tiktok_search_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Search,
                            contentDescription = "Search TikTok",
                            tint = if (isSearchActive) CyanAccent else TextWhite
                        )
                    }

                    val activeCount = uiState.activeDownloads.size
                    Box(contentAlignment = Alignment.TopEnd) {
                        IconButton(
                            onClick = onOpenDownloads,
                            modifier = Modifier.testTag("tiktok_downloads_button")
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
                                    .testTag("tiktok_downloads_badge"),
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
                            modifier = Modifier.testTag("tiktok_menu_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Menu,
                                contentDescription = "TikTok Menu",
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
                                    modifier = Modifier.testTag("tiktok_menu_refresh")
                                )
                                DropdownMenuItem(
                                    text = { Text("YouTube", color = TextWhite) },
                                    leadingIcon = { Icon(Icons.Filled.PlayCircle, contentDescription = null, tint = Color(0xFFFF4D4D)) },
                                    onClick = {
                                        menuExpanded = false
                                        onOpenYouTube()
                                    },
                                    modifier = Modifier.testTag("tiktok_menu_youtube")
                                )
                                DropdownMenuItem(
                                    text = { Text("Video Downloader", color = TextWhite) },
                                    leadingIcon = { Icon(Icons.Filled.Download, contentDescription = null, tint = VioletBright) },
                                    onClick = {
                                        menuExpanded = false
                                        onOpenDownloader()
                                    },
                                    modifier = Modifier.testTag("tiktok_menu_downloader")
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
                                    modifier = Modifier.testTag("tiktok_menu_trash")
                                )
                                DropdownMenuItem(
                                    text = { Text("Player Settings", color = TextWhite) },
                                    leadingIcon = { Icon(Icons.Filled.Settings, contentDescription = null, tint = VioletBright) },
                                    onClick = {
                                        menuExpanded = false
                                        onOpenSettings()
                                    },
                                    modifier = Modifier.testTag("tiktok_menu_settings")
                                )
                            }
                        }
                    }

                    IconButton(
                        onClick = onClose,
                        modifier = Modifier.testTag("tiktok_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Close TikTok",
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
                                .testTag("tiktok_search_input"),
                            decorationBox = { inner ->
                                Box {
                                    if (searchQueryText.isEmpty()) {
                                        Text(
                                            text = "Search TikTok or paste link...",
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
                                .testTag("tiktok_search_submit")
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
                    color = CyanAccent,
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
                                userAgentString = TIKTOK_CHROME_MOBILE_UA
                            }

                            val cookieManager = CookieManager.getInstance()
                            cookieManager.setAcceptCookie(true)
                            cookieManager.setAcceptThirdPartyCookies(this, true)

                            addJavascriptInterface(bridge, "ZingTikTokBridge")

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
                                    }
                                    view?.evaluateJavascript(TIKTOK_VIDEO_OBSERVER_JS, null)
                                }

                                override fun onPageFinished(view: WebView?, url: String?) {
                                    if (!url.isNullOrBlank()) {
                                        currentUrl = url
                                    }
                                    view?.evaluateJavascript(TIKTOK_VIDEO_OBSERVER_JS, null)
                                }

                                override fun shouldInterceptRequest(
                                    view: WebView?,
                                    request: WebResourceRequest?
                                ): WebResourceResponse? {
                                    val reqUrl = request?.url?.toString()
                                    if (!reqUrl.isNullOrBlank() && isLikelyTikTokMediaStreamUrl(reqUrl)) {
                                        val key = currentUrl.ifBlank { "active" }
                                        synchronized(capturedStreamsByPage) {
                                            capturedStreamsByPage[key] = reqUrl
                                        }
                                        latestCapturedStreamUrl = reqUrl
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
                            loadUrl(initialPageUrl)
                        }
                    },
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("tiktok_webview")
                )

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

                // Permanent floating right-side Download button on TikTok
                androidx.compose.animation.AnimatedVisibility(
                    visible = !showQualityDialog && !uiState.showDownloadsDialog,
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
                                    "(function(){ if (window.__zingTtReportState) window.__zingTtReportState(); })();",
                                    null
                                )
                                showQualityDialog = true
                            }
                            .padding(horizontal = 14.dp, vertical = 10.dp)
                            .testTag("tiktok_floating_download_button"),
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
                                contentDescription = "Download TikTok video",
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

        if (showQualityDialog) {
            val capturedForPage = synchronized(capturedStreamsByPage) {
                capturedStreamsByPage[currentUrl] ?: latestCapturedStreamUrl
            }
            TikTokQualityDownloadDialog(
                videoTitle = currentTitle,
                videoUrl = currentUrl,
                customDownloadDisplayPath = uiState.preferences.customDownloadDisplayPath,
                activeDownloadsCount = uiState.activeDownloads.size,
                onStartDownload = { quality ->
                    val cookies = runCatching {
                        CookieManager.getInstance().getCookie(currentUrl).orEmpty()
                    }.getOrDefault("")
                    val headers = buildMap {
                        put("User-Agent", TIKTOK_CHROME_MOBILE_UA)
                        put("Referer", currentUrl.ifBlank { TIKTOK_HOME_URL })
                        if (cookies.isNotBlank()) put("Cookie", cookies)
                    }
                    onStartTikTokDownload(
                        currentUrl,
                        quality,
                        currentTitle.takeIf { it.isNotBlank() && it != "TikTok" },
                        capturedForPage,
                        headers
                    )
                    showQualityDialog = false
                },
                onOpenDownloads = {
                    showQualityDialog = false
                    onOpenDownloads()
                },
                onClose = { showQualityDialog = false }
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

private fun isLikelyTikTokMediaStreamUrl(rawUrl: String): Boolean {
    val lower = rawUrl.lowercase()
    val path = lower.substringBefore('?')
    if (path.endsWith(".js") || path.endsWith(".css") || path.endsWith(".png") ||
        path.endsWith(".jpg") || path.endsWith(".jpeg") || path.endsWith(".webp") ||
        path.endsWith(".svg") || path.endsWith(".woff2")
    ) {
        return false
    }
    return path.endsWith(".mp4") ||
        lower.contains("/video/tos/") ||
        lower.contains("mime_type=video_mp4") ||
        ((lower.contains("tiktokcdn") || lower.contains("byteoversea") || lower.contains("muscdn")) &&
            (lower.contains("video") || lower.contains("play")))
}

@Composable
private fun TikTokQualityDownloadDialog(
    videoTitle: String,
    videoUrl: String,
    customDownloadDisplayPath: String?,
    activeDownloadsCount: Int,
    onStartDownload: (String) -> Unit,
    onOpenDownloads: () -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    var selectedQuality by remember { mutableStateOf("720p") }
    val qualityOptions = remember { listOf("480p", "720p", "1080p", "MP3") }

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
            .testTag("tiktok_quality_dialog"),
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
                .widthIn(max = 390.dp)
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
                        text = "Download TikTok Video",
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

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(CardSlate)
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = videoTitle.ifBlank { "TikTok Video" },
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
                val defaultTikTokDir = if (VideoDownloadManager.isMp3Quality(selectedQuality)) {
                    "Music / ${VideoDownloadManager.PUBLIC_FOLDER_NAME}"
                } else {
                    "Movies / ${VideoDownloadManager.PUBLIC_FOLDER_NAME}"
                }
                Text(
                    text = if (!customDownloadDisplayPath.isNullOrBlank()) {
                        "Saves to $customDownloadDisplayPath"
                    } else {
                        "Saves to $defaultTikTokDir"
                    },
                    color = CyanAccent,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium
                )
            }

            Text(
                text = "Quality",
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
                            .padding(horizontal = 10.dp, vertical = 8.dp)
                            .testTag("tiktok_quality_$q"),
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
                            .testTag("tiktok_open_queue_button"),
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
                            .background(Brush.horizontalGradient(listOf(IndigoDeep, IndigoCore)))
                            .clickable(onClick = triggerDownload)
                            .padding(horizontal = 20.dp, vertical = 10.dp)
                            .testTag("tiktok_confirm_download_button"),
                        contentAlignment = Alignment.Center
                    ) {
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
}
