package com.btchat.app

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.content.Intent
import android.os.Build
import android.os.Bundle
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
import androidx.lifecycle.viewmodel.compose.viewModel
import com.btchat.app.calling.CallPhase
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
    val chats by vm.chats.collectAsState()
    val messages by vm.messages.collectAsState()
    val callLogs by vm.callLogs.collectAsState()
    val statuses by vm.statuses.collectAsState()
    val settings by vm.settings.collectAsState()
    val isBluetoothEnabled by vm.isBluetoothEnabled.collectAsState()
    val isDiscovering by vm.isDiscovering.collectAsState()
    val pairedDevices by vm.pairedDevices.collectAsState()
    val discoveredDevices by vm.discoveredDevices.collectAsState()
    val connectedAddresses by vm.connectedAddresses.collectAsState()
    val statusMessage by vm.statusMessage.collectAsState()
    val activeCall by vm.activeCall.collectAsState()
    val selectedPeerAddress by vm.selectedPeerAddress.collectAsState()
    val typingPeers by vm.typingPeers.collectAsState()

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
        vm.startBluetooth()
    }

    val enableBtLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        vm.startBluetooth()
    }

    val discoverableLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        vm.startBluetooth()
    }

    LaunchedEffect(Unit) {
        permissionLauncher.launch(requiredPermissions)
    }

    val requestEnableBt: () -> Unit = {
        runCatching {
            enableBtLauncher.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
        }
    }

    val requestDiscoverable: () -> Unit = {
        runCatching {
            val intent = Intent(BluetoothAdapter.ACTION_REQUEST_DISCOVERABLE).apply {
                putExtra(BluetoothAdapter.EXTRA_DISCOVERABLE_DURATION, 300)
            }
            discoverableLauncher.launch(intent)
        }
    }

    // Active / Incoming Call Screen takes priority over everything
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

    // Open chat detail screen
    val openAddr = selectedPeerAddress
    if (openAddr != null) {
        val chat = chats.firstOrNull { it.peerAddress.equals(openAddr, ignoreCase = true) }
        val peerName = chat?.peerName ?: vm.transport.getPeerName(openAddr)
        val chatMessages = messages.filter { it.peerAddress.equals(openAddr, ignoreCase = true) }
        ChatDetailScreen(
            peerAddress = openAddr,
            peerName = peerName,
            isConnected = connectedAddresses.contains(openAddr),
            isTyping = typingPeers.contains(openAddr),
            messages = chatMessages,
            onBack = { vm.closeChat() },
            onSendMessage = { text -> vm.sendMessage(openAddr, peerName, text) },
            onTyping = { vm.sendTyping(openAddr) },
            onStartCall = { vm.startVoiceCall(openAddr, peerName) },
            onToggleStar = { vm.toggleStar(it) },
            onClearChat = { vm.clearChat(openAddr) },
            onReconnect = { vm.openChat(openAddr, peerName) }
        )
        return
    }

    val unreadChatsCount = chats.count { it.unreadCount > 0 }

    GlassBackdrop {
        Box(modifier = Modifier.fillMaxSize()) {
            when (selectedTab) {
                MainTab.CHATS -> ChatsHomeScreen(
                    chats = chats,
                    connectedAddresses = connectedAddresses,
                    isBluetoothEnabled = isBluetoothEnabled,
                    statusMessage = statusMessage,
                    onOpenChat = { vm.openChat(it.peerAddress, it.peerName) },
                    onOpenDiscovery = {
                        vm.refreshPairedDevices()
                        showDiscovery = true
                    },
                    onEnableBluetooth = requestEnableBt,
                    onTogglePin = { vm.togglePin(it) },
                    onToggleMute = { vm.toggleMute(it) },
                    onDeleteChat = { vm.deleteChat(it) }
                )

                MainTab.UPDATES -> UpdatesScreen(
                    statuses = statuses,
                    onPostStatus = { vm.postStatus(it) },
                    onMarkViewed = { vm.markStatusViewed(it) }
                )

                MainTab.CALLS -> CallsScreen(
                    callLogs = callLogs,
                    onCallPeer = { addr, name -> vm.startVoiceCall(addr, name) },
                    onClearLogs = { vm.clearCallLogs() }
                )

                MainTab.SETTINGS -> SettingsScreen(
                    settings = settings,
                    onUpdateSettings = { vm.updateSettings(it) },
                    onMakeDiscoverable = requestDiscoverable,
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
            pairedDevices = pairedDevices,
            discoveredDevices = discoveredDevices,
            isDiscovering = isDiscovering,
            statusMessage = statusMessage,
            onDismiss = { showDiscovery = false },
            onStartScan = { vm.startDiscovery() },
            onStopScan = { vm.stopDiscovery() },
            onMakeDiscoverable = requestDiscoverable,
            onSelectPeer = { peer ->
                showDiscovery = false
                vm.stopDiscovery()
                vm.openChat(peer.address, peer.name)
            },
            onCallPeer = { peer ->
                showDiscovery = false
                vm.stopDiscovery()
                vm.startVoiceCall(peer.address, peer.name)
            }
        )
    }
}
