package com.morsepro.app.morse

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.max

/**
 * Repère un bip Morse dans un flux audio PCM 16 bits mono, traité par blocs d'environ 10 ms.
 *
 *  - Bip pur (oscillateur, émetteur radio, appli) : l'algorithme de Goertzel mesure la
 *    puissance entre 300 et 1500 Hz et le détecteur se cale sur la fréquence qui revient le
 *    plus. C'est la méthode la plus résistante au bruit ambiant.
 *  - Son « sale » (buzzer, son synthétique riche en harmoniques, souvent graves) : aucune
 *    fréquence ne domine ; le détecteur suit alors le volume global du son. Le choix entre
 *    les deux se fait seul, d'après la part de l'énergie que porte la fréquence dominante.
 *    Un buzzer résonne d'un signe à l'autre sans revenir au silence : ce suivi-là est plus
 *    serré (un signe s'arrête dès que le son tombe d'environ 13 dB sous sa crête).
 *  - Les seuils s'adaptent au bruit ambiant (plancher de bruit lent, crête qui retombe
 *    doucement), avec une hystérésis pour ne pas « bégayer » sur les fronts.
 *  - Un changement d'état n'est retenu qu'après deux blocs identiques (anti-rebond) ;
 *    les deux fronts sont retardés d'autant, les durées restent justes.
 */
class ToneDetector(private val sampleRate: Int) {

    private val freqs = IntArray((MAX_HZ - MIN_HZ) / STEP_HZ + 1) { MIN_HZ + it * STEP_HZ }
    private val score = DoubleArray(freqs.size)
    private var tracked = -1

    private val toneGate = LevelGate(TONE_RANGE_DB, MIN_SNR_DB)
    // Le volume global fluctue bien plus que celui d'une seule fréquence : marge plus haute.
    private val bandGate = LevelGate(BAND_RANGE_DB, BAND_MIN_SNR_DB)

    /**
     * Part moyenne de l'énergie portée par la fréquence dominante pendant les sons (≈ 0,5 pour
     * un bip pur, quelques % pour un buzzer). Inconnue (NaN) avant le premier son.
     */
    private var tonality = Double.NaN

    /** Bip présent (état confirmé). */
    var on = false
        private set

    /** Fréquence sur laquelle le détecteur est calé (0 = pas encore trouvée). */
    val toneHz: Int get() = if (tracked >= 0) freqs[tracked] else 0

    /** Vrai tant que le son entendu est un bip pur (sinon le volume global est suivi). */
    val tonal: Boolean get() = tonality.isNaN() || tonality >= TONAL_MIN

    /** Traite [n] échantillons de [block] et renvoie l'état confirmé. */
    fun process(block: ShortArray, n: Int = block.size): Boolean {
        if (n <= 0) return on
        val powers = DoubleArray(freqs.size) { goertzel(block, n, freqs[it]) }
        var best = 0
        for (i in powers.indices) if (powers[i] > powers[best]) best = i

        // Niveau du bip : autour de la fréquence suivie, sinon le maximum de la bande.
        val p = if (tracked >= 0) {
            maxOf(powers[tracked], powers.getOrElse(tracked - 1) { 0.0 }, powers.getOrElse(tracked + 1) { 0.0 })
        } else {
            powers[best]
        }
        val toneNow = toneGate.update(10 * log10(p + 1e-9))

        // Volume global du bloc (sans la composante continue).
        val ms = meanSquare(block, n)
        val bandNow = bandGate.update(10 * log10(ms + 1e-9))

        // Bip pur ou non : mesuré seulement pendant les sons.
        if (bandNow) {
            val ratio = (powers[best] / (ms + 1e-12)).coerceAtMost(1.0)
            tonality = if (tonality.isNaN()) ratio else tonality + TONALITY_RATE * (ratio - tonality)
        }

        // Fréquence suivie : celle qui domine pendant les bips.
        for (i in score.indices) score[i] *= 0.995
        if (toneNow) score[best] += 1.0
        val top = score.indices.maxBy { score[it] }
        if (score[top] >= 3.0) tracked = top

        on = if (tonal) toneGate.on else bandGate.on
        return on
    }

    /** Puissance (normalisée) de la composante [hz] du bloc : A²/4 pour une sinusoïde d'amplitude A. */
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

    /** Puissance moyenne du bloc, sans la composante continue : A²/2 pour une sinusoïde. */
    private fun meanSquare(x: ShortArray, n: Int): Double {
        var sum = 0.0
        for (i in 0 until n) sum += x[i]
        val mean = sum / n
        var acc = 0.0
        for (i in 0 until n) {
            val v = (x[i] - mean) / 32768.0
            acc += v * v
        }
        return acc / n
    }

    /**
     * Décide « son présent » à partir d'un niveau en dB par bloc : plancher de bruit et crête
     * adaptatifs, hystérésis, anti-rebond. L'écart pris en compte entre bruit et crête est
     * limité à [maxRangeDb] : un silence numérique parfait (vidéo, fichier) ferait sinon tomber
     * le plancher très bas, et le seuil de fin de son avec lui. Rien n'est entendu tant que la
     * crête ne dépasse pas le bruit d'au moins [minSnrDb].
     */
    private class LevelGate(private val maxRangeDb: Double, private val minSnrDb: Double) {
        private var noiseDb = Double.NaN
        private var peakDb = Double.NaN
        private var raw = false
        private var sameCount = 0

        /** État confirmé. */
        var on = false
            private set

        /** Range le niveau d'un bloc et renvoie l'état brut (avant anti-rebond). */
        fun update(db: Double): Boolean {
            if (noiseDb.isNaN()) { noiseDb = db; peakDb = db }
            // Plancher de bruit : descend vite, remonte lentement (et seulement hors son).
            if (db < noiseDb) noiseDb += 0.2 * (db - noiseDb)
            else if (!on) noiseDb += 0.01 * (db - noiseDb)
            // Crête : monte aussitôt, redescend d'environ 3 dB par seconde.
            peakDb = if (db > peakDb) db else max(peakDb - 0.03, noiseDb)

            val floor = max(noiseDb, peakDb - maxRangeDb)
            val snr = peakDb - floor
            val loud = snr >= minSnrDb
            val onThr = floor + max(9.0, 0.5 * snr)
            val offThr = floor + max(6.0, 0.35 * snr)
            val now = loud && if (raw) db > offThr else db > onThr

            if (now == raw) sameCount++ else { raw = now; sameCount = 1 }
            if (sameCount >= DEBOUNCE_BLOCKS && on != raw) on = raw
            return now
        }
    }

    companion object {
        const val MIN_HZ = 300
        const val MAX_HZ = 1500
        const val STEP_HZ = 50
        const val MIN_SNR_DB = 12.0
        const val BAND_MIN_SNR_DB = 18.0
        const val TONE_RANGE_DB = 30.0
        const val BAND_RANGE_DB = 20.0
        const val DEBOUNCE_BLOCKS = 2
        const val TONAL_MIN = 0.12
        const val TONALITY_RATE = 0.1
    }
}
