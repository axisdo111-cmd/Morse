package com.morsepro.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.sp
import com.morsepro.app.morse.NodeShape
import com.morsepro.app.morse.PcbLayout
import com.morsepro.app.morse.PcbNode
import com.morsepro.app.morse.Signal

/**
 * Reproduction de la carte « Morse Pro PCB » (modèle Morse_Pro_PCB4). Les LED du chemin
 * [litCode] s'allument : rectangles en rouge (trait), ronds en vert (point).
 * Toucher une lettre la fait émettre ; un double toucher retourne la carte.
 */
@Composable
fun PcbBoard(
    litCode: String,
    speakerOn: Boolean,
    onNodeTap: (Char) -> Unit,
    antennaOn: Boolean = false,
    modifier: Modifier = Modifier,
    onDoubleTap: () -> Unit = {},
) {
    val measurer = rememberTextMeasurer(cacheSize = 64)
    val lit = remember(litCode) { PcbLayout.pathNodes(litCode).map { it.letter }.toSet() }
    val tap by rememberUpdatedState(onNodeTap)
    val doubleTap by rememberUpdatedState(onDoubleTap)

    Canvas(
        modifier.pointerInput(Unit) {
            detectTapGestures(
                onDoubleTap = { doubleTap() },
                onTap = { o ->
                    val s = size.width / PcbLayout.WIDTH
                    PcbLayout.hitTest(o.x / s, o.y / s)?.let { tap(it.letter) }
                },
            )
        },
    ) {
        val s = size.width / PcbLayout.WIDTH
        fun p(x: Float, y: Float) = Offset(x * s, y * s)

        // Cadre doré et plaque noire.
        drawRoundRect(
            brush = Brush.linearGradient(
                listOf(Palette.goldLight, Palette.gold, Palette.goldDark, Palette.gold),
                start = Offset.Zero, end = Offset(size.width, size.height),
            ),
            cornerRadius = CornerRadius(32 * s),
        )
        val inset = 9 * s
        drawRoundRect(
            brush = Brush.verticalGradient(listOf(Color(0xFF151515), Palette.board, Color(0xFF080808))),
            topLeft = Offset(inset, inset),
            size = Size(size.width - 2 * inset, size.height - 2 * inset),
            cornerRadius = CornerRadius(24 * s),
        )

        // Trou de l'anneau porte-clés.
        drawCircle(Palette.gold, radius = 17 * s, center = p(568f, 46f))
        drawCircle(Palette.background, radius = 12 * s, center = p(568f, 46f))

        // Titre.
        val titleStyle = TextStyle(
            color = Palette.gold, fontSize = (46 * s).toSp(),
            fontWeight = FontWeight.Medium, fontFamily = FontFamily.SansSerif,
        )
        drawCentered(measurer, "MORSE", p(150f, 62f), titleStyle)
        drawCentered(measurer, "CODE", p(445f, 62f), titleStyle)

        // Pistes.
        val traceW = 3.5f * s
        for (t in PcbLayout.traces) {
            drawLine(Palette.gold, p(t.x1, t.y1), p(t.x2, t.y2), traceW, StrokeCap.Round)
        }
        drawAntenna(s, antennaOn)

        // Halos des LED allumées, puis les LED.
        for (n in PcbLayout.nodes) if (n.letter in lit) {
            val c = ledColor(n)
            drawCircle(
                Brush.radialGradient(
                    listOf(c.copy(alpha = 0.75f), c.copy(alpha = 0.25f), Color.Transparent),
                    center = p(n.x, n.y), radius = 62 * s,
                ),
                radius = 62 * s, center = p(n.x, n.y),
            )
        }
        for (n in PcbLayout.nodes) drawNode(n, n.letter in lit, s)

        // Étiquettes.
        val labelStyle = TextStyle(
            color = Palette.goldLight, fontSize = (27 * s).toSp(),
            fontWeight = FontWeight.Medium, fontFamily = FontFamily.SansSerif,
        )
        for (n in PcbLayout.nodes) {
            drawCentered(measurer, n.letter.toString(), p(n.x + n.labelDx, n.y + n.labelDy), labelStyle)
        }

        drawSpeaker(p(305f, 768f), s, speakerOn)
    }
}

private fun ledColor(n: PcbNode) = if (n.signal == Signal.DASH) Palette.ledRed else Palette.ledGreen

private fun DrawScope.drawNode(n: PcbNode, lit: Boolean, s: Float) {
    val c = Offset(n.x * s, n.y * s)
    val stroke = Stroke(3.2f * s)
    val border = if (lit) Palette.goldLight else Palette.gold
    if (n.shape == NodeShape.CIRCLE) {
        val r = 19 * s
        if (lit) {
            drawCircle(
                Brush.radialGradient(listOf(Color.White, ledColor(n), ledColor(n).copy(alpha = 0.9f)), c, r),
                radius = r, center = c,
            )
        } else {
            drawCircle(Color(0xFF0C0C0C), radius = r, center = c)
        }
        drawCircle(border, radius = r, center = c, style = stroke)
    } else {
        val (w, h) = if (n.shape == NodeShape.RECT_H) 52f to 30f else 28f to 52f
        val size = Size(w * s, h * s)
        val tl = Offset(c.x - size.width / 2, c.y - size.height / 2)
        val cr = CornerRadius(3 * s)
        if (lit) {
            drawRoundRect(
                Brush.radialGradient(
                    listOf(Color.White, ledColor(n), ledColor(n).copy(alpha = 0.9f)), c,
                    maxOf(size.width, size.height) / 1.6f,
                ),
                topLeft = tl, size = size, cornerRadius = cr,
            )
        } else {
            drawRoundRect(Color(0xFF0C0C0C), topLeft = tl, size = size, cornerRadius = cr)
        }
        drawRoundRect(border, topLeft = tl, size = size, cornerRadius = cr, style = stroke)
    }
}

/**
 * Antenne : triangle pointe en bas avec son « V » intérieur. Comme sur la vraie carte,
 * elle s'allume en jaune tant que le signal est émis (manipulateur enfoncé ou lecture).
 */
private fun DrawScope.drawAntenna(s: Float, on: Boolean) {
    val color = if (on) Palette.antenna else Palette.gold
    if (on) {
        val c = Offset(305 * s, 96 * s)
        drawCircle(
            Brush.radialGradient(
                listOf(Palette.antenna.copy(alpha = 0.7f), Palette.antenna.copy(alpha = 0.2f), Color.Transparent),
                center = c, radius = 58 * s,
            ),
            radius = 58 * s, center = c,
        )
    }
    val stroke = Stroke((if (on) 4.2f else 3.2f) * s)
    val outer = Path().apply {
        moveTo(276 * s, 80 * s); lineTo(334 * s, 80 * s); lineTo(305 * s, 118 * s); close()
    }
    drawPath(outer, color, style = stroke)
    val inner = Path().apply {
        moveTo(291 * s, 86 * s); lineTo(305 * s, 108 * s); lineTo(319 * s, 86 * s)
        moveTo(305 * s, 86 * s); lineTo(305 * s, 108 * s)
    }
    drawPath(inner, color, style = Stroke((if (on) 3.2f else 2.4f) * s))
}

/** Symbole haut-parleur « ((o)) » en bas de la carte ; il brille quand le son joue. */
private fun DrawScope.drawSpeaker(c: Offset, s: Float, on: Boolean) {
    val color = if (on) Palette.goldLight else Palette.gold
    if (on) {
        drawCircle(
            Brush.radialGradient(listOf(Palette.goldLight.copy(alpha = 0.45f), Color.Transparent), c, 60 * s),
            radius = 60 * s, center = c,
        )
    }
    drawCircle(color, radius = 13 * s, center = c, style = Stroke(4 * s))
    for (r in listOf(27f, 41f)) {
        val rr = r * s
        val tl = Offset(c.x - rr, c.y - rr)
        val sz = Size(2 * rr, 2 * rr)
        val st = Stroke(5 * s, cap = StrokeCap.Round)
        drawArc(color, 140f, 80f, false, tl, sz, style = st)
        drawArc(color, -40f, 80f, false, tl, sz, style = st)
    }
}

private fun DrawScope.drawCentered(m: TextMeasurer, text: String, center: Offset, style: TextStyle) {
    val layout = m.measure(text, style)
    drawText(
        layout,
        topLeft = Offset(center.x - layout.size.width / 2f, center.y - layout.size.height / 2f),
    )
}
