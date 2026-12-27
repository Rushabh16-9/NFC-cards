package com.tapforge.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.nfcraft.feature.tasks.VariableStore
import com.tapforge.app.data.BackupManager
import com.tapforge.app.data.Encoding
import com.tapforge.app.data.FullBackupBundle
import com.tapforge.app.data.MatchMode
import com.tapforge.app.data.Payload
import com.tapforge.app.data.SavedItem
import com.tapforge.app.data.TriggerRule
import com.tapforge.app.data.TriggerSourceType
import com.tapforge.app.data.summary
import com.tapforge.app.qr.QrRenderer
import com.tapforge.app.qr.QrStyle
import com.tapforge.app.ui.theme.LocalLook
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.util.Date

private enum class VaultTab(val title: String) {
    CARDS("Cards"),
    RULES("Rules"),
    LOGS("Logs"),
    VARS("Vars & Backup"),
}

@Composable
fun LibraryRulesScreen(vm: MainViewModel) {
    var sub by remember { mutableStateOf(VaultTab.CARDS) }

    LaunchedEffect(vm.pendingRuleTarget) {
        if (vm.pendingRuleTarget != null) sub = VaultTab.RULES
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        TermPanel(title = "TapForge Vault & Automation Engine") {
            ChipGroup(VaultTab.entries, sub, { it.title }, { sub = it })
        }

        when (sub) {
            VaultTab.CARDS -> CardsSubScreen(vm)
            VaultTab.RULES -> RulesSubScreen(vm)
            VaultTab.LOGS -> LogsSubScreen(vm)
            VaultTab.VARS -> VarsAndBackupSubScreen(vm)
        }
    }
}

@Composable
private fun CardsSubScreen(vm: MainViewModel) {
    val context = LocalContext.current
    val look = LocalLook.current
    val scope = rememberCoroutineScope()
    val items by vm.library.items.collectAsState()
    var query by remember { mutableStateOf("") }
    var folderFilter by remember { mutableStateOf("All") }
    var showBatchQr by remember { mutableStateOf(false) }

    val folders = remember(items) { listOf("All") + vm.library.folders() }
    val filtered = remember(items, query, folderFilter) {
        items.filter { c ->
            (folderFilter == "All" || c.folder.equals(folderFilter, ignoreCase = true)) &&
                (query.isBlank() || c.name.contains(query, ignoreCase = true) || c.payload.summary().contains(query, ignoreCase = true))
        }
    }

    TermPanel(title = "Saved Cards (${filtered.size})") {
        TermField(query, { query = it }, "Search cards...")
        ChipStrip(folders, folderFilter, { it }, { folderFilter = it })
        ButtonRow {
            TermButton("Print A4 Sheet", {
                if (filtered.isEmpty()) { vm.toast("No cards to print"); return@TermButton }
                scope.launch {
                    val sheet = withContext(Dispatchers.Default) {
                        val entries = filtered.take(9).mapNotNull { c ->
                            val qr = Encoding.toQrText(c.payload, vm.taskCatalog)
                            if (qr.isBlank()) null
                            else runCatching { c.name to QrRenderer.render(qr, c.style, 560).bitmap }.getOrNull()
                        }
                        if (entries.isEmpty()) null else QrRenderer.renderPrintableSheet(entries)
                    }
                    if (sheet != null) context.shareBitmap("TapForge_Card_Sheet.png", sheet)
                    else vm.toast("Could not render printable sheet")
                }
            }, Modifier.weight(1f), Icons.Rounded.Print, enabled = filtered.isNotEmpty())
            TermButton("Batch QR", { showBatchQr = true }, Modifier.weight(1f), Icons.Rounded.QrCode2)
        }
    }

    if (filtered.isEmpty()) {
        TermPanel { Dim("No saved cards yet. Create a workflow or scan a code to save it here.") }
    } else {
        filtered.forEach { card ->
            TermPanel(
                title = card.name,
                trailing = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        StatusBadge(card.folder, look.signal)
                        IconButton({ vm.library.upsert(card.copy(favourite = !card.favourite)) }, Modifier.size(32.dp)) {
                            Icon(if (card.favourite) Icons.Rounded.Star else Icons.Rounded.StarBorder, null, tint = look.accent, modifier = Modifier.size(18.dp))
                        }
                    }
                },
            ) {
                Text("${card.payload.kind.title} · ${card.payload.summary()}", style = MaterialTheme.typography.bodySmall, color = look.ink)
                Dim("Used ${card.useCount} time(s)")
                ButtonRow {
                    if (card.payload is Payload.Workflow) {
                        TermButton("Run", {
                            vm.library.recordUse(card.id)
                            vm.taskRunner.runSteps(card.payload.steps, card.name, "MANUAL", card.name)
                        }, Modifier.weight(0.9f), Icons.Rounded.PlayArrow, primary = true)
                    }
                    TermButton("QR", {
                        val qr = Encoding.toQrText(card.payload, vm.taskCatalog)
                        if (qr.isNotBlank()) vm.fullscreen = qr to card.style
                    }, Modifier.weight(0.8f), Icons.Rounded.Fullscreen)
                    TermButton("Edit", { vm.editCard(card) }, Modifier.weight(0.8f), Icons.Rounded.Edit)
                }
                ButtonRow {
                    TermButton("Kiosk Mode", { vm.kioskCard = card }, Modifier.weight(1f), Icons.Rounded.Lock)
                    TermButton("Delete", { vm.library.delete(card.id) }, Modifier.weight(0.7f), Icons.Rounded.Delete, danger = true)
                }
            }
        }
    }

    if (showBatchQr) {
        BatchQrGeneratorDialog(
            onDismiss = { showBatchQr = false },
            onGenerateAll = { lines ->
                showBatchQr = false
                scope.launch {
                    val sheet = withContext(Dispatchers.Default) {
                        val entries = lines.take(9).mapIndexedNotNull { i, line ->
                            runCatching { "Card #${i + 1}" to QrRenderer.render(line, QrStyle(), 520).bitmap }.getOrNull()
                        }
                        if (entries.isEmpty()) null else QrRenderer.renderPrintableSheet(entries)
                    }
                    if (sheet != null) context.shareBitmap("TapForge_Batch_QRs.png", sheet)
                    else vm.toast("Enter valid lines to generate")
                }
            },
        )
    }
}

@Composable
private fun RulesSubScreen(vm: MainViewModel) {
    val look = LocalLook.current
    val rules by vm.rules.rules.collectAsState()
    val cards by vm.library.items.collectAsState()
    var showEditor by remember { mutableStateOf(false) }

    LaunchedEffect(vm.pendingRuleTarget) {
        if (vm.pendingRuleTarget != null) showEditor = true
    }

    TermPanel(title = "Smart Trigger Rules (${rules.size})") {
        Dim("Bind any NFC Tag UID (even read-only keycards!) or any normal QR/barcode string to automatically execute custom workflows, including A/B flip-flop toggling.")
        ButtonRow {
            TermButton("New Trigger Rule", { showEditor = true }, Modifier.weight(1f), Icons.Rounded.Add, primary = true)
        }
    }

    if (rules.isEmpty()) {
        TermPanel { Dim("No trigger rules configured. Tap 'New Trigger Rule' or scan a tag/QR and tap 'Bind Automation Rule'.") }
    } else {
        rules.forEach { rule ->
            TermPanel(
                title = rule.name,
                trailing = {
                    StyledSwitch(rule.enabled) { vm.rules.upsert(rule.copy(enabled = it)) }
                },
            ) {
                KvRow("Trigger", "${rule.sourceType.name} (${rule.matchMode.name})")
                KvRow("Pattern", rule.pattern)
                KvRow("Primary", "${rule.primarySteps.size} step(s)")
                if (rule.toggleMode && rule.alternateSteps.isNotEmpty()) {
                    KvRow("A/B Toggle", "Next: ${if (rule.nextUseAlternate) "B (${rule.alternateSteps.size})" else "A (${rule.primarySteps.size})"}")
                }
                KvRow("Stats", "Fired ${rule.triggerCount}x · Cooldown ${rule.cooldownSeconds}s · AutoRun=${rule.autoRun}")
                ButtonRow {
                    TermButton("Test Fire", {
                        val steps = vm.rules.consumeTrigger(rule.id, nowMillis = Long.MAX_VALUE) ?: rule.primarySteps
                        vm.taskRunner.runSteps(steps, rule.name, "RULE", rule.pattern)
                    }, Modifier.weight(1f), Icons.Rounded.PlayArrow, primary = true)
                    TermButton("Delete", { vm.rules.delete(rule.id) }, Modifier.weight(0.6f), Icons.Rounded.Delete, danger = true)
                }
            }
        }
    }

    if (showEditor) {
        CreateRuleDialog(
            initialSource = vm.pendingRuleTarget?.first ?: TriggerSourceType.NFC_UID,
            initialPattern = vm.pendingRuleTarget?.second ?: "",
            workflowCards = cards.filter { it.payload is Payload.Workflow },
            currentDraft = vm.payload as? Payload.Workflow,
            onDismiss = {
                vm.pendingRuleTarget = null
                showEditor = false
            },
            onSave = { newRule ->
                vm.rules.upsert(newRule)
                vm.pendingRuleTarget = null
                showEditor = false
                vm.toast("Saved rule '${newRule.name}'")
            },
        )
    }
}

@Composable
private fun CreateRuleDialog(
    initialSource: TriggerSourceType,
    initialPattern: String,
    workflowCards: List<SavedItem>,
    currentDraft: Payload.Workflow?,
    onDismiss: () -> Unit,
    onSave: (TriggerRule) -> Unit,
) {
    val look = LocalLook.current
    var name by remember { mutableStateOf("Rule ${initialPattern.take(12)}".trim()) }
    var source by remember { mutableStateOf(initialSource) }
    var mode by remember { mutableStateOf(MatchMode.EXACT) }
    var pattern by remember { mutableStateOf(initialPattern) }
    var autoRun by remember { mutableStateOf(true) }
    var toggleMode by remember { mutableStateOf(false) }
    var cooldown by remember { mutableIntStateOf(2) }

    val workflowOptions = remember(workflowCards, currentDraft) {
        buildList {
            if (currentDraft != null && currentDraft.steps.isNotEmpty()) {
                add("Studio Draft: ${currentDraft.title}" to currentDraft.steps)
            }
            workflowCards.forEach { c ->
                val wf = c.payload as Payload.Workflow
                if (wf.steps.isNotEmpty()) add(c.name to wf.steps)
            }
        }
    }
    var selectedPrimaryIdx by remember { mutableIntStateOf(0) }
    var selectedAltIdx by remember { mutableIntStateOf(0) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("NEW TRIGGER RULE", color = look.accent) },
        text = {
            Column(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                TermField(name, { name = it }, "Rule Name")
                SectionLabel("Trigger Source")
                ChipGroup(TriggerSourceType.entries, source, { it.name }, { source = it })
                ChipGroup(MatchMode.entries, mode, { it.name }, { mode = it })
                TermField(pattern, { pattern = it }, "NFC UID or QR Content Pattern", mono = true)

                SectionLabel("Action Workflow A")
                if (workflowOptions.isEmpty()) {
                    StatusLine(Status.WARN, "Create & save a Workflow Card in Studio first (or add tasks to current draft).")
                } else {
                    ChipStrip(workflowOptions.indices.toList(), selectedPrimaryIdx, { workflowOptions[it].first }, { selectedPrimaryIdx = it })
                }

                SwitchRow("A/B Flip-Flop Toggle", toggleMode, { toggleMode = it }, "Alternates between Workflow A and B each scan")
                if (toggleMode && workflowOptions.isNotEmpty()) {
                    SectionLabel("Alternate Workflow B")
                    ChipStrip(workflowOptions.indices.toList(), selectedAltIdx, { workflowOptions[it].first }, { selectedAltIdx = it })
                }
                SwitchRow("Auto-Run Immediately", autoRun, { autoRun = it })
                SliderRow("Cooldown", cooldown.toFloat(), 0f..60f, { cooldown = it.toInt() }, { "${it.toInt()}s" })
            }
        },
        confirmButton = {
            val ready = name.isNotBlank() && pattern.isNotBlank() && workflowOptions.isNotEmpty()
            TextButton(
                enabled = ready,
                onClick = {
                    val primary = workflowOptions[selectedPrimaryIdx].second
                    val alt = if (toggleMode) workflowOptions[selectedAltIdx].second else emptyList()
                    onSave(
                        TriggerRule(
                            name = name.trim(),
                            sourceType = source,
                            matchMode = mode,
                            pattern = pattern.trim(),
                            primarySteps = primary,
                            alternateSteps = alt,
                            toggleMode = toggleMode,
                            autoRun = autoRun,
                            cooldownSeconds = cooldown,
                        ),
                    )
                },
            ) { Text("SAVE RULE", color = look.accent) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("CANCEL", color = look.dim) } },
    )
}

@Composable
private fun LogsSubScreen(vm: MainViewModel) {
    val context = LocalContext.current
    val look = LocalLook.current
    val logs by vm.logs.logs.collectAsState()

    TermPanel(title = "Execution Audit Log (${logs.size})") {
        ButtonRow {
            TermButton("Export CSV", { context.shareText("tapforge_audit_log.csv", "text/csv", vm.logs.exportCsv()) }, Modifier.weight(1f), Icons.Rounded.Share, enabled = logs.isNotEmpty())
            TermButton("Clear Logs", { vm.logs.clear() }, Modifier.weight(0.7f), Icons.Rounded.Delete, danger = true, enabled = logs.isNotEmpty())
        }
    }

    if (logs.isEmpty()) {
        TermPanel { Dim("No automations executed yet.") }
    } else {
        logs.take(50).forEach { entry ->
            TermPanel(
                title = "${entry.triggerChannel} · ${entry.workflowName}",
                trailing = { StatusBadge(if (entry.success) "PASS" else "FAIL", if (entry.success) look.ok else look.fail) },
            ) {
                Dim("${DateFormat.getDateTimeInstance().format(Date(entry.timestamp))} · Target: ${entry.triggerTarget}")
                StatusLine(if (entry.success) Status.OK else Status.FAIL, entry.summary)
                if (entry.steps.isNotEmpty()) {
                    Fold("Step Trace (${entry.steps.size})") {
                        entry.steps.forEachIndexed { idx, s ->
                            Dim("  #${idx + 1} [${s.status}] ${s.label} — ${s.detail} (${s.durationMs}ms)")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VarsAndBackupSubScreen(vm: MainViewModel) {
    val context = LocalContext.current
    val look = LocalLook.current
    var vars by remember { mutableStateOf(VariableStore.getAll(context)) }
    val notes = remember(vars) { VariableStore.getNotes(context) }
    var newKey by remember { mutableStateOf("") }
    var newVal by remember { mutableStateOf("") }
    var backupPass by remember { mutableStateOf("") }
    var restoreText by remember { mutableStateOf("") }
    var showRestore by remember { mutableStateOf(false) }

    TermPanel(title = "Persistent State Variables (${vars.size})") {
        vars.forEach { (k, v) ->
            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("{{$k}}", style = MaterialTheme.typography.labelMedium, color = look.accent, modifier = Modifier.width(120.dp))
                Text(v, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                IconButton({
                    VariableStore.delete(context, k)
                    vars = VariableStore.getAll(context)
                }, Modifier.size(28.dp)) { Icon(Icons.Rounded.Delete, "Delete", tint = look.fail, modifier = Modifier.size(16.dp)) }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TermField(newKey, { newKey = it }, "Var Name", Modifier.weight(1f))
            TermField(newVal, { newVal = it }, "Value", Modifier.weight(1f))
        }
        ButtonRow {
            TermButton("Set Variable", {
                if (newKey.isNotBlank()) {
                    VariableStore.set(context, newKey, newVal)
                    vars = VariableStore.getAll(context)
                    newKey = ""; newVal = ""
                }
            }, Modifier.weight(1f), Icons.Rounded.Add, primary = true)
        }
    }

    if (notes.isNotEmpty()) {
        TermPanel(title = "Automation Notes Vault (${notes.size})") {
            notes.take(15).forEach { n ->
                KvRow(n.tag, n.text)
            }
        }
    }

    TermPanel(title = "Full Encrypted Backup & Restore") {
        Dim("Exports all Cards, Trigger Rules, Variables & Theme Config. Add a passphrase for AES-256-GCM encryption.")
        TermField(backupPass, { backupPass = it }, "Encryption Passphrase (optional)", password = true)
        ButtonRow {
            TermButton("Export Backup", {
                val bundle = FullBackupBundle(
                    cards = vm.library.items.value,
                    rules = vm.rules.rules.value,
                    variables = VariableStore.getAll(context),
                    theme = vm.themes.config.value,
                )
                val out = if (backupPass.length >= 4) BackupManager.exportEncrypted(bundle, backupPass) else BackupManager.exportPlain(bundle)
                val ext = if (backupPass.length >= 4) "tfbackup" else "json"
                context.shareText("tapforge_backup.$ext", "text/plain", out)
            }, Modifier.weight(1f), Icons.Rounded.Share, primary = true)
            TermButton("Restore", { showRestore = true }, Modifier.weight(1f), Icons.Rounded.Restore)
        }
    }

    if (showRestore) {
        AlertDialog(
            onDismissRequest = { showRestore = false },
            title = { Text("RESTORE BACKUP", color = look.accent) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    TermField(restoreText, { restoreText = it }, "Paste backup JSON or TAPFORGE_AESGCM_V1", singleLine = false, minLines = 4)
                    TermField(backupPass, { backupPass = it }, "Passphrase (if encrypted)", password = true)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    runCatching { BackupManager.importAny(restoreText, backupPass) }
                        .onSuccess { b ->
                            vm.library.replaceAll(b.cards)
                            vm.rules.replaceAll(b.rules)
                            b.variables.forEach { (k, v) -> VariableStore.set(context, k, v) }
                            vm.themes.replace(b.theme)
                            vars = VariableStore.getAll(context)
                            showRestore = false
                            vm.toast("Restored ${b.cards.size} cards & ${b.rules.size} rules")
                        }
                        .onFailure { vm.toast("Restore failed: ${it.message}") }
                }) { Text("RESTORE", color = look.accent) }
            },
            dismissButton = { TextButton(onClick = { showRestore = false }) { Text("CANCEL", color = look.dim) } },
        )
    }
}

@Composable
private fun BatchQrGeneratorDialog(onDismiss: () -> Unit, onGenerateAll: (List<String>) -> Unit) {
    val look = LocalLook.current
    var linesText by remember { mutableStateOf("https://tapforge.dev/desk\nhttps://tapforge.dev/room1\nWIFI:T:WPA;S:Office;P:Secret123;;") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("BATCH QR GENERATOR", color = look.accent) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Dim("Enter up to 9 payloads (one per line) to export as a printable A4 sheet:")
                TermField(linesText, { linesText = it }, "Payloads (1 per line)", singleLine = false, minLines = 5)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val list = linesText.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
                onGenerateAll(list)
            }) { Text("EXPORT SHEET", color = look.accent) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("CANCEL", color = look.dim) } },
    )
}
