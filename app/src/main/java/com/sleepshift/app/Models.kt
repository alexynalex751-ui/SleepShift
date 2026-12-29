package com.sleepshift.app

import java.util.concurrent.TimeUnit

data class CycleDay(
    val label: String,
    val type: String, // "day", "night", "off"
    val title: String,
    val shift: String,
    val sleepWindow: String,
    val sleepStartHour: Int,
    val sleepStartMin: Int,
    val targetHours: Double,
    val alarmStart: String,
    val alarmEnd: String,
    val alarmEndHour: Int,
    val alarmEndMin: Int,
    val scenario: String,
    val caffeineCutoff: String,
    val caffeineHour: Int,
    val caffeineMin: Int,
    val nap: String,
    val napHour: Int,
    val napMin: Int,
    val napDurationMin: Int
)

data class DiaryEntry(
    val date: String,
    val note: String,
    val caffeine: Boolean = false,
    val rating: Int = 3
)

data class SleepSession(
    val id: Long,
    val dateLabel: String,
    val startMillis: Long,
    val endMillis: Long,
    val durationMin: Int,
    val avgNoise: Double,
    val avgMotion: Double,
    val qualityScore: Int,
    val stages: List<Int>,
    val noiseTimeline: List<Double> = emptyList(),
    val motionTimeline: List<Double> = emptyList(),
    val actualWakeMillis: Long = 0L
)

data class AppSettings(
    val targetSleepHours: Double = 8.0,
    val smartAlarmEnabled: Boolean = false,
    val alarmWindowMinutes: Int = 30,
    val anchorDateMillis: Long = System.currentTimeMillis(),
    val manualCycleOverride: Int = -1,
    val caffeineSensitive: Boolean = true,
    val remindersEnabled: Boolean = true,
    val alarmSoundEnabled: Boolean = true,
    val alarmVibrateEnabled: Boolean = true,
    val trendDays: Int = 7
)

val CYCLE = listOf(
    CycleDay(
        "Д1", "day", "Дневная смена", "08:00 – 20:00",
        "22:30 – 06:30", 22, 30, 8.0, "06:00", "06:30", 6, 30,
        "После дневной смены: не ешьте тяжёлое после 19:00, яркий свет за 2 ч до сна, кофеин до 14:00.",
        "14:00", 14, 0, "Не требуется, если спали 8 ч", 0, 0, 0
    ),
    CycleDay(
        "Д2", "day", "Вторая дневная", "08:00 – 20:00",
        "22:30 – 06:30", 22, 30, 8.0, "06:00", "06:30", 6, 30,
        "Вторая дневная: держите тот же режим. Утром — яркий свет сразу после подъёма.",
        "14:00", 14, 0, "Короткий перерыв 15–20 мин до 15:00 при сонливости", 14, 0, 20
    ),
    CycleDay(
        "В1", "off", "Выходной после дня", "Отдых",
        "23:00 – 08:00", 23, 0, 9.0, "07:30", "08:00", 8, 0,
        "Первый выходной: отсыпайтесь, но не более 9–10 ч. Не сбивайте вечерний ритм.",
        "16:00", 16, 0, "Можно подремать 20 мин в 14:00", 14, 0, 20
    ),
    CycleDay(
        "В2", "off", "Подготовка к ночам", "Настройка на ночь",
        "00:00 – 08:00 + дневной сон 12:00–14:00", 0, 0, 8.0, "11:30", "12:00", 12, 0,
        "Переход день → ночь: лягте позже (к 00:00), утром встаньте к 08:00, затем обязательный дневной сон 12:00–14:00 (90–120 мин). Кофеин до 11:00.",
        "11:00", 11, 0, "Дневной сон 12:00–14:00 (90–120 мин) — обязателен", 12, 0, 90
    ),
    CycleDay(
        "Н1", "night", "Ночная смена", "20:00 – 08:00",
        "08:30 – 15:30", 8, 30, 7.0, "15:00", "15:30", 15, 30,
        "После ночи: тёмная комната, беруши/шум, плотный завтрак перед сном. Не пейте кофе после 03:00.",
        "03:00", 3, 0, "Вечером 18:30–19:00 можно вздремнуть 20–30 мин", 18, 30, 30
    ),
    CycleDay(
        "Н2", "night", "Вторая ночная", "20:00 – 08:00",
        "08:30 – 15:30", 8, 30, 7.0, "15:00", "15:30", 15, 30,
        "Вторая ночь: максимально тёмный и тихий сон 08:30–15:30. Кофеин до 02:00–03:00.",
        "03:00", 3, 0, "До смены 16:00–18:00 дневной сон 60–90 мин", 16, 0, 60
    ),
    CycleDay(
        "В3", "off", "Выходной после ночи", "Восстановление",
        "08:30 – 14:30 + 22:30 – 06:30", 22, 30, 8.5, "06:00", "06:30", 6, 30,
        "Переход ночь → день: после смены поспите до 13:30–14:30 (не дольше!), вечером ложитесь к 22:30–23:00. Избегайте кофеина после 12:00.",
        "12:00", 12, 0, "После смены сон 08:30–14:30, вечером обычный отбой", 8, 30, 360
    ),
    CycleDay(
        "В4", "off", "Второй выходной", "Возврат к дню",
        "23:00 – 07:00", 23, 0, 8.0, "06:30", "07:00", 7, 0,
        "Возврат к дневному ритму: подъём в 07:00, яркий свет утром. Отбой 23:00.",
        "14:00", 14, 0, "Без дневного сна, чтобы накопить сон к ночи", 0, 0, 0
    )
)

fun currentCycleIndex(settings: AppSettings): Int {
    if (settings.manualCycleOverride in 0..7) return settings.manualCycleOverride
    val diff = System.currentTimeMillis() - settings.anchorDateMillis
    val days = TimeUnit.MILLISECONDS.toDays(diff).toInt()
    return ((days % 8) + 8) % 8
}

fun calcSleepDebtMinutes(sessions: List<SleepSession>, settings: AppSettings, days: Int = 7): Int {
    val targetPerDay = (settings.targetSleepHours * 60).toInt()
    val recent = sessions.takeLast(days)
    if (recent.isEmpty()) return 0
    val actual = recent.sumOf { it.durationMin }
    val expected = targetPerDay * recent.size
    return (expected - actual).coerceAtLeast(0)
}

fun parseHourMin(str: String): Pair<Int, Int> {
    val parts = str.trim().split(":")
    val h = parts.getOrNull(0)?.toIntOrNull() ?: 6
    val m = parts.getOrNull(1)?.toIntOrNull() ?: 30
    return h to m
}

fun windowMinutesBetween(start: String, end: String): Int {
    val (sh, sm) = parseHourMin(start)
    val (eh, em) = parseHourMin(end)
    val diff = (eh * 60 + em) - (sh * 60 + sm)
    return if (diff > 0) diff else 30
}
