@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class, kotlin.js.ExperimentalWasmJsInterop::class)
package tc.app

import androidx.compose.foundation.focusable
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.runtime.withFrameNanos
import kotlinx.browser.window
import org.w3c.dom.events.KeyboardEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.LocalFontFamilyResolver
import kotlinx.browser.document
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import tc.engine.i18n.Tr
import tc.engine.play.GameDriver
import tc.engine.play.Prompt
import tc.engine.play.net.MatchRecord
import tc.engine.play.net.RemoteSession
import tc.engine.play.net.SavedMatch
import tc.engine.play.net.SeatTicket
import tc.engine.play.net.SoloSetup
import tc.engine.play.net.WebMatch
import tc.engine.platform.resourceReader
import tc.engine.roster.Rosters
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/*
 * APP-118: the web page. The engine plays in a Web Worker (APP-117's WebMatch); this page shows the same match screen as the Android app. It always
 * opens the menu; Load match has the matches that were not finished (APP-249).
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
    Sounds.out = WebSounds(Sounds.FILES)
    watchPage(); watchWheel()
    // no fonts from Google for a missing character (APP-175): the site brings its own
    // APP-266: with viewport-fit=cover (index.html) Compose pads the screens off a phone's notch
    ComposeViewport(document.body!!, configure = { fontFallbackUrl = null; enableBrowserWindowInsets = true }) {
        // that also has Chrome lay the touch keyboard over the page; it makes room as before
        LaunchedEffect(Unit) { keyboardTakesRoom() }
        val fonts = LocalFontFamilyResolver.current
        var ready by remember { mutableStateOf(false) }
        // before the first screen: a text already laid out with boxes would keep them
        LaunchedEffect(Unit) { loadFonts(fonts); ready = true; sayInstead("") }
        if (ready) WebRoot()
    }
}

/**
 * APP-274: the page's own events, which a dialog of Compose gets too. The browser's Back goes back as the screen's ← does: one entry of history is added at
 * the first click or key (browsers skip one made before that), and added again after each Back the app took; on the menu it leaves the page.
 */
private fun watchPage() {
    var held = false
    fun hold() { if (!held) { held = true; window.history.pushState(null, "") } }
    document.addEventListener("pointerdown", { FocusRing.shown = false; hold() }, true)
    document.addEventListener("keydown", { e ->
        keyPressed = true
        if ((e as KeyboardEvent).key == "Tab") FocusRing.shown = true
        hold()
    }, true)
    window.addEventListener("popstate", {
        if (held) { held = false; if (WebBack.back()) hold() else window.history.back() }
    })
}

/** What the page does for the match screen: a stopped game is kept as the last crash, as on Android. */
private object SitePlatform : AppPlatform {
    override fun saveCrash(thread: String, stack: String) = SiteDevice.saveCrash(thread, stack)
    override fun copyCrash(text: String) = SiteDevice.copy(text)
}

/** Gives a match in the Worker the options: what to ask the player, and the pace. */
private fun asSet(s: GameDriver) { Settings.applyPrompts(s); s.pace = Settings.pace }

/** APP-211: a match in the Worker is saved from the record the page gets after each answer, and played again there. */
private class WebKeeper : MatchKeeper {
    private var news: (() -> Unit)? = null
    /** APP-249: the page keeps the matches itself, as autosaves. */
    val web = WebMatch(Holder.data, WORKER, RESOURCES) { news?.invoke() }
    override fun id(s: GameDriver): String? = web.id
    override fun follow(s: GameDriver, news: (() -> Unit)?) { this.news = news }
    override fun auto(s: GameDriver): AutoText? { val t = web.text ?: return null; return AutoText(web.id ?: return null, t, (s as? RemoteSession)?.ticket ?: return null) { t } }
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

/** APP-249: the match an older version of this page would have gone on with becomes an autosave, once. One that cannot be read is only forgotten. */
@OptIn(kotlin.time.ExperimentalTime::class)
private fun takeOldMatch(web: WebMatch) {
    val old = web.saved(); val title = MatchStore.oldTitle(SiteDevice)
    if (old != null) {
        val m = SavedMatch(SavedMatch.idOf(old.record), SiteDevice.version, kotlin.time.Clock.System.now().toEpochMilliseconds(), title ?: titleOf(old.record), -1, 0, emptyList(), old.ticket)
        if (!MatchStore.autosave(SiteDevice, m, old.record.encode())) return   // no room: it stays where it is for the next time
    }
    web.forget()
}

@Composable
internal fun WebRoot() {
    measurer = rememberTextMeasurer()
    CompositionLocalProvider(LocalLang provides Settings.lang, LocalPlatform provides SitePlatform) {
        TcTheme {
            val keeper = remember { WebKeeper().also { takeOldMatch(it.web) } }
            val web = keeper.web
            var error by remember { mutableStateOf<String?>(null) }
            var waiting by remember { mutableStateOf(false) }
            // APP-274: Esc nothing under here used goes back; for that the page always has the focus somewhere in this box
            val keys = remember { FocusRequester() }
            var focused by remember { mutableStateOf(false) }
            LaunchedEffect(focused) { if (!focused) { withFrameNanos {}; runCatching { keys.requestFocus() } } }
            Box(Modifier.fillMaxSize().background(P.bg)
                .onKeyEvent { e -> e.key == Key.Escape && e.type == KeyEventType.KeyDown && WebBack.back() }
                .onFocusChanged { focused = it.hasFocus }.focusRequester(keys).focusable()) {
                AppRoot(keeper = keeper, start = { m, begin -> if (!waiting) {
                    waiting = true
                    // BUILD-1: a campaign's warbands are no lists to join with: the Worker goes on with a match that has not begun
                    if (m.bands != null) MatchRecord.Fresh(m.session(Holder.data)).let { f -> web.resume(WebMatch.Saved(f.record, f.ticket), { error = it; waiting = false }) { asSet(it); waiting = false; begin(it) } }
                    else {
                    val setup = SoloSetup.of(Rosters.warband(Holder.data, m.theirs, "AI"), m.scenario, m.humanSide, m.style, m.manualDeploy)
                    web.play(setup, "You", m.mine, { error = it; waiting = false }) { asSet(it); waiting = false; begin(it) }
                    }
                } }) { shown, go ->
                    when (shown) {
                        "sim" -> SimScreen { go("solo") }
                        else -> LaunchedEffect(Unit) { go("menu") }
                    }
                }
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

private fun keyboardTakesRoom() { js("if (navigator.virtualKeyboard) navigator.virtualKeyboard.overlaysContent = false") }
