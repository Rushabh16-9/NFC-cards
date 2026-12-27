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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.Nfc
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Rule
import androidx.compose.material3.Icon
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.nfcraft.feature.tasks.VariableStore
import com.tapforge.app.data.Encoding
import com.tapforge.app.data.Payload
import com.tapforge.app.data.TemplateCatalog
import com.tapforge.app.data.summary
import com.tapforge.app.ui.theme.LocalLook

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HubScreen(vm: MainViewModel) {
    val look = LocalLook.current
    val context = LocalContext.current
    val cards by vm.library.items.collectAsState()
    val rules by vm.rules.rules.collectAsState()
    val logs by vm.logs.logs.collectAsState()

    val successCount = remember(logs) { logs.count { it.success } }
    val successRate = if (logs.isEmpty()) "—" else "${(successCount * 100 / logs.size)}%"
    val pinned = remember(cards) { cards.filter { it.pinned || it.favourite }.take(6) }
    val vars = remember(logs) { VariableStore.getAll(context) }

    var templateFilter by remember { mutableStateOf("All") }
    val templateCats = remember { listOf("All") + TemplateCatalog.all.map { it.category }.distinct() }
    val templates = remember(templateFilter) {
        if (templateFilter == "All") TemplateCatalog.all else TemplateCatalog.all.filter { it.category == templateFilter }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Hero telemetry panel
        TermPanel(
            title = "TapForge Command Center",
            trailing = { StatusBadge("${vm.taskCatalog.size} TASKS READY", look.ok) },
        ) {
            Text(
                "Automate anything on NFC tap or QR scan. Build custom workflows, design scannable smart cards, and bind physical tags or barcodes to real actions.",
                style = MaterialTheme.typography.bodySmall,
                color = look.dim,
            )
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatTile("Cards", cards.size.toString(), Modifier.weight(1f))
                StatTile("Rules", rules.count { it.enabled }.toString(), Modifier.weight(1f))
                StatTile("Runs", logs.size.toString(), Modifier.weight(1f))
                StatTile("Pass", successRate, Modifier.weight(1f))
            }
            ButtonRow {
                TermButton("New Workflow", {
                    vm.newDraft(Payload.Workflow("Custom Automation", emptyList()))
                    vm.output = Output.QR
                    vm.tab = Tab.CREATE
                }, Modifier.weight(1f), Icons.Rounded.Add, primary = true)
                TermButton("Scan QR", { vm.tab = Tab.SCAN }, Modifier.weight(1f), Icons.Rounded.QrCodeScanner)
            }
            ButtonRow {
                TermButton("NFC Lab", { vm.tab = Tab.NFC }, Modifier.weight(1f), Icons.Rounded.Nfc)
                TermButton("Bind Rule", { vm.tab = Tab.RULES }, Modifier.weight(1f), Icons.Rounded.Rule)
                TermButton("Look", { vm.page = Page.APPEARANCE }, Modifier.weight(0.8f), Icons.Rounded.Palette)
            }
        }

        // Pinned / Favorite quick launch cards
        if (pinned.isNotEmpty()) {
            TermPanel(title = "Quick-Launch Cards") {
                pinned.forEach { card ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                            .clip(look.controlShape)
                            .border(1.dp, look.dim.copy(alpha = 0.3f), look.controlShape)
                            .clickable { vm.editCard(card) }
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(card.name, style = MaterialTheme.typography.titleSmall, color = look.accent)
                            Text("${card.payload.kind.title} · ${card.payload.summary()}", style = MaterialTheme.typography.bodySmall, color = look.dim)
                        }
                        if (card.payload is Payload.Workflow) {
                            TermChip("Run", false, {
                                vm.library.recordUse(card.id)
                                vm.taskRunner.runSteps(card.payload.steps, card.name, "MANUAL", card.name)
                                vm.toast("Running '${card.name}'")
                            })
                            Spacer(Modifier.width(6.dp))
                        }
                        TermChip("QR", false, {
                            val qr = Encoding.toQrText(card.payload, vm.taskCatalog)
                            if (qr.isNotBlank()) vm.fullscreen = qr to card.style
                        })
                    }
                }
            }
        }

        // Active runtime variables
        if (vars.isNotEmpty()) {
            TermPanel(title = "Live State Variables (${vars.size})") {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    vars.entries.take(10).forEach { (k, v) ->
                        StatusBadge("{{$k}} = $v", look.signal)
                    }
                }
            }
        }

        // 25+ Starter Templates
        TermPanel(
            title = "Automation Templates (${TemplateCatalog.all.size})",
            trailing = { Icon(Icons.Rounded.AutoAwesome, null, tint = look.signal, modifier = Modifier.size(18.dp)) },
        ) {
            Dim("Load any recipe into Studio to customize tasks, generate a styled QR code, or flash to an NFC tag.")
            Spacer(Modifier.height(8.dp))
            ChipStrip(templateCats, templateFilter, { it }, { templateFilter = it })
            Spacer(Modifier.height(8.dp))
            templates.forEach { tpl ->
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                        .clip(look.controlShape)
                        .background(look.bg.copy(alpha = 0.4f))
                        .border(1.dp, look.dim.copy(alpha = 0.35f), look.controlShape)
                        .padding(10.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(tpl.title, style = MaterialTheme.typography.titleSmall, color = look.accent)
                            Text(tpl.description, style = MaterialTheme.typography.bodySmall, color = look.dim)
                        }
                        StatusBadge(tpl.category, look.signal)
                    }
                    ButtonRow {
                        TermButton("Customize", {
                            vm.newDraft(tpl.payload, tpl.folder)
                            vm.draftName = tpl.title
                            vm.tab = Tab.CREATE
                        }, Modifier.weight(1f), Icons.Rounded.QrCode2)
                        if (tpl.payload is Payload.Workflow) {
                            TermButton("Test Run", {
                                vm.taskRunner.runSteps(tpl.payload.steps, tpl.title, "TEMPLATE", tpl.id)
                                vm.toast("Executed '${tpl.title}'")
                            }, Modifier.weight(1f), Icons.Rounded.PlayArrow, primary = true)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatTile(label: String, value: String, modifier: Modifier = Modifier) {
    val look = LocalLook.current
    Column(
        modifier
            .clip(look.controlShape)
            .background(look.bg.copy(alpha = 0.45f))
            .border(1.dp, look.dim.copy(alpha = 0.35f), look.controlShape)
            .padding(vertical = 8.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(value, style = MaterialTheme.typography.titleMedium, color = look.accent)
        Text(label.uppercase(), style = MaterialTheme.typography.labelSmall, color = look.dim)
    }
}
