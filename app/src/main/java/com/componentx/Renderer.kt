package com.componentx

import android.content.Context
import android.graphics.*
import android.os.Build
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import androidx.core.content.ContextCompat
import java.io.File
import java.time.LocalDate
import java.util.Calendar
import kotlin.math.*

/**
 * Retina-class Android Canvas renderer for Home Screen RemoteViews.
 * 100% feature parity with WidgetComposable.kt:
 * - Background opacity (0%..100%) + Liquid Glass specular highlight sheen
 * - Expressive shapes: rounded, squircle, pill, scallop (12-petal M3 Expressive)
 * - Crisp custom vector Canvas icons (zero raw emojis)
 * - Dot-matrix progress grids (Nothing OS style) & smooth vector sparklines
 * - Rich procedural golden-hour mountain photo placeholder
 */
object Renderer {

    private const val TEXT_FLAGS =
        Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG or Paint.LINEAR_TEXT_FLAG or Paint.DEV_KERN_TEXT_FLAG
    private const val SHAPE_FLAGS =
        Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG

    fun render(
        ctx: Context,
        spec: WidgetSpec,
        w: Int,
        h: Int,
        selectedLayerIndex: Int = -1,
        widgetId: Int? = null
    ): Bitmap {
        val safeW = max(w, 1)
        val safeH = max(h, 1)
        val bmp = Bitmap.createBitmap(safeW, safeH, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawFilter = PaintFlagsDrawFilter(0, Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

        val clipPath = buildBackgroundClipPath(spec.bg, safeW.toFloat(), safeH.toFloat(), inset = 0f)
        c.save()
        c.clipPath(clipPath)

        drawBackgroundFill(ctx, c, spec, safeW, safeH, widgetId)

        spec.layers.forEachIndexed { idx, l ->
            if (!l.visible) return@forEachIndexed
            val x = l.x * safeW
            val y = l.y * safeH
            val lw = max(l.w * safeW, 1f)
            val lh = max(l.h * safeH, 1f)

            when (l.type) {
                "text" -> drawText(ctx, c, spec, l, x, y, lw, lh, safeH, widgetId)
                "rect" -> drawRect(ctx, c, spec, l, x, y, lw, lh)
                "circle" -> drawCircle(ctx, c, spec, l, x, y, lw, lh)
                "progress" -> drawProgress(ctx, c, spec, l, x, y, lw, lh, widgetId)
                "ring" -> drawRing(ctx, c, spec, l, x, y, lw, lh, widgetId)
                "clock" -> drawAnalogClock(ctx, c, spec, l, x, y, lw, lh)
                "image" -> drawImageLayer(ctx, c, l, x, y, lw, lh, widgetId)
                "icon" -> drawIcon(ctx, c, spec, l, x, y, lw, lh)
                "dots" -> drawDots(ctx, c, spec, l, x, y, lw, lh, widgetId)
                "sparkline" -> drawSparkline(ctx, c, spec, l, x, y, lw, lh, widgetId)
                "calendar" -> drawCalendar(ctx, c, spec, l, x, y, lw, lh)
                "segments" -> drawSegments(ctx, c, spec, l, x, y, lw, lh, widgetId)
                "flipclock" -> drawFlipClock(ctx, c, spec, l, x, y, lw, lh)
                "weekstrip" -> drawWeekStrip(ctx, c, spec, l, x, y, lw, lh)
                "dice" -> drawDice(ctx, c, spec, l, x, y, lw, lh, widgetId)
                "battery_glyph" -> drawBatteryGlyph(ctx, c, spec, l, x, y, lw, lh, widgetId)
                "waveform" -> drawWaveform(ctx, c, spec, l, x, y, lw, lh, widgetId)
                "toggle_pill" -> drawTogglePill(ctx, c, spec, l, x, y, lw, lh)
                "compass" -> drawCompass(ctx, c, spec, l, x, y, lw, lh)
                "dotclock" -> drawDotClock(ctx, c, spec, l, x, y, lw, lh, widgetId)
                "tictactoe" -> drawTicTacToe(ctx, c, spec, l, x, y, lw, lh, widgetId)
                "calculator" -> drawCalculator(ctx, c, spec, l, x, y, lw, lh, widgetId)
                "vinyl" -> drawVinyl(ctx, c, spec, l, x, y, lw, lh)
                "horizon" -> drawHorizon(ctx, c, spec, l, x, y, lw, lh, widgetId)
            }

            if (idx == selectedLayerIndex) {
                drawSelectionFrame(c, x, y, lw, lh, safeW)
            }
        }
        c.restore()

        drawBackgroundStroke(ctx, c, spec, safeW, safeH)
        return bmp
    }

    private fun buildBackgroundClipPath(bg: Background, w: Float, h: Float, inset: Float): Path {
        if (bg.shape == "scallop" || bg.shape == "flower" || bg.shape == "clover") {
            val cx = w / 2f
            val cy = h / 2f
            val rx = max(w / 2f - inset, 1f)
            val ry = max(h / 2f - inset, 1f)
            val petals = when (bg.shape) { "clover" -> 4; "flower" -> 8; else -> 12 }
            val amp = when (bg.shape) { "clover" -> 0.145f; "flower" -> 0.082f; else -> 0.055f }
            val phase = if (bg.shape == "clover") PI else 0.0
            val steps = 180
            val p = Path()
            for (i in 0..steps) {
                val theta = (i.toDouble() / steps) * 2.0 * PI
                val mod = 1f - amp + amp * cos(petals * theta + phase).toFloat()
                val px = cx + rx * mod * cos(theta).toFloat()
                val py = cy + ry * mod * sin(theta).toFloat()
                if (i == 0) p.moveTo(px, py) else p.lineTo(px, py)
            }
            p.close()
            return p
        }
        if (bg.shape == "circle") {
            val rad = max(min(w, h) / 2f - inset, 1f)
            return Path().apply { addCircle(w / 2f, h / 2f, rad, Path.Direction.CW) }
        }
        if (bg.shape == "arch") {
            val topR = max((w - inset * 2f) / 2f, 1f)
            val botR = max(0.20f * min(w, h) - inset, 0f)
            val radii = floatArrayOf(topR, topR, topR, topR, botR, botR, botR, botR)
            return Path().apply { addRoundRect(RectF(inset, inset, w - inset, h - inset), radii, Path.Direction.CW) }
        }
        val effectiveFrac = when (bg.shape) {
            "pill" -> 0.49f
            "squircle" -> bg.radius.coerceIn(0.18f, 0.34f)
            else -> bg.radius.coerceIn(0f, 0.49f)
        }
        val r = max(effectiveFrac * min(w, h) - inset, 0f)
        return Path().apply {
            addRoundRect(RectF(inset, inset, w - inset, h - inset), r, r, Path.Direction.CW)
        }
    }

    private fun resolveColor(ctx: Context, spec: WidgetSpec, raw: String, fallback: Int = Color.WHITE): Int {
        if (raw.isBlank()) return fallback
        if (raw.startsWith("@dynamic_") || (spec.materialYou && raw == "@accent")) {
            return resolveDynamicColor(ctx, raw, fallback)
        }
        return runCatching { Color.parseColor(raw) }.getOrDefault(fallback)
    }

    private fun resolveDynamicColor(ctx: Context, token: String, fallback: Int): Int {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val resId = when (token) {
                "@dynamic_bg" -> android.R.color.system_neutral1_900
                "@dynamic_bg2" -> android.R.color.system_accent2_800
                "@dynamic_accent", "@accent" -> android.R.color.system_accent1_200
                "@dynamic_accent_strong" -> android.R.color.system_accent1_400
                "@dynamic_text" -> android.R.color.system_neutral1_50
                "@dynamic_muted" -> android.R.color.system_neutral2_300
                "@dynamic_stroke" -> android.R.color.system_accent1_300
                else -> 0
            }
            if (resId != 0) {
                return runCatching { ContextCompat.getColor(ctx, resId) }.getOrDefault(fallback)
            }
        }
        return when (token) {
            "@dynamic_bg" -> Color.parseColor("#1C1C1E")
            "@dynamic_bg2" -> Color.parseColor("#2C2C2E")
            "@dynamic_accent", "@accent" -> Color.parseColor("#0A84FF")
            "@dynamic_accent_strong" -> Color.parseColor("#0A84FF")
            "@dynamic_text" -> Color.WHITE
            "@dynamic_muted" -> Color.parseColor("#AEAEB2")
            "@dynamic_stroke" -> Color.parseColor("#33FFFFFF")
            else -> fallback
        }
    }

    private fun applyAlpha(color: Int, alphaFraction: Float): Int {
        val a = (Color.alpha(color) * alphaFraction.coerceIn(0f, 1f)).toInt().coerceIn(0, 255)
        return Color.argb(a, Color.red(color), Color.green(color), Color.blue(color))
    }

    private fun drawBackgroundFill(ctx: Context, c: Canvas, spec: WidgetSpec, w: Int, h: Int, widgetId: Int? = null) {
        val bg = spec.bg
        val rect = RectF(0f, 0f, w.toFloat(), h.toFloat())
        val bgAlpha = bg.opacity.coerceIn(0f, 1f)

        if (bgAlpha > 0.01f) {
            val rawColors = if (spec.materialYou && bg.colors.isEmpty()) {
                listOf("@dynamic_bg", "@dynamic_bg2")
            } else {
                bg.colors
            }
            val colors = rawColors.map { applyAlpha(resolveColor(ctx, spec, it, Color.BLACK), bgAlpha) }
                .ifEmpty { listOf(applyAlpha(Color.parseColor("#1C1C1E"), bgAlpha)) }
                .let { if (it.size < 2) listOf(it[0], it[0]) else it }
                .toIntArray()

            val rad = Math.toRadians(bg.angle.toDouble())
            val dx = cos(rad).toFloat()
            val dy = sin(rad).toFloat()
            val cx = w / 2f
            val cy = h / 2f
            val half = (abs(dx) * w + abs(dy) * h) / 2f
            val p = Paint(SHAPE_FLAGS)
            p.shader = LinearGradient(
                cx - dx * half, cy - dy * half,
                cx + dx * half, cy + dy * half,
                colors, null, Shader.TileMode.CLAMP
            )
            c.drawRect(rect, p)
        }

        if (bg.glass) {
            val sheen = Paint(SHAPE_FLAGS).apply {
                shader = LinearGradient(
                    0f, 0f, w.toFloat(), h.toFloat(),
                    intArrayOf(
                        Color.argb(62, 255, 255, 255),
                        Color.argb(14, 255, 255, 255),
                        Color.TRANSPARENT,
                        Color.argb(20, 255, 255, 255)
                    ),
                    null,
                    Shader.TileMode.CLAMP
                )
            }
            c.drawRect(rect, sheen)
        }

        if (bg.imageUri.isNotBlank()) {
            val bgSrc = if (bg.imageUri == "@user_photo") UserData.photoPath(ctx, widgetId) else bg.imageUri
            loadBitmap(bgSrc)?.let { photo -> drawCenterCrop(c, photo, rect) }
            if (bg.imageOverlay.isNotBlank()) {
                val scrim = Paint(SHAPE_FLAGS).apply {
                    color = resolveColor(ctx, spec, bg.imageOverlay, Color.parseColor("#66000000"))
                }
                c.drawRect(rect, scrim)
            }
        }
    }

    private fun drawBackgroundStroke(ctx: Context, c: Canvas, spec: WidgetSpec, w: Int, h: Int) {
        val bg = spec.bg
        if (bg.stroke.isBlank()) return
        val scale = min(w, h) / 400f
        val sw = max(bg.strokeWidth * max(scale, 1f), 1.5f)
        val s = Paint(SHAPE_FLAGS).apply {
            style = Paint.Style.STROKE
            strokeWidth = sw
            color = resolveColor(ctx, spec, bg.stroke, Color.TRANSPARENT)
        }
        val strokePath = buildBackgroundClipPath(bg, w.toFloat(), h.toFloat(), inset = sw / 2f)
        c.drawPath(strokePath, s)
    }

    private fun typefaceFor(l: Layer): Typeface {
        val style = when {
            l.bold && l.italic -> Typeface.BOLD_ITALIC
            l.bold -> Typeface.BOLD
            l.italic -> Typeface.ITALIC
            else -> Typeface.NORMAL
        }
        return when (l.font) {
            "serif" -> Typeface.create(Typeface.SERIF, style)
            "mono" -> Typeface.create(Typeface.MONOSPACE, style)
            "light" -> Typeface.create("sans-serif-light", style)
            "condensed" -> Typeface.create("sans-serif-condensed", style)
            else -> Typeface.create(Typeface.SANS_SERIF, style)
        }
    }

    private fun buildLayout(
        text: String,
        tp: TextPaint,
        size: Float,
        width: Int,
        align: Layout.Alignment,
        l: Layer
    ): StaticLayout {
        tp.textSize = size
        return StaticLayout.Builder.obtain(text, 0, text.length, tp, max(width, 1))
            .setAlignment(align)
            .setMaxLines(max(l.maxLines, 1))
            .setEllipsize(TextUtils.TruncateAt.END)
            .setLineSpacing(0f, l.spacing)
            .setIncludePad(false)
            .build()
    }

    private fun drawText(
        ctx: Context, c: Canvas, spec: WidgetSpec, l: Layer,
        x: Float, y: Float, lw: Float, lh: Float, widgetH: Int, widgetId: Int? = null
    ) {
        var text = Data.resolve(ctx, l.text, widgetId)
        if (l.uppercase) text = text.uppercase()
        if (text.isBlank()) return

        val tp = TextPaint(TEXT_FLAGS).apply {
            color = applyAlpha(resolveColor(ctx, spec, l.color, Color.WHITE), l.alpha)
            typeface = typefaceFor(l)
            if (l.shadow) {
                setShadowLayer(max(widgetH * 0.018f, 3f), 0f, max(widgetH * 0.008f, 1.5f), Color.parseColor("#99000000"))
            }
        }
        val a = when (l.align) {
            "center" -> Layout.Alignment.ALIGN_CENTER
            "end", "right" -> Layout.Alignment.ALIGN_OPPOSITE
            else -> Layout.Alignment.ALIGN_NORMAL
        }
        val maxSize = max(l.size * widgetH, 10f)
        val minSize = max(widgetH * 0.025f, 8f)
        fun fits(sz: Float): Boolean {
            val lay = buildLayout(text, tp, sz, lw.toInt(), a, l)
            val ellip = lay.lineCount > 0 && lay.getEllipsisCount(lay.lineCount - 1) > 0
            return lay.height <= lh && !ellip
        }
        val finalSize = if (fits(maxSize)) {
            maxSize
        } else {
            var lo = minSize
            var hi = maxSize
            repeat(10) {
                val mid = (lo + hi) / 2f
                if (fits(mid)) lo = mid else hi = mid
            }
            lo
        }
        val layout = buildLayout(text, tp, finalSize, lw.toInt(), a, l)
        val offset = when (l.valign) {
            "center" -> (lh - layout.height) / 2f
            "bottom" -> lh - layout.height
            else -> 0f
        }
        c.save()
        c.translate(x, y + max(offset, 0f))
        layout.draw(c)
        c.restore()
    }

    private fun drawRect(ctx: Context, c: Canvas, spec: WidgetSpec, l: Layer, x: Float, y: Float, lw: Float, lh: Float) {
        val r = l.radius * min(lw, lh)
        val rect = RectF(x, y, x + lw, y + lh)
        if (l.color.isNotBlank()) {
            val p = Paint(SHAPE_FLAGS).apply {
                color = applyAlpha(resolveColor(ctx, spec, l.color, Color.WHITE), l.alpha)
            }
            c.drawRoundRect(rect, r, r, p)
        }
        if (l.stroke.isNotBlank()) {
            val sw = max(l.strokeWidth, 1.5f)
            val inset = sw / 2f
            val s = Paint(SHAPE_FLAGS).apply {
                style = Paint.Style.STROKE
                strokeWidth = sw
                color = applyAlpha(resolveColor(ctx, spec, l.stroke, Color.WHITE), l.alpha)
            }
            c.drawRoundRect(RectF(x + inset, y + inset, x + lw - inset, y + lh - inset), max(r - inset, 0f), max(r - inset, 0f), s)
        }
    }

    private fun drawCircle(ctx: Context, c: Canvas, spec: WidgetSpec, l: Layer, x: Float, y: Float, lw: Float, lh: Float) {
        val cx = x + lw / 2f
        val cy = y + lh / 2f
        val rad = min(lw, lh) / 2f
        if (l.color.isNotBlank()) {
            val p = Paint(SHAPE_FLAGS).apply {
                color = applyAlpha(resolveColor(ctx, spec, l.color, Color.WHITE), l.alpha)
            }
            c.drawCircle(cx, cy, rad, p)
        }
        if (l.stroke.isNotBlank()) {
            val s = Paint(SHAPE_FLAGS).apply {
                style = Paint.Style.STROKE
                strokeWidth = max(l.strokeWidth, 1.5f)
                color = applyAlpha(resolveColor(ctx, spec, l.stroke, Color.WHITE), l.alpha)
            }
            c.drawCircle(cx, cy, max(rad - s.strokeWidth / 2f, 1f), s)
        }
    }

    private fun drawProgress(ctx: Context, c: Canvas, spec: WidgetSpec, l: Layer, x: Float, y: Float, lw: Float, lh: Float, widgetId: Int? = null) {
        val r = lh / 2f
        val track = Paint(SHAPE_FLAGS).apply {
            color = applyAlpha(resolveColor(ctx, spec, l.track, Color.parseColor("#33FFFFFF")), l.alpha)
        }
        c.drawRoundRect(RectF(x, y, x + lw, y + lh), r, r, track)
        val v = Data.number(ctx, l.value, widgetId).coerceIn(0f, 1f)
        if (v > 0f) {
            val fill = Paint(SHAPE_FLAGS).apply {
                color = applyAlpha(resolveColor(ctx, spec, l.color, Color.WHITE), l.alpha)
            }
            val fillW = max(lw * v, min(lh, lw))
            c.drawRoundRect(RectF(x, y, x + fillW, y + lh), r, r, fill)
        }
    }

    private fun drawRing(ctx: Context, c: Canvas, spec: WidgetSpec, l: Layer, x: Float, y: Float, lw: Float, lh: Float, widgetId: Int? = null) {
        val diameter = min(lw, lh)
        val sw = max(diameter * (if (l.strokeWidth > 2f) l.strokeWidth / 100f else 0.12f), 6f)
        val cx = x + lw / 2f
        val cy = y + lh / 2f
        val rad = max((diameter - sw) / 2f, 2f)
        val oval = RectF(cx - rad, cy - rad, cx + rad, cy + rad)

        val trackPaint = Paint(SHAPE_FLAGS).apply {
            style = Paint.Style.STROKE
            strokeWidth = sw
            color = applyAlpha(resolveColor(ctx, spec, l.track, Color.parseColor("#33FFFFFF")), l.alpha)
        }
        c.drawArc(oval, 0f, 360f, false, trackPaint)

        val v = Data.number(ctx, l.value, widgetId).coerceIn(0f, 1f)
        if (v > 0f) {
            val fillPaint = Paint(SHAPE_FLAGS).apply {
                style = Paint.Style.STROKE
                strokeWidth = sw
                strokeCap = Paint.Cap.ROUND
                color = applyAlpha(resolveColor(ctx, spec, l.color, Color.WHITE), l.alpha)
            }
            c.drawArc(oval, -90f, 360f * v, false, fillPaint)
        }
    }

    private fun drawDots(ctx: Context, c: Canvas, spec: WidgetSpec, l: Layer, x: Float, y: Float, lw: Float, lh: Float, widgetId: Int? = null) {
        val pct = Data.number(ctx, l.value, widgetId).coerceIn(0f, 1f)
        val fillPaint = Paint(SHAPE_FLAGS).apply {
            color = applyAlpha(resolveColor(ctx, spec, l.color, Color.parseColor("#FF3B30")), l.alpha)
        }
        val trackPaint = Paint(SHAPE_FLAGS).apply {
            color = applyAlpha(resolveColor(ctx, spec, l.track, Color.parseColor("#2AFFFFFF")), l.alpha)
        }
        val cols = l.cols.coerceIn(4, 24)
        val rows = l.rows.coerceIn(1, 8)
        val total = cols * rows
        val filledCount = (pct * total).roundToInt().coerceIn(0, total)
        val cellW = lw / cols
        val cellH = lh / rows
        val radius = max(min(cellW, cellH) * 0.34f, 2f)
        var idx = 0
        for (r in 0 until rows) {
            for (col in 0 until cols) {
                val cx = x + (col + 0.5f) * cellW
                val cy = y + (r + 0.5f) * cellH
                val active = idx < filledCount
                val rad = if (idx == filledCount - 1 && filledCount > 0) radius * 1.15f else radius
                c.drawCircle(cx, cy, rad, if (active) fillPaint else trackPaint)
                idx++
            }
        }
    }

    private fun drawSparkline(ctx: Context, c: Canvas, spec: WidgetSpec, l: Layer, x: Float, y: Float, lw: Float, lh: Float, widgetId: Int? = null) {
        val rawPct = Data.number(ctx, l.value, widgetId).coerceIn(0f, 1f)
        val pct = rawPct.coerceIn(0.06f, 0.94f)
        val col = applyAlpha(resolveColor(ctx, spec, l.color, Color.parseColor("#30D158")), l.alpha)
        val pts = if (rawPct <= 0.001f) List(7) { 0.08f } else listOf(0.22f, 0.38f, 0.32f, 0.56f, 0.50f, 0.78f, 1.0f).map { (it * rawPct).coerceIn(0.08f, 0.94f) }
        val stepX = lw / (pts.size - 1).coerceAtLeast(1)
        val linePath = Path()
        val areaPath = Path()
        pts.forEachIndexed { i, v ->
            val px = x + i * stepX
            val py = y + lh * (1f - v.coerceIn(0.08f, 0.94f))
            if (i == 0) {
                linePath.moveTo(px, py)
                areaPath.moveTo(px, y + lh)
                areaPath.lineTo(px, py)
            } else {
                val prevX = x + (i - 1) * stepX
                val prevY = y + lh * (1f - pts[i - 1].coerceIn(0.08f, 0.94f))
                val midX = (prevX + px) / 2f
                linePath.cubicTo(midX, prevY, midX, py, px, py)
                areaPath.cubicTo(midX, prevY, midX, py, px, py)
            }
        }
        areaPath.lineTo(x + lw, y + lh)
        areaPath.close()
        val areaPaint = Paint(SHAPE_FLAGS).apply {
            shader = LinearGradient(x, y, x, y + lh, applyAlpha(col, 0.28f), Color.TRANSPARENT, Shader.TileMode.CLAMP)
        }
        c.drawPath(areaPath, areaPaint)
        val strokePaint = Paint(SHAPE_FLAGS).apply {
            style = Paint.Style.STROKE
            strokeWidth = (lh * 0.08f).coerceIn(3f, 8f)
            strokeCap = Paint.Cap.ROUND
            color = col
        }
        c.drawPath(linePath, strokePaint)
        val lastY = y + lh * (1f - pct.coerceIn(0.08f, 0.94f))
        c.drawCircle(x + lw - 4f, lastY, (lh * 0.11f).coerceIn(4f, 9f), Paint(SHAPE_FLAGS).apply { color = col })
    }


    private fun drawCalendar(ctx: Context, c: Canvas, spec: WidgetSpec, l: Layer, x: Float, y: Float, lw: Float, lh: Float) {
        val textColor = applyAlpha(resolveColor(ctx, spec, l.color, Color.WHITE), l.alpha)
        val accentColor = applyAlpha(resolveColor(ctx, spec, l.stroke.ifBlank { "#FF3B30" }, Color.parseColor("#FF3B30")), l.alpha)
        val headerColor = if (l.track.isBlank()) applyAlpha(textColor, 0.55f) else applyAlpha(resolveColor(ctx, spec, l.track, textColor), l.alpha)
        val lum = (0.299 * Color.red(accentColor) + 0.587 * Color.green(accentColor) + 0.114 * Color.blue(accentColor)) / 255.0
        val onAccent = if (lum > 0.58) Color.parseColor("#111113") else Color.WHITE

        val today = LocalDate.now()
        val firstDay = today.withDayOfMonth(1)
        val startCol = firstDay.dayOfWeek.value % 7
        val daysInMonth = today.lengthOfMonth()
        val totalWeeks = ((startCol + daysInMonth + 6) / 7).coerceIn(5, 6)
        val totalRows = totalWeeks + 1
        val cellW = lw / 7f
        val cellH = lh / totalRows
        val fontPx = (min(cellW, cellH) * 0.48f).coerceIn(10f, 64f)

        val headerPaint = Paint(TEXT_FLAGS).apply {
            color = headerColor
            textSize = fontPx * 0.84f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val dayPaint = Paint(TEXT_FLAGS).apply {
            color = textColor
            textSize = fontPx
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            textAlign = Paint.Align.CENTER
        }
        val todayPaint = Paint(TEXT_FLAGS).apply {
            color = onAccent
            textSize = fontPx
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val accentPaint = Paint(SHAPE_FLAGS).apply { color = accentColor }

        val headers = arrayOf("S", "M", "T", "W", "T", "F", "S")
        val hFm = headerPaint.fontMetrics
        val hBase = -(hFm.ascent + hFm.descent) / 2f
        for (col in 0 until 7) {
            val cx = x + (col + 0.5f) * cellW
            val cy = y + 0.5f * cellH
            c.drawText(headers[col], cx, cy + hBase, headerPaint)
        }

        val dFm = dayPaint.fontMetrics
        val dBase = -(dFm.ascent + dFm.descent) / 2f
        val badgeRadius = max(min(cellW, cellH) * 0.44f, 4f)
        for (day in 1..daysInMonth) {
            val idx = startCol + (day - 1)
            val col = idx % 7
            val row = (idx / 7) + 1
            val cx = x + (col + 0.5f) * cellW
            val cy = y + (row + 0.5f) * cellH
            val isToday = day == today.dayOfMonth
            if (isToday) {
                c.drawCircle(cx, cy, badgeRadius, accentPaint)
                c.drawText(day.toString(), cx, cy + dBase, todayPaint)
            } else {
                c.drawText(day.toString(), cx, cy + dBase, dayPaint)
            }
        }
    }

    private fun drawSegments(ctx: Context, c: Canvas, spec: WidgetSpec, l: Layer, x: Float, y: Float, lw: Float, lh: Float, widgetId: Int? = null) {
        val pct = Data.number(ctx, l.value, widgetId).coerceIn(0f, 1f)
        val fillPaint = Paint(SHAPE_FLAGS).apply {
            color = applyAlpha(resolveColor(ctx, spec, l.color, Color.parseColor("#30D158")), l.alpha)
        }
        val trackPaint = Paint(SHAPE_FLAGS).apply {
            color = applyAlpha(resolveColor(ctx, spec, l.track, Color.parseColor("#2AFFFFFF")), l.alpha)
        }
        val count = l.cols.coerceIn(4, 24)
        val filled = ((pct * count).roundToInt().coerceIn(0, count)).let { if (pct > 0.01f && it == 0) 1 else it }
        val step = lw / count
        val gap = (step * 0.24f).coerceIn(2f, 14f)
        val barW = max(step - gap, 3f)
        val corner = min(barW, lh) * 0.42f
        for (i in 0 until count) {
            val left = x + i * step + gap / 2f
            c.drawRoundRect(RectF(left, y, left + barW, y + lh), corner, corner, if (i < filled) fillPaint else trackPaint)
        }
    }


    private fun drawFlipClock(ctx: Context, c: Canvas, spec: WidgetSpec, l: Layer, x: Float, y: Float, lw: Float, lh: Float) {
        val cardCol = applyAlpha(resolveColor(ctx, spec, l.track.ifBlank { "#1E2026" }, Color.parseColor("#1E2026")), l.alpha)
        val txtCol = applyAlpha(resolveColor(ctx, spec, l.color, Color.WHITE), l.alpha)
        val hingeCol = applyAlpha(resolveColor(ctx, spec, l.stroke.ifBlank { "#66000000" }, Color.parseColor("#66000000")), l.alpha)
        val hr = Data.value(ctx, "hour")
        val mn = Data.value(ctx, "minute")

        val gap = (lw * 0.045f).coerceIn(6f, 28f)
        val cardW = (lw - gap) / 2f
        val r = (min(cardW, lh) * 0.18f).coerceIn(8f, 40f)
        val cardPaint = Paint(SHAPE_FLAGS).apply { color = cardCol }
        val sheenPaint = Paint(SHAPE_FLAGS).apply { color = Color.argb(14, 255, 255, 255) }
        val hingePaint = Paint(SHAPE_FLAGS).apply { color = hingeCol; strokeWidth = (lh * 0.025f).coerceIn(2f, 6f) }
        val txtPaint = Paint(TEXT_FLAGS).apply {
            color = txtCol
            textSize = min(cardW * 0.62f, lh * 0.68f).coerceIn(18f, 280f)
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val fm = txtPaint.fontMetrics
        val base = -(fm.ascent + fm.descent) / 2f

        listOf(x to hr, (x + cardW + gap) to mn).forEach { (left, digits) ->
            c.drawRoundRect(RectF(left, y, left + cardW, y + lh), r, r, cardPaint)
            c.drawRoundRect(RectF(left, y, left + cardW, y + lh * 0.5f), r, r, sheenPaint)
            c.drawText(digits, left + cardW / 2f, y + lh / 2f + base, txtPaint)
            c.drawLine(left, y + lh / 2f, left + cardW, y + lh / 2f, hingePaint)
        }
    }

    private fun drawWeekStrip(ctx: Context, c: Canvas, spec: WidgetSpec, l: Layer, x: Float, y: Float, lw: Float, lh: Float) {
        val textColor = applyAlpha(resolveColor(ctx, spec, l.color, Color.WHITE), l.alpha)
        val accentColor = applyAlpha(resolveColor(ctx, spec, l.stroke.ifBlank { "#FF3B30" }, Color.parseColor("#FF3B30")), l.alpha)
        val mutedColor = if (l.track.isBlank()) applyAlpha(textColor, 0.55f) else applyAlpha(resolveColor(ctx, spec, l.track, textColor), l.alpha)
        val lum = (0.299 * Color.red(accentColor) + 0.587 * Color.green(accentColor) + 0.114 * Color.blue(accentColor)) / 255.0
        val onAccent = if (lum > 0.58) Color.parseColor("#111113") else Color.WHITE

        val today = LocalDate.now()
        val sunday = today.minusDays((today.dayOfWeek.value % 7).toLong())
        val headers = arrayOf("S", "M", "T", "W", "T", "F", "S")
        val cellW = lw / 7f
        val topH = lh * 0.36f
        val botY = y + lh * 0.68f
        val hdrPx = min(cellW * 0.34f, topH * 0.62f).coerceIn(10f, 38f)
        val dayPx = min(cellW * 0.44f, lh * 0.38f).coerceIn(12f, 48f)

        val hdrPaint = Paint(TEXT_FLAGS).apply { textSize = hdrPx; typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD); textAlign = Paint.Align.CENTER }
        val dayPaint = Paint(TEXT_FLAGS).apply { textSize = dayPx; typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD); textAlign = Paint.Align.CENTER }
        val pillPaint = Paint(SHAPE_FLAGS).apply { color = accentColor }
        val hBase = -(hdrPaint.fontMetrics.ascent + hdrPaint.fontMetrics.descent) / 2f
        val dBase = -(dayPaint.fontMetrics.ascent + dayPaint.fontMetrics.descent) / 2f

        for (i in 0 until 7) {
            val d = sunday.plusDays(i.toLong())
            val isToday = d == today
            val cx = x + (i + 0.5f) * cellW
            if (isToday) {
                val pillW = max(cellW * 0.82f, 22f)
                val pillR = pillW * 0.38f
                c.drawRoundRect(RectF(cx - pillW / 2f, y + lh * 0.04f, cx + pillW / 2f, y + lh * 0.96f), pillR, pillR, pillPaint)
            }
            hdrPaint.color = if (isToday) applyAlpha(onAccent, 0.85f) else mutedColor
            dayPaint.color = if (isToday) onAccent else textColor
            c.drawText(headers[i], cx, y + topH * 0.58f + hBase, hdrPaint)
            c.drawText(d.dayOfMonth.toString(), cx, botY + dBase, dayPaint)
        }
    }

    private fun drawDice(ctx: Context, c: Canvas, spec: WidgetSpec, l: Layer, x: Float, y: Float, lw: Float, lh: Float, widgetId: Int? = null) {
        val bodyCol = applyAlpha(resolveColor(ctx, spec, l.color, Color.parseColor("#5B21B6")), l.alpha)
        val pipCol = applyAlpha(resolveColor(ctx, spec, l.stroke.ifBlank { "#FFFFFF" }, Color.WHITE), l.alpha)
        val value = UserData.diceResult(ctx, widgetId).coerceIn(1, 6)
        val d = min(lw, lh)
        val left = x + (lw - d) / 2f
        val top = y + (lh - d) / 2f
        val r = d * 0.24f
        c.drawRoundRect(RectF(left, top, left + d, top + d), r, r, Paint(SHAPE_FLAGS).apply { color = bodyCol })
        val pipP = Paint(SHAPE_FLAGS).apply { color = pipCol }
        val pipR = d * 0.095f
        val lo = 0.27f; val mid = 0.50f; val hi = 0.73f
        val pips = when (value) {
            1 -> listOf(mid to mid)
            2 -> listOf(lo to lo, hi to hi)
            3 -> listOf(lo to lo, mid to mid, hi to hi)
            4 -> listOf(lo to lo, hi to lo, lo to hi, hi to hi)
            5 -> listOf(lo to lo, hi to lo, mid to mid, lo to hi, hi to hi)
            else -> listOf(lo to lo, hi to lo, lo to mid, hi to mid, lo to hi, hi to hi)
        }
        pips.forEach { (px, py) -> c.drawCircle(left + d * px, top + d * py, pipR, pipP) }
    }

    private fun drawBatteryGlyph(ctx: Context, c: Canvas, spec: WidgetSpec, l: Layer, x: Float, y: Float, lw: Float, lh: Float, widgetId: Int? = null) {
        val pct = Data.number(ctx, l.value.ifBlank { "battery" }, widgetId).coerceIn(0f, 1f)
        val fillCol = applyAlpha(resolveColor(ctx, spec, l.color, Color.parseColor("#E11D48")), l.alpha)
        val outCol = applyAlpha(resolveColor(ctx, spec, l.stroke.ifBlank { "#111827" }, Color.parseColor("#111827")), l.alpha)
        val trkCol = if (l.track.isBlank()) applyAlpha(outCol, 0.12f) else applyAlpha(resolveColor(ctx, spec, l.track, outCol), l.alpha)
        val fillP = Paint(SHAPE_FLAGS).apply { color = fillCol }
        val trkP = Paint(SHAPE_FLAGS).apply { color = trkCol }
        val nubP = Paint(SHAPE_FLAGS).apply { color = outCol }
        val sw = (min(lw, lh) * 0.075f).coerceIn(3f, 10f)
        val outP = Paint(SHAPE_FLAGS).apply { color = outCol; style = Paint.Style.STROKE; strokeWidth = sw }

        if (lh >= lw) {
            val nubW = lw * 0.42f; val nubH = lh * 0.08f
            c.drawRoundRect(RectF(x + (lw - nubW) / 2f, y, x + (lw + nubW) / 2f, y + nubH + 2f), nubH * 0.45f, nubH * 0.45f, nubP)
            val bodyTop = y + nubH + sw * 0.6f
            val bodyH = max(lh - (bodyTop - y) - sw * 0.5f, 10f)
            val bodyW = max(lw - sw, 10f)
            val r = min(bodyW, bodyH) * 0.18f
            c.drawRoundRect(RectF(x + sw / 2f, bodyTop, x + sw / 2f + bodyW, bodyTop + bodyH), r, r, trkP)
            val pad = sw * 1.15f
            val innerH = max(bodyH - pad * 2f, 2f)
            val fillH = max(innerH * pct, if (pct > 0f) 6f else 0f)
            if (fillH > 0f) {
                val ir = max(r - pad * 0.5f, 3f)
                c.drawRoundRect(RectF(x + sw / 2f + pad, bodyTop + pad + (innerH - fillH), x + sw / 2f + bodyW - pad, bodyTop + bodyH - pad), ir, ir, fillP)
            }
            c.drawRoundRect(RectF(x + sw / 2f, bodyTop, x + sw / 2f + bodyW, bodyTop + bodyH), r, r, outP)
        } else {
            val nubW = lw * 0.06f; val nubH = lh * 0.40f
            val bodyW = max(lw - nubW - sw * 1.1f, 10f)
            val bodyH = max(lh - sw, 10f)
            val r = min(bodyW, bodyH) * 0.22f
            c.drawRoundRect(RectF(x + sw / 2f, y + sw / 2f, x + sw / 2f + bodyW, y + sw / 2f + bodyH), r, r, trkP)
            val pad = sw * 1.15f
            val innerW = max(bodyW - pad * 2f, 2f)
            val fillW = max(innerW * pct, if (pct > 0f) 6f else 0f)
            if (fillW > 0f) {
                val ir = max(r - pad * 0.5f, 3f)
                c.drawRoundRect(RectF(x + sw / 2f + pad, y + sw / 2f + pad, x + sw / 2f + pad + fillW, y + sw / 2f + bodyH - pad), ir, ir, fillP)
            }
            c.drawRoundRect(RectF(x + sw / 2f, y + sw / 2f, x + sw / 2f + bodyW, y + sw / 2f + bodyH), r, r, outP)
            c.drawRoundRect(RectF(x + sw / 2f + bodyW + sw * 0.4f, y + (lh - nubH) / 2f, x + sw / 2f + bodyW + sw * 0.4f + nubW, y + (lh + nubH) / 2f), nubW * 0.45f, nubW * 0.45f, nubP)
        }
    }

    private fun drawWaveform(ctx: Context, c: Canvas, spec: WidgetSpec, l: Layer, x: Float, y: Float, lw: Float, lh: Float, widgetId: Int? = null) {
        val fillCol = applyAlpha(resolveColor(ctx, spec, l.color, Color.parseColor("#FF3B30")), l.alpha)
        val trkCol = if (l.track.isBlank()) applyAlpha(fillCol, 0.28f) else applyAlpha(resolveColor(ctx, spec, l.track, fillCol), l.alpha)
        val fillP = Paint(SHAPE_FLAGS).apply { color = fillCol }
        val trkP = Paint(SHAPE_FLAGS).apply { color = trkCol }
        val pct = Data.number(ctx, l.value.ifBlank { "vol_media_progress" }, widgetId).coerceIn(0.15f, 1f)
        val pattern = floatArrayOf(0.28f, 0.55f, 0.38f, 0.86f, 1.0f, 0.68f, 0.44f, 0.92f, 0.62f, 0.34f, 0.78f, 0.48f, 0.30f, 0.64f, 0.40f, 0.24f)
        val count = l.cols.coerceIn(8, pattern.size)
        val step = lw / count
        val barW = (step * 0.52f).coerceIn(3f, 16f)
        val activeCount = (count * pct).roundToInt().coerceIn(1, count)
        for (i in 0 until count) {
            val barH = max(lh * pattern[i % pattern.size], barW)
            val left = x + i * step + (step - barW) / 2f
            val top = y + (lh - barH) / 2f
            c.drawRoundRect(RectF(left, top, left + barW, top + barH), barW / 2f, barW / 2f, if (i < activeCount) fillP else trkP)
        }
    }

    private fun drawTogglePill(ctx: Context, c: Canvas, spec: WidgetSpec, l: Layer, x: Float, y: Float, lw: Float, lh: Float) {
        val trkCol = applyAlpha(resolveColor(ctx, spec, l.color, Color.parseColor("#E11D48")), l.alpha)
        val knobCol = applyAlpha(resolveColor(ctx, spec, l.stroke.ifBlank { "#FFFFFF" }, Color.WHITE), l.alpha)
        val h = min(lh, lw * 0.58f)
        val top = y + (lh - h) / 2f
        val r = h / 2f
        c.drawRoundRect(RectF(x, top, x + lw, top + h), r, r, Paint(SHAPE_FLAGS).apply { color = trkCol })
        val pad = h * 0.14f
        val knobR = (h - pad * 2f) / 2f
        c.drawCircle(x + lw - pad - knobR, top + h / 2f, knobR, Paint(SHAPE_FLAGS).apply { color = knobCol })
    }

    private fun drawCompass(ctx: Context, c: Canvas, spec: WidgetSpec, l: Layer, x: Float, y: Float, lw: Float, lh: Float) {
        val cx = x + lw / 2f
        val cy = y + lh / 2f
        val rad = min(lw, lh) / 2f * 0.94f
        val fg = applyAlpha(resolveColor(ctx, spec, l.color, Color.WHITE), l.alpha)
        val muted = applyAlpha(resolveColor(ctx, spec, l.track, Color.parseColor("#55FFFFFF")), l.alpha)
        val accent = applyAlpha(resolveColor(ctx, spec, l.stroke.ifBlank { "#D71921" }, Color.parseColor("#D71921")), l.alpha)

        val tickP = Paint(SHAPE_FLAGS).apply { strokeCap = Paint.Cap.ROUND }
        for (i in 0 until 36) {
            val a = (i * 10.0 - 90.0) * PI / 180.0
            val major = i % 9 == 0
            val inner = rad * if (major) 0.78f else 0.87f
            val outer = rad * 0.96f
            tickP.color = if (i == 0) accent else if (major) fg else muted
            tickP.strokeWidth = max(rad * if (major) 0.045f else 0.022f, 1.5f)
            c.drawLine(
                cx + (cos(a) * inner).toFloat(), cy + (sin(a) * inner).toFloat(),
                cx + (cos(a) * outer).toFloat(), cy + (sin(a) * outer).toFloat(), tickP
            )
        }
        val txtP = TextPaint(TEXT_FLAGS).apply {
            color = fg; textAlign = Paint.Align.CENTER; textSize = max(rad * 0.19f, 10f)
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val fm = txtP.fontMetrics
        val dy = -(fm.ascent + fm.descent) / 2f
        txtP.color = accent
        c.drawText("N", cx, cy - rad * 0.60f + dy, txtP)
        txtP.color = fg
        c.drawText("S", cx, cy + rad * 0.60f + dy, txtP)
        c.drawText("E", cx + rad * 0.60f, cy + dy, txtP)
        c.drawText("W", cx - rad * 0.60f, cy + dy, txtP)

        if (l.font == "dot") {
            val dotR = max(rad * 0.042f, 2f)
            val dp = Paint(SHAPE_FLAGS).apply { color = fg }
            val pts = arrayOf(
                0f to -0.34f, -0.10f to -0.22f, 0.10f to -0.22f, -0.20f to -0.10f, 0.20f to -0.10f,
                0f to -0.22f, 0f to -0.08f, 0f to 0.06f, 0f to 0.20f, 0f to 0.34f
            )
            pts.forEachIndexed { idx, (px, py) ->
                dp.color = if (idx == 0) accent else fg
                c.drawCircle(cx + px * rad, cy + py * rad, dotR, dp)
            }
        } else if (l.font == "needle") {
            val north = Path().apply {
                moveTo(cx, cy - rad * 0.42f); lineTo(cx + rad * 0.14f, cy); lineTo(cx - rad * 0.14f, cy); close()
            }
            val south = Path().apply {
                moveTo(cx, cy + rad * 0.42f); lineTo(cx + rad * 0.14f, cy); lineTo(cx - rad * 0.14f, cy); close()
            }
            c.drawPath(north, Paint(SHAPE_FLAGS).apply { color = accent })
            c.drawPath(south, Paint(SHAPE_FLAGS).apply { color = muted })
            c.drawCircle(cx, cy, rad * 0.08f, Paint(SHAPE_FLAGS).apply { color = fg })
        } else {
            val arrowP = Paint(SHAPE_FLAGS).apply {
                style = Paint.Style.STROKE; color = fg; strokeWidth = max(rad * 0.08f, 3f)
                strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
            }
            c.drawLine(cx, cy + rad * 0.28f, cx, cy - rad * 0.28f, arrowP)
            c.drawLine(cx - rad * 0.20f, cy - rad * 0.08f, cx, cy - rad * 0.28f, arrowP)
            c.drawLine(cx + rad * 0.20f, cy - rad * 0.08f, cx, cy - rad * 0.28f, arrowP)
        }
    }

    private fun dotMatrixGlyph(ch: Char): IntArray = when (ch.uppercaseChar()) {
        '0' -> intArrayOf(0b01110, 0b10001, 0b10011, 0b10101, 0b11001, 0b10001, 0b01110)
        '1' -> intArrayOf(0b00100, 0b01100, 0b00100, 0b00100, 0b00100, 0b00100, 0b01110)
        '2' -> intArrayOf(0b01110, 0b10001, 0b00001, 0b00110, 0b01000, 0b10000, 0b11111)
        '3' -> intArrayOf(0b11110, 0b00001, 0b00001, 0b01110, 0b00001, 0b00001, 0b11110)
        '4' -> intArrayOf(0b00010, 0b00110, 0b01010, 0b10010, 0b11111, 0b00010, 0b00010)
        '5' -> intArrayOf(0b11111, 0b10000, 0b11110, 0b00001, 0b00001, 0b10001, 0b01110)
        '6' -> intArrayOf(0b01110, 0b10000, 0b11110, 0b10001, 0b10001, 0b10001, 0b01110)
        '7' -> intArrayOf(0b11111, 0b00001, 0b00010, 0b00100, 0b01000, 0b01000, 0b01000)
        '8' -> intArrayOf(0b01110, 0b10001, 0b10001, 0b01110, 0b10001, 0b10001, 0b01110)
        '9' -> intArrayOf(0b01110, 0b10001, 0b10001, 0b01111, 0b00001, 0b00001, 0b01110)
        ':' -> intArrayOf(0b00000, 0b00100, 0b00100, 0b00000, 0b00100, 0b00100, 0b00000)
        else -> intArrayOf(0, 0, 0, 0, 0, 0, 0)
    }

    private fun drawDotClock(ctx: Context, c: Canvas, spec: WidgetSpec, l: Layer, x: Float, y: Float, lw: Float, lh: Float, widgetId: Int? = null) {
        val text = Data.resolve(ctx, l.text.ifBlank { "{time}" }, widgetId).trim()
        if (text.isEmpty()) return
        val onColor = applyAlpha(resolveColor(ctx, spec, l.color, Color.WHITE), l.alpha)
        val offColor = applyAlpha(resolveColor(ctx, spec, l.track, Color.parseColor("#22FFFFFF")), l.alpha)
        val charCols = text.map { if (it == ':') 3 else 5 }
        val totalCols = charCols.sum() + (text.length - 1).coerceAtLeast(0)
        val rows = 7
        val cell = min(lw / totalCols.coerceAtLeast(1), lh / rows)
        val totalW = cell * totalCols
        val totalH = cell * rows
        val startX = x + (lw - totalW) / 2f
        val startY = y + (lh - totalH) / 2f
        val rad = cell * 0.37f
        val onP = Paint(SHAPE_FLAGS).apply { color = onColor }
        val offP = Paint(SHAPE_FLAGS).apply { color = offColor }

        var colOffset = 0
        text.forEach { ch ->
            val glyph = dotMatrixGlyph(ch)
            val cols = if (ch == ':') 3 else 5
            val bitStart = if (ch == ':') 1 else 0
            for (r in 0 until rows) {
                for (col in 0 until cols) {
                    val bit = (glyph[r] shr (4 - (col + bitStart))) and 1
                    val cx = startX + (colOffset + col + 0.5f) * cell
                    val cy = startY + (r + 0.5f) * cell
                    if (bit == 1) c.drawCircle(cx, cy, rad, onP)
                    else if (Color.alpha(offColor) > 0) c.drawCircle(cx, cy, rad * 0.72f, offP)
                }
            }
            colOffset += cols + 1
        }
    }

    private fun drawTicTacToe(ctx: Context, c: Canvas, spec: WidgetSpec, l: Layer, x: Float, y: Float, lw: Float, lh: Float, widgetId: Int? = null) {
        val board = UserData.tttBoard(ctx, widgetId).padEnd(9, '_').take(9)
        val xCol = applyAlpha(resolveColor(ctx, spec, l.color, Color.parseColor("#111114")), l.alpha)
        val oCol = applyAlpha(resolveColor(ctx, spec, l.stroke.ifBlank { "#2563EB" }, Color.parseColor("#2563EB")), l.alpha)
        val cellCol = applyAlpha(resolveColor(ctx, spec, l.track, Color.parseColor("#14000000")), l.alpha)
        val side = min(lw, lh)
        val sx = x + (lw - side) / 2f
        val sy = y + (lh - side) / 2f
        val gap = side * 0.055f
        val cell = (side - gap * 2f) / 3f
        val cr = cell * 0.22f
        val cellP = Paint(SHAPE_FLAGS).apply { color = cellCol }
        val strokeW = max(cell * 0.18f, 3f)
        val xP = Paint(SHAPE_FLAGS).apply { style = Paint.Style.STROKE; color = xCol; strokeWidth = strokeW; strokeCap = Paint.Cap.ROUND }
        val oP = Paint(SHAPE_FLAGS).apply { style = Paint.Style.STROKE; color = oCol; strokeWidth = strokeW; strokeCap = Paint.Cap.ROUND }

        for (i in 0 until 9) {
            val r = i / 3
            val col = i % 3
            val cx = sx + col * (cell + gap)
            val cy = sy + r * (cell + gap)
            if (Color.alpha(cellCol) > 0) {
                c.drawRoundRect(RectF(cx, cy, cx + cell, cy + cell), cr, cr, cellP)
            }
            val pad = cell * 0.26f
            when (board[i]) {
                'X' -> {
                    c.drawLine(cx + pad, cy + pad, cx + cell - pad, cy + cell - pad, xP)
                    c.drawLine(cx + cell - pad, cy + pad, cx + pad, cy + cell - pad, xP)
                }
                'O' -> {
                    c.drawCircle(cx + cell / 2f, cy + cell / 2f, cell * 0.29f, oP)
                }
            }
        }
    }

    private fun drawCalculator(ctx: Context, c: Canvas, spec: WidgetSpec, l: Layer, x: Float, y: Float, lw: Float, lh: Float, widgetId: Int? = null) {
        val accent = applyAlpha(resolveColor(ctx, spec, l.color, Color.parseColor("#2563EB")), l.alpha)
        val trayCol = applyAlpha(resolveColor(ctx, spec, l.track, Color.parseColor("#18000000")), l.alpha)
        val txtCol = applyAlpha(resolveColor(ctx, spec, l.stroke.ifBlank { "#111114" }, Color.parseColor("#111114")), l.alpha)
        val disp = UserData.calcDisplay(ctx, widgetId)

        val splitW = lw * 0.44f
        val gap = min(lw, lh) * 0.045f
        val dispH = lh * 0.72f
        val r = min(lw, lh) * 0.08f
        val trayP = Paint(SHAPE_FLAGS).apply { color = trayCol }
        val accP = Paint(SHAPE_FLAGS).apply { color = accent }

        // Left display panel
        c.drawRoundRect(RectF(x, y, x + splitW - gap, y + dispH), r, r, trayP)
        val dispTextP = TextPaint(TEXT_FLAGS).apply {
            color = txtCol; textAlign = Paint.Align.RIGHT; textSize = max(lh * 0.20f, 14f)
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        c.drawText(disp, x + splitW - gap * 1.8f, y + dispH - gap * 1.2f, dispTextP)

        // Bottom left COPY & = pills
        val botY = y + dispH + gap
        val botH = lh - dispH - gap
        val halfBot = (splitW - gap * 2f) / 2f
        c.drawRoundRect(RectF(x, botY, x + halfBot, y + lh), botH / 2f, botH / 2f, trayP)
        c.drawRoundRect(RectF(x + halfBot + gap, botY, x + splitW - gap, y + lh), botH / 2f, botH / 2f, accP)
        val eqP = TextPaint(TEXT_FLAGS).apply {
            color = Color.WHITE; textAlign = Paint.Align.CENTER; textSize = max(botH * 0.56f, 10f)
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val fm = eqP.fontMetrics
        val dy = -(fm.ascent + fm.descent) / 2f
        c.drawText("=", x + halfBot + gap + halfBot / 2f, botY + botH / 2f + dy, eqP)
        val cpP = TextPaint(TEXT_FLAGS).apply {
            color = txtCol; textAlign = Paint.Align.CENTER; textSize = max(botH * 0.36f, 8f)
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val fm2 = cpP.fontMetrics
        c.drawText("AC", x + halfBot / 2f, botY + botH / 2f - (fm2.ascent + fm2.descent) / 2f, cpP)

        // Right 4x4 keypad grid (4th column in accent color)
        val gx = x + splitW + gap * 0.4f
        val gw = lw - splitW - gap * 0.4f
        val kGap = gap * 0.72f
        val kw = (gw - kGap * 3f) / 4f
        val kh = (lh - kGap * 3f) / 4f
        val kr = min(kw, kh) * 0.24f
        for (row in 0 until 4) {
            for (col in 0 until 4) {
                val kx = gx + col * (kw + kGap)
                val ky = y + row * (kh + kGap)
                c.drawRoundRect(RectF(kx, ky, kx + kw, ky + kh), kr, kr, if (col == 3) accP else trayP)
            }
        }
    }

    private fun drawVinyl(ctx: Context, c: Canvas, spec: WidgetSpec, l: Layer, x: Float, y: Float, lw: Float, lh: Float) {
        val cx = x + lw / 2f
        val cy = y + lh / 2f
        val rad = min(lw, lh) / 2f * 0.92f
        val labelCol = applyAlpha(resolveColor(ctx, spec, l.color, Color.parseColor("#D71921")), l.alpha)
        val platterCol = applyAlpha(resolveColor(ctx, spec, l.track, Color.parseColor("#111114")), l.alpha)
        val arcCol = applyAlpha(resolveColor(ctx, spec, l.stroke.ifBlank { "#D71921" }, Color.parseColor("#D71921")), l.alpha)

        c.drawCircle(cx, cy, rad * 0.86f, Paint(SHAPE_FLAGS).apply { color = platterCol })
        val grooveP = Paint(SHAPE_FLAGS).apply {
            style = Paint.Style.STROKE; color = Color.parseColor("#24FFFFFF"); strokeWidth = max(rad * 0.015f, 1f)
        }
        for (f in floatArrayOf(0.74f, 0.62f, 0.50f)) c.drawCircle(cx, cy, rad * f, grooveP)
        c.drawCircle(cx, cy, rad * 0.30f, Paint(SHAPE_FLAGS).apply { color = labelCol })
        c.drawCircle(cx, cy, rad * 0.09f, Paint(SHAPE_FLAGS).apply { color = Color.WHITE })

        val arcP = Paint(SHAPE_FLAGS).apply {
            style = Paint.Style.STROKE; color = arcCol; strokeWidth = max(rad * 0.075f, 3f); strokeCap = Paint.Cap.ROUND
        }
        c.drawArc(RectF(cx - rad * 0.96f, cy - rad * 0.96f, cx + rad * 0.96f, cy + rad * 0.96f), -90f, 118f, false, arcP)
    }

    private fun drawHorizon(ctx: Context, c: Canvas, spec: WidgetSpec, l: Layer, x: Float, y: Float, lw: Float, lh: Float, widgetId: Int? = null) {
        val cx = x + lw / 2f
        val cy = y + lh / 2f
        val rad = min(lw, lh) / 2f * 0.96f
        val skyCol = applyAlpha(resolveColor(ctx, spec, l.color, Color.parseColor("#2B86C5")), l.alpha)
        val nightCol = applyAlpha(resolveColor(ctx, spec, l.track, Color.parseColor("#0D1117")), l.alpha)
        val sunCol = applyAlpha(resolveColor(ctx, spec, l.stroke.ifBlank { "#FBBF24" }, Color.parseColor("#FBBF24")), l.alpha)

        val clip = Path().apply { addCircle(cx, cy, rad, Path.Direction.CW) }
        c.save()
        c.clipPath(clip)
        c.drawRect(cx - rad, cy - rad, cx + rad, cy, Paint(SHAPE_FLAGS).apply { color = skyCol })
        c.drawRect(cx - rad, cy, cx + rad, cy + rad, Paint(SHAPE_FLAGS).apply { color = nightCol })
        // Rising sun on left horizon
        c.drawCircle(cx - rad * 0.42f, cy, rad * 0.16f, Paint(SHAPE_FLAGS).apply { color = sunCol })
        // Setting sun on right horizon
        c.drawCircle(cx + rad * 0.42f, cy, rad * 0.14f, Paint(SHAPE_FLAGS).apply { color = Color.parseColor("#F59E0B") })
        val tp = TextPaint(TEXT_FLAGS).apply {
            color = Color.WHITE; textAlign = Paint.Align.CENTER; textSize = max(rad * 0.17f, 10f)
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val (fallbackSr, fallbackSs) = Data.seasonalSunTimes()
            val sr = UserData.weatherSunrise(ctx, widgetId).ifBlank { fallbackSr }
            val ss = UserData.weatherSunset(ctx, widgetId).ifBlank { fallbackSs }
        c.drawText(sr, cx, cy - rad * 0.34f, tp)
        c.drawText(ss, cx, cy + rad * 0.48f, tp)
        c.restore()
    }

    private fun drawAnalogClock(ctx: Context, c: Canvas, spec: WidgetSpec, l: Layer, x: Float, y: Float, lw: Float, lh: Float) {
        val cx = x + lw / 2f
        val cy = y + lh / 2f
        val rad = min(lw, lh) / 2f * 0.94f
        val primary = applyAlpha(resolveColor(ctx, spec, l.color, Color.WHITE), l.alpha)
        val muted = applyAlpha(resolveColor(ctx, spec, l.track, Color.parseColor("#66FFFFFF")), l.alpha)
        val accent = if (l.stroke.isNotBlank()) resolveColor(ctx, spec, l.stroke, primary) else primary

        when (l.font) {
            "pill" -> {
                val pTick = Paint(SHAPE_FLAGS).apply { strokeCap = Paint.Cap.ROUND }
                for (i in 0 until 12) {
                    val angle = (i * 30.0 - 90.0) * PI / 180.0
                    if (i % 3 == 0) {
                        pTick.color = primary
                        pTick.strokeWidth = max(rad * 0.13f, 4f)
                        c.drawLine(
                            cx + (cos(angle) * rad * 0.72f).toFloat(), cy + (sin(angle) * rad * 0.72f).toFloat(),
                            cx + (cos(angle) * rad * 0.88f).toFloat(), cy + (sin(angle) * rad * 0.88f).toFloat(), pTick
                        )
                    } else {
                        c.drawCircle(
                            cx + (cos(angle) * rad * 0.80f).toFloat(), cy + (sin(angle) * rad * 0.80f).toFloat(),
                            max(rad * 0.06f, 2.5f), Paint(SHAPE_FLAGS).apply { color = muted }
                        )
                    }
                }
            }
            "nothing" -> {
                val tickPaint = Paint(SHAPE_FLAGS).apply { strokeCap = Paint.Cap.ROUND }
                for (i in 0 until 60) {
                    val angle = (i * 6.0 - 90.0) * PI / 180.0
                    val major = i % 5 == 0
                    val inner = rad * if (major) 0.80f else 0.89f
                    val outer = rad * 0.96f
                    tickPaint.color = if (major) primary else muted
                    tickPaint.strokeWidth = max(rad * if (major) 0.036f else 0.016f, 1.2f)
                    c.drawLine(
                        cx + (cos(angle) * inner).toFloat(), cy + (sin(angle) * inner).toFloat(),
                        cx + (cos(angle) * outer).toFloat(), cy + (sin(angle) * outer).toFloat(), tickPaint
                    )
                }
            }
            "expressive" -> {
                for (i in 0 until 4) {
                    val angle = (i * 90.0 - 90.0) * PI / 180.0
                    c.drawCircle(
                        cx + (cos(angle) * rad * 0.78f).toFloat(), cy + (sin(angle) * rad * 0.78f).toFloat(),
                        max(rad * 0.055f, 3f), Paint(SHAPE_FLAGS).apply { color = muted }
                    )
                }
            }
            else -> {
                val ringPaint = Paint(SHAPE_FLAGS).apply {
                    style = Paint.Style.STROKE; strokeWidth = max(rad * 0.045f, 2f); color = muted
                }
                c.drawCircle(cx, cy, rad, ringPaint)
                val tickPaint = Paint(SHAPE_FLAGS).apply { strokeCap = Paint.Cap.ROUND }
                for (i in 0 until 12) {
                    val angle = (i * 30.0 - 90.0) * PI / 180.0
                    val major = i % 3 == 0
                    val inner = rad * if (major) 0.78f else 0.86f
                    val outer = rad * 0.94f
                    tickPaint.color = if (major) primary else muted
                    tickPaint.strokeWidth = max(rad * if (major) 0.055f else 0.03f, 2f)
                    c.drawLine(
                        cx + (cos(angle) * inner).toFloat(), cy + (sin(angle) * inner).toFloat(),
                        cx + (cos(angle) * outer).toFloat(), cy + (sin(angle) * outer).toFloat(), tickPaint
                    )
                }
            }
        }

        val cal = Calendar.getInstance()
        val hour = cal.get(Calendar.HOUR)
        val minute = cal.get(Calendar.MINUTE)
        val sec = cal.get(Calendar.SECOND)
        val hourAngle = ((hour + minute / 60.0) * 30.0 - 90.0) * PI / 180.0
        val minAngle = (minute * 6.0 - 90.0) * PI / 180.0
        val secAngle = (sec * 6.0 - 90.0) * PI / 180.0

        c.drawCircle(
            cx + (cos(secAngle) * rad * 0.76f).toFloat(),
            cy + (sin(secAngle) * rad * 0.76f).toFloat(),
            max(rad * 0.045f, 3f),
            Paint(SHAPE_FLAGS).apply { color = applyAlpha(accent, 0.8f) }
        )

        val hourPaint = Paint(SHAPE_FLAGS).apply {
            color = primary
            strokeWidth = max(rad * 0.088f, 4f)
            strokeCap = Paint.Cap.ROUND
        }
        c.drawLine(cx, cy, cx + (cos(hourAngle) * rad * 0.52f).toFloat(), cy + (sin(hourAngle) * rad * 0.52f).toFloat(), hourPaint)

        val minPaint = Paint(SHAPE_FLAGS).apply {
            color = accent
            strokeWidth = max(rad * 0.056f, 3f)
            strokeCap = Paint.Cap.ROUND
        }
        c.drawLine(cx, cy, cx + (cos(minAngle) * rad * 0.74f).toFloat(), cy + (sin(minAngle) * rad * 0.74f).toFloat(), minPaint)

        c.drawCircle(cx, cy, max(rad * 0.075f, 4f), Paint(SHAPE_FLAGS).apply { color = primary })
    }

    private fun drawImageLayer(ctx: Context, c: Canvas, l: Layer, x: Float, y: Float, lw: Float, lh: Float, widgetId: Int? = null) {
        val rect = RectF(x, y, x + lw, y + lh)
        val r = l.radius * min(lw, lh)
        val clip = Path().apply { addRoundRect(rect, r, r, Path.Direction.CW) }
        val src = if (l.imageUri == "@user_photo") UserData.photoPath(ctx, widgetId) else l.imageUri
        val bmp = loadBitmap(src)

        c.save()
        c.clipPath(clip)
        if (bmp != null) {
            drawCenterCrop(c, bmp, rect)
        } else {
            val ph = Paint(SHAPE_FLAGS).apply {
                shader = LinearGradient(
                    x, y, x, y + lh,
                    intArrayOf(
                        Color.parseColor("#1E2942"),
                        Color.parseColor("#4A3B5C"),
                        Color.parseColor("#D97B59"),
                        Color.parseColor("#F3B562")
                    ),
                    null, Shader.TileMode.CLAMP
                )
            }
            c.drawRect(rect, ph)
            c.drawCircle(
                x + lw * 0.68f, y + lh * 0.34f, min(lw, lh) * 0.14f,
                Paint(SHAPE_FLAGS).apply { color = Color.parseColor("#FDE68A") }
            )
            val backHill = Path().apply {
                moveTo(x, y + lh)
                lineTo(x + lw * 0.28f, y + lh * 0.52f)
                lineTo(x + lw * 0.58f, y + lh * 0.72f)
                lineTo(x + lw * 0.84f, y + lh * 0.56f)
                lineTo(x + lw, y + lh * 0.68f)
                lineTo(x + lw, y + lh)
                close()
            }
            c.drawPath(backHill, Paint(SHAPE_FLAGS).apply { color = Color.parseColor("#C72B2438") })
            val frontHill = Path().apply {
                moveTo(x, y + lh)
                lineTo(x, y + lh * 0.74f)
                lineTo(x + lw * 0.38f, y + lh * 0.64f)
                lineTo(x + lw * 0.72f, y + lh * 0.84f)
                lineTo(x + lw, y + lh * 0.74f)
                lineTo(x + lw, y + lh)
                close()
            }
            c.drawPath(frontHill, Paint(SHAPE_FLAGS).apply { color = Color.parseColor("#151320") })
        }
        c.restore()
    }

    private fun drawIcon(ctx: Context, c: Canvas, spec: WidgetSpec, l: Layer, x: Float, y: Float, lw: Float, lh: Float) {
        val col = applyAlpha(resolveColor(ctx, spec, l.color, Color.WHITE), l.alpha)
        val fillP = Paint(SHAPE_FLAGS).apply { color = col; style = Paint.Style.FILL }
        val d = min(lw, lh)
        val cx = x + lw / 2f
        val cy = y + lh / 2f
        val r = d * 0.42f
        val sw = (d * 0.11f).coerceIn(2f, 12f)
        val strokeP = Paint(SHAPE_FLAGS).apply {
            color = col
            style = Paint.Style.STROKE
            strokeWidth = sw
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }

        when (l.iconName.lowercase()) {
            "flame" -> {
                val p = Path().apply {
                    moveTo(cx, cy - r * 1.05f)
                    cubicTo(cx + r * 0.75f, cy - r * 0.30f, cx + r * 0.90f, cy + r * 0.55f, cx, cy + r * 0.98f)
                    cubicTo(cx - r * 0.90f, cy + r * 0.55f, cx - r * 0.75f, cy - r * 0.30f, cx, cy - r * 1.05f)
                    close()
                }
                c.drawPath(p, fillP)
                val inner = Path().apply {
                    moveTo(cx, cy - r * 0.15f)
                    cubicTo(cx + r * 0.34f, cy + r * 0.25f, cx + r * 0.30f, cy + r * 0.72f, cx, cy + r * 0.85f)
                    cubicTo(cx - r * 0.30f, cy + r * 0.72f, cx - r * 0.34f, cy + r * 0.25f, cx, cy - r * 0.15f)
                    close()
                }
                c.drawPath(inner, Paint(SHAPE_FLAGS).apply { color = Color.argb(115, 255, 255, 255) })
            }
            "bolt" -> {
                val p = Path().apply {
                    moveTo(cx + r * 0.15f, cy - r)
                    lineTo(cx - r * 0.58f, cy + r * 0.10f)
                    lineTo(cx + r * 0.04f, cy + r * 0.10f)
                    lineTo(cx - r * 0.18f, cy + r)
                    lineTo(cx + r * 0.58f, cy - r * 0.12f)
                    lineTo(cx - r * 0.04f, cy - r * 0.12f)
                    close()
                }
                c.drawPath(p, fillP)
            }
            "steps" -> {
                c.drawOval(RectF(cx - r * 0.70f, cy - r * 0.75f, cx - r * 0.14f, cy + r * 0.17f), fillP)
                c.drawCircle(cx - r * 0.42f, cy + r * 0.46f, r * 0.22f, fillP)
                c.drawOval(RectF(cx + r * 0.14f, cy - r * 0.25f, cx + r * 0.70f, cy + r * 0.67f), fillP)
                c.drawCircle(cx + r * 0.42f, cy + r * 0.86f, r * 0.22f, fillP)
            }
            "check" -> {
                val p = Path().apply {
                    moveTo(cx - r * 0.72f, cy + r * 0.04f)
                    lineTo(cx - r * 0.18f, cy + r * 0.58f)
                    lineTo(cx + r * 0.78f, cy - r * 0.52f)
                }
                strokeP.strokeWidth = sw * 1.25f
                c.drawPath(p, strokeP)
            }
            "calendar" -> {
                val left = cx - r * 0.82f
                val top = cy - r * 0.72f
                val boxW = r * 1.64f
                val boxH = r * 1.50f
                c.drawRoundRect(RectF(left, top, left + boxW, top + boxH), r * 0.25f, r * 0.25f, strokeP)
                c.drawLine(left, top + boxH * 0.34f, left + boxW, top + boxH * 0.34f, strokeP)
                c.drawLine(cx - r * 0.38f, top - r * 0.20f, cx - r * 0.38f, top + r * 0.14f, strokeP)
                c.drawLine(cx + r * 0.38f, top - r * 0.20f, cx + r * 0.38f, top + r * 0.14f, strokeP)
                c.drawCircle(cx - r * 0.30f, cy + r * 0.28f, r * 0.14f, fillP)
                c.drawCircle(cx + r * 0.30f, cy + r * 0.28f, r * 0.14f, fillP)
            }
            "quote" -> {
                for (dx in listOf(-r * 0.42f, r * 0.34f)) {
                    c.drawCircle(cx + dx, cy + r * 0.14f, r * 0.28f, fillP)
                    val tail = Path().apply {
                        moveTo(cx + dx - r * 0.24f, cy + r * 0.08f)
                        quadTo(cx + dx - r * 0.22f, cy - r * 0.56f, cx + dx + r * 0.18f, cy - r * 0.66f)
                    }
                    c.drawPath(tail, strokeP)
                }
            }
            "sun" -> {
                c.drawCircle(cx, cy, r * 0.44f, fillP)
                for (i in 0 until 8) {
                    val a = Math.toRadians(i * 45.0)
                    c.drawLine(
                        cx + cos(a).toFloat() * r * 0.68f, cy + sin(a).toFloat() * r * 0.68f,
                        cx + cos(a).toFloat() * r * 0.96f, cy + sin(a).toFloat() * r * 0.96f,
                        strokeP
                    )
                }
            }
            "moon" -> {
                val moon = Path().apply {
                    moveTo(cx + r * 0.22f, cy - r * 0.85f)
                    cubicTo(cx - r * 0.95f, cy - r * 0.65f, cx - r * 0.95f, cy + r * 0.78f, cx + r * 0.32f, cy + r * 0.86f)
                    cubicTo(cx + r * 0.68f, cy + r * 0.84f, cx + r * 0.92f, cy + r * 0.55f, cx + r * 0.88f, cy + r * 0.36f)
                    cubicTo(cx + r * 0.12f, cy + r * 0.48f, cx - r * 0.28f, cy - r * 0.20f, cx + r * 0.22f, cy - r * 0.85f)
                    close()
                }
                c.drawPath(moon, fillP)
            }
            "cloud" -> {
                c.drawCircle(cx - r * 0.18f, cy - r * 0.08f, r * 0.44f, fillP)
                c.drawCircle(cx + r * 0.34f, cy + r * 0.04f, r * 0.34f, fillP)
                c.drawRoundRect(RectF(cx - r * 0.78f, cy + r * 0.04f, cx + r * 0.78f, cy + r * 0.56f), r * 0.26f, r * 0.26f, fillP)
            }
            "heart" -> {
                val h = Path().apply {
                    moveTo(cx, cy + r * 0.86f)
                    cubicTo(cx - r * 1.10f, cy + r * 0.16f, cx - r * 0.92f, cy - r * 0.86f, cx, cy - r * 0.28f)
                    cubicTo(cx + r * 0.92f, cy - r * 0.86f, cx + r * 1.10f, cy + r * 0.16f, cx, cy + r * 0.86f)
                    close()
                }
                c.drawPath(h, fillP)
            }
            "star" -> {
                val p = Path()
                for (i in 0 until 10) {
                    val a = Math.toRadians((i * 36 - 90).toDouble())
                    val rad = if (i % 2 == 0) r else r * 0.44f
                    val px = cx + cos(a).toFloat() * rad
                    val py = cy + sin(a).toFloat() * rad
                    if (i == 0) p.moveTo(px, py) else p.lineTo(px, py)
                }
                p.close()
                c.drawPath(p, fillP)
            }
            "clock" -> {
                c.drawCircle(cx, cy, r * 0.86f, strokeP)
                c.drawLine(cx, cy, cx, cy - r * 0.46f, strokeP)
                c.drawLine(cx, cy, cx + r * 0.36f, cy + r * 0.18f, strokeP)
            }
            "wifi" -> {
                val baseCy = cy + r * 0.52f
                c.drawCircle(cx, baseCy, r * 0.14f, fillP)
                for (scale in floatArrayOf(0.45f, 0.78f, 1.10f)) {
                    val ar = r * scale
                    c.drawArc(RectF(cx - ar, baseCy - ar, cx + ar, baseCy + ar), -135f, 90f, false, strokeP)
                }
            }
            "bluetooth" -> {
                val p = Path().apply {
                    moveTo(cx - r * 0.42f, cy - r * 0.42f)
                    lineTo(cx + r * 0.42f, cy + r * 0.40f)
                    lineTo(cx, cy + r * 0.86f)
                    lineTo(cx, cy - r * 0.86f)
                    lineTo(cx + r * 0.42f, cy - r * 0.40f)
                    lineTo(cx - r * 0.42f, cy + r * 0.42f)
                }
                c.drawPath(p, strokeP)
            }
            "torch" -> {
                val head = Path().apply {
                    moveTo(cx - r * 0.48f, cy - r * 0.78f)
                    lineTo(cx + r * 0.48f, cy - r * 0.78f)
                    lineTo(cx + r * 0.26f, cy - r * 0.22f)
                    lineTo(cx - r * 0.26f, cy - r * 0.22f)
                    close()
                }
                c.drawPath(head, fillP)
                c.drawRoundRect(RectF(cx - r * 0.24f, cy - r * 0.14f, cx + r * 0.24f, cy + r * 0.82f), r * 0.14f, r * 0.14f, fillP)
                c.drawCircle(cx, cy + r * 0.18f, r * 0.09f, Paint(SHAPE_FLAGS).apply { color = Color.argb(90, 0, 0, 0) })
            }
            "search" -> {
                val cr = r * 0.56f
                val scx = cx - r * 0.16f
                val scy = cy - r * 0.16f
                c.drawCircle(scx, scy, cr, strokeP)
                c.drawLine(scx + cr * 0.72f, scy + cr * 0.72f, cx + r * 0.82f, cy + r * 0.82f, strokeP)
            }
            "mic" -> {
                c.drawRoundRect(RectF(cx - r * 0.28f, cy - r * 0.84f, cx + r * 0.28f, cy + r * 0.12f), r * 0.28f, r * 0.28f, fillP)
                c.drawArc(RectF(cx - r * 0.54f, cy - r * 0.38f, cx + r * 0.54f, cy + r * 0.46f), 0f, 180f, false, strokeP)
                c.drawLine(cx, cy + r * 0.46f, cx, cy + r * 0.86f, strokeP)
                c.drawLine(cx - r * 0.34f, cy + r * 0.86f, cx + r * 0.34f, cy + r * 0.86f, strokeP)
            }
            "play" -> {
                val p = Path().apply {
                    moveTo(cx - r * 0.44f, cy - r * 0.72f)
                    lineTo(cx + r * 0.74f, cy)
                    lineTo(cx - r * 0.44f, cy + r * 0.72f)
                    close()
                }
                c.drawPath(p, fillP)
            }
            "pause" -> {
                val bw = r * 0.32f
                c.drawRoundRect(RectF(cx - r * 0.52f, cy - r * 0.68f, cx - r * 0.52f + bw, cy + r * 0.68f), bw * 0.35f, bw * 0.35f, fillP)
                c.drawRoundRect(RectF(cx + r * 0.20f, cy - r * 0.68f, cx + r * 0.20f + bw, cy + r * 0.68f), bw * 0.35f, bw * 0.35f, fillP)
            }
            "prev" -> {
                c.drawRoundRect(RectF(cx - r * 0.66f, cy - r * 0.62f, cx - r * 0.44f, cy + r * 0.62f), r * 0.1f, r * 0.1f, fillP)
                val p = Path().apply {
                    moveTo(cx + r * 0.64f, cy - r * 0.62f)
                    lineTo(cx - r * 0.34f, cy)
                    lineTo(cx + r * 0.64f, cy + r * 0.62f)
                    close()
                }
                c.drawPath(p, fillP)
            }
            "next" -> {
                c.drawRoundRect(RectF(cx + r * 0.44f, cy - r * 0.62f, cx + r * 0.66f, cy + r * 0.62f), r * 0.1f, r * 0.1f, fillP)
                val p = Path().apply {
                    moveTo(cx - r * 0.64f, cy - r * 0.62f)
                    lineTo(cx + r * 0.34f, cy)
                    lineTo(cx - r * 0.64f, cy + r * 0.62f)
                    close()
                }
                c.drawPath(p, fillP)
            }
            "droplet" -> {
                val p = Path().apply {
                    moveTo(cx, cy - r * 0.92f)
                    cubicTo(cx + r * 0.78f, cy - r * 0.05f, cx + r * 0.80f, cy + r * 0.88f, cx, cy + r * 0.92f)
                    cubicTo(cx - r * 0.80f, cy + r * 0.88f, cx - r * 0.78f, cy - r * 0.05f, cx, cy - r * 0.92f)
                    close()
                }
                c.drawPath(p, fillP)
            }
            "music" -> {
                c.drawCircle(cx - r * 0.34f, cy + r * 0.56f, r * 0.26f, fillP)
                c.drawCircle(cx + r * 0.44f, cy + r * 0.40f, r * 0.26f, fillP)
                c.drawLine(cx - r * 0.12f, cy + r * 0.52f, cx - r * 0.12f, cy - r * 0.68f, strokeP)
                c.drawLine(cx + r * 0.66f, cy + r * 0.36f, cx + r * 0.66f, cy - r * 0.84f, strokeP)
                c.drawLine(cx - r * 0.12f, cy - r * 0.68f, cx + r * 0.66f, cy - r * 0.84f, strokeP)
            }
            "power" -> {
                c.drawArc(RectF(cx - r * 0.72f, cy - r * 0.64f, cx + r * 0.72f, cy + r * 0.80f), -55f, 290f, false, strokeP)
                c.drawLine(cx, cy - r * 0.88f, cx, cy - r * 0.08f, strokeP)
            }
            "airplane" -> {
                val p = Path().apply {
                    moveTo(cx, cy - r * 0.88f)
                    lineTo(cx + r * 0.16f, cy - r * 0.18f)
                    lineTo(cx + r * 0.88f, cy + r * 0.14f)
                    lineTo(cx + r * 0.88f, cy + r * 0.34f)
                    lineTo(cx + r * 0.16f, cy + r * 0.16f)
                    lineTo(cx + r * 0.14f, cy + r * 0.62f)
                    lineTo(cx + r * 0.40f, cy + r * 0.80f)
                    lineTo(cx + r * 0.40f, cy + r * 0.92f)
                    lineTo(cx, cy + r * 0.80f)
                    lineTo(cx - r * 0.40f, cy + r * 0.92f)
                    lineTo(cx - r * 0.40f, cy + r * 0.80f)
                    lineTo(cx - r * 0.14f, cy + r * 0.62f)
                    lineTo(cx - r * 0.16f, cy + r * 0.16f)
                    lineTo(cx - r * 0.88f, cy + r * 0.34f)
                    lineTo(cx - r * 0.88f, cy + r * 0.14f)
                    lineTo(cx - r * 0.16f, cy - r * 0.18f)
                    close()
                }
                c.drawPath(p, fillP)
            }
            "hotspot" -> {
                c.drawCircle(cx, cy + r * 0.12f, r * 0.16f, fillP)
                c.drawArc(RectF(cx - r * 0.48f, cy - r * 0.36f, cx + r * 0.48f, cy + r * 0.60f), 145f, 250f, false, strokeP)
                c.drawArc(RectF(cx - r * 0.82f, cy - r * 0.70f, cx + r * 0.82f, cy + r * 0.94f), 145f, 250f, false, strokeP)
            }
            "mobile_data" -> {
                c.drawLine(cx - r * 0.32f, cy + r * 0.68f, cx - r * 0.32f, cy - r * 0.64f, strokeP)
                c.drawLine(cx - r * 0.62f, cy - r * 0.34f, cx - r * 0.32f, cy - r * 0.66f, strokeP)
                c.drawLine(cx - r * 0.02f, cy - r * 0.34f, cx - r * 0.32f, cy - r * 0.66f, strokeP)
                c.drawLine(cx + r * 0.32f, cy - r * 0.68f, cx + r * 0.32f, cy + r * 0.64f, strokeP)
                c.drawLine(cx + r * 0.02f, cy + r * 0.34f, cx + r * 0.32f, cy + r * 0.66f, strokeP)
                c.drawLine(cx + r * 0.62f, cy + r * 0.34f, cx + r * 0.32f, cy + r * 0.66f, strokeP)
            }
            "rotate" -> {
                c.drawArc(RectF(cx - r * 0.70f, cy - r * 0.70f, cx + r * 0.70f, cy + r * 0.70f), -45f, 260f, false, strokeP)
                c.drawLine(cx + r * 0.50f, cy - r * 0.82f, cx + r * 0.50f, cy - r * 0.40f, strokeP)
                c.drawLine(cx + r * 0.14f, cy - r * 0.44f, cx + r * 0.50f, cy - r * 0.40f, strokeP)
            }
            "dnd" -> {
                c.drawCircle(cx, cy, r * 0.78f, strokeP)
                c.drawLine(cx - r * 0.42f, cy, cx + r * 0.42f, cy, strokeP)
            }
            "dark_mode" -> {
                c.drawCircle(cx, cy, r * 0.78f, strokeP)
                c.drawArc(RectF(cx - r * 0.78f, cy - r * 0.78f, cx + r * 0.78f, cy + r * 0.78f), -90f, 180f, true, fillP)
            }
            "location" -> {
                val p = Path().apply {
                    moveTo(cx, cy + r * 0.90f)
                    cubicTo(cx + r * 0.76f, cy + r * 0.14f, cx + r * 0.76f, cy - r * 0.82f, cx, cy - r * 0.82f)
                    cubicTo(cx - r * 0.76f, cy - r * 0.82f, cx - r * 0.76f, cy + r * 0.14f, cx, cy + r * 0.90f)
                    close()
                }
                c.drawPath(p, strokeP)
                c.drawCircle(cx, cy - r * 0.16f, r * 0.24f, fillP)
            }
            "alarm" -> {
                c.drawCircle(cx, cy + r * 0.08f, r * 0.66f, strokeP)
                c.drawLine(cx, cy + r * 0.08f, cx, cy - r * 0.28f, strokeP)
                c.drawLine(cx, cy + r * 0.08f, cx + r * 0.26f, cy + r * 0.22f, strokeP)
                c.drawLine(cx - r * 0.76f, cy - r * 0.54f, cx - r * 0.42f, cy - r * 0.80f, strokeP)
                c.drawLine(cx + r * 0.76f, cy - r * 0.54f, cx + r * 0.42f, cy - r * 0.80f, strokeP)
            }
            "hourglass" -> {
                c.drawLine(cx - r * 0.56f, cy - r * 0.82f, cx + r * 0.56f, cy - r * 0.82f, strokeP)
                c.drawLine(cx - r * 0.56f, cy + r * 0.82f, cx + r * 0.56f, cy + r * 0.82f, strokeP)
                val p = Path().apply {
                    moveTo(cx - r * 0.48f, cy - r * 0.80f); lineTo(cx + r * 0.48f, cy - r * 0.80f)
                    lineTo(cx, cy); lineTo(cx + r * 0.48f, cy + r * 0.80f); lineTo(cx - r * 0.48f, cy + r * 0.80f)
                    lineTo(cx, cy); close()
                }
                c.drawPath(p, strokeP)
            }
            "runner" -> {
                c.drawCircle(cx + r * 0.18f, cy - r * 0.68f, r * 0.20f, fillP)
                c.drawLine(cx + r * 0.10f, cy - r * 0.36f, cx - r * 0.10f, cy + r * 0.14f, strokeP)
                c.drawLine(cx - r * 0.42f, cy - r * 0.12f, cx + r * 0.46f, cy - r * 0.24f, strokeP)
                c.drawLine(cx - r * 0.10f, cy + r * 0.14f, cx + r * 0.34f, cy + r * 0.76f, strokeP)
                c.drawLine(cx - r * 0.10f, cy + r * 0.14f, cx - r * 0.48f, cy + r * 0.62f, strokeP)
            }
            "smartphone" -> {
                c.drawRoundRect(RectF(cx - r * 0.48f, cy - r * 0.84f, cx + r * 0.48f, cy + r * 0.84f), r * 0.16f, r * 0.16f, strokeP)
                c.drawLine(cx - r * 0.18f, cy + r * 0.60f, cx + r * 0.18f, cy + r * 0.60f, strokeP)
            }
            "cpu" -> {
                c.drawRoundRect(RectF(cx - r * 0.48f, cy - r * 0.48f, cx + r * 0.48f, cy + r * 0.48f), r * 0.12f, r * 0.12f, strokeP)
                c.drawRect(RectF(cx - r * 0.18f, cy - r * 0.18f, cx + r * 0.18f, cy + r * 0.18f), fillP)
                for (off in floatArrayOf(-0.24f, 0.24f)) {
                    c.drawLine(cx + r * off, cy - r * 0.82f, cx + r * off, cy - r * 0.50f, strokeP)
                    c.drawLine(cx + r * off, cy + r * 0.50f, cx + r * off, cy + r * 0.82f, strokeP)
                    c.drawLine(cx - r * 0.82f, cy + r * off, cx - r * 0.50f, cy + r * off, strokeP)
                    c.drawLine(cx + r * 0.50f, cy + r * off, cx + r * 0.82f, cy + r * off, strokeP)
                }
            }
            "volume" -> {
                val p = Path().apply {
                    moveTo(cx - r * 0.72f, cy - r * 0.26f); lineTo(cx - r * 0.32f, cy - r * 0.26f)
                    lineTo(cx + r * 0.14f, cy - r * 0.66f); lineTo(cx + r * 0.14f, cy + r * 0.66f)
                    lineTo(cx - r * 0.32f, cy + r * 0.26f); lineTo(cx - r * 0.72f, cy + r * 0.26f); close()
                }
                c.drawPath(p, fillP)
                c.drawArc(RectF(cx - r * 0.04f, cy - r * 0.42f, cx + r * 0.52f, cy + r * 0.42f), -45f, 90f, false, strokeP)
                c.drawArc(RectF(cx + r * 0.08f, cy - r * 0.66f, cx + r * 0.84f, cy + r * 0.66f), -45f, 90f, false, strokeP)
            }
            "brightness" -> {
                c.drawCircle(cx, cy, r * 0.36f, fillP)
                for (i in 0 until 8) {
                    val a = i * 45.0 * PI / 180.0
                    c.drawLine(
                        cx + (cos(a) * r * 0.58f).toFloat(), cy + (sin(a) * r * 0.58f).toFloat(),
                        cx + (cos(a) * r * 0.84f).toFloat(), cy + (sin(a) * r * 0.84f).toFloat(), strokeP
                    )
                }
            }
            "cloud_sun" -> {
                val sunP = Paint(SHAPE_FLAGS).apply { color = Color.parseColor("#FACC15") }
                c.drawCircle(cx + r * 0.32f, cy - r * 0.32f, r * 0.34f, sunP)
                c.drawCircle(cx - r * 0.34f, cy + r * 0.18f, r * 0.34f, fillP)
                c.drawCircle(cx + r * 0.02f, cy - r * 0.04f, r * 0.40f, fillP)
                c.drawCircle(cx + r * 0.38f, cy + r * 0.20f, r * 0.30f, fillP)
                c.drawRect(RectF(cx - r * 0.34f, cy + r * 0.16f, cx + r * 0.38f, cy + r * 0.52f), fillP)
            }
            "cloud_rain" -> {
                c.drawCircle(cx - r * 0.30f, cy - r * 0.12f, r * 0.34f, fillP)
                c.drawCircle(cx + r * 0.04f, cy - r * 0.34f, r * 0.40f, fillP)
                c.drawCircle(cx + r * 0.40f, cy - r * 0.10f, r * 0.30f, fillP)
                c.drawRect(RectF(cx - r * 0.30f, cy - r * 0.14f, cx + r * 0.40f, cy + r * 0.22f), fillP)
                for (dx in floatArrayOf(-0.30f, 0.04f, 0.36f)) {
                    c.drawLine(cx + r * dx, cy + r * 0.40f, cx + r * (dx - 0.12f), cy + r * 0.78f, strokeP)
                }
            }
            "google_g" -> {
                val gStroke = max(r * 0.28f, 3f)
                val rect = RectF(cx - r * 0.68f, cy - r * 0.68f, cx + r * 0.68f, cy + r * 0.68f)
                val gp = Paint(SHAPE_FLAGS).apply { style = Paint.Style.STROKE; strokeWidth = gStroke; strokeCap = Paint.Cap.BUTT }
                gp.color = Color.parseColor("#EA4335"); c.drawArc(rect, 210f, 105f, false, gp)
                gp.color = Color.parseColor("#FBBC05"); c.drawArc(rect, 140f, 72f, false, gp)
                gp.color = Color.parseColor("#34A853"); c.drawArc(rect, 45f, 97f, false, gp)
                gp.color = Color.parseColor("#4285F4"); c.drawArc(rect, -8f, 56f, false, gp)
                c.drawLine(cx, cy, cx + r * 0.74f, cy, gp)
            }
            "lens" -> {
                val b = r * 0.66f
                val arm = r * 0.32f
                c.drawLine(cx - b, cy - b + arm, cx - b, cy - b, strokeP); c.drawLine(cx - b, cy - b, cx - b + arm, cy - b, strokeP)
                c.drawLine(cx + b - arm, cy - b, cx + b, cy - b, strokeP); c.drawLine(cx + b, cy - b, cx + b, cy - b + arm, strokeP)
                c.drawLine(cx - b, cy + b - arm, cx - b, cy + b, strokeP); c.drawLine(cx - b, cy + b, cx - b + arm, cy + b, strokeP)
                c.drawCircle(cx, cy, r * 0.24f, strokeP)
                c.drawCircle(cx + r * 0.46f, cy + r * 0.46f, r * 0.14f, fillP)
            }
            "headphones" -> {
                c.drawArc(RectF(cx - r * 0.72f, cy - r * 0.74f, cx + r * 0.72f, cy + r * 0.70f), 180f, 180f, false, strokeP)
                c.drawRoundRect(RectF(cx - r * 0.82f, cy - r * 0.04f, cx - r * 0.42f, cy + r * 0.66f), r * 0.18f, r * 0.18f, fillP)
                c.drawRoundRect(RectF(cx + r * 0.42f, cy - r * 0.04f, cx + r * 0.82f, cy + r * 0.66f), r * 0.18f, r * 0.18f, fillP)
            }
            "plus" -> {
                c.drawLine(cx - r * 0.56f, cy, cx + r * 0.56f, cy, strokeP)
                c.drawLine(cx, cy - r * 0.56f, cx, cy + r * 0.56f, strokeP)
            }
            "minus" -> {
                c.drawLine(cx - r * 0.56f, cy, cx + r * 0.56f, cy, strokeP)
            }
            "folder" -> {
                val p = Path().apply {
                    moveTo(cx - r * 0.78f, cy - r * 0.56f); lineTo(cx - r * 0.14f, cy - r * 0.56f)
                    lineTo(cx + r * 0.06f, cy - r * 0.32f); lineTo(cx + r * 0.78f, cy - r * 0.32f)
                    lineTo(cx + r * 0.78f, cy + r * 0.64f); lineTo(cx - r * 0.78f, cy + r * 0.64f); close()
                }
                c.drawPath(p, strokeP)
            }
            "globe" -> {
                c.drawCircle(cx, cy, r * 0.76f, strokeP)
                c.drawOval(RectF(cx - r * 0.38f, cy - r * 0.76f, cx + r * 0.38f, cy + r * 0.76f), strokeP)
                c.drawLine(cx - r * 0.76f, cy, cx + r * 0.76f, cy, strokeP)
            }
            "phone" -> {
                val p = Path().apply {
                    moveTo(cx - r * 0.58f, cy - r * 0.68f); lineTo(cx - r * 0.22f, cy - r * 0.68f)
                    lineTo(cx - r * 0.14f, cy - r * 0.28f); lineTo(cx - r * 0.34f, cy - r * 0.12f)
                    quadTo(cx - r * 0.16f, cy + r * 0.18f, cx + r * 0.12f, cy + r * 0.34f)
                    lineTo(cx + r * 0.28f, cy + r * 0.14f); lineTo(cx + r * 0.68f, cy + r * 0.22f)
                    lineTo(cx + r * 0.68f, cy + r * 0.62f)
                    quadTo(cx - r * 0.58f, cy + r * 0.66f, cx - r * 0.58f, cy - r * 0.68f)
                    close()
                }
                c.drawPath(p, fillP)
            }
            "chat" -> {
                c.drawRoundRect(RectF(cx - r * 0.76f, cy - r * 0.62f, cx + r * 0.76f, cy + r * 0.42f), r * 0.32f, r * 0.32f, fillP)
                val tail = Path().apply {
                    moveTo(cx - r * 0.44f, cy + r * 0.36f); lineTo(cx - r * 0.66f, cy + r * 0.76f); lineTo(cx - r * 0.08f, cy + r * 0.36f); close()
                }
                c.drawPath(tail, fillP)
            }
            "target" -> {
                c.drawCircle(cx, cy, r * 0.86f, strokeP)
                c.drawCircle(cx, cy, r * 0.46f, strokeP)
                c.drawCircle(cx, cy, r * 0.18f, fillP)
            }
            else -> {
                val p = Path().apply {
                    moveTo(cx, cy - r)
                    quadTo(cx, cy, cx + r, cy)
                    quadTo(cx, cy, cx, cy + r)
                    quadTo(cx, cy, cx - r, cy)
                    quadTo(cx, cy, cx, cy - r)
                    close()
                }
                c.drawPath(p, fillP)
            }
        }
    }

    private fun drawSelectionFrame(c: Canvas, x: Float, y: Float, lw: Float, lh: Float, widgetW: Int) {
        val scale = max(widgetW / 720f, 1f)
        val stroke = Paint(SHAPE_FLAGS).apply {
            style = Paint.Style.STROKE
            strokeWidth = 3f * scale
            color = Color.parseColor("#0A84FF")
            pathEffect = DashPathEffect(floatArrayOf(12f * scale, 8f * scale), 0f)
        }
        c.drawRect(x, y, x + lw, y + lh, stroke)
        val handle = Paint(SHAPE_FLAGS).apply { color = Color.parseColor("#0A84FF") }
        val hr = 6.5f * scale
        c.drawCircle(x, y, hr, handle)
        c.drawCircle(x + lw, y, hr, handle)
        c.drawCircle(x, y + lh, hr, handle)
        c.drawCircle(x + lw, y + lh, hr, handle)
    }

    private fun loadBitmap(pathOrUri: String): Bitmap? {
        if (pathOrUri.isBlank()) return null
        return runCatching {
            val file = File(pathOrUri)
            if (file.exists()) {
                val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(file.absolutePath, opts)
                var sample = 1
                while (opts.outWidth / sample > 1440 || opts.outHeight / sample > 1440) sample *= 2
                BitmapFactory.decodeFile(file.absolutePath, BitmapFactory.Options().apply { inSampleSize = sample })
            } else null
        }.getOrNull()
    }

    private fun drawCenterCrop(c: Canvas, bmp: Bitmap, dst: RectF) {
        val bw = bmp.width.toFloat()
        val bh = bmp.height.toFloat()
        val dw = dst.width()
        val dh = dst.height()
        val scale = max(dw / bw, dh / bh)
        val sw = dw / scale
        val sh = dh / scale
        val left = ((bw - sw) / 2f).toInt().coerceAtLeast(0)
        val top = ((bh - sh) / 2f).toInt().coerceAtLeast(0)
        val src = Rect(left, top, (left + sw).toInt().coerceAtMost(bmp.width), (top + sh).toInt().coerceAtMost(bmp.height))
        c.drawBitmap(bmp, src, dst, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
    }
}
