package com.componentx

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.Bundle
import android.provider.AlarmClock
import android.provider.Settings
import android.view.KeyEvent

/**
 * Invoked by Android launchers immediately after requestPinAppWidget succeeds.
 * Guarantees the newly created appWidgetId is permanently bound to the user's chosen template.
 */
class PinSuccessReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val widgetId = intent.getIntExtra(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID
        )
        val templateId = intent.getStringExtra(EXTRA_TEMPLATE_ID) ?: Store.takePending(ctx)
        if (widgetId != AppWidgetManager.INVALID_APPWIDGET_ID && !templateId.isNullOrBlank()) {
            Store.assign(ctx, widgetId, templateId)
            Store.setPending(ctx, null)
            WidgetUpdater.update(ctx, AppWidgetManager.getInstance(ctx), widgetId)
            Scheduler.ensure(ctx)
        }
    }

    companion object {
        const val EXTRA_TEMPLATE_ID = "com.componentx.EXTRA_TEMPLATE_ID"
    }
}

open class BaseWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) {
        for (id in ids) {
            if (!Store.hasTemplate(ctx, id)) {
                Store.peekPending(ctx)?.let { pending ->
                    Store.assign(ctx, id, pending)
                }
            }
            WidgetUpdater.update(ctx, mgr, id)
        }
        Scheduler.ensure(ctx)
    }

    override fun onAppWidgetOptionsChanged(ctx: Context, mgr: AppWidgetManager, id: Int, opts: Bundle) {
        WidgetUpdater.update(ctx, mgr, id)
    }

    override fun onDeleted(ctx: Context, ids: IntArray) {
        ids.forEach {
            Store.remove(ctx, it)
            UserData.clearWidgetOverrides(ctx, it)
            Quotes.clearWidget(ctx, it)
        }
    }

    override fun onEnabled(ctx: Context) = Scheduler.ensure(ctx)

    override fun onReceive(ctx: Context, intent: Intent) {
        super.onReceive(ctx, intent)
        if (intent.action == ACTION_TAP) {
            val wid = intent.getIntExtra(
                AppWidgetManager.EXTRA_APPWIDGET_ID,
                AppWidgetManager.INVALID_APPWIDGET_ID
            ).takeIf { it != AppWidgetManager.INVALID_APPWIDGET_ID }

            var refreshAll = false
            when (intent.getStringExtra("tap")) {
                "next_quote" -> Quotes.advance(ctx, wid)
                "prev_quote" -> Quotes.previous(ctx, wid)
                "increment_habit" -> UserData.incrementHabit(ctx, wid)
                "toggle_todo" -> UserData.toggleNextTodo(ctx, wid)
                "add_water" -> UserData.addWater(ctx, 250, wid)
                "reset_water" -> UserData.resetWater(ctx, wid)
                "toggle_pomo" -> UserData.togglePomo(ctx, wid)
                "reset_pomo" -> UserData.resetPomo(ctx, wid)
                "flip_coin" -> UserData.flipCoin(ctx, wid)
                "roll_dice" -> UserData.rollDice(ctx, wid)
                "inc_counter" -> UserData.adjustCounter(ctx, 1, wid)
                "dec_counter" -> UserData.adjustCounter(ctx, -1, wid)
                "ttt_play" -> UserData.tttPlayMove(ctx, wid)
                "media_play_pause" -> { dispatchMediaKey(ctx, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE); refreshAll = true }
                "media_prev" -> { dispatchMediaKey(ctx, KeyEvent.KEYCODE_MEDIA_PREVIOUS); refreshAll = true }
                "media_next" -> { dispatchMediaKey(ctx, KeyEvent.KEYCODE_MEDIA_NEXT); refreshAll = true }
                "toggle_torch" -> { toggleTorch(ctx); refreshAll = true }
                "open_search" -> safeStartActivity(ctx, Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com")), Intent(Intent.ACTION_WEB_SEARCH))
                "open_wifi" -> safeStartActivity(ctx, Intent(Settings.ACTION_WIFI_SETTINGS))
                "open_bluetooth" -> safeStartActivity(ctx, Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
                "open_battery" -> safeStartActivity(ctx, Intent(Intent.ACTION_POWER_USAGE_SUMMARY), Intent(Settings.ACTION_SETTINGS))
                "open_alarm" -> safeStartActivity(ctx, Intent(AlarmClock.ACTION_SHOW_ALARMS), Intent(Settings.ACTION_DATE_SETTINGS))
                "open_calendar" -> safeStartActivity(ctx, Intent(Intent.ACTION_VIEW, Uri.parse("content://com.android.calendar/time/${System.currentTimeMillis()}")))
                "open_airplane" -> safeStartActivity(ctx, Intent(Settings.ACTION_AIRPLANE_MODE_SETTINGS), Intent(Settings.ACTION_SETTINGS))
                "open_display" -> safeStartActivity(ctx, Intent(Settings.ACTION_DISPLAY_SETTINGS), Intent(Settings.ACTION_SETTINGS))
                "open_sound" -> safeStartActivity(ctx, Intent(Settings.ACTION_SOUND_SETTINGS), Intent(Settings.ACTION_SETTINGS))
                "open_location" -> safeStartActivity(ctx, Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS), Intent(Settings.ACTION_SETTINGS))
                "open_data" -> safeStartActivity(ctx, Intent(Settings.ACTION_DATA_ROAMING_SETTINGS), Intent(Settings.ACTION_WIRELESS_SETTINGS))
                "open_storage" -> safeStartActivity(ctx, Intent(Settings.ACTION_INTERNAL_STORAGE_SETTINGS), Intent(Settings.ACTION_SETTINGS))
                "open_calculator" -> safeStartActivity(
                    ctx,
                    Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CALCULATOR),
                    Intent(Settings.ACTION_SETTINGS)
                )
                "refresh" -> { refreshAll = true }
            }
            if (refreshAll || wid == null) {
                WidgetUpdater.updateAll(ctx)
            } else {
                WidgetUpdater.update(ctx, AppWidgetManager.getInstance(ctx), wid)
            }
        }
    }

    private fun dispatchMediaKey(ctx: Context, keyCode: Int) {
        runCatching {
            val am = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
            am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, keyCode))
        }
    }

    private fun toggleTorch(ctx: Context) {
        runCatching {
            val cm = ctx.getSystemService(Context.CAMERA_SERVICE) as CameraManager
            val camId = cm.cameraIdList.firstOrNull { id ->
                cm.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            } ?: return
            val next = !UserData.torchOn(ctx)
            cm.setTorchMode(camId, next)
            UserData.setTorchOn(ctx, next)
        }
    }

    private fun safeStartActivity(ctx: Context, primary: Intent, fallback: Intent? = null) {
        val ok = runCatching {
            ctx.startActivity(primary.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            true
        }.getOrDefault(false)
        if (!ok && fallback != null) {
            runCatching { ctx.startActivity(fallback.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        }
    }

    companion object {
        const val ACTION_TAP = "com.componentx.TAP"
    }
}

class Widget2x1 : BaseWidgetProvider()
class Widget2x2 : BaseWidgetProvider()
class Widget4x1 : BaseWidgetProvider()
class Widget4x2 : BaseWidgetProvider()
class Widget4x4 : BaseWidgetProvider()

data class SizeDef(val label: String, val cols: Int, val rows: Int, val cls: Class<*>)

object Sizes {
    val all = listOf(
        SizeDef("2×1", 2, 1, Widget2x1::class.java),
        SizeDef("2×2", 2, 2, Widget2x2::class.java),
        SizeDef("4×1", 4, 1, Widget4x1::class.java),
        SizeDef("4×2", 4, 2, Widget4x2::class.java),
        SizeDef("4×4", 4, 4, Widget4x4::class.java),
    )
}
