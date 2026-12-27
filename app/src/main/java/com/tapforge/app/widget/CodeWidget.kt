package com.tapforge.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.RemoteViews
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import com.tapforge.app.MainActivity
import com.tapforge.app.R
import com.tapforge.app.TapForgeApp
import com.tapforge.app.data.Encoding
import com.tapforge.app.data.Library
import com.tapforge.app.data.Payload
import com.tapforge.app.qr.QrRenderer
import com.tapforge.app.ui.Dim
import com.tapforge.app.ui.TermPanel
import com.tapforge.app.ui.theme.LocalLook
import com.tapforge.app.ui.theme.TapForgeTheme
import com.tapforge.app.ui.theme.ThemeRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class CodeWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        ids.forEach { id -> updateWidget(context, manager, id) }
    }

    companion object {
        fun updateWidget(context: Context, manager: AppWidgetManager, widgetId: Int) {
            val prefs = context.getSharedPreferences("tapforge_widgets", Context.MODE_PRIVATE)
            val cardId = prefs.getString("w_$widgetId", null)
            val card = Library.get(context).byId(cardId)
            val views = RemoteViews(context.packageName, R.layout.widget_tapforge)
            views.setTextViewText(R.id.widget_title, card?.name ?: "TapForge")

            val intent = if (card != null) {
                Intent(context, ShowCodeActivity::class.java).apply {
                    putExtra("card_id", card.id)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            } else {
                Intent(context, MainActivity::class.java)
            }
            val pi = PendingIntent.getActivity(context, widgetId, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            views.setOnClickPendingIntent(R.id.widget_root, pi)
            manager.updateAppWidget(widgetId, views)
        }
    }
}

class WidgetConfigActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val widgetId = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        setResult(RESULT_CANCELED)
        val theme = ThemeRepository.get(this).config.value
        val cards = Library.get(this).items.value

        setContent {
            TapForgeTheme(theme) {
                Column(
                    Modifier.fillMaxSize().background(LocalLook.current.bg).verticalScroll(rememberScrollState()).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    TermPanel(title = "Select Card for Widget") {
                        if (cards.isEmpty()) {
                            Dim("Save a card in TapForge first, then add this widget.")
                        } else {
                            cards.forEach { card ->
                                Column(
                                    Modifier.fillMaxWidth().clickable {
                                        getSharedPreferences("tapforge_widgets", MODE_PRIVATE).edit {
                                            putString("w_$widgetId", card.id)
                                        }
                                        CodeWidget.updateWidget(this@WidgetConfigActivity, AppWidgetManager.getInstance(this@WidgetConfigActivity), widgetId)
                                        setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId))
                                        finish()
                                    }.padding(vertical = 10.dp),
                                ) {
                                    Text(card.name, style = MaterialTheme.typography.titleSmall, color = LocalLook.current.accent)
                                    Dim(card.payload.kind.title)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

class ShowCodeActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val cardId = intent.getStringExtra("card_id")
        val card = Library.get(this).byId(cardId) ?: Library.get(this).items.value.firstOrNull()
        if (card == null) {
            finish()
            return
        }
        val app = application as TapForgeApp
        if (card.payload is Payload.Workflow) {
            app.container.taskRunController.runSteps(card.payload.steps, card.name, "WIDGET", card.id)
        }
        val qrText = Encoding.toQrText(card.payload, app.container.taskFactory.catalog())
        setContent {
            var bmp by remember { mutableStateOf<android.graphics.Bitmap?>(null) }
            LaunchedEffect(qrText) {
                bmp = withContext(Dispatchers.Default) {
                    if (qrText.isBlank()) null else runCatching { QrRenderer.render(qrText, card.style, 900).bitmap }.getOrNull()
                }
            }
            Box(Modifier.fillMaxSize().background(Color.White).clickable { finish() }.padding(24.dp), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(card.name, style = MaterialTheme.typography.titleLarge, color = Color.Black)
                    bmp?.let { Image(it.asImageBitmap(), card.name, Modifier.fillMaxWidth(), contentScale = ContentScale.Fit) }
                    Text("Tap anywhere to close", style = MaterialTheme.typography.bodySmall, color = Color.DarkGray)
                }
            }
        }
    }
}
