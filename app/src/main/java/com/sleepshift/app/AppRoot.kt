package com.sleepshift.app

import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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
    val ctx = LocalContext.current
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
                1 -> AlarmScreen()
                2 -> StatsScreen(vm)
                3 -> SettingsScreen(onRequestAudio, onRequestNotif)
            }
        }
    }
}

@Composable
fun HomeScreen(vm: AppViewModel, onRequestAudio: () -> Unit) {
    val ctx = LocalContext.current
    val activeDay by vm.activeDay.collectAsState()
    val day = CYCLE[activeDay]
    var showBreath by remember { mutableStateOf(false) }
    var tracking by remember { mutableStateOf(false) }
    var alarmOn by remember { mutableStateOf(AlarmScheduler.isEnabled(ctx)) }
    var noiseType by remember { mutableStateOf("") }
    var vol by remember { mutableStateOf(0.35f) }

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
                        when (d.type) {
                            "day" -> "День"
                            "night" -> "Ночь"
                            else -> "Вых"
                        },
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

        Spacer(Modifier.height(12.dp))

        Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF11182C))) {
            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                val pct = (day.hours / 8.0).coerceAtMost(1.0).toFloat()
                Canvas(Modifier.size(96.dp)) {
                    val stroke = 8.dp.toPx()
                    drawArc(Color(0xFF243052), -90f, 360f, false, style = Stroke(stroke))
                    drawArc(
                        brush = Brush.sweepGradient(
                            listOf(Color(0xFF6C8CFF), Color(0xFF39D98A))
                        ),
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
                    Text("Будильник: ${day.alarm}", fontSize = 11.sp, color = Color(0xFF7FF0B5))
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
                        Toast.makeText(
                            ctx,
                            if (alarmOn) "Будильник включён" else "Будильник выключен",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                },
                modifier = Modifier.weight(1f)
            ) { Text(if (alarmOn) "⏰ Вкл" else "⏰ Будильник") }

            Button(
                onClick = {
                    if (!tracking) {
                        onRequestAudio()
                        ContextCompat.startForegroundService(
                            ctx, Intent(ctx, SleepTrackingService::class.java)
                        )
                        tracking = true
                        Toast.makeText(ctx, "Трекер запущен", Toast.LENGTH_SHORT).show()
                    } else {
                        ctx.stopService(Intent(ctx, SleepTrackingService::class.java))
                        tracking = false
                        Toast.makeText(ctx, "Трекер остановлен", Toast.LENGTH_SHORT).show()
                    }
                },
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1F9D6B))
            ) { Text(if (tracking) "⏹ Стоп" else "🎙 Трекер") }
        }

        Spacer(Modifier.height(8.dp))

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(
                onClick = {
                    Toast.makeText(
                        ctx, "Дневной сон: 12:00–14:00 (90–120 мин)", Toast.LENGTH_LONG
                    ).show()
                },
                modifier = Modifier.weight(1f)
            ) { Text("😴 Дневной сон") }

            OutlinedButton(
                onClick = { showBreath = !showBreath },
                modifier = Modifier.weight(1f)
            ) { Text("🌬 Дыхание") }
        }

        if (showBreath) {
            Spacer(Modifier.height(12.dp))
            BreathCard()
        }

        Spacer(Modifier.height(12.dp))

        Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF11182C))) {
            Column(Modifier.padding(16.dp)) {
                Text("Звуки для сна", fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    val types = listOf("rain" to "🌧", "white" to "▫️", "pink" to "🌸")
                    types.forEach { (t, label) ->
                        OutlinedButton(
                            onClick = {
                                NoisePlayer.start(t, vol)
                                noiseType = t
                            },
                            modifier = Modifier.weight(1f)
                        ) { Text(label) }
                    }
                    OutlinedButton(
                        onClick = { NoisePlayer.stop(); noiseType = "" },
                        modifier = Modifier.weight(1f)
                    ) { Text("⏹") }
                }
                Slider(value = vol, onValueChange = { vol = it; NoisePlayer.setVolume(it) })
                if (noiseType.isNotEmpty()) {
                    Text("Включено: $noiseType", fontSize = 12.sp, color = Color(0xFF8B96B8))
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
    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF11182C))) {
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
fun AlarmScreen() {
    val ctx = LocalContext.current
    var hour by remember { mutableStateOf(AlarmScheduler.getTime(ctx).first) }
    var minute by remember { mutableStateOf(AlarmScheduler.getTime(ctx).second) }
    var enabled by remember { mutableStateOf(AlarmScheduler.isEnabled(ctx)) }

    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF11182C))) {
            Column(Modifier.padding(16.dp)) {
                Text("Умный будильник", fontWeight = FontWeight.SemiBold)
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
            }
        }
        Spacer(Modifier.height(12.dp))
        OutlinedButton(
            onClick = { AlarmScheduler.openExactAlarmSettings(ctx) },
            Modifier.fillMaxWidth()
        ) { Text("Разрешить точные будильники (Android 12+)") }
    }
}

@Composable
fun StatsScreen(vm: AppViewModel) {
    val diary by vm.diary.collectAsState()
    var note by remember { mutableStateOf("") }
    var caffeine by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF11182C))) {
            Column(Modifier.padding(16.dp)) {
                Text("Гипнограмма (демо)", fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(8.dp))
                Canvas(Modifier.fillMaxWidth().height(140.dp)) {
                    val stages = listOf(
                        0,0,2,2,3,3,3,2,1,1,2,2,0,2,3,3,2,1,1,0,2,2,3,3,2,1,1,2,0,0
                    )
                    val padL = 36f
                    val padB = 16f
                    val padT = 8f
                    val plotW = size.width - padL - 8f
                    val stepX = plotW / (stages.size - 1)
                    val stepY = (size.height - padT - padB) / 3f
                    val colors = listOf(
                        Color(0xFFFFB84D), Color(0xFF8F6CFF),
                        Color(0xFF6C8CFF), Color(0xFF39D98A)
                    )

                    for (i in 0..3) {
                        val y = padT + i * stepY
                        drawLine(Color(0x14FFFFFF), Offset(padL, y), Offset(size.width - 6f, y), 1f)
                    }

                    var prevX = padL
                    var prevY = padT + (3 - stages[0]) * stepY
                    for (i in 1 until stages.size) {
                        val x = padL + i * stepX
                        val y = padT + (3 - stages[i]) * stepY
                        drawLine(Color(0xFF6C8CFF), Offset(prevX, prevY), Offset(x, prevY), 2f)
                        drawLine(Color(0xFF6C8CFF), Offset(x, prevY), Offset(x, y), 2f)
                        prevX = x; prevY = y
                    }
                    stages.forEachIndexed { i, s ->
                        val x = padL + i * stepX
                        val y = padT + (3 - s) * stepY
                        drawCircle(colors[s], 2.5f, Offset(x, y))
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Бодр", fontSize = 10.sp, color = Color(0xFF8B96B8))
                    Text("REM", fontSize = 10.sp, color = Color(0xFF8B96B8))
                    Text("Лёгкий", fontSize = 10.sp, color = Color(0xFF8B96B8))
                    Text("Глубокий", fontSize = 10.sp, color = Color(0xFF8B96B8))
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF11182C))) {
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
fun SettingsScreen(onRequestAudio: () -> Unit, onRequestNotif: () -> Unit) {
    val ctx = LocalContext.current
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF11182C))) {
            Column(Modifier.padding(16.dp)) {
                Text("Разрешения", fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(8.dp))
                Button(onClick = onRequestAudio, Modifier.fillMaxWidth()) {
                    Text("Разрешить микрофон")
                }
                Spacer(Modifier.height(6.dp))
                Button(onClick = onRequestNotif, Modifier.fillMaxWidth()) {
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

        Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF11182C))) {
            Column(Modifier.padding(16.dp)) {
                Text("HUAWEI / EMUI 14.2", fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(8.dp))
                Text(
                    "1. Батарея → Запуск приложений → SleepShift → Управлять вручную: Автозапуск, Косвенный запуск, Работа в фоне.\n" +
                        "2. Батарея → Отключить оптимизацию батареи для SleepShift.\n" +
                        "3. В списке недавних приложений закрепите карточку (замок).\n" +
                        "4. Разрешите точные будильники и уведомления.",
                    fontSize = 13.sp, color = Color(0xFFC6D0F2)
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
    }
}
