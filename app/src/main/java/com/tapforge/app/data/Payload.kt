package com.tapforge.app.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Unified payload model for TapForge. Every payload can be rendered as a styled QR code,
 * written to a physical NFC tag, emulated via Type 4 HCE, or exported as a Flipper .nfc file.
 */
@Serializable
sealed interface Payload {
    val kind: PayloadKind

    @Serializable @SerialName("text")
    data class Text(val text: String = "") : Payload {
        override val kind get() = PayloadKind.TEXT
    }

    @Serializable @SerialName("url")
    data class Url(val url: String = "https://") : Payload {
        override val kind get() = PayloadKind.URL
    }

    @Serializable @SerialName("wifi")
    data class Wifi(
        val ssid: String = "",
        val password: String = "",
        val security: WifiSecurity = WifiSecurity.WPA,
        val hidden: Boolean = false,
    ) : Payload {
        override val kind get() = PayloadKind.WIFI
    }

    @Serializable @SerialName("contact")
    data class Contact(
        val name: String = "",
        val phone: String = "",
        val email: String = "",
        val org: String = "",
        val url: String = "",
    ) : Payload {
        override val kind get() = PayloadKind.CONTACT
    }

    @Serializable @SerialName("email")
    data class Email(val to: String = "", val subject: String = "", val body: String = "") : Payload {
        override val kind get() = PayloadKind.EMAIL
    }

    @Serializable @SerialName("sms")
    data class Sms(val number: String = "", val message: String = "") : Payload {
        override val kind get() = PayloadKind.SMS
    }

    @Serializable @SerialName("phone")
    data class Phone(val number: String = "") : Payload {
        override val kind get() = PayloadKind.PHONE
    }

    @Serializable @SerialName("geo")
    data class Geo(val lat: String = "", val lon: String = "", val label: String = "") : Payload {
        override val kind get() = PayloadKind.GEO
    }

    @Serializable @SerialName("app")
    data class App(val packageName: String = "") : Payload {
        override val kind get() = PayloadKind.APP
    }

    /** Multi-step automation workflow carried inside both QR URIs and NFC NDEF records. */
    @Serializable @SerialName("workflow")
    data class Workflow(
        val title: String = "My Automation",
        val steps: List<WorkflowStep> = emptyList(),
    ) : Payload {
        override val kind get() = PayloadKind.WORKFLOW
    }

    /** Calendar event (iCalendar VEVENT). */
    @Serializable @SerialName("calendar")
    data class CalendarEvent(
        val title: String = "",
        val location: String = "",
        val startIso: String = "20261225T090000",
        val endIso: String = "20261225T100000",
        val description: String = "",
    ) : Payload {
        override val kind get() = PayloadKind.CALENDAR
    }

    /** Compact MeCard contact format. */
    @Serializable @SerialName("mecard")
    data class MeCard(
        val name: String = "",
        val phone: String = "",
        val email: String = "",
        val url: String = "",
    ) : Payload {
        override val kind get() = PayloadKind.MECARD
    }

    /** UPI / Crypto / Payment URI. */
    @Serializable @SerialName("payment")
    data class PaymentUri(
        val scheme: String = "upi://pay",
        val address: String = "",
        val name: String = "",
        val amount: String = "",
        val note: String = "",
    ) : Payload {
        override val kind get() = PayloadKind.PAYMENT
    }

    /** Browser Bookmark (MEBKM). */
    @Serializable @SerialName("bookmark")
    data class Bookmark(val title: String = "", val url: String = "https://") : Payload {
        override val kind get() = PayloadKind.BOOKMARK
    }

    /** Bluetooth pairing / MAC address target. */
    @Serializable @SerialName("bluetooth")
    data class BluetoothUri(val macAddress: String = "", val deviceName: String = "") : Payload {
        override val kind get() = PayloadKind.BLUETOOTH
    }

    /** Structured Markdown Note Card. */
    @Serializable @SerialName("note")
    data class MarkdownNote(val heading: String = "", val body: String = "") : Payload {
        override val kind get() = PayloadKind.NOTE
    }
}

@Serializable
data class WorkflowStep(
    val mimeType: String,
    val label: String,
    val args: List<String> = emptyList(),
    val dangerous: Boolean = false,
)

@Serializable
enum class WifiSecurity(val title: String) {
    WPA("WPA/WPA2/WPA3"),
    WEP("WEP"),
    OPEN("Open"),
}

enum class PayloadKind(val title: String) {
    WORKFLOW("Automation"),
    URL("Link"),
    WIFI("Wi-Fi"),
    TEXT("Text"),
    CONTACT("vCard"),
    EMAIL("Email"),
    SMS("SMS"),
    PHONE("Phone"),
    GEO("Location"),
    APP("App"),
    CALENDAR("Event"),
    MECARD("MeCard"),
    PAYMENT("Payment"),
    BOOKMARK("Bookmark"),
    BLUETOOTH("Bluetooth"),
    NOTE("Note");

    fun blank(): Payload = when (this) {
        WORKFLOW -> Payload.Workflow()
        TEXT -> Payload.Text()
        URL -> Payload.Url()
        WIFI -> Payload.Wifi()
        CONTACT -> Payload.Contact()
        EMAIL -> Payload.Email()
        SMS -> Payload.Sms()
        PHONE -> Payload.Phone()
        GEO -> Payload.Geo()
        APP -> Payload.App()
        CALENDAR -> Payload.CalendarEvent()
        MECARD -> Payload.MeCard()
        PAYMENT -> Payload.PaymentUri()
        BOOKMARK -> Payload.Bookmark()
        BLUETOOTH -> Payload.BluetoothUri()
        NOTE -> Payload.MarkdownNote()
    }
}

fun Payload.summary(): String = when (this) {
    is Payload.Workflow -> title.ifBlank { "${steps.size} task(s)" }
    is Payload.Text -> text.lineSequence().firstOrNull().orEmpty()
    is Payload.Url -> url.removePrefix("https://").removePrefix("http://")
    is Payload.Wifi -> ssid
    is Payload.Contact -> name.ifBlank { phone.ifBlank { email } }
    is Payload.Email -> to
    is Payload.Sms -> number
    is Payload.Phone -> number
    is Payload.Geo -> label.ifBlank { "$lat, $lon" }
    is Payload.App -> packageName
    is Payload.CalendarEvent -> title.ifBlank { startIso }
    is Payload.MeCard -> name.ifBlank { phone }
    is Payload.PaymentUri -> "$address ${amount.ifBlank { "" }}".trim()
    is Payload.Bookmark -> title.ifBlank { url }
    is Payload.BluetoothUri -> deviceName.ifBlank { macAddress }
    is Payload.MarkdownNote -> heading.ifBlank { body.lineSequence().firstOrNull().orEmpty() }
}.trim()

fun Payload.problem(): String? = when (this) {
    is Payload.Workflow -> if (steps.isEmpty()) "Add at least one automation task" else null
    is Payload.Text -> if (text.isEmpty()) "Enter some text" else null
    is Payload.Url -> if (url.isBlank() || url == "https://" || url == "http://") "Enter a link" else null
    is Payload.Wifi -> when {
        ssid.isEmpty() -> "Enter the network SSID"
        security != WifiSecurity.OPEN && password.isEmpty() -> "Enter the Wi-Fi password"
        else -> null
    }
    is Payload.Contact -> if (name.isBlank() && phone.isBlank() && email.isBlank()) "Enter a name, phone or email" else null
    is Payload.Email -> if (to.isBlank()) "Enter a recipient email" else null
    is Payload.Sms -> if (number.isBlank()) "Enter a phone number" else null
    is Payload.Phone -> if (number.isBlank()) "Enter a phone number" else null
    is Payload.Geo -> if (lat.toDoubleOrNull() == null || lon.toDoubleOrNull() == null) "Enter valid latitude and longitude" else null
    is Payload.App -> if (!Regex("[A-Za-z][\\w]*(\\.[A-Za-z][\\w]*)+").matches(packageName)) "Enter a valid package name (e.g. com.example.app)" else null
    is Payload.CalendarEvent -> if (title.isBlank()) "Enter an event title" else null
    is Payload.MeCard -> if (name.isBlank() && phone.isBlank()) "Enter a name or phone" else null
    is Payload.PaymentUri -> if (address.isBlank()) "Enter a payment address or UPI ID" else null
    is Payload.Bookmark -> if (url.isBlank() || url == "https://") "Enter a bookmark URL" else null
    is Payload.BluetoothUri -> if (!Regex("^([0-9A-Fa-f]{2}:){5}[0-9A-Fa-f]{2}$").matches(macAddress.trim())) "Enter MAC like AA:BB:CC:DD:EE:FF" else null
    is Payload.MarkdownNote -> if (heading.isBlank() && body.isBlank()) "Enter a note title or body" else null
}
