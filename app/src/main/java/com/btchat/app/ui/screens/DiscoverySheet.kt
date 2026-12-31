package com.btchat.app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BluetoothSearching
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.btchat.app.data.PeerDevice
import com.btchat.app.ui.components.AvatarBadge
import com.btchat.app.ui.components.GlassSurface
import com.btchat.app.ui.theme.BTColors

@Composable
fun DiscoveryDialog(
    pairedDevices: List<PeerDevice>,
    discoveredDevices: List<PeerDevice>,
    isDiscovering: Boolean,
    statusMessage: String,
    onDismiss: () -> Unit,
    onStartScan: () -> Unit,
    onStopScan: () -> Unit,
    onMakeDiscoverable: () -> Unit,
    onSelectPeer: (PeerDevice) -> Unit,
    onCallPeer: (PeerDevice) -> Unit
) {
    Dialog(
        onDismissRequest = {
            onStopScan()
            onDismiss()
        },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        GlassSurface(
            cornerRadius = 24.dp,
            strong = true,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
                .heightIn(max = 620.dp)
        ) {
            Column(modifier = Modifier.padding(18.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Filled.BluetoothSearching,
                        contentDescription = null,
                        tint = BTColors.CyanAccent
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Nearby Bluetooth Devices",
                        color = BTColors.TextPrimary,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = {
                        onStopScan()
                        onDismiss()
                    }) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Close",
                            tint = BTColors.TextSecondary
                        )
                    }
                }

                Text(
                    text = statusMessage,
                    color = BTColors.TextSecondary,
                    fontSize = 12.sp
                )

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { if (isDiscovering) onStopScan() else onStartScan() },
                        colors = ButtonDefaults.buttonColors(containerColor = BTColors.RoyalBlue),
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(vertical = 10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        if (isDiscovering) {
                            CircularProgressIndicator(
                                color = BTColors.CyanAccent,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Stop Scan", fontSize = 13.sp)
                        } else {
                            Icon(Icons.Filled.BluetoothSearching, null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Scan Nearby", fontSize = 13.sp)
                        }
                    }

                    OutlinedButton(
                        onClick = onMakeDiscoverable,
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(vertical = 10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Filled.Visibility, null, tint = BTColors.CyanAccent, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Discoverable", color = BTColors.TextPrimary, fontSize = 13.sp)
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (discoveredDevices.isNotEmpty()) {
                        item {
                            Text(
                                text = "DISCOVERED NEARBY",
                                color = BTColors.CyanAccent,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.sp
                            )
                        }
                        items(discoveredDevices, key = { "d_${it.address}" }) { peer ->
                            PeerRow(peer = peer, onClick = { onSelectPeer(peer) }, onCall = { onCallPeer(peer) })
                        }
                    }

                    if (pairedDevices.isNotEmpty()) {
                        item {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "PAIRED DEVICES",
                                color = BTColors.TextSecondary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.sp
                            )
                        }
                        items(pairedDevices, key = { "p_${it.address}" }) { peer ->
                            PeerRow(peer = peer, onClick = { onSelectPeer(peer) }, onCall = { onCallPeer(peer) })
                        }
                    }

                    if (pairedDevices.isEmpty() && discoveredDevices.isEmpty()) {
                        item {
                            Text(
                                text = "No devices found yet.\nTap \"Scan Nearby\" and make sure the other phone is discoverable with BT Chat open.",
                                color = BTColors.TextMuted,
                                fontSize = 13.sp,
                                modifier = Modifier.padding(vertical = 24.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PeerRow(
    peer: PeerDevice,
    onClick: () -> Unit,
    onCall: () -> Unit
) {
    GlassSurface(
        cornerRadius = 14.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AvatarBadge(name = peer.name, size = 38.dp, isOnline = peer.isConnected)
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = peer.name,
                    color = BTColors.TextPrimary,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = buildString {
                        append(peer.address)
                        if (peer.isConnected) append(" • Connected")
                        else if (peer.isPaired) append(" • Paired")
                        peer.rssi?.let { append(" • ${it} dBm") }
                    },
                    color = if (peer.isConnected) BTColors.SuccessGreen else BTColors.TextMuted,
                    fontSize = 11.sp
                )
            }
            IconButton(onClick = onCall) {
                Icon(
                    imageVector = Icons.Filled.Call,
                    contentDescription = "Call ${peer.name}",
                    tint = BTColors.CyanAccent,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}
