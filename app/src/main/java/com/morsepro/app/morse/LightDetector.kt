package com.morsepro.app.morse

import java.nio.ByteBuffer
import kotlin.math.max
import kotlin.math.min

/** Origine d'un Morse reçu. */
enum class RxSource { MIC, CAMERA }

/**
 * Repère un signal Morse lumineux (lampe, flash d'un autre téléphone…) dans la luminosité
 * successive des images de la caméra, une valeur de 0 (noir) à 255 (blanc) par image.
 *
 *  - Le niveau « éteint » et le niveau « allumé » sont appris en continu : le seuil se place
 *    entre les deux, avec une hystérésis, quelle que soit la lumière ambiante.
 *  - Tant que l'écart entre éteint et allumé reste faible (simple bruit de l'image),
 *    rien n'est détecté.
 */
class LightDetector {

    private var dark = Double.NaN
    private var bright = Double.NaN

    /** Lumière allumée. */
    var on = false
        private set

    fun process(level: Double): Boolean {
        if (dark.isNaN()) { dark = level; bright = level }
        // Niveau éteint : suit vite une baisse, remonte lentement hors signal.
        if (level < dark) dark += 0.5 * (level - dark)
        else if (!on) dark += 0.02 * (level - dark)
        // Niveau allumé : suit vite une hausse ; pendant les silences il se rapproche
        // doucement du niveau éteint, pour qu'une lumière plus faible reste reconnue.
        if (level > bright) bright += 0.5 * (level - bright)
        else if (on) bright += 0.05 * (level - bright)
        else bright -= 0.003 * (bright - dark)

        val contrast = bright - dark
        on = when {
            contrast < MIN_CONTRAST -> false
            on -> level > dark + 0.4 * contrast
            else -> level > dark + 0.6 * contrast
        }
        return on
    }

    companion object {
        const val MIN_CONTRAST = 30.0

        /** Part de l'image analysée : un carré central de 20 % du petit côté. */
        const val AIM_FRACTION = 0.2f

        /**
         * Luminosité du carré de visée d'une image (plan Y d'une image YUV) : moyenne des
         * 2 % de pixels les plus clairs, pour qu'une petite lampe lointaine compte autant qu'une grande.
         */
        fun aimLevel(y: ByteBuffer, width: Int, height: Int, rowStride: Int, pixelStride: Int): Double {
            val side = max(2, (min(width, height) * AIM_FRACTION).toInt())
            val x0 = (width - side) / 2
            val y0 = (height - side) / 2
            val hist = IntArray(256)
            var n = 0
            var row = y0
            while (row < y0 + side) {
                var col = x0
                while (col < x0 + side) {
                    hist[y.get(row * rowStride + col * pixelStride).toInt() and 0xFF]++
                    n++
                    col += 2
                }
                row += 2
            }
            val need = max(1, n / 50)
            var count = 0
            var sum = 0L
            for (v in 255 downTo 0) {
                val take = min(hist[v], need - count)
                sum += take.toLong() * v
                count += take
                if (count >= need) break
            }
            return sum.toDouble() / count
        }
    }
}
