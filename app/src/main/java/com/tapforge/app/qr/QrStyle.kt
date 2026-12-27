package com.tapforge.app.qr

import kotlinx.serialization.Serializable

@Serializable
enum class ModuleShape(val title: String) {
    SQUARE("Square"),
    ROUNDED("Rounded"),
    DOTS("Dots"),
    FLUID("Fluid"),
    BARS("Bars"),
    DIAMOND("Diamond"),
    STAR("Star"),
    CROSS("Cross"),
    HEXAGON("Hex"),
    PILL("Pill"),
}

@Serializable
enum class EyeShape(val title: String) {
    SQUARE("Square"),
    ROUNDED("Rounded"),
    CIRCLE("Circle"),
    LEAF("Leaf"),
    DIAMOND("Diamond"),
    SHIELD("Shield"),
    DOUBLE_RING("Double"),
}

@Serializable
enum class Gradient(val title: String) {
    NONE("Flat"),
    LINEAR("Linear"),
    RADIAL("Radial"),
}

@Serializable
enum class Badge(val title: String) {
    NONE("None"),
    GLYPH("TapForge"),
    TEXT("Text"),
    IMAGE("Image"),
}

@Serializable
enum class CardFrame(val title: String) {
    NONE("No Frame"),
    MODERN_BADGE("Scan Me"),
    CYBER_TERMINAL("Terminal"),
    MINIMAL_PILL("Minimal Pill"),
    TICKET_STUB("Ticket Stub"),
    BUSINESS_CARD("Card Header"),
}

@Serializable
enum class Ec(val title: String, val percent: Int) {
    L("Low (7%)", 7),
    M("Medium (15%)", 15),
    Q("Quartile (25%)", 25),
    H("High (30%)", 30),
}

@Serializable
data class QrStyle(
    val fg: Long = 0xFF12081F,
    val bg: Long = 0xFFFFFFFF,
    val gradient: Gradient = Gradient.NONE,
    val fg2: Long = 0xFFFF3DCB,
    val eyeOuter: Long? = null,
    val eyeInner: Long? = null,
    val transparentBg: Boolean = false,
    val modules: ModuleShape = ModuleShape.ROUNDED,
    val moduleScale: Float = 0.94f,
    val eyes: EyeShape = EyeShape.ROUNDED,
    val ec: Ec = Ec.M,
    val quietZone: Int = 4,
    val badge: Badge = Badge.NONE,
    val badgeText: String = "",
    val badgeImage: String? = null,
    val badgeSize: Float = 0.22f,
    val frame: CardFrame = CardFrame.NONE,
    val frameCaption: String = "SCAN OR TAP",
    val frameSubcaption: String = "TapForge Smart Card",
)
