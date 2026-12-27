package com.tapforge.app.ui

import android.app.Application
import android.nfc.NdefMessage
import android.nfc.Tag
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.nfcraft.core.model.TaskDescriptor
import com.nfcraft.core.model.TaskRecord
import com.nfcraft.feature.tasks.AutomationUiEvent
import com.nfcraft.feature.tasks.TaskCatalog
import com.nfcraft.feature.tasks.VariableStore
import com.tapforge.app.HapticEvent
import com.tapforge.app.Haptics
import com.tapforge.app.TapForgeApp
import com.tapforge.app.data.Encoding
import com.tapforge.app.data.Payload
import com.tapforge.app.data.SavedItem
import com.tapforge.app.data.TriggerRule
import com.tapforge.app.data.TriggerSourceType
import com.tapforge.app.data.WorkflowStep
import com.tapforge.app.data.problem
import com.tapforge.app.data.summary
import com.tapforge.app.flipper.FlipperLink
import com.tapforge.app.flipper.FlipperNfc
import com.tapforge.app.flipper.FlipperNfcFile
import com.tapforge.app.flipper.UltralightType
import com.tapforge.app.nfc.Emulator
import com.tapforge.app.nfc.NdefMapper
import com.tapforge.app.nfc.NfcMode
import com.tapforge.app.nfc.ReadState
import com.tapforge.app.nfc.toHex
import com.tapforge.app.qr.QrStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class Tab(val title: String) {
    HUB("Hub"),
    CREATE("Studio"),
    SCAN("Scan"),
    NFC("NFC"),
    RULES("Vault"),
}

enum class Output(val title: String) {
    QR("QR Code"),
    NFC("NFC Tag"),
    FLIPPER("Flipper .nfc"),
}

enum class Page(val parent: Page? = null) {
    SETTINGS,
    APPEARANCE,
    CUSTOM_COLOURS(APPEARANCE),
}

class ImportedFile(val name: String, val text: String, val file: FlipperNfc)

class MainViewModel(app: Application) : AndroidViewModel(app) {
    val container = (app as TapForgeApp).container
    val themes = container.themes
    val library = container.library
    val settings = container.settings
    val rules = container.rules
    val logs = container.logs
    val nfc = container.nfcController
    val taskRunner = container.taskRunController
    val taskCatalog: List<TaskDescriptor> = TaskCatalog.descriptors

    var tab by mutableStateOf(Tab.HUB)
    var page by mutableStateOf<Page?>(null)
    var fullscreen by mutableStateOf<Pair<String, QrStyle>?>(null)
    var kioskCard by mutableStateOf<SavedItem?>(null)
    var popupBanner by mutableStateOf<Pair<String, String>?>(null)
    var appLocked by mutableStateOf(settings.appPin.isNotEmpty())

    // ---- Studio / Create ----
    var payload by mutableStateOf<Payload>(
        Payload.Workflow(
            title = "Quick Focus Mode",
            steps = listOf(
                WorkflowStep("w5/1", "Set ringer mode", listOf("vibrate")),
                WorkflowStep("w10/12", "Post TapForge notification", listOf("Focus Mode", "Ringer set to vibrate")),
            ),
        ),
    )
    var output by mutableStateOf(Output.QR)
    var style by mutableStateOf(QrStyle())
    var editingId by mutableStateOf<String?>(null)
    var draftName by mutableStateOf("")
    var draftFolder by mutableStateOf("General")
    var draftTagColor by mutableStateOf(0xFF3DF0FFL)
    var launchApp by mutableStateOf("")
    var lockOnWrite by mutableStateOf(false)
    var batchWriteCount by mutableIntStateOf(1)
    var flipperChip by mutableStateOf<UltralightType?>(null)
    var flipperUid by mutableStateOf(FlipperNfcFile.randomUid())
    var liveQr by mutableStateOf<QrHealth?>(null)
    var previewOffscreen by mutableStateOf(false)
    var styleVisible by mutableStateOf(false)

    // ---- Hardware / Flipper ----
    var imported by mutableStateOf<ImportedFile?>(null)
    var flipperProgress by mutableStateOf<Float?>(null)
    var tagModeOpen by mutableStateOf(false)
    var pendingRuleTarget by mutableStateOf<Pair<TriggerSourceType, String>?>(null)
    var lastMatchedRule by mutableStateOf<TriggerRule?>(null)

    private val _messages = Channel<String>(Channel.BUFFERED)
    val messages = _messages.receiveAsFlow()

    fun toast(msg: String) {
        _messages.trySend(msg)
    }

    init {
        viewModelScope.launch {
            nfc.results.collect { op ->
                toast("${op.label}: ${op.message}")
                Haptics.play(getApplication(), if (op.success) HapticEvent.WRITE else HapticEvent.FAIL)
            }
        }
        viewModelScope.launch {
            VariableStore.uiEvents.collect { evt ->
                when (evt) {
                    is AutomationUiEvent.ShowPopup -> popupBanner = evt.title to evt.message
                    is AutomationUiEvent.DisplayQr -> fullscreen = evt.text to style
                    is AutomationUiEvent.TriggerSavedCard -> {
                        val card = library.byName(evt.cardName)
                        if (card != null && card.payload is Payload.Workflow) {
                            taskRunner.runSteps(
                                card.payload.steps,
                                card.name,
                                "CHAINED_CARD",
                                card.name,
                            )
                        } else {
                            toast("Chained card not found: ${evt.cardName}")
                        }
                    }
                }
            }
        }
    }

    fun draftTitle(): String = draftName.ifBlank { payload.summary().take(40).ifBlank { payload.kind.title } }

    fun newDraft(p: Payload, folder: String = "General") {
        payload = p
        editingId = null
        draftName = ""
        draftFolder = folder
        flipperUid = FlipperNfcFile.randomUid()
    }

    fun editCard(item: SavedItem) {
        payload = item.payload
        style = item.style
        editingId = item.id
        draftName = item.name
        draftFolder = item.folder
        draftTagColor = item.tagColor
        tab = Tab.CREATE
    }

    fun saveDraft() {
        payload.problem()?.let { toast(it); return }
        val existing = library.byId(editingId)
        val item = existing?.copy(
            name = draftTitle(),
            payload = payload,
            style = style,
            folder = draftFolder.ifBlank { "General" },
            tagColor = draftTagColor,
        ) ?: SavedItem(
            name = draftTitle(),
            payload = payload,
            style = style,
            folder = draftFolder.ifBlank { "General" },
            tagColor = draftTagColor,
        )
        library.upsert(item)
        editingId = item.id
        toast(if (existing != null) "Updated card '${item.name}'" else "Saved '${item.name}' to Vault")
    }

    fun ndefFor(p: Payload): NdefMessage =
        NdefMapper.toNdefMessage(p, container.taskCodec, taskCatalog, launchApp.takeIf { it.isNotBlank() })

    fun armWrite(p: Payload = payload) {
        p.problem()?.let { toast(it); return }
        val msg = ndefFor(p)
        nfc.arm(NfcMode.WriteMessage(msg, draftTitle(), lock = lockOnWrite, batchCount = batchWriteCount))
        toast("Tap ${if (batchWriteCount > 1) "$batchWriteCount NFC tags" else "an NFC tag"} to write")
    }

    fun emulate(p: Payload = payload, label: String = draftTitle()) {
        p.problem()?.let { toast(it); return }
        emulate(ndefFor(p), label)
    }

    fun emulate(msg: NdefMessage, label: String) {
        val app = getApplication<Application>()
        val adapter = android.nfc.NfcAdapter.getDefaultAdapter(app)
        when {
            adapter == null || !Emulator.supported(app) -> toast("Host Card Emulation (HCE) is not supported on this device")
            !adapter.isEnabled -> { toast("Turn on NFC in system settings first"); tab = Tab.NFC }
            else -> {
                nfc.toRead()
                Emulator.start(app, msg, label)
                tagModeOpen = true
            }
        }
    }

    fun stopEmulating() {
        Emulator.stop(getApplication())
        tagModeOpen = false
    }

    fun onTag(tag: Tag) {
        viewModelScope.launch {
            val wasReadMode = nfc.mode.value == NfcMode.Read
            nfc.onTag(tag)
            if (wasReadMode) {
                val loaded = (nfc.read.value as? ReadState.Loaded)?.tag ?: return@launch
                Haptics.play(getApplication(), HapticEvent.WRITE)
                VariableStore.lastUid = loaded.serial

                // 1) Check Smart UID Trigger Rule first
                val rule = rules.match(TriggerSourceType.NFC_UID, loaded.serial)
                if (rule != null) {
                    lastMatchedRule = rule
                    if (rule.autoRun) {
                        val steps = rules.consumeTrigger(rule.id)
                        if (steps != null) {
                            taskRunner.runSteps(steps, rule.name, "NFC_TAG", loaded.serial)
                            toast("Rule '${rule.name}' triggered!")
                        }
                    }
                    return@launch
                }

                // 2) Check embedded NFC task records (w<cat>/<no>)
                val tasks = taskRunner.detect(loaded.ndef?.records.orEmpty())
                if (tasks.isNotEmpty() && settings.autoRunNfcTasks) {
                    taskRunner.run(tasks, "NFC Tag ${loaded.serial}", "NFC_TAG", loaded.serial)
                }
            }
        }
    }

    fun onQrScanned(rawText: String): TriggerRule? {
        VariableStore.lastQrText = rawText
        val rule = rules.match(TriggerSourceType.QR_CONTENT, rawText)
        if (rule != null) {
            lastMatchedRule = rule
            if (rule.autoRun) {
                val steps = rules.consumeTrigger(rule.id)
                if (steps != null) {
                    taskRunner.runSteps(steps, rule.name, "QR_SCAN", rawText.take(48))
                    toast("Rule '${rule.name}' executed!")
                }
            }
            return rule
        }
        val wf = taskRunner.detectFromQr(rawText)
        if (wf != null && settings.autoRunQrTasks) {
            taskRunner.run(wf.records, wf.name.ifBlank { "QR Automation" }, "QR_SCAN", rawText.take(48))
        }
        return null
    }

    fun runWorkflowSteps(steps: List<com.nfcraft.core.model.TaskRecord>, name: String, dryRun: Boolean = false) {
        taskRunner.run(steps, name, if (dryRun) "DRY_RUN" else "MANUAL", name, dryRun = dryRun)
    }

    fun sendToFlipper(filename: String, content: String) {
        if (!FlipperLink.isReady()) {
            toast("Connect your Flipper Zero in NFC → Flipper first")
            return
        }
        val path = "${FlipperNfcFile.NFC_DIR}/$filename"
        viewModelScope.launch {
            flipperProgress = 0f
            runCatching {
                FlipperLink.writeFile(path, content.toByteArray()) { flipperProgress = it }
            }.onSuccess {
                toast("Sent $filename to Flipper")
            }.onFailure {
                toast("Flipper upload failed: ${it.message}")
            }
            flipperProgress = null
        }
    }

    fun refreshImportedNdef(): NdefMessage? = imported?.file?.ndef()

    fun clearLastRule() { lastMatchedRule = null }
}
