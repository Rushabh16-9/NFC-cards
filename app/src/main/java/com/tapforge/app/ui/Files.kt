package com.tapforge.app.ui

import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.tapforge.app.BuildConfig
import java.io.File

fun Context.copyText(label: String, text: String) {
    (getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager)
        .setPrimaryClip(ClipData.newPlainText(label, text))
}

fun Context.openUrl(url: String): Boolean = runCatching {
    val normalized = if (url.contains("://")) url else "https://$url"
    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(normalized)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    true
}.getOrDefault(false)

fun Context.shareText(filename: String, mime: String, text: String) {
    val dir = File(cacheDir, "share").apply { mkdirs() }
    val file = File(dir, filename)
    file.writeText(text)
    val uri = FileProvider.getUriForFile(this, "${BuildConfig.APPLICATION_ID}.files", file)
    val send = Intent(Intent.ACTION_SEND).apply {
        type = mime
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_SUBJECT, filename)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    startActivity(Intent.createChooser(send, "Share $filename").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

fun Context.shareBitmap(filename: String, bitmap: Bitmap) {
    val dir = File(cacheDir, "share").apply { mkdirs() }
    val file = File(dir, filename)
    file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    val uri = FileProvider.getUriForFile(this, "${BuildConfig.APPLICATION_ID}.files", file)
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "image/png"
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    startActivity(Intent.createChooser(send, "Share QR Image").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

fun Context.savePngToPictures(filename: String, bitmap: Bitmap): Boolean = runCatching {
    if (Build.VERSION.SDK_INT >= 29) {
        val values = android.content.ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, filename)
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/TapForge")
        }
        val uri = contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return false
        contentResolver.openOutputStream(uri)?.use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        true
    } else {
        val dir = File(getExternalFilesDir(android.os.Environment.DIRECTORY_PICTURES), "TapForge").apply { mkdirs() }
        File(dir, filename).outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        true
    }
}.getOrDefault(false)

fun Context.readUriText(uri: Uri): String? = runCatching {
    contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
}.getOrNull()

fun Context.appLocaleTag(): String =
    (this as? Application)?.resources?.configuration?.locales?.get(0)?.toLanguageTag() ?: "en"
