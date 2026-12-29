package tc.app

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalWindowInfo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import tc.engine.campaign.LiveGames
import tc.engine.i18n.Tr
import tc.engine.play.GameDriver
import tc.engine.play.InteractiveSession
import tc.engine.play.Prompt
import tc.engine.play.net.MatchTitle

/** Screens that open or close without a fade: the match and the PDF reader are heavy (APP-110). */
private val NO_FADE_SCREENS = setOf("play", "reader")

/**
 * The app's screens and the way between them (APP-118 part 2: from `MainActivity`, for Android and the web). [start] makes a match's game and hands it
 * over, at once on Android, when its Worker is ready on the web. [other] draws the screens only one platform has, by name, and goes to another with its
 * second argument. [keeper] saves and loads matches where they are played (APP-211).
 */
@Composable
internal fun AppRoot(start: (NewMatch, (GameDriver) -> Unit) -> Unit, keeper: MatchKeeper = DeviceKeeper, other: @Composable (screen: String, go: (String) -> Unit) -> Unit) {
    Surface(Modifier.fillMaxSize().focusRingKeys(), color = P.bg) {
        var screen by remember { mutableStateOf(if (Holder.session != null) "play" else if (Online.now != null) "online" else if (Holder.campaign != null) "campaign" else "menu") }
        var session by remember { mutableStateOf(Holder.session) }
        var builderReturn by remember { mutableStateOf<String?>(null) }   // "play", "quick" or "online" when the builder was opened from a lobby
        var mapsReturn by remember { mutableStateOf("menu") }            // "play" when the map builder was opened from Skirmish (APP-233)
        var confirmLeave by remember { mutableStateOf(false) }
        fun leaveGame() { Holder.saver?.leave(); Holder.saver = null; Holder.title = null; if (Online.now != null) Online.leave() else Holder.session?.stop(); Holder.session = null; Holder.hotMatch = false; Holder.slowMatch = 0; session = null; screen = if (Holder.campaignGame != null) "campaign" else "menu"; Holder.campaignGame = null }
        val device = rememberDevice()
        fun enter(s: GameDriver, title: MatchTitle) { Holder.saver = null; Holder.title = title; Holder.campaignGame = title.campaign; title.campaign?.let { Holder.campaign = LiveGames.campaignOf(it) }; Holder.hotMatch = false; Holder.slowMatch = 0; Holder.session = s; session = s; screen = "play" }
        fun begin(m: NewMatch) = start(m) { enter(it, m.title) }
        // APP-211: a saved match is played again up to where it was, beside this screen
        val scope = rememberCoroutineScope()
        val work = remember { arrayOfNulls<Job>(1) }
        var loading by remember { mutableStateOf(false) }
        var lists by remember { mutableIntStateOf(0) }
        fun load(l: Listed) {
            val m = l.m
            if (loading) return
            loading = true
            work[0] = scope.launch {
                try {
                    val s = MatchStore.record(device, m.id, l.set)?.let { keeper.load(it, m.ticket) }
                    if (s != null) { Holder.lastWasQuick = false; enter(s, m.title) }
                    else { MatchStore.refuse(device, m, l.set); lists++; device.toast(Tr.t("net.saved_differs"), long = true) }
                } catch (e: CancellationException) { throw e
                } catch (e: IllegalStateException) { device.toast(e.message ?: "$e", long = true)
                } finally { loading = false }
            }
        }
        fun stopLoading() { work[0]?.cancel(); loading = false }
        // APP-249: after an Undo or a Restart the new session's saver takes over from the last one; a match over the network is not saved here
        val saver = remember(session) { session?.takeIf { Online.now == null }?.let { MatchSaver(device, it, keeper, Holder.saver) }.also { Holder.saver = it } }
        // a loaded match waits for its player already: nothing new would tell of it
        LaunchedEffect(saver) { saver?.let { withContext(Dispatchers.Default) { it.auto() } } }
        // APP-108: a match over the network opens when both players are in it, and after a rematch the next one
        val online = Online.now
        val hosted = online?.driver
        LaunchedEffect(hosted) { if (hosted != null) { Holder.lastWasQuick = false; Holder.title = null; Holder.campaignGame = null; Holder.hotMatch = false; Holder.slowMatch = 0; Holder.session = hosted; session = hosted; screen = "play" } }
        BackHandler(enabled = screen == "play" || screen == "reader") {   // menu screens take their own Back from ScreenFrame (APP-110)
            val live = session?.let { it.prompt !is Prompt.GameOver && it.prompt !is Prompt.Failed } == true
            if (screen == "play" && live && (Settings.confirmLeave || online != null)) confirmLeave = true
            else if (screen == "play") leaveGame() else screen = if (screen == "reader") "library" else "menu"
        }
        if (confirmLeave) AlertDialog(
            onDismissRequest = { confirmLeave = false },
            title = { Text(Tr.t("ui.leave.title")) },
            text = { Text(Tr.t(if (online != null) "ui.online.leave.text" else "ui.leave.text")) },
            confirmButton = { TextButton(onClick = { confirmLeave = false; leaveGame() }) { Text(Tr.t("ui.builder.leave.do")) } },
            dismissButton = { TextButton(onClick = { confirmLeave = false }) { Text(Tr.t("ui.game.leave.stay")) } },
        )
        val s = session
        // APP-264: the menus of a screen wider than high fill all of it; a match holds the bars itself
        val platform = LocalPlatform.current
        val window = LocalWindowInfo.current.containerSize
        val fill = window.width > window.height && Settings.immersive && !(screen == "play" && s != null)
        DisposableEffect(platform, fill) {
            val release = if (fill) platform.fullScreen() else null
            onDispose { release?.invoke() }
        }
        // APP-110: a 150 ms crossfade between menu screens; none into or out of a match or a PDF (heavy)
        AnimatedContent(
            targetState = screen, label = "screen",
            transitionSpec = { if (targetState in NO_FADE_SCREENS || initialState in NO_FADE_SCREENS) EnterTransition.None togetherWith ExitTransition.None else fadeIn(tween(150)) togetherWith fadeOut(tween(150)) },
        ) { shown ->
            when {
                shown == "menu" -> MenuScreen { if (it == "maps") mapsReturn = "menu"; screen = it }
                shown == "solo" -> SoloScreen(onBack = { screen = "menu" }) { screen = it }
                shown == "saves" -> SavesScreen(lists, onBack = { screen = "menu" }, onLoad = ::load)
                // APP-121: once the match starts this outgoing screen stays empty, so it is never a second match screen for the session
                shown == "quick" -> if (s == null) QuickMatchScreen(
                    onBack = { screen = "solo" }, onOpenBuilder = { builderReturn = "quick"; screen = "builder" }, onCustomise = { screen = "play" },
                    onStart = { begin(it) },
                ) else Unit
                shown == "campaign" -> if (s == null) CampaignScreen(onBack = { screen = "menu" }) { Holder.lastWasQuick = false; begin(it) } else Unit
                shown == "options" -> OptionsScreen { screen = "menu" }
                shown == "guide" -> GuideScreen { screen = "menu" }
                shown == "calc" -> CalculatorScreen { screen = "solo" }
                shown == "builder" -> BuilderScreen(
                    returnLabel = when (builderReturn) { "play" -> Tr.t("ui.menu.backToSetup"); "quick" -> Tr.t("ui.menu.quick"); "online" -> Tr.t("ui.online.title"); else -> null },
                    onBack = { screen = builderReturn ?: "menu"; builderReturn = null },
                    onSavedReturn = { screen = builderReturn ?: "play"; builderReturn = null },
                )
                shown == "maps" -> MapBuilderScreen { edited -> if (edited != null) Holder.setupMapId = edited; screen = mapsReturn }   // APP-199
                shown == "online" -> if (hosted == null) OnlineScreen(onBack = { screen = "menu" }) { builderReturn = "online"; screen = "builder" } else Unit
                shown != "play" -> other(shown) { screen = it }
                s == null -> SetupScreen(onBack = { screen = "solo" }, onOpenBuilder = { builderReturn = "play"; screen = "builder" }, onOpenMaps = { mapsReturn = "play"; screen = "maps" }) { Holder.lastWasQuick = false; begin(it) }
                online != null -> OnlineGameScreen(online, hosted ?: s) { leaveGame() }
                // APP-161: two people on this device
                s is InteractiveSession && s.seats.size > 1 -> CompositionLocalProvider(LocalMatchSaver provides saver) {
                    PassAndPlayScreen(s, onExit = { leaveGame() }, onSwap = { n -> Holder.session = n; session = n })
                }
                // after a quick match's Game Over, "Quick match again" rolls another at the same size
                else -> CompositionLocalProvider(LocalMatchSaver provides saver) { GameScreen(s, {
                    val again = Holder.lastWasQuick && s.prompt is Prompt.GameOver
                    leaveGame()
                    if (again) screen = "quick"
                }, onSwap = { n -> Holder.session = n; session = n }) }
            }
        }
        if (loading) LoadingMatch { stopLoading() }
    }
}
