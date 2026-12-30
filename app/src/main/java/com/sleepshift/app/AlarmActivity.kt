package com.sleepshift.app

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.os.Build
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.*

class AlarmActivity : ComponentActivity() {
    private var player: MediaPlayer? = null
    private var volume = 0.0f

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        }
        val store = SleepStore(this)
        val settings = store.loadSettings()
        startRinging(settings.alarmSoundEnabled, settings.alarmVibrateEnabled)

        setContent {
            SleepShiftTheme {
                Box(Modifier.fillMaxSize()) {
                    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                        Column(
                            Modifier.fillMaxSize().padding(24.dp),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text("Пора вставать", fontSize = 28.sp)
                            val time = remember {
                                SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
                            }
                            Text(time, fontSize = 64.sp)
                            Spacer(Modifier.height(40.dp))
                            Button(
                                onClick = { snooze(); finish() },
                                Modifier.fillMaxWidth().height(56.dp)
                            ) { Text("Отложить 5 минут") }
                            Spacer(Modifier.height(12.dp))
                            Button(
                                onClick = { markAwakeAndFinish(); finish() },
                                Modifier.fillMaxWidth().height(56.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1F9D6B))
                            ) { Text("Я встал") }
                            Spacer(Modifier.height(12.dp))
                            OutlinedButton(
                                onClick = { stopRinging(); finish() },
                                Modifier.fillMaxWidth().height(56.dp)
                            ) { Text("Остановить") }
                        }
                    }
                    LaunchedEffect(Unit) {
                        while (true) {
                            volume = (volume + 0.05f).coerceAtMost(1f)
                            player?.setVolume(volume, volume)
                            delay(3000)
                        }
                    }
                }
            }
        }
    }

    private fun markAwakeAndFinish() {
        val store = SleepStore(this)
        val sessions = store.loadSessions().toMutableList()
        if (sessions.isNotEmpty()) {
            val last = sessions.last()
            sessions[sessions.lastIndex] = last.copy(actualWakeMillis = System.currentTimeMillis())
            store.saveSessions(sessions)
        }
        getSharedPreferences("sleep_prefs", Context.MODE_PRIVATE)
            .edit().putLong("last_wake_millis", System.currentTimeMillis()).apply()
    }

    private fun startRinging(sound: Boolean, vibrate: Boolean) {
        if (sound) {
            try {
                val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                    ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
                player = MediaPlayer().apply {
                    setDataSource(this@AlarmActivity, uri)
                    setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ALARM)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    isLooping = true
                    prepare()
                    start()
                }
            } catch (_: Exception) {}
        }
        if (vibrate) {
            try {
                val vib = getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
                val pattern = longArrayOf(0, 700, 500, 700)
                if (Build.VERSION.SDK_INT >= 26) {
                    vib.vibrate(VibrationEffect.createWaveform(pattern, 0))
                } else {
                    @Suppress("DEPRECATION")
                    vib.vibrate(pattern, 0)
                }
            } catch (_: Exception) {}
        }
    }

    private fun stopRinging() {
        try { player?.stop() } catch (_: Exception) {}
        player?.release()
        player = null
        try {
            (getSystemService(Context.VIBRATOR_SERVICE) as Vibrator).cancel()
        } catch (_: Exception) {}
    }

    private fun snooze() {
        stopRinging()
        val cal = Calendar.getInstance().apply { add(Calendar.MINUTE, 5) }
        val am = getSystemService(ALARM_SERVICE) as AlarmManager
        val intent = Intent(this, AlarmReceiver::class.java)
        val pi = PendingIntent.getBroadcast(
            this, 43, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        am.setAlarmClock(AlarmManager.AlarmClockInfo(cal.timeInMillis, pi), pi)
    }

    override fun onDestroy() {
        stopRinging()
        super.onDestroy()
    }
}
