package com.sleepshift.app

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import kotlin.math.sqrt

class SleepTrackingService : Service(), SensorEventListener {
    private var audioRecord: AudioRecord? = null
    private var recording = false
    private var sensorManager: SensorManager? = null
    private var accel: Sensor? = null
    private var noiseSum = 0.0
    private var noiseCount = 0
    private var motionSum = 0.0
    private var motionCount = 0

    override fun onCreate() {
        super.onCreate()
        createChannel()
        sensorManager = getSystemService(Context.SENSOR_SERVICE) as SensorManager
        accel = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("SleepShift")
            .setContentText("Трекер сна активен")
            .setSmallIcon(android.R.drawable.ic_menu_info_details)
            .setOngoing(true)
            .build()

        val type = if (Build.VERSION.SDK_INT >= 34)
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE or
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        else 0

        ServiceCompat.startForeground(this, 1, notification, type)

        startRecording()
        sensorManager?.registerListener(this, accel, SensorManager.SENSOR_DELAY_NORMAL)
        return START_STICKY
    }

    private fun startRecording() {
        val minBuf = AudioRecord.getMinBufferSize(
            16000, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT
        )
        try {
            audioRecord = AudioRecord(
                MediaRecorder.AudioSource.MIC, 16000,
                AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT,
                minBuf.coerceAtLeast(2048)
            )
            audioRecord?.startRecording()
            recording = true
            Thread {
                val buf = ShortArray(1024)
                while (recording) {
                    val n = audioRecord?.read(buf, 0, buf.size) ?: -1
                    if (n > 0) {
                        var sum = 0.0
                        for (i in 0 until n) sum += buf[i].toDouble() * buf[i]
                        val rms = sqrt(sum / n)
                        synchronized(this@SleepTrackingService) {
                            noiseSum += rms
                            noiseCount++
                        }
                    }
                }
            }.start()
        } catch (_: SecurityException) { }
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (event?.sensor?.type == Sensor.TYPE_ACCELEROMETER) {
            val x = event.values[0]
            val y = event.values[1]
            val z = event.values[2]
            val mag = sqrt((x * x + y * y + z * z).toDouble())
            synchronized(this) {
                motionSum += mag
                motionCount++
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    override fun onDestroy() {
        recording = false
        try { audioRecord?.stop() } catch (_: Exception) {}
        audioRecord?.release()
        audioRecord = null
        sensorManager?.unregisterListener(this)
        synchronized(this) {
            lastNoise = if (noiseCount > 0) noiseSum / noiseCount else 0.0
            lastMotion = if (motionCount > 0) motionSum / motionCount else 0.0
        }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            val ch = NotificationChannel(
                CHANNEL_ID, "Трекер сна", NotificationManager.IMPORTANCE_LOW
            )
            getSystemService(NotificationManager::class.java).createNotificationChannel(ch)
        }
    }

    companion object {
        const val CHANNEL_ID = "sleep_tracker"
        @Volatile var lastNoise: Double = 0.0
        @Volatile var lastMotion: Double = 0.0
    }
}
