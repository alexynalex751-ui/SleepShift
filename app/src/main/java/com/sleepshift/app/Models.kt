package com.sleepshift.app

data class CycleDay(
    val label: String,
    val type: String, // "day", "night", "off"
    val title: String,
    val shift: String,
    val sleepWindow: String,
    val hours: Double,
    val alarm: String
)

data class DiaryEntry(
    val date: String,
    val note: String,
    val caffeine: Boolean = false
)

val CYCLE = listOf(
    CycleDay("Д1","day","Дневная смена","08:00 – 20:00","22:30 – 06:30",8.0,"06:00–06:30"),
    CycleDay("Д2","day","Дневная смена","08:00 – 20:00","22:30 – 06:30",8.0,"06:00–06:30"),
    CycleDay("В1","off","Выходной после дня","Отдых","23:00 – 08:00",9.0,"07:30–08:00"),
    CycleDay("В2","off","Второй выходной","Подготовка к ночам","00:00 – 08:00 + дневной сон 12:00–14:00",8.0,"11:30–12:00"),
    CycleDay("Н1","night","Ночная смена","20:00 – 08:00","08:30 – 15:30",7.0,"15:00–15:30"),
    CycleDay("Н2","night","Ночная смена","20:00 – 08:00","08:30 – 15:30",7.0,"15:00–15:30"),
    CycleDay("В3","off","Выходной после ночи","Восстановление","08:30 – 14:30 + 22:30 – 06:30",8.5,"06:00–06:30"),
    CycleDay("В4","off","Второй выходной","Возврат к дню","23:00 – 07:00",8.0,"06:30–07:00")
)
