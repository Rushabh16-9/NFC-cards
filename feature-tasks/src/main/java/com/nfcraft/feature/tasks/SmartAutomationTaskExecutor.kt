package com.nfcraft.feature.tasks

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.provider.AlarmClock
import android.speech.tts.TextToSpeech
import android.widget.Toast
import androidx.core.app.NotificationCompat
import com.nfcraft.core.model.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.Proxy
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.resume
import kotlin.random.Random

/** Executes TapForge's Smart Automation, Webhook, Variable, TTS, Morse, and UI tasks (w10/1..w10/20). */
class SmartAutomationTaskExecutor(
    guard: DangerousTaskGuard = DangerousTaskGuard.Deny,
) : GuardedTaskExecutor(TaskCategory.SMART_AUTOMATION, (1..20).toSet(), guard) {

    override suspend fun perform(context: Context, record: TaskRecord): TaskResult = when (record.descriptor.number) {
        1 -> postJsonWebhook(
            urlStr = record.args[0],
            jsonBody = record.args[1],
            bearerToken = record.arg(2),
            allowLocal = VariableStore.allowLocalWebhooks,
        )
        2 -> {
            val base = record.args[0].trimEnd('/')
            val domain = record.args[1].trim()
            val service = record.args[2].trim()
            val entity = record.args[3].trim()
            val token = record.args[4].trim()
            val body = JSONObject().put("entity_id", entity).toString()
            postJsonWebhook(
                urlStr = "$base/api/services/$domain/$service",
                jsonBody = body,
                bearerToken = token,
                allowLocal = true,
            )
        }
        3 -> {
            val urlStr = record.args[0]
            val msg = record.args[1]
            val user = record.arg(2)
            val payload = JSONObject().apply {
                put("content", msg)
                put("text", msg)
                if (user.isNotBlank()) put("username", user)
            }.toString()
            postJsonWebhook(urlStr, payload, "", VariableStore.allowLocalWebhooks)
        }
        4 -> {
            VariableStore.set(context, record.args[0], record.args[1])
            TaskResult.Success
        }
        5 -> {
            val step = record.arg(1).toIntOrNull() ?: 1
            val next = VariableStore.increment(context, record.args[0], step)
            withContext(Dispatchers.Main) {
                Toast.makeText(context.applicationContext, "${record.args[0]}: $next", Toast.LENGTH_SHORT).show()
            }
            TaskResult.Success
        }
        6 -> {
            val next = VariableStore.toggle(context, record.args[0], record.args[1], record.args[2])
            withContext(Dispatchers.Main) {
                Toast.makeText(context.applicationContext, "${record.args[0]} → $next", Toast.LENGTH_SHORT).show()
            }
            TaskResult.Success
        }
        7 -> speakText(context, record.args[0], record.arg(1).toFloatOrNull() ?: 1.0f)
        8 -> context.view(record.args[0])
        9 -> {
            val mins = record.args[0].toIntOrNull()?.coerceIn(1, 240) ?: 25
            val label = record.arg(1, "TapForge Focus")
            val intent = Intent(AlarmClock.ACTION_SET_TIMER).apply {
                putExtra(AlarmClock.EXTRA_LENGTH, mins * 60)
                putExtra(AlarmClock.EXTRA_MESSAGE, label)
                putExtra(AlarmClock.EXTRA_SKIP_UI, true)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            postNotification(context, "Focus Timer Started", "$mins min · $label")
            context.launch(intent)
        }
        10 -> blinkMorse(context, record.args[0], record.arg(1).toLongOrNull()?.coerceIn(60L, 500L) ?: 140L)
        11 -> playChime(context, record.arg(0, "notification"))
        12 -> {
            postNotification(context, record.args[0], record.args[1])
            TaskResult.Success
        }
        13 -> withContext(Dispatchers.IO) {
            val safeName = record.args[0].replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { "scan_log" }
            val dir = File(context.filesDir, "logs").apply { mkdirs() }
            val f = File(dir, if (safeName.endsWith(".csv")) safeName else "$safeName.csv")
            val ts = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
            f.appendText("$ts,${record.args[1]}\n")
            TaskResult.Success
        }
        14 -> {
            VariableStore.emitUiEvent(AutomationUiEvent.ShowPopup(record.args[0], record.args[1]))
            TaskResult.Success
        }
        15 -> {
            VariableStore.emitUiEvent(AutomationUiEvent.DisplayQr(record.args[0], record.arg(1, "Automation QR")))
            TaskResult.Success
        }
        16 -> withContext(Dispatchers.Main) {
            val prefix = record.arg(0)
            val raw = VariableStore.lastUid.ifBlank { VariableStore.lastQrText }
            val text = if (prefix.isNotBlank()) "$prefix$raw" else raw
            (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager)
                .setPrimaryClip(ClipData.newPlainText("TapForge Trigger", text))
            TaskResult.Success
        }
        17 -> {
            val options = record.args[1].split(',').map { it.trim() }.filter { it.isNotEmpty() }
            if (options.isEmpty()) {
                TaskResult.Failure("No options provided")
            } else {
                val picked = options[Random.nextInt(options.size)]
                VariableStore.set(context, record.args[0], picked)
                withContext(Dispatchers.Main) {
                    Toast.makeText(context.applicationContext, picked, Toast.LENGTH_SHORT).show()
                }
                TaskResult.Success
            }
        }
        18 -> {
            VariableStore.emitUiEvent(AutomationUiEvent.TriggerSavedCard(record.args[0]))
            TaskResult.Success
        }
        19 -> {
            val raw = record.args[0].trim()
            val normalized = if (raw.contains("://")) raw else "https://$raw"
            context.view(normalized)
        }
        20 -> {
            VariableStore.saveNote(context, record.args[0], record.arg(1, "scan"))
            withContext(Dispatchers.Main) {
                Toast.makeText(context.applicationContext, "Saved note to vault", Toast.LENGTH_SHORT).show()
            }
            TaskResult.Success
        }
        else -> TaskResult.Failure("Unsupported smart task ${record.descriptor.number}")
    }

    private suspend fun postJsonWebhook(
        urlStr: String,
        jsonBody: String,
        bearerToken: String,
        allowLocal: Boolean,
    ): TaskResult = withContext(Dispatchers.IO) {
        val url = URL(urlStr.trim())
        require(url.protocol in setOf("http", "https")) { "Only HTTP(S) URLs are supported" }
        if (!allowLocal) {
            require(!h(url.host)) { "Local/private webhook blocked (enable Local IoT Webhooks in Settings)" }
        }
        val conn = url.openConnection(Proxy.NO_PROXY) as HttpURLConnection
        try {
            conn.instanceFollowRedirects = false
            conn.connectTimeout = 15_000
            conn.readTimeout = 15_000
            conn.requestMethod = "POST"
            conn.doOutput = true
            conn.useCaches = false
            conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            if (bearerToken.isNotBlank()) {
                conn.setRequestProperty("Authorization", "Bearer ${bearerToken.trim()}")
            }
            val bytes = jsonBody.toByteArray(Charsets.UTF_8)
            require(bytes.size <= 1_048_576) { "Webhook payload exceeds 1 MiB" }
            conn.setFixedLengthStreamingMode(bytes.size)
            conn.outputStream.use { it.write(bytes) }
            val status = conn.responseCode
            if (status in 200..299) TaskResult.Success else TaskResult.Failure("Webhook HTTP $status")
        } finally {
            conn.disconnect()
        }
    }

    private suspend fun speakText(context: Context, text: String, rate: Float): TaskResult {
        val spoken = withTimeoutOrNull(12_000L) {
            suspendCancellableCoroutine { cont ->
                var tts: TextToSpeech? = null
                tts = TextToSpeech(context.applicationContext) { status ->
                    if (status == TextToSpeech.SUCCESS) {
                        tts?.setSpeechRate(rate.coerceIn(0.4f, 2.5f))
                        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "tapforge_tts")
                        if (cont.isActive) cont.resume(true)
                    } else {
                        if (cont.isActive) cont.resume(false)
                    }
                }
                cont.invokeOnCancellation { runCatching { tts.shutdown() } }
            }
        } ?: false
        return if (spoken) TaskResult.Success else TaskResult.Failure("Text-to-speech unavailable")
    }

    private suspend fun blinkMorse(context: Context, text: String, unitMs: Long): TaskResult {
        val cm = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
            ?: return TaskResult.Failure("Camera service unavailable")
        val camId = cm.cameraIdList.firstOrNull { id ->
            cm.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
        } ?: return TaskResult.Failure("No flashlight available")

        val morseMap = mapOf(
            'A' to ".-", 'B' to "-...", 'C' to "-.-.", 'D' to "-..", 'E' to ".",
            'F' to "..-.", 'G' to "--.", 'H' to "....", 'I' to "..", 'J' to ".---",
            'K' to "-.-", 'L' to ".-..", 'M' to "--", 'N' to "-.", 'O' to "---",
            'P' to ".--.", 'Q' to "--.-", 'R' to ".-.", 'S' to "...", 'T' to "-",
            'U' to "..-", 'V' to "...-", 'W' to ".--", 'X' to "-..-", 'Y' to "-.--",
            'Z' to "--..", '0' to "-----", '1' to ".----", '2' to "..---", '3' to "...--",
            '4' to "....-", '5' to ".....", '6' to "-....", '7' to "--...", '8' to "---..",
            '9' to "----.",
        )
        val clean = text.uppercase(Locale.US).take(24)
        try {
            for (ch in clean) {
                currentCoroutineContext().ensureActive()
                if (ch == ' ') {
                    delay(unitMs * 4)
                    continue
                }
                val code = morseMap[ch] ?: continue
                for (sym in code) {
                    currentCoroutineContext().ensureActive()
                    cm.setTorchMode(camId, true)
                    delay(if (sym == '-') unitMs * 3 else unitMs)
                    cm.setTorchMode(camId, false)
                    delay(unitMs)
                }
                delay(unitMs * 2)
            }
        } finally {
            runCatching { cm.setTorchMode(camId, false) }
        }
        return TaskResult.Success
    }

    private fun playChime(context: Context, tone: String): TaskResult {
        val type = when (tone.lowercase(Locale.US)) {
            "alarm" -> RingtoneManager.TYPE_ALARM
            "ringtone" -> RingtoneManager.TYPE_RINGTONE
            else -> RingtoneManager.TYPE_NOTIFICATION
        }
        val uri = RingtoneManager.getDefaultUri(type)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            ?: return TaskResult.Failure("No system tone found")
        RingtoneManager.getRingtone(context.applicationContext, uri)?.play()
        return TaskResult.Success
    }

    private fun postNotification(context: Context, title: String, body: String) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channelId = "tapforge_automation"
        if (Build.VERSION.SDK_INT >= 26 && nm.getNotificationChannel(channelId) == null) {
            nm.createNotificationChannel(
                NotificationChannel(channelId, "Automation alerts", NotificationManager.IMPORTANCE_DEFAULT),
            )
        }
        val notif = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title)
            .setContentText(body)
            .setAutoCancel(true)
            .build()
        runCatching { nm.notify(NOTIF_ID.incrementAndGet(), notif) }
    }

    companion object {
        private val NOTIF_ID = AtomicInteger(9000)
    }
}
