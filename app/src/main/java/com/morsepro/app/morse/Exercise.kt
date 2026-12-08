package com.morsepro.app.morse

import kotlin.random.Random

/** Étape d'une question d'exercice. */
enum class ExercisePhase { LISTEN, ANSWER, RIGHT, WRONG }

/**
 * État du mode exercice : l'appli émet une lettre au hasard, on la reconnaît en la tapant au
 * manipulateur ou en la touchant sur la carte.
 */
data class ExerciseState(
    val target: Char,
    val phase: ExercisePhase = ExercisePhase.LISTEN,
    val correct: Int = 0,
    val total: Int = 0,
    val given: Char? = null,
    val history: List<Pair<Char, Boolean>> = emptyList(),
    /** Lettres ratées, reproposées plus souvent jusqu'à ce qu'elles soient réussies. */
    val missed: List<Char> = emptyList(),
) {
    /** Enregistre la réponse [answer] (null = signes non reconnus). */
    fun answer(answer: Char?): ExerciseState {
        val ok = answer == target
        return copy(
            phase = if (ok) ExercisePhase.RIGHT else ExercisePhase.WRONG,
            correct = correct + if (ok) 1 else 0,
            total = total + 1,
            given = answer,
            history = (history + (target to ok)).takeLast(HISTORY),
            missed = if (ok) missed - target else (missed - target) + target,
        )
    }

    /** Question suivante (le score et l'historique sont conservés). */
    fun next(newTarget: Char) = copy(target = newTarget, phase = ExercisePhase.LISTEN, given = null)

    companion object {
        const val HISTORY = 14
    }
}

object Exercise {
    /** Niveaux progressifs, en suivant la profondeur de l'arbre de la carte. */
    private val levels = listOf(
        "ETIANM",                                  // 1 à 2 signes
        "ETIANMSURWDKGO",                          // 1 à 3 signes
        ('A'..'Z').joinToString(""),               // toutes les lettres
        ('A'..'Z').joinToString("") + ('0'..'9').joinToString(""), // lettres et chiffres
    )

    val levelCount get() = levels.size

    fun letters(level: Int): String = levels[(level - 1).coerceIn(0, levels.lastIndex)]

    fun describe(level: Int): String = when (level) {
        1 -> "E T I A N M"
        2 -> "+ S U R W D K G O"
        3 -> "Toutes les lettres"
        else -> "Lettres et chiffres"
    }

    /**
     * Tire la prochaine lettre : jamais deux fois la même d'affilée ; une lettre ratée revient
     * une fois sur deux.
     */
    fun pick(level: Int, previous: Char?, missed: List<Char>, random: Random = Random.Default): Char {
        val pool = letters(level)
        val retry = missed.filter { it in pool && it != previous }
        if (retry.isNotEmpty() && random.nextBoolean()) return retry.random(random)
        val choices = pool.filter { it != previous }.ifEmpty { pool }
        return choices.random(random)
    }
}
