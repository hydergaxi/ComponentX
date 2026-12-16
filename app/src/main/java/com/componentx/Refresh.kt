package com.componentx

import android.content.Context
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequest
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import kotlinx.coroutines.runBlocking
import java.util.concurrent.TimeUnit

class RefreshWorker(c: Context, p: WorkerParameters) : Worker(c, p) {
    override fun doWork(): Result {
        val ctx = applicationContext

        // 1. Auto-sync live weather in background (GPS if enabled & permitted, else configured city)
        runCatching {
            runBlocking {
                if (UserData.isWeatherGpsEnabled(ctx) && WeatherFetcher.hasLocationPermission(ctx)) {
                    WeatherFetcher.fetchFromDeviceLocation(ctx).onSuccess { res ->
                        UserData.saveWeather(ctx, res.temp, res.condition, res.city, res.sunrise, res.sunset)
                    }
                } else {
                    val city = UserData.weatherCity(ctx)
                    if (city.isNotBlank()) {
                        WeatherFetcher.fetchCity(city).onSuccess { res ->
                            UserData.saveWeather(ctx, res.temp, res.condition, res.city, res.sunrise, res.sunset)
                        }
                    }
                }
                // Also refresh any placed widgets that have their own custom weather city
                WidgetUpdater.activeWidgets(ctx).forEach { w ->
                    if (UserData.hasWidgetOverrides(ctx, w.widgetId)) {
                        val wCity = UserData.weatherCity(ctx, w.widgetId)
                        val globalCity = UserData.weatherCity(ctx)
                        if (wCity.isNotBlank() && wCity != globalCity) {
                            WeatherFetcher.fetchCity(wCity).onSuccess { res ->
                                UserData.saveWeather(ctx, res.temp, res.condition, res.city, res.sunrise, res.sunset, w.widgetId)
                            }
                        }
                    }
                }
            }
        }

        // 2. Auto-sync hardware step counter if enabled and permitted
        if (UserData.isStepSensorEnabled(ctx) && StepTracker.hasPermission(ctx)) {
            runCatching { StepTracker.syncBlocking(ctx) }
        }

        // 3. Advance quote rotation & re-render all placed widgets
        Quotes.advance(ctx)
        WidgetUpdater.updateAll(ctx)
        return Result.success()
    }
}

object Scheduler {
    fun ensure(ctx: Context, replace: Boolean = false) {
        val interval = UserData.refreshMinutes(ctx)
        val req = PeriodicWorkRequest.Builder(RefreshWorker::class.java, interval, TimeUnit.MINUTES).build()
        val policy = if (replace) ExistingPeriodicWorkPolicy.UPDATE else ExistingPeriodicWorkPolicy.KEEP
        WorkManager.getInstance(ctx).enqueueUniquePeriodicWork("componentx_refresh", policy, req)
    }
}
