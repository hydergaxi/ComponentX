package com.componentx

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog

@Composable
fun SettingsScreen(
    uiStyle: UiStyle,
    themeMode: ThemeMode,
    onSelectUiStyle: (UiStyle) -> Unit,
    onSelectThemeMode: (ThemeMode) -> Unit,
    onImportClick: () -> Unit,
    onRefreshAll: () -> Unit
) {
    val ctx = LocalContext.current
    val cx = LocalCxColors.current
    var refreshMin by remember { mutableStateOf(UserData.refreshMinutes(ctx)) }
    var showAboutDialog by remember { mutableStateOf(false) }
    var showAiDialog by remember { mutableStateOf(false) }
    var aiTick by remember { mutableStateOf(0) }
    val hasCustomAi = remember(aiTick) { UserData.aiBaseUrl(ctx).isNotBlank() }

    val batteryUnrestricted = remember(ctx) {
        runCatching {
            val pm = ctx.getSystemService(Context.POWER_SERVICE) as PowerManager
            pm.isIgnoringBatteryOptimizations(ctx.packageName)
        }.getOrDefault(false)
    }
    val calGranted = remember(ctx) {
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED
    }
    val stepsGranted = remember(ctx) { StepTracker.hasPermission(ctx) }
    val locGranted = remember(ctx) { WeatherFetcher.hasLocationPermission(ctx) }

    val appearanceCard: @Composable () -> Unit = {
        SettingsSectionCard("Appearance") {
            Text("Design System", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = cx.textSecondary)
            SegmentedControl(
                items = listOf("Material 3", "Miuix"),
                selectedIndex = if (uiStyle == UiStyle.MATERIAL3) 0 else 1,
                onSelect = { idx -> onSelectUiStyle(if (idx == 0) UiStyle.MATERIAL3 else UiStyle.MIUIX) },
                modifier = Modifier.fillMaxWidth()
            )
            Text(
                if (uiStyle == UiStyle.MATERIAL3)
                    "Follows your Android wallpaper colors."
                else
                    "High-contrast minimal surfaces with crisp borders.",
                fontSize = 12.sp,
                color = cx.textSecondary
            )

            HorizontalDivider(color = cx.hairline)

            Text("Theme", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = cx.textSecondary)
            SegmentedControl(
                items = listOf("System", "Dark", "Light"),
                selectedIndex = when (themeMode) {
                    ThemeMode.SYSTEM -> 0
                    ThemeMode.DARK -> 1
                    ThemeMode.LIGHT -> 2
                },
                onSelect = { idx ->
                    onSelectThemeMode(
                        when (idx) {
                            1 -> ThemeMode.DARK
                            2 -> ThemeMode.LIGHT
                            else -> ThemeMode.SYSTEM
                        }
                    )
                },
                modifier = Modifier.fillMaxWidth()
            )
        }
    }

    val engineCard: @Composable () -> Unit = {
        SettingsSectionCard("Widget Engine") {
            Text("Background Refresh Interval", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = cx.textSecondary)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(15L to "15m", 30L to "30m", 60L to "1h", 180L to "3h").forEach { (m, lbl) ->
                    val sel = refreshMin == m
                    FilterChip(
                        selected = sel,
                        onClick = {
                            refreshMin = m
                            UserData.setRefreshMinutes(ctx, m)
                            Scheduler.ensure(ctx, replace = true)
                            Toast.makeText(ctx, "Auto-refresh set to $lbl", Toast.LENGTH_SHORT).show()
                        },
                        label = { Text(lbl, fontSize = 12.sp, maxLines = 1, softWrap = false) }
                    )
                }
            }
            HorizontalDivider(color = cx.hairline)
            SettingsActionRow(
                icon = Icons.Default.Refresh,
                title = "Refresh All Widgets",
                subtitle = "Update every placed widget now",
                onClick = onRefreshAll
            )
            HorizontalDivider(color = cx.hairline)
            SettingsActionRow(
                icon = Icons.Default.BatteryChargingFull,
                title = "Background Battery",
                subtitle = if (batteryUnrestricted) "Unrestricted background updates" else "Allow unrestricted background updates",
                onClick = {
                    runCatching {
                        ctx.startActivity(
                            Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                    }.onFailure {
                        Toast.makeText(ctx, "Open Android Battery settings for ComponentX", Toast.LENGTH_SHORT).show()
                    }
                }
            )
            HorizontalDivider(color = cx.hairline)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                PermissionStatusPill("Calendar", calGranted, Modifier.weight(1f))
                PermissionStatusPill("Steps", stepsGranted, Modifier.weight(1f))
                PermissionStatusPill("GPS", locGranted, Modifier.weight(1f))
                PermissionStatusPill("Battery", batteryUnrestricted, Modifier.weight(1f))
            }
        }
    }

    val backupCard: @Composable () -> Unit = {
        SettingsSectionCard("Library & AI") {
            SettingsActionRow(
                icon = Icons.Default.FileOpen,
                title = "Import Widget File",
                subtitle = "Import a .cxwidget or .json file",
                onClick = onImportClick
            )
            HorizontalDivider(color = cx.hairline)
            SettingsActionRow(
                icon = Icons.Default.AutoAwesome,
                title = "AI Widget Builder",
                subtitle = if (hasCustomAi) "Custom API key active" else "Built-in AI · Tap to use your own key",
                onClick = { showAiDialog = true }
            )
        }
    }

    val aboutCard: @Composable () -> Unit = {
        SettingsSectionCard("About") {
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { showAboutDialog = true }
                    .padding(vertical = 4.dp, horizontal = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    ComponentXAppIcon(size = 42.dp, cornerRadius = 12.dp)
                    Column(Modifier.weight(1f)) {
                        Text("ComponentX", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = cx.textPrimary)
                        Text(
                            "Custom Android home screen widgets",
                            fontSize = 12.sp,
                            color = cx.textSecondary
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                Box(
                    Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(cx.accentContainer)
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Text(
                        "v1.0.0",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = cx.onAccentContainer,
                        maxLines = 1,
                        softWrap = false
                    )
                }
                Spacer(Modifier.width(4.dp))
                Icon(Icons.Default.ChevronRight, null, tint = cx.textSecondary, modifier = Modifier.size(18.dp))
            }
        }
    }


    if (showAiDialog) {
        ByokAiDialog(onDismiss = { showAiDialog = false; aiTick++ })
    }

    if (showAboutDialog) {
        val activeCount = remember { WidgetUpdater.activeWidgets(ctx).size }
        val templateCount = remember { Templates.all(ctx).size }
        Dialog(onDismissRequest = { showAboutDialog = false }) {
            val shape = RoundedCornerShape(24.dp)
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(shape)
                    .background(cx.card)
                    .border(1.dp, cx.hairline, shape)
                    .padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    ComponentXAppIcon(size = 54.dp, cornerRadius = 15.dp)
                    Column(Modifier.weight(1f)) {
                        Text("ComponentX", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = cx.textPrimary)
                        Text("Version 1.0.0 · Build 1", fontSize = 12.sp, color = cx.accent, fontWeight = FontWeight.SemiBold)
                    }
                }

                Text(
                    "Create, customize, and manage home screen widgets on Android.",
                    fontSize = 13.sp,
                    color = cx.textSecondary,
                    lineHeight = 19.sp
                )

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AboutStatTile("$templateCount", "Templates", Modifier.weight(1f))
                    AboutStatTile("24", "Layer Types", Modifier.weight(1f))
                    AboutStatTile("$activeCount", "Active", Modifier.weight(1f))
                }

                HorizontalDivider(color = cx.hairline)

                AboutDetailRow("Developer", "Hyder Gaxi")
                AboutLinkRow("Website", "hydergaxi.in") {
                    runCatching {
                        ctx.startActivity(
                            Intent(Intent.ACTION_VIEW, Uri.parse("https://hydergaxi.in"))
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                    }
                }
                AboutDetailRow("Format", ".cxwidget")
                AboutDetailRow("Built with", "Kotlin & Jetpack Compose")
                AboutDetailRow("Privacy", "On-device only, no tracking")

                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            val diag = "ComponentX v1.0.0 (Build 1) · Android ${Build.VERSION.RELEASE} · ${Build.MODEL} · $activeCount active widgets · $templateCount templates"
                            val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("ComponentX Diagnostics", diag))
                            Toast.makeText(ctx, "Diagnostics copied", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(cx.pillRadius)
                    ) { Text("Copy Info", fontSize = 13.sp, maxLines = 1) }

                    Button(
                        onClick = { showAboutDialog = false },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(cx.pillRadius),
                        colors = ButtonDefaults.buttonColors(containerColor = cx.accent, contentColor = cx.onAccent)
                    ) { Text("Done", fontSize = 13.sp, fontWeight = FontWeight.SemiBold) }
                }
            }
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val isWide = maxWidth >= 760.dp
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = if (isWide) 28.dp else 16.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text("Settings", fontSize = 28.sp, fontWeight = FontWeight.Bold, color = cx.textPrimary)

            if (isWide) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        appearanceCard()
                        backupCard()
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        engineCard()
                        aboutCard()
                    }
                }
            } else {
                appearanceCard()
                engineCard()
                backupCard()
                aboutCard()
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun AboutStatTile(value: String, label: String, modifier: Modifier = Modifier) {
    val cx = LocalCxColors.current
    Column(
        modifier
            .clip(RoundedCornerShape(14.dp))
            .background(cx.elevated)
            .padding(vertical = 10.dp, horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(value, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = cx.textPrimary)
        Text(label, fontSize = 11.sp, color = cx.textSecondary, maxLines = 1)
    }
}

@Composable
private fun AboutDetailRow(label: String, value: String) {
    val cx = LocalCxColors.current
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
        Text(label, fontSize = 12.sp, color = cx.textSecondary, modifier = Modifier.width(96.dp))
        Text(value, fontSize = 12.sp, color = cx.textPrimary, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun AboutLinkRow(label: String, value: String, onClick: () -> Unit) {
    val cx = LocalCxColors.current
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(label, fontSize = 12.sp, color = cx.textSecondary, modifier = Modifier.width(96.dp))
        Text(
            value,
            fontSize = 12.sp,
            color = cx.accent,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(6.dp))
                .clickable(onClick = onClick)
        )
    }
}

@Composable
private fun SettingsSectionCard(title: String, content: @Composable ColumnScope.() -> Unit) {
    val cx = LocalCxColors.current
    val shape = RoundedCornerShape(cx.cardRadius)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(cx.card)
            .then(if (cx.cardBorderWidth > 0.dp) Modifier.border(cx.cardBorderWidth, cx.hairline, shape) else Modifier)
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(title, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = cx.textPrimary)
        content()
    }
}

@Composable
private fun SettingsActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    val cx = LocalCxColors.current
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(cx.elevated),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, null, tint = cx.accent, modifier = Modifier.size(20.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = cx.textPrimary)
            Text(subtitle, fontSize = 12.sp, color = cx.textSecondary)
        }
        Icon(Icons.Default.ChevronRight, null, tint = cx.textSecondary, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun PermissionStatusPill(label: String, active: Boolean, modifier: Modifier = Modifier) {
    val cx = LocalCxColors.current
    Row(
        modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (active) cx.accentContainer else cx.elevated)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(
            if (active) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
            null,
            tint = if (active) cx.accent else cx.textSecondary,
            modifier = Modifier.size(12.dp)
        )
        Text(
            label,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            color = if (active) cx.onAccentContainer else cx.textSecondary,
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
private fun ComponentXAppIcon(size: androidx.compose.ui.unit.Dp, cornerRadius: androidx.compose.ui.unit.Dp) {
    val shape = RoundedCornerShape(cornerRadius)
    Box(
        Modifier
            .size(size)
            .clip(shape)
            .background(Color(0xFF0B1120)),
        contentAlignment = Alignment.Center
    ) {
        Image(
            painter = painterResource(R.drawable.ic_launcher_bg),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize().scale(1.45f)
        )
        Image(
            painter = painterResource(R.drawable.ic_launcher_fg),
            contentDescription = "ComponentX Icon",
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize().scale(1.45f)
        )
    }
}

@Composable
internal fun ByokAiDialog(onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val cx = LocalCxColors.current
    var baseUrl by remember { mutableStateOf(UserData.aiBaseUrl(ctx)) }
    var model by remember { mutableStateOf(UserData.aiModel(ctx)) }
    var apiKey by remember { mutableStateOf(UserData.aiApiKey(ctx)) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = cx.card,
        title = {
            Text("Custom AI Provider (BYOK)", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = cx.textPrimary)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Optional. Leave blank to use built-in AI, or add any OpenAI-compatible endpoint and API key.",
                    fontSize = 12.sp,
                    color = cx.textSecondary
                )
                OutlinedTextField(
                    value = baseUrl,
                    onValueChange = { baseUrl = it },
                    label = { Text("Base URL") },
                    placeholder = { Text("https://api.openai.com/v1") },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    singleLine = true
                )
                OutlinedTextField(
                    value = model,
                    onValueChange = { model = it },
                    label = { Text("Model ID") },
                    placeholder = { Text("e.g., gpt-4o-mini") },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    singleLine = true
                )
                OutlinedTextField(
                    value = apiKey,
                    onValueChange = { apiKey = it },
                    label = { Text("API Key") },
                    placeholder = { Text("sk-...") },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    singleLine = true
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    UserData.saveAiConfig(ctx, baseUrl, model, apiKey)
                    onDismiss()
                    Toast.makeText(
                        ctx,
                        if (baseUrl.isBlank()) "Using built-in AI" else "Custom AI saved",
                        Toast.LENGTH_SHORT
                    ).show()
                },
                shape = RoundedCornerShape(cx.pillRadius),
                colors = ButtonDefaults.buttonColors(containerColor = cx.accent, contentColor = cx.onAccent)
            ) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = {
                UserData.saveAiConfig(ctx, "", "", "")
                onDismiss()
                Toast.makeText(ctx, "Reset to built-in AI", Toast.LENGTH_SHORT).show()
            }) { Text("Use Default") }
        }
    )
}
