package com.componentx

import android.Manifest
import android.app.ActivityManager
import android.app.AlarmManager
import android.media.AudioManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.os.SystemClock
import android.provider.CalendarContract
import androidx.core.content.ContextCompat
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Calendar
import java.util.Date
import java.util.Locale

object Data {
    private val token = Regex("\\{(\\w+)\\}")

    val allBindingChips = listOf(
        "{time}", "{time12}", "{ampm}", "{date}", "{weekday}", "{day}", "{month}", "{month_name}",
        "{battery}", "{battery_status}", "{battery_temp}",
        "{ram_summary}", "{storage_summary}", "{uptime}", "{next_alarm}",
        "{device_name}", "{android_version}",
        "{world_1_city}", "{world_1_time}", "{world_2_city}", "{world_2_time}",
        "{quote}", "{author}", "{source}",
        "{habit_name}", "{habit_streak}", "{habit_streak_label}",
        "{countdown_title}", "{countdown_days}", "{countdown_label}",
        "{todo_1}", "{todo_2}", "{todo_3}", "{todo_summary}",
        "{next_event}", "{next_event_time}",
        "{weather_temp}", "{weather_cond}", "{weather_city}",
        "{steps}", "{photo_caption}",
        "{water_ml}", "{water_summary}", "{pomo_time}", "{pomo_status}",
        "{coin_result}", "{dice_result}", "{counter_value}",
        "{vol_media}", "{vol_ring}", "{vol_alarm}",
        "{screen_res}", "{year_pct}", "{day_of_year}", "{torch_status}",
        "{sunrise}", "{sunset}"
    )

    val allNumericBindings = listOf(
        "battery", "ram_progress", "storage_progress",
        "day_progress", "year_progress", "hour_progress",
        "habit_progress", "todo_progress", "countdown_progress", "steps_progress",
        "water_progress", "pomo_progress", "vol_media_progress", "vol_ring_progress", "vol_alarm_progress"
    )

    fun resolve(ctx: Context, text: String, widgetId: Int? = null): String =
        token.replace(text) { m -> value(ctx, m.groupValues[1], widgetId) }

    fun seasonalSunTimes(): Pair<String, String> {
        val doy = Calendar.getInstance().get(Calendar.DAY_OF_YEAR)
        val angle = 2.0 * Math.PI * (doy - 172) / 365.0
        val shiftMin = (kotlin.math.cos(angle) * 65.0).toInt()
        val riseMin = 6 * 60 + 25 - shiftMin
        val setMin = 18 * 60 + 25 + shiftMin
        fun fmtM(m: Int): String {
            val h24 = (m / 60).coerceIn(0, 23)
            val mm = (m % 60).coerceIn(0, 59)
            val ampm = if (h24 < 12) "AM" else "PM"
            val h12 = if (h24 % 12 == 0) 12 else h24 % 12
            return String.format(Locale.US, "%02d:%02d %s", h12, mm, ampm)
        }
        return fmtM(riseMin) to fmtM(setMin)
    }

    private fun fmt(pattern: String): String =
        SimpleDateFormat(pattern, Locale.getDefault()).format(Date())

    fun value(ctx: Context, key: String, widgetId: Int? = null): String = when (key) {
        "quote" -> Quotes.current(ctx, widgetId).text
        "author" -> Quotes.current(ctx, widgetId).author
        "source" -> Quotes.current(ctx, widgetId).source
        "quote_category" -> Quotes.current(ctx, widgetId).category.uppercase()
        "time" -> fmt("HH:mm")
        "time12" -> fmt("h:mm")
        "ampm" -> fmt("a").uppercase()
        "hour" -> fmt("HH")
        "minute" -> fmt("mm")
        "day" -> fmt("d")
        "weekday" -> fmt("EEEE").uppercase()
        "weekday_short" -> fmt("EEE").uppercase()
        "month" -> fmt("MMMM yyyy").uppercase()
        "month_short" -> fmt("MMM").uppercase()
        "month_name" -> fmt("MMMM").uppercase()
        "day_month" -> fmt("d MMM").uppercase()
        "sunrise" -> UserData.weatherSunrise(ctx, widgetId).ifBlank { seasonalSunTimes().first }
        "sunset" -> UserData.weatherSunset(ctx, widgetId).ifBlank { seasonalSunTimes().second }
        "date" -> fmt("EEE, d MMM")
        "year" -> fmt("yyyy")
        "battery" -> "${batteryPct(ctx)}%"
        "battery_num" -> "${batteryPct(ctx)}"
        "battery_status" -> batteryStatus(ctx)
        "battery_temp" -> batteryTemp(ctx)
        "ram_used" -> formatGb(ramStats(ctx).first)
        "ram_total" -> formatGb(ramStats(ctx).second)
        "ram_summary" -> {
            val (used, total) = ramStats(ctx)
            "${formatGb(used)} / ${formatGb(total)}"
        }
        "storage_used" -> formatGb(storageStats().first)
        "storage_free" -> formatGb((storageStats().second - storageStats().first).coerceAtLeast(0.0))
        "storage_total" -> formatGb(storageStats().second)
        "storage_summary" -> {
            val (used, total) = storageStats()
            "${formatGb(used)} / ${formatGb(total)}"
        }
        "uptime" -> deviceUptime()
        "next_alarm" -> nextAlarm(ctx)
        "device_name" -> Build.MODEL?.takeIf { it.isNotBlank() } ?: "Android"
        "android_version" -> "Android ${Build.VERSION.RELEASE ?: "14"}"
        "world_1_city" -> UserData.worldZone1(ctx, widgetId).label
        "world_1_time" -> worldTime(UserData.worldZone1(ctx, widgetId).zoneId)
        "world_2_city" -> UserData.worldZone2(ctx, widgetId).label
        "world_2_time" -> worldTime(UserData.worldZone2(ctx, widgetId).zoneId)
        "habit_name" -> UserData.habitName(ctx, widgetId)
        "habit_streak" -> "${UserData.habitStreak(ctx, widgetId)}"
        "habit_streak_label" -> {
            val s = UserData.habitStreak(ctx, widgetId)
            if (s == 1) "1 DAY STREAK" else "$s DAY STREAK"
        }
        "habit_goal" -> "${UserData.habitStreak(ctx, widgetId)} / ${UserData.habitGoal(ctx, widgetId)}"
        "countdown_title" -> UserData.countdownTitle(ctx, widgetId)
        "countdown_days" -> if (UserData.countdownDateIso(ctx, widgetId).isBlank()) "—" else "${UserData.countdownDaysLeft(ctx, widgetId)}"
        "countdown_label" -> {
            if (UserData.countdownDateIso(ctx, widgetId).isBlank()) "No date set"
            else {
                val d = UserData.countdownDaysLeft(ctx, widgetId)
                if (d == 1L) "1 DAY LEFT" else "$d DAYS LEFT"
            }
        }
        "countdown_date" -> UserData.countdownDateIso(ctx, widgetId).ifBlank { "Set in Data" }
        "todo_1" -> formatTodo(UserData.todos(ctx, widgetId).getOrNull(0))
        "todo_2" -> formatTodo(UserData.todos(ctx, widgetId).getOrNull(1))
        "todo_3" -> formatTodo(UserData.todos(ctx, widgetId).getOrNull(2))
        "todo_4" -> formatTodo(UserData.todos(ctx, widgetId).getOrNull(3))
        "todo_next" -> UserData.todos(ctx, widgetId).firstOrNull { !it.done }?.title ?: "All tasks complete"
        "todo_summary" -> {
            val list = UserData.todos(ctx, widgetId)
            "${list.count { it.done }} / ${list.size} DONE"
        }
        "next_event" -> nextCalendarEvent(ctx).title
        "next_event_time" -> nextCalendarEvent(ctx).timeLabel
        "next_event_rel" -> nextCalendarEvent(ctx).relativeLabel
        "weather_temp" -> UserData.weatherTemp(ctx, widgetId).ifBlank { "--°" }
        "weather_cond" -> UserData.weatherCondition(ctx, widgetId).ifBlank { "Set city" }
        "weather_city" -> UserData.weatherCity(ctx, widgetId).ifBlank { "Weather" }
        "steps" -> NumberFormat.getIntegerInstance().format(UserData.steps(ctx, widgetId))
        "steps_goal" -> NumberFormat.getIntegerInstance().format(UserData.stepsGoal(ctx, widgetId))
        "water_ml" -> "${NumberFormat.getIntegerInstance().format(UserData.waterMl(ctx, widgetId))} ml"
        "water_goal" -> "${NumberFormat.getIntegerInstance().format(UserData.waterGoalMl(ctx, widgetId))} ml"
        "water_summary" -> "${UserData.waterMl(ctx, widgetId)} / ${UserData.waterGoalMl(ctx, widgetId)} ml"
        "pomo_time" -> {
            val sec = UserData.pomoRemainingSec(ctx, widgetId)
            String.format(Locale.US, "%02d:%02d", sec / 60L, sec % 60L)
        }
        "pomo_status" -> if (UserData.pomoRunning(ctx, widgetId)) "FOCUSING" else "READY"
        "coin_result" -> UserData.coinResult(ctx, widgetId)
        "dice_result" -> "${UserData.diceResult(ctx, widgetId)}"
        "counter_name" -> UserData.counterName(ctx, widgetId)
        "counter_value" -> "${UserData.counterValue(ctx, widgetId)}"
        "vol_media" -> "${streamPct(ctx, AudioManager.STREAM_MUSIC)}%"
        "vol_ring" -> "${streamPct(ctx, AudioManager.STREAM_RING)}%"
        "vol_alarm" -> "${streamPct(ctx, AudioManager.STREAM_ALARM)}%"
        "screen_res" -> {
            val dm = ctx.resources.displayMetrics
            "${dm.widthPixels} × ${dm.heightPixels}"
        }
        "year_pct" -> {
            val cal = Calendar.getInstance()
            val pct = ((cal.get(Calendar.DAY_OF_YEAR) * 100) / cal.getActualMaximum(Calendar.DAY_OF_YEAR).coerceAtLeast(365)).coerceIn(0, 100)
            "$pct%"
        }
        "day_of_year" -> {
            val cal = Calendar.getInstance()
            "DAY ${cal.get(Calendar.DAY_OF_YEAR)} / ${cal.getActualMaximum(Calendar.DAY_OF_YEAR)}"
        }
        "torch_status" -> if (UserData.torchOn(ctx)) "ON" else "OFF"
        "photo_caption" -> UserData.photoCaption(ctx, widgetId)
        "todo_open_count" -> "${UserData.todos(ctx, widgetId).count { !it.done }}"
        "battery_remaining" -> {
            val pct = batteryPct(ctx)
            val mins = (pct * 9).coerceAtLeast(15)
            "${mins / 60}h ${mins % 60}m est."
        }
        "world_time_3" -> worldTime("Europe/London")
        "world_label_3" -> "LDN"
        "world_time_4" -> worldTime("Australia/Sydney")
        "world_label_4" -> "SYD"
        "time_sec" -> fmt("ss")
        "ttt_board" -> UserData.tttBoard(ctx, widgetId)
        "calc_display" -> UserData.calcDisplay(ctx, widgetId)
        else -> "{$key}"
    }

    fun number(ctx: Context, key: String, widgetId: Int? = null): Float = when (key) {
        "battery" -> batteryPct(ctx) / 100f
        "ram_progress" -> {
            val (used, total) = ramStats(ctx)
            if (total <= 0.0) 0f else (used / total).toFloat().coerceIn(0f, 1f)
        }
        "storage_progress" -> {
            val (used, total) = storageStats()
            if (total <= 0.0) 0f else (used / total).toFloat().coerceIn(0f, 1f)
        }
        "day_progress" -> {
            val cal = Calendar.getInstance()
            ((cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)) / 1440f).coerceIn(0f, 1f)
        }
        "hour_progress" -> (Calendar.getInstance().get(Calendar.MINUTE) / 60f).coerceIn(0f, 1f)
        "year_progress" -> {
            val cal = Calendar.getInstance()
            (cal.get(Calendar.DAY_OF_YEAR).toFloat() / cal.getActualMaximum(Calendar.DAY_OF_YEAR).coerceAtLeast(365)).coerceIn(0f, 1f)
        }
        "habit_progress" -> (UserData.habitStreak(ctx, widgetId).toFloat() / UserData.habitGoal(ctx, widgetId).toFloat()).coerceIn(0f, 1f)
        "todo_progress" -> {
            val list = UserData.todos(ctx, widgetId)
            if (list.isEmpty()) 0f else (list.count { it.done }.toFloat() / list.size.toFloat()).coerceIn(0f, 1f)
        }
        "countdown_progress" -> UserData.countdownProgress(ctx, widgetId)
        "water_progress" -> (UserData.waterMl(ctx, widgetId).toFloat() / UserData.waterGoalMl(ctx, widgetId).toFloat()).coerceIn(0f, 1f)
        "pomo_progress" -> (UserData.pomoRemainingSec(ctx, widgetId).toFloat() / UserData.pomoTotalSec(ctx, widgetId).toFloat()).coerceIn(0f, 1f)
        "vol_media_progress" -> streamPct(ctx, AudioManager.STREAM_MUSIC) / 100f
        "vol_ring_progress" -> streamPct(ctx, AudioManager.STREAM_RING) / 100f
        "vol_alarm_progress" -> streamPct(ctx, AudioManager.STREAM_ALARM) / 100f
        "steps_progress" -> (UserData.steps(ctx, widgetId).toFloat() / UserData.stepsGoal(ctx, widgetId).toFloat()).coerceIn(0f, 1f)
        else -> key.toFloatOrNull()?.coerceIn(0f, 1f) ?: 0f
    }

    private fun streamPct(ctx: Context, stream: Int): Int = runCatching {
        val am = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val max = am.getStreamMaxVolume(stream).coerceAtLeast(1)
        val cur = am.getStreamVolume(stream).coerceIn(0, max)
        ((cur * 100) / max).coerceIn(0, 100)
    }.getOrDefault(0)

    private fun formatTodo(item: TodoItem?): String =
        if (item == null) "" else (if (item.done) "✓ " else "○ ") + item.title

    private fun formatGb(gb: Double): String =
        if (gb >= 100.0) String.format(Locale.US, "%.0f GB", gb)
        else String.format(Locale.US, "%.1f GB", gb)

    private fun ramStats(ctx: Context): Pair<Double, Double> = runCatching {
        val am = ctx.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val mi = ActivityManager.MemoryInfo()
        am.getMemoryInfo(mi)
        val totalGb = mi.totalMem / (1024.0 * 1024.0 * 1024.0)
        val availGb = mi.availMem / (1024.0 * 1024.0 * 1024.0)
        (totalGb - availGb).coerceAtLeast(0.0) to totalGb.coerceAtLeast(0.1)
    }.getOrDefault(0.0 to 0.0)

    private fun storageStats(): Pair<Double, Double> = runCatching {
        val stat = StatFs(Environment.getDataDirectory().path)
        val totalBytes = stat.totalBytes.toDouble()
        val availBytes = stat.availableBytes.toDouble()
        val totalGb = totalBytes / (1024.0 * 1024.0 * 1024.0)
        val usedGb = (totalBytes - availBytes).coerceAtLeast(0.0) / (1024.0 * 1024.0 * 1024.0)
        usedGb to totalGb.coerceAtLeast(0.1)
    }.getOrDefault(0.0 to 0.0)

    private fun deviceUptime(): String {
        val mins = (SystemClock.elapsedRealtime() / 60000L).coerceAtLeast(0L)
        val days = mins / 1440L
        val hrs = (mins % 1440L) / 60L
        val m = mins % 60L
        return when {
            days > 0L -> "${days}d ${hrs}h"
            hrs > 0L -> "${hrs}h ${m}m"
            else -> "${m}m"
        }
    }

    private fun nextAlarm(ctx: Context): String = runCatching {
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val info = am.nextAlarmClock ?: return "No alarm"
        SimpleDateFormat("EEE HH:mm", Locale.getDefault()).format(Date(info.triggerTime))
    }.getOrDefault("No alarm")

    private fun worldTime(zoneId: String): String = runCatching {
        ZonedDateTime.now(ZoneId.of(zoneId)).format(DateTimeFormatter.ofPattern("HH:mm"))
    }.getOrDefault("--:--")

    private fun batteryPct(ctx: Context): Int {
        val bm = ctx.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
        val cap = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        if (cap in 0..100) return cap
        val intent = ctx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        return if (level >= 0 && scale > 0) ((level * 100) / scale).coerceIn(0, 100) else 85
    }

    private fun batteryStatus(ctx: Context): String {
        val intent = ctx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        return when (intent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1)) {
            BatteryManager.BATTERY_STATUS_CHARGING -> "Charging"
            BatteryManager.BATTERY_STATUS_FULL -> "Full"
            else -> "On Battery"
        }
    }

    private fun batteryTemp(ctx: Context): String {
        val intent = ctx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val tenths = intent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, -1) ?: -1
        return if (tenths > 0) String.format(Locale.US, "%.1f°C", tenths / 10f) else "--°C"
    }

    private data class CalendarEventInfo(
        val title: String,
        val timeLabel: String,
        val relativeLabel: String
    )

    private fun nextCalendarEvent(ctx: Context): CalendarEventInfo {
        val granted = ContextCompat.checkSelfPermission(ctx, Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED
        if (!granted) return CalendarEventInfo("Calendar not connected", "Enable in Data", "")
        return runCatching {
            val now = System.currentTimeMillis()
            val end = now + 30L * 24L * 3600L * 1000L
            val builder = CalendarContract.Instances.CONTENT_URI.buildUpon()
            android.content.ContentUris.appendId(builder, now)
            android.content.ContentUris.appendId(builder, end)
            ctx.contentResolver.query(
                builder.build(),
                arrayOf(CalendarContract.Instances.TITLE, CalendarContract.Instances.BEGIN),
                null, null,
                "${CalendarContract.Instances.BEGIN} ASC"
            )?.use { c ->
                if (c.moveToFirst()) {
                    val title = c.getString(0)?.takeIf { it.isNotBlank() } ?: "Upcoming Event"
                    val beginMs = c.getLong(1)
                    val zone = ZoneId.systemDefault()
                    val eventDate = java.time.Instant.ofEpochMilli(beginMs).atZone(zone).toLocalDate()
                    val today = java.time.LocalDate.now(zone)
                    val daysBetween = java.time.temporal.ChronoUnit.DAYS.between(today, eventDate)
                    val hhmm = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(beginMs))
                    val rel = when {
                        daysBetween <= 0L -> "Today"
                        daysBetween == 1L -> "Tomorrow"
                        else -> "In $daysBetween days"
                    }
                    val timeStr = when {
                        daysBetween <= 0L -> "Today · $hhmm"
                        daysBetween == 1L -> "Tomorrow · $hhmm"
                        else -> SimpleDateFormat("EEE, d MMM · HH:mm", Locale.getDefault()).format(Date(beginMs))
                    }
                    CalendarEventInfo(title, timeStr, rel)
                } else CalendarEventInfo("No upcoming events", "All clear", "")
            } ?: CalendarEventInfo("No upcoming events", "All clear", "")
        }.getOrDefault(CalendarEventInfo("No upcoming events", "All clear", ""))
    }
}
