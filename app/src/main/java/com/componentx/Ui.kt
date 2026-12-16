package com.componentx

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Unified design tokens supporting two flagship Android design systems:
 * 1. Material 3 Expressive (dynamic wallpaper Monet colors + tonal surface containers)
 * 2. Miuix Minimal (HyperOS / KernelSU Miuix + Apple HIG monochrome clarity)
 */
@Immutable
data class CxColors(
    val style: UiStyle,
    val isDark: Boolean,
    val bg: Color,
    val sidebar: Color,
    val card: Color,
    val elevated: Color,
    val hairline: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val accent: Color,
    val accentContainer: Color,
    val onAccentContainer: Color,
    val onAccent: Color,
    val destructive: Color,
    val cardRadius: Dp,
    val pillRadius: Dp,
    val cardBorderWidth: Dp
)

private val MiuixDarkColors = CxColors(
    style = UiStyle.MIUIX,
    isDark = true,
    bg = Color(0xFF000000),
    sidebar = Color(0xFF0C0C0E),
    card = Color(0xFF161618),
    elevated = Color(0xFF242428),
    hairline = Color(0x1EFFFFFF),
    textPrimary = Color(0xFFFFFFFF),
    textSecondary = Color(0xFF8E8E93),
    accent = Color(0xFF3482FF),
    accentContainer = Color(0x263482FF),
    onAccentContainer = Color(0xFF66A3FF),
    onAccent = Color.White,
    destructive = Color(0xFFFF453A),
    cardRadius = 22.dp,
    pillRadius = 14.dp,
    cardBorderWidth = 0.75.dp
)

private val MiuixLightColors = CxColors(
    style = UiStyle.MIUIX,
    isDark = false,
    bg = Color(0xFFF5F5F7),
    sidebar = Color(0xFFFFFFFF),
    card = Color(0xFFFFFFFF),
    elevated = Color(0xFFEBEBF0),
    hairline = Color(0x14000000),
    textPrimary = Color(0xFF111114),
    textSecondary = Color(0xFF6E6E73),
    accent = Color(0xFF0D74FF),
    accentContainer = Color(0x1A0D74FF),
    onAccentContainer = Color(0xFF0D74FF),
    onAccent = Color.White,
    destructive = Color(0xFFFF3B30),
    cardRadius = 22.dp,
    pillRadius = 14.dp,
    cardBorderWidth = 0.75.dp
)

private val M3ExpressiveDarkScheme = darkColorScheme(
    primary = Color(0xFFA8C7FA),
    onPrimary = Color(0xFF062E6F),
    primaryContainer = Color(0xFF0842A0),
    onPrimaryContainer = Color(0xFFD3E3FD),
    secondary = Color(0xFFC2E7FF),
    onSecondary = Color(0xFF003355),
    secondaryContainer = Color(0xFF252A34),
    onSecondaryContainer = Color(0xFFE3E7F0),
    background = Color(0xFF111318),
    onBackground = Color(0xFFE3E5EC),
    surface = Color(0xFF111318),
    onSurface = Color(0xFFE3E5EC),
    surfaceVariant = Color(0xFF252830),
    onSurfaceVariant = Color(0xFF9EA4B2),
    surfaceContainerLowest = Color(0xFF0C0E13),
    surfaceContainerLow = Color(0xFF181B22),
    surfaceContainer = Color(0xFF1D2028),
    surfaceContainerHigh = Color(0xFF262A34),
    surfaceContainerHighest = Color(0xFF303542),
    outline = Color(0xFF424754),
    outlineVariant = Color(0xFF2B303B),
    error = Color(0xFFFFB4AB)
)

private val M3ExpressiveLightScheme = lightColorScheme(
    primary = Color(0xFF1B6EF3),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD3E3FD),
    onPrimaryContainer = Color(0xFF041E49),
    secondary = Color(0xFF4F5D75),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE1E8F5),
    onSecondaryContainer = Color(0xFF151C28),
    background = Color(0xFFF7F9FC),
    onBackground = Color(0xFF181C24),
    surface = Color(0xFFF7F9FC),
    onSurface = Color(0xFF181C24),
    surfaceVariant = Color(0xFFE7ECF4),
    onSurfaceVariant = Color(0xFF565E6D),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF0F4FA),
    surfaceContainer = Color(0xFFFFFFFF),
    surfaceContainerHigh = Color(0xFFE6ECF6),
    surfaceContainerHighest = Color(0xFFDCE4F0),
    outline = Color(0xFFCBD2DE),
    outlineVariant = Color(0xFFE0E6F0),
    error = Color(0xFFBA1A1A)
)

val LocalCxColors = staticCompositionLocalOf { MiuixDarkColors }

val EditorSwatches = listOf(
    "#FFFFFF", "#000000", "#1C1C1E", "#F2F2F7", "#8E8E93",
    "#0A84FF", "#30D158", "#FF9F0A", "#FF453A", "#BF5AF2",
    "#64D2FF", "#F5C451", "#3AF2A0", "#1B1B3A", "#FAF7F0"
)

@Composable
fun ComponentXTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    uiStyle: UiStyle = UiStyle.MATERIAL3,
    content: @Composable () -> Unit
) {
    val ctx = LocalContext.current

    val m3Scheme = remember(darkTheme, uiStyle, ctx) {
        if (uiStyle == UiStyle.MATERIAL3) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                runCatching {
                    if (darkTheme) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
                }.getOrElse {
                    if (darkTheme) M3ExpressiveDarkScheme else M3ExpressiveLightScheme
                }
            } else {
                if (darkTheme) M3ExpressiveDarkScheme else M3ExpressiveLightScheme
            }
        } else {
            val m = if (darkTheme) MiuixDarkColors else MiuixLightColors
            if (darkTheme) {
                darkColorScheme(
                    primary = m.accent,
                    onPrimary = Color.White,
                    primaryContainer = m.accentContainer,
                    onPrimaryContainer = m.onAccentContainer,
                    background = m.bg,
                    surface = m.card,
                    surfaceVariant = m.elevated,
                    secondaryContainer = m.elevated,
                    onSecondaryContainer = m.textPrimary,
                    onBackground = m.textPrimary,
                    onSurface = m.textPrimary,
                    onSurfaceVariant = m.textSecondary,
                    outline = m.hairline
                )
            } else {
                lightColorScheme(
                    primary = m.accent,
                    onPrimary = Color.White,
                    primaryContainer = m.accentContainer,
                    onPrimaryContainer = m.onAccentContainer,
                    background = m.bg,
                    surface = m.card,
                    surfaceVariant = m.elevated,
                    secondaryContainer = m.elevated,
                    onSecondaryContainer = m.textPrimary,
                    onBackground = m.textPrimary,
                    onSurface = m.textPrimary,
                    onSurfaceVariant = m.textSecondary,
                    outline = m.hairline
                )
            }
        }
    }

    val cx = remember(m3Scheme, darkTheme, uiStyle) {
        if (uiStyle == UiStyle.MIUIX) {
            if (darkTheme) MiuixDarkColors else MiuixLightColors
        } else {
            CxColors(
                style = UiStyle.MATERIAL3,
                isDark = darkTheme,
                bg = m3Scheme.background,
                sidebar = m3Scheme.surfaceContainerLow,
                card = if (darkTheme) m3Scheme.surfaceContainer else m3Scheme.surfaceContainerLowest,
                elevated = m3Scheme.surfaceContainerHigh,
                hairline = m3Scheme.outlineVariant.copy(alpha = if (darkTheme) 0.55f else 0.7f),
                textPrimary = m3Scheme.onSurface,
                textSecondary = m3Scheme.onSurfaceVariant,
                accent = m3Scheme.primary,
                accentContainer = m3Scheme.primaryContainer,
                onAccentContainer = m3Scheme.onPrimaryContainer,
                onAccent = m3Scheme.onPrimary,
                destructive = m3Scheme.error,
                cardRadius = 24.dp,
                pillRadius = 22.dp,
                cardBorderWidth = 0.dp
            )
        }
    }

    CompositionLocalProvider(LocalCxColors provides cx) {
        MaterialTheme(colorScheme = m3Scheme) {
            Surface(color = cx.bg, contentColor = cx.textPrimary, content = content)
        }
    }
}

/**
 * Unstretched, native-vector widget preview stage.
 * Uses real Jetpack Compose code (WidgetComposable) with exact aspect-ratio preservation
 * and zero mismatched outer clipping so rounded corners and borders stay mathematically clean.
 */
@Composable
fun WidgetPreviewStage(
    spec: WidgetSpec,
    aspectRatio: Float,
    refreshKey: Int = 0,
    modifier: Modifier = Modifier,
    widgetId: Int? = null
) {
    BoxWithConstraints(
        modifier = modifier,
        contentAlignment = Alignment.Center
    ) {
        val containerRatio = if (maxHeight.value > 0f) maxWidth.value / maxHeight.value else aspectRatio
        val matchHeight = containerRatio > aspectRatio
        WidgetComposable(
            spec = spec,
            refreshKey = refreshKey,
            widgetId = widgetId,
            modifier = Modifier
                .then(if (matchHeight) Modifier.fillMaxHeight() else Modifier.fillMaxWidth())
                .aspectRatio(aspectRatio, matchHeightConstraintsFirst = matchHeight)
        )
    }
}

@Composable
fun TemplateCard(
    entry: Templates.Entry,
    refreshKey: Int = 0,
    onClick: () -> Unit
) {
    val cx = LocalCxColors.current
    val shape = RoundedCornerShape(cx.cardRadius)
    val cardMod = if (cx.cardBorderWidth > 0.dp) {
        Modifier
            .clip(shape)
            .background(cx.card)
            .border(cx.cardBorderWidth, cx.hairline, shape)
    } else {
        Modifier
            .clip(shape)
            .background(cx.card)
    }

    // Preserve each template's native recommended aspect ratio without stretching!
    val nativeRatio = remember(entry.spec.recommendedSize) {
        aspectRatioForSizeLabel(entry.spec.recommendedSize)
    }

    Column(
        cardMod
            .clickable(onClick = onClick)
            .padding(if (cx.style == UiStyle.MATERIAL3) 12.dp else 10.dp)
    ) {
        WidgetPreviewStage(
            spec = entry.spec,
            aspectRatio = nativeRatio,
            refreshKey = refreshKey,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f)
        )
        Spacer(Modifier.height(10.dp))
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = entry.spec.name,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = cx.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = entry.spec.category,
                fontSize = 12.sp,
                color = cx.textSecondary
            )
        }
    }
}

@Composable
fun SizePillCard(
    def: SizeDef,
    selected: Boolean = false,
    onClick: () -> Unit
) {
    val cx = LocalCxColors.current
    val shape = RoundedCornerShape(if (cx.style == UiStyle.MATERIAL3) 18.dp else 14.dp)
    Column(
        Modifier
            .clip(shape)
            .background(if (selected) cx.accentContainer else cx.elevated)
            .border(
                width = if (selected) 1.5.dp else cx.cardBorderWidth,
                color = if (selected) cx.accent else cx.hairline,
                shape = shape
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(Modifier.height(42.dp), contentAlignment = Alignment.Center) {
            Box(
                Modifier
                    .size(width = (def.cols * 9).dp, height = (def.rows * 9).dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(if (selected) cx.accent else cx.textSecondary.copy(alpha = 0.72f))
            )
        }
        Spacer(Modifier.height(4.dp))
        Text(
            def.label,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (selected) cx.onAccentContainer else cx.textPrimary
        )
    }
}

@Composable
fun SegmentedControl(
    items: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val cx = LocalCxColors.current
    val outerRadius = if (cx.style == UiStyle.MATERIAL3) 20.dp else 12.dp
    val innerRadius = if (cx.style == UiStyle.MATERIAL3) 17.dp else 9.dp
    Row(
        modifier
            .clip(RoundedCornerShape(outerRadius))
            .background(cx.elevated)
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        items.forEachIndexed { idx, label ->
            val sel = idx == selectedIndex
            Box(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(innerRadius))
                    .background(
                        if (sel) {
                            if (cx.style == UiStyle.MATERIAL3) cx.accentContainer else cx.card
                        } else Color.Transparent
                    )
                    .clickable { onSelect(idx) }
                    .padding(vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    label,
                    fontSize = 13.sp,
                    fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (sel) {
                        if (cx.style == UiStyle.MATERIAL3) cx.onAccentContainer else cx.textPrimary
                    } else cx.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun ColorSwatchRow(
    selectedHex: String,
    colors: List<String> = EditorSwatches,
    dotSize: Dp = 26.dp,
    onSelect: (String) -> Unit
) {
    val cx = LocalCxColors.current
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        colors.forEach { hex ->
            val parsed = runCatching { Color(android.graphics.Color.parseColor(hex)) }.getOrDefault(Color.White)
            val isSel = selectedHex.equals(hex, ignoreCase = true)
            Box(
                Modifier
                    .size(dotSize)
                    .clip(CircleShape)
                    .background(parsed)
                    .border(
                        width = if (isSel) 2.5.dp else 1.dp,
                        color = if (isSel) cx.accent else cx.hairline,
                        shape = CircleShape
                    )
                    .clickable { onSelect(hex) }
            )
        }
    }
}
