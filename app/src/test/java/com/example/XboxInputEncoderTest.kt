package com.example

import com.example.data.model.GamepadState
import com.example.streaming.XboxInputEncoder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class XboxInputEncoderTest {

    @Test
    fun encodeGamepadPacket_usesLittleEndianAndMapsButtonsAndAxes() {
        val encoder = XboxInputEncoder()
        val state = GamepadState(
            buttonsMask = GamepadState.BTN_A or GamepadState.BTN_RB,
            leftTrigger = 0.5f,
            rightTrigger = 1.0f,
            leftThumbX = 1.0f,
            leftThumbY = -1.0f,
            rightThumbX = 0.0f,
            rightThumbY = 0.5f
        )

        val packet = encoder.buildGamepadPacket(state)
        assertEquals(40, packet.size)

        val buf = ByteBuffer.wrap(packet).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(XboxInputEncoder.REPORT_TYPE_GAMEPAD, buf.getInt()) // reportType
        assertEquals(0, buf.getInt()) // seq 0
        buf.getDouble() // timestamp
        assertEquals(1.toByte(), buf.get()) // count
        assertEquals(0.toByte(), buf.get()) // gamepad index 0
        assertEquals((GamepadState.BTN_A or GamepadState.BTN_RB).toShort(), buf.getShort())
        assertEquals(32767.toShort(), buf.getShort()) // LX = +1.0
        assertEquals(32767.toShort(), buf.getShort()) // -LY = +1.0
    }

    @Test
    fun parseRumblePacket_extractsLowAndHighMotorStrength() {
        val encoder = XboxInputEncoder()
        val buf = ByteBuffer.allocate(12).order(ByteOrder.LITTLE_ENDIAN)
        buf.putInt(XboxInputEncoder.REPORT_TYPE_RUMBLE)
        buf.putInt(1)
        buf.put(180.toByte())
        buf.put(95.toByte())
        buf.flip()

        val parsed = encoder.parseRumblePacket(buf)
        assertTrue(parsed != null)
        assertEquals(180, parsed?.first)
        assertEquals(95, parsed?.second)
    }
}
