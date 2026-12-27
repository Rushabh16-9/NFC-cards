package com.tapforge.app.ui

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Nfc
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.tapforge.app.data.Encoding
import com.tapforge.app.data.Payload
import com.tapforge.app.nfc.Emulator
import com.tapforge.app.nfc.NfcMode
import com.tapforge.app.qr.QrRenderer
import com.tapforge.app.qr.QrStyle
import com.tapforge.app.ui.theme.CrtOverlay
import com.tapforge.app.ui.theme.LocalLook
import com.tapforge.app.ui.theme.TapForgeBackground
import com.tapforge.app.ui.theme.reduceMotion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.sign

private fun Tab.icon(): ImageVector = when (this) {
    Tab.HUB -> Icons.Rounded.AutoAwesome
    Tab.CREATE -> Icons.Rounded.Edit
    Tab.SCAN -> Icons.Rounded.QrCodeScanner
    Tab.NFC -> Icons.Rounded.Nfc
    Tab.RULES -> Icons.Rounded.Bookmarks
}

@Composable
fun TapForgeRoot(vm: MainViewModel) {
    val look = LocalLook.current
    val snack = remember { SnackbarHostState() }
    LaunchedEffect(Unit) {
        vm.messages.collect {
            snack.currentSnackbarData?.dismiss()
            snack.showSnackbar(it)
        }
    }

    val emulating = Emulator.state.collectAsState().value != null
    val nfcMode by vm.nfc.mode.collectAsState()

    BackHandler(enabled = vm.kioskCard != null || vm.fullscreen != null || nfcMode != NfcMode.Read || vm.page != null || vm.tab != Tab.HUB || (vm.tagModeOpen && emulating)) {
        when {
            vm.fullscreen != null -> vm.fullscreen = null
            vm.kioskCard != null -> vm.kioskCard = null
            vm.tagModeOpen && emulating -> vm.tagModeOpen = false
            nfcMode != NfcMode.Read -> vm.nfc.toRead()
            vm.page != null -> vm.page = vm.page?.parent
            else -> vm.tab = Tab.HUB
        }
    }

    if (vm.appLocked && vm.settings.appPin.isNotEmpty()) {
        PinLockOverlay(vm.settings.appPin) { vm.appLocked = false }
        return
    }

    Box(Modifier.fillMaxSize()) {
        TapForgeBackground()
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars)) {
            TopBar(vm)
            val scroll = rememberScrollState()
            LaunchedEffect(vm.tab, vm.page) { scroll.scrollTo(0) }
            Column(
                Modifier.weight(1f).fillMaxWidth().imePadding().verticalScroll(scroll).padding(horizontal = 14.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                val still = reduceMotion()
                AnimatedContent(
                    targetState = vm.page to vm.tab,
                    transitionSpec = {
                        if (still) {
                            EnterTransition.None togetherWith ExitTransition.None
                        } else {
                            val dir = (screenRank(targetState.first, targetState.second) - screenRank(initialState.first, initialState.second)).sign
                            (fadeIn(tween(200, delayMillis = 50)) + slideInHorizontally(tween(240)) { it / 12 * dir }) togetherWith
                                (fadeOut(tween(110)) + slideOutHorizontally(tween(240)) { -it / 12 * dir }) using
                                SizeTransform(clip = false) { _, _ -> snap() }
                        }
                    },
                    label = "screen",
                ) { (page, tab) ->
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        when (page) {
                            Page.APPEARANCE -> AppearanceScreen(vm)
                            Page.CUSTOM_COLOURS -> CustomColoursScreen(vm)
                            Page.SETTINGS -> SettingsScreen(vm)
                            null -> when (tab) {
                                Tab.HUB -> HubScreen(vm)
                                Tab.CREATE -> CreateScreen(vm)
                                Tab.SCAN -> ScanScreen(vm)
                                Tab.NFC -> TagsScreen(vm)
                                Tab.RULES -> LibraryRulesScreen(vm)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
            ArmedNfcBar(vm, nfcMode)
            EmulationBar(vm)
            BottomBar(vm)
        }

        // Floating Mini-QR while scrolling CreateScreen
        if (vm.page == null && vm.tab == Tab.CREATE && vm.output == Output.QR && vm.previewOffscreen && vm.liveQr?.bitmap != null) {
            val bmp = vm.liveQr!!.bitmap!!
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .padding(top = 60.dp, end = 12.dp)
                    .size(92.dp)
                    .clip(look.controlShape)
                    .background(look.panel)
                    .border(1.dp, look.accent, look.controlShape)
                    .clickable {
                        val txt = Encoding.toQrText(vm.payload, vm.taskCatalog)
                        if (txt.isNotBlank()) vm.fullscreen = txt to vm.style
                    }
                    .padding(6.dp),
            ) {
                Image(bmp.asImageBitmap(), "Mini QR", Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
            }
        }

        SnackbarHost(snack, Modifier.align(Alignment.BottomCenter).padding(bottom = 110.dp))
        CrtOverlay()

        if (vm.tagModeOpen) TagModeOverlay(vm)
        vm.fullscreen?.let { (txt, st) -> FullscreenQrOverlay(txt, st, vm.settings.qrMaxBrightness) { vm.fullscreen = null } }
        vm.kioskCard?.let { card ->
            val qr = remember(card) { Encoding.toQrText(card.payload, vm.taskCatalog) }
            KioskOverlay(card.name, qr, card.style) { vm.kioskCard = null }
        }
        vm.popupBanner?.let { (title, msg) ->
            AlertDialog(
                onDismissRequest = { vm.popupBanner = null },
                title = { Text(title.uppercase(), color = look.accent) },
                text = { Text(msg) },
                confirmButton = { TextButton(onClick = { vm.popupBanner = null }) { Text("OK", color = look.accent) } },
            )
        }
        DangerousTaskDialog(vm.container.taskConfirmations)
    }
}

private fun screenRank(page: Page?, tab: Tab): Int = when (page) {
    null -> tab.ordinal
    Page.APPEARANCE -> 10
    Page.CUSTOM_COLOURS -> 11
    Page.SETTINGS -> 12
}

@Composable
private fun TopBar(vm: MainViewModel) {
    val look = LocalLook.current
    val title = when (vm.page) {
        Page.APPEARANCE -> "Appearance"
        Page.CUSTOM_COLOURS -> "Custom Palette"
        Page.SETTINGS -> "Settings"
        null -> when (vm.tab) {
            Tab.HUB -> "TapForge"
            Tab.CREATE -> "Card Studio"
            Tab.SCAN -> "Scanner"
            Tab.NFC -> "NFC & Flipper"
            Tab.RULES -> "Vault & Rules"
        }
    }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (vm.page != null) {
            IconButton({ vm.page = vm.page?.parent }, Modifier.size(36.dp)) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", tint = look.accent)
            }
            Spacer(Modifier.width(6.dp))
        } else {
            TapForgeMark(Modifier.size(28.dp))
            Spacer(Modifier.width(10.dp))
        }
        Text(title.uppercase(), style = glowing(MaterialTheme.typography.titleLarge), color = look.accent, maxLines = 1, overflow = TextOverflow.Ellipsis)
        BlinkCursor()
        Spacer(Modifier.weight(1f))
        IconButton({ vm.page = if (vm.page == Page.APPEARANCE) null else Page.APPEARANCE }, Modifier.size(38.dp)) {
            Icon(Icons.Rounded.Palette, "Appearance", tint = if (vm.page == Page.APPEARANCE) look.accent else look.dim)
        }
        IconButton({ vm.page = if (vm.page == Page.SETTINGS) null else Page.SETTINGS }, Modifier.size(38.dp)) {
            Icon(Icons.Rounded.Settings, "Settings", tint = if (vm.page == Page.SETTINGS) look.accent else look.dim)
        }
    }
}

/** Distinct custom TapForge hexagonal NFC-wave + QR-node emblem (never reuses EMITT logo). */
@Composable
private fun TapForgeMark(modifier: Modifier = Modifier) {
    val look = LocalLook.current
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val hex = Path().apply {
            moveTo(w * 0.5f, h * 0.05f)
            lineTo(w * 0.92f, h * 0.28f)
            lineTo(w * 0.92f, h * 0.72f)
            lineTo(w * 0.5f, h * 0.95f)
            lineTo(w * 0.08f, h * 0.72f)
            lineTo(w * 0.08f, h * 0.28f)
            close()
        }
        drawPath(hex, look.accent, style = Stroke(2.dp.toPx()))
        drawCircle(look.signal, w * 0.16f, Offset(w * 0.5f, h * 0.5f))
        drawLine(look.accent, Offset(w * 0.5f, h * 0.22f), Offset(w * 0.5f, h * 0.34f), 2.dp.toPx())
        drawLine(look.accent, Offset(w * 0.5f, h * 0.66f), Offset(w * 0.5f, h * 0.78f), 2.dp.toPx())
    }
}

@Composable
private fun BottomBar(vm: MainViewModel) {
    val look = LocalLook.current
    Row(
        Modifier
            .fillMaxWidth()
            .background(look.panel)
            .border(1.dp, look.accent.copy(alpha = 0.3f))
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(horizontal = 6.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
    ) {
        Tab.entries.forEach { t ->
            val selected = vm.page == null && vm.tab == t
            Column(
                Modifier
                    .weight(1f)
                    .clip(look.controlShape)
                    .background(if (selected) look.accent.copy(alpha = 0.18f) else Color.Transparent)
                    .clickable { vm.page = null; vm.tab = t }
                    .padding(vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(t.icon(), t.title, Modifier.size(20.dp), tint = if (selected) look.accent else look.dim)
                Spacer(Modifier.height(2.dp))
                Text(t.title.uppercase(), style = MaterialTheme.typography.labelSmall, color = if (selected) look.accent else look.dim, maxLines = 1)
            }
        }
    }
}

@Composable
private fun ArmedNfcBar(vm: MainViewModel, mode: NfcMode) {
    if (mode == NfcMode.Read) return
    val look = LocalLook.current
    Row(
        Modifier
            .fillMaxWidth()
            .background(look.accent.copy(alpha = 0.2f))
            .border(1.dp, look.accent)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.Nfc, null, tint = look.accent)
        Spacer(Modifier.width(8.dp))
        Text("TAP NFC TAG: $mode", style = MaterialTheme.typography.labelMedium, color = look.ink, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        TextButton(onClick = { vm.nfc.toRead() }) { Text("CANCEL", color = look.accent) }
    }
}

@Composable
private fun EmulationBar(vm: MainViewModel) {
    val emu by Emulator.state.collectAsState()
    val state = emu ?: return
    val look = LocalLook.current
    Row(
        Modifier
            .fillMaxWidth()
            .background(look.signal.copy(alpha = 0.18f))
            .border(1.dp, look.signal)
            .clickable { vm.tagModeOpen = true }
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("BEING TAG: ${state.label} (${state.reads} reads)", style = MaterialTheme.typography.labelMedium, color = look.signal, modifier = Modifier.weight(1f))
        TextButton(onClick = { vm.stopEmulating() }) { Text("STOP", color = look.fail) }
    }
}

@Composable
private fun TagModeOverlay(vm: MainViewModel) {
    val look = LocalLook.current
    val emu by Emulator.state.collectAsState()
    val state = emu ?: return
    Box(
        Modifier.fillMaxSize().background(look.bg.copy(alpha = 0.96f)).padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        TermPanel(title = "Phone-as-Tag Active (HCE Type 4)") {
            KvRow("Label", state.label)
            KvRow("Payload Size", "${state.ndef.size} bytes")
            KvRow("Complete Reads", "${state.reads}")
            if (state.apduLog.isNotEmpty()) {
                SectionLabel("Recent APDU Exchange")
                state.apduLog.take(6).forEach { Dim(it) }
            }
            ButtonRow {
                TermButton("Minimize", { vm.tagModeOpen = false }, Modifier.weight(1f))
                TermButton("Stop Emulating", { vm.stopEmulating() }, Modifier.weight(1f), danger = true, primary = true)
            }
        }
    }
}

@Composable
private fun FullscreenQrOverlay(text: String, style: QrStyle, maxBright: Boolean, onClose: () -> Unit) {
    val view = LocalView.current
    val activity = view.context as? Activity
    if (maxBright && activity != null) {
        DisposableEffect(Unit) {
            val lp = activity.window.attributes
            val prev = lp.screenBrightness
            activity.window.attributes = lp.apply { screenBrightness = 1f }
            onDispose { activity.window.attributes = lp.apply { screenBrightness = prev } }
        }
    }
    var bmp by remember(text, style) { mutableStateOf<android.graphics.Bitmap?>(null) }
    LaunchedEffect(text, style) {
        bmp = withContext(Dispatchers.Default) { runCatching { QrRenderer.render(text, style, 1024).bitmap }.getOrNull() }
    }
    Box(
        Modifier.fillMaxSize().background(Color.White).clickable(onClick = onClose).padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        bmp?.let { Image(it.asImageBitmap(), "Fullscreen QR", Modifier.fillMaxWidth(), contentScale = ContentScale.Fit) }
        IconButton(onClick = onClose, Modifier.align(Alignment.TopEnd).windowInsetsPadding(WindowInsets.statusBars)) {
            Icon(Icons.Rounded.Close, "Close", tint = Color.Black)
        }
    }
}

@Composable
private fun KioskOverlay(title: String, qrText: String, style: QrStyle, onExit: () -> Unit) {
    val look = LocalLook.current
    var bmp by remember(qrText, style) { mutableStateOf<android.graphics.Bitmap?>(null) }
    LaunchedEffect(qrText, style) {
        bmp = withContext(Dispatchers.Default) { runCatching { QrRenderer.render(qrText, style, 900).bitmap }.getOrNull() }
    }
    Box(
        Modifier.fillMaxSize().background(look.bg).padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(title.uppercase(), style = glowing(MaterialTheme.typography.headlineSmall), color = look.accent)
            bmp?.let {
                Box(Modifier.size(300.dp).clip(look.panelShape).background(Color.White).padding(12.dp)) {
                    Image(it.asImageBitmap(), "Kiosk QR", Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                }
            }
            Dim("KIOSK PRESENTATION MODE · Tap button below to exit")
            TermButton("Exit Kiosk", onExit, danger = true)
        }
    }
}

@Composable
private fun PinLockOverlay(expectedPin: String, onUnlock: () -> Unit) {
    val look = LocalLook.current
    var pin by remember { mutableStateOf("") }
    var err by remember { mutableStateOf(false) }
    Box(
        Modifier.fillMaxSize().background(look.bg).padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        TermPanel(title = "TapForge Locked") {
            Dim("Enter your PIN to access your automation cards & trigger rules.")
            TermField(pin, { pin = it; err = false }, "PIN Code", keyboard = KeyboardType.NumberPassword, password = true, isError = err)
            if (err) StatusLine(Status.FAIL, "Incorrect PIN")
            ButtonRow {
                TermButton("Unlock", {
                    if (pin == expectedPin) onUnlock() else err = true
                }, Modifier.weight(1f), primary = true)
            }
        }
    }
}

@Composable
private fun DangerousTaskDialog(confirmations: com.tapforge.app.tasks.TaskConfirmationController) {
    val pending by confirmations.pending.collectAsState()
    val request = pending ?: return
    val look = LocalLook.current
    AlertDialog(
        onDismissRequest = { confirmations.resolve(false) },
        icon = { Icon(Icons.Rounded.Warning, null, tint = look.fail) },
        title = { Text("RUN PRIVILEGED TASK?", color = look.fail) },
        text = {
            Text("\"${request.descriptor.label}\" executes a privileged or destructive action (${request.descriptor.mimeType}). Only continue if you trust this tag or QR code.")
        },
        confirmButton = { TextButton(onClick = { confirmations.resolve(true) }) { Text("RUN", color = look.fail) } },
        dismissButton = { TextButton(onClick = { confirmations.resolve(false) }) { Text("CANCEL", color = look.dim) } },
    )
}
