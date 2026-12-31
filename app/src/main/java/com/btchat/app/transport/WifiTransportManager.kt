package com.btchat.app.transport

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.util.Log
import com.btchat.app.data.PeerDevice
import com.btchat.app.data.TransportMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.BufferedReader
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.IOException
import java.io.InputStreamReader
import java.io.OutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * Real dual-path Wi-Fi transport:
 * 1) Same-LAN / hotspot: UDP broadcast discovery (port 45456) + direct TCP server/client (port 45455).
 * 2) Different Wi-Fi networks / internet: lightweight dependency-free MQTT 3.1.1 over TCP relay
 *    (defaults to broker.hivemq.com:1883, configurable in Settings).
 *
 * Every user has a short shareable Wi-Fi ID (e.g. BT-4K9M2X) that works across any Wi-Fi network.
 */
class WifiTransportManager(
    private val context: Context,
    private val localIdProvider: () -> String,
    private val localNameProvider: () -> String,
    private val relayHostProvider: () -> String,
    private val relayPortProvider: () -> Int
) {
    companion object {
        private const val TAG = "BTChatWifi"
        private const val LAN_TCP_PORT = 45455
        private const val LAN_UDP_PORT = 45456
        private const val TOPIC_PREFIX = "btchat/v1/inbox/"
        private const val DISCOVERY_MAGIC = "BTCHAT_DISCOVER_V1"
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _isRelayConnected = MutableStateFlow(false)
    val isRelayConnected: StateFlow<Boolean> = _isRelayConnected.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private val _lanPeers = MutableStateFlow<List<PeerDevice>>(emptyList())
    val lanPeers: StateFlow<List<PeerDevice>> = _lanPeers.asStateFlow()

    private val _knownWifiPeers = MutableStateFlow<Set<String>>(emptySet())
    val knownWifiPeers: StateFlow<Set<String>> = _knownWifiPeers.asStateFlow()

    private val _statusMessage = MutableStateFlow("Wi-Fi ready")
    val statusMessage: StateFlow<String> = _statusMessage.asStateFlow()

    private val _incomingPackets = MutableSharedFlow<IncomingPacketEvent>(extraBufferCapacity = 128)
    val incomingPackets: SharedFlow<IncomingPacketEvent> = _incomingPackets.asSharedFlow()

    private val lanPeerMap = ConcurrentHashMap<String, PeerDevice>()
    private val lanPeerIps = ConcurrentHashMap<String, String>()
    private val peerNames = ConcurrentHashMap<String, String>()

    @Volatile
    private var mqttSocket: Socket? = null

    @Volatile
    private var mqttOut: OutputStream? = null
    private val mqttWriteLock = Any()

    private var mqttLoopJob: Job? = null
    private var pingJob: Job? = null
    private var lanServerJob: Job? = null
    private var udpListenJob: Job? = null

    @Volatile
    private var running = false

    fun hasNetworkConnection(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
    }

    fun start() {
        if (running) return
        running = true
        startLanTcpServer()
        startUdpDiscoveryListener()
        startMqttRelayLoop()
    }

    fun restartRelay() {
        runCatching { mqttSocket?.close() }
        mqttSocket = null
        mqttOut = null
        _isRelayConnected.value = false
        if (running) {
            mqttLoopJob?.cancel()
            startMqttRelayLoop()
        } else {
            start()
        }
    }

    fun scanLanPeers() {
        scope.launch {
            _isScanning.value = true
            _statusMessage.value = "Scanning local Wi-Fi..."
            runCatching {
                DatagramSocket().use { sock ->
                    sock.broadcast = true
                    val payload = "$DISCOVERY_MAGIC|${localIdProvider()}|${localNameProvider()}".toByteArray(Charsets.UTF_8)
                    val packet = DatagramPacket(
                        payload,
                        payload.size,
                        InetAddress.getByName("255.255.255.255"),
                        LAN_UDP_PORT
                    )
                    repeat(3) {
                        sock.send(packet)
                        delay(250L)
                    }
                }
            }.onFailure {
                Log.w(TAG, "UDP broadcast error: ${it.message}")
            }
            delay(1800L)
            _isScanning.value = false
            _statusMessage.value = when {
                lanPeerMap.isNotEmpty() -> "Found ${lanPeerMap.size} device(s) on this Wi-Fi"
                _isRelayConnected.value -> "Relay connected • share your Wi-Fi ID to chat across networks"
                else -> "Offline • connect to Wi-Fi or mobile data"
            }
        }
    }

    private fun startUdpDiscoveryListener() {
        udpListenJob?.cancel()
        udpListenJob = scope.launch {
            runCatching {
                DatagramSocket(LAN_UDP_PORT).use { sock ->
                    sock.broadcast = true
                    val buf = ByteArray(1024)
                    while (isActive && running) {
                        val dp = DatagramPacket(buf, buf.size)
                        sock.receive(dp)
                        val msg = String(dp.data, 0, dp.length, Charsets.UTF_8)
                        val parts = msg.split("|")
                        if (parts.size >= 3 && parts[0] == DISCOVERY_MAGIC) {
                            val remoteId = parts[1].trim().uppercase()
                            val remoteName = parts[2].trim().ifBlank { remoteId }
                            val remoteIp = dp.address.hostAddress ?: continue
                            if (remoteId.isBlank() || remoteId.equals(localIdProvider(), ignoreCase = true)) continue

                            lanPeerIps[remoteId] = remoteIp
                            peerNames[remoteId] = remoteName
                            lanPeerMap[remoteId] = PeerDevice(
                                name = remoteName,
                                address = remoteId,
                                transport = TransportMode.WIFI,
                                isConnected = true,
                                detail = "Same Wi-Fi ($remoteIp)"
                            )
                            _lanPeers.value = lanPeerMap.values.sortedBy { it.name.lowercase() }
                            _knownWifiPeers.value = _knownWifiPeers.value + remoteId

                            // Reply directly so the sender learns about us too
                            val reply = "$DISCOVERY_MAGIC|${localIdProvider()}|${localNameProvider()}".toByteArray(Charsets.UTF_8)
                            runCatching {
                                sock.send(DatagramPacket(reply, reply.size, dp.address, LAN_UDP_PORT))
                            }
                        }
                    }
                }
            }.onFailure {
                Log.w(TAG, "UDP listener stopped: ${it.message}")
            }
        }
    }

    private fun startLanTcpServer() {
        lanServerJob?.cancel()
        lanServerJob = scope.launch {
            runCatching {
                ServerSocket(LAN_TCP_PORT).use { server ->
                    while (isActive && running) {
                        val client = server.accept()
                        launch {
                            runCatching {
                                client.use { s ->
                                    val reader = BufferedReader(InputStreamReader(s.getInputStream(), Charsets.UTF_8))
                                    val line = reader.readLine() ?: return@use
                                    val packet = WirePacket.fromJsonLine(line) ?: return@use
                                    val remoteId = packet.senderId.ifBlank { s.inetAddress.hostAddress ?: "WIFI" }.uppercase()
                                    val remoteName = packet.senderName.ifBlank { peerNames[remoteId] ?: remoteId }
                                    s.inetAddress.hostAddress?.let { lanPeerIps[remoteId] = it }
                                    peerNames[remoteId] = remoteName
                                    _knownWifiPeers.value = _knownWifiPeers.value + remoteId
                                    _incomingPackets.emit(
                                        IncomingPacketEvent(
                                            peerAddress = remoteId,
                                            peerName = remoteName,
                                            transport = TransportMode.WIFI,
                                            packet = packet
                                        )
                                    )
                                }
                            }
                        }
                    }
                }
            }.onFailure {
                Log.w(TAG, "LAN TCP server stopped: ${it.message}")
            }
        }
    }

    private fun startMqttRelayLoop() {
        mqttLoopJob?.cancel()
        mqttLoopJob = scope.launch {
            while (isActive && running) {
                val host = relayHostProvider().trim().ifBlank { "broker.hivemq.com" }
                val port = relayPortProvider().takeIf { it in 1..65535 } ?: 1883
                val myId = localIdProvider().trim().uppercase()
                if (myId.isBlank()) {
                    delay(1000L)
                    continue
                }

                try {
                    _statusMessage.value = "Connecting to Wi-Fi relay..."
                    val socket = Socket()
                    socket.connect(InetSocketAddress(host, port), 8000)
                    socket.soTimeout = 0
                    mqttSocket = socket
                    val out = socket.getOutputStream()
                    mqttOut = out
                    val input = DataInputStream(BufferedInputStream(socket.getInputStream()))

                    // Send MQTT 3.1.1 CONNECT
                    val clientId = "btchat_${myId}_${UUID.randomUUID().toString().take(6)}"
                    sendMqttConnect(out, clientId)
                    val connAckType = input.readUnsignedByte()
                    val connAckLen = readRemainingLength(input)
                    val connAckData = ByteArray(connAckLen)
                    input.readFully(connAckData)
                    if (connAckType != 0x20 || connAckLen < 2 || connAckData[1].toInt() != 0) {
                        throw IOException("MQTT CONNACK rejected")
                    }

                    // Subscribe to our inbox topic
                    sendMqttSubscribe(out, "$TOPIC_PREFIX$myId")
                    _isRelayConnected.value = true
                    _statusMessage.value = "Wi-Fi relay connected ($host)"

                    // Keepalive PINGREQ every 30s
                    pingJob?.cancel()
                    pingJob = launch {
                        while (isActive && _isRelayConnected.value) {
                            delay(30_000L)
                            runCatching {
                                synchronized(mqttWriteLock) {
                                    out.write(byteArrayOf(0xC0.toByte(), 0x00))
                                    out.flush()
                                }
                            }.onFailure {
                                runCatching { socket.close() }
                            }
                        }
                    }

                    // Read loop
                    while (isActive && running) {
                        val header = input.readUnsignedByte()
                        val remaining = readRemainingLength(input)
                        val body = ByteArray(remaining)
                        if (remaining > 0) input.readFully(body)

                        val packetType = (header shr 4) and 0x0F
                        if (packetType == 3) { // PUBLISH
                            val qos = (header shr 1) and 0x03
                            if (body.size < 2) continue
                            val topicLen = ((body[0].toInt() and 0xFF) shl 8) or (body[1].toInt() and 0xFF)
                            var offset = 2 + topicLen
                            if (qos > 0) offset += 2
                            if (offset > body.size) continue
                            val payloadStr = String(body, offset, body.size - offset, Charsets.UTF_8)
                            val packet = WirePacket.fromJsonLine(payloadStr) ?: continue
                            val senderId = packet.senderId.trim().uppercase()
                            if (senderId.isBlank() || senderId == myId) continue
                            val senderName = packet.senderName.ifBlank { peerNames[senderId] ?: senderId }
                            peerNames[senderId] = senderName
                            _knownWifiPeers.value = _knownWifiPeers.value + senderId
                            _incomingPackets.emit(
                                IncomingPacketEvent(
                                    peerAddress = senderId,
                                    peerName = senderName,
                                    transport = TransportMode.WIFI,
                                    packet = packet
                                )
                            )
                        }
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "Relay connection error: ${e.message}")
                    _isRelayConnected.value = false
                    _statusMessage.value = if (hasNetworkConnection()) {
                        "Reconnecting to Wi-Fi relay..."
                    } else {
                        "No Wi-Fi / internet connection"
                    }
                } finally {
                    pingJob?.cancel()
                    _isRelayConnected.value = false
                    runCatching { mqttSocket?.close() }
                    mqttSocket = null
                    mqttOut = null
                }

                if (running) delay(4000L)
            }
        }
    }

    suspend fun sendPacket(peerWifiId: String, packet: WirePacket): Boolean = withContext(Dispatchers.IO) {
        val targetId = peerWifiId.trim().uppercase()
        if (targetId.isBlank()) return@withContext false

        val enriched = packet.copy(
            senderId = localIdProvider().trim().uppercase(),
            senderName = packet.senderName.ifBlank { localNameProvider() }
        )

        // 1. Try direct same-LAN TCP first if we know the peer's local IP (fastest)
        val lanIp = lanPeerIps[targetId]
        if (!lanIp.isNullOrBlank()) {
            val sentLan = runCatching {
                Socket().use { s ->
                    s.connect(InetSocketAddress(lanIp, LAN_TCP_PORT), 2200)
                    s.getOutputStream().apply {
                        write(enriched.toJsonLine().toByteArray(Charsets.UTF_8))
                        flush()
                    }
                }
                true
            }.getOrDefault(false)
            if (sentLan) return@withContext true
        }

        // 2. Send via cross-network MQTT relay (works across DIFFERENT Wi-Fi networks & mobile data!)
        val out = mqttOut ?: return@withContext false
        if (!_isRelayConnected.value) return@withContext false
        return@withContext runCatching {
            synchronized(mqttWriteLock) {
                sendMqttPublish(out, "$TOPIC_PREFIX$targetId", enriched.toJsonString())
            }
            true
        }.getOrDefault(false)
    }

    suspend fun broadcastStatus(packet: WirePacket, peerIds: Set<String>): Int = withContext(Dispatchers.IO) {
        val targets = (peerIds + lanPeerMap.keys).filter { it.isNotBlank() && !it.equals(localIdProvider(), ignoreCase = true) }.toSet()
        var count = 0
        for (id in targets) {
            if (sendPacket(id, packet)) count++
        }
        count
    }

    fun getPeerName(wifiId: String): String = peerNames[wifiId.uppercase()] ?: wifiId.uppercase()

    // --- Minimal MQTT 3.1.1 wire helpers (zero external deps) ---

    private fun writeUtf8(out: ByteArrayOutputStream, value: String) {
        val bytes = value.toByteArray(Charsets.UTF_8)
        out.write((bytes.size shr 8) and 0xFF)
        out.write(bytes.size and 0xFF)
        out.write(bytes)
    }

    private fun writeRemainingLength(out: OutputStream, len: Int) {
        var x = len
        do {
            var digit = x % 128
            x /= 128
            if (x > 0) digit = digit or 0x80
            out.write(digit)
        } while (x > 0)
    }

    private fun readRemainingLength(input: DataInputStream): Int {
        var multiplier = 1
        var value = 0
        do {
            val digit = input.readUnsignedByte()
            value += (digit and 127) * multiplier
            multiplier *= 128
        } while ((digit and 128) != 0)
        return value
    }

    private fun sendMqttConnect(out: OutputStream, clientId: String) {
        val body = ByteArrayOutputStream()
        writeUtf8(body, "MQTT")
        body.write(4) // Protocol level 4 (MQTT 3.1.1)
        body.write(0x02) // Clean session
        body.write(0x00)
        body.write(60) // Keepalive 60s
        writeUtf8(body, clientId)
        val payload = body.toByteArray()
        out.write(0x10)
        writeRemainingLength(out, payload.size)
        out.write(payload)
        out.flush()
    }

    private fun sendMqttSubscribe(out: OutputStream, topic: String) {
        val body = ByteArrayOutputStream()
        body.write(0x00)
        body.write(0x01) // Packet identifier
        writeUtf8(body, topic)
        body.write(0x00) // QoS 0
        val payload = body.toByteArray()
        synchronized(mqttWriteLock) {
            out.write(0x82)
            writeRemainingLength(out, payload.size)
            out.write(payload)
            out.flush()
        }
    }

    private fun sendMqttPublish(out: OutputStream, topic: String, message: String) {
        val body = ByteArrayOutputStream()
        writeUtf8(body, topic)
        body.write(message.toByteArray(Charsets.UTF_8))
        val payload = body.toByteArray()
        out.write(0x30) // PUBLISH QoS 0
        writeRemainingLength(out, payload.size)
        out.write(payload)
        out.flush()
    }

    fun destroy() {
        running = false
        pingJob?.cancel()
        mqttLoopJob?.cancel()
        lanServerJob?.cancel()
        udpListenJob?.cancel()
        runCatching { mqttSocket?.close() }
        scope.cancel()
    }
}
