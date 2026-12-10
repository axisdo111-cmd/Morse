package com.morsepro.app.input

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import com.morsepro.app.morse.ToneDetector
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Écoute le micro et signale le début et la fin de chaque bip Morse.
 * Rien n'est enregistré : chaque bloc de 10 ms est analysé puis oublié.
 * [onEdge] est appelé sur le fil principal avec l'état (bip ou silence) et l'instant du
 * front en ms, compté en échantillons depuis le début de l'écoute (indépendant des retards
 * du fil principal).
 */
class MicListener(private val onEdge: (on: Boolean, atMs: Long) -> Unit) {

    private var job: Job? = null

    val running: Boolean get() = job?.isActive == true

    /** Démarre l'écoute ; false si le micro est indisponible ou non autorisé. */
    @SuppressLint("MissingPermission") // La permission est vérifiée par l'écran avant l'appel.
    fun start(scope: CoroutineScope): Boolean {
        if (running) return true
        val minBuf = AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        if (minBuf <= 0) return false
        val rec = try {
            // VOICE_RECOGNITION : pas de réduction de bruit ni de gain automatique sur la plupart
            // des téléphones, qui étoufferaient un bip continu.
            AudioRecord(
                MediaRecorder.AudioSource.VOICE_RECOGNITION, RATE,
                AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT,
                maxOf(minBuf, BLOCK * 2 * 16),
            )
        } catch (e: SecurityException) {
            return false
        } catch (e: IllegalArgumentException) {
            return false
        }
        if (rec.state != AudioRecord.STATE_INITIALIZED) {
            rec.release()
            return false
        }
        job = scope.launch(Dispatchers.Default) {
            val detector = ToneDetector(RATE)
            val buf = ShortArray(BLOCK)
            var samples = 0L
            try {
                rec.startRecording()
                while (isActive) {
                    val n = rec.read(buf, 0, buf.size)
                    if (n < 0) break
                    if (n == 0) continue
                    samples += n
                    val was = detector.on
                    val now = detector.process(buf, n)
                    if (now != was) {
                        val at = samples * 1000 / RATE
                        scope.launch(Dispatchers.Main) { onEdge(now, at) }
                    }
                }
            } finally {
                runCatching { rec.stop() }
                rec.release()
            }
        }
        return true
    }

    fun stop() {
        job?.cancel()
        job = null
    }

    companion object {
        const val RATE = 16_000
        const val BLOCK = 160 // 10 ms
    }
}
