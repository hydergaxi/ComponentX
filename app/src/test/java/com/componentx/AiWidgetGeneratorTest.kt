package com.componentx

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AiWidgetGeneratorTest {

    @Test
    fun extractsAndSanitizesFencedJsonWithThinkBlock() {
        val raw = """
            <think>Planning a minimalist clock widget.</think>
            ```json
            {
              "name": "Kyoto Train Clock",
              "recommendedSize": "4x2",
              "imageQuery": "kyoto night train",
              "imageStyle": "wallpaper",
              "bg": { "colors": ["#0E1015", "#181C24"], "radius": 0.99 },
              "layers": [
                { "id": "t1", "type": "text", "text": "{time}", "x": -0.2, "y": 0.15, "w": 1.5, "h": 0.5, "size": 0.4, "bold": true }
              ]
            }
            ```
        """.trimIndent()

        val parsed = AiWidgetGenerator.parseWithImageIntent(raw, "fallback")
        assertNotNull(parsed)
        assertEquals("Kyoto Train Clock", parsed!!.spec.name)
        assertEquals("4×2", parsed.spec.recommendedSize)
        assertEquals("kyoto night train", parsed.imageQuery)
        assertEquals("wallpaper", parsed.imageStyle)
        assertEquals(0.5f, parsed.spec.bg.radius)
        assertEquals(0f, parsed.spec.layers[0].x)
        assertEquals(1f, parsed.spec.layers[0].w)
    }

    @Test
    fun derivesImageQueryWhenModelOmitsIt() {
        val spec = WidgetSpec(
            name = "Spider-Man Clock",
            bg = Background(imageUri = "@user_photo"),
            layers = listOf(Layer(id = "t1", type = "text", text = "{time}"))
        )
        val parsed = AiWidgetGenerator.ParsedAiOutput(spec, "", "wallpaper")
        val q = AiWidgetGenerator.resolveEffectiveImageQuery(
            parsed,
            "Clock Widget with The Amazing Spider-Man Andrew Garfield Background Image"
        )
        assertTrue(q.contains("Spider-Man", ignoreCase = true))
        assertTrue(q.contains("Andrew", ignoreCase = true))

        val bound = AiWidgetGenerator.applyFetchedImage(spec, "/tmp/ai_123.jpg")
        assertEquals("/tmp/ai_123.jpg", bound.bg.imageUri)
        assertTrue(bound.bg.imageOverlay.isNotBlank())
    }

    @Test
    fun parsesWallhavenAndWikimediaResponses() {
        val wh = """{"data":[{"path":"https://w.wallhaven.cc/full/43/wallhaven-43x23y.png","thumbs":{"large":"https://th.wallhaven.cc/lg/43/43x23y.jpg"}}]}"""
        assertEquals("https://w.wallhaven.cc/full/43/wallhaven-43x23y.png", ImageAssetFetcher.extractWallhavenImageUrl(wh))

        val wm = """{"query":{"pages":{"1":{"imageinfo":[{"thumburl":"https://upload.wikimedia.org/tokyo.jpg"}]}}}}"""
        assertEquals("https://upload.wikimedia.org/tokyo.jpg", ImageAssetFetcher.extractWikimediaImageUrl(wm))

        assertEquals(768 to 768, ImageAssetFetcher.dimensionsForSize("2×2"))
        assertEquals(1024 to 576, ImageAssetFetcher.dimensionsForSize("4×2"))
    }

    @Test
    fun rejectsEmptyLayersOrInvalidJson() {
        assertNull(AiWidgetGenerator.parseAndSanitizeSpec("Sorry, I cannot do that.", "test"))
        assertNull(AiWidgetGenerator.parseAndSanitizeSpec("""{"name":"Empty","layers":[]}""", "test"))
    }

    @Test
    fun normalizesCustomBaseUrls() {
        assertEquals(
            "https://api.llm7.io/v1/chat/completions",
            AiWidgetGenerator.normalizeCompletionsUrl("https://api.llm7.io/v1/")
        )
        assertEquals(
            "https://api.kilo.ai/api/gateway/chat/completions",
            AiWidgetGenerator.normalizeCompletionsUrl("https://api.kilo.ai/api/gateway/chat/completions")
        )
        assertTrue(AiWidgetGenerator.extractJsonObject("prefix {\"a\":1} suffix") == "{\"a\":1}")
    }
}
