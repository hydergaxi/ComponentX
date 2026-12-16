package com.componentx

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.WorkManager
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ComponentXUiScreenshotTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val outDir = File("/working_dir/c_7dcc42cffd2bfdc1/artifacts/file_generation/ttl=63d/intermediate/ui_screenshots_v3").apply { mkdirs() }

    @Before
    fun setup() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        runCatching { WorkManager.initialize(ctx, Configuration.Builder().build()) }
    }

    private fun saveWindow(name: String) {
        rule.mainClock.advanceTimeBy(300)
        rule.waitForIdle()
        val decor = rule.activity.window.decorView
        val w = decor.width.coerceAtLeast(1)
        val h = decor.height.coerceAtLeast(1)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        decor.draw(canvas)
        File(outDir, "$name.png").outputStream().use { fos ->
            bmp.compress(Bitmap.CompressFormat.PNG, 95, fos)
        }
        println("CAPTURED: $name.png (${w}x${h})")
    }

    @Test
    @Config(qualifiers = "w1280dp-h800dp-land-mdpi")
    fun captureTabletLandscapeV3() {
        rule.setContent {
            var style by remember { mutableStateOf(UiStyle.MATERIAL3) }
            var theme by remember { mutableStateOf(ThemeMode.DARK) }
            ComponentXTheme(darkTheme = theme != ThemeMode.LIGHT, uiStyle = style) {
                ComponentXApp(
                    uiStyle = style,
                    themeMode = theme,
                    onSelectUiStyle = { style = it },
                    onSelectThemeMode = { theme = it },
                    incomingUri = null,
                    onConsumeIncomingUri = {}
                )
            }
        }
        saveWindow("v3_tablet_m3_gallery")

        // Check Settings tab (verify v3.0.0 badge never wraps!)
        rule.onNodeWithText("Settings").performClick()
        saveWindow("v3_tablet_m3_settings")

        // Check Studio tab (verify Undo/Redo + Prompt button)
        rule.onNodeWithText("Studio").performClick()
        saveWindow("v3_tablet_m3_studio")

        // Check Data tab (verify Live Weather + Custom Quotes, no duplicate Auto-Refresh)
        rule.onNodeWithText("Data").performClick()
        saveWindow("v3_tablet_m3_data")
    }
}
