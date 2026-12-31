package com.btchat.app.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.BluetoothSearching
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.btchat.app.R
import com.btchat.app.data.ChatEntity
import com.btchat.app.data.TransportMode
import com.btchat.app.ui.components.AvatarBadge
import com.btchat.app.ui.components.FrostedCircleButton
import com.btchat.app.ui.components.FrostedPillButton
import com.btchat.app.ui.components.GlassSurface
import com.btchat.app.ui.components.TransportModePillToggle
import com.btchat.app.ui.components.formatTime
import com.btchat.app.ui.theme.BTColors

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ChatsHomeScreen(
    chats: List<ChatEntity>,
    transportMode: TransportMode,
    connectedBtAddresses: Set<String>,
    isBluetoothEnabled: Boolean,
    isWifiRelayConnected: Boolean,
    statusMessage: String,
    onSelectTransportMode: (TransportMode) -> Unit,
    onOpenChat: (ChatEntity) -> Unit,
    onOpenDiscovery: () -> Unit,
    onEnableBluetooth: () -> Unit,
    onReconnectRelay: () -> Unit,
    onTogglePin: (ChatEntity) -> Unit,
    onToggleMute: (ChatEntity) -> Unit,
    onDeleteChat: (ChatEntity) -> Unit
) {
    var searchVisible by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }

    // Filter to active transport mode so BT mode strictly shows/routes BT chats and Wi-Fi mode strictly shows/routes Wi-Fi chats
    val filtered = remember(chats, searchQuery, transportMode) {
        val byMode = chats.filter { it.transport == transportMode }
        if (searchQuery.isBlank()) byMode
        else byMode.filter {
            it.peerName.contains(searchQuery, ignoreCase = true) ||
                it.lastMessage.contains(searchQuery, ignoreCase = true) ||
                it.peerAddress.contains(searchQuery, ignoreCase = true)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(horizontal = 16.dp)
    ) {
        Spacer(modifier = Modifier.height(10.dp))

        // Header with clean logo + frosted glass action pills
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
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "BT CHAT",
                    color = BTColors.TextPrimary,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val dotColor = when {
                        transportMode == TransportMode.BLUETOOTH && connectedBtAddresses.isNotEmpty() -> BTColors.SuccessGreen
                        transportMode == TransportMode.BLUETOOTH && isBluetoothEnabled -> BTColors.CyanAccent
                        transportMode == TransportMode.WIFI && isWifiRelayConnected -> BTColors.SuccessGreen
                        else -> BTColors.WarningAmber
                    }
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(dotColor)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = if (transportMode == TransportMode.BLUETOOTH && connectedBtAddresses.isNotEmpty()) {
                            "${connectedBtAddresses.size} BT peer(s) connected"
                        } else {
                            statusMessage
                        },
                        color = BTColors.TextSecondary,
                        fontSize = 10.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            FrostedCircleButton(
                icon = if (searchVisible) Icons.Filled.Close else Icons.Filled.Search,
                contentDescription = "Search",
                size = 38.dp,
                onClick = {
                    searchVisible = !searchVisible
                    if (!searchVisible) searchQuery = ""
                }
            )
            Spacer(modifier = Modifier.width(6.dp))
            FrostedCircleButton(
                icon = if (transportMode == TransportMode.BLUETOOTH) {
                    Icons.AutoMirrored.Filled.BluetoothSearching
                } else {
                    Icons.Filled.Wifi
                },
                contentDescription = "Find Peers",
                tint = BTColors.CyanAccent,
                size = 38.dp,
                onClick = onOpenDiscovery
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Strict transport mode pill toggle
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            TransportModePillToggle(
                mode = transportMode,
                onSelectMode = onSelectTransportMode
            )
            FrostedPillButton(
                text = if (transportMode == TransportMode.BLUETOOTH) "Find BT" else "Add Wi-Fi ID",
                icon = if (transportMode == TransportMode.BLUETOOTH) {
                    Icons.AutoMirrored.Filled.BluetoothSearching
                } else {
                    Icons.Filled.Wifi
                },
                onClick = onOpenDiscovery
            )
        }

        if (searchVisible) {
            Spacer(modifier = Modifier.height(10.dp))
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search ${if (transportMode == TransportMode.BLUETOOTH) "Bluetooth" else "Wi-Fi"} chats...", color = BTColors.TextMuted) },
                singleLine = true,
                shape = RoundedCornerShape(20.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = BTColors.CyanAccent,
                    unfocusedBorderColor = BTColors.GlassBorder,
                    focusedTextColor = BTColors.TextPrimary,
                    unfocusedTextColor = BTColors.TextPrimary
                ),
                modifier = Modifier.fillMaxWidth()
            )
        }

        if (transportMode == TransportMode.BLUETOOTH && !isBluetoothEnabled) {
            Spacer(modifier = Modifier.height(10.dp))
            GlassSurface(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Filled.Bluetooth, null, tint = BTColors.WarningAmber, modifier = Modifier.size(24.dp))
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "Bluetooth is off",
                        color = BTColors.TextPrimary,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp,
                        modifier = Modifier.weight(1f)
                    )
                    FrostedPillButton(text = "Turn On", filled = true, onClick = onEnableBluetooth)
                }
            }
        } else if (transportMode == TransportMode.WIFI && !isWifiRelayConnected) {
            Spacer(modifier = Modifier.height(10.dp))
            GlassSurface(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Filled.Wifi, null, tint = BTColors.WarningAmber, modifier = Modifier.size(24.dp))
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "Wi-Fi relay offline",
                        color = BTColors.TextPrimary,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp,
                        modifier = Modifier.weight(1f)
                    )
                    FrostedPillButton(text = "Reconnect", filled = true, onClick = onReconnectRelay)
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
                        imageVector = if (transportMode == TransportMode.BLUETOOTH) {
                            Icons.AutoMirrored.Filled.BluetoothSearching
                        } else {
                            Icons.Filled.Wifi
                        },
                        contentDescription = null,
                        tint = BTColors.CyanAccent.copy(alpha = 0.72f),
                        modifier = Modifier.size(54.dp)
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = if (transportMode == TransportMode.BLUETOOTH) {
                            "No Bluetooth chats yet"
                        } else {
                            "No Wi-Fi chats yet"
                        },
                        color = BTColors.TextPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = if (transportMode == TransportMode.BLUETOOTH) {
                            "Bluetooth mode only texts & calls over Bluetooth.\nScan for a nearby device to start."
                        } else {
                            "Wi-Fi mode works on the same Wi-Fi AND across\ndifferent Wi-Fi networks using your Wi-Fi ID."
                        },
                        color = BTColors.TextSecondary,
                        fontSize = 13.sp,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(18.dp))
                    FrostedPillButton(
                        text = if (transportMode == TransportMode.BLUETOOTH) "Find Nearby BT" else "Connect by Wi-Fi ID",
                        icon = if (transportMode == TransportMode.BLUETOOTH) {
                            Icons.AutoMirrored.Filled.BluetoothSearching
                        } else {
                            Icons.Filled.Wifi
                        },
                        filled = true,
                        onClick = onOpenDiscovery
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 104.dp)
            ) {
                items(filtered, key = { "${it.transport.name}_${it.peerAddress}" }) { chat ->
                    var menuExpanded by remember { mutableStateOf(false) }
                    val isOnline = when (chat.transport) {
                        TransportMode.BLUETOOTH -> connectedBtAddresses.contains(chat.peerAddress)
                        TransportMode.WIFI -> isWifiRelayConnected
                    }

                    Box {
                        GlassSurface(
                            cornerRadius = 20.dp,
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
                                            Icon(Icons.Filled.PushPin, "Pinned", tint = BTColors.CyanAccent, modifier = Modifier.size(14.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                        }
                                        if (chat.isMuted) {
                                            Icon(Icons.AutoMirrored.Filled.VolumeOff, "Muted", tint = BTColors.TextMuted, modifier = Modifier.size(14.dp))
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
                                            text = chat.lastMessage.ifBlank { chat.peerAddress },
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

                        DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                            DropdownMenuItem(
                                text = { Text(if (chat.isPinned) "Unpin chat" else "Pin chat") },
                                onClick = {
                                    menuExpanded = false
                                    onTogglePin(chat)
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(if (chat.isMuted) "Unmute" else "Mute") },
                                onClick = {
                                    menuExpanded = false
                                    onToggleMute(chat)
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Delete chat", color = BTColors.DangerRed) },
                                onClick = {
                                    menuExpanded = false
                                    onDeleteChat(chat)
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}
