package com.morsepro.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SpaceBar
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.morsepro.app.MorseViewModel
import com.morsepro.app.morse.ExercisePhase
import com.morsepro.app.morse.PcbLayout

/**
 * Écran unique, de haut en bas : rectangle « Convention », carte PCB, écran LCD, manipulateur.
 * Double toucher sur la carte : elle se retourne sur le mémo NATO-Morse ; le manipulateur la remet à l'endroit.
 */
@Composable
fun MorseProScreen(vm: MorseViewModel) {
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var showMessage by rememberSaveable { mutableStateOf(false) }
    var memoShown by rememberSaveable { mutableStateOf(false) }

    Column(
        Modifier
            .fillMaxSize()
            .background(Palette.background)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        ConventionLight(
            signal = if (vm.settings.visual) vm.signal else null,
            enabled = vm.settings.visual,
            modifier = Modifier.fillMaxWidth().height(50.dp),
        )

        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            FlipCard(
                flipped = memoShown,
                onBackDoubleTap = { memoShown = false },
                modifier = Modifier.aspectRatio(PcbLayout.WIDTH / PcbLayout.HEIGHT, matchHeightConstraintsFirst = true),
            ) {
                PcbBoard(
                    litCode = vm.litCode,
                    speakerOn = vm.settings.sound && vm.signal != null,
                    onNodeTap = vm::preview,
                    onDoubleTap = { memoShown = true },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }

        LcdScreen(
            text = vm.text,
            playIndex = vm.playIndex,
            playing = vm.playing,
            pending = vm.pending,
            lastChar = vm.lastChar,
            litCode = vm.litCode,
            exercise = vm.exercise,
            exerciseLevel = vm.settings.exerciseLevel,
            onLongPress = { vm.stopExercise(); vm.stopPlayback(); showMessage = true },
            modifier = Modifier.fillMaxWidth(),
        )

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            ActionButton(Icons.AutoMirrored.Filled.Backspace, "Effacer le dernier caractère", !vm.playing, onClick = vm::backspace)
            ActionButton(Icons.Filled.SpaceBar, "Espace", !vm.playing, onClick = vm::space)
            ActionButton(Icons.Filled.DeleteSweep, "Tout effacer", true, onClick = vm::clear)
            ActionButton(Icons.Filled.Edit, "Écrire un message", true) { vm.stopExercise(); vm.stopPlayback(); showMessage = true }
            val ex = vm.exercise
            when {
                ex != null -> ActionButton(
                    Icons.Filled.Replay, "Réécouter la lettre", ex.phase == ExercisePhase.ANSWER, onClick = vm::replay,
                )
                vm.playing -> ActionButton(Icons.Filled.Stop, "Arrêter", true, onClick = vm::stopPlayback)
                else -> ActionButton(Icons.Filled.PlayArrow, "Émettre le texte du LCD", vm.text.isNotBlank(), onClick = vm::replay)
            }
            ActionButton(
                Icons.Filled.School,
                if (ex != null) "Quitter l'exercice" else "Mode exercice",
                true,
                active = ex != null,
                onClick = vm::toggleExercise,
            )
            ActionButton(Icons.Filled.Settings, "Options", true) { showSettings = true }
        }

        KeyerPad(
            signal = vm.signal,
            pressed = vm.keyPressed,
            enabled = !vm.playing,
            onDown = { memoShown = false; vm.keyDown() },
            onUp = vm::keyUp,
            modifier = Modifier.fillMaxWidth().height(120.dp),
        )
    }

    if (showMessage) {
        MessageDialog(
            initial = "",
            onDismiss = { showMessage = false },
            onValidate = { showMessage = false; vm.playMessage(it) },
        )
    }
    if (showSettings) {
        SettingsDialog(
            settings = vm.settings,
            torchAvailable = vm.torchAvailable,
            onChange = vm::updateSettings,
            onDismiss = { showSettings = false },
        )
    }
}

@Composable
private fun ActionButton(
    icon: ImageVector,
    description: String,
    enabled: Boolean,
    active: Boolean = false,
    onClick: () -> Unit,
) {
    IconButton(
        onClick = onClick,
        enabled = enabled,
        colors = IconButtonDefaults.iconButtonColors(
            containerColor = if (active) Palette.gold else Color.Transparent,
            contentColor = if (active) Color.Black else Palette.gold,
        ),
    ) { Icon(icon, contentDescription = description) }
}
