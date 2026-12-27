package com.tapforge.app.data

import com.nfcraft.core.model.TaskDescriptor
import com.nfcraft.core.model.TaskRecord
import com.nfcraft.feature.tasks.TaskCatalog
import com.nfcraft.feature.tasks.WorkflowUriCodec
import java.net.URLDecoder
import java.net.URLEncoder

/**
 * Encodes all 16 TapForge payload types into camera-scannable QR text formats
 * and parses scanned strings back into editable payloads.
 */
object Encoding {

    fun toQrText(p: Payload, catalog: List<TaskDescriptor> = TaskCatalog.descriptors): String = when (p) {
        is Payload.Workflow -> {
            val byMime = catalog.associateBy { it.mimeType }
            val records = p.steps.mapNotNull { step ->
                byMime[step.mimeType]?.let { TaskRecord(it, step.args) }
            }
            if (records.isEmpty()) "" else WorkflowUriCodec.encode(records, p.title)
        }
        is Payload.Text -> p.text
        is Payload.Url -> p.url.trim()
        is Payload.Wifi -> buildString {
            append("WIFI:T:").append(
                when (p.security) {
                    WifiSecurity.WPA -> "WPA"
                    WifiSecurity.WEP -> "WEP"
                    WifiSecurity.OPEN -> "nopass"
                },
            )
            append(";S:").append(wifiEscape(p.ssid))
            if (p.security != WifiSecurity.OPEN) append(";P:").append(wifiEscape(p.password))
            if (p.hidden) append(";H:true")
            append(";;")
        }
        is Payload.Contact -> vCard(p)
        is Payload.Email -> buildString {
            append("mailto:").append(p.to.trim())
            val q = listOfNotNull(
                p.subject.takeIf { it.isNotBlank() }?.let { "subject=" + enc(it) },
                p.body.takeIf { it.isNotBlank() }?.let { "body=" + enc(it) },
            )
            if (q.isNotEmpty()) append('?').append(q.joinToString("&"))
        }
        is Payload.Sms -> "SMSTO:${p.number.trim()}:${p.message}"
        is Payload.Phone -> "tel:${p.number.trim()}"
        is Payload.Geo -> buildString {
            append("geo:").append(p.lat.trim()).append(',').append(p.lon.trim())
            if (p.label.isNotBlank()) append("?q=").append(p.lat.trim()).append(',').append(p.lon.trim())
                .append('(').append(enc(p.label)).append(')')
        }
        is Payload.App -> "https://play.google.com/store/apps/details?id=${p.packageName.trim()}"
        is Payload.CalendarEvent -> buildString {
            append("BEGIN:VEVENT\n")
            append("SUMMARY:").append(p.title.trim()).append('\n')
            if (p.location.isNotBlank()) append("LOCATION:").append(p.location.trim()).append('\n')
            append("DTSTART:").append(p.startIso.trim()).append('\n')
            append("DTEND:").append(p.endIso.trim()).append('\n')
            if (p.description.isNotBlank()) append("DESCRIPTION:").append(p.description.trim()).append('\n')
            append("END:VEVENT")
        }
        is Payload.MeCard -> buildString {
            append("MECARD:N:").append(p.name.trim()).append(';')
            if (p.phone.isNotBlank()) append("TEL:").append(p.phone.trim()).append(';')
            if (p.email.isNotBlank()) append("EMAIL:").append(p.email.trim()).append(';')
            if (p.url.isNotBlank()) append("URL:").append(p.url.trim()).append(';')
            append(';')
        }
        is Payload.PaymentUri -> buildString {
            val base = p.scheme.trim().ifBlank { "upi://pay" }
            if (base.startsWith("upi://", ignoreCase = true)) {
                append("upi://pay?pa=").append(enc(p.address.trim()))
                if (p.name.isNotBlank()) append("&pn=").append(enc(p.name.trim()))
                if (p.amount.isNotBlank()) append("&am=").append(enc(p.amount.trim()))
                if (p.note.isNotBlank()) append("&tn=").append(enc(p.note.trim()))
            } else {
                append(base.trimEnd(':')).append(':').append(p.address.trim())
                if (p.amount.isNotBlank()) append("?amount=").append(enc(p.amount.trim()))
            }
        }
        is Payload.Bookmark -> "MEBKM:TITLE:${p.title.trim()};URL:${p.url.trim()};;"
        is Payload.BluetoothUri -> "bt://${p.macAddress.trim().uppercase()}?name=${enc(p.deviceName.trim())}"
        is Payload.MarkdownNote -> buildString {
            if (p.heading.isNotBlank()) append("# ").append(p.heading.trim()).append("\n\n")
            append(p.body)
        }
    }

    fun vCard(p: Payload.Contact): String = buildString {
        append("BEGIN:VCARD\r\nVERSION:3.0\r\n")
        append("FN:").append(vEscape(p.name)).append("\r\n")
        append("N:").append(vEscape(p.name)).append(";;;;\r\n")
        if (p.org.isNotBlank()) append("ORG:").append(vEscape(p.org)).append("\r\n")
        if (p.phone.isNotBlank()) append("TEL:").append(p.phone.trim()).append("\r\n")
        if (p.email.isNotBlank()) append("EMAIL:").append(p.email.trim()).append("\r\n")
        if (p.url.isNotBlank()) append("URL:").append(p.url.trim()).append("\r\n")
        append("END:VCARD")
    }

    fun parse(raw: String, catalog: List<TaskDescriptor> = TaskCatalog.descriptors): Payload {
        val s = raw.trim()
        val lower = s.lowercase()
        WorkflowUriCodec.decode(s, catalog)?.let { wf ->
            return Payload.Workflow(
                title = wf.name.ifBlank { "Scanned Automation" },
                steps = wf.records.map {
                    WorkflowStep(it.descriptor.mimeType, it.descriptor.label, it.args, it.descriptor.dangerous)
                },
            )
        }
        return when {
            lower.startsWith("http://") || lower.startsWith("https://") -> Payload.Url(s)
            lower.startsWith("wifi:") -> parseWifi(s)
            lower.startsWith("begin:vcard") -> parseVCard(s)
            lower.startsWith("begin:vevent") -> parseVEvent(s)
            lower.startsWith("mecard:") -> parseMeCard(s)
            lower.startsWith("mebkm:") -> {
                val title = Regex("TITLE:([^;]*)", RegexOption.IGNORE_CASE).find(s)?.groupValues?.get(1).orEmpty()
                val url = Regex("URL:([^;]*)", RegexOption.IGNORE_CASE).find(s)?.groupValues?.get(1).orEmpty()
                Payload.Bookmark(title, url)
            }
            lower.startsWith("upi://") || lower.startsWith("bitcoin:") || lower.startsWith("ethereum:") -> {
                if (lower.startsWith("upi://")) {
                    Payload.PaymentUri(
                        scheme = "upi://pay",
                        address = queryParam(s, "pa"),
                        name = queryParam(s, "pn"),
                        amount = queryParam(s, "am"),
                        note = queryParam(s, "tn"),
                    )
                } else {
                    val scheme = s.substringBefore(':')
                    val addr = s.substringAfter(':').substringBefore('?')
                    Payload.PaymentUri(scheme = scheme, address = addr, amount = queryParam(s, "amount"))
                }
            }
            lower.startsWith("bt://") -> {
                val mac = s.substringAfter("://").substringBefore('?')
                Payload.BluetoothUri(mac, queryParam(s, "name"))
            }
            lower.startsWith("mailto:") -> Payload.Email(
                to = s.substringAfter(':').substringBefore('?'),
                subject = queryParam(s, "subject"),
                body = queryParam(s, "body"),
            )
            lower.startsWith("smsto:") -> s.substringAfter(':').let {
                Payload.Sms(it.substringBefore(':'), it.substringAfter(':', ""))
            }
            lower.startsWith("sms:") -> Payload.Sms(
                s.substringAfter(':').substringBefore('?'),
                queryParam(s, "body"),
            )
            lower.startsWith("tel:") -> Payload.Phone(s.substringAfter(':'))
            lower.startsWith("geo:") -> {
                val coords = s.substringAfter(':').substringBefore('?').split(',')
                val label = s.substringAfter("(", "").substringBefore(")")
                Payload.Geo(coords.getOrElse(0) { "" }, coords.getOrElse(1) { "" }, dec(label))
            }
            s.startsWith("# ") -> {
                val firstLine = s.lineSequence().first().removePrefix("# ").trim()
                val rest = s.substringAfter('\n', "").trimStart()
                Payload.MarkdownNote(firstLine, rest)
            }
            else -> Payload.Text(raw)
        }
    }

    private fun queryParam(url: String, key: String): String =
        Regex("[?&]$key=([^&]*)", RegexOption.IGNORE_CASE).find(url)?.groupValues?.get(1)?.let(::dec).orEmpty()

    private fun parseWifi(s: String): Payload.Wifi {
        val fields = mutableMapOf<String, String>()
        var i = s.indexOf(':') + 1
        while (i < s.length) {
            val colon = s.indexOf(':', i).takeIf { it > 0 } ?: break
            val key = s.substring(i, colon).uppercase()
            val value = StringBuilder()
            var j = colon + 1
            while (j < s.length && s[j] != ';') {
                if (s[j] == '\\' && j + 1 < s.length) j++
                value.append(s[j]); j++
            }
            fields[key] = value.toString()
            i = j + 1
            if (i < s.length && s[i] == ';') break
        }
        val sec = when (fields["T"]?.uppercase()) {
            "WEP" -> WifiSecurity.WEP
            "NOPASS", "", null -> if (fields["P"].isNullOrEmpty()) WifiSecurity.OPEN else WifiSecurity.WPA
            else -> WifiSecurity.WPA
        }
        return Payload.Wifi(fields["S"].orEmpty(), fields["P"].orEmpty(), sec, fields["H"].equals("true", true))
    }

    private fun parseVCard(s: String): Payload.Contact {
        fun field(name: String) = s.lineSequence()
            .firstOrNull { it.uppercase().startsWith("$name:") || it.uppercase().startsWith("$name;") }
            ?.substringAfter(':')?.trim()?.replace("\\,", ",")?.replace("\\;", ";").orEmpty()
        return Payload.Contact(
            name = field("FN").ifBlank { field("N").replace(";", " ").trim() },
            phone = field("TEL"),
            email = field("EMAIL"),
            org = field("ORG"),
            url = field("URL"),
        )
    }

    private fun parseVEvent(s: String): Payload.CalendarEvent {
        fun field(name: String) = s.lineSequence()
            .firstOrNull { it.uppercase().startsWith("$name:") }
            ?.substringAfter(':')?.trim().orEmpty()
        return Payload.CalendarEvent(
            title = field("SUMMARY"),
            location = field("LOCATION"),
            startIso = field("DTSTART"),
            endIso = field("DTEND"),
            description = field("DESCRIPTION"),
        )
    }

    private fun parseMeCard(s: String): Payload.MeCard {
        fun field(name: String) = Regex("$name:([^;]*)", RegexOption.IGNORE_CASE).find(s)?.groupValues?.get(1).orEmpty()
        return Payload.MeCard(field("N"), field("TEL"), field("EMAIL"), field("URL"))
    }

    private fun wifiEscape(s: String) = s.replace(Regex("""([\\;,:"])"""), """\\$1""")
    private fun vEscape(s: String) = s.trim().replace("\\", "\\\\").replace(",", "\\,").replace(";", "\\;")
    private fun enc(s: String): String = URLEncoder.encode(s, "UTF-8").replace("+", "%20")
    private fun dec(s: String): String = runCatching { URLDecoder.decode(s, "UTF-8") }.getOrDefault(s)
}
