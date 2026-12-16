package com.robomorse.app.ui

import android.widget.Toast
import androidx.compose.material3.FilledIconToggleButton
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import com.robomorse.app.R
import com.robomorse.app.RoboMorseApp
import com.robomorse.app.data.Settings
import kotlinx.coroutines.launch
import androidx.lifecycle.compose.collectAsStateWithLifecycle

/**
 * The "louder tone for noisy places" setting, as a button on session screens, so it can
 * be switched on mid-session when the room gets noisy. It takes effect from the next sound.
 */
@Composable
fun LouderToggle() {
    val context = LocalContext.current
    val settings = (context.applicationContext as RoboMorseApp).container.settings
    val s by settings.settings.collectAsStateWithLifecycle(initialValue = Settings())
    val scope = rememberCoroutineScope()
    FilledIconToggleButton(
        checked = s.louderTone,
        onCheckedChange = { on ->
            scope.launch { settings.update { it.copy(louderTone = on) } }
            Toast.makeText(context, if (on) "Louder tone on" else "Louder tone off", Toast.LENGTH_SHORT).show()
        },
        // Kept out of keyboard focus, so a hardware keyboard's space or Enter can't flip it by accident.
        modifier = Modifier.focusProperties { canFocus = false },
    ) {
        Icon(painterResource(R.drawable.ic_volume_up), contentDescription = "Louder tone")
    }
}
