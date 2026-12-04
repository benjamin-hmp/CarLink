package com.carlink.app.duke

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale

internal data class Tp630Reading(val id: String, val bar: Double) {
    companion object {
        // Android supplies the little-endian company identifier separately from the 16 data bytes.
        fun decode(company: Int, payload: ByteArray): Tp630Reading? {
            if (company != 0x0100 || payload.size != 16 || (payload[0].toInt() and 255) !in 0x80..0x83 ||
                payload[1] != 0xea.toByte() || payload[2] != 0xca.toByte()) return null
            val pascals = ByteBuffer.wrap(payload).order(ByteOrder.LITTLE_ENDIAN).getInt(6)
            if (pascals !in 0..1_000_000) return null
            val id = payload.take(6).joinToString("") { "%02X".format(Locale.ROOT, it.toInt() and 255) }
            return Tp630Reading(id, pascals / 100_000.0)
        }
    }
}
