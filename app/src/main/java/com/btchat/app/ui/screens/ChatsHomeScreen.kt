package com.btchat.app.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.BluetoothSearching
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.btchat.app.R
import com.btchat.app.data.ChatEntity
import com.btchat.app.ui.components.AvatarBadge
import com.btchat.app.ui.components.GlassSurface
import com.btchat.app.ui.components.formatTime
import com.btchat.app.ui.theme.BTColors

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ChatsHomeScreen(
    chats: List<ChatEntity>,
    connectedAddresses: Set<String>,
    isBluetoothEnabled: Boolean,
    statusMessage: String,
    onOpenChat: (ChatEntity) -> Unit,
    onOpenDiscovery: () -> Unit,
    onEnableBluetooth: () -> Unit,
    onTogglePin: (String) -> Unit,
    onToggleMute: (String) -> Unit,
    onDeleteChat: (String) -> Unit
) {
    var searchVisible by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }

    val filtered = remember(chats, searchQuery) {
        if (searchQuery.isBlank()) chats
        else chats.filter {
            it.peerName.contains(searchQuery, ignoreCase = true) ||
                it.lastMessage.contains(searchQuery, ignoreCase = true)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(horizontal = 16.dp)
    ) {
        Spacer(modifier = Modifier.height(10.dp))

        // Header with clean text-free logo
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Image(
                painter = painterResource(id = R.drawable.bt_chat_icon),
                contentDescription = "BT Chat",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "BT CHAT",
                    color = BTColors.TextPrimary,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(
                                when {
                                    connectedAddresses.isNotEmpty() -> BTColors.SuccessGreen
                                    isBluetoothEnabled -> BTColors.CyanAccent
                                    else -> BTColors.WarningAmber
                                }
                            )
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (connectedAddresses.isNotEmpty()) {
                            "${connectedAddresses.size} peer(s) connected"
                        } else {
                            statusMessage
                        },
                        color = BTColors.TextSecondary,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            IconButton(onClick = {
                searchVisible = !searchVisible
                if (!searchVisible) searchQuery = ""
            }) {
                Icon(
                    imageVector = if (searchVisible) Icons.Filled.Close else Icons.Filled.Search,
                    contentDescription = "Search",
                    tint = BTColors.TextPrimary
                )
            }
            IconButton(onClick = onOpenDiscovery) {
                Icon(
                    imageVector = Icons.Filled.BluetoothSearching,
                    contentDescription = "Find Nearby",
                    tint = BTColors.CyanAccent
                )
            }
        }

        if (searchVisible) {
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search chats...", color = BTColors.TextMuted) },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = BTColors.CyanAccent,
                    unfocusedBorderColor = BTColors.GlassBorder,
                    focusedTextColor = BTColors.TextPrimary,
                    unfocusedTextColor = BTColors.TextPrimary
                ),
                modifier = Modifier.fillMaxWidth()
            )
        }

        if (!isBluetoothEnabled) {
            Spacer(modifier = Modifier.height(12.dp))
            GlassSurface(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Filled.Bluetooth,
                        contentDescription = null,
                        tint = BTColors.WarningAmber,
                        modifier = Modifier.size(26.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Bluetooth is off",
                            color = BTColors.TextPrimary,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.sp
                        )
                        Text(
                            text = "Turn on Bluetooth for offline chat & calls",
                            color = BTColors.TextSecondary,
                            fontSize = 12.sp
                        )
                    }
                    Button(
                        onClick = onEnableBluetooth,
                        colors = ButtonDefaults.buttonColors(containerColor = BTColors.SkyBlue),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                    ) {
                        Text("Turn On", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        if (filtered.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.Filled.BluetoothSearching,
                        contentDescription = null,
                        tint = BTColors.CyanAccent.copy(alpha = 0.7f),
                        modifier = Modifier.size(56.dp)
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = "No chats yet",
                        color = BTColors.TextPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Find a nearby phone running BT Chat\nto start texting and calling offline.",
                        color = BTColors.TextSecondary,
                        fontSize = 13.sp,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(20.dp))
                    Button(
                        onClick = onOpenDiscovery,
                        colors = ButtonDefaults.buttonColors(containerColor = BTColors.RoyalBlue),
                        shape = RoundedCornerShape(24.dp),
                        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.BluetoothSearching,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Find Nearby", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 100.dp)
            ) {
                items(filtered, key = { it.peerAddress }) { chat ->
                    var menuExpanded by remember { mutableStateOf(false) }
                    val isOnline = connectedAddresses.contains(chat.peerAddress)

                    Box {
                        GlassSurface(
                            cornerRadius = 18.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .combinedClickable(
                                    onClick = { onOpenChat(chat) },
                                    onLongClick = { menuExpanded = true }
                                )
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                AvatarBadge(name = chat.peerName, size = 48.dp, isOnline = isOnline)
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = chat.peerName,
                                            color = BTColors.TextPrimary,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 15.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        if (chat.isPinned) {
                                            Icon(
                                                imageVector = Icons.Filled.PushPin,
                                                contentDescription = "Pinned",
                                                tint = BTColors.CyanAccent,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                        }
                                        if (chat.isMuted) {
                                            Icon(
                                                imageVector = Icons.Filled.VolumeOff,
                                                contentDescription = "Muted",
                                                tint = BTColors.TextMuted,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                        }
                                        Text(
                                            text = formatTime(chat.lastTimestamp),
                                            color = if (chat.unreadCount > 0) BTColors.CyanAccent else BTColors.TextMuted,
                                            fontSize = 11.sp
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = chat.lastMessage.ifBlank {
                                                if (isOnline) "Connected • tap to message" else chat.peerAddress
                                            },
                                            color = BTColors.TextSecondary,
                                            fontSize = 13.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        if (chat.unreadCount > 0) {
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Box(
                                                modifier = Modifier
                                                    .size(20.dp)
                                                    .clip(CircleShape)
                                                    .background(BTColors.CyanAccent),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    text = if (chat.unreadCount > 99) "99+" else chat.unreadCount.toString(),
                                                    color = BTColors.DeepNavy,
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        DropdownMenu(
                            expanded = menuExpanded,
                            onDismissRequest = { menuExpanded = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text(if (chat.isPinned) "Unpin chat" else "Pin chat") },
                                onClick = {
                                    menuExpanded = false
                                    onTogglePin(chat.peerAddress)
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(if (chat.isMuted) "Unmute" else "Mute") },
                                onClick = {
                                    menuExpanded = false
                                    onToggleMute(chat.peerAddress)
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Delete chat", color = BTColors.DangerRed) },
                                onClick = {
                                    menuExpanded = false
                                    onDeleteChat(chat.peerAddress)
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}
