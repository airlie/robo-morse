package com.robomorse.app.ui.settings

import com.robomorse.core.fixed
import com.robomorse.app.data.toLocalDate
import com.robomorse.app.ui.focusOutline
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.robomorse.app.AppContainer
import com.robomorse.app.data.Repository
import com.robomorse.app.data.Settings
import com.robomorse.app.AppPermission
import com.robomorse.app.data.exportFileName
import com.robomorse.app.rememberPermission
import com.robomorse.app.rememberTextFilePicker
import com.robomorse.app.update.Updates
import com.robomorse.core.MorseTiming
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(c: AppContainer, onBack: () -> Unit) {
    val s by c.settings.settings.collectAsStateWithLifecycle(initialValue = Settings())
    val scope = rememberCoroutineScope()
    var confirmReset by remember { mutableStateOf(false) }
    // Restoring a backup: the file's text and what it holds, then a confirmation.
    var restoreText by remember { mutableStateOf<String?>(null) }
    var restoreInfo by remember { mutableStateOf<Repository.BackupInfo?>(null) }
    var restoreMessage by remember { mutableStateOf<String?>(null) }
    val version = c.platform.appVersion
    val web = c.platform.isWeb
    val openFile = rememberTextFilePicker { text ->
        if (text == null) {
            restoreMessage = "That file couldn't be opened."
        } else {
            restoreText = text
            restoreInfo = c.repository.inspectBackup(text)
        }
    }
    fun update(f: (Settings) -> Settings) = scope.launch { c.settings.update(f) }
    fun reschedule(next: Settings) = c.platform.reminders?.schedule(next.reminderEnabled, next.reminderHour, next.reminderMinute)

    val permission = rememberPermission(AppPermission.NOTIFICATIONS) { granted ->
        scope.launch {
            c.settings.update { it.copy(reminderEnabled = granted) }
            reschedule(c.settings.current())
        }
    }

    Column(
        Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Settings", style = MaterialTheme.typography.headlineMedium)
                Text(
                    "Robo Morse $version",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            TextButton(onClick = onBack) { Text("Back") }
        }

        Section("Sound")
        SliderRow("Character speed", "${s.charWpm} WPM", s.charWpm.toFloat(), 15f..35f, 19) { v ->
            update { it.copy(charWpm = v.toInt(), effWpm = minOf(it.effWpm, v.toInt())) }
        }
        Text(
            "Characters stay fast so you learn their sound, not the dits and dahs. 20 WPM or more is recommended.",
            style = MaterialTheme.typography.bodySmall,
        )
        SliderRow("Effective speed", "${s.effWpm} WPM", s.effWpm.toFloat(), 5f..s.charWpm.toFloat(), (s.charWpm - 6).coerceAtLeast(0)) { v ->
            update { it.copy(effWpm = v.toInt()) }
        }
        Text("Adjusted automatically as you improve. Extra space goes between characters.", style = MaterialTheme.typography.bodySmall)
        SliderRow("Pitch", "${s.pitchHz} Hz", s.pitchHz.toFloat(), 400f..1000f, 11) { v ->
            update { it.copy(pitchHz = (v / 50).toInt() * 50) }
        }
        SliderRow("Volume", "${(s.volume * 100).toInt()}%", s.volume, 0.1f..1f, 0) { v -> update { it.copy(volume = v) } }
        OutlinedButton(onClick = {
            scope.launch { c.player.play("PARIS", MorseTiming(s.charWpm.toDouble(), s.effWpm.toDouble()), s.pitchHz, s.volume) }
        }) { Text("Test sound") }
        ToggleRow("Louder tone for noisy places", s.louderTone) { on -> update { it.copy(louderTone = on) } }
        Text(
            "Rounds the tone towards a buzz, which phone speakers play much louder. " +
                "A higher pitch (700 to 800 Hz) also carries better than 600 Hz.",
            style = MaterialTheme.typography.bodySmall,
        )

        HorizontalDivider()
        Section(if (c.platform.reminders != null) "Goals and reminders" else "Goals")
        SliderRow("Daily goal", "${s.dailyGoalMinutes} min", s.dailyGoalMinutes.toFloat(), 5f..40f, 6) { v ->
            update { it.copy(dailyGoalMinutes = v.toInt()) }
        }
        SliderRow("Weekly goal", "${s.weeklyGoalDays} days", s.weeklyGoalDays.toFloat(), 1f..7f, 5) { v ->
            update { it.copy(weeklyGoalDays = v.toInt()) }
        }
        val reminders = c.platform.reminders
        if (reminders != null) ToggleRow("Daily reminder", s.reminderEnabled) { on ->
            if (on && !reminders.canNotify()) {
                permission.request()
            } else {
                scope.launch {
                    c.settings.update { it.copy(reminderEnabled = on) }
                    reschedule(c.settings.current())
                }
            }
        }
        if (reminders != null && s.reminderEnabled) {
            SliderRow(
                "Reminder time", "${s.reminderHour.toString().padStart(2, '0')}:${s.reminderMinute.toString().padStart(2, '0')}",
                (s.reminderHour * 4 + s.reminderMinute / 15).toFloat(), 0f..95f, 94,
            ) { v ->
                scope.launch {
                    c.settings.update { it.copy(reminderHour = v.toInt() / 4, reminderMinute = (v.toInt() % 4) * 15) }
                    reschedule(c.settings.current())
                }
            }
        }
        var plan by remember(s.practicePlan) { mutableStateOf(s.practicePlan) }
        OutlinedTextField(
            value = plan,
            onValueChange = { plan = it; update { cur -> cur.copy(practicePlan = it) } },
            label = { Text("My plan: when and where I'll practice") },
            modifier = Modifier.fillMaxWidth(),
        )
        var myCall by remember(s.myCall) { mutableStateOf(s.myCall) }
        OutlinedTextField(
            value = myCall,
            onValueChange = { v ->
                val clean = v.uppercase().filter { it.isLetterOrDigit() || it == '/' }.take(12)
                myCall = clean
                update { cur -> cur.copy(myCall = clean) }
            },
            label = { Text("Your callsign (for on-air practice)") },
            supportingText = { Text("Leave blank and one is made up each time.") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )

        HorizontalDivider()
        Section("Pacing")
        ToggleRow("Space letters to match your typing", s.pacedGroups) { on -> update { it.copy(pacedGroups = on) } }
        Text(
            "In lesson groups, waits about as long between letters as you need to type one, so you " +
                "don't fall behind. The space shrinks back to normal as you get quicker. " +
                if (s.kochPaceMs > 0) "Now about ${(s.kochPaceMs / 1000.0).fixed(1)} s." else "",
            style = MaterialTheme.typography.bodySmall,
        )
        SliderRow(
            "Pause between groups", "${(s.groupGapMs / 1000.0).fixed(1)} s",
            s.groupGapMs / 1000f, 0.5f..4f, 6,
        ) { v -> update { it.copy(groupGapMs = (v * 2).roundToInt() * 500) } }
        SliderRow(
            "Breather", if (s.breatherEvery == 0) "Off" else "about every ${s.breatherEvery * 4} characters",
            s.breatherEvery.toFloat(), 0f..20f, 3,
        ) { v -> update { it.copy(breatherEvery = (v / 5).roundToInt() * 5) } }
        Text("Replay missed characters", style = MaterialTheme.typography.bodyLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("NEW" to "Newest only", "ALWAYS" to "Always", "NEVER" to "Never").forEach { (key, label) ->
                FilterChip(
                    selected = s.replayMissed == key,
                    onClick = { update { it.copy(replayMissed = key) } },
                    label = { Text(label) },
                )
            }
        }
        Text(
            "Hearing the right sound helps most with a character you've just been introduced to.",
            style = MaterialTheme.typography.bodySmall,
        )

        HorizontalDivider()
        Section("Answering")
        ToggleRow("Hard mode (every key active)", s.hardMode) { on -> update { it.copy(hardMode = on) } }
        if (!web) ToggleRow("Key vibration", s.haptics) { on -> update { it.copy(haptics = on) } }
        ToggleRow("Show the pattern of missed characters", s.showPatternOnMiss) { on -> update { it.copy(showPatternOnMiss = on) } }
        ToggleRow("Right/wrong sounds in lessons and ICR", s.answerSounds) { on -> update { it.copy(answerSounds = on) } }

        HorizontalDivider()
        c.updates?.let { updates ->
            Section("Updates")
            UpdateSection(updates, s.updateCheck, s.latestVersion) { on -> update { it.copy(updateCheck = on) } }
            HorizontalDivider()
        }
        Section("About")
        AboutSection(web)

        HorizontalDivider()
        Section("Progress")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = {
                scope.launch { c.platform.shareData(c.repository.exportJson(version), exportFileName()) }
            }) { Text(if (web) "Back up" else "Back up or share") }
            OutlinedButton(onClick = openFile) {
                Text("Restore")
            }
        }
        Text(
            if (web) {
                "Back up saves all your progress and settings (except your callsign) to a file in your downloads. " +
                    "Restore loads such a file, from this browser, another one, or the Android app. Progress is kept in " +
                    "this browser only, so back up now and then: clearing the browser's site data deletes it."
            } else {
                "Back up or share saves all your progress and settings (except your callsign) to a file and opens the share " +
                    "menu: save it to Drive or email it to yourself, or send it to the developer to help tune the app. " +
                    "Nothing is sent unless you choose where. Restore loads such a file, for example on a new phone."
            },
            style = MaterialTheme.typography.bodySmall,
        )
        restoreMessage?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary) }
        Button(onClick = { confirmReset = true }) { Text("Reset all progress") }
    }

    restoreInfo?.let { info ->
        val text = restoreText
        AlertDialog(
            onDismissRequest = { restoreInfo = null; restoreText = null },
            title = { Text(if (info.error != null) "Can't restore" else "Restore this file?") },
            text = {
                Text(
                    info.error ?: buildString {
                        append("${info.sessions} sessions and ${info.answers} answers")
                        info.learnedCount?.let { append(", $it characters learned") }
                        info.exportedAt?.let {
                            append(", saved ")
                            append(it.toLocalDate())
                        }
                        info.appVersion?.let { append(" by version $it") }
                        append(".\n\nThis replaces all progress and settings here, except your callsign. It can't be undone.")
                    },
                )
            },
            confirmButton = {
                if (info.error == null && text != null) {
                    TextButton(onClick = {
                        restoreInfo = null
                        restoreText = null
                        scope.launch {
                            restoreMessage = runCatching {
                                c.repository.importJson(text)
                                reschedule(c.settings.current())
                                "Restored: ${info.sessions} sessions and ${info.answers} answers."
                            }.getOrElse { "Restore failed, so nothing was changed. The file may be damaged." }
                        }
                    }) { Text("Replace everything") }
                } else {
                    TextButton(onClick = { restoreInfo = null; restoreText = null }) { Text("OK") }
                }
            },
            dismissButton = {
                if (info.error == null) TextButton(onClick = { restoreInfo = null; restoreText = null }) { Text("Cancel") }
            },
        )
    }

    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            title = { Text("Reset all progress?") },
            text = { Text("This permanently deletes every session, statistic and learned character. It cannot be undone.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmReset = false
                    scope.launch { c.repository.resetProgress() }
                }) { Text("Delete everything") }
            },
            dismissButton = { TextButton(onClick = { confirmReset = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun Section(title: String) = Text(title, style = MaterialTheme.typography.titleMedium)

@Composable
fun SliderRow(
    label: String,
    value: String,
    current: Float,
    range: ClosedFloatingPointRange<Float>,
    steps: Int,
    onChange: (Float) -> Unit,
) {
    // The setting is saved when the finger lifts, not on every movement.
    val state = remember(current, range, steps) { SliderState(current.coerceIn(range), steps, range) }
    Column {
        Row {
            Text(label, Modifier.weight(1f))
            Text(value)
        }
        Slider(
            state = state,
            onValueChange = { state.value = it },
            onValueChangeFinished = { onChange(state.value) },
            modifier = Modifier.focusOutline(),
        )
    }
}

@Composable
fun ToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun UpdateSection(updates: Updates, auto: Boolean, latest: String, onAuto: (Boolean) -> Unit) {
    val scope = rememberCoroutineScope()
    val uri = androidx.compose.ui.platform.LocalUriHandler.current
    var checking by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<String?>(null) }
    ToggleRow("Check for new versions", auto, onAuto)
    Text(
        "Once a day, asks GitHub for the latest release and shows it on Home if it's newer. Nothing about you or " +
            "your practice is sent. Turn it off and check yourself whenever you like.",
        style = MaterialTheme.typography.bodySmall,
    )
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        OutlinedButton(enabled = !checking, onClick = {
            checking = true
            result = null
            scope.launch {
                result = runCatching { updates.check() }.fold(
                    onSuccess = { r -> if (r != null) "Version ${r.version} is available." else "You have the latest version." },
                    onFailure = { "Couldn't reach GitHub. Check your connection, or open the release page." },
                )
                checking = false
            }
        }) { Text(if (checking) "Checking…" else "Check now") }
        TextButton(onClick = { uri.openUri(com.robomorse.app.update.Updates.RELEASES_PAGE) }) { Text("Release page") }
    }
    result?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary) }
    if (result == null && latest.isNotEmpty() && Updates.isNewer(latest, updates.installed)) {
        Text("Version $latest is available.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
    }
}

/**
 * Where the app comes from. The web app also points to the Android app, which can keep
 * Listen along going with the screen locked and send daily reminders.
 */
@Composable
fun AboutSection(web: Boolean) {
    val uri = androidx.compose.ui.platform.LocalUriHandler.current
    Text(
        if (web) {
            "Robo Morse is free and open source. It's also an Android app, with the same lessons plus daily " +
                "reminders and Listen along that keeps going with the screen locked: download it from the GitHub " +
                "releases page and open the file on your phone to install it."
        } else {
            "Robo Morse is free and open source. There's also a web version that runs in any modern browser, " +
                "linked from the GitHub page."
        },
        style = MaterialTheme.typography.bodySmall,
    )
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        TextButton(onClick = { uri.openUri(com.robomorse.app.PROJECT_PAGE) }) { Text("GitHub page") }
        if (web) TextButton(onClick = { uri.openUri(Updates.RELEASES_PAGE) }) { Text("Get the Android app") }
    }
}
