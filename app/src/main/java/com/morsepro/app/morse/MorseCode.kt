package com.morsepro.app.morse

import java.text.Normalizer

/** Un élément du code : le point (court) ou le trait (long). */
enum class Signal { DOT, DASH }

/** Table du code Morse international et conversions texte <-> Morse. */
object MorseCode {

    val table: Map<Char, String> = linkedMapOf(
        'A' to ".-", 'B' to "-...", 'C' to "-.-.", 'D' to "-..", 'E' to ".", 'F' to "..-.",
        'G' to "--.", 'H' to "....", 'I' to "..", 'J' to ".---", 'K' to "-.-", 'L' to ".-..",
        'M' to "--", 'N' to "-.", 'O' to "---", 'P' to ".--.", 'Q' to "--.-", 'R' to ".-.",
        'S' to "...", 'T' to "-", 'U' to "..-", 'V' to "...-", 'W' to ".--", 'X' to "-..-",
        'Y' to "-.--", 'Z' to "--..",
        '0' to "-----", '1' to ".----", '2' to "..---", '3' to "...--", '4' to "....-",
        '5' to ".....", '6' to "-....", '7' to "--...", '8' to "---..", '9' to "----.",
        '.' to ".-.-.-", ',' to "--..--", '?' to "..--..", '\'' to ".----.", '!' to "-.-.--",
        '/' to "-..-.", '(' to "-.--.", ')' to "-.--.-", '&' to ".-...", ':' to "---...",
        ';' to "-.-.-.", '=' to "-...-", '+' to ".-.-.", '-' to "-....-", '_' to "..--.-",
        '"' to ".-..-.", '$' to "...-..-", '@' to ".--.-.",
    )

    private val reverse: Map<String, Char> = table.entries.associate { (c, code) -> code to c }

    fun encode(c: Char): String? = table[c.uppercaseChar()]

    fun decode(code: String): Char? = reverse[code]

    fun signalOf(symbol: Char): Signal = if (symbol == '-') Signal.DASH else Signal.DOT

    /**
     * Prépare un texte libre pour l'émission : majuscules, accents retirés (É -> E, Ç -> C),
     * ligatures développées, caractères inconnus du code supprimés, espaces regroupés.
     */
    fun normalize(text: String): String {
        val noAccents = Normalizer.normalize(text, Normalizer.Form.NFD)
            .replace(Regex("\\p{Mn}+"), "")
            .replace("œ", "oe").replace("Œ", "OE")
            .replace("æ", "ae").replace("Æ", "AE")
            .replace('’', '\'').replace('«', '"').replace('»', '"')
        return noAccents.uppercase()
            .replace(Regex("\\s+"), " ")
            .filter { it == ' ' || it in table }
            .replace(Regex(" +"), " ")
            .trim()
    }

    /** Texte -> Morse lisible : lettres séparées par une espace, mots par « / ». */
    fun toMorse(text: String): String =
        normalize(text).split(' ').filter { it.isNotEmpty() }
            .joinToString(" / ") { word -> word.mapNotNull { encode(it) }.joinToString(" ") }
}

/**
 * Durées normalisées du Morse (méthode PARIS) : 1 unité = 1200 / mots-par-minute ms.
 * Point = 1 unité, trait = 3, espace entre signes = 1, entre lettres = 3, entre mots = 7.
 */
data class MorseTiming(val wpm: Int) {
    val unitMs: Long = 1200L / wpm.coerceIn(1, 60)
    val dotMs get() = unitMs
    val dashMs get() = unitMs * 3
    val symbolGapMs get() = unitMs
    val letterGapMs get() = unitMs * 3
    val wordGapMs get() = unitMs * 7
    /** Au manipulateur : un appui plus long que ce seuil est un trait. */
    val dashThresholdMs get() = unitMs * 2
}
