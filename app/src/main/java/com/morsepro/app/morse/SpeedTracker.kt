package com.morsepro.app.morse

import kotlin.math.sqrt

/**
 * Suit la vitesse d'un émetteur inconnu. Les dernières durées de bips forment deux groupes
 * (points courts, traits environ 3 fois plus longs) : le seuil est placé entre les deux, et
 * l'unité Morse en découle. Tant qu'un seul groupe a été entendu, l'unité de départ
 * (vitesse réglée dans les options) sert de référence.
 *
 * Les silences suivent le même principe : une lettre est close après le silence habituel entre
 * deux signes plus une unité (au plus 2 unités). Un émetteur qui enchaîne ses signes presque
 * sans pause, et ses lettres à peine plus lentement, est ainsi bien découpé.
 */
class SpeedTracker(initialUnitMs: Long) {

    var unitMs: Long = initialUnitMs.coerceIn(MIN_UNIT, MAX_UNIT)
        private set

    private val recent = ArrayDeque<Long>()
    private val gaps = ArrayDeque<Long>()

    /** Silence au-delà duquel la lettre en cours est close. */
    val letterGapMs: Long
        get() {
            val inner = gaps.filter { it < unitMs * 3 / 2 }.sorted()
            val g = if (inner.isEmpty()) unitMs else inner[inner.size / 2]
            return minOf(unitMs * 2, g + unitMs)
        }

    /** Silence au-delà duquel le mot en cours est clos. */
    val wordGapMs: Long get() = unitMs * 5

    /** Range un silence de [ms] entre deux signaux. */
    fun gap(ms: Long) {
        gaps.addLast(ms.coerceAtLeast(0))
        if (gaps.size > HISTORY) gaps.removeFirst()
    }

    /** Relit des durées de signaux avec l'unité actuelle (elle a pu changer depuis). */
    fun reclassify(onMs: List<Long>): String = onMs.joinToString("") { symbolFor(it).toString() }

    private fun symbolFor(onMs: Long): Char = if (onMs < unitMs * 2) '.' else '-'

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
        return symbolFor(onMs)
    }

    companion object {
        const val HISTORY = 12
        const val MIN_UNIT = 20L   // 60 mots/min
        const val MAX_UNIT = 600L  // 2 mots/min
    }
}
