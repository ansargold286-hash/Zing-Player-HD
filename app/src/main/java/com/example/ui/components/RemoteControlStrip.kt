package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.SettingsRemote
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.example.ui.remote.REMOTE_HOME_MENU_ENTRIES
import com.example.ui.remote.RemoteControlUiState
import com.example.ui.remote.RemoteStripAction
import com.example.ui.theme.CardDark
import com.example.ui.theme.CardElevated
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.GoldHdLight
import com.example.ui.theme.IndigoCore
import com.example.ui.theme.ObsidianBase
import com.example.ui.theme.SubtleStroke
import com.example.ui.theme.TextSlate
import com.example.ui.theme.TextWhite

/**
 * Full-screen touch blocker active ONLY when triple-zero (`000`) Remote Mode is ON.
 * Consumes all touch pointer events across the app at `PointerEventPass.Initial`
 * so the screen remains cleanly locked until `000` is pressed again.
 */
@Composable
fun RemoteTouchBlockerOverlay(
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onTouchBlocked: () -> Unit = {}
) {
    if (!enabled) return
    Box(
        modifier = modifier
            .fillMaxSize()
            .zIndex(99f)
            .pointerInput(enabled) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        event.changes.forEach { change ->
                            change.consume()
                        }
                        if (event.type == PointerEventType.Press || event.type == PointerEventType.Release) {
                            onTouchBlocked()
                        }
                    }
                }
            }
            .testTag("remote_touch_blocker")
    )
}

@Composable
fun RemoteControlStrip(
    visible: Boolean,
    actions: List<RemoteStripAction>,
    remoteUiState: RemoteControlUiState,
    volumePercent: Int,
    profile: ZingScreenProfile,
    modifier: Modifier = Modifier
) {
    val listState = rememberLazyListState()
    val safeSelectedIdx = if (actions.isNotEmpty()) {
        remoteUiState.stripSelectedIndex.coerceIn(0, actions.lastIndex)
    } else {
        0
    }

    LaunchedEffect(visible, safeSelectedIdx, actions.size) {
        if (visible && actions.isNotEmpty() && safeSelectedIdx in actions.indices) {
            listState.animateScrollToItem(safeSelectedIdx)
        }
    }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn() + slideInVertically { it / 2 },
        exit = fadeOut() + slideOutVertically { it / 2 },
        modifier = modifier.zIndex(96f)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 10.dp, vertical = 8.dp)
                .shadow(16.dp, RoundedCornerShape(16.dp))
                .clip(RoundedCornerShape(16.dp))
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(Color(0xF5090E24), Color(0xF5111B45), Color(0xF5090E24))
                    )
                )
                .border(1.5.dp, CyanAccent.copy(alpha = 0.78f), RoundedCornerShape(16.dp))
                .padding(horizontal = 10.dp, vertical = 8.dp)
                .testTag("remote_control_strip"),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(CyanAccent)
                            .padding(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.SettingsRemote,
                                contentDescription = null,
                                tint = Color(0xFF071024),
                                modifier = Modifier.size(12.dp)
                            )
                            Text(
                                text = "REMOTE MODE",
                                color = Color(0xFF071024),
                                fontSize = (9.5f * profile.textScale).sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    }
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(Color(0x44EF4444))
                            .border(1.dp, Color(0x88EF4444), RoundedCornerShape(999.dp))
                            .padding(horizontal = 7.dp, vertical = 2.dp)
                            .testTag("remote_touch_locked_badge"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Lock,
                            contentDescription = null,
                            tint = Color(0xFFFCA5A5),
                            modifier = Modifier.size(10.dp)
                        )
                        Text(
                            text = "TOUCH LOCKED",
                            color = Color(0xFFFCA5A5),
                            fontSize = (9f * profile.textScale).sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = if (remoteUiState.isFocusInPageContent) "FOCUS: PAGE" else "FOCUS: STRIP",
                        color = if (remoteUiState.isFocusInPageContent) GoldHdLight else CyanAccent,
                        fontSize = (9.5f * profile.textScale).sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = "VOL $volumePercent% • 000 Exit",
                        color = TextSlate,
                        fontSize = (9.5f * profile.textScale).sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            LazyRow(
                state = listState,
                contentPadding = PaddingValues(horizontal = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                itemsIndexed(
                    items = actions,
                    key = { idx, action -> "${idx}_${action.id}" }
                ) { idx, action ->
                    val isSelected = !remoteUiState.isFocusInPageContent && idx == safeSelectedIdx
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(
                                if (isSelected) IndigoCore else CardDark.copy(alpha = 0.92f)
                            )
                            .border(
                                width = if (isSelected) 2.dp else 1.dp,
                                color = if (isSelected) CyanAccent else SubtleStroke,
                                shape = RoundedCornerShape(10.dp)
                            )
                            .padding(horizontal = 12.dp, vertical = 7.dp)
                            .testTag("remote_strip_item_${action.id}"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = action.label,
                            color = if (isSelected) Color.White else TextSlate,
                            fontSize = (11.5f * profile.textScale).sp,
                            fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun RemoteHomeMenuModal(
    visible: Boolean,
    selectedIndex: Int,
    profile: ZingScreenProfile,
    onSelectEntry: (String) -> Unit,
    onDismiss: () -> Unit
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = Modifier
            .fillMaxSize()
            .zIndex(92f)
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(ObsidianBase.copy(alpha = 0.84f))
                    .clickable(onClick = onDismiss)
            )
            Column(
                modifier = Modifier
                    .padding(horizontal = 20.dp, vertical = 28.dp)
                    .widthIn(max = 420.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(CardElevated)
                    .border(1.5.dp, CyanAccent.copy(alpha = 0.65f), RoundedCornerShape(18.dp))
                    .padding(16.dp)
                    .testTag("remote_home_menu_modal"),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Main Menu (Remote)",
                        color = TextWhite,
                        fontSize = (16f * profile.textScale).sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = "OK: Open • Back: Close",
                        color = CyanAccent,
                        fontSize = (10.5f * profile.textScale).sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Spacer(modifier = Modifier.height(2.dp))

                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    itemsIndexed(REMOTE_HOME_MENU_ENTRIES) { idx, entry ->
                        val focused = idx == selectedIndex
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (focused) IndigoCore else CardDark)
                                .border(
                                    width = if (focused) 2.dp else 1.dp,
                                    color = if (focused) CyanAccent else SubtleStroke,
                                    shape = RoundedCornerShape(12.dp)
                                )
                                .clickable { onSelectEntry(entry.id) }
                                .padding(horizontal = 14.dp, vertical = 10.dp)
                                .testTag("remote_menu_item_${entry.id}"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = entry.label,
                                    color = TextWhite,
                                    fontSize = (13.5f * profile.textScale).sp,
                                    fontWeight = FontWeight.Bold
                                )
                                if (entry.subtitle.isNotBlank()) {
                                    Text(
                                        text = entry.subtitle,
                                        color = if (focused) Color(0xFFE0F2FE) else TextSlate,
                                        fontSize = (11f * profile.textScale).sp
                                    )
                                }
                            }
                            if (focused) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(CyanAccent)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
