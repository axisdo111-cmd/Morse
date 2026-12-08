package com.morsepro.app.morse

/** Forme d'une LED sur la carte : rectangle = trait (rouge), rond = point (vert). */
enum class NodeShape { RECT_H, RECT_V, CIRCLE }

/**
 * Une lettre de la carte « Morse Pro PCB ». Coordonnées dans le repère virtuel de la carte
 * ([PcbLayout.WIDTH] x [PcbLayout.HEIGHT]) ; (labelDx, labelDy) place l'étiquette par rapport au centre.
 */
data class PcbNode(
    val letter: Char,
    val x: Float,
    val y: Float,
    val shape: NodeShape,
    val labelDx: Float,
    val labelDy: Float,
) {
    val code: String get() = MorseCode.encode(letter)!!
    val signal: Signal get() = if (shape == NodeShape.CIRCLE) Signal.DOT else Signal.DASH
}

data class Trace(val x1: Float, val y1: Float, val x2: Float, val y2: Float)

/**
 * Reproduction du modèle Morse_Pro_PCB4 : l'antenne en haut, la branche des traits à gauche
 * (T, M, O…), celle des points à droite (E, I, S, H…). Chaque lettre allume le chemin qui y mène.
 */
object PcbLayout {
    const val WIDTH = 610f
    const val HEIGHT = 830f

    private const val ABOVE = -36f
    private const val RIGHT = 37f

    val nodes: List<PcbNode> = listOf(
        // Ligne du haut : O M T  (antenne)  E I S H
        PcbNode('O', 85f, 160f, NodeShape.RECT_H, 0f, ABOVE),
        PcbNode('M', 165f, 160f, NodeShape.RECT_H, 0f, ABOVE),
        PcbNode('T', 248f, 160f, NodeShape.RECT_H, 0f, ABOVE),
        PcbNode('E', 345f, 160f, NodeShape.CIRCLE, 0f, ABOVE),
        PcbNode('I', 410f, 160f, NodeShape.CIRCLE, 0f, ABOVE),
        PcbNode('S', 473f, 160f, NodeShape.CIRCLE, 0f, ABOVE),
        PcbNode('H', 535f, 160f, NodeShape.CIRCLE, 0f, ABOVE),
        // Sous M : G, Q, Z
        PcbNode('G', 165f, 242f, NodeShape.CIRCLE, RIGHT, 0f),
        PcbNode('Q', 85f, 242f, NodeShape.RECT_H, 0f, 40f),
        PcbNode('Z', 165f, 323f, NodeShape.CIRCLE, RIGHT, 0f),
        // Sous T : N, K, Y, C, D, X, B
        PcbNode('N', 248f, 405f, NodeShape.CIRCLE, 32f, -26f),
        PcbNode('K', 165f, 405f, NodeShape.RECT_H, 0f, ABOVE),
        PcbNode('Y', 85f, 405f, NodeShape.RECT_H, 0f, ABOVE),
        PcbNode('C', 165f, 485f, NodeShape.CIRCLE, 35f, -18f),
        PcbNode('D', 248f, 567f, NodeShape.CIRCLE, 30f, -27f),
        PcbNode('X', 165f, 567f, NodeShape.RECT_H, -45f, 0f),
        PcbNode('B', 248f, 645f, NodeShape.CIRCLE, -41f, 0f),
        // Sous I et S : U, F, V
        PcbNode('U', 410f, 245f, NodeShape.RECT_V, -35f, 0f),
        PcbNode('F', 410f, 325f, NodeShape.CIRCLE, RIGHT, 0f),
        PcbNode('V', 473f, 242f, NodeShape.RECT_V, 34f, 0f),
        // Sous E : A, R, L, W, P, J
        PcbNode('A', 345f, 405f, NodeShape.RECT_V, -30f, 26f),
        PcbNode('R', 410f, 405f, NodeShape.CIRCLE, 0f, 40f),
        PcbNode('L', 473f, 405f, NodeShape.CIRCLE, RIGHT, 0f),
        PcbNode('W', 345f, 567f, NodeShape.RECT_V, -30f, 26f),
        PcbNode('P', 410f, 567f, NodeShape.CIRCLE, RIGHT, 0f),
        PcbNode('J', 345f, 645f, NodeShape.RECT_V, 35f, 0f),
    )

    /** Pistes dorées reliant les LED. */
    val traces: List<Trace> = listOf(
        Trace(85f, 160f, 535f, 160f),   // ligne du haut
        Trace(305f, 160f, 305f, 118f),  // pied de l'antenne
        Trace(165f, 160f, 165f, 323f),  // M-G-Z
        Trace(85f, 242f, 165f, 242f),   // Q-G
        Trace(248f, 160f, 248f, 645f),  // T-N-D-B
        Trace(85f, 405f, 248f, 405f),   // Y-K-N
        Trace(165f, 405f, 165f, 485f),  // K-C
        Trace(165f, 567f, 248f, 567f),  // X-D
        Trace(345f, 160f, 345f, 645f),  // E-A-W-J
        Trace(410f, 160f, 410f, 325f),  // I-U-F
        Trace(473f, 160f, 473f, 242f),  // S-V
        Trace(345f, 405f, 473f, 405f),  // A-R-L
        Trace(345f, 567f, 410f, 567f),  // W-P
    )

    val byCode: Map<String, PcbNode> = nodes.associateBy { it.code }

    /** LED à allumer pour un code (partiel ou complet) : chaque préfixe présent sur la carte. */
    fun pathNodes(code: String): List<PcbNode> =
        (1..code.length).mapNotNull { byCode[code.take(it)] }

    /** Lettre touchée sur la carte (coordonnées virtuelles), ou null. */
    fun hitTest(x: Float, y: Float, radius: Float = 34f): PcbNode? =
        nodes.minByOrNull { (it.x - x) * (it.x - x) + (it.y - y) * (it.y - y) }
            ?.takeIf { (it.x - x) * (it.x - x) + (it.y - y) * (it.y - y) <= radius * radius }
}
