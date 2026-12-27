package com.nfcraft.feature.tasks

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.wifi.WifiManager
import android.os.BatteryManager
import android.os.Build
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** UI events emitted by smart automation tasks (popups, QR displays, chained card triggers). */
sealed interface AutomationUiEvent {
    data class ShowPopup(val title: String, val message: String) : AutomationUiEvent
    data class DisplayQr(val text: String, val title: String) : AutomationUiEvent
    data class TriggerSavedCard(val cardName: String) : AutomationUiEvent
}

/** Persistent note saved via automation task w10/20. */
data class VaultNote(val timestamp: Long, val tag: String, val text: String)

/**
 * Persistent variable & counter store plus template variable interpolation (`{{var}}`).
 * Shared across NFC taps, QR scans, and manual workflow runs.
 */
object VariableStore {
    private const val PREFS = "tapforge_vars"
    private const val NOTES_FILE = "vault_notes.json"

    private val _uiEvents = MutableSharedFlow<AutomationUiEvent>(extraBufferCapacity = 16)
    val uiEvents: SharedFlow<AutomationUiEvent> = _uiEvents.asSharedFlow()

    @Volatile var lastUid: String = ""
    @Volatile var lastQrText: String = ""
    @Volatile var allowLocalWebhooks: Boolean = false

    fun emitUiEvent(event: AutomationUiEvent) {
        _uiEvents.tryEmit(event)
    }

    fun getAll(context: Context): Map<String, String> {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return prefs.all.mapNotNull { (k, v) -> (v as? String)?.let { k to it } }.toMap()
    }

    fun get(context: Context, name: String): String =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(name.trim(), "") ?: ""

    fun set(context: Context, name: String, value: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(name.trim(), value)
            .apply()
    }

    fun increment(context: Context, name: String, step: Int = 1): Int {
        val key = name.trim().ifEmpty { "counter" }
        val current = get(context, key).toIntOrNull() ?: 0
        val next = current + step
        set(context, key, next.toString())
        return next
    }

    fun toggle(context: Context, name: String, a: String, b: String): String {
        val key = name.trim()
        val current = get(context, key)
        val next = if (current == a) b else a
        set(context, key, next)
        return next
    }

    fun delete(context: Context, name: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(name.trim()).apply()
    }

    fun clearAll(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().apply()
    }

    fun saveNote(context: Context, text: String, tag: String = "scan") {
        val file = File(context.filesDir, NOTES_FILE)
        val arr = runCatching {
            if (file.exists()) JSONArray(file.readText()) else JSONArray()
        }.getOrElse { JSONArray() }
        val obj = JSONObject()
            .put("ts", System.currentTimeMillis())
            .put("tag", tag.ifBlank { "scan" })
            .put("text", text)
        val next = JSONArray().apply {
            put(obj)
            for (i in 0 until minOf(arr.length(), 199)) put(arr.get(i))
        }
        file.writeText(next.toString())
    }

    fun getNotes(context: Context): List<VaultNote> {
        val file = File(context.filesDir, NOTES_FILE)
        if (!file.exists()) return emptyList()
        return runCatching {
            val arr = JSONArray(file.readText())
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    add(VaultNote(o.optLong("ts"), o.optString("tag", "scan"), o.optString("text")))
                }
            }
        }.getOrDefault(emptyList())
    }

    /** Resolves `{{variable}}` placeholders using runtime device context + persistent variables. */
    fun interpolate(context: Context, input: String): String {
        if (!input.contains("{{")) return input
        val now = Date()
        val dateStr = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(now)
        val timeStr = SimpleDateFormat("HH:mm:ss", Locale.US).format(now)
        val isoStr = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US).format(now)

        val batteryPct = runCatching {
            val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
            val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
            if (level >= 0 && scale > 0) (level * 100 / scale).toString() else "?"
        }.getOrDefault("?")

        @Suppress("DEPRECATION")
        val wifiSsid = runCatching {
            val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
            wm.connectionInfo?.ssid?.trim('"').orEmpty()
        }.getOrDefault("")

        val builtIns = mapOf(
            "uid" to lastUid,
            "qr_text" to lastQrText,
            "date" to dateStr,
            "time" to timeStr,
            "timestamp" to isoStr,
            "epoch" to System.currentTimeMillis().toString(),
            "battery" to batteryPct,
            "wifi_ssid" to wifiSsid,
            "device_model" to "${Build.MANUFACTURER} ${Build.MODEL}".trim(),
            "counter" to (get(context, "counter").ifEmpty { "0" }),
        )

        val saved = getAll(context)
        return Regex("""\{\{([a-zA-Z0-9_.\-]+)\}\}""").replace(input) { match ->
            val key = match.groupValues[1]
            saved[key] ?: builtIns[key] ?: match.value
        }
    }
}
