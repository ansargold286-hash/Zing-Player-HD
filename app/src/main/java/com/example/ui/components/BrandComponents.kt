package com.example.ui.components

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.PlaylistAddCheck
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.automirrored.outlined.PlaylistPlay
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.ThumbnailExtractor
import com.example.model.BottomNavTab
import com.example.model.ProceduralScene
import com.example.model.ThumbnailSource
import com.example.model.VideoItem
import com.example.ui.theme.CardElevated
import com.example.ui.theme.CardSlate
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.CyanBright
import com.example.ui.theme.ElectricPurple
import com.example.ui.theme.GoldHdDark
import com.example.ui.theme.GoldHdLight
import com.example.ui.theme.GoldInk
import com.example.ui.theme.IndigoCore
import com.example.ui.theme.MagentaAccent
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.SubtleStroke
import com.example.ui.theme.TextSlate
import com.example.ui.theme.TextWhite
import com.example.ui.theme.VioletBright
import com.example.ui.theme.VioletStroke

@Composable
fun ZingLogoMark(
    size: Dp = 28.dp,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val path = Path().apply {
            moveTo(w * 0.24f, h * 0.16f)
            lineTo(w * 0.84f, h * 0.50f)
            lineTo(w * 0.24f, h * 0.84f)
            close()
        }
        val brush = Brush.linearGradient(
            colors = listOf(CyanBright, IndigoCore, MagentaAccent),
            start = Offset(0f, 0f),
            end = Offset(w, h)
        )
        drawPath(path = path, brush = brush)
        drawPath(
            path = path,
            brush = brush,
            style = Stroke(
                width = w * 0.12f,
                join = StrokeJoin.Round,
                cap = StrokeCap.Round
            )
        )
    }
}

@Composable
fun HdBadge(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .shadow(6.dp, RoundedCornerShape(5.dp), ambientColor = GoldHdLight, spotColor = GoldHdLight)
            .clip(RoundedCornerShape(5.dp))
            .background(
                Brush.verticalGradient(listOf(GoldHdLight, GoldHdDark))
            )
            .padding(horizontal = 6.dp, vertical = 2.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = stringResource(R.string.badge_hd),
            color = GoldInk,
            fontSize = 11.sp,
            fontWeight = FontWeight.Black,
            fontStyle = FontStyle.Italic,
            lineHeight = 12.sp
        )
    }
}

@Composable
fun ProceduralThumbnailCanvas(
    scene: ProceduralScene,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        when (scene) {
            ProceduralScene.BEACH -> {
                drawRect(
                    brush = Brush.verticalGradient(listOf(Color(0xFF0284C7), Color(0xFF38BDF8))),
                    size = Size(w, h * 0.55f)
                )
                drawCircle(
                    color = Color(0xFFFEF08A),
                    radius = w * 0.10f,
                    center = Offset(w * 0.80f, h * 0.24f)
                )
                drawRect(
                    color = Color(0xFF06B6D4),
                    topLeft = Offset(0f, h * 0.54f),
                    size = Size(w, h * 0.22f)
                )
                drawRect(
                    color = Color(0xFFFDE68A),
                    topLeft = Offset(0f, h * 0.76f),
                    size = Size(w, h * 0.24f)
                )
            }
            ProceduralScene.CAT -> {
                drawRect(
                    brush = Brush.verticalGradient(listOf(Color(0xFF1F1D2B), Color(0xFF292524))),
                    size = size
                )
                val cx = w * 0.50f
                val cy = h * 0.55f
                val r = h * 0.26f
                val leftEar = Path().apply {
                    moveTo(cx - r * 0.85f, cy - r * 0.45f)
                    lineTo(cx - r * 0.98f, cy - r * 1.45f)
                    lineTo(cx - r * 0.25f, cy - r * 0.82f)
                    close()
                }
                val rightEar = Path().apply {
                    moveTo(cx + r * 0.85f, cy - r * 0.45f)
                    lineTo(cx + r * 0.98f, cy - r * 1.45f)
                    lineTo(cx + r * 0.25f, cy - r * 0.82f)
                    close()
                }
                drawPath(leftEar, color = Color(0xFFA8A29E))
                drawPath(rightEar, color = Color(0xFFA8A29E))
                drawCircle(color = Color(0xFFD6D3D1), radius = r, center = Offset(cx, cy))
                drawCircle(color = Color(0xFF15803D), radius = r * 0.16f, center = Offset(cx - r * 0.38f, cy - r * 0.10f))
                drawCircle(color = Color(0xFF15803D), radius = r * 0.16f, center = Offset(cx + r * 0.38f, cy - r * 0.10f))
                drawCircle(color = Color(0xFFF472B6), radius = r * 0.10f, center = Offset(cx, cy + r * 0.18f))
            }
            ProceduralScene.TRAVEL -> {
                drawRect(
                    brush = Brush.verticalGradient(listOf(Color(0xFFEA580C), Color(0xFFF59E0B))),
                    size = size
                )
                drawCircle(
                    color = Color(0xFFFEF08A),
                    radius = h * 0.17f,
                    center = Offset(w * 0.50f, h * 0.48f)
                )
                val peak1 = Path().apply {
                    moveTo(0f, h)
                    lineTo(w * 0.30f, h * 0.54f)
                    lineTo(w * 0.62f, h)
                    close()
                }
                val peak2 = Path().apply {
                    moveTo(w * 0.42f, h)
                    lineTo(w * 0.76f, h * 0.48f)
                    lineTo(w, h)
                    close()
                }
                drawPath(peak1, color = Color(0xFF7C2D12))
                drawPath(peak2, color = Color(0xFF451A03))
            }
            ProceduralScene.GENERIC_STREAM -> {
                drawRect(
                    brush = Brush.linearGradient(listOf(Color(0xFF0F172A), Color(0xFF312E81), Color(0xFF4C1D95))),
                    size = size
                )
                drawRoundRect(
                    color = Color(0x3338BDF8),
                    topLeft = Offset(w * 0.14f, h * 0.22f),
                    size = Size(w * 0.72f, h * 0.56f),
                    cornerRadius = CornerRadius(14f, 14f)
                )
            }
        }
    }
}

@Composable
fun VideoThumbnailView(
    thumbnail: ThumbnailSource,
    contentDescription: String,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    when (thumbnail) {
        is ThumbnailSource.Drawable -> {
            Image(
                painter = painterResource(id = thumbnail.resId),
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                modifier = modifier
            )
        }
        is ThumbnailSource.CanvasArt -> {
            ProceduralThumbnailCanvas(
                scene = thumbnail.scene,
                modifier = modifier
            )
        }
        is ThumbnailSource.LocalVideoUri -> {
            var bitmap by remember(thumbnail.uri) { mutableStateOf<Bitmap?>(null) }
            LaunchedEffect(thumbnail.uri) {
                bitmap = ThumbnailExtractor.extractFrame(context, thumbnail.uri)
            }
            val loaded = bitmap
            if (loaded != null) {
                Image(
                    bitmap = loaded.asImageBitmap(),
                    contentDescription = contentDescription,
                    contentScale = ContentScale.Crop,
                    modifier = modifier
                )
            } else {
                ProceduralThumbnailCanvas(
                    scene = ProceduralScene.GENERIC_STREAM,
                    modifier = modifier
                )
            }
        }
    }
}

@Composable
fun VideoGridCard(
    video: VideoItem,
    isFavorite: Boolean,
    isInPlaylist: Boolean,
    onPlay: () -> Unit,
    onToggleFavorite: () -> Unit,
    onTogglePlaylist: () -> Unit,
    modifier: Modifier = Modifier
) {
    var menuExpanded by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onPlay)
            .testTag("video_card_${video.id}")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 10f)
                .clip(RoundedCornerShape(11.dp))
                .background(CardSlate)
                .border(1.dp, SubtleStroke, RoundedCornerShape(11.dp))
        ) {
            VideoThumbnailView(
                thumbnail = video.thumbnail,
                contentDescription = video.title,
                modifier = Modifier.fillMaxSize()
            )

            // Subtle favorite indicator top-left if starred
            if (isFavorite) {
                Icon(
                    imageVector = Icons.Filled.Star,
                    contentDescription = null,
                    tint = GoldHdLight,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(5.dp)
                        .size(14.dp)
                )
            }

            // Duration pill bottom-right
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(5.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(Color(0xCC000000))
                    .padding(horizontal = 5.dp, vertical = 1.dp)
            ) {
                Text(
                    text = video.durationText,
                    color = TextWhite,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        Spacer(modifier = Modifier.height(4.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = video.title,
                style = MaterialTheme.typography.bodySmall,
                color = TextWhite,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )

            Box {
                IconButton(
                    onClick = { menuExpanded = true },
                    modifier = Modifier
                        .size(28.dp)
                        .testTag("video_menu_${video.id}")
                ) {
                    Icon(
                        imageVector = Icons.Filled.MoreVert,
                        contentDescription = stringResource(R.string.cd_menu),
                        tint = TextSlate,
                        modifier = Modifier.size(16.dp)
                    )
                }

                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                    containerColor = CardElevated
                ) {
                    DropdownMenuItem(
                        text = { Text("Play Now", color = TextWhite) },
                        leadingIcon = {
                            Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = CyanAccent)
                        },
                        onClick = {
                            menuExpanded = false
                            onPlay()
                        }
                    )
                    DropdownMenuItem(
                        text = {
                            Text(
                                if (isFavorite) "Remove Favorite" else "Add to Favorites",
                                color = TextWhite
                            )
                        },
                        leadingIcon = {
                            Icon(
                                if (isFavorite) Icons.Filled.Star else Icons.Outlined.StarBorder,
                                contentDescription = null,
                                tint = GoldHdLight
                            )
                        },
                        onClick = {
                            menuExpanded = false
                            onToggleFavorite()
                        }
                    )
                    DropdownMenuItem(
                        text = {
                            Text(
                                if (isInPlaylist) "Remove from Playlist" else "Add to Playlist",
                                color = TextWhite
                            )
                        },
                        leadingIcon = {
                            Icon(
                                if (isInPlaylist) Icons.AutoMirrored.Filled.PlaylistAddCheck else Icons.AutoMirrored.Filled.PlaylistAdd,
                                contentDescription = null,
                                tint = VioletBright
                            )
                        },
                        onClick = {
                            menuExpanded = false
                            onTogglePlaylist()
                        }
                    )
                }
            }
        }
    }
}

@Composable
fun ZingBottomNavBar(
    activeTab: BottomNavTab,
    onSelectTab: (BottomNavTab) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(Color(0xFF070914))
            .border(width = 0.5.dp, color = SubtleStroke)
            .navigationBarsPadding()
            .padding(horizontal = 6.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
    ) {
        BottomNavTab.entries.forEach { tab ->
            val selected = tab == activeTab
            val icon = when (tab) {
                BottomNavTab.HOME -> if (selected) Icons.Filled.Home else Icons.Outlined.Home
                BottomNavTab.PLAYLIST -> if (selected) Icons.AutoMirrored.Filled.PlaylistPlay else Icons.AutoMirrored.Outlined.PlaylistPlay
                BottomNavTab.FAVORITES -> if (selected) Icons.Filled.Star else Icons.Outlined.StarBorder
                BottomNavTab.SETTINGS -> if (selected) Icons.Filled.Settings else Icons.Outlined.Settings
            }
            val tint = if (selected) VioletBright else TextSlate

            Column(
                modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { onSelectTab(tab) }
                    .padding(vertical = 4.dp)
                    .testTag("bottom_nav_${tab.name.lowercase()}"),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = tab.label,
                    tint = tint,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = tab.label,
                    color = tint,
                    fontSize = 10.5.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                )
            }
        }
    }
}

@Composable
fun ToastPill(
    message: String?,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = !message.isNullOrBlank(),
        enter = fadeIn() + slideInVertically { it / 2 },
        exit = fadeOut() + slideOutVertically { it / 2 },
        modifier = modifier
    ) {
        Box(
            modifier = Modifier
                .padding(horizontal = 24.dp, vertical = 12.dp)
                .shadow(12.dp, RoundedCornerShape(12.dp))
                .clip(RoundedCornerShape(12.dp))
                .background(Color(0xF212102A))
                .border(1.dp, VioletStroke, RoundedCornerShape(12.dp))
                .padding(horizontal = 16.dp, vertical = 9.dp)
        ) {
            Text(
                text = message.orEmpty(),
                color = Color(0xFFF3E8FF),
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}
