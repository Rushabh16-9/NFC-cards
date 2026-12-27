package com.tapforge.app.ui

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FlashlightOff
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Nfc
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Rule
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.SdCard
import androidx.compose.material.icons.rounded.Share
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.nfcraft.core.model.TaskResult
import com.tapforge.app.HapticEvent
import com.tapforge.app.Haptics
import com.tapforge.app.data.BarcodeInspector
import com.tapforge.app.data.Encoding
import com.tapforge.app.data.Payload
import com.tapforge.app.data.SavedItem
import com.tapforge.app.data.TriggerSourceType
import com.tapforge.app.data.UrlSafety
import com.tapforge.app.data.summary
import com.tapforge.app.qr.QrDecoder
import com.tapforge.app.tasks.TaskRunController
import com.tapforge.app.ui.theme.LocalLook
import java.util.concurrent.Executors

class ScanHit(val text: String, val format: String)

@Composable
fun ScanScreen(vm: MainViewModel) {
    val context = LocalContext.current
    var granted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    var hit by remember { mutableStateOf<ScanHit?>(null) }
    var torch by remember { mutableStateOf(false) }
    var batchMode by remember { mutableStateOf(vm.settings.continuousScan) }
    val batchQueue = remember { mutableStateListOf<ScanHit>() }

    val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val bmp = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
        val r = bmp?.let { QrDecoder(tryHarder = true).decode(it) }
        if (r == null) {
            vm.toast("No QR or barcode found in image")
        } else {
            Haptics.play(context, HapticEvent.WRITE)
            val sh = ScanHit(r.text, r.barcodeFormat.name)
            vm.onQrScanned(sh.text)
            if (batchMode) {
                if (batchQueue.none { it.text == sh.text }) batchQueue.add(0, sh)
            } else {
                hit = sh
            }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        val h = hit
        if (h == null) {
            TermPanel(title = "QR & Barcode Scanner") {
                SwitchRow("Continuous Batch Queue", batchMode, {
                    batchMode = it
                    vm.settings.continuousScan = it
                }, "Scan multiple codes rapidly without leaving camera")

                if (granted) {
                    CameraBox(torch, batchMode) { r ->
                        if (batchMode) {
                            if (batchQueue.none { it.text == r.text }) {
                                Haptics.play(context, HapticEvent.WRITE)
                                batchQueue.add(0, r)
                                vm.onQrScanned(r.text)
                            }
                        } else if (hit == null) {
                            Haptics.play(context, HapticEvent.WRITE)
                            vm.onQrScanned(r.text)
                            hit = r
                        }
                    }
                } else {
                    StatusLine(Status.INFO, "Camera permission lets TapForge scan QR codes, automation cards & barcodes offline.")
                    ButtonRow { TermButton("Allow Camera", { ask.launch(Manifest.permission.CAMERA) }, Modifier.weight(1f), Icons.Rounded.CameraAlt, primary = true) }
                }
                ButtonRow {
                    if (granted) TermButton(if (torch) "Light Off" else "Flashlight", { torch = !torch }, Modifier.weight(1f), if (torch) Icons.Rounded.FlashlightOff else Icons.Rounded.FlashlightOn)
                    TermButton("From Image", { pickImage.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, Modifier.weight(1f), Icons.Rounded.Image)
                }
            }

            if (batchQueue.isNotEmpty()) {
                TermPanel(title = "Batch Scan Queue (${batchQueue.size})") {
                    batchQueue.take(15).forEachIndexed { idx, item ->
                        KvRow("${idx + 1}. ${item.format}", item.text.take(64)) {
                            hit = item
                        }
                    }
                    ButtonRow {
                        TermButton("Export CSV", {
                            val csv = "format,content\n" + batchQueue.joinToString("\n") { "${it.format},\"${it.text.replace("\"", "\"\"")}\"" }
                            context.shareText("tapforge_batch_scans.csv", "text/csv", csv)
                        }, Modifier.weight(1f), Icons.Rounded.Share, primary = true)
                        TermButton("Clear", { batchQueue.clear() }, Modifier.weight(0.6f))
                    }
                }
            }
        } else {
            ScanResultPanel(vm, h) { hit = null }
        }
    }
}

@Composable
private fun ScanResultPanel(vm: MainViewModel, hit: ScanHit, onAgain: () -> Unit) {
    val context = LocalContext.current
    val look = LocalLook.current
    val payload = remember(hit) { Encoding.parse(hit.text, vm.taskCatalog) }
    val barcodeInfo = remember(hit) { BarcodeInspector.inspect(hit.text, hit.format) }
    val matchedRule = remember(hit) { vm.rules.match(TriggerSourceType.QR_CONTENT, hit.text) }
    val runState by vm.taskRunner.state.collectAsState()

    TermPanel(title = "Decoded · ${hit.format.replace('_', ' ')}") {
        KvRow("Type", payload.kind.title)
        when (payload) {
            is Payload.Wifi -> {
                KvRow("SSID", payload.ssid)
                KvRow("Security", payload.security.title)
                KvRow("Password", payload.password)
            }
            is Payload.Contact -> {
                KvRow("Name", payload.name)
                KvRow("Phone", payload.phone)
                KvRow("Email", payload.email)
            }
            is Payload.Workflow -> {
                KvRow("Workflow", payload.title)
                KvRow("Steps", "${payload.steps.size} task(s)")
            }
            else -> KvRow("Content", hit.text)
        }

        if (matchedRule != null) {
            StatusLine(Status.OK, "Matched Trigger Rule: '${matchedRule.name}' (${matchedRule.primarySteps.size} tasks)")
            ButtonRow {
                TermButton("Run Rule '${matchedRule.name}'", {
                    val steps = vm.rules.consumeTrigger(matchedRule.id, nowMillis = Long.MAX_VALUE) ?: matchedRule.primarySteps
                    vm.taskRunner.runSteps(steps, matchedRule.name, "QR_SCAN", hit.text.take(48))
                }, Modifier.weight(1f), Icons.Rounded.PlayArrow, primary = true)
            }
        }

        if (payload is Payload.Workflow) {
            SectionLabel("Automation Tasks (${payload.steps.size})")
            payload.steps.forEachIndexed { idx, s ->
                StatusLine(if (s.dangerous) Status.WARN else Status.INFO, "${idx + 1}. ${s.label} (${s.mimeType})")
            }
            ButtonRow {
                TermButton("Run Automation", {
                    vm.taskRunner.runSteps(payload.steps, payload.title, "QR_SCAN", hit.text.take(48))
                }, Modifier.weight(1f), Icons.Rounded.PlayArrow, primary = true)
                TermButton("Dry-Run", {
                    vm.taskRunner.runSteps(payload.steps, payload.title, "DRY_RUN", hit.text.take(48), dryRun = true)
                }, Modifier.weight(0.7f), Icons.Rounded.Science)
            }
            when (val r = runState) {
                TaskRunController.RunState.Idle -> Unit
                is TaskRunController.RunState.Running -> StatusLine(Status.INFO, "Executing ${r.count} task(s)...")
                is TaskRunController.RunState.Finished -> StatusLine(
                    if (r.result == TaskResult.Success) Status.OK else Status.FAIL,
                    "${if (r.dryRun) "Simulated" else "Result"}: ${r.result}",
                )
            }
        }

        if (payload is Payload.Url) {
            val safety = remember(payload.url) { UrlSafety.inspect(payload.url) }
            safety.warnings.forEach { StatusLine(Status.WARN, it) }
            if (safety.strippedCount > 0) {
                StatusLine(Status.INFO, "Stripped ${safety.strippedCount} tracking parameter(s)")
            }
            val openTarget = if (vm.settings.stripTrackingParams) safety.cleaned else safety.original
            ButtonRow {
                TermButton("Open Link", { context.openUrl(openTarget) }, Modifier.weight(1f), Icons.AutoMirrored.Rounded.OpenInNew, primary = matchedRule == null)
                TermButton("Copy Clean", { context.copyText("TapForge", safety.cleaned); vm.toast("Copied clean URL") }, Modifier.weight(1f), Icons.Rounded.ContentCopy)
            }
        } else {
            ButtonRow {
                TermButton("Copy Text", { context.copyText("TapForge", hit.text); vm.toast("Copied") }, Modifier.weight(1f), Icons.Rounded.ContentCopy)
            }
        }

        Fold("Barcode & Format Forensics") {
            KvRow("Format", barcodeInfo.format)
            KvRow("Length", "${barcodeInfo.charCount} chars · ${barcodeInfo.byteCount} bytes")
            barcodeInfo.checksumValid?.let { KvRow("Checksum", if (it) "VALID" else "INVALID") }
            barcodeInfo.originHint?.let { KvRow("GS1 Origin", it) }
            KvRow("Hex Head", barcodeInfo.hexPreview)
        }

        SectionLabel("Automate & Re-Emit")
        ButtonRow {
            TermButton("Bind Automation Rule", {
                vm.pendingRuleTarget = TriggerSourceType.QR_CONTENT to hit.text
                vm.tab = Tab.RULES
            }, Modifier.weight(1f), Icons.Rounded.Rule)
        }
        ButtonRow {
            TermButton("Edit / QR", { vm.newDraft(payload); vm.output = Output.QR; vm.tab = Tab.CREATE }, Modifier.weight(1f), Icons.Rounded.Edit)
            TermButton("Write NFC", { vm.newDraft(payload); vm.output = Output.NFC; vm.tab = Tab.CREATE }, Modifier.weight(1f), Icons.Rounded.Nfc)
        }
        ButtonRow {
            TermButton("Flipper .nfc", { vm.newDraft(payload); vm.output = Output.FLIPPER; vm.tab = Tab.CREATE }, Modifier.weight(1f), Icons.Rounded.SdCard)
            TermButton("Save Card", {
                vm.library.upsert(SavedItem(name = payload.summary().take(40).ifBlank { "Scanned QR" }, payload = payload))
                vm.toast("Saved to Vault")
            }, Modifier.weight(1f), Icons.Rounded.Bookmark)
        }
        ButtonRow { TermButton("Scan Another", onAgain, Modifier.weight(1f), Icons.Rounded.Refresh, primary = true) }
    }
}

@Composable
private fun CameraBox(torch: Boolean, continuous: Boolean, onHit: (ScanHit) -> Unit) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val look = LocalLook.current
    val preview = remember { PreviewView(context).apply { scaleType = PreviewView.ScaleType.FILL_CENTER } }
    var camera by remember { mutableStateOf<Camera?>(null) }
    val handler = remember { android.os.Handler(android.os.Looper.getMainLooper()) }

    DisposableEffect(owner, continuous) {
        val executor = Executors.newSingleThreadExecutor()
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener({
            val provider = future.get()
            val p = Preview.Builder().build().also { it.surfaceProvider = preview.surfaceProvider }
            val analysis = ImageAnalysis.Builder()
                .setResolutionSelector(
                    ResolutionSelector.Builder().setResolutionStrategy(
                        ResolutionStrategy(android.util.Size(1280, 720), ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER),
                    ).build(),
                )
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .build()
            analysis.setAnalyzer(executor, LumaAnalyzer(continuous) { r -> handler.post { onHit(r) } })
            runCatching {
                provider.unbindAll()
                camera = provider.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, p, analysis)
            }
        }, ContextCompat.getMainExecutor(context))
        onDispose {
            runCatching { future.get().unbindAll() }
            executor.shutdown()
        }
    }
    DisposableEffect(camera, torch) {
        camera?.cameraControl?.enableTorch(torch)
        onDispose { }
    }

    val sweep = rememberInfiniteTransition(label = "sweep")
    val y by sweep.animateFloat(0.12f, 0.88f, infiniteRepeatable(tween(1800, easing = LinearEasing), RepeatMode.Reverse), label = "y")
    Box(Modifier.fillMaxWidth().aspectRatio(0.88f).clip(look.controlShape)) {
        AndroidView({ preview }, Modifier.fillMaxSize())
        Canvas(Modifier.fillMaxSize()) {
            val s = size.minDimension * 0.36f
            val c = Offset(size.width / 2, size.height / 2)
            val arm = s * 0.3f
            val path = Path().apply {
                moveTo(c.x - s, c.y - s + arm); lineTo(c.x - s, c.y - s); lineTo(c.x - s + arm, c.y - s)
                moveTo(c.x + s - arm, c.y - s); lineTo(c.x + s, c.y - s); lineTo(c.x + s, c.y - s + arm)
                moveTo(c.x + s, c.y + s - arm); lineTo(c.x + s, c.y + s); lineTo(c.x + s - arm, c.y + s)
                moveTo(c.x - s + arm, c.y + s); lineTo(c.x - s, c.y + s); lineTo(c.x - s, c.y + s - arm)
            }
            drawPath(path, look.accent, style = Stroke(4.dp.toPx()))
            val yy = size.height * y
            drawLine(look.signal.copy(alpha = 0.8f), Offset(c.x - s, yy), Offset(c.x + s, yy), 2.dp.toPx())
        }
    }
    Dim("Supports QR, Automation QR, Data Matrix, Aztec, PDF417, EAN, UPC & Code128.", Modifier.padding(top = 6.dp))
}

private class LumaAnalyzer(val continuous: Boolean, val onHit: (ScanHit) -> Unit) : ImageAnalysis.Analyzer {
    private val decoder = QrDecoder()
    private var buf = ByteArray(0)
    private var rot = ByteArray(0)
    private var done = false

    override fun analyze(image: ImageProxy) {
        if (!continuous && done) { image.close(); return }
        val plane = image.planes[0]
        val w = image.width
        val h = image.height
        val stride = plane.rowStride
        val need = stride * h
        if (buf.size < need) buf = ByteArray(need)
        val b = plane.buffer.apply { rewind() }
        b.get(buf, 0, minOf(b.remaining(), need))
        val rotation = image.imageInfo.rotationDegrees
        image.close()

        var r = decoder.decodeLuma(buf, stride, w, h)
        if (r == null && rotation % 180 != 0) {
            if (rot.size < w * h) rot = ByteArray(w * h)
            for (yy in 0 until h) {
                val row = yy * stride
                for (xx in 0 until w) rot[xx * h + (h - 1 - yy)] = buf[row + xx]
            }
            r = decoder.decodeLuma(rot, h, h, w)
        }
        if (r != null) {
            if (!continuous) done = true
            onHit(ScanHit(r.text, r.barcodeFormat.name))
        }
    }
}
