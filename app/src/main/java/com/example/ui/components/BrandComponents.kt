package com.example.ui.components

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.PlayCircle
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
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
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
import com.example.ui.theme.GoldHdDark
import com.example.ui.theme.GoldHdLight
import com.example.ui.theme.GoldInk
import com.example.ui.theme.IndigoCore
import com.example.ui.theme.MagentaAccent
import com.example.ui.theme.SubtleStroke
import com.example.ui.theme.TextSlate
import com.example.ui.theme.TextWhite
import com.example.ui.theme.VioletBright
import com.example.ui.theme.VioletStroke
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first

/**
 * Provides whether any outer scroll/slider gesture is active so offscreen/flying items
 * defer heavy thumbnail decoding until scrolling settles.
 */
val LocalIsScrollBusy = compositionLocalOf<() -> Boolean> { { false } }

private val PlaceholderGradient = Brush.linearGradient(
    colors = listOf(Color(0xFF0F172A), Color(0xFF28246E), Color(0xFF3F1678))
)

@Composable
fun ZingLogoMark(
    modifier: Modifier = Modifier,
    size: Dp = 28.dp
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
    @Suppress("UNUSED_PARAMETER") scene: ProceduralScene,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier.background(PlaceholderGradient),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.Filled.PlayArrow,
            contentDescription = null,
            tint = Color(0x4DFFFFFF),
            modifier = Modifier.size(32.dp)
        )
    }
}

@Composable
fun VideoThumbnailView(
    thumbnail: ThumbnailSource,
    contentDescription: String,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isScrollBusy = LocalIsScrollBusy.current

    when (thumbnail) {
        is ThumbnailSource.CanvasArt -> {
            ProceduralThumbnailCanvas(
                scene = thumbnail.scene,
                modifier = modifier
            )
        }
        is ThumbnailSource.LocalVideoUri -> {
            var bitmap by remember(thumbnail.uri) {
                mutableStateOf<Bitmap?>(ThumbnailExtractor.getCachedFrame(thumbnail.uri))
            }
            if (bitmap == null) {
                LaunchedEffect(thumbnail.uri) {
                    if (isScrollBusy()) {
                        snapshotFlow { isScrollBusy() }.first { !it }
                        delay(40L)
                    }
                    val extracted = ThumbnailExtractor.extractFrame(context, thumbnail.uri)
                    if (extracted != null) {
                        bitmap = extracted
                    }
                }
            }
            val loaded = bitmap
            if (loaded != null) {
                val imageBitmap = remember(loaded) { loaded.asImageBitmap() }
                Image(
                    bitmap = imageBitmap,
                    contentDescription = contentDescription,
                    contentScale = ContentScale.Crop,
                    modifier = modifier
                )
            } else {
                ProceduralThumbnailCanvas(
                    scene = ProceduralScene.GENERIC_VIDEO,
                    modifier = modifier
                )
            }
        }
    }
}

/**
 * Large YouTube-style video card with wide ~16:9 rounded thumbnail and clean 2-line title only
 * (zero duration badges, favorite stars, menus, or metadata clutter).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LargeFeedVideoCard(
    video: VideoItem,
    thumbHeight: Dp,
    onPlay: () -> Unit,
    modifier: Modifier = Modifier,
    cardTestTag: String = "video_card_${video.id}",
    isSelected: Boolean = false,
    onLongClick: (() -> Unit)? = null
) {
    val shape = RoundedCornerShape(14.dp)
    val clickModifier = if (onLongClick != null) {
        Modifier.combinedClickable(
            onClick = onPlay,
            onLongClick = onLongClick
        )
    } else {
        Modifier.clickable(onClick = onPlay)
    }

    Column(
        modifier = modifier
            .clip(shape)
            .then(clickModifier)
            .testTag(cardTestTag)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(thumbHeight)
                .clip(shape)
                .background(CardSlate)
                .border(
                    width = if (isSelected) 2.5.dp else 1.dp,
                    color = if (isSelected) CyanAccent else SubtleStroke,
                    shape = shape
                )
        ) {
            VideoThumbnailView(
                thumbnail = video.thumbnail,
                contentDescription = video.title,
                modifier = Modifier.fillMaxSize()
            )
            if (isSelected) {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(CyanAccent.copy(alpha = 0.22f))
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(10.dp)
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(Color(0xD90A0D1D)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.CheckCircle,
                        contentDescription = "Selected",
                        tint = CyanAccent,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Text(
            text = video.title,
            color = if (isSelected) CyanAccent else TextWhite,
            fontSize = 15.sp,
            lineHeight = 20.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp)
        )
    }
}

/**
 * Large YouTube-style Home slider card (~92%-96% screen width, ~200dp-220dp height, subtle rounded corners).
 * Displays ONLY the thumbnail and clean video title (max 2 lines) with zero badges, counts, timestamps, or menus.
 */
@Composable
fun HomeSliderVideoCard(
    video: VideoItem,
    cardWidth: Dp,
    thumbHeight: Dp,
    onPlay: () -> Unit,
    modifier: Modifier = Modifier,
    isSelected: Boolean = false,
    onLongClick: (() -> Unit)? = null
) {
    LargeFeedVideoCard(
        video = video,
        thumbHeight = thumbHeight,
        onPlay = onPlay,
        modifier = modifier.width(cardWidth),
        cardTestTag = "home_slider_card_${video.id}",
        isSelected = isSelected,
        onLongClick = onLongClick
    )
}

@Composable
fun VideoGridCard(
    video: VideoItem,
    isFavorite: Boolean,
    onPlay: () -> Unit,
    onToggleFavorite: () -> Unit,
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

                if (menuExpanded) {
                    DropdownMenu(
                        expanded = true,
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
                    }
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
                BottomNavTab.SHORTS -> if (selected) Icons.Filled.PlayCircle else Icons.Outlined.PlayCircle
                BottomNavTab.VIDEOS -> if (selected) Icons.Filled.Movie else Icons.Outlined.Movie
                BottomNavTab.FOLDERS -> if (selected) Icons.Filled.Folder else Icons.Outlined.Folder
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
