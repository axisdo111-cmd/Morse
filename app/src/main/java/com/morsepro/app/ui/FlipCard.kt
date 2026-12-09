package com.morsepro.app.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.morsepro.app.R
import com.morsepro.app.morse.PcbLayout

/** Mêmes bleus que l'écran de message (LcdScreen) ; le mémo est écrit en blanc par-dessus. */
private val memoTop = Color(0xFF0D2350)
private val memoBottom = Color(0xFF061331)
private val memoBorder = Color(0xFF2B4A85)

/**
 * Carte à deux faces : [front] (la carte Morse Code) et, au dos, le mémo NATO-Morse
 * (texte blanc sur le bleu de l'écran de message).
 * [flipped] commande la face visible ; la rotation se fait autour de l'axe vertical.
 */
@Composable
fun FlipCard(
    flipped: Boolean,
    onBackDoubleTap: () -> Unit,
    modifier: Modifier = Modifier,
    front: @Composable () -> Unit,
) {
    val angle by animateFloatAsState(if (flipped) 180f else 0f, tween(450), label = "flip")
    val density = LocalDensity.current.density
    Box(
        modifier.graphicsLayer {
            rotationY = angle
            cameraDistance = 12f * density
        },
    ) {
        if (angle <= 90f) {
            front()
        } else {
            // Contre-rotation pour que le dos ne soit pas vu en miroir.
            Box(Modifier.fillMaxSize().graphicsLayer { rotationY = 180f }) {
                MemoBack(onBackDoubleTap)
            }
        }
    }
}

@Composable
private fun MemoBack(onDoubleTap: () -> Unit) {
    val tap by rememberUpdatedState(onDoubleTap)
    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .pointerInput(Unit) { detectTapGestures(onDoubleTap = { tap() }) },
    ) {
        // Mêmes proportions de cadre que la carte PCB (cadre 9, coins 32 / 24 sur 610 de large).
        val s = maxWidth / PcbLayout.WIDTH
        val outer = RoundedCornerShape(s * 32)
        val inner = RoundedCornerShape(s * 24)
        Box(
            Modifier
                .fillMaxSize()
                .clip(outer)
                .background(
                    Brush.linearGradient(listOf(Palette.goldLight, Palette.gold, Palette.goldDark, Palette.gold)),
                )
                .padding(s * 9)
                .clip(inner)
                .background(Brush.verticalGradient(listOf(memoTop, memoBottom)))
                .border(1.dp, memoBorder, inner),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                painter = painterResource(R.drawable.nato_morse),
                contentDescription = "Mémo alphabet phonétique OTAN et code Morse",
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize().padding(s * 10),
            )
        }
    }
}
