package com.robomorse.app.ui.listen

import com.robomorse.app.ui.LouderToggle
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.robomorse.app.AppContainer
import com.robomorse.app.data.Settings
import com.robomorse.app.listen.listenKindSet
import com.robomorse.core.ListenKind
import com.robomorse.app.ui.MorsePattern
import kotlinx.coroutines.launch

/**
 * Listen along: hands-free, a character plays and its name is said. It keeps going with
 * the phone locked; leaving the screen with Back stops it.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ListenScreen(c: AppContainer, onBack: () -> Unit) {
    val s by c.listen.state.collectAsStateWithLifecycle()
    val settings by c.settings.settings.collectAsStateWithLifecycle(initialValue = Settings())
    val scope = rememberCoroutineScope()
    fun leave() {
        c.listen.stop()
        onBack()
    }
    BackHandler { leave() }
    fun update(f: (Settings) -> Settings) = scope.launch { c.settings.update(f) }

    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Listen along", style = MaterialTheme.typography.titleMedium)
                Text(
                    if (s.items > 0) "${s.items} played" else "Hands-free, for when you're busy",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            LouderToggle()
            OutlinedButton(onClick = ::leave) { Text("Done") }
        }
        Spacer(Modifier.height(8.dp))
        val kinds = settings.listenKindSet
        Label("Play")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ListenKind.entries.forEach { k ->
                FilterChip(
                    selected = k in kinds,
                    onClick = {
                        val now = if (k in kinds) kinds - k else kinds + k
                        if (now.isNotEmpty()) update { it.copy(listenKinds = now.joinToString(",") { x -> x.name }) }
                    },
                    label = { Text(k.label) },
                )
            }
        }
        if (ListenKind.CHARACTERS in kinds) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(1 to "One at a time", 2 to "Two", 3 to "Three").forEach { (n, label) ->
                    FilterChip(
                        selected = settings.listenSize == n,
                        onClick = { update { it.copy(listenSize = n) } },
                        label = { Text(label) },
                    )
                }
            }
        }
        Label("Order")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(0 to "Sound, then name", 1 to "Name, then sound", 2 to "Sound only").forEach { (n, label) ->
                FilterChip(
                    selected = settings.listenOrder == n,
                    onClick = { update { it.copy(listenOrder = n) } },
                    label = { Text(label) },
                )
            }
        }
        Text(
            when (settings.listenOrder) {
                1 -> "You hear the name first, then the sound twice. Good for getting to know something new; " +
                    "switch to sound first once it's familiar."
                2 -> "Nothing is said: name it in your head, then the answer shows on screen."
                else -> "After each sound there's a pause: name it in your head before you hear the answer. " +
                    "That little test is what makes it stick."
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                val text = s.text
                s.lead?.let {
                    Text(it, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(16.dp))
                }
                when {
                    s.problem != null -> Text(s.problem!!, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
                    !s.running -> Text(
                        "Characters come from the ones you've learned, the weaker ones more often; words and codes " +
                            "use the whole alphabet. " +
                            if (c.platform.isWeb) "It keeps going in the background while this tab stays open." +
                                " (The Android app also keeps going with the phone locked.)"
                            else "Lock the phone or switch apps and it keeps going; stop it from the notification.",
                        style = MaterialTheme.typography.bodyLarge,
                        textAlign = TextAlign.Center,
                    )
                    text == null -> Text("♪", fontSize = 64.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    !s.revealed -> Text("?", fontSize = 96.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    else -> {
                        Text(
                            text,
                            fontSize = when {
                                text.length <= 3 -> 96.sp
                                text.length <= 8 -> 56.sp
                                else -> 32.sp // a joke's punchline
                            },
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            textAlign = TextAlign.Center,
                        )
                        s.meaning?.let {
                            Text(it, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
                        }
                        // The dits and dahs of a whole punchline would be too long to read.
                        if (!text.startsWith("<") && text.length <= 8) {
                            Spacer(Modifier.height(12.dp))
                            MorsePattern(text, if (text.length <= 3) 12.dp else 5.dp, MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
        }

        if (s.running) {
            OutlinedButton(onClick = { c.listen.stop() }, modifier = Modifier.fillMaxWidth()) { Text("Stop") }
        } else {
            Button(onClick = { c.listen.start() }, modifier = Modifier.fillMaxWidth()) { Text("Start") }
        }
    }
}

@Composable
private fun Label(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 8.dp),
    )
}
