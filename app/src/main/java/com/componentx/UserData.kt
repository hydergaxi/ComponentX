package com.componentx

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

@Serializable
data class TodoItem(
    val id: Long,
    val title: String,
    val done: Boolean = false
)

enum class UiStyle(val id: String, val label: String) {
    MATERIAL3("material3", "Material 3"),
    MIUIX("miuix", "Miuix");

    companion object {
        fun fromId(id: String?): UiStyle = entries.firstOrNull { it.id == id } ?: MATERIAL3
    }
}

enum class ThemeMode(val id: String) {
    SYSTEM("system"),
    DARK("dark"),
    LIGHT("light");

    companion object {
        fun fromId(id: String?): ThemeMode = entries.firstOrNull { it.id == id } ?: SYSTEM
    }
}

data class WorldZone(val label: String, val zoneId: String)

object UserData {
    private val json = Json { ignoreUnknownKeys = true }
    private fun prefs(ctx: Context): SharedPreferences =
        ctx.getSharedPreferences("cx_user_data", Context.MODE_PRIVATE)

    private fun wPrefs(ctx: Context, widgetId: Int): SharedPreferences =
        ctx.getSharedPreferences("cx_widget_data_$widgetId", Context.MODE_PRIVATE)

    private fun targetPrefs(ctx: Context, widgetId: Int?): SharedPreferences =
        if (widgetId != null && widgetId > 0) wPrefs(ctx, widgetId) else prefs(ctx)

    private fun getStr(ctx: Context, widgetId: Int?, key: String, default: String): String {
        if (widgetId != null && widgetId > 0) {
            val wp = wPrefs(ctx, widgetId)
            if (wp.contains(key)) return wp.getString(key, default) ?: default
        }
        return prefs(ctx).getString(key, default) ?: default
    }

    private fun getIntVal(ctx: Context, widgetId: Int?, key: String, default: Int): Int {
        if (widgetId != null && widgetId > 0) {
            val wp = wPrefs(ctx, widgetId)
            if (wp.contains(key)) return wp.getInt(key, default)
        }
        return prefs(ctx).getInt(key, default)
    }

    private fun getLongVal(ctx: Context, widgetId: Int?, key: String, default: Long): Long {
        if (widgetId != null && widgetId > 0) {
            val wp = wPrefs(ctx, widgetId)
            if (wp.contains(key)) return wp.getLong(key, default)
        }
        return prefs(ctx).getLong(key, default)
    }

    private fun getBoolVal(ctx: Context, widgetId: Int?, key: String, default: Boolean): Boolean {
        if (widgetId != null && widgetId > 0) {
            val wp = wPrefs(ctx, widgetId)
            if (wp.contains(key)) return wp.getBoolean(key, default)
        }
        return prefs(ctx).getBoolean(key, default)
    }

    fun hasWidgetOverrides(ctx: Context, widgetId: Int): Boolean =
        widgetId > 0 && wPrefs(ctx, widgetId).all.isNotEmpty()

    fun clearWidgetOverrides(ctx: Context, widgetId: Int) {
        if (widgetId <= 0) return
        wPrefs(ctx, widgetId).edit().clear().apply()
        runCatching {
            val f = File(File(ctx.filesDir, "photos"), "widget_${widgetId}.jpg")
            if (f.exists()) f.delete()
        }
    }

    val worldZones = listOf(
        WorldZone("New York", "America/New_York"),
        WorldZone("London", "Europe/London"),
        WorldZone("Tokyo", "Asia/Tokyo"),
        WorldZone("Dubai", "Asia/Dubai"),
        WorldZone("Singapore", "Asia/Singapore"),
        WorldZone("Sydney", "Australia/Sydney"),
        WorldZone("Paris", "Europe/Paris"),
        WorldZone("San Francisco", "America/Los_Angeles"),
        WorldZone("New Delhi", "Asia/Kolkata")
    )

    // UI Design Style & Theme (always global)
    fun uiStyle(ctx: Context): UiStyle = UiStyle.fromId(prefs(ctx).getString("ui_style", UiStyle.MATERIAL3.id))
    fun setUiStyle(ctx: Context, style: UiStyle) {
        prefs(ctx).edit().putString("ui_style", style.id).apply()
    }

    fun themeMode(ctx: Context): ThemeMode = ThemeMode.fromId(prefs(ctx).getString("theme_mode", ThemeMode.SYSTEM.id))
    fun setThemeMode(ctx: Context, mode: ThemeMode) {
        prefs(ctx).edit().putString("theme_mode", mode.id).apply()
    }

    fun darkModeOverride(ctx: Context): Boolean? {
        val v = prefs(ctx).getInt("dark_mode_override", -1)
        return when (v) {
            1 -> true
            0 -> false
            else -> null
        }
    }

    fun setDarkModeOverride(ctx: Context, dark: Boolean) {
        prefs(ctx).edit().putInt("dark_mode_override", if (dark) 1 else 0).apply()
    }

    // Countdown (per-widget override -> global fallback)
    fun countdownTitle(ctx: Context, widgetId: Int? = null): String =
        getStr(ctx, widgetId, "cd_title", "My Event")

    fun countdownDateIso(ctx: Context, widgetId: Int? = null): String =
        getStr(ctx, widgetId, "cd_date", "")

    fun countdownStartIso(ctx: Context, widgetId: Int? = null): String {
        val def = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
        return getStr(ctx, widgetId, "cd_start", def)
    }

    fun saveCountdown(ctx: Context, title: String, targetIso: String, widgetId: Int? = null) {
        val today = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
        targetPrefs(ctx, widgetId).edit()
            .putString("cd_title", title.ifBlank { "My Event" })
            .putString("cd_date", targetIso.trim())
            .putString("cd_start", today)
            .apply()
    }

    fun countdownDaysLeft(ctx: Context, widgetId: Int? = null): Long = runCatching {
        val iso = countdownDateIso(ctx, widgetId)
        if (iso.isBlank()) 0L
        else ChronoUnit.DAYS.between(LocalDate.now(), LocalDate.parse(iso)).coerceAtLeast(0L)
    }.getOrDefault(0L)

    fun countdownProgress(ctx: Context, widgetId: Int? = null): Float = runCatching {
        val iso = countdownDateIso(ctx, widgetId)
        if (iso.isBlank()) return 0f
        val start = LocalDate.parse(countdownStartIso(ctx, widgetId))
        val target = LocalDate.parse(iso)
        val total = ChronoUnit.DAYS.between(start, target).coerceAtLeast(1L)
        val elapsed = ChronoUnit.DAYS.between(start, LocalDate.now()).coerceIn(0L, total)
        elapsed.toFloat() / total.toFloat()
    }.getOrDefault(0f)

    // Habit Streak (per-widget override -> global fallback)
    fun habitName(ctx: Context, widgetId: Int? = null): String =
        getStr(ctx, widgetId, "habit_name", "Daily Habit")

    fun habitStreak(ctx: Context, widgetId: Int? = null): Int =
        getIntVal(ctx, widgetId, "habit_streak", 0).coerceAtLeast(0)

    fun habitGoal(ctx: Context, widgetId: Int? = null): Int =
        getIntVal(ctx, widgetId, "habit_goal", 30).coerceAtLeast(1)

    fun saveHabit(ctx: Context, name: String, streak: Int, goal: Int, widgetId: Int? = null) {
        targetPrefs(ctx, widgetId).edit()
            .putString("habit_name", name.ifBlank { "Daily Habit" })
            .putInt("habit_streak", streak.coerceAtLeast(0))
            .putInt("habit_goal", goal.coerceAtLeast(1))
            .apply()
    }

    fun incrementHabit(ctx: Context, widgetId: Int? = null): Int {
        val next = habitStreak(ctx, widgetId) + 1
        targetPrefs(ctx, widgetId).edit().putInt("habit_streak", next).apply()
        return next
    }

    // To-Do Checklist (per-widget override -> global fallback)
    fun todos(ctx: Context, widgetId: Int? = null): List<TodoItem> {
        val raw = if (widgetId != null && widgetId > 0 && wPrefs(ctx, widgetId).contains("todos_json")) {
            wPrefs(ctx, widgetId).getString("todos_json", null)
        } else {
            prefs(ctx).getString("todos_json", null)
        }
        if (raw.isNullOrBlank()) {
            return listOf(
                TodoItem(1, "Add tasks in Data", false),
                TodoItem(2, "Tap widget to check off", false)
            )
        }
        return runCatching { json.decodeFromString<List<TodoItem>>(raw) }.getOrDefault(emptyList())
    }

    fun saveTodos(ctx: Context, items: List<TodoItem>, widgetId: Int? = null) {
        targetPrefs(ctx, widgetId).edit().putString("todos_json", json.encodeToString(items)).apply()
    }

    fun toggleNextTodo(ctx: Context, widgetId: Int? = null) {
        val list = todos(ctx, widgetId).toMutableList()
        if (list.isEmpty()) return
        val firstUndone = list.indexOfFirst { !it.done }
        if (firstUndone >= 0) list[firstUndone] = list[firstUndone].copy(done = true)
        else for (i in list.indices) list[i] = list[i].copy(done = false)
        saveTodos(ctx, list, widgetId)
    }

    // Photo Frame (per-widget photo & caption -> global fallback)
    fun photoCaption(ctx: Context, widgetId: Int? = null): String =
        getStr(ctx, widgetId, "photo_caption", "Golden Hour")

    fun photoPath(ctx: Context, widgetId: Int? = null): String =
        getStr(ctx, widgetId, "photo_path", "")

    fun savePhotoCaption(ctx: Context, caption: String, widgetId: Int? = null) {
        targetPrefs(ctx, widgetId).edit().putString("photo_caption", caption).apply()
    }

    fun savePhotoFromUri(ctx: Context, uri: Uri, widgetId: Int? = null): String? = runCatching {
        val dir = File(ctx.filesDir, "photos").apply { mkdirs() }
        val fileName = if (widgetId != null && widgetId > 0) "widget_${widgetId}.jpg" else "frame_photo.jpg"
        val dest = File(dir, fileName)
        ctx.contentResolver.openInputStream(uri)?.use { input ->
            dest.outputStream().use { output -> input.copyTo(output) }
        }
        targetPrefs(ctx, widgetId).edit().putString("photo_path", dest.absolutePath).apply()
        dest.absolutePath
    }.getOrNull()

    /** Saves a dedicated photo file for an individual image layer in Studio. */
    fun saveLayerPhotoFromUri(ctx: Context, uri: Uri): String? = runCatching {
        val dir = File(ctx.filesDir, "photos").apply { mkdirs() }
        val dest = File(dir, "layer_${System.currentTimeMillis()}.jpg")
        ctx.contentResolver.openInputStream(uri)?.use { input ->
            dest.outputStream().use { output -> input.copyTo(output) }
        }
        dest.absolutePath
    }.getOrNull()

    // Weather (per-widget override -> global fallback)
    fun weatherTemp(ctx: Context, widgetId: Int? = null): String =
        getStr(ctx, widgetId, "w_temp", "--°")

    fun weatherCondition(ctx: Context, widgetId: Int? = null): String =
        getStr(ctx, widgetId, "w_cond", "Set city")

    fun weatherCity(ctx: Context, widgetId: Int? = null): String =
        getStr(ctx, widgetId, "w_city", "")

    fun weatherSunrise(ctx: Context, widgetId: Int? = null): String =
        getStr(ctx, widgetId, "w_sunrise", "")

    fun weatherSunset(ctx: Context, widgetId: Int? = null): String =
        getStr(ctx, widgetId, "w_sunset", "")

    fun weatherLat(ctx: Context, widgetId: Int? = null): Double =
        getStr(ctx, widgetId, "w_lat", "").toDoubleOrNull() ?: Double.NaN

    fun weatherLon(ctx: Context, widgetId: Int? = null): Double =
        getStr(ctx, widgetId, "w_lon", "").toDoubleOrNull() ?: Double.NaN

    fun isWeatherGpsEnabled(ctx: Context): Boolean = prefs(ctx).getBoolean("w_gps_enabled", false)
    fun setWeatherGpsEnabled(ctx: Context, enabled: Boolean) {
        prefs(ctx).edit().putBoolean("w_gps_enabled", enabled).apply()
    }

    fun saveWeather(
        ctx: Context,
        temp: String,
        cond: String,
        city: String,
        sunrise: String = "",
        sunset: String = "",
        widgetId: Int? = null,
        lat: Double = Double.NaN,
        lon: Double = Double.NaN
    ) {
        val e = targetPrefs(ctx, widgetId).edit()
            .putString("w_temp", temp.trim().ifBlank { "--°" })
            .putString("w_cond", cond.trim().ifBlank { "Set city" })
            .putString("w_city", city.trim())
        if (sunrise.isNotBlank()) e.putString("w_sunrise", sunrise.trim())
        if (sunset.isNotBlank()) e.putString("w_sunset", sunset.trim())
        if (!lat.isNaN() && !lon.isNaN()) {
            e.putString("w_lat", lat.toString())
            e.putString("w_lon", lon.toString())
        }
        e.apply()
    }

    // Steps (per-widget override -> global fallback; hardware sensor is global)
    fun steps(ctx: Context, widgetId: Int? = null): Int =
        getIntVal(ctx, widgetId, "steps_count", 0).coerceAtLeast(0)

    fun stepsGoal(ctx: Context, widgetId: Int? = null): Int =
        getIntVal(ctx, widgetId, "steps_goal", 10000).coerceAtLeast(100)

    fun saveSteps(ctx: Context, steps: Int, goal: Int, widgetId: Int? = null) {
        targetPrefs(ctx, widgetId).edit()
            .putInt("steps_count", steps.coerceAtLeast(0))
            .putInt("steps_goal", goal.coerceAtLeast(100))
            .apply()
    }

    fun isStepSensorEnabled(ctx: Context): Boolean = prefs(ctx).getBoolean("steps_sensor_enabled", false)
    fun setStepSensorEnabled(ctx: Context, enabled: Boolean) {
        prefs(ctx).edit().putBoolean("steps_sensor_enabled", enabled).apply()
    }

    // World Clock (per-widget override -> global fallback)
    fun worldZone1(ctx: Context, widgetId: Int? = null): WorldZone {
        val id = getStr(ctx, widgetId, "world_z1", "America/New_York")
        return worldZones.firstOrNull { it.zoneId == id } ?: worldZones[0]
    }

    fun worldZone2(ctx: Context, widgetId: Int? = null): WorldZone {
        val id = getStr(ctx, widgetId, "world_z2", "Asia/Tokyo")
        return worldZones.firstOrNull { it.zoneId == id } ?: worldZones[2]
    }

    fun saveWorldZones(ctx: Context, zone1Id: String, zone2Id: String, widgetId: Int? = null) {
        targetPrefs(ctx, widgetId).edit()
            .putString("world_z1", zone1Id)
            .putString("world_z2", zone2Id)
            .apply()
    }

    // Water Intake Tracker (auto-resets daily; per-widget override -> global fallback)
    fun waterMl(ctx: Context, widgetId: Int? = null): Int {
        val today = LocalDate.now().toString()
        val savedDay = getStr(ctx, widgetId, "water_day", "")
        if (savedDay != today) return 0
        return getIntVal(ctx, widgetId, "water_ml", 0).coerceAtLeast(0)
    }

    fun waterGoalMl(ctx: Context, widgetId: Int? = null): Int =
        getIntVal(ctx, widgetId, "water_goal_ml", 2000).coerceAtLeast(250)

    fun addWater(ctx: Context, ml: Int = 250, widgetId: Int? = null): Int {
        val today = LocalDate.now().toString()
        val next = (waterMl(ctx, widgetId) + ml).coerceIn(0, 10000)
        targetPrefs(ctx, widgetId).edit().putString("water_day", today).putInt("water_ml", next).apply()
        return next
    }

    fun resetWater(ctx: Context, widgetId: Int? = null) {
        targetPrefs(ctx, widgetId).edit().putString("water_day", LocalDate.now().toString()).putInt("water_ml", 0).apply()
    }

    // Pomodoro Focus Timer (per-widget independent timer)
    fun pomoRunning(ctx: Context, widgetId: Int? = null): Boolean =
        getBoolVal(ctx, widgetId, "pomo_running", false)

    fun pomoRemainingSec(ctx: Context, widgetId: Int? = null): Long {
        val total = getLongVal(ctx, widgetId, "pomo_total_sec", 1500L)
        if (!pomoRunning(ctx, widgetId)) return getLongVal(ctx, widgetId, "pomo_rem_sec", total).coerceIn(0L, total)
        val endMs = getLongVal(ctx, widgetId, "pomo_end_ms", 0L)
        return ((endMs - System.currentTimeMillis()) / 1000L).coerceIn(0L, total)
    }

    fun pomoTotalSec(ctx: Context, widgetId: Int? = null): Long =
        getLongVal(ctx, widgetId, "pomo_total_sec", 1500L).coerceAtLeast(60L)

    fun togglePomo(ctx: Context, widgetId: Int? = null) {
        if (pomoRunning(ctx, widgetId)) {
            val rem = pomoRemainingSec(ctx, widgetId)
            targetPrefs(ctx, widgetId).edit().putBoolean("pomo_running", false).putLong("pomo_rem_sec", rem).apply()
        } else {
            var rem = pomoRemainingSec(ctx, widgetId)
            if (rem <= 0L) rem = pomoTotalSec(ctx, widgetId)
            val endMs = System.currentTimeMillis() + rem * 1000L
            targetPrefs(ctx, widgetId).edit().putBoolean("pomo_running", true).putLong("pomo_end_ms", endMs).apply()
        }
    }

    fun resetPomo(ctx: Context, widgetId: Int? = null) {
        val total = pomoTotalSec(ctx, widgetId)
        targetPrefs(ctx, widgetId).edit().putBoolean("pomo_running", false).putLong("pomo_rem_sec", total).apply()
    }

    // Flip-a-Coin & Roll-a-Dice (per-widget independent state)
    fun coinResult(ctx: Context, widgetId: Int? = null): String =
        getStr(ctx, widgetId, "coin_res", "HEADS")

    fun flipCoin(ctx: Context, widgetId: Int? = null): String {
        val res = if (kotlin.random.Random.nextBoolean()) "HEADS" else "TAILS"
        targetPrefs(ctx, widgetId).edit().putString("coin_res", res).apply()
        return res
    }

    fun diceResult(ctx: Context, widgetId: Int? = null): Int =
        getIntVal(ctx, widgetId, "dice_res", 6).coerceIn(1, 6)

    fun rollDice(ctx: Context, widgetId: Int? = null): Int {
        val res = kotlin.random.Random.nextInt(1, 7)
        targetPrefs(ctx, widgetId).edit().putInt("dice_res", res).apply()
        return res
    }

    // Universal Tally Counter (per-widget independent counter)
    fun counterName(ctx: Context, widgetId: Int? = null): String =
        getStr(ctx, widgetId, "counter_name", "Counter")

    fun counterValue(ctx: Context, widgetId: Int? = null): Int =
        getIntVal(ctx, widgetId, "counter_val", 0)

    fun adjustCounter(ctx: Context, delta: Int, widgetId: Int? = null): Int {
        val next = (counterValue(ctx, widgetId) + delta).coerceAtLeast(0)
        targetPrefs(ctx, widgetId).edit().putInt("counter_val", next).apply()
        return next
    }

    // Torch state (hardware global)
    fun torchOn(ctx: Context): Boolean = prefs(ctx).getBoolean("torch_on", false)
    fun setTorchOn(ctx: Context, on: Boolean) {
        prefs(ctx).edit().putBoolean("torch_on", on).apply()
    }

    // Interactive Tic-Tac-Toe (per-widget independent board)
    fun tttBoard(ctx: Context, widgetId: Int? = null): String =
        getStr(ctx, widgetId, "ttt_board", "OXOXO_OXX")

    fun tttPlayMove(ctx: Context, widgetId: Int? = null): String {
        val cur = tttBoard(ctx, widgetId).padEnd(9, '_').take(9).toCharArray()
        fun winner(b: CharArray): Char? {
            val lines = arrayOf(
                intArrayOf(0, 1, 2), intArrayOf(3, 4, 5), intArrayOf(6, 7, 8),
                intArrayOf(0, 3, 6), intArrayOf(1, 4, 7), intArrayOf(2, 5, 8),
                intArrayOf(0, 4, 8), intArrayOf(2, 4, 6)
            )
            for (l in lines) if (b[l[0]] != '_' && b[l[0]] == b[l[1]] && b[l[1]] == b[l[2]]) return b[l[0]]
            return null
        }
        val empty = cur.indices.filter { cur[it] == '_' }
        if (winner(cur) != null || empty.isEmpty()) {
            val fresh = "____X____"
            targetPrefs(ctx, widgetId).edit().putString("ttt_board", fresh).apply()
            return fresh
        }
        val xMove = empty.random()
        cur[xMove] = 'X'
        val rem = cur.indices.filter { cur[it] == '_' }
        if (winner(cur) == null && rem.isNotEmpty()) {
            cur[rem.random()] = 'O'
        }
        val next = String(cur)
        targetPrefs(ctx, widgetId).edit().putString("ttt_board", next).apply()
        return next
    }

    // Calculator widget live display
    fun calcDisplay(ctx: Context, widgetId: Int? = null): String =
        getStr(ctx, widgetId, "calc_disp", "3.14")

    // Refresh cadence (global)
    fun refreshMinutes(ctx: Context): Long = prefs(ctx).getLong("refresh_min", 30L).coerceAtLeast(15L)
    fun setRefreshMinutes(ctx: Context, minutes: Long) {
        prefs(ctx).edit().putLong("refresh_min", minutes.coerceAtLeast(15L)).apply()
    }

    // Optional custom OpenAI-compatible AI endpoint (blank = Free zero-auth Kilo + LLM7 gateways)
    fun aiBaseUrl(ctx: Context): String = prefs(ctx).getString("ai_base_url", "") ?: ""
    fun aiModel(ctx: Context): String = prefs(ctx).getString("ai_model", "") ?: ""
    fun aiApiKey(ctx: Context): String = prefs(ctx).getString("ai_api_key", "") ?: ""
    fun saveAiConfig(ctx: Context, baseUrl: String, model: String, apiKey: String) {
        prefs(ctx).edit()
            .putString("ai_base_url", baseUrl.trim())
            .putString("ai_model", model.trim())
            .putString("ai_api_key", apiKey.trim())
            .apply()
    }
}
