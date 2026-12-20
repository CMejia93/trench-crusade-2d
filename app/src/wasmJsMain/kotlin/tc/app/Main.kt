@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class, kotlin.js.ExperimentalWasmJsInterop::class)
package tc.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.window.ComposeViewport
import kotlinx.browser.document
import tc.engine.i18n.Tr
import tc.engine.play.GameDriver
import tc.engine.play.QuickMatch
import tc.engine.play.net.SoloSetup
import tc.engine.play.net.WebMatch
import tc.engine.play.net.readText
import tc.engine.platform.resourceReader
import tc.engine.roster.Format
import tc.engine.roster.Rosters
import tc.engine.roster.Templates

/*
 * APP-118: the web page. The engine plays in a Web Worker (APP-117's WebMatch); this page shows the same match screen as the Android app. Part 1 of
 * APP-118: the page opens a quick match against the AI at once (or goes on with the one the browser kept); the menus come with part 2.
 */

/** The site's folders: the Worker's script and the engine's data files. */
private const val WORKER = "webhost/trench-crusade-sim-engine-webhost.mjs"
private const val RESOURCES = "resources/"

fun main() {
    // The engine's data files, read from the site as the engine asks for them (BUILD-22: before anything of the engine is used).
    resourceReader = { readText(RESOURCES + it.removePrefix("/")) }
    Settings.loadFrom(LocalPrefs)
    ComposeViewport(document.body!!) { WebRoot() }
}

@Composable
internal fun WebRoot() {
    measurer = rememberTextMeasurer()
    val platform = remember { object : AppPlatform {} }
    CompositionLocalProvider(LocalLang provides Settings.lang, LocalPlatform provides platform) {
        TcTheme {
            var game by remember { mutableStateOf<GameDriver?>(null) }
            var error by remember { mutableStateOf<String?>(null) }
            val web = remember { WebMatch(Holder.data, WORKER, RESOURCES) }
            remember {
                val onError = { e: String -> error = e }
                val saved = web.saved()
                if (saved != null) web.resume(saved, onError) { game = it }
                else quickMatch(web, onError) { game = it }
            }
            val g = game
            when {
                error != null -> Box(Modifier.fillMaxSize().background(P.bg), contentAlignment = Alignment.Center) { Text(error.orEmpty(), color = P.crimson) }
                g == null -> Box(Modifier.fillMaxSize().background(P.bg), contentAlignment = Alignment.Center) { Text(Tr.t("ui.web.loading"), color = P.bone) }
                else -> GameScreen(g, onExit = { g.stop(); game = null; quickMatch(web, { error = it }) { game = it } }, onSwap = { game = it })
            }
        }
    }
}

/** A match rolled as Quick match rolls one (APP-14), from the template warbands, at the size picked last. */
private fun quickMatch(web: WebMatch, onError: (String) -> Unit, onStart: (GameDriver) -> Unit) {
    val data = Holder.data
    val format = Format.byKey(Settings.quickDucats) ?: Format.F700
    val m = QuickMatch.roll(data, Templates.rosters(data), format, kotlin.random.Random.Default) ?: return onError(Tr.t("ui.web.noMatch"))
    val setup = SoloSetup.of(Rosters.warband(data, m.theirs, "AI"), m.play, m.humanSide, Settings.style)
    web.play(setup, "You", m.mine, onError) { onStart(it) }
}
