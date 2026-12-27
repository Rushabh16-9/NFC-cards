package com.tapforge.app.nfc

/**
 * NFC Forum Type 4 Tag ISO 7816-4 APDU responder for Phone-as-a-Tag HCE.
 * (Based on EMITT Type4Tag by StarlightJulie.)
 */
class Type4Tag(ndef: ByteArray) {
    private val ndefFile = byteArrayOf((ndef.size shr 8).toByte(), ndef.size.toByte()) + ndef

    private val ccFile = byteArrayOf(
        0x00, 0x0F,
        0x20,
        0x00, MAX_LE.toByte(),
        0x00, MAX_LE.toByte(),
        0x04, 0x06,
        0xE1.toByte(), 0x04,
        (ndefFile.size shr 8).toByte(), ndefFile.size.toByte(),
        0x00,
        0xFF.toByte(),
    )

    private var appSelected = false
    private var file: ByteArray? = null
    var fullyRead = false
        private set

    fun reset() {
        appSelected = false
        file = null
        fullyRead = false
    }

    fun process(apdu: ByteArray): ByteArray {
        if (apdu.size < 4) return SW_WRONG_LENGTH
        if (apdu[0] != 0x00.toByte()) return SW_CLA_NOT_SUPPORTED
        val p1 = apdu[2].toInt() and 0xFF
        val p2 = apdu[3].toInt() and 0xFF
        return when (apdu[1].toInt() and 0xFF) {
            0xA4 -> select(apdu, p1)
            0xB0 -> read(apdu, (p1 shl 8) or p2)
            0xD6 -> SW_SECURITY
            else -> SW_INS_NOT_SUPPORTED
        }
    }

    private fun select(apdu: ByteArray, p1: Int): ByteArray {
        val lc = if (apdu.size > 4) apdu[4].toInt() and 0xFF else return SW_WRONG_LENGTH
        if (apdu.size < 5 + lc) return SW_WRONG_LENGTH
        val data = apdu.copyOfRange(5, 5 + lc)
        return when (p1) {
            0x04 -> if (data.contentEquals(NDEF_AID) || data.contentEquals(TAPFORGE_AID)) {
                appSelected = true; file = null; SW_OK
            } else SW_NOT_FOUND
            0x00, 0x02 -> when {
                !appSelected -> SW_NOT_FOUND
                data.contentEquals(CC_ID) -> { file = ccFile; SW_OK }
                data.contentEquals(NDEF_ID) -> { file = ndefFile; SW_OK }
                else -> SW_NOT_FOUND
            }
            else -> SW_WRONG_P1P2
        }
    }

    private fun read(apdu: ByteArray, offset: Int): ByteArray {
        val f = file ?: return SW_NOT_ALLOWED
        if (offset > f.size) return SW_WRONG_P1P2
        val le = if (apdu.size > 4) (apdu[apdu.size - 1].toInt() and 0xFF).let { if (it == 0) 256 else it } else 256
        val n = minOf(le, MAX_LE, f.size - offset)
        if (f === ndefFile && offset + n >= f.size) fullyRead = true
        return f.copyOfRange(offset, offset + n) + SW_OK
    }

    companion object {
        const val MAX_LE = 0xF6
        val NDEF_AID = byteArrayOf(0xD2.toByte(), 0x76, 0x00, 0x00, 0x85.toByte(), 0x01, 0x01)
        val TAPFORGE_AID = byteArrayOf(0xF0.toByte(), 0x54, 0x41, 0x50, 0x46, 0x47, 0x01)
        private val CC_ID = byteArrayOf(0xE1.toByte(), 0x03)
        private val NDEF_ID = byteArrayOf(0xE1.toByte(), 0x04)

        val SW_OK = byteArrayOf(0x90.toByte(), 0x00)
        val SW_NOT_FOUND = byteArrayOf(0x6A, 0x82.toByte())
        val SW_WRONG_P1P2 = byteArrayOf(0x6B, 0x00)
        val SW_WRONG_LENGTH = byteArrayOf(0x67, 0x00)
        val SW_SECURITY = byteArrayOf(0x69, 0x82.toByte())
        val SW_NOT_ALLOWED = byteArrayOf(0x69, 0x86.toByte())
        val SW_INS_NOT_SUPPORTED = byteArrayOf(0x6D, 0x00)
        val SW_CLA_NOT_SUPPORTED = byteArrayOf(0x6E, 0x00)

        fun readNdef(aid: ByteArray, transceive: (ByteArray) -> ByteArray): ByteArray? {
            fun ok(r: ByteArray) = r.size >= 2 && r[r.size - 2] == 0x90.toByte() && r[r.size - 1] == 0x00.toByte()
            fun body(r: ByteArray) = r.copyOfRange(0, r.size - 2)
            fun u16(b: ByteArray, i: Int) = ((b[i].toInt() and 0xFF) shl 8) or (b[i + 1].toInt() and 0xFF)
            fun selectFile(id: ByteArray) = ok(transceive(byteArrayOf(0x00, 0xA4.toByte(), 0x00, 0x0C, 0x02) + id))
            fun readBinary(offset: Int, len: Int): ByteArray? =
                transceive(byteArrayOf(0x00, 0xB0.toByte(), (offset shr 8).toByte(), offset.toByte(), len.toByte()))
                    .takeIf { ok(it) }?.let { body(it) }

            if (!ok(transceive(byteArrayOf(0x00, 0xA4.toByte(), 0x04, 0x00, aid.size.toByte()) + aid + 0x00))) return null
            if (!selectFile(CC_ID)) return null
            val cc = readBinary(0, 15)?.takeIf { it.size >= 15 && it[7] == 0x04.toByte() } ?: return null
            val chunk = minOf(u16(cc, 3), MAX_LE).coerceAtLeast(1)
            if (!selectFile(cc.copyOfRange(9, 11))) return null
            val nlen = readBinary(0, 2)?.takeIf { it.size == 2 }?.let { u16(it, 0) } ?: return null
            val out = java.io.ByteArrayOutputStream(nlen)
            while (out.size() < nlen) {
                val part = readBinary(2 + out.size(), minOf(chunk, nlen - out.size()))?.takeIf { it.isNotEmpty() } ?: return null
                out.write(part)
            }
            return out.toByteArray()
        }
    }
}
