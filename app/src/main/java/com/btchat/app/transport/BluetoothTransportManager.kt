package com.btchat.app.transport

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothServerSocket
import android.bluetooth.BluetoothSocket
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.content.ContextCompat
import com.btchat.app.data.PeerDevice
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.IOException
import java.io.InputStreamReader
import java.io.OutputStream
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

@SuppressLint("MissingPermission")
class BluetoothTransportManager(
    private val context: Context,
    private val localNameProvider: () -> String
) {
    companion object {
        private const val TAG = "BTChatTransport"
        private const val SERVICE_NAME = "BTChatRFCOMM"
        private const val AUDIO_SERVICE_NAME = "BTChatAudioRFCOMM"

        // Matches original BT Chat APK UUIDs
        val CHAT_UUID: UUID = UUID.fromString("8ce255c0-200a-11e0-ac64-0800200c9a66")
        val AUDIO_UUID: UUID = UUID.fromString("8ce255c0-200a-11e0-ac64-0800200c9a67")
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val bluetoothManager: BluetoothManager? =
        context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    val adapter: BluetoothAdapter? get() = bluetoothManager?.adapter

    private val _isBluetoothSupported = MutableStateFlow(adapter != null)
    val isBluetoothSupported: StateFlow<Boolean> = _isBluetoothSupported.asStateFlow()

    private val _isBluetoothEnabled = MutableStateFlow(adapter?.isEnabled == true)
    val isBluetoothEnabled: StateFlow<Boolean> = _isBluetoothEnabled.asStateFlow()

    private val _isDiscovering = MutableStateFlow(false)
    val isDiscovering: StateFlow<Boolean> = _isDiscovering.asStateFlow()

    private val _pairedDevices = MutableStateFlow<List<PeerDevice>>(emptyList())
    val pairedDevices: StateFlow<List<PeerDevice>> = _pairedDevices.asStateFlow()

    private val _discoveredDevices = MutableStateFlow<List<PeerDevice>>(emptyList())
    val discoveredDevices: StateFlow<List<PeerDevice>> = _discoveredDevices.asStateFlow()

    private val _connectedAddresses = MutableStateFlow<Set<String>>(emptySet())
    val connectedAddresses: StateFlow<Set<String>> = _connectedAddresses.asStateFlow()

    private val _statusMessage = MutableStateFlow("Bluetooth ready")
    val statusMessage: StateFlow<String> = _statusMessage.asStateFlow()

    private val _incomingPackets = MutableSharedFlow<IncomingPacketEvent>(extraBufferCapacity = 64)
    val incomingPackets: SharedFlow<IncomingPacketEvent> = _incomingPackets.asSharedFlow()

    private val sockets = ConcurrentHashMap<String, BluetoothSocket>()
    private val writeLocks = ConcurrentHashMap<String, Any>()
    private val discoveredMap = ConcurrentHashMap<String, PeerDevice>()
    private val peerNames = ConcurrentHashMap<String, String>()

    @Volatile
    private var serverSocket: BluetoothServerSocket? = null

    @Volatile
    private var serverRunning = false

    private var receiverRegistered = false

    private val btReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            when (intent?.action) {
                BluetoothAdapter.ACTION_STATE_CHANGED -> {
                    val state = intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.ERROR)
                    val enabled = state == BluetoothAdapter.STATE_ON
                    _isBluetoothEnabled.value = enabled
                    if (enabled) {
                        _statusMessage.value = "Bluetooth on"
                        refreshPairedDevices()
                        startServer()
                    } else {
                        _statusMessage.value = "Bluetooth turned off"
                        stopServer()
                        closeAllConnections()
                    }
                }
                BluetoothAdapter.ACTION_DISCOVERY_STARTED -> {
                    _isDiscovering.value = true
                    _statusMessage.value = "Scanning nearby Bluetooth devices..."
                }
                BluetoothAdapter.ACTION_DISCOVERY_FINISHED -> {
                    _isDiscovering.value = false
                    _statusMessage.value = if (discoveredMap.isEmpty()) {
                        "Scan finished — make sure the other phone is discoverable"
                    } else {
                        "Found ${discoveredMap.size} nearby device(s)"
                    }
                }
                BluetoothDevice.ACTION_FOUND -> {
                    if (!hasConnectPermission()) return
                    val device: BluetoothDevice? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
                    } else {
                        @Suppress("DEPRECATION")
                        intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
                    }
                    device ?: return
                    val address = device.address ?: return
                    val rssi = intent.getShortExtra(BluetoothDevice.EXTRA_RSSI, Short.MIN_VALUE).toInt()
                        .takeIf { it != Short.MIN_VALUE.toInt() }
                    val name = safeDeviceName(device)
                    peerNames[address] = name
                    discoveredMap[address] = PeerDevice(
                        name = name,
                        address = address,
                        isPaired = device.bondState == BluetoothDevice.BOND_BONDED,
                        isConnected = sockets.containsKey(address),
                        rssi = rssi
                    )
                    _discoveredDevices.value = discoveredMap.values.sortedBy { it.name.lowercase() }
                }
                BluetoothDevice.ACTION_BOND_STATE_CHANGED -> {
                    refreshPairedDevices()
                }
            }
        }
    }

    fun hasConnectPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(context, android.Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun hasScanPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(context, android.Manifest.permission.BLUETOOTH_SCAN) == PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(context, android.Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        }
    }

    fun registerAndStart() {
        registerReceiverIfNeeded()
        val bt = adapter
        _isBluetoothSupported.value = bt != null
        _isBluetoothEnabled.value = bt?.isEnabled == true
        if (bt == null) {
            _statusMessage.value = "This device does not support Bluetooth"
            return
        }
        if (!hasConnectPermission()) {
            _statusMessage.value = "Bluetooth permission required"
            return
        }
        if (!bt.isEnabled) {
            _statusMessage.value = "Turn on Bluetooth to chat & call"
            return
        }
        refreshPairedDevices()
        startServer()
    }

    private fun registerReceiverIfNeeded() {
        if (receiverRegistered) return
        val filter = IntentFilter().apply {
            addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
            addAction(BluetoothAdapter.ACTION_DISCOVERY_STARTED)
            addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED)
            addAction(BluetoothDevice.ACTION_FOUND)
            addAction(BluetoothDevice.ACTION_BOND_STATE_CHANGED)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.registerReceiver(btReceiver, filter, Context.RECEIVER_EXPORTED)
        } else {
            context.registerReceiver(btReceiver, filter)
        }
        receiverRegistered = true
    }

    fun refreshPairedDevices() {
        val bt = adapter ?: return
        if (!hasConnectPermission() || !bt.isEnabled) {
            _pairedDevices.value = emptyList()
            return
        }
        val list = runCatching {
            bt.bondedDevices.orEmpty().map { d ->
                val name = safeDeviceName(d)
                peerNames[d.address] = name
                PeerDevice(
                    name = name,
                    address = d.address,
                    isPaired = true,
                    isConnected = sockets.containsKey(d.address)
                )
            }.sortedWith(compareByDescending<PeerDevice> { it.isConnected }.thenBy { it.name.lowercase() })
        }.getOrDefault(emptyList())
        _pairedDevices.value = list
    }

    fun startDiscovery() {
        val bt = adapter ?: return
        if (!hasScanPermission() || !hasConnectPermission()) {
            _statusMessage.value = "Grant Bluetooth scan permission first"
            return
        }
        if (!bt.isEnabled) {
            _statusMessage.value = "Turn on Bluetooth first"
            return
        }
        discoveredMap.clear()
        _discoveredDevices.value = emptyList()
        runCatching {
            if (bt.isDiscovering) bt.cancelDiscovery()
            val started = bt.startDiscovery()
            if (!started) {
                _statusMessage.value = "Could not start Bluetooth scan"
            }
        }.onFailure {
            _statusMessage.value = "Scan error: ${it.message}"
        }
    }

    fun stopDiscovery() {
        val bt = adapter ?: return
        if (!hasScanPermission()) return
        runCatching {
            if (bt.isDiscovering) bt.cancelDiscovery()
        }
        _isDiscovering.value = false
    }

    fun startServer() {
        val bt = adapter ?: return
        if (serverRunning || !bt.isEnabled || !hasConnectPermission()) return
        serverRunning = true
        scope.launch {
            try {
                // Use insecure RFCOMM so two BT Chat phones can connect reliably even before pairing
                val srv = runCatching {
                    bt.listenUsingRfcommWithServiceRecord(SERVICE_NAME, CHAT_UUID)
                }.getOrElse {
                    bt.listenUsingInsecureRfcommWithServiceRecord(SERVICE_NAME, CHAT_UUID)
                }
                serverSocket = srv
                _statusMessage.value = "Listening for BT Chat peers..."
                while (isActive && serverRunning) {
                    val socket = try {
                        srv.accept()
                    } catch (e: IOException) {
                        if (serverRunning) Log.w(TAG, "Accept ended: ${e.message}")
                        break
                    } ?: continue
                    val address = socket.remoteDevice.address
                    val name = safeDeviceName(socket.remoteDevice)
                    peerNames[address] = name
                    attachSocket(address, name, socket)
                }
            } catch (e: Exception) {
                Log.w(TAG, "Server error: ${e.message}")
                _statusMessage.value = "Listener unavailable: ${e.message}"
            } finally {
                serverRunning = false
                runCatching { serverSocket?.close() }
                serverSocket = null
            }
        }
    }

    fun stopServer() {
        serverRunning = false
        runCatching { serverSocket?.close() }
        serverSocket = null
    }

    suspend fun connectToPeer(address: String): Boolean = withContext(Dispatchers.IO) {
        val bt = adapter ?: return@withContext false
        if (!hasConnectPermission() || !bt.isEnabled) {
            _statusMessage.value = "Bluetooth is off or missing permission"
            return@withContext false
        }
        sockets[address]?.let {
            if (it.isConnected) return@withContext true
        }
        stopDiscovery()
        val device = runCatching { bt.getRemoteDevice(address) }.getOrNull() ?: return@withContext false
        val name = safeDeviceName(device)
        _statusMessage.value = "Connecting to $name..."

        val socket = tryConnectSocket(device)
        if (socket != null) {
            attachSocket(address, name, socket)
            _statusMessage.value = "Connected to $name"
            true
        } else {
            _statusMessage.value = "Could not connect to $name — make sure BT Chat is open on their phone"
            false
        }
    }

    private fun tryConnectSocket(device: BluetoothDevice): BluetoothSocket? {
        // 1. Try secure RFCOMM
        runCatching {
            val s = device.createRfcommSocketToServiceRecord(CHAT_UUID)
            s.connect()
            return s
        }
        // 2. Fallback to insecure RFCOMM
        runCatching {
            val s = device.createInsecureRfcommSocketToServiceRecord(CHAT_UUID)
            s.connect()
            return s
        }
        return null
    }

    suspend fun openAudioServerSocket(): BluetoothServerSocket? = withContext(Dispatchers.IO) {
        val bt = adapter ?: return@withContext null
        if (!hasConnectPermission() || !bt.isEnabled) return@withContext null
        runCatching {
            bt.listenUsingRfcommWithServiceRecord(AUDIO_SERVICE_NAME, AUDIO_UUID)
        }.getOrElse {
            runCatching {
                bt.listenUsingInsecureRfcommWithServiceRecord(AUDIO_SERVICE_NAME, AUDIO_UUID)
            }.getOrNull()
        }
    }

    suspend fun connectAudioSocket(address: String): BluetoothSocket? = withContext(Dispatchers.IO) {
        val bt = adapter ?: return@withContext null
        if (!hasConnectPermission() || !bt.isEnabled) return@withContext null
        val device = runCatching { bt.getRemoteDevice(address) }.getOrNull() ?: return@withContext null
        repeat(6) { attempt ->
            runCatching {
                val s = device.createRfcommSocketToServiceRecord(AUDIO_UUID)
                s.connect()
                return@withContext s
            }
            runCatching {
                val s = device.createInsecureRfcommSocketToServiceRecord(AUDIO_UUID)
                s.connect()
                return@withContext s
            }
            if (attempt < 5) Thread.sleep(350L)
        }
        null
    }

    private fun attachSocket(address: String, initialName: String, socket: BluetoothSocket) {
        sockets.put(address, socket)?.let { old ->
            if (old !== socket) runCatching { old.close() }
        }
        peerNames[address] = initialName
        updateConnectedState()

        // Send HELLO handshake with our display name
        scope.launch {
            sendPacketInternal(
                address,
                WirePacket(
                    type = PacketType.HELLO,
                    senderName = localNameProvider(),
                    body = "BTChat"
                )
            )
        }

        scope.launch {
            try {
                val reader = BufferedReader(InputStreamReader(socket.inputStream, Charsets.UTF_8))
                while (isActive && socket.isConnected) {
                    val line = reader.readLine() ?: break
                    val packet = WirePacket.fromJsonLine(line) ?: continue
                    val resolvedName = packet.senderName.ifBlank { peerNames[address] ?: address }
                    peerNames[address] = resolvedName
                    _incomingPackets.emit(
                        IncomingPacketEvent(
                            peerAddress = address,
                            peerName = resolvedName,
                            transport = com.btchat.app.data.TransportMode.BLUETOOTH,
                            packet = packet
                        )
                    )
                }
            } catch (e: IOException) {
                Log.d(TAG, "Peer $address disconnected: ${e.message}")
            } finally {
                if (sockets[address] === socket) {
                    sockets.remove(address)
                }
                runCatching { socket.close() }
                updateConnectedState()
            }
        }
    }

    suspend fun sendPacket(address: String, packet: WirePacket): Boolean = withContext(Dispatchers.IO) {
        if (!sockets.containsKey(address) || sockets[address]?.isConnected != true) {
            val ok = connectToPeer(address)
            if (!ok) return@withContext false
        }
        sendPacketInternal(address, packet)
    }

    suspend fun broadcastPacket(packet: WirePacket): Int = withContext(Dispatchers.IO) {
        var sent = 0
        for (addr in sockets.keys.toList()) {
            if (sendPacketInternal(addr, packet)) sent++
        }
        sent
    }

    private fun sendPacketInternal(address: String, packet: WirePacket): Boolean {
        val socket = sockets[address] ?: return false
        val lock = writeLocks.getOrPut(address) { Any() }
        return synchronized(lock) {
            try {
                val out: OutputStream = socket.outputStream
                out.write(packet.toJsonLine().toByteArray(Charsets.UTF_8))
                out.flush()
                true
            } catch (e: IOException) {
                Log.w(TAG, "Send failed to $address: ${e.message}")
                sockets.remove(address)
                runCatching { socket.close() }
                updateConnectedState()
                false
            }
        }
    }

    fun isConnected(address: String): Boolean = sockets[address]?.isConnected == true

    fun getPeerName(address: String): String = peerNames[address] ?: address

    private fun updateConnectedState() {
        val connected = sockets.entries.filter { it.value.isConnected }.map { it.key }.toSet()
        _connectedAddresses.value = connected
        _pairedDevices.value = _pairedDevices.value.map { it.copy(isConnected = connected.contains(it.address)) }
        _discoveredDevices.value = _discoveredDevices.value.map { it.copy(isConnected = connected.contains(it.address)) }
    }

    private fun safeDeviceName(device: BluetoothDevice): String {
        return runCatching {
            device.name?.takeIf { it.isNotBlank() } ?: device.address
        }.getOrDefault(device.address)
    }

    fun closeAllConnections() {
        sockets.values.forEach { runCatching { it.close() } }
        sockets.clear()
        updateConnectedState()
    }

    fun destroy() {
        stopDiscovery()
        stopServer()
        closeAllConnections()
        if (receiverRegistered) {
            runCatching { context.unregisterReceiver(btReceiver) }
            receiverRegistered = false
        }
        scope.cancel()
    }
}
