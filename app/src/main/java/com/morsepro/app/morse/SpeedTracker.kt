package com.morsepro.app.morse

import kotlin.math.sqrt

/**
 * Suit la vitesse d'un émetteur inconnu. Les dernières durées de bips forment deux groupes
 * (points courts, traits environ 3 fois plus longs) : le seuil est placé entre les deux, et
 * l'unité Morse en découle. Tant qu'un seul groupe a été entendu, l'unité de départ
 * (vitesse réglée dans les options) sert de référence.
 */
class SpeedTracker(initialUnitMs: Long) {

    var unitMs: Long = initialUnitMs.coerceIn(MIN_UNIT, MAX_UNIT)
        private set

    private val recent = ArrayDeque<Long>()

    /** Range un bip de [onMs] ms : '.' ou '-'. */
    fun classify(onMs: Long): Char {
        recent.addLast(onMs.coerceAtLeast(1))
        if (recent.size > HISTORY) recent.removeFirst()
        val s = recent.sorted()
        var bestRatio = 0.0
        var threshold = 0.0
        for (i in 0 until s.size - 1) {
            val r = s[i + 1].toDouble() / s[i]
            if (r > bestRatio) {
                bestRatio = r
                threshold = sqrt(s[i].toDouble() * s[i + 1])
            }
        }
        // Points et traits entendus : seuil ≈ √3 unités entre 1 et 3 unités.
        if (bestRatio >= 1.8) unitMs = (threshold / sqrt(3.0)).toLong().coerceIn(MIN_UNIT, MAX_UNIT)
        return if (onMs < unitMs * 2) '.' else '-'
    }

    companion object {
        const val HISTORY = 12
        const val MIN_UNIT = 20L   // 60 mots/min
        const val MAX_UNIT = 600L  // 2 mots/min
    }
}
