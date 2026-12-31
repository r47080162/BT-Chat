package com.btchat.app.ui.screens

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CallMade
import androidx.compose.material.icons.automirrored.filled.CallMissed
import androidx.compose.material.icons.automirrored.filled.CallReceived
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.btchat.app.data.CallDirection
import com.btchat.app.data.CallLogEntity
import com.btchat.app.data.StatusEntity
import com.btchat.app.data.TransportMode
import com.btchat.app.ui.components.AvatarBadge
import com.btchat.app.ui.components.FrostedCircleButton
import com.btchat.app.ui.components.FrostedPillButton
import com.btchat.app.ui.components.GlassSurface
import com.btchat.app.ui.components.formatDuration
import com.btchat.app.ui.components.formatTime
import com.btchat.app.ui.theme.BTColors

@Composable
fun UpdatesScreen(
    statuses: List<StatusEntity>,
    transportMode: TransportMode,
    onPostStatus: (String) -> Unit,
    onMarkViewed: (String) -> Unit
) {
    var showPostDialog by remember { mutableStateOf(false) }
    var draft by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(horizontal = 16.dp)
    ) {
        Spacer(modifier = Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Updates",
                color = BTColors.TextPrimary,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
            FrostedPillButton(
                text = "New",
                icon = Icons.Filled.Add,
                filled = true,
                onClick = { showPostDialog = true }
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "Shared strictly via ${if (transportMode == TransportMode.BLUETOOTH) "Bluetooth" else "Wi-Fi"} • expires after 24h.",
            color = BTColors.TextSecondary,
            fontSize = 12.sp
        )
        Spacer(modifier = Modifier.height(14.dp))

        if (statuses.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "No updates yet.\nPost a status to share with connected peers.",
                    color = BTColors.TextMuted,
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 104.dp)
            ) {
                items(statuses, key = { it.id }) { status ->
                    GlassSurface(
                        cornerRadius = 18.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onMarkViewed(status.id) }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AvatarBadge(name = if (status.isMine) "Me" else status.peerName, size = 44.dp)
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = if (status.isMine) "My Status" else status.peerName,
                                        color = BTColors.TextPrimary,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 14.sp,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Icon(
                                        imageVector = if (status.transport == TransportMode.BLUETOOTH) Icons.Filled.Bluetooth else Icons.Filled.Wifi,
                                        contentDescription = null,
                                        tint = BTColors.CyanAccent,
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = formatTime(status.timestamp),
                                        color = BTColors.TextMuted,
                                        fontSize = 11.sp
                                    )
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = status.text,
                                    color = BTColors.TextSecondary,
                                    fontSize = 13.sp
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showPostDialog) {
        AlertDialog(
            onDismissRequest = { showPostDialog = false },
            title = { Text("Post ${if (transportMode == TransportMode.BLUETOOTH) "Bluetooth" else "Wi-Fi"} Status") },
            text = {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    placeholder = { Text("What's on your mind?") },
                    maxLines = 4
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    if (draft.isNotBlank()) {
                        onPostStatus(draft)
                        draft = ""
                        showPostDialog = false
                    }
                }) {
                    Text("Share")
                }
            },
            dismissButton = {
                TextButton(onClick = { showPostDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
fun CallsScreen(
    callLogs: List<CallLogEntity>,
    onCallPeer: (String, String, TransportMode) -> Unit,
    onClearLogs: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(horizontal = 16.dp)
    ) {
        Spacer(modifier = Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Calls",
                color = BTColors.TextPrimary,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
            if (callLogs.isNotEmpty()) {
                FrostedCircleButton(
                    icon = Icons.Filled.DeleteSweep,
                    contentDescription = "Clear call log",
                    size = 38.dp,
                    onClick = onClearLogs
                )
            }
        }
        Spacer(modifier = Modifier.height(10.dp))

        if (callLogs.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "No calls yet.\nOpen a chat or scan peers to place a Bluetooth or Wi-Fi call.",
                    color = BTColors.TextMuted,
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 104.dp)
            ) {
                items(callLogs, key = { it.id }) { log ->
                    GlassSurface(
                        cornerRadius = 18.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AvatarBadge(name = log.peerName, size = 44.dp)
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = log.peerName,
                                    color = if (log.direction == CallDirection.MISSED) BTColors.DangerRed else BTColors.TextPrimary,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 15.sp
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    val (dirIcon, dirColor) = when (log.direction) {
                                        CallDirection.OUTGOING -> Icons.AutoMirrored.Filled.CallMade to BTColors.CyanAccent
                                        CallDirection.INCOMING -> Icons.AutoMirrored.Filled.CallReceived to BTColors.SuccessGreen
                                        CallDirection.MISSED -> Icons.AutoMirrored.Filled.CallMissed to BTColors.DangerRed
                                    }
                                    Icon(dirIcon, null, tint = dirColor, modifier = Modifier.size(14.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = buildString {
                                            append(if (log.transport == TransportMode.BLUETOOTH) "BT • " else "Wi-Fi • ")
                                            append(formatTime(log.timestamp))
                                            if (log.durationSeconds > 0) {
                                                append(" • ")
                                                append(formatDuration(log.durationSeconds))
                                            }
                                        },
                                        color = BTColors.TextSecondary,
                                        fontSize = 12.sp
                                    )
                                }
                            }
                            FrostedCircleButton(
                                icon = Icons.Filled.Call,
                                contentDescription = "Call back",
                                tint = BTColors.CyanAccent,
                                size = 38.dp,
                                onClick = { onCallPeer(log.peerAddress, log.peerName, log.transport) }
                            )
                        }
                    }
                }
            }
        }
    }
}
