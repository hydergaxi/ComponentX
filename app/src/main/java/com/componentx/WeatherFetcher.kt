package com.componentx

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.math.roundToInt

data class WeatherResult(
    val city: String,
    val temp: String,
    val condition: String,
    val sunrise: String = "",
    val sunset: String = "",
    val lat: Double = Double.NaN,
    val lon: Double = Double.NaN
)

/**
 * Zero-dependency, API-key-free live weather + exact sunrise/sunset fetcher powered by Open-Meteo
 * with high-accuracy Android Fused/GPS auto-location (same provider tier used by Google apps).
 */
object WeatherFetcher {

    fun hasLocationPermission(ctx: Context): Boolean =
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    fun hasFineLocationPermission(ctx: Context): Boolean =
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    suspend fun fetchCity(cityQuery: String): Result<WeatherResult> = withContext(Dispatchers.IO) {
        runCatching {
            val clean = cityQuery.trim()
            require(clean.isNotBlank()) { "Enter a city name" }
            val encoded = URLEncoder.encode(clean, "UTF-8")
            // Fetch top 5 matches and pick the highest-population city so ambiguous names never match tiny islands
            val geoJson = httpGet("https://geocoding-api.open-meteo.com/v1/search?name=$encoded&count=5&language=en&format=json")
            val results = JSONObject(geoJson).optJSONArray("results")
            require(results != null && results.length() > 0) { "City not found" }

            var bestPlace = results.getJSONObject(0)
            var bestPop = bestPlace.optLong("population", -1L)
            for (i in 1 until results.length()) {
                val cand = results.getJSONObject(i)
                val pop = cand.optLong("population", -1L)
                if (pop > bestPop) {
                    bestPop = pop
                    bestPlace = cand
                }
            }
            val lat = bestPlace.getDouble("latitude")
            val lon = bestPlace.getDouble("longitude")
            val resolvedName = bestPlace.optString("name", clean)
            fetchForecast(lat, lon, resolvedName)
        }
    }

    suspend fun fetchByCoordinates(lat: Double, lon: Double, label: String): Result<WeatherResult> = withContext(Dispatchers.IO) {
        runCatching {
            fetchForecast(lat, lon, label)
        }
    }

    suspend fun fetchFromDeviceLocation(ctx: Context): Result<WeatherResult> = withContext(Dispatchers.IO) {
        runCatching {
            require(hasLocationPermission(ctx)) { "Location permission required" }
            val loc = resolveHighAccuracyLocation(ctx)
            require(loc != null) { "Location unavailable. Turn on Location in device settings." }
            val cityName = reverseGeocodeCity(ctx, loc.latitude, loc.longitude)
                ?: String.format(Locale.US, "%.2f, %.2f", loc.latitude, loc.longitude)
            fetchForecast(loc.latitude, loc.longitude, cityName)
        }
    }

    private fun fetchForecast(lat: Double, lon: Double, cityName: String): WeatherResult {
        val wxJson = httpGet(
            "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon&current=temperature_2m,weather_code&daily=sunrise,sunset&forecast_days=1&timezone=auto"
        )
        val root = JSONObject(wxJson)
        val current = root.getJSONObject("current")
        val tempC = current.getDouble("temperature_2m").roundToInt()
        val code = current.optInt("weather_code", 0)
        val daily = root.optJSONObject("daily")
        val riseRaw = daily?.optJSONArray("sunrise")?.optString(0).orEmpty()
        val setRaw = daily?.optJSONArray("sunset")?.optString(0).orEmpty()
        return WeatherResult(
            city = cityName,
            temp = "${tempC}°",
            condition = wmoCondition(code),
            sunrise = formatIsoTime12(riseRaw),
            sunset = formatIsoTime12(setRaw),
            lat = lat,
            lon = lon
        )
    }

    private fun formatIsoTime12(iso: String): String {
        val tIdx = iso.indexOf('T')
        if (tIdx < 0 || iso.length < tIdx + 6) return ""
        val hhmm = iso.substring(tIdx + 1, tIdx + 6)
        val parts = hhmm.split(":")
        val h24 = parts.getOrNull(0)?.toIntOrNull() ?: return ""
        val mm = parts.getOrNull(1)?.toIntOrNull() ?: return ""
        val ampm = if (h24 < 12) "AM" else "PM"
        val h12 = if (h24 % 12 == 0) 12 else h24 % 12
        return String.format(Locale.US, "%02d:%02d %s", h12, mm, ampm)
    }

    /**
     * Requests a fresh high-accuracy Fused/GPS location fix first (matching Google apps' accuracy),
     * falling back to the most accurate recent cached location only if a fresh fix times out.
     */
    @SuppressLint("MissingPermission")
    private suspend fun resolveHighAccuracyLocation(ctx: Context): Location? {
        val lm = ctx.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null
        val fine = hasFineLocationPermission(ctx)

        // 1. Prefer a fresh Fused / GPS / Network fix on Android 11+ (API 30+)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val orderedProviders = buildList {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && lm.isProviderEnabled(LocationManager.FUSED_PROVIDER)) {
                    add(LocationManager.FUSED_PROVIDER)
                }
                if (fine && lm.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                    add(LocationManager.GPS_PROVIDER)
                }
                if (lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) {
                    add(LocationManager.NETWORK_PROVIDER)
                }
            }
            for (provider in orderedProviders) {
                val fresh = withTimeoutOrNull(5500L) {
                    suspendCancellableCoroutine<Location?> { cont ->
                        val cs = CancellationSignal()
                        cont.invokeOnCancellation { cs.cancel() }
                        runCatching {
                            lm.getCurrentLocation(provider, cs, ctx.mainExecutor) { loc ->
                                if (cont.isActive) cont.resume(loc)
                            }
                        }.onFailure {
                            if (cont.isActive) cont.resume(null)
                        }
                    }
                }
                if (fresh != null) return fresh
            }
        }

        // 2. Fallback: pick best recent cached fix (preferring tighter accuracy)
        val candidates = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) add(LocationManager.FUSED_PROVIDER)
            if (fine) add(LocationManager.GPS_PROVIDER)
            add(LocationManager.NETWORK_PROVIDER)
            add(LocationManager.PASSIVE_PROVIDER)
        }.mapNotNull { p -> runCatching { lm.getLastKnownLocation(p) }.getOrNull() }

        return candidates.minByOrNull { loc ->
            val ageMin = ((System.currentTimeMillis() - loc.time).coerceAtLeast(0L)) / 60_000f
            val acc = if (loc.hasAccuracy()) loc.accuracy else 2000f
            acc + ageMin * 25f
        }
    }

    @Suppress("DEPRECATION")
    private fun reverseGeocodeCity(ctx: Context, lat: Double, lon: Double): String? {
        // 1. Android Geocoder first (uses Google's own reverse-geocoding database on GMS devices)
        val androidCity = runCatching {
            if (Geocoder.isPresent()) {
                val geocoder = Geocoder(ctx, Locale.getDefault())
                val addr = geocoder.getFromLocation(lat, lon, 1)?.firstOrNull()
                addr?.locality?.takeIf { it.isNotBlank() }
                    ?: addr?.subAdminArea?.takeIf { it.isNotBlank() }
                    ?: addr?.adminArea?.takeIf { it.isNotBlank() }
            } else null
        }.getOrNull()
        if (!androidCity.isNullOrBlank()) return androidCity

        // 2. Fallback to BigDataCloud city-level reverse geocoding if Geocoder is unavailable
        return runCatching {
            val raw = httpGet("https://api.bigdatacloud.net/data/reverse-geocode-client?latitude=$lat&longitude=$lon&localityLanguage=en")
            val obj = JSONObject(raw)
            obj.optString("city").takeIf { it.isNotBlank() }
                ?: obj.optString("locality").takeIf { it.isNotBlank() }
                ?: obj.optString("principalSubdivision").takeIf { it.isNotBlank() }
        }.getOrNull()
    }

    private fun httpGet(urlStr: String): String {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 7000
            readTimeout = 7000
            setRequestProperty("Accept", "application/json")
        }
        try {
            val code = conn.responseCode
            require(code in 200..299) { "HTTP $code" }
            return conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    private fun wmoCondition(code: Int): String = when (code) {
        0 -> "Clear"
        1 -> "Mostly Clear"
        2 -> "Partly Cloudy"
        3 -> "Overcast"
        45, 48 -> "Foggy"
        51, 53, 55, 56, 57 -> "Drizzle"
        61, 63, 65, 66, 67 -> "Rain"
        71, 73, 75, 77 -> "Snow"
        80, 81, 82 -> "Showers"
        85, 86 -> "Snow Showers"
        95, 96, 99 -> "Thunderstorm"
        else -> "Clear"
    }
}
