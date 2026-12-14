package com.robomorse.app.ui.listen

import androidx.activity.compose.BackHandler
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
import com.robomorse.app.ui.MorsePattern
import kotlinx.coroutines.launch

/**
 * Listen along: hands-free, a character plays and its name is said. It keeps going with
 * the phone locked; leaving the screen with Back stops it.
 */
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
            OutlinedButton(onClick = ::leave) { Text("Done") }
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = settings.listenSoundFirst,
                onClick = { update { it.copy(listenSoundFirst = true) } },
                label = { Text("Sound, then name") },
            )
            FilterChip(
                selected = !settings.listenSoundFirst,
                onClick = { update { it.copy(listenSoundFirst = false) } },
                label = { Text("Name, then sound") },
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(1 to "One at a time", 2 to "Two at a time").forEach { (n, label) ->
                FilterChip(
                    selected = settings.listenSize == n,
                    onClick = { update { it.copy(listenSize = n) } },
                    label = { Text(label) },
                )
            }
        }
        Text(
            if (settings.listenSoundFirst) {
                "After each sound there's a pause: name it in your head before you hear the answer. " +
                    "That little test is what makes it stick."
            } else {
                "You hear the name first, then the sound twice. Good for getting to know a new character; " +
                    "switch to sound first once they're familiar."
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                val text = s.text
                when {
                    s.problem != null -> Text(s.problem!!, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
                    !s.running -> Text(
                        "Your learned characters play one after another, the weaker ones more often. " +
                            "Lock the phone or switch apps and it keeps going; stop it from the notification.",
                        style = MaterialTheme.typography.bodyLarge,
                        textAlign = TextAlign.Center,
                    )
                    text == null -> Text("♪", fontSize = 64.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    !s.revealed -> Text("?", fontSize = 96.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    else -> {
                        Text(text, fontSize = 96.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                        Spacer(Modifier.height(12.dp))
                        MorsePattern(text, 12.dp, MaterialTheme.colorScheme.primary)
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
