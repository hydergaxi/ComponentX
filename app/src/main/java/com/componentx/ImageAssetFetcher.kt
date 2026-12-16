package com.componentx

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.math.max

/**
 * Silent, zero-auth 3-tier image asset router for AI-generated widgets.
 * Downloads, downscales (max 1080px), and caches images locally in filesDir/photos/
 * so widgets render fast and 100% offline on the Android home screen.
 */
object ImageAssetFetcher {

    private const val USER_AGENT = "ComponentX/1.0 (Android)"
    private const val MAX_BYTES = 10 * 1024 * 1024
    private const val MAX_EDGE = 1080

    suspend fun fetchAndCache(
        ctx: Context,
        query: String,
        style: String = "wallpaper",
        sizeLabel: String = "4×2"
    ): String? = withContext(Dispatchers.IO) {
        val clean = query.trim()
        if (clean.isBlank()) return@withContext null

        val isArt = style.equals("art", ignoreCase = true)
        val (targetW, targetH) = dimensionsForSize(sizeLabel)

        val candidates: List<() -> ByteArray?> = if (isArt) {
            listOf(
                { fetchPollinationsBytes(clean, targetW, targetH) },
                { fetchWallhavenBytes(clean) },
                { fetchWikimediaBytes(clean) }
            )
        } else {
            listOf(
                { fetchWallhavenBytes(clean) },
                { fetchWikimediaBytes(clean) },
                { fetchPollinationsBytes("$clean cinematic wallpaper", targetW, targetH) }
            )
        }

        for (fetcher in candidates) {
            val bytes = runCatching { fetcher() }.getOrNull()
            if (bytes != null && bytes.size > 1024) {
                val saved = saveDownscaledJpeg(ctx, bytes)
                if (saved != null) return@withContext saved
            }
        }
        null
    }

    internal fun dimensionsForSize(sizeLabel: String): Pair<Int, Int> = when (sizeLabel.replace("x", "×").trim()) {
        "2×2", "4×4" -> 768 to 768
        "4×1" -> 1024 to 384
        else -> 1024 to 576
    }

    internal fun extractWallhavenImageUrl(jsonStr: String): String? {
        val data = runCatching { JSONObject(jsonStr).optJSONArray("data") }.getOrNull() ?: return null
        for (i in 0 until data.length()) {
            val item = data.optJSONObject(i) ?: continue
            val thumbs = item.optJSONObject("thumbs")
            val large = thumbs?.optString("large").orEmpty()
            val orig = thumbs?.optString("original").orEmpty()
            val path = item.optString("path").orEmpty()
            // Prefer full-res wallpaper (downscaled locally to <=1080px) with thumbnail fallback
            val pick = listOf(path, orig, large).firstOrNull { it.startsWith("http") }
            if (pick != null) return pick
        }
        return null
    }

    internal fun extractWikimediaImageUrl(jsonStr: String): String? {
        val pages = runCatching {
            JSONObject(jsonStr).optJSONObject("query")?.optJSONObject("pages")
        }.getOrNull() ?: return null
        val keys = pages.keys()
        while (keys.hasNext()) {
            val page = pages.optJSONObject(keys.next()) ?: continue
            val info = page.optJSONArray("imageinfo")?.optJSONObject(0) ?: continue
            val url = info.optString("thumburl").ifBlank { info.optString("url") }
            val lower = url.lowercase()
            if (url.startsWith("http") &&
                (lower.contains(".jpg") || lower.contains(".jpeg") || lower.contains(".png") || lower.contains(".webp"))
            ) {
                return url
            }
        }
        return null
    }

    internal fun deriveImageQueryFromPrompt(prompt: String): String {
        val stop = setOf(
            "a", "an", "the", "with", "and", "for", "of", "in", "on", "to",
            "widget", "clock", "weather", "battery", "calendar", "quote", "steps",
            "background", "wallpaper", "image", "photo", "picture", "poster",
            "minimal", "dark", "light", "glass", "style", "layout", "design", "4x2", "4x4", "2x2", "2x1", "4x1"
        )
        val words = prompt.replace(Regex("[^A-Za-z0-9\\s-]"), " ")
            .split(Regex("\\s+"))
            .filter { it.length > 1 && it.lowercase() !in stop }
        return words.take(5).joinToString(" ").trim()
    }

    private fun fetchWallhavenBytes(query: String): ByteArray? {
        val queriesToTry = buildList {
            add(query)
            val words = query.split(Regex("\\s+")).filter { it.isNotBlank() }
            if (words.size > 3) add(words.take(3).joinToString(" "))
            if (words.size > 2) add(words.takeLast(2).joinToString(" "))
        }.distinct()

        for (q in queriesToTry) {
            val enc = URLEncoder.encode(q, "UTF-8")
            val apiUrl = "https://wallhaven.cc/api/v1/search?q=$enc&purity=100&sorting=relevance"
            val json = httpGetText(apiUrl) ?: continue
            val imgUrl = extractWallhavenImageUrl(json) ?: continue
            val bytes = httpGetBytes(imgUrl)
            if (bytes != null && bytes.size > 1024) return bytes
        }
        return null
    }

    private fun fetchWikimediaBytes(query: String): ByteArray? {
        val enc = URLEncoder.encode(query, "UTF-8")
        val apiUrl = "https://commons.wikimedia.org/w/api.php?action=query&generator=search" +
            "&gsrsearch=$enc&gsrnamespace=6&gsrlimit=6&prop=imageinfo&iiprop=url&iiurlwidth=960&format=json"
        val json = httpGetText(apiUrl) ?: return null
        val imgUrl = extractWikimediaImageUrl(json) ?: return null
        return httpGetBytes(imgUrl)
    }

    private fun fetchPollinationsBytes(prompt: String, width: Int, height: Int): ByteArray? {
        val enc = URLEncoder.encode(prompt, "UTF-8").replace("+", "%20")
        val url = "https://image.pollinations.ai/prompt/$enc?width=$width&height=$height&nologo=true"
        return httpGetBytes(url, readTimeoutMs = 24000)
    }

    private fun httpGetText(urlStr: String, readTimeoutMs: Int = 10000): String? {
        val bytes = httpGetBytes(urlStr, readTimeoutMs) ?: return null
        return bytes.toString(Charsets.UTF_8)
    }

    private fun httpGetBytes(urlStr: String, readTimeoutMs: Int = 14000): ByteArray? {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 9000
            readTimeout = readTimeoutMs
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", USER_AGENT)
            setRequestProperty("Accept", "application/json, image/*")
        }
        return try {
            val code = conn.responseCode
            if (code !in 200..299) return null
            conn.inputStream.use { input ->
                val out = ByteArrayOutputStream()
                val buf = ByteArray(8192)
                var total = 0
                while (true) {
                    val n = input.read(buf)
                    if (n <= 0) break
                    total += n
                    if (total > MAX_BYTES) return null
                    out.write(buf, 0, n)
                }
                out.toByteArray()
            }
        } catch (_: Throwable) {
            null
        } finally {
            conn.disconnect()
        }
    }

    private fun saveDownscaledJpeg(ctx: Context, rawBytes: ByteArray): String? = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, bounds)
        val w = bounds.outWidth
        val h = bounds.outHeight
        if (w <= 0 || h <= 0) return null

        var sample = 1
        while (max(w / sample, h / sample) > MAX_EDGE * 2) sample *= 2
        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
        val decoded = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, decodeOpts) ?: return null

        val longest = max(decoded.width, decoded.height)
        val finalBmp = if (longest > MAX_EDGE) {
            val scale = MAX_EDGE.toFloat() / longest.toFloat()
            val scaled = Bitmap.createScaledBitmap(
                decoded,
                (decoded.width * scale).toInt().coerceAtLeast(1),
                (decoded.height * scale).toInt().coerceAtLeast(1),
                true
            )
            if (scaled !== decoded) decoded.recycle()
            scaled
        } else {
            decoded
        }

        val dir = File(ctx.filesDir, "photos").apply { mkdirs() }
        val dest = File(dir, "ai_${System.currentTimeMillis()}.jpg")
        dest.outputStream().use { out ->
            finalBmp.compress(Bitmap.CompressFormat.JPEG, 88, out)
        }
        finalBmp.recycle()
        dest.absolutePath
    }.getOrNull()
}
