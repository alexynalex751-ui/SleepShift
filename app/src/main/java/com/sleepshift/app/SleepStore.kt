package com.sleepshift.app

import android.content.Context
import androidx.security.crypto.EncryptedFile
import androidx.security.crypto.MasterKey
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

class SleepStore(private val context: Context) {
    private val masterKey = MasterKey.Builder(context)
        .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
        .build()

    private val diaryFile = File(context.filesDir, "diary_v2.enc")
    private val sessionsFile = File(context.filesDir, "sessions_v2.enc")
    private val settingsFile = File(context.filesDir, "settings_v2.enc")

    private fun readEncrypted(file: File): String? {
        if (!file.exists()) return null
        return try {
            val enc = EncryptedFile.Builder(
                context, file, masterKey, EncryptedFile.FileEncryptionScheme.AES256_GCM_HKDF_4KB
            ).build()
            enc.openFileInput().bufferedReader().use { it.readText() }
        } catch (_: Exception) { null }
    }

    private fun writeEncrypted(file: File, text: String) {
        val enc = EncryptedFile.Builder(
            context, file, masterKey, EncryptedFile.FileEncryptionScheme.AES256_GCM_HKDF_4KB
        ).build()
        enc.openFileOutput().bufferedWriter().use { it.write(text) }
    }

    fun loadDiary(): List<DiaryEntry> {
        val text = readEncrypted(diaryFile) ?: return emptyList()
        return try {
            val arr = JSONArray(text)
            (0 until arr.length()).map {
                val o = arr.getJSONObject(it)
                DiaryEntry(
                    o.getString("date"),
                    o.getString("note"),
                    o.optBoolean("caffeine"),
                    o.optInt("rating", 3)
                )
            }
        } catch (_: Exception) { emptyList() }
    }

    fun saveDiary(entries: List<DiaryEntry>) {
        val arr = JSONArray()
        entries.forEach { e ->
            arr.put(JSONObject().apply {
                put("date", e.date)
                put("note", e.note)
                put("caffeine", e.caffeine)
                put("rating", e.rating)
            })
        }
        writeEncrypted(diaryFile, arr.toString())
    }

    fun loadSessions(): List<SleepSession> {
        val text = readEncrypted(sessionsFile) ?: return emptyList()
        return try {
            val arr = JSONArray(text)
            (0 until arr.length()).map {
                val o = arr.getJSONObject(it)
                val stagesArr = o.optJSONArray("stages")
                val stages = mutableListOf<Int>()
                if (stagesArr != null) {
                    for (j in 0 until stagesArr.length()) stages.add(stagesArr.getInt(j))
                }
                SleepSession(
                    o.getLong("id"),
                    o.getString("dateLabel"),
                    o.getLong("startMillis"),
                    o.getLong("endMillis"),
                    o.getInt("durationMin"),
                    o.optDouble("avgNoise", 0.0),
                    o.optDouble("avgMotion", 0.0),
                    o.optInt("qualityScore", 70),
                    stages
                )
            }
        } catch (_: Exception) { emptyList() }
    }

    fun saveSessions(list: List<SleepSession>) {
        val arr = JSONArray()
        list.forEach { s ->
            val stagesArr = JSONArray()
            s.stages.forEach { stagesArr.put(it) }
            arr.put(JSONObject().apply {
                put("id", s.id)
                put("dateLabel", s.dateLabel)
                put("startMillis", s.startMillis)
                put("endMillis", s.endMillis)
                put("durationMin", s.durationMin)
                put("avgNoise", s.avgNoise)
                put("avgMotion", s.avgMotion)
                put("qualityScore", s.qualityScore)
                put("stages", stagesArr)
            })
        }
        writeEncrypted(sessionsFile, arr.toString())
    }

    fun loadSettings(): AppSettings {
        val text = readEncrypted(settingsFile) ?: return AppSettings()
        return try {
            val o = JSONObject(text)
            AppSettings(
                targetSleepHours = o.optDouble("targetSleepHours", 8.0),
                smartAlarmEnabled = o.optBoolean("smartAlarmEnabled", false),
                alarmWindowMinutes = o.optInt("alarmWindowMinutes", 30),
                anchorDateMillis = o.optLong("anchorDateMillis", System.currentTimeMillis()),
                manualCycleOverride = o.optInt("manualCycleOverride", -1),
                caffeineSensitive = o.optBoolean("caffeineSensitive", true)
            )
        } catch (_: Exception) { AppSettings() }
    }

    fun saveSettings(s: AppSettings) {
        val o = JSONObject().apply {
            put("targetSleepHours", s.targetSleepHours)
            put("smartAlarmEnabled", s.smartAlarmEnabled)
            put("alarmWindowMinutes", s.alarmWindowMinutes)
            put("anchorDateMillis", s.anchorDateMillis)
            put("manualCycleOverride", s.manualCycleOverride)
            put("caffeineSensitive", s.caffeineSensitive)
        }
        writeEncrypted(settingsFile, o.toString())
    }

    fun exportJson(): String {
        val root = JSONObject()
        root.put("exportedAt", System.currentTimeMillis())
        val diaryArr = JSONArray()
        loadDiary().forEach { e ->
            diaryArr.put(JSONObject().apply {
                put("date", e.date); put("note", e.note)
                put("caffeine", e.caffeine); put("rating", e.rating)
            })
        }
        root.put("diary", diaryArr)
        val sessArr = JSONArray()
        loadSessions().forEach { s ->
            sessArr.put(JSONObject().apply {
                put("id", s.id); put("dateLabel", s.dateLabel)
                put("durationMin", s.durationMin); put("avgNoise", s.avgNoise)
                put("avgMotion", s.avgMotion); put("qualityScore", s.qualityScore)
            })
        }
        root.put("sessions", sessArr)
        return root.toString(2)
    }

    fun clearAll() {
        diaryFile.delete()
        sessionsFile.delete()
        settingsFile.delete()
    }
}
