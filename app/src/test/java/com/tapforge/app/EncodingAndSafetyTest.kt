package com.tapforge.app

import com.tapforge.app.data.BackupManager
import com.tapforge.app.data.BarcodeInspector
import com.tapforge.app.data.Encoding
import com.tapforge.app.data.FullBackupBundle
import com.tapforge.app.data.Payload
import com.tapforge.app.data.SavedItem
import com.tapforge.app.data.UrlSafety
import com.tapforge.app.data.WifiSecurity
import com.tapforge.app.data.WorkflowStep
import com.tapforge.app.ui.theme.ThemeConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EncodingAndSafetyTest {
    @Test
    fun wifiAndWorkflowAndPaymentRoundTrip() {
        val wifi = Payload.Wifi("StudioNet", "Pass;123", WifiSecurity.WPA, hidden = true)
        val wifiParsed = Encoding.parse(Encoding.toQrText(wifi)) as Payload.Wifi
        assertEquals("StudioNet", wifiParsed.ssid)
        assertEquals("Pass;123", wifiParsed.password)
        assertTrue(wifiParsed.hidden)

        val wf = Payload.Workflow("Focus", listOf(WorkflowStep("w5/1", "Set ringer mode", listOf("vibrate"))))
        val wfParsed = Encoding.parse(Encoding.toQrText(wf)) as Payload.Workflow
        assertEquals("Focus", wfParsed.title)
        assertEquals(1, wfParsed.steps.size)

        val upi = Payload.PaymentUri("upi://pay", "shop@upi", "Shop", "49.50", "Order")
        val upiParsed = Encoding.parse(Encoding.toQrText(upi)) as Payload.PaymentUri
        assertEquals("shop@upi", upiParsed.address)
        assertEquals("49.50", upiParsed.amount)
    }

    @Test
    fun urlSafetyStripsTrackersAndDetectsRisks() {
        val report = UrlSafety.inspect("http://192.168.1.10/login?utm_source=qr&id=42&fbclid=abc")
        assertEquals(2, report.strippedCount)
        assertEquals("http://192.168.1.10/login?id=42", report.cleaned)
        assertTrue(report.warnings.any { it.contains("HTTP") })
        assertTrue(report.warnings.any { it.contains("IP") })
    }

    @Test
    fun barcodeChecksumValidation() {
        val valid = BarcodeInspector.inspect("4006381333931", "EAN_13")
        assertEquals(true, valid.checksumValid)
        assertEquals("Germany", valid.originHint)

        val invalid = BarcodeInspector.inspect("4006381333932", "EAN_13")
        assertEquals(false, invalid.checksumValid)
    }

    @Test
    fun encryptedBackupRoundTrip() {
        val bundle = FullBackupBundle(
            cards = listOf(SavedItem(name = "Desk", payload = Payload.Text("Hello"))),
            variables = mapOf("counter" to "7"),
            theme = ThemeConfig(colourway = "synthwave"),
        )
        val encrypted = BackupManager.exportEncrypted(bundle, "secret-pass-2026")
        assertFalse(encrypted.contains("Desk"))
        val restored = BackupManager.importAny(encrypted, "secret-pass-2026")
        assertEquals(1, restored.cards.size)
        assertEquals("7", restored.variables["counter"])
        assertEquals("synthwave", restored.theme.colourway)
    }
}
