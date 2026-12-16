package com.componentx

import android.Manifest
import android.appwidget.AppWidgetManager
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter

private enum class DataCardKind {
    PHOTO, HABIT, COUNTDOWN, TODO, AMBIENT, WORLD_CLOCK, QUOTES
}

private fun relevantCardsForSpec(spec: WidgetSpec): List<DataCardKind> {
    val allText = buildString {
        append(spec.bg.imageUri).append(' ')
        spec.layers.forEach { l ->
            append(l.type).append(' ')
            append(l.text).append(' ')
            append(l.value).append(' ')
            append(l.imageUri).append(' ')
        }
    }
    val out = mutableListOf<DataCardKind>()
    if (spec.bg.imageUri == "@user_photo" || spec.layers.any { it.type == "image" } || allText.contains("photo_caption")) {
        out += DataCardKind.PHOTO
    }
    if (allText.contains("habit_")) out += DataCardKind.HABIT
    if (allText.contains("countdown_")) out += DataCardKind.COUNTDOWN
    if (allText.contains("todo_")) out += DataCardKind.TODO
    if (allText.contains("weather_") || allText.contains("steps") || allText.contains("sunrise") || allText.contains("sunset") || spec.layers.any { it.type == "horizon" }) {
        out += DataCardKind.AMBIENT
    }
    if (allText.contains("world_")) out += DataCardKind.WORLD_CLOCK
    if (allText.contains("{quote}") || allText.contains("{author}") || allText.contains("{source}") || allText.contains("next_event")) {
        out += DataCardKind.QUOTES
    }
    return out
}

@Composable
fun DataHubScreen(
    selectedWidgetId: Int? = null,
    onSelectWidgetId: (Int?) -> Unit = {},
    refreshKey: Int = 0,
    onDataUpdated: () -> Unit
) {
    val ctx = LocalContext.current
    val cx = LocalCxColors.current
    val scope = rememberCoroutineScope()

    val activeWidgets = remember(refreshKey) { WidgetUpdater.activeWidgets(ctx) }
    val activeWidget = remember(activeWidgets, selectedWidgetId) {
        if (selectedWidgetId == null) null
        else activeWidgets.firstOrNull { it.widgetId == selectedWidgetId }
    }
    val effectiveWidgetId: Int? = activeWidget?.widgetId

    LaunchedEffect(activeWidgets, selectedWidgetId) {
        if (selectedWidgetId != null && activeWidgets.none { it.widgetId == selectedWidgetId }) {
            onSelectWidgetId(null)
        }
    }

    var localTick by remember { mutableStateOf(0) }
    var showAllForWidget by remember(effectiveWidgetId) { mutableStateOf(false) }
    val stateKey = remember(effectiveWidgetId, localTick) { Pair(effectiveWidgetId, localTick) }

    var habitName by remember(stateKey) { mutableStateOf(UserData.habitName(ctx, effectiveWidgetId)) }
    var habitStreak by remember(stateKey) { mutableStateOf(UserData.habitStreak(ctx, effectiveWidgetId)) }
    var habitGoal by remember(stateKey) { mutableStateOf(UserData.habitGoal(ctx, effectiveWidgetId).toString()) }

    var cdTitle by remember(stateKey) { mutableStateOf(UserData.countdownTitle(ctx, effectiveWidgetId)) }
    var cdDate by remember(stateKey) { mutableStateOf(UserData.countdownDateIso(ctx, effectiveWidgetId)) }

    var todos by remember(stateKey) { mutableStateOf(UserData.todos(ctx, effectiveWidgetId)) }
    var newTodoText by remember(effectiveWidgetId) { mutableStateOf("") }

    var photoCaption by remember(stateKey) { mutableStateOf(UserData.photoCaption(ctx, effectiveWidgetId)) }
    var hasPhoto by remember(stateKey) { mutableStateOf(UserData.photoPath(ctx, effectiveWidgetId).isNotBlank()) }

    var wTemp by remember(stateKey) { mutableStateOf(UserData.weatherTemp(ctx, effectiveWidgetId)) }
    var wCond by remember(stateKey) { mutableStateOf(UserData.weatherCondition(ctx, effectiveWidgetId)) }
    var wCity by remember(stateKey) { mutableStateOf(UserData.weatherCity(ctx, effectiveWidgetId)) }
    var fetchingWeather by remember { mutableStateOf(false) }
    var fetchingGps by remember { mutableStateOf(false) }

    var stepsText by remember(stateKey) { mutableStateOf(UserData.steps(ctx, effectiveWidgetId).toString()) }
    var stepsGoalText by remember(stateKey) { mutableStateOf(UserData.stepsGoal(ctx, effectiveWidgetId).toString()) }
    val hasStepHardware = remember { StepTracker.hasHardwareSensor(ctx) }
    var stepSensorEnabled by remember { mutableStateOf(UserData.isStepSensorEnabled(ctx) && StepTracker.hasPermission(ctx)) }
    var syncingSteps by remember { mutableStateOf(false) }

    var world1 by remember(stateKey) { mutableStateOf(UserData.worldZone1(ctx, effectiveWidgetId).zoneId) }
    var world2 by remember(stateKey) { mutableStateOf(UserData.worldZone2(ctx, effectiveWidgetId).zoneId) }
    var quote by remember(stateKey) { mutableStateOf(Quotes.current(ctx, effectiveWidgetId)) }
    var customQuoteText by remember { mutableStateOf("") }
    var customQuoteAuthor by remember { mutableStateOf("") }

    var calGranted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED
        )
    }

    val hasOverrides = remember(effectiveWidgetId, localTick, refreshKey) {
        effectiveWidgetId != null && (
            UserData.hasWidgetOverrides(ctx, effectiveWidgetId) ||
                Quotes.hasWidgetOverride(ctx, effectiveWidgetId)
            )
    }

    fun sync(msg: String? = null) {
        val wid = effectiveWidgetId
        if (wid != null) {
            WidgetUpdater.update(ctx, AppWidgetManager.getInstance(ctx), wid)
        } else {
            WidgetUpdater.updateAll(ctx)
        }
        localTick++
        onDataUpdated()
        if (msg != null) Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show()
    }

    fun runGpsWeatherFetch() {
        fetchingGps = true
        scope.launch {
            WeatherFetcher.fetchFromDeviceLocation(ctx)
                .onSuccess { res ->
                    wCity = res.city
                    wTemp = res.temp
                    wCond = res.condition
                    if (effectiveWidgetId == null) UserData.setWeatherGpsEnabled(ctx, true)
                    UserData.saveWeather(ctx, res.temp, res.condition, res.city, res.sunrise, res.sunset, effectiveWidgetId, res.lat, res.lon)
                    sync("GPS: ${res.city} · ${res.temp} ${res.condition}")
                }
                .onFailure { err ->
                    Toast.makeText(ctx, err.message ?: "GPS location unavailable", Toast.LENGTH_SHORT).show()
                }
            fetchingGps = false
        }
    }

    fun runStepSensorSync() {
        syncingSteps = true
        StepTracker.syncNow(ctx) { steps ->
            syncingSteps = false
            if (steps != null) {
                stepsText = steps.toString()
                if (effectiveWidgetId != null) {
                    UserData.saveSteps(ctx, steps, stepsGoalText.toIntOrNull() ?: 10000, effectiveWidgetId)
                }
                sync("Synced $steps steps")
            } else {
                Toast.makeText(ctx, "Step sensor unavailable on this device", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null && UserData.savePhotoFromUri(ctx, uri, effectiveWidgetId) != null) {
            hasPhoto = true
            sync(if (effectiveWidgetId != null) "Widget photo updated" else "Global photo updated")
        }
    }

    val gpsPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { results ->
        if (results.values.any { it }) {
            runGpsWeatherFetch()
        } else {
            Toast.makeText(ctx, "Location permission denied. Enter a city manually.", Toast.LENGTH_SHORT).show()
        }
    }

    val calendarPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        calGranted = granted
        sync(if (granted) "Calendar connected" else null)
    }

    val stepPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            UserData.setStepSensorEnabled(ctx, true)
            stepSensorEnabled = true
            runStepSensorSync()
        } else {
            UserData.setStepSensorEnabled(ctx, false)
            stepSensorEnabled = false
            Toast.makeText(ctx, "Activity permission denied. Manual step entry is active.", Toast.LENGTH_SHORT).show()
        }
    }

    val habitCard: @Composable () -> Unit = {
        DataSectionCard("Habit Streak") {
            OutlinedTextField(value = habitName, onValueChange = { habitName = it }, label = { Text("Habit") }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp), singleLine = true)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(if (habitStreak == 1) "1 day" else "$habitStreak days", fontWeight = FontWeight.SemiBold, fontSize = 15.sp, modifier = Modifier.weight(1f))
                OutlinedButton(onClick = {
                    habitStreak = (habitStreak - 1).coerceAtLeast(0)
                    UserData.saveHabit(ctx, habitName, habitStreak, habitGoal.toIntOrNull() ?: 30, effectiveWidgetId)
                    sync()
                }, shape = RoundedCornerShape(cx.pillRadius)) { Text("−1") }
                Button(onClick = {
                    habitStreak += 1
                    UserData.saveHabit(ctx, habitName, habitStreak, habitGoal.toIntOrNull() ?: 30, effectiveWidgetId)
                    sync()
                }, shape = RoundedCornerShape(cx.pillRadius), colors = ButtonDefaults.buttonColors(containerColor = cx.accent, contentColor = cx.onAccent)) { Text("+1") }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(value = habitGoal, onValueChange = { habitGoal = it.filter { c -> c.isDigit() } }, label = { Text("Goal") }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(14.dp), singleLine = true)
                FilledTonalButton(onClick = {
                    UserData.saveHabit(ctx, habitName, habitStreak, habitGoal.toIntOrNull() ?: 30, effectiveWidgetId)
                    sync("Saved")
                }, shape = RoundedCornerShape(cx.pillRadius)) { Text("Save") }
            }
        }
    }

    val countdownCard: @Composable () -> Unit = {
        DataSectionCard("Countdown") {
            OutlinedTextField(value = cdTitle, onValueChange = { cdTitle = it }, label = { Text("Event") }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp), singleLine = true)
            OutlinedTextField(value = cdDate, onValueChange = { cdDate = it }, label = { Text("Date (YYYY-MM-DD)") }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp), singleLine = true)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                listOf(7L to "+7d", 30L to "+30d", 90L to "+90d").forEach { (d, lbl) ->
                    AssistChip(onClick = {
                        cdDate = LocalDate.now().plusDays(d).format(DateTimeFormatter.ISO_LOCAL_DATE)
                        UserData.saveCountdown(ctx, cdTitle, cdDate, effectiveWidgetId)
                        sync()
                    }, label = { Text(lbl) })
                }
                Spacer(Modifier.weight(1f))
                FilledTonalButton(onClick = {
                    UserData.saveCountdown(ctx, cdTitle, cdDate, effectiveWidgetId)
                    sync("Saved")
                }, shape = RoundedCornerShape(cx.pillRadius)) { Text("Save") }
            }
        }
    }

    val todoCard: @Composable () -> Unit = {
        DataSectionCard("Checklist") {
            todos.forEach { item ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = item.done, onCheckedChange = { checked ->
                        todos = todos.map { if (it.id == item.id) it.copy(done = checked) else it }
                        UserData.saveTodos(ctx, todos, effectiveWidgetId)
                        sync()
                    })
                    Text(item.title, modifier = Modifier.weight(1f), fontSize = 14.sp)
                    IconButton(onClick = {
                        todos = todos.filterNot { it.id == item.id }
                        UserData.saveTodos(ctx, todos, effectiveWidgetId)
                        sync()
                    }) { Icon(Icons.Default.Close, "Remove", tint = cx.textSecondary, modifier = Modifier.size(16.dp)) }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(value = newTodoText, onValueChange = { newTodoText = it }, placeholder = { Text("New task") }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(14.dp), singleLine = true)
                Button(onClick = {
                    if (newTodoText.isNotBlank()) {
                        todos = todos + TodoItem(System.currentTimeMillis(), newTodoText.trim(), false)
                        newTodoText = ""
                        UserData.saveTodos(ctx, todos, effectiveWidgetId)
                        sync()
                    }
                }, shape = RoundedCornerShape(cx.pillRadius), colors = ButtonDefaults.buttonColors(containerColor = cx.accent, contentColor = cx.onAccent)) { Text("Add") }
            }
        }
    }

    val photoCard: @Composable () -> Unit = {
        DataSectionCard("Photo Frame") {
            OutlinedTextField(value = photoCaption, onValueChange = { photoCaption = it }, label = { Text("Caption") }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp), singleLine = true)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { photoPicker.launch("image/*") }, shape = RoundedCornerShape(cx.pillRadius), colors = ButtonDefaults.buttonColors(containerColor = cx.accent, contentColor = cx.onAccent)) {
                    Text(if (hasPhoto) "Change Photo" else "Choose Photo")
                }
                FilledTonalButton(onClick = { UserData.savePhotoCaption(ctx, photoCaption, effectiveWidgetId); sync("Saved") }, shape = RoundedCornerShape(cx.pillRadius)) { Text("Save") }
            }
        }
    }

    val ambientCard: @Composable () -> Unit = {
        DataSectionCard("Weather & Steps") {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = wCity,
                    onValueChange = { wCity = it },
                    label = { Text("City") },
                    placeholder = { Text("e.g. Tokyo, London") },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp),
                    singleLine = true
                )
                FilledTonalIconButton(
                    enabled = !fetchingGps && !fetchingWeather,
                    onClick = {
                        if (WeatherFetcher.hasLocationPermission(ctx)) {
                            runGpsWeatherFetch()
                        } else {
                            gpsPerm.launch(
                                arrayOf(
                                    Manifest.permission.ACCESS_FINE_LOCATION,
                                    Manifest.permission.ACCESS_COARSE_LOCATION
                                )
                            )
                        }
                    }
                ) {
                    Icon(Icons.Default.MyLocation, "Use GPS Location", tint = cx.accent)
                }
                Button(
                    enabled = !fetchingWeather && !fetchingGps && wCity.isNotBlank(),
                    onClick = {
                        fetchingWeather = true
                        scope.launch {
                            val savedCity = UserData.weatherCity(ctx, effectiveWidgetId)
                            val savedLat = UserData.weatherLat(ctx, effectiveWidgetId)
                            val savedLon = UserData.weatherLon(ctx, effectiveWidgetId)
                            val usePinnedCoords = wCity.trim().equals(savedCity.trim(), ignoreCase = true) &&
                                !savedLat.isNaN() && !savedLon.isNaN()
                            val result = if (usePinnedCoords) {
                                WeatherFetcher.fetchByCoordinates(savedLat, savedLon, wCity.trim())
                            } else {
                                WeatherFetcher.fetchCity(wCity)
                            }
                            result
                                .onSuccess { res ->
                                    wCity = res.city
                                    wTemp = res.temp
                                    wCond = res.condition
                                    if (!usePinnedCoords && effectiveWidgetId == null) {
                                        UserData.setWeatherGpsEnabled(ctx, false)
                                    }
                                    UserData.saveWeather(ctx, res.temp, res.condition, res.city, res.sunrise, res.sunset, effectiveWidgetId, res.lat, res.lon)
                                    sync("${res.city}: ${res.temp} ${res.condition}")
                                }
                                .onFailure { err ->
                                    Toast.makeText(ctx, err.message ?: "Weather unavailable", Toast.LENGTH_SHORT).show()
                                }
                            fetchingWeather = false
                        }
                    },
                    shape = RoundedCornerShape(cx.pillRadius),
                    colors = ButtonDefaults.buttonColors(containerColor = cx.accent, contentColor = cx.onAccent)
                ) {
                    Text(if (fetchingWeather || fetchingGps) "..." else "Fetch", maxLines = 1)
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = wTemp, onValueChange = { wTemp = it }, label = { Text("Temp") }, modifier = Modifier.weight(0.35f), shape = RoundedCornerShape(14.dp), singleLine = true)
                OutlinedTextField(value = wCond, onValueChange = { wCond = it }, label = { Text("Condition") }, modifier = Modifier.weight(0.65f), shape = RoundedCornerShape(14.dp), singleLine = true)
            }
            HorizontalDivider(color = cx.hairline)

            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Step Sensor", fontSize = 14.sp, fontWeight = FontWeight.Medium, color = cx.textPrimary)
                    Text(
                        when {
                            !hasStepHardware -> "No pedometer found. Manual entry active."
                            stepSensorEnabled -> "Live hardware step counter active"
                            else -> "Connect device pedometer for live steps"
                        },
                        fontSize = 12.sp,
                        color = cx.textSecondary
                    )
                }
                if (hasStepHardware) {
                    if (stepSensorEnabled) {
                        FilledTonalButton(
                            enabled = !syncingSteps,
                            onClick = { runStepSensorSync() },
                            shape = RoundedCornerShape(cx.pillRadius)
                        ) { Text(if (syncingSteps) "..." else "Sync", maxLines = 1) }
                    } else {
                        Button(
                            onClick = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && !StepTracker.hasPermission(ctx)) {
                                    stepPerm.launch(Manifest.permission.ACTIVITY_RECOGNITION)
                                } else {
                                    UserData.setStepSensorEnabled(ctx, true)
                                    stepSensorEnabled = true
                                    runStepSensorSync()
                                }
                            },
                            shape = RoundedCornerShape(cx.pillRadius),
                            colors = ButtonDefaults.buttonColors(containerColor = cx.accent, contentColor = cx.onAccent)
                        ) { Text("Connect", maxLines = 1) }
                    }
                }
            }

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = stepsText, onValueChange = { stepsText = it.filter { c -> c.isDigit() } }, label = { Text("Steps") }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(14.dp), singleLine = true)
                OutlinedTextField(value = stepsGoalText, onValueChange = { stepsGoalText = it.filter { c -> c.isDigit() } }, label = { Text("Goal") }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(14.dp), singleLine = true)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                AssistChip(onClick = {
                    val next = (stepsText.toIntOrNull() ?: 0) + 500
                    stepsText = next.toString()
                    UserData.saveSteps(ctx, next, stepsGoalText.toIntOrNull() ?: 10000, effectiveWidgetId)
                    sync()
                }, label = { Text("+500") })
                AssistChip(onClick = {
                    val next = (stepsText.toIntOrNull() ?: 0) + 1000
                    stepsText = next.toString()
                    UserData.saveSteps(ctx, next, stepsGoalText.toIntOrNull() ?: 10000, effectiveWidgetId)
                    sync()
                }, label = { Text("+1,000") })
                Spacer(Modifier.weight(1f))
                FilledTonalButton(onClick = {
                    UserData.saveWeather(ctx, wTemp, wCond, wCity, widgetId = effectiveWidgetId)
                    UserData.saveSteps(ctx, stepsText.toIntOrNull() ?: 0, stepsGoalText.toIntOrNull() ?: 10000, effectiveWidgetId)
                    sync("Saved")
                }, shape = RoundedCornerShape(cx.pillRadius)) { Text("Save") }
            }
        }
    }

    val worldClockCard: @Composable () -> Unit = {
        DataSectionCard("World Clock") {
            Text("City 1", fontSize = 12.sp, color = cx.textSecondary)
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                UserData.worldZones.forEach { z ->
                    FilterChip(
                        selected = world1 == z.zoneId,
                        onClick = {
                            world1 = z.zoneId
                            UserData.saveWorldZones(ctx, world1, world2, effectiveWidgetId)
                            sync()
                        },
                        label = { Text(z.label, fontSize = 11.sp, maxLines = 1) }
                    )
                }
            }
            Text("City 2", fontSize = 12.sp, color = cx.textSecondary)
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                UserData.worldZones.forEach { z ->
                    FilterChip(
                        selected = world2 == z.zoneId,
                        onClick = {
                            world2 = z.zoneId
                            UserData.saveWorldZones(ctx, world1, world2, effectiveWidgetId)
                            sync()
                        },
                        label = { Text(z.label, fontSize = 11.sp, maxLines = 1) }
                    )
                }
            }
        }
    }

    val quotesAndCalendarCard: @Composable () -> Unit = {
        DataSectionCard("Quotes & Calendar") {
            Text("“${quote.text}”", fontSize = 14.sp, color = cx.textPrimary)
            Text("— ${quote.author}", fontSize = 12.sp, color = cx.textSecondary)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { quote = Quotes.previous(ctx, effectiveWidgetId); sync() }, shape = RoundedCornerShape(cx.pillRadius)) { Text("Prev") }
                OutlinedButton(onClick = { quote = Quotes.advance(ctx, effectiveWidgetId); sync() }, shape = RoundedCornerShape(cx.pillRadius)) { Text("Next") }
                FilledTonalButton(onClick = { quote = Quotes.random(ctx, effectiveWidgetId); sync() }, shape = RoundedCornerShape(cx.pillRadius)) { Text("Shuffle") }
            }
            HorizontalDivider(color = cx.hairline)
            OutlinedTextField(
                value = customQuoteText,
                onValueChange = { customQuoteText = it },
                placeholder = { Text("Add your own quote...") },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                singleLine = true
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = customQuoteAuthor,
                    onValueChange = { customQuoteAuthor = it },
                    placeholder = { Text("Author (optional)") },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp),
                    singleLine = true
                )
                FilledTonalButton(
                    enabled = customQuoteText.isNotBlank(),
                    onClick = {
                        quote = Quotes.addCustom(ctx, customQuoteText, customQuoteAuthor, effectiveWidgetId)
                        customQuoteText = ""
                        customQuoteAuthor = ""
                        sync("Quote added")
                    },
                    shape = RoundedCornerShape(cx.pillRadius)
                ) { Text("Add") }
            }
            HorizontalDivider(color = cx.hairline)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Column(Modifier.weight(1f)) {
                    Text("Calendar", fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    Text(if (calGranted) "Connected" else "Optional permission", fontSize = 12.sp, color = cx.textSecondary)
                }
                if (!calGranted) {
                    Button(onClick = { calendarPerm.launch(Manifest.permission.READ_CALENDAR) }, shape = RoundedCornerShape(cx.pillRadius), colors = ButtonDefaults.buttonColors(containerColor = cx.accent, contentColor = cx.onAccent)) {
                        Text("Connect")
                    }
                } else {
                    Text("Active", fontSize = 13.sp, color = cx.accent, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }

    val cardComposable: @Composable (DataCardKind) -> Unit = { kind ->
        when (kind) {
            DataCardKind.PHOTO -> photoCard()
            DataCardKind.HABIT -> habitCard()
            DataCardKind.COUNTDOWN -> countdownCard()
            DataCardKind.TODO -> todoCard()
            DataCardKind.AMBIENT -> ambientCard()
            DataCardKind.WORLD_CLOCK -> worldClockCard()
            DataCardKind.QUOTES -> quotesAndCalendarCard()
        }
    }

    val allCardKinds = remember {
        listOf(
            DataCardKind.PHOTO,
            DataCardKind.COUNTDOWN,
            DataCardKind.HABIT,
            DataCardKind.WORLD_CLOCK,
            DataCardKind.TODO,
            DataCardKind.QUOTES,
            DataCardKind.AMBIENT
        )
    }

    val visibleCards = remember(activeWidget, showAllForWidget) {
        if (activeWidget == null || showAllForWidget) allCardKinds
        else relevantCardsForSpec(activeWidget.spec)
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val isWide = maxWidth >= 780.dp
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = if (isWide) 28.dp else 16.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Data", fontSize = 28.sp, fontWeight = FontWeight.Bold, color = cx.textPrimary)

                // Scope selector: Global Defaults + Every placed home-screen widget
                Row(
                    Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val globalSelected = effectiveWidgetId == null
                    val chipShape = RoundedCornerShape(20.dp)
                    Box(
                        Modifier
                            .clip(chipShape)
                            .background(if (globalSelected) cx.accentContainer else cx.card)
                            .border(
                                if (globalSelected) 1.dp else cx.cardBorderWidth,
                                if (globalSelected) cx.accent else cx.hairline,
                                chipShape
                            )
                            .clickable { onSelectWidgetId(null) }
                            .padding(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Text(
                            "Global Defaults",
                            fontSize = 13.sp,
                            fontWeight = if (globalSelected) FontWeight.SemiBold else FontWeight.Medium,
                            color = if (globalSelected) cx.onAccentContainer else cx.textPrimary
                        )
                    }

                    activeWidgets.forEachIndexed { idx, w ->
                        val sel = effectiveWidgetId == w.widgetId
                        val custom = UserData.hasWidgetOverrides(ctx, w.widgetId) || Quotes.hasWidgetOverride(ctx, w.widgetId)
                        Box(
                            Modifier
                                .clip(chipShape)
                                .background(if (sel) cx.accentContainer else cx.card)
                                .border(
                                    if (sel) 1.dp else cx.cardBorderWidth,
                                    if (sel) cx.accent else cx.hairline,
                                    chipShape
                                )
                                .clickable { onSelectWidgetId(w.widgetId) }
                                .padding(horizontal = 14.dp, vertical = 8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (custom) {
                                    Box(
                                        Modifier
                                            .size(6.dp)
                                            .clip(CircleShape)
                                            .background(cx.accent)
                                    )
                                }
                                Text(
                                    "${w.spec.name} · ${w.sizeLabel} #${idx + 1}",
                                    fontSize = 13.sp,
                                    fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Medium,
                                    color = if (sel) cx.onAccentContainer else cx.textPrimary
                                )
                            }
                        }
                    }
                }

                if (activeWidgets.isEmpty()) {
                    Text(
                        "Global defaults apply to all widgets. Place widgets on your home screen to customize each one individually.",
                        fontSize = 12.sp,
                        color = cx.textSecondary
                    )
                }
            }

            if (activeWidget != null) {
                val bannerShape = RoundedCornerShape(cx.cardRadius)
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(bannerShape)
                        .background(cx.card)
                        .border(1.dp, cx.accent.copy(alpha = 0.45f), bannerShape)
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    WidgetPreviewStage(
                        spec = activeWidget.spec,
                        aspectRatio = aspectRatioForSizeLabel(activeWidget.sizeLabel),
                        refreshKey = refreshKey * 100 + localTick,
                        widgetId = activeWidget.widgetId,
                        modifier = Modifier.width(108.dp).height(60.dp)
                    )
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            activeWidget.spec.name,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = cx.textPrimary
                        )
                        Text(
                            "${activeWidget.sizeLabel} · Customizing this widget",
                            fontSize = 12.sp,
                            color = cx.textSecondary
                        )
                    }
                    if (hasOverrides) {
                        OutlinedButton(
                            onClick = {
                                UserData.clearWidgetOverrides(ctx, activeWidget.widgetId)
                                Quotes.clearWidget(ctx, activeWidget.widgetId)
                                sync("Reset to Global Defaults")
                            },
                            shape = RoundedCornerShape(cx.pillRadius)
                        ) {
                            Text("Reset", fontSize = 12.sp)
                        }
                    }
                }
            }

            if (visibleCards.isEmpty() && activeWidget != null) {
                DataSectionCard("Live System Data") {
                    Text(
                        "Updates automatically using your clock, battery, and device sensors.",
                        fontSize = 13.sp,
                        color = cx.textSecondary
                    )
                }
            } else if (isWide && visibleCards.size >= 2) {
                val leftCol = visibleCards.filterIndexed { i, _ -> i % 2 == 0 }
                val rightCol = visibleCards.filterIndexed { i, _ -> i % 2 == 1 }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        leftCol.forEach { cardComposable(it) }
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        rightCol.forEach { cardComposable(it) }
                    }
                }
            } else {
                visibleCards.forEach { cardComposable(it) }
            }

            if (activeWidget != null) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Start) {
                    TextButton(onClick = { showAllForWidget = !showAllForWidget }) {
                        Text(
                            if (showAllForWidget) "Show only this widget's data"
                            else "Show all data cards",
                            fontSize = 13.sp,
                            color = cx.accent
                        )
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun DataSectionCard(title: String, content: @Composable ColumnScope.() -> Unit) {
    val cx = LocalCxColors.current
    val shape = RoundedCornerShape(cx.cardRadius)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(cx.card)
            .then(if (cx.cardBorderWidth > 0.dp) Modifier.border(cx.cardBorderWidth, cx.hairline, shape) else Modifier)
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = cx.textPrimary)
        content()
    }
}
