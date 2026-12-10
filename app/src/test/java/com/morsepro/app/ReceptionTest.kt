package com.morsepro.app

import com.morsepro.app.morse.MorseCode
import com.morsepro.app.morse.MorseTiming
import com.morsepro.app.morse.SpeedTracker
import com.morsepro.app.morse.ToneDetector
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.exp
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

    /** Décode l'audio comme le fait l'appli. */
    private fun decode(audio: ShortArray, initialWpm: Int = 12): Pair<String, ToneDetector> {
        val det = ToneDetector(rate)
        val rx = RxDecoder(MorseTiming(initialWpm).unitMs)
        var i = 0
        while (i + block <= audio.size) {
            val was = det.on
            val now = det.process(audio.copyOfRange(i, i + block))
            i += block
            val t = i * 1000L / rate
            if (now != was) rx.edge(now, t)
            rx.tick(t, now)
        }
        return rx.text to det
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

    /**
     * Message en Morse produit par [sound] (valeur d'un échantillon selon le temps dans le
     * signe en cours et le temps total), signes séparés de [symbolGapUnits] unités.
     */
    private fun synthWith(
        text: String, wpm: Int, symbolGapUnits: Double, letterGapUnits: Double,
        sound: (inNoteS: Double, totalS: Double) -> Double,
        gapSound: (sinceEndS: Double, totalS: Double) -> Double = { _, _ -> 0.0 },
    ): ShortArray {
        val u = MorseTiming(wpm).unitMs
        val out = ArrayList<Short>()
        fun add(ms: Double, f: (Double, Double) -> Double) {
            val n = (ms * rate / 1000).toInt()
            for (i in 0 until n) {
                val v = f(i.toDouble() / rate, out.size.toDouble() / rate)
                out.add((v * 32767).toInt().coerceIn(-32768, 32767).toShort())
            }
        }
        add(800.0) { _, _ -> 0.0 }
        for (word in text.split(' ')) {
            for ((ci, c) in word.withIndex()) {
                val code = MorseCode.encode(c)!!
                for ((si, s) in code.withIndex()) {
                    add((if (s == '-') 3 else 1) * u.toDouble(), sound)
                    val last = si == code.length - 1
                    val gap = when {
                        !last -> symbolGapUnits
                        ci < word.length - 1 -> letterGapUnits
                        else -> 7.0
                    }
                    add(gap * u, gapSound)
                }
            }
        }
        add(1500.0) { _, _ -> 0.0 }
        return out.toShortArray()
    }

    @Test
    fun digitalSilenceWithLeakingTone() {
        // Vidéo : silence numérique absolu au début, puis un bip qui ne s'éteint jamais tout à
        // fait (résidu à -26 dB). Le seuil de fin de bip ne doit pas tomber sous ce résidu.
        val tone = { t: Double -> 0.3 * sin(2 * PI * 850 * t) }
        val audio = synthWith("BCT 031", 23, 1.0, 3.0, { _, t -> tone(t) }, { _, t -> 0.05 * tone(t) })
        val (text, det) = decode(audio)
        assertTrue(det.tonal)
        assertTrue("« $text »", text.endsWith("CT 031"))
    }

    @Test
    fun buzzerWithoutPureTone() {
        // Buzzer grave (140 Hz, riche en harmoniques) qui faiblit pendant chaque signe et
        // résonne dans les silences ; signes presque collés, lettres à peine plus espacées.
        val buzz = { t: Double -> if (sin(2 * PI * 140 * t) >= 0) 1.0 else -1.0 }
        val audio = synthWith(
            "HELP HELP", 13, 0.4, 2.0,
            sound = { inNote, t -> 0.25 * buzz(t) * (0.4 + 0.6 * exp(-inNote / 0.05)) },
            gapSound = { since, t -> 0.1 * buzz(t) * exp(-since / 0.012) },
        )
        val (text, det) = decode(audio)
        assertTrue("le buzzer ne doit pas passer pour un bip pur", !det.tonal)
        assertEquals("HELP HELP", text)
    }

    @Test
    fun speedTrackerClosesLettersOnShortGaps() {
        val s = SpeedTracker(100)
        listOf(90L, 240L, 95L, 250L).forEach { s.classify(it) }
        repeat(6) { s.gap(35) }
        assertTrue("seuil ${s.letterGapMs}", s.letterGapMs in 100..140)
        // Rythme standard : environ 2 unités, comme avant.
        val std = SpeedTracker(100)
        listOf(100L, 300L, 100L, 300L).forEach { std.classify(it) }
        repeat(6) { std.gap(95) }
        assertTrue("seuil ${std.letterGapMs}", std.letterGapMs in 190..200)
        assertEquals("-..", s.reclassify(listOf(250L, 90L, 95L)))
    }
}
