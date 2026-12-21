@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class, kotlin.js.ExperimentalWasmJsInterop::class)
package tc.app

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.window.ComposeViewport
import kotlinx.browser.document
import tc.engine.i18n.Tr
import tc.engine.play.GameDriver
import tc.engine.play.net.SoloSetup
import tc.engine.play.net.WebMatch
import tc.engine.play.net.readText
import tc.engine.platform.resourceReader
import tc.engine.roster.Rosters

/*
 * APP-118: the web page. The engine plays in a Web Worker (APP-117's WebMatch); this page shows the same match screen as the Android app. It opens the
 * menu, or goes on with the match the browser kept.
 */

/** The site's folders: the Worker's script and the engine's data files. */
private const val WORKER = "webhost/trench-crusade-sim-engine-webhost.mjs"
private const val RESOURCES = "resources/"

fun main() {
    // The engine's data files, read from the site as the engine asks for them (BUILD-22: before anything of the engine is used).
    resourceReader = { readText(RESOURCES + it.removePrefix("/")) }
    Settings.loadFrom(LocalPrefs("options"))
    Settings.applyDefaultsToSetup(); Holder.defaultsApplied = true
    ComposeViewport(document.body!!) { WebRoot() }
}

/** What the page does for the match screen: a stopped game is kept as the last crash, as on Android. */
private object SitePlatform : AppPlatform {
    override fun saveCrash(thread: String, stack: String) = SiteDevice.saveCrash(thread, stack)
    override fun copyCrash(text: String) = SiteDevice.copy(text)
}

/** Gives a match in the Worker the options: what to ask the player, and the pace. */
private fun asSet(s: GameDriver) { Settings.applyPrompts(s); s.pace = Settings.pace }

@Composable
internal fun WebRoot() {
    measurer = rememberTextMeasurer()
    CompositionLocalProvider(LocalLang provides Settings.lang, LocalPlatform provides SitePlatform) {
        TcTheme {
            val web = remember { WebMatch(Holder.data, WORKER, RESOURCES) }
            var error by remember { mutableStateOf<String?>(null) }
            // a match the browser kept goes on before the menu is shown
            var waiting by remember { mutableStateOf(false) }
            var ready by remember { mutableStateOf(false) }
            remember {
                val saved = web.saved()
                if (saved == null) ready = true
                else { waiting = true; web.resume(saved, { error = it; web.forget(); waiting = false; ready = true }) { asSet(it); Holder.session = it; waiting = false; ready = true } }
            }
            Box(Modifier.fillMaxSize().background(P.bg)) {
                if (ready) AppRoot(start = { m, begin -> if (!waiting) {
                    waiting = true
                    val setup = SoloSetup.of(Rosters.warband(Holder.data, m.theirs, "AI"), m.scenario, m.humanSide, m.style, m.manualDeploy)
                    web.play(setup, "You", m.mine, { error = it; waiting = false }) { asSet(it); waiting = false; begin(it) }
                } }) { _, go -> LaunchedEffect(Unit) { go("menu") } }
                // over the screen that started it, taking the taps meant for it
                if (waiting) Box(Modifier.fillMaxSize().background(P.bg.copy(alpha = 0.85f)).pointerInput(Unit) { detectTapGestures {} }, contentAlignment = Alignment.Center) { Text(Tr.t("ui.web.loading"), color = P.bone) }
            }
            error?.let { e ->
                AlertDialog(
                    onDismissRequest = { error = null }, text = { Text(e, color = P.crimson) },
                    confirmButton = { TextButton(onClick = { error = null }) { Text(Tr.t("ui.ok")) } }, containerColor = P.slate,
                )
            }
        }
    }
}
