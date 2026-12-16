package com.componentx

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class AiBuildResult(
    val spec: WidgetSpec,
    val source: String,
    val usedAi: Boolean,
    val imageAttached: Boolean = false
)

/**
 * OpenAI-compatible AI widget generator with automatic background/photo fetching.
 * Silently routes across zero-auth free cloud gateways by default, supports optional
 * custom OpenAI-compatible BYOK endpoints, and falls back to the local builder if offline.
 */
object AiWidgetGenerator {

    private data class Endpoint(
        val label: String,
        val chatCompletionsUrl: String,
        val model: String,
        val apiKey: String
    )

    internal data class ParsedAiOutput(
        val spec: WidgetSpec,
        val imageQuery: String,
        val imageStyle: String
    )

    private const val KILO_URL = "https://api.kilo.ai/api/gateway/chat/completions"
    private const val KILO_MODEL = "kilo-auto/free"

    private const val LLM7_URL = "https://api.llm7.io/v1/chat/completions"
    private const val LLM7_MODEL = "default"

    private val SYSTEM_PROMPT = (
        "Output ONLY raw JSON for an Android widget: " +
        "{\"name\":\"Title\",\"recommendedSize\":\"4×2\",\"materialYou\":false," +
        "\"imageQuery\":\"\",\"imageStyle\":\"wallpaper\"," +
        "\"bg\":{\"colors\":[\"#111520\",\"#090B12\"],\"angle\":315,\"radius\":0.18,\"opacity\":1.0,\"glass\":false,\"shape\":\"rounded\",\"stroke\":\"#33FFFFFF\",\"strokeWidth\":1.2,\"imageUri\":\"\",\"imageOverlay\":\"\"}," +
        "\"layers\":[{\"id\":\"l1\",\"type\":\"text\",\"x\":0.07,\"y\":0.15,\"w\":0.86,\"h\":0.4,\"color\":\"#FFFFFF\",\"text\":\"{time}\",\"size\":0.34,\"font\":\"sans\",\"bold\":true,\"align\":\"start\",\"valign\":\"center\",\"maxLines\":1}]}. " +
        "x,y,w,h,size,radius are 0.0..1.0. " +
        "Types: text,rect,circle,ring,progress,dots,clock,icon,image,horizon,weekstrip,waveform,led,flipclock,batterycell. " +
        "If the user wants a background image, wallpaper, movie, character, anime, or photo, set imageQuery to clean 2-5 word search terms (e.g. \"andrew garfield spider man\"), imageStyle to \"wallpaper\" (real/movie/anime) or \"art\" (abstract/generated), bg.imageUri=\"@user_photo\", and bg.imageOverlay=\"#55000000\" for readable text. " +
        "For Material You set materialYou=true and use @dynamic_bg,@dynamic_bg2,@dynamic_accent,@dynamic_text,@dynamic_muted,@dynamic_stroke. " +
        "Tokens: {time},{day},{month_short},{weekday},{weather_temp},{weather_city},{weather_cond},{battery},{steps},{next_event},{next_event_time},{next_event_rel},{quote},{author},{todo_1},{todo_2},{habit_streak_label}."
    )

    suspend fun generate(
        ctx: Context,
        rawPrompt: String,
        useCloudAi: Boolean = true,
        onStage: (String) -> Unit = {}
    ): AiBuildResult = withContext(Dispatchers.IO) {
        val cleanPrompt = rawPrompt.trim()
        if (!useCloudAi || cleanPrompt.isBlank()) {
            return@withContext AiBuildResult(
                spec = PromptGenerator.generate(cleanPrompt),
                source = "Offline Builder",
                usedAi = false
            )
        }

        withContext(Dispatchers.Main) { onStage("Designing...") }

        var chosen: ParsedAiOutput? = null
        var chosenSource = "ComponentX AI"

        val endpoints = buildEndpoints(ctx)
        for (ep in endpoints) {
            val parsed = runCatching {
                val reply = callOpenAiCompatible(ep, cleanPrompt)
                parseWithImageIntent(reply, cleanPrompt)
            }.getOrNull()
            if (parsed != null) {
                chosen = parsed
                chosenSource = ep.label
                break
            }
        }

        if (chosen == null) {
            return@withContext AiBuildResult(
                spec = PromptGenerator.generate(cleanPrompt),
                source = "Offline Fallback",
                usedAi = false
            )
        }

        val resolvedQuery = resolveEffectiveImageQuery(chosen, cleanPrompt)
        if (resolvedQuery.isNotBlank()) {
            withContext(Dispatchers.Main) { onStage("Fetching image...") }
            val localPhoto = ImageAssetFetcher.fetchAndCache(
                ctx = ctx,
                query = resolvedQuery,
                style = chosen.imageStyle.ifBlank { "wallpaper" },
                sizeLabel = chosen.spec.recommendedSize
            )
            if (!localPhoto.isNullOrBlank()) {
                return@withContext AiBuildResult(
                    spec = applyFetchedImage(chosen.spec, localPhoto),
                    source = chosenSource,
                    usedAi = true,
                    imageAttached = true
                )
            }
        }

        AiBuildResult(
            spec = chosen.spec,
            source = chosenSource,
            usedAi = true,
            imageAttached = false
        )
    }

    internal fun resolveEffectiveImageQuery(parsed: ParsedAiOutput, rawPrompt: String): String {
        if (parsed.imageQuery.isNotBlank()) return parsed.imageQuery.trim()
        val p = rawPrompt.lowercase()
        val asksForImage = listOf("wallpaper", "background", "image", "photo", "picture", "poster", "artwork").any { it in p }
        val specUsesPhoto = parsed.spec.bg.imageUri == "@user_photo" ||
            parsed.spec.layers.any { it.type == "image" && (it.imageUri.isBlank() || it.imageUri == "@user_photo") }
        return if (asksForImage || specUsesPhoto) {
            ImageAssetFetcher.deriveImageQueryFromPrompt(rawPrompt)
        } else {
            ""
        }
    }

    internal fun applyFetchedImage(spec: WidgetSpec, localPath: String): WidgetSpec {
        val hasImageLayer = spec.layers.any {
            it.type == "image" && (it.imageUri.isBlank() || it.imageUri == "@user_photo")
        }
        return if (hasImageLayer && spec.bg.imageUri != "@user_photo") {
            var replaced = false
            val updatedLayers = spec.layers.map { l ->
                if (!replaced && l.type == "image" && (l.imageUri.isBlank() || l.imageUri == "@user_photo")) {
                    replaced = true
                    l.copy(imageUri = localPath)
                } else l
            }
            spec.copy(layers = updatedLayers)
        } else {
            val overlay = spec.bg.imageOverlay.ifBlank { "#4D000000" }
            spec.copy(bg = spec.bg.copy(imageUri = localPath, imageOverlay = overlay))
        }
    }

    private fun buildEndpoints(ctx: Context): List<Endpoint> {
        val out = mutableListOf<Endpoint>()
        val customUrl = UserData.aiBaseUrl(ctx).trim()
        if (customUrl.isNotBlank()) {
            val normalizedUrl = normalizeCompletionsUrl(customUrl)
            val customModel = UserData.aiModel(ctx).trim().ifBlank { "default" }
            val customKey = UserData.aiApiKey(ctx).trim()
            out += Endpoint("Custom AI", normalizedUrl, customModel, customKey)
        }
        out += Endpoint("ComponentX AI", KILO_URL, KILO_MODEL, "")
        out += Endpoint("ComponentX AI", LLM7_URL, LLM7_MODEL, "unused")
        return out
    }

    internal fun normalizeCompletionsUrl(baseUrl: String): String {
        val trimmed = baseUrl.trim().trimEnd('/')
        return if (trimmed.endsWith("/chat/completions")) trimmed
        else "$trimmed/chat/completions"
    }

    private fun callOpenAiCompatible(ep: Endpoint, userPrompt: String): String {
        val body = JSONObject().apply {
            put("model", ep.model)
            put("temperature", 0.4)
            put("response_format", JSONObject().put("type", "json_object"))
            put(
                "messages",
                JSONArray().apply {
                    put(JSONObject().put("role", "system").put("content", SYSTEM_PROMPT))
                    put(JSONObject().put("role", "user").put("content", userPrompt))
                }
            )
        }.toString()

        val conn = (URL(ep.chatCompletionsUrl).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 12000
            readTimeout = 42000
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Accept", "application/json")
            if (ep.apiKey.isNotBlank()) {
                setRequestProperty("Authorization", "Bearer ${ep.apiKey}")
            }
        }

        try {
            conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val raw = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            require(code in 200..299) { "HTTP $code" }
            val root = JSONObject(raw)
            val choices = root.getJSONArray("choices")
            require(choices.length() > 0) { "Empty choices" }
            val message = choices.getJSONObject(0).getJSONObject("message")
            val content = message.optString("content", "").trim()
            require(content.isNotBlank()) { "Empty content" }
            return content
        } finally {
            conn.disconnect()
        }
    }

    internal fun extractJsonObject(raw: String): String? {
        val withoutThink = raw.replace(Regex("(?s)<think>.*?</think>"), "").trim()
        val unfenced = withoutThink
            .replace(Regex("(?s)^```(?:json)?\\s*"), "")
            .replace(Regex("(?s)\\s*```$"), "")
            .trim()
        val start = unfenced.indexOf('{')
        val end = unfenced.lastIndexOf('}')
        if (start < 0 || end <= start) return null
        return unfenced.substring(start, end + 1)
    }

    internal fun parseWithImageIntent(rawModelReply: String, fallbackTitle: String): ParsedAiOutput? {
        val jsonStr = extractJsonObject(rawModelReply) ?: return null
        val spec = parseAndSanitizeSpec(jsonStr, fallbackTitle) ?: return null
        val obj = runCatching { JSONObject(jsonStr) }.getOrNull()
        val imgQuery = obj?.optString("imageQuery", "").orEmpty().trim()
        val imgStyle = obj?.optString("imageStyle", "wallpaper").orEmpty().trim().ifBlank { "wallpaper" }
        return ParsedAiOutput(spec, imgQuery, imgStyle)
    }

    internal fun parseAndSanitizeSpec(rawModelReply: String, fallbackTitle: String): WidgetSpec? {
        val jsonStr = extractJsonObject(rawModelReply) ?: return null
        val decoded = runCatching {
            Templates.json.decodeFromString(WidgetSpec.serializer(), jsonStr)
        }.getOrNull() ?: return null

        if (decoded.layers.isEmpty()) return null

        val validSize = when (decoded.recommendedSize.replace("x", "×").trim()) {
            "2×1", "2×2", "4×1", "4×2", "4×4" -> decoded.recommendedSize.replace("x", "×").trim()
            else -> "4×2"
        }

        val safeBg = decoded.bg.copy(
            colors = decoded.bg.colors.ifEmpty { listOf("#141824", "#0C0F18") },
            radius = decoded.bg.radius.coerceIn(0f, 0.5f),
            opacity = decoded.bg.opacity.coerceIn(0f, 1f),
            strokeWidth = decoded.bg.strokeWidth.coerceIn(0f, 8f)
        )

        val safeLayers = decoded.layers.take(24).mapIndexed { idx, l ->
            l.copy(
                id = l.id.ifBlank { "ai_${idx + 1}" },
                x = l.x.coerceIn(0f, 0.96f),
                y = l.y.coerceIn(0f, 0.96f),
                w = l.w.coerceIn(0.02f, 1f),
                h = l.h.coerceIn(0.02f, 1f),
                size = l.size.coerceIn(0.03f, 0.7f),
                radius = l.radius.coerceIn(0f, 0.5f),
                strokeWidth = l.strokeWidth.coerceIn(0.5f, 36f),
                maxLines = l.maxLines.coerceIn(1, 6),
                cols = l.cols.coerceIn(2, 30),
                rows = l.rows.coerceIn(1, 10)
            )
        }

        val cleanName = decoded.name.trim().take(28).ifBlank {
            fallbackTitle.trim().take(24).ifBlank { "AI Widget" }
        }

        return decoded.copy(
            version = 2,
            name = cleanName,
            category = "Custom",
            recommendedSize = validSize,
            bg = safeBg,
            layers = safeLayers
        )
    }
}
