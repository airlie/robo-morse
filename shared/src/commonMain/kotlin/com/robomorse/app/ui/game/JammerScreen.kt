package com.robomorse.app.ui.game

import com.robomorse.app.timeMs
import androidx.compose.ui.input.key.utf16CodePoint
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.Key
import com.robomorse.app.uptimeMs
import com.robomorse.app.ui.enterRuns
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.foundation.focusable
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.robomorse.app.ui.LouderToggle
import com.robomorse.app.ui.MorseKeyboard
import com.robomorse.app.ui.MorsePattern
import com.robomorse.core.MorseCode
import kotlin.math.PI
import kotlin.math.sin

// The app icon's colours.
private val Navy = Color(0xFF1F3A5F)
private val Cream = Color(0xFFF4EFE3)
private val Gold = Color(0xFFF2C14E)
private val Amber = Color(0xFFE0A526)
private val Steel = Color(0xFFC9D3DE)
private val JammerBody = Color(0xFF8E97A6)
private val JammerDark = Color(0xFF2B3340)
private val Red = Color(0xFFFF5A5F)

@Composable
fun JammerScreen(vm: JammerViewModel, onBack: () -> Unit) {
    val s by vm.state.collectAsStateWithLifecycle()
    fun leave() {
        vm.stop()
        onBack()
    }
    BackHandler { leave() }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { vm.pause() }

    val focus = remember { FocusRequester() }
    LaunchedEffect(s.phase) { runCatching { focus.requestFocus() } }

    Column(
        Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .focusRequester(focus)
            .focusable()
            .enterRuns { when (s.phase) { JammerPhase.READY, JammerPhase.OVER -> vm::start; JammerPhase.PAUSED -> vm::resume; else -> null } }
            .onPreviewKeyEvent { e ->
                // A hardware keyboard works too: type the character you heard.
                if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                val ch = e.utf16CodePoint.toChar().uppercaseChar()
                // Outside a round, and for Tab, Enter and space, keys go to the focused button.
                if (s.phase != JammerPhase.PLAYING || ch.code == 0 || ch.isWhitespace() || ch.isISOControl()) return@onPreviewKeyEvent false
                if (ch in s.chars) vm.key(ch)
                true
            },
    ) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Beat the Jammer", style = MaterialTheme.typography.titleMedium)
                Text(
                    if (s.phase == JammerPhase.PLAYING || s.phase == JammerPhase.PAUSED) {
                        "Jammer ${s.level} · ${s.hits} hits · best ${s.best}"
                    } else {
                        "Just for fun · best ${s.best} hits"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            LouderToggle()
            OutlinedButton(onClick = ::leave) { Text("Done") }
        }

        Battlefield(s, Modifier.fillMaxWidth().height(280.dp).padding(horizontal = 16.dp))

        Box(Modifier.fillMaxWidth().weight(1f).padding(16.dp), contentAlignment = Alignment.Center) {
            when (s.phase) {
                JammerPhase.LOADING -> {}
                JammerPhase.READY -> Intro(s, vm::start)
                JammerPhase.PAUSED -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Paused", style = MaterialTheme.typography.headlineSmall)
                    Spacer(Modifier.height(12.dp))
                    Button(onClick = vm::resume) { Text("Resume") }
                }
                JammerPhase.OVER -> GameOver(s, vm::start, ::leave)
                JammerPhase.PLAYING -> Status(s)
            }
        }

        MorseKeyboard(
            learned = s.chars,
            hardMode = false,
            haptics = s.haptics,
            showBackspace = false,
            onKey = { ch, _ -> vm.key(ch) },
            modifier = Modifier.padding(bottom = 8.dp).alpha(if (s.accepting) 1f else 0.4f),
        )
    }
}

@Composable
private fun Intro(s: JammerUiState, onStart: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            "The Jammer is flooding the band with noise. When it sends a character, tap it before its " +
                "charge fills, and your robot fires it straight back. Miss three and the Jammer wins.",
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            "Uses the ${s.chars.size} characters you've learned. Just for fun: it doesn't change your stats.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(16.dp))
        Button(onClick = onStart) { Text("Start") }
    }
}

@Composable
private fun GameOver(s: JammerUiState, onAgain: () -> Unit, onDone: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text("The Jammer got through", style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(8.dp))
        Text(
            "${s.hits} hits" + (if (s.beaten > 0) " · ${s.beaten} Jammer${if (s.beaten == 1) "" else "s"} off the air" else ""),
            style = MaterialTheme.typography.bodyLarge,
        )
        if (s.newBest) Text("A new best!", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(onClick = onAgain) { Text("Play again") }
            OutlinedButton(onClick = onDone) { Text("Done") }
        }
    }
}

@Composable
private fun Status(s: JammerUiState) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        val msg = s.message
        val ch = s.reveal
        when {
            msg != null -> Text(msg, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
            ch != null -> {
                Text(ch.toString(), fontSize = 64.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                MorsePattern(ch.toString(), 10.dp, MaterialTheme.colorScheme.primary)
                Spacer(Modifier.height(6.dp))
                Text(
                    if (s.shot == Shot.HERO) "Direct hit!" else "The Jammer hit you. That was $ch.",
                    style = MaterialTheme.typography.titleMedium,
                    color = if (s.shot == Shot.HERO) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                )
            }
            s.accepting || s.chargeStart > 0 -> Text("What was that?", style = MaterialTheme.typography.titleMedium)
            else -> Text("Listen…", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** The two robots, the Jammer's power and charge, your shields, and the shots between them. */
@Composable
private fun Battlefield(s: JammerUiState, modifier: Modifier) {
    val shot = remember { Animatable(1f) }
    LaunchedEffect(s.shotId) {
        if (s.shotId > 0) {
            shot.snapTo(0f)
            shot.animateTo(1f, tween(900, easing = LinearEasing))
        }
    }
    val charge = remember { Animatable(0f) }
    LaunchedEffect(s.chargeStart) {
        if (s.chargeStart > 0 && s.chargeMs > 0) {
            val elapsed = uptimeMs() - s.chargeStart
            charge.snapTo((elapsed.toFloat() / s.chargeMs).coerceIn(0f, 1f))
            charge.animateTo(1f, tween((s.chargeMs - elapsed).coerceAtLeast(0).toInt(), easing = LinearEasing))
        } else {
            charge.snapTo(0f)
        }
    }
    // Idle bob, so the robots look alive without much going on.
    val bob = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        while (true) {
            bob.animateTo(1f, tween(1600, easing = LinearEasing))
            bob.snapTo(0f)
        }
    }
    val pattern = s.reveal?.let { MorseCode.patternOf(it) } ?: ""

    Canvas(modifier.clip(RoundedCornerShape(16.dp))) {
        drawRect(Navy)
        // Faint static across the band.
        for (i in 0 until 7) {
            val y = size.height * (0.1f + 0.13f * i)
            drawLine(Color.White.copy(alpha = 0.05f), Offset(0f, y), Offset(size.width, y + 6f), strokeWidth = 2f)
        }
        val heroSize = size.minDimension * 0.36f
        val jamSize = size.minDimension * 0.5f
        val wave = sin(bob.value * 2 * PI).toFloat()
        val hero = Offset(size.width * 0.2f, size.height * 0.68f + wave * 3f)
        val jam = Offset(size.width * 0.72f, size.height * 0.48f - wave * 3f)
        val p = shot.value
        val impact = s.shot != Shot.NONE && p > 0.7f && p < 1f
        val shake = if (impact) sin(p * 60f) * 8f else 0f

        drawJammer(jam + Offset(if (s.shot == Shot.HERO) shake else 0f, 0f), jamSize, hit = impact && s.shot == Shot.HERO)
        drawHero(hero + Offset(if (s.shot == Shot.JAMMER) shake else 0f, 0f), heroSize, hit = impact && s.shot == Shot.JAMMER)

        // The Jammer's power, above it.
        val barW = jamSize * 0.9f
        val segW = barW / s.maxHp
        val barTop = jam.y - jamSize * 0.76f
        for (i in 0 until s.maxHp) {
            drawRoundRect(
                if (i < s.hp) Red else Color.White.copy(alpha = 0.15f),
                Offset(jam.x - barW / 2 + i * segW + 1f, barTop), Size(segW - 2f, 10f), CornerRadius(3f, 3f),
            )
        }
        // Its charge, below it: when this fills, it fires.
        if (charge.value > 0f) {
            val cTop = jam.y + jamSize * 0.5f
            drawRoundRect(Color.White.copy(alpha = 0.15f), Offset(jam.x - barW / 2, cTop), Size(barW, 8f), CornerRadius(4f, 4f))
            drawRoundRect(Red, Offset(jam.x - barW / 2, cTop), Size(barW * charge.value, 8f), CornerRadius(4f, 4f))
        }
        // Your shields, under your robot.
        for (i in 0 until 3) {
            val c = Offset(hero.x - 28f + i * 28f, hero.y + heroSize * 0.62f)
            if (i < s.shields) drawCircle(Gold, 9f, c) else drawCircle(Color.White.copy(alpha = 0.2f), 9f, c, style = Stroke(2f))
        }

        if (s.shot == Shot.HERO && p < 0.85f) {
            // Your robot fires the character's own dits and dahs.
            val from = hero + Offset(heroSize * 0.3f, -heroSize * 0.1f)
            val to = jam
            val unit = size.minDimension * 0.025f
            pattern.forEachIndexed { i, el ->
                val t = (p / 0.85f - i * 0.12f).coerceIn(0f, 1f)
                if (t <= 0f || t >= 1f) return@forEachIndexed
                val at = from + (to - from) * t
                if (el == '.') drawCircle(Gold, unit, at)
                else drawRoundRect(Gold, at - Offset(unit * 2f, unit), Size(unit * 4f, unit * 2f), CornerRadius(unit, unit))
            }
        }
        if (s.shot == Shot.JAMMER && p < 0.85f) {
            // The Jammer's bolt of static.
            val from = jam - Offset(jamSize * 0.3f, 0f)
            val to = hero
            val head = from + (to - from) * (p / 0.85f)
            val tail = from + (to - from) * ((p / 0.85f) - 0.25f).coerceAtLeast(0f)
            val path = Path().apply {
                moveTo(tail.x, tail.y)
                for (k in 1..6) {
                    val q = tail + (head - tail) * (k / 6f)
                    lineTo(q.x + if (k % 2 == 0) 10f else -10f, q.y + if (k % 2 == 0) -10f else 10f)
                }
            }
            drawPath(path, Red, style = Stroke(6f, cap = StrokeCap.Round))
        }
    }
}

/** Our hero: the app icon's robot (eyes two dits, mouth a dah). [size] is its width. */
private fun DrawScope.drawHero(center: Offset, size: Float, hit: Boolean) {
    // Drawn in the icon's own coordinates, where the robot spans x 26..82, y 21..80.
    val k = size / 56f
    fun pt(x: Float, y: Float) = Offset(center.x + (x - 54f) * k, center.y + (y - 53f) * k)
    drawRect(Cream, pt(52.5f, 28f), Size(3f * k, 12f * k))
    drawCircle(Gold, 5f * k, pt(54f, 26f))
    drawRoundRect(Steel, pt(26f, 52f), Size(4f * k, 16f * k), CornerRadius(2f * k, 2f * k))
    drawRoundRect(Steel, pt(78f, 52f), Size(4f * k, 16f * k), CornerRadius(2f * k, 2f * k))
    drawRoundRect(if (hit) Red else Cream, pt(30f, 40f), Size(48f * k, 40f * k), CornerRadius(10f * k, 10f * k))
    drawCircle(Navy, 4.5f * k, pt(45f, 55f))
    drawCircle(Navy, 4.5f * k, pt(63f, 55f))
    drawRoundRect(Amber, pt(41.5f, 66f), Size(25f * k, 6f * k), CornerRadius(3f * k, 3f * k))
}

/** The Jammer: bigger, boxier, with angry dah eyes, twin antennas and a mouth full of static. */
private fun DrawScope.drawJammer(center: Offset, size: Float, hit: Boolean) {
    val k = size / 60f
    fun pt(x: Float, y: Float) = Offset(center.x + (x - 54f) * k, center.y + (y - 56f) * k)
    // antennas
    drawLine(JammerBody, pt(38f, 36f), pt(32f, 22f), strokeWidth = 3f * k)
    drawLine(JammerBody, pt(70f, 36f), pt(76f, 22f), strokeWidth = 3f * k)
    drawCircle(Red, 4f * k, pt(32f, 21f))
    drawCircle(Red, 4f * k, pt(76f, 21f))
    // bolts on the sides
    drawRect(JammerDark, pt(20f, 50f), Size(5f * k, 14f * k))
    drawRect(JammerDark, pt(83f, 50f), Size(5f * k, 14f * k))
    // head
    drawRoundRect(if (hit) Cream else JammerBody, pt(24f, 34f), Size(60f * k, 46f * k), CornerRadius(4f * k, 4f * k))
    drawRoundRect(JammerDark, pt(30f, 44f), Size(48f * k, 16f * k), CornerRadius(3f * k, 3f * k))
    // angry eyes: two slanted dahs
    drawLine(Red, pt(35f, 49f), pt(47f, 54f), strokeWidth = 4f * k, cap = StrokeCap.Round)
    drawLine(Red, pt(73f, 49f), pt(61f, 54f), strokeWidth = 4f * k, cap = StrokeCap.Round)
    // mouth: a zigzag of static
    val m = Path().apply {
        moveTo(pt(36f, 70f).x, pt(36f, 70f).y)
        for (i in 1..8) {
            val q = pt(36f + i * 4.5f, if (i % 2 == 1) 66f else 72f)
            lineTo(q.x, q.y)
        }
    }
    drawPath(m, JammerDark, style = Stroke(2.5f * k, cap = StrokeCap.Round))
}
