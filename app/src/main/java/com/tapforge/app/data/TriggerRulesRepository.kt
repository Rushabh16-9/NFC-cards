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
enum class TriggerSourceType { NFC_UID, QR_CONTENT, ANY_TAG }

@Serializable
enum class MatchMode { EXACT, PREFIX, CONTAINS, REGEX }

/**
 * Maps any physical NFC Tag UID (even read-only tags!) OR any scanned QR/barcode string
 * to a custom automation workflow, with optional A/B flip-flop toggle & cooldown guard.
 */
@Serializable
data class TriggerRule(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val enabled: Boolean = true,
    val sourceType: TriggerSourceType,
    val matchMode: MatchMode = MatchMode.EXACT,
    val pattern: String,
    val primarySteps: List<WorkflowStep>,
    val alternateSteps: List<WorkflowStep> = emptyList(),
    val toggleMode: Boolean = false,
    val nextUseAlternate: Boolean = false,
    val autoRun: Boolean = true,
    val cooldownSeconds: Int = 2,
    val lastTriggeredEpoch: Long = 0L,
    val triggerCount: Int = 0,
)

class TriggerRulesRepository private constructor(context: Context) {
    private val file = File(context.filesDir, "trigger_rules.json")
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val _rules = MutableStateFlow(load())
    val rules: StateFlow<List<TriggerRule>> = _rules.asStateFlow()

    private fun load(): List<TriggerRule> = runCatching {
        if (file.exists()) json.decodeFromString<List<TriggerRule>>(file.readText()) else emptyList()
    }.getOrDefault(emptyList())

    fun upsert(rule: TriggerRule) = mutate { list ->
        val idx = list.indexOfFirst { it.id == rule.id }
        if (idx >= 0) list.toMutableList().also { it[idx] = rule } else listOf(rule) + list
    }

    fun delete(id: String) = mutate { list -> list.filterNot { it.id == id } }

    fun replaceAll(newRules: List<TriggerRule>) = mutate { newRules }

    /** Finds the first enabled rule matching an NFC UID or QR content. */
    fun match(sourceType: TriggerSourceType, value: String): TriggerRule? {
        val candidate = value.trim()
        return _rules.value.firstOrNull { rule ->
            if (!rule.enabled) return@firstOrNull false
            if (rule.sourceType != TriggerSourceType.ANY_TAG && rule.sourceType != sourceType) return@firstOrNull false
            when (rule.matchMode) {
                MatchMode.EXACT -> candidate.equals(rule.pattern.trim(), ignoreCase = sourceType == TriggerSourceType.NFC_UID)
                MatchMode.PREFIX -> candidate.startsWith(rule.pattern, ignoreCase = sourceType == TriggerSourceType.NFC_UID)
                MatchMode.CONTAINS -> candidate.contains(rule.pattern, ignoreCase = true)
                MatchMode.REGEX -> runCatching { Regex(rule.pattern).containsMatchIn(candidate) }.getOrDefault(false)
            }
        }
    }

    /** Returns the active workflow steps for this firing, respects cooldown, and flips A/B toggle. */
    fun consumeTrigger(ruleId: String, nowMillis: Long = System.currentTimeMillis()): List<WorkflowStep>? {
        val rule = _rules.value.firstOrNull { it.id == ruleId } ?: return null
        if (rule.cooldownSeconds > 0 && (nowMillis - rule.lastTriggeredEpoch) < rule.cooldownSeconds * 1000L) {
            return null
        }
        val useAlt = rule.toggleMode && rule.alternateSteps.isNotEmpty() && rule.nextUseAlternate
        val chosen = if (useAlt) rule.alternateSteps else rule.primarySteps
        val updated = rule.copy(
            lastTriggeredEpoch = nowMillis,
            triggerCount = rule.triggerCount + 1,
            nextUseAlternate = if (rule.toggleMode && rule.alternateSteps.isNotEmpty()) !rule.nextUseAlternate else false,
        )
        upsert(updated)
        return chosen
    }

    private fun mutate(transform: (List<TriggerRule>) -> List<TriggerRule>) = synchronized(this) {
        val next = transform(_rules.value)
        val tmp = File(file.parentFile, "trigger_rules.json.tmp")
        tmp.writeText(json.encodeToString(next))
        tmp.renameTo(file)
        _rules.value = next
    }

    companion object {
        @Volatile private var instance: TriggerRulesRepository? = null
        fun get(context: Context): TriggerRulesRepository =
            instance ?: synchronized(this) {
                instance ?: TriggerRulesRepository(context.applicationContext).also { instance = it }
            }
    }
}
