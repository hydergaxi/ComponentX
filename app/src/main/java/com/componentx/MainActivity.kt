package com.componentx

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    private val incomingImportUri = mutableStateOf<Uri?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        Scheduler.ensure(this)
        handleIncomingIntent(intent)
        setContent {
            val systemDark = isSystemInDarkTheme()
            var themeMode by remember { mutableStateOf(UserData.themeMode(this)) }
            var uiStyle by remember { mutableStateOf(UserData.uiStyle(this)) }
            val darkMode = when (themeMode) {
                ThemeMode.DARK -> true
                ThemeMode.LIGHT -> false
                ThemeMode.SYSTEM -> systemDark
            }

            ComponentXTheme(darkTheme = darkMode, uiStyle = uiStyle) {
                ComponentXApp(
                    uiStyle = uiStyle,
                    themeMode = themeMode,
                    onSelectUiStyle = { next ->
                        uiStyle = next
                        UserData.setUiStyle(this, next)
                    },
                    onSelectThemeMode = { next ->
                        themeMode = next
                        UserData.setThemeMode(this, next)
                    },
                    incomingUri = incomingImportUri.value,
                    onConsumeIncomingUri = { incomingImportUri.value = null }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent?.action == Intent.ACTION_VIEW && intent.data != null) {
            incomingImportUri.value = intent.data
        }
    }
}

private data class NavItem(val label: String, val icon: ImageVector)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ComponentXApp(
    uiStyle: UiStyle = UiStyle.MATERIAL3,
    themeMode: ThemeMode = ThemeMode.DARK,
    onSelectUiStyle: (UiStyle) -> Unit = {},
    onSelectThemeMode: (ThemeMode) -> Unit = {},
    incomingUri: Uri?,
    onConsumeIncomingUri: () -> Unit
) {
    val ctx = LocalContext.current
    val cx = LocalCxColors.current

    var activeTab by remember { mutableStateOf(0) } // 0=Gallery, 1=Studio, 2=Data, 3=Widgets, 4=Settings
    var refreshKey by remember { mutableStateOf(0) }
    var liveClockTick by remember { mutableStateOf(0) }
    val templates = remember(refreshKey) { Templates.all(ctx) }

    // Live minute ticker so in-app clocks & day progress stay accurate without manual refresh
    LaunchedEffect(Unit) {
        while (true) {
            val msToNextMin = 60_000L - (System.currentTimeMillis() % 60_000L)
            delay(msToNextMin.coerceAtLeast(1_000L))
            liveClockTick++
        }
    }

    val combinedRefreshKey = refreshKey * 10_000 + liveClockTick

    var studioSpec by remember { mutableStateOf(templates.first().spec.copy(name = "Custom Widget")) }
    var studioEditId by remember { mutableStateOf<String?>(null) }
    var selectedDataWidgetId by remember { mutableStateOf<Int?>(null) }

    var previewEntry by remember { mutableStateOf<Templates.Entry?>(null) }
    var pendingExportSpec by remember { mutableStateOf<WidgetSpec?>(null) }

    val navItems = remember {
        listOf(
            NavItem("Gallery", Icons.Default.GridView),
            NavItem("Studio", Icons.Default.AutoFixHigh),
            NavItem("Data", Icons.Default.Tune),
            NavItem("Widgets", Icons.Default.Widgets),
            NavItem("Settings", Icons.Default.Settings)
        )
    }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        val spec = pendingExportSpec
        pendingExportSpec = null
        if (uri != null && spec != null) {
            Templates.exportToUri(ctx, spec, uri)
                .onSuccess { Toast.makeText(ctx, "Exported ${spec.name}.cxwidget", Toast.LENGTH_SHORT).show() }
                .onFailure { Toast.makeText(ctx, "Export failed", Toast.LENGTH_SHORT).show() }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            Templates.importFromUri(ctx, uri)
                .onSuccess { entry ->
                    refreshKey++
                    Toast.makeText(ctx, "Imported ${entry.spec.name}", Toast.LENGTH_SHORT).show()
                    activeTab = 0
                }
                .onFailure { Toast.makeText(ctx, "Invalid widget file", Toast.LENGTH_SHORT).show() }
        }
    }

    LaunchedEffect(incomingUri) {
        if (incomingUri != null) {
            Templates.importFromUri(ctx, incomingUri)
                .onSuccess { entry ->
                    refreshKey++
                    Toast.makeText(ctx, "Imported ${entry.spec.name}", Toast.LENGTH_SHORT).show()
                    activeTab = 0
                }
            onConsumeIncomingUri()
        }
    }

    fun startExport(spec: WidgetSpec) {
        pendingExportSpec = spec
        val safe = spec.name.replace(Regex("[^A-Za-z0-9._-]+"), "_").trim('_').ifBlank { "widget" }
        exportLauncher.launch("$safe.cxwidget")
    }

    fun startShare(spec: WidgetSpec) {
        runCatching {
            ctx.startActivity(Intent.createChooser(Templates.createShareIntent(ctx, spec), "Share ${spec.name}"))
        }
    }

    fun createNewBlank() {
        studioSpec = WidgetSpec(
            name = "Untitled",
            category = "Custom",
            bg = Background(colors = listOf("#1C1C1E", "#121214"), angle = 315, radius = 0.18f, stroke = "#22FFFFFF"),
            layers = listOf(
                Layer(id = "t1", type = "text", text = "{time}", x = 0.08f, y = 0.16f, w = 0.84f, h = 0.44f, size = 0.38f, bold = true, align = "center", valign = "center"),
                Layer(id = "t2", type = "text", text = "{date}  ·  {battery}", x = 0.08f, y = 0.64f, w = 0.84f, h = 0.18f, color = "#8E8E93", size = 0.11f, align = "center", valign = "center")
            )
        )
        studioEditId = null
        activeTab = 1
    }

    BoxWithConstraints(Modifier.fillMaxSize().background(cx.bg)) {
        val isExpanded = maxWidth >= 840.dp
        val isMedium = maxWidth in 600.dp..839.dp
        val isTablet = maxWidth >= 600.dp

        val mainContent: @Composable (Modifier) -> Unit = { mod ->
            Box(mod) {
                AnimatedContent(
                    targetState = activeTab,
                    transitionSpec = { fadeIn(tween(140)) togetherWith fadeOut(tween(100)) },
                    label = "tabTransition"
                ) { tab ->
                    when (tab) {
                        0 -> GalleryScreen(
                            templates = templates,
                            refreshKey = combinedRefreshKey,
                            isTablet = isTablet,
                            showTopNewButton = !isExpanded,
                            onNewClick = ::createNewBlank,
                            onSelectTemplate = { previewEntry = it }
                        )
                        1 -> EditorScreen(
                            initialSpec = studioSpec,
                            editingTemplateId = studioEditId,
                            refreshKey = combinedRefreshKey,
                            onSaved = { saved ->
                                studioEditId = saved.id
                                studioSpec = saved.spec
                                refreshKey++
                            },
                            onExportRequest = ::startExport,
                            onShareRequest = ::startShare
                        )
                        2 -> DataHubScreen(
                            selectedWidgetId = selectedDataWidgetId,
                            onSelectWidgetId = { selectedDataWidgetId = it },
                            refreshKey = combinedRefreshKey,
                            onDataUpdated = { refreshKey++ }
                        )
                        3 -> MyWidgetsScreen(
                            refreshKey = combinedRefreshKey,
                            isTablet = isTablet,
                            onRefreshAll = {
                                WidgetUpdater.updateAll(ctx)
                                refreshKey++
                                Toast.makeText(ctx, "Refreshed", Toast.LENGTH_SHORT).show()
                            },
                            onPinSize = { s -> WidgetUpdater.requestPin(ctx, s, null) },
                            onBrowseGallery = { activeTab = 0 },
                            onCustomizeData = { wid ->
                                selectedDataWidgetId = wid
                                activeTab = 2
                            },
                            onEditTemplate = { entry ->
                                studioSpec = entry.spec
                                studioEditId = if (entry.isCustom) entry.id else null
                                activeTab = 1
                            }
                        )
                        4 -> SettingsScreen(
                            uiStyle = uiStyle,
                            themeMode = themeMode,
                            onSelectUiStyle = onSelectUiStyle,
                            onSelectThemeMode = onSelectThemeMode,
                            onImportClick = { importLauncher.launch(arrayOf("*/*")) },
                            onRefreshAll = {
                                WidgetUpdater.updateAll(ctx)
                                refreshKey++
                                Toast.makeText(ctx, "Refreshed all widgets", Toast.LENGTH_SHORT).show()
                            }
                        )
                    }
                }
            }
        }

        if (isExpanded) {
            Row(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
                Column(
                    Modifier
                        .width(236.dp)
                        .fillMaxHeight()
                        .background(cx.sidebar)
                        .padding(horizontal = 16.dp, vertical = 20.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            "ComponentX",
                            fontSize = 21.sp,
                            fontWeight = FontWeight.Bold,
                            color = cx.textPrimary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                        )
                        Spacer(Modifier.height(4.dp))
                        navItems.forEachIndexed { idx, item ->
                            val sel = activeTab == idx
                            val pillShape = RoundedCornerShape(if (cx.style == UiStyle.MATERIAL3) 24.dp else 12.dp)
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clip(pillShape)
                                    .background(if (sel) cx.accentContainer else Color.Transparent)
                                    .clickable { activeTab = idx }
                                    .padding(horizontal = 14.dp, vertical = 11.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(
                                    item.icon,
                                    item.label,
                                    tint = if (sel) cx.onAccentContainer else cx.textSecondary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    item.label,
                                    fontSize = 14.sp,
                                    fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (sel) cx.onAccentContainer else cx.textPrimary
                                )
                            }
                        }
                    }

                    Button(
                        onClick = ::createNewBlank,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(cx.pillRadius),
                        colors = ButtonDefaults.buttonColors(containerColor = cx.accent, contentColor = cx.onAccent),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(end = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(Icons.Default.Add, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("New Widget", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                        }
                    }
                }
                if (cx.style == UiStyle.MIUIX) {
                    Box(Modifier.width(0.75.dp).fillMaxHeight().background(cx.hairline))
                }
                mainContent(Modifier.weight(1f).fillMaxHeight())
            }
        } else if (isMedium) {
            Row(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
                NavigationRail(containerColor = cx.sidebar) {
                    Spacer(Modifier.height(12.dp))
                    navItems.forEachIndexed { idx, item ->
                        NavigationRailItem(
                            selected = activeTab == idx,
                            onClick = { activeTab = idx },
                            icon = { Icon(item.icon, item.label) },
                            label = { Text(item.label, fontSize = 11.sp) }
                        )
                    }
                }
                if (cx.style == UiStyle.MIUIX) {
                    Box(Modifier.width(0.75.dp).fillMaxHeight().background(cx.hairline))
                }
                mainContent(Modifier.weight(1f).fillMaxHeight())
            }
        } else {
            Scaffold(
                containerColor = cx.bg,
                bottomBar = {
                    Column {
                        if (cx.style == UiStyle.MIUIX) {
                            Box(Modifier.fillMaxWidth().height(0.5.dp).background(cx.hairline))
                        }
                        NavigationBar(containerColor = cx.sidebar, tonalElevation = 0.dp) {
                            navItems.forEachIndexed { idx, item ->
                                NavigationBarItem(
                                    selected = activeTab == idx,
                                    onClick = { activeTab = idx },
                                    icon = { Icon(item.icon, item.label) },
                                    label = { Text(item.label, fontSize = 10.sp, maxLines = 1) }
                                )
                            }
                        }
                    }
                }
            ) { pad ->
                mainContent(Modifier.fillMaxSize().padding(pad))
            }
        }

        // Template Preview & Pin Sheet
        previewEntry?.let { entry ->
            val sheetBody: @Composable () -> Unit = {
                TemplateDetailPanel(
                    entry = entry,
                    refreshKey = combinedRefreshKey,
                    onPin = { sizeDef ->
                        previewEntry = null
                        WidgetUpdater.requestPin(ctx, sizeDef, entry.id)
                    },
                    onEdit = {
                        studioSpec = if (entry.isCustom) entry.spec else entry.spec.copy(name = "${entry.spec.name} Copy", category = "Custom")
                        studioEditId = if (entry.isCustom) entry.id else null
                        previewEntry = null
                        activeTab = 1
                    },
                    onShare = { previewEntry = null; startShare(entry.spec) },
                    onExport = { previewEntry = null; startExport(entry.spec) },
                    onDelete = if (entry.isCustom) {
                        {
                            Templates.deleteCustom(ctx, entry.id)
                            previewEntry = null
                            refreshKey++
                        }
                    } else null,
                    onClose = { previewEntry = null }
                )
            }

            if (isTablet) {
                Dialog(
                    onDismissRequest = { previewEntry = null },
                    properties = DialogProperties(usePlatformDefaultWidth = false)
                ) {
                    val dialogShape = RoundedCornerShape(28.dp)
                    Box(
                        Modifier
                            .widthIn(max = 580.dp)
                            .fillMaxWidth(0.86f)
                            .clip(dialogShape)
                            .background(cx.card)
                            .then(if (cx.cardBorderWidth > 0.dp) Modifier.border(cx.cardBorderWidth, cx.hairline, dialogShape) else Modifier)
                            .padding(24.dp)
                    ) {
                        sheetBody()
                    }
                }
            } else {
                ModalBottomSheet(
                    onDismissRequest = { previewEntry = null },
                    containerColor = cx.card
                ) {
                    Box(Modifier.padding(horizontal = 20.dp).padding(bottom = 28.dp)) {
                        sheetBody()
                    }
                }
            }
        }
    }
}

@Composable
private fun GalleryScreen(
    templates: List<Templates.Entry>,
    refreshKey: Int,
    isTablet: Boolean,
    showTopNewButton: Boolean,
    onNewClick: () -> Unit,
    onSelectTemplate: (Templates.Entry) -> Unit
) {
    val cx = LocalCxColors.current
    var search by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("All") }
    val categories = remember(templates) {
        listOf("All") + templates.map { it.spec.category }.distinct().sorted()
    }
    val filtered = remember(templates, search, selectedCategory) {
        templates.filter { e ->
            (selectedCategory == "All" || e.spec.category.equals(selectedCategory, ignoreCase = true)) &&
                (search.isBlank() || e.spec.name.contains(search, ignoreCase = true) || e.spec.category.contains(search, ignoreCase = true))
        }
    }

    LazyVerticalGrid(
        columns = if (isTablet) GridCells.Adaptive(minSize = 240.dp) else GridCells.Fixed(2),
        contentPadding = PaddingValues(horizontal = if (isTablet) 28.dp else 16.dp, vertical = 18.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    if (showTopNewButton) "ComponentX" else "Gallery",
                    fontSize = if (isTablet) 28.sp else 26.sp,
                    fontWeight = FontWeight.Bold,
                    color = cx.textPrimary
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (isTablet) {
                        OutlinedTextField(
                            value = search,
                            onValueChange = { search = it },
                            placeholder = { Text("Search", fontSize = 14.sp) },
                            leadingIcon = { Icon(Icons.Default.Search, null, tint = cx.textSecondary, modifier = Modifier.size(18.dp)) },
                            modifier = Modifier.width(240.dp),
                            shape = RoundedCornerShape(cx.pillRadius),
                            singleLine = true
                        )
                    }
                    if (showTopNewButton) {
                        Button(
                            onClick = onNewClick,
                            shape = RoundedCornerShape(cx.pillRadius),
                            colors = ButtonDefaults.buttonColors(containerColor = cx.accent, contentColor = cx.onAccent),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
                        ) {
                            Icon(Icons.Default.Add, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("New", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }

        if (!isTablet) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    placeholder = { Text("Search widgets") },
                    leadingIcon = { Icon(Icons.Default.Search, null, tint = cx.textSecondary, modifier = Modifier.size(18.dp)) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(cx.pillRadius),
                    singleLine = true
                )
            }
        }

        item(span = { GridItemSpan(maxLineSpan) }) {
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                categories.forEach { cat ->
                    val sel = selectedCategory == cat
                    val chipShape = RoundedCornerShape(20.dp)
                    Box(
                        Modifier
                            .clip(chipShape)
                            .background(
                                if (sel) {
                                    if (cx.style == UiStyle.MATERIAL3) cx.accentContainer else cx.textPrimary
                                } else cx.card
                            )
                            .then(
                                if (cx.cardBorderWidth > 0.dp) {
                                    Modifier.border(cx.cardBorderWidth, if (sel) cx.textPrimary else cx.hairline, chipShape)
                                } else Modifier
                            )
                            .clickable { selectedCategory = cat }
                            .padding(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Text(
                            cat,
                            fontSize = 13.sp,
                            fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (sel) {
                                if (cx.style == UiStyle.MATERIAL3) cx.onAccentContainer else cx.bg
                            } else cx.textPrimary
                        )
                    }
                }
            }
        }

        items(filtered, key = { it.id }) { entry ->
            TemplateCard(entry = entry, refreshKey = refreshKey, onClick = { onSelectTemplate(entry) })
        }
    }
}

@Composable
private fun TemplateDetailPanel(
    entry: Templates.Entry,
    refreshKey: Int,
    onPin: (SizeDef) -> Unit,
    onEdit: () -> Unit,
    onShare: () -> Unit,
    onExport: () -> Unit,
    onDelete: (() -> Unit)?,
    onClose: () -> Unit
) {
    val cx = LocalCxColors.current
    var chosenSize by remember {
        mutableStateOf(Sizes.all.firstOrNull { it.label == entry.spec.recommendedSize } ?: Sizes.all[3])
    }

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Column(Modifier.weight(1f)) {
                Text(entry.spec.name, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = cx.textPrimary)
                Text("${entry.spec.category} · ${chosenSize.label}", fontSize = 13.sp, color = cx.textSecondary)
            }
            IconButton(onClick = onClose) {
                Icon(Icons.Default.Close, "Close", tint = cx.textSecondary)
            }
        }

        Box(
            Modifier
                .fillMaxWidth()
                .height(210.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(cx.elevated.copy(alpha = 0.55f))
                .padding(14.dp),
            contentAlignment = Alignment.Center
        ) {
            val sizeFraction = when (chosenSize.label) {
                "2×1" -> 0.64f
                "2×2" -> 0.72f
                "4×1" -> 0.96f
                "4×2" -> 0.94f
                else -> 0.98f
            }
            WidgetPreviewStage(
                spec = entry.spec,
                aspectRatio = aspectRatioForSizeLabel(chosenSize.label),
                refreshKey = refreshKey,
                modifier = Modifier.fillMaxSize(sizeFraction)
            )
        }

        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Sizes.all.forEach { s ->
                SizePillCard(s, selected = chosenSize == s) { chosenSize = s }
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Button(
                onClick = { onPin(chosenSize) },
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(cx.pillRadius),
                colors = ButtonDefaults.buttonColors(containerColor = cx.accent, contentColor = cx.onAccent),
                contentPadding = PaddingValues(vertical = 12.dp)
            ) {
                Text("Add ${chosenSize.label} Widget", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            }
            FilledTonalIconButton(onClick = onEdit) { Icon(Icons.Default.Edit, "Edit") }
            FilledTonalIconButton(onClick = onShare) { Icon(Icons.Default.Share, "Share") }
            FilledTonalIconButton(onClick = onExport) { Icon(Icons.Default.Download, "Export") }
            if (onDelete != null) {
                FilledTonalIconButton(onClick = onDelete) { Icon(Icons.Default.DeleteOutline, "Delete", tint = cx.destructive) }
            }
        }
    }
}

@Composable
private fun MyWidgetsScreen(
    refreshKey: Int,
    isTablet: Boolean,
    onRefreshAll: () -> Unit,
    onPinSize: (SizeDef) -> Unit,
    onBrowseGallery: () -> Unit,
    onCustomizeData: (Int) -> Unit,
    onEditTemplate: (Templates.Entry) -> Unit
) {
    val ctx = LocalContext.current
    val cx = LocalCxColors.current
    val active = remember(refreshKey) { WidgetUpdater.activeWidgets(ctx) }
    val cardShape = RoundedCornerShape(cx.cardRadius)

    LazyColumn(
        contentPadding = PaddingValues(horizontal = if (isTablet) 28.dp else 16.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Widgets", fontSize = 28.sp, fontWeight = FontWeight.Bold, color = cx.textPrimary)
                FilledTonalButton(onClick = onRefreshAll, shape = RoundedCornerShape(cx.pillRadius)) {
                    Icon(Icons.Default.Refresh, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Refresh")
                }
            }
        }

        item {
            Text("Add Size", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = cx.textSecondary)
            Spacer(Modifier.height(8.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Sizes.all.forEach { s -> SizePillCard(s) { onPinSize(s) } }
            }
        }

        if (active.isEmpty()) {
            item {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(cardShape)
                        .background(cx.card)
                        .then(if (cx.cardBorderWidth > 0.dp) Modifier.border(cx.cardBorderWidth, cx.hairline, cardShape) else Modifier)
                        .padding(28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("No active widgets on your home screen yet.", color = cx.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                    Text(
                        "Pick any design from Gallery to pin it directly, or long-press your home screen → Widgets → ComponentX.",
                        color = cx.textSecondary,
                        fontSize = 13.sp
                    )
                    Spacer(Modifier.height(4.dp))
                    Button(
                        onClick = onBrowseGallery,
                        shape = RoundedCornerShape(cx.pillRadius),
                        colors = ButtonDefaults.buttonColors(containerColor = cx.accent, contentColor = cx.onAccent)
                    ) { Text("Browse Gallery") }
                }
            }
        } else {
            item { Text("Active (${active.size})", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = cx.textSecondary) }
            items(active, key = { it.widgetId }) { info ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(cardShape)
                        .background(cx.card)
                        .then(if (cx.cardBorderWidth > 0.dp) Modifier.border(cx.cardBorderWidth, cx.hairline, cardShape) else Modifier)
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    val hasCustomData = UserData.hasWidgetOverrides(ctx, info.widgetId) || Quotes.hasWidgetOverride(ctx, info.widgetId)
                    WidgetPreviewStage(
                        spec = info.spec,
                        aspectRatio = aspectRatioForSizeLabel(info.sizeLabel),
                        refreshKey = refreshKey,
                        widgetId = info.widgetId,
                        modifier = Modifier.width(104.dp).height(56.dp)
                    )
                    Column(Modifier.weight(1f)) {
                        Text(info.spec.name, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, color = cx.textPrimary)
                        Text(
                            if (hasCustomData) "${info.sizeLabel} · ${info.spec.category} · Custom Data"
                            else "${info.sizeLabel} · ${info.spec.category}",
                            fontSize = 12.sp,
                            color = if (hasCustomData) cx.accent else cx.textSecondary
                        )
                    }
                    FilledTonalIconButton(onClick = { onCustomizeData(info.widgetId) }) {
                        Icon(Icons.Default.Tune, "Widget Data")
                    }
                    FilledTonalIconButton(onClick = { onEditTemplate(Templates.get(ctx, info.templateId)) }) {
                        Icon(Icons.Default.Edit, "Edit Design")
                    }
                }
            }
        }
    }
}
