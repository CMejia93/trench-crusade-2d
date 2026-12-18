package tc.app

import android.app.Activity
import android.content.pm.ActivityInfo
import android.graphics.Paint
import android.graphics.Typeface
import android.os.Bundle
import android.webkit.WebView
import android.os.Handler
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.activity.compose.setContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.em
import tc.engine.data.GameData
import tc.engine.data.ModelDef
import tc.engine.i18n.Tr
import tc.engine.play.InteractiveSession
import tc.engine.play.Option
import tc.engine.play.Prompt
import tc.engine.play.ViewState
import tc.engine.sim.Action
import tc.engine.sim.Board
import tc.engine.sim.InjurySpend
import tc.engine.sim.ModelState
import tc.engine.sim.Personality
import tc.engine.sim.Pos
import tc.engine.sim.Scenario
import tc.engine.sim.Simulator
import tc.engine.sim.Status
import tc.engine.sim.Terrain
import tc.engine.sim.Warband
import tc.engine.roster.Roster
import tc.engine.roster.Rosters
import tc.engine.roster.Severity

/** Screens that open or close without a fade: the match and the PDF reader are heavy (APP-110). */
private val NO_FADE_SCREENS = setOf("play", "reader")

/** Survives rotation and activity recreation; the game itself lives on its own thread. */
object Holder {
    var session: InteractiveSession? = null
    // Match setup choices, kept while the player visits the warband builder and comes back.
    var setupScenario: Scenario = Scenario.I
    /** The map picked in the match setup; null = the scenario's own. */
    var setupMapId: String? = null
    var setupDucats: Int = tc.engine.roster.Rosters.MIN_BUDGET
    var setupStyle: Personality = Personality.BALANCED
    var setupManual: Boolean = true
    var setupSecond: Boolean = false
    var setupMine: String? = null
    var setupTheirs: String? = null
    /** The match being played came from Quick match: Game Over offers another at the same size (APP-14). */
    var lastWasQuick = false
    /** The saved options' defaults (AI style, ducats, base sizes) have been put into the match setup once for this process. */
    var defaultsApplied = false
    val data: GameData by lazy { GameData.loadBundled() }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Settings.load(this)
        UpdateCheck.start(this)   // BUILD-3c
        if (!Holder.defaultsApplied) { Settings.applyDefaultsToSetup(); Holder.defaultsApplied = true }
        setContent {
            CompositionLocalProvider(LocalLang provides Settings.lang) { TcTheme {
                Surface(Modifier.fillMaxSize(), color = P.bg) {
                    var screen by remember { mutableStateOf(if (Holder.session != null) "play" else "menu") }
                    var session by remember { mutableStateOf(Holder.session) }
                    var builderReturn by remember { mutableStateOf<String?>(null) }   // "play" or "quick" when the builder was opened from a lobby
                    var quickAgain by remember { mutableStateOf(false) }
                    var confirmLeave by remember { mutableStateOf(false) }
                    var readerBook by remember { mutableStateOf<Book?>(null) }     // the Library book being read (APP-55)
                    fun leaveGame() { Holder.session?.stop(); Holder.session = null; session = null; screen = "menu" }
                    BackHandler(enabled = screen == "play" || screen == "reader") {   // menu screens take their own Back from ScreenFrame (APP-110)
                        val live = session?.let { it.prompt !is Prompt.GameOver } == true
                        if (screen == "play" && live && Settings.confirmLeave) confirmLeave = true
                        else if (screen == "play") leaveGame() else screen = if (screen == "reader") "library" else "menu"
                    }
                    if (confirmLeave) AlertDialog(
                        onDismissRequest = { confirmLeave = false },
                        title = { Text(Tr.t("ui.leave.title")) },
                        text = { Text(Tr.t("ui.leave.text")) },
                        confirmButton = { TextButton(onClick = { confirmLeave = false; leaveGame() }) { Text(Tr.t("ui.builder.leave.do")) } },
                        dismissButton = { TextButton(onClick = { confirmLeave = false }) { Text(Tr.t("ui.game.leave.stay")) } },
                    )
                    val s = session
                    // APP-110: a 150 ms crossfade between menu screens; none into or out of a match or a PDF (heavy)
                    AnimatedContent(
                        targetState = screen, label = "screen",
                        transitionSpec = { if (targetState in NO_FADE_SCREENS || initialState in NO_FADE_SCREENS) EnterTransition.None togetherWith ExitTransition.None else fadeIn(tween(150)) togetherWith fadeOut(tween(150)) },
                    ) { shown ->
                    when {
                        shown == "menu" -> MenuScreen { screen = it }
                        shown == "sim" -> SimScreen { screen = "menu" }
                        shown == "quick" && s == null -> QuickMatchScreen(
                            onBack = { quickAgain = false; screen = "menu" }, onOpenBuilder = { builderReturn = "quick"; screen = "builder" }, again = quickAgain,
                        ) { quickAgain = false; Holder.session = it; session = it; screen = "play" }
                        shown == "calc" -> CalculatorScreen { screen = "menu" }
                        shown == "options" -> OptionsScreen { screen = "menu" }
                        shown == "library" || (shown == "reader" && readerBook == null) -> LibraryScreen(onBack = { screen = "menu" }, onOpen = { readerBook = it; screen = "reader" })
                        shown == "reader" -> PdfReaderScreen(readerBook!!) { screen = "library" }
                        shown == "guide" -> GuideScreen { screen = "menu" }
                        shown == "builder" -> BuilderScreen(
                            returnLabel = when (builderReturn) { "play" -> Tr.t("ui.menu.backToSetup"); "quick" -> Tr.t("ui.menu.quick"); else -> null },
                            onBack = { screen = builderReturn ?: "menu"; builderReturn = null },
                            onSavedReturn = { screen = builderReturn ?: "play"; builderReturn = null },
                        )
                        s == null -> SetupScreen(onBack = { screen = "menu" }, onOpenBuilder = { builderReturn = "play"; screen = "builder" }) { Holder.lastWasQuick = false; Holder.session = it; session = it }
                        // after a quick match's Game Over, "Quick match again" rolls another at the same size
                        else -> GameScreen(s, {
                            val again = Holder.lastWasQuick && s.prompt is Prompt.GameOver
                            leaveGame()
                            if (again) { quickAgain = true; screen = "quick" }
                        }) { n -> Holder.session = n; session = n }
                    }
                    }
                }
            } }
        }
    }

    override fun onDestroy() {
        if (isFinishing) Holder.session?.stop()
        super.onDestroy()
    }
}

// ---------------------------------------------------------------- menu, simulator, calculator

@Composable
private fun MenuGroup(title: String, note: String, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.panel(false).padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(title.uppercase(), color = P.brass, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.08.em)
        Text(note, color = P.ash, fontSize = 12.sp)
        content()
    }
}

@Composable
private fun PlayGroup(m: Modifier, go: (String) -> Unit) = MenuGroup(Tr.t("ui.menu.play"), Tr.t("ui.menu.play.note"), m) {
    TacticalButton(Tr.t("ui.menu.quick"), { go("quick") }, Modifier.fillMaxWidth().height(56.dp))
    TacticalButton(Tr.t("ui.setup.title"), { go("play") }, Modifier.fillMaxWidth().height(56.dp), filled = false)
    TacticalButton(Tr.t("ui.menu.builder"), { go("builder") }, Modifier.fillMaxWidth().height(56.dp), filled = false)
}

@Composable
private fun SimulatorGroup(m: Modifier, go: (String) -> Unit) = MenuGroup(Tr.t("ui.menu.sims"), Tr.t("ui.menu.sims.note"), m) {
    TacticalButton(Tr.t("ui.menu.versus"), { go("sim") }, Modifier.fillMaxWidth().height(56.dp), filled = false)
    TacticalButton(Tr.t("ui.menu.calc"), { go("calc") }, Modifier.fillMaxWidth().height(56.dp), filled = false)
}

/** BUILD-3c: "Version 0.2.150 is out: Download" when the daily check found a newer release; the button opens its page in the browser (nothing is installed by the app). */
@Composable
private fun UpdateBanner() {
    val rel = UpdateCheck.available ?: return
    val ctx = LocalContext.current
    Row(Modifier.fillMaxWidth().panel(false).padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(Tr.t("ui.update.banner", "v" to rel.name), color = P.gold, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        TextButton(onClick = {
            runCatching { ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(rel.url))) }
        }) { Text(Tr.t("ui.update.download")) }
    }
}

@Composable
fun MenuScreen(go: (String) -> Unit) {
    Column(Modifier.fillMaxSize().systemBarsPadding().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("Trench Crusade 2D Alpha", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        UpdateBanner()
        Text(Tr.t("ui.menu.rules"), style = MaterialTheme.typography.bodyMedium)
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            if (maxWidth > 640.dp) Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                PlayGroup(Modifier.weight(1f), go); SimulatorGroup(Modifier.weight(1f), go)
            } else Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                PlayGroup(Modifier.fillMaxWidth(), go); SimulatorGroup(Modifier.fillMaxWidth(), go)
            }
        }
        TacticalButton(Tr.t("ui.menu.guide"), { go("guide") }, Modifier.fillMaxWidth().height(52.dp), color = P.gold, filled = false)
        TacticalButton(Tr.t("ui.menu.library"), { go("library") }, Modifier.fillMaxWidth().height(52.dp), color = P.gold, filled = false)
        TacticalButton(Tr.t("ui.menu.options"), { go("options") }, Modifier.fillMaxWidth().height(52.dp), color = P.ash, filled = false)
    }
}

@Composable
fun CalculatorScreen(onBack: () -> Unit) {
    ScreenFrame(Tr.t("ui.menu.calc"), onBack) {
        AndroidView(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            factory = { ctx ->
                WebView(ctx).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    loadUrl("file:///android_asset/calculator.html")
                }
            },
        )
    }
}

@Composable
fun SimScreen(onBack: () -> Unit) {
    val data = Holder.data
    val ctx = LocalContext.current
    val handler = remember { Handler(Looper.getMainLooper()) }
    var scenario by remember { mutableStateOf(Scenario.I) }
    var styleA by remember { mutableStateOf(Settings.style) }
    var styleB by remember { mutableStateOf(Settings.style) }
    var games by remember { mutableStateOf(Settings.simGames) }
    var ducats by remember { mutableStateOf(Settings.ducats) }
    var nameA by remember { mutableStateOf<String?>(null) }
    var nameB by remember { mutableStateOf<String?>(null) }
    val all = remember { RosterStore.pool(ctx) }
    val sampleNames = remember { SAMPLE_WARBANDS.map { it.name }.toSet() }
    val a = all.firstOrNull { it.name == nameA }
    val b = all.firstOrNull { it.name == nameB }
    val format = tc.engine.roster.Format.byKey(ducats) ?: tc.engine.roster.Format.F700
    val ready = a != null && b != null && Rosters_ok(data, a, format) && Rosters_ok(data, b, format)
    var running by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf("") }
    var side by remember { mutableStateOf(0) }     // landscape: which warband the picker shows, A or B (APP-16)

    fun run() {
        running = true; result = ""
        val wa = Rosters.warband(data, a!!, "A"); val wb = Rosters.warband(data, b!!, "B")
        val sc = scenario; val pa = styleA; val pb = styleB; val n = games
        Thread {
            val text = try {
                Simulator.runBatch(data, wa, wb, n, System.nanoTime(), pa, pb, scenario = sc).format()
            } catch (e: Throwable) { Tr.t("ui.sim.failed", "why" to e.message) }
            handler.post { result = text; running = false }
        }.start()
    }
    val runLabel = if (running) Tr.t("ui.sim.runningLong") else if (ready) Tr.t("ui.sim.runLong") else Tr.t("ui.sim.pick")
    @Composable fun settings(wrap: Boolean) {
        Label(Tr.t("ui.setup.scenario"))
        ChipRow(wrap) { SCENARIOS.forEach { sc -> LobbyChip(shownName(sc.name), scenario === sc, { scenario = sc }) } }
        Label(Tr.t("ui.ducatsPer"))
        ChipRow(wrap) { tc.engine.roster.Format.entries.forEach { f -> LobbyChip(f.label, format == f, { ducats = f.key }) } }
        Label(Tr.t("ui.sim.games"))
        ChipRow(wrap) { listOf(100, 300, 1000).forEach { n -> LobbyChip("$n", games == n, { games = n }) } }
    }
    @Composable fun resultText() { if (result.isNotEmpty()) Text(result, fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace, fontSize = 12.sp) }

    ScreenFrame(Tr.t("ui.sim.title"), onBack) {
    BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
        val w = maxWidth
        if (lobbyIsWide(maxWidth, maxHeight)) Column(Modifier.fillMaxSize()) {
            // the lobby shell (APP-16): settings left, results in the middle, one warband picker right, the Run bar always on screen
            Row(Modifier.weight(1f).fillMaxWidth()) {
                Column(Modifier.width((w * 0.28f).coerceIn(220.dp, 300.dp)).fillMaxHeight().verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    settings(true)
                    Label(Tr.t("ui.sim.styleA"))
                    ChipRow(true) { STYLES.forEach { st -> LobbyChip(styleName(st), styleA === st, { styleA = st }) } }
                    Label(Tr.t("ui.sim.styleB"))
                    ChipRow(true) { STYLES.forEach { st -> LobbyChip(styleName(st), styleB === st, { styleB = st }) } }
                }
                Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (result.isEmpty()) Text(Tr.t("ui.sim.aboutHere"), color = P.ash, fontSize = 13.sp)
                    resultText()
                }
                Column(Modifier.width((w * 0.32f).coerceIn(280.dp, 380.dp)).fillMaxHeight().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        LobbyChip("A" + (if (a != null) " ✔" else ""), side == 0, { side = 0 })
                        LobbyChip("B" + (if (b != null) " ✔" else ""), side == 1, { side = 1 }, color = P.crimson)
                    }
                    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        key(side) {
                            if (side == 0) WarbandPicker(data, all, format, nameA, sampleNames, compact = true) { nameA = it }
                            else WarbandPicker(data, all, format, nameB, sampleNames, compact = true) { nameB = it }
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth().panel(false).padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(if (ready) "${shownName(scenario.name)} · ${format.label} · ${Tr.t("ui.sim.nGames", "n" to games)} · A: ${nameA?.removePrefix(tc.engine.roster.Templates.PREFIX)}  vs  B: ${nameB?.removePrefix(tc.engine.roster.Templates.PREFIX)}" else if (a == null) Tr.t("ui.sim.pickA") else Tr.t("ui.sim.pickB"),
                    color = if (ready) P.bone else P.amber, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).clickable { if (!ready) side = if (a == null) 0 else 1 })
                TacticalButton(if (running) Tr.t("ui.sim.running") else Tr.t("ui.sim.run"), { run() }, enabled = ready && !running)
            }
        } else Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(Tr.t("ui.sim.about"))
            settings(false)
            Label(Tr.t("ui.sim.a"))
            ChipRow(false) { STYLES.forEach { st -> LobbyChip(styleName(st), styleA === st, { styleA = st }) } }
            WarbandPicker(data, all, format, nameA, sampleNames) { nameA = it }
            Label(Tr.t("ui.sim.b"))
            ChipRow(false) { STYLES.forEach { st -> LobbyChip(styleName(st), styleB === st, { styleB = st }) } }
            WarbandPicker(data, all, format, nameB, sampleNames) { nameB = it }
            TacticalButton(runLabel, { run() }, Modifier.fillMaxWidth(), enabled = ready && !running)
            resultText()
        }
    }
    }
}

// ---------------------------------------------------------------- setup

internal val SCENARIOS = listOf(Scenario.SKIRMISH, Scenario.I, Scenario.IX, Scenario.XII)
internal val STYLES = listOf(Personality.BALANCED, Personality.AGGRESSIVE, Personality.DEFENSIVE)
