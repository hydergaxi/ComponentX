package com.componentx

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Build
import android.view.View
import android.widget.RemoteViews
import android.widget.Toast
import kotlin.math.sqrt

data class ActiveWidgetInfo(
    val widgetId: Int,
    val sizeLabel: String,
    val templateId: String,
    val spec: WidgetSpec
)

object WidgetUpdater {

    private val broadcastActions = setOf(
        "next_quote", "prev_quote", "increment_habit", "toggle_todo",
        "add_water", "reset_water", "toggle_pomo", "reset_pomo",
        "flip_coin", "roll_dice", "inc_counter", "dec_counter", "ttt_play",
        "media_play_pause", "media_prev", "media_next", "toggle_torch",
        "open_search", "open_wifi", "open_bluetooth", "open_battery",
        "open_alarm", "open_calendar", "open_airplane", "open_display",
        "open_sound", "open_location", "open_data", "open_storage",
        "open_calculator", "refresh"
    )

    fun activeWidgets(ctx: Context): List<ActiveWidgetInfo> {
        val m = AppWidgetManager.getInstance(ctx)
        val out = mutableListOf<ActiveWidgetInfo>()
        Sizes.all.forEach { s ->
            m.getAppWidgetIds(ComponentName(ctx, s.cls)).forEach { id ->
                val tid = Store.templateFor(ctx, id)
                val entry = Templates.get(ctx, tid)
                out += ActiveWidgetInfo(id, s.label, tid, entry.spec)
            }
        }
        return out
    }

    fun updateAll(ctx: Context) {
        val m = AppWidgetManager.getInstance(ctx)
        Sizes.all.forEach { s ->
            m.getAppWidgetIds(ComponentName(ctx, s.cls)).forEach { update(ctx, m, it) }
        }
    }

    fun update(ctx: Context, m: AppWidgetManager, id: Int) {
        val spec = Templates.get(ctx, Store.templateFor(ctx, id)).spec
        val (w, h) = sizePx(ctx, m, id)
        val bmp = Renderer.render(ctx, spec, w, h, widgetId = id)
        val views = RemoteViews(ctx.packageName, R.layout.widget_image)
        views.setImageViewBitmap(R.id.img, bmp)

        val hasSplitZones = spec.tapLeft.isNotBlank() || spec.tapRight.isNotBlank()
        if (hasSplitZones) {
            views.setViewVisibility(R.id.tap_zones, View.VISIBLE)
            val leftAction = spec.tapLeft.ifBlank { spec.tap }
            val rightAction = spec.tapRight.ifBlank { spec.tap }
            views.setOnClickPendingIntent(R.id.tap_left, tapIntent(ctx, m, id * 10 + 1, id, leftAction))
            views.setOnClickPendingIntent(R.id.tap_right, tapIntent(ctx, m, id * 10 + 2, id, rightAction))
        } else {
            views.setViewVisibility(R.id.tap_zones, View.GONE)
            views.setOnClickPendingIntent(R.id.root, tapIntent(ctx, m, id * 10, id, spec.tap))
        }

        m.updateAppWidget(id, views)
    }

    /**
     * Pins a widget to the home screen with BOTH Store.setPending() AND a PinSuccessReceiver
     * callback PendingIntent so the exact selected template is guaranteed on every Android launcher.
     */
    fun requestPin(ctx: Context, sizeDef: SizeDef, templateId: String?) {
        val mgr = AppWidgetManager.getInstance(ctx)
        if (!mgr.isRequestPinAppWidgetSupported) {
            Toast.makeText(ctx, "Long-press your home screen → Widgets → ComponentX", Toast.LENGTH_LONG).show()
            return
        }
        Store.setPending(ctx, templateId)

        val callbackIntent = Intent(ctx, PinSuccessReceiver::class.java).apply {
            if (templateId != null) putExtra(PinSuccessReceiver.EXTRA_TEMPLATE_ID, templateId)
        }
        val mutableFlag = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
        val callback = PendingIntent.getBroadcast(
            ctx,
            (System.currentTimeMillis() % 100000).toInt(),
            callbackIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or mutableFlag
        )
        mgr.requestPinAppWidget(ComponentName(ctx, sizeDef.cls), null, callback)
    }

    /** Orientation-aware Hi-DPI widget sizing for crisp output on phones & landscape tablets. */
    private fun sizePx(ctx: Context, m: AppWidgetManager, id: Int): Pair<Int, Int> {
        val o = m.getAppWidgetOptions(id)
        val d = ctx.resources.displayMetrics.density.coerceAtLeast(2f)
        val info = m.getAppWidgetInfo(id)
        val isLandscape = ctx.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

        val minW = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0)
        val maxW = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, 0)
        val minH = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0)
        val maxH = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0)

        val wd = if (isLandscape) (if (maxW > 0) maxW else minW) else (if (minW > 0) minW else maxW)
        val hd = if (isLandscape) (if (minH > 0) minH else maxH) else (if (maxH > 0) maxH else minH)

        var w = if (wd > 0) wd * d else (info?.minWidth ?: 300) * d
        var h = if (hd > 0) hd * d else (info?.minHeight ?: 150) * d

        val cap = 1_500_000f
        if (w * h > cap) {
            val s = sqrt(cap / (w * h))
            w *= s
            h *= s
        }
        return w.toInt().coerceAtLeast(240) to h.toInt().coerceAtLeast(120)
    }

    private fun tapIntent(ctx: Context, m: AppWidgetManager, reqCode: Int, widgetId: Int, action: String): PendingIntent {
        val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        if (action in broadcastActions) {
            val provider = m.getAppWidgetInfo(widgetId)?.provider
            val i = Intent(BaseWidgetProvider.ACTION_TAP)
                .setComponent(provider)
                .putExtra("tap", action)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
            return PendingIntent.getBroadcast(ctx, reqCode, i, flags)
        }
        val i = Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return PendingIntent.getActivity(ctx, reqCode, i, flags)
    }
}
