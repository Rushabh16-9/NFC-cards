package com.tapforge.app.nfc

import android.net.Uri
import android.nfc.NdefMessage
import android.nfc.NdefRecord
import com.nfcraft.core.model.NdefRecordModel
import com.nfcraft.core.model.TaskCodec
import com.nfcraft.core.model.TaskDescriptor
import com.nfcraft.core.model.TaskRecord
import com.nfcraft.feature.tasks.TaskCatalog
import com.tapforge.app.data.Encoding
import com.tapforge.app.data.Payload
import com.tapforge.app.data.WifiSecurity
import com.tapforge.app.data.WorkflowStep
import java.io.ByteArrayOutputStream
import java.nio.charset.Charset

/**
 * Bridges TapForge's 16 unified [Payload] types with Android [NdefMessage] and NFCraft's
 * [NdefRecordModel]s, including WSC Wi-Fi auto-join records and multi-step `w<cat>/<no>` tasks.
 */
object NdefMapper {
    private const val WIFI_MIME = "application/vnd.wfa.wsc"

    fun toNdefMessage(
        payload: Payload,
        taskCodec: TaskCodec,
        catalog: List<TaskDescriptor> = TaskCatalog.descriptors,
        launchApp: String? = null,
    ): NdefMessage {
        val records = mutableListOf<NdefRecord>()
        when (payload) {
            is Payload.Workflow -> {
                val byMime = catalog.associateBy { it.mimeType }
                payload.steps.forEach { step ->
                    val desc = byMime[step.mimeType]
                    if (desc != null) {
                        val (mime, data) = taskCodec.serialize(TaskRecord(desc, step.args))
                        records += NdefRecord.createMime(mime, data.toByteArray(Charsets.UTF_8))
                    } else {
                        records += NdefRecord.createMime(step.mimeType, step.args.joinToString("|").toByteArray(Charsets.UTF_8))
                    }
                }
            }
            is Payload.Text -> records += NdefRecord.createTextRecord("en", payload.text)
            is Payload.Url -> records += NdefRecord.createUri(payload.url.trim())
            is Payload.Phone -> records += NdefRecord.createUri("tel:" + payload.number.trim())
            is Payload.Email -> records += NdefRecord.createUri(Encoding.toQrText(payload))
            is Payload.Sms -> records += NdefRecord.createUri(
                "sms:" + payload.number.trim() + if (payload.message.isNotEmpty()) "?body=" + Uri.encode(payload.message) else "",
            )
            is Payload.Geo -> records += NdefRecord.createUri(Encoding.toQrText(payload))
            is Payload.Contact -> records += NdefRecord.createMime("text/vcard", Encoding.vCard(payload).toByteArray())
            is Payload.Wifi -> records += NdefRecord.createMime(WIFI_MIME, wifiCredential(payload))
            is Payload.App -> records += NdefRecord.createApplicationRecord(payload.packageName.trim())
            is Payload.CalendarEvent -> records += NdefRecord.createMime("text/calendar", Encoding.toQrText(payload).toByteArray())
            is Payload.MeCard -> records += NdefRecord.createTextRecord("en", Encoding.toQrText(payload))
            is Payload.PaymentUri -> records += NdefRecord.createUri(Encoding.toQrText(payload))
            is Payload.Bookmark -> records += NdefRecord.createUri(payload.url.trim())
            is Payload.BluetoothUri -> records += NdefRecord.createUri(Encoding.toQrText(payload))
            is Payload.MarkdownNote -> records += NdefRecord.createMime("text/markdown", Encoding.toQrText(payload).toByteArray())
        }
        val extraApp = launchApp?.trim()?.takeIf { it.isNotEmpty() && payload !is Payload.App }
        if (extraApp != null) records += NdefRecord.createApplicationRecord(extraApp)
        if (records.isEmpty()) records += NdefRecord(NdefRecord.TNF_EMPTY, null, null, null)
        return NdefMessage(records.toTypedArray())
    }

    fun toRecordModels(
        payload: Payload,
        taskCodec: TaskCodec,
        catalog: List<TaskDescriptor> = TaskCatalog.descriptors,
        launchApp: String? = null,
    ): List<NdefRecordModel> {
        val msg = toNdefMessage(payload, taskCodec, catalog, launchApp)
        return msg.records.map { r ->
            when {
                r.tnf == NdefRecord.TNF_WELL_KNOWN && r.type.contentEquals(NdefRecord.RTD_TEXT) ->
                    NdefRecordModel.Text(textOf(r))
                r.toUri() != null -> NdefRecordModel.Uri(r.toUri().toString())
                r.tnf == NdefRecord.TNF_MIME_MEDIA ->
                    NdefRecordModel.MimeData(String(r.type, Charsets.US_ASCII), r.payload)
                r.tnf == NdefRecord.TNF_EXTERNAL_TYPE && String(r.type) == "android.com:pkg" ->
                    NdefRecordModel.Application(String(r.payload, Charsets.UTF_8))
                else -> NdefRecordModel.MimeData("application/octet-stream", r.payload)
            }
        }
    }

    fun toPayload(msg: NdefMessage, taskCodec: TaskCodec): Payload? {
        val taskSteps = msg.records.mapNotNull { r ->
            if (r.tnf == NdefRecord.TNF_MIME_MEDIA) {
                val mime = String(r.type, Charsets.US_ASCII)
                taskCodec.parse(mime, String(r.payload, Charsets.UTF_8))?.let {
                    WorkflowStep(it.descriptor.mimeType, it.descriptor.label, it.args, it.descriptor.dangerous)
                }
            } else null
        }
        if (taskSteps.isNotEmpty()) {
            return Payload.Workflow("NFC Automation", taskSteps)
        }
        return msg.records.firstNotNullOfOrNull { r ->
            when {
                r.tnf == NdefRecord.TNF_WELL_KNOWN && r.type.contentEquals(NdefRecord.RTD_TEXT) ->
                    Encoding.parse(textOf(r))
                r.toUri() != null -> Encoding.parse(r.toUri().toString())
                r.tnf == NdefRecord.TNF_MIME_MEDIA && String(r.type, Charsets.US_ASCII).lowercase() == WIFI_MIME ->
                    parseWifi(r.payload)
                r.tnf == NdefRecord.TNF_MIME_MEDIA && String(r.type, Charsets.US_ASCII).lowercase() in setOf("text/vcard", "text/x-vcard", "text/calendar", "text/markdown") ->
                    Encoding.parse(String(r.payload, Charsets.UTF_8))
                r.tnf == NdefRecord.TNF_EXTERNAL_TYPE && String(r.type) == "android.com:pkg" ->
                    Payload.App(String(r.payload, Charsets.UTF_8))
                else -> null
            }
        }
    }

    private fun textOf(r: NdefRecord): String {
        val p = r.payload
        if (p.isEmpty()) return ""
        val utf16 = p[0].toInt() and 0x80 != 0
        val langLen = p[0].toInt() and 0x3F
        return String(p, 1 + langLen, (p.size - 1 - langLen).coerceAtLeast(0), if (utf16) Charsets.UTF_16 else Charset.forName("UTF-8"))
    }

    private fun wifiCredential(w: Payload.Wifi): ByteArray {
        val (auth, enc) = when (w.security) {
            WifiSecurity.WPA -> 0x0022 to 0x000C
            WifiSecurity.WEP -> 0x0001 to 0x0002
            WifiSecurity.OPEN -> 0x0001 to 0x0001
        }
        val cred = ByteArrayOutputStream().apply {
            tlv(0x1026, byteArrayOf(1))
            tlv(0x1045, w.ssid.toByteArray())
            tlv(0x1003, u16(auth))
            tlv(0x100F, u16(enc))
            tlv(0x1027, w.password.toByteArray())
            tlv(0x1020, ByteArray(6) { 0xFF.toByte() })
        }.toByteArray()
        return ByteArrayOutputStream().apply {
            tlv(0x104A, byteArrayOf(0x10))
            tlv(0x100E, cred)
        }.toByteArray()
    }

    private fun parseWifi(data: ByteArray): Payload.Wifi? {
        fun walk(b: ByteArray, out: MutableMap<Int, ByteArray>) {
            var i = 0
            while (i + 4 <= b.size) {
                val t = (b[i].toInt() and 0xFF shl 8) or (b[i + 1].toInt() and 0xFF)
                val l = (b[i + 2].toInt() and 0xFF shl 8) or (b[i + 3].toInt() and 0xFF)
                if (i + 4 + l > b.size) break
                val v = b.copyOfRange(i + 4, i + 4 + l)
                if (t == 0x100E) walk(v, out) else out[t] = v
                i += 4 + l
            }
        }
        val f = mutableMapOf<Int, ByteArray>()
        walk(data, f)
        val ssid = f[0x1045]?.let { String(it) } ?: return null
        val key = f[0x1027]?.let { String(it) }.orEmpty()
        val auth = f[0x1003]?.let { (it[0].toInt() and 0xFF shl 8) or (it[1].toInt() and 0xFF) } ?: 1
        val enc = f[0x100F]?.let { (it[0].toInt() and 0xFF shl 8) or (it[1].toInt() and 0xFF) } ?: 1
        val sec = when {
            auth and 0x0022 != 0 || auth and 0x0002 != 0 || auth and 0x0020 != 0 -> WifiSecurity.WPA
            enc == 0x0002 -> WifiSecurity.WEP
            else -> WifiSecurity.OPEN
        }
        return Payload.Wifi(ssid, key, sec)
    }

    private fun ByteArrayOutputStream.tlv(type: Int, value: ByteArray) {
        write(u16(type)); write(u16(value.size)); write(value)
    }

    private fun u16(v: Int) = byteArrayOf((v shr 8).toByte(), v.toByte())
}

fun ByteArray.toHex(sep: String = " "): String = joinToString(sep) { "%02X".format(it) }

fun String.hexToBytes(): ByteArray? {
    val clean = filterNot { it.isWhitespace() || it == ':' }
    if (clean.length % 2 != 0 || clean.any { it.digitToIntOrNull(16) == null }) return null
    return ByteArray(clean.length / 2) { clean.substring(it * 2, it * 2 + 2).toInt(16).toByte() }
}
