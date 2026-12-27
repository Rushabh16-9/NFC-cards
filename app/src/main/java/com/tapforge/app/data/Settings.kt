package com.tapforge.app.data

import android.content.Context
import androidx.core.content.edit
import com.tapforge.app.HapticEvent
import com.tapforge.app.HapticPattern
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Unified settings persisted in SharedPreferences for NFCraft automation + EMITT UI/Haptics + TapForge features. */
class Settings(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("tapforge_settings", Context.MODE_PRIVATE)

    private val _dangerousTasks = MutableStateFlow(prefs.getBoolean("dangerous_tasks", false))
    val dangerousTasksEnabled: StateFlow<Boolean> = _dangerousTasks.asStateFlow()

    var dangerousTasks: Boolean
        get() = prefs.getBoolean("dangerous_tasks", false)
        set(v) {
            prefs.edit { putBoolean("dangerous_tasks", v) }
            _dangerousTasks.value = v
        }

    var allowLocalWebhooks: Boolean
        get() = prefs.getBoolean("allow_local_webhooks", false)
        set(v) {
            prefs.edit { putBoolean("allow_local_webhooks", v) }
            com.nfcraft.feature.tasks.VariableStore.allowLocalWebhooks = v
        }

    var autoRunNfcTasks: Boolean
        get() = prefs.getBoolean("auto_run_nfc", false)
        set(v) = prefs.edit { putBoolean("auto_run_nfc", v) }

    var autoRunQrTasks: Boolean
        get() = prefs.getBoolean("auto_run_qr", false)
        set(v) = prefs.edit { putBoolean("auto_run_qr", v) }

    var haptics: Boolean
        get() = prefs.getBoolean("haptics", true)
        set(v) = prefs.edit { putBoolean("haptics", v) }

    var hapticStrength: Float
        get() = prefs.getFloat("haptic_strength", 0.85f).coerceIn(0f, 1f)
        set(v) = prefs.edit { putFloat("haptic_strength", v.coerceIn(0f, 1f)) }

    var soundFx: Boolean
        get() = prefs.getBoolean("sound_fx", true)
        set(v) = prefs.edit { putBoolean("sound_fx", v) }

    var qrMaxBrightness: Boolean
        get() = prefs.getBoolean("qr_max_brightness", true)
        set(v) = prefs.edit { putBoolean("qr_max_brightness", v) }

    var stripTrackingParams: Boolean
        get() = prefs.getBoolean("strip_tracking", true)
        set(v) = prefs.edit { putBoolean("strip_tracking", v) }

    var continuousScan: Boolean
        get() = prefs.getBoolean("continuous_scan", false)
        set(v) = prefs.edit { putBoolean("continuous_scan", v) }

    var appPin: String
        get() = prefs.getString("app_pin", "") ?: ""
        set(v) = prefs.edit { putString("app_pin", v) }

    var askedNotifications: Boolean
        get() = prefs.getBoolean("asked_notifications", false)
        set(v) = prefs.edit { putBoolean("asked_notifications", v) }

    fun hapticPattern(event: HapticEvent): HapticPattern =
        HapticPattern.of(prefs.getString("pat_${event.name}", null), event.default)

    fun setHapticPattern(event: HapticEvent, pattern: HapticPattern) =
        prefs.edit { putString("pat_${event.name}", pattern.name) }

    init {
        com.nfcraft.feature.tasks.VariableStore.allowLocalWebhooks = allowLocalWebhooks
    }
}
