package com.btchat.app.transport

import org.json.JSONObject
import java.util.UUID

enum class PacketType {
    HELLO,
    TEXT,
    ACK,
    TYPING,
    STATUS,
    CALL_OFFER,
    CALL_ANSWER,
    CALL_REJECT,
    CALL_END
}

data class WirePacket(
    val id: String = UUID.randomUUID().toString(),
    val type: PacketType,
    val senderName: String = "",
    val body: String = "",
    val timestamp: Long = System.currentTimeMillis()
) {
    fun toJsonLine(): String {
        val obj = JSONObject().apply {
            put("id", id)
            put("type", type.name)
            put("senderName", senderName)
            put("body", body)
            put("timestamp", timestamp)
        }
        return obj.toString() + "\n"
    }

    companion object {
        fun fromJsonLine(line: String): WirePacket? {
            return runCatching {
                val obj = JSONObject(line.trim())
                val type = PacketType.valueOf(obj.getString("type"))
                WirePacket(
                    id = obj.optString("id", UUID.randomUUID().toString()),
                    type = type,
                    senderName = obj.optString("senderName", ""),
                    body = obj.optString("body", ""),
                    timestamp = obj.optLong("timestamp", System.currentTimeMillis())
                )
            }.getOrNull()
        }
    }
}

data class IncomingPacketEvent(
    val peerAddress: String,
    val peerName: String,
    val packet: WirePacket
)
