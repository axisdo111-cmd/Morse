package com.morsepro.app

import com.morsepro.app.morse.LightDetector
import com.morsepro.app.morse.MorseCode
import com.morsepro.app.morse.MorseTiming
import com.morsepro.app.morse.SpeedTracker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import kotlin.random.Random

/**
 * Réception lumineuse sans téléphone : luminosité simulée image par image (30 ou 60 i/s),
 * LightDetector -> SpeedTracker -> lettres, avec les seuils de silence du ViewModel.
 */
class LightReceptionTest {

    /** Luminosité du carré de visée pour chaque image, et l'instant de l'image (ms). */
    private fun frames(
        text: String, wpm: Int, fps: Int, dark: Double, bright: Double, noise: Double,
        rampFrames: Int = 1, seed: Int = 1,
    ): List<Pair<Long, Double>> {
        val t = MorseTiming(wpm)
        // Signal idéal : liste de (début, fin) des éclairs.
        val flashes = ArrayList<LongArray>()
        var now = 800L
        for (word in text.split(' ')) {
            for (c in word) {
                for (s in MorseCode.encode(c)!!) {
                    val d = if (s == '-') t.dashMs else t.dotMs
                    flashes += longArrayOf(now, now + d)
                    now += d + t.symbolGapMs
                }
                now += t.letterGapMs - t.symbolGapMs
            }
            now += t.wordGapMs - t.letterGapMs
        }
        now += 2000
        val rnd = Random(seed)
        val frameMs = 1000.0 / fps
        val out = ArrayList<Pair<Long, Double>>()
        var lit = 0.0
        var k = 0
        while (k * frameMs < now) {
            val ts = (k * frameMs).toLong()
            // Temps d'exposition = durée d'image : une image à cheval prend une part de lumière.
            val a = ts; val b = (ts + frameMs).toLong()
            val share = flashes.sumOf { (s, e) -> maxOf(0L, minOf(b, e) - maxOf(a, s)) }.toDouble() / (b - a)
            // LED ou lampe qui met quelques images à monter / descendre.
            lit += (share - lit) / rampFrames
            val v = dark + (bright - dark) * lit + noise * (rnd.nextDouble() * 2 - 1)
            out += ts to v.coerceIn(0.0, 255.0)
            k++
        }
        return out
    }

    private fun decode(frames: List<Pair<Long, Double>>, initialWpm: Int = 12): String {
        val det = LightDetector()
        val speed = SpeedTracker(MorseTiming(initialWpm).unitMs)
        val sb = StringBuilder()
        var pending = ""
        var onAt = 0L
        var offAt = -1L
        var wordDone = true
        for ((t, level) in frames) {
            val was = det.on
            val now = det.process(level)
            if (now != was) {
                if (now) { onAt = t; offAt = -1 } else { pending += speed.classify(t - onAt); offAt = t }
            } else if (!now && offAt >= 0) {
                val u = speed.unitMs
                if (pending.isNotEmpty() && t - offAt >= u * 2) {
                    sb.append(MorseCode.decode(pending) ?: '*'); pending = ""; wordDone = false
                }
                if (!wordDone && t - offAt >= u * 5) { sb.append(' '); wordDone = true }
            }
        }
        return sb.toString().trim()
    }

    @Test
    fun flashlightInTheDark() {
        assertEquals("SOS SOS", decode(frames("SOS SOS", 12, 30, dark = 20.0, bright = 250.0, noise = 6.0)))
    }

    @Test
    fun dimLampInLitRoom() {
        // Pièce éclairée (niveau 140), lampe qui ne monte qu'à 200, bruit de l'image.
        assertEquals("HELLO WORLD", decode(frames("HELLO WORLD", 10, 30, dark = 140.0, bright = 200.0, noise = 8.0)))
    }

    @Test
    fun slowLedRamp() {
        // Ampoule qui met 2 images à s'allumer et à s'éteindre.
        assertEquals("PARIS", decode(frames("PARIS", 10, 30, dark = 30.0, bright = 230.0, noise = 5.0, rampFrames = 2)))
    }

    @Test
    fun followsSpeedsAt30And60Fps() {
        for ((wpm, fps) in listOf(6 to 30, 12 to 30, 15 to 30, 20 to 60)) {
            val text = decode(frames("THE QUICK BROWN FOX", wpm, fps, 25.0, 240.0, 5.0, seed = wpm))
            assertTrue("à $wpm mots/min, $fps i/s : « $text »", text.endsWith("QUICK BROWN FOX"))
        }
    }

    @Test
    fun imageNoiseAloneGivesNothing() {
        val rnd = Random(4)
        val f = (0 until 300).map { it * 33L to 120.0 + 10 * (rnd.nextDouble() * 2 - 1) }
        assertEquals("", decode(f))
    }

    @Test
    fun aimLevelSeesSmallLampInCenter() {
        val w = 640; val h = 480
        val buf = ByteBuffer.allocate(w * h)
        for (i in 0 until w * h) buf.put(i, 30)
        // Petite lampe de 20 x 20 pixels au centre, et une fenêtre très claire hors du carré.
        for (y in 230 until 250) for (x in 310 until 330) buf.put(y * w + x, 250.toByte())
        for (y in 0 until 100) for (x in 0 until 200) buf.put(y * w + x, 255.toByte())
        val level = LightDetector.aimLevel(buf, w, h, w, 1)
        assertTrue("niveau $level", level > 200)
        for (y in 230 until 250) for (x in 310 until 330) buf.put(y * w + x, 30)
        assertEquals(30.0, LightDetector.aimLevel(buf, w, h, w, 1), 0.01)
    }
}
