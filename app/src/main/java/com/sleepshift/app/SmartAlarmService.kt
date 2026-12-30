package com.sleepshift.app
import com.sleepshift.app.AlarmScheduler

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import kotlinx.coroutines.*
import kotlin.math.sqrt

class SmartAlarmStartReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val deadline = intent.getLongExtra("deadline", 0L)
        val svc = Intent(context, SmartAlarmService::class.java).putExtra("deadline", deadline)
        if (Build.VERSION.SDK_INT >= 26) {
            context.startForegroundService(svc)
        } else {
            context.startService(svc)
        }
    }
}

class SmartAlarmService : Service(), SensorEventListener {
    private var sensorManager: SensorManager? = null
    private var accel: Sensor? = null
    private var deadlineMillis = 0L
    private var startMillis = 0L
    private val scope = CoroutineScope(Dispatchers.Default + SupervisorJob())
    private var triggered = false

    override fun onCreate() {
        super.onCreate()
        sensorManager = getSystemService(Context.SENSOR_SERVICE) as SensorManager
        accel = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        deadlineMillis = intent?.getLongExtra("deadline", 0L) ?: 0L
        if (deadlineMillis <= 0L) {
            val cal = java.util.Calendar.getInstance()
            val (h, m) = AlarmScheduler.getTime(this)
            cal.set(java.util.Calendar.HOUR_OF_DAY, h)
            cal.set(java.util.Calendar.MINUTE, m)
            cal.set(java.util.Calendar.SECOND, 0)
            if (cal.timeInMillis <= System.currentTimeMillis()) cal.add(java.util.Calendar.DAY_OF_YEAR, 1)
            deadlineMillis = cal.timeInMillis
        }
        startMillis = System.currentTimeMillis()
        triggered = false

        createChannel()
        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Умный будильник")
            .setContentText("Следим за фазой сна до пробуждения")
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setOngoing(true)
            .build()

        val type = if (Build.VERSION.SDK_INT >= 34)
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        else 0
        ServiceCompat.startForeground(this, 2, notification, type)

        sensorManager?.registerListener(this, accel, SensorManager.SENSOR_DELAY_NORMAL)

        scope.launch {
            while (isActive && !triggered) {
                val now = System.currentTimeMillis()
                if (now >= deadlineMillis - 60_000L) {
                    fireAlarm()
                    break
                }
                delay(1000)
            }
        }
        return START_STICKY
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (triggered || event?.sensor?.type != Sensor.TYPE_ACCELEROMETER) return
        val now = System.currentTimeMillis()
        if (now - startMillis < 90_000L) return // даём 1.5 минуты на успокоение
        val x = event.values[0]; val y = event.values[1]; val z = event.values[2]
        val mag = sqrt((x * x + y * y + z * z).toDouble())
        if (mag > 11.3) {
            fireAlarm()
        }
    }

    private fun fireAlarm() {
        if (triggered) return
        triggered = true
        val intent = Intent(this, AlarmReceiver::class.java).apply {
            putExtra("smart", true)
        }
        sendBroadcast(intent)
        stopSelf()
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    override fun onDestroy() {
        sensorManager?.unregisterListener(this)
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            val ch = NotificationChannel(CHANNEL_ID, "Умный будильник", NotificationManager.IMPORTANCE_LOW)
            getSystemService(NotificationManager::class.java).createNotificationChannel(ch)
        }
    }

    companion object {
        const val CHANNEL_ID = "smart_alarm_service"
        @Volatile var isRunning = false
    }
}
