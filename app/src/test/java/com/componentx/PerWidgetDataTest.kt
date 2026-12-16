package com.componentx

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PerWidgetDataTest {

    @Test
    fun perWidgetOverridesIsolateInstancesAndFallbackToGlobal() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()

        // Set Global Defaults
        UserData.savePhotoCaption(ctx, "Global Sunset")
        UserData.saveHabit(ctx, "Global Habit", 3, 30)
        UserData.saveWeather(ctx, "-4°", "Clear", "Srinagar")
        UserData.saveTodos(ctx, listOf(TodoItem(1, "Global Task", false)))

        // Widget 101 and Widget 102 inherit Global Defaults initially
        assertEquals("Global Sunset", Data.resolve(ctx, "{photo_caption}", widgetId = 101))
        assertEquals("Srinagar", Data.resolve(ctx, "{weather_city}", widgetId = 102))
        assertFalse(UserData.hasWidgetOverrides(ctx, 101))

        // Customize Widget 101 independently
        UserData.savePhotoCaption(ctx, "Tokyo Trip", widgetId = 101)
        UserData.saveHabit(ctx, "Morning Run", 12, 30, widgetId = 101)
        UserData.saveWeather(ctx, "18°", "Sunny", "Tokyo", widgetId = 101)
        UserData.saveTodos(ctx, listOf(TodoItem(10, "Pack passport", false)), widgetId = 101)
        Quotes.setIndex(ctx, 4, widgetId = 101)

        // Customize Widget 102 independently
        UserData.savePhotoCaption(ctx, "Family Photo", widgetId = 102)
        UserData.saveHabit(ctx, "Read 20 Pages", 5, 20, widgetId = 102)
        Quotes.setIndex(ctx, 9, widgetId = 102)

        // Verify strict isolation
        assertEquals("Tokyo Trip", Data.resolve(ctx, "{photo_caption}", widgetId = 101))
        assertEquals("Family Photo", Data.resolve(ctx, "{photo_caption}", widgetId = 102))
        assertEquals("Global Sunset", Data.resolve(ctx, "{photo_caption}", widgetId = null))

        assertEquals("Morning Run", Data.resolve(ctx, "{habit_name}", widgetId = 101))
        assertEquals("12", Data.resolve(ctx, "{habit_streak}", widgetId = 101))
        assertEquals("Read 20 Pages", Data.resolve(ctx, "{habit_name}", widgetId = 102))
        assertEquals("5", Data.resolve(ctx, "{habit_streak}", widgetId = 102))

        // Incrementing Widget 101 must not affect Widget 102 or Global
        UserData.incrementHabit(ctx, widgetId = 101)
        assertEquals(13, UserData.habitStreak(ctx, widgetId = 101))
        assertEquals(5, UserData.habitStreak(ctx, widgetId = 102))
        assertEquals(3, UserData.habitStreak(ctx, widgetId = null))

        // Weather: 101 has Tokyo, 102 still falls back to Srinagar
        assertEquals("Tokyo", Data.resolve(ctx, "{weather_city}", widgetId = 101))
        assertEquals("Srinagar", Data.resolve(ctx, "{weather_city}", widgetId = 102))

        // Quotes: 101 and 102 are independent
        assertEquals(Quotes.all(ctx)[4].text, Data.resolve(ctx, "{quote}", widgetId = 101))
        assertEquals(Quotes.all(ctx)[9].text, Data.resolve(ctx, "{quote}", widgetId = 102))

        // Reset Widget 101 restores Global Defaults cleanly
        assertTrue(UserData.hasWidgetOverrides(ctx, 101))
        UserData.clearWidgetOverrides(ctx, 101)
        Quotes.clearWidget(ctx, 101)
        assertFalse(UserData.hasWidgetOverrides(ctx, 101))
        assertEquals("Global Sunset", Data.resolve(ctx, "{photo_caption}", widgetId = 101))
        assertEquals("Srinagar", Data.resolve(ctx, "{weather_city}", widgetId = 101))
    }
}
