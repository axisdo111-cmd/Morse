package com.morsepro.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.morsepro.app.MorseViewModel
import com.morsepro.app.morse.ExercisePhase
import com.morsepro.app.morse.ExerciseState
import com.morsepro.app.morse.MorseCode
import com.morsepro.app.morse.RxSource
import kotlinx.coroutines.delay

private object Tft {
    val bgTop = Color(0xFF0D2350)
    val bgBottom = Color(0xFF061331)
    val text = Color(0xFFEAF4FF)
    val hint = Color(0xFF6F86B3)
    val cursor = Color(0xFF39D5FF)
    val highlightBg = Color(0xFFFFD54A)
    val highlightText = Color(0xFF1A1300)
    val result = Color(0xFFFFD54A)
    val divider = Color(0xFF2B4A85)
    val good = Color(0xFF4DFF7C)
    val bad = Color(0xFFFF6B5E)
}

private const val MESSAGE_LINES = 3
private val messageFont = 16.sp
private val messageLineHeight = 20.sp

/**
 * Écran couleur (style TFT rétroéclairé) : 3 lignes de message avec retour à la ligne
 * automatique, comme pour un SMS, qui défilent pour suivre la saisie ou l'émission, puis une
 * 4e ligne de saisie avec les signes tapés (point vert, trait rouge) et la lettre reconnue.
 * Un appui long ouvre la saisie d'un message.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LcdScreen(
    text: String,
    playIndex: Int,
    playing: Boolean,
    pending: String,
    lastChar: Char?,
    litCode: String,
    exercise: ExerciseState?,
    exerciseLevel: Int,
    rxSource: RxSource? = null,
    onLongPress: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var cursorOn by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(500)
            cursorOn = !cursorOn
        }
    }

    Box(
        modifier
            .background(Color(0xFF141414), RoundedCornerShape(12.dp))
            .border(2.dp, Color(0xFF3A3630), RoundedCornerShape(12.dp))
            .padding(4.dp)
            .background(Brush.verticalGradient(listOf(Tft.bgTop, Tft.bgBottom)), RoundedCornerShape(6.dp))
            .combinedClickable(onClick = {}, onLongClick = onLongPress),
    ) {
        Column(Modifier.padding(horizontal = 10.dp, vertical = 5.dp)) {
            if (exercise != null) ExerciseArea(exercise, exerciseLevel)
            else MessageArea(text, playIndex, playing, cursorOn, rxSource)
            Spacer(Modifier.height(3.dp))
            Box(Modifier.fillMaxWidth().height(1.dp).background(Tft.divider))
            Spacer(Modifier.height(3.dp))
            if (exercise != null) ExerciseInputLine(exercise, pending, cursorOn)
            else InputLine(text.length, playing, pending, lastChar, litCode, cursorOn, rxSource)
        }
        // Reflet de la vitre.
        Canvas(Modifier.matchParentSize()) {
            drawRect(
                Brush.linearGradient(
                    listOf(Color.White.copy(alpha = 0.07f), Color.Transparent),
                    start = Offset.Zero, end = Offset(size.width * 0.6f, size.height),
                ),
            )
        }
    }
}

@Composable
private fun MessageArea(text: String, playIndex: Int, playing: Boolean, cursorOn: Boolean, rxSource: RxSource?) {
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val boxHeight = with(LocalDensity.current) { (messageLineHeight * MESSAGE_LINES).toDp() }

    val content: AnnotatedString = buildAnnotatedString {
        when {
            text.isEmpty() && !playing -> {
                withStyle(SpanStyle(color = Tft.cursor.copy(alpha = if (cursorOn) 1f else 0f))) { append("▌") }
                withStyle(SpanStyle(color = Tft.hint)) { append(
                        when (rxSource) {
                            RxSource.MIC -> "À l'écoute du micro…"
                            RxSource.CAMERA -> "La caméra regarde la lumière…"
                            null -> "Tapez au manipulateur…"
                        },
                    ) }
            }
            playIndex in text.indices -> {
                append(text.substring(0, playIndex))
                withStyle(SpanStyle(background = Tft.highlightBg, color = Tft.highlightText)) {
                    append(text[playIndex])
                }
                append(text.substring(playIndex + 1))
            }
            else -> {
                append(text)
                if (!playing) {
                    withStyle(SpanStyle(color = Tft.cursor.copy(alpha = if (cursorOn) 1f else 0f))) { append("▌") }
                }
            }
        }
    }

    // Ligne à garder visible : celle du caractère émis, sinon celle du curseur (fin du texte).
    val target = if (playIndex >= 0) playIndex else text.length
    val scrollPx = layout?.let { l ->
        val line = l.getLineForOffset(target.coerceIn(0, l.layoutInput.text.length))
        val first = (line - (MESSAGE_LINES - 1)).coerceAtLeast(0)
        l.getLineTop(first).toInt()
    } ?: 0

    Box(Modifier.fillMaxWidth().height(boxHeight).clipToBounds()) {
        Text(
            content,
            color = Tft.text,
            fontSize = messageFont,
            lineHeight = messageLineHeight,
            fontWeight = FontWeight.Medium,
            fontFamily = FontFamily.SansSerif,
            onTextLayout = { layout = it },
            modifier = Modifier
                .fillMaxWidth()
                .wrapContentHeight(Alignment.Top, unbounded = true)
                .offset { IntOffset(0, -scrollPx) },
        )
    }
}

@Composable
private fun InputLine(
    length: Int,
    playing: Boolean,
    pending: String,
    lastChar: Char?,
    litCode: String,
    cursorOn: Boolean,
    rxSource: RxSource?,
) {
    // Ce qu'on montre : les signes en cours de frappe, la lettre en cours d'émission ou la dernière lettre.
    val (code, result) = when {
        pending.isNotEmpty() && !playing -> pending to (MorseCode.decode(pending)?.toString() ?: "?")
        playing && lastChar != null -> litCode to lastChar.toString()
        lastChar != null -> (MorseCode.encode(lastChar) ?: "") to lastChar.toString()
        else -> "" to ""
    }
    val line = buildAnnotatedString {
        withStyle(SpanStyle(color = Tft.cursor)) { append("▸ ") }
        if (code.isEmpty() && playing) {
            withStyle(SpanStyle(color = Tft.hint)) { append("espace") }
        } else if (code.isEmpty()) {
            withStyle(SpanStyle(color = Tft.hint, fontSize = 13.sp)) {
                append(
                    when (rxSource) {
                        RxSource.MIC -> "Réception : faites jouer du Morse près du micro"
                        RxSource.CAMERA -> "Réception : visez une lampe qui clignote"
                        null -> "Appui long : écrire un message"
                    },
                )
            }
        } else {
            for (s in code) {
                if (s == '-') withStyle(SpanStyle(color = Palette.ledRed)) { append("▬ ") }
                else withStyle(SpanStyle(color = Palette.ledGreen)) { append("● ") }
            }
            if (pending.isNotEmpty() && !playing) {
                withStyle(SpanStyle(color = Tft.cursor.copy(alpha = if (cursorOn) 1f else 0f))) { append("_ ") }
            }
            withStyle(SpanStyle(color = Tft.hint)) { append(" →  ") }
            withStyle(SpanStyle(color = Tft.result, fontWeight = FontWeight.Bold)) { append(result) }
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(line, fontSize = 15.sp, maxLines = 1, modifier = Modifier.weight(1f))
        Text(
            "$length/${MorseViewModel.MAX_TEXT}",
            color = Tft.hint, fontSize = 11.sp, fontFamily = FontFamily.Monospace,
        )
    }
}

private fun pretty(code: String) = code.replace('.', '•').replace('-', '−')

/** Mode exercice : en-tête et score, consigne ou correction, historique des réponses. */
@Composable
private fun ExerciseArea(ex: ExerciseState, level: Int) {
    val boxHeight = with(LocalDensity.current) { (messageLineHeight * MESSAGE_LINES).toDp() }
    val content = buildAnnotatedString {
        withStyle(SpanStyle(color = Tft.cursor, fontWeight = FontWeight.Bold)) { append("EXERCICE · niveau $level") }
        withStyle(SpanStyle(color = Tft.hint)) { append("   score ") }
        withStyle(SpanStyle(color = Tft.result, fontWeight = FontWeight.Bold)) { append("${ex.correct}/${ex.total}") }
        append("\n")
        val code = pretty(MorseCode.encode(ex.target) ?: "")
        when (ex.phase) {
            ExercisePhase.LISTEN -> withStyle(SpanStyle(color = Tft.text)) { append("♪ Observez le signal…") }
            ExercisePhase.ANSWER -> withStyle(SpanStyle(color = Tft.text)) { append("Quelle lettre ? Tapez-la ou touchez-la") }
            ExercisePhase.RIGHT -> withStyle(SpanStyle(color = Tft.good, fontWeight = FontWeight.Bold)) {
                append("✔ Bravo !  ${ex.target} = $code")
            }
            ExercisePhase.WRONG -> {
                withStyle(SpanStyle(color = Tft.bad, fontWeight = FontWeight.Bold)) { append("✘ C'était ${ex.target} = $code") }
                withStyle(SpanStyle(color = Tft.hint)) { append("  (vous : ${ex.given ?: "?"})") }
            }
        }
        append("\n")
        if (ex.history.isEmpty()) {
            withStyle(SpanStyle(color = Tft.hint)) { append("▶ réécouter · 🗑 remettre le score à zéro") }
        } else {
            for ((c, ok) in ex.history) {
                withStyle(SpanStyle(color = if (ok) Tft.good else Tft.bad)) { append("$c ") }
            }
        }
    }
    Text(
        content,
        color = Tft.text,
        fontSize = messageFont,
        lineHeight = messageLineHeight,
        fontWeight = FontWeight.Medium,
        maxLines = MESSAGE_LINES,
        softWrap = false,
        modifier = Modifier.fillMaxWidth().height(boxHeight),
    )
}

@Composable
private fun ExerciseInputLine(ex: ExerciseState, pending: String, cursorOn: Boolean) {
    val line = buildAnnotatedString {
        withStyle(SpanStyle(color = Tft.cursor)) { append("▸ ") }
        if (pending.isNotEmpty()) {
            for (s in pending) {
                if (s == '-') withStyle(SpanStyle(color = Palette.ledRed)) { append("▬ ") }
                else withStyle(SpanStyle(color = Palette.ledGreen)) { append("● ") }
            }
            withStyle(SpanStyle(color = Tft.cursor.copy(alpha = if (cursorOn) 1f else 0f))) { append("_") }
        } else {
            val hint = if (ex.phase == ExercisePhase.ANSWER) "Votre réponse…" else ""
            withStyle(SpanStyle(color = Tft.hint, fontSize = 13.sp)) { append(hint) }
        }
    }
    Text(line, fontSize = 15.sp, maxLines = 1)
}
