package com.tapforge.app.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import com.google.zxing.WriterException
import com.tapforge.app.qr.CardFrame
import com.tapforge.app.qr.QrDecoder
import com.tapforge.app.qr.QrRenderer
import com.tapforge.app.qr.QrStyle
import com.tapforge.app.ui.theme.LocalLook
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class QrHealth(
    val bitmap: Bitmap?,
    val version: Int,
    val modules: Int,
    val selfTested: Boolean,
    val contrast: Double,
    val warnings: List<String>,
)

@Composable
fun rememberQr(text: String, style: QrStyle, previewSize: Int = 640): QrHealth? {
    var health by remember { mutableStateOf<QrHealth?>(null) }
    LaunchedEffect(text, style) {
        if (text.isEmpty()) {
            health = null
            return@LaunchedEffect
        }
        health = withContext(Dispatchers.Default) {
            try {
                val rendered = QrRenderer.render(text, style, previewSize)
                val rawForTest = if (style.frame == CardFrame.NONE) rendered.bitmap else QrRenderer.renderRawCode(text, style, 512).bitmap
                val ok = QrDecoder.selfTest(rawForTest, text)
                val ratio = QrRenderer.contrastRatio(style.fg, if (style.transparentBg) 0xFFFFFFFFL else style.bg)
                val warns = buildList {
                    if (!ok) add("Self-test scan failed: increase quiet zone, contrast, or reduce badge size")
                    if (ratio < 3.0) add("Low contrast (${"%.1f".format(ratio)}:1): cameras may struggle")
                    if (style.quietZone < 2) add("Quiet zone < 2 modules may fail on light backgrounds")
                    if (rendered.version >= 18) add("Dense QR (V${rendered.version}): use >= 720px when printing")
                }
                QrHealth(rendered.bitmap, rendered.version, rendered.modules, ok, ratio, warns)
            } catch (_: WriterException) {
                QrHealth(null, 0, 0, false, 1.0, listOf("Payload too large for a QR code"))
            }
        }
    }
    return health
}

@Composable
fun QrPreview(health: QrHealth?, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) {
    val look = LocalLook.current
    Box(
        modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .clip(look.controlShape)
            .background(Color.Transparent)
            .border(1.dp, look.dim.copy(alpha = 0.4f), look.controlShape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        Checkerboard()
        val bmp = health?.bitmap
        if (bmp != null) {
            Image(
                bmp.asImageBitmap(),
                contentDescription = "QR preview",
                modifier = Modifier.fillMaxSize().padding(10.dp),
                contentScale = ContentScale.Fit,
            )
        } else {
            Text(
                health?.warnings?.firstOrNull() ?: "Enter payload or add tasks to generate QR",
                style = MaterialTheme.typography.bodyMedium,
                color = look.dim,
                modifier = Modifier.padding(20.dp),
            )
        }
    }
    if (health != null && health.bitmap != null) {
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val scanOk = health.selfTested
            StatusBadge(if (scanOk) "SELF-TEST PASS" else "SELF-TEST FAIL", if (scanOk) look.ok else look.fail)
            val c = health.contrast
            StatusBadge("CONTRAST ${"%.1f".format(c)}:1", if (c >= 4.5) look.ok else if (c >= 3.0) look.warn else look.fail)
            StatusBadge("V${health.version} (${health.modules}×${health.modules})", look.signal)
        }
        health.warnings.forEach { w ->
            StatusLine(Status.WARN, w)
        }
    }
}

@Composable
fun StatusBadge(text: String, color: Color) {
    Box(
        Modifier
            .clip(LocalLook.current.controlShape)
            .background(color.copy(alpha = 0.16f))
            .border(1.dp, color.copy(alpha = 0.65f), LocalLook.current.controlShape)
            .padding(horizontal = 8.dp, vertical = 3.dp),
    ) {
        Text(text, style = MaterialTheme.typography.labelSmall, color = color)
    }
}

@Composable
private fun Checkerboard() {
    Canvas(Modifier.fillMaxSize()) {
        val cell = 14.dp.toPx()
        val cols = (size.width / cell).toInt() + 1
        val rows = (size.height / cell).toInt() + 1
        val light = Color(0xFF2B2B33)
        val dark = Color(0xFF202028)
        for (r in 0 until rows) for (c in 0 until cols) {
            drawRect(if ((r + c) % 2 == 0) light else dark, Offset(c * cell, r * cell), Size(cell, cell))
        }
    }
}
