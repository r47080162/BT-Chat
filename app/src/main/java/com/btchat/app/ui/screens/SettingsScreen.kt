package com.btchat.app.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.btchat.app.BuildConfig
import com.btchat.app.R
import com.btchat.app.data.TransportMode
import com.btchat.app.data.UserSettings
import com.btchat.app.ui.components.FrostedPillButton
import com.btchat.app.ui.components.GlassSurface
import com.btchat.app.ui.components.TransportModePillToggle
import com.btchat.app.ui.theme.BTColors

@Composable
fun SettingsScreen(
    settings: UserSettings,
    isWifiRelayConnected: Boolean,
    onUpdateSettings: (UserSettings) -> Unit,
    onSelectTransportMode: (TransportMode) -> Unit,
    onMakeDiscoverable: () -> Unit,
    onReconnectRelay: () -> Unit,
    onRequestPermissions: () -> Unit
) {
    val clipboard = LocalClipboardManager.current
    var nameDraft by remember(settings.displayName) { mutableStateOf(settings.displayName) }
    var aboutDraft by remember(settings.about) { mutableStateOf(settings.about) }
    var relayHostDraft by remember(settings.relayHost) { mutableStateOf(settings.relayHost) }
    var relayPortDraft by remember(settings.relayPort) { mutableStateOf(settings.relayPort.toString()) }
    var copiedId by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .padding(bottom = 114.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "Settings",
            color = BTColors.TextPrimary,
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold
        )

        // App identity card with clean logo
        GlassSurface(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Image(
                    painter = painterResource(id = R.drawable.bt_chat_icon),
                    contentDescription = "BT Chat Logo",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(52.dp)
                        .clip(RoundedCornerShape(14.dp))
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "BT Chat v${BuildConfig.VERSION_NAME}",
                        color = BTColors.TextPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp
                    )
                    Text(
                        text = "Frosted Glass • BT & Cross-Wi-Fi",
                        color = BTColors.TextSecondary,
                        fontSize = 12.sp
                    )
                }
            }
        }

        // Strict Transport Mode
        GlassSurface(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Active Mode", color = BTColors.CyanAccent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Text(
                        text = if (settings.transportMode == TransportMode.BLUETOOTH) "Bluetooth only" else "Wi-Fi only",
                        color = BTColors.TextSecondary,
                        fontSize = 12.sp
                    )
                }
                TransportModePillToggle(
                    mode = settings.transportMode,
                    onSelectMode = onSelectTransportMode
                )
            }
        }

        // Cross-network Wi-Fi ID & Relay settings
        GlassSurface(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp)) {
                Text("Cross-Network Wi-Fi", color = BTColors.CyanAccent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Your Wi-Fi ID", color = BTColors.TextMuted, fontSize = 11.sp)
                        Text(settings.wifiId, color = BTColors.TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                        Text(
                            text = if (isWifiRelayConnected) "Relay connected" else "Relay disconnected",
                            color = if (isWifiRelayConnected) BTColors.SuccessGreen else BTColors.WarningAmber,
                            fontSize = 11.sp
                        )
                    }
                    FrostedPillButton(
                        text = if (copiedId) "Copied" else "Copy",
                        icon = Icons.Filled.ContentCopy,
                        onClick = {
                            clipboard.setText(AnnotatedString(settings.wifiId))
                            copiedId = true
                        }
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = relayHostDraft,
                        onValueChange = { relayHostDraft = it },
                        label = { Text("Relay Host") },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = BTColors.CyanAccent,
                            unfocusedBorderColor = BTColors.GlassBorder,
                            focusedTextColor = BTColors.TextPrimary,
                            unfocusedTextColor = BTColors.TextPrimary
                        ),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = relayPortDraft,
                        onValueChange = { relayPortDraft = it.filter(Char::isDigit).take(5) },
                        label = { Text("Port") },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = BTColors.CyanAccent,
                            unfocusedBorderColor = BTColors.GlassBorder,
                            focusedTextColor = BTColors.TextPrimary,
                            unfocusedTextColor = BTColors.TextPrimary
                        ),
                        modifier = Modifier.width(96.dp)
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FrostedPillButton(
                        text = "Save Relay",
                        icon = Icons.Filled.Save,
                        filled = true,
                        onClick = {
                            val port = relayPortDraft.toIntOrNull()?.takeIf { it in 1..65535 } ?: 1883
                            onUpdateSettings(
                                settings.copy(
                                    relayHost = relayHostDraft.trim().ifBlank { "broker.hivemq.com" },
                                    relayPort = port
                                )
                            )
                        },
                        modifier = Modifier.weight(1f)
                    )
                    FrostedPillButton(
                        text = "Reconnect",
                        icon = Icons.Filled.Refresh,
                        onClick = onReconnectRelay,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Profile settings
        GlassSurface(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp)) {
                Text("Profile", color = BTColors.CyanAccent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = nameDraft,
                    onValueChange = { nameDraft = it },
                    label = { Text("Display Name") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = BTColors.CyanAccent,
                        unfocusedBorderColor = BTColors.GlassBorder,
                        focusedTextColor = BTColors.TextPrimary,
                        unfocusedTextColor = BTColors.TextPrimary
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = aboutDraft,
                    onValueChange = { aboutDraft = it },
                    label = { Text("About") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = BTColors.CyanAccent,
                        unfocusedBorderColor = BTColors.GlassBorder,
                        focusedTextColor = BTColors.TextPrimary,
                        unfocusedTextColor = BTColors.TextPrimary
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(10.dp))
                FrostedPillButton(
                    text = "Save Profile",
                    icon = Icons.Filled.Save,
                    filled = true,
                    onClick = {
                        onUpdateSettings(
                            settings.copy(
                                displayName = nameDraft.trim().ifBlank { settings.displayName },
                                about = aboutDraft.trim()
                            )
                        )
                    },
                    modifier = Modifier.align(Alignment.End)
                )
            }
        }

        // Bluetooth & Notifications
        GlassSurface(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp)) {
                Text("Bluetooth & Alerts", color = BTColors.CyanAccent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Vibrate on new messages",
                        color = BTColors.TextPrimary,
                        fontSize = 14.sp,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(
                        checked = settings.vibrateOnMessage,
                        onCheckedChange = { onUpdateSettings(settings.copy(vibrateOnMessage = it)) },
                        colors = SwitchDefaults.colors(checkedThumbColor = BTColors.CyanAccent)
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FrostedPillButton(
                        text = "Discoverable",
                        icon = Icons.Filled.Visibility,
                        onClick = onMakeDiscoverable,
                        modifier = Modifier.weight(1f)
                    )
                    FrostedPillButton(
                        text = "Permissions",
                        icon = Icons.Filled.Security,
                        onClick = onRequestPermissions,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}
