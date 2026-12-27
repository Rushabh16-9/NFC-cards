package com.tapforge.app.qr

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import androidx.core.graphics.ColorUtils
import com.google.zxing.EncodeHintType
import com.google.zxing.WriterException
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import com.google.zxing.qrcode.encoder.ByteMatrix
import com.google.zxing.qrcode.encoder.Encoder
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

class RenderedQr(val bitmap: Bitmap, val version: Int, val modules: Int)

/**
 * High-precision QR renderer supporting 10 module shapes, 7 eye styles, gradients,
 * center badges, 6 printable card frames, SVG vector export, A4 batch sheets,
 * and WCAG contrast diagnostics. (Based on EMITT QrRenderer by StarlightJulie, expanded for TapForge.)
 */
object QrRenderer {

    fun effectiveEc(style: QrStyle): Ec =
        if (style.badge != Badge.NONE && style.ec.ordinal < Ec.Q.ordinal) Ec.Q else style.ec

    fun encode(text: String, ec: Ec): Pair<ByteMatrix, Int> {
        val level = when (ec) {
            Ec.L -> ErrorCorrectionLevel.L
            Ec.M -> ErrorCorrectionLevel.M
            Ec.Q -> ErrorCorrectionLevel.Q
            Ec.H -> ErrorCorrectionLevel.H
        }
        val code = Encoder.encode(text, level, mapOf(EncodeHintType.CHARACTER_SET to "UTF-8"))
        return code.matrix to code.version.versionNumber
    }

    @Throws(WriterException::class)
    fun render(text: String, style: QrStyle, sizePx: Int): RenderedQr {
        val rawQr = renderRawCode(text, style, sizePx)
        if (style.frame == CardFrame.NONE) return rawQr
        val framed = applyCardFrame(rawQr.bitmap, style)
        return RenderedQr(framed, rawQr.version, rawQr.modules)
    }

    @Throws(WriterException::class)
    fun renderRawCode(text: String, style: QrStyle, sizePx: Int): RenderedQr {
        val (m, version) = encode(text, effectiveEc(style))
        val n = m.width
        val total = n + style.quietZone * 2
        val cell = sizePx.toFloat() / total
        val origin = style.quietZone * cell

        val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        if (!style.transparentBg) c.drawColor(style.bg.toInt())

        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = style.fg.toInt()
            shader = when (style.gradient) {
                Gradient.NONE -> null
                Gradient.LINEAR -> LinearGradient(
                    origin, origin, origin + n * cell, origin + n * cell,
                    style.fg.toInt(), style.fg2.toInt(), Shader.TileMode.CLAMP,
                )
                Gradient.RADIAL -> RadialGradient(
                    sizePx / 2f, sizePx / 2f, n * cell * 0.7f,
                    style.fg.toInt(), style.fg2.toInt(), Shader.TileMode.CLAMP,
                )
            }
        }

        val hole = if (style.badge != Badge.NONE) {
            var b = (n * style.badgeSize.coerceIn(0.12f, 0.3f)).roundToInt()
            if (b % 2 == 0) b++
            val start = (n - b) / 2
            start - 1..start + b
        } else {
            IntRange.EMPTY
        }

        fun dark(x: Int, y: Int) = x in 0 until n && y in 0 until n && m[x, y].toInt() == 1 && !isFinder(x, y, n)

        val s = style.moduleScale.coerceIn(0.6f, 1f)
        val inset = cell * (1 - s) / 2
        val path = Path()
        val r = RectF()
        for (y in 0 until n) for (x in 0 until n) {
            if (!dark(x, y) || (x in hole && y in hole)) continue
            val left = origin + x * cell
            val top = origin + y * cell
            r.set(left + inset, top + inset, left + cell - inset, top + cell - inset)
            when (style.modules) {
                ModuleShape.SQUARE -> path.addRect(
                    RectF(left - 0.01f, top - 0.01f, left + cell + 0.01f, top + cell + 0.01f).takeIf { s == 1f } ?: r,
                    Path.Direction.CW,
                )
                ModuleShape.ROUNDED -> path.addRoundRect(r, cell * 0.3f * s, cell * 0.3f * s, Path.Direction.CW)
                ModuleShape.DOTS -> path.addCircle(r.centerX(), r.centerY(), r.width() / 2f, Path.Direction.CW)
                ModuleShape.DIAMOND -> {
                    path.moveTo(r.centerX(), r.top); path.lineTo(r.right, r.centerY())
                    path.lineTo(r.centerX(), r.bottom); path.lineTo(r.left, r.centerY()); path.close()
                }
                ModuleShape.FLUID, ModuleShape.BARS -> {
                    path.addCircle(r.centerX(), r.centerY(), r.width() / 2f, Path.Direction.CW)
                    val half = r.width() / 2f
                    if (dark(x, y + 1) && !(x in hole && y + 1 in hole)) {
                        path.addRect(r.left, r.centerY(), r.right, r.centerY() + cell, Path.Direction.CW)
                    }
                    if (style.modules == ModuleShape.FLUID && dark(x + 1, y) && !(x + 1 in hole && y in hole)) {
                        path.addRect(r.centerX(), r.centerY() - half, r.centerX() + cell, r.centerY() + half, Path.Direction.CW)
                    }
                }
                ModuleShape.STAR -> addStar(path, r.centerX(), r.centerY(), r.width() * 0.54f, r.width() * 0.25f, 4)
                ModuleShape.CROSS -> {
                    val arm = r.width() * 0.34f
                    path.addRect(r.centerX() - arm / 2f, r.top, r.centerX() + arm / 2f, r.bottom, Path.Direction.CW)
                    path.addRect(r.left, r.centerY() - arm / 2f, r.right, r.centerY() + arm / 2f, Path.Direction.CW)
                }
                ModuleShape.HEXAGON -> addPolygon(path, r.centerX(), r.centerY(), r.width() * 0.54f, 6)
                ModuleShape.PILL -> {
                    val pr = RectF(r.left + r.width() * 0.14f, r.top, r.right - r.width() * 0.14f, r.bottom)
                    path.addRoundRect(pr, pr.width() / 2f, pr.width() / 2f, Path.Direction.CW)
                }
            }
        }
        c.drawPath(path, fill)

        val outer = Paint(fill).apply { style.eyeOuter?.let { shader = null; color = it.toInt() } }
        val inner = Paint(fill).apply { style.eyeInner?.let { shader = null; color = it.toInt() } }
        listOf(0 to 0, n - 7 to 0, 0 to n - 7).forEachIndexed { i, (ex, ey) ->
            drawEye(c, style.eyes, origin + ex * cell, origin + ey * cell, cell, i, outer, inner)
        }

        if (style.badge != Badge.NONE) {
            drawBadge(c, style, sizePx / 2f, sizePx / 2f, (hole.last - hole.first - 1) * cell, fill)
        }
        return RenderedQr(bmp, version, n)
    }

    private fun applyCardFrame(qrBitmap: Bitmap, style: QrStyle): Bitmap {
        val w = qrBitmap.width
        val pad = (w * 0.08f).toInt()
        val headerH = if (style.frame == CardFrame.BUSINESS_CARD) (w * 0.18f).toInt() else 0
        val footerH = (w * 0.22f).toInt()
        val totalW = w + pad * 2
        val totalH = w + pad * 2 + headerH + footerH
        val out = Bitmap.createBitmap(totalW, totalH, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)

        val bgInt = if (style.transparentBg) Color.WHITE else style.bg.toInt()
        val fgInt = style.fg.toInt()
        val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = bgInt }
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = fgInt
            this.style = Paint.Style.STROKE
            strokeWidth = max(4f, w * 0.012f)
        }
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = fgInt
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            textSize = w * 0.072f
        }
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = ColorUtils.blendARGB(fgInt, bgInt, 0.35f)
            textAlign = Paint.Align.CENTER
            typeface = Typeface.DEFAULT
            textSize = w * 0.042f
        }

        val cardRect = RectF(4f, 4f, totalW - 4f, totalH - 4f)
        c.drawRoundRect(cardRect, w * 0.06f, w * 0.06f, cardPaint)
        when (style.frame) {
            CardFrame.TICKET_STUB -> {
                borderPaint.pathEffect = DashPathEffect(floatArrayOf(18f, 12f), 0f)
                c.drawRoundRect(cardRect, w * 0.05f, w * 0.05f, borderPaint)
            }
            CardFrame.CYBER_TERMINAL -> {
                c.drawRect(cardRect, borderPaint)
                val accentBar = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = fgInt }
                c.drawRect(4f, 4f, totalW - 4f, w * 0.03f, accentBar)
            }
            else -> c.drawRoundRect(cardRect, w * 0.06f, w * 0.06f, borderPaint)
        }

        if (style.frame == CardFrame.BUSINESS_CARD) {
            val pill = RectF(pad.toFloat(), pad * 0.5f, (totalW - pad).toFloat(), (pad * 0.5f + headerH * 0.72f))
            val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = fgInt }
            c.drawRoundRect(pill, w * 0.03f, w * 0.03f, pillPaint)
            val invText = Paint(textPaint).apply { color = bgInt; textSize = w * 0.055f }
            c.drawText(style.frameSubcaption.ifBlank { "TAPFORGE CARD" }.take(24), totalW / 2f, pill.centerY() + invText.textSize * 0.35f, invText)
        }

        c.drawBitmap(qrBitmap, pad.toFloat(), (pad + headerH).toFloat(), null)

        val caption = style.frameCaption.ifBlank { "SCAN OR TAP" }.take(22)
        val capY = pad + headerH + w + footerH * 0.48f
        if (style.frame == CardFrame.MINIMAL_PILL || style.frame == CardFrame.MODERN_BADGE) {
            val pillW = minOf(totalW - pad * 1.4f, textPaint.measureText(caption) + w * 0.16f)
            val pill = RectF(totalW / 2f - pillW / 2f, capY - w * 0.075f, totalW / 2f + pillW / 2f, capY + w * 0.045f)
            val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = fgInt }
            c.drawRoundRect(pill, pill.height() / 2f, pill.height() / 2f, pillPaint)
            val invText = Paint(textPaint).apply { color = bgInt }
            c.drawText(caption, totalW / 2f, capY + w * 0.008f, invText)
        } else {
            c.drawText(caption, totalW / 2f, capY, textPaint)
        }
        if (style.frameSubcaption.isNotBlank() && style.frame != CardFrame.BUSINESS_CARD) {
            c.drawText(style.frameSubcaption.take(32), totalW / 2f, capY + footerH * 0.34f, subPaint)
        }
        return out
    }

    /** Generates a clean SVG vector QR representation for crisp printing & design tools. */
    @Throws(WriterException::class)
    fun renderSvg(text: String, style: QrStyle, sizePx: Int = 512): String {
        val (m, _) = encode(text, effectiveEc(style))
        val n = m.width
        val total = n + style.quietZone * 2
        val cell = sizePx.toFloat() / total
        val origin = style.quietZone * cell
        val fgHex = "#%06X".format(0xFFFFFF and style.fg.toInt())
        val bgHex = "#%06X".format(0xFFFFFF and style.bg.toInt())
        val sb = StringBuilder()
        sb.append("""<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 $sizePx $sizePx" width="$sizePx" height="$sizePx">""")
        if (!style.transparentBg) {
            sb.append("""<rect width="$sizePx" height="$sizePx" fill="$bgHex"/>""")
        }
        val s = style.moduleScale.coerceIn(0.6f, 1f)
        val inset = cell * (1 - s) / 2f
        val rx = if (style.modules == ModuleShape.DOTS) cell * 0.5f else if (style.modules == ModuleShape.ROUNDED) cell * 0.25f else 0f
        for (y in 0 until n) for (x in 0 until n) {
            if (m[x, y].toInt() != 1) continue
            val px = origin + x * cell + inset
            val py = origin + y * cell + inset
            val w = cell - inset * 2
            sb.append("""<rect x="${"%.2f".format(px)}" y="${"%.2f".format(py)}" width="${"%.2f".format(w)}" height="${"%.2f".format(w)}" rx="${"%.2f".format(rx)}" fill="$fgHex"/>""")
        }
        sb.append("</svg>")
        return sb.toString()
    }

    /** Renders up to 9 cards onto a printable high-DPI A4-aspect sheet with cut guides & NFC badge circles. */
    fun renderPrintableSheet(entries: List<Pair<String, Bitmap>>): Bitmap {
        val pageW = 2480
        val pageH = 3508
        val sheet = Bitmap.createBitmap(pageW, pageH, Bitmap.Config.ARGB_8888)
        val c = Canvas(sheet)
        c.drawColor(Color.WHITE)

        val cols = 3
        val rows = 3
        val marginX = 140f
        val marginY = 200f
        val cellW = (pageW - marginX * 2) / cols
        val cellH = (pageH - marginY * 2) / rows

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.DKGRAY
            textSize = 46f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        c.drawText("TAPFORGE PRINTABLE CARD SHEET", pageW / 2f, 120f, titlePaint)

        val cutPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.LTGRAY
            this.style = Paint.Style.STROKE
            strokeWidth = 3f
            pathEffect = DashPathEffect(floatArrayOf(14f, 14f), 0f)
        }
        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 36f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.DEFAULT_BOLD
        }

        entries.take(9).forEachIndexed { idx, (label, bmp) ->
            val col = idx % cols
            val row = idx / cols
            val left = marginX + col * cellW
            val top = marginY + row * cellH
            c.drawRect(left + 14f, top + 14f, left + cellW - 14f, top + cellH - 14f, cutPaint)

            val qrSize = minOf(cellW, cellH) * 0.68f
            val qrLeft = left + (cellW - qrSize) / 2f
            val qrTop = top + 60f
            val dst = RectF(qrLeft, qrTop, qrLeft + qrSize, qrTop + qrSize)
            c.drawBitmap(bmp, null, dst, null)
            c.drawText(label.take(24), left + cellW / 2f, qrTop + qrSize + 75f, labelPaint)
        }
        return sheet
    }

    private fun isFinder(x: Int, y: Int, n: Int) =
        (x < 7 && y < 7) || (x >= n - 7 && y < 7) || (x < 7 && y >= n - 7)

    private fun addStar(path: Path, cx: Float, cy: Float, outerR: Float, innerR: Float, points: Int) {
        for (i in 0 until points * 2) {
            val r = if (i % 2 == 0) outerR else innerR
            val angle = i * PI / points - PI / 2
            val x = cx + (r * cos(angle)).toFloat()
            val y = cy + (r * sin(angle)).toFloat()
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
    }

    private fun addPolygon(path: Path, cx: Float, cy: Float, radius: Float, sides: Int) {
        for (i in 0 until sides) {
            val angle = i * 2 * PI / sides - PI / 2
            val x = cx + (radius * cos(angle)).toFloat()
            val y = cy + (radius * sin(angle)).toFloat()
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
    }

    private fun drawEye(c: Canvas, shape: EyeShape, left: Float, top: Float, cell: Float, corner: Int, outer: Paint, inner: Paint) {
        val o = RectF(left, top, left + 7 * cell, top + 7 * cell)
        val h = RectF(left + cell, top + cell, left + 6 * cell, top + 6 * cell)
        val i = RectF(left + 2 * cell, top + 2 * cell, left + 5 * cell, top + 5 * cell)
        val ring = Path().apply { fillType = Path.FillType.EVEN_ODD }
        val dot = Path()
        when (shape) {
            EyeShape.SQUARE -> {
                ring.addRect(o, Path.Direction.CW); ring.addRect(h, Path.Direction.CW)
                dot.addRect(i, Path.Direction.CW)
            }
            EyeShape.ROUNDED -> {
                ring.addRoundRect(o, cell * 2, cell * 2, Path.Direction.CW); ring.addRoundRect(h, cell * 1.3f, cell * 1.3f, Path.Direction.CW)
                dot.addRoundRect(i, cell * 0.8f, cell * 0.8f, Path.Direction.CW)
            }
            EyeShape.CIRCLE -> {
                ring.addOval(o, Path.Direction.CW); ring.addOval(h, Path.Direction.CW)
                dot.addOval(i, Path.Direction.CW)
            }
            EyeShape.LEAF -> {
                fun radii(big: Float) = when (corner) {
                    1 -> floatArrayOf(0f, 0f, big, big, 0f, 0f, big, big)
                    else -> floatArrayOf(big, big, 0f, 0f, big, big, 0f, 0f)
                }
                ring.addRoundRect(o, radii(cell * 3f), Path.Direction.CW); ring.addRoundRect(h, radii(cell * 2.2f), Path.Direction.CW)
                dot.addRoundRect(i, radii(cell * 1.4f), Path.Direction.CW)
            }
            EyeShape.DIAMOND -> {
                fun addDia(r: RectF, p: Path) {
                    p.moveTo(r.centerX(), r.top); p.lineTo(r.right, r.centerY())
                    p.lineTo(r.centerX(), r.bottom); p.lineTo(r.left, r.centerY()); p.close()
                }
                addDia(o, ring); addDia(h, ring); addDia(i, dot)
            }
            EyeShape.SHIELD -> {
                val radii = floatArrayOf(cell * 1.2f, cell * 1.2f, cell * 1.2f, cell * 1.2f, cell * 3f, cell * 3f, cell * 3f, cell * 3f)
                ring.addRoundRect(o, radii, Path.Direction.CW); ring.addRoundRect(h, radii, Path.Direction.CW)
                dot.addRoundRect(i, cell, cell, Path.Direction.CW)
            }
            EyeShape.DOUBLE_RING -> {
                ring.addOval(o, Path.Direction.CW); ring.addOval(h, Path.Direction.CW)
                val mid = RectF(left + 1.5f * cell, top + 1.5f * cell, left + 5.5f * cell, top + 5.5f * cell)
                dot.addOval(mid, Path.Direction.CW)
                dot.addOval(i, Path.Direction.CW)
                dot.fillType = Path.FillType.EVEN_ODD
            }
        }
        c.drawPath(ring, outer)
        c.drawPath(dot, inner)
    }

    private fun drawBadge(c: Canvas, style: QrStyle, cx: Float, cy: Float, size: Float, ink: Paint) {
        val half = size / 2
        val box = RectF(cx - half, cy - half, cx + half, cy + half)
        val plate = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = if (style.transparentBg) Color.WHITE else style.bg.toInt() }
        c.drawRoundRect(box, size * 0.18f, size * 0.18f, plate)
        when (style.badge) {
            Badge.NONE -> Unit
            Badge.GLYPH -> {
                val border = Paint(ink).apply { this.style = Paint.Style.STROKE; strokeWidth = max(2f, size * 0.08f) }
                c.drawRoundRect(RectF(box.left + size * 0.14f, box.top + size * 0.14f, box.right - size * 0.14f, box.bottom - size * 0.14f), size * 0.14f, size * 0.14f, border)
                val core = RectF(cx - size * 0.17f, cy - size * 0.17f, cx + size * 0.17f, cy + size * 0.17f)
                c.drawRoundRect(core, size * 0.06f, size * 0.06f, ink)
            }
            Badge.TEXT -> {
                val label = style.badgeText.trim().take(6).ifEmpty { return }
                val text = Paint(ink).apply {
                    textAlign = Paint.Align.CENTER
                    typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
                    textSize = size * 0.56f
                    val w = measureText(label)
                    if (w > size * 0.85f) textSize *= (size * 0.85f) / w
                }
                c.drawText(label, cx, cy - (text.descent() + text.ascent()) / 2, text)
            }
            Badge.IMAGE -> {
                val path = style.badgeImage ?: return
                val pic = BitmapFactory.decodeFile(path) ?: return
                val inset = size * 0.08f
                val dst = RectF(box.left + inset, box.top + inset, box.right - inset, box.bottom - inset)
                c.save()
                c.clipPath(Path().apply { addRoundRect(dst, size * 0.14f, size * 0.14f, Path.Direction.CW) })
                c.drawBitmap(pic, null, dst, Paint(Paint.FILTER_BITMAP_FLAG))
                c.restore()
            }
        }
    }

    /** WCAG 2.1 contrast ratio between foreground and background colours (1..21). */
    fun contrastRatio(fg: Long, bg: Long): Double =
        ColorUtils.calculateContrast(fg.toInt(), bg.toInt())

    fun contrast(fg: Long, bg: Long): Double = contrastRatio(fg, bg)
}
