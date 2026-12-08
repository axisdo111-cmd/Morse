package com.morsepro.app.output

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlin.math.PI
import kotlin.math.sin

/**
 * Générateur de tonalité Morse en flux continu : un fil audio écrit en permanence une
 * sinusoïde dont l'amplitude suit [setOn] avec une rampe de 5 ms (pas de « clic »).
 * Latence faible, durée de note quelconque : adapté au manipulateur comme à la lecture.
 */
class TonePlayer {
    private val sampleRate = 44_100

    @Volatile var frequencyHz: Int = 700
    @Volatile private var on = false
    @Volatile private var running = false
    private var thread: Thread? = null

    fun setOn(value: Boolean) {
        on = value
    }

    @Synchronized
    fun start() {
        if (running) return
        running = true
        thread = Thread(::loop, "MorseTone").apply {
            priority = Thread.MAX_PRIORITY
            start()
        }
    }

    @Synchronized
    fun stop() {
        running = false
        on = false
        thread?.join(500)
        thread = null
    }

    private fun loop() {
        val minBuf = AudioTrack.getMinBufferSize(
            sampleRate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT,
        )
        val track = try {
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_GAME)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build(),
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setSampleRate(sampleRate)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build(),
                )
                .setBufferSizeInBytes(minBuf)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
                .build()
        } catch (e: Exception) {
            running = false
            return
        }

        val chunk = ShortArray(128)
        val step = 1.0 / (sampleRate * 0.005) // rampe de 5 ms
        var phase = 0.0
        var amp = 0.0
        try {
            track.play()
            while (running) {
                val target = if (on) 1.0 else 0.0
                val inc = 2 * PI * frequencyHz / sampleRate
                for (i in chunk.indices) {
                    amp = if (amp < target) minOf(target, amp + step) else maxOf(target, amp - step)
                    chunk[i] = (sin(phase) * amp * 0.6 * Short.MAX_VALUE).toInt().toShort()
                    phase += inc
                    if (phase > 2 * PI) phase -= 2 * PI
                }
                track.write(chunk, 0, chunk.size)
            }
        } finally {
            runCatching { track.stop() }
            track.release()
        }
    }
}
