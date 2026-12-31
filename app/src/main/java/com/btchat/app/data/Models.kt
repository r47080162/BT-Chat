package com.btchat.app.data

enum class TransportMode {
    BLUETOOTH,
    WIFI
}

enum class MessageStatus {
    SENDING,
    SENT,
    DELIVERED,
    FAILED
}

enum class CallDirection {
    INCOMING,
    OUTGOING,
    MISSED
}

data class PeerDevice(
    val name: String,
    val address: String,
    val transport: TransportMode = TransportMode.BLUETOOTH,
    val isPaired: Boolean = false,
    val isConnected: Boolean = false,
    val rssi: Int? = null,
    val detail: String = ""
)

data class ChatEntity(
    val peerAddress: String,
    val peerName: String,
    val transport: TransportMode = TransportMode.BLUETOOTH,
    val lastMessage: String = "",
    val lastTimestamp: Long = 0L,
    val unreadCount: Int = 0,
    val isPinned: Boolean = false,
    val isMuted: Boolean = false
)

data class MessageEntity(
    val id: String,
    val peerAddress: String,
    val text: String,
    val isOutgoing: Boolean,
    val timestamp: Long,
    val transport: TransportMode = TransportMode.BLUETOOTH,
    val status: MessageStatus = MessageStatus.SENT,
    val isStarred: Boolean = false
)

data class CallLogEntity(
    val id: String,
    val peerAddress: String,
    val peerName: String,
    val transport: TransportMode = TransportMode.BLUETOOTH,
    val direction: CallDirection,
    val timestamp: Long,
    val durationSeconds: Int = 0
)

data class StatusEntity(
    val id: String,
    val peerAddress: String,
    val peerName: String,
    val text: String,
    val timestamp: Long,
    val transport: TransportMode = TransportMode.BLUETOOTH,
    val isMine: Boolean = false,
    val isViewed: Boolean = false
)

data class UserSettings(
    val displayName: String = "",
    val about: String = "Available on BT Chat",
    val wifiId: String = "",
    val relayHost: String = "broker.hivemq.com",
    val relayPort: Int = 1883,
    val transportMode: TransportMode = TransportMode.BLUETOOTH,
    val vibrateOnMessage: Boolean = true,
    val soundEnabled: Boolean = true
)
