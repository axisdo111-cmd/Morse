package com.morsepro.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.morsepro.app.Settings
import com.morsepro.app.morse.Exercise
import com.morsepro.app.morse.MorseCode
import kotlin.math.roundToInt

/** Saisie d'un message (appui long sur le LCD). */
@Composable
fun MessageDialog(initial: String, onDismiss: () -> Unit, onValidate: (String) -> Unit) {
    var value by rememberSaveable { mutableStateOf(initial) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    val morse = MorseCode.toMorse(value)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Message à coder en Morse") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = value,
                    onValueChange = { value = it.take(300) },
                    modifier = Modifier.fillMaxWidth().focusRequester(focus),
                    placeholder = { Text("Ex. : SOS") },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                    minLines = 2,
                    maxLines = 4,
                )
                if (morse.isNotEmpty()) {
                    Text(
                        morse.replace('.', '•').replace('-', '−'),
                        fontFamily = FontFamily.Monospace,
                        fontSize = 15.sp,
                        modifier = Modifier.heightIn(max = 140.dp).verticalScroll(rememberScrollState()),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onValidate(value) }, enabled = morse.isNotEmpty()) { Text("Valider") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annuler") } },
    )
}

/** Options : visuel Convention, son, flash, vitesse et tonalité. */
@Composable
fun SettingsDialog(
    settings: Settings,
    torchAvailable: Boolean,
    onChange: (Settings) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Options") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                SwitchRow("Visuel « Convention »", "Rectangle lumineux : rouge = trait, vert = point", settings.visual) {
                    onChange(settings.copy(visual = it))
                }
                SwitchRow("Sonore", "Tonalité pendant chaque signal", settings.sound) {
                    onChange(settings.copy(sound = it))
                }
                SwitchRow(
                    "Lumineux (flash)",
                    if (torchAvailable) "Le flash de l'appareil photo s'allume à chaque signal" else "Aucun flash détecté",
                    settings.flash && torchAvailable,
                    enabled = torchAvailable,
                ) { onChange(settings.copy(flash = it)) }
                HorizontalDivider()
                Text("Vitesse : ${settings.wpm} mots/min  (point = ${1200 / settings.wpm} ms)")
                Slider(
                    value = settings.wpm.toFloat(),
                    onValueChange = { onChange(settings.copy(wpm = it.roundToInt())) },
                    valueRange = 5f..30f,
                    steps = 24,
                )
                Text("Tonalité : ${settings.toneHz} Hz")
                Slider(
                    value = settings.toneHz.toFloat(),
                    onValueChange = { onChange(settings.copy(toneHz = (it / 10).roundToInt() * 10)) },
                    valueRange = 400f..1000f,
                    enabled = settings.sound,
                )
                HorizontalDivider()
                Text("Niveau d'exercice : ${settings.exerciseLevel}  (${Exercise.describe(settings.exerciseLevel)})")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (l in 1..Exercise.levelCount) {
                        FilterChip(
                            selected = settings.exerciseLevel == l,
                            onClick = { onChange(settings.copy(exerciseLevel = l)) },
                            label = { Text("$l") },
                        )
                    }
                }
                Text(
                    "Astuce : appui long sur l'écran LCD pour écrire un message ; touchez une lettre du PCB pour l'entendre.",
                    fontSize = 12.sp,
                )
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Fermer") } },
    )
}

@Composable
private fun SwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean = true,
    onChecked: (Boolean) -> Unit,
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title)
            Text(subtitle, fontSize = 12.sp)
        }
        Switch(checked = checked, onCheckedChange = onChecked, enabled = enabled)
    }
}
