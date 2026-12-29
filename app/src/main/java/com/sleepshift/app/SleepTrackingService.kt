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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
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
    private var startMillis = 0L

    private val noiseTimeline = mutableListOf<Double>()
    private val motionTimeline = mutableListOf<Double>()

    override fun onCreate() {
        super.onCreate()
        createChannel()
        sensorManager = getSystemService(Context.SENSOR_SERVICE) as SensorManager
        accel = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == "STOP_TRACKING") {
            stopSelf()
            return START_NOT_STICKY
        }

        startMillis = System.currentTimeMillis()
        elapsedSeconds = 0
        liveNoise = 0.0
        liveMotion = 0.0
        noiseSum = 0.0
        noiseCount = 0
        motionSum = 0.0
        motionCount = 0
        noiseTimeline.clear()
        motionTimeline.clear()
        isRunning = true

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
                var lastTick = System.currentTimeMillis()
                var lastTimelineTick = System.currentTimeMillis()
                while (recording) {
                    val n = audioRecord?.read(buf, 0, buf.size) ?: -1
                    if (n > 0) {
                        var sum = 0.0
                        for (i in 0 until n) sum += buf[i].toDouble() * buf[i]
                        val rms = sqrt(sum / n)
                        synchronized(this@SleepTrackingService) {
                            noiseSum += rms
                            noiseCount++
                            liveNoise = (liveNoise * 0.8) + (rms * 0.2)
                        }
                        val now = System.currentTimeMillis()
                        if (now - lastTick >= 1000) {
                            elapsedSeconds = ((now - startMillis) / 1000).toInt()
                            lastTick = now
                        }
                        if (now - lastTimelineTick >= 30_000 && noiseTimeline.size < 480) {
                            synchronized(this@SleepTrackingService) {
                                noiseTimeline.add(liveNoise)
                                motionTimeline.add(liveMotion)
                            }
                            lastTimelineTick = now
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
                liveMotion = (liveMotion * 0.8) + (mag * 0.2)
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    override fun onDestroy() {
        isRunning = false
        recording = false
        try { audioRecord?.stop() } catch (_: Exception) {}
        audioRecord?.release()
        audioRecord = null
        sensorManager?.unregisterListener(this)

        val endMillis = System.currentTimeMillis()
        val durationMin = ((endMillis - startMillis) / 60000).toInt().coerceAtLeast(1)
        val avgNoise = if (noiseCount > 0) noiseSum / noiseCount else 0.0
        val avgMotion = if (motionCount > 0) motionSum / motionCount else 0.0

        val quality = when {
            avgMotion < 10.5 && avgNoise < 1500 -> 88
            avgMotion < 11.0 -> 76
            else -> 62
        }

        val stages = mutableListOf<Int>()
        val points = 24
        val noiseTlCopy = noiseTimeline.toList()
        val motionTlCopy = motionTimeline.toList()
        for (i in 0 until points) {
            val pos = i.toDouble() / points
            val stage = when {
                pos < 0.08 -> 0
                pos < 0.28 -> 3
                pos < 0.45 -> 2
                pos < 0.58 -> 1
                pos < 0.78 -> 3
                pos < 0.92 -> 2
                else -> 0
            }
            stages.add(stage)
        }

        val session = SleepSession(
            id = System.currentTimeMillis(),
            dateLabel = SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault()).format(Date(startMillis)),
            startMillis = startMillis,
            endMillis = endMillis,
            durationMin = durationMin,
            avgNoise = avgNoise,
            avgMotion = avgMotion,
            qualityScore = quality,
            stages = stages,
            noiseTimeline = noiseTlCopy,
            motionTimeline = motionTlCopy
        )

        try {
            val store = SleepStore(applicationContext)
            val list = store.loadSessions().toMutableList()
            list.add(session)
            store.saveSessions(list)
        } catch (_: Exception) {}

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
        @Volatile var isRunning: Boolean = false
        @Volatile var elapsedSeconds: Int = 0
        @Volatile var liveNoise: Double = 0.0
        @Volatile var liveMotion: Double = 0.0
    }
}
