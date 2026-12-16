package com.componentx

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

class ConfigActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val id = intent?.extras?.getInt(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID
        ) ?: AppWidgetManager.INVALID_APPWIDGET_ID
        setResult(Activity.RESULT_CANCELED, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id))
        if (id == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }

        // If the user pinned a specific widget from inside ComponentX, apply it immediately!
        Store.takePending(this)?.let { apply(id, it); return }

        val templates = Templates.all(this)
        setContent {
            val systemDark = isSystemInDarkTheme()
            val dark = when (UserData.themeMode(this)) {
                ThemeMode.DARK -> true
                ThemeMode.LIGHT -> false
                ThemeMode.SYSTEM -> systemDark
            }
            val style = UserData.uiStyle(this)
            ComponentXTheme(darkTheme = dark, uiStyle = style) {
                val cx = LocalCxColors.current
                var selectedCategory by remember { mutableStateOf("All") }
                val categories = remember(templates) {
                    listOf("All") + templates.map { it.spec.category }.distinct().sorted()
                }
                val filtered = remember(templates, selectedCategory) {
                    if (selectedCategory == "All") templates
                    else templates.filter { it.spec.category.equals(selectedCategory, ignoreCase = true) }
                }

                BoxWithConstraints(
                    Modifier
                        .fillMaxSize()
                        .background(cx.bg)
                        .statusBarsPadding()
                        .navigationBarsPadding()
                ) {
                    val isTablet = maxWidth >= 600.dp
                    LazyVerticalGrid(
                        columns = if (isTablet) GridCells.Adaptive(minSize = 240.dp) else GridCells.Fixed(2),
                        contentPadding = PaddingValues(horizontal = if (isTablet) 28.dp else 16.dp, vertical = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            Text("Choose Widget", fontSize = 26.sp, fontWeight = FontWeight.Bold, color = cx.textPrimary)
                        }
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            Row(
                                Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                categories.forEach { cat ->
                                    val sel = selectedCategory == cat
                                    val shape = RoundedCornerShape(20.dp)
                                    Box(
                                        Modifier
                                            .clip(shape)
                                            .background(
                                                if (sel) {
                                                    if (cx.style == UiStyle.MATERIAL3) cx.accentContainer else cx.textPrimary
                                                } else cx.card
                                            )
                                            .then(
                                                if (cx.cardBorderWidth > 0.dp) {
                                                    Modifier.border(cx.cardBorderWidth, if (sel) cx.textPrimary else cx.hairline, shape)
                                                } else Modifier
                                            )
                                            .clickable { selectedCategory = cat }
                                            .padding(horizontal = 14.dp, vertical = 8.dp)
                                    ) {
                                        Text(
                                            cat,
                                            fontSize = 13.sp,
                                            color = if (sel) {
                                                if (cx.style == UiStyle.MATERIAL3) cx.onAccentContainer else cx.bg
                                            } else cx.textPrimary
                                        )
                                    }
                                }
                            }
                        }
                        items(filtered, key = { it.id }) { t ->
                            TemplateCard(t) { apply(id, t.id) }
                        }
                    }
                }
            }
        }
    }

    private fun apply(id: Int, template: String) {
        Store.assign(this, id, template)
        WidgetUpdater.update(this, AppWidgetManager.getInstance(this), id)
        Scheduler.ensure(this)
        setResult(Activity.RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id))
        finish()
    }
}
