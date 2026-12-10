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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.SettingsInputAntenna
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SpaceBar
import androidx.compose.material.icons.filled.Stop
import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings as AndroidSettings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.compose.ui.unit.dp
import com.morsepro.app.MorseViewModel
import com.morsepro.app.morse.ExercisePhase
import com.morsepro.app.morse.PcbLayout
import com.morsepro.app.morse.RxSource

/**
 * Écran unique, de haut en bas : rectangle « Convention », carte PCB, écran LCD, manipulateur.
 * Double toucher sur la carte : elle se retourne sur le mémo NATO-Morse ; le manipulateur la remet à l'endroit.
 */
@Composable
fun MorseProScreen(vm: MorseViewModel) {
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var showMessage by rememberSaveable { mutableStateOf(false) }
    var memoShown by rememberSaveable { mutableStateOf(false) }
    var refused by rememberSaveable { mutableStateOf<RxSource?>(null) }
    var rxMenu by remember { mutableStateOf(false) }

    // Permissions du micro et de la caméra : la fenêtre habituelle d'Android (pendant
    // l'utilisation de l'appli, uniquement cette fois, ne pas autoriser).
    val context = LocalContext.current
    var asked by rememberSaveable { mutableStateOf<RxSource?>(null) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val source = asked ?: return@rememberLauncherForActivityResult
        if (granted) vm.startReception(source) else refused = source
    }
    val startReception = { source: RxSource ->
        val perm = if (source == RxSource.MIC) Manifest.permission.RECORD_AUDIO else Manifest.permission.CAMERA
        if (ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED) {
            vm.startReception(source)
        } else {
            asked = source
            permission.launch(perm)
        }
    }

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
                    antennaOn = vm.signal != null,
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
            rxSource = vm.rxSource,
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
            // Réception : un toucher propose le micro ou la caméra ; pendant la réception,
            // l'icône montre la source et un toucher l'arrête.
            Box {
                ActionButton(
                    when (vm.rxSource) {
                        RxSource.MIC -> Icons.Filled.Mic
                        RxSource.CAMERA -> Icons.Filled.PhotoCamera
                        null -> Icons.Filled.SettingsInputAntenna
                    },
                    if (vm.receiving) "Arrêter la réception" else "Réception : décoder du Morse",
                    true,
                    active = vm.receiving,
                    onClick = { if (vm.receiving) vm.stopReception() else rxMenu = true },
                )
                DropdownMenu(expanded = rxMenu, onDismissRequest = { rxMenu = false }) {
                    DropdownMenuItem(
                        text = { Text("Micro : écouter des bips") },
                        leadingIcon = { Icon(Icons.Filled.Mic, null) },
                        onClick = { rxMenu = false; startReception(RxSource.MIC) },
                    )
                    DropdownMenuItem(
                        text = { Text("Caméra : lire une lumière") },
                        leadingIcon = { Icon(Icons.Filled.PhotoCamera, null) },
                        onClick = { rxMenu = false; startReception(RxSource.CAMERA) },
                    )
                }
            }
            ActionButton(Icons.Filled.Settings, "Options", true) { showSettings = true }
        }

        // Réception lumineuse : le viseur de la caméra prend la place du manipulateur.
        if (vm.rxSource == RxSource.CAMERA) {
            LightViewfinder(
                lightOn = vm.signal != null,
                onEdge = vm::onLightEdge,
                onError = vm::onCameraError,
                modifier = Modifier.fillMaxWidth().height(120.dp),
            )
        } else {
            KeyerPad(
                signal = vm.signal,
                pressed = vm.keyPressed,
                enabled = !vm.playing && !vm.receiving,
                receiving = vm.receiving,
                onDown = { memoShown = false; vm.keyDown() },
                onUp = vm::keyUp,
                modifier = Modifier.fillMaxWidth().height(120.dp),
            )
        }
    }

    if (showMessage) {
        MessageDialog(
            initial = "",
            onDismiss = { showMessage = false },
            onValidate = { showMessage = false; vm.playMessage(it) },
        )
    }
    refused?.let { source ->
        val what = if (source == RxSource.MIC) "micro" else "caméra"
        AlertDialog(
            onDismissRequest = { refused = null },
            title = { Text(if (source == RxSource.MIC) "Micro non autorisé" else "Caméra non autorisée") },
            text = {
                Text(
                    (if (source == RxSource.MIC) {
                        "La réception au micro écoute les bips du code Morse. Le son est analysé sur le " +
                            "téléphone, jamais enregistré ni envoyé."
                    } else {
                        "La réception à la caméra regarde une lumière qui clignote en Morse. Seule la " +
                            "luminosité du carré de visée est mesurée : aucune photo ni vidéo n'est prise."
                    }) + "\n\nSi Android ne repose plus la question, autorisez la $what dans les paramètres de l'appli.",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    refused = null
                    context.startActivity(
                        Intent(AndroidSettings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    )
                }) { Text("Paramètres") }
            },
            dismissButton = { TextButton(onClick = { refused = null }) { Text("Fermer") } },
        )
    }
    vm.rxError?.let { source ->
        AlertDialog(
            onDismissRequest = vm::dismissRxError,
            title = { Text(if (source == RxSource.MIC) "Micro indisponible" else "Caméra indisponible") },
            text = {
                Text(
                    if (source == RxSource.MIC) "Le micro n'a pas pu démarrer. Il est peut-être utilisé par une autre appli (appel, dictaphone…)."
                    else "La caméra du dos n'a pas pu s'ouvrir. Elle est peut-être utilisée par une autre appli.",
                )
            },
            confirmButton = { TextButton(onClick = vm::dismissRxError) { Text("OK") } },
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
        // 8 icônes sur une ligne : un peu plus serrées que la taille standard (48 dp).
        modifier = Modifier.size(44.dp),
        colors = IconButtonDefaults.iconButtonColors(
            containerColor = if (active) Palette.gold else Color.Transparent,
            contentColor = if (active) Color.Black else Palette.gold,
        ),
    ) { Icon(icon, contentDescription = description) }
}
