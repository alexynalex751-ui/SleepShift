package com.sleepshift.app

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val store = DiaryStore(app)
    private val _activeDay = MutableStateFlow(0)
    val activeDay: StateFlow<Int> = _activeDay

    private val _diary = MutableStateFlow(store.load())
    val diary: StateFlow<List<DiaryEntry>> = _diary

    fun selectDay(i: Int) { _activeDay.value = i }

    fun addEntry(note: String, caffeine: Boolean) {
        val entry = DiaryEntry(
            date = SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault()).format(Date()),
            note = note,
            caffeine = caffeine
        )
        val newList = _diary.value + entry
        _diary.value = newList
        viewModelScope.launch { store.save(newList) }
    }
}
