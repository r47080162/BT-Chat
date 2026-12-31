package com.btchat.app.calling

import android.annotation.SuppressLint
import android.bluetooth.BluetoothServerSocket
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.media.Ringtone
import android.media.RingtoneManager
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.NoiseSuppressor
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Base64
import android.util.Log
import androidx.core.content.ContextCompat
import com.btchat.app.data.CallDirection
import com.btchat.app.data.CallLogEntity
import com.btchat.app.data.TransportMode
import com.btchat.app.transport.BluetoothTransportManager
import com.btchat.app.transport.PacketType
import com.btchat.app.transport.WifiTransportManager
import com.btchat.app.transport.WirePacket
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.IOException
import java.util.UUID

enum class CallPhase {
    IDLE,
    OUTGOING_RINGING,
    INCOMING_RINGING,
    CONNECTING,
    ACTIVE,
    ENDED
}

data class ActiveCallState(
    val phase: CallPhase = CallPhase.IDLE,
    val callId: String = "",
    val peerAddress: String = "",
    val peerName: String = "",
    val transport: TransportMode = TransportMode.BLUETOOTH,
    val isOutgoing: Boolean = true,
    val durationSeconds: Int = 0,
    val isMuted: Boolean = false,
    val isSpeakerOn: Boolean = false,
    val statusText: String = ""
)

@SuppressLint("MissingPermission")
class CallManager(
    private val context: Context,
    private val btTransport: BluetoothTransportManager,
    private val wifiTransport: WifiTransportManager,
    private val localNameProvider: () -> String,
    private val onCallFinished: (CallLogEntity) -> Unit
) {
    companion object {
        private const val TAG = "BTChatCall"
        private const val BT_SAMPLE_RATE = 16000
        private const val WIFI_SAMPLE_RATE = 8000
        private const val CHANNEL_IN = AudioFormat.CHANNEL_IN_MONO
        private const val CHANNEL_OUT = AudioFormat.CHANNEL_OUT_MONO
        private const val AUDIO_ENCODING = AudioFormat.ENCODING_PCM_16BIT
        private const val BT_FRAME_BYTES = 640
        private const val WIFI_FRAME_BYTES = 960 // 60ms at 8kHz 16-bit mono
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    private val _state = MutableStateFlow(ActiveCallState())
    val state: StateFlow<ActiveCallState> = _state.asStateFlow()

    @Volatile
    private var btAudioSocket: BluetoothSocket? = null

    @Volatile
    private var btAudioServerSocket: BluetoothServerSocket? = null

    @Volatile
    private var wifiAudioTrack: AudioTrack? = null

    private var timerJob: Job? = null
    private var timeoutJob: Job? = null
    private var audioTxJob: Job? = null
    private var audioRxJob: Job? = null
    private var activeRingtone: Ringtone? = null
    private var hasLoggedCurrentCall = false

    fun hasMicPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            android.Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
    }

    private suspend fun sendSignal(transport: TransportMode, peerAddress: String, packet: WirePacket): Boolean {
        return when (transport) {
            TransportMode.BLUETOOTH -> btTransport.sendPacket(peerAddress, packet)
            TransportMode.WIFI -> wifiTransport.sendPacket(peerAddress, packet)
        }
    }

    fun startOutgoingCall(peerAddress: String, peerName: String, transport: TransportMode) {
        if (_state.value.phase != CallPhase.IDLE) return
        val callId = UUID.randomUUID().toString()
        hasLoggedCurrentCall = false
        val label = if (transport == TransportMode.BLUETOOTH) "Bluetooth RFCOMM" else "Wi-Fi"
        _state.value = ActiveCallState(
            phase = CallPhase.OUTGOING_RINGING,
            callId = callId,
            peerAddress = peerAddress,
            peerName = peerName,
            transport = transport,
            isOutgoing = true,
            statusText = "Calling via $label..."
        )
        scope.launch {
            val sent = sendSignal(
                transport,
                peerAddress,
                WirePacket(
                    id = callId,
                    type = PacketType.CALL_OFFER,
                    senderName = localNameProvider(),
                    body = callId
                )
            )
            if (!sent) {
                finishCall("Could not reach peer over $label")
                return@launch
            }
            startRingTimeout()
        }
    }

    fun handleIncomingOffer(peerAddress: String, peerName: String, transport: TransportMode, packet: WirePacket) {
        if (_state.value.phase != CallPhase.IDLE) {
            scope.launch {
                sendSignal(
                    transport,
                    peerAddress,
                    WirePacket(type = PacketType.CALL_REJECT, senderName = localNameProvider(), body = packet.body.ifBlank { packet.id })
                )
            }
            return
        }
        hasLoggedCurrentCall = false
        val callId = packet.body.ifBlank { packet.id }
        val label = if (transport == TransportMode.BLUETOOTH) "Bluetooth" else "Wi-Fi"
        _state.value = ActiveCallState(
            phase = CallPhase.INCOMING_RINGING,
            callId = callId,
            peerAddress = peerAddress,
            peerName = peerName,
            transport = transport,
            isOutgoing = false,
            statusText = "Incoming $label voice call"
        )
        startRinging()
        startRingTimeout()
    }

    fun answerCall() {
        val current = _state.value
        if (current.phase != CallPhase.INCOMING_RINGING) return
        stopRinging()
        timeoutJob?.cancel()
        _state.value = current.copy(phase = CallPhase.CONNECTING, statusText = "Connecting audio...")

        scope.launch {
            if (current.transport == TransportMode.WIFI) {
                val sent = sendSignal(
                    TransportMode.WIFI,
                    current.peerAddress,
                    WirePacket(type = PacketType.CALL_ANSWER, senderName = localNameProvider(), body = current.callId)
                )
                if (!sent) {
                    finishCall("Lost Wi-Fi connection to caller")
                    return@launch
                }
                startWifiAudioBridge(current.peerAddress)
            } else {
                val server = btTransport.openAudioServerSocket()
                if (server == null) {
                    sendSignal(
                        TransportMode.BLUETOOTH,
                        current.peerAddress,
                        WirePacket(type = PacketType.CALL_REJECT, senderName = localNameProvider(), body = current.callId)
                    )
                    finishCall("Bluetooth audio unavailable")
                    return@launch
                }
                btAudioServerSocket = server
                val sent = sendSignal(
                    TransportMode.BLUETOOTH,
                    current.peerAddress,
                    WirePacket(type = PacketType.CALL_ANSWER, senderName = localNameProvider(), body = current.callId)
                )
                if (!sent) {
                    finishCall("Lost Bluetooth connection to caller")
                    return@launch
                }
                val socket = try {
                    server.accept()
                } catch (e: IOException) {
                    Log.w(TAG, "BT audio accept error: ${e.message}")
                    null
                } finally {
                    runCatching { server.close() }
                    btAudioServerSocket = null
                }
                if (socket == null) {
                    finishCall("Audio stream failed to connect")
                    return@launch
                }
                startBluetoothAudioBridge(socket)
            }
        }
    }

    fun handleIncomingAnswer(peerAddress: String, transport: TransportMode, packet: WirePacket) {
        val current = _state.value
        if (current.phase != CallPhase.OUTGOING_RINGING ||
            current.transport != transport ||
            !current.peerAddress.equals(peerAddress, ignoreCase = true)
        ) return
        timeoutJob?.cancel()
        _state.value = current.copy(phase = CallPhase.CONNECTING, statusText = "Connecting audio...")

        scope.launch {
            if (transport == TransportMode.WIFI) {
                startWifiAudioBridge(peerAddress)
            } else {
                val socket = btTransport.connectAudioSocket(peerAddress)
                if (socket == null) {
                    sendSignal(
                        TransportMode.BLUETOOTH,
                        peerAddress,
                        WirePacket(type = PacketType.CALL_END, senderName = localNameProvider(), body = current.callId)
                    )
                    finishCall("Could not establish Bluetooth voice stream")
                    return@launch
                }
                startBluetoothAudioBridge(socket)
            }
        }
    }

    fun handleIncomingAudioFrame(peerAddress: String, base64Pcm: String) {
        val current = _state.value
        if (current.phase != CallPhase.ACTIVE ||
            current.transport != TransportMode.WIFI ||
            !current.peerAddress.equals(peerAddress, ignoreCase = true)
        ) return
        val bytes = runCatching { Base64.decode(base64Pcm, Base64.NO_WRAP) }.getOrNull() ?: return
        runCatching { wifiAudioTrack?.write(bytes, 0, bytes.size) }
    }

    fun rejectCall() {
        val current = _state.value
        if (current.phase == CallPhase.IDLE) return
        stopRinging()
        timeoutJob?.cancel()
        scope.launch {
            sendSignal(
                current.transport,
                current.peerAddress,
                WirePacket(type = PacketType.CALL_REJECT, senderName = localNameProvider(), body = current.callId)
            )
        }
        finishCall("Call declined")
    }

    fun endCall() {
        val current = _state.value
        if (current.phase == CallPhase.IDLE || current.phase == CallPhase.ENDED) return
        stopRinging()
        timeoutJob?.cancel()
        scope.launch {
            sendSignal(
                current.transport,
                current.peerAddress,
                WirePacket(type = PacketType.CALL_END, senderName = localNameProvider(), body = current.callId)
            )
        }
        finishCall("Call ended")
    }

    fun handleRemoteRejectOrEnd(peerAddress: String, statusText: String) {
        val current = _state.value
        if (current.phase == CallPhase.IDLE || !current.peerAddress.equals(peerAddress, ignoreCase = true)) return
        stopRinging()
        timeoutJob?.cancel()
        finishCall(statusText)
    }

    fun toggleMute() {
        val current = _state.value
        _state.value = current.copy(isMuted = !current.isMuted)
    }

    fun toggleSpeaker() {
        val current = _state.value
        val next = !current.isSpeakerOn
        _state.value = current.copy(isSpeakerOn = next)
        applySpeakerphone(next)
    }

    @Suppress("DEPRECATION")
    private fun applySpeakerphone(enabled: Boolean) {
        runCatching { audioManager.isSpeakerphoneOn = enabled }
    }

    private fun startDurationTimer() {
        timerJob?.cancel()
        timerJob = scope.launch {
            while (isActive && _state.value.phase == CallPhase.ACTIVE) {
                delay(1000L)
                _state.value = _state.value.copy(durationSeconds = _state.value.durationSeconds + 1)
            }
        }
    }

    private fun startWifiAudioBridge(peerAddress: String) {
        _state.value = _state.value.copy(
            phase = CallPhase.ACTIVE,
            durationSeconds = 0,
            statusText = "Connected • Wi-Fi Audio"
        )
        runCatching {
            audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
            applySpeakerphone(_state.value.isSpeakerOn)
        }
        startDurationTimer()

        // Create playback track for incoming base64 PCM frames
        val minOut = AudioTrack.getMinBufferSize(WIFI_SAMPLE_RATE, CHANNEL_OUT, AUDIO_ENCODING)
            .coerceAtLeast(WIFI_FRAME_BYTES * 4)
        wifiAudioTrack = runCatching {
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setSampleRate(WIFI_SAMPLE_RATE)
                        .setChannelMask(CHANNEL_OUT)
                        .setEncoding(AUDIO_ENCODING)
                        .build()
                )
                .setBufferSizeInBytes(minOut)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
                .apply { play() }
        }.getOrNull()

        audioTxJob?.cancel()
        audioTxJob = scope.launch {
            if (!hasMicPermission()) return@launch
            val minIn = AudioRecord.getMinBufferSize(WIFI_SAMPLE_RATE, CHANNEL_IN, AUDIO_ENCODING)
                .coerceAtLeast(WIFI_FRAME_BYTES * 2)
            val recorder = runCatching {
                AudioRecord(MediaRecorder.AudioSource.VOICE_COMMUNICATION, WIFI_SAMPLE_RATE, CHANNEL_IN, AUDIO_ENCODING, minIn)
            }.getOrNull() ?: return@launch

            val aec = if (AcousticEchoCanceler.isAvailable()) {
                runCatching { AcousticEchoCanceler.create(recorder.audioSessionId)?.apply { enabled = true } }.getOrNull()
            } else null
            val ns = if (NoiseSuppressor.isAvailable()) {
                runCatching { NoiseSuppressor.create(recorder.audioSessionId)?.apply { enabled = true } }.getOrNull()
            } else null

            try {
                val buf = ByteArray(WIFI_FRAME_BYTES)
                recorder.startRecording()
                while (isActive && _state.value.phase == CallPhase.ACTIVE) {
                    val read = recorder.read(buf, 0, buf.size)
                    if (read > 0 && !_state.value.isMuted) {
                        val b64 = Base64.encodeToString(buf.copyOf(read), Base64.NO_WRAP)
                        wifiTransport.sendPacket(
                            peerAddress,
                            WirePacket(
                                type = PacketType.AUDIO_FRAME,
                                senderName = localNameProvider(),
                                body = b64
                            )
                        )
                    }
                }
            } finally {
                runCatching { recorder.stop() }
                runCatching { recorder.release() }
                runCatching { aec?.release() }
                runCatching { ns?.release() }
            }
        }
    }

    private fun startBluetoothAudioBridge(socket: BluetoothSocket) {
        btAudioSocket = socket
        _state.value = _state.value.copy(
            phase = CallPhase.ACTIVE,
            durationSeconds = 0,
            statusText = "Connected • Bluetooth Audio"
        )
        runCatching {
            audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
            applySpeakerphone(_state.value.isSpeakerOn)
        }
        startDurationTimer()

        audioTxJob?.cancel()
        audioTxJob = scope.launch {
            if (!hasMicPermission()) return@launch
            val minBuf = AudioRecord.getMinBufferSize(BT_SAMPLE_RATE, CHANNEL_IN, AUDIO_ENCODING)
                .coerceAtLeast(BT_FRAME_BYTES * 2)
            val recorder = runCatching {
                AudioRecord(MediaRecorder.AudioSource.VOICE_COMMUNICATION, BT_SAMPLE_RATE, CHANNEL_IN, AUDIO_ENCODING, minBuf)
            }.getOrNull() ?: return@launch

            val aec = if (AcousticEchoCanceler.isAvailable()) {
                runCatching { AcousticEchoCanceler.create(recorder.audioSessionId)?.apply { enabled = true } }.getOrNull()
            } else null
            val ns = if (NoiseSuppressor.isAvailable()) {
                runCatching { NoiseSuppressor.create(recorder.audioSessionId)?.apply { enabled = true } }.getOrNull()
            } else null

            try {
                val out = socket.outputStream
                val buf = ByteArray(BT_FRAME_BYTES)
                val silence = ByteArray(BT_FRAME_BYTES)
                recorder.startRecording()
                while (isActive && _state.value.phase == CallPhase.ACTIVE && socket.isConnected) {
                    val read = recorder.read(buf, 0, buf.size)
                    if (read > 0) {
                        out.write(if (_state.value.isMuted) silence else buf, 0, read)
                        out.flush()
                    }
                }
            } catch (_: IOException) {
            } finally {
                runCatching { recorder.stop() }
                runCatching { recorder.release() }
                runCatching { aec?.release() }
                runCatching { ns?.release() }
            }
        }

        audioRxJob?.cancel()
        audioRxJob = scope.launch {
            val minBuf = AudioTrack.getMinBufferSize(BT_SAMPLE_RATE, CHANNEL_OUT, AUDIO_ENCODING)
                .coerceAtLeast(BT_FRAME_BYTES * 2)
            val track = runCatching {
                AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setSampleRate(BT_SAMPLE_RATE)
                            .setChannelMask(CHANNEL_OUT)
                            .setEncoding(AUDIO_ENCODING)
                            .build()
                    )
                    .setBufferSizeInBytes(minBuf)
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build()
            }.getOrNull() ?: return@launch

            try {
                val input = socket.inputStream
                val buf = ByteArray(BT_FRAME_BYTES * 2)
                track.play()
                while (isActive && _state.value.phase == CallPhase.ACTIVE && socket.isConnected) {
                    val read = input.read(buf)
                    if (read <= 0) break
                    track.write(buf, 0, read)
                }
            } catch (_: IOException) {
            } finally {
                runCatching { track.stop() }
                runCatching { track.release() }
                if (_state.value.phase == CallPhase.ACTIVE) finishCall("Call ended")
            }
        }
    }

    private fun startRingTimeout() {
        timeoutJob?.cancel()
        timeoutJob = scope.launch {
            delay(35_000L)
            val phase = _state.value.phase
            if (phase == CallPhase.OUTGOING_RINGING || phase == CallPhase.INCOMING_RINGING) {
                sendSignal(
                    _state.value.transport,
                    _state.value.peerAddress,
                    WirePacket(type = PacketType.CALL_END, senderName = localNameProvider(), body = _state.value.callId)
                )
                finishCall("No answer")
            }
        }
    }

    private fun startRinging() {
        runCatching {
            val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            activeRingtone = RingtoneManager.getRingtone(context, uri)?.apply {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) isLooping = true
                play()
            }
        }
        runCatching {
            val pattern = longArrayOf(0, 600, 800)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
                vm.defaultVibrator.vibrate(VibrationEffect.createWaveform(pattern, 0))
            } else {
                @Suppress("DEPRECATION")
                val v = context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
                v.vibrate(VibrationEffect.createWaveform(pattern, 0))
            }
        }
    }

    private fun stopRinging() {
        runCatching { activeRingtone?.stop() }
        activeRingtone = null
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
                vm.defaultVibrator.cancel()
            } else {
                @Suppress("DEPRECATION")
                val v = context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
                v.cancel()
            }
        }
    }

    private fun finishCall(reason: String) {
        val current = _state.value
        if (current.phase == CallPhase.IDLE) return

        stopRinging()
        timerJob?.cancel()
        timeoutJob?.cancel()
        audioTxJob?.cancel()
        audioRxJob?.cancel()

        runCatching { btAudioServerSocket?.close() }
        btAudioServerSocket = null
        runCatching { btAudioSocket?.close() }
        btAudioSocket = null
        runCatching { wifiAudioTrack?.stop() }
        runCatching { wifiAudioTrack?.release() }
        wifiAudioTrack = null

        runCatching {
            applySpeakerphone(false)
            audioManager.mode = AudioManager.MODE_NORMAL
        }

        if (!hasLoggedCurrentCall && current.peerAddress.isNotBlank()) {
            hasLoggedCurrentCall = true
            val direction = when {
                current.isOutgoing -> CallDirection.OUTGOING
                current.durationSeconds > 0 -> CallDirection.INCOMING
                else -> CallDirection.MISSED
            }
            onCallFinished(
                CallLogEntity(
                    id = current.callId.ifBlank { UUID.randomUUID().toString() },
                    peerAddress = current.peerAddress,
                    peerName = current.peerName.ifBlank { current.peerAddress },
                    transport = current.transport,
                    direction = direction,
                    timestamp = System.currentTimeMillis(),
                    durationSeconds = current.durationSeconds
                )
            )
        }

        _state.value = current.copy(phase = CallPhase.ENDED, statusText = reason)
        scope.launch {
            delay(1400L)
            if (_state.value.phase == CallPhase.ENDED) {
                _state.value = ActiveCallState()
            }
        }
    }

    fun destroy() {
        stopRinging()
        finishCall("Closed")
    }
}
