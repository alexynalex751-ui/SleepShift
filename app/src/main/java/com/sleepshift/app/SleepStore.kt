package com.sleepshift.app

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.security.crypto.EncryptedFile
import androidx.security.crypto.MasterKey
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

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
                val stages = mutableListOf<Int>()
                o.optJSONArray("stages")?.let { a ->
                    for (j in 0 until a.length()) stages.add(a.getInt(j))
                }
                val noiseTl = mutableListOf<Double>()
                o.optJSONArray("noiseTimeline")?.let { a ->
                    for (j in 0 until a.length()) noiseTl.add(a.getDouble(j))
                }
                val motionTl = mutableListOf<Double>()
                o.optJSONArray("motionTimeline")?.let { a ->
                    for (j in 0 until a.length()) motionTl.add(a.getDouble(j))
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
                    stages,
                    noiseTl,
                    motionTl,
                    o.optLong("actualWakeMillis", 0L)
                )
            }
        } catch (_: Exception) { emptyList() }
    }

    fun saveSessions(list: List<SleepSession>) {
        val arr = JSONArray()
        list.forEach { s ->
            arr.put(JSONObject().apply {
                put("id", s.id)
                put("dateLabel", s.dateLabel)
                put("startMillis", s.startMillis)
                put("endMillis", s.endMillis)
                put("durationMin", s.durationMin)
                put("avgNoise", s.avgNoise)
                put("avgMotion", s.avgMotion)
                put("qualityScore", s.qualityScore)
                put("stages", JSONArray(s.stages))
                put("noiseTimeline", JSONArray(s.noiseTimeline))
                put("motionTimeline", JSONArray(s.motionTimeline))
                put("actualWakeMillis", s.actualWakeMillis)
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
                caffeineSensitive = o.optBoolean("caffeineSensitive", true),
                remindersEnabled = o.optBoolean("remindersEnabled", true),
                alarmSoundEnabled = o.optBoolean("alarmSoundEnabled", true),
                alarmVibrateEnabled = o.optBoolean("alarmVibrateEnabled", true),
                trendDays = o.optInt("trendDays", 7)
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
            put("remindersEnabled", s.remindersEnabled)
            put("alarmSoundEnabled", s.alarmSoundEnabled)
            put("alarmVibrateEnabled", s.alarmVibrateEnabled)
            put("trendDays", s.trendDays)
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
                put("startMillis", s.startMillis); put("endMillis", s.endMillis)
                put("durationMin", s.durationMin); put("avgNoise", s.avgNoise)
                put("avgMotion", s.avgMotion); put("qualityScore", s.qualityScore)
                put("stages", JSONArray(s.stages))
                put("noiseTimeline", JSONArray(s.noiseTimeline))
                put("motionTimeline", JSONArray(s.motionTimeline))
                put("actualWakeMillis", s.actualWakeMillis)
            })
        }
        root.put("sessions", sessArr)
        return root.toString(2)
    }

    fun importJson(json: String): Boolean {
        return try {
            val root = JSONObject(json)
            root.optJSONArray("diary")?.let { arr ->
                val list = mutableListOf<DiaryEntry>()
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    list.add(DiaryEntry(
                        o.getString("date"), o.getString("note"),
                        o.optBoolean("caffeine"), o.optInt("rating", 3)
                    ))
                }
                saveDiary(list)
            }
            root.optJSONArray("sessions")?.let { arr ->
                val list = mutableListOf<SleepSession>()
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val stages = mutableListOf<Int>()
                    o.optJSONArray("stages")?.let { a ->
                        for (j in 0 until a.length()) stages.add(a.getInt(j))
                    }
                    val noiseTl = mutableListOf<Double>()
                    o.optJSONArray("noiseTimeline")?.let { a ->
                        for (j in 0 until a.length()) noiseTl.add(a.getDouble(j))
                    }
                    val motionTl = mutableListOf<Double>()
                    o.optJSONArray("motionTimeline")?.let { a ->
                        for (j in 0 until a.length()) motionTl.add(a.getDouble(j))
                    }
                    list.add(SleepSession(
                        o.getLong("id"), o.getString("dateLabel"),
                        o.optLong("startMillis", 0L), o.optLong("endMillis", 0L),
                        o.getInt("durationMin"), o.optDouble("avgNoise", 0.0),
                        o.optDouble("avgMotion", 0.0), o.optInt("qualityScore", 70),
                        stages, noiseTl, motionTl, o.optLong("actualWakeMillis", 0L)
                    ))
                }
                saveSessions(list)
            }
            true
        } catch (_: Exception) { false }
    }

    fun exportToDownloads(): String? {
        val json = exportJson()
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
        val fileName = "SleepShift_backup_$stamp.json"
        return try {
            if (Build.VERSION.SDK_INT >= 29) {
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                    put(MediaStore.MediaColumns.MIME_TYPE, "application/json")
                    put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/SleepShift")
                }
                val uri: Uri? = context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                uri?.let {
                    context.contentResolver.openOutputStream(it)?.bufferedWriter()?.use { w -> w.write(json) }
                    "Download/SleepShift/$fileName"
                }
            } else {
                val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "SleepShift")
                dir.mkdirs()
                val file = File(dir, fileName)
                file.writeText(json)
                file.absolutePath
            }
        } catch (_: Exception) { null }
    }

    fun clearAll() {
        diaryFile.delete()
        sessionsFile.delete()
        settingsFile.delete()
    }
}
