package tc.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import tc.engine.data.GameData
import tc.engine.i18n.Tr
import tc.engine.play.InteractiveSession
import tc.engine.roster.Format
import tc.engine.roster.Roster
import tc.engine.sim.MapLayout
import tc.engine.sim.Maps
import tc.engine.sim.Scenario
import tc.engine.sim.Terrain
import tc.engine.sim.Warband

/** Ready-made warbands so there is always something to pick, including as the AI's opponent (now in the engine, `Samples`, APP-14). */
internal val SAMPLE_WARBANDS: List<tc.engine.roster.Roster> get() = tc.engine.roster.Templates.rosters(Holder.data)

/** The lobby gets its three-pane landscape layout on a wide screen (APP-16): landscape and at least 600 dp wide, or 840 dp wide in any shape. */
internal fun lobbyIsWide(w: Dp, h: Dp) = (w > h && w >= 600.dp) || w >= 840.dp

/**
 * The match setup's choices, shared by the portrait and the landscape layout (APP-16). Kept in [Holder] while the player visits the warband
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
    /** The landscape warband pane shows one side at a time: 0 yours, 1 the AI's. */
    var side by mutableStateOf(0)
    /** The validator's diagnostics drawn over the table preview (APP-113: offered only with Options > Developer > Map analysis). */
    var analysis by mutableStateOf(false)
    val sampleNames = SAMPLE_WARBANDS.map { it.name }.toSet()

    fun legal(r: Roster) = Rosters_ok(data, r, format)
    val mine: Roster? get() = all.firstOrNull { it.name == mineName }
    /** The opponent picked by name; null while none is, or when it is [random]. */
    val theirs: Roster? get() = if (random) null else all.firstOrNull { it.name == theirName }
    val random: Boolean get() = theirName == RANDOM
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

    /** The opponent as the ready bar names it: its name without the template prefix, or "🎲 random" and the faction. */
    val theirLabel: String? get() = if (random) theirFaction?.let { Tr.t("ui.setup.randomOf", "faction" to factionName(it)) } ?: Tr.t("ui.setup.randomAny")
        else theirName?.removePrefix(tc.engine.roster.Templates.PREFIX)

    /** APP-113 step 8: your warband and the opponent's change places (not while the opponent is random). */
    fun swap() { if (!random) { val m = mineName; mineName = theirName; theirName = m } }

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
            InteractiveSession(data, tc.engine.roster.Rosters.warband(data, mine!!, "You"), tc.engine.roster.Rosters.warband(data, opp, "AI"), play, System.nanoTime(), humanSide, style, manual, blessingPrompts = true),
        )
    }
}

/**
 * Match setup. Warbands are only listed here, never edited: each card shows the name, faction, subfaction, lineup, its cost
 * and whether it is legal at the ducats chosen for the match. "Warband builder" takes the player to the builder and brings them
 * back here once a warband is saved. A wide screen gets three panes (match, table, warbands); a narrow one the single column (APP-16).
 * Both keep the ready bar, with Start, on screen.
 */
@Composable
fun SetupScreen(onBack: () -> Unit, onOpenBuilder: () -> Unit, onStart: (InteractiveSession) -> Unit) {
    val ctx = LocalContext.current
    val st = remember { SetupState(Holder.data, RosterStore.pool(ctx)) }
    val builder = { st.save(); onOpenBuilder() }
    val start = { st.save(); onStart(st.session()) }
    // APP-110: the frame's ← (and the system Back) saves the choices first, as the builder does
    ScreenFrame(Tr.t("ui.setup.title"), onBack = { st.save(); onBack() }) {
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            if (lobbyIsWide(maxWidth, maxHeight)) SetupLandscape(st, builder, start, maxWidth) else SetupPortrait(st, builder, start)
        }
    }
}

/** APP-113 step 7: the portrait setup's four folding sections, in order. */
internal enum class SetupSection { MATCH, TABLE, MINE, THEIRS }

/** The section open on arrival: the first one still incomplete (your warband, then the opponent's), else the match. */
internal fun firstOpenSection(missingSide: Int?): SetupSection = when (missingSide) { 0 -> SetupSection.MINE; 1 -> SetupSection.THEIRS; else -> SetupSection.MATCH }

@Composable
private fun SetupPortrait(st: SetupState, onBuilder: () -> Unit, onStart: () -> Unit) {
    // APP-113: four folding sections, one open at a time; each header shows its current pick
    var open by remember { mutableStateOf<SetupSection?>(firstOpenSection(st.missing?.second)) }
    fun toggle(s: SetupSection) { open = if (open == s) null else s }
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            FoldingSection(Tr.t("ui.setup.section.match"), "${shownName(st.scenario.name)} · ${st.format.label} · ${styleName(st.style)}", open == SetupSection.MATCH, { toggle(SetupSection.MATCH) }) {
                ScenarioChips(st, wrap = false)
                DucatChips(st, wrap = false)
                StyleChips(st, wrap = false)
                DeployChips(st, wrap = false)
            }
            FoldingSection(Tr.t("ui.setup.table"), shownName(st.shownMap.name), open == SetupSection.TABLE, { toggle(SetupSection.TABLE) }) {
                TableChips(st)
                val b = remember(st.shownMap) { Maps.board(st.shownMap) }
                MapPreview(st.shownMap, st.scenario, st.analysis && Settings.mapAnalysis, Modifier.fillMaxWidth().aspectRatio(b.width.toFloat() / b.height))
                TableNotes(st)
                if (Settings.mapAnalysis) { AnalysisSwitch(st); AnalysisReport(st) }
            }
            FoldingSection(Tr.t("ui.setup.mine"), st.mineName?.removePrefix(tc.engine.roster.Templates.PREFIX) ?: Tr.t("ui.setup.pickMine"), open == SetupSection.MINE, { toggle(SetupSection.MINE) }) {
                TacticalButton(Tr.t("ui.setup.builder"), onBuilder, filled = false)
                WarbandPicker(st.data, st.all, st.format, st.mineName, st.sampleNames) { st.mineName = it }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                TacticalButton(Tr.t("ui.setup.swap"), { st.swap() }, filled = false, enabled = !st.random && (st.mineName != null || st.theirName != null))
            }
            FoldingSection(Tr.t("ui.setup.theirs"), st.theirLabel ?: Tr.t("ui.setup.pickTheirs"), open == SetupSection.THEIRS, { toggle(SetupSection.THEIRS) }) {
                TheirPicker(st, compact = false)
            }
            Spacer(Modifier.height(4.dp))
        }
        ReadyBar(st, onStart) { side -> open = if (side == 0) SetupSection.MINE else SetupSection.THEIRS }
    }
}

/** A portrait setup section: a header row (at least 48 dp, ▸ / ▾, the title and the current pick) that folds the content. */
@Composable
private fun FoldingSection(title: String, pick: String, open: Boolean, onToggle: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().panel(open)) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(role = androidx.compose.ui.semantics.Role.Button, onClickLabel = Tr.t(if (open) "ui.options.group.close" else "ui.options.group.open"), onClick = onToggle).padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(if (open) "▾" else "▸", color = P.gold, fontSize = 14.sp)
            Label(title)
            Text(pick, color = P.bone, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        }
        if (open) Column(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { content() }
    }
}

@Composable
private fun SetupLandscape(st: SetupState, onBuilder: () -> Unit, onStart: () -> Unit, width: Dp) {
    var about by remember { mutableStateOf(false) }
    if (about) AboutTableDialog(st) { about = false }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.weight(1f).fillMaxWidth()) {
            // match pane: what kind of game
            Column(
                Modifier.width((width * 0.28f).coerceIn(220.dp, 300.dp)).fillMaxHeight().verticalScroll(rememberScrollState()).padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ScenarioChips(st, wrap = true)
                DucatChips(st, wrap = true)
                StyleChips(st, wrap = true)
                DeployChips(st, wrap = true)
            }
            // table pane: one dropdown, the preview sized by the height left, the notes behind Tr.t("ui.setup.aboutTitle")
            Column(Modifier.weight(1f).fillMaxHeight().padding(vertical = 12.dp, horizontal = 6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Label(Tr.t("ui.setup.table"))
                TableDropdown(st)
                BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    val b = remember(st.shownMap) { Maps.board(st.shownMap) }
                    MapPreview(st.shownMap, st.scenario, st.analysis && Settings.mapAnalysis, Modifier.heightIn(max = maxHeight).aspectRatio(b.width.toFloat() / b.height, matchHeightConstraintsFirst = true))
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text((if (st.scenario.id in st.shownMap.madeFor) "★ " else "") + shownName(st.shownMap.name), color = P.bone, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                    Text(Tr.t("ui.setup.about"), color = P.gold, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clickable { about = true }.minimumInteractiveComponentSize().padding(horizontal = 4.dp))
                }
                st.scenario.advice(st.shownMap)?.let { Text("⚠ $it", color = P.amber, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis) }
            }
            // warbands pane: one picker at a time, You / AI, and ⇄ to swap them
            Column(Modifier.width((width * 0.32f).coerceIn(280.dp, 380.dp)).fillMaxHeight().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Chip(Tr.t("ui.setup.you") + (if (st.mine != null) " ✔" else ""), st.side == 0, { st.side = 0 }, modifier0 = Modifier.minimumInteractiveComponentSize())
                    Chip(Tr.t("ui.setup.ai") + (if (st.theirsChosen) " ✔" else ""), st.side == 1, { st.side = 1 }, color = P.crimson, modifier0 = Modifier.minimumInteractiveComponentSize())
                    Text(
                        "⇄", color = if (st.random) P.muted else P.gold, fontSize = 18.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.clickable(enabled = !st.random, onClickLabel = Tr.t("ui.setup.swap")) { st.swap() }.minimumInteractiveComponentSize()
                            .semantics { contentDescription = Tr.t("ui.setup.swap") },
                    )
                    Spacer(Modifier.weight(1f))
                    TacticalButton(Tr.t("ui.setup.builderShort"), onBuilder, filled = false)
                }
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    key(st.side) {
                        if (st.side == 0) WarbandPicker(st.data, st.all, st.format, st.mineName, st.sampleNames, compact = true) { st.mineName = it }
                        else TheirPicker(st, compact = true)
                    }
                }
            }
        }
        ReadyBar(st, onStart) { st.side = it }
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

@Composable
private fun ScenarioChips(st: SetupState, wrap: Boolean) {
    Label(Tr.t("ui.setup.scenario"))
    ChipRow(wrap) { SCENARIOS.forEach { sc -> LobbyChip(shownName(sc.name), st.scenario === sc, { st.scenario = sc }) } }
    ScenarioBriefText(st.scenario)
}

/** APP-113 step 2: what the scenario plays like, three lines at most and the rest behind More. */
@Composable
private fun ScenarioBriefText(s: Scenario) {
    val lines = remember(s, Settings.lang) { tc.engine.sim.ScenarioBrief.lines(s) }
    var more by remember(s) { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        (if (more) lines else lines.take(3)).forEach { Text("· $it", color = P.ash, fontSize = 12.sp) }
        if (lines.size > 3) Text(
            Tr.t(if (more) "ui.setup.less" else "ui.setup.more"), color = P.gold, fontSize = 12.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.clickable { more = !more }.minimumInteractiveComponentSize(),
        )
    }
}

@Composable
private fun DucatChips(st: SetupState, wrap: Boolean) {
    Label(Tr.t("ui.setup.ducats"))
    ChipRow(wrap) { Format.entries.forEach { f -> LobbyChip(f.label, st.format == f, { st.ducats = f.key }) } }
}

/** The AI styles, with one line on what the chosen one does (APP-113 step 3). */
@Composable
private fun StyleChips(st: SetupState, wrap: Boolean) {
    Label(Tr.t("ui.setup.style"))
    ChipRow(wrap) { STYLES.forEach { s -> LobbyChip(styleName(s), st.style === s, { st.style = s }) } }
    Text(styleNote(st.style), color = P.ash, fontSize = 12.sp)
}

/** APP-113 step 6: deployment (by hand or automatic) and your edge (left, right, or rolled at Start) as chips. */
@Composable
private fun DeployChips(st: SetupState, wrap: Boolean) {
    Label(Tr.t("ui.setup.deployment"))
    ChipRow(wrap) {
        LobbyChip(Tr.t("ui.setup.deploy.hand"), st.manual, { st.manual = true })
        LobbyChip(Tr.t("ui.setup.deploy.auto"), !st.manual, { st.manual = false })
    }
    Label(Tr.t("ui.setup.edge"))
    ChipRow(wrap) {
        LobbyChip(Tr.t("ui.setup.edge.left"), st.edge == Edge.LEFT, { st.edge = Edge.LEFT })
        LobbyChip(Tr.t("ui.setup.edge.right"), st.edge == Edge.RIGHT, { st.edge = Edge.RIGHT })
        LobbyChip(Tr.t("ui.setup.edge.random"), st.edge == Edge.RANDOM, { st.edge = Edge.RANDOM })
    }
}

/** Portrait: the tables as chips, the ones built for the scenario first (as before APP-16). */
@Composable
private fun TableChips(st: SetupState) {
    Label(Tr.t("ui.setup.builtFor", "scenario" to shownName(st.scenario.name)))
    ChipRow(false) {
        LobbyChip("★ ${shownName(st.ownMap.name)}", st.picked == null, { st.mapId = null })
        st.suited.forEach { l -> LobbyChip("★ ${shownName(l.name)}", st.picked?.id == l.id, { st.mapId = l.id }) }
    }
    Label(Tr.t("ui.setup.otherTables"))
    ChipRow(false) { st.rest.forEach { l -> LobbyChip(shownName(l.name), st.picked?.id == l.id, { st.mapId = l.id }, enabled = st.scenario.misfit(l) == null) } }
}

/** Landscape: one dropdown; ★ tables built for the scenario first, then the others, greyed with the reason when terrain lies on an objective. */
@Composable
private fun TableDropdown(st: SetupState) {
    var open by remember { mutableStateOf(false) }
    Box {
        Chip((if (st.scenario.id in st.shownMap.madeFor) "★ " else "") + shownName(st.shownMap.name) + "  ▾", true, { open = true }, modifier0 = Modifier.minimumInteractiveComponentSize())
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            fun pick(id: String?) { st.mapId = id; open = false }
            DropdownMenuItem(text = { Text("★ ${shownName(st.ownMap.name)}", fontWeight = FontWeight.Bold) }, onClick = { pick(null) })
            st.suited.forEach { l -> DropdownMenuItem(text = { Text("★ ${shownName(l.name)}") }, onClick = { pick(l.id) }) }
            st.rest.forEach { l ->
                val why = st.scenario.misfit(l)
                DropdownMenuItem(
                    text = {
                        Column {
                            Text(shownName(l.name), color = if (why == null) P.bone else P.ash)
                            if (why != null) Text(Tr.t("ui.setup.misfit", "scenario" to shownName(st.scenario.name)), color = P.ash, fontSize = 12.sp)
                        }
                    },
                    onClick = { pick(l.id) }, enabled = why == null,
                )
            }
        }
    }
}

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
 * The match in one line and the Start button, always on screen in both layouts (APP-16). When the match cannot start yet the line says what is
 * missing, and a tap on it shows that side's warbands ([onShowSide]).
 */
@Composable
private fun ReadyBar(st: SetupState, onStart: () -> Unit, onShowSide: (Int) -> Unit) {
    val miss = st.missing
    Row(
        Modifier.fillMaxWidth().panel(false).let { m -> if (miss?.second != null) m.clickable { onShowSide(miss.second!!) } else m }.padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        val sum = if (miss != null) miss.first
        else "${shownName(st.scenario.name)} · ${shownName(st.shownMap.name)} · ${st.format.label} · ${Tr.t("ui.setup.you")}: ${st.mineName?.removePrefix(tc.engine.roster.Templates.PREFIX)}  vs  ${Tr.t("ui.setup.ai")}: ${st.theirLabel}"
        Text(sum, color = if (miss != null) P.amber else P.bone, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        TacticalButton(Tr.t("ui.setup.start"), onStart, enabled = miss == null)
    }
}

/** The opponent's picker: the warbands as for yours, with the random cards first (APP-113 step 5). */
@Composable
private fun TheirPicker(st: SetupState, compact: Boolean) =
    WarbandPicker(st.data, st.all, st.format, st.theirName, st.sampleNames, compact, randomFaction = st.theirFaction, onRandom = { f -> st.theirName = RANDOM; st.theirFaction = f }) { st.theirName = it }

/** APP-113: a card that draws the opponent at Start, from [faction] or (null) any faction. */
@Composable
private fun RandomCard(faction: String?, selected: Boolean, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().panel(selected).clickable(onClick = onClick).heightIn(min = 48.dp).padding(horizontal = 12.dp, vertical = 8.dp)) {
        Text(faction?.let { Tr.t("ui.setup.randomOf", "faction" to factionName(it)) } ?: Tr.t("ui.setup.randomAny"), color = P.bone, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        Text(Tr.t("ui.setup.random.note"), color = P.ash, fontSize = 12.sp)
    }
}

/** Pick a faction first, then one of its warbands (only those that fit [format]; illegal ones are listed but cannot be chosen). [compact]: the narrow pane's cards and faction dropdown. */
@Composable
internal fun WarbandPicker(
    data: tc.engine.data.GameData, all: List<Roster>, format: Format, selected: String?, sampleNames: Set<String>, compact: Boolean = false,
    randomFaction: String? = null, onRandom: ((String?) -> Unit)? = null, onPick: (String?) -> Unit,
) {
    val factions = remember(all) { all.map { (factionOf(data, it) ?: "?") }.distinct().sorted() }
    val random = selected == RANDOM
    var faction by remember { mutableStateOf(if (random) randomFaction else all.firstOrNull { it.name == selected }?.let { (factionOf(data, it) ?: "?") }) }
    val choose: (String) -> Unit = { f ->
        faction = f
        // a random opponent of one faction follows the faction picked; one of any faction stays as it is
        if (random) { if (randomFaction != null) onRandom?.invoke(f) }
        else if (all.firstOrNull { it.name == selected }?.let { (factionOf(data, it) ?: "?") } != f) onPick(null)
    }
    if (compact) FactionDropdown(factions, faction, choose) else FactionFilter(factions, faction, choose)
    // APP-113: the opponent can be drawn at Start, from the faction shown or from any
    if (onRandom != null) {
        faction?.let { f -> RandomCard(f, random && randomFaction == f) { onRandom(f) } }
        RandomCard(null, random && randomFaction == null) { onRandom(null) }
    }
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
