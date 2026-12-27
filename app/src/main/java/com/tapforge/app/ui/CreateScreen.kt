package com.tapforge.app.ui

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.Nfc
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.nfcraft.core.model.TaskCategory
import com.nfcraft.core.model.TaskDescriptor
import com.nfcraft.core.model.TaskParamType
import com.nfcraft.core.model.TaskResult
import com.nfcraft.feature.tasks.TaskCatalog
import com.tapforge.app.data.Encoding
import com.tapforge.app.data.Payload
import com.tapforge.app.data.PayloadKind
import com.tapforge.app.data.WifiSecurity
import com.tapforge.app.data.WorkflowStep
import com.tapforge.app.data.problem
import com.tapforge.app.flipper.FlipperLink
import com.tapforge.app.flipper.FlipperNfcFile
import com.tapforge.app.flipper.UltralightType
import com.tapforge.app.nfc.NfcMode
import com.tapforge.app.nfc.hexToBytes
import com.tapforge.app.nfc.toHex
import com.tapforge.app.qr.Badge
import com.tapforge.app.qr.CardFrame
import com.tapforge.app.qr.Ec
import com.tapforge.app.qr.EyeShape
import com.tapforge.app.qr.Gradient
import com.tapforge.app.qr.ModuleShape
import com.tapforge.app.qr.QrRenderer
import com.tapforge.app.tasks.TaskRunController
import com.tapforge.app.ui.theme.LocalLook
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

@Composable
fun CreateScreen(vm: MainViewModel) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        TermPanel(title = if (vm.editingId != null) "Editing: ${vm.draftTitle()}" else "1. Card Payload & Automation") {
            PayloadEditor(vm, vm.payload, onChange = { vm.payload = it }, onKind = { vm.payload = it.blank() })
            vm.payload.problem()?.let { StatusLine(Status.INFO, it) }
        }

        TermPanel(title = "2. Emit Target") {
            ChipGroup(Output.entries, vm.output, { it.title }, { vm.output = it })
        }

        when (vm.output) {
            Output.QR -> QrOutputPanel(vm)
            Output.NFC -> NfcOutputPanel(vm)
            Output.FLIPPER -> FlipperOutputPanel(vm)
        }

        WireInspectorFold(vm)

        TermPanel(title = "3. Save Card to Vault") {
            TermField(vm.draftName, { vm.draftName = it }, "Card Name", supporting = "Used in Vault, Widgets & Printable Sheets")
            TermField(vm.draftFolder, { vm.draftFolder = it }, "Folder / Category")
            ButtonRow {
                TermButton(
                    if (vm.editingId != null) "Update Card" else "Save to Vault",
                    vm::saveDraft,
                    Modifier.weight(1f),
                    Icons.Rounded.Bookmark,
                    primary = true,
                )
                if (vm.editingId != null) {
                    TermButton("New Draft", { vm.newDraft(vm.payload.kind.blank()) }, Modifier.weight(0.65f))
                }
            }
        }
    }
}

@Composable
private fun PayloadEditor(vm: MainViewModel, p: Payload, onChange: (Payload) -> Unit, onKind: (PayloadKind) -> Unit) {
    ChipStrip(PayloadKind.entries, p.kind, { it.title }, onKind)
    Spacer(Modifier.height(8.dp))
    when (p) {
        is Payload.Workflow -> WorkflowBuilderPanel(vm, p, onChange)
        is Payload.Text -> TermField(p.text, { onChange(p.copy(text = it)) }, "Text", singleLine = false, minLines = 3)
        is Payload.Url -> TermField(p.url, { onChange(p.copy(url = it)) }, "URL", keyboard = KeyboardType.Uri, mono = true)
        is Payload.Wifi -> {
            TermField(p.ssid, { onChange(p.copy(ssid = it)) }, "Network SSID")
            ChipGroup(WifiSecurity.entries, p.security, { it.title }, { onChange(p.copy(security = it)) }, Modifier.padding(vertical = 6.dp))
            if (p.security != WifiSecurity.OPEN) TermField(p.password, { onChange(p.copy(password = it)) }, "Password", mono = true)
            SwitchRow("Hidden network", p.hidden, { onChange(p.copy(hidden = it)) })
        }
        is Payload.Contact -> {
            TermField(p.name, { onChange(p.copy(name = it)) }, "Full Name")
            TermField(p.phone, { onChange(p.copy(phone = it)) }, "Phone", keyboard = KeyboardType.Phone)
            TermField(p.email, { onChange(p.copy(email = it)) }, "Email", keyboard = KeyboardType.Email)
            TermField(p.org, { onChange(p.copy(org = it)) }, "Organization")
            TermField(p.url, { onChange(p.copy(url = it)) }, "Website", keyboard = KeyboardType.Uri)
        }
        is Payload.Email -> {
            TermField(p.to, { onChange(p.copy(to = it)) }, "To Email", keyboard = KeyboardType.Email)
            TermField(p.subject, { onChange(p.copy(subject = it)) }, "Subject")
            TermField(p.body, { onChange(p.copy(body = it)) }, "Body", singleLine = false, minLines = 2)
        }
        is Payload.Sms -> {
            TermField(p.number, { onChange(p.copy(number = it)) }, "Number", keyboard = KeyboardType.Phone)
            TermField(p.message, { onChange(p.copy(message = it)) }, "Message", singleLine = false, minLines = 2)
        }
        is Payload.Phone -> TermField(p.number, { onChange(p.copy(number = it)) }, "Phone Number", keyboard = KeyboardType.Phone)
        is Payload.Geo -> {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TermField(p.lat, { onChange(p.copy(lat = it)) }, "Latitude", Modifier.weight(1f), keyboard = KeyboardType.Decimal, mono = true)
                TermField(p.lon, { onChange(p.copy(lon = it)) }, "Longitude", Modifier.weight(1f), keyboard = KeyboardType.Decimal, mono = true)
            }
            TermField(p.label, { onChange(p.copy(label = it)) }, "Label (optional)")
        }
        is Payload.App -> TermField(p.packageName, { onChange(p.copy(packageName = it.trim())) }, "Package Name", mono = true, supporting = "e.g. com.spotify.music")
        is Payload.CalendarEvent -> {
            TermField(p.title, { onChange(p.copy(title = it)) }, "Event Title")
            TermField(p.location, { onChange(p.copy(location = it)) }, "Location")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TermField(p.startIso, { onChange(p.copy(startIso = it)) }, "Start (YYYYMMDDTHHMMSS)", Modifier.weight(1f), mono = true)
                TermField(p.endIso, { onChange(p.copy(endIso = it)) }, "End", Modifier.weight(1f), mono = true)
            }
            TermField(p.description, { onChange(p.copy(description = it)) }, "Description")
        }
        is Payload.MeCard -> {
            TermField(p.name, { onChange(p.copy(name = it)) }, "Name")
            TermField(p.phone, { onChange(p.copy(phone = it)) }, "Phone", keyboard = KeyboardType.Phone)
            TermField(p.email, { onChange(p.copy(email = it)) }, "Email", keyboard = KeyboardType.Email)
            TermField(p.url, { onChange(p.copy(url = it)) }, "URL", keyboard = KeyboardType.Uri)
        }
        is Payload.PaymentUri -> {
            TermField(p.scheme, { onChange(p.copy(scheme = it)) }, "Scheme (upi://pay, bitcoin, ethereum)", mono = true)
            TermField(p.address, { onChange(p.copy(address = it)) }, "Address / UPI ID", mono = true)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TermField(p.name, { onChange(p.copy(name = it)) }, "Payee Name", Modifier.weight(1f))
                TermField(p.amount, { onChange(p.copy(amount = it)) }, "Amount", Modifier.weight(0.7f), keyboard = KeyboardType.Decimal)
            }
            TermField(p.note, { onChange(p.copy(note = it)) }, "Note")
        }
        is Payload.Bookmark -> {
            TermField(p.title, { onChange(p.copy(title = it)) }, "Bookmark Title")
            TermField(p.url, { onChange(p.copy(url = it)) }, "URL", keyboard = KeyboardType.Uri, mono = true)
        }
        is Payload.BluetoothUri -> {
            TermField(p.macAddress, { onChange(p.copy(macAddress = it.uppercase())) }, "MAC Address", mono = true, supporting = "AA:BB:CC:DD:EE:FF")
            TermField(p.deviceName, { onChange(p.copy(deviceName = it)) }, "Device Name (optional)")
        }
        is Payload.MarkdownNote -> {
            TermField(p.heading, { onChange(p.copy(heading = it)) }, "Note Heading")
            TermField(p.body, { onChange(p.copy(body = it)) }, "Markdown Body", singleLine = false, minLines = 3)
        }
    }
}

@Composable
private fun WorkflowBuilderPanel(vm: MainViewModel, wf: Payload.Workflow, onChange: (Payload.Workflow) -> Unit) {
    val look = LocalLook.current
    var showTaskPicker by remember { mutableStateOf(false) }
    var editingStepIdx by remember { mutableStateOf<Int?>(null) }
    val runState by vm.taskRunner.state.collectAsState()

    TermField(wf.title, { onChange(wf.copy(title = it)) }, "Automation Title")

    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("WORKFLOW STEPS (${wf.steps.size})", style = MaterialTheme.typography.labelMedium, color = look.signal, modifier = Modifier.weight(1f))
        StatusBadge("${vm.taskCatalog.size} AVAILABLE", look.accent)
    }

    if (wf.steps.isEmpty()) {
        StatusLine(Status.INFO, "No tasks yet. Tap 'Add Task' to pick from ${vm.taskCatalog.size} actions across 11 categories.")
    } else {
        wf.steps.forEachIndexed { idx, step ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = 3.dp)
                    .clip(look.controlShape)
                    .background(look.bg.copy(alpha = 0.4f))
                    .border(1.dp, if (step.dangerous) look.fail.copy(alpha = 0.6f) else look.dim.copy(alpha = 0.35f), look.controlShape)
                    .clickable { editingStepIdx = idx }
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("${idx + 1}.", style = MaterialTheme.typography.labelMedium, color = look.accent, modifier = Modifier.width(24.dp))
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (step.dangerous) Icon(Icons.Rounded.Warning, null, tint = look.fail, modifier = Modifier.size(14.dp))
                        Text(step.label, style = MaterialTheme.typography.titleSmall)
                    }
                    val argSummary = if (step.args.isEmpty()) step.mimeType else "${step.mimeType} · ${step.args.joinToString(", ")}"
                    Text(argSummary, style = MaterialTheme.typography.bodySmall, color = look.dim, maxLines = 2)
                }
                if (idx > 0) {
                    IconButton({
                        val next = wf.steps.toMutableList()
                        val item = next.removeAt(idx)
                        next.add(idx - 1, item)
                        onChange(wf.copy(steps = next))
                    }, Modifier.size(30.dp)) { Icon(Icons.Rounded.ArrowUpward, "Move up", tint = look.dim, modifier = Modifier.size(16.dp)) }
                }
                if (idx < wf.steps.lastIndex) {
                    IconButton({
                        val next = wf.steps.toMutableList()
                        val item = next.removeAt(idx)
                        next.add(idx + 1, item)
                        onChange(wf.copy(steps = next))
                    }, Modifier.size(30.dp)) { Icon(Icons.Rounded.ArrowDownward, "Move down", tint = look.dim, modifier = Modifier.size(16.dp)) }
                }
                IconButton({
                    val next = wf.steps.toMutableList().apply { removeAt(idx) }
                    onChange(wf.copy(steps = next))
                }, Modifier.size(30.dp)) { Icon(Icons.Rounded.Delete, "Delete", tint = look.fail, modifier = Modifier.size(16.dp)) }
            }
        }
    }

    ButtonRow {
        TermButton("Add Task", { showTaskPicker = true }, Modifier.weight(1f), Icons.Rounded.Add, primary = true)
        TermButton("Dry-Run", {
            val recs = vm.taskRunner.toTaskRecords(wf.steps)
            vm.runWorkflowSteps(recs, wf.title, dryRun = true)
        }, Modifier.weight(0.8f), Icons.Rounded.Science, enabled = wf.steps.isNotEmpty())
        TermButton("Run Now", {
            val recs = vm.taskRunner.toTaskRecords(wf.steps)
            vm.runWorkflowSteps(recs, wf.title, dryRun = false)
        }, Modifier.weight(0.8f), Icons.Rounded.PlayArrow, enabled = wf.steps.isNotEmpty())
    }

    when (val r = runState) {
        TaskRunController.RunState.Idle -> Unit
        is TaskRunController.RunState.Running -> StatusLine(Status.INFO, if (r.dryRun) "Simulating ${r.count} task(s)..." else "Running ${r.count} task(s)...")
        is TaskRunController.RunState.Finished -> {
            val ok = r.result == TaskResult.Success
            val prefix = if (r.dryRun) "DRY-RUN" else "EXEC"
            StatusLine(if (ok) Status.OK else Status.FAIL, "$prefix: ${r.traces.size} trace step(s) — ${r.result}")
            r.traces.take(6).forEach { tr ->
                Dim("  #${tr.stepIndex + 1} [${tr.status}] ${tr.label}: ${tr.detail} (${tr.durationMs}ms)")
            }
        }
    }

    if (showTaskPicker) {
        TaskCatalogDialog(
            catalog = vm.taskCatalog,
            onDismiss = { showTaskPicker = false },
            onPick = { desc ->
                showTaskPicker = false
                val defaultArgs = desc.params.map { if (it.type == TaskParamType.BOOLEAN) "false" else "" }.dropLastWhile { it.isEmpty() }
                val step = WorkflowStep(desc.mimeType, desc.label, defaultArgs, desc.dangerous)
                val next = wf.steps + step
                onChange(wf.copy(steps = next))
                if (desc.params.isNotEmpty()) editingStepIdx = next.lastIndex
            },
        )
    }

    editingStepIdx?.let { idx ->
        val step = wf.steps.getOrNull(idx)
        val desc = step?.let { s -> vm.taskCatalog.firstOrNull { it.mimeType == s.mimeType } }
        if (step != null && desc != null) {
            EditStepParamsDialog(
                descriptor = desc,
                currentArgs = step.args,
                onDismiss = { editingStepIdx = null },
                onSave = { newArgs ->
                    val next = wf.steps.toMutableList()
                    next[idx] = step.copy(args = newArgs)
                    onChange(wf.copy(steps = next))
                    editingStepIdx = null
                },
            )
        } else {
            editingStepIdx = null
        }
    }
}

@Composable
private fun TaskCatalogDialog(
    catalog: List<TaskDescriptor>,
    onDismiss: () -> Unit,
    onPick: (TaskDescriptor) -> Unit,
) {
    val look = LocalLook.current
    var query by remember { mutableStateOf("") }
    var cat by remember { mutableStateOf<TaskCategory?>(null) }
    val filtered = remember(query, cat, catalog) {
        catalog.filter { d ->
            (cat == null || d.category == cat) &&
                (query.isBlank() || d.label.contains(query, ignoreCase = true) || d.mimeType.contains(query, ignoreCase = true))
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("TASK CATALOG (${catalog.size})", color = look.accent) },
        text = {
            Column(Modifier.fillMaxWidth().heightIn(max = 460.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                TermField(query, { query = it }, "Search tasks (e.g. wifi, webhook, tts)")
                ChipStrip(listOf<TaskCategory?>(null) + TaskCategory.entries, cat, { it?.label ?: "All" }, { cat = it })
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    filtered.take(80).forEach { desc ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(look.controlShape)
                                .border(1.dp, look.dim.copy(alpha = 0.3f), look.controlShape)
                                .clickable { onPick(desc) }
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(desc.label, style = MaterialTheme.typography.titleSmall)
                                Text("${desc.category.label} · ${desc.mimeType}", style = MaterialTheme.typography.bodySmall, color = look.dim)
                            }
                            if (desc.dangerous) StatusBadge("PRIV", look.fail)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("CLOSE", color = look.dim) } },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EditStepParamsDialog(
    descriptor: TaskDescriptor,
    currentArgs: List<String>,
    onDismiss: () -> Unit,
    onSave: (List<String>) -> Unit,
) {
    val look = LocalLook.current
    val values = remember(descriptor, currentArgs) {
        mutableStateListOf<String>().apply {
            descriptor.params.forEachIndexed { idx, param ->
                add(currentArgs.getOrElse(idx) { if (param.type == TaskParamType.BOOLEAN) "false" else "" })
            }
        }
    }
    var activeField by remember { mutableIntStateOf(0) }
    val quickVars = listOf("{{uid}}", "{{qr_text}}", "{{date}}", "{{time}}", "{{battery}}", "{{counter}}")

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(descriptor.label.uppercase(), color = look.accent) },
        text = {
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("${descriptor.category.label} · ${descriptor.mimeType}", style = MaterialTheme.typography.labelSmall, color = look.dim)
                if (descriptor.params.isEmpty()) {
                    Dim("This task takes no parameters.")
                } else {
                    descriptor.params.forEachIndexed { idx, param ->
                        if (param.type == TaskParamType.BOOLEAN) {
                            SwitchRow(param.name, values[idx] == "true", { values[idx] = it.toString() })
                        } else {
                            TermField(
                                value = values[idx],
                                onValueChange = { values[idx] = it; activeField = idx },
                                label = "${param.name}${if (param.optional) " (optional)" else ""}",
                                keyboard = if (param.type == TaskParamType.NUMBER) KeyboardType.Decimal else KeyboardType.Text,
                            )
                        }
                    }
                    SectionLabel("Insert Dynamic Variable")
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        quickVars.forEach { v ->
                            TermChip(v, false, {
                                if (activeField in values.indices && descriptor.params[activeField].type != TaskParamType.BOOLEAN) {
                                    values[activeField] = values[activeField] + v
                                }
                            })
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onSave(values.toList().dropLastWhile { it.isEmpty() })
            }) { Text("SAVE STEP", color = look.accent) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("CANCEL", color = look.dim) } },
    )
}

@Composable
private fun QrOutputPanel(vm: MainViewModel) {
    val context = LocalContext.current
    val look = LocalLook.current
    val scope = rememberCoroutineScope()
    val text = remember(vm.payload) { if (vm.payload.problem() == null) Encoding.toQrText(vm.payload, vm.taskCatalog) else "" }
    val health = rememberQr(text, vm.style)
    var exportSize by rememberSaveable { mutableIntStateOf(1024) }

    val pickBadge = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val savedPath = withContext(Dispatchers.IO) {
                val bmp = context.contentResolver.openInputStream(uri)?.use { android.graphics.BitmapFactory.decodeStream(it) } ?: return@withContext null
                val dir = File(context.filesDir, "badges").apply { mkdirs() }
                val f = File(dir, "badge_${UUID.randomUUID()}.png")
                f.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 95, it) }
                f.absolutePath
            }
            if (savedPath != null) vm.style = vm.style.copy(badge = Badge.IMAGE, badgeImage = savedPath)
        }
    }

    fun export(action: (Bitmap) -> Unit) {
        if (text.isEmpty()) { vm.toast(vm.payload.problem() ?: "Nothing to render"); return }
        scope.launch {
            val bmp = withContext(Dispatchers.Default) { runCatching { QrRenderer.render(text, vm.style, exportSize).bitmap }.getOrNull() }
            if (bmp == null) vm.toast("Payload too large for QR code") else action(bmp)
        }
    }

    LaunchedEffect(health) { vm.liveQr = health }
    DisposableEffect(Unit) { onDispose { vm.previewOffscreen = false; vm.styleVisible = false } }

    TermPanel(title = "QR Code Studio") {
        QrPreview(
            health,
            Modifier.onGloballyPositioned { c ->
                vm.previewOffscreen = c.boundsInWindow().height < 40f
            },
            onClick = { if (text.isNotEmpty()) vm.fullscreen = text to vm.style },
        )
        ButtonRow {
            TermButton("Fullscreen", { if (text.isNotEmpty()) vm.fullscreen = text to vm.style }, Modifier.weight(1f), Icons.Rounded.Fullscreen, enabled = text.isNotEmpty())
            TermButton("Save PNG", {
                export { bmp ->
                    val ok = context.savePngToPictures("TapForge_${vm.draftTitle().take(20)}.png", bmp)
                    vm.toast(if (ok) "Saved to Pictures/TapForge" else "Could not save image")
                }
            }, Modifier.weight(1f), Icons.Rounded.Download, enabled = text.isNotEmpty())
        }
        ButtonRow {
            TermButton("Share PNG", { export { bmp -> context.shareBitmap("TapForge_QR.png", bmp) } }, Modifier.weight(1f), Icons.Rounded.Share, enabled = text.isNotEmpty())
            TermButton("Export SVG", {
                if (text.isNotEmpty()) {
                    val svg = QrRenderer.renderSvg(text, vm.style, 512)
                    context.shareText("TapForge_QR.svg", "image/svg+xml", svg)
                }
            }, Modifier.weight(1f), Icons.Rounded.ContentCopy, enabled = text.isNotEmpty())
        }

        Fold("QR Appearance & Card Frame", initiallyOpen = false) {
            SectionLabel("Module Shape (10 Styles)")
            ChipStrip(ModuleShape.entries, vm.style.modules, { it.title }, { vm.style = vm.style.copy(modules = it) })
            SliderRow("Module Scale", vm.style.moduleScale, 0.6f..1f, { vm.style = vm.style.copy(moduleScale = it) })

            SectionLabel("Finder Eyes (7 Styles)")
            ChipStrip(EyeShape.entries, vm.style.eyes, { it.title }, { vm.style = vm.style.copy(eyes = it) })

            SectionLabel("Card Frame Template (6 Styles)")
            ChipStrip(CardFrame.entries, vm.style.frame, { it.title }, { vm.style = vm.style.copy(frame = it) })
            if (vm.style.frame != CardFrame.NONE) {
                TermField(vm.style.frameCaption, { vm.style = vm.style.copy(frameCaption = it) }, "Frame Caption")
                TermField(vm.style.frameSubcaption, { vm.style = vm.style.copy(frameSubcaption = it) }, "Frame Subtitle")
            }

            SectionLabel("Colours & Gradient")
            ColorSwatchRow("Foreground", vm.style.fg) { vm.style = vm.style.copy(fg = it) }
            ChipGroup(Gradient.entries, vm.style.gradient, { it.title }, { vm.style = vm.style.copy(gradient = it) })
            if (vm.style.gradient != Gradient.NONE) {
                ColorSwatchRow("Gradient End", vm.style.fg2) { vm.style = vm.style.copy(fg2 = it) }
            }
            SwitchRow("Transparent Background", vm.style.transparentBg, { vm.style = vm.style.copy(transparentBg = it) })
            if (!vm.style.transparentBg) {
                ColorSwatchRow("Background", vm.style.bg) { vm.style = vm.style.copy(bg = it) }
            }
            ButtonRow {
                TermButton("Match App Theme", {
                    vm.style = vm.style.copy(fg = look.accent.toArgb().toLong() or 0xFF000000L, fg2 = look.signal.toArgb().toLong() or 0xFF000000L, bg = if (look.dark) 0xFF0A0F1FL else 0xFFFFFFFFL)
                }, Modifier.weight(1f))
            }

            SectionLabel("Center Badge & Error Correction")
            ChipGroup(Badge.entries, vm.style.badge, { it.title }, {
                if (it == Badge.IMAGE && vm.style.badgeImage == null) {
                    pickBadge.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                } else {
                    vm.style = vm.style.copy(badge = it)
                }
            })
            if (vm.style.badge == Badge.TEXT) {
                TermField(vm.style.badgeText, { vm.style = vm.style.copy(badgeText = it.take(6)) }, "Badge Text (max 6 chars)")
            }
            if (vm.style.badge != Badge.NONE) {
                SliderRow("Badge Size", vm.style.badgeSize, 0.12f..0.30f, { vm.style = vm.style.copy(badgeSize = it) })
            }
            ChipGroup(Ec.entries, vm.style.ec, { it.title }, { vm.style = vm.style.copy(ec = it) })
            SliderRow("Quiet Zone", vm.style.quietZone.toFloat(), 0f..8f, { vm.style = vm.style.copy(quietZone = it.toInt()) }, { "${it.toInt()} mod" }, steps = 7)
            ChipGroup(listOf(512, 1024, 2048, 4096), exportSize, { "${it}px" }, { exportSize = it })
        }
    }
}

@Composable
private fun NfcOutputPanel(vm: MainViewModel) {
    val look = LocalLook.current
    val ready = vm.payload.problem() == null
    val msg = remember(vm.payload, vm.launchApp) { if (ready) vm.ndefFor(vm.payload) else null }
    val bytes = msg?.toByteArray()?.size ?: 0
    val fitChip = when {
        bytes == 0 -> "—"
        bytes <= 137 -> "Fits NTAG213 (144B)"
        bytes <= 492 -> "Fits NTAG215 (504B)"
        bytes <= 868 -> "Fits NTAG216 (888B)"
        else -> "Exceeds NTAG216 ($bytes B) — use QR or Type-4 HCE"
    }

    TermPanel(title = "NFC Tag Writer & Virtual Tag") {
        KvRow("NDEF Size", "$bytes bytes")
        KvRow("Tag Fit", fitChip)
        TermField(vm.launchApp, { vm.launchApp = it }, "Also Open App (AAR, optional)", mono = true, supporting = "Android Application Record package name")
        SwitchRow("Lock Tag Permanently", vm.lockOnWrite, { vm.lockOnWrite = it }, "Makes tag read-only after writing (irreversible)")
        SliderRow("Batch Multi-Tag Count", vm.batchWriteCount.toFloat(), 1f..20f, { vm.batchWriteCount = it.toInt() }, { "${it.toInt()} tag(s)" }, steps = 18)

        ButtonRow {
            TermButton("Write NFC Tag", { vm.armWrite() }, Modifier.weight(1f), Icons.Rounded.Nfc, primary = true, enabled = ready)
            TermButton("Be the Tag (HCE)", { vm.emulate() }, Modifier.weight(1f), Icons.Rounded.Smartphone, enabled = ready)
        }
    }
}

@Composable
private fun FlipperOutputPanel(vm: MainViewModel) {
    val context = LocalContext.current
    val flipperState by FlipperLink.state.collectAsState()
    val ready = vm.payload.problem() == null
    val msg = remember(vm.payload, vm.launchApp) { if (ready) vm.ndefFor(vm.payload) else null }
    val smallest = msg?.let { FlipperNfcFile.smallestFit(it) }
    val chip = vm.flipperChip ?: smallest ?: UltralightType.NTAG215
    var uidHex by remember(vm.flipperUid) { mutableStateOf(vm.flipperUid.toHex(" ")) }

    TermPanel(title = "Flipper Zero .nfc Export") {
        ChipGroup(listOf<UltralightType?>(null) + FlipperNfcFile.ntags, vm.flipperChip, { it?.flipperName ?: "Auto (${smallest?.flipperName ?: "NTAG215"})" }, { vm.flipperChip = it })
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TermField(uidHex, {
                uidHex = it
                it.hexToBytes()?.takeIf { b -> b.size == 7 }?.let { valid -> vm.flipperUid = valid }
            }, "7-Byte UID", mono = true, modifier = Modifier.weight(1f))
            TermButton("Rand", { vm.flipperUid = FlipperNfcFile.randomUid() }, icon = Icons.Rounded.Casino)
        }
        val nfcText = remember(msg, chip, vm.flipperUid) {
            msg?.let { runCatching { FlipperNfcFile.fromNdef(it, chip, vm.flipperUid) }.getOrNull() }
        }
        if (nfcText == null && ready) {
            StatusLine(Status.WARN, "Payload too large for ${chip.flipperName}")
        }
        ButtonRow {
            TermButton(
                if (flipperState is com.tapforge.app.flipper.FlipperState.Ready) "Send to Flipper" else "Flipper Offline",
                {
                    if (nfcText != null) {
                        val name = FlipperNfcFile.safeName(vm.draftTitle()) + ".nfc"
                        vm.sendToFlipper(name, nfcText)
                    }
                },
                Modifier.weight(1f),
                Icons.AutoMirrored.Rounded.Send,
                primary = true,
                enabled = nfcText != null && vm.flipperProgress == null,
            )
            TermButton("Share .nfc", {
                if (nfcText != null) {
                    val name = FlipperNfcFile.safeName(vm.draftTitle()) + ".nfc"
                    context.shareText(name, "application/octet-stream", nfcText)
                }
            }, Modifier.weight(1f), Icons.Rounded.Share, enabled = nfcText != null)
        }
        vm.flipperProgress?.let { StyledProgress(it) }
    }
}

@Composable
private fun WireInspectorFold(vm: MainViewModel) {
    val look = LocalLook.current
    val ready = vm.payload.problem() == null
    if (!ready) return
    val qrText = remember(vm.payload) { Encoding.toQrText(vm.payload, vm.taskCatalog) }
    val ndef = remember(vm.payload, vm.launchApp) { vm.ndefFor(vm.payload) }
    TermPanel {
        Fold("Protocol Wire Inspector (QR / NDEF)") {
            KvRow("QR String", qrText.take(180) + if (qrText.length > 180) "…" else "")
            KvRow("QR Bytes", "${qrText.toByteArray().size} B")
            KvRow("NDEF Records", "${ndef.records.size} record(s), ${ndef.toByteArray().size} B")
            ndef.records.forEachIndexed { idx, r ->
                Dim("  R${idx + 1}: tnf=${r.tnf} type=${String(r.type)} (${r.payload.size}B)")
            }
        }
    }
}
