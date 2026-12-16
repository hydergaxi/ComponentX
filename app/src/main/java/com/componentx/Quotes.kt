package com.componentx

import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlin.random.Random

@Serializable
data class Quote(val text: String, val author: String, val source: String = "Personal", val category: String = "Custom")

object Quotes {
    private val json = Json { ignoreUnknownKeys = true }

    val builtIn = listOf(
        Quote("What stands in the way becomes the way.", "Marcus Aurelius", "Meditations", "Stoic"),
        Quote("Waste no more time arguing about what a good man should be. Be one.", "Marcus Aurelius", "Meditations", "Stoic"),
        Quote("You have power over your mind—not outside events. Realize this, and you will find strength.", "Marcus Aurelius", "Meditations", "Stoic"),
        Quote("We suffer more often in imagination than in reality.", "Seneca", "Letters to Lucilius", "Stoic"),
        Quote("Luck is what happens when preparation meets opportunity.", "Seneca", "Letters to Lucilius", "Stoic"),
        Quote("It's not what happens to you, but how you react to it that matters.", "Epictetus", "Enchiridion", "Stoic"),
        Quote("No man is free who is not master of himself.", "Epictetus", "Discourses", "Stoic"),
        Quote("He who has a why to live can bear almost any how.", "Friedrich Nietzsche", "Twilight of the Idols", "Stoic"),
        Quote("What we do in life echoes in eternity.", "Maximus", "Gladiator", "Movies"),
        Quote("Yeah, I'm thinking I'm back.", "John Wick", "John Wick", "Movies"),
        Quote("Do. Or do not. There is no try.", "Yoda", "The Empire Strikes Back", "Movies"),
        Quote("Get busy living, or get busy dying.", "Andy Dufresne", "The Shawshank Redemption", "Movies"),
        Quote("Why do we fall? So we can learn to pick ourselves up.", "Alfred Pennyworth", "Batman Begins", "Movies"),
        Quote("All we have to decide is what to do with the time that is given us.", "Gandalf", "The Fellowship of the Ring", "Movies"),
        Quote("Yesterday is history, tomorrow is a mystery, but today is a gift.", "Master Oogway", "Kung Fu Panda", "Movies"),
        Quote("If you don't take risks, you can't create a future.", "Monkey D. Luffy", "One Piece", "Anime"),
        Quote("Hard work betrays none, but dreams betray many.", "Hachiman Hikigaya", "Oregairu", "Anime"),
        Quote("Push through the pain. Giving up hurts more.", "Vegeta", "Dragon Ball Z", "Anime"),
        Quote("Set your heart ablaze.", "Kyojuro Rengoku", "Demon Slayer", "Anime"),
        Quote("A mind needs books as a sword needs a whetstone.", "Tyrion Lannister", "Game of Thrones", "TV"),
        Quote("Not all those who wander are lost.", "J.R.R. Tolkien", "The Fellowship of the Ring", "Books"),
        Quote("Fear is the mind-killer.", "Frank Herbert", "Dune", "Books"),
        Quote("Stay hungry. Stay foolish.", "Steve Jobs", "Stanford, 2005", "Leaders"),
        Quote("Be water, my friend.", "Bruce Lee", "1971", "Leaders"),
        Quote("Simplicity is the ultimate sophistication.", "Leonardo da Vinci", "Notebooks", "Leaders"),
        Quote("Discipline equals freedom.", "Jocko Willink", "Extreme Ownership", "Leaders"),
        Quote("It always seems impossible until it's done.", "Nelson Mandela", "Attributed", "Leaders")
    )

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("cx_quotes", Context.MODE_PRIVATE)
    private fun keyFor(widgetId: Int?): String = if (widgetId != null && widgetId > 0) "idx_$widgetId" else "idx"

    fun hasWidgetOverride(ctx: Context, widgetId: Int): Boolean =
        widgetId > 0 && prefs(ctx).contains("idx_$widgetId")

    fun clearWidget(ctx: Context, widgetId: Int) {
        if (widgetId > 0) prefs(ctx).edit().remove("idx_$widgetId").apply()
    }

    fun customQuotes(ctx: Context): List<Quote> {
        val raw = prefs(ctx).getString("custom_quotes_json", null) ?: return emptyList()
        return runCatching { json.decodeFromString<List<Quote>>(raw) }.getOrDefault(emptyList())
    }

    fun all(ctx: Context): List<Quote> = customQuotes(ctx) + builtIn

    fun addCustom(ctx: Context, text: String, author: String, widgetId: Int? = null): Quote {
        val cleanText = text.trim()
        val cleanAuthor = author.trim().ifBlank { "Personal" }
        val q = Quote(cleanText, cleanAuthor, "Personal", "Custom")
        val updated = listOf(q) + customQuotes(ctx)
        prefs(ctx).edit()
            .putString("custom_quotes_json", json.encodeToString(updated))
            .putInt(keyFor(widgetId), 0)
            .apply()
        return q
    }

    fun currentIndex(ctx: Context, widgetId: Int? = null): Int {
        val list = all(ctx)
        val p = prefs(ctx)
        val k = keyFor(widgetId)
        val raw = if (p.contains(k)) p.getInt(k, 0) else p.getInt("idx", 0)
        return raw.coerceIn(0, list.lastIndex)
    }

    fun current(ctx: Context, widgetId: Int? = null): Quote = all(ctx)[currentIndex(ctx, widgetId)]

    fun setIndex(ctx: Context, index: Int, widgetId: Int? = null): Quote {
        val list = all(ctx)
        val safe = ((index % list.size) + list.size) % list.size
        prefs(ctx).edit().putInt(keyFor(widgetId), safe).apply()
        return list[safe]
    }

    fun advance(ctx: Context, widgetId: Int? = null): Quote = setIndex(ctx, currentIndex(ctx, widgetId) + 1, widgetId)
    fun previous(ctx: Context, widgetId: Int? = null): Quote = setIndex(ctx, currentIndex(ctx, widgetId) - 1, widgetId)
    fun random(ctx: Context, widgetId: Int? = null): Quote {
        val list = all(ctx)
        val cur = currentIndex(ctx, widgetId)
        var next = Random.nextInt(list.size)
        if (next == cur && list.size > 1) next = (next + 1) % list.size
        return setIndex(ctx, next, widgetId)
    }
}
