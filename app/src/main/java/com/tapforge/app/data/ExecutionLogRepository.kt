package com.tapforge.app.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID

@Serializable
data class StepLogEntry(
    val mimeType: String,
    val label: String,
    val status: String,
    val detail: String,
    val durationMs: Long,
)

@Serializable
data class ExecutionLogEntry(
    val id: String = UUID.randomUUID().toString(),
    val timestamp: Long = System.currentTimeMillis(),
    val triggerChannel: String, // "NFC_TAG", "QR_SCAN", "RULE", "MANUAL", "WIDGET", "TILE", "DRY_RUN"
    val triggerTarget: String,
    val workflowName: String,
    val stepCount: Int,
    val success: Boolean,
    val summary: String,
    val steps: List<StepLogEntry> = emptyList(),
)

/** Persistent audit log + live analytics for all scans, taps, and automations. */
class ExecutionLogRepository private constructor(context: Context) {
    private val file = File(context.filesDir, "execution_logs.json")
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val _logs = MutableStateFlow(load())
    val logs: StateFlow<List<ExecutionLogEntry>> = _logs.asStateFlow()

    private fun load(): List<ExecutionLogEntry> = runCatching {
        if (file.exists()) json.decodeFromString<List<ExecutionLogEntry>>(file.readText()) else emptyList()
    }.getOrDefault(emptyList())

    fun append(entry: ExecutionLogEntry) = synchronized(this) {
        val next = (listOf(entry) + _logs.value).take(300)
        val tmp = File(file.parentFile, "execution_logs.json.tmp")
        tmp.writeText(json.encodeToString(next))
        tmp.renameTo(file)
        _logs.value = next
    }

    fun clear() = synchronized(this) {
        file.delete()
        _logs.value = emptyList()
    }

    fun exportCsv(): String = buildString {
        appendLine("timestamp,channel,target,workflow,steps,success,summary")
        _logs.value.forEach { e ->
            val clean = e.summary.replace("\"", "\"\"")
            appendLine("${e.timestamp},${e.triggerChannel},\"${e.triggerTarget}\",\"${e.workflowName}\",${e.stepCount},${e.success},\"$clean\"")
        }
    }

    companion object {
        @Volatile private var instance: ExecutionLogRepository? = null
        fun get(context: Context): ExecutionLogRepository =
            instance ?: synchronized(this) {
                instance ?: ExecutionLogRepository(context.applicationContext).also { instance = it }
            }
    }
}
