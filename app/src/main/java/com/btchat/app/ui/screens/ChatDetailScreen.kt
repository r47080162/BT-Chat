package com.btchat.app.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.btchat.app.data.MessageEntity
import com.btchat.app.ui.components.AvatarBadge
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
    isConnected: Boolean,
    isTyping: Boolean,
    messages: List<MessageEntity>,
    onBack: () -> Unit,
    onSendMessage: (String) -> Unit,
    onTyping: () -> Unit,
    onStartCall: () -> Unit,
    onToggleStar: (String) -> Unit,
    onClearChat: () -> Unit,
    onReconnect: () -> Unit
) {
    var draft by remember { mutableStateOf("") }
    var lastTypingSent by remember { mutableLongStateOf(0L) }
    var menuExpanded by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.size - 1)
        }
    }

    GlassBackdrop {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
        ) {
            // Top bar
            GlassSurface(
                cornerRadius = 0.dp,
                strong = true,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = BTColors.TextPrimary
                        )
                    }
                    AvatarBadge(name = peerName, size = 40.dp, isOnline = isConnected)
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = peerName,
                            color = BTColors.TextPrimary,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 16.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = when {
                                isTyping -> "typing..."
                                isConnected -> "Connected via Bluetooth"
                                else -> "Offline • tap menu to reconnect"
                            },
                            color = when {
                                isTyping -> BTColors.CyanAccent
                                isConnected -> BTColors.SuccessGreen
                                else -> BTColors.TextMuted
                            },
                            fontSize = 11.sp
                        )
                    }
                    IconButton(onClick = onStartCall) {
                        Icon(
                            imageVector = Icons.Filled.Call,
                            contentDescription = "Voice Call",
                            tint = BTColors.CyanAccent
                        )
                    }
                    Box {
                        IconButton(onClick = { menuExpanded = true }) {
                            Icon(
                                imageVector = Icons.Filled.MoreVert,
                                contentDescription = "More",
                                tint = BTColors.TextPrimary
                            )
                        }
                        DropdownMenu(
                            expanded = menuExpanded,
                            onDismissRequest = { menuExpanded = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("Reconnect Bluetooth") },
                                onClick = {
                                    menuExpanded = false
                                    onReconnect()
                                }
                            )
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
            }

            // Messages list
            if (messages.isEmpty()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (isConnected) {
                            "Say hello to $peerName over Bluetooth!"
                        } else {
                            "Send a message to connect with $peerName.\nMake sure BT Chat is open on their phone."
                        },
                        color = BTColors.TextSecondary,
                        fontSize = 13.sp
                    )
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(messages, key = { it.id }) { msg ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = if (msg.isOutgoing) Arrangement.End else Arrangement.Start
                        ) {
                            val bubbleColor = if (msg.isOutgoing) BTColors.OutgoingBubble else BTColors.IncomingBubble
                            val shape = RoundedCornerShape(
                                topStart = 18.dp,
                                topEnd = 18.dp,
                                bottomStart = if (msg.isOutgoing) 18.dp else 4.dp,
                                bottomEnd = if (msg.isOutgoing) 4.dp else 18.dp
                            )
                            Column(
                                modifier = Modifier
                                    .widthIn(max = 280.dp)
                                    .clip(shape)
                                    .background(bubbleColor)
                                    .combinedClickable(
                                        onClick = {},
                                        onLongClick = { onToggleStar(msg.id) }
                                    )
                                    .padding(horizontal = 12.dp, vertical = 8.dp)
                            ) {
                                Text(
                                    text = msg.text,
                                    color = BTColors.TextPrimary,
                                    fontSize = 14.sp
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
                                        color = BTColors.TextSecondary,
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

            // Input bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = draft,
                    onValueChange = {
                        draft = it
                        val now = System.currentTimeMillis()
                        if (it.isNotBlank() && now - lastTypingSent > 1500L) {
                            lastTypingSent = now
                            onTyping()
                        }
                    },
                    placeholder = { Text("Message via Bluetooth...", color = BTColors.TextMuted) },
                    shape = RoundedCornerShape(24.dp),
                    maxLines = 4,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = BTColors.CyanAccent,
                        unfocusedBorderColor = BTColors.GlassBorder,
                        focusedTextColor = BTColors.TextPrimary,
                        unfocusedTextColor = BTColors.TextPrimary,
                        focusedContainerColor = BTColors.GlassSurface,
                        unfocusedContainerColor = BTColors.GlassSurface
                    ),
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.linearGradient(listOf(BTColors.RoyalBlue, BTColors.CyanAccent))
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    IconButton(
                        onClick = {
                            if (draft.isNotBlank()) {
                                onSendMessage(draft)
                                draft = ""
                            }
                        }
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = "Send",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}
