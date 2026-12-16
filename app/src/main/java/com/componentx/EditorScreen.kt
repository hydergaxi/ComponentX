package com.componentx

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

@Composable
fun EditorScreen(
    initialSpec: WidgetSpec,
    editingTemplateId: String?,
    refreshKey: Int = 0,
    onSaved: (Templates.Entry) -> Unit,
    onExportRequest: (WidgetSpec) -> Unit,
    onShareRequest: (WidgetSpec) -> Unit
) {
    val ctx = LocalContext.current
    val cx = LocalCxColors.current
    var spec by remember(initialSpec, editingTemplateId) { mutableStateOf(initialSpec) }
    var undoStack by remember(initialSpec, editingTemplateId) { mutableStateOf<List<WidgetSpec>>(emptyList()) }
    var redoStack by remember(initialSpec, editingTemplateId) { mutableStateOf<List<WidgetSpec>>(emptyList()) }
    var selectedIdx by remember(initialSpec, editingTemplateId) {
        mutableStateOf(if (initialSpec.layers.isNotEmpty()) 0 else -1)
    }
    var previewSize by remember(initialSpec) {
        mutableStateOf(Sizes.all.firstOrNull { it.label == initialSpec.recommendedSize } ?: Sizes.all[3])
    }
    var inspectorTab by remember { mutableStateOf(0) } // 0=Layer, 1=Canvas, 2=Action
    var canvasPx by remember { mutableStateOf(IntSize(1, 1)) }
    var showPromptDialog by remember { mutableStateOf(false) }

    val aspectRatio = aspectRatioForSizeLabel(previewSize.label)

    fun commitSpec(next: WidgetSpec, recordUndo: Boolean = true) {
        if (next == spec) return
        if (recordUndo) {
            undoStack = (undoStack + spec).takeLast(25)
            redoStack = emptyList()
        }
        spec = next
    }

    fun updateLayer(index: Int, recordUndo: Boolean = true, transform: (Layer) -> Layer) {
        if (index !in spec.layers.indices) return
        val next = spec.layers.toMutableList()
        next[index] = transform(next[index])
        commitSpec(spec.copy(layers = next), recordUndo = recordUndo)
    }

    fun addLayer(type: String) {
        val id = "${type}_${System.currentTimeMillis() % 10000}"
        val newLayer = when (type) {
            "text" -> Layer(id = id, type = "text", text = "Label", x = 0.12f, y = 0.36f, w = 0.76f, h = 0.24f, size = 0.18f, bold = true)
            "rect" -> Layer(id = id, type = "rect", x = 0.10f, y = 0.72f, w = 0.80f, h = 0.05f, color = "#0A84FF", radius = 0.5f)
            "circle" -> Layer(id = id, type = "circle", x = 0.74f, y = 0.14f, w = 0.16f, h = 0.32f, color = "#0A84FF", alpha = 0.35f)
            "progress" -> Layer(id = id, type = "progress", value = "battery", x = 0.08f, y = 0.78f, w = 0.84f, h = 0.09f, color = "#30D158")
            "ring" -> Layer(id = id, type = "ring", value = "battery", x = 0.66f, y = 0.18f, w = 0.26f, h = 0.62f, color = "#0A84FF", strokeWidth = 14f)
            "dots" -> Layer(id = id, type = "dots", value = "day_progress", x = 0.08f, y = 0.56f, w = 0.84f, h = 0.28f, color = "#FF3B30", cols = 12, rows = 3)
            "sparkline" -> Layer(id = id, type = "sparkline", value = "steps_progress", x = 0.08f, y = 0.56f, w = 0.84f, h = 0.30f, color = "#30D158")
            "calendar" -> Layer(id = id, type = "calendar", x = 0.08f, y = 0.24f, w = 0.84f, h = 0.68f, color = "#FFFFFF", stroke = "#FF3B30")
            "segments" -> Layer(id = id, type = "segments", value = "battery", x = 0.08f, y = 0.66f, w = 0.84f, h = 0.20f, color = "#30D158", cols = 12)
            "flipclock" -> Layer(id = id, type = "flipclock", x = 0.08f, y = 0.16f, w = 0.84f, h = 0.68f, color = "#FFFFFF", track = "#1E2026")
            "compass" -> Layer(id = id, type = "compass", x = 0.10f, y = 0.10f, w = 0.80f, h = 0.80f, color = "#FFFFFF", track = "#44FFFFFF", stroke = "#D71921")
            "dotclock" -> Layer(id = id, type = "dotclock", x = 0.08f, y = 0.22f, w = 0.84f, h = 0.56f, text = "{time}", color = "#FFFFFF", track = "#22FFFFFF")
            "tictactoe" -> Layer(id = id, type = "tictactoe", x = 0.12f, y = 0.12f, w = 0.76f, h = 0.76f, color = "#111114", stroke = "#2563EB", track = "#14000000")
            "calculator" -> Layer(id = id, type = "calculator", x = 0.06f, y = 0.10f, w = 0.88f, h = 0.80f, color = "#2563EB", track = "#18000000", stroke = "#111114")
            "vinyl" -> Layer(id = id, type = "vinyl", x = 0.10f, y = 0.10f, w = 0.80f, h = 0.80f, color = "#D71921", track = "#111114", stroke = "#D71921")
            "horizon" -> Layer(id = id, type = "horizon", x = 0.08f, y = 0.08f, w = 0.84f, h = 0.84f, color = "#2B86C5", track = "#0D1117", stroke = "#FBBF24")
            "weekstrip" -> Layer(id = id, type = "weekstrip", x = 0.06f, y = 0.44f, w = 0.88f, h = 0.46f, color = "#FFFFFF", stroke = "#FF3B30")
            "dice" -> Layer(id = id, type = "dice", x = 0.24f, y = 0.22f, w = 0.52f, h = 0.56f, color = "#5B21B6", stroke = "#FFFFFF")
            "battery_glyph" -> Layer(id = id, type = "battery_glyph", value = "battery", x = 0.12f, y = 0.18f, w = 0.26f, h = 0.64f, color = "#E11D48", stroke = "#FFFFFF")
            "waveform" -> Layer(id = id, type = "waveform", value = "vol_media_progress", x = 0.08f, y = 0.54f, w = 0.84f, h = 0.28f, color = "#FF3B30", cols = 14)
            "clock" -> Layer(id = id, type = "clock", x = 0.08f, y = 0.14f, w = 0.42f, h = 0.72f, color = "#FFFFFF", stroke = "#0A84FF")
            "icon" -> Layer(id = id, type = "icon", iconName = "sparkle", x = 0.08f, y = 0.12f, w = 0.12f, h = 0.24f, color = "#FFFFFF")
            "image" -> Layer(id = id, type = "image", imageUri = "@user_photo", x = 0.08f, y = 0.10f, w = 0.36f, h = 0.80f, radius = 0.12f)
            else -> Layer(id = id, type = "text", text = "Layer", x = 0.1f, y = 0.1f, w = 0.5f, h = 0.2f)
        }
        val list = spec.layers + newLayer
        commitSpec(spec.copy(layers = list))
        selectedIdx = list.lastIndex
        inspectorTab = 0
    }

    val canvasSection: @Composable (Modifier) -> Unit = { mod ->
        Column(mod, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Studio", fontSize = 26.sp, fontWeight = FontWeight.Bold, color = cx.textPrimary)
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        enabled = undoStack.isNotEmpty(),
                        onClick = {
                            val prev = undoStack.last()
                            undoStack = undoStack.dropLast(1)
                            redoStack = (redoStack + spec).takeLast(25)
                            spec = prev
                            selectedIdx = selectedIdx.coerceIn(-1, spec.layers.lastIndex)
                        }
                    ) { Icon(Icons.AutoMirrored.Filled.Undo, "Undo", tint = if (undoStack.isNotEmpty()) cx.textPrimary else cx.textSecondary.copy(alpha = 0.35f)) }

                    IconButton(
                        enabled = redoStack.isNotEmpty(),
                        onClick = {
                            val next = redoStack.last()
                            redoStack = redoStack.dropLast(1)
                            undoStack = (undoStack + spec).takeLast(25)
                            spec = next
                            selectedIdx = selectedIdx.coerceIn(-1, spec.layers.lastIndex)
                        }
                    ) { Icon(Icons.AutoMirrored.Filled.Redo, "Redo", tint = if (redoStack.isNotEmpty()) cx.textPrimary else cx.textSecondary.copy(alpha = 0.35f)) }

                    FilledTonalButton(
                        onClick = { showPromptDialog = true },
                        shape = RoundedCornerShape(cx.pillRadius),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Icon(Icons.Default.AutoAwesome, null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("AI Build", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    }

                    IconButton(onClick = { onShareRequest(spec) }) {
                        Icon(Icons.Default.Share, "Share", tint = cx.textSecondary)
                    }
                    IconButton(onClick = { onExportRequest(spec) }) {
                        Icon(Icons.Default.Download, "Export", tint = cx.textSecondary)
                    }
                    Button(
                        onClick = {
                            val saved = Templates.saveCustom(
                                ctx,
                                spec.copy(category = spec.category.ifBlank { "Custom" }, recommendedSize = previewSize.label),
                                editingTemplateId
                            )
                            WidgetUpdater.updateAll(ctx)
                            Toast.makeText(ctx, "Saved ${saved.spec.name}", Toast.LENGTH_SHORT).show()
                            onSaved(saved)
                        },
                        shape = RoundedCornerShape(cx.pillRadius),
                        colors = ButtonDefaults.buttonColors(containerColor = cx.accent, contentColor = cx.onAccent),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
                    ) {
                        Text("Save", fontWeight = FontWeight.SemiBold, fontSize = 13.sp, maxLines = 1)
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                Sizes.all.forEach { s ->
                    val sel = previewSize == s
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(if (cx.style == UiStyle.MATERIAL3) 14.dp else 10.dp))
                            .background(if (sel) cx.accentContainer else cx.card)
                            .border(
                                if (sel) 1.dp else cx.cardBorderWidth,
                                if (sel) cx.accent else cx.hairline,
                                RoundedCornerShape(if (cx.style == UiStyle.MATERIAL3) 14.dp else 10.dp)
                            )
                            .clickable { previewSize = s }
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(
                            s.label,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = if (sel) cx.onAccentContainer else cx.textSecondary
                        )
                    }
                }
            }

            // 100% Live Native Jetpack Compose Vector Canvas (zero bitmaps, zero stretching, 120fps drag!)
            val canvasCardShape = RoundedCornerShape(cx.cardRadius)
            BoxWithConstraints(
                Modifier
                    .fillMaxWidth()
                    .height(260.dp)
                    .clip(canvasCardShape)
                    .background(cx.card)
                    .then(if (cx.cardBorderWidth > 0.dp) Modifier.border(cx.cardBorderWidth, cx.hairline, canvasCardShape) else Modifier)
                    .padding(20.dp),
                contentAlignment = Alignment.Center
            ) {
                val innerW = (maxWidth.value - 40f).coerceAtLeast(1f)
                val innerH = (maxHeight.value - 40f).coerceAtLeast(1f)
                val matchHeight = (innerW / innerH) > aspectRatio

                Box(
                    Modifier
                        .then(if (matchHeight) Modifier.fillMaxHeight() else Modifier.fillMaxWidth())
                        .aspectRatio(aspectRatio, matchHeightConstraintsFirst = matchHeight)
                        .onSizeChanged { canvasPx = it }
                        .pointerInput(spec.layers.size) {
                            detectTapGestures { offset ->
                                val nx = offset.x / canvasPx.width.coerceAtLeast(1)
                                val ny = offset.y / canvasPx.height.coerceAtLeast(1)
                                selectedIdx = spec.layers.indexOfLast { l ->
                                    l.visible && nx in l.x..(l.x + l.w) && ny in l.y..(l.y + l.h)
                                }
                            }
                        }
                        .pointerInput(selectedIdx, canvasPx) {
                            detectDragGestures(
                                onDragStart = {
                                    undoStack = (undoStack + spec).takeLast(25)
                                    redoStack = emptyList()
                                }
                            ) { change, dragAmount ->
                                change.consume()
                                if (selectedIdx in spec.layers.indices) {
                                    val dx = dragAmount.x / canvasPx.width.coerceAtLeast(1)
                                    val dy = dragAmount.y / canvasPx.height.coerceAtLeast(1)
                                    updateLayer(selectedIdx, recordUndo = false) { l ->
                                        l.copy(
                                            x = (l.x + dx).coerceIn(0f, (1f - l.w).coerceAtLeast(0f)),
                                            y = (l.y + dy).coerceIn(0f, (1f - l.h).coerceAtLeast(0f))
                                        )
                                    }
                                }
                            }
                        }
                ) {
                    WidgetComposable(spec = spec, refreshKey = refreshKey, modifier = Modifier.fillMaxSize())

                    val selLayer = spec.layers.getOrNull(selectedIdx)
                    if (selLayer != null && selLayer.visible) {
                        val accentColor = cx.accent
                        Canvas(Modifier.fillMaxSize()) {
                            val left = selLayer.x * size.width
                            val top = selLayer.y * size.height
                            val w = selLayer.w * size.width
                            val h = selLayer.h * size.height
                            drawRoundRect(
                                color = accentColor,
                                topLeft = Offset(left, top),
                                size = Size(w, h),
                                cornerRadius = CornerRadius(8f, 8f),
                                style = Stroke(
                                    width = 3f,
                                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f))
                                )
                            )
                            val handleR = 7f
                            listOf(
                                Offset(left, top),
                                Offset(left + w, top),
                                Offset(left, top + h),
                                Offset(left + w, top + h)
                            ).forEach { pt ->
                                drawCircle(color = Color.White, radius = handleR + 2f, center = pt)
                                drawCircle(color = accentColor, radius = handleR, center = pt)
                            }
                        }
                    }
                }
            }

            // Layer list + controls
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Layers (${spec.layers.size})", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = cx.textSecondary)
                if (selectedIdx in spec.layers.indices) {
                    val selL = spec.layers[selectedIdx]
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        IconButton(
                            onClick = { updateLayer(selectedIdx) { it.copy(visible = !it.visible) } },
                            modifier = Modifier.size(30.dp)
                        ) {
                            Icon(
                                if (selL.visible) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                                "Visibility",
                                tint = cx.textSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        IconButton(
                            onClick = {
                                if (selectedIdx > 0) {
                                    val list = spec.layers.toMutableList()
                                    val item = list.removeAt(selectedIdx)
                                    list.add(selectedIdx - 1, item)
                                    commitSpec(spec.copy(layers = list))
                                    selectedIdx -= 1
                                }
                            },
                            modifier = Modifier.size(30.dp)
                        ) { Icon(Icons.Default.KeyboardArrowUp, "Backward", tint = cx.textSecondary, modifier = Modifier.size(18.dp)) }
                        IconButton(
                            onClick = {
                                if (selectedIdx < spec.layers.lastIndex) {
                                    val list = spec.layers.toMutableList()
                                    val item = list.removeAt(selectedIdx)
                                    list.add(selectedIdx + 1, item)
                                    commitSpec(spec.copy(layers = list))
                                    selectedIdx += 1
                                }
                            },
                            modifier = Modifier.size(30.dp)
                        ) { Icon(Icons.Default.KeyboardArrowDown, "Forward", tint = cx.textSecondary, modifier = Modifier.size(18.dp)) }
                        IconButton(
                            onClick = {
                                val dup = spec.layers[selectedIdx].copy(
                                    id = "copy_${System.currentTimeMillis() % 10000}",
                                    x = (spec.layers[selectedIdx].x + 0.04f).coerceAtMost(0.85f),
                                    y = (spec.layers[selectedIdx].y + 0.04f).coerceAtMost(0.85f)
                                )
                                commitSpec(spec.copy(layers = spec.layers + dup))
                                selectedIdx = spec.layers.lastIndex
                            },
                            modifier = Modifier.size(30.dp)
                        ) { Icon(Icons.Default.ContentCopy, "Duplicate", tint = cx.textSecondary, modifier = Modifier.size(16.dp)) }
                        IconButton(
                            onClick = {
                                val list = spec.layers.toMutableList().also { it.removeAt(selectedIdx) }
                                commitSpec(spec.copy(layers = list))
                                selectedIdx = list.lastIndex.coerceAtLeast(-1)
                            },
                            modifier = Modifier.size(30.dp)
                        ) { Icon(Icons.Default.DeleteOutline, "Delete", tint = cx.destructive, modifier = Modifier.size(18.dp)) }
                    }
                }
            }

            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                spec.layers.forEachIndexed { idx, l ->
                    val sel = idx == selectedIdx
                    val label = if (l.type == "text") l.text.take(12).ifBlank { "Text" } else l.type.replaceFirstChar { it.uppercase() }
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (sel) cx.accentContainer else cx.card)
                            .border(if (sel) 1.dp else cx.cardBorderWidth, if (sel) cx.accent else cx.hairline, RoundedCornerShape(12.dp))
                            .clickable { selectedIdx = idx; inspectorTab = 0 }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Text(
                            if (l.visible) label else "$label (hidden)",
                            fontSize = 12.sp,
                            color = if (sel) cx.onAccentContainer else cx.textPrimary.copy(alpha = if (l.visible) 1f else 0.45f),
                            fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal
                        )
                    }
                }
            }

            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(
                    "text" to "+ Text",
                    "dots" to "+ Dots",
                    "sparkline" to "+ Chart",
                    "calendar" to "+ Cal",
                    "segments" to "+ Bars",
                    "flipclock" to "+ Flip",
                    "compass" to "+ Compass",
                    "dotclock" to "+ DotClock",
                    "tictactoe" to "+ TicTacToe",
                    "calculator" to "+ Calc",
                    "vinyl" to "+ Vinyl",
                    "horizon" to "+ Horizon",
                    "weekstrip" to "+ Week",
                    "dice" to "+ Dice",
                    "battery_glyph" to "+ Cell",
                    "waveform" to "+ Wave",
                    "rect" to "+ Shape",
                    "circle" to "+ Circle",
                    "progress" to "+ Bar",
                    "ring" to "+ Ring",
                    "clock" to "+ Clock",
                    "icon" to "+ Icon",
                    "image" to "+ Photo"
                ).forEach { (type, lbl) ->
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(cx.elevated)
                            .clickable { addLayer(type) }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Text(lbl, fontSize = 11.sp, fontWeight = FontWeight.Medium, color = cx.textPrimary)
                    }
                }
            }
        }
    }

    val inspectorSection: @Composable (Modifier) -> Unit = { mod ->
        Column(mod, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SegmentedControl(
                items = listOf("Layer", "Canvas", "Action"),
                selectedIndex = inspectorTab,
                onSelect = { inspectorTab = it },
                modifier = Modifier.fillMaxWidth()
            )
            when (inspectorTab) {
                0 -> LayerInspector(spec.layers.getOrNull(selectedIdx)) { fn -> updateLayer(selectedIdx, transform = fn) }
                1 -> CanvasInspector(spec) { commitSpec(it) }
                2 -> ActionInspector(spec) { commitSpec(it) }
            }
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        if (maxWidth >= 780.dp) {
            Row(
                Modifier
                    .fillMaxSize()
                    .padding(horizontal = 24.dp, vertical = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(24.dp)
            ) {
                canvasSection(Modifier.weight(0.55f).verticalScroll(rememberScrollState()))
                inspectorSection(Modifier.weight(0.45f).verticalScroll(rememberScrollState()))
            }
        } else {
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                canvasSection(Modifier.fillMaxWidth())
                inspectorSection(Modifier.fillMaxWidth())
                Spacer(Modifier.height(16.dp))
            }
        }
    }

    if (showPromptDialog) {
        PromptGenerateDialog(
            onDismiss = { showPromptDialog = false },
            onResult = { res ->
                commitSpec(res.spec)
                previewSize = Sizes.all.firstOrNull { it.label == res.spec.recommendedSize } ?: Sizes.all[3]
                selectedIdx = if (res.spec.layers.isNotEmpty()) 0 else -1
                showPromptDialog = false
                val msg = when {
                    !res.usedAi -> "Offline — built starter layout"
                    res.source == "Custom AI" -> "Widget generated (Custom AI)"
                    else -> "Widget generated"
                }
                Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show()
            }
        )
    }
}

@Composable
private fun PromptGenerateDialog(
    onDismiss: () -> Unit,
    onResult: (AiBuildResult) -> Unit
) {
    val ctx = LocalContext.current
    val cx = LocalCxColors.current
    val scope = rememberCoroutineScope()
    var prompt by remember { mutableStateOf("") }
    var generating by remember { mutableStateOf(false) }
    var stageText by remember { mutableStateOf("Designing...") }
    var showByok by remember { mutableStateOf(false) }
    val presets = listOf(
        "Liquid glass clock with battery ring",
        "Nothing dot-matrix year progress",
        "Transparent minimal stoic quote",
        "4x4 desktop dashboard with checklist"
    )

    if (showByok) {
        ByokAiDialog(onDismiss = { showByok = false })
    }

    AlertDialog(
        onDismissRequest = { if (!generating) onDismiss() },
        containerColor = cx.card,
        title = {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.AutoAwesome, null, tint = cx.accent, modifier = Modifier.size(20.dp))
                    Text("AI Widget Builder", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = cx.textPrimary)
                }
                IconButton(
                    enabled = !generating,
                    onClick = { showByok = true },
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(Icons.Default.Tune, "API Key Settings", tint = cx.textSecondary, modifier = Modifier.size(18.dp))
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    "Describe the widget style, layout, and data you want.",
                    fontSize = 12.sp,
                    color = cx.textSecondary
                )
                OutlinedTextField(
                    value = prompt,
                    onValueChange = { if (!generating) prompt = it },
                    enabled = !generating,
                    placeholder = { Text("e.g., Dark weather clock with sunset bar") },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    maxLines = 3
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    presets.forEach { sample ->
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(cx.elevated)
                                .clickable(enabled = !generating) { prompt = sample }
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Text(sample, fontSize = 12.sp, color = cx.textPrimary)
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = prompt.isNotBlank() && !generating,
                onClick = {
                    generating = true
                    stageText = "Designing..."
                    scope.launch {
                        val res = AiWidgetGenerator.generate(
                            ctx = ctx,
                            rawPrompt = prompt,
                            useCloudAi = true,
                            onStage = { stageText = it }
                        )
                        generating = false
                        onResult(res)
                    }
                },
                shape = RoundedCornerShape(cx.pillRadius),
                colors = ButtonDefaults.buttonColors(containerColor = cx.accent, contentColor = cx.onAccent)
            ) {
                if (generating) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(15.dp),
                        strokeWidth = 2.dp,
                        color = cx.onAccent
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(stageText)
                } else {
                    Text("Generate")
                }
            }
        },
        dismissButton = {
            TextButton(enabled = !generating, onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun InspectorCard(content: @Composable ColumnScope.() -> Unit) {
    val cx = LocalCxColors.current
    val shape = RoundedCornerShape(cx.cardRadius)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(cx.card)
            .then(if (cx.cardBorderWidth > 0.dp) Modifier.border(cx.cardBorderWidth, cx.hairline, shape) else Modifier)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        content = content
    )
}

@Composable
private fun LayerInspector(layer: Layer?, onUpdate: ((Layer) -> Layer) -> Unit) {
    val cx = LocalCxColors.current
    if (layer == null) {
        InspectorCard {
            Text("Select a layer on the canvas to edit.", fontSize = 13.sp, color = cx.textSecondary)
        }
        return
    }

    InspectorCard {
        if (layer.type == "text") {
            OutlinedTextField(
                value = layer.text,
                onValueChange = { v -> onUpdate { it.copy(text = v) } },
                label = { Text("Content") },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                maxLines = 3
            )
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Data.allBindingChips.forEach { chip ->
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(cx.elevated)
                            .clickable { onUpdate { it.copy(text = if (it.text.isBlank()) chip else "${it.text} $chip") } }
                            .padding(horizontal = 8.dp, vertical = 5.dp)
                    ) { Text(chip, fontSize = 11.sp, color = cx.textPrimary) }
                }
            }
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("sans", "light", "serif", "mono", "condensed").forEach { f ->
                    FilterChip(selected = layer.font == f, onClick = { onUpdate { it.copy(font = f) } }, label = { Text(f.replaceFirstChar { it.uppercase() }, fontSize = 11.sp) })
                }
            }
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(selected = layer.bold, onClick = { onUpdate { it.copy(bold = !it.bold) } }, label = { Text("Bold", fontSize = 11.sp) })
                FilterChip(selected = layer.italic, onClick = { onUpdate { it.copy(italic = !it.italic) } }, label = { Text("Italic", fontSize = 11.sp) })
                listOf("start" to "Left", "center" to "Center", "end" to "Right").forEach { (a, lbl) ->
                    FilterChip(selected = layer.align == a, onClick = { onUpdate { it.copy(align = a) } }, label = { Text(lbl, fontSize = 11.sp) })
                }
            }
            MinimalSlider("Size", layer.size, 0.05f..0.60f) { v -> onUpdate { it.copy(size = v) } }
        }

        if (layer.type == "progress" || layer.type == "ring" || layer.type == "dots" || layer.type == "sparkline" || layer.type == "segments") {
            Text("Data Source", fontSize = 12.sp, color = cx.textSecondary)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Data.allNumericBindings.forEach { key ->
                    FilterChip(selected = layer.value == key, onClick = { onUpdate { it.copy(value = key) } }, label = { Text(key.replace("_", " "), fontSize = 11.sp) })
                }
            }
        }

        if (layer.type == "dots" || layer.type == "segments") {
            MinimalSlider("Columns (${layer.cols})", layer.cols.toFloat(), 4f..24f) { v -> onUpdate { it.copy(cols = v.toInt()) } }
        }
        if (layer.type == "dots") {
            MinimalSlider("Rows (${layer.rows})", layer.rows.toFloat(), 1f..6f) { v -> onUpdate { it.copy(rows = v.toInt()) } }
        }

        if (layer.type == "icon") {
            Text("Vector Icon", fontSize = 12.sp, color = cx.textSecondary)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("sparkle", "google_g", "lens", "wifi", "bluetooth", "airplane", "hotspot", "mobile_data", "rotate", "dnd", "dark_mode", "location", "torch", "search", "mic", "play", "pause", "prev", "next", "droplet", "music", "headphones", "volume", "brightness", "power", "alarm", "hourglass", "runner", "smartphone", "cpu", "cloud_sun", "cloud_rain", "cloud", "sun", "moon", "flame", "bolt", "steps", "check", "clock", "calendar", "quote", "star", "heart", "phone", "chat", "globe", "folder", "plus", "minus", "target").forEach { ic ->
                    FilterChip(selected = layer.iconName == ic, onClick = { onUpdate { it.copy(iconName = ic) } }, label = { Text(ic, fontSize = 11.sp) })
                }
            }
        }

        if (layer.type == "image") {
            val ctxLocal = LocalContext.current
            val layerPhotoPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
                if (uri != null) {
                    val savedPath = UserData.saveLayerPhotoFromUri(ctxLocal, uri)
                    if (savedPath != null) {
                        onUpdate { it.copy(imageUri = savedPath) }
                        Toast.makeText(ctxLocal, "Layer photo set", Toast.LENGTH_SHORT).show()
                    }
                }
            }
            Text("Photo Source", fontSize = 12.sp, color = cx.textSecondary)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { layerPhotoPicker.launch("image/*") },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(cx.pillRadius),
                    colors = ButtonDefaults.buttonColors(containerColor = cx.accent, contentColor = cx.onAccent),
                    contentPadding = PaddingValues(vertical = 8.dp)
                ) { Text("Pick Photo", fontSize = 12.sp, maxLines = 1) }
                OutlinedButton(
                    onClick = { onUpdate { it.copy(imageUri = "@user_photo") } },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(cx.pillRadius),
                    contentPadding = PaddingValues(vertical = 8.dp)
                ) { Text("Widget Data", fontSize = 12.sp, maxLines = 1) }
            }
            Text(
                if (layer.imageUri == "@user_photo" || layer.imageUri.isBlank()) "Follows each widget's Data photo"
                else "Dedicated custom photo on this layer",
                fontSize = 11.sp,
                color = cx.textSecondary
            )
            MinimalSlider("Corner Radius", layer.radius, 0f..0.5f) { v -> onUpdate { it.copy(radius = v) } }
        } else {
            Text("Color", fontSize = 12.sp, color = cx.textSecondary)
            Box(Modifier.horizontalScroll(rememberScrollState())) {
                ColorSwatchRow(selectedHex = layer.color) { hex -> onUpdate { it.copy(color = hex) } }
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = { onUpdate { it.copy(x = ((1f - it.w) / 2f).coerceIn(0f, 1f)) } },
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(vertical = 6.dp)
            ) { Text("Center H", fontSize = 12.sp) }
            OutlinedButton(
                onClick = { onUpdate { it.copy(y = ((1f - it.h) / 2f).coerceIn(0f, 1f)) } },
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(vertical = 6.dp)
            ) { Text("Center V", fontSize = 12.sp) }
        }

        MinimalSlider("Width", layer.w, 0.05f..1.0f) { v -> onUpdate { it.copy(w = v) } }
        MinimalSlider("Height", layer.h, 0.02f..1.0f) { v -> onUpdate { it.copy(h = v) } }
        MinimalSlider("Opacity", layer.alpha, 0.1f..1.0f) { v -> onUpdate { it.copy(alpha = v) } }
    }
}

@Composable
private fun CanvasInspector(spec: WidgetSpec, onSpecChange: (WidgetSpec) -> Unit) {
    val cx = LocalCxColors.current
    InspectorCard {
        OutlinedTextField(
            value = spec.name,
            onValueChange = { onSpecChange(spec.copy(name = it)) },
            label = { Text("Name") },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            singleLine = true
        )
        Text("Style Presets", fontSize = 12.sp, color = cx.textSecondary)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(
                "Glass" to Background(colors = listOf("#24314A", "#161E31"), angle = 135, radius = 0.22f, stroke = "#55FFFFFF", strokeWidth = 1.5f, opacity = 0.72f, glass = true, shape = "squircle"),
                "Clay" to Background(colors = listOf("#FFF1EC", "#F6D9CE"), angle = 145, radius = 0.24f, stroke = "#FFFFFF", strokeWidth = 2.0f, opacity = 1f, glass = false, shape = "squircle"),
                "Dot Matrix" to Background(colors = listOf("#111214", "#090A0C"), angle = 135, radius = 0.20f, stroke = "#26FFFFFF", strokeWidth = 1.2f, opacity = 1f, glass = false, shape = "rounded"),
                "Bold Pop" to Background(colors = listOf("#FFD60A", "#FFC300"), angle = 135, radius = 0.20f, stroke = "#141414", strokeWidth = 2.0f, opacity = 1f, glass = false, shape = "squircle"),
                "Paper" to Background(colors = listOf("#FAF6EE", "#EFE8DA"), angle = 180, radius = 0.16f, stroke = "#D8CFC0", strokeWidth = 1.5f, opacity = 1f, glass = false, shape = "rounded"),
                "Terminal" to Background(colors = listOf("#0C1117", "#06090D"), angle = 180, radius = 0.14f, stroke = "#2EA043", strokeWidth = 1.5f, opacity = 1f, glass = false, shape = "rounded"),
                "Neon" to Background(colors = listOf("#130C24", "#07050F"), angle = 135, radius = 0.22f, stroke = "#00F5D4", strokeWidth = 1.8f, opacity = 1f, glass = false, shape = "rounded"),
                "Minimal" to Background(colors = listOf("#1C1C1E", "#121214"), angle = 135, radius = 0.20f, stroke = "#22FFFFFF", strokeWidth = 1.2f, opacity = 1f, glass = false, shape = "rounded")
            ).forEach { (presetName, presetBg) ->
                AssistChip(
                    onClick = { onSpecChange(spec.copy(materialYou = false, bg = presetBg)) },
                    label = { Text(presetName, fontSize = 11.sp, maxLines = 1) }
                )
            }
        }
        HorizontalDivider(color = cx.hairline)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Column(Modifier.weight(1f)) {
                Text("Material You", fontSize = 14.sp, fontWeight = FontWeight.Medium)
                Text("Follow wallpaper colors", fontSize = 12.sp, color = cx.textSecondary)
            }
            Switch(
                checked = spec.materialYou,
                onCheckedChange = { enabled ->
                    val nextBg = if (enabled) spec.bg.copy(colors = listOf("@dynamic_bg", "@dynamic_bg2"), stroke = "@dynamic_stroke")
                    else spec.bg.copy(colors = listOf("#1C1C1E", "#121214"), stroke = "#22FFFFFF")
                    onSpecChange(spec.copy(materialYou = enabled, bg = nextBg))
                }
            )
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Column(Modifier.weight(1f)) {
                Text("Liquid Glass", fontSize = 14.sp, fontWeight = FontWeight.Medium)
                Text("Optical SDF refraction, RGB dispersion & Fresnel rim", fontSize = 12.sp, color = cx.textSecondary)
            }
            Switch(
                checked = spec.bg.glass,
                onCheckedChange = { on ->
                    val nextOpacity = if (on && spec.bg.opacity > 0.9f) 0.72f else spec.bg.opacity
                    val nextStroke = if (on && spec.bg.stroke.isBlank()) "#44FFFFFF" else spec.bg.stroke
                    onSpecChange(spec.copy(bg = spec.bg.copy(glass = on, opacity = nextOpacity, stroke = nextStroke)))
                }
            )
        }
        if (spec.bg.glass) {
            Text("Optical Glass Presets", fontSize = 12.sp, color = cx.textSecondary)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(
                    "Clear Apple" to { b: Background -> b.copy(opacity = 0.28f, glassBlur = 0.22f, glassRefraction = 0.72f, glassDispersion = 0.42f, glassGlareAngle = 315, glassDarkEdge = 0.45f) },
                    "Frosted" to { b: Background -> b.copy(opacity = 0.68f, glassBlur = 0.78f, glassRefraction = 0.48f, glassDispersion = 0.20f, glassGlareAngle = 315, glassDarkEdge = 0.35f) },
                    "Prism Lens" to { b: Background -> b.copy(opacity = 0.45f, glassBlur = 0.32f, glassRefraction = 0.90f, glassDispersion = 0.85f, glassGlareAngle = 300, glassDarkEdge = 0.50f) },
                    "Dark Obsidian" to { b: Background -> b.copy(colors = listOf("#151A26", "#0A0D14"), opacity = 0.82f, glassBlur = 0.55f, glassRefraction = 0.60f, glassDispersion = 0.30f, glassGlareAngle = 320, glassDarkEdge = 0.75f) }
                ).forEach { (presetLabel, applyPreset) ->
                    AssistChip(
                        onClick = { onSpecChange(spec.copy(bg = applyPreset(spec.bg))) },
                        label = { Text(presetLabel, fontSize = 11.sp, maxLines = 1) }
                    )
                }
            }
            MinimalSlider("Refraction", spec.bg.glassRefraction, 0f..1f) { v ->
                onSpecChange(spec.copy(bg = spec.bg.copy(glassRefraction = v)))
            }
            MinimalSlider("RGB Dispersion", spec.bg.glassDispersion, 0f..1f) { v ->
                onSpecChange(spec.copy(bg = spec.bg.copy(glassDispersion = v)))
            }
            MinimalSlider("Frost Blur", spec.bg.glassBlur, 0f..1f) { v ->
                onSpecChange(spec.copy(bg = spec.bg.copy(glassBlur = v)))
            }
            MinimalSlider("Glare Angle (${spec.bg.glassGlareAngle}°)", spec.bg.glassGlareAngle.toFloat(), 0f..360f) { v ->
                onSpecChange(spec.copy(bg = spec.bg.copy(glassGlareAngle = v.toInt())))
            }
            MinimalSlider("Dark Edge", spec.bg.glassDarkEdge, 0f..1f) { v ->
                onSpecChange(spec.copy(bg = spec.bg.copy(glassDarkEdge = v)))
            }
        }
        Text("Shape", fontSize = 12.sp, color = cx.textSecondary)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("rounded" to "Rounded", "squircle" to "Squircle", "pill" to "Pill", "circle" to "Circle", "arch" to "Arch", "clover" to "Clover", "flower" to "Flower", "scallop" to "Scallop").forEach { (key, lbl) ->
                FilterChip(
                    selected = spec.bg.shape == key,
                    onClick = { onSpecChange(spec.copy(bg = spec.bg.copy(shape = key))) },
                    label = { Text(lbl, fontSize = 11.sp) }
                )
            }
        }
        MinimalSlider("Background Opacity", spec.bg.opacity, 0f..1f) { v ->
            onSpecChange(spec.copy(bg = spec.bg.copy(opacity = v)))
        }
        val c1 = spec.bg.colors.getOrElse(0) { "#1C1C1E" }
        val c2 = spec.bg.colors.getOrElse(1) { c1 }
        Text("Start Color", fontSize = 12.sp, color = cx.textSecondary)
        Box(Modifier.horizontalScroll(rememberScrollState())) {
            ColorSwatchRow(c1) { hex -> onSpecChange(spec.copy(materialYou = false, bg = spec.bg.copy(colors = listOf(hex, c2)))) }
        }
        Text("End Color", fontSize = 12.sp, color = cx.textSecondary)
        Box(Modifier.horizontalScroll(rememberScrollState())) {
            ColorSwatchRow(c2) { hex -> onSpecChange(spec.copy(materialYou = false, bg = spec.bg.copy(colors = listOf(c1, hex)))) }
        }
        MinimalSlider("Angle (${spec.bg.angle}°)", spec.bg.angle.toFloat(), 0f..360f) { v ->
            onSpecChange(spec.copy(bg = spec.bg.copy(angle = v.toInt())))
        }
        MinimalSlider("Corner Radius", spec.bg.radius, 0f..0.48f) { v ->
            onSpecChange(spec.copy(bg = spec.bg.copy(radius = v)))
        }
    }
}

@Composable
private fun ActionInspector(spec: WidgetSpec, onSpecChange: (WidgetSpec) -> Unit) {
    val cx = LocalCxColors.current
    val actions = listOf(
        "open_app" to "Open App",
        "next_quote" to "Next Quote",
        "increment_habit" to "Habit +1",
        "toggle_todo" to "Check Task",
        "add_water" to "Water +250ml",
        "toggle_pomo" to "Pomodoro",
        "flip_coin" to "Flip Coin",
        "roll_dice" to "Roll Dice",
        "inc_counter" to "Counter +1",
        "media_play_pause" to "Play/Pause",
        "toggle_torch" to "Torch",
        "open_search" to "Search",
        "refresh" to "Refresh"
    )
    InspectorCard {
        Text("On Tap", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            actions.forEach { (key, label) ->
                FilterChip(
                    selected = spec.tap == key && spec.tapLeft.isBlank(),
                    onClick = { onSpecChange(spec.copy(tap = key, tapLeft = "", tapRight = "")) },
                    label = { Text(label, fontSize = 12.sp) }
                )
            }
        }
        HorizontalDivider(color = cx.hairline)
        val split = spec.tapLeft.isNotBlank() || spec.tapRight.isNotBlank()
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Column(Modifier.weight(1f)) {
                Text("Split Tap Zones", fontSize = 14.sp, fontWeight = FontWeight.Medium)
                Text("Left: Previous · Right: Next", fontSize = 12.sp, color = cx.textSecondary)
            }
            Switch(
                checked = split,
                onCheckedChange = { on ->
                    onSpecChange(if (on) spec.copy(tapLeft = "prev_quote", tapRight = "next_quote") else spec.copy(tapLeft = "", tapRight = ""))
                }
            )
        }
    }
}

@Composable
private fun MinimalSlider(label: String, value: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit) {
    val cx = LocalCxColors.current
    Column {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, fontSize = 12.sp, color = cx.textSecondary)
            Text(String.format("%.2f", value), fontSize = 12.sp, color = cx.textPrimary)
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onChange,
            valueRange = range,
            colors = SliderDefaults.colors(thumbColor = cx.accent, activeTrackColor = cx.accent)
        )
    }
}
