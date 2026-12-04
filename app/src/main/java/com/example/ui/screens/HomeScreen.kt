package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PermMedia
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.BuildConfig
import com.example.R
import com.example.data.GitHubReleaseInfo
import com.example.model.AspectMode
import com.example.model.BottomNavTab
import com.example.model.HomeCategory
import com.example.model.MediaAccessState
import com.example.model.VideoItem
import com.example.ui.UpdateDownloadState
import com.example.ui.ZingUiState
import com.example.ui.components.HdBadge
import com.example.ui.components.ToastPill
import com.example.ui.components.VideoGridCard
import com.example.ui.components.VideoThumbnailView
import com.example.ui.components.ZingBottomNavBar
import com.example.ui.components.ZingLogoMark
import com.example.ui.theme.BannerBlue
import com.example.ui.theme.BannerNavy
import com.example.ui.theme.BannerViolet
import com.example.ui.theme.CardDark
import com.example.ui.theme.CardElevated
import com.example.ui.theme.CardSlate
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.ErrorCoral
import com.example.ui.theme.GoldHdLight
import com.example.ui.theme.IndigoCore
import com.example.ui.theme.IndigoDeep
import com.example.ui.theme.IndigoMid
import com.example.ui.theme.MidnightTop
import com.example.ui.theme.ObsidianBase
import com.example.ui.theme.OutfitFontFamily
import com.example.ui.theme.PlusJakartaFontFamily
import com.example.ui.theme.RoyalBlue
import com.example.ui.theme.SubtleStroke
import com.example.ui.theme.TextDim
import com.example.ui.theme.TextSlate
import com.example.ui.theme.TextWhite
import com.example.ui.theme.VioletBright
import com.example.ui.theme.VioletStroke

@Composable
fun HomeScreen(
    uiState: ZingUiState,
    onToggleSearch: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onUrlInputChange: (String) -> Unit,
    onPlayUrl: () -> Unit,
    onGalleryVideosPicked: (List<Uri>) -> Unit,
    onFolderPermissionResult: (Uri?) -> Unit,
    onRescanFolders: () -> Unit,
    onSelectCategory: (HomeCategory) -> Unit,
    onSelectBottomTab: (BottomNavTab) -> Unit,
    onOpenVideo: (VideoItem) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onTogglePlaylist: (String) -> Unit,
    onSetDefaultAspect: (AspectMode) -> Unit,
    onSetDefaultSpeed: (Float) -> Unit,
    onSetAutoPlayNext: (Boolean) -> Unit,
    onSetHwDecoder: (Boolean) -> Unit,
    onSetSubtitlesDefault: (Boolean) -> Unit,
    onSetGithubRepoSlug: (String) -> Unit,
    onSetAutoCheckUpdates: (Boolean) -> Unit,
    onCheckForUpdates: (String?) -> Unit,
    onStartUpdateDownload: () -> Unit,
    onDismissUpdatePopup: () -> Unit,
    onShowToast: (String) -> Unit
) {
    BackHandler(enabled = uiState.activeBottomTab != BottomNavTab.HOME || uiState.activeCategory != HomeCategory.HOME || uiState.isSearchOpen) {
        when {
            uiState.isSearchOpen -> onToggleSearch()
            uiState.activeBottomTab != BottomNavTab.HOME -> onSelectBottomTab(BottomNavTab.HOME)
            uiState.activeCategory != HomeCategory.HOME -> onSelectCategory(HomeCategory.HOME)
        }
    }

    val galleryMultiPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia()
    ) { uris ->
        if (uris.isNotEmpty()) {
            onGalleryVideosPicked(uris)
        }
    }

    val folderAccessLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        onFolderPermissionResult(treeUri)
    }

    val launchGalleryPicker = {
        galleryMultiPickerLauncher.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
        )
    }

    val launchFolderPermission = {
        folderAccessLauncher.launch(null)
    }

    val backgroundBrush = Brush.verticalGradient(
        colors = listOf(MidnightTop, IndigoMid, ObsidianBase)
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(backgroundBrush)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
        ) {
            HomeTopBar(
                onToggleSearch = onToggleSearch,
                onPickFile = launchGalleryPicker,
                onRequestFolderAccess = launchFolderPermission,
                onRescanFolders = onRescanFolders,
                onPlayFeatured = {
                    uiState.videos.firstOrNull()?.let(onOpenVideo)
                },
                onShowInfo = { onShowToast("Zing Player HD • Auto 9:16 & 16:9 Ready") }
            )

            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.TopCenter
            ) {
                val columns = if (maxWidth >= 600.dp) 4 else 3
                val contentWidthMod = Modifier
                    .widthIn(max = 900.dp)
                    .fillMaxSize()

                when (uiState.activeBottomTab) {
                    BottomNavTab.HOME -> {
                        HomeLibraryContent(
                            uiState = uiState,
                            columns = columns,
                            onSearchQueryChange = onSearchQueryChange,
                            onUrlInputChange = onUrlInputChange,
                            onPlayUrl = onPlayUrl,
                            onPickGallery = launchGalleryPicker,
                            onRequestFolderAccess = launchFolderPermission,
                            onRescanFolders = onRescanFolders,
                            onSelectCategory = onSelectCategory,
                            onOpenVideo = onOpenVideo,
                            onToggleFavorite = onToggleFavorite,
                            onTogglePlaylist = onTogglePlaylist,
                            onOpenSettingsTab = { onSelectBottomTab(BottomNavTab.SETTINGS) },
                            modifier = contentWidthMod
                        )
                    }
                    BottomNavTab.PLAYLIST -> {
                        PlaylistContent(
                            uiState = uiState,
                            onOpenVideo = onOpenVideo,
                            onTogglePlaylist = onTogglePlaylist,
                            modifier = contentWidthMod
                        )
                    }
                    BottomNavTab.FAVORITES -> {
                        FavoritesContent(
                            uiState = uiState,
                            columns = columns,
                            onOpenVideo = onOpenVideo,
                            onToggleFavorite = onToggleFavorite,
                            onTogglePlaylist = onTogglePlaylist,
                            modifier = contentWidthMod
                        )
                    }
                    BottomNavTab.SETTINGS -> {
                        SettingsContent(
                            uiState = uiState,
                            onSetDefaultAspect = onSetDefaultAspect,
                            onSetDefaultSpeed = onSetDefaultSpeed,
                            onSetAutoPlayNext = onSetAutoPlayNext,
                            onSetHwDecoder = onSetHwDecoder,
                            onSetSubtitlesDefault = onSetSubtitlesDefault,
                            onSetGithubRepoSlug = onSetGithubRepoSlug,
                            onSetAutoCheckUpdates = onSetAutoCheckUpdates,
                            onCheckForUpdates = onCheckForUpdates,
                            modifier = contentWidthMod
                        )
                    }
                }
            }

            ZingBottomNavBar(
                activeTab = uiState.activeBottomTab,
                onSelectTab = onSelectBottomTab
            )
        }

        // Small "App Update" popup when GitHub release is available
        val availableRelease = uiState.availableUpdate
        AnimatedVisibility(
            visible = uiState.updatePopupVisible && availableRelease != null,
            enter = fadeIn() + slideInVertically { it / 2 },
            exit = fadeOut() + slideOutVertically { it / 2 },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = 16.dp)
                .padding(bottom = 86.dp)
        ) {
            if (availableRelease != null) {
                AppUpdatePopupCard(
                    release = availableRelease,
                    downloadState = uiState.updateDownloadState,
                    onTapDownload = onStartUpdateDownload,
                    onDismiss = onDismissUpdatePopup
                )
            }
        }

        ToastPill(
            message = uiState.toastMessage,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 84.dp)
        )
    }
}

@Composable
private fun AppUpdatePopupCard(
    release: GitHubReleaseInfo,
    downloadState: UpdateDownloadState,
    onTapDownload: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current

    Column(
        modifier = Modifier
            .widthIn(max = 360.dp)
            .fillMaxWidth()
            .shadow(16.dp, RoundedCornerShape(16.dp))
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xF513162B))
            .border(1.dp, CyanAccent.copy(alpha = 0.55f), RoundedCornerShape(16.dp))
            .clickable(enabled = downloadState is UpdateDownloadState.Idle, onClick = onTapDownload)
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .testTag("app_update_popup"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(IndigoCore.copy(alpha = 0.25f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.SystemUpdate,
                        contentDescription = null,
                        tint = CyanAccent,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Column {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "App Update",
                            color = TextWhite,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(GoldHdLight)
                                .padding(horizontal = 5.dp, vertical = 1.dp)
                        ) {
                            Text(
                                text = release.tagName,
                                color = Color(0xFF130E26),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    }
                    Text(
                        text = when (downloadState) {
                            is UpdateDownloadState.Idle -> "Tap to download new GitHub release"
                            is UpdateDownloadState.Downloading -> "Downloading update... ${downloadState.progress}%"
                            is UpdateDownloadState.ReadyToInstall -> "Update ready • Tap Install to continue"
                        },
                        color = TextSlate,
                        fontSize = 11.5.sp
                    )
                }
            }

            IconButton(
                onClick = onDismiss,
                modifier = Modifier.size(28.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = "Dismiss update",
                    tint = TextSlate,
                    modifier = Modifier.size(16.dp)
                )
            }
        }

        when (downloadState) {
            is UpdateDownloadState.Idle -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(Brush.horizontalGradient(listOf(IndigoDeep, IndigoCore)))
                            .clickable(onClick = onTapDownload)
                            .padding(horizontal = 14.dp, vertical = 7.dp)
                            .testTag("app_update_download_button")
                    ) {
                        Text("Download Update", color = TextWhite, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
            is UpdateDownloadState.Downloading -> {
                LinearProgressIndicator(
                    progress = { (downloadState.progress / 100f).coerceIn(0f, 1f) },
                    color = CyanAccent,
                    trackColor = CardDark,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(999.dp))
                )
            }
            is UpdateDownloadState.ReadyToInstall -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(Brush.horizontalGradient(listOf(Color(0xFF0284C7), IndigoCore)))
                            .clickable {
                                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(release.htmlUrl)).apply {
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                }
                                runCatching { context.startActivity(intent) }
                            }
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                            .testTag("app_update_install_button")
                    ) {
                        Text("Install", color = TextWhite, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeTopBar(
    onToggleSearch: () -> Unit,
    onPickFile: () -> Unit,
    onRequestFolderAccess: () -> Unit,
    onRescanFolders: () -> Unit,
    onPlayFeatured: () -> Unit,
    onShowInfo: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ZingLogoMark(size = 28.dp)
            Text(
                text = stringResource(R.string.brand_zing_player),
                fontFamily = OutfitFontFamily,
                fontWeight = FontWeight.Black,
                fontStyle = FontStyle.Italic,
                fontSize = 21.sp,
                color = TextWhite,
                letterSpacing = (-0.4).sp
            )
            HdBadge()
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(
                onClick = onToggleSearch,
                modifier = Modifier.testTag("home_search_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.Search,
                    contentDescription = stringResource(R.string.cd_search),
                    tint = TextWhite
                )
            }

            Box {
                IconButton(
                    onClick = { menuExpanded = true },
                    modifier = Modifier.testTag("home_menu_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.MoreVert,
                        contentDescription = stringResource(R.string.cd_menu),
                        tint = TextWhite
                    )
                }

                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                    containerColor = CardElevated
                ) {
                    DropdownMenuItem(
                        text = { Text("Pick Gallery Videos", color = TextWhite) },
                        leadingIcon = { Icon(Icons.Filled.PermMedia, contentDescription = null, tint = CyanAccent) },
                        onClick = {
                            menuExpanded = false
                            onPickFile()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Grant Folder Access", color = TextWhite) },
                        leadingIcon = { Icon(Icons.Filled.CreateNewFolder, contentDescription = null, tint = VioletBright) },
                        onClick = {
                            menuExpanded = false
                            onRequestFolderAccess()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Rescan Device Folders", color = TextWhite) },
                        leadingIcon = { Icon(Icons.Filled.Refresh, contentDescription = null, tint = TextSlate) },
                        onClick = {
                            menuExpanded = false
                            onRescanFolders()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Play Featured Video", color = TextWhite) },
                        leadingIcon = { Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = GoldHdLight) },
                        onClick = {
                            menuExpanded = false
                            onPlayFeatured()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Decoder Status", color = TextWhite) },
                        leadingIcon = { Icon(Icons.Filled.Movie, contentDescription = null, tint = TextSlate) },
                        onClick = {
                            menuExpanded = false
                            onShowInfo()
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun HomeLibraryContent(
    uiState: ZingUiState,
    columns: Int,
    onSearchQueryChange: (String) -> Unit,
    onUrlInputChange: (String) -> Unit,
    onPlayUrl: () -> Unit,
    onPickGallery: () -> Unit,
    onRequestFolderAccess: () -> Unit,
    onRescanFolders: () -> Unit,
    onSelectCategory: (HomeCategory) -> Unit,
    onOpenVideo: (VideoItem) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onTogglePlaylist: (String) -> Unit,
    onOpenSettingsTab: () -> Unit,
    modifier: Modifier = Modifier
) {
    val query = uiState.searchQuery.trim().lowercase()
    val filteredAll = remember(uiState.videos, query) {
        if (query.isEmpty()) uiState.videos
        else uiState.videos.filter {
            it.title.lowercase().contains(query) || it.folderName.lowercase().contains(query)
        }
    }
    val deviceVideos = remember(filteredAll) {
        filteredAll.filter { it.isDeviceVideo }
    }
    val recentCatalogVideos = remember(filteredAll) {
        filteredAll.filter { !it.isDeviceVideo && it.isRecent }
    }
    val remainingCatalogVideos = remember(filteredAll) {
        filteredAll.filter { !it.isDeviceVideo && !it.isRecent }
    }

    Column(modifier = modifier) {
        // Search + URL / File Utility Box
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp)
                .padding(bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            AnimatedVisibility(visible = uiState.isSearchOpen) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF12152B))
                        .border(1.dp, VioletStroke, RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Filled.Search,
                        contentDescription = null,
                        tint = TextDim,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Box(modifier = Modifier.weight(1f)) {
                        if (uiState.searchQuery.isEmpty()) {
                            Text(
                                text = stringResource(R.string.search_hint),
                                color = TextDim,
                                fontSize = 12.sp
                            )
                        }
                        BasicTextField(
                            value = uiState.searchQuery,
                            onValueChange = onSearchQueryChange,
                            singleLine = true,
                            textStyle = TextStyle(
                                color = TextWhite,
                                fontSize = 12.5.sp,
                                fontFamily = PlusJakartaFontFamily
                            ),
                            cursorBrush = SolidColor(CyanAccent),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("search_input")
                        )
                    }
                    if (uiState.searchQuery.isNotEmpty()) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Clear search",
                            tint = TextSlate,
                            modifier = Modifier
                                .size(18.dp)
                                .clickable { onSearchQueryChange("") }
                        )
                    }
                }
            }

            // Stream URL + Pick Gallery File Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xE612152C))
                    .border(1.dp, Color(0x40818CF8), RoundedCornerShape(12.dp))
                    .padding(start = 10.dp, end = 6.dp, top = 5.dp, bottom = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    if (uiState.urlInput.isEmpty()) {
                        Text(
                            text = stringResource(R.string.url_hint),
                            color = TextDim,
                            fontSize = 11.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    BasicTextField(
                        value = uiState.urlInput,
                        onValueChange = onUrlInputChange,
                        singleLine = true,
                        textStyle = TextStyle(
                            color = TextSlate,
                            fontSize = 11.5.sp,
                            fontFamily = PlusJakartaFontFamily
                        ),
                        cursorBrush = SolidColor(CyanAccent),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                        keyboardActions = KeyboardActions(onGo = { onPlayUrl() }),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("url_input")
                    )
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(
                            Brush.horizontalGradient(
                                listOf(Color(0xFF6D28D9), IndigoCore, Color(0xFF0284C7))
                            )
                        )
                        .clickable(onClick = onPlayUrl)
                        .padding(horizontal = 12.dp, vertical = 7.dp)
                        .testTag("play_url_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = stringResource(R.string.action_play),
                        color = TextWhite,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(CardElevated)
                        .border(1.dp, SubtleStroke, RoundedCornerShape(8.dp))
                        .clickable(onClick = onPickGallery)
                        .padding(horizontal = 10.dp, vertical = 7.dp)
                        .testTag("pick_file_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = stringResource(R.string.action_file),
                        color = TextSlate,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        // Category Tabs: Home | Videos | Folders | More
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp)
                .padding(bottom = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            HomeCategory.entries.forEach { category ->
                val active = category == uiState.activeCategory
                val pillModifier = if (active) {
                    Modifier
                        .shadow(10.dp, RoundedCornerShape(12.dp), ambientColor = IndigoCore, spotColor = IndigoCore)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Brush.horizontalGradient(listOf(IndigoDeep, IndigoCore, RoyalBlue)))
                        .border(1.dp, Color(0x73A5B4FC), RoundedCornerShape(12.dp))
                } else {
                    Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(CardSlate)
                        .border(1.dp, SubtleStroke, RoundedCornerShape(12.dp))
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .then(pillModifier)
                        .clickable { onSelectCategory(category) }
                        .padding(vertical = 8.dp)
                        .testTag("category_${category.name.lowercase()}"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = category.label,
                        color = if (active) TextWhite else TextSlate,
                        fontSize = 12.sp,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.SemiBold
                    )
                }
            }
        }

        // Scrollable Body
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, bottom = 18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            when (uiState.activeCategory) {
                HomeCategory.HOME -> {
                    if (query.isEmpty()) {
                        item {
                            HeroPromoBanner(
                                onClick = {
                                    uiState.videos.firstOrNull()?.let(onOpenVideo)
                                }
                            )
                        }
                    }

                    // Device Videos & Gallery Section
                    item {
                        SectionHeader(
                            title = stringResource(R.string.section_device_videos),
                            actionText = stringResource(R.string.action_gallery),
                            onActionClick = onPickGallery
                        )
                    }
                    item {
                        DeviceGalleryAccessCard(
                            accessState = uiState.mediaAccessState,
                            isScanning = uiState.isScanningDeviceMedia,
                            deviceVideoCount = deviceVideos.size,
                            onRequestFolderAccess = onRequestFolderAccess,
                            onPickGallery = onPickGallery,
                            onRescan = onRescanFolders
                        )
                    }
                    if (deviceVideos.isNotEmpty()) {
                        item {
                            VideoGridBlock(
                                videos = deviceVideos,
                                columns = columns,
                                favoriteIds = uiState.preferences.favoriteIds,
                                playlistIds = uiState.preferences.playlistIds,
                                onOpenVideo = onOpenVideo,
                                onToggleFavorite = onToggleFavorite,
                                onTogglePlaylist = onTogglePlaylist
                            )
                        }
                    }

                    if (recentCatalogVideos.isNotEmpty()) {
                        item {
                            SectionHeader(
                                title = if (query.isNotEmpty()) "Matching Videos" else stringResource(R.string.section_recently_added),
                                actionText = stringResource(R.string.action_see_all),
                                onActionClick = { onSelectCategory(HomeCategory.VIDEOS) }
                            )
                        }
                        item {
                            VideoGridBlock(
                                videos = recentCatalogVideos,
                                columns = columns,
                                favoriteIds = uiState.preferences.favoriteIds,
                                playlistIds = uiState.preferences.playlistIds,
                                onOpenVideo = onOpenVideo,
                                onToggleFavorite = onToggleFavorite,
                                onTogglePlaylist = onTogglePlaylist
                            )
                        }
                    }

                    if (remainingCatalogVideos.isNotEmpty()) {
                        item {
                            SectionHeader(
                                title = stringResource(R.string.section_all_videos),
                                actionText = stringResource(R.string.action_see_all),
                                onActionClick = { onSelectCategory(HomeCategory.VIDEOS) }
                            )
                        }
                        item {
                            VideoGridBlock(
                                videos = remainingCatalogVideos,
                                columns = columns,
                                favoriteIds = uiState.preferences.favoriteIds,
                                playlistIds = uiState.preferences.playlistIds,
                                onOpenVideo = onOpenVideo,
                                onToggleFavorite = onToggleFavorite,
                                onTogglePlaylist = onTogglePlaylist
                            )
                        }
                    }

                    if (filteredAll.isEmpty()) {
                        item {
                            EmptyStateCard(
                                title = stringResource(R.string.empty_search),
                                subtitle = "Try another filename or pick a video from your Gallery"
                            )
                        }
                    }
                }

                HomeCategory.VIDEOS -> {
                    item {
                        DeviceGalleryAccessCard(
                            accessState = uiState.mediaAccessState,
                            isScanning = uiState.isScanningDeviceMedia,
                            deviceVideoCount = deviceVideos.size,
                            onRequestFolderAccess = onRequestFolderAccess,
                            onPickGallery = onPickGallery,
                            onRescan = onRescanFolders
                        )
                    }
                    item {
                        SectionHeader(
                            title = "All Videos (${filteredAll.size})",
                            actionText = stringResource(R.string.action_gallery),
                            onActionClick = onPickGallery
                        )
                    }
                    if (filteredAll.isEmpty()) {
                        item {
                            EmptyStateCard(
                                title = stringResource(R.string.empty_search),
                                subtitle = "Clear your search filter or open a local video"
                            )
                        }
                    } else {
                        item {
                            VideoGridBlock(
                                videos = filteredAll,
                                columns = columns,
                                favoriteIds = uiState.preferences.favoriteIds,
                                playlistIds = uiState.preferences.playlistIds,
                                onOpenVideo = onOpenVideo,
                                onToggleFavorite = onToggleFavorite,
                                onTogglePlaylist = onTogglePlaylist
                            )
                        }
                    }
                }

                HomeCategory.FOLDERS -> {
                    item {
                        DeviceGalleryAccessCard(
                            accessState = uiState.mediaAccessState,
                            isScanning = uiState.isScanningDeviceMedia,
                            deviceVideoCount = deviceVideos.size,
                            onRequestFolderAccess = onRequestFolderAccess,
                            onPickGallery = onPickGallery,
                            onRescan = onRescanFolders
                        )
                    }
                    val grouped = filteredAll.groupBy { it.folderName }
                    grouped.forEach { (folder, items) ->
                        item(key = "folder_hdr_$folder") {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.padding(top = 4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Folder,
                                    contentDescription = null,
                                    tint = CyanAccent,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "$folder (${items.size})",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = TextWhite
                                )
                            }
                        }
                        item(key = "folder_grid_$folder") {
                            VideoGridBlock(
                                videos = items,
                                columns = columns,
                                favoriteIds = uiState.preferences.favoriteIds,
                                playlistIds = uiState.preferences.playlistIds,
                                onOpenVideo = onOpenVideo,
                                onToggleFavorite = onToggleFavorite,
                                onTogglePlaylist = onTogglePlaylist
                            )
                        }
                    }
                }

                HomeCategory.MORE -> {
                    item {
                        MoreToolsSection(
                            onPickFile = onPickGallery,
                            onRequestFolderAccess = onRequestFolderAccess,
                            onPlayUrl = onPlayUrl,
                            onOpenSettings = onOpenSettingsTab
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DeviceGalleryAccessCard(
    accessState: MediaAccessState,
    isScanning: Boolean,
    deviceVideoCount: Int,
    onRequestFolderAccess: () -> Unit,
    onPickGallery: () -> Unit,
    onRescan: () -> Unit
) {
    val borderColor = when (accessState) {
        MediaAccessState.GRANTED -> Color(0x4D22D3EE)
        MediaAccessState.DENIED -> Color(0x66FB7185)
        MediaAccessState.NOT_GRANTED -> VioletStroke
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(CardSlate)
            .border(1.dp, borderColor, RoundedCornerShape(14.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                if (isScanning) {
                    CircularProgressIndicator(
                        color = CyanAccent,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(18.dp)
                    )
                } else {
                    Icon(
                        imageVector = when (accessState) {
                            MediaAccessState.GRANTED -> Icons.Filled.CheckCircle
                            MediaAccessState.DENIED -> Icons.Filled.WarningAmber
                            MediaAccessState.NOT_GRANTED -> Icons.Filled.PermMedia
                        },
                        contentDescription = null,
                        tint = when (accessState) {
                            MediaAccessState.GRANTED -> CyanAccent
                            MediaAccessState.DENIED -> ErrorCoral
                            MediaAccessState.NOT_GRANTED -> VioletBright
                        },
                        modifier = Modifier.size(20.dp)
                    )
                }

                Column {
                    Text(
                        text = when (accessState) {
                            MediaAccessState.GRANTED -> "Gallery & Folder Access Granted ($deviceVideoCount)"
                            MediaAccessState.DENIED -> "Folder Access Cancelled / Denied"
                            MediaAccessState.NOT_GRANTED -> "Load Mobile Gallery & Device Videos"
                        },
                        color = TextWhite,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = when (accessState) {
                            MediaAccessState.GRANTED -> "Device videos loaded and ready for HD playback"
                            MediaAccessState.DENIED -> "Tap Retry for folder permission or use Gallery Picker"
                            MediaAccessState.NOT_GRANTED -> "Grant folder permission (Movies/DCIM) or pick from Gallery"
                        },
                        color = TextSlate,
                        fontSize = 11.sp,
                        lineHeight = 14.sp
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(10.dp))
                    .background(
                        Brush.horizontalGradient(
                            listOf(IndigoDeep, IndigoCore, RoyalBlue)
                        )
                    )
                    .clickable(onClick = onRequestFolderAccess)
                    .padding(horizontal = 10.dp, vertical = 8.dp)
                    .testTag("grant_folder_access_button"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = when (accessState) {
                        MediaAccessState.NOT_GRANTED -> stringResource(R.string.action_grant_access)
                        MediaAccessState.DENIED -> stringResource(R.string.action_retry)
                        MediaAccessState.GRANTED -> stringResource(R.string.action_add_folder)
                    },
                    color = TextWhite,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(10.dp))
                    .background(CardElevated)
                    .border(1.dp, SubtleStroke, RoundedCornerShape(10.dp))
                    .clickable(onClick = onPickGallery)
                    .padding(horizontal = 10.dp, vertical = 8.dp)
                    .testTag("gallery_picker_button"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(R.string.action_gallery),
                    color = TextWhite,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            if (accessState == MediaAccessState.GRANTED) {
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(10.dp))
                        .background(CardDark)
                        .border(1.dp, SubtleStroke, RoundedCornerShape(10.dp))
                        .clickable(onClick = onRescan)
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                        .testTag("rescan_folders_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = stringResource(R.string.action_rescan),
                        color = CyanAccent,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@Composable
private fun HeroPromoBanner(onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(118.dp)
            .shadow(14.dp, RoundedCornerShape(16.dp), ambientColor = BannerBlue, spotColor = BannerBlue)
            .clip(RoundedCornerShape(16.dp))
            .border(1.dp, Color(0x5938BDF8), RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .testTag("hero_promo_banner")
    ) {
        Image(
            painter = painterResource(id = R.drawable.img_hero_banner),
            contentDescription = stringResource(R.string.brand_zing_player),
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(
                            BannerNavy.copy(alpha = 0.88f),
                            BannerBlue.copy(alpha = 0.45f),
                            BannerViolet.copy(alpha = 0.30f)
                        )
                    )
                )
        )

        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ZingLogoMark(size = 38.dp)
            Spacer(modifier = Modifier.width(12.dp))
            Column {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Text(
                        text = stringResource(R.string.brand_zing_player),
                        fontFamily = OutfitFontFamily,
                        fontWeight = FontWeight.Black,
                        fontStyle = FontStyle.Italic,
                        fontSize = 19.sp,
                        color = TextWhite
                    )
                    HdBadge()
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.hero_subtitle),
                    color = Color(0xFFDBEAFE),
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}

@Composable
private fun SectionHeader(
    title: String,
    actionText: String,
    onActionClick: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            fontSize = 15.sp,
            color = TextWhite
        )
        Text(
            text = actionText,
            color = TextSlate,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .clickable(onClick = onActionClick)
                .padding(horizontal = 6.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun VideoGridBlock(
    videos: List<VideoItem>,
    columns: Int,
    favoriteIds: Set<String>,
    playlistIds: List<String>,
    onOpenVideo: (VideoItem) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onTogglePlaylist: (String) -> Unit
) {
    val rows = videos.chunked(columns)
    Column(verticalArrangement = Arrangement.spacedBy(11.dp)) {
        rows.forEach { rowItems ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                rowItems.forEach { video ->
                    VideoGridCard(
                        video = video,
                        isFavorite = favoriteIds.contains(video.id),
                        isInPlaylist = playlistIds.contains(video.id),
                        onPlay = { onOpenVideo(video) },
                        onToggleFavorite = { onToggleFavorite(video.id) },
                        onTogglePlaylist = { onTogglePlaylist(video.id) },
                        modifier = Modifier.weight(1f)
                    )
                }
                repeat(columns - rowItems.size) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun PlaylistContent(
    uiState: ZingUiState,
    onOpenVideo: (VideoItem) -> Unit,
    onTogglePlaylist: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val queuedVideos = remember(uiState.videos, uiState.preferences.playlistIds) {
        uiState.preferences.playlistIds.mapNotNull { id ->
            uiState.videos.firstOrNull { it.id == id }
        }
    }

    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Up Next Queue (${queuedVideos.size})",
                    style = MaterialTheme.typography.titleMedium,
                    color = TextWhite
                )
                if (queuedVideos.isNotEmpty()) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(Brush.horizontalGradient(listOf(IndigoDeep, IndigoCore)))
                            .clickable { onOpenVideo(queuedVideos.first()) }
                            .padding(horizontal = 12.dp, vertical = 7.dp)
                    ) {
                        Text("Play All", color = TextWhite, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        if (queuedVideos.isEmpty()) {
            item {
                EmptyStateCard(
                    title = "Playlist is empty",
                    subtitle = "Tap the menu icon on any video card to queue it here"
                )
            }
        } else {
            items(queuedVideos, key = { it.id }) { video ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(CardSlate)
                        .border(1.dp, SubtleStroke, RoundedCornerShape(14.dp))
                        .clickable { onOpenVideo(video) }
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .width(96.dp)
                            .height(58.dp)
                            .clip(RoundedCornerShape(9.dp))
                    ) {
                        VideoThumbnailView(
                            thumbnail = video.thumbnail,
                            contentDescription = video.title,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(video.title, color = TextWhite, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        Text(
                            "${video.folderName} • ${video.durationText}",
                            color = TextSlate,
                            fontSize = 12.sp
                        )
                    }
                    IconButton(onClick = { onTogglePlaylist(video.id) }) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Remove from playlist",
                            tint = TextSlate
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FavoritesContent(
    uiState: ZingUiState,
    columns: Int,
    onOpenVideo: (VideoItem) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onTogglePlaylist: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val favVideos = remember(uiState.videos, uiState.preferences.favoriteIds) {
        uiState.videos.filter { uiState.preferences.favoriteIds.contains(it.id) }
    }

    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text(
                text = "Favorites (${favVideos.size})",
                style = MaterialTheme.typography.titleMedium,
                color = TextWhite
            )
        }
        if (favVideos.isEmpty()) {
            item {
                EmptyStateCard(
                    title = stringResource(R.string.empty_favorites),
                    subtitle = "Your starred HD videos are saved automatically"
                )
            }
        } else {
            item {
                VideoGridBlock(
                    videos = favVideos,
                    columns = columns,
                    favoriteIds = uiState.preferences.favoriteIds,
                    playlistIds = uiState.preferences.playlistIds,
                    onOpenVideo = onOpenVideo,
                    onToggleFavorite = onToggleFavorite,
                    onTogglePlaylist = onTogglePlaylist
                )
            }
        }
    }
}

@Composable
private fun SettingsContent(
    uiState: ZingUiState,
    onSetDefaultAspect: (AspectMode) -> Unit,
    onSetDefaultSpeed: (Float) -> Unit,
    onSetAutoPlayNext: (Boolean) -> Unit,
    onSetHwDecoder: (Boolean) -> Unit,
    onSetSubtitlesDefault: (Boolean) -> Unit,
    onSetGithubRepoSlug: (String) -> Unit,
    onSetAutoCheckUpdates: (Boolean) -> Unit,
    onCheckForUpdates: (String?) -> Unit,
    modifier: Modifier = Modifier
) {
    val prefs = uiState.preferences
    var repoText by remember(prefs.githubRepoSlug) { mutableStateOf(prefs.githubRepoSlug) }

    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text(
                text = "Player Settings",
                style = MaterialTheme.typography.titleMedium,
                color = TextWhite
            )
        }

        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(CardSlate)
                    .border(1.dp, SubtleStroke, RoundedCornerShape(14.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Default Aspect Ratio", color = TextWhite, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AspectMode.entries.forEach { mode ->
                        val selected = prefs.defaultAspectMode == mode
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (selected) IndigoCore else CardDark)
                                .border(1.dp, if (selected) CyanAccent else SubtleStroke, RoundedCornerShape(10.dp))
                                .clickable { onSetDefaultAspect(mode) },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(mode.label, color = TextWhite, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }

        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(CardSlate)
                    .border(1.dp, SubtleStroke, RoundedCornerShape(14.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Default Playback Speed", color = TextWhite, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    uiState.speedOptions.forEach { speed ->
                        val selected = prefs.defaultPlaybackSpeed == speed
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (selected) VioletBright else CardDark)
                                .border(1.dp, SubtleStroke, RoundedCornerShape(10.dp))
                                .clickable { onSetDefaultSpeed(speed) },
                            contentAlignment = Alignment.Center
                        ) {
                            Text("${speed}x", color = TextWhite, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }

        item {
            SettingsToggleRow(
                title = "Auto-Play Next Video",
                subtitle = "Continue seamlessly through queue",
                checked = prefs.autoPlayNext,
                onCheckedChange = onSetAutoPlayNext
            )
        }
        item {
            SettingsToggleRow(
                title = "HW+ Hardware Acceleration",
                subtitle = "Use MediaCodec hardware video decoding",
                checked = prefs.hardwareDecoderEnabled,
                onCheckedChange = onSetHwDecoder
            )
        }
        item {
            SettingsToggleRow(
                title = "Subtitles Enabled by Default",
                subtitle = "Automatically display CC banner on start",
                checked = prefs.subtitlesDefaultOn,
                onCheckedChange = onSetSubtitlesDefault
            )
        }

        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(CardSlate)
                    .border(1.dp, SubtleStroke, RoundedCornerShape(14.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("GitHub Auto-Update", color = TextWhite, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    Text("v${BuildConfig.VERSION_NAME}", color = CyanAccent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }

                SettingsToggleRow(
                    title = "Auto-check on launch",
                    subtitle = "Query GitHub Releases for newer versions",
                    checked = prefs.autoCheckUpdates,
                    onCheckedChange = onSetAutoCheckUpdates
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(CardDark)
                        .border(1.dp, SubtleStroke, RoundedCornerShape(10.dp))
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    BasicTextField(
                        value = repoText,
                        onValueChange = { repoText = it },
                        singleLine = true,
                        textStyle = TextStyle(
                            color = TextWhite,
                            fontSize = 12.sp,
                            fontFamily = PlusJakartaFontFamily
                        ),
                        cursorBrush = SolidColor(CyanAccent),
                        modifier = Modifier.weight(1f)
                    )
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(IndigoCore)
                            .clickable {
                                onSetGithubRepoSlug(repoText)
                                onCheckForUpdates(repoText)
                            }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = if (uiState.isCheckingUpdates) "Checking..." else "Check",
                            color = TextWhite,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                uiState.updateCheckStatus?.let { status ->
                    Text(status, color = TextSlate, fontSize = 11.5.sp)
                }
            }
        }
    }
}

@Composable
private fun SettingsToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(CardSlate)
            .border(1.dp, SubtleStroke, RoundedCornerShape(14.dp))
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = TextWhite, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            Text(subtitle, color = TextDim, fontSize = 12.sp)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = TextWhite,
                checkedTrackColor = VioletBright,
                uncheckedThumbColor = TextSlate,
                uncheckedTrackColor = CardDark
            )
        )
    }
}

@Composable
private fun MoreToolsSection(
    onPickFile: () -> Unit,
    onRequestFolderAccess: () -> Unit,
    onPlayUrl: () -> Unit,
    onOpenSettings: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = "Quick Tools & Engine",
            style = MaterialTheme.typography.titleSmall,
            fontSize = 15.sp,
            color = TextWhite
        )
        MoreActionCard(
            icon = Icons.Filled.CreateNewFolder,
            accent = CyanAccent,
            title = "Grant Device Folder Access",
            subtitle = "Scan Movies, DCIM, or Downloads folders like MX Player",
            onClick = onRequestFolderAccess
        )
        MoreActionCard(
            icon = Icons.Filled.VideoFile,
            accent = VioletBright,
            title = "Pick Videos from Gallery",
            subtitle = "Select one or more mobile videos using Android Photo Picker",
            onClick = onPickFile
        )
        MoreActionCard(
            icon = Icons.AutoMirrored.Filled.PlaylistPlay,
            accent = GoldHdLight,
            title = "Stream Network URL",
            subtitle = "Launch Media3 ExoPlayer with the URL bar above",
            onClick = onPlayUrl
        )
        MoreActionCard(
            icon = Icons.Filled.Subtitles,
            accent = TextSlate,
            title = "Decoder & Subtitle Preferences",
            subtitle = "Auto 9:16 & 16:9 aspect ratio, playback speed, and CC defaults",
            onClick = onOpenSettings
        )
    }
}

@Composable
private fun MoreActionCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    accent: Color,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(CardSlate)
            .border(1.dp, SubtleStroke, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(CircleShape)
                .background(accent.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = accent)
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = TextWhite, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Text(subtitle, color = TextSlate, fontSize = 12.sp)
        }
    }
}

@Composable
private fun EmptyStateCard(
    title: String,
    subtitle: String
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(CardSlate)
            .border(1.dp, SubtleStroke, RoundedCornerShape(16.dp))
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(
            imageVector = Icons.Filled.Star,
            contentDescription = null,
            tint = VioletBright,
            modifier = Modifier.size(30.dp)
        )
        Text(title, color = TextWhite, fontWeight = FontWeight.Bold, fontSize = 14.sp)
        Text(subtitle, color = TextDim, fontSize = 12.sp)
    }
}
