package com.robomorse.app

import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.robomorse.app.data.Settings
import com.robomorse.app.ui.copy.CopyScreen
import com.robomorse.app.ui.copy.CopyViewModel
import com.robomorse.app.ui.headcopy.HeadCopyScreen
import com.robomorse.app.ui.headcopy.HeadCopyViewModel
import com.robomorse.app.ui.ladder.LadderScreen
import com.robomorse.app.ui.ladder.LadderViewModel
import com.robomorse.app.ui.onair.OnAirScreen
import com.robomorse.app.ui.onair.OnAirViewModel
import com.robomorse.app.ui.voice.VoiceScreen
import com.robomorse.app.ui.listen.ListenScreen
import com.robomorse.app.ui.game.JammerScreen
import com.robomorse.app.ui.game.JammerViewModel
import com.robomorse.app.ui.voice.VoiceViewModel
import com.robomorse.app.ui.RoboMorseTheme
import com.robomorse.app.ui.home.HomeScreen
import com.robomorse.app.ui.home.HomeViewModel
import com.robomorse.app.ui.onboarding.OnboardingScreen
import com.robomorse.app.ui.practice.PracticeScreen
import com.robomorse.app.ui.practice.PracticeViewModel
import com.robomorse.app.ui.settings.SettingsScreen
import com.robomorse.app.ui.stats.CharacterDetailScreen
import com.robomorse.app.ui.stats.StatsScreen
import com.robomorse.app.ui.stats.StatsViewModel
import com.robomorse.app.ui.summary.SummaryScreen
import com.robomorse.core.PracticeMode
import com.robomorse.app.ui.send.SendMode
import com.robomorse.app.ui.send.SendScreen
import com.robomorse.app.ui.send.SendViewModel

class MainActivity : ComponentActivity() {
    /**
     * Escape on a hardware keyboard goes back, unless the screen used it already (lessons
     * and drills use it to pause and resume, and they take the key-down before this sees it).
     */
    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (keyCode == KeyEvent.KEYCODE_ESCAPE && event.repeatCount == 0) {
            onBackPressedDispatcher.onBackPressed()
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as RoboMorseApp).container
        setContent {
            RoboMorseTheme {
                Surface(Modifier.fillMaxSize()) { AppNav(container) }
            }
        }
    }
}

@Composable
private fun AppNav(c: AppContainer) {
    // Wait for the first real settings value so we know whether to onboard.
    val initial by produceState<Settings?>(null) { value = c.settings.current() }
    val start = initial ?: run { Box(Modifier.fillMaxSize()); return }
    val nav = rememberNavController()
    val scope = rememberCoroutineScope()
    val settings by c.settings.settings.collectAsStateWithLifecycle(initialValue = start)

    NavHost(nav, startDestination = if (start.onboarded) "home" else "onboarding") {
        composable("onboarding") {
            OnboardingScreen(c) { nav.navigate("home") { popUpTo("onboarding") { inclusive = true } } }
        }
        composable("home") {
            HomeScreen(
                vm = viewModel { HomeViewModel(c) },
                onPractice = { nav.navigate("practice/KOCH") },
                onIcr = { nav.navigate("practice/ICR") },
                onRefresher = { nav.navigate("practice/REFRESH") },
                onCopy = { nav.navigate("copy") },
                onHeadCopy = { nav.navigate("headcopy") },
                onLadder = { nav.navigate("ladder") },
                onOnAir = { nav.navigate("onair") },
                onVoice = { nav.navigate("voice") },
                onListen = { nav.navigate("listen") },
                onGame = { nav.navigate("game") },
                onFreeSend = { nav.navigate("send/FREE") },
                onEcho = { nav.navigate("send/ECHO") },
                onStats = { nav.navigate("stats") },
                onSettings = { nav.navigate("settings") },
                onCharacter = { ch -> nav.navigate("char/${ch.code}") },
            )
        }
        composable(
            "practice/{mode}?pair={pair}",
            arguments = listOf(
                navArgument("mode") { type = NavType.StringType },
                navArgument("pair") { type = NavType.StringType; nullable = true; defaultValue = null },
            ),
        ) { entry ->
            val mode = PracticeMode.valueOf(entry.arguments?.getString("mode") ?: "KOCH")
            // A pair picked in Stats ("KM") is drilled before the lesson.
            val pair = entry.arguments?.getString("pair")?.takeIf { it.length == 2 }?.let { it[0] to it[1] }
            PracticeScreen(
                viewModel { PracticeViewModel(c, mode, pair) },
                onSwitch = { next -> nav.navigate("practice/${next.name}") { popUpTo("home") } },
            ) { hasSummary ->
                if (hasSummary) {
                    nav.navigate("summary") { popUpTo("home") }
                } else {
                    nav.popBackStack()
                }
            }
        }
        composable("summary") {
            val result = c.lastResult
            SummaryScreen(
                result = result,
                settings = settings,
                onDone = { nav.popBackStack("home", inclusive = false) },
                onAgain = {
                    val mode = result?.mode ?: PracticeMode.KOCH
                    nav.navigate("practice/${mode.name}") { popUpTo("home") }
                },
            )
        }
        composable("copy") { CopyScreen(viewModel { CopyViewModel(c) }, onBack = { nav.popBackStack() }) }
        composable("headcopy") { HeadCopyScreen(viewModel { HeadCopyViewModel(c) }, onBack = { nav.popBackStack() }) }
        composable("ladder") { LadderScreen(viewModel { LadderViewModel(c) }, onBack = { nav.popBackStack() }) }
        composable("onair") { OnAirScreen(viewModel { OnAirViewModel(c) }, onBack = { nav.popBackStack() }) }
        composable("voice") { VoiceScreen(viewModel { VoiceViewModel(c) }, onBack = { nav.popBackStack() }) }
        composable("listen") { ListenScreen(c, onBack = { nav.popBackStack() }) }
        composable("game") { JammerScreen(viewModel { JammerViewModel(c) }, onBack = { nav.popBackStack() }) }
        composable("stats") {
            StatsScreen(
                viewModel { StatsViewModel(c) },
                onBack = { nav.popBackStack() },
                onPracticePair = { a, b -> nav.navigate("practice/KOCH?pair=$a$b") },
            ) { ch -> nav.navigate("char/${ch.code}") }
        }
        composable("char/{ch}") { entry ->
            val ch = entry.arguments?.getString("ch")?.toIntOrNull()?.toChar() ?: 'K'
            val learned = ch in com.robomorse.core.Curriculum.learned(settings.kochOrder, settings.learnedCount)
            CharacterDetailScreen(
                viewModel { StatsViewModel(c) }, ch, onBack = { nav.popBackStack() },
                resting = if (learned) ch in settings.restingChars else null,
                onRest = { rest ->
                    scope.launch {
                        c.settings.update { s ->
                            val set = s.restingChars.toSet().let { if (rest) it + ch else it - ch }
                            s.copy(restingChars = set.sorted().joinToString(""))
                        }
                    }
                },
            )
        }
        composable("settings") { SettingsScreen(c, onBack = { nav.popBackStack() }) }
        composable("send/{mode}", arguments = listOf(navArgument("mode") { type = NavType.StringType })) { entry ->
            val mode = SendMode.valueOf(entry.arguments?.getString("mode") ?: "FREE")
            SendScreen(viewModel { SendViewModel(c, mode, c.sidetone) }, c.sidetone, onBack = { nav.popBackStack() })
        }
    }
}
