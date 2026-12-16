package com.componentx

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/**
 * Battery-friendly hardware step counter using Android's Sensor.TYPE_STEP_COUNTER.
 * Tracks today's delta cleanly across midnight rollovers and device reboots.
 */
object StepTracker {
    private fun prefs(ctx: Context) = ctx.getSharedPreferences("cx_step_sensor", Context.MODE_PRIVATE)

    fun hasHardwareSensor(ctx: Context): Boolean {
        val sm = ctx.getSystemService(Context.SENSOR_SERVICE) as? SensorManager ?: return false
        return sm.getDefaultSensor(Sensor.TYPE_STEP_COUNTER) != null
    }

    fun hasPermission(ctx: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return true
        return ContextCompat.checkSelfPermission(
            ctx,
            Manifest.permission.ACTIVITY_RECOGNITION
        ) == PackageManager.PERMISSION_GRANTED
    }

    private fun recordCounterReading(ctx: Context, rawCumulative: Float): Int {
        val total = rawCumulative.toInt().coerceAtLeast(0)
        val today = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
        val p = prefs(ctx)
        val savedDate = p.getString("baseline_date", null)
        var baseline = p.getInt("baseline_raw", -1)

        // Reset baseline on first reading, midnight rollover, or device reboot (counter reset < baseline)
        if (savedDate != today || baseline < 0 || total < baseline) {
            baseline = total
            p.edit()
                .putString("baseline_date", today)
                .putInt("baseline_raw", baseline)
                .apply()
        }

        val todaySteps = (total - baseline).coerceAtLeast(0)
        UserData.saveSteps(ctx, todaySteps, UserData.stepsGoal(ctx))
        return todaySteps
    }

    /**
     * One-shot async read of the hardware step counter (unregisters immediately after 1 event or timeout).
     */
    fun syncNow(ctx: Context, timeoutMs: Long = 1500L, onComplete: (Int?) -> Unit = {}) {
        if (!hasHardwareSensor(ctx) || !hasPermission(ctx)) {
            onComplete(null)
            return
        }
        val sm = ctx.getSystemService(Context.SENSOR_SERVICE) as? SensorManager ?: run {
            onComplete(null)
            return
        }
        val sensor = sm.getDefaultSensor(Sensor.TYPE_STEP_COUNTER) ?: run {
            onComplete(null)
            return
        }

        val handler = Handler(Looper.getMainLooper())
        var finished = false
        lateinit var listener: SensorEventListener

        val timeoutRunnable = Runnable {
            if (!finished) {
                finished = true
                runCatching { sm.unregisterListener(listener) }
                onComplete(UserData.steps(ctx))
            }
        }

        listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                if (finished) return
                finished = true
                handler.removeCallbacks(timeoutRunnable)
                runCatching { sm.unregisterListener(this) }
                val raw = event.values.firstOrNull() ?: 0f
                val steps = recordCounterReading(ctx, raw)
                onComplete(steps)
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }

        val registered = runCatching {
            sm.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_NORMAL)
        }.getOrDefault(false)

        if (!registered) {
            onComplete(null)
            return
        }
        handler.postDelayed(timeoutRunnable, timeoutMs)
    }

    /**
     * Blocking one-shot hardware step counter read for WorkManager background refresh.
     */
    fun syncBlocking(ctx: Context, timeoutMs: Long = 1500L): Int? {
        if (!hasHardwareSensor(ctx) || !hasPermission(ctx)) return null
        val latch = CountDownLatch(1)
        val result = AtomicReference<Int?>(null)
        Handler(Looper.getMainLooper()).post {
            syncNow(ctx, timeoutMs) { steps ->
                result.set(steps)
                latch.countDown()
            }
        }
        runCatching { latch.await(timeoutMs + 500L, TimeUnit.MILLISECONDS) }
        return result.get()
    }
}
