package com.robomorse.app.ui.practice

import com.robomorse.app.ui.enterRuns
import com.robomorse.app.ui.LouderToggle
import android.view.KeyEvent as AndroidKeyEvent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.robomorse.app.ui.BACKSPACE
import com.robomorse.app.ui.CorrectGreen
import com.robomorse.app.ui.MorsePattern
import com.robomorse.app.ui.MorseKeyboard
import com.robomorse.app.ui.WrongRed
import com.robomorse.core.MAX_GROUP_LENGTH
import com.robomorse.core.PracticeMode

@Composable
fun PracticeScreen(vm: PracticeViewModel, onSwitch: (PracticeMode) -> Unit, onFinished: (Boolean) -> Unit) {
    val s by vm.state.collectAsStateWithLifecycle()
    val focus = remember { FocusRequester() }
    // True when no button is highlighted: Enter then answers, instead of pressing the button.
    var rootFocused by remember { mutableStateOf(false) }
    // Back to the screen whenever the step changes, so typing reaches the lesson even after
    // the focused button disappears.
    LaunchedEffect(s.phase, s.paused) { runCatching { focus.requestFocus() } }
    BackHandler { vm.finish(onFinished) }
    // Interrupted (phone call, switched app, screen off): pause rather than run on.
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { vm.pause("Paused while the app was in the background.") }

    Column(
        Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .focusRequester(focus)
            .onFocusChanged { rootFocused = it.isFocused }
            .focusable()
            .enterRuns { when { s.phase == Phase.SAVING || s.phase == Phase.FINISHED -> null; s.paused -> vm::resume; s.phase == Phase.READY -> vm::start; else -> null } }
            .onPreviewKeyEvent { e ->
                if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                // Outside an answer, keys go to the focused button (Tab to move, Enter to press).
                val answering = s.acceptingInput
                val native = e.nativeKeyEvent
                when (native.keyCode) {
                    AndroidKeyEvent.KEYCODE_DEL -> vm.onKey(BACKSPACE, native.eventTime, hardware = true)
                    // Enter scores the group early, but only once something is typed, and not while a
                    // button such as Replay is highlighted: then Enter presses that button.
                    AndroidKeyEvent.KEYCODE_ENTER -> if (answering && rootFocused && s.typed.isNotEmpty()) vm.submitNow() else return@onPreviewKeyEvent false
                    // Space does nothing while answering, so a habit of typing spaces never cuts a group short.
                    AndroidKeyEvent.KEYCODE_SPACE -> if (!(answering && rootFocused)) return@onPreviewKeyEvent false
                    // Escape pauses and resumes during a lesson; otherwise it goes back.
                    AndroidKeyEvent.KEYCODE_ESCAPE -> when {
                        s.phase == Phase.LOADING || s.phase == Phase.READY || s.phase == Phase.SAVING || s.phase == Phase.FINISHED -> return@onPreviewKeyEvent false
                        s.paused -> vm.resume()
                        else -> vm.pause()
                    }
                    else -> {
                        val ch = native.unicodeChar.toChar()
                        if (!answering || ch.code == 0 || ch.isISOControl()) return@onPreviewKeyEvent false
                        vm.onKey(ch, native.eventTime, hardware = true)
                    }
                }
                true
            },
    ) {
        TopBar(s, onPause = { vm.pause() }, onEnd = { vm.finish(onFinished) })
        s.banner?.let {
            Banner(
                it,
                s.bannerAction,
                onDismiss = vm::dismissBanner,
                onStop = { vm.finish(onFinished) },
                onRefresh = { vm.switchTo(PracticeMode.REFRESH, onSwitch) },
            )
        }

        Box(Modifier.fillMaxWidth().weight(1f).padding(16.dp), contentAlignment = Alignment.Center) {
            when {
                s.paused -> PausedCard(s, onResume = vm::resume, onEnd = { vm.finish(onFinished) }, onAddNext = vm::addNextCharacter)
                s.phase == Phase.LOADING || s.phase == Phase.SAVING || s.phase == Phase.FINISHED -> CircularProgressIndicator()
                s.phase == Phase.READY -> ReadyCard(s, onStart = vm::start, onAddNext = vm::addNextCharacter)
                s.phase == Phase.INTRO -> IntroCard(s.introChar, returning = s.mode == PracticeMode.REFRESH)
                s.phase == Phase.REFRESH_DONE -> RefreshDoneCard(
                    s,
                    onLesson = { vm.switchTo(PracticeMode.KOCH, onSwitch) },
                    onFinish = { vm.finish(onFinished) },
                )
                s.rest != null -> RestCard(s.rest ?: 0)
                s.phase == Phase.FOCUS_INTRO -> FocusIntroCard(s, onSkip = vm::skipFocus)
                s.phase == Phase.FOCUS_DONE -> FocusDoneCard(s.focusResult)
                else -> AnswerArea(s, onReplay = { vm.replay(); runCatching { focus.requestFocus() } }, onSkip = vm::submitNow, onEdit = vm::editSlot, onSkipFocus = vm::skipFocus)
            }
        }

        MorseKeyboard(
            learned = s.learned,
            hardMode = s.hardMode,
            haptics = s.haptics,
            showBackspace = s.mode != PracticeMode.ICR,
            onKey = { ch, t -> vm.onKey(ch, t) },
            // Dimmed whenever key presses are not being used as answers.
            modifier = Modifier.padding(bottom = 8.dp).alpha(if (s.acceptingInput) 1f else 0.4f),
        )
    }

    if (s.phase == Phase.UNLOCK_OFFER && s.unlockChar != null && !s.paused) {
        AlertDialog(
            onDismissRequest = {},
            title = { Text("Ready for a new character") },
            text = {
                Text(
                    "You've been accurate and quick on everything so far. Next up is " +
                        "“${s.unlockChar}”. You'll hear it three times with its letter shown, then it joins your drills.",
                )
            },
            confirmButton = { Button(onClick = vm::acceptUnlock) { Text("Add ${s.unlockChar}") } },
            dismissButton = { TextButton(onClick = vm::declineUnlock) { Text("Not this session") } },
        )
    }
}

@Composable
private fun TopBar(s: PracticeUiState, onPause: () -> Unit, onEnd: () -> Unit) {
    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    when (s.mode) {
                        PracticeMode.KOCH -> "Koch lesson"
                        PracticeMode.ICR -> "ICR sprint"
                        PracticeMode.REFRESH -> "Refresher"
                    },
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    if (s.mode == PracticeMode.REFRESH) {
                        "${s.activeCount} of ${s.totalLearned} characters back · ${s.charWpm}/${s.effWpm} WPM"
                    } else {
                        "${s.charWpm}/${s.effWpm} WPM · " + when {
                            s.focusPair != null -> "focus on ${s.focusPair.first} and ${s.focusPair.second}"
                            s.mode == PracticeMode.KOCH ->
                                "${s.learned.size} characters · " + if (s.groupLength >= MAX_GROUP_LENGTH) "full groups" else "groups of ${s.groupLength}"
                            else -> "${s.learned.size} characters"
                        }
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            LouderToggle()
            OutlinedButton(onClick = onPause, enabled = s.canPause) { Text("Pause") }
            Spacer(Modifier.width(8.dp))
            OutlinedButton(onClick = onEnd) { Text("End") }
        }
        Spacer(Modifier.height(8.dp))
        val goalProgress = if (s.goalRemainingMs <= 0) 1f else (s.elapsedMs.toFloat() / s.goalRemainingMs).coerceIn(0f, 1f)
        LinearProgressIndicator(progress = { goalProgress }, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(4.dp))
        Row {
            Text(formatMs(s.elapsedMs), style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f))
            if (s.focusPair != null) {
                if (s.focusItems > 0) Text("${s.focusRight} of ${s.focusItems} right in this drill", style = MaterialTheme.typography.labelMedium)
            } else if (s.attempts > 0) {
                Text(
                    "${s.attempts} answered · recent accuracy ${(s.rollingAccuracy * 100).toInt()}%",
                    style = MaterialTheme.typography.labelMedium,
                )
            }
        }
    }
}

@Composable
private fun Banner(text: String, action: BannerAction, onDismiss: () -> Unit, onStop: () -> Unit, onRefresh: () -> Unit) {
    Card(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        Column(Modifier.padding(12.dp)) {
            Text(text, style = MaterialTheme.typography.bodyMedium)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onDismiss) { Text("Keep going") }
                when (action) {
                    BannerAction.FINISH -> TextButton(onClick = onStop) { Text("Finish") }
                    BannerAction.REFRESH -> TextButton(onClick = onRefresh) { Text("Start a refresher") }
                }
            }
        }
    }
}

@Composable
private fun PausedCard(s: PracticeUiState, onResume: () -> Unit, onEnd: () -> Unit, onAddNext: () -> Unit) {
    if (s.breather) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Take a breath", style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.height(8.dp))
            Text(
                (if (s.mode == PracticeMode.ICR) "${s.charsDone} characters" else "${s.groupsDone} groups") + " done · recent accuracy ${(s.rollingAccuracy * 100).toInt()}%",
                style = MaterialTheme.typography.bodyLarge,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "Relax your shoulders and hands. Carry on whenever you're ready; the clock is stopped.",
                style = MaterialTheme.typography.bodySmall,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(20.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(onClick = onResume) { Text("Continue") }
                OutlinedButton(onClick = onEnd) { Text("End session") }
            }
            AddNextButton(s, onAddNext)
        }
        return
    }
    val reason = s.pauseReason
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text("Paused", style = MaterialTheme.typography.headlineMedium)
        reason?.let {
            Spacer(Modifier.height(8.dp))
            Text(it, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
        }
        Spacer(Modifier.height(8.dp))
        Text(
            "Anything you hadn't answered yet isn't scored. Paused time doesn't count toward your practice time.",
            style = MaterialTheme.typography.bodySmall,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(20.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(onClick = onResume) { Text("Resume") }
            OutlinedButton(onClick = onEnd) { Text("End session") }
        }
        AddNextButton(s, onAddNext)
    }
}

@Composable
private fun ReadyCard(s: PracticeUiState, onStart: () -> Unit, onAddNext: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            when (s.mode) {
                PracticeMode.KOCH ->
                    "Listen to each group and type the characters as you hear them. Don't count dits and dahs; " +
                        "let each sound map straight to its letter. If you don't know one, skip it and move on." +
                        "\n\nGroups start short, one character at a time, and grow as you get them right." +
                        (s.warmupPair?.let { (a, b) ->
                            if (s.warmupChosen) "\n\nFirst, a short drill on $a and $b."
                            else "\n\nFirst, a short warm-up on $a and $b, which you've been mixing up lately."
                        } ?: "")
                PracticeMode.ICR ->
                    "One character at a time. Answer as fast as you can. Speed of recognition is what this drill trains."
                PracticeMode.REFRESH ->
                    "Back after a break? Let's warm up. You'll start with ${s.learned.joinToString(" and ")}, " +
                        "hearing each one with its letter shown. " +
                        (if (s.totalLearned > s.activeCount) {
                            "More come back, two at a time, as they click again, until all ${s.totalLearned} are back."
                        } else {
                            "Then short groups rebuild them until they click again."
                        }) +
                        "\n\nGroups are short and a little slower. Anything you miss is replayed and its pattern shown."
            },
            style = MaterialTheme.typography.bodyLarge,
        )
        if (s.resting.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            Text(
                "Resting: ${s.resting}. Tap it on Home to bring it back.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(24.dp))
        Button(onClick = onStart) { Text("Start") }
        AddNextButton(s, onAddNext)
    }
}

@Composable
private fun IntroCard(ch: Char?, returning: Boolean) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(if (returning) "Coming back" else "New character", style = MaterialTheme.typography.titleMedium)
        Text(ch?.toString() ?: "", fontSize = 96.sp, fontWeight = FontWeight.Bold)
        if (returning && ch != null) {
            // While relearning, the pattern helps reconnect sound and letter.
            MorsePattern(
                ch.toString(),
                unit = 8.dp,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                modifier = Modifier.padding(bottom = 12.dp),
            )
        }
        Text("Listen to its sound", style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun RefreshDoneCard(s: PracticeUiState, onLesson: () -> Unit, onFinish: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text("You're back", style = MaterialTheme.typography.headlineMedium, color = CorrectGreen)
        Spacer(Modifier.height(8.dp))
        Text(
            "All ${s.totalLearned} characters are back in play, at ${(s.rollingAccuracy * 100).toInt()}% recent accuracy.",
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            "Your lesson picks up where you left off, and it gives extra practice to anything that came back shaky.",
            style = MaterialTheme.typography.bodySmall,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(20.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(onClick = onLesson) { Text("Continue with a lesson") }
            OutlinedButton(onClick = onFinish) { Text("Finish") }
        }
    }
}

/**
 * One answer slot: an empty rounded box until filled. Boxes rather than dashes or
 * underscores, which look like dahs.
 */
@Composable
internal fun Slot(
    text: String,
    borderColor: Color,
    textColor: Color,
    emphasized: Boolean = false,
    width: Dp = 48.dp,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier
            .size(width = width, height = 60.dp)
            .border(if (emphasized) 3.dp else 2.dp, borderColor, RoundedCornerShape(10.dp)),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, fontSize = 34.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, color = textColor)
    }
}

@Composable
private fun AnswerArea(
    s: PracticeUiState,
    onReplay: () -> Unit,
    onSkip: () -> Unit,
    onEdit: (Int) -> Unit,
    onSkipFocus: () -> Unit,
) {
    val outline = MaterialTheme.colorScheme.outlineVariant
    val onSurface = MaterialTheme.colorScheme.onSurface
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        if (s.phase == Phase.FEEDBACK || s.phase == Phase.UNLOCK_OFFER) {
            Text(
                when {
                    s.reviewIndex != null -> "Listen: the correct sound"
                    s.feedback.all { it.correct } -> "Correct"
                    else -> "Not quite"
                },
                style = MaterialTheme.typography.titleMedium,
                color = if (s.feedback.all { it.correct }) CorrectGreen else onSurface,
            )
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                s.feedback.forEachIndexed { i, r ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        val color = if (r.correct) CorrectGreen else WrongRed
                        Slot(
                            r.expected.toString(),
                            borderColor = if (s.reviewIndex == i) MaterialTheme.colorScheme.primary else color,
                            textColor = color,
                            emphasized = s.reviewIndex == i,
                        )
                        Text(
                            if (r.correct) r.rtMs?.let { "${it.toInt()} ms" } ?: "✓" else r.answered?.let { a -> "you: $a" } ?: "no answer",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (r.correct) MaterialTheme.colorScheme.onSurfaceVariant else WrongRed,
                        )
                        if (!r.correct && s.showPatterns) {
                            // A quiet hint for when the sound itself isn't clicking yet.
                            MorsePattern(
                                r.expected.toString(),
                                unit = 4.dp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                                modifier = Modifier.padding(top = 4.dp),
                            )
                        }
                    }
                }
            }
            s.swap?.let { (x, y) -> SwapNote(x, y, s.swapShowing) }
            Spacer(Modifier.height(12.dp))
            Text(
                s.lengthNote ?: if (s.feedback.size == 1) "Next one in a moment" else "Next group in a moment",
                style = if (s.lengthNote != null) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.labelMedium,
                color = if (s.lengthNote?.startsWith("Nice") == true) CorrectGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        } else {
            s.lengthNote?.let {
                Text(it, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
                Spacer(Modifier.height(8.dp))
            }
            Text(
                when {
                    s.focusPair != null -> "${s.focusPair.first} or ${s.focusPair.second}?"
                    s.playing -> "♪ Listening…"
                    else -> "Your answer"
                },
                style = MaterialTheme.typography.titleMedium,
            )
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                repeat(s.promptLength) { i ->
                    val filled = i < s.typed.length
                    val current = if (s.editIndex != null) i == s.editIndex else i == s.typed.length
                    Slot(
                        s.typed.getOrNull(i)?.toString() ?: "",
                        borderColor = if (current) MaterialTheme.colorScheme.primary else outline,
                        textColor = if (i == s.editIndex) MaterialTheme.colorScheme.primary else onSurface,
                        emphasized = i == s.editIndex,
                        modifier = if (filled && s.promptLength > 1 && s.acceptingInput) Modifier.clickable { onEdit(i) } else Modifier,
                    )
                }
            }
            if (s.promptLength > 1) {
                Spacer(Modifier.height(6.dp))
                Text(
                    if (s.editIndex != null) "Press the right key, or tap the letter again to keep it" else "Tap a letter to change it",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.alpha(if (s.typed.isEmpty()) 0f else 1f),
                )
            }
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(onClick = onReplay, enabled = !s.playing) { Text("Replay") }
                OutlinedButton(onClick = onSkip) { Text("Skip") }
                if (s.focusPair != null) TextButton(onClick = onSkipFocus) { Text("Back to lesson") }
            }
        }
    }
}

fun formatMs(ms: Long): String {
    val total = ms / 1000
    return "%d:%02d".format(total / 60, total % 60)
}

/** A few seconds' automatic rest in an ICR sprint. */
@Composable
private fun RestCard(secondsLeft: Int) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text("Short rest", style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(8.dp))
        Text("$secondsLeft", fontSize = 48.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(8.dp))
        Text(
            "Relax your hands. Brief rests help a new skill settle.",
            style = MaterialTheme.typography.bodySmall,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Two characters that keep getting mixed up, heard side by side before a short drill. */
@Composable
private fun FocusIntroCard(s: PracticeUiState, onSkip: () -> Unit) {
    val pair = s.focusPair ?: return
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text("${pair.first} or ${pair.second}?", style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(8.dp))
        Text(
            when {
                s.attempts > 0 -> "You've mixed these two up a few times. That's very common. "
                s.warmupChosen -> ""
                else -> "A warm-up on two characters you've been mixing up lately. "
            } + "Listen to them side by side, then a short drill of just these two.",
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(20.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(32.dp)) {
            listOf(pair.first, pair.second).forEach { ch ->
                val on = s.focusShowing == ch
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.alpha(if (on || s.focusShowing == null) 1f else 0.3f),
                ) {
                    Text(
                        ch.toString(),
                        fontSize = 72.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    )
                    MorsePattern(ch.toString(), unit = 7.dp, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f))
                }
            }
        }
        Spacer(Modifier.height(20.dp))
        TextButton(onClick = onSkip) { Text("Skip, back to lesson") }
    }
}

/** Every [x] was typed as [y] and the other way round: the pattern was heard, the names swapped. */
@Composable
private fun SwapNote(x: Char, y: Char, showing: Char?) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(top = 16.dp)) {
        Text(
            "You heard the pattern right, but swapped $x and $y.",
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(32.dp)) {
            listOf(x, y).forEach { ch ->
                val on = showing == ch
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.alpha(if (on || showing == null) 1f else 0.3f),
                ) {
                    Text(
                        ch.toString(),
                        fontSize = 40.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    )
                    MorsePattern(ch.toString(), unit = 5.dp, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f))
                }
            }
        }
    }
}

@Composable
private fun FocusDoneCard(message: String?) {
    Text(
        message ?: "",
        style = MaterialTheme.typography.titleMedium,
        textAlign = TextAlign.Center,
        modifier = Modifier.padding(horizontal = 8.dp),
    )
}

/**
 * A quiet way to add the next character without waiting to be offered it, for when
 * you'd rather move on. It asks first, so a stray tap does nothing.
 */
@Composable
private fun AddNextButton(s: PracticeUiState, onAdd: () -> Unit) {
    val ch = s.nextChar ?: return
    if (s.mode != PracticeMode.KOCH) return
    var asking by remember { mutableStateOf(false) }
    Spacer(Modifier.height(16.dp))
    TextButton(onClick = { asking = true }) {
        Text("Add the next character ($ch)", style = MaterialTheme.typography.bodySmall)
    }
    if (asking) {
        AlertDialog(
            onDismissRequest = { asking = false },
            title = { Text("Add $ch now?") },
            text = {
                Text(
                    "Usually a new character joins once you're quick and accurate on the ones you have. " +
                        "You can add $ch early if you'd like to move on. You'll hear it three times with its " +
                        "letter shown, then it joins your groups.",
                )
            },
            confirmButton = {
                Button(onClick = {
                    asking = false
                    onAdd()
                }) { Text("Add $ch") }
            },
            dismissButton = { TextButton(onClick = { asking = false }) { Text("Not yet") } },
        )
    }
}
