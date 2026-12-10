package com.morsepro.app.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

object Palette {
    val background = Color(0xFF0E0D0B)
    val goldLight = Color(0xFFE8CF95)
    val gold = Color(0xFFC9A867)
    val goldDark = Color(0xFF8A6A33)
    val board = Color(0xFF0B0B0B)
    val ledRed = Color(0xFFFF2B2B)
    val ledGreen = Color(0xFF2BFF5A)
    val antenna = Color(0xFFFFE14A)
    val ledOff = Color(0xFF1E1E1E)
    val lcdBack = Color(0xFFA9C45A)
    val lcdBackDark = Color(0xFF8DA844)
    val lcdInk = Color(0xFF1C2610)
}

@Composable
fun MorseProTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Palette.gold,
            onPrimary = Color.Black,
            secondary = Palette.goldLight,
            background = Palette.background,
            surface = Color(0xFF1A1814),
            onSurface = Color(0xFFEDE6D6),
        ),
        content = content,
    )
}
