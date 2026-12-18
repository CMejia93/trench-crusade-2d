package tc.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import tc.engine.data.GameData
import tc.engine.i18n.Tr
import tc.engine.play.InteractiveSession
import tc.engine.roster.Format
import tc.engine.roster.Roster
import tc.engine.roster.Rosters
import tc.engine.roster.Template
import tc.engine.roster.Templates
import tc.engine.sim.MapLayout
import tc.engine.sim.Maps
import tc.engine.sim.Scenario
import tc.engine.sim.Terrain

/** Ready-made warbands so there is always something to pick, including as the AI's opponent (now in the engine, `Samples`, APP-14). */
internal val SAMPLE_WARBANDS: List<tc.engine.roster.Roster> get() = tc.engine.roster.Templates.rosters(Holder.data)

/** The lobby gets its three-pane landscape layout on a wide screen (APP-16): landscape and at least 600 dp wide, or 840 dp wide in any shape. */
internal fun lobbyIsWide(w: Dp, h: Dp) = (w > h && w >= 600.dp) || w >= 840.dp

/**
 * The Skirmish screen's choices, shared by the portrait and the landscape layout (APP-16). Kept in [Holder] while the player visits the warband
 * builder ([save]) and restored from there; APP-113: [save] also remembers them across restarts ([Settings.saveSetup]).
 */
internal class SetupState(val data: GameData, val all: List<Roster>) {
    var scenario by mutableStateOf(Holder.setupScenario)
    /** The table picked; null = the scenario's own. */
    var mapId by mutableStateOf(Holder.setupMapId)
    var ducats by mutableStateOf(Holder.setupDucats)
    var style by mutableStateOf(Holder.setupStyle)
    /** The match format picked (APP-72); [ducats] is its stored key. */
    val format: Format get() = Format.byKey(ducats) ?: Format.F700
    var manual by mutableStateOf(Holder.setupManual)
    /** APP-113: your edge, left, right or rolled at Start. */
    var edge by mutableStateOf(Holder.setupEdge)
    var mineName by mutableStateOf(Holder.setupMine)
    /** The opponent's warband, or [RANDOM] (APP-113): drawn at Start from [randomPool]. */
    var theirName by mutableStateOf(Holder.setupTheirs)
    /** With a random opponent: the faction it is drawn from; null = any faction. */
    var theirFaction by mutableStateOf(Holder.setupTheirFaction)
    /** The validator's diagnostics drawn over the table preview (APP-113: offered only with Options > Developer > Map analysis). */
    var analysis by mutableStateOf(false)
    val sampleNames = SAMPLE_WARBANDS.map { it.name }.toSet()

    val mine: Roster? get() = all.firstOrNull { it.name == mineName }
    /** The opponent picked by name; null while none is, or when it is [random]. */
    val theirs: Roster? get() = if (random) null else all.firstOrNull { it.name == theirName }
    val random: Boolean get() = theirName == RANDOM

    /** APP-123: the faction each side's Faction drop-down shows (your list's faction, the opponent's, or the faction a random opponent is drawn from). */
    var mineFaction by mutableStateOf(mine?.let { factionOf(data, it) })
    var theirShownFaction by mutableStateOf(if (random) theirFaction else theirs?.let { factionOf(data, it) })

    /** The factions that have at least one warband in the pool, by their shown name. */
    val factions: List<String> = all.mapNotNull { factionOf(data, it) }.distinct().sortedBy { factionName(it) }
    private val templates: Map<String, Template> = Templates.all(data).associateBy { Templates.PREFIX + it.name }
    fun templateOf(r: Roster): Template? = templates[r.name]

    /**
     * APP-123 step 1: what stops a warband in the current format (the first blocking problem; null = legal), worked out once per warband and
     * format. Before APP-123 every warband card ran a full `validate` on every recomposition (up to 48 a faction), which made the folds slow.
     * The pool is fixed for the life of this state (a new state is built when the screen is opened again, after the Builder).
     */
    fun problemOf(r: Roster): String? {
        val key = r.name to format
        if (key !in problems) { validations++; problems[key] = legality(data, r, format).first.firstOrNull() }
        return problems[key]
    }
    private val problems = HashMap<Pair<String, Format>, String?>()
    /** How many warbands were validated, for the cache test. */
    internal var validations = 0
        private set
    fun legal(r: Roster) = problemOf(r) == null
    /** APP-123 step 1: whether the warband of that name is legal in the current format (cached; false when it is not in the pool). */
    fun legalFor(name: String): Boolean = all.firstOrNull { it.name == name }?.let { legal(it) } ?: false

    private val costs = HashMap<String, String>()
    /** "355 ◈ · 9 models" (with Glory when it costs any), cached per warband. */
    fun summaryOf(r: Roster): String = costs.getOrPut(r.name) {
        val cost = runCatching { Rosters.cost(data, r) }.getOrDefault(0)
        val glory = runCatching { Rosters.gloryCost(data, r) }.getOrDefault(0)
        priceText(cost, glory) + " · " + Tr.n("ui.n.model", r.size)
    }

    /** The warbands of [faction] that fit the format: your own first (by name), then the templates, Elite before Horde (file order within each). */
    fun listsOf(faction: String?): List<Roster> {
        val of = all.filter { faction != null && factionOf(data, it) == faction && format.fits(it) }
        val (templ, own) = of.partition { templateOf(it) != null }
        return own.sortedBy { it.name.lowercase() } + templ.sortedBy { if (templateOf(it)!!.style == "elite") 0 else 1 }
    }

    private var poolKey: Triple<Format, String?, String?>? = null
    private var poolCache: List<Roster> = emptyList()
    /** The warbands a random opponent is drawn from (Quick match's pool rule, `QuickMatch.opponents`); cached, as validating the pool is not free. */
    val randomPool: List<Roster> get() {
        val key = Triple(format, theirFaction, mineName)
        if (key != poolKey) { poolCache = tc.engine.play.QuickMatch.opponents(data, all, format, theirFaction, mine); poolKey = key }
        return poolCache
    }
    /** The opponent's side is settled: a warband picked, or random with at least one to draw from. */
    val theirsChosen: Boolean get() = if (random) randomPool.isNotEmpty() else theirs != null
    val ownMap: MapLayout get() = Maps.byId(scenario.mapId ?: "") ?: Maps.village
    /** The map: the scenario's own unless another that suits the scenario is picked. */
    val picked: MapLayout? get() = mapId?.let { Maps.byId(it) }?.takeIf { scenario.misfit(it) == null && it.id != scenario.mapId }
    val shownMap: MapLayout get() = picked ?: ownMap
    val play: Scenario get() = picked?.let { scenario.withMap(it) } ?: scenario
    /** Tables built for the chosen game mode, other than its own; the others can still be played where the scenario's objectives fit. */
    val suited: List<MapLayout> get() = Maps.madeFor(scenario.id).filter { it.id != ownMap.id && scenario.misfit(it) == null }
    val rest: List<MapLayout> get() = Maps.all.filter { it.id != ownMap.id && it !in suited }

    /** What still stops the match, and which warband side it is on (null side: none); null when the match can start. */
    val missing: Pair<String, Int?>? get() {
        val m = mine; val t = theirs
        return when {
            m == null -> Tr.t("ui.setup.pickMine") to 0
            !legal(m) -> Tr.t("ui.setup.mineIllegal", "format" to format.label) to 0
            random -> if (randomPool.isEmpty()) Tr.t("ui.setup.randomNone", "format" to format.label) to 1 else null
            t == null -> Tr.t("ui.setup.pickTheirs") to 1
            !legal(t) -> Tr.t("ui.setup.theirsIllegal", "format" to format.label) to 1
            else -> null
        }
    }
    val ready: Boolean get() = missing == null

    /** The opponent as the screen names it: its name without the template prefix, or "🎲 random" and the faction. */
    val theirLabel: String? get() = if (random) theirFaction?.let { Tr.t("ui.setup.randomOf", "faction" to factionName(it)) } ?: Tr.t("ui.setup.randomAny")
        else theirName?.removePrefix(Templates.PREFIX)

    /** APP-123: a Faction drop-down pick. Your warband is cleared when it is of another faction; a random opponent of one faction follows it. */
    fun pickFaction(side: Int, f: String) {
        if (side == 0) {
            mineFaction = f
            if (mine?.let { factionOf(data, it) } != f) mineName = null
        } else {
            theirShownFaction = f
            if (random) { if (theirFaction != null) theirFaction = f }
            else if (theirs?.let { factionOf(data, it) } != f) theirName = null
        }
    }

    /**
     * APP-123 step 3: a side's Warband drop-down. The opponent's starts with "🎲 Random, any faction" and "🎲 Random <faction>"; then the lists that
     * fit the format, yours first, then the templates grouped Elite / Horde with their sublist in the name. A list that is not legal is greyed
     * with the reason. Each choice's value is what picking it does.
     */
    fun warbandChoices(side: Int): List<Choice<() -> Unit>> {
        val faction = if (side == 0) mineFaction else theirShownFaction
        val current = if (side == 0) mineName else theirName
        val randoms: List<Choice<() -> Unit>> = if (side == 0) emptyList() else listOfNotNull(
            Choice<() -> Unit>({ theirName = RANDOM; theirFaction = null }, Tr.t("ui.setup.randomAny"), selected = random && theirFaction == null),
            faction?.let { f -> Choice<() -> Unit>({ theirName = RANDOM; theirFaction = f }, Tr.t("ui.setup.randomOf", "faction" to factionName(f)), selected = random && theirFaction == f) },
        )
        return randoms + listsOf(faction).map { r ->
            val t = templateOf(r)
            val problem = problemOf(r)
            Choice<() -> Unit>(
                { if (side == 0) { mineName = r.name } else { theirName = r.name } },
                displayName(r), note = summaryOf(r), enabled = problem == null, reason = problem?.let { "✖ $it" },
                group = t?.let { Tr.t("ui.template.${it.style}") } ?: Tr.t("ui.setup.group.own"), selected = r.name == current,
            )
        }
    }

    /** A warband as the drop-downs name it: without the template prefix, a template's sublist after it. */
    fun displayName(r: Roster): String {
        val base = r.name.removePrefix(Templates.PREFIX)
        val sub = templateOf(r)?.variant?.let { tc.engine.roster.Variants.byId(it) }?.let { variantShort(it) }
        return if (sub != null && !base.contains(sub)) "$base · $sub" else base
    }

    /** What the side's Warband field shows: the list's name, the random draw, or what to do. */
    fun warbandValue(side: Int): String = when {
        side == 0 -> mine?.let { displayName(it) } ?: if (mineFaction == null) Tr.t("ui.builder.chooseFaction") else Tr.t("ui.setup.pickMine")
        random -> theirLabel ?: ""
        else -> theirs?.let { displayName(it) } ?: if (theirShownFaction == null) Tr.t("ui.builder.chooseFaction") else Tr.t("ui.setup.pickTheirs")
    }

    /** APP-113 step 8: your warband and the opponent's change places (not while the opponent is random). */
    fun swap() {
        if (!random) { val m = mineName; mineName = theirName; theirName = m; val f = mineFaction; mineFaction = theirShownFaction; theirShownFaction = f }
    }

    fun save() {
        Holder.setupScenario = scenario; Holder.setupMapId = mapId; Holder.setupDucats = ducats; Holder.setupStyle = style
        Holder.setupManual = manual; Holder.setupEdge = edge; Holder.setupMine = mineName; Holder.setupTheirs = theirName; Holder.setupTheirFaction = theirFaction
        Settings.saveSetup(SetupPick.ofHolder())
    }

    /** The opponent and your side for one match: a random opponent is drawn and a random edge rolled with [rng] (APP-113). Call only when [ready]. */
    fun drawn(rng: kotlin.random.Random): Pair<Roster, Int> {
        val opp = if (random) tc.engine.play.QuickMatch.drawOpponent(data, all, format, theirFaction, mine, rng)!! else theirs!!
        val humanSide = when (edge) { Edge.LEFT -> 0; Edge.RIGHT -> 1; Edge.RANDOM -> rng.nextInt(2) }
        return opp to humanSide
    }

    fun session(): InteractiveSession {
        val (opp, humanSide) = drawn(kotlin.random.Random(System.nanoTime()))
        return Settings.applyTo(
            InteractiveSession(data, Rosters.warband(data, mine!!, "You"), Rosters.warband(data, opp, "AI"), play, System.nanoTime(), humanSide, style, manual, blessingPrompts = true),
        )
    }
}

/**
 * APP-123 step 5: a lineup that fits one line: "2× Praetor, 3× Hell Knight +4". As many whole names as [fits] allows, then "+N" for the rest;
 * a name is never cut. With room for none, the first name alone (the text shrinks to fit).
 */
internal fun lineupShort(names: List<String>, fits: (String) -> Boolean): String {
    for (k in names.size downTo 1) {
        val text = names.take(k).joinToString(", ") + if (k < names.size) " +${names.size - k}" else ""
        if (fits(text)) return text
    }
    return names.firstOrNull()?.let { if (names.size > 1) "$it +${names.size - 1}" else it } ?: ""
}

/** The lineup as short names in the order of the data: "2× Praetor". */
internal fun lineupNames(data: GameData, r: Roster): List<String> =
    r.models.filterValues { it > 0 }.entries.sortedBy { data.models.keys.indexOf(it.key.substringBefore('+')) }.map { (k, n) ->
        "${n}× " + (runCatching { data.model(k) }.getOrNull()?.name?.let(::shownName) ?: k)
    }

/** APP-123: which drop-downs are open, so the missing-item note can open the one it names. */
internal class SetupOpen {
    val mineFaction = mutableStateOf(false)
    val mineList = mutableStateOf(false)
    val theirFaction = mutableStateOf(false)
    val theirList = mutableStateOf(false)
    /** Opens [side]'s Warband drop-down, or its Faction drop-down while no faction is chosen. */
    fun side(st: SetupState, side: Int) {
        if (side == 0) (if (st.mineFaction == null) mineFaction else mineList).value = true
        else (if (st.theirShownFaction == null && !st.random) theirFaction else theirList).value = true
    }
}

/**
 * Skirmish (APP-123, docs/plans/2026-12-18-app-122-menus-without-scrolling.md): the whole match setup on one screen with no scrolling, in
 * landscape (three panes, ▶ Start in the top bar) and portrait (one column, the map taking the height left, ▶ Start in a bottom bar). Every
 * choice is a drop-down ([ChoiceBox]); warbands are picked by Faction, then Warband. Warbands are only listed here, never edited: ✎ Builder
 * takes the player to the builder and brings them back here once a warband is saved. Below [fitsWithoutScroll] the page scrolls as a fallback.
 */
@Composable
fun SetupScreen(onBack: () -> Unit, onOpenBuilder: () -> Unit, onStart: (InteractiveSession) -> Unit) {
    val ctx = LocalContext.current
    val st = remember { SetupState(Holder.data, RosterStore.pool(ctx)) }
    val open = remember { SetupOpen() }
    val builder = { st.save(); onOpenBuilder() }
    val start = { st.save(); onStart(st.session()) }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = lobbyIsWide(maxWidth, maxHeight)
        val scroll = !fitsWithoutScroll(maxWidth, maxHeight)
        val width = maxWidth
        // APP-110: the frame's ← (and the system Back) saves the choices first, as the builder does; APP-123: landscape has Start in the top bar
        ScreenFrame(Tr.t("ui.setup.title"), onBack = { st.save(); onBack() }, actions = { if (wide) TopBarStart(st, start) { open.side(st, it) } }) {
            val body = if (scroll) Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).height(if (wide) 312.dp else 592.dp) else Modifier.weight(1f).fillMaxWidth()
            Box(body) {
                if (wide) SetupLandscape(st, open, builder, width) else SetupPortrait(st, open, builder, start)
            }
        }
    }
}

/** Landscape: the missing-item note in amber (a tap opens that drop-down) and ▶ Start, at the right of the top bar. */
@Composable
private fun RowScope.TopBarStart(st: SetupState, onStart: () -> Unit, onShowSide: (Int) -> Unit) {
    val miss = st.missing
    if (miss != null) FitText(
        miss.first, maxSp = 12.sp, minSp = 10.sp, maxLines = 2, color = P.amber, fontWeight = FontWeight.Bold, style = TIGHT,
        modifier = Modifier.widthIn(max = 260.dp).let { m -> miss.second?.let { s -> m.clickable { onShowSide(s) } } ?: m },
    )
    TacticalButton(Tr.t("ui.setup.start"), onStart, enabled = miss == null)
}

@Composable
private fun SetupLandscape(st: SetupState, open: SetupOpen, onBuilder: () -> Unit, width: Dp) {
    Row(Modifier.fillMaxSize().padding(8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        // match pane: what kind of game, on which table
        Column(Modifier.width((width * 0.28f).coerceIn(200.dp, 280.dp)).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                ScenarioBox(st, Modifier.weight(1f)); ScenarioInfo(st)
            }
            val brief = remember(st.scenario, Settings.lang) { tc.engine.sim.ScenarioBrief.lines(st.scenario) }
            brief.firstOrNull()?.let { FitText(it, maxSp = 12.sp, minSp = 10.sp, maxLines = 2, color = P.ash, style = TIGHT) }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { FormatBox(st, Modifier.weight(1f)); StyleBox(st, Modifier.weight(1f)) }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { DeployBox(st, Modifier.weight(1f)); EdgeBox(st, Modifier.weight(1f)) }
            TableBox(st, Modifier.fillMaxWidth())
        }
        // the map, as large as the pane allows
        MapPane(st, Modifier.weight(1f).fillMaxHeight())
        // warbands: both sides at once
        Column(Modifier.width((width * 0.34f).coerceIn(230.dp, 340.dp)).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            SideBlock(st, open, 0, onBuilder)
            SideBlock(st, open, 1, onBuilder)
        }
    }
}

/** Landscape: one side's header (You with ✎ Builder, AI with ⇄ swap), its Faction and Warband drop-downs, and the two-line summary. */
@Composable
private fun SideBlock(st: SetupState, open: SetupOpen, side: Int, onBuilder: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(Modifier.fillMaxWidth().height(40.dp), verticalAlignment = Alignment.CenterVertically) {
            Label(Tr.t(if (side == 0) "ui.setup.you" else "ui.setup.ai"), Modifier.weight(1f))
            if (side == 0) LinkText(Tr.t("ui.setup.builderShort"), true, onBuilder)
            else LinkText(Tr.t("ui.setup.swap"), !st.random && (st.mineName != null || st.theirName != null)) { st.swap() }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FactionBox(st, open, side, Tr.t("ui.setup.faction"), Modifier.weight(1f))
            WarbandBox(st, open, side, Tr.t("ui.setup.warband"), Modifier.weight(1f))
        }
        WarbandSummary(st, side)
    }
}

/** A gold text action in a header row, 40 dp tall. */
@Composable
private fun LinkText(text: String, enabled: Boolean, onClick: () -> Unit) =
    Box(Modifier.height(40.dp).clickable(enabled = enabled, role = Role.Button, onClick = onClick).padding(horizontal = 6.dp), contentAlignment = Alignment.Center) {
        Text(text, color = if (enabled) P.gold else P.muted, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }

@Composable
private fun SetupPortrait(st: SetupState, open: SetupOpen, onBuilder: () -> Unit, onStart: () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).fillMaxWidth().padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                ScenarioBox(st, Modifier.weight(1f)); ScenarioInfo(st); TableBox(st, Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { FormatBox(st, Modifier.weight(1f)); StyleBox(st, Modifier.weight(1f)) }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { DeployBox(st, Modifier.weight(1f)); EdgeBox(st, Modifier.weight(1f)) }
            MapPane(st, Modifier.weight(1f).fillMaxWidth())
            SideRow(st, open, 0, "✎", Tr.t("ui.setup.builderShort"), true, onBuilder)
            SideRow(st, open, 1, "⇄", Tr.t("ui.setup.swap"), !st.random && (st.mineName != null || st.theirName != null)) { st.swap() }
        }
        BottomBar(st, onStart) { open.side(st, it) }
    }
}

/** Portrait: one side on one row: Faction (labelled You or AI), Warband (labelled with its cost and size), and a 48 dp action. */
@Composable
private fun SideRow(st: SetupState, open: SetupOpen, side: Int, icon: String, iconDesc: String, iconEnabled: Boolean, onIcon: () -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        FactionBox(st, open, side, Tr.t(if (side == 0) "ui.setup.you" else "ui.setup.ai"), Modifier.weight(1f))
        val r = if (side == 0) st.mine else st.theirs
        val label = r?.let { st.summaryOf(it) } ?: if (side == 1 && st.random) Tr.n("ui.setup.random.pool", st.randomPool.size) else Tr.t("ui.setup.warband")
        WarbandBox(st, open, side, label, Modifier.weight(1.3f))
        Box(
            Modifier.size(48.dp).clip(CircleShape).clickable(enabled = iconEnabled, role = Role.Button, onClick = onIcon).semantics { contentDescription = iconDesc },
            contentAlignment = Alignment.Center,
        ) { Text(icon, color = if (iconEnabled) P.gold else P.muted, fontSize = 20.sp, fontWeight = FontWeight.Bold) }
    }
}

/** Portrait: the missing-item note (a tap opens that drop-down) or the match in one line, and ▶ Start; part of the column, never over content. */
@Composable
private fun BottomBar(st: SetupState, onStart: () -> Unit, onShowSide: (Int) -> Unit) {
    val miss = st.missing
    Row(
        Modifier.fillMaxWidth().panel(false).let { m -> miss?.second?.let { s -> m.clickable { onShowSide(s) } } ?: m }.padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        val sum = miss?.first ?: Tr.t("ui.setup.versus", "a" to (st.mineName?.removePrefix(Templates.PREFIX) ?: ""), "b" to (st.theirLabel ?: ""))
        FitText(sum, maxSp = 13.sp, minSp = 10.sp, maxLines = 2, color = if (miss != null) P.amber else P.bone, fontWeight = FontWeight.Bold, style = TIGHT, modifier = Modifier.weight(1f))
        TacticalButton(Tr.t("ui.setup.start"), onStart, enabled = miss == null)
    }
}

@Composable
private fun ScenarioBox(st: SetupState, modifier: Modifier) = ChoiceBox(
    Tr.t("ui.setup.scenario"), shownName(st.scenario.name),
    SCENARIOS.map { sc -> Choice(sc, shownName(sc.name), selected = sc === st.scenario) }, { st.scenario = it }, modifier,
)

/** ⓘ next to the Scenario field: the scenario's brief in a dialog. */
@Composable
private fun ScenarioInfo(st: SetupState) {
    var show by remember { mutableStateOf(false) }
    val desc = Tr.t("ui.setup.brief")
    Box(
        Modifier.size(40.dp, 48.dp).clickable(role = Role.Button) { show = true }.semantics { contentDescription = desc },
        contentAlignment = Alignment.Center,
    ) { Text("ⓘ", color = P.gold, fontSize = 18.sp, fontWeight = FontWeight.Bold) }
    if (show) {
        val lines = remember(st.scenario, Settings.lang) { tc.engine.sim.ScenarioBrief.lines(st.scenario) }
        AlertDialog(
            onDismissRequest = { show = false },
            confirmButton = { TextButton(onClick = { show = false }) { Text(Tr.t("ui.close")) } },
            title = { Text(shownName(st.scenario.name)) },
            text = { Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) { lines.forEach { Text("· $it", color = P.bone, fontSize = 13.sp) } } },
        )
    }
}

@Composable
private fun FormatBox(st: SetupState, modifier: Modifier) = ChoiceBox(
    Tr.t("ui.setup.format"), st.format.label,
    Format.entries.map { f -> Choice(f.key, f.label, selected = st.format == f) }, { st.ducats = it }, modifier,
)

/** The AI styles, each with one line on what it does (APP-113 step 3). */
@Composable
private fun StyleBox(st: SetupState, modifier: Modifier) = ChoiceBox(
    Tr.t("ui.setup.style"), styleName(st.style).replaceFirstChar { it.uppercase() },
    STYLES.map { s -> Choice(s, styleName(s).replaceFirstChar { it.uppercase() }, note = styleNote(s), selected = st.style === s) }, { st.style = it }, modifier,
)

/** APP-113 step 6: deployment, by hand or automatic. */
@Composable
private fun DeployBox(st: SetupState, modifier: Modifier) = ChoiceBox(
    Tr.t("ui.setup.deployment"), Tr.t(if (st.manual) "ui.setup.deploy.hand" else "ui.setup.deploy.auto"),
    listOf(Choice(true, Tr.t("ui.setup.deploy.hand"), selected = st.manual), Choice(false, Tr.t("ui.setup.deploy.auto"), selected = !st.manual)), { st.manual = it }, modifier,
)

/** APP-113 step 6: your edge, left, right, or rolled at Start. */
@Composable
private fun EdgeBox(st: SetupState, modifier: Modifier) {
    fun name(e: Edge) = Tr.t("ui.setup.edge." + e.name.lowercase())
    ChoiceBox(Tr.t("ui.setup.edge"), name(st.edge), Edge.entries.map { e -> Choice(e, name(e), selected = st.edge == e) }, { st.edge = it }, modifier)
}

/** The table: ★ tables built for the scenario first, then the others, greyed with the reason when terrain lies on an objective. */
@Composable
private fun TableBox(st: SetupState, modifier: Modifier) {
    val misfit = Tr.t("ui.setup.misfit", "scenario" to shownName(st.scenario.name))
    val options = listOf(Choice<String?>(null, "★ ${shownName(st.ownMap.name)}", selected = st.picked == null)) +
        st.suited.map { l -> Choice<String?>(l.id, "★ ${shownName(l.name)}", selected = st.picked?.id == l.id) } +
        st.rest.map { l -> Choice<String?>(l.id, shownName(l.name), enabled = st.scenario.misfit(l) == null, reason = misfit, selected = st.picked?.id == l.id) }
    ChoiceBox(Tr.t("ui.setup.table"), (if (st.scenario.id in st.shownMap.madeFor) "★ " else "") + shownName(st.shownMap.name), options, { st.mapId = it }, modifier)
}

@Composable
private fun FactionBox(st: SetupState, open: SetupOpen, side: Int, label: String, modifier: Modifier) {
    val current = if (side == 0) st.mineFaction else st.theirShownFaction
    ChoiceBox(
        label, current?.let { "${factionIcon(it)} ${factionName(it)}" } ?: Tr.t("ui.builder.chooseFaction"),
        st.factions.map { f -> Choice(f, "${factionIcon(f)} ${factionName(f)}", selected = f == current) }, { st.pickFaction(side, it) }, modifier,
        open = if (side == 0) open.mineFaction else open.theirFaction,
    )
}

@Composable
private fun WarbandBox(st: SetupState, open: SetupOpen, side: Int, label: String, modifier: Modifier) {
    val faction = if (side == 0) st.mineFaction else st.theirShownFaction
    // only built when the list opens or a pick changes: legality and costs are cached in the state (APP-123 step 1)
    val choices = st.warbandChoices(side)
    val none = faction != null && st.listsOf(faction).isEmpty() && !(side == 1 && st.random)
    ChoiceBox(
        label, if (none) Tr.t("ui.setup.noneFit", "format" to st.format.label) else st.warbandValue(side), choices, { it() }, modifier,
        valueColor = if ((if (side == 0) st.mine else st.theirs)?.let { st.legal(it) } == false) P.crimson else P.bone,
        open = if (side == 0) open.mineList else open.theirList,
    )
}

/** APP-123 step 5: "<cost> ◈ · <n> models" and as many whole names of the lineup as fit one line; a tap shows the whole warband. */
@Composable
private fun WarbandSummary(st: SetupState, side: Int) {
    val r = if (side == 0) st.mine else st.theirs
    var info by remember { mutableStateOf(false) }
    Column(
        Modifier.fillMaxWidth().let { m -> if (r != null) m.clickable { info = true } else m }.padding(horizontal = 4.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        when {
            r != null -> {
                Text(st.summaryOf(r), color = if (st.legal(r)) P.gold else P.crimson, fontSize = 12.sp, lineHeight = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, style = TIGHT)
                val names = remember(r, Settings.lang) { lineupNames(st.data, r) }
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    val measurer = rememberTextMeasurer()
                    val style = TextStyle(fontSize = 12.sp)
                    val maxPx = constraints.maxWidth
                    val text = remember(names, maxPx) { lineupShort(names) { measurer.measure(it, style, maxLines = 1, softWrap = false).size.width <= maxPx } }
                    Text(text, color = P.ash, fontSize = 12.sp, lineHeight = 15.sp, maxLines = 1, softWrap = false, overflow = TextOverflow.Clip, style = TIGHT)
                }
            }
            side == 1 && st.random -> Text(Tr.n("ui.setup.random.pool", st.randomPool.size), color = P.ash, fontSize = 12.sp, lineHeight = 15.sp, maxLines = 2, style = TIGHT)
            else -> {}
        }
    }
    if (info && r != null) AlertDialog(
        onDismissRequest = { info = false },
        confirmButton = { TextButton(onClick = { info = false }) { Text(Tr.t("ui.close")) } },
        text = { Column(Modifier.verticalScroll(rememberScrollState())) { WarbandCard(st.data, r, st.format, badge = if (r.name in st.sampleNames) Tr.t("ui.setup.template") else null) } },
    )
}

/** The map preview as large as [modifier] allows, with ⓘ (⚠ when the scenario has advice for this table) for the table's notes. */
@Composable
private fun MapPane(st: SetupState, modifier: Modifier) {
    var about by remember { mutableStateOf(false) }
    if (about) AboutTableDialog(st) { about = false }
    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        val b = remember(st.shownMap) { Maps.board(st.shownMap) }
        Box(Modifier.heightIn(max = maxHeight).widthIn(max = maxWidth).aspectRatio(b.width.toFloat() / b.height, matchHeightConstraintsFirst = true).testTag("setup.map")) {
            MapPreview(st.shownMap, st.scenario, st.analysis && Settings.mapAnalysis, Modifier.fillMaxSize())
            val advice = st.scenario.advice(st.shownMap) != null
            val desc = Tr.t("ui.setup.aboutTitle")
            Box(
                Modifier.align(Alignment.TopEnd).size(44.dp).clickable(role = Role.Button) { about = true }.semantics { contentDescription = desc },
                contentAlignment = Alignment.Center,
            ) {
                Box(Modifier.size(28.dp).clip(CircleShape).background(P.bg.copy(alpha = 0.75f)), contentAlignment = Alignment.Center) {
                    Text(if (advice) "⚠" else "ⓘ", color = if (advice) P.amber else P.gold, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

/** Chips in a wrapping block (landscape panes) or one sideways-scrolling row (portrait, as before). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ChipRow(wrap: Boolean, content: @Composable () -> Unit) {
    if (wrap) FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(0.dp)) { content() }
    else Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) { content() }
}

/** A lobby chip: at least a 48 dp touch target. */
@Composable
internal fun LobbyChip(text: String, selected: Boolean, onClick: () -> Unit, enabled: Boolean = true, color: Color = P.brass) =
    Chip(text, selected, onClick, color = color, enabled = enabled, modifier0 = Modifier.minimumInteractiveComponentSize())

/** The chosen table's name, scene, layout and size, with the scenario's advice. */
@Composable
private fun TableNotes(st: SetupState) {
    val m = st.shownMap
    Text((if (st.scenario.id in m.madeFor) "★ " else "") + shownName(m.name), color = P.bone, fontSize = 14.sp, fontWeight = FontWeight.Bold)
    if (m.scene.isNotEmpty()) Text(m.scene, color = P.bone, fontSize = 13.sp)
    if (m.logic.isNotEmpty()) Text(Tr.t("ui.setup.layout", "text" to m.logic), color = P.ash, fontSize = 12.sp)
    else Text(m.blurb, color = P.ash, fontSize = 12.sp)
    Text(Tr.t("ui.setup.size", "w" to Maps.PLAY, "h" to Maps.H, "levels" to (m.levels.joinToString(", ") { "$it\"" })), color = P.ash, fontSize = 12.sp)
    st.scenario.advice(m)?.let { Text("⚠ $it", color = P.amber, fontSize = 12.sp) }
    st.rest.filter { st.scenario.misfit(it) != null }.takeIf { it.isNotEmpty() }?.let { off ->
        Text(Tr.t("ui.setup.greyed", "scenario" to shownName(st.scenario.name), "tables" to (off.joinToString { shownName(it.name) })), color = P.ash, fontSize = 12.sp)
    }
}

@Composable
private fun AboutTableDialog(st: SetupState, onClose: () -> Unit) {
    AlertDialog(
        onDismissRequest = onClose,
        confirmButton = { TextButton(onClick = onClose) { Text(Tr.t("ui.close")) } },
        title = { Text(Tr.t("ui.setup.aboutTitle")) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                TableNotes(st)
                if (Settings.mapAnalysis) { AnalysisSwitch(st); AnalysisReport(st) }
            }
        },
    )
}

@Composable
private fun AnalysisSwitch(st: SetupState) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Switch(checked = st.analysis, onCheckedChange = { st.analysis = it }); Spacer(Modifier.width(8.dp))
        Text(Tr.t("ui.setup.analysis"), fontSize = 13.sp)
    }
}

/** The validator's report for the chosen table, when Tr.t("ui.setup.analysis") is on. */
@Composable
private fun AnalysisReport(st: SetupState) {
    val r = analysisOf(st.shownMap, st.analysis && Settings.mapAnalysis) ?: return
    Text(if (r.hardPass) Tr.t("ui.setup.quality", "score" to Tr.num(r.score, 0)) else Tr.t("ui.setup.fails", "list" to r.hardFailures.joinToString { it.id }), color = if (r.hardPass) P.moss else P.crimson, fontSize = 12.sp, fontWeight = FontWeight.Bold)
    for (cat in r.categories) Text("${cat.name} ${Tr.pct(cat.score, 0)} — ${cat.notes.joinToString("; ")}", color = P.ash, fontSize = 12.sp)
    Text(Tr.t("ui.setup.analysis.key"), color = P.ash, fontSize = 12.sp)
}

@Composable
private fun analysisOf(layout: MapLayout, on: Boolean) = remember(layout, on) {
    if (!on) null else (Maps.generatedPresets.firstOrNull { it.id == layout.id }?.let { Maps.generate(it).report } ?: tc.engine.sim.MapValidator.validate(layout))
}

/**
 * Warband vs warband's picker (Skirmish has its own drop-downs since APP-123; APP-125 replaces this one): pick a faction first, then one of its
 * warbands (only those that fit [format]; illegal ones are listed but cannot be chosen). [compact]: the narrow pane's cards and faction dropdown.
 */
@Composable
internal fun WarbandPicker(
    data: tc.engine.data.GameData, all: List<Roster>, format: Format, selected: String?, sampleNames: Set<String>, compact: Boolean = false,
    onPick: (String?) -> Unit,
) {
    val factions = remember(all) { all.map { (factionOf(data, it) ?: "?") }.distinct().sorted() }
    var faction by remember { mutableStateOf(all.firstOrNull { it.name == selected }?.let { (factionOf(data, it) ?: "?") }) }
    val choose: (String) -> Unit = { f ->
        faction = f
        if (all.firstOrNull { it.name == selected }?.let { (factionOf(data, it) ?: "?") } != f) onPick(null)
    }
    if (compact) FactionDropdown(factions, faction, choose) else FactionFilter(factions, faction, choose)
    if (faction == null) Text(Tr.t("ui.setup.factionFirst"), color = P.ash, fontSize = 12.sp)
    // BUILDER-16: the templates of a faction (up to 48) are narrowed by style and subfaction; APP-72: only warbands that fit the format are listed
    val filter = remember(format) { TemplateFilter() }
    val ofFaction = all.filter { (factionOf(data, it) ?: "?") == faction && format.fits(it) }
    if (faction != null && ofFaction.isEmpty()) Text(Tr.t("ui.setup.noneFit", "format" to format.label), color = P.ash, fontSize = 12.sp)
    val templates = ofFaction.mapNotNull { r -> tc.engine.roster.Templates.named(data, r.name)?.let { r to it } }
    if (templates.isNotEmpty()) TemplateFilterChips(filter, templates.map { it.second }, wrap = compact, sizes = false)
    ofFaction.filter { r -> templates.firstOrNull { it.first === r }?.second?.let { filter.matches(it) } ?: true }.forEach { r ->
        val ok = Rosters_ok(data, r, format)
        WarbandCard(data, r, format, selected = r.name == selected, onClick = if (ok) ({ onPick(r.name) }) else null, badge = if (r.name in sampleNames) Tr.t("ui.setup.template") else null, compact = compact)
    }
}

/** BUILDER-16: which templates a list shows: a game size (700, 800, 900 flex), a style (elite, horde) and a subfaction ("" for the standard list); null = all. */
internal class TemplateFilter(category: Int? = null) {
    var category by mutableStateOf(category)
    var style by mutableStateOf<String?>(null)
    var sub by mutableStateOf<String?>(null)
    fun matches(t: tc.engine.roster.Template) = (category == null || t.category == category) && (style == null || t.style == style) && (sub == null || (t.variant ?: "") == sub)
}

/** The template filters: size, style and, when the faction has templates of more than one subfaction, the subfaction. */
@Composable
internal fun TemplateFilterChips(f: TemplateFilter, templates: List<tc.engine.roster.Template>, wrap: Boolean, sizes: Boolean = true) {
    if (sizes) ChipRow(wrap) {
        LobbyChip(Tr.t("ui.setup.allSizes"), f.category == null, { f.category = null })
        tc.engine.roster.Templates.CATEGORIES.forEach { c -> LobbyChip(if (c == 900) "900 flex" else "$c", f.category == c, { f.category = c }) }
    }
    ChipRow(wrap) {
        LobbyChip(Tr.t("ui.setup.anyStyle"), f.style == null, { f.style = null })
        LobbyChip(Tr.t("ui.template.elite"), f.style == "elite", { f.style = "elite" })
        LobbyChip(Tr.t("ui.template.horde"), f.style == "horde", { f.style = "horde" })
    }
    val subs = templates.map { it.variant ?: "" }.distinct()
    if (subs.size > 1) ChipRow(wrap) {
        LobbyChip(Tr.t("ui.setup.allLists"), f.sub == null, { f.sub = null })
        subs.forEach { s -> LobbyChip(tc.engine.roster.Variants.byId(s.ifEmpty { null })?.let { variantShort(it) } ?: Tr.t("ui.builder.standard"), f.sub == s, { f.sub = s }) }
    }
}

@Composable
private fun FactionFilter(factions: List<String>, current: String?, onPick: (String) -> Unit) {
    ChipRow(false) { factions.forEach { f -> LobbyChip(factionName(f), current == f, { onPick(f) }) } }
}

@Composable
private fun FactionDropdown(factions: List<String>, current: String?, onPick: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        Chip((current?.let { "${factionIcon(it)} ${factionName(it)}" } ?: Tr.t("ui.builder.chooseFaction")) + "  ▾", current != null, { open = true }, modifier0 = Modifier.minimumInteractiveComponentSize())
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            factions.forEach { f -> DropdownMenuItem(text = { Text("${factionIcon(f)} ${factionName(f)}") }, onClick = { open = false; onPick(f) }) }
        }
    }
}

@Composable
internal fun Label(text: String, modifier: Modifier = Modifier) = Text(text.uppercase(), color = P.ash, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = modifier)

internal fun Rosters_ok(data: tc.engine.data.GameData, r: Roster, format: Format) = legality(data, r, format).first.isEmpty()

/**
 * A small picture of the table: terrain, raised ground, obstacles, smoke, the deployment zones and the objective pieces. With [analysis] it adds the
 * validator's diagnostics (cover cells, the three route families, the longest firing lanes, ground a 60mm base cannot cross). [modifier] sizes it:
 * by the width in portrait, by the height left in the landscape table pane.
 */
@Composable
internal fun MapPreview(layout: MapLayout, scenario: Scenario, analysis: Boolean, modifier: Modifier) {
    val board = remember(layout) { Maps.board(layout) }
    val report = analysisOf(layout, analysis)
    val objectives = remember(layout, scenario) { if (scenario.objectives.isEmpty()) emptyList() else Maps.objectivesOf(layout).ifEmpty { scenario.pointObjectives } }
    Canvas(modifier) {
        val c = size.width / board.width
        for (y in 0 until board.height) for (x in 0 until board.width) {
            val p = tc.engine.sim.Pos(x, y)
            val g = board.groundAt(p)
            var col = when (board.at(p)) {
                Terrain.OPEN -> Color(0xFF3A342B)
                Terrain.COVER -> Color(0xFF6E8A5C)
                Terrain.BLOCKER -> Color(0xFFB08A55)
                Terrain.WALL -> Color(0xFFC9CDD3)
                Terrain.DIFFICULT -> Color(0xFF8A6D3B)
                Terrain.DANGEROUS -> Color(0xFFB04848)
                Terrain.TRENCH -> Color(0xFF5A4630)
            }
            if (g > 0 && board.at(p) == Terrain.OPEN) col = Color(0xFF3A342B).let { b -> Color(minOf(1f, b.red + 0.05f * g + 0.1f), minOf(1f, b.green + 0.05f * g + 0.1f), minOf(1f, b.blue + 0.04f * g)) }
            drawRect(col, Offset(x * c, y * c), Size(c + 0.5f, c + 0.5f))
            if (board.isSmoke(p)) drawSmoke(x * c, y * c, c)
        }
        val zone = Color(0x3366CC66)
        drawRect(zone, Offset(0f, 0f), Size(3 * c, size.height))
        drawRect(zone, Offset((board.width - 3) * c, 0f), Size(3 * c, size.height))
        val stroke = androidx.compose.ui.graphics.drawscope.Stroke(maxOf(1.5f, c * 0.3f))
        for (o in objectives) {
            if (board.objectiveFeatures.any { it.objectiveMarker == o }) {
                val area = board.objectiveArea(o)
                for (p in area) drawRect(Color(0x33E8C65A), Offset(p.x * c, p.y * c), Size(c + 0.5f, c + 0.5f))
                drawCircle(Color(0xFFE8C65A), c * 0.9f, Offset((o.x + 0.5f) * c, (o.y + 0.5f) * c), style = stroke)
            } else drawRect(Color(0xFFE8C65A), Offset((o.x - 1) * c, (o.y - 1) * c), Size(3 * c, 3 * c), style = stroke)
        }
        report?.let { r ->
            val d = r.diagnostics
            for (p in d.coverCells) drawRect(Color(0x5566FF99), Offset(p.x * c, p.y * c), Size(c, c))
            for (p in d.narrow) drawRect(Color(0x66FF5555), Offset(p.x * c, p.y * c), Size(c, c))
            for (p in d.unreachable) drawRect(Color(0xAAFF0000), Offset(p.x * c, p.y * c), Size(c, c))
            val routeColors = mapOf("north" to Color(0xFF55AAFF), "centre" to Color(0xFFFFCC44), "south" to Color(0xFFFF77CC))
            for ((name, cells) in d.routes) cells.zipWithNext { a, b -> drawLine(routeColors[name] ?: Color.White, Offset((a.x + 0.5f) * c, (a.y + 0.5f) * c), Offset((b.x + 0.5f) * c, (b.y + 0.5f) * c), maxOf(2f, c * 0.35f)) }
            for ((a, b) in d.longLanes) drawLine(Color(0xFFFF8844), Offset((a.x + 0.5f) * c, (a.y + 0.5f) * c), Offset((b.x + 0.5f) * c, (b.y + 0.5f) * c), maxOf(1.5f, c * 0.25f), pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(c, c)))
        }
    }
}
