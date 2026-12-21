/*
 * SPDX-FileCopyrightText: 2025 LibrePods contributors
 * SPDX-FileCopyrightText: 2026 BluedMC-Amethyst
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * Packet layouts are taken from LibrePods
 * (https://github.com/kavishdevar/librepods, AACPManager.kt and
 * Packets.kt), which reverse engineered Apple's accessory protocol.
 */

package org.lineageos.settings.airpods

/** Apple Accessory Communication Protocol over L2CAP PSM 0x1001. */
object AacpProtocol {
    const val PSM = 0x1001
    const val SERVICE_UUID = "74ec2172-0bad-4d01-8f77-997b2be0722a"

    private val HEADER = byteArrayOf(0x04, 0x00, 0x04, 0x00)

    object Opcode {
        const val BATTERY: Byte = 0x04
        const val EAR_DETECTION: Byte = 0x06
        const val CONTROL_COMMAND: Byte = 0x09
        const val REQUEST_NOTIFICATIONS: Byte = 0x0F
        const val INFORMATION: Byte = 0x1D
        const val CONVERSATION_AWARENESS: Byte = 0x4B
        const val SET_FEATURE_FLAGS: Byte = 0x4D
    }

    /** Control command identifiers this integration reads or writes. */
    object Control {
        const val LISTENING_MODE: Byte = 0x0D
        const val ONE_BUD_ANC: Byte = 0x1B
        const val ADAPTIVE_VOLUME: Byte = 0x26
        const val CONVERSATION_DETECT: Byte = 0x28
        const val ALLOW_OFF_OPTION: Byte = 0x34
    }

    /** Values of [Control.LISTENING_MODE]. */
    object ListeningMode {
        const val OFF = 1
        const val NOISE_CANCELLATION = 2
        const val TRANSPARENCY = 3
        const val ADAPTIVE = 4
    }

    /** Battery components in a [Opcode.BATTERY] packet. */
    object Component {
        const val RIGHT = 2
        const val LEFT = 4
        const val CASE = 8
    }

    private const val BATTERY_CHARGING = 1
    private const val BATTERY_DISCONNECTED = 4

    /** Ear detection states of one bud. */
    const val EAR_IN = 0
    const val EAR_OUT = 1
    const val EAR_IN_CASE = 2

    /** Sent raw (no data header) to open the session. */
    val HANDSHAKE = byteArrayOf(
        0x00, 0x00, 0x04, 0x00, 0x01, 0x00, 0x02, 0x00,
        0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00
    )

    val SET_FEATURE_FLAGS = data(
        Opcode.SET_FEATURE_FLAGS, 0x00,
        0xD7.toByte(), 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00
    )

    val REQUEST_NOTIFICATIONS = data(
        Opcode.REQUEST_NOTIFICATIONS, 0x00,
        0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte()
    )

    private fun data(vararg payload: Byte): ByteArray = HEADER + payload

    /** Boolean settings use 1 for on and 2 for off. */
    fun controlCommand(identifier: Byte, value: Int): ByteArray =
        data(Opcode.CONTROL_COMMAND, 0x00, identifier, value.toByte(), 0x00, 0x00, 0x00)

    data class Battery(val level: Int, val charging: Boolean)

    sealed interface Packet {
        /** Components that are not reported or are disconnected are absent. */
        data class BatteryInfo(val batteries: Map<Int, Battery>) : Packet
        data class EarDetection(val primary: Int, val secondary: Int) : Packet
        data class ControlCommand(val identifier: Byte, val value: Int) : Packet
        data class ConversationAwareness(val status: Int) : Packet
        data class Information(val name: String, val modelNumber: String) : Packet
    }

    fun parse(packet: ByteArray): Packet? {
        if (packet.size < 6) return null
        for (i in HEADER.indices) if (packet[i] != HEADER[i]) return null
        return when (packet[4]) {
            Opcode.BATTERY -> parseBattery(packet)
            Opcode.EAR_DETECTION -> if (packet.size >= 8) {
                Packet.EarDetection(packet[6].u(), packet[7].u())
            } else null
            Opcode.CONTROL_COMMAND -> if (packet.size >= 8) {
                Packet.ControlCommand(packet[6], packet[7].u())
            } else null
            Opcode.CONVERSATION_AWARENESS -> if (packet.size >= 10) {
                Packet.ConversationAwareness(packet[9].u())
            } else null
            Opcode.INFORMATION -> parseInformation(packet)
            else -> null
        }
    }

    private fun parseBattery(packet: ByteArray): Packet.BatteryInfo? {
        if (packet.size < 7) return null
        val count = packet[6].u()
        val batteries = mutableMapOf<Int, Battery>()
        for (i in 0 until count) {
            val off = 7 + 5 * i
            if (off + 3 >= packet.size) break
            val component = packet[off].u()
            val level = packet[off + 2].u()
            val status = packet[off + 3].u()
            if (status == BATTERY_DISCONNECTED || level > 100) continue
            batteries[component] = Battery(level, status == BATTERY_CHARGING)
        }
        return Packet.BatteryInfo(batteries)
    }

    /** NUL-separated strings: name, model number, manufacturer, serial, ... */
    private fun parseInformation(packet: ByteArray): Packet.Information? {
        val body = packet.copyOfRange(6, packet.size)
        var index = body.indexOfFirst { it == 0x00.toByte() }
        if (index < 0) return null
        val strings = mutableListOf<String>()
        while (index < body.size) {
            while (index < body.size && body[index] == 0x00.toByte()) index++
            if (index >= body.size) break
            val start = index
            while (index < body.size && body[index] != 0x00.toByte()) index++
            strings.add(body.copyOfRange(start, index).decodeToString())
        }
        // The first string is an identifier, not part of the device info.
        if (strings.size < 3) return null
        return Packet.Information(name = strings[1], modelNumber = strings[2])
    }

    /** Model numbers (both buds and case) with Adaptive listening mode. */
    private val ADAPTIVE_MODELS = setOf(
        "A3055", "A3056", "A3057", // AirPods 4 (ANC)
        "A3531", "A3532", "A3533", // AirPods 5
        "A3439", "A3440", "A3441", // AirPods 5 with wireless charging case
        "A2698", "A2699", "A2931", // AirPods Pro 2 (Lightning)
        "A3047", "A3048", "A3049", // AirPods Pro 2 (USB-C)
        "A3063", "A3064", "A3065", // AirPods Pro 3
    )

    fun supportsAdaptive(modelNumber: String?): Boolean = modelNumber in ADAPTIVE_MODELS

    private fun Byte.u(): Int = toInt() and 0xFF
}
