package com.componentx

import kotlinx.serialization.Serializable

/**
 * Declarative JSON widget specification (pure data — zero code execution).
 * Supports .cxwidget (native ComponentX), .cwidget, .qwidget, and .json formats interchangeably.
 * v3 adds: background opacity, SDF Optical Liquid Glass (refraction, RGB dispersion, frost blur,
 * directional Fresnel rim, iOS 27 dark-edge bevel), expressive shapes, dot-matrix grids, and sparklines.
 */
@Serializable
data class WidgetSpec(
    val version: Int = 2,
    val name: String,
    val category: String = "Minimal",
    val author: String = "ComponentX",
    val description: String = "",
    val tap: String = "open_app",
    val tapLeft: String = "",
    val tapRight: String = "",
    val recommendedSize: String = "4×2",
    val materialYou: Boolean = false,
    val bg: Background = Background(),
    val layers: List<Layer> = emptyList()
)

@Serializable
data class Background(
    val colors: List<String> = listOf("#1C1C1E", "#121214"),
    val angle: Int = 315,
    val radius: Float = 0.16f,
    val opacity: Float = 1f,                // 0f = transparent floating widget, 0.55f = frosted glass, 1f = solid
    val glass: Boolean = false,             // Enable SDF Optical Liquid Glass engine
    val glassBlur: Float = 0.45f,           // 0f..1f frosted StackBlur intensity on background/photo
    val glassRefraction: Float = 0.55f,     // 0f..1f SDF curved-bezel Snell's-law refraction depth
    val glassDispersion: Float = 0.35f,     // 0f..1f RGB chromatic aberration & prismatic rim dispersion
    val glassGlareAngle: Int = 315,         // 0..360 directional Fresnel light & caustic angle in degrees
    val glassDarkEdge: Float = 0.40f,       // 0f..1f iOS 27 dark-edge inner contrast bevel
    val shape: String = "rounded",          // rounded | squircle | pill | circle | arch | clover | flower | scallop
    val stroke: String = "",
    val strokeWidth: Float = 2f,
    val imageUri: String = "",
    val imageOverlay: String = ""
)

@Serializable
data class Layer(
    val id: String = "",
    val type: String = "text",              // text | rect | circle | progress | ring | clock | image | icon | dots | sparkline
    val x: Float = 0f,
    val y: Float = 0f,
    val w: Float = 1f,
    val h: Float = 1f,
    val text: String = "",
    val color: String = "#FFFFFF",
    val stroke: String = "",
    val strokeWidth: Float = 2f,
    val size: Float = 0.2f,
    val font: String = "sans",              // sans | light | serif | mono | condensed
    val bold: Boolean = false,
    val italic: Boolean = false,
    val uppercase: Boolean = false,
    val align: String = "start",            // start | center | end
    val valign: String = "top",             // top | center | bottom
    val maxLines: Int = 6,
    val spacing: Float = 1.1f,
    val radius: Float = 0.5f,
    val value: String = "",
    val track: String = "#33FFFFFF",
    val alpha: Float = 1f,
    val shadow: Boolean = false,
    val iconName: String = "sparkle",
    val imageUri: String = "",
    val cols: Int = 12,                     // for dots (dot-matrix grid)
    val rows: Int = 3,                      // for dots (dot-matrix grid)
    val visible: Boolean = true
)
