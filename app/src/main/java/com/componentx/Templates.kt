package com.componentx

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import kotlinx.serialization.json.Json
import java.io.File

/**
 * Manages built-in templates (assets/templates) and custom or imported designs (filesDir/templates).
 */
object Templates {
    data class Entry(
        val id: String,
        val spec: WidgetSpec,
        val isCustom: Boolean = false
    )

    val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
        encodeDefaults = true
    }

    private var cache: List<Entry>? = null

    fun invalidate() {
        cache = null
    }

    fun all(ctx: Context): List<Entry> {
        cache?.let { return it }
        val out = mutableListOf<Entry>()

        val customDir = File(ctx.filesDir, "templates")
        customDir.listFiles()
            ?.filter { it.extension in setOf("cxwidget", "cwidget", "qwidget", "json") }
            ?.sortedByDescending { it.lastModified() }
            ?.forEach { f ->
                runCatching {
                    val spec = json.decodeFromString(WidgetSpec.serializer(), f.readText())
                    out += Entry("custom_${f.nameWithoutExtension}", spec, isCustom = true)
                }
            }

        ctx.assets.list("templates")?.sortedWith(compareBy({ it.substringBefore("_").toIntOrNull() ?: Int.MAX_VALUE }, { it }))?.forEach { f ->
            if (f.endsWith(".json")) {
                runCatching {
                    val text = ctx.assets.open("templates/$f").bufferedReader().use { it.readText() }
                    val spec = json.decodeFromString(WidgetSpec.serializer(), text)
                    out += Entry(f.removeSuffix(".json"), spec, isCustom = false)
                }
            }
        }

        cache = out
        return out
    }

    fun get(ctx: Context, id: String): Entry =
        all(ctx).firstOrNull { it.id == id } ?: all(ctx).first()

    fun saveCustom(ctx: Context, spec: WidgetSpec, existingId: String? = null): Entry {
        val dir = File(ctx.filesDir, "templates").apply { mkdirs() }
        val slug = if (existingId != null && existingId.startsWith("custom_")) {
            existingId.removePrefix("custom_")
        } else {
            val base = spec.name.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_').ifBlank { "widget" }
            "${base}_${System.currentTimeMillis() % 100000}"
        }
        val file = File(dir, "$slug.cxwidget")
        file.writeText(json.encodeToString(WidgetSpec.serializer(), spec))
        invalidate()
        return Entry("custom_$slug", spec, isCustom = true)
    }

    fun deleteCustom(ctx: Context, id: String): Boolean {
        if (!id.startsWith("custom_")) return false
        val slug = id.removePrefix("custom_")
        val dir = File(ctx.filesDir, "templates")
        val deleted = File(dir, "$slug.cxwidget").delete() ||
            File(dir, "$slug.cwidget").delete() ||
            File(dir, "$slug.qwidget").delete() ||
            File(dir, "$slug.json").delete()
        if (deleted) invalidate()
        return deleted
    }

    fun importFromUri(ctx: Context, uri: Uri): Result<Entry> = runCatching {
        val raw = ctx.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            ?: error("Could not read file")
        val spec = json.decodeFromString(WidgetSpec.serializer(), raw)
        if (spec.name.isBlank()) error("Invalid widget file: missing name")
        saveCustom(ctx, spec.copy(category = spec.category.ifBlank { "Custom" }))
    }

    fun exportToUri(ctx: Context, spec: WidgetSpec, uri: Uri): Result<Unit> = runCatching {
        val content = json.encodeToString(WidgetSpec.serializer(), spec)
        ctx.contentResolver.openOutputStream(uri)?.use { out ->
            out.write(content.toByteArray(Charsets.UTF_8))
        } ?: error("Could not open destination")
    }

    fun createShareIntent(ctx: Context, spec: WidgetSpec): Intent {
        val dir = File(ctx.cacheDir, "exports").apply { mkdirs() }
        val safeName = spec.name.replace(Regex("[^A-Za-z0-9._-]+"), "_").trim('_').ifBlank { "widget" }
        val file = File(dir, "$safeName.cxwidget")
        file.writeText(json.encodeToString(WidgetSpec.serializer(), spec))
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", file)
        return Intent(Intent.ACTION_SEND).apply {
            type = "application/octet-stream"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "$safeName.cxwidget")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }
}
