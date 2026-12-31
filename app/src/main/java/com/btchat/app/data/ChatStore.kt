package com.btchat.app.data

import android.content.Context
import android.os.Build
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import kotlin.random.Random

class ChatStore(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val lock = Any()

    private val _chats = MutableStateFlow<List<ChatEntity>>(emptyList())
    val chats: StateFlow<List<ChatEntity>> = _chats.asStateFlow()

    private val _messages = MutableStateFlow<List<MessageEntity>>(emptyList())
    val messages: StateFlow<List<MessageEntity>> = _messages.asStateFlow()

    private val _callLogs = MutableStateFlow<List<CallLogEntity>>(emptyList())
    val callLogs: StateFlow<List<CallLogEntity>> = _callLogs.asStateFlow()

    private val _statuses = MutableStateFlow<List<StatusEntity>>(emptyList())
    val statuses: StateFlow<List<StatusEntity>> = _statuses.asStateFlow()

    private val _settings = MutableStateFlow(UserSettings())
    val settings: StateFlow<UserSettings> = _settings.asStateFlow()

    init {
        loadAll()
    }

    private fun loadAll() {
        synchronized(lock) {
            _chats.value = loadChats()
            _messages.value = loadMessages()
            _callLogs.value = loadCallLogs()
            _statuses.value = loadStatuses()
            _settings.value = loadSettings()
        }
    }

    fun upsertChat(
        peerAddress: String,
        peerName: String,
        transport: TransportMode = TransportMode.BLUETOOTH,
        lastMessage: String? = null,
        timestamp: Long? = null,
        incrementUnread: Boolean = false
    ) {
        synchronized(lock) {
            val current = _chats.value.toMutableList()
            val idx = current.indexOfFirst {
                it.peerAddress.equals(peerAddress, ignoreCase = true) && it.transport == transport
            }
            if (idx >= 0) {
                val old = current[idx]
                val resolvedName = if (peerName.isNotBlank() && peerName != peerAddress) peerName else old.peerName
                current[idx] = old.copy(
                    peerName = resolvedName,
                    lastMessage = lastMessage ?: old.lastMessage,
                    lastTimestamp = timestamp ?: old.lastTimestamp,
                    unreadCount = if (incrementUnread) old.unreadCount + 1 else old.unreadCount
                )
            } else {
                current.add(
                    ChatEntity(
                        peerAddress = peerAddress,
                        peerName = peerName.ifBlank { peerAddress },
                        transport = transport,
                        lastMessage = lastMessage ?: "",
                        lastTimestamp = timestamp ?: System.currentTimeMillis(),
                        unreadCount = if (incrementUnread) 1 else 0
                    )
                )
            }
            val sorted = current.sortedWith(
                compareByDescending<ChatEntity> { it.isPinned }.thenByDescending { it.lastTimestamp }
            )
            _chats.value = sorted
            saveChats(sorted)
        }
    }

    fun markChatRead(peerAddress: String, transport: TransportMode) {
        synchronized(lock) {
            val updated = _chats.value.map {
                if (it.peerAddress.equals(peerAddress, ignoreCase = true) && it.transport == transport) {
                    it.copy(unreadCount = 0)
                } else it
            }
            _chats.value = updated
            saveChats(updated)
        }
    }

    fun togglePin(peerAddress: String, transport: TransportMode) {
        synchronized(lock) {
            val updated = _chats.value.map {
                if (it.peerAddress.equals(peerAddress, ignoreCase = true) && it.transport == transport) {
                    it.copy(isPinned = !it.isPinned)
                } else it
            }.sortedWith(compareByDescending<ChatEntity> { it.isPinned }.thenByDescending { it.lastTimestamp })
            _chats.value = updated
            saveChats(updated)
        }
    }

    fun toggleMute(peerAddress: String, transport: TransportMode) {
        synchronized(lock) {
            val updated = _chats.value.map {
                if (it.peerAddress.equals(peerAddress, ignoreCase = true) && it.transport == transport) {
                    it.copy(isMuted = !it.isMuted)
                } else it
            }
            _chats.value = updated
            saveChats(updated)
        }
    }

    fun clearChat(peerAddress: String, transport: TransportMode) {
        synchronized(lock) {
            val remainingMsgs = _messages.value.filterNot {
                it.peerAddress.equals(peerAddress, ignoreCase = true) && it.transport == transport
            }
            _messages.value = remainingMsgs
            saveMessages(remainingMsgs)

            val updatedChats = _chats.value.map {
                if (it.peerAddress.equals(peerAddress, ignoreCase = true) && it.transport == transport) {
                    it.copy(lastMessage = "", unreadCount = 0)
                } else it
            }
            _chats.value = updatedChats
            saveChats(updatedChats)
        }
    }

    fun deleteChat(peerAddress: String, transport: TransportMode) {
        synchronized(lock) {
            val remainingMsgs = _messages.value.filterNot {
                it.peerAddress.equals(peerAddress, ignoreCase = true) && it.transport == transport
            }
            _messages.value = remainingMsgs
            saveMessages(remainingMsgs)

            val remainingChats = _chats.value.filterNot {
                it.peerAddress.equals(peerAddress, ignoreCase = true) && it.transport == transport
            }
            _chats.value = remainingChats
            saveChats(remainingChats)
        }
    }

    fun addMessage(message: MessageEntity, peerName: String, incrementUnread: Boolean = false) {
        synchronized(lock) {
            if (_messages.value.any { it.id == message.id }) return
            val updated = (_messages.value + message).sortedBy { it.timestamp }
            _messages.value = updated
            saveMessages(updated)
            upsertChat(
                peerAddress = message.peerAddress,
                peerName = peerName,
                transport = message.transport,
                lastMessage = message.text,
                timestamp = message.timestamp,
                incrementUnread = incrementUnread
            )
        }
    }

    fun updateMessageStatus(messageId: String, status: MessageStatus) {
        synchronized(lock) {
            var changed = false
            val updated = _messages.value.map {
                if (it.id == messageId && it.status != status) {
                    changed = true
                    it.copy(status = status)
                } else it
            }
            if (changed) {
                _messages.value = updated
                saveMessages(updated)
            }
        }
    }

    fun toggleStar(messageId: String) {
        synchronized(lock) {
            val updated = _messages.value.map {
                if (it.id == messageId) it.copy(isStarred = !it.isStarred) else it
            }
            _messages.value = updated
            saveMessages(updated)
        }
    }

    fun addCallLog(log: CallLogEntity) {
        synchronized(lock) {
            val updated = (listOf(log) + _callLogs.value).sortedByDescending { it.timestamp }.take(200)
            _callLogs.value = updated
            saveCallLogs(updated)
        }
    }

    fun clearCallLogs() {
        synchronized(lock) {
            _callLogs.value = emptyList()
            prefs.edit().remove(KEY_CALL_LOGS).apply()
        }
    }

    fun addStatus(status: StatusEntity) {
        synchronized(lock) {
            if (_statuses.value.any { it.id == status.id }) return
            val cutoff = System.currentTimeMillis() - 24 * 60 * 60 * 1000L
            val updated = (listOf(status) + _statuses.value)
                .filter { it.timestamp >= cutoff }
                .sortedByDescending { it.timestamp }
                .take(100)
            _statuses.value = updated
            saveStatuses(updated)
        }
    }

    fun markStatusViewed(statusId: String) {
        synchronized(lock) {
            val updated = _statuses.value.map {
                if (it.id == statusId) it.copy(isViewed = true) else it
            }
            _statuses.value = updated
            saveStatuses(updated)
        }
    }

    fun updateSettings(newSettings: UserSettings) {
        synchronized(lock) {
            _settings.value = newSettings
            val obj = JSONObject().apply {
                put("displayName", newSettings.displayName)
                put("about", newSettings.about)
                put("wifiId", newSettings.wifiId)
                put("relayHost", newSettings.relayHost)
                put("relayPort", newSettings.relayPort)
                put("transportMode", newSettings.transportMode.name)
                put("vibrateOnMessage", newSettings.vibrateOnMessage)
                put("soundEnabled", newSettings.soundEnabled)
            }
            prefs.edit().putString(KEY_SETTINGS, obj.toString()).apply()
        }
    }

    private fun loadChats(): List<ChatEntity> {
        val raw = prefs.getString(KEY_CHATS, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                ChatEntity(
                    peerAddress = o.getString("peerAddress"),
                    peerName = o.optString("peerName", o.getString("peerAddress")),
                    transport = runCatching { TransportMode.valueOf(o.optString("transport", "BLUETOOTH")) }.getOrDefault(TransportMode.BLUETOOTH),
                    lastMessage = o.optString("lastMessage", ""),
                    lastTimestamp = o.optLong("lastTimestamp", 0L),
                    unreadCount = o.optInt("unreadCount", 0),
                    isPinned = o.optBoolean("isPinned", false),
                    isMuted = o.optBoolean("isMuted", false)
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun saveChats(list: List<ChatEntity>) {
        val arr = JSONArray()
        list.forEach {
            arr.put(JSONObject().apply {
                put("peerAddress", it.peerAddress)
                put("peerName", it.peerName)
                put("transport", it.transport.name)
                put("lastMessage", it.lastMessage)
                put("lastTimestamp", it.lastTimestamp)
                put("unreadCount", it.unreadCount)
                put("isPinned", it.isPinned)
                put("isMuted", it.isMuted)
            })
        }
        prefs.edit().putString(KEY_CHATS, arr.toString()).apply()
    }

    private fun loadMessages(): List<MessageEntity> {
        val raw = prefs.getString(KEY_MESSAGES, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                MessageEntity(
                    id = o.getString("id"),
                    peerAddress = o.getString("peerAddress"),
                    text = o.getString("text"),
                    isOutgoing = o.getBoolean("isOutgoing"),
                    timestamp = o.getLong("timestamp"),
                    transport = runCatching { TransportMode.valueOf(o.optString("transport", "BLUETOOTH")) }.getOrDefault(TransportMode.BLUETOOTH),
                    status = runCatching { MessageStatus.valueOf(o.getString("status")) }.getOrDefault(MessageStatus.SENT),
                    isStarred = o.optBoolean("isStarred", false)
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun saveMessages(list: List<MessageEntity>) {
        val arr = JSONArray()
        list.forEach {
            arr.put(JSONObject().apply {
                put("id", it.id)
                put("peerAddress", it.peerAddress)
                put("text", it.text)
                put("isOutgoing", it.isOutgoing)
                put("timestamp", it.timestamp)
                put("transport", it.transport.name)
                put("status", it.status.name)
                put("isStarred", it.isStarred)
            })
        }
        prefs.edit().putString(KEY_MESSAGES, arr.toString()).apply()
    }

    private fun loadCallLogs(): List<CallLogEntity> {
        val raw = prefs.getString(KEY_CALL_LOGS, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                CallLogEntity(
                    id = o.getString("id"),
                    peerAddress = o.getString("peerAddress"),
                    peerName = o.optString("peerName", o.getString("peerAddress")),
                    transport = runCatching { TransportMode.valueOf(o.optString("transport", "BLUETOOTH")) }.getOrDefault(TransportMode.BLUETOOTH),
                    direction = runCatching { CallDirection.valueOf(o.getString("direction")) }.getOrDefault(CallDirection.OUTGOING),
                    timestamp = o.getLong("timestamp"),
                    durationSeconds = o.optInt("durationSeconds", 0)
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun saveCallLogs(list: List<CallLogEntity>) {
        val arr = JSONArray()
        list.forEach {
            arr.put(JSONObject().apply {
                put("id", it.id)
                put("peerAddress", it.peerAddress)
                put("peerName", it.peerName)
                put("transport", it.transport.name)
                put("direction", it.direction.name)
                put("timestamp", it.timestamp)
                put("durationSeconds", it.durationSeconds)
            })
        }
        prefs.edit().putString(KEY_CALL_LOGS, arr.toString()).apply()
    }

    private fun loadStatuses(): List<StatusEntity> {
        val raw = prefs.getString(KEY_STATUSES, null) ?: return emptyList()
        val cutoff = System.currentTimeMillis() - 24 * 60 * 60 * 1000L
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.getJSONObject(i)
                val ts = o.getLong("timestamp")
                if (ts < cutoff) return@mapNotNull null
                StatusEntity(
                    id = o.getString("id"),
                    peerAddress = o.getString("peerAddress"),
                    peerName = o.optString("peerName", o.getString("peerAddress")),
                    text = o.getString("text"),
                    timestamp = ts,
                    transport = runCatching { TransportMode.valueOf(o.optString("transport", "BLUETOOTH")) }.getOrDefault(TransportMode.BLUETOOTH),
                    isMine = o.optBoolean("isMine", false),
                    isViewed = o.optBoolean("isViewed", false)
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun saveStatuses(list: List<StatusEntity>) {
        val arr = JSONArray()
        list.forEach {
            arr.put(JSONObject().apply {
                put("id", it.id)
                put("peerAddress", it.peerAddress)
                put("peerName", it.peerName)
                put("text", it.text)
                put("timestamp", it.timestamp)
                put("transport", it.transport.name)
                put("isMine", it.isMine)
                put("isViewed", it.isViewed)
            })
        }
        prefs.edit().putString(KEY_STATUSES, arr.toString()).apply()
    }

    private fun loadSettings(): UserSettings {
        val raw = prefs.getString(KEY_SETTINGS, null)
        val defaultName = Build.MODEL.ifBlank { "BT User" }
        val generatedId = generateWifiId()
        if (raw == null) {
            val initial = UserSettings(displayName = defaultName, wifiId = generatedId)
            updateSettings(initial)
            return initial
        }
        return runCatching {
            val o = JSONObject(raw)
            val savedId = o.optString("wifiId", "").ifBlank { generatedId }
            val loaded = UserSettings(
                displayName = o.optString("displayName", defaultName).ifBlank { defaultName },
                about = o.optString("about", "Available on BT Chat"),
                wifiId = savedId,
                relayHost = o.optString("relayHost", "broker.hivemq.com").ifBlank { "broker.hivemq.com" },
                relayPort = o.optInt("relayPort", 1883).takeIf { it in 1..65535 } ?: 1883,
                transportMode = runCatching { TransportMode.valueOf(o.optString("transportMode", "BLUETOOTH")) }.getOrDefault(TransportMode.BLUETOOTH),
                vibrateOnMessage = o.optBoolean("vibrateOnMessage", true),
                soundEnabled = o.optBoolean("soundEnabled", true)
            )
            if (o.optString("wifiId", "").isBlank()) {
                updateSettings(loaded)
            }
            loaded
        }.getOrDefault(UserSettings(displayName = defaultName, wifiId = generatedId))
    }

    private fun generateWifiId(): String {
        val chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        val suffix = (1..6).map { chars[Random.nextInt(chars.length)] }.joinToString("")
        return "BT-$suffix"
    }

    companion object {
        private const val PREFS_NAME = "bt_chat_store_v2"
        private const val KEY_CHATS = "chats"
        private const val KEY_MESSAGES = "messages"
        private const val KEY_CALL_LOGS = "call_logs"
        private const val KEY_STATUSES = "statuses"
        private const val KEY_SETTINGS = "settings"
    }
}
