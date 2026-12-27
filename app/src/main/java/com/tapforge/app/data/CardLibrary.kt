package com.tapforge.app.data

import android.content.Context
import com.tapforge.app.qr.QrStyle
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID

/**
 * A saved Card in TapForge's unified library. Each card holds a [Payload] (including
 * multi-step Workflows, Wi-Fi, vCard, Webhooks, etc.), its custom [QrStyle], folder,
 * color tag, usage stats, and optional auto-run flag.
 */
@Serializable
data class SavedItem(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val payload: Payload,
    val style: QrStyle = QrStyle(),
    val folder: String = "General",
    val tagColor: Long = 0xFF3DF0FF,
    val favourite: Boolean = false,
    val pinned: Boolean = false,
    val useCount: Int = 0,
    val lastUsed: Long = 0L,
    val created: Long = System.currentTimeMillis(),
)

class Library private constructor(context: Context) {
    private val file = File(context.filesDir, "library.json")
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val _items = MutableStateFlow(load())
    val items: StateFlow<List<SavedItem>> = _items.asStateFlow()

    private fun load(): List<SavedItem> = runCatching {
        if (file.exists()) json.decodeFromString<List<SavedItem>>(file.readText()) else emptyList()
    }.getOrDefault(emptyList())

    fun byId(id: String?): SavedItem? = id?.let { i -> _items.value.firstOrNull { it.id == i } }

    fun byName(name: String): SavedItem? = _items.value.firstOrNull { it.name.equals(name.trim(), ignoreCase = true) }

    fun folders(): List<String> = (_items.value.map { it.folder.ifBlank { "General" } } + "General").distinct().sorted()

    fun upsert(item: SavedItem) = mutate { list ->
        val i = list.indexOfFirst { it.id == item.id }
        if (i >= 0) list.toMutableList().also { it[i] = item } else listOf(item) + list
    }

    fun recordUse(id: String) = mutate { list ->
        list.map { if (it.id == id) it.copy(useCount = it.useCount + 1, lastUsed = System.currentTimeMillis()) else it }
    }

    fun delete(id: String) = mutate { list -> list.filterNot { it.id == id } }

    fun replaceAll(items: List<SavedItem>) = mutate { items }

    private fun mutate(transform: (List<SavedItem>) -> List<SavedItem>) = synchronized(this) {
        val next = transform(_items.value)
        val tmp = File(file.parentFile, "library.json.tmp")
        tmp.writeText(json.encodeToString(next))
        tmp.renameTo(file)
        _items.value = next
    }

    companion object {
        @Volatile private var instance: Library? = null
        fun get(context: Context): Library =
            instance ?: synchronized(this) {
                instance ?: Library(context.applicationContext).also { instance = it }
            }
    }
}
