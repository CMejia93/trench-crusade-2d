package tc.app

import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import tc.engine.data.GameData
import tc.engine.i18n.Tr
import tc.engine.roster.Format
import tc.engine.roster.Roster
import tc.engine.roster.Rosters
import tc.engine.roster.Template
import tc.engine.roster.Templates
import tc.engine.sim.Scenario
import tc.engine.sim.Simulator

/**
 * APP-125 (docs/plans/2026-12-18-app-122-menus-without-scrolling.md): Warband vs warband's choices. Each side (0 = A, 1 = B) is picked as in
 * Skirmish: a Faction drop-down, then a Warband drop-down of that faction's lists that fit the format (your own first, then the templates,
 * Elite before Horde), an illegal list greyed with its reason. Legality and costs are worked out once per list and format, not on every
 * recomposition (as APP-123 step 1 did for Skirmish).
 */
internal class VersusState(val data: GameData, val all: List<Roster>) {
    var scenario by mutableStateOf(Scenario.I)
    var ducats by mutableStateOf(Settings.ducats)
    var games by mutableStateOf(Settings.simGames)
    val format: Format get() = Format.byKey(ducats) ?: Format.F700
    /** The warband picked on each side, by name. */
    val names = mutableStateListOf<String?>(null, null)
    /** The faction each side's Faction drop-down shows. */
    val shownFactions = mutableStateListOf<String?>(null, null)
    val styles = mutableStateListOf(Settings.style, Settings.style)
    val sampleNames: Set<String> = SAMPLE_WARBANDS.map { it.name }.toSet()

    /** The factions that have at least one warband in the pool, by their shown name. */
    val factions: List<String> = all.mapNotNull { factionOf(data, it) }.distinct().sortedBy { factionName(it) }
    private val templates: Map<String, Template> = Templates.all(data).associateBy { Templates.PREFIX + it.name }
    fun templateOf(r: Roster): Template? = templates[r.name]

    fun roster(side: Int): Roster? = names[side]?.let { n -> all.firstOrNull { it.name == n } }

    private val problems = HashMap<Pair<String, Format>, String?>()
    /** What stops a warband in the current format (the first blocking problem; null = legal), cached per warband and format. */
    fun problemOf(r: Roster): String? {
        val key = r.name to format
        if (key !in problems) problems[key] = legality(data, r, format).first.firstOrNull()
        return problems[key]
    }
    fun legal(r: Roster) = problemOf(r) == null

    private val costs = HashMap<String, String>()
    /** "355 ◈ · 9 models", cached per warband. */
    fun summaryOf(r: Roster): String = costs.getOrPut(r.name) {
        val cost = runCatching { Rosters.cost(data, r) }.getOrDefault(0)
        val glory = runCatching { Rosters.gloryCost(data, r) }.getOrDefault(0)
        priceText(cost, glory) + " · " + Tr.n("ui.n.model", r.size)
    }

    /** The warbands of [faction] that fit the format: your own first (by name), then the templates, Elite before Horde. */
    fun listsOf(faction: String?): List<Roster> {
        val of = all.filter { faction != null && factionOf(data, it) == faction && format.fits(it) }
        val (templ, own) = of.partition { templateOf(it) != null }
        return own.sortedBy { it.name.lowercase() } + templ.sortedBy { if (templateOf(it)!!.style == "elite") 0 else 1 }
    }

    /** A Faction drop-down pick; the side's warband is cleared when it is of another faction. */
    fun pickFaction(side: Int, f: String) {
        shownFactions[side] = f
        if (roster(side)?.let { factionOf(data, it) } != f) names[side] = null
    }

    /** A warband as the drop-downs name it: without the template prefix, a template's sublist after it. */
    fun displayName(r: Roster): String {
        val base = r.name.removePrefix(Templates.PREFIX)
        val sub = templateOf(r)?.variant?.let { tc.engine.roster.Variants.byId(it) }?.let { variantShort(it) }
        return if (sub != null && !base.contains(sub)) "$base · $sub" else base
    }

    /** A side's Warband drop-down: each list with its cost and size, illegal ones greyed with "✖ <reason>". */
    fun warbandChoices(side: Int): List<Choice<String>> = listsOf(shownFactions[side]).map { r ->
        val problem = problemOf(r)
        Choice(
            r.name, displayName(r), note = summaryOf(r), enabled = problem == null, reason = problem?.let { "✖ $it" },
            group = templateOf(r)?.let { Tr.t("ui.template.${it.style}") } ?: Tr.t("ui.setup.group.own"), selected = r.name == names[side],
        )
    }

    /** The first side still without a legal warband; null when both are ready. */
    val missing: Int? get() = (0..1).firstOrNull { s -> roster(s)?.let { legal(it) } != true }
    val ready: Boolean get() = missing == null
}

/**
 * Warband vs warband (the simulator): two AIs play the scenario many times. APP-125: no page scrolling and no sideways chip rows; every choice
 * is a drop-down ([ChoiceBox]). Landscape: the match (Scenario, Format, Games) and ▶ Run on the left, the results in the middle (they scroll
 * inside their pane), both warbands on the right (Faction | Warband, then the AI style). Portrait: one column with the results pane taking
 * the height left. Below [fitsWithoutScroll] the page scrolls as a fallback.
 */
@Composable
fun SimScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    val handler = remember { Handler(Looper.getMainLooper()) }
    val st = remember { VersusState(Holder.data, RosterStore.pool(ctx)) }
    var running by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf("") }

    fun run() {
        val a = st.roster(0) ?: return
        val b = st.roster(1) ?: return
        running = true; result = ""
        val data = st.data
        val wa = Rosters.warband(data, a, "A"); val wb = Rosters.warband(data, b, "B")
        val sc = st.scenario; val pa = st.styles[0]; val pb = st.styles[1]; val n = st.games
        Thread {
            val text = try {
                Simulator.runBatch(data, wa, wb, n, System.nanoTime(), pa, pb, scenario = sc).format()
            } catch (e: Throwable) { Tr.t("ui.sim.failed", "why" to e.message) }
            handler.post { result = text; running = false }
        }.start()
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = lobbyIsWide(maxWidth, maxHeight)
        val scroll = !fitsWithoutScroll(maxWidth, maxHeight)
        val w = maxWidth
        ScreenFrame(Tr.t("ui.sim.title"), onBack) {
            val body = if (scroll) Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).height(if (wide) 312.dp else 560.dp) else Modifier.weight(1f).fillMaxWidth()
            Box(body) {
                if (wide) Row(Modifier.fillMaxSize().padding(8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Column(Modifier.width((w * 0.26f).coerceIn(180.dp, 260.dp)).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        ScenarioField(st, Modifier.fillMaxWidth())
                        FormatField(st, Modifier.fillMaxWidth())
                        GamesField(st, Modifier.fillMaxWidth())
                        Spacer(Modifier.weight(1f))
                        RunNote(st, running)
                        TacticalButton(if (running) Tr.t("ui.sim.running") else Tr.t("ui.sim.run"), { run() }, Modifier.fillMaxWidth().testTag("sim.run"), enabled = st.ready && !running)
                    }
                    Results(result, Modifier.weight(1f).fillMaxHeight())
                    Column(Modifier.width((w * 0.36f).coerceIn(240.dp, 400.dp)).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        SideFields(st, 0)
                        Spacer(Modifier.height(4.dp))
                        SideFields(st, 1)
                    }
                } else Column(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    ScenarioField(st, Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FormatField(st, Modifier.weight(1f))
                        GamesField(st, Modifier.weight(1f))
                    }
                    SideFields(st, 0)
                    SideFields(st, 1)
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(Modifier.weight(1f)) { RunNote(st, running) }
                        TacticalButton(if (running) Tr.t("ui.sim.running") else Tr.t("ui.sim.run"), { run() }, Modifier.testTag("sim.run"), enabled = st.ready && !running)
                    }
                    Results(result, Modifier.weight(1f).fillMaxWidth())
                }
            }
        }
    }
}

@Composable
private fun ScenarioField(st: VersusState, modifier: Modifier) = ChoiceBox(
    Tr.t("ui.setup.scenario"), shownName(st.scenario.name), SCENARIOS.map { Choice(it, shownName(it.name), selected = it === st.scenario) }, { st.scenario = it },
    modifier.testTag("sim.scenario"),
)

@Composable
private fun FormatField(st: VersusState, modifier: Modifier) = ChoiceBox(
    Tr.t("ui.ducatsPer"), st.format.label, Format.entries.map { Choice(it.key, it.label, selected = it == st.format) }, { st.ducats = it }, modifier,
)

@Composable
private fun GamesField(st: VersusState, modifier: Modifier) = ChoiceBox(
    Tr.t("ui.sim.games"), "${st.games}", listOf(100, 300, 1000).map { Choice(it, "$it", selected = it == st.games) }, { st.games = it }, modifier,
)

/** What is missing (amber), or the match about to run; a short line over ▶ Run. */
@Composable
private fun RunNote(st: VersusState, running: Boolean) {
    val miss = st.missing
    val text = when {
        miss != null -> Tr.t(if (miss == 0) "ui.sim.pickA" else "ui.sim.pickB")
        running -> Tr.t("ui.sim.runningLong")
        else -> Tr.t("ui.sim.nGames", "n" to st.games)
    }
    FitText(text, maxSp = 12.sp, minSp = 10.sp, maxLines = 2, color = if (miss != null) P.amber else P.bone, fontWeight = FontWeight.Bold, style = TIGHT)
}

/** One side: its heading (Warband A or B) with the list's cost and size, Faction | Warband, and its AI style. A tap on the heading shows the list. */
@Composable
private fun SideFields(st: VersusState, side: Int) {
    val r = st.roster(side)
    var info by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(Modifier.fillMaxWidth().let { m -> if (r != null) m.clickable { info = true } else m }, verticalAlignment = Alignment.CenterVertically) {
            Label(Tr.t(if (side == 0) "ui.sim.a" else "ui.sim.b"), Modifier.weight(1f))
            if (r != null) Text(st.summaryOf(r), color = if (st.legal(r)) P.gold else P.crimson, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, style = TIGHT)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            val faction = st.shownFactions[side]
            ChoiceBox(
                Tr.t("ui.setup.faction"), faction?.let { "${factionIcon(it)} ${factionName(it)}" } ?: Tr.t("ui.builder.chooseFaction"),
                st.factions.map { f -> Choice(f, "${factionIcon(f)} ${factionName(f)}", selected = f == faction) }, { st.pickFaction(side, it) },
                Modifier.weight(1f).testTag("sim.faction.$side"),
            )
            val none = faction != null && st.listsOf(faction).isEmpty()
            ChoiceBox(
                Tr.t("ui.setup.warband"),
                when {
                    none -> Tr.t("ui.setup.noneFit", "format" to st.format.label)
                    r != null -> st.displayName(r)
                    faction == null -> Tr.t("ui.builder.chooseFaction")
                    else -> Tr.t(if (side == 0) "ui.sim.pickA" else "ui.sim.pickB")
                },
                st.warbandChoices(side), { st.names[side] = it }, Modifier.weight(1f).testTag("sim.warband.$side"),
                valueColor = if (r != null && !st.legal(r)) P.crimson else P.bone,
            )
        }
        ChoiceBox(
            Tr.t("ui.setup.style"), styleName(st.styles[side]), STYLES.map { Choice(it, styleName(it), selected = it === st.styles[side]) }, { st.styles[side] = it },
            Modifier.fillMaxWidth().testTag("sim.style.$side"),
        )
    }
    if (info && r != null) AlertDialog(
        onDismissRequest = { info = false },
        confirmButton = { TextButton(onClick = { info = false }) { Text(Tr.t("ui.close")) } },
        text = { Column(Modifier.verticalScroll(rememberScrollState())) { WarbandCard(st.data, r, st.format, badge = if (r.name in st.sampleNames) Tr.t("ui.setup.template") else null) } },
    )
}

/** The results, or what this screen does while there are none; the only part that scrolls (inside its own pane). */
@Composable
private fun Results(result: String, modifier: Modifier) {
    Column(modifier.panel(false).verticalScroll(rememberScrollState()).testTag("sim.results").padding(10.dp)) {
        if (result.isEmpty()) Text(Tr.t("ui.sim.aboutHere"), color = P.ash, fontSize = 13.sp)
        else Text(result, fontFamily = FontFamily.Monospace, fontSize = 12.sp)
    }
}

