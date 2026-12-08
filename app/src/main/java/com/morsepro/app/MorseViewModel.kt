package com.morsepro.app

import android.app.Application
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.morsepro.app.morse.Exercise
import com.morsepro.app.morse.ExercisePhase
import com.morsepro.app.morse.ExerciseState
import com.morsepro.app.morse.MorseCode
import com.morsepro.app.morse.MorseTiming
import com.morsepro.app.morse.Signal
import com.morsepro.app.output.TonePlayer
import com.morsepro.app.output.TorchController
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Cœur de l'appli. Deux modes :
 *  - normal : le manipulateur (zone du bas) produit des points/traits, décodés en lettres sur le LCD ;
 *  - lecture : un message saisi (appui long sur le LCD) est émis en Morse.
 * Dans les deux modes le signal en cours est reproduit par les LED du PCB, le rectangle
 * « Convention » (si l'option visuel est active), le son et le flash (si activés).
 */
class MorseViewModel(app: Application) : AndroidViewModel(app) {

    private val store = SettingsStore(app)
    private val tone = TonePlayer()
    private val torch = TorchController(app)
    val torchAvailable: Boolean = torch.available

    var settings by mutableStateOf(store.load())
        private set

    /** Texte affiché sur le LCD. */
    var text by mutableStateOf("")
        private set

    /** Signes de la lettre en cours de frappe au manipulateur. */
    var pending by mutableStateOf("")
        private set

    /** Code dont le chemin est allumé sur le PCB. */
    var litCode by mutableStateOf("")
        private set

    /** Signal en cours d'émission (null = éteint). */
    var signal by mutableStateOf<Signal?>(null)
        private set

    var keyPressed by mutableStateOf(false)
        private set

    var playing by mutableStateOf(false)
        private set

    /** Pendant la lecture : index du caractère émis dans [text] (-1 sinon). */
    var playIndex by mutableStateOf(-1)
        private set

    /** Dernière lettre émise ou décodée, montrée sur la 2e ligne du LCD. */
    var lastChar by mutableStateOf<Char?>(null)
        private set

    /** Mode exercice (null = mode normal). */
    var exercise by mutableStateOf<ExerciseState?>(null)
        private set

    private val timing get() = MorseTiming(settings.wpm)
    private var exerciseJob: Job? = null
    private var foreground = false
    private var pressStart = 0L
    private var pressJob: Job? = null
    private var gapJob: Job? = null
    private var playJob: Job? = null
    private var playId = 0

    init {
        tone.frequencyHz = settings.toneHz
    }

    // ---------------------------------------------------------------- sorties

    private fun emit(s: Signal?) {
        signal = s
        tone.setOn(s != null && settings.sound)
        torch.set(s != null && settings.flash)
    }

    private fun syncTone() {
        tone.frequencyHz = settings.toneHz
        if (foreground && settings.sound) tone.start() else tone.stop()
    }

    fun updateSettings(new: Settings) {
        settings = new.copy(flash = new.flash && torchAvailable)
        store.save(settings)
        if (!settings.flash) torch.set(false)
        syncTone()
    }

    fun setForeground(value: Boolean) {
        foreground = value
        if (!value) {
            exerciseJob?.cancel()
            stopPlayback()
            pressJob?.cancel()
            keyPressed = false
            gapJob?.cancel()
            pending = ""
            litCode = ""
            emit(null)
        } else {
            // Retour au premier plan : la question interrompue reprend.
            exercise?.let {
                when (it.phase) {
                    ExercisePhase.LISTEN -> askCurrent()
                    ExercisePhase.RIGHT, ExercisePhase.WRONG -> {
                        exercise = it.next(Exercise.pick(settings.exerciseLevel, it.target, it.missed))
                        askCurrent()
                    }
                    ExercisePhase.ANSWER -> Unit
                }
            }
        }
        syncTone()
    }

    // ---------------------------------------------------------- manipulateur

    fun keyDown() {
        if (playing || keyPressed) return
        val ex = exercise
        if (ex != null && ex.phase != ExercisePhase.ANSWER) return
        keyPressed = true
        gapJob?.cancel()
        if (pending.isEmpty()) litCode = ""
        pressStart = SystemClock.uptimeMillis()
        // Pendant l'appui, la LED du PCB qu'on est en train d'atteindre s'allume déjà.
        litCode = pending + '.'
        emit(Signal.DOT)
        // Si l'appui dure, le point devient un trait : le rectangle et les LED passent au rouge.
        pressJob = viewModelScope.launch {
            delay(timing.dashThresholdMs)
            litCode = pending + '-'
            emit(Signal.DASH)
        }
    }

    fun keyUp() {
        if (!keyPressed) return
        keyPressed = false
        pressJob?.cancel()
        val held = SystemClock.uptimeMillis() - pressStart
        emit(null)
        val symbol = if (held < timing.dashThresholdMs) '.' else '-'
        if (pending.length >= 8) return
        pending += symbol
        litCode = pending
        gapJob = viewModelScope.launch {
            delay(timing.letterGapMs)
            commitLetter()
            // La lettre reste affichée sur le PCB un court instant, puis les LED s'éteignent.
            delay(timing.wordGapMs - timing.letterGapMs)
            litCode = ""
            if (exercise == null && text.isNotEmpty() && !text.endsWith(' ')) appendText(" ")
        }
    }

    private fun commitLetter() {
        if (pending.isEmpty()) return
        val c = MorseCode.decode(pending)
        if (exercise != null) {
            pending = ""
            answerExercise(c)
            return
        }
        appendText((c ?: '*').toString())
        lastChar = c
        pending = ""
    }

    private fun appendText(s: String) {
        text = (text + s).takeLast(MAX_TEXT)
    }

    fun backspace() {
        if (playing) return
        if (exercise != null) {
            gapJob?.cancel(); pending = ""; litCode = ""
            return
        }
        gapJob?.cancel()
        if (pending.isNotEmpty()) pending = "" else text = text.dropLast(1)
        litCode = ""
    }

    fun space() {
        if (playing || exercise != null) return
        gapJob?.cancel()
        commitLetter()
        if (text.isNotEmpty() && !text.endsWith(' ')) appendText(" ")
    }

    fun clear() {
        if (exercise != null) {
            // En exercice : remise à zéro du score.
            exercise = exercise?.copy(correct = 0, total = 0, history = emptyList(), missed = emptyList())
            return
        }
        stopPlayback()
        gapJob?.cancel()
        text = ""
        pending = ""
        litCode = ""
        lastChar = null
    }

    // ---------------------------------------------------------------- lecture

    /** Code un message saisi en Morse : il s'affiche sur le LCD et il est émis. */
    fun playMessage(message: String) {
        val norm = MorseCode.normalize(message)
        if (norm.isEmpty()) return
        stopExercise()
        gapJob?.cancel()
        pending = ""
        text = norm.takeLast(MAX_TEXT)
        play(text, showOnLcd = true)
    }

    /** Rejoue le contenu actuel du LCD. */
    fun replay() {
        if (exercise != null) {
            if (exercise?.phase == ExercisePhase.ANSWER) askCurrent()
            return
        }
        gapJob?.cancel()
        commitLetter()
        val t = text.trim()
        if (t.isNotEmpty()) play(t.also { text = it }, showOnLcd = true)
    }

    /** Toucher une lettre du PCB la fait entendre/voir sans modifier le texte. */
    fun preview(letter: Char) {
        if (playing || keyPressed) return
        if (exercise != null) {
            // En exercice, toucher une lettre de la carte = répondre.
            if (exercise?.phase == ExercisePhase.ANSWER) {
                gapJob?.cancel(); pending = ""
                answerExercise(letter)
            }
            return
        }
        gapJob?.cancel()
        commitLetter()
        play(letter.toString(), showOnLcd = false)
    }

    private fun play(message: String, showOnLcd: Boolean, reveal: Boolean = true): Job {
        stopPlayback()
        val id = ++playId
        return viewModelScope.launch {
            playing = true
            try {
                val t = timing
                for ((i, c) in message.withIndex()) {
                    if (showOnLcd) playIndex = i
                    if (c == ' ') {
                        litCode = ""
                        delay(t.wordGapMs - t.letterGapMs)
                        continue
                    }
                    val code = MorseCode.encode(c) ?: continue
                    if (reveal) lastChar = c
                    for ((j, symbol) in code.withIndex()) {
                        if (reveal) litCode = code.take(j + 1)
                        val s = MorseCode.signalOf(symbol)
                        emit(s)
                        delay(if (s == Signal.DASH) t.dashMs else t.dotMs)
                        emit(null)
                        delay(t.symbolGapMs)
                    }
                    delay(t.letterGapMs - t.symbolGapMs)
                }
            } finally {
                // Une lecture annulée par une nouvelle ne doit pas éteindre celle-ci.
                if (id == playId) {
                    emit(null)
                    litCode = ""
                    playing = false
                    playIndex = -1
                }
            }
        }.also { playJob = it }
    }

    fun stopPlayback() {
        playJob?.cancel()
        playJob = null
        if (playing) {
            playId++
            emit(null)
            litCode = ""
            playing = false
            playIndex = -1
        }
    }

    // --------------------------------------------------------------- exercice

    fun toggleExercise() {
        if (exercise != null) stopExercise() else startExercise()
    }

    private fun startExercise() {
        stopPlayback()
        gapJob?.cancel()
        pending = ""
        litCode = ""
        val level = settings.exerciseLevel
        exercise = ExerciseState(target = Exercise.pick(level, null, emptyList()))
        askCurrent()
    }

    fun stopExercise() {
        exerciseJob?.cancel()
        exerciseJob = null
        if (exercise == null) return
        exercise = null
        stopPlayback()
        gapJob?.cancel()
        pending = ""
        litCode = ""
    }

    /** Émet la lettre à trouver sans la révéler (carte éteinte), puis attend la réponse. */
    private fun askCurrent() {
        val ex = exercise ?: return
        exerciseJob?.cancel()
        litCode = ""
        exercise = ex.copy(phase = ExercisePhase.LISTEN)
        exerciseJob = viewModelScope.launch {
            delay(400)
            play(ex.target.toString(), showOnLcd = false, reveal = false).join()
            exercise?.let { if (it.phase == ExercisePhase.LISTEN) exercise = it.copy(phase = ExercisePhase.ANSWER) }
        }
    }

    private fun answerExercise(answer: Char?) {
        val ex = exercise ?: return
        if (ex.phase != ExercisePhase.ANSWER) return
        val result = ex.answer(answer)
        exercise = result
        lastChar = ex.target
        exerciseJob?.cancel()
        exerciseJob = viewModelScope.launch {
            if (result.phase == ExercisePhase.RIGHT) {
                // Bonne réponse : le chemin s'allume sur la carte.
                litCode = MorseCode.encode(ex.target) ?: ""
                delay(1300)
            } else {
                // Erreur : la bonne lettre est rejouée, chemin allumé, pour la mémoriser.
                delay(500)
                play(ex.target.toString(), showOnLcd = false, reveal = true).join()
                litCode = MorseCode.encode(ex.target) ?: ""
                delay(1500)
            }
            litCode = ""
            val cur = exercise ?: return@launch
            exercise = cur.next(Exercise.pick(settings.exerciseLevel, ex.target, cur.missed))
            askCurrent()
        }
    }

    override fun onCleared() {
        emit(null)
        tone.stop()
        torch.release()
    }

    companion object {
        const val MAX_TEXT = 500
    }
}
