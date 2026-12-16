package com.componentx

import android.content.Context
import android.graphics.BitmapFactory
import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.core.content.ContextCompat
import java.io.File
import java.time.LocalDate
import java.util.Calendar
import kotlin.math.*

/**
 * 100% Native Jetpack Compose vector widget renderer (zero bitmaps / zero PNGs in-app).
 * v3.0 upgrades:
 * - Exact binary-search TextMeasurer auto-fit (eliminates unwanted "..." truncation)
 * - Background opacity (0%..100%) + Liquid Glass specular highlight sheen
 * - Expressive shapes: rounded, squircle, pill, scallop (Material 3 Expressive 12-petal)
 * - Crisp custom vector Canvas icons (zero raw emojis)
 * - Dot-matrix progress grids (Nothing OS / GitHub style) & smooth vector sparklines
 * - Rich procedural golden-hour photo placeholder
 */
@Composable
fun WidgetComposable(
    spec: WidgetSpec,
    refreshKey: Int = 0,
    modifier: Modifier = Modifier,
    widgetId: Int? = null
) {
    val ctx = LocalContext.current
    val density = LocalDensity.current

    key(refreshKey, widgetId) {
        BoxWithConstraints(modifier = modifier) {
            val wPx = with(density) { maxWidth.toPx().coerceAtLeast(1f) }
            val hPx = with(density) { maxHeight.toPx().coerceAtLeast(1f) }
            val minDimPx = min(wPx, hPx)
            val effectiveRadiusFrac = when (spec.bg.shape) {
                "pill" -> 0.49f
                "squircle" -> (spec.bg.radius.coerceIn(0.18f, 0.34f))
                else -> spec.bg.radius.coerceIn(0f, 0.49f)
            }
            val cornerPx = effectiveRadiusFrac * minDimPx
            val cornerDp = with(density) { cornerPx.toDp() }
            val clipShape: Shape = remember(spec.bg.shape, cornerDp) {
                when (spec.bg.shape) {
                    "scallop" -> organicComposeShape(12, 0.055f, 0.0)
                    "flower" -> organicComposeShape(8, 0.082f, 0.0)
                    "clover" -> organicComposeShape(4, 0.145f, PI)
                    "circle" -> circleComposeShape()
                    "arch" -> archComposeShape()
                    else -> RoundedCornerShape(cornerDp)
                }
            }

            val bgAlpha = spec.bg.opacity.coerceIn(0f, 1f)

            val bgColors = remember(spec.bg.colors, spec.materialYou, bgAlpha, ctx) {
                val raw = if (spec.materialYou && spec.bg.colors.isEmpty()) {
                    listOf("@dynamic_bg", "@dynamic_bg2")
                } else {
                    spec.bg.colors
                }
                raw.map { c ->
                    val resolved = resolveComposeColor(ctx, spec, c, Color(0xFF1C1C1E))
                    resolved.copy(alpha = resolved.alpha * bgAlpha)
                }
                    .ifEmpty { listOf(Color(0xFF1C1C1E).copy(alpha = bgAlpha)) }
                    .let { if (it.size < 2) listOf(it[0], it[0]) else it }
            }

            val strokeColor = remember(spec.bg.stroke, spec.materialYou, ctx) {
                if (spec.bg.stroke.isBlank()) Color.Transparent
                else resolveComposeColor(ctx, spec, spec.bg.stroke, Color.Transparent)
            }

            val bgPhoto = remember(spec.bg.imageUri, refreshKey, widgetId) {
                if (spec.bg.imageUri.isBlank()) null else loadPhotoImageBitmap(ctx, spec.bg.imageUri, widgetId)
            }

            Box(
                Modifier
                    .fillMaxSize()
                    .clip(clipShape)
            ) {
                // SDF Optical Liquid Glass background (1:1 visual parity with Home Screen RemoteViews)
                if (spec.bg.glass) {
                    val glassSurface = remember(
                        spec.bg,
                        bgColors,
                        bgPhoto,
                        wPx.roundToInt(),
                        hPx.roundToInt(),
                        spec.materialYou
                    ) {
                        val maxDim = 480f
                        val scale = min(1f, maxDim / max(wPx, hPx).coerceAtLeast(1f))
                        val gw = (wPx * scale).roundToInt().coerceAtLeast(16)
                        val gh = (hPx * scale).roundToInt().coerceAtLeast(16)
                        val argbColors = bgColors.map { it.toArgb() }.toIntArray()
                        val scrimInt = if (spec.bg.imageUri.isNotBlank() && spec.bg.imageOverlay.isNotBlank()) {
                            resolveComposeColor(ctx, spec, spec.bg.imageOverlay, Color(0x66000000)).toArgb()
                        } else null
                        LiquidGlassEngine.renderGlassSurfaceBitmap(
                            bg = spec.bg,
                            w = gw,
                            h = gh,
                            resolvedColors = argbColors,
                            bgAlpha = bgAlpha,
                            photo = bgPhoto?.asAndroidBitmap(),
                            scrimColor = scrimInt
                        ).asImageBitmap()
                    }
                    Image(
                        bitmap = glassSurface,
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.FillBounds
                    )
                } else {
                    // Vector gradient background
                    if (bgAlpha > 0.01f) {
                        Canvas(Modifier.fillMaxSize()) {
                            val rad = Math.toRadians(spec.bg.angle.toDouble())
                            val dx = cos(rad).toFloat()
                            val dy = sin(rad).toFloat()
                            val cx = size.width / 2f
                            val cy = size.height / 2f
                            val half = (abs(dx) * size.width + abs(dy) * size.height) / 2f
                            drawRect(
                                brush = Brush.linearGradient(
                                    colors = bgColors,
                                    start = Offset(cx - dx * half, cy - dy * half),
                                    end = Offset(cx + dx * half, cy + dy * half)
                                )
                            )
                        }
                    }

                    // Optional background photo + scrim
                    if (bgPhoto != null) {
                        Image(
                            bitmap = bgPhoto,
                            contentDescription = null,
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop
                        )
                        if (spec.bg.imageOverlay.isNotBlank()) {
                            val scrim = resolveComposeColor(ctx, spec, spec.bg.imageOverlay, Color(0x66000000))
                            Canvas(Modifier.fillMaxSize()) { drawRect(scrim) }
                        }
                    }
                }

                // Render every visible layer natively in Compose
                spec.layers.forEach { layer ->
                    if (!layer.visible) return@forEach
                    val xDp = with(density) { (layer.x * wPx).toDp() }
                    val yDp = with(density) { (layer.y * hPx).toDp() }
                    val lwDp = with(density) { (layer.w * wPx).coerceAtLeast(1f).toDp() }
                    val lhDp = with(density) { (layer.h * hPx).coerceAtLeast(1f).toDp() }

                    Box(
                        Modifier
                            .offset(x = xDp, y = yDp)
                            .size(width = lwDp, height = lhDp)
                            .alpha(layer.alpha.coerceIn(0f, 1f))
                    ) {
                        when (layer.type) {
                            "text" -> ComposeTextLayer(ctx, spec, layer, hPx, widgetId)
                            "rect" -> ComposeRectLayer(ctx, spec, layer)
                            "circle" -> ComposeCircleLayer(ctx, spec, layer)
                            "progress" -> ComposeProgressLayer(ctx, spec, layer, widgetId)
                            "ring" -> ComposeRingLayer(ctx, spec, layer, widgetId)
                            "clock" -> ComposeAnalogClockLayer(ctx, spec, layer)
                            "icon" -> ComposeIconLayer(ctx, spec, layer)
                            "image" -> ComposeImageLayer(ctx, layer, refreshKey, widgetId)
                            "dots" -> ComposeDotsLayer(ctx, spec, layer, widgetId)
                            "sparkline" -> ComposeSparklineLayer(ctx, spec, layer, widgetId)
                            "calendar" -> ComposeCalendarLayer(ctx, spec, layer)
                            "segments" -> ComposeSegmentsLayer(ctx, spec, layer, widgetId)
                            "flipclock" -> ComposeFlipClockLayer(ctx, spec, layer)
                            "weekstrip" -> ComposeWeekStripLayer(ctx, spec, layer)
                            "dice" -> ComposeDiceLayer(ctx, spec, layer, widgetId)
                            "battery_glyph" -> ComposeBatteryGlyphLayer(ctx, spec, layer, widgetId)
                            "waveform" -> ComposeWaveformLayer(ctx, spec, layer, widgetId)
                            "toggle_pill" -> ComposeTogglePillLayer(ctx, spec, layer)
                            "compass" -> ComposeCompassLayer(ctx, spec, layer)
                            "dotclock" -> ComposeDotClockLayer(ctx, spec, layer, widgetId)
                            "tictactoe" -> ComposeTicTacToeLayer(ctx, spec, layer, widgetId)
                            "calculator" -> ComposeCalculatorLayer(ctx, spec, layer, widgetId)
                            "vinyl" -> ComposeVinylLayer(ctx, spec, layer)
                            "horizon" -> ComposeHorizonLayer(ctx, spec, layer, widgetId)
                        }
                    }
                }

                // Concentric vector border drawn cleanly INSIDE the shape edge
                if (strokeColor != Color.Transparent) {
                    Canvas(Modifier.fillMaxSize()) {
                        val sw = (spec.bg.strokeWidth.coerceIn(0.75f, 4f) * density.density * 0.65f).coerceIn(1.2f, 4f)
                        when (spec.bg.shape) {
                            "scallop" -> drawPath(buildOrganicComposePath(size.width, size.height, sw / 2f, 12, 0.055f, 0.0), strokeColor, style = Stroke(width = sw))
                            "flower" -> drawPath(buildOrganicComposePath(size.width, size.height, sw / 2f, 8, 0.082f, 0.0), strokeColor, style = Stroke(width = sw))
                            "clover" -> drawPath(buildOrganicComposePath(size.width, size.height, sw / 2f, 4, 0.145f, PI), strokeColor, style = Stroke(width = sw))
                            "circle" -> drawCircle(strokeColor, radius = (min(size.width, size.height) / 2f - sw / 2f).coerceAtLeast(1f), center = Offset(size.width / 2f, size.height / 2f), style = Stroke(width = sw))
                            "arch" -> drawPath(buildArchComposePath(size.width, size.height, sw / 2f), strokeColor, style = Stroke(width = sw))
                            else -> {
                            val inset = sw / 2f
                            val innerR = (cornerPx - inset).coerceAtLeast(0f)
                            drawRoundRect(
                                color = strokeColor,
                                topLeft = Offset(inset, inset),
                                size = Size(size.width - sw, size.height - sw),
                                cornerRadius = CornerRadius(innerR, innerR),
                                style = Stroke(width = sw)
                            )
                        }
                        }
                    }
                }
            }
        }
    }
}

private fun organicComposeShape(petals: Int, amp: Float, phase: Double): Shape = GenericShape { size, _ ->
    addPath(buildOrganicComposePath(size.width, size.height, 0f, petals, amp, phase))
}

private fun circleComposeShape(): Shape = GenericShape { size, _ ->
    val r = min(size.width, size.height) / 2f
    addOval(androidx.compose.ui.geometry.Rect(size.width / 2f - r, size.height / 2f - r, size.width / 2f + r, size.height / 2f + r))
}

private fun archComposeShape(): Shape = GenericShape { size, _ ->
    addPath(buildArchComposePath(size.width, size.height, 0f))
}

private fun buildArchComposePath(w: Float, h: Float, inset: Float): Path {
    val topR = ((w - inset * 2f) / 2f).coerceAtLeast(1f)
    val botR = (0.20f * min(w, h) - inset).coerceAtLeast(0f)
    return Path().apply {
        addRoundRect(
            androidx.compose.ui.geometry.RoundRect(
                left = inset, top = inset, right = w - inset, bottom = h - inset,
                topLeftCornerRadius = CornerRadius(topR, topR),
                topRightCornerRadius = CornerRadius(topR, topR),
                bottomRightCornerRadius = CornerRadius(botR, botR),
                bottomLeftCornerRadius = CornerRadius(botR, botR)
            )
        )
    }
}

private fun buildOrganicComposePath(w: Float, h: Float, inset: Float, petals: Int, amp: Float, phase: Double): Path {
    val cx = w / 2f
    val cy = h / 2f
    val rx = (w / 2f - inset).coerceAtLeast(1f)
    val ry = (h / 2f - inset).coerceAtLeast(1f)
    val steps = 180
    val path = Path()
    for (i in 0..steps) {
        val theta = (i.toFloat() / steps) * 2.0 * PI
        val mod = 1f - amp + amp * cos(petals * theta + phase).toFloat()
        val px = cx + rx * mod * cos(theta).toFloat()
        val py = cy + ry * mod * sin(theta).toFloat()
        if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
    }
    path.close()
    return path
}

@Composable
private fun ComposeTextLayer(ctx: Context, spec: WidgetSpec, l: Layer, widgetHPx: Float, widgetId: Int? = null) {
    val density = LocalDensity.current
    val textMeasurer = rememberTextMeasurer()
    var resolved = Data.resolve(ctx, l.text, widgetId)
    if (l.uppercase) resolved = resolved.uppercase()
    if (resolved.isBlank()) return

    val color = resolveComposeColor(ctx, spec, l.color, Color.White)
    val fontFamily = when (l.font) {
        "serif" -> FontFamily.Serif
        "mono" -> FontFamily.Monospace
        else -> FontFamily.SansSerif
    }
    val fontWeight = when {
        l.bold -> FontWeight.Bold
        l.font == "light" -> FontWeight.Light
        else -> FontWeight.Normal
    }
    val fontStyle = if (l.italic) FontStyle.Italic else FontStyle.Normal
    val textAlign = when (l.align) {
        "center" -> TextAlign.Center
        "end", "right" -> TextAlign.End
        else -> TextAlign.Start
    }
    val contentAlign = when (l.valign) {
        "center" -> when (l.align) {
            "center" -> Alignment.Center
            "end", "right" -> Alignment.CenterEnd
            else -> Alignment.CenterStart
        }
        "bottom" -> when (l.align) {
            "center" -> Alignment.BottomCenter
            "end", "right" -> Alignment.BottomEnd
            else -> Alignment.BottomStart
        }
        else -> when (l.align) {
            "center" -> Alignment.TopCenter
            "end", "right" -> Alignment.TopEnd
            else -> Alignment.TopStart
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = contentAlign) {
        val boxWPx = with(density) { (maxWidth.toPx() - 2f).toInt().coerceAtLeast(1) }
        val boxHPx = with(density) { (maxHeight.toPx() - 1f).toInt().coerceAtLeast(1) }
        val maxLines = l.maxLines.coerceAtLeast(1)
        val allowWrap = maxLines > 1
        val lineMult = l.spacing.coerceIn(0.95f, 1.40f)
        val basePx = (l.size * widgetHPx).coerceIn(6f, widgetHPx * 0.85f)

        @Suppress("DEPRECATION")
        fun styleFor(px: Float): TextStyle {
            val sp = with(density) { px.toSp() }
            return TextStyle(
                fontSize = sp,
                lineHeight = sp * lineMult,
                letterSpacing = 0.sp,
                fontFamily = fontFamily,
                fontWeight = fontWeight,
                fontStyle = fontStyle,
                textAlign = textAlign,
                platformStyle = PlatformTextStyle(includeFontPadding = false)
            )
        }

        // Exact binary-search auto-fit using the IDENTICAL TextStyle (0.sp letterSpacing, no font padding)
        val fittedPx = remember(resolved, boxWPx, boxHPx, basePx, fontFamily, fontWeight, fontStyle, maxLines, lineMult) {
            fun fits(px: Float): Boolean {
                val res = textMeasurer.measure(
                    text = resolved,
                    style = styleFor(px),
                    softWrap = allowWrap,
                    maxLines = maxLines,
                    overflow = TextOverflow.Clip,
                    constraints = Constraints(maxWidth = boxWPx, maxHeight = boxHPx)
                )
                return !res.hasVisualOverflow &&
                    !res.didOverflowHeight &&
                    !res.didOverflowWidth &&
                    res.size.width <= boxWPx &&
                    res.size.height <= boxHPx
            }

            if (fits(basePx)) {
                basePx
            } else {
                var lo = 4f
                var hi = basePx
                repeat(12) {
                    val mid = (lo + hi) / 2f
                    if (fits(mid)) lo = mid else hi = mid
                }
                (lo * 0.96f).coerceAtLeast(4f)
            }
        }

        Text(
            text = resolved,
            color = color,
            style = styleFor(fittedPx),
            softWrap = allowWrap,
            maxLines = maxLines,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun ComposeRectLayer(ctx: Context, spec: WidgetSpec, l: Layer) {
    val fill = resolveComposeColor(ctx, spec, l.color, Color.White)
    val stroke = if (l.stroke.isBlank()) Color.Transparent else resolveComposeColor(ctx, spec, l.stroke, Color.Transparent)
    Canvas(Modifier.fillMaxSize()) {
        val r = l.radius.coerceIn(0f, 0.5f) * min(size.width, size.height)
        drawRoundRect(color = fill, cornerRadius = CornerRadius(r, r))
        if (stroke != Color.Transparent) {
            val sw = l.strokeWidth.coerceAtLeast(1f)
            val inset = sw / 2f
            val ir = (r - inset).coerceAtLeast(0f)
            drawRoundRect(
                color = stroke,
                topLeft = Offset(inset, inset),
                size = Size((size.width - sw).coerceAtLeast(0f), (size.height - sw).coerceAtLeast(0f)),
                cornerRadius = CornerRadius(ir, ir),
                style = Stroke(width = sw)
            )
        }
    }
}

@Composable
private fun ComposeCircleLayer(ctx: Context, spec: WidgetSpec, l: Layer) {
    val fill = resolveComposeColor(ctx, spec, l.color, Color.White)
    val stroke = if (l.stroke.isBlank()) Color.Transparent else resolveComposeColor(ctx, spec, l.stroke, Color.Transparent)
    Canvas(Modifier.fillMaxSize()) {
        val d = min(size.width, size.height)
        val radius = d / 2f
        val center = Offset(size.width / 2f, size.height / 2f)
        drawCircle(color = fill, radius = radius, center = center)
        if (stroke != Color.Transparent) {
            val sw = l.strokeWidth.coerceAtLeast(1f)
            drawCircle(color = stroke, radius = (radius - sw / 2f).coerceAtLeast(0f), center = center, style = Stroke(width = sw))
        }
    }
}

@Composable
private fun ComposeProgressLayer(ctx: Context, spec: WidgetSpec, l: Layer, widgetId: Int? = null) {
    val pct = Data.number(ctx, l.value, widgetId).coerceIn(0f, 1f)
    val fill = resolveComposeColor(ctx, spec, l.color, Color(0xFF30D158))
    val track = if (l.track.isBlank()) Color(0x33FFFFFF) else resolveComposeColor(ctx, spec, l.track, Color(0x33FFFFFF))
    Canvas(Modifier.fillMaxSize()) {
        val r = size.height / 2f
        drawRoundRect(color = track, cornerRadius = CornerRadius(r, r))
        val fillW = max(size.width * pct, if (pct > 0f) size.height else 0f).coerceAtMost(size.width)
        if (fillW > 0f) {
            drawRoundRect(color = fill, size = Size(fillW, size.height), cornerRadius = CornerRadius(r, r))
        }
    }
}

@Composable
private fun ComposeRingLayer(ctx: Context, spec: WidgetSpec, l: Layer, widgetId: Int? = null) {
    val pct = Data.number(ctx, l.value, widgetId).coerceIn(0f, 1f)
    val fill = resolveComposeColor(ctx, spec, l.color, Color(0xFF0A84FF))
    val track = if (l.track.isBlank()) Color(0x28FFFFFF) else resolveComposeColor(ctx, spec, l.track, Color(0x28FFFFFF))
    Canvas(Modifier.fillMaxSize()) {
        val d = min(size.width, size.height)
        val sw = (d * 0.13f).coerceIn(4f, 28f)
        val arcSize = Size((d - sw).coerceAtLeast(1f), (d - sw).coerceAtLeast(1f))
        val topLeft = Offset((size.width - arcSize.width) / 2f, (size.height - arcSize.height) / 2f)
        drawArc(
            color = track,
            startAngle = 0f,
            sweepAngle = 360f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = sw, cap = StrokeCap.Round)
        )
        if (pct > 0f) {
            drawArc(
                color = fill,
                startAngle = -90f,
                sweepAngle = 360f * pct,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = sw, cap = StrokeCap.Round)
            )
        }
    }
}

@Composable
private fun ComposeDotsLayer(ctx: Context, spec: WidgetSpec, l: Layer, widgetId: Int? = null) {
    val pct = Data.number(ctx, l.value, widgetId).coerceIn(0f, 1f)
    val fill = resolveComposeColor(ctx, spec, l.color, Color(0xFFFF3B30))
    val track = if (l.track.isBlank()) Color(0x2AFFFFFF) else resolveComposeColor(ctx, spec, l.track, Color(0x2AFFFFFF))
    val cols = l.cols.coerceIn(4, 24)
    val rows = l.rows.coerceIn(1, 8)
    val total = cols * rows
    val filledCount = (pct * total).roundToInt().coerceIn(0, total)

    Canvas(Modifier.fillMaxSize()) {
        val cellW = size.width / cols
        val cellH = size.height / rows
        val radius = (min(cellW, cellH) * 0.34f).coerceAtLeast(1.5f)
        var idx = 0
        for (r in 0 until rows) {
            for (c in 0 until cols) {
                val cx = (c + 0.5f) * cellW
                val cy = (r + 0.5f) * cellH
                val active = idx < filledCount
                drawCircle(
                    color = if (active) fill else track,
                    radius = if (idx == filledCount - 1 && filledCount > 0) radius * 1.15f else radius,
                    center = Offset(cx, cy)
                )
                idx++
            }
        }
    }
}

@Composable
private fun ComposeSparklineLayer(ctx: Context, spec: WidgetSpec, l: Layer, widgetId: Int? = null) {
    val rawPct = Data.number(ctx, l.value, widgetId).coerceIn(0f, 1f)
        val pct = rawPct.coerceIn(0.06f, 0.94f)
    val fill = resolveComposeColor(ctx, spec, l.color, Color(0xFF30D158))
    Canvas(Modifier.fillMaxSize()) {
        val pts = if (rawPct <= 0.001f) List(7) { 0.08f } else listOf(0.22f, 0.38f, 0.32f, 0.56f, 0.50f, 0.78f, 1.0f).map { (it * rawPct).coerceIn(0.08f, 0.94f) }
        val stepX = size.width / (pts.size - 1).coerceAtLeast(1)
        val linePath = Path()
        val areaPath = Path()
        pts.forEachIndexed { i, v ->
            val x = i * stepX
            val y = size.height * (1f - v.coerceIn(0.08f, 0.94f))
            if (i == 0) {
                linePath.moveTo(x, y)
                areaPath.moveTo(x, size.height)
                areaPath.lineTo(x, y)
            } else {
                val prevX = (i - 1) * stepX
                val prevY = size.height * (1f - pts[i - 1].coerceIn(0.08f, 0.94f))
                val midX = (prevX + x) / 2f
                linePath.cubicTo(midX, prevY, midX, y, x, y)
                areaPath.cubicTo(midX, prevY, midX, y, x, y)
            }
        }
        areaPath.lineTo(size.width, size.height)
        areaPath.close()
        drawPath(
            path = areaPath,
            brush = Brush.verticalGradient(listOf(fill.copy(alpha = 0.28f), Color.Transparent))
        )
        drawPath(
            path = linePath,
            color = fill,
            style = Stroke(width = (size.height * 0.08f).coerceIn(2f, 5f), cap = StrokeCap.Round)
        )
        val lastY = size.height * (1f - pct.coerceIn(0.08f, 0.94f))
        drawCircle(color = fill, radius = (size.height * 0.11f).coerceIn(3f, 6f), center = Offset(size.width - 3f, lastY))
    }
}


@Composable
private fun ComposeCalendarLayer(ctx: Context, spec: WidgetSpec, l: Layer) {
    val textColor = resolveComposeColor(ctx, spec, l.color, Color.White)
    val accentColor = resolveComposeColor(ctx, spec, l.stroke.ifBlank { "#FF3B30" }, Color(0xFFFF3B30))
    val headerColor = if (l.track.isBlank()) textColor.copy(alpha = 0.55f) else resolveComposeColor(ctx, spec, l.track, textColor.copy(alpha = 0.55f))
    val onAccent = if (accentColor.luminance() > 0.55f) Color(0xFF111113) else Color.White

    val today = remember { LocalDate.now() }
    val firstDay = remember(today) { today.withDayOfMonth(1) }
    val startCol = remember(firstDay) { firstDay.dayOfWeek.value % 7 } // Sun=0..Sat=6
    val daysInMonth = remember(today) { today.lengthOfMonth() }
    val totalWeeks = remember(startCol, daysInMonth) { ((startCol + daysInMonth + 6) / 7).coerceIn(5, 6) }
    val headers = remember { listOf("S", "M", "T", "W", "T", "F", "S") }
    val textMeasurer = rememberTextMeasurer()
    val density = LocalDensity.current

    Canvas(Modifier.fillMaxSize()) {
        val totalRows = totalWeeks + 1
        val cellW = size.width / 7f
        val cellH = size.height / totalRows
        val fontPx = (min(cellW, cellH) * 0.48f).coerceIn(6f, 36f)
        val headerPx = (fontPx * 0.84f).coerceAtLeast(5.5f)
        val fontSp = with(density) { fontPx.toSp() }
        val headerSp = with(density) { headerPx.toSp() }

        @Suppress("DEPRECATION")
        val headerStyle = TextStyle(
            color = headerColor,
            fontSize = headerSp,
            fontWeight = FontWeight.SemiBold,
            fontFamily = FontFamily.SansSerif,
            letterSpacing = 0.sp,
            platformStyle = PlatformTextStyle(includeFontPadding = false)
        )
        @Suppress("DEPRECATION")
        val dayStyle = TextStyle(
            color = textColor,
            fontSize = fontSp,
            fontWeight = FontWeight.Medium,
            fontFamily = FontFamily.SansSerif,
            letterSpacing = 0.sp,
            platformStyle = PlatformTextStyle(includeFontPadding = false)
        )
        @Suppress("DEPRECATION")
        val todayStyle = dayStyle.copy(color = onAccent, fontWeight = FontWeight.Bold)

        for (c in 0 until 7) {
            val res = textMeasurer.measure(headers[c], style = headerStyle)
            val cx = (c + 0.5f) * cellW
            val cy = 0.5f * cellH
            drawText(res, topLeft = Offset(cx - res.size.width / 2f, cy - res.size.height / 2f))
        }

        val badgeRadius = (min(cellW, cellH) * 0.44f).coerceAtLeast(3f)
        for (day in 1..daysInMonth) {
            val idx = startCol + (day - 1)
            val col = idx % 7
            val row = (idx / 7) + 1
            val cx = (col + 0.5f) * cellW
            val cy = (row + 0.5f) * cellH
            val isToday = day == today.dayOfMonth
            if (isToday) {
                drawCircle(color = accentColor, radius = badgeRadius, center = Offset(cx, cy))
            }
            val res = textMeasurer.measure(day.toString(), style = if (isToday) todayStyle else dayStyle)
            drawText(res, topLeft = Offset(cx - res.size.width / 2f, cy - res.size.height / 2f))
        }
    }
}

@Composable
private fun ComposeSegmentsLayer(ctx: Context, spec: WidgetSpec, l: Layer, widgetId: Int? = null) {
    val pct = Data.number(ctx, l.value, widgetId).coerceIn(0f, 1f)
    val fill = resolveComposeColor(ctx, spec, l.color, Color(0xFF30D158))
    val track = if (l.track.isBlank()) Color(0x2AFFFFFF) else resolveComposeColor(ctx, spec, l.track, Color(0x2AFFFFFF))
    val count = l.cols.coerceIn(4, 24)
    val filled = ((pct * count).roundToInt().coerceIn(0, count)).let { if (pct > 0.01f && it == 0) 1 else it }

    Canvas(Modifier.fillMaxSize()) {
        val step = size.width / count
        val gap = (step * 0.24f).coerceIn(1.5f, 8f)
        val barW = (step - gap).coerceAtLeast(2f)
        val corner = min(barW, size.height) * 0.42f
        for (i in 0 until count) {
            val left = i * step + gap / 2f
            drawRoundRect(
                color = if (i < filled) fill else track,
                topLeft = Offset(left, 0f),
                size = Size(barW, size.height),
                cornerRadius = CornerRadius(corner, corner)
            )
        }
    }
}


@Composable
private fun ComposeFlipClockLayer(ctx: Context, spec: WidgetSpec, l: Layer) {
    val cardColor = resolveComposeColor(ctx, spec, l.track.ifBlank { "#1E2026" }, Color(0xFF1E2026))
    val textColor = resolveComposeColor(ctx, spec, l.color, Color.White)
    val hingeColor = resolveComposeColor(ctx, spec, l.stroke.ifBlank { "#44000000" }, Color(0x66000000))
    val hr = Data.value(ctx, "hour")
    val mn = Data.value(ctx, "minute")
    val textMeasurer = rememberTextMeasurer()
    val density = LocalDensity.current

    Canvas(Modifier.fillMaxSize()) {
        val gap = (size.width * 0.045f).coerceIn(4f, 18f)
        val cardW = (size.width - gap) / 2f
        val cardH = size.height
        val r = (min(cardW, cardH) * 0.18f).coerceIn(6f, 28f)
        val fontPx = (min(cardW * 0.62f, cardH * 0.68f)).coerceIn(12f, 180f)
        val fontSp = with(density) { fontPx.toSp() }

        @Suppress("DEPRECATION")
        val digitStyle = TextStyle(
            color = textColor,
            fontSize = fontSp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.SansSerif,
            letterSpacing = 0.sp,
            platformStyle = PlatformTextStyle(includeFontPadding = false)
        )

        listOf(0f to hr, (cardW + gap) to mn).forEach { (left, digits) ->
            drawRoundRect(
                color = cardColor,
                topLeft = Offset(left, 0f),
                size = Size(cardW, cardH),
                cornerRadius = CornerRadius(r, r)
            )
            // Subtle top-half highlight for authentic mechanical flap depth
            drawRoundRect(
                color = Color.White.copy(alpha = 0.05f),
                topLeft = Offset(left, 0f),
                size = Size(cardW, cardH * 0.5f),
                cornerRadius = CornerRadius(r, r)
            )
            val res = textMeasurer.measure(digits, style = digitStyle)
            drawText(
                res,
                topLeft = Offset(left + (cardW - res.size.width) / 2f, (cardH - res.size.height) / 2f)
            )
            // Center split-flap hinge line
            val hingeW = (cardH * 0.025f).coerceIn(1.5f, 4f)
            drawLine(
                color = hingeColor,
                start = Offset(left, cardH / 2f),
                end = Offset(left + cardW, cardH / 2f),
                strokeWidth = hingeW
            )
        }
    }
}

@Composable
private fun ComposeWeekStripLayer(ctx: Context, spec: WidgetSpec, l: Layer) {
    val textColor = resolveComposeColor(ctx, spec, l.color, Color.White)
    val accentColor = resolveComposeColor(ctx, spec, l.stroke.ifBlank { "#FF3B30" }, Color(0xFFFF3B30))
    val mutedColor = if (l.track.isBlank()) textColor.copy(alpha = 0.55f) else resolveComposeColor(ctx, spec, l.track, textColor.copy(alpha = 0.55f))
    val onAccent = if (accentColor.luminance() > 0.55f) Color(0xFF111113) else Color.White

    val today = remember { LocalDate.now() }
    val sunday = remember(today) { today.minusDays((today.dayOfWeek.value % 7).toLong()) }
    val headers = remember { listOf("S", "M", "T", "W", "T", "F", "S") }
    val textMeasurer = rememberTextMeasurer()
    val density = LocalDensity.current

    Canvas(Modifier.fillMaxSize()) {
        val cellW = size.width / 7f
        val topH = size.height * 0.36f
        val botY = size.height * 0.68f
        val hdrPx = (min(cellW * 0.34f, topH * 0.62f)).coerceIn(7f, 24f)
        val dayPx = (min(cellW * 0.44f, size.height * 0.38f)).coerceIn(9f, 32f)

        @Suppress("DEPRECATION")
        val hdrStyle = TextStyle(
            color = mutedColor,
            fontSize = with(density) { hdrPx.toSp() },
            fontWeight = FontWeight.SemiBold,
            fontFamily = FontFamily.SansSerif,
            letterSpacing = 0.sp,
            platformStyle = PlatformTextStyle(includeFontPadding = false)
        )
        @Suppress("DEPRECATION")
        val dayStyle = TextStyle(
            color = textColor,
            fontSize = with(density) { dayPx.toSp() },
            fontWeight = FontWeight.SemiBold,
            fontFamily = FontFamily.SansSerif,
            letterSpacing = 0.sp,
            platformStyle = PlatformTextStyle(includeFontPadding = false)
        )
        @Suppress("DEPRECATION")
        val todayStyle = dayStyle.copy(color = onAccent, fontWeight = FontWeight.Bold)
        @Suppress("DEPRECATION")
        val todayHdrStyle = hdrStyle.copy(color = onAccent.copy(alpha = 0.85f))

        for (i in 0 until 7) {
            val d = sunday.plusDays(i.toLong())
            val isToday = d == today
            val cx = (i + 0.5f) * cellW
            if (isToday) {
                val pillW = (cellW * 0.82f).coerceAtLeast(16f)
                val pillR = pillW * 0.38f
                drawRoundRect(
                    color = accentColor,
                    topLeft = Offset(cx - pillW / 2f, size.height * 0.04f),
                    size = Size(pillW, size.height * 0.92f),
                    cornerRadius = CornerRadius(pillR, pillR)
                )
            }
            val hRes = textMeasurer.measure(headers[i], style = if (isToday) todayHdrStyle else hdrStyle)
            drawText(hRes, topLeft = Offset(cx - hRes.size.width / 2f, topH * 0.58f - hRes.size.height / 2f))
            val dRes = textMeasurer.measure(d.dayOfMonth.toString(), style = if (isToday) todayStyle else dayStyle)
            drawText(dRes, topLeft = Offset(cx - dRes.size.width / 2f, botY - dRes.size.height / 2f))
        }
    }
}

@Composable
private fun ComposeDiceLayer(ctx: Context, spec: WidgetSpec, l: Layer, widgetId: Int? = null) {
    val bodyColor = resolveComposeColor(ctx, spec, l.color, Color(0xFF5B21B6))
    val pipColor = resolveComposeColor(ctx, spec, l.stroke.ifBlank { "#FFFFFF" }, Color.White)
    val value = UserData.diceResult(ctx, widgetId).coerceIn(1, 6)

    Canvas(Modifier.fillMaxSize()) {
        val d = min(size.width, size.height)
        val left = (size.width - d) / 2f
        val top = (size.height - d) / 2f
        val r = d * 0.24f
        drawRoundRect(
            color = bodyColor,
            topLeft = Offset(left, top),
            size = Size(d, d),
            cornerRadius = CornerRadius(r, r)
        )
        val pipR = d * 0.095f
        val lo = 0.27f
        val mid = 0.50f
        val hi = 0.73f
        val pips = when (value) {
            1 -> listOf(mid to mid)
            2 -> listOf(lo to lo, hi to hi)
            3 -> listOf(lo to lo, mid to mid, hi to hi)
            4 -> listOf(lo to lo, hi to lo, lo to hi, hi to hi)
            5 -> listOf(lo to lo, hi to lo, mid to mid, lo to hi, hi to hi)
            else -> listOf(lo to lo, hi to lo, lo to mid, hi to mid, lo to hi, hi to hi)
        }
        pips.forEach { (px, py) ->
            drawCircle(color = pipColor, radius = pipR, center = Offset(left + d * px, top + d * py))
        }
    }
}

@Composable
private fun ComposeBatteryGlyphLayer(ctx: Context, spec: WidgetSpec, l: Layer, widgetId: Int? = null) {
    val pct = Data.number(ctx, l.value.ifBlank { "battery" }, widgetId).coerceIn(0f, 1f)
    val fill = resolveComposeColor(ctx, spec, l.color, Color(0xFFE11D48))
    val outline = resolveComposeColor(ctx, spec, l.stroke.ifBlank { "#111827" }, Color(0xFF111827))
    val track = if (l.track.isBlank()) outline.copy(alpha = 0.12f) else resolveComposeColor(ctx, spec, l.track, outline.copy(alpha = 0.12f))

    Canvas(Modifier.fillMaxSize()) {
        val vertical = size.height >= size.width
        val sw = (min(size.width, size.height) * 0.075f).coerceIn(2f, 6f)
        if (vertical) {
            val nubW = size.width * 0.42f
            val nubH = size.height * 0.08f
            drawRoundRect(
                color = outline,
                topLeft = Offset((size.width - nubW) / 2f, 0f),
                size = Size(nubW, nubH + 2f),
                cornerRadius = CornerRadius(nubH * 0.45f, nubH * 0.45f)
            )
            val bodyTop = nubH + sw * 0.6f
            val bodyH = (size.height - bodyTop - sw * 0.5f).coerceAtLeast(8f)
            val bodyW = (size.width - sw).coerceAtLeast(8f)
            val r = min(bodyW, bodyH) * 0.18f
            drawRoundRect(color = track, topLeft = Offset(sw / 2f, bodyTop), size = Size(bodyW, bodyH), cornerRadius = CornerRadius(r, r))
            val pad = sw * 1.15f
            val innerH = (bodyH - pad * 2f).coerceAtLeast(2f)
            val fillH = (innerH * pct).coerceAtLeast(if (pct > 0f) 4f else 0f)
            if (fillH > 0f) {
                drawRoundRect(
                    color = fill,
                    topLeft = Offset(sw / 2f + pad, bodyTop + pad + (innerH - fillH)),
                    size = Size((bodyW - pad * 2f).coerceAtLeast(2f), fillH),
                    cornerRadius = CornerRadius((r - pad * 0.5f).coerceAtLeast(2f), (r - pad * 0.5f).coerceAtLeast(2f))
                )
            }
            drawRoundRect(color = outline, topLeft = Offset(sw / 2f, bodyTop), size = Size(bodyW, bodyH), cornerRadius = CornerRadius(r, r), style = Stroke(width = sw))
        } else {
            val nubW = size.width * 0.06f
            val nubH = size.height * 0.40f
            val bodyW = (size.width - nubW - sw * 1.1f).coerceAtLeast(8f)
            val bodyH = (size.height - sw).coerceAtLeast(8f)
            val r = min(bodyW, bodyH) * 0.22f
            drawRoundRect(color = track, topLeft = Offset(sw / 2f, sw / 2f), size = Size(bodyW, bodyH), cornerRadius = CornerRadius(r, r))
            val pad = sw * 1.15f
            val innerW = (bodyW - pad * 2f).coerceAtLeast(2f)
            val fillW = (innerW * pct).coerceAtLeast(if (pct > 0f) 4f else 0f)
            if (fillW > 0f) {
                drawRoundRect(
                    color = fill,
                    topLeft = Offset(sw / 2f + pad, sw / 2f + pad),
                    size = Size(fillW, (bodyH - pad * 2f).coerceAtLeast(2f)),
                    cornerRadius = CornerRadius((r - pad * 0.5f).coerceAtLeast(2f), (r - pad * 0.5f).coerceAtLeast(2f))
                )
            }
            drawRoundRect(color = outline, topLeft = Offset(sw / 2f, sw / 2f), size = Size(bodyW, bodyH), cornerRadius = CornerRadius(r, r), style = Stroke(width = sw))
            drawRoundRect(
                color = outline,
                topLeft = Offset(sw / 2f + bodyW + sw * 0.4f, (size.height - nubH) / 2f),
                size = Size(nubW, nubH),
                cornerRadius = CornerRadius(nubW * 0.45f, nubW * 0.45f)
            )
        }
    }
}

@Composable
private fun ComposeWaveformLayer(ctx: Context, spec: WidgetSpec, l: Layer, widgetId: Int? = null) {
    val fill = resolveComposeColor(ctx, spec, l.color, Color(0xFFFF3B30))
    val track = if (l.track.isBlank()) fill.copy(alpha = 0.28f) else resolveComposeColor(ctx, spec, l.track, fill.copy(alpha = 0.28f))
    val pct = Data.number(ctx, l.value.ifBlank { "vol_media_progress" }, widgetId).coerceIn(0.15f, 1f)
    val pattern = remember { listOf(0.28f, 0.55f, 0.38f, 0.86f, 1.0f, 0.68f, 0.44f, 0.92f, 0.62f, 0.34f, 0.78f, 0.48f, 0.30f, 0.64f, 0.40f, 0.24f) }

    Canvas(Modifier.fillMaxSize()) {
        val count = l.cols.coerceIn(8, pattern.size)
        val step = size.width / count
        val barW = (step * 0.52f).coerceIn(2f, 10f)
        val activeCount = (count * pct).roundToInt().coerceIn(1, count)
        for (i in 0 until count) {
            val hFrac = pattern[i % pattern.size]
            val barH = (size.height * hFrac).coerceAtLeast(barW)
            val left = i * step + (step - barW) / 2f
            val top = (size.height - barH) / 2f
            drawRoundRect(
                color = if (i < activeCount) fill else track,
                topLeft = Offset(left, top),
                size = Size(barW, barH),
                cornerRadius = CornerRadius(barW / 2f, barW / 2f)
            )
        }
    }
}

@Composable
private fun ComposeTogglePillLayer(ctx: Context, spec: WidgetSpec, l: Layer) {
    val trackColor = resolveComposeColor(ctx, spec, l.color, Color(0xFFE11D48))
    val knobColor = resolveComposeColor(ctx, spec, l.stroke.ifBlank { "#FFFFFF" }, Color.White)
    Canvas(Modifier.fillMaxSize()) {
        val h = min(size.height, size.width * 0.58f)
        val top = (size.height - h) / 2f
        val r = h / 2f
        drawRoundRect(color = trackColor, topLeft = Offset(0f, top), size = Size(size.width, h), cornerRadius = CornerRadius(r, r))
        val pad = h * 0.14f
        val knobR = (h - pad * 2f) / 2f
        drawCircle(color = knobColor, radius = knobR, center = Offset(size.width - pad - knobR, top + h / 2f))
    }
}

@Composable
private fun ComposeCompassLayer(ctx: Context, spec: WidgetSpec, l: Layer) {
    val fg = resolveComposeColor(ctx, spec, l.color, Color.White)
    val muted = resolveComposeColor(ctx, spec, l.track, Color.White.copy(alpha = 0.35f))
    val accent = resolveComposeColor(ctx, spec, l.stroke.ifBlank { "#D71921" }, Color(0xFFD71921))

    Canvas(Modifier.fillMaxSize()) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val rad = min(size.width, size.height) / 2f * 0.94f
        for (i in 0 until 36) {
            val a = Math.toRadians((i * 10.0 - 90.0))
            val major = i % 9 == 0
            val inner = rad * if (major) 0.78f else 0.87f
            val outer = rad * 0.96f
            drawLine(
                color = if (i == 0) accent else if (major) fg else muted,
                start = Offset(cx + cos(a).toFloat() * inner, cy + sin(a).toFloat() * inner),
                end = Offset(cx + cos(a).toFloat() * outer, cy + sin(a).toFloat() * outer),
                strokeWidth = (rad * if (major) 0.045f else 0.022f).coerceAtLeast(1.2f),
                cap = StrokeCap.Round
            )
        }
        drawContext.canvas.nativeCanvas.apply {
            val tp = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                textAlign = android.graphics.Paint.Align.CENTER
                textSize = (rad * 0.19f).coerceAtLeast(9f)
                typeface = android.graphics.Typeface.create(android.graphics.Typeface.SANS_SERIF, android.graphics.Typeface.BOLD)
            }
            val fm = tp.fontMetrics
            val dy = -(fm.ascent + fm.descent) / 2f
            tp.color = accent.toArgb(); drawText("N", cx, cy - rad * 0.60f + dy, tp)
            tp.color = fg.toArgb()
            drawText("S", cx, cy + rad * 0.60f + dy, tp)
            drawText("E", cx + rad * 0.60f, cy + dy, tp)
            drawText("W", cx - rad * 0.60f, cy + dy, tp)
        }
        if (l.font == "dot") {
            val dotR = (rad * 0.042f).coerceAtLeast(1.8f)
            val pts = arrayOf(
                0f to -0.34f, -0.10f to -0.22f, 0.10f to -0.22f, -0.20f to -0.10f, 0.20f to -0.10f,
                0f to -0.22f, 0f to -0.08f, 0f to 0.06f, 0f to 0.20f, 0f to 0.34f
            )
            pts.forEachIndexed { idx, (px, py) ->
                drawCircle(color = if (idx == 0) accent else fg, radius = dotR, center = Offset(cx + px * rad, cy + py * rad))
            }
        } else if (l.font == "needle") {
            val north = Path().apply { moveTo(cx, cy - rad * 0.42f); lineTo(cx + rad * 0.14f, cy); lineTo(cx - rad * 0.14f, cy); close() }
            val south = Path().apply { moveTo(cx, cy + rad * 0.42f); lineTo(cx + rad * 0.14f, cy); lineTo(cx - rad * 0.14f, cy); close() }
            drawPath(north, color = accent)
            drawPath(south, color = muted)
            drawCircle(color = fg, radius = rad * 0.08f, center = Offset(cx, cy))
        } else {
            val sw = (rad * 0.08f).coerceAtLeast(2.5f)
            drawLine(fg, Offset(cx, cy + rad * 0.28f), Offset(cx, cy - rad * 0.28f), strokeWidth = sw, cap = StrokeCap.Round)
            drawLine(fg, Offset(cx - rad * 0.20f, cy - rad * 0.08f), Offset(cx, cy - rad * 0.28f), strokeWidth = sw, cap = StrokeCap.Round)
            drawLine(fg, Offset(cx + rad * 0.20f, cy - rad * 0.08f), Offset(cx, cy - rad * 0.28f), strokeWidth = sw, cap = StrokeCap.Round)
        }
    }
}

private fun composeDotGlyph(ch: Char): IntArray = when (ch.uppercaseChar()) {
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

@Composable
private fun ComposeDotClockLayer(ctx: Context, spec: WidgetSpec, l: Layer, widgetId: Int? = null) {
    val text = Data.resolve(ctx, l.text.ifBlank { "{time}" }, widgetId).trim()
    val onColor = resolveComposeColor(ctx, spec, l.color, Color.White)
    val offColor = resolveComposeColor(ctx, spec, l.track, Color.White.copy(alpha = 0.14f))

    Canvas(Modifier.fillMaxSize()) {
        if (text.isEmpty()) return@Canvas
        val charCols = text.map { if (it == ':') 3 else 5 }
        val totalCols = charCols.sum() + (text.length - 1).coerceAtLeast(0)
        val rows = 7
        val cell = min(size.width / totalCols.coerceAtLeast(1), size.height / rows)
        val startX = (size.width - cell * totalCols) / 2f
        val startY = (size.height - cell * rows) / 2f
        val rad = cell * 0.37f
        var colOffset = 0
        text.forEach { ch ->
            val glyph = composeDotGlyph(ch)
            val cols = if (ch == ':') 3 else 5
            val bitStart = if (ch == ':') 1 else 0
            for (r in 0 until rows) {
                for (col in 0 until cols) {
                    val bit = (glyph[r] shr (4 - (col + bitStart))) and 1
                    val cx = startX + (colOffset + col + 0.5f) * cell
                    val cy = startY + (r + 0.5f) * cell
                    if (bit == 1) drawCircle(onColor, rad, Offset(cx, cy))
                    else if (offColor.alpha > 0.01f) drawCircle(offColor, rad * 0.72f, Offset(cx, cy))
                }
            }
            colOffset += cols + 1
        }
    }
}

@Composable
private fun ComposeTicTacToeLayer(ctx: Context, spec: WidgetSpec, l: Layer, widgetId: Int? = null) {
    val board = UserData.tttBoard(ctx, widgetId).padEnd(9, '_').take(9)
    val xCol = resolveComposeColor(ctx, spec, l.color, Color(0xFF111114))
    val oCol = resolveComposeColor(ctx, spec, l.stroke.ifBlank { "#2563EB" }, Color(0xFF2563EB))
    val cellCol = resolveComposeColor(ctx, spec, l.track, Color(0x14000000))

    Canvas(Modifier.fillMaxSize()) {
        val side = min(size.width, size.height)
        val sx = (size.width - side) / 2f
        val sy = (size.height - side) / 2f
        val gap = side * 0.055f
        val cell = (side - gap * 2f) / 3f
        val cr = cell * 0.22f
        val sw = (cell * 0.18f).coerceAtLeast(2.5f)
        for (i in 0 until 9) {
            val r = i / 3; val col = i % 3
            val cx = sx + col * (cell + gap); val cy = sy + r * (cell + gap)
            if (cellCol.alpha > 0.01f) {
                drawRoundRect(cellCol, Offset(cx, cy), Size(cell, cell), CornerRadius(cr, cr))
            }
            val pad = cell * 0.26f
            when (board[i]) {
                'X' -> {
                    drawLine(xCol, Offset(cx + pad, cy + pad), Offset(cx + cell - pad, cy + cell - pad), sw, StrokeCap.Round)
                    drawLine(xCol, Offset(cx + cell - pad, cy + pad), Offset(cx + pad, cy + cell - pad), sw, StrokeCap.Round)
                }
                'O' -> {
                    drawCircle(oCol, cell * 0.29f, Offset(cx + cell / 2f, cy + cell / 2f), style = Stroke(width = sw))
                }
            }
        }
    }
}

@Composable
private fun ComposeCalculatorLayer(ctx: Context, spec: WidgetSpec, l: Layer, widgetId: Int? = null) {
    val accent = resolveComposeColor(ctx, spec, l.color, Color(0xFF2563EB))
    val trayCol = resolveComposeColor(ctx, spec, l.track, Color(0x18000000))
    val txtCol = resolveComposeColor(ctx, spec, l.stroke.ifBlank { "#111114" }, Color(0xFF111114))
    val disp = UserData.calcDisplay(ctx, widgetId)

    Canvas(Modifier.fillMaxSize()) {
        val lw = size.width; val lh = size.height
        val splitW = lw * 0.44f
        val gap = min(lw, lh) * 0.045f
        val dispH = lh * 0.72f
        val r = min(lw, lh) * 0.08f
        drawRoundRect(trayCol, Offset(0f, 0f), Size(splitW - gap, dispH), CornerRadius(r, r))
        val botY = dispH + gap
        val botH = lh - dispH - gap
        val halfBot = (splitW - gap * 2f) / 2f
        drawRoundRect(trayCol, Offset(0f, botY), Size(halfBot, botH), CornerRadius(botH / 2f, botH / 2f))
        drawRoundRect(accent, Offset(halfBot + gap, botY), Size(halfBot, botH), CornerRadius(botH / 2f, botH / 2f))

        drawContext.canvas.nativeCanvas.apply {
            val dp = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                color = txtCol.toArgb(); textAlign = android.graphics.Paint.Align.RIGHT
                textSize = (lh * 0.20f).coerceAtLeast(11f)
                typeface = android.graphics.Typeface.create(android.graphics.Typeface.SANS_SERIF, android.graphics.Typeface.BOLD)
            }
            drawText(disp, splitW - gap * 1.8f, dispH - gap * 1.2f, dp)
            val eqP = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                color = android.graphics.Color.WHITE; textAlign = android.graphics.Paint.Align.CENTER
                textSize = (botH * 0.56f).coerceAtLeast(9f)
                typeface = android.graphics.Typeface.create(android.graphics.Typeface.SANS_SERIF, android.graphics.Typeface.BOLD)
            }
            val fm = eqP.fontMetrics
            drawText("=", halfBot + gap + halfBot / 2f, botY + botH / 2f - (fm.ascent + fm.descent) / 2f, eqP)
            val acP = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                color = txtCol.toArgb(); textAlign = android.graphics.Paint.Align.CENTER
                textSize = (botH * 0.36f).coerceAtLeast(7f)
                typeface = android.graphics.Typeface.create(android.graphics.Typeface.SANS_SERIF, android.graphics.Typeface.BOLD)
            }
            val fm2 = acP.fontMetrics
            drawText("AC", halfBot / 2f, botY + botH / 2f - (fm2.ascent + fm2.descent) / 2f, acP)
        }

        val gx = splitW + gap * 0.4f
        val gw = lw - splitW - gap * 0.4f
        val kGap = gap * 0.72f
        val kw = (gw - kGap * 3f) / 4f
        val kh = (lh - kGap * 3f) / 4f
        val kr = min(kw, kh) * 0.24f
        for (row in 0 until 4) {
            for (col in 0 until 4) {
                drawRoundRect(if (col == 3) accent else trayCol, Offset(gx + col * (kw + kGap), row * (kh + kGap)), Size(kw, kh), CornerRadius(kr, kr))
            }
        }
    }
}

@Composable
private fun ComposeVinylLayer(ctx: Context, spec: WidgetSpec, l: Layer) {
    val labelCol = resolveComposeColor(ctx, spec, l.color, Color(0xFFD71921))
    val platterCol = resolveComposeColor(ctx, spec, l.track, Color(0xFF111114))
    val arcCol = resolveComposeColor(ctx, spec, l.stroke.ifBlank { "#D71921" }, Color(0xFFD71921))

    Canvas(Modifier.fillMaxSize()) {
        val cx = size.width / 2f; val cy = size.height / 2f
        val rad = min(size.width, size.height) / 2f * 0.92f
        drawCircle(platterCol, rad * 0.86f, Offset(cx, cy))
        for (f in floatArrayOf(0.74f, 0.62f, 0.50f)) {
            drawCircle(Color.White.copy(alpha = 0.14f), rad * f, Offset(cx, cy), style = Stroke(width = (rad * 0.015f).coerceAtLeast(1f)))
        }
        drawCircle(labelCol, rad * 0.30f, Offset(cx, cy))
        drawCircle(Color.White, rad * 0.09f, Offset(cx, cy))
        drawArc(
            color = arcCol, startAngle = -90f, sweepAngle = 118f, useCenter = false,
            topLeft = Offset(cx - rad * 0.96f, cy - rad * 0.96f), size = Size(rad * 1.92f, rad * 1.92f),
            style = Stroke(width = (rad * 0.075f).coerceAtLeast(2.5f), cap = StrokeCap.Round)
        )
    }
}

@Composable
private fun ComposeHorizonLayer(ctx: Context, spec: WidgetSpec, l: Layer, widgetId: Int? = null) {
    val skyCol = resolveComposeColor(ctx, spec, l.color, Color(0xFF2B86C5))
    val nightCol = resolveComposeColor(ctx, spec, l.track, Color(0xFF0D1117))
    val sunCol = resolveComposeColor(ctx, spec, l.stroke.ifBlank { "#FBBF24" }, Color(0xFFFBBF24))

    Canvas(Modifier.fillMaxSize()) {
        val cx = size.width / 2f; val cy = size.height / 2f
        val rad = min(size.width, size.height) / 2f * 0.96f
        val clip = Path().apply { addOval(androidx.compose.ui.geometry.Rect(cx - rad, cy - rad, cx + rad, cy + rad)) }
        drawContext.canvas.save()
        drawContext.canvas.clipPath(clip)
        drawRect(skyCol, Offset(cx - rad, cy - rad), Size(rad * 2f, rad))
        drawRect(nightCol, Offset(cx - rad, cy), Size(rad * 2f, rad))
        drawCircle(sunCol, rad * 0.16f, Offset(cx - rad * 0.42f, cy))
        drawCircle(Color(0xFFF59E0B), rad * 0.14f, Offset(cx + rad * 0.42f, cy))
        drawContext.canvas.nativeCanvas.apply {
            val tp = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                color = android.graphics.Color.WHITE; textAlign = android.graphics.Paint.Align.CENTER
                textSize = (rad * 0.17f).coerceAtLeast(8f)
                typeface = android.graphics.Typeface.create(android.graphics.Typeface.SANS_SERIF, android.graphics.Typeface.BOLD)
            }
            val (fallbackSr, fallbackSs) = Data.seasonalSunTimes()
            val sr = UserData.weatherSunrise(ctx, widgetId).ifBlank { fallbackSr }
            val ss = UserData.weatherSunset(ctx, widgetId).ifBlank { fallbackSs }
            drawText(sr, cx, cy - rad * 0.34f, tp)
            drawText(ss, cx, cy + rad * 0.48f, tp)
        }
        drawContext.canvas.restore()
    }
}

@Composable
private fun ComposeAnalogClockLayer(ctx: Context, spec: WidgetSpec, l: Layer) {
    val handColor = resolveComposeColor(ctx, spec, l.color, Color.White)
    val accent = resolveComposeColor(ctx, spec, l.stroke.ifBlank { "#0A84FF" }, Color(0xFF0A84FF))
    val cal = Calendar.getInstance()
    val hr = cal.get(Calendar.HOUR)
    val min = cal.get(Calendar.MINUTE)
    val sec = cal.get(Calendar.SECOND)

    Canvas(Modifier.fillMaxSize()) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val r = min(size.width, size.height) / 2f * 0.92f
        val rimW = (r * 0.04f).coerceAtLeast(1.5f)
        val mutedColor = resolveComposeColor(ctx, spec, l.track, handColor.copy(alpha = 0.30f))
        when (l.font) {
            "pill" -> {
                for (i in 0 until 12) {
                    val a = Math.toRadians((i * 30 - 90).toDouble())
                    if (i % 3 == 0) {
                        drawLine(
                            color = handColor,
                            start = Offset(cx + cos(a).toFloat() * r * 0.72f, cy + sin(a).toFloat() * r * 0.72f),
                            end = Offset(cx + cos(a).toFloat() * r * 0.88f, cy + sin(a).toFloat() * r * 0.88f),
                            strokeWidth = (r * 0.13f).coerceAtLeast(3f),
                            cap = StrokeCap.Round
                        )
                    } else {
                        drawCircle(
                            color = mutedColor,
                            radius = (r * 0.06f).coerceAtLeast(2f),
                            center = Offset(cx + cos(a).toFloat() * r * 0.80f, cy + sin(a).toFloat() * r * 0.80f)
                        )
                    }
                }
            }
            "nothing" -> {
                for (i in 0 until 60) {
                    val a = Math.toRadians((i * 6 - 90).toDouble())
                    val major = i % 5 == 0
                    val inner = if (major) r * 0.80f else r * 0.89f
                    val outer = r * 0.96f
                    drawLine(
                        color = if (major) handColor else mutedColor,
                        start = Offset(cx + cos(a).toFloat() * inner, cy + sin(a).toFloat() * inner),
                        end = Offset(cx + cos(a).toFloat() * outer, cy + sin(a).toFloat() * outer),
                        strokeWidth = (r * if (major) 0.036f else 0.016f).coerceAtLeast(1f),
                        cap = StrokeCap.Round
                    )
                }
            }
            "expressive" -> {
                for (i in 0 until 4) {
                    val a = Math.toRadians((i * 90 - 90).toDouble())
                    drawCircle(mutedColor, (r * 0.055f).coerceAtLeast(2f), Offset(cx + cos(a).toFloat() * r * 0.78f, cy + sin(a).toFloat() * r * 0.78f))
                }
            }
            else -> {
                drawCircle(color = handColor.copy(alpha = 0.20f), radius = r, center = Offset(cx, cy), style = Stroke(width = rimW))
                for (i in 0 until 12) {
                    val a = Math.toRadians((i * 30 - 90).toDouble())
                    val inner = if (i % 3 == 0) r * 0.78f else r * 0.86f
                    val outer = r * 0.93f
                    drawLine(
                        color = handColor.copy(alpha = if (i % 3 == 0) 0.88f else 0.45f),
                        start = Offset(cx + cos(a).toFloat() * inner, cy + sin(a).toFloat() * inner),
                        end = Offset(cx + cos(a).toFloat() * outer, cy + sin(a).toFloat() * outer),
                        strokeWidth = if (i % 3 == 0) rimW * 1.35f else rimW * 0.85f,
                        cap = StrokeCap.Round
                    )
                }
            }
        }

        // Subtle seconds orbit dot (Material Expressive touch)
        val sAngle = Math.toRadians((sec * 6f - 90f).toDouble())
        drawCircle(
            color = accent.copy(alpha = 0.78f),
            radius = (r * 0.045f).coerceAtLeast(2f),
            center = Offset(cx + cos(sAngle).toFloat() * r * 0.76f, cy + sin(sAngle).toFloat() * r * 0.76f)
        )

        val hAngle = Math.toRadians(((hr + min / 60f) * 30f - 90f).toDouble())
        drawLine(
            color = handColor,
            start = Offset(cx, cy),
            end = Offset(cx + cos(hAngle).toFloat() * r * 0.50f, cy + sin(hAngle).toFloat() * r * 0.50f),
            strokeWidth = (r * 0.088f).coerceAtLeast(2.5f),
            cap = StrokeCap.Round
        )

        val mAngle = Math.toRadians((min * 6f - 90f).toDouble())
        drawLine(
            color = accent,
            start = Offset(cx, cy),
            end = Offset(cx + cos(mAngle).toFloat() * r * 0.72f, cy + sin(mAngle).toFloat() * r * 0.72f),
            strokeWidth = (r * 0.056f).coerceAtLeast(2f),
            cap = StrokeCap.Round
        )

        drawCircle(color = handColor, radius = (r * 0.072f).coerceAtLeast(3f), center = Offset(cx, cy))
    }
}

@Composable
private fun ComposeIconLayer(ctx: Context, spec: WidgetSpec, l: Layer) {
    val color = resolveComposeColor(ctx, spec, l.color, Color.White)
    Canvas(Modifier.fillMaxSize()) {
        drawVectorIconCompose(l.iconName.lowercase(), color)
    }
}

private fun DrawScope.drawVectorIconCompose(name: String, color: Color) {
    val d = min(size.width, size.height)
    val cx = size.width / 2f
    val cy = size.height / 2f
    val r = d * 0.42f
    val sw = (d * 0.11f).coerceIn(1.8f, 6f)

    when (name) {
        "flame" -> {
            val p = Path().apply {
                moveTo(cx, cy - r * 1.05f)
                cubicTo(cx + r * 0.75f, cy - r * 0.30f, cx + r * 0.90f, cy + r * 0.55f, cx, cy + r * 0.98f)
                cubicTo(cx - r * 0.90f, cy + r * 0.55f, cx - r * 0.75f, cy - r * 0.30f, cx, cy - r * 1.05f)
                close()
            }
            drawPath(p, color = color)
            val inner = Path().apply {
                moveTo(cx, cy - r * 0.15f)
                cubicTo(cx + r * 0.34f, cy + r * 0.25f, cx + r * 0.30f, cy + r * 0.72f, cx, cy + r * 0.85f)
                cubicTo(cx - r * 0.30f, cy + r * 0.72f, cx - r * 0.34f, cy + r * 0.25f, cx, cy - r * 0.15f)
                close()
            }
            drawPath(inner, color = Color.White.copy(alpha = 0.45f))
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
            drawPath(p, color = color)
        }
        "steps" -> {
            // Two sleek footprint capsules
            drawOval(color = color, topLeft = Offset(cx - r * 0.70f, cy - r * 0.75f), size = Size(r * 0.56f, r * 0.92f))
            drawCircle(color = color, radius = r * 0.22f, center = Offset(cx - r * 0.42f, cy + r * 0.46f))
            drawOval(color = color, topLeft = Offset(cx + r * 0.14f, cy - r * 0.25f), size = Size(r * 0.56f, r * 0.92f))
            drawCircle(color = color, radius = r * 0.22f, center = Offset(cx + r * 0.42f, cy + r * 0.86f))
        }
        "check" -> {
            val p = Path().apply {
                moveTo(cx - r * 0.72f, cy + r * 0.04f)
                lineTo(cx - r * 0.18f, cy + r * 0.58f)
                lineTo(cx + r * 0.78f, cy - r * 0.52f)
            }
            drawPath(p, color = color, style = Stroke(width = sw * 1.25f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
        "calendar" -> {
            val left = cx - r * 0.82f
            val top = cy - r * 0.72f
            val boxW = r * 1.64f
            val boxH = r * 1.50f
            drawRoundRect(color = color, topLeft = Offset(left, top), size = Size(boxW, boxH), cornerRadius = CornerRadius(r * 0.25f, r * 0.25f), style = Stroke(width = sw))
            drawLine(color = color, start = Offset(left, top + boxH * 0.34f), end = Offset(left + boxW, top + boxH * 0.34f), strokeWidth = sw)
            drawLine(color = color, start = Offset(cx - r * 0.38f, top - r * 0.20f), end = Offset(cx - r * 0.38f, top + r * 0.14f), strokeWidth = sw, cap = StrokeCap.Round)
            drawLine(color = color, start = Offset(cx + r * 0.38f, top - r * 0.20f), end = Offset(cx + r * 0.38f, top + r * 0.14f), strokeWidth = sw, cap = StrokeCap.Round)
            drawCircle(color = color, radius = r * 0.14f, center = Offset(cx - r * 0.30f, cy + r * 0.28f))
            drawCircle(color = color, radius = r * 0.14f, center = Offset(cx + r * 0.30f, cy + r * 0.28f))
        }
        "quote" -> {
            // Double editorial quotation marks
            for (dx in listOf(-r * 0.42f, r * 0.34f)) {
                drawCircle(color = color, radius = r * 0.28f, center = Offset(cx + dx, cy + r * 0.14f))
                val tail = Path().apply {
                    moveTo(cx + dx - r * 0.24f, cy + r * 0.08f)
                    quadraticBezierTo(cx + dx - r * 0.22f, cy - r * 0.56f, cx + dx + r * 0.18f, cy - r * 0.66f)
                }
                drawPath(tail, color = color, style = Stroke(width = sw, cap = StrokeCap.Round))
            }
        }
        "sun" -> {
            drawCircle(color = color, radius = r * 0.44f, center = Offset(cx, cy))
            for (i in 0 until 8) {
                val a = Math.toRadians(i * 45.0)
                drawLine(
                    color = color,
                    start = Offset(cx + cos(a).toFloat() * r * 0.68f, cy + sin(a).toFloat() * r * 0.68f),
                    end = Offset(cx + cos(a).toFloat() * r * 0.96f, cy + sin(a).toFloat() * r * 0.96f),
                    strokeWidth = sw * 0.95f,
                    cap = StrokeCap.Round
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
            drawPath(moon, color = color)
        }
        "cloud" -> {
            drawCircle(color = color, radius = r * 0.44f, center = Offset(cx - r * 0.18f, cy - r * 0.08f))
            drawCircle(color = color, radius = r * 0.34f, center = Offset(cx + r * 0.34f, cy + r * 0.04f))
            drawRoundRect(color = color, topLeft = Offset(cx - r * 0.78f, cy + r * 0.04f), size = Size(r * 1.56f, r * 0.52f), cornerRadius = CornerRadius(r * 0.26f, r * 0.26f))
        }
        "heart" -> {
            val h = Path().apply {
                moveTo(cx, cy + r * 0.86f)
                cubicTo(cx - r * 1.10f, cy + r * 0.16f, cx - r * 0.92f, cy - r * 0.86f, cx, cy - r * 0.28f)
                cubicTo(cx + r * 0.92f, cy - r * 0.86f, cx + r * 1.10f, cy + r * 0.16f, cx, cy + r * 0.86f)
                close()
            }
            drawPath(h, color = color)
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
            drawPath(p, color = color)
        }
        "clock" -> {
            drawCircle(color = color, radius = r * 0.86f, center = Offset(cx, cy), style = Stroke(width = sw))
            drawLine(color = color, start = Offset(cx, cy), end = Offset(cx, cy - r * 0.46f), strokeWidth = sw, cap = StrokeCap.Round)
            drawLine(color = color, start = Offset(cx, cy), end = Offset(cx + r * 0.36f, cy + r * 0.18f), strokeWidth = sw, cap = StrokeCap.Round)
        }
        "wifi" -> {
            val baseCy = cy + r * 0.52f
            drawCircle(color = color, radius = r * 0.14f, center = Offset(cx, baseCy))
            for (scale in listOf(0.45f, 0.78f, 1.10f)) {
                val ar = r * scale
                drawArc(
                    color = color,
                    startAngle = -135f,
                    sweepAngle = 90f,
                    useCenter = false,
                    topLeft = Offset(cx - ar, baseCy - ar),
                    size = Size(ar * 2f, ar * 2f),
                    style = Stroke(width = sw, cap = StrokeCap.Round)
                )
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
            drawPath(p, color = color, style = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
        "torch" -> {
            val head = Path().apply {
                moveTo(cx - r * 0.48f, cy - r * 0.78f)
                lineTo(cx + r * 0.48f, cy - r * 0.78f)
                lineTo(cx + r * 0.26f, cy - r * 0.22f)
                lineTo(cx - r * 0.26f, cy - r * 0.22f)
                close()
            }
            drawPath(head, color = color)
            drawRoundRect(
                color = color,
                topLeft = Offset(cx - r * 0.24f, cy - r * 0.14f),
                size = Size(r * 0.48f, r * 0.96f),
                cornerRadius = CornerRadius(r * 0.14f, r * 0.14f)
            )
            drawCircle(color = Color.Black.copy(alpha = 0.35f), radius = r * 0.09f, center = Offset(cx, cy + r * 0.18f))
        }
        "search" -> {
            val cr = r * 0.56f
            val scx = cx - r * 0.16f
            val scy = cy - r * 0.16f
            drawCircle(color = color, radius = cr, center = Offset(scx, scy), style = Stroke(width = sw * 1.1f))
            drawLine(
                color = color,
                start = Offset(scx + cr * 0.72f, scy + cr * 0.72f),
                end = Offset(cx + r * 0.82f, cy + r * 0.82f),
                strokeWidth = sw * 1.25f,
                cap = StrokeCap.Round
            )
        }
        "mic" -> {
            drawRoundRect(
                color = color,
                topLeft = Offset(cx - r * 0.28f, cy - r * 0.84f),
                size = Size(r * 0.56f, r * 0.96f),
                cornerRadius = CornerRadius(r * 0.28f, r * 0.28f)
            )
            drawArc(
                color = color,
                startAngle = 0f,
                sweepAngle = 180f,
                useCenter = false,
                topLeft = Offset(cx - r * 0.54f, cy - r * 0.38f),
                size = Size(r * 1.08f, r * 0.84f),
                style = Stroke(width = sw, cap = StrokeCap.Round)
            )
            drawLine(color = color, start = Offset(cx, cy + r * 0.46f), end = Offset(cx, cy + r * 0.86f), strokeWidth = sw, cap = StrokeCap.Round)
            drawLine(color = color, start = Offset(cx - r * 0.34f, cy + r * 0.86f), end = Offset(cx + r * 0.34f, cy + r * 0.86f), strokeWidth = sw, cap = StrokeCap.Round)
        }
        "play" -> {
            val p = Path().apply {
                moveTo(cx - r * 0.44f, cy - r * 0.72f)
                lineTo(cx + r * 0.74f, cy)
                lineTo(cx - r * 0.44f, cy + r * 0.72f)
                close()
            }
            drawPath(p, color = color)
        }
        "pause" -> {
            val bw = r * 0.32f
            drawRoundRect(color = color, topLeft = Offset(cx - r * 0.52f, cy - r * 0.68f), size = Size(bw, r * 1.36f), cornerRadius = CornerRadius(bw * 0.35f, bw * 0.35f))
            drawRoundRect(color = color, topLeft = Offset(cx + r * 0.20f, cy - r * 0.68f), size = Size(bw, r * 1.36f), cornerRadius = CornerRadius(bw * 0.35f, bw * 0.35f))
        }
        "prev" -> {
            drawRoundRect(color = color, topLeft = Offset(cx - r * 0.66f, cy - r * 0.62f), size = Size(r * 0.22f, r * 1.24f), cornerRadius = CornerRadius(r * 0.1f, r * 0.1f))
            val p = Path().apply {
                moveTo(cx + r * 0.64f, cy - r * 0.62f)
                lineTo(cx - r * 0.34f, cy)
                lineTo(cx + r * 0.64f, cy + r * 0.62f)
                close()
            }
            drawPath(p, color = color)
        }
        "next" -> {
            drawRoundRect(color = color, topLeft = Offset(cx + r * 0.44f, cy - r * 0.62f), size = Size(r * 0.22f, r * 1.24f), cornerRadius = CornerRadius(r * 0.1f, r * 0.1f))
            val p = Path().apply {
                moveTo(cx - r * 0.64f, cy - r * 0.62f)
                lineTo(cx + r * 0.34f, cy)
                lineTo(cx - r * 0.64f, cy + r * 0.62f)
                close()
            }
            drawPath(p, color = color)
        }
        "droplet" -> {
            val p = Path().apply {
                moveTo(cx, cy - r * 0.92f)
                cubicTo(cx + r * 0.78f, cy - r * 0.05f, cx + r * 0.80f, cy + r * 0.88f, cx, cy + r * 0.92f)
                cubicTo(cx - r * 0.80f, cy + r * 0.88f, cx - r * 0.78f, cy - r * 0.05f, cx, cy - r * 0.92f)
                close()
            }
            drawPath(p, color = color)
        }
        "music" -> {
            drawCircle(color = color, radius = r * 0.26f, center = Offset(cx - r * 0.34f, cy + r * 0.56f))
            drawCircle(color = color, radius = r * 0.26f, center = Offset(cx + r * 0.44f, cy + r * 0.40f))
            drawLine(color = color, start = Offset(cx - r * 0.12f, cy + r * 0.52f), end = Offset(cx - r * 0.12f, cy - r * 0.68f), strokeWidth = sw, cap = StrokeCap.Round)
            drawLine(color = color, start = Offset(cx + r * 0.66f, cy + r * 0.36f), end = Offset(cx + r * 0.66f, cy - r * 0.84f), strokeWidth = sw, cap = StrokeCap.Round)
            drawLine(color = color, start = Offset(cx - r * 0.12f, cy - r * 0.68f), end = Offset(cx + r * 0.66f, cy - r * 0.84f), strokeWidth = sw * 1.4f, cap = StrokeCap.Round)
        }
        "power" -> {
            drawArc(
                color = color,
                startAngle = -55f,
                sweepAngle = 290f,
                useCenter = false,
                topLeft = Offset(cx - r * 0.72f, cy - r * 0.64f),
                size = Size(r * 1.44f, r * 1.44f),
                style = Stroke(width = sw * 1.1f, cap = StrokeCap.Round)
            )
            drawLine(color = color, start = Offset(cx, cy - r * 0.88f), end = Offset(cx, cy - r * 0.08f), strokeWidth = sw * 1.15f, cap = StrokeCap.Round)
        }
        "airplane" -> {
            val p = Path().apply {
                moveTo(cx, cy - r * 0.88f); lineTo(cx + r * 0.16f, cy - r * 0.18f)
                lineTo(cx + r * 0.88f, cy + r * 0.14f); lineTo(cx + r * 0.88f, cy + r * 0.34f)
                lineTo(cx + r * 0.16f, cy + r * 0.16f); lineTo(cx + r * 0.14f, cy + r * 0.62f)
                lineTo(cx + r * 0.40f, cy + r * 0.80f); lineTo(cx + r * 0.40f, cy + r * 0.92f)
                lineTo(cx, cy + r * 0.80f); lineTo(cx - r * 0.40f, cy + r * 0.92f)
                lineTo(cx - r * 0.40f, cy + r * 0.80f); lineTo(cx - r * 0.14f, cy + r * 0.62f)
                lineTo(cx - r * 0.16f, cy + r * 0.16f); lineTo(cx - r * 0.88f, cy + r * 0.34f)
                lineTo(cx - r * 0.88f, cy + r * 0.14f); lineTo(cx - r * 0.16f, cy - r * 0.18f); close()
            }
            drawPath(p, color = color)
        }
        "hotspot" -> {
            drawCircle(color, r * 0.16f, Offset(cx, cy + r * 0.12f))
            drawArc(color, 145f, 250f, false, Offset(cx - r * 0.48f, cy - r * 0.36f), Size(r * 0.96f, r * 0.96f), style = Stroke(sw, cap = StrokeCap.Round))
            drawArc(color, 145f, 250f, false, Offset(cx - r * 0.82f, cy - r * 0.70f), Size(r * 1.64f, r * 1.64f), style = Stroke(sw, cap = StrokeCap.Round))
        }
        "mobile_data" -> {
            drawLine(color, Offset(cx - r * 0.32f, cy + r * 0.68f), Offset(cx - r * 0.32f, cy - r * 0.64f), sw, StrokeCap.Round)
            drawLine(color, Offset(cx - r * 0.62f, cy - r * 0.34f), Offset(cx - r * 0.32f, cy - r * 0.66f), sw, StrokeCap.Round)
            drawLine(color, Offset(cx - r * 0.02f, cy - r * 0.34f), Offset(cx - r * 0.32f, cy - r * 0.66f), sw, StrokeCap.Round)
            drawLine(color, Offset(cx + r * 0.32f, cy - r * 0.68f), Offset(cx + r * 0.32f, cy + r * 0.64f), sw, StrokeCap.Round)
            drawLine(color, Offset(cx + r * 0.02f, cy + r * 0.34f), Offset(cx + r * 0.32f, cy + r * 0.66f), sw, StrokeCap.Round)
            drawLine(color, Offset(cx + r * 0.62f, cy + r * 0.34f), Offset(cx + r * 0.32f, cy + r * 0.66f), sw, StrokeCap.Round)
        }
        "rotate" -> {
            drawArc(color, -45f, 260f, false, Offset(cx - r * 0.70f, cy - r * 0.70f), Size(r * 1.40f, r * 1.40f), style = Stroke(sw, cap = StrokeCap.Round))
            drawLine(color, Offset(cx + r * 0.50f, cy - r * 0.82f), Offset(cx + r * 0.50f, cy - r * 0.40f), sw, StrokeCap.Round)
            drawLine(color, Offset(cx + r * 0.14f, cy - r * 0.44f), Offset(cx + r * 0.50f, cy - r * 0.40f), sw, StrokeCap.Round)
        }
        "dnd" -> {
            drawCircle(color, r * 0.78f, Offset(cx, cy), style = Stroke(sw))
            drawLine(color, Offset(cx - r * 0.42f, cy), Offset(cx + r * 0.42f, cy), sw, StrokeCap.Round)
        }
        "dark_mode" -> {
            drawCircle(color, r * 0.78f, Offset(cx, cy), style = Stroke(sw))
            drawArc(color, -90f, 180f, true, Offset(cx - r * 0.78f, cy - r * 0.78f), Size(r * 1.56f, r * 1.56f))
        }
        "location" -> {
            val p = Path().apply {
                moveTo(cx, cy + r * 0.90f)
                cubicTo(cx + r * 0.76f, cy + r * 0.14f, cx + r * 0.76f, cy - r * 0.82f, cx, cy - r * 0.82f)
                cubicTo(cx - r * 0.76f, cy - r * 0.82f, cx - r * 0.76f, cy + r * 0.14f, cx, cy + r * 0.90f); close()
            }
            drawPath(p, color, style = Stroke(sw, join = StrokeJoin.Round))
            drawCircle(color, r * 0.24f, Offset(cx, cy - r * 0.16f))
        }
        "alarm" -> {
            drawCircle(color, r * 0.66f, Offset(cx, cy + r * 0.08f), style = Stroke(sw))
            drawLine(color, Offset(cx, cy + r * 0.08f), Offset(cx, cy - r * 0.28f), sw, StrokeCap.Round)
            drawLine(color, Offset(cx, cy + r * 0.08f), Offset(cx + r * 0.26f, cy + r * 0.22f), sw, StrokeCap.Round)
            drawLine(color, Offset(cx - r * 0.76f, cy - r * 0.54f), Offset(cx - r * 0.42f, cy - r * 0.80f), sw, StrokeCap.Round)
            drawLine(color, Offset(cx + r * 0.76f, cy - r * 0.54f), Offset(cx + r * 0.42f, cy - r * 0.80f), sw, StrokeCap.Round)
        }
        "hourglass" -> {
            drawLine(color, Offset(cx - r * 0.56f, cy - r * 0.82f), Offset(cx + r * 0.56f, cy - r * 0.82f), sw, StrokeCap.Round)
            drawLine(color, Offset(cx - r * 0.56f, cy + r * 0.82f), Offset(cx + r * 0.56f, cy + r * 0.82f), sw, StrokeCap.Round)
            val p = Path().apply {
                moveTo(cx - r * 0.48f, cy - r * 0.80f); lineTo(cx + r * 0.48f, cy - r * 0.80f)
                lineTo(cx, cy); lineTo(cx + r * 0.48f, cy + r * 0.80f); lineTo(cx - r * 0.48f, cy + r * 0.80f)
                lineTo(cx, cy); close()
            }
            drawPath(p, color, style = Stroke(sw * 0.85f, join = StrokeJoin.Round))
        }
        "runner" -> {
            drawCircle(color, r * 0.20f, Offset(cx + r * 0.18f, cy - r * 0.68f))
            drawLine(color, Offset(cx + r * 0.10f, cy - r * 0.36f), Offset(cx - r * 0.10f, cy + r * 0.14f), sw, StrokeCap.Round)
            drawLine(color, Offset(cx - r * 0.42f, cy - r * 0.12f), Offset(cx + r * 0.46f, cy - r * 0.24f), sw, StrokeCap.Round)
            drawLine(color, Offset(cx - r * 0.10f, cy + r * 0.14f), Offset(cx + r * 0.34f, cy + r * 0.76f), sw, StrokeCap.Round)
            drawLine(color, Offset(cx - r * 0.10f, cy + r * 0.14f), Offset(cx - r * 0.48f, cy + r * 0.62f), sw, StrokeCap.Round)
        }
        "smartphone" -> {
            drawRoundRect(color, Offset(cx - r * 0.48f, cy - r * 0.84f), Size(r * 0.96f, r * 1.68f), CornerRadius(r * 0.16f, r * 0.16f), style = Stroke(sw))
            drawLine(color, Offset(cx - r * 0.18f, cy + r * 0.60f), Offset(cx + r * 0.18f, cy + r * 0.60f), sw, StrokeCap.Round)
        }
        "cpu" -> {
            drawRoundRect(color, Offset(cx - r * 0.48f, cy - r * 0.48f), Size(r * 0.96f, r * 0.96f), CornerRadius(r * 0.12f, r * 0.12f), style = Stroke(sw))
            drawRect(color, Offset(cx - r * 0.18f, cy - r * 0.18f), Size(r * 0.36f, r * 0.36f))
            for (off in floatArrayOf(-0.24f, 0.24f)) {
                drawLine(color, Offset(cx + r * off, cy - r * 0.82f), Offset(cx + r * off, cy - r * 0.50f), sw, StrokeCap.Round)
                drawLine(color, Offset(cx + r * off, cy + r * 0.50f), Offset(cx + r * off, cy + r * 0.82f), sw, StrokeCap.Round)
                drawLine(color, Offset(cx - r * 0.82f, cy + r * off), Offset(cx - r * 0.50f, cy + r * off), sw, StrokeCap.Round)
                drawLine(color, Offset(cx + r * 0.50f, cy + r * off), Offset(cx + r * 0.82f, cy + r * off), sw, StrokeCap.Round)
            }
        }
        "volume" -> {
            val p = Path().apply {
                moveTo(cx - r * 0.72f, cy - r * 0.26f); lineTo(cx - r * 0.32f, cy - r * 0.26f)
                lineTo(cx + r * 0.14f, cy - r * 0.66f); lineTo(cx + r * 0.14f, cy + r * 0.66f)
                lineTo(cx - r * 0.32f, cy + r * 0.26f); lineTo(cx - r * 0.72f, cy + r * 0.26f); close()
            }
            drawPath(p, color)
            drawArc(color, -45f, 90f, false, Offset(cx - r * 0.04f, cy - r * 0.42f), Size(r * 0.56f, r * 0.84f), style = Stroke(sw, cap = StrokeCap.Round))
            drawArc(color, -45f, 90f, false, Offset(cx + r * 0.08f, cy - r * 0.66f), Size(r * 0.76f, r * 1.32f), style = Stroke(sw, cap = StrokeCap.Round))
        }
        "brightness" -> {
            drawCircle(color, r * 0.36f, Offset(cx, cy))
            for (i in 0 until 8) {
                val a = Math.toRadians(i * 45.0)
                drawLine(color, Offset(cx + cos(a).toFloat() * r * 0.58f, cy + sin(a).toFloat() * r * 0.58f), Offset(cx + cos(a).toFloat() * r * 0.84f, cy + sin(a).toFloat() * r * 0.84f), sw, StrokeCap.Round)
            }
        }
        "cloud_sun" -> {
            drawCircle(Color(0xFFFACC15), r * 0.34f, Offset(cx + r * 0.32f, cy - r * 0.32f))
            drawCircle(color, r * 0.34f, Offset(cx - r * 0.34f, cy + r * 0.18f))
            drawCircle(color, r * 0.40f, Offset(cx + r * 0.02f, cy - r * 0.04f))
            drawCircle(color, r * 0.30f, Offset(cx + r * 0.38f, cy + r * 0.20f))
            drawRect(color, Offset(cx - r * 0.34f, cy + r * 0.16f), Size(r * 0.72f, r * 0.36f))
        }
        "cloud_rain" -> {
            drawCircle(color, r * 0.34f, Offset(cx - r * 0.30f, cy - r * 0.12f))
            drawCircle(color, r * 0.40f, Offset(cx + r * 0.04f, cy - r * 0.34f))
            drawCircle(color, r * 0.30f, Offset(cx + r * 0.40f, cy - r * 0.10f))
            drawRect(color, Offset(cx - r * 0.30f, cy - r * 0.14f), Size(r * 0.70f, r * 0.36f))
            for (dx in floatArrayOf(-0.30f, 0.04f, 0.36f)) {
                drawLine(color, Offset(cx + r * dx, cy + r * 0.40f), Offset(cx + r * (dx - 0.12f), cy + r * 0.78f), sw, StrokeCap.Round)
            }
        }
        "google_g" -> {
            val gSw = (r * 0.28f).coerceAtLeast(2.5f)
            val tl = Offset(cx - r * 0.68f, cy - r * 0.68f)
            val sz = Size(r * 1.36f, r * 1.36f)
            drawArc(Color(0xFFEA4335), 210f, 105f, false, tl, sz, style = Stroke(gSw))
            drawArc(Color(0xFFFBBC05), 140f, 72f, false, tl, sz, style = Stroke(gSw))
            drawArc(Color(0xFF34A853), 45f, 97f, false, tl, sz, style = Stroke(gSw))
            drawArc(Color(0xFF4285F4), -8f, 56f, false, tl, sz, style = Stroke(gSw))
            drawLine(Color(0xFF4285F4), Offset(cx, cy), Offset(cx + r * 0.74f, cy), gSw)
        }
        "lens" -> {
            val b = r * 0.66f; val arm = r * 0.32f
            drawLine(color, Offset(cx - b, cy - b + arm), Offset(cx - b, cy - b), sw, StrokeCap.Round)
            drawLine(color, Offset(cx - b, cy - b), Offset(cx - b + arm, cy - b), sw, StrokeCap.Round)
            drawLine(color, Offset(cx + b - arm, cy - b), Offset(cx + b, cy - b), sw, StrokeCap.Round)
            drawLine(color, Offset(cx + b, cy - b), Offset(cx + b, cy - b + arm), sw, StrokeCap.Round)
            drawLine(color, Offset(cx - b, cy + b - arm), Offset(cx - b, cy + b), sw, StrokeCap.Round)
            drawLine(color, Offset(cx - b, cy + b), Offset(cx - b + arm, cy + b), sw, StrokeCap.Round)
            drawCircle(color, r * 0.24f, Offset(cx, cy), style = Stroke(sw))
            drawCircle(color, r * 0.14f, Offset(cx + r * 0.46f, cy + r * 0.46f))
        }
        "headphones" -> {
            drawArc(color, 180f, 180f, false, Offset(cx - r * 0.72f, cy - r * 0.74f), Size(r * 1.44f, r * 1.44f), style = Stroke(sw, cap = StrokeCap.Round))
            drawRoundRect(color, Offset(cx - r * 0.82f, cy - r * 0.04f), Size(r * 0.40f, r * 0.70f), CornerRadius(r * 0.18f, r * 0.18f))
            drawRoundRect(color, Offset(cx + r * 0.42f, cy - r * 0.04f), Size(r * 0.40f, r * 0.70f), CornerRadius(r * 0.18f, r * 0.18f))
        }
        "plus" -> {
            drawLine(color, Offset(cx - r * 0.56f, cy), Offset(cx + r * 0.56f, cy), sw, StrokeCap.Round)
            drawLine(color, Offset(cx, cy - r * 0.56f), Offset(cx, cy + r * 0.56f), sw, StrokeCap.Round)
        }
        "minus" -> {
            drawLine(color, Offset(cx - r * 0.56f, cy), Offset(cx + r * 0.56f, cy), sw, StrokeCap.Round)
        }
        "folder" -> {
            val p = Path().apply {
                moveTo(cx - r * 0.78f, cy - r * 0.56f); lineTo(cx - r * 0.14f, cy - r * 0.56f)
                lineTo(cx + r * 0.06f, cy - r * 0.32f); lineTo(cx + r * 0.78f, cy - r * 0.32f)
                lineTo(cx + r * 0.78f, cy + r * 0.64f); lineTo(cx - r * 0.78f, cy + r * 0.64f); close()
            }
            drawPath(p, color, style = Stroke(sw, join = StrokeJoin.Round))
        }
        "globe" -> {
            drawCircle(color, r * 0.76f, Offset(cx, cy), style = Stroke(sw))
            drawOval(color, Offset(cx - r * 0.38f, cy - r * 0.76f), Size(r * 0.76f, r * 1.52f), style = Stroke(sw * 0.85f))
            drawLine(color, Offset(cx - r * 0.76f, cy), Offset(cx + r * 0.76f, cy), sw * 0.85f)
        }
        "phone" -> {
            val p = Path().apply {
                moveTo(cx - r * 0.58f, cy - r * 0.68f); lineTo(cx - r * 0.22f, cy - r * 0.68f)
                lineTo(cx - r * 0.14f, cy - r * 0.28f); lineTo(cx - r * 0.34f, cy - r * 0.12f)
                quadraticBezierTo(cx - r * 0.16f, cy + r * 0.18f, cx + r * 0.12f, cy + r * 0.34f)
                lineTo(cx + r * 0.28f, cy + r * 0.14f); lineTo(cx + r * 0.68f, cy + r * 0.22f)
                lineTo(cx + r * 0.68f, cy + r * 0.62f)
                quadraticBezierTo(cx - r * 0.58f, cy + r * 0.66f, cx - r * 0.58f, cy - r * 0.68f); close()
            }
            drawPath(p, color)
        }
        "chat" -> {
            drawRoundRect(color, Offset(cx - r * 0.76f, cy - r * 0.62f), Size(r * 1.52f, r * 1.04f), CornerRadius(r * 0.32f, r * 0.32f))
            val tail = Path().apply {
                moveTo(cx - r * 0.44f, cy + r * 0.36f); lineTo(cx - r * 0.66f, cy + r * 0.76f); lineTo(cx - r * 0.08f, cy + r * 0.36f); close()
            }
            drawPath(tail, color)
        }
        "target" -> {
            drawCircle(color = color, radius = r * 0.86f, center = Offset(cx, cy), style = Stroke(width = sw))
            drawCircle(color = color, radius = r * 0.46f, center = Offset(cx, cy), style = Stroke(width = sw * 0.85f))
            drawCircle(color = color, radius = r * 0.18f, center = Offset(cx, cy))
        }
        else -> {
            // 4-point editorial sparkle
            val p = Path().apply {
                moveTo(cx, cy - r)
                quadraticBezierTo(cx, cy, cx + r, cy)
                quadraticBezierTo(cx, cy, cx, cy + r)
                quadraticBezierTo(cx, cy, cx - r, cy)
                quadraticBezierTo(cx, cy, cx, cy - r)
                close()
            }
            drawPath(p, color = color)
        }
    }
}

@Composable
private fun ComposeImageLayer(ctx: Context, l: Layer, refreshKey: Int, widgetId: Int? = null) {
    val bmp = remember(l.imageUri, refreshKey, widgetId) { loadPhotoImageBitmap(ctx, l.imageUri, widgetId) }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val rDp = minOf(maxWidth, maxHeight) * l.radius.coerceIn(0f, 0.5f)
        val shape = RoundedCornerShape(rDp)
        if (bmp != null) {
            Image(
                bitmap = bmp,
                contentDescription = "Photo",
                modifier = Modifier.fillMaxSize().clip(shape),
                contentScale = ContentScale.Crop
            )
        } else {
            // Scenic golden-hour mountain + sun illustration placeholder (matches Renderer.kt)
            Canvas(Modifier.fillMaxSize().clip(shape)) {
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(Color(0xFF1E2942), Color(0xFF4A3B5C), Color(0xFFD97B59), Color(0xFFF3B562))
                    )
                )
                drawCircle(
                    color = Color(0xFFFDE68A),
                    radius = min(size.width, size.height) * 0.14f,
                    center = Offset(size.width * 0.68f, size.height * 0.34f)
                )
                val backHill = Path().apply {
                    moveTo(0f, size.height)
                    lineTo(size.width * 0.28f, size.height * 0.52f)
                    lineTo(size.width * 0.58f, size.height * 0.72f)
                    lineTo(size.width * 0.84f, size.height * 0.56f)
                    lineTo(size.width, size.height * 0.68f)
                    lineTo(size.width, size.height)
                    close()
                }
                drawPath(backHill, color = Color(0xFF2B2438).copy(alpha = 0.78f))
                val frontHill = Path().apply {
                    moveTo(0f, size.height)
                    lineTo(0f, size.height * 0.74f)
                    lineTo(size.width * 0.38f, size.height * 0.64f)
                    lineTo(size.width * 0.72f, size.height * 0.84f)
                    lineTo(size.width, size.height * 0.74f)
                    lineTo(size.width, size.height)
                    close()
                }
                drawPath(frontHill, color = Color(0xFF151320))
            }
        }
    }
}

private fun loadPhotoImageBitmap(ctx: Context, uriToken: String, widgetId: Int? = null): ImageBitmap? {
    val path = if (uriToken == "@user_photo") UserData.photoPath(ctx, widgetId) else uriToken
    if (path.isBlank()) return null
    val f = File(path)
    if (!f.exists()) return null
    return runCatching { BitmapFactory.decodeFile(f.absolutePath)?.asImageBitmap() }.getOrNull()
}

private fun resolveComposeColor(ctx: Context, spec: WidgetSpec, raw: String, fallback: Color): Color {
    if (raw.isBlank()) return fallback
    if (raw.startsWith("@dynamic_") || (spec.materialYou && raw == "@accent")) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val resId = when (raw) {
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
                runCatching { return Color(ContextCompat.getColor(ctx, resId)) }
            }
        }
        return when (raw) {
            "@dynamic_bg" -> Color(0xFF1C1C1E)
            "@dynamic_bg2" -> Color(0xFF2C2C2E)
            "@dynamic_accent", "@accent" -> Color(0xFF0A84FF)
            "@dynamic_accent_strong" -> Color(0xFF0A84FF)
            "@dynamic_text" -> Color.White
            "@dynamic_muted" -> Color(0xFFAEAEB2)
            "@dynamic_stroke" -> Color(0x33FFFFFF)
            else -> fallback
        }
    }
    return runCatching { Color(android.graphics.Color.parseColor(raw)) }.getOrDefault(fallback)
}

fun aspectRatioForSizeLabel(label: String): Float = when (label) {
    "2×1", "2x1" -> 2.35f
    "2×2", "2x2" -> 1.0f
    "4×1", "4x1" -> 3.5f
    "4×4", "4x4" -> 1.0f
    else -> 2.0f // 4x2 default
}
