package com.tapforge.app.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.nfc.NfcAdapter
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.CompareArrows
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Nfc
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Rule
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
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
import androidx.core.content.ContextCompat
import com.nfcraft.core.model.TagInfo
import com.nfcraft.core.model.TaskResult
import com.tapforge.app.data.Encoding
import com.tapforge.app.data.Payload
import com.tapforge.app.data.SavedItem
import com.tapforge.app.data.TriggerSourceType
import com.tapforge.app.data.WorkflowStep
import com.tapforge.app.data.summary
import com.tapforge.app.flipper.FlipperLink
import com.tapforge.app.flipper.FlipperNfcFile
import com.tapforge.app.flipper.FlipperState
import com.tapforge.app.nfc.NfcMode
import com.tapforge.app.nfc.ReadState
import com.tapforge.app.nfc.hexToBytes
import com.tapforge.app.nfc.toHex
import com.tapforge.app.tasks.TaskRunController
import com.tapforge.app.ui.theme.LocalLook
import kotlinx.coroutines.launch

@Composable
fun TagsScreen(vm: MainViewModel) {
    val context = LocalContext.current
    val look = LocalLook.current
    val scope = rememberCoroutineScope()
    val adapter = remember { NfcAdapter.getDefaultAdapter(context) }
    val enabled = adapter?.isEnabled == true

    val mode by vm.nfc.mode.collectAsState()
    val readState by vm.nfc.read.collectAsState()
    val lastDump by vm.nfc.lastDump.collectAsState()
    val apduResp by vm.nfc.apduResponse.collectAsState()
    val compareA by vm.nfc.compareTagA.collectAsState()

    var confirmDanger by remember { mutableStateOf<NfcMode?>(null) }
    var pwdInput by remember { mutableStateOf("") }
    var apduHex by remember { mutableStateOf("00 A4 04 00 07 D2 76 00 00 85 01 01 00") }

    val importFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val text = context.readUriText(uri) ?: return@rememberLauncherForActivityResult
        val name = FlipperNfcFile.safeName(uri.lastPathSegment?.substringAfterLast('/')?.removeSuffix(".nfc") ?: "imported") + ".nfc"
        runCatching { FlipperNfcFile.parse(text) }
            .onSuccess { vm.imported = ImportedFile(name, text, it); vm.toast("Loaded $name") }
            .onFailure { vm.toast("Not a valid Flipper .nfc file") }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Status & Armed Mode
        TermPanel(title = "NFC Hardware Status") {
            when {
                adapter == null -> StatusLine(Status.FAIL, "No NFC hardware detected on this device (QR & Flipper still work).")
                !enabled -> {
                    StatusLine(Status.WARN, "NFC is disabled in system settings.")
                    ButtonRow { TermButton("Enable NFC", { context.startActivity(Intent(Settings.ACTION_NFC_SETTINGS)) }, Modifier.weight(1f), primary = true) }
                }
                else -> StatusLine(Status.OK, "NFC reader active — hold any tag to read or trigger automation.")
            }
            if (mode != NfcMode.Read) {
                Spacer(Modifier.height(6.dp))
                StatusLine(Status.INFO, "Armed Mode: $mode")
                ButtonRow { TermButton("Cancel Armed Mode", { vm.nfc.toRead() }, Modifier.weight(1f)) }
            }
        }

        // Last Scanned Tag Report
        when (val rs = readState) {
            ReadState.Waiting -> Unit
            ReadState.Reading -> TermPanel(title = "Reading Tag...") { StatusLine(Status.INFO, "Keep tag steady...") }
            is ReadState.Error -> TermPanel(title = "Read Error") { StatusLine(Status.FAIL, "(${rs.code}) ${rs.message}") }
            is ReadState.Loaded -> TagInspectorPanel(vm, rs.tag, compareA)
        }

        // Quick Tag Tools
        TermPanel(title = "Tag Operations & Forensics") {
            ButtonRow {
                TermButton("Read Mode", { vm.nfc.toRead(); vm.toast("Tap any tag to inspect") }, Modifier.weight(1f), Icons.Rounded.Nfc)
                TermButton("Copy Tag", { vm.nfc.arm(NfcMode.CopyRead); vm.toast("Tap source tag first") }, Modifier.weight(1f), Icons.Rounded.ContentCopy)
            }
            ButtonRow {
                TermButton("Dump Memory", { vm.nfc.arm(NfcMode.Dump); vm.toast("Tap tag to dump raw blocks") }, Modifier.weight(1f), Icons.Rounded.Memory)
                TermButton("Erase Tag", { confirmDanger = NfcMode.Erase }, Modifier.weight(1f), Icons.Rounded.DeleteSweep)
            }
            ButtonRow {
                TermButton("Lock Read-Only", { confirmDanger = NfcMode.MakeReadOnly }, Modifier.weight(1f), Icons.Rounded.Lock, danger = true)
                TermButton("Import .nfc", { importFile.launch(arrayOf("*/*")) }, Modifier.weight(1f), Icons.Rounded.FileOpen)
            }

            Fold("NTAG Password Protection") {
                TermField(pwdInput, { pwdInput = it }, "Password (text or 4-byte hex)", mono = true)
                ButtonRow {
                    TermButton("Set Password", {
                        if (pwdInput.isNotBlank()) vm.nfc.arm(NfcMode.SetPassword(pwdInput))
                    }, Modifier.weight(1f), Icons.Rounded.Lock, enabled = pwdInput.isNotBlank())
                    TermButton("Remove Password", {
                        if (pwdInput.isNotBlank()) vm.nfc.arm(NfcMode.RemovePassword(pwdInput))
                    }, Modifier.weight(1f), Icons.Rounded.LockOpen, enabled = pwdInput.isNotBlank())
                }
            }

            Fold("Raw APDU Hex Console") {
                val presets = listOf(
                    "Select NDEF AID" to "00 A4 04 00 07 D2 76 00 00 85 01 01 00",
                    "Read CC" to "00 A4 00 0C 02 E1 03",
                    "GET VERSION" to "60",
                )
                ChipStrip(presets, presets.firstOrNull { it.second == apduHex }, { it?.first ?: "Preset" }, { if (it != null) apduHex = it.second })
                TermField(apduHex, { apduHex = it }, "APDU Command Hex", mono = true)
                ButtonRow {
                    TermButton("Arm APDU Tap", {
                        val bytes = apduHex.hexToBytes()
                        if (bytes == null || bytes.isEmpty()) vm.toast("Invalid hex bytes")
                        else vm.nfc.arm(NfcMode.RawApdu(bytes))
                    }, Modifier.weight(1f), Icons.Rounded.Terminal, primary = true)
                }
                apduResp?.let { resp ->
                    KvRow("Last APDU RX", resp.toHex(" "))
                }
            }
        }

        // Memory Dump Hex Grid Visualizer
        lastDump?.let { dump ->
            TermPanel(title = "Memory Map · ${dump.chip.displayName} (${dump.blocks.size} blocks)") {
                dump.blocks.take(64).forEachIndexed { idx, bytes ->
                    KvRow("BLK %02X".format(idx), bytes.toHex(" "))
                }
                if (dump.blocks.size > 64) Dim("… ${dump.blocks.size - 64} more blocks")
            }
        }

        // Tag Compare Diff
        if (compareA != null && readState is ReadState.Loaded) {
            val tagB = (readState as ReadState.Loaded).tag
            if (tagB.serial != compareA!!.serial) {
                TermPanel(title = "Tag Compare Diff") {
                    KvRow("Tag A UID", compareA!!.serial)
                    KvRow("Tag B UID", tagB.serial)
                    KvRow("Chip Match", if (compareA!!.chip.type == tagB.chip.type) "Same (${tagB.chip.type.displayName})" else "${compareA!!.chip.type} vs ${tagB.chip.type}")
                    KvRow("Records Diff", "${compareA!!.ndef?.records?.size ?: 0} vs ${tagB.ndef?.records?.size ?: 0}")
                }
            }
        }

        // Imported Flipper File
        vm.imported?.let { imp ->
            TermPanel(title = "Imported: ${imp.name}") {
                KvRow("Device", imp.file.deviceType)
                KvRow("UID", imp.file.uid.toHex(":"))
                val ndef = vm.refreshImportedNdef()
                ButtonRow {
                    if (ndef != null) {
                        TermButton("Write to NFC", { vm.nfc.arm(NfcMode.WriteMessage(ndef, imp.name)) }, Modifier.weight(1f), Icons.Rounded.Nfc, primary = true)
                        TermButton("Be the Tag", { vm.emulate(ndef, imp.name) }, Modifier.weight(1f), Icons.Rounded.Edit)
                    }
                    TermButton("Send Flipper", { vm.sendToFlipper(imp.name, imp.text) }, Modifier.weight(1f), Icons.AutoMirrored.Rounded.Send)
                }
            }
        }

        // Flipper Zero BLE Station
        FlipperBlePanel(vm)
    }

    confirmDanger?.let { pending ->
        val isLock = pending == NfcMode.MakeReadOnly
        AlertDialog(
            onDismissRequest = { confirmDanger = null },
            title = { Text(if (isLock) "LOCK TAG PERMANENTLY?" else "ERASE TAG?", color = look.fail) },
            text = { Text(if (isLock) "Locking makes the tag permanently read-only and cannot be undone." else "This overwrites the tag with an empty NDEF message.") },
            confirmButton = {
                TextButton(onClick = { vm.nfc.arm(pending); confirmDanger = null; vm.toast("Tap tag to proceed") }) {
                    Text("ARM ACTION", color = look.fail)
                }
            },
            dismissButton = { TextButton(onClick = { confirmDanger = null }) { Text("CANCEL", color = look.dim) } },
        )
    }
}

@Composable
private fun TagInspectorPanel(vm: MainViewModel, tag: TagInfo, compareA: TagInfo?) {
    val context = LocalContext.current
    val look = LocalLook.current
    val tasks = remember(tag) { vm.taskRunner.detect(tag.ndef?.records.orEmpty()) }
    val runState by vm.taskRunner.state.collectAsState()
    val matchedRule = remember(tag) { vm.rules.match(TriggerSourceType.NFC_UID, tag.serial) }

    TermPanel(title = "${tag.chip.type.displayName} · ${tag.serial}") {
        KvRow("UID Serial", tag.serial) { context.copyText("UID", tag.serial); vm.toast("UID copied") }
        KvRow("Signature", if (tag.chip.signatureVerified) "Verified Genuine NXP" else "Unverified / Generic")
        tag.chip.manufacturer?.let { KvRow("Manufacturer", it) }
        KvRow("Technologies", tag.techList.joinToString { it.substringAfterLast('.') })
        tag.ndef?.let { nd ->
            KvRow("NDEF Usage", "${nd.byteSize} / ${nd.maxSize} B (${nd.records.size} records)")
            KvRow("Writable", if (nd.writable) "Yes" else "Read-only")
            nd.records.forEachIndexed { idx, r ->
                KvRow("Record ${idx + 1}", r.toString().take(80))
            }
        }

        if (matchedRule != null) {
            StatusLine(Status.OK, "Matched UID Rule: '${matchedRule.name}'")
        }

        if (tasks.isNotEmpty()) {
            SectionLabel("Embedded Tag Automation (${tasks.size})")
            tasks.forEachIndexed { i, t ->
                StatusLine(if (t.descriptor.dangerous) Status.WARN else Status.INFO, "${i + 1}. ${t.descriptor.label}")
            }
            ButtonRow {
                TermButton("Run Tag Tasks", {
                    vm.taskRunner.run(tasks, "Tag ${tag.serial}", "NFC_TAG", tag.serial)
                }, Modifier.weight(1f), Icons.Rounded.PlayArrow, primary = true)
                TermButton("Dry-Run", {
                    vm.taskRunner.run(tasks, "Tag ${tag.serial}", "DRY_RUN", tag.serial, dryRun = true)
                }, Modifier.weight(0.7f), Icons.Rounded.Science)
            }
            when (val r = runState) {
                TaskRunController.RunState.Idle -> Unit
                is TaskRunController.RunState.Running -> StatusLine(Status.INFO, "Running ${r.count} task(s)...")
                is TaskRunController.RunState.Finished -> StatusLine(if (r.result == TaskResult.Success) Status.OK else Status.FAIL, "Result: ${r.result}")
            }
        }

        SectionLabel("Convert & Bind")
        ButtonRow {
            TermButton("Bind UID Rule", {
                vm.pendingRuleTarget = TriggerSourceType.NFC_UID to tag.serial
                vm.tab = Tab.RULES
            }, Modifier.weight(1f), Icons.Rounded.Rule)
            TermButton("Convert to QR", {
                val converted: Payload = if (tasks.isNotEmpty()) {
                    Payload.Workflow("Tag ${tag.serial}", tasks.map { WorkflowStep(it.descriptor.mimeType, it.descriptor.label, it.args, it.descriptor.dangerous) })
                } else {
                    val text = tag.ndef?.records?.firstOrNull()?.toString() ?: tag.serial
                    Encoding.parse(text, vm.taskCatalog)
                }
                vm.newDraft(converted)
                vm.output = Output.QR
                vm.tab = Tab.CREATE
            }, Modifier.weight(1f), Icons.Rounded.QrCode2)
        }
        ButtonRow {
            TermButton(if (compareA == null) "Set Compare A" else "Clear Compare", {
                vm.nfc.setCompareTagA(if (compareA == null) tag else null)
                vm.toast(if (compareA == null) "Tag A saved — tap Tag B to compare" else "Compare cleared")
            }, Modifier.weight(1f), Icons.Rounded.CompareArrows)
            TermButton("Save Card", {
                val p = if (tasks.isNotEmpty()) Payload.Workflow("Tag ${tag.serial}", tasks.map { WorkflowStep(it.descriptor.mimeType, it.descriptor.label, it.args, it.descriptor.dangerous) })
                else Payload.Text(tag.serial)
                vm.library.upsert(SavedItem(name = "Tag ${tag.serial}", payload = p))
                vm.toast("Saved to Vault")
            }, Modifier.weight(1f), Icons.Rounded.Bookmark)
        }
    }
}

@Composable
private fun FlipperBlePanel(vm: MainViewModel) {
    val context = LocalContext.current
    val look = LocalLook.current
    val scope = rememberCoroutineScope()
    val state by FlipperLink.state.collectAsState()
    val found by FlipperLink.found.collectAsState()
    val scanning by FlipperLink.scanning.collectAsState()

    val perms = if (Build.VERSION.SDK_INT >= 31) {
        arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
    } else {
        arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
    }
    var hasPerms by remember {
        mutableStateOf(perms.all { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED })
    }
    val askBt = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { map ->
        hasPerms = map.values.all { it }
        if (hasPerms) FlipperLink.startScan(context)
    }

    TermPanel(title = "Flipper Zero Bluetooth Link") {
        when (val s = state) {
            FlipperState.Idle -> Dim("Pair and upload .nfc files directly to /ext/nfc over BLE.")
            is FlipperState.Connecting -> StatusLine(Status.INFO, "${s.name}: ${s.step}")
            is FlipperState.Failed -> StatusLine(Status.FAIL, s.reason)
            is FlipperState.Ready -> {
                StatusLine(Status.OK, "Connected: ${s.name} (${s.address})")
                ButtonRow {
                    TermButton("Ping / Beep", { scope.launch { runCatching { FlipperLink.alert() } } }, Modifier.weight(1f), Icons.Rounded.NotificationsActive)
                    TermButton("Disconnect", { FlipperLink.disconnect() }, Modifier.weight(1f))
                }
            }
        }
        if (state !is FlipperState.Ready) {
            ButtonRow {
                TermButton(
                    if (scanning) "Stop Scan" else "Scan for Flipper",
                    {
                        if (!hasPerms) askBt.launch(perms)
                        else if (scanning) FlipperLink.stopScan(context) else FlipperLink.startScan(context)
                    },
                    Modifier.weight(1f),
                    Icons.Rounded.Bluetooth,
                    primary = true,
                )
            }
            found.forEach { dev ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                        .clip(look.controlShape)
                        .border(1.dp, look.dim.copy(alpha = 0.35f), look.controlShape)
                        .clickable { scope.launch { FlipperLink.connect(context, dev.address, dev.name) } }
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(dev.name, style = MaterialTheme.typography.titleSmall)
                        Text("${dev.address}${dev.rssi?.let { " · ${it}dBm" } ?: ""}", style = MaterialTheme.typography.bodySmall, color = look.dim)
                    }
                    StatusBadge("CONNECT", look.accent)
                }
            }
        }
    }
}
