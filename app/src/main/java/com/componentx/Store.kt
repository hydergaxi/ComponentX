package com.componentx

import android.content.Context

/**
 * Persists widgetId -> templateId mappings and pending pin selections.
 * Uses commit() for pending/assign so immediate broadcast receivers always see the latest value.
 */
object Store {
    private const val DEFAULT = "14_swiss_grid_clock"
    private fun p(ctx: Context) = ctx.getSharedPreferences("componentx_store", Context.MODE_PRIVATE)

    fun hasTemplate(ctx: Context, widgetId: Int): Boolean =
        p(ctx).contains("w_$widgetId")

    fun templateFor(ctx: Context, widgetId: Int): String =
        p(ctx).getString("w_$widgetId", null) ?: DEFAULT

    fun assign(ctx: Context, widgetId: Int, template: String) {
        p(ctx).edit().putString("w_$widgetId", template).commit()
    }

    fun remove(ctx: Context, widgetId: Int) {
        p(ctx).edit().remove("w_$widgetId").apply()
    }

    /** Stores the template the user is currently pinning (valid for 2 minutes). */
    fun setPending(ctx: Context, template: String?) {
        val e = p(ctx).edit()
        if (template == null) e.remove("pending").remove("pending_t")
        else e.putString("pending", template).putLong("pending_t", System.currentTimeMillis())
        e.commit()
    }

    /** Reads pending template without clearing if still fresh. */
    fun peekPending(ctx: Context): String? {
        val t = p(ctx).getString("pending", null)
        val at = p(ctx).getLong("pending_t", 0L)
        return if (t != null && System.currentTimeMillis() - at < 120_000L) t else null
    }

    /** Reads and clears the pending template. */
    fun takePending(ctx: Context): String? {
        val t = peekPending(ctx)
        if (t != null) setPending(ctx, null)
        return t
    }
}
