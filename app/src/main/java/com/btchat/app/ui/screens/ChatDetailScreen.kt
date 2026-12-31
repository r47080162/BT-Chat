package com.btchat.app.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.btchat.app.data.MessageEntity
import com.btchat.app.data.TransportMode
import com.btchat.app.ui.components.AvatarBadge
import com.btchat.app.ui.components.FrostedCircleButton
import com.btchat.app.ui.components.FrostedPillButton
import com.btchat.app.ui.components.GlassBackdrop
import com.btchat.app.ui.components.GlassSurface
import com.btchat.app.ui.components.MessageStatusTick
import com.btchat.app.ui.components.formatTime
import com.btchat.app.ui.theme.BTColors

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ChatDetailScreen(
    peerAddress: String,
    peerName: String,
    chatTransport: TransportMode,
    activeTransportMode: TransportMode,
    isConnected: Boolean,
    isTyping: Boolean,
    messages: List<MessageEntity>,
    onBack: () -> Unit,
    onSendMessage: (String) -> Unit,
    onTyping: () -> Unit,
    onStartCall: () -> Unit,
    onSwitchMode: (TransportMode) -> Unit,
    onToggleStar: (String) -> Unit,
    onClearChat: () -> Unit,
    onReconnect: () -> Unit
) {
    var draft by remember { mutableStateOf("") }
    var lastTypingSent by remember { mutableLongStateOf(0L) }
    var menuExpanded by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val modeMatches = activeTransportMode == chatTransport

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.size - 1)
        }
    }

    GlassBackdrop {
        Box(modifier = Modifier.fillMaxSize()) {
            // 1. Messages scroll edge-to-edge UNDERNEATH the frosted top header & bottom composer
            if (messages.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    val modeName = if (chatTransport == TransportMode.BLUETOOTH) "Bluetooth" else "Wi-Fi"
                    Text(
                        text = "No messages yet.\nSend a message to $peerName via $modeName.",
                        color = BTColors.TextSecondary,
                        fontSize = 13.sp,
                        textAlign = TextAlign.Center
                    )
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = 12.dp,
                        end = 12.dp,
                        top = 112.dp,
                        bottom = 96.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(messages, key = { it.id }) { msg ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = if (msg.isOutgoing) Arrangement.End else Arrangement.Start
                        ) {
                            val shape = RoundedCornerShape(
                                topStart = 18.dp,
                                topEnd = 18.dp,
                                bottomStart = if (msg.isOutgoing) 18.dp else 5.dp,
                                bottomEnd = if (msg.isOutgoing) 5.dp else 18.dp
                            )
                            val bubbleBrush = if (msg.isOutgoing) {
                                Brush.linearGradient(
                                    listOf(
                                        Color(0xFF1F5AA6).copy(alpha = 0.90f),
                                        Color(0xFF184480).copy(alpha = 0.90f)
                                    )
                                )
                            } else {
                                Brush.linearGradient(
                                    listOf(
                                        Color(0xFF1E2D45).copy(alpha = 0.85f),
                                        Color(0xFF142136).copy(alpha = 0.85f)
                                    )
                                )
                            }
                            Column(
                                modifier = Modifier
                                    .widthIn(max = 285.dp)
                                    .clip(shape)
                                    .background(bubbleBrush)
                                    .border(
                                        width = 1.dp,
                                        color = Color.White.copy(alpha = 0.10f),
                                        shape = shape
                                    )
                                    .combinedClickable(
                                        onClick = {},
                                        onLongClick = { onToggleStar(msg.id) }
                                    )
                                    .padding(horizontal = 12.dp, vertical = 8.dp)
                            ) {
                                Text(
                                    text = msg.text,
                                    color = BTColors.TextPrimary,
                                    fontSize = 14.5.sp
                                )
                                Spacer(modifier = Modifier.height(3.dp))
                                Row(
                                    modifier = Modifier.align(Alignment.End),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (msg.isStarred) {
                                        Icon(
                                            imageVector = Icons.Filled.Star,
                                            contentDescription = "Starred",
                                            tint = BTColors.WarningAmber,
                                            modifier = Modifier.size(12.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                    }
                                    Text(
                                        text = formatTime(msg.timestamp),
                                        color = BTColors.TextSecondary.copy(alpha = 0.85f),
                                        fontSize = 10.sp
                                    )
                                    if (msg.isOutgoing) {
                                        Spacer(modifier = Modifier.width(4.dp))
                                        MessageStatusTick(status = msg.status)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 2. Soft frosted top blur/scrim fade so scrolling messages softly dissolve under the floating pills
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(118.dp)
                    .align(Alignment.TopCenter)
                    .background(
                        Brush.verticalGradient(
                            0.0f to BTColors.DeepNavy.copy(alpha = 0.88f),
                            0.55f to Color(0xFF0A162C).copy(alpha = 0.56f),
                            1.0f to Color.Transparent
                        )
                    )
            )

            // 3. Floating frosted glass top pills (Back + Contact pill + Call/Menu pill)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 10.dp)
                    .align(Alignment.TopCenter),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FrostedCircleButton(
                    icon = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                    size = 44.dp,
                    onClick = onBack
                )

                // Contact capsule pill
                GlassSurface(
                    cornerRadius = 26.dp,
                    strong = true,
                    modifier = Modifier.weight(1f)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AvatarBadge(name = peerName, size = 34.dp, isOnline = isConnected)
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = peerName,
                                color = BTColors.TextPrimary,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 15.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = if (chatTransport == TransportMode.BLUETOOTH) Icons.Filled.Bluetooth else Icons.Filled.Wifi,
                                    contentDescription = null,
                                    tint = if (isConnected) BTColors.SuccessGreen else BTColors.CyanAccent,
                                    modifier = Modifier.size(11.dp)
                                )
                                Spacer(modifier = Modifier.width(3.dp))
                                Text(
                                    text = when {
                                        isTyping -> "typing..."
                                        isConnected -> if (chatTransport == TransportMode.BLUETOOTH) "Bluetooth" else "Wi-Fi online"
                                        else -> if (chatTransport == TransportMode.BLUETOOTH) "BT offline" else "Wi-Fi ID"
                                    },
                                    color = if (isTyping || isConnected) BTColors.CyanAccent else BTColors.TextSecondary,
                                    fontSize = 10.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                // Call + Menu capsule pill
                Box {
                    GlassSurface(cornerRadius = 26.dp, strong = true) {
                        Row(
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FrostedCircleButton(
                                icon = Icons.Filled.Call,
                                contentDescription = "Voice Call",
                                tint = BTColors.CyanAccent,
                                size = 38.dp,
                                onClick = onStartCall
                            )
                            Spacer(modifier = Modifier.width(2.dp))
                            FrostedCircleButton(
                                icon = Icons.Filled.MoreVert,
                                contentDescription = "More",
                                size = 38.dp,
                                onClick = { menuExpanded = true }
                            )
                        }
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false }
                    ) {
                        if (chatTransport == TransportMode.BLUETOOTH) {
                            DropdownMenuItem(
                                text = { Text("Reconnect Bluetooth") },
                                onClick = {
                                    menuExpanded = false
                                    onReconnect()
                                }
                            )
                        }
                        DropdownMenuItem(
                            text = { Text("Clear messages") },
                            onClick = {
                                menuExpanded = false
                                onClearChat()
                            }
                        )
                    }
                }
            }

            // 4. Bottom frosted gradient + strict mode banner (if mismatched) + floating composer pill
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .background(
                        Brush.verticalGradient(
                            0.0f to Color.Transparent,
                            0.45f to BTColors.DeepNavy.copy(alpha = 0.65f),
                            1.0f to BTColors.DeepNavy.copy(alpha = 0.90f)
                        )
                    )
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                if (!modeMatches) {
                    val neededLabel = if (chatTransport == TransportMode.BLUETOOTH) "Bluetooth" else "Wi-Fi"
                    GlassSurface(
                        cornerRadius = 20.dp,
                        strong = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "This chat uses $neededLabel only",
                                color = BTColors.TextSecondary,
                                fontSize = 12.sp,
                                modifier = Modifier.weight(1f)
                            )
                            FrostedPillButton(
                                text = "Switch",
                                filled = true,
                                onClick = { onSwitchMode(chatTransport) }
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    GlassSurface(
                        cornerRadius = 28.dp,
                        strong = true,
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp)
                        ) {
                            if (draft.isEmpty()) {
                                val hint = if (chatTransport == TransportMode.BLUETOOTH) {
                                    "Message via Bluetooth..."
                                } else {
                                    "Message via Wi-Fi..."
                                }
                                Text(text = hint, color = BTColors.TextMuted, fontSize = 14.sp)
                            }
                            BasicTextField(
                                value = draft,
                                onValueChange = {
                                    draft = it
                                    val now = System.currentTimeMillis()
                                    if (it.isNotBlank() && now - lastTypingSent > 1500L) {
                                        lastTypingSent = now
                                        onTyping()
                                    }
                                },
                                textStyle = TextStyle(color = BTColors.TextPrimary, fontSize = 14.sp),
                                cursorBrush = SolidColor(BTColors.CyanAccent),
                                maxLines = 4,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }

                    FrostedCircleButton(
                        icon = Icons.AutoMirrored.Filled.Send,
                        contentDescription = "Send",
                        tint = if (modeMatches) BTColors.CyanAccent else BTColors.TextMuted,
                        size = 48.dp,
                        onClick = {
                            if (draft.isNotBlank()) {
                                onSendMessage(draft)
                                if (modeMatches) draft = ""
                            }
                        }
                    )
                }
            }
        }
    }
}
