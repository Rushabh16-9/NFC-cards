package com.tapforge.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.nfcraft.feature.tasks.VariableStore
import com.tapforge.app.BuildConfig
import com.tapforge.app.HapticEvent
import com.tapforge.app.HapticPattern
import com.tapforge.app.Haptics
import com.tapforge.app.ui.theme.BgColour
import com.tapforge.app.ui.theme.BgStyle
import com.tapforge.app.ui.theme.Colourways
import com.tapforge.app.ui.theme.ControlStyle
import com.tapforge.app.ui.theme.Corners
import com.tapforge.app.ui.theme.FontStyle
import com.tapforge.app.ui.theme.LocalLook
import com.tapforge.app.ui.theme.PaletteSlot
import com.tapforge.app.ui.theme.SavedColours
import com.tapforge.app.ui.theme.ThemeConfig

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AppearanceScreen(vm: MainViewModel) {
    val look = LocalLook.current
    val cfg by vm.themes.config.collectAsState()

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        TermPanel(title = "20 Colourways") {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Colourways.all.forEach { cw ->
                    val selected = cfg.custom == null && cfg.colourway == cw.id
                    Row(
                        Modifier
                            .clip(look.controlShape)
                            .background(if (selected) look.accent.copy(alpha = 0.22f) else Color.Transparent)
                            .border(1.dp, if (selected) look.accent else look.dim.copy(alpha = 0.4f), look.controlShape)
                            .clickable { vm.themes.update { it.copy(colourway = cw.id, custom = null) } }
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.size(12.dp).clip(CircleShape).background(Color(cw.palette.accent)))
                        Spacer(Modifier.width(4.dp))
                        Box(Modifier.size(12.dp).clip(CircleShape).background(Color(cw.palette.accent2)))
                        Spacer(Modifier.width(6.dp))
                        Text(cw.name, style = MaterialTheme.typography.labelMedium, color = if (selected) look.accent else look.ink)
                    }
                }
            }
            ButtonRow {
                TermButton("Custom Palette & Presets", { vm.page = Page.CUSTOM_COLOURS }, Modifier.weight(1f), Icons.Rounded.Palette, primary = true)
            }
        }

        TermPanel(title = "Animated Backdrop (12 Effects)") {
            ChipGroup(BgStyle.entries, cfg.background, { it.title }, { s -> vm.themes.update { it.copy(background = s) } })
            if (cfg.background != BgStyle.NONE) {
                SectionLabel("Backdrop Colour Mode")
                ChipGroup(BgColour.entries, cfg.bgColour, { it.title }, { c -> vm.themes.update { it.copy(bgColour = c) } })
                SliderRow("Speed", cfg.bgSpeed, 0.2f..2.5f, { v -> vm.themes.update { it.copy(bgSpeed = v) } })
                SliderRow("Density", cfg.bgDensity, 0.3f..1.8f, { v -> vm.themes.update { it.copy(bgDensity = v) } })
                SliderRow("Intensity", cfg.bgIntensity, 0.1f..1f, { v -> vm.themes.update { it.copy(bgIntensity = v) } })
            }
        }

        TermPanel(title = "Interface, CRT & Controls") {
            SectionLabel("Control Style")
            ChipGroup(ControlStyle.entries, cfg.controls, { it.title }, { c -> vm.themes.update { it.copy(controls = c) } })
            SectionLabel("Corner Geometry")
            ChipGroup(Corners.entries, cfg.corners, { it.title }, { c -> vm.themes.update { it.copy(corners = c) } })
            SectionLabel("Typography")
            ChipGroup(FontStyle.entries, cfg.font, { it.title }, { f -> vm.themes.update { it.copy(font = f) } })
            SliderRow("Text Scale", cfg.fontScale, 0.85f..1.25f, { v -> vm.themes.update { it.copy(fontScale = v) } }, applyOnRelease = true)
            SliderRow("Panel Opacity", cfg.panelOpacity, 0.35f..1f, { v -> vm.themes.update { it.copy(panelOpacity = v) } })
            SwitchRow("Panel Outlines", cfg.outlines, { v -> vm.themes.update { it.copy(outlines = v) } })
            SwitchRow("Title Glow", cfg.glow, { v -> vm.themes.update { it.copy(glow = v) } })
            SwitchRow("Blinking Terminal Cursor", cfg.cursor, { v -> vm.themes.update { it.copy(cursor = v) } })
            SwitchRow("CRT Scanlines", cfg.scanlines, { v -> vm.themes.update { it.copy(scanlines = v) } })
            if (cfg.scanlines) SliderRow("Scanline Strength", cfg.scanlineStrength, 0.05f..0.7f, { v -> vm.themes.update { it.copy(scanlineStrength = v) } })
            SwitchRow("CRT Vignette", cfg.vignette, { v -> vm.themes.update { it.copy(vignette = v) } })
            SwitchRow("CRT Flicker", cfg.flicker, { v -> vm.themes.update { it.copy(flicker = v) } })

            ButtonRow {
                TermButton("Reset Look", { vm.themes.update { prev -> ThemeConfig(savedColours = prev.savedColours) } }, Modifier.weight(1f), Icons.Rounded.Refresh)
            }
        }
    }
}

@Composable
fun CustomColoursScreen(vm: MainViewModel) {
    val look = LocalLook.current
    val cfg by vm.themes.config.collectAsState()
    val p = cfg.palette
    var themeName by remember { mutableStateOf("") }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        TermPanel(title = "5-Slot Live Palette Editor") {
            PaletteSlot.entries.forEach { slot ->
                ColorSwatchRow(slot.title, slot.get(p)) { chosen ->
                    vm.themes.update { it.copy(custom = slot.set(it.palette, chosen)) }
                }
            }
            TermField(themeName, { themeName = it }, "Preset Name")
            ButtonRow {
                TermButton("Save Theme Preset", {
                    val name = themeName.trim().ifBlank { "Custom ${cfg.savedColours.size + 1}" }
                    vm.themes.update { prev ->
                        prev.copy(savedColours = listOf(SavedColours(name, prev.palette, prev)) + prev.savedColours)
                    }
                    themeName = ""
                    vm.toast("Saved theme '$name'")
                }, Modifier.weight(1f), Icons.Rounded.Bookmark, primary = true)
            }
        }

        if (cfg.savedColours.isNotEmpty()) {
            TermPanel(title = "My Saved Themes") {
                cfg.savedColours.forEachIndexed { idx, saved ->
                    Row(
                        Modifier.fillMaxWidth().clickable {
                            vm.themes.update { prev ->
                                (saved.theme ?: prev).copy(custom = saved.palette, savedColours = prev.savedColours)
                            }
                        }.padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.size(16.dp).clip(CircleShape).background(Color(saved.palette.accent)))
                        Spacer(Modifier.width(8.dp))
                        Text(saved.name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                        IconButton({
                            vm.themes.update { prev -> prev.copy(savedColours = prev.savedColours.filterIndexed { i, _ -> i != idx }) }
                        }) { Icon(Icons.Rounded.Delete, "Delete", tint = look.fail) }
                    }
                }
            }
        }
    }
}

@Composable
fun SettingsScreen(vm: MainViewModel) {
    val context = LocalContext.current
    val s = vm.settings
    var autoNfc by remember { mutableStateOf(s.autoRunNfcTasks) }
    var autoQr by remember { mutableStateOf(s.autoRunQrTasks) }
    var dangerous by remember { mutableStateOf(s.dangerousTasks) }
    var localWebhooks by remember { mutableStateOf(s.allowLocalWebhooks) }
    var stripTrackers by remember { mutableStateOf(s.stripTrackingParams) }
    var maxBright by remember { mutableStateOf(s.qrMaxBrightness) }
    var haptics by remember { mutableStateOf(s.haptics) }
    var strength by remember { mutableStateOf(s.hapticStrength) }
    var soundFx by remember { mutableStateOf(s.soundFx) }
    var pinInput by remember { mutableStateOf(s.appPin) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        TermPanel(title = "Automation & Security") {
            SwitchRow("Auto-Run Embedded NFC Tasks", autoNfc, { autoNfc = it; s.autoRunNfcTasks = it }, "Run w<cat>/<no> records immediately when tapping a tag")
            SwitchRow("Auto-Run Scanned QR Workflows", autoQr, { autoQr = it; s.autoRunQrTasks = it }, "Run tapforge://run QR workflows automatically on scan")
            SwitchRow("Allow Local / LAN Webhooks", localWebhooks, { localWebhooks = it; s.allowLocalWebhooks = it; VariableStore.allowLocalWebhooks = it }, "Required for 192.168.x.x / Home Assistant local HTTP calls")
            SwitchRow("Allow Privileged / Root Tasks", dangerous, { dangerous = it; s.dangerousTasks = it }, "Still prompts per task before executing")
            SwitchRow("Strip URL Tracking Parameters", stripTrackers, { stripTrackers = it; s.stripTrackingParams = it }, "Removes utm_*, fbclid, gclid from scanned links")
            SwitchRow("Max Brightness on QR Fullscreen", maxBright, { maxBright = it; s.qrMaxBrightness = it })
        }

        TermPanel(title = "App Lock PIN") {
            TermField(pinInput, { pinInput = it.take(8) }, "PIN Code (leave blank to disable)", keyboard = KeyboardType.NumberPassword, password = true)
            ButtonRow {
                TermButton("Save PIN", { s.appPin = pinInput.trim(); vm.toast(if (pinInput.isBlank()) "PIN Lock disabled" else "PIN Lock enabled") }, Modifier.weight(1f), primary = true)
            }
        }

        TermPanel(title = "Haptics & Sound Feedback") {
            SwitchRow("Haptic Vibration", haptics, { haptics = it; s.haptics = it })
            SwitchRow("Notification Chimes", soundFx, { soundFx = it; s.soundFx = it })
            SliderRow("Vibration Strength", strength, 0.1f..1f, { strength = it; s.hapticStrength = it })
            HapticEvent.entries.forEach { ev ->
                var pat by remember { mutableStateOf(s.hapticPattern(ev)) }
                SectionLabel(ev.title)
                ChipStrip(HapticPattern.entries, pat, { it.title }, {
                    pat = it
                    s.setHapticPattern(ev, it)
                    Haptics.play(context, it, strength)
                })
            }
        }

        TermPanel(title = "About TapForge & Open-Source Credits") {
            KvRow("App", "TapForge Studio v${BuildConfig.VERSION_NAME} (Modified & Unified Edition)")
            KvRow("Tasks Engine", "${vm.taskCatalog.size} Automation Tasks across 11 Categories")
            Spacer(Modifier.height(6.dp))
            StatusLine(Status.INFO, "Built upon two open-source projects:")
            Dim("• NFCraft (MIT License) © Yahya Efe Kuruçay — 220-task execution engine, multi-chip NFC reader, NXP originality signature verification, HCE, profiles & raw APDU.")
            Spacer(Modifier.height(4.dp))
            Dim("• EMITT (GPLv3 + Additional Terms) © 2026 StarlightJulie (https://github.com/starlightjulie) — Styled QR rendering, CameraX scanner, WSC NDEF, Flipper Zero .nfc/BLE & cyber-terminal theming. TapForge is an independent modified combination and not an official EMITT release.")
        }
    }
}
