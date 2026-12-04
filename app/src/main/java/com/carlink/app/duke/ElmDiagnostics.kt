package com.carlink.app.duke

import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.Locale

/** Fixed read-only OBD requests. Adapter setup only affects this ELM connection. */
internal class ElmDiagnostics(private val input: InputStream, private val output: OutputStream) {
    fun read(): String {
        command("ATZ")
        for (setup in listOf("ATE0", "ATL0", "ATH0", "ATS1", "ATSP0")) {
            if (command(setup).lineSequence().none { it.trim() == "OK" }) {
                throw IOException("Bộ đọc không nhận cấu hình $setup.")
            }
        }
        val temperature = ElmReplies.coolant(command("0105"))
        // DPN is valid after the first request has triggered automatic protocol detection.
        val protocol = command("ATDPN").trim().removePrefix("A")
        val response = command("03")
        val codes = when (protocol) {
            "6", "7", "8", "9" -> ElmReplies.codes(response, can = true)
            "1", "2", "3", "4", "5" -> ElmReplies.codes(response, can = false)
            else -> null
        }
        val coolant = temperature?.let { "$it °C" } ?: "ECU chưa trả dữ liệu"
        val faults = when {
            codes == null -> "ECU chưa trả danh sách hợp lệ"
            codes.isEmpty() -> "ECU báo không có mã đã lưu"
            else -> codes.joinToString(", ")
        }
        return "Nước làm mát: $coolant\nMã lỗi đã lưu: $faults"
    }

    private fun command(request: String): String {
        output.write(("$request\r").toByteArray(Charsets.US_ASCII))
        output.flush()
        val response = StringBuilder()
        while (response.length < 8192) {
            val value = input.read()
            if (value < 0) throw IOException("Bộ đọc đã ngắt kết nối.")
            if (value == '>'.code) return response.toString().replace('\r', '\n')
            response.append(value.toChar())
        }
        throw IOException("Phản hồi từ bộ đọc quá dài.")
    }
}

internal object ElmReplies {
    private val hex = Regex("[0-9A-Fa-f]+")

    // With headers off, a multi-frame reply has a length line, then 0:, 1:, ... data lines.
    private fun messages(raw: String): List<List<Int>> {
        val result = mutableListOf<MutableList<Int>>()
        var multi: MutableList<Int>? = null
        for (rawLine in raw.lineSequence()) {
            val line = rawLine.trim()
            val data = line.substringAfter(':').filterNot(Char::isWhitespace)
            if (data.length % 2 != 0 || !hex.matches(data)) continue
            val bytes = data.chunked(2).map { it.toInt(16) }
            when {
                ':' !in line -> { multi = null; result.add(bytes.toMutableList()) }
                line.startsWith("0:") -> { multi = bytes.toMutableList(); result.add(multi) }
                else -> multi?.addAll(bytes)
            }
        }
        return result
    }

    fun coolant(raw: String): Int? = messages(raw).firstOrNull {
        it.size >= 3 && it[0] == 0x41 && it[1] == 0x05
    }?.get(2)?.minus(40)

    fun codes(raw: String, can: Boolean): List<String>? {
        val replies = messages(raw).filter { it.firstOrNull() == 0x43 }
        if (replies.isEmpty()) return null
        val codes = linkedSetOf<String>()
        for (reply in replies) {
            val bytes = if (can) {
                val count = reply.getOrNull(1) ?: return null
                if (reply.size < 2 + count * 2) return null
                reply.subList(2, 2 + count * 2)
            } else {
                if (reply.size < 3) return null
                reply.drop(1)
            }
            if (bytes.size % 2 != 0) return null
            for ((high, low) in bytes.chunked(2)) {
                if (high == 0 && low == 0) {
                    if (can) return null
                    continue
                }
                codes.add("%c%X%X%02X".format(Locale.ROOT, "PCBU"[high ushr 6], high ushr 4 and 3, high and 15, low))
            }
        }
        return codes.toList()
    }
}
