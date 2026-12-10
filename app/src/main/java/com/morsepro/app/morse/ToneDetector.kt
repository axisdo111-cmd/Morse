package com.morsepro.app.morse

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.max

/**
 * Repère un bip Morse dans un flux audio PCM 16 bits mono, traité par blocs d'environ 10 ms.
 *
 *  - La fréquence du bip n'est pas imposée : l'algorithme de Goertzel mesure la puissance
 *    entre 300 et 1500 Hz et le détecteur se cale sur la fréquence qui revient le plus.
 *  - Le seuil s'adapte au bruit ambiant (plancher de bruit lent, crête qui retombe doucement),
 *    avec une hystérésis pour ne pas « bégayer » sur les fronts.
 *  - Un changement d'état n'est retenu qu'après deux blocs identiques (anti-rebond) ;
 *    les deux fronts sont retardés d'autant, les durées restent justes.
 */
class ToneDetector(private val sampleRate: Int) {

    private val freqs = IntArray((MAX_HZ - MIN_HZ) / STEP_HZ + 1) { MIN_HZ + it * STEP_HZ }
    private val score = DoubleArray(freqs.size)
    private var tracked = -1

    private var noiseDb = Double.NaN
    private var peakDb = Double.NaN
    private var raw = false
    private var sameCount = 0

    /** Bip présent (état confirmé). */
    var on = false
        private set

    /** Fréquence sur laquelle le détecteur est calé (0 = pas encore trouvée). */
    val toneHz: Int get() = if (tracked >= 0) freqs[tracked] else 0

    /** Traite [n] échantillons de [block] et renvoie l'état confirmé. */
    fun process(block: ShortArray, n: Int = block.size): Boolean {
        if (n <= 0) return on
        val powers = DoubleArray(freqs.size) { goertzel(block, n, freqs[it]) }
        var best = 0
        for (i in powers.indices) if (powers[i] > powers[best]) best = i

        // Niveau : autour de la fréquence suivie, sinon le maximum de la bande.
        val p = if (tracked >= 0) {
            maxOf(powers[tracked], powers.getOrElse(tracked - 1) { 0.0 }, powers.getOrElse(tracked + 1) { 0.0 })
        } else {
            powers[best]
        }
        val db = 10 * log10(p + 1e-9)
        if (noiseDb.isNaN()) { noiseDb = db; peakDb = db }

        // Plancher de bruit : descend vite, remonte lentement (et seulement hors bip).
        if (db < noiseDb) noiseDb += 0.2 * (db - noiseDb)
        else if (!on) noiseDb += 0.01 * (db - noiseDb)
        // Crête : monte aussitôt, redescend d'environ 3 dB par seconde.
        peakDb = if (db > peakDb) db else max(peakDb - 0.03, noiseDb)

        val snr = peakDb - noiseDb
        val loud = snr >= MIN_SNR_DB
        val onThr = noiseDb + max(9.0, 0.5 * snr)
        val offThr = noiseDb + max(6.0, 0.35 * snr)
        val now = loud && if (raw) db > offThr else db > onThr

        // Fréquence suivie : celle qui domine pendant les bips.
        for (i in score.indices) score[i] *= 0.995
        if (now) score[best] += 1.0
        val top = score.indices.maxBy { score[it] }
        if (score[top] >= 3.0) tracked = top

        if (now == raw) sameCount++ else { raw = now; sameCount = 1 }
        if (sameCount >= DEBOUNCE_BLOCKS && on != raw) on = raw
        return on
    }

    /** Puissance (normalisée) de la composante [hz] du bloc. */
    private fun goertzel(x: ShortArray, n: Int, hz: Int): Double {
        val coeff = 2 * cos(2 * PI * hz / sampleRate)
        var s1 = 0.0
        var s2 = 0.0
        for (i in 0 until n) {
            val s0 = x[i] / 32768.0 + coeff * s1 - s2
            s2 = s1
            s1 = s0
        }
        return (s1 * s1 + s2 * s2 - coeff * s1 * s2) / (n.toDouble() * n)
    }

    companion object {
        const val MIN_HZ = 300
        const val MAX_HZ = 1500
        const val STEP_HZ = 50
        const val MIN_SNR_DB = 12.0
        const val DEBOUNCE_BLOCKS = 2
    }
}
