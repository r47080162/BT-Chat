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
import com.btchat.app.data.UserSettings
import com.btchat.app.transport.PacketType
import com.btchat.app.transport.WirePacket
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.UUID

class ChatViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as BTChatApp
    private val store = app.store
    val transport = app.transport
    val callManager = app.callManager

    val chats: StateFlow<List<ChatEntity>> = store.chats
    val messages: StateFlow<List<MessageEntity>> = store.messages
    val callLogs: StateFlow<List<CallLogEntity>> = store.callLogs
    val statuses: StateFlow<List<StatusEntity>> = store.statuses
    val settings: StateFlow<UserSettings> = store.settings

    val isBluetoothSupported: StateFlow<Boolean> = transport.isBluetoothSupported
    val isBluetoothEnabled: StateFlow<Boolean> = transport.isBluetoothEnabled
    val isDiscovering: StateFlow<Boolean> = transport.isDiscovering
    val pairedDevices: StateFlow<List<PeerDevice>> = transport.pairedDevices
    val discoveredDevices: StateFlow<List<PeerDevice>> = transport.discoveredDevices
    val connectedAddresses: StateFlow<Set<String>> = transport.connectedAddresses
    val statusMessage: StateFlow<String> = transport.statusMessage
    val activeCall: StateFlow<ActiveCallState> = callManager.state

    private val _selectedPeerAddress = MutableStateFlow<String?>(null)
    val selectedPeerAddress: StateFlow<String?> = _selectedPeerAddress.asStateFlow()

    private val _typingPeers = MutableStateFlow<Set<String>>(emptySet())
    val typingPeers: StateFlow<Set<String>> = _typingPeers.asStateFlow()

    init {
        viewModelScope.launch {
            transport.incomingPackets.collect { event ->
                val pkt = event.packet
                when (pkt.type) {
                    PacketType.HELLO -> {
                        store.upsertChat(event.peerAddress, event.peerName)
                    }
                    PacketType.TEXT -> {
                        val isOpen = _selectedPeerAddress.value.equals(event.peerAddress, ignoreCase = true)
                        store.addMessage(
                            MessageEntity(
                                id = pkt.id,
                                peerAddress = event.peerAddress,
                                text = pkt.body,
                                isOutgoing = false,
                                timestamp = pkt.timestamp,
                                status = MessageStatus.DELIVERED
                            ),
                            peerName = event.peerName,
                            incrementUnread = !isOpen
                        )
                        // Send delivery ACK back
                        launch {
                            transport.sendPacket(
                                event.peerAddress,
                                WirePacket(
                                    id = UUID.randomUUID().toString(),
                                    type = PacketType.ACK,
                                    senderName = settings.value.displayName,
                                    body = pkt.id
                                )
                            )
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
                        val addr = event.peerAddress
                        _typingPeers.value = _typingPeers.value + addr
                        launch {
                            delay(2500L)
                            _typingPeers.value = _typingPeers.value - addr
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
                                isMine = false,
                                isViewed = false
                            )
                        )
                    }
                    PacketType.CALL_OFFER -> {
                        callManager.handleIncomingOffer(event.peerAddress, event.peerName, pkt)
                    }
                    PacketType.CALL_ANSWER -> {
                        callManager.handleIncomingAnswer(event.peerAddress, pkt)
                    }
                    PacketType.CALL_REJECT -> {
                        callManager.handleRemoteRejectOrEnd(event.peerAddress, "Call declined")
                    }
                    PacketType.CALL_END -> {
                        callManager.handleRemoteRejectOrEnd(event.peerAddress, "Call ended")
                    }
                }
            }
        }
    }

    fun startBluetooth() {
        transport.registerAndStart()
    }

    fun refreshPairedDevices() {
        transport.refreshPairedDevices()
    }

    fun startDiscovery() {
        transport.startDiscovery()
    }

    fun stopDiscovery() {
        transport.stopDiscovery()
    }

    fun openChat(peerAddress: String, peerName: String) {
        store.upsertChat(peerAddress, peerName)
        store.markChatRead(peerAddress)
        _selectedPeerAddress.value = peerAddress
        viewModelScope.launch {
            transport.connectToPeer(peerAddress)
        }
    }

    fun closeChat() {
        _selectedPeerAddress.value = null
    }

    fun connectPeer(peer: PeerDevice, onResult: ((Boolean) -> Unit)? = null) {
        viewModelScope.launch {
            val ok = transport.connectToPeer(peer.address)
            if (ok) {
                store.upsertChat(peer.address, peer.name)
            }
            onResult?.invoke(ok)
        }
    }

    fun sendMessage(peerAddress: String, peerName: String, text: String) {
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
            status = MessageStatus.SENDING
        )
        store.addMessage(message, peerName = peerName, incrementUnread = false)

        viewModelScope.launch {
            val ok = transport.sendPacket(
                peerAddress,
                WirePacket(
                    id = msgId,
                    type = PacketType.TEXT,
                    senderName = settings.value.displayName,
                    body = trimmed,
                    timestamp = now
                )
            )
            store.updateMessageStatus(msgId, if (ok) MessageStatus.SENT else MessageStatus.FAILED)
        }
    }

    fun sendTyping(peerAddress: String) {
        if (!transport.isConnected(peerAddress)) return
        viewModelScope.launch {
            transport.sendPacket(
                peerAddress,
                WirePacket(
                    type = PacketType.TYPING,
                    senderName = settings.value.displayName
                )
            )
        }
    }

    fun postStatus(text: String) {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return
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
                isMine = true,
                isViewed = true
            )
        )
        viewModelScope.launch {
            transport.broadcastPacket(
                WirePacket(
                    id = id,
                    type = PacketType.STATUS,
                    senderName = myName,
                    body = trimmed,
                    timestamp = now
                )
            )
        }
    }

    fun markStatusViewed(statusId: String) = store.markStatusViewed(statusId)

    fun startVoiceCall(peerAddress: String, peerName: String) {
        callManager.startOutgoingCall(peerAddress, peerName)
    }

    fun togglePin(peerAddress: String) = store.togglePin(peerAddress)
    fun toggleMute(peerAddress: String) = store.toggleMute(peerAddress)
    fun clearChat(peerAddress: String) = store.clearChat(peerAddress)
    fun deleteChat(peerAddress: String) {
        store.deleteChat(peerAddress)
        if (_selectedPeerAddress.value == peerAddress) {
            _selectedPeerAddress.value = null
        }
    }
    fun toggleStar(messageId: String) = store.toggleStar(messageId)
    fun clearCallLogs() = store.clearCallLogs()
    fun updateSettings(newSettings: UserSettings) = store.updateSettings(newSettings)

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
