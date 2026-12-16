package com.componentx

/**
 * Instant, 100% local Prompt-to-Widget synthesizer (inspired by Claude Widgets Beta,
 * with zero API limits, zero subscription, and instant editable Studio output).
 */
object PromptGenerator {

    fun generate(rawPrompt: String): WidgetSpec {
        val p = rawPrompt.trim().lowercase()
        val size = when {
            "4x4" in p || "4×4" in p || "large" in p || "dashboard" in p || "desktop" in p -> "4×4"
            "2x2" in p || "2×2" in p || "square" in p || "petal" in p || "scallop" in p -> "2×2"
            "2x1" in p || "2×1" in p || "mini" in p || "compact" in p -> "2×1"
            "4x1" in p || "4×1" in p || "pill" in p || "bar" in p && "clock" !in p -> "4×1"
            else -> "4×2"
        }

        val isGlass = "glass" in p || "frost" in p || "liquid" in p || "ios" in p || "apple" in p
        val isTransparent = "transparent" in p || "clear" in p || "floating" in p
        val isNothing = "nothing" in p || "dot" in p || "matrix" in p
        val isMaterialYou = "material" in p || "wallpaper" in p || "dynamic" in p || "pixel" in p || "expressive" in p
        val isLight = "light" in p || "white" in p || "paper" in p || "minimal light" in p || "swiss" in p
        val isNeon = "neon" in p || "cyber" in p || "synth" in p || "vapor" in p
        val isStandby = "standby" in p || "night" in p || "amber" in p || "oled" in p

        val shape = when {
            "scallop" in p || "petal" in p || "flower" in p -> "scallop"
            "pill" in p || size == "4×1" -> "pill"
            "squircle" in p || isGlass -> "squircle"
            else -> "rounded"
        }

        val bg = when {
            isTransparent -> Background(
                colors = listOf("#000000", "#000000"),
                opacity = 0f,
                radius = 0.16f,
                shape = shape,
                stroke = ""
            )
            isMaterialYou -> Background(
                colors = listOf("@dynamic_bg", "@dynamic_bg2"),
                angle = 315,
                radius = if (shape == "pill") 0.48f else 0.22f,
                opacity = 1f,
                shape = shape,
                stroke = "@dynamic_stroke",
                strokeWidth = 1.5f
            )
            isGlass -> Background(
                colors = listOf("#CC1E2634", "#AA141A24"),
                angle = 315,
                radius = 0.22f,
                opacity = 0.72f,
                glass = true,
                shape = shape,
                stroke = "#55FFFFFF",
                strokeWidth = 1.5f
            )
            isNothing -> Background(
                colors = listOf("#0E0E10", "#08080A"),
                angle = 315,
                radius = 0.20f,
                opacity = 1f,
                shape = shape,
                stroke = "#2AFFFFFF",
                strokeWidth = 1.2f
            )
            isStandby -> Background(
                colors = listOf("#080404", "#000000"),
                angle = 315,
                radius = 0.20f,
                opacity = 1f,
                shape = shape,
                stroke = "#33FF453A",
                strokeWidth = 1.2f
            )
            isLight -> Background(
                colors = listOf("#FAF9F6", "#F0EFEA"),
                angle = 315,
                radius = 0.18f,
                opacity = 1f,
                shape = shape,
                stroke = "#18000000",
                strokeWidth = 1.2f
            )
            isNeon -> Background(
                colors = listOf("#150A2A", "#09182D"),
                angle = 315,
                radius = 0.18f,
                opacity = 1f,
                shape = shape,
                stroke = "#6600F5D4",
                strokeWidth = 1.5f
            )
            else -> Background(
                colors = listOf("#1A1C22", "#111318"),
                angle = 315,
                radius = 0.18f,
                opacity = 1f,
                shape = shape,
                stroke = "#24FFFFFF",
                strokeWidth = 1.2f
            )
        }

        val textPrimary = when {
            isMaterialYou -> "@dynamic_text"
            isLight -> "#111114"
            isStandby -> "#FF6B57"
            else -> "#FFFFFF"
        }
        val textMuted = when {
            isMaterialYou -> "@dynamic_muted"
            isLight -> "#6E6E73"
            isStandby -> "#AAFF6B57"
            else -> "#A0A8B8"
        }
        val accent = when {
            isMaterialYou -> "@dynamic_accent"
            isNothing -> "#FF3B30"
            isNeon -> "#00F5D4"
            isStandby -> "#FF9F0A"
            isLight -> "#0A84FF"
            else -> "#38BDF8"
        }
        val track = if (isLight) "#1E000000" else "#28FFFFFF"

        val title = rawPrompt.trim().take(24).ifBlank { "Custom Design" }
            .replaceFirstChar { it.uppercase() }

        val layers = mutableListOf<Layer>()
        var tap = "open_app"
        var tapLeft = ""
        var tapRight = ""

        when {
            "quote" in p || "stoic" in p -> {
                tapLeft = "prev_quote"
                tapRight = "next_quote"
                layers += Layer(id = "q_ic", type = "icon", iconName = "quote", x = 0.07f, y = 0.12f, w = 0.08f, h = 0.16f, color = accent)
                layers += Layer(id = "q_txt", type = "text", text = "{quote}", x = 0.07f, y = 0.28f, w = 0.86f, h = 0.44f, color = textPrimary, size = 0.14f, font = "serif", italic = true, maxLines = 4, spacing = 1.15f, valign = "center")
                layers += Layer(id = "q_auth", type = "text", text = "— {author}", x = 0.07f, y = 0.76f, w = 0.86f, h = 0.14f, color = textMuted, size = 0.09f, font = "sans", maxLines = 1, valign = "center")
            }
            "habit" in p || "streak" in p -> {
                tap = "increment_habit"
                layers += Layer(id = "h_ic", type = "icon", iconName = "flame", x = 0.07f, y = 0.12f, w = 0.10f, h = 0.22f, color = accent)
                layers += Layer(id = "h_name", type = "text", text = "{habit_name}", x = 0.19f, y = 0.13f, w = 0.50f, h = 0.20f, color = textPrimary, size = 0.14f, bold = true, valign = "center", maxLines = 1)
                layers += Layer(id = "h_val", type = "text", text = "{habit_streak_label}", x = 0.07f, y = 0.38f, w = 0.58f, h = 0.22f, color = accent, size = 0.14f, font = "mono", bold = true, valign = "center", maxLines = 1)
                layers += Layer(id = "h_goal", type = "text", text = "{habit_goal}", x = 0.68f, y = 0.38f, w = 0.25f, h = 0.22f, color = textMuted, size = 0.10f, font = "mono", align = "end", valign = "center", maxLines = 1)
                if (isNothing) {
                    layers += Layer(id = "h_dots", type = "dots", value = "habit_progress", x = 0.07f, y = 0.66f, w = 0.86f, h = 0.24f, color = accent, track = track, cols = 15, rows = 2)
                } else {
                    layers += Layer(id = "h_bar", type = "progress", value = "habit_progress", x = 0.07f, y = 0.72f, w = 0.86f, h = 0.11f, color = accent, track = track)
                }
            }
            "todo" in p || "checklist" in p || "task" in p -> {
                tap = "toggle_todo"
                layers += Layer(id = "td_h", type = "text", text = "FOCUS LIST", x = 0.07f, y = 0.10f, w = 0.55f, h = 0.14f, color = accent, size = 0.09f, font = "mono", bold = true, maxLines = 1)
                layers += Layer(id = "td_s", type = "text", text = "{todo_summary}", x = 0.62f, y = 0.10f, w = 0.31f, h = 0.14f, color = textMuted, size = 0.085f, font = "mono", align = "end", maxLines = 1)
                layers += Layer(id = "td_1", type = "text", text = "{todo_1}", x = 0.07f, y = 0.28f, w = 0.86f, h = 0.15f, color = textPrimary, size = 0.11f, maxLines = 1, valign = "center")
                layers += Layer(id = "td_2", type = "text", text = "{todo_2}", x = 0.07f, y = 0.45f, w = 0.86f, h = 0.15f, color = textPrimary, size = 0.11f, maxLines = 1, valign = "center")
                layers += Layer(id = "td_3", type = "text", text = "{todo_3}", x = 0.07f, y = 0.62f, w = 0.86f, h = 0.15f, color = textMuted, size = 0.11f, maxLines = 1, valign = "center")
                layers += Layer(id = "td_bar", type = "progress", value = "todo_progress", x = 0.07f, y = 0.82f, w = 0.86f, h = 0.08f, color = accent, track = track)
            }
            "weather" in p -> {
                layers += Layer(id = "w_city", type = "text", text = "{weather_city} · {weather_cond}", x = 0.07f, y = 0.12f, w = 0.58f, h = 0.16f, color = textMuted, size = 0.10f, maxLines = 1)
                layers += Layer(id = "w_ic", type = "icon", iconName = "sun", x = 0.76f, y = 0.14f, w = 0.16f, h = 0.32f, color = accent)
                layers += Layer(id = "w_temp", type = "text", text = "{weather_temp}", x = 0.07f, y = 0.32f, w = 0.55f, h = 0.44f, color = textPrimary, size = 0.38f, font = "light", valign = "center", maxLines = 1)
                layers += Layer(id = "w_time", type = "text", text = "{time}  ·  {date}", x = 0.07f, y = 0.78f, w = 0.86f, h = 0.14f, color = textMuted, size = 0.095f, font = "mono", maxLines = 1)
            }
            "battery" in p && "clock" !in p && "time" !in p -> {
                layers += Layer(id = "b_ring", type = "ring", value = "battery", x = 0.08f, y = 0.16f, w = 0.34f, h = 0.68f, color = accent, track = track, strokeWidth = 14f)
                layers += Layer(id = "b_pct", type = "text", text = "{battery}", x = 0.12f, y = 0.34f, w = 0.26f, h = 0.32f, color = textPrimary, size = 0.18f, bold = true, align = "center", valign = "center", maxLines = 1)
                layers += Layer(id = "b_lbl", type = "text", text = "POWER", x = 0.48f, y = 0.22f, w = 0.44f, h = 0.15f, color = accent, size = 0.095f, font = "mono", bold = true, maxLines = 1)
                layers += Layer(id = "b_st", type = "text", text = "{battery_status}", x = 0.48f, y = 0.40f, w = 0.44f, h = 0.22f, color = textPrimary, size = 0.16f, bold = true, maxLines = 1)
                layers += Layer(id = "b_dt", type = "text", text = "{date}", x = 0.48f, y = 0.66f, w = 0.44f, h = 0.16f, color = textMuted, size = 0.10f, maxLines = 1)
            }
            "dashboard" in p || "desktop" in p || size == "4×4" -> {
                layers += Layer(id = "d_time", type = "text", text = "{time}", x = 0.07f, y = 0.07f, w = 0.56f, h = 0.20f, color = textPrimary, size = 0.18f, bold = true, maxLines = 1)
                layers += Layer(id = "d_date", type = "text", text = "{weekday}, {day} {month_short}", x = 0.07f, y = 0.27f, w = 0.60f, h = 0.08f, color = textMuted, size = 0.055f, font = "mono", maxLines = 1)
                layers += Layer(id = "d_wx", type = "text", text = "{weather_temp} {weather_cond}", x = 0.62f, y = 0.09f, w = 0.31f, h = 0.14f, color = accent, size = 0.09f, bold = true, align = "end", maxLines = 1)
                layers += Layer(id = "d_div", type = "rect", x = 0.07f, y = 0.39f, w = 0.86f, h = 0.008f, color = track, radius = 0.5f)
                layers += Layer(id = "d_td1", type = "text", text = "{todo_1}", x = 0.07f, y = 0.44f, w = 0.86f, h = 0.09f, color = textPrimary, size = 0.06f, maxLines = 1)
                layers += Layer(id = "d_td2", type = "text", text = "{todo_2}", x = 0.07f, y = 0.54f, w = 0.86f, h = 0.09f, color = textMuted, size = 0.06f, maxLines = 1)
                layers += Layer(id = "d_dots", type = "dots", value = "day_progress", x = 0.07f, y = 0.68f, w = 0.86f, h = 0.14f, color = accent, track = track, cols = 12, rows = 2)
                layers += Layer(id = "d_foot", type = "text", text = "BATTERY {battery}  ·  {habit_streak_label}", x = 0.07f, y = 0.86f, w = 0.86f, h = 0.08f, color = textMuted, size = 0.05f, font = "mono", maxLines = 1)
            }
            isNothing || "year" in p || "progress" in p -> {
                val metric = if ("year" in p) "year_progress" else "day_progress"
                val metricLabel = if ("year" in p) "YEAR PROGRESS" else "DAY PROGRESS"
                layers += Layer(id = "n_lbl", type = "text", text = metricLabel, x = 0.07f, y = 0.11f, w = 0.52f, h = 0.15f, color = accent, size = 0.095f, font = "mono", bold = true, maxLines = 1)
                layers += Layer(id = "n_t", type = "text", text = "{time}", x = 0.60f, y = 0.10f, w = 0.33f, h = 0.18f, color = textPrimary, size = 0.13f, font = "mono", bold = true, align = "end", maxLines = 1)
                layers += Layer(id = "n_dots", type = "dots", value = metric, x = 0.07f, y = 0.32f, w = 0.86f, h = 0.44f, color = accent, track = track, cols = 14, rows = 3)
                layers += Layer(id = "n_ft", type = "text", text = "{date}  ·  {battery}", x = 0.07f, y = 0.80f, w = 0.86f, h = 0.12f, color = textMuted, size = 0.09f, font = "mono", maxLines = 1)
            }
            "analog" in p -> {
                layers += Layer(id = "a_clk", type = "clock", x = 0.07f, y = 0.10f, w = 0.40f, h = 0.80f, color = textPrimary, stroke = accent, track = track)
                layers += Layer(id = "a_day", type = "text", text = "{weekday_short}", x = 0.53f, y = 0.20f, w = 0.40f, h = 0.16f, color = accent, size = 0.11f, font = "mono", bold = true, maxLines = 1)
                layers += Layer(id = "a_time", type = "text", text = "{time}", x = 0.53f, y = 0.38f, w = 0.40f, h = 0.28f, color = textPrimary, size = 0.22f, font = "light", maxLines = 1)
                layers += Layer(id = "a_dt", type = "text", text = "{date}", x = 0.53f, y = 0.68f, w = 0.40f, h = 0.16f, color = textMuted, size = 0.10f, maxLines = 1)
            }
            else -> {
                // Balanced modern clock + battery ring or weather
                layers += Layer(id = "c_day", type = "text", text = "{weekday}  ·  {weather_temp}", x = 0.07f, y = 0.12f, w = 0.58f, h = 0.15f, color = accent, size = 0.10f, font = "mono", bold = true, maxLines = 1)
                layers += Layer(id = "c_time", type = "text", text = "{time}", x = 0.07f, y = 0.30f, w = 0.56f, h = 0.40f, color = textPrimary, size = 0.34f, bold = true, valign = "center", maxLines = 1)
                layers += Layer(id = "c_dt", type = "text", text = "{date}", x = 0.07f, y = 0.74f, w = 0.56f, h = 0.15f, color = textMuted, size = 0.10f, maxLines = 1)
                layers += Layer(id = "c_ring", type = "ring", value = "battery", x = 0.67f, y = 0.18f, w = 0.26f, h = 0.64f, color = accent, track = track, strokeWidth = 13f)
                layers += Layer(id = "c_bat", type = "text", text = "{battery}", x = 0.69f, y = 0.38f, w = 0.22f, h = 0.24f, color = textPrimary, size = 0.12f, bold = true, align = "center", valign = "center", maxLines = 1)
            }
        }

        return WidgetSpec(
            version = 2,
            name = title,
            category = "Custom",
            description = rawPrompt.trim(),
            tap = tap,
            tapLeft = tapLeft,
            tapRight = tapRight,
            recommendedSize = size,
            materialYou = isMaterialYou,
            bg = bg,
            layers = layers
        )
    }
}
