package com.morsepro.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.morsepro.app.morse.Signal

/**
 * Zone du manipulateur : appui court = point (LED verte), appui long = trait (LED rouge).
 */
@Composable
fun KeyerPad(
    signal: Signal?,
    pressed: Boolean,
    enabled: Boolean,
    onDown: () -> Unit,
    onUp: () -> Unit,
    modifier: Modifier = Modifier,
    receiving: Boolean = false,
) {
    val down by rememberUpdatedState(onDown)
    val up by rememberUpdatedState(onUp)
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Led(Palette.ledRed, signal == Signal.DASH, "TRAIT\n▬")
        Box(
            Modifier
                .weight(1f)
                .fillMaxHeight()
                .background(
                    Brush.verticalGradient(
                        if (pressed) listOf(Palette.goldDark, Palette.gold)
                        else listOf(Palette.goldLight, Palette.gold, Palette.goldDark),
                    ),
                    RoundedCornerShape(18.dp),
                )
                .border(2.dp, if (pressed) Palette.goldLight else Color(0xFF5A4520), RoundedCornerShape(18.dp))
                .pointerInput(Unit) {
                    awaitEachGesture {
                        awaitFirstDown().consume()
                        down()
                        waitForUpOrCancellation()
                        up()
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    when {
                        enabled -> "MANIPULATEUR"
                        receiving -> "RÉCEPTION…"
                        else -> "LECTURE…"
                    },
                    color = Color(0xFF2A1E08), fontSize = 20.sp, fontWeight = FontWeight.Black, letterSpacing = 2.sp,
                )
                Text(
                    "court = point   •   long = trait",
                    color = Color(0xFF3D2D10), fontSize = 12.sp,
                )
            }
        }
        Led(Palette.ledGreen, signal == Signal.DOT, "POINT\n●")
    }
}

@Composable
private fun Led(color: Color, on: Boolean, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Canvas(Modifier.size(34.dp)) {
            val r = size.minDimension / 2
            if (on) {
                drawCircle(
                    Brush.radialGradient(listOf(color.copy(alpha = 0.6f), Color.Transparent), center, r * 2f),
                    radius = r * 2f,
                )
                drawCircle(Brush.radialGradient(listOf(Color.White, color), center, r), radius = r * 0.8f)
            } else {
                drawCircle(color.copy(alpha = 0.18f), radius = r * 0.8f)
            }
            drawCircle(Palette.gold, radius = r * 0.8f, style = Stroke(2.dp.toPx()))
        }
        Text(label, color = Palette.gold, fontSize = 11.sp, textAlign = TextAlign.Center, lineHeight = 13.sp)
    }
}
