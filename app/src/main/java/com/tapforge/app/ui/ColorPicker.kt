package com.tapforge.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.tapforge.app.ui.theme.LocalLook

@Composable
fun ColorSwatchRow(label: String, color: Long, onPick: (Long) -> Unit) {
    val look = LocalLook.current
    var open by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().clickable { open = true }.padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Text("#%06X".format(0xFFFFFF and color.toInt()), style = MaterialTheme.typography.labelMedium, color = look.dim, modifier = Modifier.padding(end = 10.dp))
        Box(
            Modifier.size(30.dp)
                .clip(look.controlShape)
                .background(Color(color))
                .border(1.dp, look.ink.copy(alpha = 0.5f), look.controlShape),
        )
    }
    if (open) {
        ColorPickerDialog(initial = color, title = label, onDismiss = { open = false }) { chosen ->
            open = false
            onPick(chosen)
        }
    }
}

@Composable
fun ColorPickerDialog(
    initial: Long,
    title: String,
    onDismiss: () -> Unit,
    onConfirm: (Long) -> Unit,
) {
    val look = LocalLook.current
    val hsv = remember {
        FloatArray(3).also { android.graphics.Color.colorToHSV(initial.toInt(), it) }
    }
    var hue by remember { mutableFloatStateOf(hsv[0]) }
    var sat by remember { mutableFloatStateOf(hsv[1]) }
    var value by remember { mutableFloatStateOf(hsv[2]) }
    val current = remember(hue, sat, value) {
        (0xFF000000L or (android.graphics.Color.HSVToColor(floatArrayOf(hue, sat, value)).toLong() and 0xFFFFFFL))
    }
    var hex by remember(current) { mutableStateOf("%06X".format(0xFFFFFF and current.toInt())) }

    val presets = listOf(
        0xFFFFFFFFL, 0xFF000000L, 0xFF12081FL, 0xFFFF3DCBL, 0xFF3DF0FFL,
        0xFF7AA2FFL, 0xFFFFD166L, 0xFF3DFF8FL, 0xFFFFB000L, 0xFFFF3B3BL,
        0xFFB47CFFL, 0xFF0077B6L,
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title.uppercase(), color = look.accent) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(Modifier.size(44.dp).clip(look.controlShape).background(Color(current)).border(1.dp, look.ink.copy(alpha = 0.5f), look.controlShape))
                    TermField(hex, { s ->
                        hex = s.uppercase().take(6)
                        hex.toLongOrNull(16)?.takeIf { hex.length == 6 }?.let { rgb ->
                            val next = FloatArray(3)
                            android.graphics.Color.colorToHSV((0xFF000000L or rgb).toInt(), next)
                            hue = next[0]; sat = next[1]; value = next[2]
                        }
                    }, "Hex RGB", mono = true, modifier = Modifier.weight(1f))
                }
                SliderRow("Hue", hue, 0f..360f, { hue = it }, { "${it.toInt()}°" })
                SliderRow("Saturation", sat, 0f..1f, { sat = it }, { "${(it * 100).toInt()}%" })
                SliderRow("Brightness", value, 0f..1f, { value = it }, { "${(it * 100).toInt()}%" })
                // Hue strip preview
                Canvas(
                    Modifier.fillMaxWidth().height(18.dp).clip(look.controlShape)
                        .pointerInput(Unit) { detectTapGestures { off -> hue = (off.x / size.width).coerceIn(0f, 1f) * 360f } }
                        .pointerInput(Unit) { detectDragGestures { ch, _ -> hue = (ch.position.x / size.width).coerceIn(0f, 1f) * 360f } },
                ) {
                    val stops = List(7) { i -> Color.hsv(i * 60f, 1f, 1f) }
                    drawRect(Brush.horizontalGradient(stops))
                    val px = (hue / 360f) * size.width
                    drawCircle(Color.White, 7.dp.toPx(), Offset(px, size.height / 2))
                }
                Spacer(Modifier.height(4.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    presets.take(6).forEach { p ->
                        Box(
                            Modifier.size(26.dp).clip(CircleShape).background(Color(p))
                                .border(1.dp, look.dim, CircleShape)
                                .clickable {
                                    val arr = FloatArray(3)
                                    android.graphics.Color.colorToHSV(p.toInt(), arr)
                                    hue = arr[0]; sat = arr[1]; value = arr[2]
                                },
                        )
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    presets.drop(6).forEach { p ->
                        Box(
                            Modifier.size(26.dp).clip(CircleShape).background(Color(p))
                                .border(1.dp, look.dim, CircleShape)
                                .clickable {
                                    val arr = FloatArray(3)
                                    android.graphics.Color.colorToHSV(p.toInt(), arr)
                                    hue = arr[0]; sat = arr[1]; value = arr[2]
                                },
                        )
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onConfirm(current) }) { Text("APPLY", color = look.accent) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("CANCEL", color = look.dim) } },
    )
}
