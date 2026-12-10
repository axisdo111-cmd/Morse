package com.morsepro.app

import com.morsepro.app.morse.MorseCode
import com.morsepro.app.morse.SpeedTracker

/**
 * Transcription des fronts (son/lumière présents ou non) en texte, avec les mêmes règles que
 * MorseViewModel en réception : vitesse suivie, silences de lettre et de mot, relecture de la
 * lettre en cours. Les instants sont en ms ; [tick] est appelé à chaque bloc ou image.
 */
class RxDecoder(initialUnitMs: Long) {
    val speed = SpeedTracker(initialUnitMs)
    private val sb = StringBuilder()
    private val letter = ArrayList<Long>()
    private var onAt = 0L
    private var offAt = -1L
    private var wordDone = true

    /** Durées et silences vus, pour le diagnostic. */
    val trace = StringBuilder()

    fun edge(on: Boolean, t: Long) {
        if (on) {
            if (offAt >= 0) { speed.gap(t - offAt); trace.append("_${t - offAt} ") }
            onAt = t
        } else {
            val d = t - onAt
            val s = speed.classify(d)
            letter += d
            trace.append("$d$s ")
            offAt = t
        }
    }

    fun tick(t: Long, on: Boolean) {
        if (on || offAt < 0) return
        if (letter.isNotEmpty() && t - offAt >= speed.letterGapMs) {
            sb.append(MorseCode.decode(speed.reclassify(letter)) ?: '*')
            letter.clear()
            wordDone = false
        }
        if (!wordDone && t - offAt >= speed.wordGapMs) {
            sb.append(' ')
            wordDone = true
        }
    }

    val text: String get() = sb.toString().trim()
}
