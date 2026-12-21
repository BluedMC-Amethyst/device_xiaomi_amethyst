/*
 * SPDX-FileCopyrightText: 2025 LibrePods contributors
 * SPDX-FileCopyrightText: 2026 BluedMC-Amethyst
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * The session start-up, ear detection and conversation awareness handling
 * follow LibrePods (https://github.com/kavishdevar/librepods,
 * AirPodsService.kt and MediaController.kt).
 */

package org.lineageos.settings.airpods

import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothSocket
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import android.service.quicksettings.TileService
import android.util.Log
import android.view.KeyEvent
import androidx.preference.PreferenceManager
import java.io.IOException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.lineageos.settings.airpods.AacpProtocol.Packet

data class AirPodsState(
    val address: String,
    val name: String,
    val modelNumber: String? = null,
    val batteries: Map<Int, AacpProtocol.Battery> = emptyMap(),
    /** Control command values the AirPods have reported, by identifier. */
    val controls: Map<Byte, Int> = emptyMap(),
) {
    val listeningMode: Int? get() = controls[AacpProtocol.Control.LISTENING_MODE]
    val supportsListeningMode: Boolean get() = listeningMode != null
    val supportsAdaptive: Boolean get() = AacpProtocol.supportsAdaptive(modelNumber)
    val offAllowed: Boolean get() = controls[AacpProtocol.Control.ALLOW_OFF_OPTION] == 1

    fun isOn(identifier: Byte): Boolean? = controls[identifier]?.let { it == 1 }

    /** Listening modes in the order the tile cycles through them. */
    fun availableModes(): List<Int> = buildList {
        if (offAllowed) add(AacpProtocol.ListeningMode.OFF)
        add(AacpProtocol.ListeningMode.TRANSPARENCY)
        if (supportsAdaptive) add(AacpProtocol.ListeningMode.ADAPTIVE)
        add(AacpProtocol.ListeningMode.NOISE_CANCELLATION)
    }
}

/**
 * Keeps one AACP session open to the connected AirPods. Everything except
 * the blocking socket reads runs on one handler thread.
 */
object AirPodsController {
    private const val TAG = "AirPods"

    const val PREF_EAR_DETECTION = "airpods_ear_detection"

    private const val CONNECT_TIMEOUT_MS = 10_000L
    private const val CONNECT_RETRIES = 3
    private const val RETRY_DELAY_MS = 3_000L
    private const val RESEND_SETUP_DELAY_MS = 1_000L

    /** Conversation awareness lowers media to this share of its volume. */
    private const val CONVERSATION_VOLUME_PERCENT = 40
    private const val VOLUME_STEP_MS = 50L

    private val _state = MutableStateFlow<AirPodsState?>(null)
    val state: StateFlow<AirPodsState?> = _state.asStateFlow()

    private lateinit var appContext: Context
    private lateinit var handler: Handler
    private lateinit var audioManager: AudioManager

    private var socket: BluetoothSocket? = null
    private var sessionDevice: BluetoothDevice? = null
    private var connecting: String? = null
    private var lastPacketAt = 0L

    private var inEarCount: Int? = null
    private var pausedByEarDetection = false
    private var volumeBeforeConversation: Int? = null

    private val aclConnected = mutableSetOf<String>()

    @Synchronized
    fun init(context: Context) {
        if (::appContext.isInitialized) return
        appContext = context.applicationContext
        audioManager = appContext.getSystemService(AudioManager::class.java)
        handler = Handler(HandlerThread("AirPods").apply { start() }.looper)

        val filter = IntentFilter().apply {
            addAction(BluetoothDevice.ACTION_ACL_CONNECTED)
            addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED)
            addAction(BluetoothDevice.ACTION_UUID)
            addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
        }
        appContext.registerReceiver(receiver, filter, null, handler, Context.RECEIVER_EXPORTED)
        handler.post { scanConnectedDevices() }
    }

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == BluetoothAdapter.ACTION_STATE_CHANGED) {
                if (intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, -1) != BluetoothAdapter.STATE_ON) {
                    aclConnected.clear()
                    closeSession("Bluetooth turned off")
                }
                return
            }
            val device = intent.getParcelableExtra(
                BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java
            ) ?: return
            when (intent.action) {
                BluetoothDevice.ACTION_ACL_CONNECTED -> {
                    aclConnected.add(device.address)
                    maybeConnect(device)
                }
                BluetoothDevice.ACTION_ACL_DISCONNECTED -> {
                    aclConnected.remove(device.address)
                    if (sessionDevice?.address == device.address) closeSession("ACL disconnected")
                }
                // The first connection after pairing has no cached UUIDs yet.
                BluetoothDevice.ACTION_UUID -> {
                    if (device.address in aclConnected) maybeConnect(device)
                }
            }
        }
    }

    private fun adapter(): BluetoothAdapter? =
        appContext.getSystemService(BluetoothManager::class.java)?.adapter

    private fun scanConnectedDevices() {
        val adapter = adapter() ?: return
        if (!adapter.isEnabled) return
        adapter.bondedDevices.orEmpty().filter { it.isConnected }.forEach {
            aclConnected.add(it.address)
            maybeConnect(it)
        }
    }

    private fun isAirPods(device: BluetoothDevice): Boolean =
        device.uuids?.any { it.uuid.toString().equals(AacpProtocol.SERVICE_UUID, true) } == true

    private fun maybeConnect(device: BluetoothDevice) {
        if (!isAirPods(device)) return
        if (sessionDevice != null || connecting != null) return
        connect(device, 1)
    }

    private fun connect(device: BluetoothDevice, attempt: Int) {
        if (device.address !in aclConnected || sessionDevice != null) {
            connecting = null
            return
        }
        connecting = device.address
        Thread({ openSocket(device, attempt) }, "AirPods-connect").start()
    }

    private fun openSocket(device: BluetoothDevice, attempt: Int) {
        val sock = try {
            // Hidden API: a classic (BR/EDR) L2CAP socket on a fixed PSM.
            BluetoothDevice::class.java
                .getMethod("createL2capSocket", Int::class.javaPrimitiveType)
                .invoke(device, AacpProtocol.PSM) as BluetoothSocket
        } catch (e: ReflectiveOperationException) {
            Log.e(TAG, "createL2capSocket is not available", e)
            handler.post { connecting = null }
            return
        }
        val timeout = Runnable { runCatching { sock.close() } }
        handler.postDelayed(timeout, CONNECT_TIMEOUT_MS)
        try {
            sock.connect()
        } catch (e: IOException) {
            handler.removeCallbacks(timeout)
            runCatching { sock.close() }
            Log.w(TAG, "AACP connect attempt $attempt failed: ${e.message}")
            handler.post {
                if (attempt < CONNECT_RETRIES) {
                    handler.postDelayed({ connect(device, attempt + 1) }, RETRY_DELAY_MS)
                } else {
                    connecting = null
                }
            }
            return
        }
        handler.removeCallbacks(timeout)
        handler.post { startSession(device, sock) }
    }

    private fun startSession(device: BluetoothDevice, sock: BluetoothSocket) {
        connecting = null
        if (device.address !in aclConnected || sessionDevice != null) {
            runCatching { sock.close() }
            return
        }
        Log.i(TAG, "AACP session open to ${device.address}")
        socket = sock
        sessionDevice = device
        inEarCount = null
        pausedByEarDetection = false
        lastPacketAt = 0L
        _state.value = AirPodsState(address = device.address, name = device.alias ?: device.name ?: "AirPods")
        markUntetheredHeadset(device)
        requestTileUpdate()

        Thread({ readLoop(sock) }, "AirPods-reader").start()
        sendSetup()
        // Some firmware ignores the first requests; repeat them once if
        // nothing came back.
        handler.postDelayed({
            if (socket === sock && lastPacketAt == 0L) sendSetup()
        }, RESEND_SETUP_DELAY_MS)
    }

    private fun sendSetup() {
        send(AacpProtocol.HANDSHAKE)
        send(AacpProtocol.SET_FEATURE_FLAGS)
        send(AacpProtocol.REQUEST_NOTIFICATIONS)
    }

    private fun readLoop(sock: BluetoothSocket) {
        val buffer = ByteArray(1024)
        try {
            val input = sock.inputStream
            while (true) {
                val n = input.read(buffer)
                if (n < 0) break
                if (n == 0) continue
                val packet = buffer.copyOf(n)
                handler.post { if (socket === sock) onPacket(packet) }
            }
        } catch (e: IOException) {
            Log.d(TAG, "AACP read ended: ${e.message}")
        }
        handler.post { if (socket === sock) closeSession("socket closed") }
    }

    private fun send(packet: ByteArray): Boolean {
        val sock = socket ?: return false
        return try {
            sock.outputStream.write(packet)
            sock.outputStream.flush()
            true
        } catch (e: IOException) {
            Log.w(TAG, "AACP write failed: ${e.message}")
            false
        }
    }

    private fun closeSession(reason: String) {
        val sock = socket
        socket = null
        connecting = null
        if (sessionDevice != null) Log.i(TAG, "AACP session closed: $reason")
        sessionDevice = null
        runCatching { sock?.close() }
        restoreConversationVolume()
        inEarCount = null
        pausedByEarDetection = false
        if (_state.value != null) {
            _state.value = null
            requestTileUpdate()
        }
    }

    private fun onPacket(packet: ByteArray) {
        lastPacketAt = SystemClock.elapsedRealtime()
        val current = _state.value ?: return
        when (val p = AacpProtocol.parse(packet)) {
            is Packet.BatteryInfo -> {
                _state.value = current.copy(batteries = p.batteries)
                publishBattery(p.batteries)
                requestTileUpdate()
            }
            is Packet.ControlCommand -> {
                _state.value = current.copy(controls = current.controls + (p.identifier to p.value))
                if (p.identifier == AacpProtocol.Control.LISTENING_MODE) requestTileUpdate()
            }
            is Packet.Information -> {
                _state.value = current.copy(modelNumber = p.modelNumber)
                sessionDevice?.let { setMetadata(it, BluetoothDevice.METADATA_MODEL_NAME, p.name) }
            }
            is Packet.EarDetection -> onEarDetection(p)
            is Packet.ConversationAwareness -> onConversationAwareness(p.status)
            null -> Unit
        }
    }

    // Ear detection: pause when a worn bud comes out, resume when it goes
    // back in, but only if we were the ones who paused.
    private fun onEarDetection(p: Packet.EarDetection) {
        val count = listOf(p.primary, p.secondary).count { it == AacpProtocol.EAR_IN }
        val previous = inEarCount
        inEarCount = count
        if (previous == null || count == previous) return
        val enabled = PreferenceManager.getDefaultSharedPreferences(appContext)
            .getBoolean(PREF_EAR_DETECTION, true)
        if (!enabled) return
        if (count < previous) {
            if (previous > 0 && audioManager.isMusicActive) {
                sendMediaKey(KeyEvent.KEYCODE_MEDIA_PAUSE)
                pausedByEarDetection = true
            }
        } else if (pausedByEarDetection) {
            sendMediaKey(KeyEvent.KEYCODE_MEDIA_PLAY)
            pausedByEarDetection = false
        }
    }

    private fun sendMediaKey(code: Int) {
        audioManager.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
        audioManager.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
    }

    // Conversation awareness: 1/2 mean the user started speaking, 6/8/9
    // that the conversation ended.
    private fun onConversationAwareness(status: Int) {
        when (status) {
            1, 2 -> if (volumeBeforeConversation == null && audioManager.isMusicActive) {
                val volume = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
                volumeBeforeConversation = volume
                rampVolume(volume, volume * CONVERSATION_VOLUME_PERCENT / 100)
            }
            6, 8, 9 -> restoreConversationVolume()
        }
    }

    private fun restoreConversationVolume() {
        val target = volumeBeforeConversation ?: return
        volumeBeforeConversation = null
        rampVolume(audioManager.getStreamVolume(AudioManager.STREAM_MUSIC), target)
    }

    private var rampToken = 0

    private fun rampVolume(from: Int, to: Int) {
        val token = ++rampToken
        if (from == to) return
        val step = if (to > from) 1 else -1
        var level = from
        handler.post(object : Runnable {
            override fun run() {
                if (token != rampToken) return
                level += step
                audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, level, 0)
                if (level != to) handler.postDelayed(this, VOLUME_STEP_MS)
            }
        })
    }

    // Untethered headset metadata drives the left/right/case battery header
    // on the Settings device page.
    private fun markUntetheredHeadset(device: BluetoothDevice) {
        setMetadata(device, BluetoothDevice.METADATA_IS_UNTETHERED_HEADSET, "true")
        setMetadata(device, BluetoothDevice.METADATA_DEVICE_TYPE,
            BluetoothDevice.DEVICE_TYPE_UNTETHERED_HEADSET)
        setMetadata(device, BluetoothDevice.METADATA_MANUFACTURER_NAME, "Apple Inc.")
    }

    private fun publishBattery(batteries: Map<Int, AacpProtocol.Battery>) {
        val device = sessionDevice ?: return
        fun put(component: Int, levelKey: Int, chargingKey: Int) {
            val battery = batteries[component]
            setMetadata(device, levelKey, battery?.level?.toString() ?: "-1")
            setMetadata(device, chargingKey, (battery?.charging == true).toString())
        }
        put(AacpProtocol.Component.LEFT, BluetoothDevice.METADATA_UNTETHERED_LEFT_BATTERY,
            BluetoothDevice.METADATA_UNTETHERED_LEFT_CHARGING)
        put(AacpProtocol.Component.RIGHT, BluetoothDevice.METADATA_UNTETHERED_RIGHT_BATTERY,
            BluetoothDevice.METADATA_UNTETHERED_RIGHT_CHARGING)
        put(AacpProtocol.Component.CASE, BluetoothDevice.METADATA_UNTETHERED_CASE_BATTERY,
            BluetoothDevice.METADATA_UNTETHERED_CASE_CHARGING)
    }

    private fun setMetadata(device: BluetoothDevice, key: Int, value: String) {
        try {
            if (!device.setMetadata(key, value.toByteArray())) {
                Log.w(TAG, "setMetadata($key) was rejected")
            }
        } catch (e: RuntimeException) {
            Log.w(TAG, "setMetadata($key) failed: ${e.message}")
        }
    }

    private fun requestTileUpdate() {
        TileService.requestListeningState(
            appContext, ComponentName(appContext, AirPodsTileService::class.java)
        )
    }

    // Commands from the UI and the tile. The AirPods report most changes
    // back, but update the local state right away as LibrePods does.

    fun setListeningMode(mode: Int) = handler.post { sendControl(AacpProtocol.Control.LISTENING_MODE, mode) }

    fun setControl(identifier: Byte, enabled: Boolean) =
        handler.post { sendControl(identifier, if (enabled) 1 else 2) }

    fun cycleListeningMode() = handler.post {
        val current = _state.value ?: return@post
        val modes = current.availableModes()
        val index = modes.indexOf(current.listeningMode)
        sendControl(AacpProtocol.Control.LISTENING_MODE, modes[(index + 1) % modes.size])
    }

    private fun sendControl(identifier: Byte, value: Int) {
        if (!send(AacpProtocol.controlCommand(identifier, value))) return
        val current = _state.value ?: return
        _state.value = current.copy(controls = current.controls + (identifier to value))
        if (identifier == AacpProtocol.Control.LISTENING_MODE) requestTileUpdate()
    }
}
