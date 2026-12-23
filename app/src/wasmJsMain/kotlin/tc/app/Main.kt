@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class, kotlin.js.ExperimentalWasmJsInterop::class)
package tc.app

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.ComposeViewport
import androidx.compose.ui.platform.LocalFontFamilyResolver
import kotlinx.browser.document
import kotlinx.browser.window
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import tc.engine.i18n.Tr
import tc.engine.play.GameDriver
import tc.engine.play.Prompt
import tc.engine.play.net.MatchRecord
import tc.engine.play.net.RemoteSession
import tc.engine.play.net.SeatTicket
import tc.engine.play.net.SoloSetup
import tc.engine.play.net.WebMatch
import tc.engine.platform.resourceReader
import tc.engine.roster.Rosters
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/*
 * APP-118: the web page. The engine plays in a Web Worker (APP-117's WebMatch); this page shows the same match screen as the Android app. It opens the
 * menu, or goes on with the match the browser kept.
 */

/** The site's folders: the Worker's script and the engine's data files. */
internal const val WORKER = "webhost/trench-crusade-sim-engine-webhost.mjs"
internal const val RESOURCES = "resources/"

fun main() {
    MainScope().launch {
        // The engine's data files, fetched before anything of the engine is used (BUILD-22); the page's own "Loading..." shows meanwhile.
        val files = try { loadResources(RESOURCES) } catch (e: IllegalStateException) { sayInstead(e.message ?: "$e"); return@launch }
        resourceReader = { files[it.removePrefix("/")] }
        open()
    }
}

/** The page's note while it loads (index.html): another text, which stops its spinner, or none. */
private fun sayInstead(text: String) { document.getElementById("loading")?.let { if (text.isEmpty()) it.remove() else { it.textContent = text; it.className = "fail" } } }

private fun open() {
    Settings.loadFrom(LocalPrefs("options"))
    Settings.applyDefaultsToSetup(); Holder.defaultsApplied = true
    ComposeViewport(document.body!!) {
        val fonts = LocalFontFamilyResolver.current
        var ready by remember { mutableStateOf(false) }
        // before the first screen: a text already laid out with boxes would keep them
        LaunchedEffect(Unit) { loadFonts(fonts); ready = true; sayInstead("") }
        if (ready) WebRoot()
    }
}

/** What the page does for the match screen: a stopped game is kept as the last crash, as on Android. */
private object SitePlatform : AppPlatform {
    override fun saveCrash(thread: String, stack: String) = SiteDevice.saveCrash(thread, stack)
    override fun copyCrash(text: String) = SiteDevice.copy(text)
}

/** Gives a match in the Worker the options: what to ask the player, and the pace. */
private fun asSet(s: GameDriver) { Settings.applyPrompts(s); s.pace = Settings.pace }

/** APP-211: a match in the Worker is saved from the record the page gets after each answer, and played again there. */
private class WebKeeper(private val web: WebMatch) : MatchKeeper {
    override fun record(s: GameDriver): Kept? = (s as? RemoteSession)?.takeIf { it.busy == null }?.let { web.current(it) }?.let { Kept(it.record, it.ticket) }

    override suspend fun load(record: String, ticket: SeatTicket?): GameDriver? {
        val r = MatchRecord.decode(record, Holder.data) ?: return null
        val t = ticket ?: return null
        return suspendCancellableCoroutine { c ->
            // the Worker tells a match that came out differently in these words, which this page has too
            val stop = web.resume(WebMatch.Saved(r, t), { why -> if (c.isActive) { if (why == Tr.t("net.saved_differs")) c.resume(null) else c.resumeWithException(IllegalStateException(why)) } }) { s ->
                asSet(s)
                s.listener = { p -> if (p !== Prompt.Starting) { s.listener = null; if (c.isActive) c.resume(s) } }
            }
            c.invokeOnCancellation { stop() }
        }
    }
}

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
                if (ready) AppRoot(keeper = remember { WebKeeper(web) }, start = { m, begin -> if (!waiting) {
                    waiting = true
                    val setup = SoloSetup.of(Rosters.warband(Holder.data, m.theirs, "AI"), m.scenario, m.humanSide, m.style, m.manualDeploy)
                    web.play(setup, "You", m.mine, { error = it; waiting = false }) { asSet(it); waiting = false; begin(it) }
                } }) { shown, go ->
                    when (shown) {
                        "sim" -> SimScreen { go("menu") }
                        else -> LaunchedEffect(Unit) { go("menu") }
                    }
                }
                SharpnessNote(Modifier.align(Alignment.CenterStart))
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

/**
 * APP-178: Compose (ui-wasm-js 1.10.3) keeps the pixel ratio the page was opened with, so after a browser zoom the picture is soft until the page is
 * reloaded. While the ratio differs this says so: a tap reloads (a match goes on where it was), ✕ puts the note away until the next zoom.
 */
@Composable
private fun SharpnessNote(modifier: Modifier) {
    val opened = remember { pixelRatio() }
    var now by remember { mutableStateOf(opened) }
    var closed by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { onPixelRatioChange { now = pixelRatio(); closed = false } }
    if (closed || kotlin.math.abs(now - opened) < 0.001) return
    val shape = RoundedCornerShape(6.dp)
    Row(modifier.padding(6.dp).clip(shape).background(P.iron, shape).border(1.dp, P.brass, shape), verticalAlignment = Alignment.CenterVertically) {
        Text(Tr.t("ui.web.reload"), color = P.bone, fontSize = 12.sp, modifier = Modifier.clickable { window.location.reload() }.padding(start = 10.dp, top = 8.dp, bottom = 8.dp, end = 6.dp))
        Text("✕", color = P.ash, fontSize = 12.sp, modifier = Modifier.clickable { closed = true }.padding(horizontal = 10.dp, vertical = 8.dp))
    }
}
