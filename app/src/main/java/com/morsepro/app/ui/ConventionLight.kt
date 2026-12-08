package com.morsepro.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.morsepro.app.morse.Signal

/**
 * Le rectangle lumineux « Convention » : rouge pour un trait, vert pour un point.
 */
@Composable
fun ConventionLight(signal: Signal?, enabled: Boolean, modifier: Modifier = Modifier) {
    val color = when (signal) {
        Signal.DASH -> Palette.ledRed
        Signal.DOT -> Palette.ledGreen
        null -> null
    }
    Box(modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val r = CornerRadius(14.dp.toPx())
            // Halo autour du boîtier quand le signal est allumé.
            if (color != null) {
                for (k in 3 downTo 1) {
                    val g = k * 5.dp.toPx()
                    drawRoundRect(
                        color = color.copy(alpha = 0.10f),
                        topLeft = Offset(-g, -g),
                        size = Size(size.width + 2 * g, size.height + 2 * g),
                        cornerRadius = CornerRadius(r.x + g),
                    )
                }
            }
            drawRoundRect(Color(0xFF141414), cornerRadius = r)
            drawRoundRect(Color(0xFF3A3630), cornerRadius = r, style = Stroke(2.dp.toPx()))
            val inset = 6.dp.toPx()
            val lensSize = Size(size.width - 2 * inset, size.height - 2 * inset)
            val lensR = CornerRadius(9.dp.toPx())
            if (color != null) {
                drawRoundRect(
                    brush = Brush.radialGradient(
                        listOf(Color.White.copy(alpha = 0.9f), color, color.copy(alpha = 0.85f)),
                        center = center,
                        radius = size.width / 2,
                    ),
                    topLeft = Offset(inset, inset),
                    size = lensSize,
                    cornerRadius = lensR,
                )
            } else {
                drawRoundRect(
                    brush = Brush.verticalGradient(listOf(Color(0xFF2A2A2A), Color(0xFF1B1B1B))),
                    topLeft = Offset(inset, inset),
                    size = lensSize,
                    cornerRadius = lensR,
                )
            }
        }
        val (label, tint) = when {
            !enabled -> "VISUEL CONVENTION DÉSACTIVÉ" to Color(0xFF6B655A)
            signal == Signal.DASH -> "▬   TRAIT" to Color.White
            signal == Signal.DOT -> "●   POINT" to Color(0xFF0B3015)
            else -> "▬ TRAIT = ROUGE     ● POINT = VERT" to Color(0xFF8C8577)
        }
        Text(label, color = tint, fontSize = 13.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
    }
}
