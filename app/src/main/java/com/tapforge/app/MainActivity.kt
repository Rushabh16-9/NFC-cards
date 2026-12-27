package com.tapforge.app

import android.Manifest
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.nfc.NfcAdapter
import android.nfc.cardemulation.CardEmulation
import android.os.Build
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.getValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.tapforge.app.data.Encoding
import com.tapforge.app.nfc.EmulationService
import com.tapforge.app.nfc.Emulator
import com.tapforge.app.ui.MainViewModel
import com.tapforge.app.ui.Tab
import com.tapforge.app.ui.TapForgeRoot
import com.tapforge.app.ui.theme.TapForgeTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {
    private val vm: MainViewModel by viewModels()
    private var nfc: NfcAdapter? = null
    private val askNotifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        nfc = NfcAdapter.getDefaultAdapter(this)
        handleIncomingIntent(intent)

        setContent {
            val config by vm.themes.config.collectAsStateWithLifecycle()
            TapForgeTheme(config) { TapForgeRoot(vm) }
        }

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.RESUMED) {
                Emulator.state.map { it != null }.distinctUntilChanged().collect { applyNfcMode(it) }
            }
        }

        if (Build.VERSION.SDK_INT >= 33 && !vm.settings.askedNotifications &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            vm.settings.askedNotifications = true
            askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        if (intent.action == Intent.ACTION_SEND) {
            val text = intent.getStringExtra(Intent.EXTRA_TEXT)?.takeIf { it.isNotBlank() } ?: return
            vm.newDraft(Encoding.parse(text, vm.taskCatalog))
            vm.page = null
            vm.tab = Tab.CREATE
            return
        }
        when (intent.data?.host) {
            "scan" -> { vm.page = null; vm.tab = Tab.SCAN }
            "create", "studio" -> { vm.page = null; vm.tab = Tab.CREATE }
            "nfc" -> { vm.page = null; vm.tab = Tab.NFC }
            "run" -> {
                val raw = intent.dataString ?: return
                val wf = vm.taskRunner.detectFromQr(raw)
                if (wf != null) {
                    vm.taskRunner.run(wf.records, wf.name.ifBlank { "Deep-Link Automation" }, "DEEP_LINK", raw.take(48))
                }
            }
        }
    }

    override fun onPause() {
        super.onPause()
        runCatching { nfc?.disableReaderMode(this) }
        runCatching { nfc?.let { CardEmulation.getInstance(it).unsetPreferredService(this) } }
    }

    private fun applyNfcMode(emulating: Boolean) {
        val adapter = nfc?.takeIf { it.isEnabled } ?: return
        if (emulating) {
            runCatching { adapter.disableReaderMode(this) }
            lifecycleScope.launch {
                val ce = CardEmulation.getInstance(adapter)
                val service = ComponentName(this@MainActivity, EmulationService::class.java)
                repeat(20) {
                    if (!lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) || Emulator.state.value == null) return@launch
                    val ok = runCatching { ce.setPreferredService(this@MainActivity, service) }.getOrDefault(false)
                    if (ok) return@launch
                    delay(250)
                }
            }
        } else {
            runCatching { CardEmulation.getInstance(adapter).unsetPreferredService(this) }
            adapter.enableReaderMode(
                this,
                { tag -> vm.onTag(tag) },
                NfcAdapter.FLAG_READER_NFC_A or NfcAdapter.FLAG_READER_NFC_B or NfcAdapter.FLAG_READER_NFC_F or NfcAdapter.FLAG_READER_NFC_V,
                Bundle().apply { putInt(NfcAdapter.EXTRA_READER_PRESENCE_CHECK_DELAY, 250) },
            )
        }
    }
}
