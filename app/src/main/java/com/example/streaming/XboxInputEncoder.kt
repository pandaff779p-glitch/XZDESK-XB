package com.example.streaming

import com.example.data.model.GamepadState
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.roundToInt

/**
 * Serializes Xbox GSSV WebRTC input channel binary packets (little-endian).
 * Supports metadata handshake, 125 Hz / immediate-delta gamepad frames,
 * and incoming controller rumble parsing.
 */
class XboxInputEncoder {
    private var sequenceId = 0

    companion object {
        const val REPORT_TYPE_METADATA = 0x08
        const val REPORT_TYPE_GAMEPAD = 0x02
        const val REPORT_TYPE_RUMBLE = 0x04
    }

    fun buildMetadataPacket(
        width: Int = 1920,
        height: Int = 1080,
        maxTouches: Int = 0
    ): ByteArray {
        val buf = ByteBuffer.allocate(15).order(ByteOrder.LITTLE_ENDIAN)
        buf.put(REPORT_TYPE_METADATA.toByte())
        buf.putInt(sequenceId++)
        buf.putDouble(System.currentTimeMillis().toDouble())
        buf.put(maxTouches.toByte())
        // Keep compact metadata report header aligned with GSSV input v1..v8
        return buf.array().copyOf(15)
    }

    fun buildClientMetadataPacket(
        width: Int = 1920,
        height: Int = 1080,
        targetFps: Int = 60
    ): ByteArray {
        val buf = ByteBuffer.allocate(27).order(ByteOrder.LITTLE_ENDIAN)
        buf.putInt(0x00000001) // Metadata report flag
        buf.putInt(sequenceId++)
        buf.putDouble(System.currentTimeMillis().toDouble())
        buf.put(1.toByte()) // Metadata count
        buf.putShort(width.toShort())
        buf.putShort(height.toShort())
        buf.putShort(targetFps.toShort())
        buf.putInt(0)
        return buf.array()
    }

    fun buildGamepadPacket(state: GamepadState, serverTimestampMs: Double = 0.0): ByteArray {
        // 4 (reportType) + 4 (seq) + 8 (timestamp) + 1 (count) + 23 (gamepad frame) = 40 bytes
        val buf = ByteBuffer.allocate(40).order(ByteOrder.LITTLE_ENDIAN)
        buf.putInt(REPORT_TYPE_GAMEPAD)
        buf.putInt(sequenceId++)
        buf.putDouble(System.currentTimeMillis().toDouble())
        buf.put(1.toByte()) // 1 gamepad frame

        // 23-byte Gamepad frame
        buf.put(0.toByte()) // Gamepad index 0
        buf.putShort(state.buttonsMask.toShort())
        buf.putShort(floatAxisToInt16(state.leftThumbX))
        buf.putShort(floatAxisToInt16(-state.leftThumbY))
        buf.putShort(floatAxisToInt16(state.rightThumbX))
        buf.putShort(floatAxisToInt16(-state.rightThumbY))
        buf.putShort(floatTriggerToUInt16(state.leftTrigger))
        buf.putShort(floatTriggerToUInt16(state.rightTrigger))
        // Physical / virtual acceleration & timestamp footer (6 bytes)
        buf.putInt(serverTimestampMs.toInt())
        buf.putShort(0.toShort())
        return buf.array()
    }

    fun parseRumblePacket(data: ByteBuffer): Pair<Int, Int>? {
        if (data.remaining() < 10) return null
        val ordered = data.order(ByteOrder.LITTLE_ENDIAN)
        val reportType = ordered.getInt()
        if ((reportType and REPORT_TYPE_RUMBLE) == 0) return null
        if (ordered.remaining() < 6) return null
        ordered.getInt() // sequence or timestamp skip
        val lowFreq = ordered.get().toInt() and 0xFF
        val highFreq = ordered.get().toInt() and 0xFF
        return lowFreq to highFreq
    }

    private fun floatAxisToInt16(value: Float): Short {
        val clamped = value.coerceIn(-1f, 1f)
        return (clamped * 32767f).roundToInt().coerceIn(-32768, 32767).toShort()
    }

    private fun floatTriggerToUInt16(value: Float): Short {
        val clamped = value.coerceIn(0f, 1f)
        return (clamped * 65535f).roundToInt().coerceIn(0, 65535).toShort()
    }
}
