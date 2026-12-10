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
import com.morsepro.app.morse.SpeedTracker
import com.morsepro.app.morse.RxSource
import com.morsepro.app.input.MicListener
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
            // L'écoute s'arrête en arrière-plan ; elle reprendra au retour (la caméra suit
            // d'elle-même le cycle de vie de l'écran).
            mic.stop()
        } else {
            if (rxSource == RxSource.MIC && !mic.start(viewModelScope)) {
                rxSource = null
                rxError = RxSource.MIC
            }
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
        if (playing || keyPressed || receiving) return
        val ex = exercise
        if (ex != null && ex.phase != ExercisePhase.ANSWER) return
        keyPressed = true
        pressStart = SystemClock.uptimeMillis()
        beginSignal(timing.dashThresholdMs, output = true)
    }

    fun keyUp() {
        if (!keyPressed) return
        keyPressed = false
        val held = SystemClock.uptimeMillis() - pressStart
        val symbol = if (held < timing.dashThresholdMs) '.' else '-'
        endSignal(symbol, timing.letterGapMs, timing.wordGapMs, output = true)
    }

    /**
     * Début d'un signal (manipulateur enfoncé ou bip entendu). Comme sur la vraie carte :
     * seule l'antenne s'allume, le chemin déjà tapé reste affiché ; un point s'allumera à la
     * fin du signal, un trait dès que le signal dépasse [dashAfterMs].
     * [output] : reproduire le signal au son et au flash (pas pour un signal reçu).
     */
    private fun beginSignal(dashAfterMs: Long, output: Boolean) {
        gapJob?.cancel()
        pressJob?.cancel()
        litCode = pending
        show(Signal.DOT, output)
        pressJob = viewModelScope.launch {
            delay(dashAfterMs)
            litCode = pending + '-'
            show(Signal.DASH, output)
        }
    }

    /** Fin d'un signal : le signe s'ajoute ; la lettre est validée après [letterGapMs] de silence. */
    private fun endSignal(symbol: Char, letterGapMs: Long, wordGapMs: Long, output: Boolean) {
        pressJob?.cancel()
        show(null, output)
        if (pending.length >= 8) return
        pending += symbol
        litCode = pending
        gapJob = viewModelScope.launch {
            delay(letterGapMs)
            commitLetter()
            delay(wordGapMs - letterGapMs)
            if (exercise == null && text.isNotEmpty() && !text.endsWith(' ')) appendText(" ")
            // Comme sur la vraie carte, la lettre reste affichée environ une seconde après
            // le dernier signe, puis toutes les LED s'éteignent.
            delay((LETTER_HOLD_MS - wordGapMs).coerceAtLeast(0))
            litCode = ""
        }
    }

    private fun show(s: Signal?, output: Boolean) {
        if (output) emit(s) else signal = s
    }

    // ------------------------------------------------------------- réception

    /**
     * Réception : du Morse venu de l'extérieur est transcrit sur l'écran, au micro (bips)
     * ou à la caméra du dos (signaux lumineux). null = pas de réception.
     */
    var rxSource by mutableStateOf<RxSource?>(null)
        private set

    val receiving: Boolean get() = rxSource != null

    /** Source qui n'a pas pu démarrer (micro ou caméra occupés, absents…). */
    var rxError by mutableStateOf<RxSource?>(null)
        private set

    private val mic = MicListener { on, at -> onRxEdge(RxSource.MIC, on, at) }
    private var speed = SpeedTracker(timing.unitMs)
    private var rxOnAt = 0L
    private var rxOffAt = -1L
    /** Durées des signaux de la lettre en cours, relues si la vitesse estimée change. */
    private val rxLetter = ArrayList<Long>()

    /** À appeler une fois la permission (micro ou caméra) accordée. */
    fun startReception(source: RxSource) {
        if (rxSource == source) return
        stopReception()
        stopExercise()
        stopPlayback()
        gapJob?.cancel()
        pending = ""
        litCode = ""
        speed = SpeedTracker(timing.unitMs)
        rxOffAt = -1L
        rxLetter.clear()
        rxError = null
        // La caméra est ouverte par l'écran (viseur), liée au cycle de vie de l'activité.
        if (source == RxSource.MIC && foreground && !mic.start(viewModelScope)) {
            rxError = source
            return
        }
        rxSource = source
    }

    fun stopReception() {
        if (rxSource == null) return
        rxSource = null
        mic.stop()
        pressJob?.cancel()
        show(null, output = false)
    }

    /** La caméra n'a pas pu s'ouvrir. */
    fun onCameraError() {
        if (rxSource != RxSource.CAMERA) return
        stopReception()
        rxError = RxSource.CAMERA
    }

    fun dismissRxError() {
        rxError = null
    }

    /** Front lumineux vu par la caméra ([atMs] : horodatage de l'image). */
    fun onLightEdge(on: Boolean, atMs: Long) = onRxEdge(RxSource.CAMERA, on, atMs)

    private fun onRxEdge(source: RxSource, on: Boolean, atMs: Long) {
        if (rxSource != source) return
        if (on) {
            if (rxOffAt >= 0) speed.gap(atMs - rxOffAt)
            rxOnAt = atMs
            beginSignal(speed.unitMs * 2, output = false)
        } else {
            val onMs = atMs - rxOnAt
            val symbol = speed.classify(onMs)
            if (pending.isEmpty()) rxLetter.clear()
            rxLetter += onMs
            // Silence entre signes ≈ 1 unité, entre lettres ≈ 3, entre mots ≈ 7 : la lettre est
            // close vers 2 unités (moins si l'émetteur enchaîne ses signes), le mot à 5.
            endSignal(symbol, speed.letterGapMs, speed.wordGapMs, output = false)
            // Les premiers signes ont pu être lus avant que la vitesse soit connue.
            val reread = speed.reclassify(rxLetter)
            if (reread.length == pending.length && reread != pending) {
                pending = reread
                litCode = reread
            }
            rxOffAt = atMs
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
        stopReception()
        stopExercise()
        gapJob?.cancel()
        pending = ""
        text = norm.takeLast(MAX_TEXT)
        play(text, showOnLcd = true)
    }

    /** Rejoue le contenu actuel du LCD. */
    fun replay() {
        stopReception()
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
        stopReception()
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
        stopReception()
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
        mic.stop()
        emit(null)
        tone.stop()
        torch.release()
    }

    companion object {
        const val MAX_TEXT = 500
        /** Durée d'affichage d'une lettre tapée, mesurée sur la vidéo de la carte (≈ 1,1 s). */
        const val LETTER_HOLD_MS = 1100L
    }
}
