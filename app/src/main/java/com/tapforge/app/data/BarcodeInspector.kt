package com.tapforge.app.data

/** Deep format, checksum, and GS1 origin inspector for scanned barcodes and QR payloads. */
object BarcodeInspector {
    data class Inspection(
        val format: String,
        val charCount: Int,
        val byteCount: Int,
        val checksumValid: Boolean?,
        val originHint: String?,
        val hexPreview: String,
    )

    fun inspect(text: String, format: String): Inspection {
        val bytes = text.toByteArray(Charsets.UTF_8)
        val hex = bytes.take(16).joinToString(" ") { "%02X".format(it) } + if (bytes.size > 16) " …" else ""
        val valid = when (format.uppercase()) {
            "EAN_13" -> validateEan(text, 13)
            "EAN_8" -> validateEan(text, 8)
            "UPC_A" -> validateEan(text, 12)
            else -> null
        }
        val origin = if (format.uppercase() == "EAN_13" && text.length == 13 && text.all { it.isDigit() }) {
            gs1Region(text.take(3).toIntOrNull() ?: -1)
        } else null
        return Inspection(
            format = format,
            charCount = text.length,
            byteCount = bytes.size,
            checksumValid = valid,
            originHint = origin,
            hexPreview = hex,
        )
    }

    fun validateEan(code: String, expectedLen: Int): Boolean {
        if (code.length != expectedLen || !code.all { it.isDigit() }) return false
        var sum = 0
        for (i in 0 until expectedLen - 1) {
            val digit = code[i] - '0'
            val weight = if ((expectedLen - 1 - i) % 2 == 1) 3 else 1
            sum += digit * weight
        }
        val check = (10 - (sum % 10)) % 10
        return check == (code.last() - '0')
    }

    private fun gs1Region(prefix: Int): String? = when (prefix) {
        in 0..19, in 30..39, in 60..139 -> "USA / Canada"
        in 300..379 -> "France / Monaco"
        in 400..440 -> "Germany"
        in 450..459, in 490..499 -> "Japan"
        in 460..469 -> "Russia"
        in 500..509 -> "United Kingdom"
        in 690..699 -> "China"
        in 880..880 -> "South Korea"
        in 890..890 -> "India"
        in 978..979 -> "ISBN Book"
        else -> null
    }
}
