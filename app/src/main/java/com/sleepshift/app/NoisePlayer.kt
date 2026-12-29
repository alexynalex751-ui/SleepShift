package com.sleepshift.app

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlin.concurrent.thread

object NoisePlayer {
    private var track: AudioTrack? = null
    private var running = false
    private var worker: Thread? = null
    private var volume = 0.35f
    private var type = "white"

    fun start(newType: String, vol: Float) {
        stop()
        type = newType
        volume = vol
        running = true
        val sampleRate = 44100
        val bufSize = AudioTrack.getMinBufferSize(
            sampleRate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT
        )
        track = AudioTrack.Builder()
            .setAudioAttributes(AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                .build())
            .setAudioFormat(AudioFormat.Builder()
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setSampleRate(sampleRate)
                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                .build())
            .setBufferSizeInBytes(bufSize * 2)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
        track?.play()

        worker = thread {
            val buf = ShortArray(2048)
            var b0=0.0; var b1=0.0; var b2=0.0; var b3=0.0; var b4=0.0; var b5=0.0; var b6=0.0; var last=0.0
            while (running) {
                for (i in buf.indices) {
                    val white = Math.random() * 2 - 1
                    val sample = when (type) {
                        "white" -> white
                        "pink" -> {
                            b0 = 0.99886*b0 + white*0.0555179
                            b1 = 0.99332*b1 + white*0.0750759
                            b2 = 0.96900*b2 + white*0.1538520
                            b3 = 0.86650*b3 + white*0.3104856
                            b4 = 0.55000*b4 + white*0.5329522
                            b5 = -0.7616*b5 - white*0.0168980
                            val out = (b0+b1+b2+b3+b4+b5+b6+white*0.5362)*0.11
                            b6 = white*0.115926
                            out
                        }
                        else -> {
                            last = (last + 0.02*white)/1.02
                            last * 3.2
                        }
                    }
                    buf[i] = (sample * volume * Short.MAX_VALUE).toInt().coerceIn(-32768,32767).toShort()
                }
                track?.write(buf, 0, buf.size)
            }
        }
    }

    fun setVolume(v: Float) { volume = v }

    fun stop() {
        running = false
        worker?.join(200)
        worker = null
        try { track?.stop() } catch (_: Exception) {}
        track?.release()
        track = null
    }
}
