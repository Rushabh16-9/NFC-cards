package com.tapforge.app.ui.theme

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class Palette(
    val accent: Long,
    val accent2: Long,
    val bg: Long,
    val surface: Long,
    val ink: Long,
)

enum class PaletteSlot(val title: String, val hint: String) {
    ACCENT("Accent", "Buttons, highlights, active tab"),
    ACCENT2("Signal", "Second accent: status, links, animation"),
    BG("Background", "Behind everything"),
    SURFACE("Panels", "Cards and sheets"),
    INK("Text", "Main text colour");

    fun get(p: Palette) = when (this) {
        ACCENT -> p.accent; ACCENT2 -> p.accent2; BG -> p.bg; SURFACE -> p.surface; INK -> p.ink
    }

    fun set(p: Palette, v: Long) = when (this) {
        ACCENT -> p.copy(accent = v); ACCENT2 -> p.copy(accent2 = v); BG -> p.copy(bg = v)
        SURFACE -> p.copy(surface = v); INK -> p.copy(ink = v)
    }
}

class Colourway(val id: String, val name: String, val palette: Palette)

@Serializable
data class SavedColours(val name: String, val palette: Palette, val theme: ThemeConfig? = null)

/**
 * 20 built-in colourways: EMITT's 16 signature themes by StarlightJulie plus
 * 4 TapForge exclusives (Cyber Gold, Matrix Neon, Nordic Frost, Crimson Ops).
 */
object Colourways {
    val all = listOf(
        Colourway("midnight", "Midnight", Palette(0xFF7AA2FF, 0xFFFFD166, 0xFF0A0F1F, 0xFF121A33, 0xFFE3E9FF)),
        Colourway("synthwave", "Synthwave", Palette(0xFFFF3DCB, 0xFF3DF0FF, 0xFF12081F, 0xFF1D0F33, 0xFFF4E9FF)),
        Colourway("terminal", "Mono", Palette(0xFFFFFFFF, 0xFF9E9E9E, 0xFF000000, 0xFF111111, 0xFFEDEDED)),
        Colourway("amber", "Amber CRT", Palette(0xFFFFB000, 0xFFFF6A00, 0xFF0E0A04, 0xFF1A1309, 0xFFFFE2A8)),
        Colourway("phosphor", "Phosphor", Palette(0xFF3DFF8F, 0xFFB6FF3D, 0xFF050A06, 0xFF0C160F, 0xFFC9FFD9)),
        Colourway("ice", "Ice", Palette(0xFF4DF3FF, 0xFF7A9CFF, 0xFF03121A, 0xFF0A1F2B, 0xFFD6FBFF)),
        Colourway("ultraviolet", "Ultraviolet", Palette(0xFFB47CFF, 0xFFFF5C8A, 0xFF0B0614, 0xFF170E26, 0xFFEBDDFF)),
        Colourway("redline", "Redline", Palette(0xFFFF3B3B, 0xFFFFB13B, 0xFF0D0505, 0xFF1A0B0B, 0xFFFFD9D9)),
        Colourway("vapor", "Vapor", Palette(0xFF7DF9FF, 0xFFFF9DE6, 0xFF1B1035, 0xFF2A1A4F, 0xFFFFF0FB)),
        Colourway("paper", "Paper", Palette(0xFF1B4DFF, 0xFFE0245E, 0xFFEDE9DE, 0xFFFAF8F2, 0xFF1A1A1A)),
        Colourway("solar", "Solar", Palette(0xFFB35C00, 0xFF00796B, 0xFFF6EEDB, 0xFFFFFCF4, 0xFF2A1F0F)),
        Colourway("sakura", "Sakura", Palette(0xFFFF8FB1, 0xFFFFD6E0, 0xFF1A0F14, 0xFF2A1820, 0xFFFFE8EF)),
        Colourway("forest", "Forest", Palette(0xFF7BD389, 0xFFE3C567, 0xFF08140D, 0xFF10241A, 0xFFDDF5E3)),
        Colourway("ember", "Ember", Palette(0xFFFF7A1A, 0xFFFFD23F, 0xFF120804, 0xFF22110A, 0xFFFFE6D1)),
        Colourway("coffee", "Coffee", Palette(0xFFD4A373, 0xFFE9C46A, 0xFF1B140F, 0xFF2A1F17, 0xFFF3E6D8)),
        Colourway("glacier", "Glacier", Palette(0xFF0077B6, 0xFF00A5C8, 0xFFE4EEF2, 0xFFFFFFFF, 0xFF0B2533)),
        Colourway("cybergold", "Cyber Gold", Palette(0xFFFFD60A, 0xFF00F5D4, 0xFF0A0A0E, 0xFF15151E, 0xFFF5F3E7)),
        Colourway("matrix", "Matrix Neon", Palette(0xFF00FF66, 0xFF00D4FF, 0xFF020804, 0xFF08160C, 0xFFD8FFE6)),
        Colourway("nordic", "Nordic Frost", Palette(0xFF88C0D0, 0xFF81A1C1, 0xFF2E3440, 0xFF3B4252, 0xFFECEFF4)),
        Colourway("crimsonops", "Crimson Ops", Palette(0xFFFF2A6D, 0xFF05D9E8, 0xFF0B0409, 0xFF180A14, 0xFFFFE4EE)),
    )

    fun byId(id: String) = all.firstOrNull { it.id == id } ?: all.first()
}

@Serializable
enum class BgStyle(val title: String) {
    CIRCUIT("Circuit"),
    COMETS("Comets"),
    SIGNAL("Signal"),
    CODE_RAIN("Code rain"),
    SCOPE("Oscilloscope"),
    RADAR("Radar"),
    DOT_MATRIX("Dot matrix"),
    WARP("Warp"),
    SPECTRUM("Spectrum"),
    PULSAR("Pulsar"),
    MATRIX_GRID("Perspective Grid"),
    AURORA("Aurora"),
    NONE("Off"),
    RANDOM("Random"),
}

@Serializable
enum class BgColour(val title: String) {
    DUO("Both accents"),
    ACCENT("Accent"),
    SIGNAL("Signal"),
    CYCLE("Hue cycle"),
    INK("Text colour"),
}

@Serializable
enum class Corners(val title: String) {
    CUT("Chamfered"),
    SHARP("Sharp"),
    SOFT("Soft"),
}

@Serializable
enum class ControlStyle(val title: String) {
    BLADE("Blade"),
    SEGMENT("Segment"),
    BRACKET("Bracket"),
    CLASSIC("Classic"),
}

@Serializable
enum class FontStyle(val title: String) {
    MIXED("Mono labels"),
    MONO("All mono"),
}

@Serializable
data class ThemeConfig(
    val colourway: String = "midnight",
    val custom: Palette? = null,
    val savedColours: List<SavedColours> = emptyList(),
    val background: BgStyle = BgStyle.CIRCUIT,
    val bgSpeed: Float = 0.85f,
    val bgDensity: Float = 0.9f,
    val bgIntensity: Float = 0.55f,
    val bgColour: BgColour = BgColour.DUO,
    val scanlines: Boolean = false,
    val scanlineStrength: Float = 0.25f,
    val vignette: Boolean = true,
    val flicker: Boolean = false,
    val glow: Boolean = true,
    val panelOpacity: Float = 0.88f,
    val outlines: Boolean = true,
    val corners: Corners = Corners.CUT,
    val font: FontStyle = FontStyle.MIXED,
    val fontScale: Float = 1f,
    val cursor: Boolean = true,
    val controls: ControlStyle = ControlStyle.BLADE,
) {
    val palette: Palette get() = custom ?: Colourways.byId(colourway).palette
}

private val themeJson = Json { ignoreUnknownKeys = true; encodeDefaults = true }

class ThemeRepository private constructor(context: Context) {
    private val prefs = context.getSharedPreferences("tapforge_theme", Context.MODE_PRIVATE)
    private val _config = MutableStateFlow(load())
    val config: StateFlow<ThemeConfig> = _config.asStateFlow()

    private fun load(): ThemeConfig = runCatching {
        prefs.getString("config", null)?.let { themeJson.decodeFromString<ThemeConfig>(it) }
    }.getOrNull() ?: ThemeConfig()

    fun update(transform: (ThemeConfig) -> ThemeConfig) {
        val next = transform(_config.value)
        prefs.edit { putString("config", themeJson.encodeToString(next)) }
        _config.value = next
    }

    fun replace(config: ThemeConfig) {
        prefs.edit { putString("config", themeJson.encodeToString(config)) }
        _config.value = config
    }

    companion object {
        @Volatile private var instance: ThemeRepository? = null
        fun get(context: Context): ThemeRepository =
            instance ?: synchronized(this) {
                instance ?: ThemeRepository(context.applicationContext).also { instance = it }
            }
    }
}
