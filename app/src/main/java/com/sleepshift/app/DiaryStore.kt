package com.sleepshift.app

import android.content.Context
import androidx.security.crypto.EncryptedFile
import androidx.security.crypto.MasterKey
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

class DiaryStore(private val context: Context) {
    private val masterKey = MasterKey.Builder(context)
        .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
        .build()

    private val file = File(context.filesDir, "diary.enc")

    fun load(): List<DiaryEntry> {
        if (!file.exists()) return emptyList()
        return try {
            val enc = EncryptedFile.Builder(
                context, file, masterKey, EncryptedFile.FileEncryptionScheme.AES256_GCM_HKDF_4KB
            ).build()
            val text = enc.openFileInput().bufferedReader().use { it.readText() }
            val arr = JSONArray(text)
            (0 until arr.length()).map {
                val o = arr.getJSONObject(it)
                DiaryEntry(o.getString("date"), o.getString("note"), o.optBoolean("caffeine"))
            }
        } catch (_: Exception) { emptyList() }
    }

    fun save(entries: List<DiaryEntry>) {
        val arr = JSONArray()
        entries.forEach { e ->
            arr.put(JSONObject().apply {
                put("date", e.date)
                put("note", e.note)
                put("caffeine", e.caffeine)
            })
        }
        val enc = EncryptedFile.Builder(
            context, file, masterKey, EncryptedFile.FileEncryptionScheme.AES256_GCM_HKDF_4KB
        ).build()
        enc.openFileOutput().bufferedWriter().use { it.write(arr.toString()) }
    }
}
