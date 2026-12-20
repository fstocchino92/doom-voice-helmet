package com.latveria.doomcontrol

import java.util.UUID

object LotusProtocol {

    val SERVICE_UUID: UUID = UUID.fromString(
        "0000fff0-0000-1000-8000-00805f9b34fb"
    )

    val WRITE_UUID: UUID = UUID.fromString(
        "0000fff3-0000-1000-8000-00805f9b34fb"
    )

    val READ_UUID: UUID = UUID.fromString(
        "0000fff4-0000-1000-8000-00805f9b34fb"
    )

    private fun frame(
        command: Int,
        vararg params: Int
    ): ByteArray {

        val data = byteArrayOf(
            0x7E,
            0x07,
            command.toByte(),
            0xFF.toByte(),
            0xFF.toByte(),
            0xFF.toByte(),
            0xFF.toByte(),
            0x00,
            0xEF.toByte()
        )

        params.take(5).forEachIndexed { index, value ->
            data[index + 3] = value.toByte()
        }

        return data
    }

    fun power(on: Boolean): ByteArray {
        return frame(
            4,
            if (on) 255 else 0,
            1,
            if (on) 1 else 0,
            2,
            1
        )
    }

    fun green(intensity: Int): ByteArray {

        return frame(
            5,
            3,
            intensity.coerceIn(0, 100),
            0,
            0,
            16
        )
    }
}
