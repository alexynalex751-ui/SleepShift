
package com.sleepshift.app

import android.Manifest
import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.delay

@Composable
fun AppRoot(vm: AppViewModel, onRequestAudio: () -> Unit, onRequestNotif: () -> Unit) {
    var tab by remember { mutableStateOf(0) }
    DisposableEffect(Unit) { onDispose { NoisePlayer.stop() } }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            NavigationBar(containerColor = Color(0xFF0A0F1E)) {
                NavigationBarItem(
                    selected = tab == 0, onClick = { tab = 0 },
                    icon = { Icon(Icons.Default.Home, null) },
                    label = { Text("Сон") }
                )
                NavigationBarItem(
                    selected = tab == 1, onClick = { tab = 1 },
                    icon = { Icon(Icons.Default.Alarm, null) },
                    label = { Text("Будильник") }
                )
                NavigationBarItem(
                    selected = tab == 2, onClick = { tab = 2 },
                    icon = { Icon(Icons.Default.BarChart, null) },
                    label = { Text("Статистика") }
                )
                NavigationBarItem(
                    selected = tab == 3, onClick = { tab = 3 },
                    icon = { Icon(Icons.Default.Settings, null) },
                    label = { Text("Настройки") }
                )
            }
        }
    ) { padding ->
        Box(Modifier.padding(padding)) {
            when (tab) {
                0 -> HomeScreen(vm, onRequestAudio)
                1 -> AlarmScreen(vm)
                2 -> StatsScreen(vm)
                3 -> SettingsScreen(vm, onRequestAudio, onRequestNotif)
            }
        }
    }
}

@Composable
fun HomeScreen(vm: AppViewModel, onRequestAudio: () -> Unit) {
    val ctx = LocalContext.current
    val activeDay by vm.activeDay.collectAsState()
    val settings by vm.settings.collectAsState()
    val sessions by vm.sessions.collectAsState()
    val day = CYCLE[activeDay]

    var showBreath by remember { mutableStateOf(false) }
    var tracking by remember { mutableStateOf(SleepTrackingService.isRunning) }
    var liveElapsed by remember { mutableStateOf(0) }
    var liveNoise by remember { mutableStateOf(0.0) }
    var liveMotion by remember { mutableStateOf(0.0) }
    var alarmOn by remember { mutableStateOf(AlarmScheduler.isEnabled(ctx)) }
    var noiseType by remember { mutableStateOf("") }
    var vol by remember { mutableStateOf(0.35f) }
    var timerMin by remember { mutableStateOf(0) }
    var noiseRemaining by remember { mutableStateOf(0) }

    LaunchedEffect(Unit) {
        while (true) {
            tracking = SleepTrackingService.isRunning
            liveElapsed = SleepTrackingService.elapsedSeconds
            liveNoise = SleepTrackingService.liveNoise
            liveMotion = SleepTrackingService.liveMotion
            noiseRemaining = NoisePlayer.remainingSeconds
            delay(500)
        }
    }

    val debtMin = calcSleepDebtMinutes(sessions, settings)

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            CYCLE.forEachIndexed { i, d ->
                val active = i == activeDay
                Column(
                    Modifier.weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (active) Color(0xFF1A2750) else Color(0xFF11182C))
                        .clickable { vm.selectDay(i) }
                        .padding(vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(d.label, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Text(
                        when (d.type) { "day" -> "День"; "night" -> "Ночь"; else -> "Вых" },
                        fontSize = 9.sp, color = Color(0xFF8B96B8)
                    )
                    Box(
                        Modifier.size(6.dp).clip(CircleShape).background(
                            when (d.type) {
                                "day" -> Color(0xFFFFCA6A)
                                "night" -> Color(0xFF8F6CFF)
                                else -> Color(0xFF39D98A)
                            }
                        )
                    )
                }
            }
        }

        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = { vm.autoDetectDay() },
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(6.dp)
            ) {
                Icon(Icons.Default.Refresh, null, Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Авто-день", fontSize = 12.sp)
            }
            OutlinedButton(
                onClick = { vm.syncAlarmForActiveDay() },
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(6.dp)
            ) {
                Icon(Icons.Default.Alarm, null, Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Будильник под день", fontSize = 12.sp)
            }
        }

        Spacer(Modifier.height(12.dp))

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF11182C))
        ) {
            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                val target = settings.targetSleepHours
                val pct = (day.targetHours / target).coerceAtMost(1.0).toFloat()
                Canvas(Modifier.size(96.dp)) {
                    val stroke = 8.dp.toPx()
                    drawArc(Color(0xFF243052), -90f, 360f, false, style = Stroke(stroke))
                    drawArc(
                        brush = Brush.sweepGradient(listOf(Color(0xFF6C8CFF), Color(0xFF39D98A))),
                        startAngle = -90f, sweepAngle = 360f * pct, useCenter = false,
                        style = Stroke(stroke, cap = StrokeCap.Round)
                    )
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(day.title, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    Text(day.shift, fontSize = 13.sp, color = Color(0xFFC6D0F2))
                    Text("Окно сна: ${day.sleepWindow}", fontSize = 12.sp, color = Color(0xFF8B96B8))
                    Spacer(Modifier.height(4.dp))
                    Text(
                        if (debtMin > 0) "Недосып (${sessions.size} ноч.): ${debtMin / 60} ч ${debtMin % 60} мин"
                        else if (sessions.isEmpty()) "Записей сна пока нет"
                        else "Недосыпа нет — так держать!",
                        fontSize = 11.sp,
                        color = if (debtMin > 0) Color(0xFFFFB84D) else Color(0xFF7FF0B5)
                    )
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF11182C))
        ) {
            Column(Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Lightbulb, null, tint = Color(0xFFFFCA6A))
                    Spacer(Modifier.width(8.dp))
                    Text("Сценарий для этого дня", fontWeight = FontWeight.SemiBold)
                }
                Spacer(Modifier.height(8.dp))
                Text(day.scenario, fontSize = 13.sp, color = Color(0xFFC6D0F2))
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Coffee, null, tint = Color(0xFF8F6CFF), modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Кофеин до: ${day.caffeineCutoff}", fontSize = 12.sp, color = Color(0xFF9FB0FF))
                }
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Bedtime, null, tint = Color(0xFF39D98A), modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Дневной сон: ${day.nap}", fontSize = 12.sp, color = Color(0xFF9FB0FF))
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(
                onClick = {
                    val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
                    if (!alarmOn && Build.VERSION.SDK_INT >= 31 && !am.canScheduleExactAlarms()) {
                        AlarmScheduler.openExactAlarmSettings(ctx)
                        Toast.makeText(ctx, "Разрешите точные будильники", Toast.LENGTH_SHORT).show()
                    } else {
                        alarmOn = !alarmOn
                        AlarmScheduler.setEnabled(ctx, alarmOn)
                        Toast.makeText(ctx, if (alarmOn) "Будильник включён" else "Выключен", Toast.LENGTH_SHORT).show()
                    }
                },
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Default.Alarm, null, Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (alarmOn) "Вкл" else "Будильник")
            }

            Button(
                onClick = {
                    if (!tracking) {
                        val hasPerm = ContextCompat.checkSelfPermission(
                            ctx, Manifest.permission.RECORD_AUDIO
                        ) == PackageManager.PERMISSION_GRANTED
                        if (!hasPerm) {
                            onRequestAudio()
                            Toast.makeText(ctx, "Разрешите микрофон и нажмите «Трекер» ещё раз", Toast.LENGTH_LONG).show()
                        } else {
                            vm.startTracking()
                            tracking = true
                        }
                    } else {
                        vm.stopTracking()
                        tracking = false
                        Toast.makeText(ctx, "Сессия сна сохранена", Toast.LENGTH_SHORT).show()
                    }
                },
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1F9D6B))
            ) {
                Icon(if (tracking) Icons.Default.MicOff else Icons.Default.Mic, null, Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (tracking) "Стоп" else "Трекер")
            }
        }

        if (tracking) {
            Spacer(Modifier.height(10.dp))
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF0F1C2E))
            ) {
                Column(Modifier.padding(14.dp)) {
                    Text("Идёт запись сна", fontWeight = FontWeight.SemiBold, color = Color(0xFF7FF0B5))
                    Spacer(Modifier.height(6.dp))
                    val h = liveElapsed / 3600
                    val m = (liveElapsed % 3600) / 60
                    val s = liveElapsed % 60
                    Text("Время: %02d:%02d:%02d".format(h, m, s), fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(6.dp))
                    LinearProgressIndicator(
                        progress = { (liveNoise / 3000.0).coerceIn(0.0, 1.0).toFloat() },
                        modifier = Modifier.fillMaxWidth(),
                        color = Color(0xFF6C8CFF)
                    )
                    Text("Шум: ${"%.0f".format(liveNoise)} (RMS)", fontSize = 11.sp, color = Color(0xFF8B96B8))
                    Spacer(Modifier.height(4.dp))
                    LinearProgressIndicator(
                        progress = { ((liveMotion - 9.0) / 4.0).coerceIn(0.0, 1.0).toFloat() },
                        modifier = Modifier.fillMaxWidth(),
                        color = Color(0xFF39D98A)
                    )
                    Text("Движение: ${"%.1f".format(liveMotion)}", fontSize = 11.sp, color = Color(0xFF8B96B8))
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(
                onClick = { Toast.makeText(ctx, "Дневной сон: ${day.nap}", Toast.LENGTH_LONG).show() },
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Default.Bedtime, null, Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Дневной сон")
            }

            OutlinedButton(
                onClick = { showBreath = !showBreath },
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Default.Air, null, Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Дыхание")
            }
        }

        if (showBreath) {
            Spacer(Modifier.height(12.dp))
            BreathCard()
        }

        Spacer(Modifier.height(12.dp))

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF11182C))
        ) {
            Column(Modifier.padding(16.dp)) {
                Text("Звуки для сна", fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    val types = listOf(
                        Triple("rain", Icons.Default.Cloud, "Дождь"),
                        Triple("white", Icons.Default.Grain, "Белый"),
                        Triple("pink", Icons.Default.BlurOn, "Розовый")
                    )
                    types.forEach { (t, icon, label) ->
                        OutlinedButton(
                            onClick = {
                                NoisePlayer.start(t, vol, timerMin)
                                noiseType = t
                            },
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(4.dp)
                        ) {
                            Icon(icon, label, Modifier.size(18.dp))
                        }
                    }
                    OutlinedButton(
                        onClick = { NoisePlayer.stop(); noiseType = "" },
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(4.dp)
                    ) {
                        Icon(Icons.Default.Stop, "Стоп", Modifier.size(18.dp))
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text("Таймер затухания:", fontSize = 12.sp, color = Color(0xFF8B96B8))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(0 to "Выкл", 30 to "30м", 60 to "60м", 90 to "90м").forEach { (min, label) ->
                        val selected = timerMin == min
                        if (selected) {
                            Button(
                                onClick = { timerMin = min },
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(4.dp)
                            ) { Text(label, fontSize = 11.sp) }
                        } else {
                            OutlinedButton(
                                onClick = { timerMin = min },
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(4.dp)
                            ) { Text(label, fontSize = 11.sp) }
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
                Slider(value = vol, onValueChange = { vol = it; NoisePlayer.setVolume(it) })
                if (noiseType.isNotEmpty()) {
                    val remText = if (noiseRemaining > 0) " · осталось ${noiseRemaining / 60}м ${noiseRemaining % 60}с" else ""
                    Text(
                        "Включено: " + when (noiseType) {
                            "rain" -> "Дождь"; "white" -> "Белый шум"; else -> "Розовый шум"
                        } + remText,
                        fontSize = 12.sp, color = Color(0xFF8B96B8)
                    )
                }
            }
        }
    }
}

@Composable
fun BreathCard() {
    var phase by remember { mutableStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            phase = 0; delay(4000)
            phase = 1; delay(7000)
            phase = 2; delay(8000)
        }
    }
    val scale by animateFloatAsState(
        targetValue = when (phase) { 0 -> 1.18f; 1 -> 1.18f; else -> 0.82f },
        animationSpec = tween(durationMillis = when (phase) { 0 -> 4000; 1 -> 100; else -> 8000 }),
        label = "breath"
    )
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF11182C))
    ) {
        Column(
            Modifier.fillMaxWidth().padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("Дыхание 4-7-8", fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(16.dp))
            Box(
                Modifier.size(130.dp).scale(scale).clip(CircleShape)
                    .background(
                        Brush.radialGradient(
                            listOf(Color(0xFF9BB0FF), Color(0xFF5B6CFF), Color(0xFF3D2BB5))
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    when (phase) { 0 -> "Вдох 4с"; 1 -> "Задержка 7с"; else -> "Выдох 8с" },
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(Modifier.height(12.dp))
            Text("Следуйте за кругом", fontSize = 12.sp, color = Color(0xFF8B96B8))
        }
    }
}

@Composable
fun AlarmScreen(vm: AppViewModel) {
    val ctx = LocalContext.current
    val settings by vm.settings.collectAsState()
    var hour by remember { mutableStateOf(AlarmScheduler.getTime(ctx).first) }
    var minute by remember { mutableStateOf(AlarmScheduler.getTime(ctx).second) }
    var window by remember { mutableStateOf(AlarmScheduler.getWindow(ctx)) }
    var smart by remember { mutableStateOf(AlarmScheduler.isSmartEnabled(ctx)) }
    var enabled by remember { mutableStateOf(AlarmScheduler.isEnabled(ctx)) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF11182C))
        ) {
            Column(Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Alarm, null, tint = Color(0xFF6C8CFF))
                    Spacer(Modifier.width(8.dp))
                    Text("Умный будильник", fontWeight = FontWeight.SemiBold)
                }
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "$hour:${minute.toString().padStart(2, '0')}",
                        fontSize = 40.sp, fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.width(16.dp))
                    Column {
                        Row {
                            OutlinedButton(onClick = {
                                hour = (hour + 1) % 24
                                AlarmScheduler.setTime(ctx, hour, minute)
                            }) { Text("+ч") }
                            Spacer(Modifier.width(6.dp))
                            OutlinedButton(onClick = {
                                hour = (hour + 23) % 24
                                AlarmScheduler.setTime(ctx, hour, minute)
                            }) { Text("-ч") }
                        }
                        Spacer(Modifier.height(4.dp))
                        Row {
                            OutlinedButton(onClick = {
                                minute = (minute + 5) % 60
                                AlarmScheduler.setTime(ctx, hour, minute)
                            }) { Text("+5м") }
                            Spacer(Modifier.width(6.dp))
                            OutlinedButton(onClick = {
                                minute = (minute + 55) % 60
                                AlarmScheduler.setTime(ctx, hour, minute)
                            }) { Text("-5м") }
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text("Умное окно пробуждения: $window мин", fontSize = 13.sp, color = Color(0xFFC6D0F2))
                Slider(
                    value = window.toFloat(),
                    onValueChange = {
                        window = it.toInt()
                        AlarmScheduler.setWindow(ctx, window)
                        if (enabled) AlarmScheduler.schedule(ctx)
                    },
                    valueRange = 0f..60f,
                    steps = 5
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Switch(checked = smart, onCheckedChange = {
                        smart = it
                        AlarmScheduler.setSmartEnabled(ctx, it)
                        if (enabled) AlarmScheduler.schedule(ctx)
                    })
                    Spacer(Modifier.width(8.dp))
                    Text("Слушать акселерометр в окне (умный подъём)", fontSize = 13.sp)
                }
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Switch(checked = enabled, onCheckedChange = {
                        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
                        if (it && Build.VERSION.SDK_INT >= 31 && !am.canScheduleExactAlarms()) {
                            AlarmScheduler.openExactAlarmSettings(ctx)
                            Toast.makeText(ctx, "Разрешите точные будильники", Toast.LENGTH_SHORT).show()
                        } else {
                            enabled = it
                            AlarmScheduler.setTime(ctx, hour, minute)
                            AlarmScheduler.setEnabled(ctx, it)
                        }
                    })
                    Spacer(Modifier.width(8.dp))
                    Text(if (enabled) "Включён" else "Выключен")
                }
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Switch(
                        checked = settings.alarmSoundEnabled,
                        onCheckedChange = { vm.updateSettings(settings.copy(alarmSoundEnabled = it)) }
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Звук будильника", fontSize = 13.sp)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Switch(
                        checked = settings.alarmVibrateEnabled,
                        onCheckedChange = { vm.updateSettings(settings.copy(alarmVibrateEnabled = it)) }
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Вибрация", fontSize = 13.sp)
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        OutlinedButton(
            onClick = { AlarmScheduler.openExactAlarmSettings(ctx) },
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Default.Warning, null, Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text("Разрешить точные будильники (Android 12+)")
        }

        Spacer(Modifier.height(8.dp))

        Button(
            onClick = {
                val i = Intent(ctx, AlarmActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
                ctx.startActivity(i)
            },
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF8F6CFF))
        ) {
            Icon(Icons.Default.Alarm, null, Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text("Проверить экран будильника сейчас")
        }
    }
}

@Composable
fun StatsScreen(vm: AppViewModel) {
    val diary by vm.diary.collectAsState()
    val sessions by vm.sessions.collectAsState()
    val settings by vm.settings.collectAsState()
    var note by remember { mutableStateOf("") }
    var caffeine by remember { mutableStateOf(false) }

    val debtMin = vm.sleepDebtMinutes()
    val avgDuration = if (sessions.isNotEmpty()) sessions.map { it.durationMin }.average().toInt() else 0
    val avgQuality = if (sessions.isNotEmpty()) sessions.map { it.qualityScore }.average().toInt() else 0

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF11182C))
        ) {
            Column(Modifier.padding(16.dp)) {
                Text("Сводка сна", fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Column {
                        Text("Сессий", fontSize = 11.sp, color = Color(0xFF8B96B8))
                        Text("${sessions.size}", fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    }
                    Column {
                        Text("Средний сон", fontSize = 11.sp, color = Color(0xFF8B96B8))
                        Text("${avgDuration / 60}ч ${avgDuration % 60}м", fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    }
                    Column {
                        Text("Недосып", fontSize = 11.sp, color = Color(0xFF8B96B8))
                        Text(
                            "${debtMin / 60}ч ${debtMin % 60}м",
                            fontSize = 20.sp, fontWeight = FontWeight.Bold,
                            color = if (debtMin > 0) Color(0xFFFFB84D) else Color(0xFF39D98A)
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text("Цель: ${settings.targetSleepHours} ч/сутки · Среднее качество: $avgQuality%", fontSize = 12.sp, color = Color(0xFFC6D0F2))
            }
        }

        Spacer(Modifier.height(12.dp))

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF11182C))
        ) {
            Column(Modifier.padding(16.dp)) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Тренд сна", fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(7, 30).forEach { d ->
                            val selected = settings.trendDays == d
                            if (selected) {
                                Button(
                                    onClick = { vm.updateSettings(settings.copy(trendDays = d)) },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp)
                                ) { Text("${d}д", fontSize = 11.sp) }
                            } else {
                                OutlinedButton(
                                    onClick = { vm.updateSettings(settings.copy(trendDays = d)) },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp)
                                ) { Text("${d}д", fontSize = 11.sp) }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                val trendSessions = sessions.takeLast(settings.trendDays)
                Canvas(Modifier.fillMaxWidth().height(140.dp)) {
                    val targetMin = (settings.targetSleepHours * 60).toFloat()
                    val maxVal = maxOf(600f, targetMin * 1.25f, (trendSessions.maxOfOrNull { it.durationMin }?.toFloat() ?: 480f))
                    val padB = 8f
                    val padT = 8f
                    val plotH = size.height - padT - padB

                    val targetY = padT + plotH * (1f - targetMin / maxVal)
                    drawLine(
                        Color(0x88FFB84D),
                        Offset(0f, targetY),
                        Offset(size.width, targetY),
                        2f,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f))
                    )

                    if (trendSessions.isEmpty()) return@Canvas
                    val count = trendSessions.size
                    val gap = 8f
                    val barW = ((size.width - gap * (count + 1)) / count).coerceAtLeast(6f)
                    trendSessions.forEachIndexed { i, s ->
                        val x = gap + i * (barW + gap)
                        val h = plotH * (s.durationMin / maxVal)
                        val yTop = padT + plotH - h
                        val color = when {
                            s.durationMin >= targetMin -> Color(0xFF39D98A)
                            s.durationMin >= targetMin * 0.85f -> Color(0xFF6C8CFF)
                            else -> Color(0xFFFFB84D)
                        }
                        drawRoundRect(
                            color = color,
                            topLeft = Offset(x, yTop),
                            size = Size(barW, h),
                            cornerRadius = CornerRadius(6f, 6f)
                        )
                    }
                }
                Text(
                    "Столбцы — длительность сна. Оранжевая линия — цель ${settings.targetSleepHours} ч.",
                    fontSize = 11.sp, color = Color(0xFF8B96B8)
                )
            }
        }

        Spacer(Modifier.height(12.dp))

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF11182C))
        ) {
            Column(Modifier.padding(16.dp)) {
                Text("Гипнограмма последней сессии", fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(8.dp))
                val stages = sessions.lastOrNull()?.stages?.takeIf { it.size > 2 }
                    ?: listOf(0,0,2,2,3,3,3,2,1,1,2,2,0,2,3,3,2,1,1,0,2,2,3,3,2,1,1,2,0,0)
                Row(Modifier.fillMaxWidth()) {
                    Column(
                        Modifier.height(140.dp).padding(end = 6.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Бодр", fontSize = 10.sp, color = Color(0xFF8B96B8))
                        Text("REM", fontSize = 10.sp, color = Color(0xFF8B96B8))
                        Text("Лёгк", fontSize = 10.sp, color = Color(0xFF8B96B8))
                        Text("Глуб", fontSize = 10.sp, color = Color(0xFF8B96B8))
                    }
                    Canvas(Modifier.weight(1f).height(140.dp)) {
                        val padB = 4f
                        val padT = 4f
                        val plotH = size.height - padT - padB
                        val stepX = size.width / (stages.size - 1).coerceAtLeast(1)
                        val stepY = plotH / 3f
                        val colors = listOf(Color(0xFFFFB84D), Color(0xFF8F6CFF), Color(0xFF6C8CFF), Color(0xFF39D98A))
                        for (i in 0..3) {
                            val y = padT + i * stepY
                            drawLine(Color(0x14FFFFFF), Offset(0f, y), Offset(size.width, y), 1f)
                        }
                        var prevX = 0f
                        var prevY = padT + (3 - stages[0]) * stepY
                        for (i in 1 until stages.size) {
                            val x = i * stepX
                            val y = padT + (3 - stages[i]) * stepY
                            drawLine(Color(0xFF6C8CFF), Offset(prevX, prevY), Offset(x, prevY), 2f)
                            drawLine(Color(0xFF6C8CFF), Offset(x, prevY), Offset(x, y), 2f)
                            prevX = x; prevY = y
                        }
                        stages.forEachIndexed { i, s ->
                            val x = i * stepX
                            val y = padT + (3 - s) * stepY
                            drawCircle(colors[s.coerceIn(0,3)], 2.5f, Offset(x, y))
                        }
                    }
                }
                Row(
                    Modifier.fillMaxWidth().padding(start = 36.dp, top = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Отбой", fontSize = 10.sp, color = Color(0xFF8B96B8))
                    Text("Середина", fontSize = 10.sp, color = Color(0xFF8B96B8))
                    Text("Подъём", fontSize = 10.sp, color = Color(0xFF8B96B8))
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        val lastSession = sessions.lastOrNull()
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF11182C))
        ) {
            Column(Modifier.padding(16.dp)) {
                Text("Шум и движение за ночь", fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(8.dp))
                if (lastSession != null && (lastSession.noiseTimeline.isNotEmpty() || lastSession.motionTimeline.isNotEmpty())) {
                    Canvas(Modifier.fillMaxWidth().height(130.dp)) {
                        val padT = 8f
                        val padB = 8f
                        val plotH = size.height - padT - padB

                        val noise = lastSession.noiseTimeline
                        if (noise.size > 1) {
                            val maxN = maxOf(1500.0, noise.maxOrNull() ?: 1000.0)
                            val stepX = size.width / (noise.size - 1)
                            var prevX = 0f
                            var prevY = padT + plotH * (1f - (noise[0] / maxN).toFloat().coerceIn(0f, 1f))
                            for (i in 1 until noise.size) {
                                val x = i * stepX
                                val y = padT + plotH * (1f - (noise[i] / maxN).toFloat().coerceIn(0f, 1f))
                                drawLine(Color(0xFF6C8CFF), Offset(prevX, prevY), Offset(x, y), 2f)
                                prevX = x; prevY = y
                            }
                        }
                        val motion = lastSession.motionTimeline
                        if (motion.size > 1) {
                            val maxM = maxOf(12.5, motion.maxOrNull() ?: 11.0)
                            val minM = minOf(9.5, motion.minOrNull() ?: 10.0)
                            val range = (maxM - minM).coerceAtLeast(1.0)
                            val stepX = size.width / (motion.size - 1)
                            var prevX = 0f
                            var prevY = padT + plotH * (1f - ((motion[0] - minM) / range).toFloat().coerceIn(0f, 1f))
                            for (i in 1 until motion.size) {
                                val x = i * stepX
                                val y = padT + plotH * (1f - ((motion[i] - minM) / range).toFloat().coerceIn(0f, 1f))
                                drawLine(Color(0xFF39D98A), Offset(prevX, prevY), Offset(x, y), 2f)
                                prevX = x; prevY = y
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("— Шум", fontSize = 11.sp, color = Color(0xFF6C8CFF))
                        Text("— Движение", fontSize = 11.sp, color = Color(0xFF39D98A))
                    }
                } else {
                    Text(
                        "Запишите сессию трекером или добавьте демо-сессию, чтобы увидеть графики.",
                        fontSize = 12.sp, color = Color(0xFF8B96B8)
                    )
                }
                Spacer(Modifier.height(6.dp))
                OutlinedButton(
                    onClick = { vm.addDemoSession() },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Add, null, Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Добавить демо-сессию")
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        if (sessions.isNotEmpty()) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF11182C))
            ) {
                Column(Modifier.padding(16.dp)) {
                    Text("История сессий", fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(8.dp))
                    sessions.reversed().take(10).forEach { s ->
                        Row(
                            Modifier.fillMaxWidth().padding(vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(s.dateLabel, fontSize = 12.sp, color = Color(0xFFC6D0F2))
                                Text(
                                    "Шум ${"%.0f".format(s.avgNoise)} · Движ ${"%.1f".format(s.avgMotion)}",
                                    fontSize = 10.sp, color = Color(0xFF8B96B8)
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text("${s.durationMin / 60}ч ${s.durationMin % 60}м", fontWeight = FontWeight.Bold)
                                Text("${s.qualityScore}%", fontSize = 11.sp, color = Color(0xFF7FF0B5))
                            }
                        }
                        HorizontalDivider(color = Color(0x14FFFFFF))
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF11182C))
        ) {
            Column(Modifier.padding(16.dp)) {
                Text("Дневник", fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = note, onValueChange = { note = it },
                        label = { Text("Заметка") }, modifier = Modifier.weight(1f)
                    )
                    Checkbox(checked = caffeine, onCheckedChange = { caffeine = it })
                    Text("Кофеин", fontSize = 12.sp)
                }
                Spacer(Modifier.height(8.dp))
                Button(onClick = {
                    if (note.isNotBlank()) {
                        vm.addEntry(note, caffeine)
                        note = ""; caffeine = false
                    }
                }, Modifier.fillMaxWidth()) { Text("Добавить запись") }

                Spacer(Modifier.height(12.dp))
                diary.reversed().forEach { e ->
                    Column(Modifier.padding(vertical = 6.dp)) {
                        Text(e.date, fontSize = 11.sp, color = Color(0xFF8B96B8))
                        Text(e.note + if (e.caffeine) " · кофеин" else "", fontSize = 14.sp)
                    }
                    HorizontalDivider(color = Color(0x14FFFFFF))
                }
            }
        }
    }
}

@Composable
fun SettingsScreen(vm: AppViewModel, onRequestAudio: () -> Unit, onRequestNotif: () -> Unit) {
    val ctx = LocalContext.current
    val settings by vm.settings.collectAsState()
    var diagTick by remember { mutableStateOf(0) }

    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            try {
                val text = ctx.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                if (text != null && vm.importJson(text)) {
                    Toast.makeText(ctx, "Данные импортированы", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(ctx, "Не удалось импортировать файл", Toast.LENGTH_SHORT).show()
                }
            } catch (_: Exception) {
                Toast.makeText(ctx, "Ошибка чтения файла", Toast.LENGTH_SHORT).show()
            }
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF11182C))
        ) {
            Column(Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Bedtime, null, tint = Color(0xFF6C8CFF))
                    Spacer(Modifier.width(8.dp))
                    Text("Цель сна: ${settings.targetSleepHours} ч", fontWeight = FontWeight.SemiBold)
                }
                Slider(
                    value = settings.targetSleepHours.toFloat(),
                    onValueChange = {
                        vm.updateSettings(settings.copy(targetSleepHours = (it * 2).toInt() / 2.0))
                    },
                    valueRange = 7f..10f,
                    steps = 5
                )
                Text("Рекомендуется 7.5–8.5 ч при 12-часовых сменах", fontSize = 11.sp, color = Color(0xFF8B96B8))
            }
        }

        Spacer(Modifier.height(12.dp))

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF11182C))
        ) {
            Column(Modifier.padding(16.dp)) {
                Text("Калибровка графика 2/2/2/2", fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(8.dp))
                Text("Если сегодня первый день цикла (Д1), нажмите кнопку — приложение пересчитает даты.", fontSize = 12.sp, color = Color(0xFF8B96B8))
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = {
                        vm.calibrateCycleTodayIsD1()
                        Toast.makeText(ctx, "Сегодня установлен как Д1", Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Refresh, null, Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Сегодня — день Д1")
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF11182C))
        ) {
            Column(Modifier.padding(16.dp)) {
                Text("Напоминания", fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Switch(
                        checked = settings.remindersEnabled,
                        onCheckedChange = { vm.updateSettings(settings.copy(remindersEnabled = it)) }
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Отбой, кофеин, дневной сон", fontSize = 13.sp)
                }
                Text(
                    "Напоминания планируются автоматически под выбранный день цикла.",
                    fontSize = 11.sp, color = Color(0xFF8B96B8)
                )
            }
        }

        Spacer(Modifier.height(12.dp))

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF11182C))
        ) {
            Column(Modifier.padding(16.dp)) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Диагностика EMUI", fontWeight = FontWeight.SemiBold)
                    IconButton(onClick = { diagTick++ }) {
                        Icon(Icons.Default.Refresh, "Обновить")
                    }
                }
                val micOk = ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                val notifOk = Build.VERSION.SDK_INT < 33 ||
                    ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
                val exactOk = Build.VERSION.SDK_INT < 31 ||
                    (ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager).canScheduleExactAlarms()
                val battOk = (ctx.getSystemService(Context.POWER_SERVICE) as PowerManager)
                    .isIgnoringBatteryOptimizations(ctx.packageName)
                val trackOk = SleepTrackingService.isRunning

                key(diagTick) {
                    DiagRow("Микрофон", micOk)
                    DiagRow("Уведомления", notifOk)
                    DiagRow("Точные будильники", exactOk)
                    DiagRow("Оптимизация батареи отключена", battOk)
                    DiagRow("Трекер сна запущен", trackOk)
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    "1. Батарея → Запуск приложений → SleepShift → Управлять вручную: Автозапуск, Косвенный запуск, Работа в фоне.\n" +
                        "2. Батарея → Отключить оптимизацию батареи.\n" +
                        "3. В списке недавних приложений закрепите карточку (замок).",
                    fontSize = 12.sp, color = Color(0xFFC6D0F2)
                )
                Spacer(Modifier.height(10.dp))
                Button(onClick = {
                    try {
                        val i = Intent().setClassName(
                            "com.huawei.systemmanager",
                            "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity"
                        )
                        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        ctx.startActivity(i)
                    } catch (_: Exception) {
                        val i = Intent(
                            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.parse("package:${ctx.packageName}")
                        )
                        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        ctx.startActivity(i)
                    }
                }, Modifier.fillMaxWidth()) { Text("Открыть автозапуск Huawei") }
            }
        }

        Spacer(Modifier.height(12.dp))

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF11182C))
        ) {
            Column(Modifier.padding(16.dp)) {
                Text("Разрешения", fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(8.dp))
                Button(onClick = onRequestAudio, Modifier.fillMaxWidth()) {
                    Icon(Icons.Default.Mic, null, Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Разрешить микрофон")
                }
                Spacer(Modifier.height(6.dp))
                Button(onClick = onRequestNotif, Modifier.fillMaxWidth()) {
                    Icon(Icons.Default.Notifications, null, Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Разрешить уведомления")
                }
                Spacer(Modifier.height(6.dp))
                OutlinedButton(
                    onClick = { AlarmScheduler.openExactAlarmSettings(ctx) },
                    Modifier.fillMaxWidth()
                ) { Text("Точные будильники") }
                Spacer(Modifier.height(6.dp))
                OutlinedButton(onClick = {
                    val i = Intent(
                        Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                        Uri.parse("package:${ctx.packageName}")
                    )
                    i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    ctx.startActivity(i)
                }, Modifier.fillMaxWidth()) {
                    Text("Игнорировать оптимизацию батареи")
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF11182C))
        ) {
            Column(Modifier.padding(16.dp)) {
                Text("Данные и резервная копия", fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = {
                        val path = vm.exportToDownloads()
                        Toast.makeText(
                            ctx,
                            if (path != null) "Сохранено: $path" else "Не удалось сохранить",
                            Toast.LENGTH_LONG
                        ).show()
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Save, null, Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Сохранить в Download/SleepShift")
                }
                Spacer(Modifier.height(6.dp))
                OutlinedButton(
                    onClick = {
                        val json = vm.exportJson()
                        val send = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_SUBJECT, "SleepShift backup")
                            putExtra(Intent.EXTRA_TEXT, json)
                        }
                        ctx.startActivity(Intent.createChooser(send, "Экспорт данных SleepShift"))
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Share, null, Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Поделиться JSON")
                }
                Spacer(Modifier.height(6.dp))
                OutlinedButton(
                    onClick = { importLauncher.launch("*/*") },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.OpenInNew, null, Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Импортировать из файла")
                }
                Spacer(Modifier.height(6.dp))
                OutlinedButton(
                    onClick = {
                        vm.clearAllData()
                        Toast.makeText(ctx, "Все данные удалены", Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFFF6B6B))
                ) {
                    Icon(Icons.Default.Delete, null, Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Удалить все данные")
                }
                Spacer(Modifier.height(6.dp))
                Text("Данные хранятся локально в зашифрованном виде (AES-256).", fontSize = 11.sp, color = Color(0xFF8B96B8))
            }
        }

        Spacer(Modifier.height(12.dp))
        Text(
            "SleepShift не является медицинским устройством и не заменяет консультацию врача.",
            fontSize = 11.sp, color = Color(0xFF6D7AA3)
        )
    }
}

@Composable
private fun DiagRow(label: String, ok: Boolean) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            if (ok) Icons.Default.CheckCircle else Icons.Default.Cancel,
            null,
            tint = if (ok) Color(0xFF39D98A) else Color(0xFFFF6B6B),
            modifier = Modifier.size(18.dp)
        )
        Spacer(Modifier.width(8.dp))
        Text(label, fontSize = 13.sp, color = Color(0xFFC6D0F2))
    }
}
