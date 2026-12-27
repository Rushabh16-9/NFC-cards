package com.nfcraft.feature.tasks

import com.nfcraft.core.model.TaskDescriptor
import com.nfcraft.core.model.TaskRecord
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.Base64

/**
 * Encodes and decodes multi-step task workflows into normal, camera-scannable QR URIs
 * (`tapforge://run?v=1&d=<base64url>`), bridging NFCraft's 245+ task automation engine
 * with EMITT's styled QR generator & scanner.
 */
object WorkflowUriCodec {
    const val SCHEME = "tapforge"
    const val HOST_RUN = "run"
    private const val PREFIX = "$SCHEME://$HOST_RUN?"

    private val json = Json { ignoreUnknownKeys = true }

    @Serializable
    private data class WireStep(val m: String, val a: List<String> = emptyList())

    @Serializable
    private data class WireWorkflow(val n: String = "", val t: List<WireStep>)

    data class DecodedWorkflow(
        val name: String,
        val records: List<TaskRecord>,
    )

    fun isWorkflowUri(text: String): Boolean {
        val trimmed = text.trim()
        return trimmed.startsWith(PREFIX, ignoreCase = true) ||
            trimmed.startsWith("tf://run?", ignoreCase = true)
    }

    /** Encodes [records] and optional [name] into a compact, UTF-8 safe QR URI. */
    fun encode(records: List<TaskRecord>, name: String = ""): String {
        val wire = WireWorkflow(
            n = name.trim(),
            t = records.map { WireStep(it.descriptor.mimeType, it.args) },
        )
        val bytes = json.encodeToString(wire).toByteArray(Charsets.UTF_8)
        val encoded = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
        return "${PREFIX}v=1&d=$encoded"
    }

    /** Decodes a scanned QR workflow URI using [catalog], or returns null if invalid. */
    fun decode(raw: String, catalog: List<TaskDescriptor> = TaskCatalog.descriptors): DecodedWorkflow? {
        val trimmed = raw.trim()
        if (!isWorkflowUri(trimmed)) return null
        return runCatching {
            val data = Regex("[?&]d=([^&#]+)").find(trimmed)?.groupValues?.get(1) ?: return null
            val jsonStr = String(Base64.getUrlDecoder().decode(data), Charsets.UTF_8)
            val wire = json.decodeFromString<WireWorkflow>(jsonStr)
            val byMime = catalog.associateBy { it.mimeType }
            val records = wire.t.map { step ->
                val desc = byMime[step.m] ?: return null
                val rec = TaskRecord(desc, step.a)
                validate(rec)
                rec
            }
            if (records.isEmpty()) null else DecodedWorkflow(wire.n, records)
        }.getOrNull()
    }
}
