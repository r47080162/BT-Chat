package com.btchat.app

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import com.btchat.app.calling.CallPhase
import com.btchat.app.data.TransportMode
import com.btchat.app.ui.ChatViewModel
import com.btchat.app.ui.components.FloatingPillNavBar
import com.btchat.app.ui.components.GlassBackdrop
import com.btchat.app.ui.components.MainTab
import com.btchat.app.ui.screens.CallScreen
import com.btchat.app.ui.screens.CallsScreen
import com.btchat.app.ui.screens.ChatDetailScreen
import com.btchat.app.ui.screens.ChatsHomeScreen
import com.btchat.app.ui.screens.DiscoveryDialog
import com.btchat.app.ui.screens.SettingsScreen
import com.btchat.app.ui.screens.UpdatesScreen
import com.btchat.app.ui.theme.BTChatTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            BTChatTheme {
                BTChatRoot()
            }
        }
    }
}

@Composable
private fun BTChatRoot(vm: ChatViewModel = viewModel()) {
    val context = LocalContext.current
    val chats by vm.chats.collectAsState()
    val messages by vm.messages.collectAsState()
    val callLogs by vm.callLogs.collectAsState()
    val statuses by vm.statuses.collectAsState()
    val settings by vm.settings.collectAsState()

    val isBluetoothEnabled by vm.isBluetoothEnabled.collectAsState()
    val isBtDiscovering by vm.isBtDiscovering.collectAsState()
    val pairedDevices by vm.pairedDevices.collectAsState()
    val discoveredDevices by vm.discoveredDevices.collectAsState()
    val connectedBtAddresses by vm.connectedBtAddresses.collectAsState()
    val btStatusMessage by vm.btStatusMessage.collectAsState()

    val isWifiRelayConnected by vm.isWifiRelayConnected.collectAsState()
    val isWifiScanning by vm.isWifiScanning.collectAsState()
    val wifiLanPeers by vm.wifiLanPeers.collectAsState()
    val wifiStatusMessage by vm.wifiStatusMessage.collectAsState()

    val activeCall by vm.activeCall.collectAsState()
    val selectedChat by vm.selectedChat.collectAsState()
    val typingPeers by vm.typingPeers.collectAsState()
    val noticeMessage by vm.noticeMessage.collectAsState()

    var selectedTab by remember { mutableStateOf(MainTab.CHATS) }
    var showDiscovery by remember { mutableStateOf(false) }

    val requiredPermissions = remember {
        buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                add(Manifest.permission.BLUETOOTH_SCAN)
                add(Manifest.permission.BLUETOOTH_CONNECT)
                add(Manifest.permission.BLUETOOTH_ADVERTISE)
            } else {
                add(Manifest.permission.ACCESS_FINE_LOCATION)
            }
            add(Manifest.permission.RECORD_AUDIO)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }.toTypedArray()
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        vm.startTransports()
    }

    val enableBtLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        vm.startTransports()
    }

    val discoverableLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        vm.startTransports()
    }

    LaunchedEffect(Unit) {
        permissionLauncher.launch(requiredPermissions)
    }

    LaunchedEffect(noticeMessage) {
        noticeMessage?.let { msg ->
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            vm.clearNotice()
        }
    }

    val requestEnableBt: () -> Unit = {
        runCatching { enableBtLauncher.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)) }
    }

    val requestDiscoverable: () -> Unit = {
        runCatching {
            val intent = Intent(BluetoothAdapter.ACTION_REQUEST_DISCOVERABLE).apply {
                putExtra(BluetoothAdapter.EXTRA_DISCOVERABLE_DURATION, 300)
            }
            discoverableLauncher.launch(intent)
        }
    }

    val activeMode = settings.transportMode
    val activeStatusText = if (activeMode == TransportMode.BLUETOOTH) btStatusMessage else wifiStatusMessage

    if (activeCall.phase != CallPhase.IDLE) {
        CallScreen(
            callState = activeCall,
            onAnswer = { vm.callManager.answerCall() },
            onReject = { vm.callManager.rejectCall() },
            onEndCall = { vm.callManager.endCall() },
            onToggleMute = { vm.callManager.toggleMute() },
            onToggleSpeaker = { vm.callManager.toggleSpeaker() }
        )
        return
    }

    val openKey = selectedChat
    if (openKey != null) {
        val chat = chats.firstOrNull {
            it.peerAddress.equals(openKey.peerAddress, ignoreCase = true) && it.transport == openKey.transport
        }
        val peerName = chat?.peerName ?: openKey.peerName
        val chatMessages = messages.filter {
            it.peerAddress.equals(openKey.peerAddress, ignoreCase = true) && it.transport == openKey.transport
        }
        val isOnline = when (openKey.transport) {
            TransportMode.BLUETOOTH -> connectedBtAddresses.contains(openKey.peerAddress)
            TransportMode.WIFI -> isWifiRelayConnected
        }
        ChatDetailScreen(
            peerAddress = openKey.peerAddress,
            peerName = peerName,
            chatTransport = openKey.transport,
            activeTransportMode = activeMode,
            isConnected = isOnline,
            isTyping = typingPeers.contains("${openKey.transport.name}:${openKey.peerAddress}"),
            messages = chatMessages,
            onBack = { vm.closeChat() },
            onSendMessage = { text -> vm.sendMessage(openKey.peerAddress, peerName, openKey.transport, text) },
            onTyping = { vm.sendTyping(openKey.peerAddress, openKey.transport) },
            onStartCall = { vm.startVoiceCall(openKey.peerAddress, peerName, openKey.transport) },
            onSwitchMode = { vm.setTransportMode(it) },
            onToggleStar = { vm.toggleStar(it) },
            onClearChat = { vm.clearChat(openKey.peerAddress, openKey.transport) },
            onReconnect = { vm.openChat(openKey.peerAddress, peerName, openKey.transport) }
        )
        return
    }

    val unreadChatsCount = chats.count { it.unreadCount > 0 }

    GlassBackdrop {
        Box(modifier = Modifier.fillMaxSize()) {
            when (selectedTab) {
                MainTab.CHATS -> ChatsHomeScreen(
                    chats = chats,
                    transportMode = activeMode,
                    connectedBtAddresses = connectedBtAddresses,
                    isBluetoothEnabled = isBluetoothEnabled,
                    isWifiRelayConnected = isWifiRelayConnected,
                    statusMessage = activeStatusText,
                    onSelectTransportMode = { vm.setTransportMode(it) },
                    onOpenChat = { vm.openChat(it.peerAddress, it.peerName, it.transport) },
                    onOpenDiscovery = {
                        if (activeMode == TransportMode.BLUETOOTH) vm.refreshPairedDevices()
                        showDiscovery = true
                    },
                    onEnableBluetooth = requestEnableBt,
                    onReconnectRelay = { vm.restartWifiRelay() },
                    onTogglePin = { vm.togglePin(it.peerAddress, it.transport) },
                    onToggleMute = { vm.toggleMute(it.peerAddress, it.transport) },
                    onDeleteChat = { vm.deleteChat(it.peerAddress, it.transport) }
                )

                MainTab.UPDATES -> UpdatesScreen(
                    statuses = statuses,
                    transportMode = activeMode,
                    onPostStatus = { vm.postStatus(it) },
                    onMarkViewed = { vm.markStatusViewed(it) }
                )

                MainTab.CALLS -> CallsScreen(
                    callLogs = callLogs,
                    onCallPeer = { addr, name, transport -> vm.startVoiceCall(addr, name, transport) },
                    onClearLogs = { vm.clearCallLogs() }
                )

                MainTab.SETTINGS -> SettingsScreen(
                    settings = settings,
                    isWifiRelayConnected = isWifiRelayConnected,
                    onUpdateSettings = { vm.updateSettings(it) },
                    onSelectTransportMode = { vm.setTransportMode(it) },
                    onMakeDiscoverable = requestDiscoverable,
                    onReconnectRelay = { vm.restartWifiRelay() },
                    onRequestPermissions = { permissionLauncher.launch(requiredPermissions) }
                )
            }

            FloatingPillNavBar(
                selectedTab = selectedTab,
                unreadChatsCount = unreadChatsCount,
                onSelectTab = { selectedTab = it },
                modifier = Modifier.align(Alignment.BottomCenter)
            )
        }
    }

    if (showDiscovery) {
        DiscoveryDialog(
            transportMode = activeMode,
            myWifiId = settings.wifiId,
            isRelayConnected = isWifiRelayConnected,
            pairedDevices = pairedDevices,
            discoveredDevices = discoveredDevices,
            wifiLanPeers = wifiLanPeers,
            isScanning = if (activeMode == TransportMode.BLUETOOTH) isBtDiscovering else isWifiScanning,
            statusMessage = activeStatusText,
            onDismiss = { showDiscovery = false },
            onStartScan = {
                if (activeMode == TransportMode.BLUETOOTH) vm.startBtDiscovery() else vm.scanWifiLan()
            },
            onStopScan = { vm.stopBtDiscovery() },
            onMakeDiscoverable = requestDiscoverable,
            onConnectWifiId = { id ->
                showDiscovery = false
                vm.addWifiPeerById(id)
            },
            onSelectPeer = { peer ->
                showDiscovery = false
                vm.stopBtDiscovery()
                vm.openChat(peer.address, peer.name, peer.transport)
            },
            onCallPeer = { peer ->
                showDiscovery = false
                vm.stopBtDiscovery()
                vm.startVoiceCall(peer.address, peer.name, peer.transport)
            }
        )
    }
}
