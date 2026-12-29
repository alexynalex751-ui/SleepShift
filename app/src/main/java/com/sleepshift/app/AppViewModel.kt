package com.sleepshift.app

import android.app.Application
import android.content.Intent
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val store = SleepStore(app)

    private val _settings = MutableStateFlow(store.loadSettings())
    val settings: StateFlow<AppSettings> = _settings

    private val _activeDay = MutableStateFlow(currentCycleIndex(_settings.value))
    val activeDay: StateFlow<Int> = _activeDay

    private val _diary = MutableStateFlow(store.loadDiary())
    val diary: StateFlow<List<DiaryEntry>> = _diary

    private val _sessions = MutableStateFlow(store.loadSessions())
    val sessions: StateFlow<List<SleepSession>> = _sessions

    fun selectDay(i: Int) {
        _activeDay.value = i
    }

    fun autoDetectDay() {
        _activeDay.value = currentCycleIndex(_settings.value)
    }

    fun updateSettings(new: AppSettings) {
        _settings.value = new
        store.saveSettings(new)
        _activeDay.value = currentCycleIndex(new)
    }

    fun addEntry(note: String, caffeine: Boolean, rating: Int = 3) {
        val entry = DiaryEntry(
            date = SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault()).format(Date()),
            note = note,
            caffeine = caffeine,
            rating = rating
        )
        val newList = _diary.value + entry
        _diary.value = newList
        store.saveDiary(newList)
    }

    fun startTracking() {
        val ctx = getApplication<Application>()
        ContextCompat.startForegroundService(
            ctx, Intent(ctx, SleepTrackingService::class.java)
        )
    }

    fun stopTracking() {
        val ctx = getApplication<Application>()
        ctx.stopService(Intent(ctx, SleepTrackingService::class.java))
        viewModelScope.launch {
            delay(600)
            reloadSessions()
        }
    }

    fun reloadSessions() {
        _sessions.value = store.loadSessions()
    }

    fun addDemoSession() {
        val now = System.currentTimeMillis()
        val session = SleepSession(
            id = now,
            dateLabel = SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault()).format(Date(now - 8 * 3600_000L)),
            startMillis = now - 8 * 3600_000L,
            endMillis = now - 30 * 60_000L,
            durationMin = 450,
            avgNoise = 950.0,
            avgMotion = 10.2,
            qualityScore = 82,
            stages = listOf(0,2,2,3,3,3,2,2,1,1,2,3,3,2,1,2,2,3,3,2,1,1,2,0)
        )
        val list = _sessions.value + session
        _sessions.value = list
        store.saveSessions(list)
    }

    fun exportJson(): String = store.exportJson()

    fun clearAllData() {
        store.clearAll()
        _diary.value = emptyList()
        _sessions.value = emptyList()
        _settings.value = AppSettings()
        store.saveSettings(_settings.value)
        _activeDay.value = currentCycleIndex(_settings.value)
    }

    fun sleepDebtMinutes(): Int =
        calcSleepDebtMinutes(_sessions.value, _settings.value)
}
