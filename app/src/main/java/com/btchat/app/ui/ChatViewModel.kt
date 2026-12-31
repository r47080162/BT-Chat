package com.btchat.app.ui

import android.app.Application
import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.btchat.app.BTChatApp
import com.btchat.app.calling.ActiveCallState
import com.btchat.app.data.CallLogEntity
import com.btchat.app.data.ChatEntity
import com.btchat.app.data.MessageEntity
import com.btchat.app.data.MessageStatus
import com.btchat.app.data.PeerDevice
import com.btchat.app.data.StatusEntity
import com.btchat.app.data.TransportMode
import com.btchat.app.data.UserSettings
import com.btchat.app.transport.IncomingPacketEvent
import com.btchat.app.transport.PacketType
import com.btchat.app.transport.WirePacket
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.UUID

data class OpenChatKey(
    val peerAddress: String,
    val peerName: String,
    val transport: TransportMode
)

class ChatViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as BTChatApp
    private val store = app.store
    val btTransport = app.btTransport
    val wifiTransport = app.wifiTransport
    val callManager = app.callManager

    val chats: StateFlow<List<ChatEntity>> = store.chats
    val messages: StateFlow<List<MessageEntity>> = store.messages
    val callLogs: StateFlow<List<CallLogEntity>> = store.callLogs
    val statuses: StateFlow<List<StatusEntity>> = store.statuses
    val settings: StateFlow<UserSettings> = store.settings

    val isBluetoothEnabled: StateFlow<Boolean> = btTransport.isBluetoothEnabled
    val isBtDiscovering: StateFlow<Boolean> = btTransport.isDiscovering
    val pairedDevices: StateFlow<List<PeerDevice>> = btTransport.pairedDevices
    val discoveredDevices: StateFlow<List<PeerDevice>> = btTransport.discoveredDevices
    val connectedBtAddresses: StateFlow<Set<String>> = btTransport.connectedAddresses
    val btStatusMessage: StateFlow<String> = btTransport.statusMessage

    val isWifiRelayConnected: StateFlow<Boolean> = wifiTransport.isRelayConnected
    val isWifiScanning: StateFlow<Boolean> = wifiTransport.isScanning
    val wifiLanPeers: StateFlow<List<PeerDevice>> = wifiTransport.lanPeers
    val wifiStatusMessage: StateFlow<String> = wifiTransport.statusMessage

    val activeCall: StateFlow<ActiveCallState> = callManager.state

    private val _selectedChat = MutableStateFlow<OpenChatKey?>(null)
    val selectedChat: StateFlow<OpenChatKey?> = _selectedChat.asStateFlow()

    private val _typingPeers = MutableStateFlow<Set<String>>(emptySet())
    val typingPeers: StateFlow<Set<String>> = _typingPeers.asStateFlow()

    private val _noticeMessage = MutableStateFlow<String?>(null)
    val noticeMessage: StateFlow<String?> = _noticeMessage.asStateFlow()

    init {
        viewModelScope.launch { btTransport.incomingPackets.collect { handleIncoming(it) } }
        viewModelScope.launch { wifiTransport.incomingPackets.collect { handleIncoming(it) } }
    }

    private fun handleIncoming(event: IncomingPacketEvent) {
        val pkt = event.packet
        val transport = event.transport
        val openKey = _selectedChat.value
        val isOpen = openKey != null &&
            openKey.transport == transport &&
            openKey.peerAddress.equals(event.peerAddress, ignoreCase = true)

        when (pkt.type) {
            PacketType.HELLO -> {
                store.upsertChat(event.peerAddress, event.peerName, transport)
            }
            PacketType.TEXT -> {
                store.addMessage(
                    MessageEntity(
                        id = pkt.id,
                        peerAddress = event.peerAddress,
                        text = pkt.body,
                        isOutgoing = false,
                        timestamp = pkt.timestamp,
                        transport = transport,
                        status = MessageStatus.DELIVERED
                    ),
                    peerName = event.peerName,
                    incrementUnread = !isOpen
                )
                viewModelScope.launch {
                    val ack = WirePacket(
                        id = UUID.randomUUID().toString(),
                        type = PacketType.ACK,
                        senderName = settings.value.displayName,
                        body = pkt.id
                    )
                    if (transport == TransportMode.BLUETOOTH) {
                        btTransport.sendPacket(event.peerAddress, ack)
                    } else {
                        wifiTransport.sendPacket(event.peerAddress, ack)
                    }
                }
                if (!isOpen && settings.value.vibrateOnMessage) {
                    vibrateBriefly()
                }
            }
            PacketType.ACK -> {
                if (pkt.body.isNotBlank()) {
                    store.updateMessageStatus(pkt.body, MessageStatus.DELIVERED)
                }
            }
            PacketType.TYPING -> {
                val key = "${transport.name}:${event.peerAddress}"
                _typingPeers.value = _typingPeers.value + key
                viewModelScope.launch {
                    delay(2500L)
                    _typingPeers.value = _typingPeers.value - key
                }
            }
            PacketType.STATUS -> {
                store.addStatus(
                    StatusEntity(
                        id = pkt.id,
                        peerAddress = event.peerAddress,
                        peerName = event.peerName,
                        text = pkt.body,
                        timestamp = pkt.timestamp,
                        transport = transport,
                        isMine = false,
                        isViewed = false
                    )
                )
            }
            PacketType.CALL_OFFER -> {
                callManager.handleIncomingOffer(event.peerAddress, event.peerName, transport, pkt)
            }
            PacketType.CALL_ANSWER -> {
                callManager.handleIncomingAnswer(event.peerAddress, transport, pkt)
            }
            PacketType.CALL_REJECT -> {
                callManager.handleRemoteRejectOrEnd(event.peerAddress, "Call declined")
            }
            PacketType.CALL_END -> {
                callManager.handleRemoteRejectOrEnd(event.peerAddress, "Call ended")
            }
            PacketType.AUDIO_FRAME -> {
                if (transport == TransportMode.WIFI) {
                    callManager.handleIncomingAudioFrame(event.peerAddress, pkt.body)
                }
            }
        }
    }

    fun startTransports() {
        btTransport.registerAndStart()
        wifiTransport.start()
    }

    fun setTransportMode(mode: TransportMode) {
        val current = settings.value
        if (current.transportMode == mode) return
        store.updateSettings(current.copy(transportMode = mode))
        if (mode == TransportMode.BLUETOOTH) {
            btTransport.refreshPairedDevices()
            btTransport.startServer()
        } else {
            wifiTransport.start()
        }
    }

    fun refreshPairedDevices() = btTransport.refreshPairedDevices()
    fun startBtDiscovery() = btTransport.startDiscovery()
    fun stopBtDiscovery() = btTransport.stopDiscovery()
    fun scanWifiLan() = wifiTransport.scanLanPeers()
    fun restartWifiRelay() = wifiTransport.restartRelay()

    fun openChat(peerAddress: String, peerName: String, transport: TransportMode) {
        store.upsertChat(peerAddress, peerName, transport)
        store.markChatRead(peerAddress, transport)
        _selectedChat.value = OpenChatKey(peerAddress, peerName, transport)
        if (transport == TransportMode.BLUETOOTH) {
            viewModelScope.launch { btTransport.connectToPeer(peerAddress) }
        }
    }

    fun addWifiPeerById(rawId: String) {
        val id = rawId.trim().uppercase()
        if (id.length < 4) {
            showNotice("Enter a valid BT Chat Wi-Fi ID (e.g. BT-4K9M2X)")
            return
        }
        if (id.equals(settings.value.wifiId, ignoreCase = true)) {
            showNotice("That's your own Wi-Fi ID")
            return
        }
        val name = wifiTransport.getPeerName(id)
        store.upsertChat(id, name, TransportMode.WIFI)
        _selectedChat.value = OpenChatKey(id, name, TransportMode.WIFI)
        viewModelScope.launch {
            wifiTransport.sendPacket(
                id,
                WirePacket(type = PacketType.HELLO, senderName = settings.value.displayName, body = "BTChat")
            )
        }
    }

    fun closeChat() {
        _selectedChat.value = null
    }

    /**
     * STRICT transport routing:
     * - In BLUETOOTH mode, messages can ONLY be sent over Bluetooth RFCOMM.
     * - In WIFI mode, messages can ONLY be sent over Wi-Fi (LAN TCP or cross-network relay).
     */
    fun sendMessage(peerAddress: String, peerName: String, chatTransport: TransportMode, text: String) {
        val activeMode = settings.value.transportMode
        if (activeMode != chatTransport) {
            val needed = if (chatTransport == TransportMode.BLUETOOTH) "Bluetooth" else "Wi-Fi"
            val currentLabel = if (activeMode == TransportMode.BLUETOOTH) "Bluetooth" else "Wi-Fi"
            showNotice("You're in $currentLabel mode. Switch to $needed mode to text this contact.")
            return
        }
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return

        val msgId = UUID.randomUUID().toString()
        val now = System.currentTimeMillis()
        val message = MessageEntity(
            id = msgId,
            peerAddress = peerAddress,
            text = trimmed,
            isOutgoing = true,
            timestamp = now,
            transport = activeMode,
            status = MessageStatus.SENDING
        )
        store.addMessage(message, peerName = peerName, incrementUnread = false)

        viewModelScope.launch {
            val pkt = WirePacket(
                id = msgId,
                type = PacketType.TEXT,
                senderName = settings.value.displayName,
                body = trimmed,
                timestamp = now
            )
            val ok = when (activeMode) {
                TransportMode.BLUETOOTH -> btTransport.sendPacket(peerAddress, pkt)
                TransportMode.WIFI -> wifiTransport.sendPacket(peerAddress, pkt)
            }
            store.updateMessageStatus(msgId, if (ok) MessageStatus.SENT else MessageStatus.FAILED)
            if (!ok) {
                showNotice(
                    if (activeMode == TransportMode.BLUETOOTH) {
                        "Bluetooth send failed — make sure BT is on and peer has BT Chat open"
                    } else {
                        "Wi-Fi send failed — check your Wi-Fi / internet connection"
                    }
                )
            }
        }
    }

    fun sendTyping(peerAddress: String, chatTransport: TransportMode) {
        if (settings.value.transportMode != chatTransport) return
        viewModelScope.launch {
            val pkt = WirePacket(type = PacketType.TYPING, senderName = settings.value.displayName)
            when (chatTransport) {
                TransportMode.BLUETOOTH -> if (btTransport.isConnected(peerAddress)) btTransport.sendPacket(peerAddress, pkt)
                TransportMode.WIFI -> wifiTransport.sendPacket(peerAddress, pkt)
            }
        }
    }

    fun postStatus(text: String) {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return
        val activeMode = settings.value.transportMode
        val id = UUID.randomUUID().toString()
        val now = System.currentTimeMillis()
        val myName = settings.value.displayName.ifBlank { Build.MODEL }
        store.addStatus(
            StatusEntity(
                id = id,
                peerAddress = "SELF",
                peerName = myName,
                text = trimmed,
                timestamp = now,
                transport = activeMode,
                isMine = true,
                isViewed = true
            )
        )
        viewModelScope.launch {
            val pkt = WirePacket(
                id = id,
                type = PacketType.STATUS,
                senderName = myName,
                body = trimmed,
                timestamp = now
            )
            when (activeMode) {
                TransportMode.BLUETOOTH -> btTransport.broadcastPacket(pkt)
                TransportMode.WIFI -> {
                    val wifiIds = chats.value.filter { it.transport == TransportMode.WIFI }.map { it.peerAddress }.toSet()
                    wifiTransport.broadcastStatus(pkt, wifiIds)
                }
            }
        }
    }

    fun markStatusViewed(statusId: String) = store.markStatusViewed(statusId)

    fun startVoiceCall(peerAddress: String, peerName: String, chatTransport: TransportMode) {
        val activeMode = settings.value.transportMode
        if (activeMode != chatTransport) {
            val needed = if (chatTransport == TransportMode.BLUETOOTH) "Bluetooth" else "Wi-Fi"
            showNotice("Switch to $needed mode to call this contact.")
            return
        }
        callManager.startOutgoingCall(peerAddress, peerName, activeMode)
    }

    fun togglePin(peerAddress: String, transport: TransportMode) = store.togglePin(peerAddress, transport)
    fun toggleMute(peerAddress: String, transport: TransportMode) = store.toggleMute(peerAddress, transport)
    fun clearChat(peerAddress: String, transport: TransportMode) = store.clearChat(peerAddress, transport)
    fun deleteChat(peerAddress: String, transport: TransportMode) {
        store.deleteChat(peerAddress, transport)
        val open = _selectedChat.value
        if (open != null && open.peerAddress == peerAddress && open.transport == transport) {
            _selectedChat.value = null
        }
    }
    fun toggleStar(messageId: String) = store.toggleStar(messageId)
    fun clearCallLogs() = store.clearCallLogs()

    fun updateSettings(newSettings: UserSettings) {
        val relayChanged = newSettings.relayHost != settings.value.relayHost || newSettings.relayPort != settings.value.relayPort
        store.updateSettings(newSettings)
        if (relayChanged) {
            wifiTransport.restartRelay()
        }
    }

    fun clearNotice() {
        _noticeMessage.value = null
    }

    private fun showNotice(msg: String) {
        _noticeMessage.value = msg
    }

    private fun vibrateBriefly() {
        runCatching {
            val ctx = app.applicationContext
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = ctx.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
                vm.defaultVibrator.vibrate(VibrationEffect.createOneShot(80, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION")
                val v = ctx.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
                v.vibrate(VibrationEffect.createOneShot(80, VibrationEffect.DEFAULT_AMPLITUDE))
            }
        }
    }
}
