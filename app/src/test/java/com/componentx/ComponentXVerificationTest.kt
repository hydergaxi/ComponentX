package com.componentx

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.WorkManager
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ComponentXVerificationTest {

    @Before
    fun initWorkManager() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        runCatching {
            WorkManager.initialize(ctx, Configuration.Builder().build())
        }
    }

    @Test
    fun all160TemplatesParseAndRenderHiDpiContactSheets() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        Templates.invalidate()
        val all = Templates.all(ctx)
        assertEquals("Expected 160 bundled templates", 160, all.size)

        // Verify honest defaults (no hardcoded 6420 steps, 12 streak, or 24° Local)
        assertEquals("Steps must default honestly to 0", 0, UserData.steps(ctx))
        assertEquals("Habit streak must default honestly to 0", 0, UserData.habitStreak(ctx))
        assertEquals("Weather city must default honestly to empty", "", UserData.weatherCity(ctx))
        assertEquals("Weather temp must default honestly to --°", "--°", UserData.weatherTemp(ctx))

        // Verify live system & world clock tokens resolve cleanly
        assertTrue("RAM summary should format GB", Data.value(ctx, "ram_summary").contains("GB"))
        assertTrue("Storage summary should format GB", Data.value(ctx, "storage_summary").contains("GB"))
        assertTrue("Uptime should be non-blank", Data.value(ctx, "uptime").isNotBlank())
        assertTrue("World clock 1 should resolve HH:mm", Data.value(ctx, "world_1_time").contains(":"))
        assertTrue("World clock 2 should resolve HH:mm", Data.value(ctx, "world_2_time").contains(":"))

        val outDir = File(System.getProperty("java.io.tmpdir"), "componentx_contact_sheets").apply { mkdirs() }
        val rendered = mutableListOf<Pair<String, Bitmap>>()

        for (entry in all) {
            val isSquare = entry.spec.recommendedSize in setOf("2×2", "4×4")
            val isPill = entry.spec.recommendedSize in setOf("4×1", "2×1")
            val w = when {
                isSquare -> 520
                isPill -> 640
                else -> 640
            }
            val h = when {
                isSquare -> 520
                isPill -> 220
                else -> 320
            }
            val bmp = Renderer.render(ctx, entry.spec, w, h)
            assertEquals(w, bmp.width)
            assertEquals(h, bmp.height)
            if (entry.spec.bg.opacity > 0.1f) {
                assertNotEquals("Rendered bitmap should not be empty for ${entry.id}", 0, bmp.getPixel(w / 2, h / 2))
            }
            rendered.add("${entry.id} (${entry.spec.name} · ${entry.spec.recommendedSize})" to bmp)
        }

        // Stitch into contact sheets of 10 widgets each (2 columns x 5 rows) for visual QA
        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#E2E8F0")
            textSize = 24f
            isFakeBoldText = true
        }
        rendered.chunked(10).forEachIndexed { sheetIdx, chunk ->
            val sheetW = 1480
            val cellW = 700
            val cellH = 380
            val sheetH = 60 + 5 * (cellH + 24)
            val sheet = Bitmap.createBitmap(sheetW, sheetH, Bitmap.Config.ARGB_8888)
            val c = Canvas(sheet)
            c.drawColor(Color.parseColor("#0B0D12"))

            chunk.forEachIndexed { i, (title, bmp) ->
                val col = i % 2
                val row = i / 2
                val cx = 32f + col * (cellW + 16f)
                val cy = 32f + row * (cellH + 24f)
                c.drawText(title, cx, cy + 22f, labelPaint)

                val maxW = cellW - 24f
                val maxH = cellH - 44f
                val scale = minOf(maxW / bmp.width.toFloat(), maxH / bmp.height.toFloat())
                val dw = (bmp.width * scale).toInt()
                val dh = (bmp.height * scale).toInt()
                val scaled = Bitmap.createScaledBitmap(bmp, dw, dh, true)
                val ox = cx + (maxW - dw) / 2f
                val oy = cy + 34f + (maxH - dh) / 2f
                c.drawBitmap(scaled, ox, oy, null)
            }

            File(outDir, "sheet_${sheetIdx + 1}.png").outputStream().use { fos ->
                sheet.compress(Bitmap.CompressFormat.PNG, 95, fos)
            }
        }

        println("VERIFIED: All ${all.size} templates rendered into visual contact sheets.")
    }

    @Test
    fun promptGeneratorCreatesValidEditableSpecs() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val prompts = listOf(
            "Liquid glass clock with battery ring",
            "Nothing dot-matrix year progress",
            "Transparent minimal stoic quote",
            "4x4 desktop dashboard with checklist"
        )
        prompts.forEach { p ->
            val spec = PromptGenerator.generate(p)
            assertTrue("Prompt '$p' must produce layers", spec.layers.isNotEmpty())
            val bmp = Renderer.render(ctx, spec, 960, 480)
            assertEquals(960, bmp.width)
        }
    }

    @Test
    fun pinningAnyWidgetBindsExactTemplateViaPinReceiverAndOnUpdate() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val mgr = AppWidgetManager.getInstance(ctx)
        val shadowMgr = Shadows.shadowOf(mgr)

        val idA = shadowMgr.createWidget(Widget4x2::class.java, R.layout.widget_image)
        val idB = shadowMgr.createWidget(Widget4x2::class.java, R.layout.widget_image)

        val targetA = "33_liquid_glass_clock"
        Store.setPending(ctx, targetA)
        val pinIntent = Intent(ctx, PinSuccessReceiver::class.java).apply {
            putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, idA)
            putExtra(PinSuccessReceiver.EXTRA_TEMPLATE_ID, targetA)
        }
        PinSuccessReceiver().onReceive(ctx, pinIntent)
        assertEquals("Widget A must bind to Liquid Glass Time", targetA, Store.templateFor(ctx, idA))

        val targetB = "34_nothing_dot_matrix"
        Store.setPending(ctx, targetB)
        Widget4x2().onUpdate(ctx, mgr, intArrayOf(idB))
        assertEquals("Widget B must bind to Nothing Dot Matrix onUpdate", targetB, Store.templateFor(ctx, idB))

        assertEquals("Widget A must retain Liquid Glass Time", targetA, Store.templateFor(ctx, idA))
    }

    @Test
    fun interactiveTapActionsAndCustomQuotesWork() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()

        val startStreak = UserData.habitStreak(ctx)
        Widget4x2().onReceive(ctx, Intent(BaseWidgetProvider.ACTION_TAP).putExtra("tap", "increment_habit"))
        assertEquals(startStreak + 1, UserData.habitStreak(ctx))

        // Verify interactive utilities (water, pomodoro, coin, dice, counter)
        Widget4x2().onReceive(ctx, Intent(BaseWidgetProvider.ACTION_TAP).putExtra("tap", "add_water"))
        assertEquals(250, UserData.waterMl(ctx))
        Widget2x2().onReceive(ctx, Intent(BaseWidgetProvider.ACTION_TAP).putExtra("tap", "toggle_pomo"))
        assertTrue(UserData.pomoRunning(ctx))
        Widget2x2().onReceive(ctx, Intent(BaseWidgetProvider.ACTION_TAP).putExtra("tap", "flip_coin"))
        assertTrue(UserData.coinResult(ctx) in setOf("HEADS", "TAILS"))
        Widget2x2().onReceive(ctx, Intent(BaseWidgetProvider.ACTION_TAP).putExtra("tap", "roll_dice"))
        assertTrue(UserData.diceResult(ctx) in 1..6)
        Widget4x2().onReceive(ctx, Intent(BaseWidgetProvider.ACTION_TAP).putExtra("tap", "inc_counter"))
        assertEquals(1, UserData.counterValue(ctx))

        val added = Quotes.addCustom(ctx, "Build something timeless.", "Builder")
        assertEquals("Build something timeless.", Quotes.current(ctx).text)
        assertEquals("Builder", added.author)

        val doneBefore = UserData.todos(ctx).count { it.done }
        Widget4x2().onReceive(ctx, Intent(BaseWidgetProvider.ACTION_TAP).putExtra("tap", "toggle_todo"))
        val doneAfter = UserData.todos(ctx).count { it.done }
        assertNotEquals(doneBefore, doneAfter)

        val saved = Templates.saveCustom(ctx, WidgetSpec(name = "Test Export", category = "Custom"))
        assertTrue(Templates.all(ctx).any { it.id == saved.id })
        assertTrue(Templates.deleteCustom(ctx, saved.id))
    }

    @Test
    @Config(qualifiers = "w1280dp-h800dp-land-xhdpi")
    fun mainActivityLaunchesCleanlyOnTabletLandscape() {
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        assertNotNull(controller.get())
    }

    @Test
    @Config(qualifiers = "w411dp-h915dp-port-xxhdpi")
    fun mainActivityLaunchesCleanlyOnPhonePortrait() {
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        assertNotNull(controller.get())
    }
}
