package com.btchat.app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.automirrored.filled.BluetoothSearching
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.btchat.app.data.PeerDevice
import com.btchat.app.data.TransportMode
import com.btchat.app.ui.components.AvatarBadge
import com.btchat.app.ui.components.FrostedCircleButton
import com.btchat.app.ui.components.FrostedPillButton
import com.btchat.app.ui.components.GlassSurface
import com.btchat.app.ui.theme.BTColors

@Composable
fun DiscoveryDialog(
    transportMode: TransportMode,
    myWifiId: String,
    isRelayConnected: Boolean,
    pairedDevices: List<PeerDevice>,
    discoveredDevices: List<PeerDevice>,
    wifiLanPeers: List<PeerDevice>,
    isScanning: Boolean,
    statusMessage: String,
    onDismiss: () -> Unit,
    onStartScan: () -> Unit,
    onStopScan: () -> Unit,
    onMakeDiscoverable: () -> Unit,
    onConnectWifiId: (String) -> Unit,
    onSelectPeer: (PeerDevice) -> Unit,
    onCallPeer: (PeerDevice) -> Unit
) {
    val clipboard = LocalClipboardManager.current
    var wifiIdInput by remember { mutableStateOf("") }
    var copied by remember { mutableStateOf(false) }

    Dialog(
        onDismissRequest = {
            onStopScan()
            onDismiss()
        },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        GlassSurface(
            cornerRadius = 26.dp,
            strong = true,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
                .heightIn(max = 640.dp)
        ) {
            Column(modifier = Modifier.padding(18.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = if (transportMode == TransportMode.BLUETOOTH) {
                            Icons.AutoMirrored.Filled.BluetoothSearching
                        } else {
                            Icons.Filled.Wifi
                        },
                        contentDescription = null,
                        tint = BTColors.CyanAccent
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (transportMode == TransportMode.BLUETOOTH) "Bluetooth Devices" else "Wi-Fi Peers",
                        color = BTColors.TextPrimary,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    FrostedCircleButton(
                        icon = Icons.Filled.Close,
                        contentDescription = "Close",
                        size = 34.dp,
                        onClick = {
                            onStopScan()
                            onDismiss()
                        }
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))
                Text(text = statusMessage, color = BTColors.TextSecondary, fontSize = 12.sp)
                Spacer(modifier = Modifier.height(12.dp))

                if (transportMode == TransportMode.WIFI) {
                    // My Wi-Fi ID card (share across ANY Wi-Fi network)
                    GlassSurface(cornerRadius = 18.dp, modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("YOUR WI-FI ID (WORKS ON ANY WI-FI)", color = BTColors.TextMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                Text(myWifiId, color = BTColors.CyanAccent, fontSize = 18.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                                Text(
                                    text = if (isRelayConnected) "Cross-network relay online" else "Connecting to relay...",
                                    color = if (isRelayConnected) BTColors.SuccessGreen else BTColors.WarningAmber,
                                    fontSize = 11.sp
                                )
                            }
                            FrostedPillButton(
                                text = if (copied) "Copied" else "Copy",
                                icon = Icons.Filled.ContentCopy,
                                onClick = {
                                    clipboard.setText(AnnotatedString(myWifiId))
                                    copied = true
                                }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = wifiIdInput,
                            onValueChange = { wifiIdInput = it.uppercase() },
                            placeholder = { Text("Enter friend's Wi-Fi ID", fontSize = 13.sp, color = BTColors.TextMuted) },
                            singleLine = true,
                            shape = RoundedCornerShape(18.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = BTColors.CyanAccent,
                                unfocusedBorderColor = BTColors.GlassBorder,
                                focusedTextColor = BTColors.TextPrimary,
                                unfocusedTextColor = BTColors.TextPrimary
                            ),
                            modifier = Modifier.weight(1f)
                        )
                        FrostedPillButton(
                            text = "Add",
                            filled = true,
                            onClick = {
                                if (wifiIdInput.isNotBlank()) onConnectWifiId(wifiIdInput)
                            }
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    FrostedPillButton(
                        text = if (isScanning) "Scanning same Wi-Fi..." else "Scan Same Wi-Fi",
                        icon = Icons.Filled.Wifi,
                        onClick = { if (!isScanning) onStartScan() },
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(modifier = Modifier.height(12.dp))
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (wifiLanPeers.isNotEmpty()) {
                            item {
                                Text("ON THIS WI-FI", color = BTColors.CyanAccent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                            items(wifiLanPeers, key = { "w_${it.address}" }) { peer ->
                                PeerRow(peer = peer, onClick = { onSelectPeer(peer) }, onCall = { onCallPeer(peer) })
                            }
                        } else {
                            item {
                                Text(
                                    text = "To chat across different Wi-Fi networks, just enter the other person's BT Chat Wi-Fi ID above.",
                                    color = BTColors.TextMuted,
                                    fontSize = 12.sp,
                                    modifier = Modifier.padding(vertical = 12.dp)
                                )
                            }
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FrostedPillButton(
                            text = if (isScanning) "Stop Scan" else "Scan Nearby",
                            icon = Icons.AutoMirrored.Filled.BluetoothSearching,
                            filled = true,
                            onClick = { if (isScanning) onStopScan() else onStartScan() },
                            modifier = Modifier.weight(1f)
                        )
                        FrostedPillButton(
                            text = "Discoverable",
                            icon = Icons.Filled.Visibility,
                            onClick = onMakeDiscoverable,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    if (isScanning) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(color = BTColors.CyanAccent, strokeWidth = 2.dp, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Searching nearby Bluetooth phones...", color = BTColors.CyanAccent, fontSize = 12.sp)
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (discoveredDevices.isNotEmpty()) {
                            item { Text("DISCOVERED NEARBY", color = BTColors.CyanAccent, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                            items(discoveredDevices, key = { "d_${it.address}" }) { peer ->
                                PeerRow(peer = peer, onClick = { onSelectPeer(peer) }, onCall = { onCallPeer(peer) })
                            }
                        }
                        if (pairedDevices.isNotEmpty()) {
                            item { Text("PAIRED DEVICES", color = BTColors.TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                            items(pairedDevices, key = { "p_${it.address}" }) { peer ->
                                PeerRow(peer = peer, onClick = { onSelectPeer(peer) }, onCall = { onCallPeer(peer) })
                            }
                        }
                        if (pairedDevices.isEmpty() && discoveredDevices.isEmpty()) {
                            item {
                                Text(
                                    text = "No Bluetooth devices found yet.\nTap \"Scan Nearby\" and make sure the other phone is discoverable with BT Chat open.",
                                    color = BTColors.TextMuted,
                                    fontSize = 12.sp,
                                    modifier = Modifier.padding(vertical = 20.dp)
                                )
                            }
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
        cornerRadius = 16.dp,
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
                    text = peer.detail.ifBlank {
                        buildString {
                            append(peer.address)
                            if (peer.isConnected) append(" • Connected")
                            else if (peer.isPaired) append(" • Paired")
                            peer.rssi?.let { append(" • ${it} dBm") }
                        }
                    },
                    color = if (peer.isConnected) BTColors.SuccessGreen else BTColors.TextMuted,
                    fontSize = 11.sp
                )
            }
            FrostedCircleButton(
                icon = Icons.Filled.Call,
                contentDescription = "Call ${peer.name}",
                tint = BTColors.CyanAccent,
                size = 36.dp,
                onClick = onCall
            )
        }
    }
}
