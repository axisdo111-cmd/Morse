package com.morsepro.app

import com.morsepro.app.morse.MorseCode
import com.morsepro.app.morse.MorseTiming
import com.morsepro.app.morse.SpeedTracker
import com.morsepro.app.morse.ToneDetector
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

/**
 * Chaîne de réception complète, sans téléphone : audio synthétique (bip + bruit) ->
 * ToneDetector -> SpeedTracker -> lettres, avec les mêmes seuils de silence que le ViewModel.
 */
class ReceptionTest {

    private val rate = 16_000
    private val block = 160

    /** Fabrique l'audio d'un message en Morse. */
    private fun synth(text: String, wpm: Int, hz: Int, amp: Double, noise: Double, seed: Int = 1): ShortArray {
        val t = MorseTiming(wpm)
        val rnd = Random(seed)
        val out = ArrayList<Short>()
        fun add(ms: Long, tone: Boolean) {
            val n = (ms * rate / 1000).toInt()
            for (i in 0 until n) {
                val v = (if (tone) amp * sin(2 * PI * hz * out.size / rate) else 0.0) + noise * (rnd.nextDouble() * 2 - 1)
                out.add((v * 32767).toInt().coerceIn(-32768, 32767).toShort())
            }
        }
        add(500, false)
        for (word in text.split(' ')) {
            for (c in word) {
                for (s in MorseCode.encode(c)!!) {
                    add(if (s == '-') t.dashMs else t.dotMs, true)
                    add(t.symbolGapMs, false)
                }
                add(t.letterGapMs - t.symbolGapMs, false)
            }
            add(t.wordGapMs - t.letterGapMs, false)
        }
        add(1500, false)
        return out.toShortArray()
    }

    /** Décode l'audio comme le fait l'appli (seuils de silence : 2 et 5 unités). */
    private fun decode(audio: ShortArray, initialWpm: Int = 12): Pair<String, ToneDetector> {
        val det = ToneDetector(rate)
        val speed = SpeedTracker(MorseTiming(initialWpm).unitMs)
        val sb = StringBuilder()
        var pending = ""
        var onAt = 0L
        var offAt = -1L
        var wordDone = true
        var i = 0
        while (i + block <= audio.size) {
            val was = det.on
            val now = det.process(audio.copyOfRange(i, i + block))
            i += block
            val t = i * 1000L / rate
            if (now != was) {
                if (now) {
                    onAt = t
                    offAt = -1
                } else {
                    pending += speed.classify(t - onAt)
                    offAt = t
                }
            } else if (!now && offAt >= 0) {
                val u = speed.unitMs
                if (pending.isNotEmpty() && t - offAt >= u * 2) {
                    sb.append(MorseCode.decode(pending) ?: '*')
                    pending = ""
                    wordDone = false
                }
                if (!wordDone && t - offAt >= u * 5) {
                    sb.append(' ')
                    wordDone = true
                }
            }
        }
        return sb.toString().trim() to det
    }

    @Test
    fun decodesCleanToneAtUsualSpeed() {
        val (text, det) = decode(synth("PARIS PARIS", 12, 700, 0.3, 0.0))
        assertEquals("PARIS PARIS", text)
        assertTrue("fréquence ${det.toneHz}", det.toneHz in 650..750)
    }

    @Test
    fun findsAnyToneFrequency() {
        for (hz in listOf(450, 600, 900, 1200)) {
            val (text, _) = decode(synth("SOS TEST", 12, hz, 0.3, 0.02))
            assertEquals("à $hz Hz", "SOS TEST", text)
        }
    }

    @Test
    fun followsSlowAndFastSenders() {
        // Vitesse réglée à 12 mots/min, émetteur plus lent ou plus rapide.
        for (wpm in listOf(6, 8, 18, 25)) {
            val (text, _) = decode(synth("THE QUICK BROWN FOX", wpm, 700, 0.3, 0.02))
            // Les toutes premières lettres peuvent servir à caler la vitesse.
            assertTrue("à $wpm mots/min : « $text »", text.endsWith("QUICK BROWN FOX"))
        }
    }

    @Test
    fun copesWithNoise() {
        // Bip à environ 12 dB au-dessus du bruit (bande entière).
        val (text, _) = decode(synth("HELLO WORLD", 15, 750, 0.25, 0.25, seed = 7))
        assertEquals("HELLO WORLD", text)
    }

    @Test
    fun silenceAndNoiseGiveNothing() {
        val rnd = Random(3)
        val audio = ShortArray(rate * 3) { ((rnd.nextDouble() * 2 - 1) * 0.2 * 32767).toInt().toShort() }
        assertEquals("", decode(audio).first)
        assertEquals("", decode(ShortArray(rate * 2)).first)
    }

    @Test
    fun speedTrackerFindsUnit() {
        val s = SpeedTracker(100)
        // 20 mots/min : unité 60 ms.
        listOf(60L, 180L, 60L, 60L, 180L, 180L, 60L).forEach { s.classify(it) }
        assertTrue("unité ${s.unitMs}", s.unitMs in 50..75)
        assertEquals('.', s.classify(65))
        assertEquals('-', s.classify(170))
    }
}
